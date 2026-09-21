import json
import unittest
from unittest.mock import Mock
from uuid import uuid4
from worker import Backend, BackendError, handle_message


class WorkerTest(unittest.TestCase):
    def setUp(self):
        self.job = str(uuid4())
        self.event = {"schemaVersion": 1, "trigger": "MANUAL_REQUEST", "jobId": self.job,
                      "targetDate": "2026-09-21", "input": {"sleepDurationMinutes": 420}}
        self.message = {"Body": json.dumps(self.event), "ReceiptHandle": "receipt"}
        self.sqs, self.backend, self.analyze = Mock(), Mock(), Mock(return_value={"fatigueScore": 20})
        self.claim = {"outcome": "CLAIMED", "leaseToken": str(uuid4()), "event": self.event}

    def run_message(self):
        handle_message(self.sqs, "queue", self.backend, self.message, self.analyze)

    def test_success_deletes_only_after_completion(self):
        def post(job, action, body):
            self.sqs.delete_message.assert_not_called()
            return self.claim if action == "claim" else {"outcome": "DONE"}
        self.backend.post.side_effect = post
        self.run_message()
        self.sqs.delete_message.assert_called_once_with(QueueUrl="queue", ReceiptHandle="receipt")

    def test_completion_response_lost_then_redelivery_does_not_analyze_again(self):
        self.backend.post.side_effect = [self.claim, TimeoutError(), {"outcome": "DONE"}]
        with self.assertRaises(TimeoutError): self.run_message()
        self.sqs.delete_message.assert_not_called()
        self.run_message()
        self.analyze.assert_called_once()
        self.sqs.delete_message.assert_called_once()

    def test_busy_leaves_message(self):
        self.backend.post.return_value = {"outcome": "BUSY"}
        self.run_message()
        self.analyze.assert_not_called()
        self.sqs.delete_message.assert_not_called()

    def test_expired_lease_leaves_message(self):
        self.backend.post.side_effect = [self.claim, {"outcome": "STALE"}]
        self.run_message()
        self.sqs.delete_message.assert_not_called()

    def test_deleted_user_acknowledged_without_analysis(self):
        self.backend.post.return_value = {"outcome": "GONE"}
        self.run_message()
        self.analyze.assert_not_called()
        self.sqs.delete_message.assert_called_once()

    def test_invalid_message_not_sent_to_backend(self):
        self.message["Body"] = '{"schemaVersion": 2}'
        with self.assertRaises(ValueError): self.run_message()
        self.backend.post.assert_not_called()
        self.sqs.delete_message.assert_not_called()

    def test_analysis_failure_leaves_message(self):
        self.backend.post.return_value = self.claim
        self.analyze.side_effect = RuntimeError()
        with self.assertRaises(RuntimeError): self.run_message()
        self.sqs.delete_message.assert_not_called()

    def test_actual_analyzer_accepts_snapshot(self):
        self.backend.post.side_effect = [self.claim, {"outcome": "DONE"}]
        handle_message(self.sqs, "queue", self.backend, self.message)
        result = self.backend.post.call_args.args[2]["result"]
        self.assertIn("fatigueScore", result)
        self.assertEqual(result["targetDate"], "2026-09-21")

    def test_uses_backend_snapshot_instead_of_mutated_message(self):
        self.message["Body"] = json.dumps({**self.event, "input": {"sleepDurationMinutes": 1}})
        self.backend.post.side_effect = [self.claim, {"outcome": "DONE"}]
        self.run_message()
        self.analyze.assert_called_once_with(self.event["input"])

    def test_secret_and_transport_required(self):
        with self.assertRaises(ValueError): Backend("https://example.test", "")
        with self.assertRaises(ValueError): Backend("http://example.test", "x" * 32)


if __name__ == "__main__": unittest.main()
