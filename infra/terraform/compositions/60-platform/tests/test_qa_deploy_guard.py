import importlib.util
import json
import unittest
from pathlib import Path


spec = importlib.util.spec_from_file_location("guard", Path(__file__).parents[1] / "qa_deploy_guard.py")
guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guard)

IMAGE = "123456789012.dkr.ecr.us-east-1.amazonaws.com/identity@sha256:" + "a" * 64


class QaDeploymentGuardTest(unittest.TestCase):
    def config(self):
        return {"region": "us-east-1", "services": {"identity": {"image": "old:v1", "port": 8080}},
                "alb": {"routes": {"identity": {"priority": 1}}}}

    def state(self):
        return {"values": {"root_module": {"child_modules": [{"address": "module.ecs", "resources": [
            {"type": "aws_ecs_task_definition", "name": "service",
             "index": "identity", "values": {"container_definitions": json.dumps([
                 {"name": "identity", "image": "old:v1"}])}}
        ]}]}}}

    def test_prepare_replaces_only_existing_service_image(self):
        config = self.config()
        result = guard.prepare(config, "identity", IMAGE, "123456789012", "us-east-1", self.state())
        self.assertEqual(result["services"]["identity"]["image"], IMAGE)
        self.assertEqual(result["services"]["identity"]["port"], 8080)

    def test_rejects_unversioned_or_foreign_images(self):
        for image in ("identity:latest", IMAGE.replace("123456789012", "999999999999")):
            with self.subTest(image=image), self.assertRaises(ValueError):
                guard.prepare(self.config(), "identity", image, "123456789012", "us-east-1", self.state())

    def test_rejects_unrouted_or_unknown_service(self):
        config = self.config()
        config["alb"]["routes"] = {}
        with self.assertRaises(ValueError):
            guard.prepare(config, "identity", IMAGE, "123456789012", "us-east-1", self.state())
        with self.assertRaises(ValueError):
            guard.prepare(self.config(), "other", IMAGE, "123456789012", "us-east-1", self.state())

    def test_rejects_stale_service_list(self):
        config = self.config()
        config["services"]["tenant"] = {"image": "tenant:v1"}
        with self.assertRaises(ValueError):
            guard.prepare(config, "identity", IMAGE, "123456789012", "us-east-1", self.state())

    def test_preserves_other_service_image_from_state(self):
        config = self.config()
        config["services"]["tenant"] = {"image": "outdated:v1"}
        state = self.state()
        state["values"]["root_module"]["child_modules"][0]["resources"].append(
            {"type": "aws_ecs_task_definition", "name": "service",
             "index": "tenant", "values": {"container_definitions": json.dumps([
                 {"name": "tenant", "image": "current:v2"}])}})
        result = guard.prepare(config, "identity", IMAGE, "123456789012", "us-east-1", state)
        self.assertEqual(result["services"]["tenant"]["image"], "current:v2")

    def deployment_plan(self):
        before = [{"name": "identity", "image": "old:v1", "environment": []}]
        after = [{"name": "identity", "image": IMAGE, "environment": []}]
        return {"resource_changes": [
            {"mode": "managed", "address": 'module.ecs.aws_ecs_task_definition.service["identity"]',
             "change": {"actions": ["create", "delete"], "before": {"container_definitions": json.dumps(before)},
                        "after": {"container_definitions": json.dumps(after)}}},
            {"mode": "managed", "address": 'module.ecs.aws_ecs_service.service["identity"]',
             "change": {"actions": ["update"], "before": {"desired_count": 1}, "after": {"desired_count": 1}}},
        ]}

    def test_accepts_image_only_plan(self):
        guard.check_plan(self.deployment_plan(), "identity", IMAGE)

    def test_rejects_infrastructure_or_service_drift(self):
        plan = self.deployment_plan()
        plan["resource_changes"].append({"mode": "managed", "address": "aws_vpc.unrelated",
                                         "change": {"actions": ["delete"]}})
        with self.assertRaises(ValueError):
            guard.check_plan(plan, "identity", IMAGE)
        plan = self.deployment_plan()
        plan["resource_changes"][1]["change"]["after"]["desired_count"] = 0
        with self.assertRaises(ValueError):
            guard.check_plan(plan, "identity", IMAGE)

    def test_rejects_changes_to_task_configuration(self):
        plan = self.deployment_plan()
        changed = [{"name": "identity", "image": IMAGE, "environment": [{"name": "X", "value": "Y"}]}]
        plan["resource_changes"][0]["change"]["after"]["container_definitions"] = json.dumps(changed)
        with self.assertRaises(ValueError):
            guard.check_plan(plan, "identity", IMAGE)
        plan = self.deployment_plan()
        plan["resource_changes"][0]["change"]["after"]["task_role_arn"] = "different-role"
        with self.assertRaises(ValueError):
            guard.check_plan(plan, "identity", IMAGE)


if __name__ == "__main__":
    unittest.main()
