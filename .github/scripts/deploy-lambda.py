"""Replace the code of a Lambda function that Terraform already created, such as the authorizer.

An environment that is switched off, has no session or does not name the function is skipped with a
warning, as in the deployment of the ECS services. See .github/DEPLOY.md.
"""

import argparse
import base64
import hashlib
import importlib.util
import os
from pathlib import Path
import sys
import tempfile


def deployment():
    path = Path(__file__).with_name("deploy-ecs.py")
    spec = importlib.util.spec_from_file_location("deploy_ecs", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


ecs = deployment()


def update(cloud, function: str, package: Path) -> bool:
    """False when the function already runs this package."""
    digest = base64.b64encode(hashlib.sha256(package.read_bytes()).digest()).decode()
    current = cloud.aws("lambda", "get-function-configuration", "--function-name", function,
                        "--query", "CodeSha256", "--output", "text")
    if current == digest:
        return False
    updated = cloud.aws("lambda", "update-function-code", "--function-name", function,
                        "--zip-file", f"fileb://{package}", "--query", "CodeSha256",
                        "--output", "text")
    if updated != digest:
        raise ecs.DeployError("Lambda did not take the expected package.")
    cloud.aws("lambda", "wait", "function-updated", "--function-name", function)
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--function", required=True)
    parser.add_argument("--package", type=Path, required=True)
    parser.add_argument("--region", required=True)
    parser.add_argument("--account", required=True)
    args = parser.parse_args()
    try:
        with tempfile.TemporaryDirectory() as temp:
            cloud = ecs.Cloud(args.region, Path(temp))
            if not args.function.strip():
                raise ecs.Skipped("The variable AUTHORIZER_FUNCTION is not set.")
            ecs.check_environment(os.environ, cloud, args.account)
            changed = update(cloud, args.function, args.package)
        ecs.summarize(f"{args.function}: {'deployed' if changed else 'already up to date'}.")
    except ecs.Skipped as reason:
        print(f"::warning::The authorizer was not deployed. {reason}")
    except (ecs.DeployError, OSError) as error:
        print(f"::error::Deployment failed: {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
