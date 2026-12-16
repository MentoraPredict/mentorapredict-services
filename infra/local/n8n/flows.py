"""Loads the flows of gitops/n8n-flujos into an n8n, and exports them back.

    python infra/local/n8n/flows.py import
    python infra/local/n8n/flows.py export

It talks to the web API of n8n, so it works the same with the local n8n and with the one in AWS
through its tunnel: set N8N_URL for the latter. Secrets never pass through this script: their
credentials are created empty and are filled in the editor. A credential that already exists is
left as it is.
"""

import base64
import getpass
import http.cookiejar
import json
import os
import re
import secrets
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
FLOWS = ROOT / "gitops" / "n8n-flujos"
TEMPLATES = FLOWS / "plantillas"
# <service>-<action>-<channel>, such as idn-avisar-invitacion-telegram.
FLOW_NAME = re.compile(r"^[a-z]{3}(-[a-z0-9]+){2,}$")
# What a flow file holds in place of the values that import fills in.
CHAT_ID = "__TELEGRAM_CHAT_ID__"
SENDER = "__REMITENTE__"
TEMPLATE = "__PLANTILLA__"
LOGO = "__LOGO__"

LOCAL = not os.environ.get("N8N_URL")
URL = (os.environ.get("N8N_URL")
       or f"http://127.0.0.1:{os.environ.get('N8N_PORT') or '5678'}").rstrip("/")
SESSION = urllib.request.build_opener(
    urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))


class ApiError(Exception):
    pass


def setting(name: str, local: str) -> str:
    """A value that does not belong in Git. Only the local n8n has a default."""
    value = os.environ.get(name) or (local if LOCAL else "")
    if not value:
        sys.exit(f"Set {name}: it has no default outside the local n8n.")
    return value


def call(method: str, path: str, body: object = None) -> object:
    request = urllib.request.Request(
        URL + path, method=method,
        data=None if body is None else json.dumps(body).encode("utf-8"),
        # n8n ties the session to this header.
        headers={"content-type": "application/json", "browser-id": "flows-script"})
    try:
        with SESSION.open(request, timeout=120) as response:
            answer = json.loads(response.read() or b"{}")
    except urllib.error.HTTPError as error:
        raise ApiError(f"{method} {path}: {error.code} "
                       f"{error.read().decode('utf-8', 'replace')[:500]}") from None
    return answer.get("data", answer)


def wait_until_ready() -> None:
    for _ in range(450):
        try:
            with urllib.request.urlopen(f"{URL}/healthz/readiness", timeout=10):
                return
        except OSError:
            time.sleep(2)
    sys.exit(f"n8n does not answer at {URL}. In AWS, check that the tunnel is open.")


def sign_in() -> None:
    """Creates the owner of a new n8n, or signs in to an existing one."""
    email = os.environ.get("N8N_OWNER_EMAIL") or "admin@mentora.local"
    password = os.environ.get("N8N_OWNER_PASSWORD")
    generated = None if password else "Mp1-" + secrets.token_urlsafe(12)
    try:
        call("POST", "/rest/owner/setup", {"email": email, "firstName": "Mentora",
                                           "lastName": "Admin", "password": password or generated})
        if generated:
            print(f"Owner created. User: {email}  Password: {generated}")
        return
    except ApiError:
        pass
    password = password or getpass.getpass(f"Password of {email}: ")
    call("POST", "/rest/login", {"emailOrLdapLoginId": email, "password": password})


def credentials() -> list[dict]:
    rabbitmq = {"hostname": setting("RABBITMQ_HOST", "rabbitmq"), "port": 5672, "vhost": "/",
                "ssl": False}
    if LOCAL:  # The fixtures of compose.yml. Elsewhere they are secrets and are typed by hand.
        rabbitmq |= {"username": "mentora", "password": "mentora"}
    return [
        {"name": "mentora-rabbitmq", "type": "rabbitmq", "data": rabbitmq},
        {"name": "mentora-telegram", "type": "telegramApi", "data": {}},
        {"name": "mentora-correo", "type": "smtp", "data": {}},
    ]


def expression(template: str) -> str:
    """An HTML file of plantillas as an n8n expression: {{name}} reads the value of the message."""
    html = (TEMPLATES / f"{template}.html").read_text(encoding="utf-8")
    html = re.sub(r"<!--.*?-->", "", html, flags=re.DOTALL)
    return "=" + re.sub(r"\{\{(\w+)\}\}", r"{{ $json.view.\1 }}", html)


def logo() -> str:
    return base64.b64encode((TEMPLATES / "logo.png").read_bytes()).decode("ascii")


def fill(flow: dict, chat_id: str, sender: str) -> dict:
    for node in flow["nodes"]:
        parameters = node["parameters"]
        if node["type"] == "n8n-nodes-base.telegram":
            parameters["chatId"] = chat_id
        elif node["type"] == "n8n-nodes-base.emailSend":
            parameters["fromEmail"] = sender
            parameters["html"] = expression(parameters["html"].removeprefix(TEMPLATE))
        elif node["type"] == "n8n-nodes-base.code":
            parameters["jsCode"] = parameters["jsCode"].replace(LOGO, logo())
    return flow


