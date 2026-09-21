"""SQS consumer. AWS credentials come from the SDK chain (ECS task role in production)."""
import json
import logging
import os
import signal
import threading
from urllib.error import HTTPError
from urllib.parse import urlparse
from urllib.request import Request, build_opener, HTTPRedirectHandler
from uuid import UUID

from analyzer import analyze_health_data

LOG = logging.getLogger("analysis-worker")


class BackendError(Exception):
    def __init__(self, status):
        self.status = status
        super().__init__(f"Backend status {status}")


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Backend:
    def __init__(self, base_url, secret):
        parsed = urlparse(base_url)
        if parsed.scheme != "https" and not (parsed.scheme == "http" and parsed.hostname in ("localhost", "127.0.0.1")):
            raise ValueError("Backend must use HTTPS (HTTP allowed only for local tests)")
        if not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment:
            raise ValueError("Invalid backend URL")
        if len(secret) < 32:
            raise ValueError("ANALYSIS_WORKER_SECRET must have at least 32 characters")
        self.base_url = base_url.rstrip("/")
        self.secret = secret
        self.opener = build_opener(NoRedirect())

    def post(self, job_id, action, body):
        req = Request(f"{self.base_url}/internal/analysis/jobs/{job_id}/{action}",
                      data=json.dumps(body).encode(), method="POST",
                      headers={"Content-Type": "application/json", "X-Worker-Secret": self.secret})
        try:
            with self.opener.open(req, timeout=15) as response:
                return json.load(response)
        except HTTPError as exc:
            raise BackendError(exc.code) from None


def handle_message(sqs, queue_url, backend, message, analyze=analyze_health_data):
    """Do not delete on failure, BUSY or STALE. SQS redrive policy handles exhausted retries."""
    envelope = json.loads(message["Body"])
    if envelope.get("schemaVersion") != 1 or envelope.get("trigger") != "MANUAL_REQUEST":
        raise ValueError("Unsupported analysis message")
    job_id = str(UUID(envelope["jobId"]))
    claim = backend.post(job_id, "claim", {})
    outcome = claim["outcome"]
    if outcome == "BUSY":
        return
    if outcome == "CLAIMED":
        # Use the authoritative immutable snapshot returned by the backend.
        event = claim["event"]
        if str(UUID(event["jobId"])) != job_id or event["schemaVersion"] != 1:
            raise ValueError("Invalid claimed job")
        result = analyze(event["input"])
        result["targetDate"] = event["targetDate"]
        outcome = backend.post(job_id, "complete", {
            "leaseToken": claim["leaseToken"], "result": result,
        })["outcome"]
    if outcome in ("DONE", "GONE"):
        sqs.delete_message(QueueUrl=queue_url, ReceiptHandle=message["ReceiptHandle"])
        LOG.info("Acknowledged job=%s outcome=%s", job_id, outcome)
    elif outcome != "STALE":
        raise ValueError("Unexpected backend outcome")


def main():
    import boto3
    from botocore.config import Config

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    queue_url = os.environ["ANALYSIS_OUTBOX_QUEUE_URL"]
    backend = Backend(os.environ["ANALYSIS_WORKER_BACKEND_URL"], os.environ["ANALYSIS_WORKER_SECRET"])
    sqs = boto3.client("sqs", region_name=os.environ.get("ANALYSIS_OUTBOX_REGION", "ap-northeast-2"),
                       config=Config(connect_timeout=5, read_timeout=25,
                                     retries={"mode": "standard", "max_attempts": 2}))
    stop = threading.Event()
    for sig in (signal.SIGINT, signal.SIGTERM):
        signal.signal(sig, lambda *_: stop.set())
    while not stop.is_set():
        try:
            response = sqs.receive_message(QueueUrl=queue_url, MaxNumberOfMessages=1,
                                           WaitTimeSeconds=20, VisibilityTimeout=300)
            for message in response.get("Messages", []):
                if stop.is_set():
                    break
                handle_message(sqs, queue_url, backend, message)
        except BackendError as exc:
            LOG.error("Backend request failed status=%s", exc.status)
            if exc.status in (401, 403):
                raise SystemExit("Worker authentication failed; check secret configuration") from None
            stop.wait(5)
        except Exception as exc:
            # Never log message bodies, secrets, health inputs, or raw SDK/HTTP error details.
            LOG.error("Message retained for retry error_type=%s", type(exc).__name__)
            stop.wait(5)


if __name__ == "__main__":
    main()
