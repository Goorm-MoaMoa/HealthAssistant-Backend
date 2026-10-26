# Ansible ECS deployment

Build creates `deployment-image.json` containing the unique build image digest and source commit. A separate CodeBuild project (`HealthAssistant-Backend-Ansible`) runs `deploy/buildspec-ansible.yml` with SourceArtifact as primary and BuildArtifact as secondary input.

Required action environment variables:
- PIPELINE_EXECUTION_ID: `#{codepipeline.PipelineExecutionId}`
- SOURCE_COMMIT: `#{SourceVariables.CommitId}`

Use a QUEUED pipeline, CodeBuild concurrent build limit 1, and exactly one Deploy action named AnsibleDeploy. Replace the old ECS action rather than running both. The integration configuration includes a manual approval before Deploy. Remove the old stage's native automatic rollback; failure requires state inspection and manual recovery.

The runner verifies the current pipeline action/build identity and source commit, then preserves task settings, tags and the old image digest. It checkpoints private records to `s3://healthassistant-deployment-records-jaehyeon-ansible/backend-test/` before each mutation. Do not put those records in Git or public logs. Summary output contains the record location. Failed record persistence aborts deployment. A timeout after a request may still mean AWS changed: inspect the service and journal before retrying.

This entry point is for the configured pipeline only. It uses the CodeBuild service role, not developer SSO credentials. CLI `ecs_workflow.py` retains a default read-only profile for local use. It supports one backend container, rolling deployment, unchanged infrastructure and desired count. No automatic database migration, data recovery or application rollback occurs.

For manual rollback, pause Deploy, resolve running/queued pipeline executions, securely download the specific plan files and execution.json from S3 into `~/ansible-practice/deployment-runs/<plan>`, and use the previously verified local rollback playbook with the approved deployment profile. Records contain sensitive task configuration. Current service ownership and unchanged infrastructure are checked before rollback. Do not bypass those checks or blindly retry a failed pipeline.

Offline validation (Python 3.12+ on Linux):

```sh
cd deploy/ansible
python3 -m unittest -q test_workflow test_ci
ansible-playbook -i localhost, pipeline.yml --syntax-check
```

The existing image build still skips Gradle tests. Deployment health checks do not replace functional tests. The code has passed mocked tests; the CodePipeline/CodeBuild integration still needs live validation, including storage and failure recovery. External manual deployments are not prevented by pipeline serialization.
