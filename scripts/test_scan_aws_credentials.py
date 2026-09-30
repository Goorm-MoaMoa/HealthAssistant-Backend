import importlib.util
from unittest import mock
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

SCRIPT = Path(__file__).with_name('scan_aws_credentials.py')

class ScanTests(unittest.TestCase):
    def run_scan(self, content, name='application.properties'):
        with tempfile.TemporaryDirectory() as directory:
            (Path(directory) / name).write_bytes(content)
            return subprocess.run([sys.executable, str(SCRIPT), '--root', directory], capture_output=True, text=True)

    def test_key_without_secret_is_blocked_and_redacted(self):
        for prefix in ['AK' + 'IA', 'AS' + 'IA']:
            key = prefix + 'Z' * 16
            result = self.run_scan(key.encode())
            self.assertEqual(result.returncode, 1)
            self.assertNotIn(key, result.stdout)

    def test_secret_without_id_is_blocked_and_redacted(self):
        secret = 'aB1/' * 10
        result = self.run_scan(('aws.secret.key=' + secret).encode())
        self.assertEqual(result.returncode, 1)
        self.assertNotIn(secret, result.stdout)

    def test_environment_references_pass(self):
        result = self.run_scan(b'aws.access.key=${AWS_ACCESS_KEY}\naws.secret.key=${AWS_SECRET_KEY}\n')
        self.assertEqual(result.returncode, 0)

    def test_binary_content_is_not_silently_skipped(self):
        result = self.run_scan(b'\x00' + ('AK' + 'IA' + 'Z' * 16).encode())
        self.assertEqual(result.returncode, 1)

    def test_missing_root_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            result = subprocess.run([sys.executable, str(SCRIPT), '--root', str(Path(directory)/'missing')], capture_output=True)
            self.assertEqual(result.returncode, 2)

    def test_secret_assignment_formats(self):
        secret = 'aB1/' * 10
        for name in ['AWS_SECRET_ACCESS_KEY', 'AWS_SECRET_KEY', 'aws.secret.key', 'secretAccessKey']:
            result = self.run_scan(('"' + name + '": "' + secret + '"').encode())
            self.assertEqual(result.returncode, 1, name)
            self.assertNotIn(secret, result.stdout)

    def test_utf16_key_is_detected(self):
        result = self.run_scan(('AK' + 'IA' + 'Z' * 16).encode('utf-16'))
        self.assertEqual(result.returncode, 1)

    def test_generated_output_excluded_but_nested_source_build_scanned(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name in ['build', 'src/build']:
                (root/name).mkdir(parents=True)
                (root/name/'key.txt').write_text('AK' + 'IA' + 'Z' * 16)
            result = subprocess.run([sys.executable, str(SCRIPT), '--root', directory], capture_output=True, text=True)
            self.assertEqual(result.returncode, 1)
            self.assertIn('findings=1', result.stdout)
            self.assertIn('src', result.stdout)

    def test_oversized_source_blocks(self):
        result = self.run_scan(b'x' * (10 * 1024 * 1024 + 1))
        self.assertEqual(result.returncode, 2)

    def test_file_read_error_propagates(self):
        spec = importlib.util.spec_from_file_location('scanner', SCRIPT)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root/'source').write_text('safe')
            with mock.patch.object(Path, 'read_bytes', side_effect=PermissionError):
                with self.assertRaises(OSError):
                    module.scan(root)

    def test_directory_error_propagates(self):
        spec = importlib.util.spec_from_file_location('scanner', SCRIPT)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        def broken_walk(root, onerror, followlinks):
            onerror(PermissionError('unreadable'))
            return iter(())
        with mock.patch.object(module.os, 'walk', side_effect=broken_walk):
            with self.assertRaises(OSError):
                module.scan(Path('.'))

if __name__ == '__main__':
    unittest.main()
