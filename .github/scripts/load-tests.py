"""Prepare and summarize the load tests of .github/workflows/load-tests.yml.

  load-tests.py precheck   decides whether the environment of one laboratory can be tested now. A
                           laboratory that is off or not configured is skipped, saying why. It fails,
                           red, when the environment is there and does not answer, or the inputs of
                           the run are wrong. Without LOAD_BASE_URL it asks the account of the
                           laboratory for the address. The switch that turns off the tests of
                           production (LOAD_TESTS_PROD) is read by the workflows, not here.
  load-tests.py summary    prints the result of k6 as a table, from the file of --summary-export.
  load-tests.py result     fails when no laboratory was tested: a run that tested nothing must not
                           look like a pass.

Settings come from the environment variables; the outputs go to GITHUB_OUTPUT and the text to
GITHUB_STEP_SUMMARY, so the same code runs in the workflow and in the tests. See tests/load/README.md.
"""

import json
import math
import os
from pathlib import Path
import re
import subprocess
import ssl
import sys
import time
import urllib.error
import urllib.request
import uuid

PROFILES = ("smoke", "load", "stress")
# The environments that can be tested. Production takes the same load test as QA and the smoke one;
# the stress profile looks for the limit of the service and belongs in QA.
TARGETS = {"qa": "QA", "prod": "production"}
SCENARIOS = ("public", "sign-in", "authorized")
B_SCENARIOS = ("query", "list", "isolation", "aca_periods", "aca_structure", "aca_pagination", "aca_denial", "register", "update")
B_READS = ("query", "list", "isolation")
B_ACA_READS = ("aca_periods", "aca_structure", "aca_pagination")
B_DEFAULT_SCRIPT = "tests/load/module-b.js"
# A route that every installation answers without a token: any answer under 500 proves that the
# gateway and the service are up. A 502 or 503 is what the gateway says when the service is off.
PROBE_PATH = "/v1/login-methods"
DEFAULT_SCRIPT = "tests/load/module-a.js"
# The account the deployments create (LOAD_TEST_ACCOUNT in environment_layers.py).
TEST_ACCOUNT = "pruebascarga"
# The part of the name of the API Gateway that tells the environments apart.
API_NAMES = {"qa": "mp-stg-", "prod": "mp-prod-"}


class InputError(Exception):
    """The run was started with wrong inputs: that is a failure, not a skipped run."""


def read_inputs(env: dict) -> dict:
    target = env.get("ENTORNO", "").strip().lower() or "qa"
    if target not in TARGETS:
        raise InputError(f"ENTORNO '{target}' is unknown: use one of {', '.join(TARGETS)}.")
    profile = env.get("PROFILE", "").strip() or "smoke"
    if profile not in PROFILES:
        raise InputError(f"PROFILE '{profile}' is unknown: use one of {', '.join(PROFILES)}.")
    if target == "prod" and profile == "stress":
        raise InputError("The stress profile is not allowed in production; run it in QA.")
    module = env.get("MODULO", "A").strip().upper() or "A"
    if module not in ("A", "B"):
        raise InputError("MODULO must be A or B.")
    allowed = B_SCENARIOS if module == "B" else SCENARIOS
    defaults = B_READS if module == "B" else SCENARIOS
    scenarios = [name.strip() for name in (env.get("SCENARIOS", "").strip() or ",".join(defaults)).split(",")]
    scenarios = [name for name in scenarios if name]
    unknown = [name for name in scenarios if name not in allowed]
    if unknown or not scenarios:
        raise InputError(f"SCENARIOS must list some of {', '.join(allowed)}; got '{','.join(unknown)}'.")
    if module == "B":
        if profile not in ("smoke", "load") or (target == "prod" and profile != "smoke"):
            raise InputError("Module B production permits only smoke; stress is unavailable.")
        if len(set(scenarios)) != len(scenarios) or (profile == "smoke" and len(scenarios) > 5):
            raise InputError("Module B has duplicate or too many smoke scenarios.")
        academic = any(name.startswith("aca_") for name in scenarios)
        if academic and env.get("LOAD_B_ACA_POLICY_APPROVED") != "yes":
            raise InputError("ACA requires a separately approved remote authorization policy.")
        if "aca_denial" in scenarios:
            raise InputError("The remote ACA cross-tenant denial contract is not approved.")
        if academic:
            if env.get("LOAD_B_ACA_TENANT_ALIAS") not in ("A", "B"):
                raise InputError("ACA tenant alias must be A or B.")
            try:
                aca_ids = [str(uuid.UUID(env[f"LOAD_B_ACA_{kind}_ID"])) for kind in ("PERIOD", "LEVEL", "COURSE", "GROUP")]
                if len(set(aca_ids)) != 4:
                    raise ValueError()
            except (KeyError, ValueError, TypeError, AttributeError):
                raise InputError("ACA needs four distinct approved fixture UUIDs.") from None
        if any(name in ("register", "update") for name in scenarios):
            raise InputError("PEO writes are blocked until a durable reconciliation oracle is approved.")
    factor = env.get("RATE_FACTOR", "").strip() or "1"
    if not re.fullmatch(r"[0-9]+(\.[0-9]+)?", factor) or float(factor) <= 0:
        raise InputError("RATE_FACTOR must be a positive number.")
    script = env.get("SCRIPT", "").strip() or (B_DEFAULT_SCRIPT if module == "B" else DEFAULT_SCRIPT)
    if module == "B" and script != B_DEFAULT_SCRIPT:
        raise InputError("Module B must use tests/load/module-b.js.")
    if module == "A" and script == B_DEFAULT_SCRIPT:
        raise InputError("Select MODULO=B for the module B script.")
    # Another module adds its script under tests/load; nothing outside that folder can be run.
    if not re.fullmatch(r"tests/load/[A-Za-z0-9._/-]+\.js", script) or ".." in script.split("/"):
        raise InputError("SCRIPT must be a .js file under tests/load, for example tests/load/module-a.js.")
    return {"target": target, "profile": profile, "scenarios": scenarios, "factor": factor, "script": script, "module": module}


