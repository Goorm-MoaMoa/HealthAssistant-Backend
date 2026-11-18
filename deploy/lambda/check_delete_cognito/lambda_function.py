import json
import os
from typing import Optional
import urllib.error
import urllib.request

DEFAULT_BACKEND_URL = "https://api.healthassistant.cloud/api/public/cognito-sync"
MIN_SECRET_LENGTH = 32
SUPPORTED_EVENTS = frozenset({
    "AdminDeleteUser",
    "DeleteUser",
    "AdminDisableUser",
    "DisableUser",
})


def extract_target_user(detail: dict) -> Optional[str]:
    """CloudTrail Cognito 이벤트에서 삭제/비활성화 대상 username 또는 sub(UUID)를 추출합니다."""
    request_params = detail.get("requestParameters") or {}
    target_user = request_params.get("username")

    if not target_user or target_user == "HIDDEN_DUE_TO_SECURITY_REASONS":
        additional_data = detail.get("additionalEventData") or {}
        target_user = additional_data.get("sub") or additional_data.get("username")

    if not target_user or target_user == "HIDDEN_DUE_TO_SECURITY_REASONS":
        for res in detail.get("resources") or []:
            arn = res.get("ARN", "")
            if "/user/" in arn:
                target_user = arn.split("/user/")[-1]
                break

    if not target_user or target_user == "HIDDEN_DUE_TO_SECURITY_REASONS":
        return None
    return str(target_user).strip()


def lambda_handler(event, context):
    detail = (event or {}).get("detail") or {}
    event_name = (detail.get("eventName") or "").strip()

    if event_name not in SUPPORTED_EVENTS:
        print(f"[무시] 지원 대상이 아닌 Cognito 이벤트입니다: eventName={event_name}")
        return {"statusCode": 200, "body": f"Ignored unsupported event: {event_name}"}

    target_user = extract_target_user(detail)
    if not target_user:
        print(f"[경고] 대상 계정 식별자(username/sub)를 추출할 수 없어 동기화를 건너뜁니다. eventName={event_name}")
        return {"statusCode": 200, "body": "No valid target username or sub found"}

    sync_secret = os.environ.get("COGNITO_SYNC_SECRET", "")
    if not sync_secret or len(sync_secret) < MIN_SECRET_LENGTH:
        raise RuntimeError(
            f"COGNITO_SYNC_SECRET environment variable must be configured (at least {MIN_SECRET_LENGTH} chars)"
        )

    backend_url = os.environ.get("BACKEND_URL", DEFAULT_BACKEND_URL)
    payload = json.dumps({
        "username": target_user,
        "eventName": event_name,
    }).encode("utf-8")

    req = urllib.request.Request(
        backend_url,
        data=payload,
        headers={
            "Content-Type": "application/json",
            "X-Cognito-Sync-Secret": sync_secret,
        },
        method="POST",
    )

    try:
        with urllib.request.urlopen(req, timeout=10) as response:
            result = response.read().decode("utf-8", errors="replace")
            print(f"[성공] 백엔드 동기화 완료: eventName={event_name}, target={target_user}, response={result}")
            return {
                "statusCode": 200,
                "body": json.dumps(f"Successfully synced {target_user} ({event_name}) with Backend"),
            }
    except urllib.error.HTTPError as http_err:
        err_body = http_err.read().decode("utf-8", errors="replace")
        print(f"[HTTP 에러] status={http_err.code}, eventName={event_name}, target={target_user}, body={err_body}")
        raise
    except Exception as exc:
        print(f"[에러 발생] eventName={event_name}, target={target_user}, error={exc}")
        raise
