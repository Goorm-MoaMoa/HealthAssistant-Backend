"""ECS backend image-only deployment lab. Default modes never mutate AWS."""
import argparse
import copy
import fcntl
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

ACCOUNT = '522448739569'
REGION = 'ap-northeast-2'
CLUSTER = 'healthassistant-cluster'
SERVICE = 'healthassistant-backend-service'
FAMILY = 'healthassistant-backend-task'
REPO = 'healthassistant-backend'
PIPELINE = 'backend-test'
URL = 'https://api.healthassistant.cloud/api/health-check'
ACTUATOR_URL = 'https://api.healthassistant.cloud/actuator/health'
ROOT = Path.home() / 'ansible-practice' / 'deployment-runs'
META = {'taskDefinitionArn', 'revision', 'status', 'requiresAttributes', 'compatibilities', 'registeredAt', 'registeredBy', 'deregisteredAt'}
FIELDS = {'family', 'taskRoleArn', 'executionRoleArn', 'networkMode', 'containerDefinitions', 'volumes', 'placementConstraints', 'requiresCompatibilities', 'cpu', 'memory', 'pidMode', 'ipcMode', 'proxyConfiguration', 'inferenceAccelerators', 'ephemeralStorage', 'runtimePlatform', 'enableFaultInjection'}
READS = {('sts','get-caller-identity'), ('ecs','describe-services'), ('ecs','describe-task-definition'), ('ecs','list-tasks'), ('ecs','describe-tasks'), ('ecr','describe-images'), ('codepipeline','get-pipeline-state'), ('codepipeline','list-pipeline-executions')}
WRITES = {('ecs','register-task-definition'), ('ecs','update-service')}

class Stop(Exception):
    pass

def need(condition, message):
    if not condition:
        raise Stop(message)

def canonical(value):
    return json.dumps(value, sort_keys=True, separators=(',', ':'))

def fingerprint(value):
    return hashlib.sha256(canonical(value).encode()).hexdigest()

def save(path, value):
    path = Path(path)
    tmp = path.with_suffix(path.suffix + '.tmp')
    with tmp.open('w', encoding='utf-8') as f:
        os.chmod(tmp, 0o600)
        json.dump(value, f, ensure_ascii=False, indent=2)
        f.write('\n')
    tmp.replace(path)

def aws(profile, service, operation, *args, mutate=False):
    pair = (service, operation)
    need(pair in READS or (mutate and pair in WRITES), 'AWS operation not permitted by this helper')
    try:
        p = subprocess.run(['aws', service, operation, *args, *(['--profile', profile] if profile else []),
                            '--region', REGION, '--output', 'json', '--no-cli-pager',
                            '--cli-connect-timeout', '10', '--cli-read-timeout', '30'],
                           capture_output=True, text=True, timeout=90)
    except subprocess.TimeoutExpired:
        raise Stop('AWS request timed out; inspect the journal and current service before retrying')
    if p.returncode:
        # Do not print raw CLI output: it may contain task-definition secrets.
        code = re.search(r'\(([A-Za-z0-9_.-]+)\) when calling', p.stderr)
        reason = code.group(1) if code else ('SSO login required' if 'sso' in p.stderr.lower() or 'token' in p.stderr.lower() else 'check authentication, permissions and connectivity')
        raise Stop(f'AWS {service} {operation} failed: {reason}')
    return json.loads(p.stdout)

def identity(profile):
    need(aws(profile, 'sts', 'get-caller-identity')['Account'] == ACCOUNT, 'Wrong AWS account')

def service(profile):
    r = aws(profile, 'ecs', 'describe-services', '--cluster', CLUSTER, '--services', SERVICE)
    need(not r.get('failures') and len(r.get('services', [])) == 1, 'Service lookup failed')
    s = r['services'][0]
    need(s['status'] == 'ACTIVE', 'Service is not ACTIVE')
    need(s.get('deploymentController', {}).get('type', 'ECS') == 'ECS', 'Only ECS rolling deployments are supported')
    need(s.get('deploymentConfiguration', {}).get('strategy', 'ROLLING') == 'ROLLING', 'Only rolling strategy is supported')
    need(not s.get('volumeConfigurations'), 'Service-managed volumes require separate review')
    return s

def guard(s):
    keys = ['taskDefinition', 'desiredCount', 'networkConfiguration', 'loadBalancers', 'capacityProviderStrategy', 'launchType', 'platformVersion', 'deploymentConfiguration', 'deploymentController', 'serviceRegistries', 'serviceConnectConfiguration', 'healthCheckGracePeriodSeconds', 'enableExecuteCommand', 'enableECSManagedTags', 'propagateTags', 'availabilityZoneRebalancing']
    return {k: s[k] for k in keys if k in s}