def blank(flow: dict) -> dict:
    """The reverse of fill. A design changed in the editor is not taken back to its HTML file."""
    templates = {expression(file.stem): file.stem for file in TEMPLATES.glob("*.html")}
    for node in flow["nodes"]:
        parameters = node["parameters"]
        if node["type"] == "n8n-nodes-base.telegram":
            parameters["chatId"] = CHAT_ID
        elif node["type"] == "n8n-nodes-base.emailSend":
            parameters["fromEmail"] = SENDER
            if parameters["html"] in templates:
                parameters["html"] = TEMPLATE + templates[parameters["html"]]
            else:
                print(f"{flow['name']}: the design differs from plantillas, it stays in the flow.")
        elif node["type"] == "n8n-nodes-base.code":
            parameters["jsCode"] = parameters["jsCode"].replace(logo(), LOGO)
    return flow


def declare_queue(name: str, arguments: dict) -> None:
    """A quorum queue keeps every message on disk: n8n cannot mark what it publishes as persistent."""
    port = os.environ.get("RABBITMQ_MANAGEMENT_PORT") or "15672"
    request = urllib.request.Request(
        f"http://127.0.0.1:{port}/api/queues/%2F/{name}", method="PUT",
        data=json.dumps({"durable": True, "arguments": {"x-queue-type": "quorum"} | arguments}).encode("utf-8"),
        headers={"content-type": "application/json",
                 "authorization": "Basic " + base64.b64encode(b"mentora:mentora").decode("ascii")})
    with urllib.request.urlopen(request, timeout=60):
        pass


def create_queues(flow: dict) -> None:
    """A trigger whose queue is missing is not published. Only for the local RabbitMQ."""
    for node in flow["nodes"]:
        if node["type"] == "n8n-nodes-base.rabbitmqTrigger":
            queue = node["parameters"]["queue"]
            declare_queue(queue, {})
            # What waits a minute here goes back to the queue.
            declare_queue(f"{queue}.retry.1m", {
                "x-message-ttl": 60000, "x-dead-letter-exchange": "",
                "x-dead-letter-routing-key": queue})
            # The dead letter queue of the service keeps 14 days (DOC-ARQ-05).
            declare_queue(f"q.{queue.split('.')[1]}.dlq", {"x-message-ttl": 14 * 86400 * 1000})


def import_flows() -> None:
    chat_id = setting("TELEGRAM_CHAT_ID", "local-smoke-chat")
    sender = setting("MAIL_FROM", "no-reply@mentora.local")
    wanted = credentials()
    wait_until_ready()
    sign_in()

    ids = {item["name"]: item["id"] for item in call("GET", "/rest/credentials")}
    for item in wanted:
        if item["name"] not in ids:
            ids[item["name"]] = call("POST", "/rest/credentials", item)["id"]
            print(f"Created credential {item['name']}")

    existing = {item["name"]: item["id"] for item in call("GET", "/rest/workflows")
                if not item.get("isArchived")}
    failed = []
    for file in sorted(FLOWS.glob("*.json")):
        flow = fill(json.loads(file.read_text(encoding="utf-8")), chat_id, sender)
        for node in flow["nodes"]:
            for reference in node.get("credentials", {}).values():
                reference["id"] = ids[reference["name"]]
        if LOCAL:
            create_queues(flow)
        try:
            if flow["name"] in existing:
                saved = call("PATCH", f"/rest/workflows/{existing[flow['name']]}?forceSave=true",
                             flow)
            else:
                saved = call("POST", "/rest/workflows", flow)
            call("POST", f"/rest/workflows/{saved['id']}/activate",
                 {"versionId": saved["versionId"]})
            print(f"Imported and published {flow['name']}")
        except ApiError as error:
            failed.append(f"{flow['name']}: {error}")
    if failed:
        sys.exit("Not published:\n" + "\n".join(failed))


def export_flows() -> None:
    wait_until_ready()
    sign_in()
    for item in call("GET", "/rest/workflows"):
        if item.get("isArchived"):
            continue
        if not FLOW_NAME.match(item["name"]):
            print(f"Skipped, its name does not follow <service>-<action>-<channel>: {item['name']}")
            continue
        saved = call("GET", f"/rest/workflows/{item['id']}")
        # Only the definition: the rest changes on every save or names the owner of the account.
        flow = {key: saved[key] for key in ("name", "nodes", "connections", "settings")}
        for node in flow["nodes"]:
            for reference in node.get("credentials", {}).values():
                reference.pop("id", None)
        text = json.dumps(blank(flow), indent=2, ensure_ascii=False) + "\n"
        (FLOWS / f"{flow['name']}.json").write_text(text, encoding="utf-8", newline="\n")
        print(f"Exported {flow['name']}")


if __name__ == "__main__":
    actions = {"import": import_flows, "export": export_flows}
    if len(sys.argv) != 2 or sys.argv[1] not in actions:
        sys.exit("Use: flows.py import | export")
    try:
        actions[sys.argv[1]]()
    except ApiError as error:
        sys.exit(str(error))
