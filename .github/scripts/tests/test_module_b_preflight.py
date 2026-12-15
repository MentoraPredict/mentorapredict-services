"""Validate Module B prerequisites without contacting AWS or starting a deployment."""
import base64
import copy
import importlib.util
from pathlib import Path
import unittest
import uuid

spec = importlib.util.spec_from_file_location("module_b_preflight", Path(__file__).parents[1] / "module_b_preflight.py")
preflight = importlib.util.module_from_spec(spec)
spec.loader.exec_module(preflight)


class PreflightTest(unittest.TestCase):
    def setUp(self):
        secret = "arn:aws:secretsmanager:us-east-1:123456789012:secret:"
        role = "arn:aws:iam::123456789012:role/"
        self.config = {
            "service_secret_arns": {"PEO": {"runtime": secret + "p1", "migration": secret + "p2"},
                                    "ACA": {"runtime": secret + "a1", "migration": secret + "a2"}},
            "master_secret_arn": secret + "master", "crypto_secret_arn": secret + "crypto",
            "task_role_arns": {"PEO": role + "pt", "ACA": role + "at"},
            "execution_role_arns": {"PEO": role + "pe", "ACA": role + "ae"},
            "image_digests": {"PEO": "sha256:" + "a" * 64, "ACA": "sha256:" + "b" * 64},
            "database_host": "db.example.internal", "oidc_issuer_uri": "https://issuer.example",
            "oidc_jwk_set_uri": "https://issuer.example/jwks", "oidc_audience": "mentora",
            "https_egress_cidr": "10.0.0.0/16",
        }
        self.authority = {"write_enabled": True, "active_id": "test", "active_version": 1,
                          "epoch": str(uuid.uuid4()), "max_encryptions": 100,
                          "keys": {"test:1": base64.b64encode(bytes(32)).decode()}}

    def test_accepts_complete_synthetic_configuration(self):
        self.assertIsNone(preflight.validate(self.config, self.authority))

    def test_shared_lab_role_requires_explicit_account_and_exact_role(self):
        config = copy.deepcopy(self.config)
        role = "arn:aws:iam::123456789012:role/LabRole"
        config["task_role_arns"] = {"PEO": role, "ACA": role}
        config["execution_role_arns"] = {"PEO": role, "ACA": role}
        with self.assertRaises(preflight.PreflightError):
            preflight.validate(config, self.authority)
        preflight.validate(config, self.authority, lab_account="123456789012")
        with self.assertRaises(preflight.PreflightError):
            preflight.validate(config, self.authority, lab_account="111111111111")
        config["task_role_arns"]["ACA"] = role.replace("LabRole", "other")
        with self.assertRaises(preflight.PreflightError):
            preflight.validate(config, self.authority, lab_account="123456789012")

    def test_config_and_authority_are_validated_independently(self):
        self.assertIsNone(preflight.validate_config(self.config))
        self.assertIsNone(preflight.validate_authority(self.authority))
        disabled = copy.deepcopy(self.authority)
        disabled["write_enabled"] = False
        with self.assertRaises(preflight.PreflightError):
            preflight.validate_authority(disabled)
        with self.assertRaises(preflight.PreflightError):
            preflight.validate(self.config, disabled)
        invalid = copy.deepcopy(self.config)
        invalid["image_digests"]["PEO"] = "latest"
        with self.assertRaises(preflight.PreflightError):
            preflight.validate_config(invalid)
        with self.assertRaises(preflight.PreflightError):
            preflight.validate(invalid, self.authority)

    def test_rejects_unsafe_configuration(self):
        for field, value in (("database_host", "127.0.0.1"), ("database_host", "127.0.0.10"), ("oidc_jwk_set_uri", "http://x"),
                             ("https_egress_cidr", "0.0.0.0/0"), ("oidc_audience", "")):
            with self.subTest(field=field):
                config = copy.deepcopy(self.config)
                config[field] = value
                with self.assertRaises(preflight.PreflightError):
                    preflight.validate(config, self.authority)

    def test_rejects_shared_roles_and_secrets_and_mutable_image(self):
        for mutation in (lambda c: c["task_role_arns"].update(ACA=c["task_role_arns"]["PEO"]),
                         lambda c: c.update(crypto_secret_arn=c["master_secret_arn"]),
                         lambda c: c["image_digests"].update(PEO="latest")):
            config = copy.deepcopy(self.config)
            mutation(config)
            with self.assertRaises(preflight.PreflightError):
                preflight.validate(config, self.authority)

    def test_rejects_disabled_invalid_and_missing_authority(self):
        for field, value in (("write_enabled", False), ("epoch", "bad"),
                             ("active_version", True), ("max_encryptions", 1000001), ("keys", {})):
            with self.subTest(field=field):
                authority = copy.deepcopy(self.authority)
                authority[field] = value
                with self.assertRaises(preflight.PreflightError):
                    preflight.validate(self.config, authority)


if __name__ == "__main__":
    unittest.main()