def normalize_url(raw: str) -> str | None:
    """The address of the API Gateway, with no trailing slash; None if it is not usable."""
    url = raw.strip().rstrip("/")
    if not re.fullmatch(r"https://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._~/-]*)?", url):
        return None
    return url


def missing_account(env: dict, scenarios: list[str]) -> list[str]:
    """What the account of the test lacks: only its password, as the user name is known."""
    if scenarios == ["public"] or env.get("LOAD_PASSWORD", "").strip():
        return []
    return ["`LOAD_PASSWORD` (secret): the password of the account of the load test"]


def discover_url(env: dict, target: str, run=subprocess.run) -> tuple[str | None, str]:
    """The address of the API Gateway of the environment, read from the account of the laboratory.

    Returns the address and an empty reason, or None and why there is none.
    """
    if env.get("PERMITIR_DESPLIEGUE_AWS", "").strip().lower() != "true":
        return None, "`PERMITIR_DESPLIEGUE_AWS` is not `true`"
    region = env.get("AWS_REGION", "").strip()
    if not re.fullmatch(r"[a-z]{2}-[a-z]+-[0-9]", region) or not env.get("AWS_ACCESS_KEY_ID", "").strip():
        return None, "there are no credentials or region of the laboratory"
    query = f"items[?starts_with(name, '{API_NAMES[target]}') && ends_with(name, '-api')].id"
    found = run(["aws", "apigateway", "get-rest-apis", "--region", region,
                 "--query", query, "--output", "text"], capture_output=True, text=True)
    if found.returncode != 0:
        return None, "the credentials do not work: the session of the laboratory probably ended"
    identifiers = found.stdout.split()
    if len(identifiers) != 1 or not re.fullmatch(r"[a-z0-9]+", identifiers[0]):
        return None, "the account has no deployed environment"
    return f"https://{identifiers[0]}.execute-api.{region}.amazonaws.com/{target}", ""


def answers(url: str, opener=urllib.request.urlopen, attempts: int = 3, wait: float = 5, sleeper=time.sleep, path: str = PROBE_PATH) -> str | None:
    """None when the address answers; otherwise why not."""
    reason = "no answer"
    for attempt in range(attempts):
        try:
            with opener(url + path, timeout=15) as response:
                code = response.status
        except urllib.error.HTTPError as error:
            code = error.code
        except (urllib.error.URLError, TimeoutError, OSError) as error:
            reason = f"{type(error).__name__}"
            code = None
        if code is not None:
            if code < 500:
                return None
            reason = f"HTTP {code}"
        if attempt + 1 < attempts:
            sleeper(wait)
    return reason


