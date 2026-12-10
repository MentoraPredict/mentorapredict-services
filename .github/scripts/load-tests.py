"""Prepare and summarize the load tests of .github/workflows/load-tests.yml.

  load-tests.py precheck   decides whether the load tests can run now. It fails, red, when they cannot:
                           the environment is not configured, the laboratory is off or its API does not
                           answer, or the inputs of the run are wrong. A run that tested nothing must
                           not look like a pass. The switch that turns off the tests of production (the
                           variable LOAD_TESTS_PROD) is read by the workflows, not here.
  load-tests.py summary    prints the result of k6 as a table, from the file of --summary-export.

Settings come from the environment variables; the outputs go to GITHUB_OUTPUT and the text to
GITHUB_STEP_SUMMARY, so the same code runs in the workflow and in the tests. See tests/load/README.md.
"""

import json
import os
from pathlib import Path
import re
import sys
import time
import urllib.error
import urllib.request

PROFILES = ("smoke", "load", "stress")
# The environments that can be tested. Production only takes the smoke profile: a minute of light,
# read-mostly traffic that proves it answers; the heavier profiles look for the limit and belong in QA.
TARGETS = {"qa": "QA", "prod": "production"}
SCENARIOS = ("public", "sign-in", "authorized")
# A route that every installation answers without a token: any answer under 500 proves that the
# gateway and the service are up. A 502 or 503 is what the gateway says when the service is off.
PROBE_PATH = "/v1/login-methods"
DEFAULT_SCRIPT = "tests/load/module-a.js"


class InputError(Exception):
    """The run was started with wrong inputs: that is a failure, not a skipped run."""


def read_inputs(env: dict) -> dict:
    target = env.get("ENTORNO", "").strip().lower() or "qa"
    if target not in TARGETS:
        raise InputError(f"ENTORNO '{target}' is unknown: use one of {', '.join(TARGETS)}.")
    profile = env.get("PROFILE", "").strip() or "smoke"
    if profile not in PROFILES:
        raise InputError(f"PROFILE '{profile}' is unknown: use one of {', '.join(PROFILES)}.")
    if target == "prod" and profile != "smoke":
        raise InputError("In production only the smoke profile is allowed; run the heavier ones in QA.")
    scenarios = [name.strip() for name in (env.get("SCENARIOS", "").strip() or ",".join(SCENARIOS)).split(",")]
    scenarios = [name for name in scenarios if name]
    unknown = [name for name in scenarios if name not in SCENARIOS]
    if unknown or not scenarios:
        raise InputError(f"SCENARIOS must list some of {', '.join(SCENARIOS)}; got '{','.join(unknown)}'.")
    factor = env.get("RATE_FACTOR", "").strip() or "1"
    if not re.fullmatch(r"[0-9]+(\.[0-9]+)?", factor) or float(factor) <= 0:
        raise InputError("RATE_FACTOR must be a positive number.")
    script = env.get("SCRIPT", "").strip() or DEFAULT_SCRIPT
    # Another module adds its script under tests/load; nothing outside that folder can be run.
    if not re.fullmatch(r"tests/load/[A-Za-z0-9._/-]+\.js", script) or ".." in script.split("/"):
        raise InputError("SCRIPT must be a .js file under tests/load, for example tests/load/module-a.js.")
    return {"target": target, "profile": profile, "scenarios": scenarios, "factor": factor, "script": script}


def normalize_url(raw: str) -> str | None:
    """The address of the API Gateway, with no trailing slash; None if it is not usable."""
    url = raw.strip().rstrip("/")
    if not re.fullmatch(r"https://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._~/-]*)?", url):
        return None
    return url


def missing_settings(env: dict, scenarios: list[str], label: str = "QA") -> list[str]:
    missing = []
    if not env.get("LOAD_BASE_URL", "").strip():
        missing.append(f"`LOAD_BASE_URL` (variable): the address of the API Gateway of {label}")
    if scenarios != ["public"]:
        for name in ("LOAD_USERNAME", "LOAD_PASSWORD"):
            if not env.get(name, "").strip():
                missing.append(f"`{name}` (secret): the account of the load test")
    return missing


def answers(url: str, opener=urllib.request.urlopen, attempts: int = 3, wait: float = 5, sleeper=time.sleep) -> str | None:
    """None when the address answers; otherwise why not."""
    reason = "no answer"
    for attempt in range(attempts):
        try:
            with opener(url + PROBE_PATH, timeout=15) as response:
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


def precheck(env: dict, probe=answers) -> dict:
    inputs = read_inputs(env)
    label = TARGETS[inputs["target"]]
    missing = missing_settings(env, inputs["scenarios"], label)
    if missing:
        reasons = [f"The environment is not configured yet. Missing: {'; '.join(missing)}."]
        return {"ready": False, "reasons": reasons, **inputs}
    url = normalize_url(env["LOAD_BASE_URL"])
    if url is None:
        raise InputError("LOAD_BASE_URL must be an https address with no credentials, for example https://abc.execute-api.us-east-1.amazonaws.com/qa.")
    failure = probe(url)
    if failure:
        return {
            "ready": False,
            "reasons": [f"{label} does not answer at the address of `LOAD_BASE_URL` ({failure}). Is the laboratory on, and is it deployed?"],
            "base_url": url,
            **inputs,
        }
    return {"ready": True, "reasons": [], "base_url": url, **inputs}


def write_outputs(decision: dict, output_path: str | None, summary_path: str | None, laboratory: str) -> None:
    label = TARGETS[decision["target"]]
    if output_path:
        with open(output_path, "a", encoding="utf-8") as output:
            output.write(f"ready={'true' if decision['ready'] else 'false'}\n")
            output.write(f"target={decision['target']}\n")
            output.write(f"base_url={decision.get('base_url', '')}\n")
            output.write(f"profile={decision['profile']}\n")
            output.write(f"scenarios={','.join(decision['scenarios'])}\n")
            output.write(f"factor={decision['factor']}\n")
    if summary_path and not decision["ready"]:
        lines = [f"## Load tests of {label} {laboratory}: not run", ""]
        lines += [f"- {reason}" for reason in decision["reasons"]]
        lines += ["", "The job fails on purpose: a run that tested nothing is not a pass. Configure the environment or start the laboratory and run the workflow again."]
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("\n".join(lines) + "\n")
    if not decision["ready"]:
        print(f"::error title=Load tests not run::{decision['reasons'][0]}")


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


def main(argv: list[str], env: dict) -> int:
    if len(argv) != 2 or argv[1] not in ("precheck", "summary"):
        print(__doc__)
        return 2
    laboratory = env.get("LABORATORIO", "A")
    if argv[1] == "precheck":
        try:
            decision = precheck(env)
        except InputError as error:
            print(f"::error::{error}")
            return 1
        write_outputs(decision, env.get("GITHUB_OUTPUT"), env.get("GITHUB_STEP_SUMMARY"), laboratory)
        return 0 if decision["ready"] else 1
    path = Path(env.get("SUMMARY_FILE", "tests/load/results/summary.json"))
    if not path.exists():
        print("::warning::k6 did not write its summary.")
        return 0
    label = TARGETS.get(env.get("ENTORNO", "").strip().lower() or "qa", "QA")
    text = summarize(path, laboratory, env.get("PROFILE", "smoke"), label)
    if env.get("GITHUB_STEP_SUMMARY"):
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write(text)
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv, dict(os.environ)))
