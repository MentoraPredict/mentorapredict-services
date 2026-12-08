"""Deploy published images to the ECS services of one environment, through Terraform.

Only the image of a service that is already deployed changes: the plan is checked with the guard of
60-platform before it is applied. The variables of the environment come from the state bucket, where
the person who operates it keeps them (infra/terraform/scripts/publish-deploy-config.ps1).

An environment that is switched off, has no session or was not prepared for deployment is skipped
with a warning, as in the publication of images. See .github/DEPLOY.md.
"""

import argparse
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile


ROOT = Path(__file__).resolve().parents[2]
TERRAFORM_ROOT = ROOT / "infra" / "terraform"
COMPOSITION = "compositions/60-platform"
CONFIG_KEY = "deploy-config/60-platform.tfvars.json"
STATE_KEY = "60-platform/terraform.tfstate"
# The version of the laboratory machines, pinned by content.
TERRAFORM_IMAGE = ("hashicorp/terraform:1.17.2"
                   "@sha256:6e9c1e647c31a960dc9b59e13272f9111d90010c10b717f77ffb324767660475")
DIGEST = re.compile(r"sha256:[0-9a-f]{64}")


class DeployError(Exception):
    pass


class Skipped(Exception):
    """Nothing is wrong, and nothing is changed."""


