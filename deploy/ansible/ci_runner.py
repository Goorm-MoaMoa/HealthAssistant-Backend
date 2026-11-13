"""Pipeline adapter: no SSO credentials; durable records before every AWS write."""
import json
import os
import re
import subprocess
import sys
from pathlib import Path
import ecs_workflow as w

PROJECT = 'HealthAssistant-Backend-Ansible'
BUCKET = 'healthassistant-deployment-records-jaehyeon-ansible'
REPOSITORY = f'{w.ACCOUNT}.dkr.ecr.{w.REGION}.amazonaws.com/{w.REPO}'

def cli(*args):
    p = subprocess.run(['aws', *args, '--region', w.REGION, '--no-cli-pager'],
                       capture_output=True, text=True, timeout=90)
    w.need(p.returncode == 0, 'Record storage request failed; deployment must not continue')
    return p.stdout

def context():
    execution = os.environ.get('PIPELINE_EXECUTION_ID', '')
    build = os.environ.get('CODEBUILD_BUILD_ID', '')
    w.need(bool(re.fullmatch(r'[0-9a-f-]{36}', execution)), 'Missing pipeline execution ID')
    w.need(bool(re.fullmatch(PROJECT + r':[0-9a-f-]{36}', build)), 'Unexpected CodeBuild project')
    w.need(os.environ.get('CODEBUILD_INITIATOR') == 'codepipeline/' + w.PIPELINE,
           'Only the configured pipeline may invoke this entry point')
    return execution, build

def validate_manifest(m):
    w.need(m.get('repository') == REPOSITORY, 'Unexpected image repository')
    w.need(bool(re.fullmatch(r'sha256:[0-9a-f]{64}', m.get('digest', ''))), 'Invalid image digest')
    w.need(bool(re.fullmatch(r'[0-9a-f]{40}', m.get('commit', ''))), 'Invalid source commit')
    w.need(m['commit'] == os.environ.get('SOURCE_COMMIT'), 'Image artifact and source commit differ')
    return m['digest']

def pipeline_guard(profile=''):
    execution, build = context()
    p = w.aws('', 'codepipeline', 'get-pipeline', '--name', w.PIPELINE)['pipeline']
    w.need(p.get('executionMode') == 'QUEUED', 'Pipeline must serialize executions')
    stages = [s for s in p['stages'] if s['name'] == 'Deploy']
    w.need(len(stages) == 1 and len(stages[0]['actions']) == 1, 'Unexpected Deploy stage')
    a = stages[0]['actions'][0]
    w.need(a['name'] == 'AnsibleDeploy' and a['actionTypeId']['provider'] == 'CodeBuild'
           and a['configuration']['ProjectName'] == PROJECT, 'Deploy action has not been migrated')
    w.need(not any(a['actionTypeId']['provider'] in ('ECS', 'CodeDeploy', 'CodeDeployToECS')
                   for s in p['stages'] for a in s['actions']), 'Direct deployment action still exists')
    state = w.aws('', 'codepipeline', 'get-pipeline-state', '--name', w.PIPELINE)
    stage = next(s for s in state['stageStates'] if s['stageName'] == 'Deploy')
    w.need(stage.get('latestExecution', {}).get('pipelineExecutionId') == execution
           and stage['latestExecution'].get('status') == 'InProgress', 'This execution no longer owns Deploy')
    action = next((a for a in stage.get('actionStates', []) if a['actionName'] == 'AnsibleDeploy'), {})
    w.need(action.get('latestExecution', {}).get('externalExecutionId') == build
           and action['latestExecution'].get('status') == 'InProgress', 'This build does not own Deploy')

def main():
    os.umask(0o077)
    execution, build = context()
    manifest_path = Path(os.environ['CODEBUILD_SRC_DIR_BuildArtifact']) / 'deployment-image.json'
    manifest = json.loads(manifest_path.read_text())
    digest = validate_manifest(manifest)
    prefix = f'backend-test/{execution}/{build.split(":", 1)[1]}'
    w.ROOT = Path('/tmp/healthassistant-deployment-runs')
    w.ROOT.mkdir(mode=0o700, parents=True, exist_ok=True)
    w.READS.add(('codepipeline', 'get-pipeline'))
    w.ci_paused = pipeline_guard
    original_save = w.save

    def durable_save(path, value):
        original_save(path, value)
        path = Path(path)
        # Each checkpoint must be durable before registration/service mutation continues.
        cli('s3', 'cp', str(path), f's3://{BUCKET}/{prefix}/{path.parent.name}/{path.name}',
            '--sse', 'AES256', '--only-show-errors')

    w.save = durable_save
    summary = {'status': 'starting', 'records_uri': f's3://{BUCKET}/{prefix}/',
               'pipeline_execution': execution, 'build': build, 'commit': manifest['commit']}
    result_path = Path(os.environ['CODEBUILD_SRC_DIR']) / 'deployment-result.json'
    try:
        w.identity('')
        pipeline_guard()
        prepared = w.prepare('', digest)
        summary['plan_name'] = Path(prepared['plan_dir']).name
        result = w.apply('', prepared['plan_dir'], True, w.SERVICE, 900, auto_rollback=True)
        summary.update(status=result['status'], task_definition=result.get('task_definition'),
                       aws_changed=result['aws_changed'])
        return_code = 0
    except Exception as exc:
        err_msg = str(exc) if isinstance(exc, w.Stop) else 'Unexpected failure; inspect private records'
        if 'auto_rollback=rollback_verified' in err_msg:
            summary['status'] = 'failed_auto_rolled_back'
            summary['auto_rolled_back'] = True
        else:
            summary['status'] = 'failed_manual_review_required'
        summary['error'] = err_msg
        return_code = 1
    finally:
        original_save(result_path, summary)
        # An upload failure must fail the build even if ECS already changed.
        cli('s3', 'cp', str(result_path), f's3://{BUCKET}/{prefix}/deployment-result.json',
            '--sse', 'AES256', '--only-show-errors')
        print(json.dumps(summary))
    return return_code

if __name__ == '__main__':
    try:
        sys.exit(main())
    except Exception:
        print('Pipeline preparation or record persistence failed. Inspect AWS before retrying.')
        sys.exit(1)
