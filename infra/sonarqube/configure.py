#!/usr/bin/env python3
"""Loads into a SonarQube server what quality-gate.json defines.

It changes the default password of the administrator, creates the projects (one for each
repository), leaves the quality gate exactly as the file says, creates the user that analyzes and,
with --token, prints a new token of that user. Last, it loads the quality profiles that limit the
cyclomatic complexity of a function. It can be run again: it only changes what differs.

Environment: SONAR_ADMIN_PASSWORD (required) and SONAR_URL (default http://localhost:9000).
Only the standard library, so it runs on a new server.
"""

import base64
import json
import os
from pathlib import Path
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

DEFINITION = Path(__file__).resolve().parent / "quality-gate.json"
TOKEN_NAME = "github-actions"
# The user that CI analyzes with. It can only analyze and read: a leaked token does not administer.
CI_USER = "ci"
DEFAULT_PASSWORD = "admin"


class Server:
    """The Web API of one server, signed in as the administrator."""

    def __init__(self, url: str, password: str):
        self.url = url.rstrip("/")
        self.password = password

    def call(self, path: str, data: dict | None = None, password: str | None = None) -> dict:
        """GET without data, POST with it. Answers the JSON of the server, or {} without a body."""
        credentials = f"admin:{password or self.password}".encode()
        request = urllib.request.Request(
            f"{self.url}/{path}",
            data=urllib.parse.urlencode(data).encode() if data is not None else None,
            method="POST" if data is not None else "GET",
            headers={"Authorization": "Basic " + base64.b64encode(credentials).decode()},
        )
        with urllib.request.urlopen(request, timeout=30) as response:
            body = response.read()
        return json.loads(body) if body else {}


def wait_until_up(server: Server, seconds: int = 600, pause: float = 5) -> None:
    deadline = time.monotonic() + seconds
    while True:
        try:
            status = server.call("api/system/status").get("status")
        except (OSError, ValueError):
            status = None
        if status == "UP":
            return
        if time.monotonic() > deadline:
            raise SystemExit(f"SonarQube is not up after {seconds} seconds (status: {status}).")
        time.sleep(pause)


def set_password(server: Server) -> None:
    """A new server accepts admin/admin; it is changed before anything else is loaded."""
    if server.call("api/authentication/validate").get("valid"):
        return
    server.call("api/users/change_password",
                {"login": "admin", "previousPassword": DEFAULT_PASSWORD, "password": server.password},
                password=DEFAULT_PASSWORD)


def ensure_project(server: Server, project: dict) -> None:
    found = server.call("api/projects/search?" + urllib.parse.urlencode({"projects": project["key"]}))
    if not found.get("components"):
        server.call("api/projects/create", {"project": project["key"], "name": project["name"],
                                            "mainBranch": "main", "visibility": "public"})


def gate_changes(current: list[dict], wanted: list[dict]) -> list[tuple[str, dict]]:
    """The calls that leave the conditions of a gate as wanted, as (action, data)."""
    existing = {condition["metric"]: condition for condition in current}
    changes: list[tuple[str, dict]] = []
    for condition in wanted:
        old = existing.pop(condition["metric"], None)
        if old is None:
            changes.append(("create_condition", dict(condition)))
        elif (old.get("op"), str(old.get("error"))) != (condition["op"], condition["error"]):
            changes.append(("update_condition", {"id": old["id"], **condition}))
    changes += [("delete_condition", {"id": old["id"]}) for old in existing.values()]
    return changes


def ensure_gate(server: Server, gate: dict) -> None:
    name = gate["name"]
    listed = server.call("api/qualitygates/list").get("qualitygates", [])
    if all(item["name"] != name for item in listed):
        server.call("api/qualitygates/create", {"name": name})
    shown = server.call("api/qualitygates/show?" + urllib.parse.urlencode({"name": name}))
    for action, data in gate_changes(shown.get("conditions", []), gate["conditions"]):
        if action == "create_condition":
            data = {"gateName": name, **data}
        server.call(f"api/qualitygates/{action}", data)