def precheck(env: dict, probe=answers, discover=discover_url, peo_probe=None) -> dict:
    """Ready to test, skipped (the laboratory is not there) or broken (it is there and fails)."""
    inputs = read_inputs(env)
    target = inputs["target"]
    label = TARGETS[target]
    decision = {"ready": False, "broken": False, "reasons": [], **inputs}
    decision["default_username"] = TEST_ACCOUNT
    if inputs["module"] == "B":
        required = ("LOAD_B_USERNAME_A", "LOAD_B_PASSWORD_A", "LOAD_B_USERNAME_B", "LOAD_B_PASSWORD_B", "LOAD_B_TENANT_A", "LOAD_B_TENANT_B", "LOAD_B_FIXTURE_JSON")
        missing = [name for name in required if not env.get(name, "").strip()]
        if missing:
            decision["reasons"] = ["Module B not configured: missing " + ", ".join(missing) + "."]
            return decision
        if any(env[f"LOAD_B_USERNAME_{a}"].strip().lower() == "rector" for a in ("A", "B")):
            raise InputError("rector cannot be a load account.")
        try:
            tenants = [str(uuid.UUID(env[f"LOAD_B_TENANT_{a}"])) for a in ("A", "B")]
            fixture = json.loads(env["LOAD_B_FIXTURE_JSON"])
            if tenants[0] == tenants[1] or set(fixture) != {"A", "B"} or any(not isinstance(fixture[a], list) or len(fixture[a]) != 100 for a in ("A", "B")):
                raise ValueError()
            ids = [str(uuid.UUID(value)) for a in ("A", "B") for value in fixture[a]]
            if len(set(ids)) != 200:
                raise ValueError()
        except (ValueError, TypeError, AttributeError, KeyError):
            raise InputError("Module B needs distinct tenant UUIDs and 100 distinct fixture UUIDs per tenant.") from None
        missing = []
    else:
        missing = missing_account(env, inputs["scenarios"])
    if missing:
        decision["reasons"] = [f"The environment is not configured. Missing: {'; '.join(missing)}."]
        return decision
    raw = env.get("LOAD_BASE_URL", "").strip()
    explicit_b = ("LOAD_B_PEO_URL", "LOAD_B_IDENTITY_URL_A", "LOAD_B_IDENTITY_URL_B")
    if not raw and inputs["module"] == "B" and all(env.get(key, "").strip() for key in explicit_b):
        raw = env["LOAD_B_IDENTITY_URL_A"].strip()
    if not raw:
        raw, why = discover(env, target)
        if raw is None:
            decision["reasons"] = [f"{label} has no address to test: {why}."]
            return decision
        # The logs of the repository are public: the address found is not printed in them.
        print(f"::add-mask::{raw}")
    url = normalize_url(raw)
    if url is None:
        raise InputError("LOAD_BASE_URL must be an https address with no credentials, for example https://abc.execute-api.us-east-1.amazonaws.com/qa.")
    decision["base_url"] = url
    if inputs["module"] == "B":
        # Identity may use the discovered Gateway or explicit, independently approved HTTPS origins.
        for key in ("LOAD_B_PEO_URL", "LOAD_B_IDENTITY_URL_A", "LOAD_B_IDENTITY_URL_B"):
            value = env.get(key, "").strip() or url
            normalized = normalize_url(value)
            if not normalized or ".." in normalized.split("/"):
                raise InputError(f"{key} must be an HTTPS URL without credentials or traversal.")
            decision[key.lower()] = normalized
            print(f"::add-mask::{normalized}")
    failure = probe(decision["load_b_identity_url_a"] if inputs["module"] == "B" else url)
    if not failure and inputs["module"] == "B":
        failure = probe(decision["load_b_identity_url_b"])
    if not failure and inputs["module"] == "B" and peo_probe is not None:
        failure = peo_probe(decision["load_b_peo_url"])
    if failure:
        decision["broken"] = True
        decision["reasons"] = [f"{label} is deployed but does not answer ({failure}). Is the laboratory on?"]
        return decision
    decision["ready"] = True
    return decision