def stable(s, arn):
    return (s['taskDefinition'] == arn and s['desiredCount'] > 0
            and s['runningCount'] == s['desiredCount'] and s['pendingCount'] == 0
            and len(s.get('deployments', [])) == 1
            and s['deployments'][0]['taskDefinition'] == arn
            and s['deployments'][0].get('rolloutState') == 'COMPLETED')

def task_definition(profile, arn):
    r = aws(profile, 'ecs', 'describe-task-definition', '--task-definition', arn, '--include', 'TAGS')
    td = r['taskDefinition']
    need(td['family'] == FAMILY and td['status'] == 'ACTIVE', 'Unexpected task family or inactive task definition')
    need(not (set(td) - META - FIELDS), 'Unrecognized task-definition fields; manual review required')
    body = {k: copy.deepcopy(v) for k, v in td.items() if k in FIELDS}
    # First implementation deliberately supports this project's one-container backend only.
    need(len(body['containerDefinitions']) == 1 and body['containerDefinitions'][0]['name'] == 'backend', 'Only the single backend container is supported in this lab')
    body['tags'] = sorted([t for t in r.get('tags', []) if not t['key'].lower().startswith('aws:')], key=lambda x: x['key'])
    return body

def with_image(body, digest):
    out = copy.deepcopy(body)
    out['containerDefinitions'][0]['image'] = f'{ACCOUNT}.dkr.ecr.{REGION}.amazonaws.com/{REPO}@{digest}'
    return out

def running_digest(profile, s, arn):
    ids = aws(profile, 'ecs', 'list-tasks', '--cluster', CLUSTER, '--service-name', SERVICE, '--desired-status', 'RUNNING')['taskArns']
    need(len(ids) == s['desiredCount'] and 0 < len(ids) <= 100, 'Running task count changed or exceeds lab limit')
    r = aws(profile, 'ecs', 'describe-tasks', '--cluster', CLUSTER, '--tasks', *ids)
    need(not r.get('failures') and len(r['tasks']) == len(ids), 'Task lookup incomplete')
    digests = set()
    for t in r['tasks']:
        need(t['lastStatus'] == 'RUNNING' and t['taskDefinitionArn'] == arn, 'Mixed or transitioning task versions; wait and retry')
        cs = [c for c in t['containers'] if c['name'] == 'backend']
        need(len(cs) == 1 and re.fullmatch(r'sha256:[0-9a-f]{64}', cs[0].get('imageDigest', '')), 'Backend digest unavailable')
        digests.add(cs[0]['imageDigest'])
    need(len(digests) == 1, 'Running backend images differ')
    return digests.pop()

def image_exists(profile, digest):
    need(bool(re.fullmatch(r'sha256:[0-9a-f]{64}', digest)), 'Invalid image digest')
    r = aws(profile, 'ecr', 'describe-images', '--repository-name', REPO, '--image-ids', 'imageDigest=' + digest)
    need(len(r['imageDetails']) == 1 and r['imageDetails'][0]['imageDigest'] == digest, 'Candidate image not found')

def healthy():
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    try:
        opener = urllib.request.build_opener(NoRedirect)
        for endpoint in (URL, ACTUATOR_URL):
            with opener.open(endpoint, timeout=15) as r:
                need(r.status == 200 and json.loads(r.read(65536)).get('status') == 'UP', f'Health endpoint {endpoint} did not return 200 and UP')
    except Stop:
        raise
    except Exception:
        raise Stop('HTTPS health check failed (certificate validation enabled)')

def ci_paused(profile):
    p = aws(profile, 'codepipeline', 'get-pipeline-state', '--name', PIPELINE)
    stages = [s for s in p['stageStates'] if s['stageName'] == 'Deploy']
    need(len(stages) == 1 and stages[0].get('inboundTransitionState', {}).get('enabled') is False,
         'Existing CI Deploy inbound transition must be disabled by the team before execution')
    need(stages[0].get('latestExecution', {}).get('status') != 'InProgress', 'Existing Deploy stage is running')
    runs = aws(profile, 'codepipeline', 'list-pipeline-executions', '--pipeline-name', PIPELINE)
    need(not any(x['status'] in ('InProgress', 'Stopping') for x in runs.get('pipelineExecutionSummaries', [])), 'Existing pipeline is still running or waiting; resolve it before execution')

def load_plan(folder):
    folder = Path(folder).expanduser().resolve()
    need(folder.is_relative_to(ROOT.resolve()), 'Use a plan directory under deployment-runs')
    m = json.loads((folder / 'plan.json').read_text())
    need(m['account'] == ACCOUNT and m['service'] == SERVICE and m['region'] == REGION, 'Plan target mismatch')
    for name, sha in m['files'].items():
        need(name in ('baseline.json', 'candidate.json', 'rollback.json'), 'Invalid plan file')
        need(hashlib.sha256((folder / name).read_bytes()).hexdigest() == sha, 'Plan file was modified; prepare a new plan')
    return folder, m