def load(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    if not spec or not spec.loader:
        raise DeployError(f"Cannot load {path.name}.")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def guard():
    return load("qa_deploy_guard", TERRAFORM_ROOT / COMPOSITION / "qa_deploy_guard.py")


def run(args: list[str]) -> subprocess.CompletedProcess:
    return subprocess.run(args, capture_output=True, text=True, check=False)


class Cloud:
    """The commands of AWS and Terraform. Their output is never echoed: it may hold identifiers."""

    def __init__(self, region: str, work: Path, runner=run):
        self.region = region
        self.work = work
        self.runner = runner

    def aws(self, *args: str) -> str:
        result = self.runner(["aws", "--region", self.region, "--no-cli-pager", *args])
        if result.returncode:
            raise DeployError(f"aws {args[0]} {args[1]} failed with exit code {result.returncode}.")
        return result.stdout.strip()

    def terraform(self, *args: str) -> str:
        # The files Terraform writes belong to whoever runs the job.
        user = f"{os.getuid()}:{os.getgid()}" if hasattr(os, "getuid") else "0:0"
        command = ["docker", "run", "--rm", "--user", user,
                   "-e", "AWS_ACCESS_KEY_ID", "-e", "AWS_SECRET_ACCESS_KEY",
                   "-e", "AWS_SESSION_TOKEN", "-e", "TF_DATA_DIR=/work/data",
                   "-v", f"{TERRAFORM_ROOT}:/src", "-v", f"{self.work}:/work",
                   "-w", f"/src/{COMPOSITION}", TERRAFORM_IMAGE, *args]
        result = self.runner(command)
        if result.returncode:
            raise DeployError(f"terraform {args[0]} failed with exit code {result.returncode}.")
        return result.stdout


def check_environment(env, cloud: Cloud, account: str) -> str:
    """The state bucket, when this environment accepts a deployment now."""
    if env.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
        raise Skipped("PERMITIR_DESPLIEGUE_AWS is not true.")
    bucket = env.get("TF_STATE_BUCKET", "").strip()
    if not bucket:
        raise Skipped("The variable TF_STATE_BUCKET is not set: nothing is deployed there.")
    try:
        caller = cloud.aws("sts", "get-caller-identity", "--query", "Account", "--output", "text")
    except DeployError as error:
        raise Skipped("The credentials do not work: the session probably ended.") from error
    if caller != account:
        raise DeployError("The credentials belong to another account than AWS_ACCOUNT_ID.")
    return bucket


def deploy(cloud: Cloud, bucket: str, account: str, images: dict[str, str]) -> list[str]:
    """Deploys each image whose service already exists. Returns the services deployed."""
    config_file = cloud.work / "config.json"
    cloud.aws("s3", "cp", f"s3://{bucket}/{CONFIG_KEY}", str(config_file), "--only-show-errors")
    cloud.terraform("init", "-input=false", "-lockfile=readonly",
                    f"-backend-config=bucket={bucket}", f"-backend-config=key={STATE_KEY}",
                    f"-backend-config=region={cloud.region}", "-backend-config=encrypt=true",
                    "-backend-config=use_lockfile=true")
    rules = guard()
    deployed = []
    for service, digest in images.items():
        state = json.loads(cloud.terraform("show", "-json"))
        if service not in rules.state_images(state):
            print(f"::warning::{service} is not a service of 60-platform in this environment; "
                  "deploy it by hand. See .github/DEPLOY.md.")
            continue
        image = f"{account}.dkr.ecr.{cloud.region}.amazonaws.com/{service}@{digest}"
        if rules.state_images(state)[service] == image:
            print(f"{service} already runs this image.")
            continue
        config = json.loads(config_file.read_text(encoding="utf-8"))
        prepared = rules.prepare(config, service, image, account, cloud.region, state)
        (cloud.work / "deploy.tfvars.json").write_text(json.dumps(prepared), encoding="utf-8")
        cloud.terraform("plan", "-input=false", "-var-file=/work/deploy.tfvars.json",
                        "-out=/work/deploy.tfplan")
        plan = json.loads(cloud.terraform("show", "-json", "/work/deploy.tfplan"))
        rules.check_plan(plan, service, image)
        cloud.terraform("apply", "-input=false", "/work/deploy.tfplan")
        verify(cloud, state_cluster(cloud), service, image)
        deployed.append(service)
    return deployed


def state_cluster(cloud: Cloud) -> str:
    return cloud.terraform("output", "-raw", "cluster_name").strip()


def verify(cloud: Cloud, cluster: str, service: str, image: str) -> None:
    """ECS rolls a failed deployment back and stays stable, so the running image is compared."""
    cloud.aws("ecs", "wait", "services-stable", "--cluster", cluster, "--services", service)
    definition = cloud.aws("ecs", "describe-services", "--cluster", cluster, "--services", service,
                           "--query", "services[0].taskDefinition", "--output", "text")
    running = cloud.aws("ecs", "describe-task-definition", "--task-definition", definition,
                        "--query", "taskDefinition.containerDefinitions[0].image",
                        "--output", "text")
    if running != image:
        raise DeployError(f"{service} was rolled back: read its stopped tasks and its log.")


def read_images(folder: Path, lab: str) -> dict[str, str]:
    """The images the publication of this run sent to this laboratory."""
    images = {}
    for evidence in sorted(folder.glob(f"*.{lab}.json")):
        record = json.loads(evidence.read_text(encoding="utf-8"))
        if not DIGEST.fullmatch(record.get("digest", "")):
            raise DeployError(f"{evidence.name} does not name a digest.")
        images[record["service"]] = record["digest"]
    return images


def summarize(line: str) -> None:
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as stream:
            stream.write(f"- {line}\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", type=Path, required=True, help="Folder of the publication")
    parser.add_argument("--lab", required=True, choices=("A", "B", "C"))
    parser.add_argument("--region", required=True)
    parser.add_argument("--account", required=True)
    args = parser.parse_args()
    try:
        if args.region not in {"us-east-1", "us-west-2"} or not re.fullmatch(r"[0-9]{12}", args.account):
            if os.environ.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
                raise Skipped("PERMITIR_DESPLIEGUE_AWS is not true.")
            raise DeployError("Invalid account or unsupported region.")
        images = read_images(args.evidence, args.lab)
        if not images:
            raise Skipped("No image was published to this laboratory.")
        with tempfile.TemporaryDirectory() as temp:
            cloud = Cloud(args.region, Path(temp))
            bucket = check_environment(os.environ, cloud, args.account)
            deployed = deploy(cloud, bucket, args.account, images)
        summarize(f"Laboratory {args.lab}: deployed {', '.join(deployed) or 'nothing'}.")
    except Skipped as reason:
        print(f"::warning::Laboratory {args.lab}: nothing was deployed. {reason}")
        summarize(f"Laboratory {args.lab}: nothing was deployed. {reason}")
    except (DeployError, OSError, ValueError, KeyError) as error:
        print(f"::error::Deployment failed: {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
