import json
import unittest
from types import SimpleNamespace
from unittest.mock import Mock, patch
from uuid import uuid4

from worker import deliver


class DeliveryTest(unittest.TestCase):
    def setUp(self):
        self.channel = Mock()
        self.event = dict(eventId=str(uuid4()), reportId=str(uuid4()), correlationId=str(uuid4()),
                          eventType="embedding.requested", schemaVersion=1, attempt=1,
                          reportVersion=0, createdAt="2026-12-24T00:00:00Z", payload={})

    def send(self):
        deliver(self.channel, SimpleNamespace(delivery_tag=7), None, json.dumps(self.event))

    def test_unknown_schema_dead_letters(self):
        self.event["schemaVersion"] = 2
        self.send()
        self.channel.basic_reject.assert_called_once_with(7, requeue=False)

    @patch("worker.compute", return_value={"failure": "STORAGE"})
    def test_lost_confirm_keeps_delivery_unacked(self, compute):
        self.channel.basic_publish.side_effect = OSError()
        with self.assertRaises(OSError):
            self.send()
        self.channel.basic_ack.assert_not_called()

    @patch("worker.compute", return_value={"failure": "INFERENCE"})
    def test_confirm_before_ack(self, compute):
        self.send()
        self.assertEqual([c[0] for c in self.channel.method_calls], ["basic_publish", "basic_ack"])
