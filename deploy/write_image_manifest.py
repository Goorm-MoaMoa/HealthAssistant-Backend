"""Publish the exact image identity produced by this build, never resolve latest."""
import json
import os
import re
import subprocess
from pathlib import Path

def main():
    commit = os.environ['CODEBUILD_RESOLVED_SOURCE_VERSION']
    if not re.fullmatch(r'[0-9a-f]{40}', commit):
        raise SystemExit('Expected a full Git commit SHA')
    tag = os.environ['DEPLOY_IMAGE_TAG']
    p = subprocess.run(['aws','ecr','describe-images','--repository-name','healthassistant-backend',
        '--image-ids','imageTag='+tag,'--region','ap-northeast-2','--output','json','--no-cli-pager'],
        capture_output=True,text=True,check=True,timeout=60)
    images = json.loads(p.stdout)['imageDetails']
    if len(images) != 1 or not re.fullmatch(r'sha256:[0-9a-f]{64}', images[0]['imageDigest']):
        raise SystemExit('Expected exactly one image digest')
    m = {'repository':os.environ['REPOSITORY_URI'], 'digest':images[0]['imageDigest'],
         'commit':commit, 'build':os.environ['CODEBUILD_BUILD_ID'], 'tag':tag}
    Path('deployment-image.json').write_text(json.dumps(m,indent=2)+'\n')
    # Keep the old ECS action usable during the controlled transition.
    Path('imagedefinitions.json').write_text(json.dumps([{'name':'backend','imageUri':m['repository']+'@'+m['digest']}]))

if __name__ == '__main__':
    main()
