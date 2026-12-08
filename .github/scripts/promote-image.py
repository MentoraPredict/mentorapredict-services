"""Copy an image that QA already runs to the registry of production, without building it again.

The source registry is read with the SOURCE_AWS_* credentials and the destination is written with
the AWS_* ones. The digest stays the same, so production runs exactly what was tested. Writes the
evidence that deploy-ecs.py reads. See .github/DEPLOY.md.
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


REGIONS = {"us-east-1", "us-west-2"}


class PromotionError(Exception):
    pass


def run(args: list[str], env: dict | None = None, stdin: str | None = None) -> str:
    result = subprocess.run(args, env=env, input=stdin, capture_output=True, text=True, check=False)
    if result.returncode:
        # The output is not echoed: authentication failures may contain sensitive values.
        raise PromotionError(f"{args[0]} {args[1]} failed with exit code {result.returncode}.")
    return result.stdout.strip()


class Registry:
    """One account of ECR, reached with its own credentials."""

    def __init__(self, env: dict, prefix: str, runner=run):
        self.account = env.get(f"{prefix}AWS_ACCOUNT_ID", "")
        self.region = env.get(f"{prefix}AWS_REGION", "")
        if not re.fullmatch(r"[0-9]{12}", self.account) or self.region not in REGIONS:
            raise PromotionError(f"Set {prefix}AWS_ACCOUNT_ID and {prefix}AWS_REGION.")
        self.env = dict(env)
        for name in ("AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY", "AWS_SESSION_TOKEN"):
            if not env.get(prefix + name):
                raise PromotionError(f"Set {prefix}{name}.")
            self.env[name] = env[prefix + name]
        self.host = f"{self.account}.dkr.ecr.{self.region}.amazonaws.com"
        self.runner = runner

    def aws(self, *args: str) -> str:
        return self.runner(["aws", "--region", self.region, "--no-cli-pager", *args], env=self.env)

    def check(self) -> None:
        caller = self.aws("sts", "get-caller-identity", "--query", "Account", "--output", "text")
        if caller != self.account:
            raise PromotionError("The credentials belong to another account than the one configured.")

    def digest(self, service: str, tag: str) -> str:
        found = self.aws("ecr", "describe-images", "--repository-name", service,
                         "--image-ids", f"imageTag={tag}",
                         "--query", "imageDetails[0].imageDigest", "--output", "text")
        if not re.fullmatch(r"sha256:[0-9a-f]{64}", found):
            raise PromotionError(f"{service}:{tag} has no digest.")
        return found

    def login(self, authfile: Path) -> None:
        password = self.aws("ecr", "get-login-password")
        self.runner(["skopeo", "login", "--authfile", str(authfile), "--username", "AWS",
                     "--password-stdin", self.host], stdin=password + "\n")


def promote(source: Registry, target: Registry, service: str, tag: str, runner=run) -> str:
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", service) or not re.fullmatch(r"sha-[0-9a-f]{7}", tag):
        raise PromotionError("Give a service name and a tag such as sha-0123abc.")
    source.check()
    target.check()
    digest = source.digest(service, tag)
    try:
        existing = target.digest(service, tag)
    except PromotionError:
        existing = None
    if existing == digest:
        return digest
    if existing:
        raise PromotionError("Production already has another image under that tag.")
    with tempfile.TemporaryDirectory() as temp:
        from_file, to_file = Path(temp) / "source.json", Path(temp) / "target.json"
        source.login(from_file)
        target.login(to_file)
        runner(["skopeo", "copy", "--src-authfile", str(from_file), "--dest-authfile", str(to_file),
                "--all", "--preserve-digests", f"docker://{source.host}/{service}@{digest}",
                f"docker://{target.host}/{service}:{tag}"])
    if target.digest(service, tag) != digest:
        raise PromotionError("The copied image has another digest.")
    return digest


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--service", required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--lab", required=True, choices=("A", "B", "C"))
    parser.add_argument("--evidence", type=Path, required=True, help="Folder for the evidence")
    args = parser.parse_args()
    try:
        # Unlike QA, nothing is skipped in silence: a person asked for this promotion.
        if os.environ.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
            raise PromotionError("PERMITIR_DESPLIEGUE_AWS is not true in the production environment.")
        source = Registry(dict(os.environ), "SOURCE_")
        target = Registry(dict(os.environ), "")
        digest = promote(source, target, args.service, args.tag)
        args.evidence.mkdir(parents=True, exist_ok=True)
        (args.evidence / f"{args.service}.{args.lab}.json").write_text(
            json.dumps({"service": args.service, "tag": args.tag, "digest": digest}) + "\n",
            encoding="utf-8")
        print(f"Promoted {args.service}:{args.tag}; image digest {digest}.")
    except (PromotionError, OSError) as error:
        print(f"::error::Promotion failed: {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