def write_outputs(decision: dict, output_path: str | None, summary_path: str | None, laboratory: str) -> None:
    label = TARGETS[decision["target"]]
    if output_path:
        with open(output_path, "a", encoding="utf-8") as output:
            output.write(f"module={decision['module']}\n")
            for key in ("load_b_peo_url", "load_b_identity_url_a", "load_b_identity_url_b"):
                if key in decision:
                    output.write(f"{key}={decision[key]}\n")
            output.write(f"ready={'true' if decision['ready'] else 'false'}\n")
            output.write(f"target={decision['target']}\n")
            output.write(f"script={decision['script']}\n")
            output.write(f"base_url={decision.get('base_url', '')}\n")
            output.write(f"default_username={decision['default_username']}\n")
            output.write(f"profile={decision['profile']}\n")
            output.write(f"scenarios={','.join(decision['scenarios'])}\n")
            output.write(f"factor={decision['factor']}\n")
    if decision["ready"]:
        return
    state = "failed" if decision["broken"] else "skipped"
    if summary_path:
        lines = [f"## Load tests of {label} {laboratory}: {state}", ""]
        lines += [f"- {reason}" for reason in decision["reasons"]]
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("\n".join(lines) + "\n")
    kind = "error" if decision["broken"] else "notice"
    print(f"::{kind} title=Load tests of laboratory {laboratory} {state}::{decision['reasons'][0]}")


def tested(folder: Path) -> bool:
    return folder.is_dir() and any(folder.rglob("summary.json"))


def metric(metrics: dict, name: str, key: str):
    """Reads a metric of the export of k6, which keeps the values at the top level or under 'values'."""
    data = metrics.get(name) or {}
    return (data.get("values") or data).get(key)


def format_value(value, unit: str = "") -> str:
    if value is None:
        return "n/a"
    return f"{value:.0f} ms" if unit == "ms" else f"{value * 100:.2f} %" if unit == "%" else f"{value:.0f}"


def summarize(path: Path, laboratory: str, profile: str, label: str = "QA") -> str:
    metrics = json.loads(path.read_text(encoding="utf-8")).get("metrics", {})
    rows = [
        ("Requests", format_value(metric(metrics, "http_reqs", "count"))),
        ("Failed requests", format_value(metric(metrics, "http_req_failed", "rate") or metric(metrics, "http_req_failed", "value"), "%")),
        ("Checks passed", format_value(metric(metrics, "checks", "rate") or metric(metrics, "checks", "value"), "%")),
        ("Duration p95", format_value(metric(metrics, "http_req_duration", "p(95)"), "ms")),
        ("Duration p99", format_value(metric(metrics, "http_req_duration", "p(99)"), "ms")),
        ("Dropped iterations", format_value(metric(metrics, "dropped_iterations", "count"))),
    ]
    lines = [f"## Load tests of {label} {laboratory}, profile `{profile}`", "", "| Measure | Value |", "| --- | --- |"]
    lines += [f"| {name} | {value} |" for name, value in rows]
    lines += ["", "The limits come from DOC-REQ-07 (see tests/load/README.md). The job fails when k6 reports a threshold crossed."]
    return "\n".join(lines) + "\n"


def sanitize_summary(source: Path, destination: Path) -> None:
    """Allow only aggregate numeric metrics; drop URLs, checks text, tags and setup data."""
    summary = json.loads(source.read_text(encoding="utf-8"))
    allowed_exact = {"http_reqs", "http_req_failed", "checks", "http_req_duration", "iterations", "vus", "vus_max", "peo_isolation_violations", "peo_write_indeterminate"}
    allowed_fields = {"count", "rate", "value", "passes", "fails", "avg", "min", "max", "med", "p(95)", "p(99)"}
    result = {}
    for name, data in summary.get("metrics", {}).items():
        if name not in allowed_exact and not re.fullmatch(r"peo_(?:end_to_end_ms|http_5xx|samples)\{operation:(?:query|list|isolation|aca_periods|aca_structure|aca_pagination|aca_denial)\}", name):
            continue
        if not isinstance(data, dict):
            continue
        values = data.get("values") if isinstance(data.get("values"), dict) else data
        result[name] = {k: v for k, v in values.items() if k in allowed_fields and type(v) in (int, float) and math.isfinite(v)}
    if not result:
        raise ValueError("No allowed metrics in summary")
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps({"metrics": result}, sort_keys=True), encoding="utf-8")


