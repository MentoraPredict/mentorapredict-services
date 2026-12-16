import importlib.util
import json
import shlex
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
SPEC = importlib.util.spec_from_file_location("flows", ROOT / "infra/local/n8n/flows.py")
flows = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(flows)


def declared(command: str) -> tuple[str, dict]:
    words = shlex.split(command)
    return words[words.index("--name") + 1], json.loads(words[words.index("--arguments") + 1])


class BrokerQueuesTest(unittest.TestCase):
    def test_every_flow_gets_its_queue_its_retry_and_the_dead_letter_queue(self):
        queues = dict(declared(command) for command in flows.declarations())
        self.assertEqual({"q.itg.avisar-invitacion", "q.itg.avisar-invitacion.retry.1m",
                          "q.itg.enviar-mensaje", "q.itg.enviar-mensaje.retry.1m", "q.itg.dlq"},
                         set(queues))
        # identity-service declares nothing else: an extra argument would be refused.
        self.assertEqual({}, queues["q.itg.avisar-invitacion"])
        self.assertEqual("q.itg.avisar-invitacion",
                         queues["q.itg.avisar-invitacion.retry.1m"]["x-dead-letter-routing-key"])

    def test_the_password_stays_in_the_broker(self):
        line = flows.in_broker(flows.declarations())
        words = shlex.split(line)
        # The host does not expand the variables: the shell of the container does.
        self.assertIn('-p "$RABBITMQ_DEFAULT_PASS"', words[-1])
        self.assertIn("sh", words)

    def test_the_simulated_notice_names_no_person(self):
        words = shlex.split(flows.simulated_notice()[0])
        notice = json.loads(words[words.index("--payload") + 1])
        self.assertEqual({"type", "eventId", "institutionId", "occurredAt"}, set(notice))


if __name__ == "__main__":
    unittest.main()
