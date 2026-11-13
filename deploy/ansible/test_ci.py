import copy
import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import ci_runner as c
import ecs_workflow as w

EXEC='11111111-1111-1111-1111-111111111111'
BUILD=c.PROJECT+':22222222-2222-2222-2222-222222222222'
ENV={'PIPELINE_EXECUTION_ID':EXEC,'CODEBUILD_BUILD_ID':BUILD,
     'CODEBUILD_INITIATOR':'codepipeline/backend-test','SOURCE_COMMIT':'a'*40}
MANIFEST={'repository':c.REPOSITORY,'digest':'sha256:'+'b'*64,'commit':'a'*40}
P={'pipeline':{'executionMode':'QUEUED','stages':[{'name':'Deploy','actions':[{
    'name':'AnsibleDeploy','actionTypeId':{'provider':'CodeBuild'},'configuration':{'ProjectName':c.PROJECT}}]}]}}
STATE={'stageStates':[{'stageName':'Deploy','latestExecution':{'pipelineExecutionId':EXEC,'status':'InProgress'},
    'actionStates':[{'actionName':'AnsibleDeploy','latestExecution':{'externalExecutionId':BUILD,'status':'InProgress'}}]}]}

class CITests(unittest.TestCase):
    def test_matching_pipeline_allowed(self):
        with patch.dict(os.environ,ENV),patch.object(w,'aws',side_effect=[P,STATE]):
            c.pipeline_guard()

    def test_direct_or_overlapping_deployer_rejected(self):
        for mode in ('PARALLEL','SUPERSEDED'):
            p=copy.deepcopy(P);p['pipeline']['executionMode']=mode
            with patch.dict(os.environ,ENV),patch.object(w,'aws',return_value=p),self.assertRaises(w.Stop):
                c.pipeline_guard()
        p=copy.deepcopy(P)
        p['pipeline']['stages'].append({'name':'OldDeploy','actions':[{'actionTypeId':{'provider':'ECS'}}]})
        with patch.dict(os.environ,ENV),patch.object(w,'aws',return_value=p),self.assertRaises(w.Stop):
            c.pipeline_guard()

    def test_wrong_build_rejected(self):
        state=copy.deepcopy(STATE)
        state['stageStates'][0]['actionStates'][0]['latestExecution']['externalExecutionId']='other'
        with patch.dict(os.environ,ENV),patch.object(w,'aws',side_effect=[P,state]),self.assertRaises(w.Stop):
            c.pipeline_guard()

    def test_manual_codebuild_invocation_rejected(self):
        with patch.dict(os.environ,{**ENV,'CODEBUILD_INITIATOR':'admin'}),self.assertRaises(w.Stop):
            c.context()

    def test_manifest_commit_repository_and_digest_checked(self):
        with patch.dict(os.environ,ENV):
            self.assertEqual(c.validate_manifest(MANIFEST),MANIFEST['digest'])
            for key,value in [('commit','c'*40),('repository','other'),('digest','latest')]:
                with self.assertRaises(w.Stop):
                    c.validate_manifest({**MANIFEST,key:value})

    def test_role_credentials_no_profile_argument(self):
        class Result:
            returncode=0
            stdout='{}'
        with patch.object(w.subprocess,'run',return_value=Result()) as run:
            w.aws('','sts','get-caller-identity')
            self.assertNotIn('--profile',run.call_args.args[0])

    def test_storage_failure_prevents_apply(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            (root/'deployment-image.json').write_text(json.dumps(MANIFEST))
            def prepare(*args):
                folder=root/'plan';folder.mkdir()
                w.save(folder/'baseline.json',{'private':'test'})
                return {'plan_dir':str(folder)}
            # Restore adapter-injected globals after each test.
            with patch.dict(os.environ,{**ENV,'CODEBUILD_SRC_DIR':tmp,'CODEBUILD_SRC_DIR_BuildArtifact':tmp}), \
                 patch.object(w,'ROOT',root),patch.object(w,'READS',set(w.READS)),patch.object(w,'ci_paused'), \
                 patch.object(w,'save',w.save),patch.object(w,'identity'),patch.object(c,'pipeline_guard'), \
                 patch.object(w,'prepare',side_effect=prepare),patch.object(w,'apply') as apply, \
                 patch.object(c,'cli',side_effect=w.Stop('storage unavailable')):
                with self.assertRaises(w.Stop):
                    c.main()
                apply.assert_not_called()

    def test_ci_runner_enables_auto_rollback_and_marks_status(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            (root/'deployment-image.json').write_text(json.dumps(MANIFEST))
            def prepare(*args):
                folder=root/'plan';folder.mkdir()
                return {'plan_dir':str(folder)}
            with patch.dict(os.environ,{**ENV,'CODEBUILD_SRC_DIR':tmp,'CODEBUILD_SRC_DIR_BuildArtifact':tmp}), \
                 patch.object(w,'ROOT',root),patch.object(w,'READS',set(w.READS)),patch.object(w,'ci_paused'), \
                 patch.object(w,'save',w.save),patch.object(w,'identity'),patch.object(c,'pipeline_guard'), \
                 patch.object(w,'prepare',side_effect=prepare), \
                 patch.object(w,'apply',side_effect=w.Stop('health failed; auto_rollback=rollback_verified (arn:prev)')) as apply, \
                 patch.object(c,'cli'):
                rc=c.main()
            self.assertEqual(rc,1)
            self.assertTrue(apply.call_args.kwargs.get('auto_rollback'))
            summary=json.loads((root/'deployment-result.json').read_text())
            self.assertEqual(summary['status'],'failed_auto_rolled_back')
            self.assertTrue(summary['auto_rolled_back'])

if __name__=='__main__':
    unittest.main()
