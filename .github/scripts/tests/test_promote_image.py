import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("promote_image", Path(__file__).parents[1] / "promote-image.py")
promote_image = importlib.util.module_from_spec(spec)
spec.loader.exec_module(promote_image)

QA, PROD = "111111111111", "222222222222"
DIGEST = "sha256:" + "a" * 64
OTHER = "sha256:" + "b" * 64
ENV = {
    "SOURCE_AWS_ACCOUNT_ID": QA, "SOURCE_AWS_REGION": "us-east-1", "SOURCE_AWS_ACCESS_KEY_ID": "qa-key",
    "SOURCE_AWS_SECRET_ACCESS_KEY": "qa-secret", "SOURCE_AWS_SESSION_TOKEN": "qa-token",
    "AWS_ACCOUNT_ID": PROD, "AWS_REGION": "us-east-1", "AWS_ACCESS_KEY_ID": "prod-key",
    "AWS_SECRET_ACCESS_KEY": "prod-secret", "AWS_SESSION_TOKEN": "prod-token",
}


class FakeRegistries:
    """Each account answers according to the credentials of the call."""

    def __init__(self, production=None):
        self.images = {"qa-key": DIGEST, "prod-key": production}
        self.copies = []

    def __call__(self, args, env=None, stdin=None):
        if args[0] == "skopeo":
            if args[1] == "copy":
                self.copies.append(args[-2:])
                self.images["prod-key"] = DIGEST
            return ""
        command = args[4:]
        if command[:2] == ["sts", "get-caller-identity"]:
            return QA if env["AWS_ACCESS_KEY_ID"] == "qa-key" else PROD
        if command[:2] == ["ecr", "describe-images"]:
            image = self.images[env["AWS_ACCESS_KEY_ID"]]
            if not image:
                raise promote_image.PromotionError("not found")
            return image
        return "password"


class PromoteImageTest(unittest.TestCase):
    def promote(self, registries, tag="sha-0123abc"):
        source = promote_image.Registry(ENV, "SOURCE_", registries)
        target = promote_image.Registry(ENV, "", registries)
        return promote_image.promote(source, target, "identity-service", tag, registries)

    def test_copies_the_tested_digest(self):
        registries = FakeRegistries()
        self.assertEqual(DIGEST, self.promote(registries))
        self.assertEqual([[f"docker://{QA}.dkr.ecr.us-east-1.amazonaws.com/identity-service@{DIGEST}",
                           f"docker://{PROD}.dkr.ecr.us-east-1.amazonaws.com/identity-service:sha-0123abc"]],
                         registries.copies)

    def test_copies_nothing_that_production_already_has(self):
        registries = FakeRegistries(production=DIGEST)
        self.promote(registries)
        self.assertEqual([], registries.copies)

    def test_never_replaces_another_image(self):
        with self.assertRaises(promote_image.PromotionError):
            self.promote(FakeRegistries(production=OTHER))

    def test_rejects_a_moving_tag(self):
        with self.assertRaises(promote_image.PromotionError):
            self.promote(FakeRegistries(), tag="latest")

    def test_needs_the_credentials_of_both_accounts(self):
        env = {name: value for name, value in ENV.items() if name != "SOURCE_AWS_SESSION_TOKEN"}
        with self.assertRaises(promote_image.PromotionError):
            promote_image.Registry(env, "SOURCE_")


if __name__ == "__main__":
    unittest.main()
