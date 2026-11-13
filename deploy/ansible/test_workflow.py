import copy
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import ecs_workflow as w

D='sha256:'+'a'*64
E='sha256:'+'b'*64
ARN='arn:aws:ecs:ap-northeast-2:522448739569:task-definition/healthassistant-backend-task:15'
S={'status':'ACTIVE','taskDefinition':ARN,'desiredCount':1,'runningCount':1,'pendingCount':0,'deployments':[{'taskDefinition':ARN,'rolloutState':'COMPLETED'}], 'networkConfiguration':{'awsvpcConfiguration':{'subnets':['subnet-test']}}}
B={'family':w.FAMILY,'cpu':'512','memory':'1024','containerDefinitions':[{'name':'backend','image':'example:latest','environment':[{'name':'EXAMPLE','value':'preserve-me'}]}],'tags':[{'key':'Project','value':'test'}]}

class WorkflowTests(unittest.TestCase):
    def test_registration_omits_empty_tags_preserves_nonempty_tags(self):
        with tempfile.TemporaryDirectory() as tmp:
            for tags in ([], [{'key': 'Project', 'value': 'test'}]):
                body = copy.deepcopy(B)
                body['tags'] = tags
                path = Path(tmp) / 'candidate.json'
                w.save(path, body)
                with patch.object(w, 'aws', return_value={'taskDefinition': {'taskDefinitionArn': ARN}}) as call:
                    self.assertEqual(w.register('test', path), ARN)
                sent = w.json.loads(Path(call.call_args.args[4].removeprefix('file://')).read_text())
                expected = copy.deepcopy(body)
                if not tags:
                    del expected['tags']
                self.assertEqual(sent, expected)
                self.assertEqual(w.json.loads(path.read_text()), body)

    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root=Path(self.tmp.name)
        self.root_patch=patch.object(w,'ROOT',self.root)
        self.root_patch.start()
        self.addCleanup(self.root_patch.stop)

    def prepare(self, body=None):
        with patch.object(w,'image_exists'), patch.object(w,'service',return_value=copy.deepcopy(S)), patch.object(w,'task_definition',return_value=copy.deepcopy(body or B)), patch.object(w,'running_digest',return_value=D), patch.object(w,'healthy'):
            return Path(w.prepare('test-profile',E)['plan_dir'])

    def mocks(self):
        from contextlib import ExitStack
        stack=ExitStack()
        for name,value in [('ci_paused',None),('service',copy.deepcopy(S)),('task_definition',copy.deepcopy(B)),('running_digest',D),('image_exists',None),('healthy',None)]:
            stack.enter_context(patch.object(w,name,return_value=value))
        return stack

    def test_prepare_preserves_settings_tags_and_pins_rollback(self):
        folder=self.prepare()
        candidate=w.json.loads((folder/'candidate.json').read_text())
        rollback=w.json.loads((folder/'rollback.json').read_text())
        self.assertEqual(candidate,w.with_image(B,E))
        self.assertEqual(rollback,w.with_image(B,D))
        self.assertEqual((folder/'candidate.json').stat().st_mode & 0o777,0o600)

    def test_review_never_calls_aws(self):
        folder=self.prepare()
        with patch.object(w,'aws',side_effect=AssertionError('No AWS allowed')):
            self.assertEqual(w.apply('test',folder,False,'',900)['status'],'review_only')
            self.assertEqual(w.apply('test',folder,False,'',900,True)['operation'],'rollback')

    def test_tampered_plan_stops(self):
        folder=self.prepare()
        (folder/'candidate.json').write_text('{}')
        with self.assertRaises(w.Stop):
            w.load_plan(folder)

    def test_explicit_confirmation_required(self):
        folder=self.prepare()
        with patch.object(w,'aws',side_effect=AssertionError('No AWS allowed')):
            with self.assertRaises(w.Stop):
                w.apply('test',folder,True,'',900)
            with self.assertRaises(w.Stop):
                w.apply('healthassistant-audit',folder,True,w.SERVICE,900)

    def test_active_ci_blocks_before_registration(self):
        folder=self.prepare()
        with patch.object(w,'ci_paused',side_effect=w.Stop('CI running')), patch.object(w,'register') as register:
            with self.assertRaises(w.Stop):
                w.apply('test',folder,True,w.SERVICE,900)
            register.assert_not_called()

    def test_drift_blocks_before_registration(self):
        folder=self.prepare()
        drift=copy.deepcopy(S); drift['desiredCount']=2
        with self.mocks(), patch.object(w,'service',return_value=drift), patch.object(w,'register') as register:
            with self.assertRaises(w.Stop):
                w.apply('test',folder,True,w.SERVICE,900)
            register.assert_not_called()

    def test_failed_deploy_retains_journal_and_manual_rollback(self):
        folder=self.prepare()
        newarn=ARN.rsplit(':',1)[0]+':16'
        with self.mocks(), patch.object(w,'register',return_value=newarn), patch.object(w,'aws',return_value={}) as calls, patch.object(w,'wait_target',side_effect=w.Stop('health failed')):
            with self.assertRaises(w.Stop):
                w.apply('test',folder,True,w.SERVICE,900)
            self.assertEqual(calls.call_count,1)
        journal=w.json.loads((folder/'execution.json').read_text())
        self.assertEqual(journal['candidate_arn'],newarn)
        self.assertEqual(journal['status'],'deploy_failed')
        self.assertNotIn('rollback_arn',journal)
        deployed=copy.deepcopy(S); deployed['taskDefinition']=newarn
        with patch.object(w,'ci_paused'), patch.object(w,'service',return_value=deployed), patch.object(w,'image_exists'), patch.object(w,'register',return_value=ARN.rsplit(':',1)[0]+':17'), patch.object(w,'aws',return_value={}), patch.object(w,'wait_target') as waiter:
            result=w.apply('test',folder,True,w.SERVICE,900,True)
            self.assertEqual(result['status'],'rollback_verified')
            self.assertEqual(waiter.call_args.args[2],D)

    def test_unrelated_version_blocks_rollback(self):
        folder=self.prepare()
        w.save(folder/'execution.json',{'service_update_attempted':True,'candidate_arn':'candidate'})
        changed=copy.deepcopy(S); changed['taskDefinition']='someone-else'
        with patch.object(w,'ci_paused'), patch.object(w,'service',return_value=changed), patch.object(w,'register') as register:
            with self.assertRaises(w.Stop):
                w.apply('test',folder,True,w.SERVICE,900,True)
            register.assert_not_called()

    def test_identical_pinned_settings_skip_registration(self):
        pinned=w.with_image(B,E)
        with patch.object(w,'image_exists'), patch.object(w,'service',return_value=copy.deepcopy(S)), patch.object(w,'task_definition',return_value=pinned), patch.object(w,'running_digest',return_value=E), patch.object(w,'healthy'):
            folder=Path(w.prepare('test',E)['plan_dir'])
            with patch.object(w,'ci_paused'), patch.object(w,'register') as register:
                result=w.apply('test',folder,True,w.SERVICE,900)
                self.assertEqual(result['status'],'unchanged')
                register.assert_not_called()

    def test_wait_rejects_other_version(self):
        with patch.object(w,'service',return_value=copy.deepcopy(S)):
            with self.assertRaises(w.Stop):
                w.wait_target('test','unexpected',D,1)

    def test_auto_rollback_restores_previous_version_on_failure(self):
        folder=self.prepare()
        newarn=ARN.rsplit(':',1)[0]+':16'
        rbarn=ARN.rsplit(':',1)[0]+':17'
        deployed=copy.deepcopy(S); deployed['taskDefinition']=newarn
        with patch.object(w,'ci_paused'), \
             patch.object(w,'service',side_effect=[copy.deepcopy(S),copy.deepcopy(S),deployed,deployed]), \
             patch.object(w,'image_exists'), \
             patch.object(w,'register',side_effect=[newarn,rbarn]), \
             patch.object(w,'aws',return_value={}) as calls, \
             patch.object(w,'wait_target',side_effect=[w.Stop('actuator DOWN'),None]) as waiter:
            with self.assertRaises(w.Stop) as ctx:
                w.apply('test',folder,True,w.SERVICE,900,rollback=False,auto_rollback=True)
            self.assertIn('auto_rollback=rollback_verified',str(ctx.exception))
            self.assertEqual(calls.call_count,2)
            self.assertEqual(waiter.call_count,2)
            self.assertEqual(waiter.call_args_list[1].args[2],D)
        journal=w.json.loads((folder/'execution.json').read_text())
        self.assertTrue(journal['auto_rolled_back'])
        self.assertEqual(journal['status'],'rollback_verified')

    def test_healthy_verifies_both_health_check_and_actuator(self):
        class FakeResp:
            def __init__(self,payload):
                self.status=200
                self._payload=payload
            def read(self,n): return self._payload
            def __enter__(self): return self
            def __exit__(self,*args): return False
        class FakeOpener:
            def __init__(self,payloads): self.payloads=iter(payloads); self.urls=[]
            def open(self,url,timeout=15): self.urls.append(url); return FakeResp(next(self.payloads))
        good=FakeOpener([b'{"status":"UP"}',b'{"status":"UP"}'])
        with patch.object(w.urllib.request,'build_opener',return_value=good):
            w.healthy()
        self.assertEqual(good.urls,[w.URL,w.ACTUATOR_URL])
        bad=FakeOpener([b'{"status":"UP"}',b'{"status":"DOWN"}'])
        with patch.object(w.urllib.request,'build_opener',return_value=bad), self.assertRaises(w.Stop):
            w.healthy()

if __name__=='__main__':
    unittest.main(verbosity=2)
