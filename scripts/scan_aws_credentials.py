"""Scan the current source tree for AWS credential patterns without logging values.
Exit 0: clean; 1: findings; 2: scan error. Does not scan Git history.
"""
import argparse
import os
import re
from pathlib import Path

KEY = re.compile(rb"(?<![A-Z0-9])(?:AKIA|ASIA)[A-Z0-9]{16}(?![A-Z0-9])")
SECRET = re.compile(rb"(?i)(?:aws[._-]secret(?:[._-]access)?[._-]key|secretAccessKey)[\"']?\s*[:=]\s*[\"']?([A-Za-z0-9/+=]{40})(?![A-Za-z0-9/+=])")
EXCLUDED = {'.git', '.gradle', 'node_modules', '.venv', 'venv', '__pycache__'}

def scan(root):
    findings = []
    count = 0
    def fail(error):
        raise error

    for directory, dirs, files in os.walk(root, onerror=fail, followlinks=False):
        base = Path(directory)
        # Prune caches before traversal; only root build/ is generated Gradle output.
        for name in list(dirs):
            path = base / name
            if name in EXCLUDED or (base == root and name == 'build'):
                dirs.remove(name)
            elif path.is_symlink():
                raise OSError('Symbolic links require review')
        for name in sorted(files):
            path = base / name
            relative = path.relative_to(root)
            if path.is_symlink():
                raise OSError('Symbolic links require review')
            inspect_file(path, relative, findings)
            count += 1
    return count, findings


def inspect_file(path, relative, findings):
        if path.stat().st_size > 10 * 1024 * 1024:
            raise OSError('Oversized source requires review')
        data = path.read_bytes()
        if data.startswith((b'\xff\xfe', b'\xfe\xff')):
            try:
                data = data.decode('utf-16').encode('utf-8')
            except UnicodeError as error:
                raise OSError('Invalid UTF-16 source') from error
        for rule, pattern in [('aws-key-id', KEY), ('aws-secret-literal', SECRET)]:
            for match in pattern.finditer(data):
                line = data[:match.start()].count(b'\n') + 1
                findings.append((str(relative), line, rule))

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--root', type=Path, default=Path('.'))
    args = parser.parse_args()
    try:
        if not args.root.is_dir():
            raise OSError('Invalid scan root')
        count, findings = scan(args.root)
    except OSError:
        print('SECURITY SCAN ERROR: source could not be fully inspected; blocking build.')
        return 2
    for path, line, rule in findings:
        print(f'BLOCKED: {path}:{line} [{rule}] value redacted')
    print(f'SECURITY SCAN: files={count}, findings={len(findings)}')
    return 1 if findings else 0

if __name__ == '__main__':
    raise SystemExit(main())