def prepare(profile, digest):
    image_exists(profile, digest)
    s = service(profile)
    arn = s['taskDefinition']
    need(stable(s, arn), 'Service must be stable and running before preparing a deployment')
    baseline = task_definition(profile, arn)
    old_digest = running_digest(profile, s, arn)
    image_exists(profile, old_digest)
    healthy()
    candidate = with_image(baseline, digest)
    rollback = with_image(baseline, old_digest)
    need(guard(service(profile)) == guard(s), 'Service changed during preparation; retry')
    folder = ROOT / datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%S%fZ')
    folder.mkdir(parents=True, mode=0o700)
    for name, body in [('baseline.json', baseline), ('candidate.json', candidate), ('rollback.json', rollback)]:
        save(folder / name, body)
    m = dict(account=ACCOUNT, region=REGION, service=SERVICE, created_at=time.time(),
             source_arn=arn, source_guard=guard(s), old_digest=old_digest, candidate_digest=digest,
             changed=(candidate != baseline), files={name:hashlib.sha256((folder/name).read_bytes()).hexdigest() for name in ('baseline.json','candidate.json','rollback.json')})
    save(folder / 'plan.json', m)
    return {'status':'prepared', 'plan_dir':str(folder), 'change_required':m['changed'], 'aws_changed':False, 'local_changed':True, 'tags_preserved':True}

