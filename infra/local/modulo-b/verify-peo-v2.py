"""Exercise local synthetic PEO v2 through Identity and inspect envelope metadata."""

import getpass
import json
import os
import re
import socket
import ssl
import subprocess
import sys
import urllib.error
import urllib.request
import uuid
from contextlib import contextmanager


SHARED = ["docker", "compose", "-f", "compose.yml"]
CRYPTO = ["docker", "compose", "-f", "compose.modulo-b.yml", "-f",
          "compose.modulo-b.peo.yml", "-f", "compose.modulo-b.peo-crypto.yml"]


class StageError(Exception):
    def __init__(self, stage, cause):
        super().__init__(stage)
        self.stage = stage
        self.cause = cause


@contextmanager
def stage(name):
    try:
        yield
    except StageError:
        raise
    except Exception as error:
        raise StageError(name, error) from None


def run(args, env=None):
    result = subprocess.run(args, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                            text=True, encoding="utf-8", env=env)
    return result.stdout.strip()


def request(url, body, headers=None, context=None, method="POST"):
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, method=method,
                                 headers={"Content-Type": "application/json", **(headers or {})})
    with urllib.request.urlopen(req, context=context, timeout=20) as response:
        return json.load(response)


def envelope_fingerprint(tenant, person, db_password):
    tenant = str(uuid.UUID(tenant))
    person = str(uuid.UUID(person))
    sql = ("BEGIN; SET LOCAL app.tenant_id = '" + tenant + "'; "
           "SELECT CASE WHEN substring(datos_cifrados from 1 for 4) = "
           "decode('50454f31','hex') AND octet_length(datos_cifrados) >= 44 "
           "THEN md5(datos_cifrados) ELSE 'invalid' END FROM persona WHERE id = '"
           + person + "'; COMMIT;")
    env = os.environ.copy()
    env["PGPASSWORD"] = db_password
    with stage("Conexión PostgreSQL"):
        container = run(SHARED + ["ps", "-q", "people-postgres"])
        if not container:
            raise RuntimeError("PEO database unavailable")
        result = run(["docker", "exec", "-i", "-e", "PGPASSWORD", container,
                            "psql", "-X", "-qAt", "-h", "127.0.0.1", "-U", "peo_app",
                            "-d", "people", "-v", "ON_ERROR_STOP=1", "-v", "VERBOSITY=verbose",
                            "-c", sql], env=env)
    with stage("Inspección del sobre"):
        if len(result) != 32 or any(c not in "0123456789abcdef" for c in result):
            raise RuntimeError("Stored envelope is missing or has an invalid header")
    return result


def main():
    if os.environ.get("PEO_SYNTHETIC_LOCAL") != "yes":
        raise RuntimeError("Set PEO_SYNTHETIC_LOCAL=yes only for an isolated synthetic installation")
    with stage("Validación TLS"):
        # Read the public CA mounted in the running service, not a separate project's volume.
        ca = run(CRYPTO + ["--profile", "peo", "exec", "-T", "people-service",
                           "cat", "/run/peo-crypto/keys/ca-strict.crt"])
        context = ssl.create_default_context(cadata=ca)
        port = int(os.environ.get("PEO_PORT", "8082"))
        with socket.create_connection(("localhost", port), timeout=20) as connection:
            with context.wrap_socket(connection, server_hostname="localhost"):
                pass
    with stage("Conexión PostgreSQL"):
        tenant = run(SHARED + ["exec", "-T", "identity-postgres", "psql", "-X", "-qAt", "-U",
                               "identity_local_admin", "-d", "identity", "-v", "ON_ERROR_STOP=1",
                               "-v", "VERBOSITY=verbose", "-c",
                               "SELECT institution_id FROM idn.installation WHERE singleton"])
        tenant = str(uuid.UUID(tenant))
    username = input("Local Identity emergency administrator: ")
    password = getpass.getpass("Identity password: ")
    code = getpass.getpass("Identity one-time code: ")
    identity_port = int(os.environ.get("IDENTITY_PORT", "8081"))
    with stage("Autenticación Identity"):
        session = request(f"http://127.0.0.1:{identity_port}/v1/emergency-sessions",
                          {"username": username, "password": password, "code": code})
        token = session["accessToken"]
    del password, code, session
    db_password = getpass.getpass("Local peo_app database password: ")
    base = f"https://localhost:{port}/v2/personas"
    headers = {"Authorization": "Bearer " + token}
    with stage("Registro PEO v2"):
        person = str(uuid.UUID(request(base, {"datosPersonales": "synthetic local sample 1"},
                                       headers=headers, context=context)["id"]))
    before = envelope_fingerprint(tenant, person, db_password)
    with stage("Actualización"):
        request(base + "/" + person, {"datosPersonales": "synthetic local sample 2"},
                headers=headers, context=context, method="PUT")
    with stage("Verificación final"):
        after = envelope_fingerprint(tenant, person, db_password)
        if before == after:
            raise RuntimeError("Envelope did not change after update")
    print("Synthetic registration and update succeeded; envelope header and change verified.")
    print("Header inspection does not independently authenticate or decrypt the envelope.")


def report(error):
    original = error.cause if isinstance(error, StageError) else error
    location = error.stage if isinstance(error, StageError) else "Configuración"
    cause = original.reason if isinstance(original, urllib.error.URLError) else original
    detail = f"Etapa: {location}; excepción: {type(original).__name__}"
    if cause is not original and isinstance(cause, BaseException):
        detail += f"; causa: {type(cause).__name__}"
    if isinstance(cause, ssl.SSLCertVerificationError):
        message = re.sub(r"[^A-Za-z0-9 .,:_/-]", "?", cause.verify_message or "")[:180]
        detail += f"; verify_code: {cause.verify_code}; verify_message: {message}"
    if isinstance(original, urllib.error.HTTPError):
        detail += f"; HTTP: {original.code}"
    if isinstance(original, subprocess.CalledProcessError):
        match = re.search(r"(?:ERROR|FATAL|PANIC):\s+([0-9A-Z]{5}):", original.stderr or "")
        if match:
            detail += f"; SQLSTATE: {match.group(1)}"
    print(detail, file=sys.stderr)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        report(error)
        sys.exit(1)
