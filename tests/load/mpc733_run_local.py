"""Run one-tenant local PEO/ACA reads; prompts privately, writes evidence in WSL home."""
import getpass
import json
import os
import pathlib
import re
import subprocess
import sqlite3
import ssl
import urllib.request
import sys
import threading
import time
import uuid
from datetime import datetime, timezone

ROOT = pathlib.Path(__file__).resolve().parents[2]
CA = ROOT / '.mpc733-evidence' / 'ca-bundle.pem'
K6 = pathlib.Path.home() / '.local' / 'bin' / 'k6'
SCRIPT = ROOT / 'tests' / 'load' / 'module-b-local-read-smoke.js'
CONTAINERS = ['mentora-b-people-service-1', 'mentora-b-academic-service-1', 'mentora-people-postgres', 'mentora-b-academic-postgres-1']


def service_env(container):
    raw = subprocess.run(['docker', 'inspect', '--format', '{{json .Config.Env}}', container], check=True, capture_output=True, text=True).stdout
    return dict(item.split('=', 1) for item in json.loads(raw) if '=' in item)


def stats(stop, path):
    with path.open('w', encoding='utf-8') as output:
        while not stop.is_set():
            result = subprocess.run(['docker', 'stats', '--no-stream', '--format', '{{json .}}', *CONTAINERS], capture_output=True, text=True)
            output.write(json.dumps({'utc': datetime.now(timezone.utc).isoformat(), 'exit_code': result.returncode, 'data': result.stdout.splitlines()}) + '\n')
            output.flush()
            stop.wait(5)


def checks_passed(report):
    checks = report.get('metrics', {}).get('checks', {})
    return checks.get('passes', 0) > 0 and checks.get('fails', 0) == 0


def run_profile(profile, env, evidence):
    summary = evidence / (profile + '-summary.json')
    log = evidence / (profile + '-k6.log')
    metrics = evidence / (profile + '-metrics.jsonl')
    local_env = dict(env, PROFILE=profile)
    args = [str(K6), 'run', '--summary-export', str(summary), '--out', 'json=' + str(metrics), str(SCRIPT)]
    stop = threading.Event()
    thread = threading.Thread(target=stats, args=(stop, evidence / (profile + '-saturation.jsonl')), daemon=True)
    thread.start()
    print('Running ' + profile + '; evidence: ' + str(evidence), flush=True)
    try:
        with log.open('w', encoding='utf-8') as output:
            process = subprocess.Popen(args, cwd=str(ROOT), env=local_env, stdout=output, stderr=subprocess.STDOUT)
            while process.poll() is None:
                time.sleep(15)
                print(profile + ' in progress', flush=True)
        if process.returncode != 0 or not summary.is_file():
            print(profile + ' failed; see private log; stopping.', flush=True)
            return False
        report = json.loads(summary.read_text(encoding='utf-8'))
        if not checks_passed(report):
            print(profile + ' checks missing or failed; stopping.', flush=True)
            return False
        print(profile + ' completed successfully.', flush=True)
        return True
    finally:
        stop.set()
        thread.join(timeout=15)


def main():
    os.umask(0o077)
    if not K6.is_file() or not CA.is_file():
        raise RuntimeError('Installed k6 or public CA bundle missing')
    peo, aca = service_env(CONTAINERS[0]), service_env(CONTAINERS[1])
    tenant = str(uuid.UUID(peo['PEO_ACADEMIA_LOCAL_POLICY_TENANT']))
    subject = str(uuid.UUID(peo['PEO_ACADEMIA_LOCAL_POLICY_SUBJECT']))
    if str(uuid.UUID(aca['ACA_GRPC_LOCAL_POLICY_TENANT'])) != tenant or str(uuid.UUID(aca['ACA_GRPC_LOCAL_POLICY_SUBJECT'])) != subject:
        raise RuntimeError('Active PEO/ACA local policy mismatch')
    ledger = pathlib.Path.home() / '.local' / 'state' / 'mpc733' / 'single-fixture.sqlite'
    if not ledger.is_file():
        raise RuntimeError('Synthetic fixture inventory missing')
    with sqlite3.connect(ledger.resolve().as_uri() + '?mode=ro', uri=True) as db:
        row = db.execute('SELECT tenant,status,id FROM fixture WHERE singleton=1').fetchone()
    if not row or row[0] != tenant or row[1] != 'confirmed':
        raise RuntimeError('Fixture inventory is not confirmed for the active tenant')
    person = str(uuid.UUID(row[2]))
    password = getpass.getpass('Password for mpcload733: ')
    if not password:
        raise RuntimeError('Empty password')
    context = ssl.create_default_context(cafile=str(CA))
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None
    opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=context))
    def api(url, body=None, token=None):
        headers = {'Content-Type': 'application/json'}
        if token:
            headers['Authorization'] = 'Bearer ' + token
        req = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(), headers=headers)
        with opener.open(req, timeout=20) as response:
            return json.load(response)
    methods = api('https://localhost:8081/v1/login-methods')
    local = [method for method in methods['methods'] if method['kind'] == 'LOCAL']
    if len(local) != 1:
        raise RuntimeError('LOCAL login method unavailable')
    session = api('https://localhost:8081/v1/sessions', {'username': 'mpcload733', 'password': password, 'methodId': local[0]['id'], 'client': 'MOBILE'})
    token = session['accessToken']
    if api('https://localhost:8082/v1/personas/' + person, token=token).get('id') != person:
        raise RuntimeError('Synthetic PEO fixture not readable')
    periods = api('https://localhost:8082/v1/academico/periodos', token=token)
    expected_period = '018f0000-0000-7000-8001-000000000001'
    found = [p for p in periods.get('elementos', []) if p.get('id') == expected_period and p.get('codigo') == 'LOCAL-2026']
    if len(found) != 1:
        raise RuntimeError('Expected synthetic ACA seed period missing from first page')
    period = expected_period
    del token, session, methods, local, found, periods
    evidence = pathlib.Path.home() / '.local' / 'state' / 'mpc733' / datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    evidence.mkdir(mode=0o700, parents=True, exist_ok=False)
    env = dict(os.environ, TARGET_ENV='local', PEO_URL='https://localhost:8082', IDENTITY_URL_A='https://localhost:8081',
               TENANT_A=tenant, ACA_SUBJECT_ID=subject, PEO_PERSON_ID=person, ACA_PERIOD_ID=period,
               LOAD_USERNAME_A='mpcload733', LOAD_PASSWORD_A=password, SSL_CERT_FILE=str(CA))
    del password, peo, aca
    try:
        if not run_profile('smoke', env, evidence):
            raise RuntimeError('Smoke failed; load was not started')
        if not run_profile('load', env, evidence):
            raise RuntimeError('Load failed; inspect private evidence')
    finally:
        env.pop('LOAD_PASSWORD_A', None)
    print('Evidence directory: ' + str(evidence), flush=True)


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, RuntimeError, subprocess.CalledProcessError) as error:
        print('Stopped: ' + type(error).__name__ + ': ' + str(error), file=sys.stderr)
        sys.exit(1)