def wait_target(profile, arn, digest, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        s = service(profile)
        need(s['taskDefinition'] == arn, 'Service switched to another version; stop and inspect concurrent changes or ECS rollback')
        need(not any(d.get('taskDefinition') == arn and d.get('rolloutState') == 'FAILED' for d in s.get('deployments', [])), 'ECS rollout failed')
        if stable(s, arn):
            need(running_digest(profile, s, arn) == digest, 'Deployed image digest does not match')
            for attempt in range(3):
                try:
                    healthy()
                    return
                except Stop:
                    if attempt == 2:
                        raise
                    time.sleep(5)
        time.sleep(10)
    raise Stop('Deployment stabilization timed out; inspect journal and run manual rollback if appropriate')

def register(profile, path):
    body = json.loads(Path(path).read_text())
    # ECS rejects an explicit empty tags array; omit it when there are no tags.
    if body.get('tags') == []:
        del body['tags']
    registration_path = Path(path).with_suffix('.registration.json')
    save(registration_path, body)
    r = aws(profile, 'ecs', 'register-task-definition', '--cli-input-json', 'file://' + str(registration_path), mutate=True)
    return r['taskDefinition']['taskDefinitionArn']

def apply(profile, folder, execute, confirm, timeout, rollback=False, auto_rollback=False):
    folder, m = load_plan(folder)
    journal_path = folder / 'execution.json'
    journal = json.loads(journal_path.read_text()) if journal_path.exists() else {}
    if not execute:
        return {'status':'review_only', 'operation':'rollback' if rollback else 'deploy', 'plan_dir':str(folder), 'change_required':m['changed'], 'aws_changed':False, 'local_changed':False}
    need(confirm == SERVICE, 'Explicit service confirmation is required')
    need(profile != 'healthassistant-audit', 'Choose a separate approved deployment profile')
    need(0 < timeout <= 1800, 'Timeout must be between 1 and 1800 seconds')
    ci_paused(profile)
    s = service(profile)
    baseline = json.loads((folder / 'baseline.json').read_text())
    if rollback:
        need(journal.get('service_update_attempted') and journal.get('candidate_arn'), 'No deployment attempt recorded for this plan')
        current_allowed = {journal['candidate_arn'], m['source_arn']}
        if journal.get('rollback_arn'):
            current_allowed.add(journal['rollback_arn'])
        need(s['taskDefinition'] in current_allowed, 'Another deployment owns the service; do not overwrite it')
        # Ignore only the expected version change; stop on concurrent infrastructure edits.
        current_guard = guard(s)
        current_guard['taskDefinition'] = m['source_arn']
        need(current_guard == m['source_guard'], 'Infrastructure or desired count changed; review before rollback')
        image_exists(profile, m['old_digest'])
        body_path, digest = folder / 'rollback.json', m['old_digest']
    else:
        need(0 <= time.time() - m['created_at'] <= 86400, 'Plan is older than 24 hours; prepare again')
        need(not journal, 'This plan already has an execution record; inspect it and prepare a new plan for another deployment')
        need(guard(s) == m['source_guard'] and stable(s, m['source_arn']), 'Service changed or is not stable; prepare a new plan')
        need(task_definition(profile, m['source_arn']) == baseline, 'Source task settings or tags changed')
        need(running_digest(profile, s, m['source_arn']) == m['old_digest'], 'Running image changed')
        image_exists(profile, m['candidate_digest'])
        healthy()
        if not m['changed']:
            return {'status':'unchanged', 'aws_changed':False, 'local_changed':False, 'plan_dir':str(folder)}
        body_path, digest = folder / 'candidate.json', m['candidate_digest']
    operation = 'rollback' if rollback else 'deploy'
    journal['operation'] = operation
    journal['status'] = 'starting'
    save(journal_path, journal)
    try:
        key = 'rollback_arn' if rollback else 'candidate_arn'
        if key not in journal:
            journal['status'] = 'registering'
            journal['aws_change_attempted'] = True
            save(journal_path, journal)
            journal[key] = register(profile, body_path)
            journal['aws_changed'] = True
            save(journal_path, journal)
        arn = journal[key]
        # Recheck immediately before the update; team coordination is still required.
        ci_paused(profile)
        need(guard(service(profile)) == guard(s), 'Service changed during registration; no service update performed')
        journal['status'] = 'updating_service'
        journal['service_update_attempted'] = True
        save(journal_path, journal)
        aws(profile, 'ecs', 'update-service', '--cluster', CLUSTER, '--service', SERVICE, '--task-definition', arn, mutate=True)
        journal['aws_changed'] = True
        journal['status'] = 'waiting'
        save(journal_path, journal)
        wait_target(profile, arn, digest, timeout)
        journal['status'] = operation + '_verified'
        save(journal_path, journal)
        return {'status':journal['status'], 'task_definition':arn, 'aws_changed':True, 'local_changed':True, 'plan_dir':str(folder)}
    except Exception as exc:
        journal['status'] = operation + '_failed'
        journal['error'] = str(exc) if isinstance(exc, Stop) else 'Unexpected error; inspect local code and service state'
        save(journal_path, journal)
        if not rollback and auto_rollback and journal.get('service_update_attempted') and journal.get('candidate_arn'):
            try:
                rb = apply(profile, folder, True, confirm, timeout, rollback=True, auto_rollback=False)
                orig_err = journal['error']
                journal = json.loads(journal_path.read_text())
                journal['auto_rolled_back'] = True
                journal['rollback_status'] = rb['status']
                journal['deploy_error'] = orig_err
                save(journal_path, journal)
                raise Stop(f"{orig_err}; auto_rollback={rb['status']} ({rb['task_definition']})")
            except Stop as rb_exc:
                if 'auto_rollback=' in str(rb_exc):
                    raise
                raise Stop(f"{journal['error']}; auto_rollback_failed={rb_exc}")
        raise Stop(journal['error'] + '; execution.json preserved; no automatic rollback was run')

def main():
    os.umask(0o077)
    p = argparse.ArgumentParser()
    p.add_argument('operation', choices=['prepare','deploy','rollback'])
    p.add_argument('--profile', default='healthassistant-audit')
    p.add_argument('--image-digest')
    p.add_argument('--plan-dir')
    p.add_argument('--execute', action='store_true')
    p.add_argument('--confirm-service', default='')
    p.add_argument('--timeout', type=int, default=900)
    a = p.parse_args()
    try:
        if a.operation == 'prepare':
            need(a.image_digest is not None and bool(re.fullmatch(r'sha256:[0-9a-f]{64}', a.image_digest)), 'Supply a valid --image-digest')
        else:
            need(a.plan_dir is not None, 'Supply --plan-dir')
        ROOT.mkdir(parents=True, exist_ok=True, mode=0o700)
        with (ROOT / '.workflow.lock').open('a') as lock:
            try:
                fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                raise Stop('Another local workflow is running')
            if a.operation == 'prepare' or a.execute:
                identity(a.profile)
            result = prepare(a.profile, a.image_digest) if a.operation == 'prepare' else apply(a.profile, a.plan_dir, a.execute, a.confirm_service, a.timeout, a.operation == 'rollback')
            print(json.dumps(result, ensure_ascii=False))
    except Stop as exc:
        attempted = False
        if a.plan_dir:
            try:
                directory, _ = load_plan(a.plan_dir)
                journal = json.loads((directory / 'execution.json').read_text())
                attempted = bool(journal.get('aws_changed') or journal.get('aws_change_attempted'))
            except Exception:
                pass
        print(json.dumps({'status':'blocked_or_failed', 'error':str(exc), 'aws_changed':attempted, 'change_status_note':'If a write timed out, this flag means changes may have occurred; inspect AWS.', 'inspect_execution_journal_before_retry':True}, ensure_ascii=False))
        return 1
    except Exception:
        print(json.dumps({'status':'unexpected_failure', 'error':'Stop and inspect local files; no automatic retry or rollback.'}))
        return 1
    return 0

if __name__ == '__main__':
    sys.exit(main())
