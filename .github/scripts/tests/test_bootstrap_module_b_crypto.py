import contextlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest import mock

spec = importlib.util.spec_from_file_location("bootstrap_b", Path(__file__).parents[1] / "bootstrap-module-b-crypto.py")
bootstrap = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bootstrap)


class BootstrapCryptoTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.cloud = mock.Mock()
        self.cloud.settings = bootstrap.deploy.layers.Settings("qa", "111111111111", "us-east-1", "x", "y")
        self.cloud.work = Path(self.temp.name)
        self.cloud.hide.side_effect = lambda value: value
        self.cloud.read_secret.return_value = json.dumps({"password": "synthetic-password"})
        self.arn = "arn:aws:secretsmanager:us-east-1:111111111111:secret:test-abcdef"
        self.calls = []
        def command(args, what, stdin=None, env=None):
            self.calls.append((what, stdin, args))
            if what == "Flyway V5 check":
                return "1"
            if what == "Module B authority operation":
                return json.dumps({"ARN": self.arn})
            return ""
        self.cloud.command.side_effect = command
        self.patches = [mock.patch.object(bootstrap.deploy, "WINDOWS", False),
                        mock.patch.object(bootstrap.deploy, "tunnel", return_value=contextlib.nullcontext()),
                        mock.patch.object(bootstrap.deploy, "verify_module_b_tls")]
        for patch in self.patches:
            patch.start()
            self.addCleanup(patch.stop)

    def initialize(self, **kwargs):
        return bootstrap.initialize(self.cloud, "db.example.org", "i-123", self.arn,
                                    "qa/new-authority", 500, **kwargs)

    def test_new_secret_disabled_until_counter_is_committed(self):
        self.assertEqual(self.arn, self.initialize(writers_stopped=True, new_installation=True))
        self.assertEqual(["Flyway V5 check", "Module B authority operation",
                          "Initialize fresh cryptographic counter", "Module B authority operation"],
                         [call[0] for call in self.calls])
        first, last = json.loads(self.calls[1][1]), json.loads(self.calls[3][1])
        pending, active = json.loads(first["SecretString"]), json.loads(last["SecretString"])
        self.assertFalse(pending.pop("write_enabled"))
        self.assertTrue(active.pop("write_enabled"))
        self.assertEqual(pending, active)
        self.assertIn("IF EXISTS (SELECT 1 FROM public.peo_clave_uso)", self.calls[2][1])
        self.assertIn("COMMIT", self.calls[2][1])
        self.assertNotIn(pending["keys"][pending["active_id"] + ":1"], str(self.calls[1][2]))

    def test_no_creation_without_attestations_or_v5(self):
        for flags in ({"writers_stopped": False, "new_installation": True},
                      {"writers_stopped": True, "new_installation": False}):
            with self.assertRaises(bootstrap.deploy.DeployError):
                self.initialize(**flags)
        self.cloud.command.return_value = "0"
        self.cloud.command.side_effect = None
        with self.assertRaises(bootstrap.deploy.DeployError):
            self.initialize(writers_stopped=True, new_installation=True)
        self.assertEqual(1, self.cloud.command.call_count)

    def test_counter_failure_never_activates_authority(self):
        original = self.cloud.command.side_effect
        def fail(args, what, **kwargs):
            if what == "Initialize fresh cryptographic counter":
                raise bootstrap.deploy.DeployError("insert refused")
            return original(args, what, **kwargs)
        self.cloud.command.side_effect = fail
        with self.assertRaises(bootstrap.deploy.DeployError):
            self.initialize(writers_stopped=True, new_installation=True)
        self.assertEqual(1, sum(c[0] == "Module B authority operation" for c in self.calls))

    def test_configured_kms_key_is_used_at_secret_creation(self):
        key = "arn:aws:kms:us-east-1:111111111111:key/test-key"
        self.initialize(writers_stopped=True, new_installation=True, kms_key_arn=key)
        self.assertEqual(key, json.loads(self.calls[1][1])["KmsKeyId"])


if __name__ == "__main__":
    unittest.main()
