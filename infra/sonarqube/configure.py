#!/usr/bin/env python3
"""Loads into a SonarQube server what quality-gate.json defines.

It changes the default password of the administrator, creates the project, leaves the quality gate
exactly as the file says and, with --token, prints a new analysis token. It can be run again: it only
changes what differs.

Environment: SONAR_ADMIN_PASSWORD (required) and SONAR_URL (default http://localhost:9000).
Only the standard library, so it runs on a new server.
"""

import base64
import json
import os
from pathlib import Path
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

DEFINITION = Path(__file__).resolve().parent / "quality-gate.json"
TOKEN_NAME = "github-actions"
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


def ensure_gate(server: Server, gate: dict, project_key: str) -> None:
    name = gate["name"]
    listed = server.call("api/qualitygates/list").get("qualitygates", [])
    if all(item["name"] != name for item in listed):
        server.call("api/qualitygates/create", {"name": name})
    shown = server.call("api/qualitygates/show?" + urllib.parse.urlencode({"name": name}))
    for action, data in gate_changes(shown.get("conditions", []), gate["conditions"]):
        if action == "create_condition":
            data = {"gateName": name, **data}
        server.call(f"api/qualitygates/{action}", data)
    server.call("api/qualitygates/select", {"gateName": name, "projectKey": project_key})


def new_token(server: Server, project_key: str) -> str:
    """Replaces the previous token: only one is valid, and it can only analyze this project."""
    server.call("api/user_tokens/revoke", {"name": TOKEN_NAME})
    return server.call("api/user_tokens/generate", {
        "name": TOKEN_NAME, "type": "PROJECT_ANALYSIS_TOKEN", "projectKey": project_key})["token"]


def load(server: Server, definition: dict, with_token: bool) -> str | None:
    wait_until_up(server)
    set_password(server)
    project = definition["project"]
    ensure_project(server, project)
    ensure_gate(server, definition["gate"], project["key"])
    server.call("api/new_code_periods/set", {"project": project["key"], "type": "NUMBER_OF_DAYS",
                                             "value": str(definition["newCodeDays"])})
    return new_token(server, project["key"]) if with_token else None


def main(arguments: list[str]) -> None:
    password = os.environ.get("SONAR_ADMIN_PASSWORD")
    if not password:
        raise SystemExit("SONAR_ADMIN_PASSWORD is required.")
    server = Server(os.environ.get("SONAR_URL", "http://localhost:9000"), password)
    try:
        token = load(server, json.loads(DEFINITION.read_text(encoding="utf-8")), "--token" in arguments)
    except urllib.error.HTTPError as error:
        detail = error.read().decode(errors="replace")[:500]
        raise SystemExit(f"SonarQube answered {error.code} to {error.url}: {detail}") from None
    print("Project and quality gate loaded.")
    if token:
        print(f"SONAR_TOKEN (shown only now): {token}")


if __name__ == "__main__":
    main(sys.argv[1:])
