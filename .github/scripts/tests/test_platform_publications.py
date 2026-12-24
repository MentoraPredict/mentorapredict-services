import importlib.util
import json
from pathlib import Path
import tempfile
import unittest


spec = importlib.util.spec_from_file_location(
    "platform_publications", Path(__file__).parents[1] / "check-platform-publications.py")
platform = importlib.util.module_from_spec(spec)
spec.loader.exec_module(platform)


class PlatformPublicationsTest(unittest.TestCase):
    def test_requires_every_publication_from_b_for_this_commit(self):
        commit = "a" * 40
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            for service in platform.SERVICES:
                (folder / f"{service}.B.json").write_text(json.dumps({
                    "service": service, "laboratory": "B", "commit": commit,
                    "digest": "sha256:" + "b" * 64}), encoding="utf-8")
            platform.verify(folder, commit, "false")
            for flag in ("", "true", "yes"):
                with self.subTest(flag=flag), self.assertRaises(ValueError):
                    platform.verify(folder, commit, flag)
            for service in platform.SERVICES:
                path = folder / f"{service}.B.json"
                original = path.read_text(encoding="utf-8")
                path.unlink()
                with self.subTest(missing=service), self.assertRaises(ValueError):
                    platform.verify(folder, commit, "false")
                path.write_text(original, encoding="utf-8")
            wrong = folder / "keycloak.B.json"
            wrong.write_text(json.dumps({"service": "keycloak", "laboratory": "A", "commit": commit,
                                         "digest": "sha256:" + "b" * 64}), encoding="utf-8")
            with self.assertRaises(ValueError):
                platform.verify(folder, commit, "false")

    def test_workflow_gates_registry_publication_and_deployment(self):
        root = Path(__file__).parents[3]
        workflow = (root / ".github/workflows/cd.yml").read_text(encoding="utf-8")
        layers_spec = importlib.util.spec_from_file_location(
            "platform_layers", root / ".github/scripts/environment_layers.py")
        layers = importlib.util.module_from_spec(layers_spec)
        import sys
        sys.modules[layers_spec.name] = layers
        layers_spec.loader.exec_module(layers)
        # Module C publishes its images with QA; tenant-service and audit-service are Module A.
        self.assertEqual(
            set(platform.SERVICES) | {service["service"] for service in layers.MODULE_C.values()}
            | {"tenant-service", "audit-service"},
            set(layers.IMAGE_SOURCES))
        registry = workflow.split("\n  registry:\n", 1)[1].split("\n  publish:\n", 1)[0]
        publish = workflow.split("\n  publish:\n", 1)[1].split("\n  deploy:\n", 1)[0]
        deploy = workflow.split("\n  deploy:\n", 1)[1].split("\n  production:\n", 1)[0]
        result = workflow.split("\n  result:\n", 1)[1].split("\n  version:\n", 1)[0]
        guard = workflow.split("\n  platform-guard:\n", 1)[1].split("\n  build:\n", 1)[0]
        build = workflow.split("\n  build:\n", 1)[1].split("\n  authorizer:\n", 1)[0]
        changes = workflow.split("\n  changes:\n", 1)[1].split("\n  platform-guard:\n", 1)[0]
        production = workflow.split("\n  production:\n", 1)[1].split("\n  production-load:\n", 1)[0]
        self.assertIn("github.event_name == 'workflow_dispatch' && inputs.servicio == 'PLATFORM'", changes)
        self.assertIn("inputs.servicio != 'PLATFORM'", production)
        self.assertIn("environment: MOD-B-QA", guard)
        self.assertIn('"${B_ENABLED,,}" != false', guard)
        self.assertIn("needs.platform-guard.result == 'success'", build)
        self.assertIn("!cancelled()", build)
        self.assertLess(registry.index("Exigir B deshabilitado"), registry.index("Crear el estado"))
        self.assertIn("needs.registry.result == 'success'", publish)
        self.assertIn('"${B_ENABLED,,}" != false', publish)
        self.assertIn("needs.publish.result == 'success'", deploy)
        self.assertLess(deploy.index("check-platform-publications.py"), deploy.index("Crear o actualizar QA"))
        self.assertIn('test "$DEPLOYED" = true', result)


if __name__ == "__main__":
    unittest.main()