def ensure_ci_user(server: Server) -> None:
    try:
        # The password is never used: CI signs in with the token.
        server.call("api/users/create", {"login": CI_USER, "name": "GitHub Actions",
                                         "password": f"Aa1-{secrets.token_hex(24)}"})
    except urllib.error.HTTPError as error:
        if "already exists" not in error.read().decode(errors="replace"):
            raise
    server.call("api/permissions/add_user", {"login": CI_USER, "permission": "scan"})


def new_token(server: Server) -> str:
    """Replaces the previous token: only one is valid, and both repositories use it."""
    # The first one is of a server loaded when the token was of the administrator.
    server.call("api/user_tokens/revoke", {"name": TOKEN_NAME})
    server.call("api/user_tokens/revoke", {"login": CI_USER, "name": TOKEN_NAME})
    return server.call("api/user_tokens/generate", {
        "login": CI_USER, "name": TOKEN_NAME, "type": "USER_TOKEN"})["token"]


def ensure_profile(server: Server, name: str, language: str, rule: str, limit: int) -> None:
    """A profile of the language, child of the default one, where the complexity rule is a blocker."""
    query = urllib.parse.urlencode({"language": language})
    profiles = server.call(f"api/qualityprofiles/search?{query}").get("profiles", [])
    profile = next((item for item in profiles if item["name"] == name), None)
    if profile is None:
        parent = next(item["name"] for item in profiles if item.get("isDefault"))
        profile = server.call("api/qualityprofiles/create", {"language": language, "name": name})["profile"]
        server.call("api/qualityprofiles/change_parent", {
            "language": language, "qualityProfile": name, "parentQualityProfile": parent})
    # The name of the parameter changes between languages: the server says it.
    shown = server.call("api/rules/show?" + urllib.parse.urlencode({"key": rule}))["rule"]
    server.call("api/qualityprofiles/activate_rule", {
        "key": profile["key"], "rule": rule, "severity": "BLOCKER",
        "params": f"{shown['params'][0]['key']}={limit}"})
    server.call("api/qualityprofiles/set_default", {"language": language, "qualityProfile": name})


def load_profiles(server: Server, complexity: dict) -> list[str]:
    """Answers what could not be loaded, so that the rest of the server stays usable."""
    problems = []
    for language, rule in complexity["rules"].items():
        try:
            ensure_profile(server, complexity["profile"], language, rule, complexity["limit"])
        except urllib.error.HTTPError as error:
            problems.append(f"{rule}: {error.code} {error.read().decode(errors='replace')[:300]}")
        except (KeyError, IndexError, StopIteration) as error:
            problems.append(f"{rule}: unexpected answer of the server ({error!r})")
    return problems


def load(server: Server, definition: dict, with_token: bool) -> str | None:
    wait_until_up(server)
    set_password(server)
    ensure_gate(server, definition["gate"])
    for project in definition["projects"]:
        ensure_project(server, project)
        server.call("api/qualitygates/select",
                    {"gateName": definition["gate"]["name"], "projectKey": project["key"]})
        server.call("api/new_code_periods/set", {"project": project["key"], "type": "NUMBER_OF_DAYS",
                                                 "value": str(definition["newCodeDays"])})
    ensure_ci_user(server)
    return new_token(server) if with_token else None


def main(arguments: list[str]) -> None:
    password = os.environ.get("SONAR_ADMIN_PASSWORD")
    if not password:
        raise SystemExit("SONAR_ADMIN_PASSWORD is required.")
    server = Server(os.environ.get("SONAR_URL", "http://localhost:9000"), password)
    definition = json.loads(DEFINITION.read_text(encoding="utf-8"))
    try:
        token = load(server, definition, "--token" in arguments)
    except urllib.error.HTTPError as error:
        detail = error.read().decode(errors="replace")[:500]
        raise SystemExit(f"SonarQube answered {error.code} to {error.url}: {detail}") from None
    print("Projects and quality gate loaded.")
    if token:
        print(f"SONAR_TOKEN, the same for both repositories (shown only now): {token}")
    problems = load_profiles(server, definition["complexity"])
    if problems:
        raise SystemExit("The complexity limit is NOT checked for:\n  " + "\n  ".join(problems))
    print("Cyclomatic complexity limit loaded.")


if __name__ == "__main__":
    main(sys.argv[1:])
