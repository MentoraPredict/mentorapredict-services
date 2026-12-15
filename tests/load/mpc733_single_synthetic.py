"""Create at most one local synthetic PEO fixture through the official v2 API."""
import base64
import getpass
import json
import os
import pathlib
import sqlite3
import ssl
import subprocess
import sys
import urllib.error
import urllib.request
import uuid

ROOT = pathlib.Path(__file__).resolve().parents[2]
CA = ROOT / '.mpc733-evidence' / 'ca-bundle.pem'
IDENTITY = 'https://localhost:8081'
PEO = 'https://localhost:8082'
VALUE = 'MPC733 synthetic read fixture'
LEDGER = pathlib.Path.home() / '.local' / 'state' / 'mpc733' / 'single-fixture.sqlite'


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def request(base, path, token=None, body=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(base + path, data=None if body is None else json.dumps(body).encode(), headers=headers)
    opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=ssl.create_default_context(cafile=str(CA))))
    with opener.open(req, timeout=20) as response:
        return response.status, json.load(response)


def main():
    os.umask(0o077)
    if not CA.is_file():
        raise RuntimeError('Verified public CA bundle missing')
    raw = subprocess.run(['docker', 'inspect', '--format', '{{json .Config.Env}}', 'mentora-b-people-service-1'], capture_output=True, text=True, check=True).stdout
    config = dict(value.split('=', 1) for value in json.loads(raw) if '=' in value)
    tenant = str(uuid.UUID(config['PEO_ACADEMIA_LOCAL_POLICY_TENANT']))
    subject = str(uuid.UUID(config['PEO_ACADEMIA_LOCAL_POLICY_SUBJECT']))
    del config, raw
    LEDGER.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    with sqlite3.connect(LEDGER, timeout=10) as db:
        db.execute('PRAGMA synchronous=FULL')
        db.execute('CREATE TABLE IF NOT EXISTS fixture (singleton INTEGER PRIMARY KEY CHECK(singleton=1), tenant TEXT NOT NULL, status TEXT NOT NULL, id TEXT)')
        row = db.execute('SELECT tenant,status,id FROM fixture').fetchone()
        if row and (row[0] != tenant or row[1] != 'confirmed' or not row[2]):
            raise RuntimeError('Existing pending or mismatched fixture; reconcile manually, do not retry')
        _, methods = request(IDENTITY, '/v1/login-methods')
        local = [m for m in methods['methods'] if m['kind'] == 'LOCAL']
        if len(local) != 1:
            raise RuntimeError('LOCAL login unavailable')
        password = getpass.getpass('Password for mpcload733: ')
        _, session = request(IDENTITY, '/v1/sessions', body={'username': 'mpcload733', 'password': password, 'methodId': local[0]['id'], 'client': 'MOBILE'})
        del password
        token = session['accessToken']
        encoded = token.split('.')[1]
        claims = json.loads(base64.urlsafe_b64decode(encoded + '=' * (-len(encoded) % 4)))
        if str(uuid.UUID(claims['tid'])) != tenant or str(uuid.UUID(claims['sub'])) != subject:
            raise RuntimeError('JWT routing claims do not match active policy')
        # PEO verifies JWT signature, issuer and authorization. Never trust local decoding alone.
        if row:
            person = str(uuid.UUID(row[2]))
        else:
            db.execute('BEGIN IMMEDIATE')
            if db.execute('SELECT count(*) FROM fixture').fetchone()[0]:
                raise RuntimeError('Concurrent fixture attempt; stop')
            db.execute("INSERT INTO fixture VALUES (1, ?, 'pending', NULL)", (tenant,))
            db.commit()
            status, result = request(PEO, '/v2/personas', token=token, body={'datosPersonales': VALUE})
            if status != 201:
                raise RuntimeError('Indeterminate POST; reconcile manually')
            person = str(uuid.UUID(result['id']))
            db.execute("UPDATE fixture SET status='confirmed', id=? WHERE singleton=1 AND status='pending'", (person,))
            db.commit()
        status, result = request(PEO, '/v1/personas/' + person, token=token)
        if status != 200 or result.get('id') != person:
            raise RuntimeError('Confirmed ID not readable; investigate')
        print('Synthetic fixture ID:', person)
        print('Private inventory:', LEDGER)
        print('v1 verifies existence only; it does not prove plaintext integrity.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, RuntimeError, sqlite3.Error, subprocess.CalledProcessError, urllib.error.URLError) as error:
        print('Stopped:', type(error).__name__, file=sys.stderr)
        print('If a POST was attempted, retain the inventory and reconcile before any retry.', file=sys.stderr)
        sys.exit(1)