def summarize_b(path: Path, laboratory: str, profile: str, label: str) -> str:
    metrics = json.loads(path.read_text(encoding="utf-8")).get("metrics", {})
    lines = [f"## Module B {label} {laboratory}, profile `{profile}`", "", "| Operation | Samples | req/s | p50 | p95 | p99 | 5xx |", "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for name in B_READS + B_ACA_READS:
        suffix = "{operation:" + name + "}"
        def show(value, fmt):
            return "n/a" if value is None else format(value, fmt)
        samples = "peo_samples" + suffix
        latency = "peo_end_to_end_ms" + suffix
        errors = metric(metrics, "peo_http_5xx" + suffix, "value")
        lines.append(f"| {name} | {show(metric(metrics, samples, 'count'), '.0f')} | {show(metric(metrics, samples, 'rate'), '.2f')} | {show(metric(metrics, latency, 'med'), '.1f')} | {show(metric(metrics, latency, 'p(95)'), '.1f')} | {show(metric(metrics, latency, 'p(99)'), '.1f')} | {show(None if errors is None else errors * 100, '.2f')}% |")
    lines += ["", "Latencies are client wall time in ms; absence of samples is not a pass. ACA QA/production and write integrity remain blocked by their contracts."]
    return "\n".join(lines) + "\n"

def main(argv: list[str], env: dict) -> int:
    if len(argv) != 2 or argv[1] not in ("precheck", "summary", "result", "sanitize"):
        print(__doc__)
        return 2
    if argv[1] == "sanitize":
        try:
            sanitize_summary(Path(env["RAW_SUMMARY"]), Path(env.get("SUMMARY_FILE", "tests/load/results/summary.json")))
        except (KeyError, OSError, ValueError, TypeError):
            print("::error::Cannot sanitize module B summary.")
            return 1
        return 0
    if argv[1] == "result":
        if tested(Path(env.get("RESULTS_FOLDER", "results"))):
            return 0
        if env.get("ALLOW_EMPTY_QA_PR") == "true" and (env.get("ENTORNO", "qa").strip().lower() or "qa") == "qa":
            print("::notice::QA is not configured; load was not run and is not validated.")
            if env.get("GITHUB_STEP_SUMMARY"):
                with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
                    summary.write("## Load tests: not run\n\nNo QA was configured; no performance result is claimed.\n")
            return 0
        print("::error title=Load tests not run::No laboratory could be tested. Turn one on, with "
              "its QA deployed, and run the failed jobs again. Each job says why it was skipped.")
        return 1
    laboratory = env.get("LABORATORIO", "A")
    if argv[1] == "precheck":
        try:
            if env.get("MODULO", "A").strip().upper() == "B":
                try:
                    pem = env.get("LOAD_B_CA_PEM", "").strip()
                    context = ssl.create_default_context(cadata=pem) if pem else ssl.create_default_context()
                except (ssl.SSLError, ValueError):
                    raise InputError("LOAD_B_CA_PEM must contain a valid public CA certificate.") from None
                def open_tls(url, timeout):
                    return urllib.request.urlopen(url, timeout=timeout, context=context)
                def identity_probe(url):
                    return answers(url, opener=open_tls)
                def people_probe(url):
                    return answers(url, opener=open_tls, path="/v1/personas")
                decision = precheck(env, probe=identity_probe, peo_probe=people_probe)
            else:
                decision = precheck(env)
        except InputError as error:
            print(f"::error::{error}")
            return 1
        write_outputs(decision, env.get("GITHUB_OUTPUT"), env.get("GITHUB_STEP_SUMMARY"), laboratory)
        return 1 if decision["broken"] else 0
    path = Path(env.get("SUMMARY_FILE", "tests/load/results/summary.json"))
    if not path.exists():
        print("::warning::k6 did not write its summary.")
        return 0
    label = TARGETS.get(env.get("ENTORNO", "").strip().lower() or "qa", "QA")
    text = (summarize_b if env.get("MODULO") == "B" else summarize)(path, laboratory, env.get("PROFILE", "smoke"), label)
    if env.get("GITHUB_STEP_SUMMARY"):
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write(text)
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv, dict(os.environ)))
