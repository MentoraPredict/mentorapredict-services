"""Require the three scanned PLATFORM publications before applying QA Terraform."""
import json
import os
from pathlib import Path
import re
import sys


SERVICES = ("identity-service", "eureka-server", "keycloak")


def verify(directory: Path, commit: str, module_b: str) -> None:
    if module_b.lower() != "false" or not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("PLATFORM requires MODULE_B_DEPLOY=false and a valid commit")
    for service in SERVICES:
        try:
            evidence = json.loads((directory / f"{service}.B.json").read_text(encoding="utf-8"))
            if (not isinstance(evidence, dict) or evidence.get("service") != service or
                    evidence.get("laboratory") != "B" or evidence.get("commit") != commit or
                    not re.fullmatch(r"sha256:[0-9a-f]{64}", evidence.get("digest", ""))):
                raise ValueError("invalid evidence")
        except (OSError, ValueError, TypeError):
            raise ValueError(f"Missing or invalid publication evidence for {service}") from None


if __name__ == "__main__":
    try:
        verify(Path(os.environ["PLATFORM_PUBLICATIONS"]), os.environ["COMMIT"], os.environ.get("B_ENABLED", ""))
    except (KeyError, ValueError) as error:
        print(f"::error::{error}", file=sys.stderr)
        sys.exit(1)
