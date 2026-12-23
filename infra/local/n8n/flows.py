"""Loads the flows of gitops/n8n-flujos into an n8n, and exports them back.

    python infra/local/n8n/flows.py import
    python infra/local/n8n/flows.py export
    python infra/local/n8n/flows.py queues <instance id of the RabbitMQ broker>
    python infra/local/n8n/flows.py try <instance id of the RabbitMQ broker>

It talks to the web API of n8n, so it works the same with the local n8n and with the one in AWS
through its tunnel: set N8N_URL for the latter. Secrets never pass through this script: their
credentials are created empty and are filled in the editor. A credential that already exists is
left as it is.

The last two actions are for AWS, where RabbitMQ publishes no management port: they run its command
line tool inside the broker through Session Manager (AWS CLI, region from AWS_REGION). "queues"
declares the queues the flows need and "try" publishes the simulated notice. The user and password
of RabbitMQ stay on the instance.
"""

import base64
import functools
import getpass
import http.cookiejar
import json
import os
import re
import secrets
import shlex
import subprocess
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


@functools.cache
def broker_login() -> tuple[str, str]:
    """User and password of the local RabbitMQ. Compose sets them in its container, from
    RABBITMQ_USER and RABBITMQ_PASSWORD; those variables win if this shell has them."""
    user, password = os.environ.get("RABBITMQ_USER"), os.environ.get("RABBITMQ_PASSWORD")
    if user and password:
        return user, password
    command = ["docker", "exec", "mentora-rabbitmq", "printenv",
               "RABBITMQ_DEFAULT_USER", "RABBITMQ_DEFAULT_PASS"]
    try:
        result = subprocess.run(command, capture_output=True, text=True, check=False)
    except FileNotFoundError:
        result = None
    values = result.stdout.splitlines() if result and result.returncode == 0 else []
    if len(values) != 2:
        sys.exit("Start the local rabbitmq with compose, or set RABBITMQ_USER and RABBITMQ_PASSWORD.")
    return user or values[0], password or values[1]


def credentials() -> list[dict]:
    rabbitmq = {"hostname": setting("RABBITMQ_HOST", "rabbitmq"), "port": 5672, "vhost": "/",
                "ssl": False}
    if LOCAL:  # Elsewhere they are secrets and are typed by hand.
        user, password = broker_login()
        rabbitmq |= {"username": user, "password": password}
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
    login = ":".join(broker_login()).encode("utf-8")
    request = urllib.request.Request(
        f"http://127.0.0.1:{port}/api/queues/%2F/{name}", method="PUT",
        data=json.dumps({"durable": True, "arguments": {"x-queue-type": "quorum"} | arguments}).encode("utf-8"),
        headers={"content-type": "application/json",
                 "authorization": "Basic " + base64.b64encode(login).decode("ascii")})
    with urllib.request.urlopen(request, timeout=60):
        pass


def queues_of(flow: dict) -> dict[str, dict]:
    """The queues a flow needs, each with its arguments besides the quorum type."""
    queues = {}
    for node in flow["nodes"]:
        if node["type"] == "n8n-nodes-base.rabbitmqTrigger":
            queue = node["parameters"]["queue"]
            queues[queue] = {}
            # What waits a minute here goes back to the queue.
            queues[f"{queue}.retry.1m"] = {
                "x-message-ttl": 60000, "x-dead-letter-exchange": "",
                "x-dead-letter-routing-key": queue}
            # The dead letter queue of the service keeps 14 days (DOC-ARQ-05).
            queues[f"q.{queue.split('.')[1]}.dlq"] = {"x-message-ttl": 14 * 86400 * 1000}
    return queues


def create_queues(flow: dict) -> None:
    """A trigger whose queue is missing is not published. Only for the local RabbitMQ."""
    for name, arguments in queues_of(flow).items():
        declare_queue(name, arguments)


def admin_command(*arguments: str) -> str:
    """rabbitmqadmin with the user of the broker, which only its container knows."""
    return ('rabbitmqadmin --non-interactive -u "$RABBITMQ_DEFAULT_USER" '
            '-p "$RABBITMQ_DEFAULT_PASS" ' + shlex.join(arguments))


def in_broker(commands: list[str]) -> str:
    """A shell line for the host of the broker that runs the commands in its container."""
    return ("docker exec $(docker ps -qf label=com.amazonaws.ecs.container-name=rabbitmq) "
            "sh -c " + shlex.quote(" && ".join(commands)))


def declarations() -> list[str]:
    queues = {}
    for file in sorted(FLOWS.glob("*.json")):
        queues |= queues_of(json.loads(file.read_text(encoding="utf-8")))
    return [admin_command("declare", "queue", "--name", name, "--type", "quorum", "--durable",
                          "true", "--arguments", json.dumps(arguments))
            for name, arguments in queues.items()]


def simulated_notice() -> list[str]:
    notice = json.loads(Path(__file__).with_name("invitation-notice.json")
                        .read_text(encoding="utf-8"))
    return [admin_command("publish", "message", "--routing-key", "q.itg.avisar-invitacion",
                          "--payload", json.dumps(notice), "--properties", '{"delivery_mode": 2}')]


def aws(*arguments: str) -> str:
    command = ["aws", "--region", os.environ.get("AWS_REGION") or "us-east-1", *arguments]
    result = subprocess.run(command, capture_output=True, text=True, check=False)
    if result.returncode:
        sys.exit(result.stderr.strip())
    return result.stdout


def run_on_broker(instance: str, commands: list[str]) -> None:
    sent = json.loads(aws(
        "ssm", "send-command", "--instance-ids", instance, "--document-name",
        "AWS-RunShellScript", "--parameters", json.dumps({"commands": [in_broker(commands)]})))
    identifier = sent["Command"]["CommandId"]
    for _ in range(60):
        time.sleep(3)
        state = json.loads(aws("ssm", "list-command-invocations", "--command-id", identifier,
                               "--details"))["CommandInvocations"]
        if state and state[0]["Status"] not in ("Pending", "InProgress", "Delayed"):
            print(state[0]["CommandPlugins"][0]["Output"].strip())
            if state[0]["Status"] != "Success":
                sys.exit(f"The command on the broker ended as {state[0]['Status']}.")
            return
    sys.exit("The broker did not answer in three minutes.")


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
    local_actions = {"import": import_flows, "export": export_flows}
    broker_actions = {"queues": declarations, "try": simulated_notice}
    if len(sys.argv) == 3 and sys.argv[1] in broker_actions:
        run_on_broker(sys.argv[2], broker_actions[sys.argv[1]]())
        print("Done.")
    elif len(sys.argv) == 2 and sys.argv[1] in local_actions:
        try:
            local_actions[sys.argv[1]]()
        except ApiError as error:
            sys.exit(str(error))
    else:
        sys.exit("Use: flows.py import | export | queues <instance id> | try <instance id>")
