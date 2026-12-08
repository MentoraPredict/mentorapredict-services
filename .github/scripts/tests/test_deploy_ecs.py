import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("deploy_ecs", Path(__file__).parents[1] / "deploy-ecs.py")
deploy_ecs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deploy_ecs)

ACCOUNT = "123456789012"
REGISTRY = f"{ACCOUNT}.dkr.ecr.us-east-1.amazonaws.com"
OLD = "sha256:" + "a" * 64
NEW = "sha256:" + "b" * 64
ON = {"PERMITIR_DESPLIEGUE_AWS": "true", "TF_STATE_BUCKET": "state"}


def state(images):
    return {"values": {"root_module": {"child_modules": [{"address": "module.ecs", "resources": [
        {"type": "aws_ecs_task_definition", "name": "service", "index": name,
         "values": {"container_definitions": json.dumps([{"name": name, "image": image}])}}
        for name, image in images.items()]}]}}}


class FakeCloud:
    """Answers as AWS and Terraform would for one deployed service."""

    def __init__(self, work, running=None, extra_change=False):
        self.region = "us-east-1"
        self.work = work
        self.current = f"{REGISTRY}/identity-service@{OLD}"
        self.running = running
        self.extra_change = extra_change
        self.applied = []

    def aws(self, *args):
        if args[:2] == ("sts", "get-caller-identity"):
            return ACCOUNT
        if args[:2] == ("s3", "cp"):
            (self.work / "config.json").write_text(json.dumps({
                "region": "us-east-1",
                "services": {"identity-service": {"image": "stale", "port": 8080}},
                "alb": {"routes": {"identity-service": {}}}}), encoding="utf-8")
        if args[:2] == ("ecs", "describe-task-definition"):
            return self.running or self.proposed
        return ""

    def terraform(self, *args):
        if args == ("show", "-json"):
            return json.dumps(state({"identity-service": self.current}))
        if args[:2] == ("show", "-json"):
            return json.dumps(self.plan())
        if args[0] == "plan":
            values = json.loads((self.work / "deploy.tfvars.json").read_text(encoding="utf-8"))
            self.proposed = values["services"]["identity-service"]["image"]
        if args[0] == "apply":
            self.applied.append(self.proposed)
        if args[0] == "output":
            return "cluster"
        return ""

    def plan(self):
        def definition(image):
            return {"container_definitions": json.dumps([{"name": "identity-service", "image": image}])}
        changes = [{"mode": "managed", "address": 'module.ecs.aws_ecs_task_definition.service["identity-service"]',
                    "change": {"actions": ["delete", "create"], "before": definition(self.current),
                               "after": definition(self.proposed)}}]
        if self.extra_change:
            changes.append({"mode": "managed", "address": "module.alb[0].aws_lb.this",
                            "change": {"actions": ["delete"]}})
        return {"resource_changes": changes}


class DeployTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.work = Path(folder.name)

    def deploy(self, cloud, images):
        return deploy_ecs.deploy(cloud, "state", ACCOUNT, images)

    def test_applies_only_the_new_image(self):
        cloud = FakeCloud(self.work)
        self.assertEqual(["identity-service"], self.deploy(cloud, {"identity-service": NEW}))
        self.assertEqual([f"{REGISTRY}/identity-service@{NEW}"], cloud.applied)

    def test_leaves_alone_a_service_that_is_not_deployed_or_up_to_date(self):
        cloud = FakeCloud(self.work)
        self.assertEqual([], self.deploy(cloud, {"eureka-server": NEW, "identity-service": OLD}))
        self.assertEqual([], cloud.applied)

    def test_refuses_a_plan_that_changes_anything_else(self):
        cloud = FakeCloud(self.work, extra_change=True)
        with self.assertRaises(ValueError):
            self.deploy(cloud, {"identity-service": NEW})
        self.assertEqual([], cloud.applied)

    def test_fails_when_ecs_rolled_the_deployment_back(self):
        cloud = FakeCloud(self.work, running=f"{REGISTRY}/identity-service@{OLD}")
        with self.assertRaises(deploy_ecs.DeployError):
            self.deploy(cloud, {"identity-service": NEW})

    def test_skips_an_environment_that_is_off_or_not_prepared(self):
        cloud = FakeCloud(self.work)
        for env in ({}, {"PERMITIR_DESPLIEGUE_AWS": "true"}):
            with self.assertRaises(deploy_ecs.Skipped):
                deploy_ecs.check_environment(env, cloud, ACCOUNT)
        self.assertEqual("state", deploy_ecs.check_environment(ON, cloud, ACCOUNT))
        with self.assertRaises(deploy_ecs.DeployError):
            deploy_ecs.check_environment(ON, cloud, "999999999999")

    def test_skips_when_the_session_ended(self):
        cloud = deploy_ecs.Cloud("us-east-1", self.work,
                                 lambda args: subprocess.CompletedProcess(args, 254, "", "expired"))
        with self.assertRaises(deploy_ecs.Skipped):
            deploy_ecs.check_environment(ON, cloud, ACCOUNT)

    def test_reads_only_the_images_published_to_its_laboratory(self):
        for lab, digest in (("A", NEW), ("B", OLD)):
            (self.work / f"identity-service.{lab}.json").write_text(
                json.dumps({"service": "identity-service", "digest": digest}), encoding="utf-8")
        self.assertEqual({"identity-service": NEW}, deploy_ecs.read_images(self.work, "A"))


if __name__ == "__main__":
    unittest.main()
