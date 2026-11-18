import io
import json
import os
import sys
import unittest
import urllib.error
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import lambda_function as fn


class _FakeResponse:
    def __init__(self, body: str):
        self._body = body.encode("utf-8")

    def read(self):
        return self._body

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False


class CheckDeleteCognitoTests(unittest.TestCase):
    VALID_SECRET = "0123456789abcdef0123456789abcdef"

    def test_admin_delete_with_masked_username_uses_sub_and_sends_secret_header(self):
        event = {
            "detail": {
                "eventName": "AdminDeleteUser",
                "requestParameters": {"username": "HIDDEN_DUE_TO_SECURITY_REASONS"},
                "additionalEventData": {"sub": "11111111-2222-3333-4444-555555555555"},
            }
        }
        captured = {}

        def fake_urlopen(req, timeout=None):
            captured["url"] = req.full_url
            captured["headers"] = {k.lower(): v for k, v in req.header_items()}
            captured["body"] = json.loads(req.data.decode("utf-8"))
            captured["timeout"] = timeout
            return _FakeResponse('{"status":200,"message":"deleted"}')

        with patch.dict(os.environ, {"COGNITO_SYNC_SECRET": self.VALID_SECRET}), patch.object(
            fn.urllib.request, "urlopen", side_effect=fake_urlopen
        ):
            res = fn.lambda_handler(event, None)

        self.assertEqual(res["statusCode"], 200)
        self.assertEqual(captured["url"], fn.DEFAULT_BACKEND_URL)
        self.assertEqual(captured["headers"]["x-cognito-sync-secret"], self.VALID_SECRET)
        self.assertEqual(
            captured["body"],
            {
                "username": "11111111-2222-3333-4444-555555555555",
                "eventName": "AdminDeleteUser",
            },
        )
        self.assertEqual(captured["timeout"], 10)

    def test_self_delete_user_extracts_sub_from_resource_arn_when_request_params_null(self):
        event = {
            "detail": {
                "eventName": "DeleteUser",
                "requestParameters": None,
                "additionalEventData": None,
                "resources": [
                    {
                        "ARN": "arn:aws:cognito-idp:ap-northeast-2:123456789012:userpool/ap-northeast-2_pool/user/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
                    }
                ],
            }
        }
        captured = {}

        def fake_urlopen(req, timeout=None):
            captured["body"] = json.loads(req.data.decode("utf-8"))
            return _FakeResponse('{"status":200}')

        with patch.dict(
            os.environ,
            {
                "COGNITO_SYNC_SECRET": self.VALID_SECRET,
                "BACKEND_URL": "https://example.test/api/public/cognito-sync",
            },
        ), patch.object(fn.urllib.request, "urlopen", side_effect=fake_urlopen):
            res = fn.lambda_handler(event, None)

        self.assertEqual(res["statusCode"], 200)
        self.assertEqual(
            captured["body"],
            {
                "username": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
                "eventName": "DeleteUser",
            },
        )

    def test_missing_or_short_secret_raises_runtime_error_without_http_call(self):
        event = {
            "detail": {
                "eventName": "AdminDeleteUser",
                "requestParameters": {"username": "victim@example.test"},
            }
        }
        with patch.dict(os.environ, {"COGNITO_SYNC_SECRET": "too-short"}), patch.object(
            fn.urllib.request, "urlopen"
        ) as mock_open:
            with self.assertRaises(RuntimeError):
                fn.lambda_handler(event, None)
            mock_open.assert_not_called()

    def test_unsupported_event_is_ignored_without_http_call(self):
        event = {
            "detail": {
                "eventName": "AdminCreateUser",
                "requestParameters": {"username": "user@example.test"},
            }
        }
        with patch.object(fn.urllib.request, "urlopen") as mock_open:
            res = fn.lambda_handler(event, None)
        self.assertEqual(res["statusCode"], 200)
        self.assertIn("Ignored", res["body"])
        mock_open.assert_not_called()

    def test_http_error_propagates_for_eventbridge_retry(self):
        event = {
            "detail": {
                "eventName": "AdminDisableUser",
                "requestParameters": {"username": "victim@example.test"},
            }
        }
        err = urllib.error.HTTPError(
            url=fn.DEFAULT_BACKEND_URL,
            code=409,
            msg="Conflict",
            hdrs=None,
            fp=io.BytesIO(b'{"status":409,"error":"CONFLICT"}'),
        )
        with patch.dict(os.environ, {"COGNITO_SYNC_SECRET": self.VALID_SECRET}), patch.object(
            fn.urllib.request, "urlopen", side_effect=err
        ):
            with self.assertRaises(urllib.error.HTTPError):
                fn.lambda_handler(event, None)


if __name__ == "__main__":
    unittest.main()
