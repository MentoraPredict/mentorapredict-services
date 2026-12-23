import importlib.util
import json
import os
import shlex
import subprocess
import unittest
from pathlib import Path
from unittest import mock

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


class LocalBrokerLoginTest(unittest.TestCase):
    def setUp(self):
        flows.broker_login.cache_clear()
        self.addCleanup(flows.broker_login.cache_clear)

    def test_the_variables_of_the_shell_win(self):
        variables = {"RABBITMQ_USER": "someone", "RABBITMQ_PASSWORD": "fixture"}
        with mock.patch.dict(os.environ, variables), mock.patch.object(subprocess, "run") as run:
            self.assertEqual(("someone", "fixture"), flows.broker_login())
        run.assert_not_called()

    def test_without_them_the_container_of_compose_tells(self):
        answer = subprocess.CompletedProcess([], 0, stdout="someone\nfixture\n")
        with (mock.patch.dict(os.environ, clear=True),
              mock.patch.object(subprocess, "run", return_value=answer) as run):
            self.assertEqual(("someone", "fixture"), flows.broker_login())
        self.assertIn("mentora-rabbitmq", run.call_args.args[0])

    def test_without_either_it_stops(self):
        answer = subprocess.CompletedProcess([], 1, stdout="")
        with (mock.patch.dict(os.environ, clear=True),
              mock.patch.object(subprocess, "run", return_value=answer),
              self.assertRaises(SystemExit)):
            flows.broker_login()


if __name__ == "__main__":
    unittest.main()
