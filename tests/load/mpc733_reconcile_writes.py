"""Classify a durable write journal; never claims plaintext integrity or unknown POST outcomes."""
import argparse
import collections
import getpass
import json
import os
import pathlib
import sqlite3
import ssl
import sys
import urllib.request
import uuid

ROOT = pathlib.Path(__file__).resolve().parents[2]
CA = ROOT / '.mpc733-evidence' / 'ca-bundle.pem'


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def classify(rows, read_id):
    counts = collections.Counter()
    registered = {}
    updates = []
    for key, kind, status, person, _ in rows:
        if status != 'confirmed':
            counts['indeterminate'] += 1
            continue
        if not person:
            counts['invalid'] += 1
            continue
        person = str(uuid.UUID(person))
        if kind == 'register' and key.endswith('-r'):
            if person in registered.values():
                counts['duplicate_ids'] += 1
            registered[key[:-2]] = person
        elif kind == 'update' and key.endswith('-u'):
            updates.append((key[:-2], person))
        else:
            counts['invalid'] += 1
    for key, person in updates:
        if registered.get(key) != person:
            counts['update_unmatched'] += 1
        else:
            counts['update_acknowledged'] += 1
    for person in registered.values():
        if read_id(person):
            counts['registered_exists'] += 1
        else:
            counts['registered_missing_or_unreadable'] += 1
    counts['registered_confirmed'] = len(registered)
    counts['plaintext_integrity'] = 'unverified: no authorized read or version oracle'
    counts['indeterminate_resolution'] = 'blocked: POST has no idempotency key or searchable synthetic marker'
    return dict(counts)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('journal', type=pathlib.Path)
    args = parser.parse_args()
    if not args.journal.is_file() or not CA.is_file():
        raise RuntimeError('Journal or verified CA bundle missing')
    with sqlite3.connect(args.journal.resolve().as_uri() + '?mode=ro', uri=True) as db:
        rows = db.execute('SELECT key,kind,status,person_id,http_status FROM operations ORDER BY key').fetchall()
    if not rows:
        raise RuntimeError('Journal is empty')
    opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=ssl.create_default_context(cafile=str(CA))))
    def api(url, body=None, token=None):
        headers = {'Content-Type': 'application/json'}
        if token:
            headers['Authorization'] = 'Bearer ' + token
        req = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(), headers=headers)
        with opener.open(req, timeout=20) as response:
            return json.load(response)
    methods = api('https://localhost:8081/v1/login-methods')
    local = [x for x in methods['methods'] if x['kind'] == 'LOCAL']
    if len(local) != 1:
        raise RuntimeError('LOCAL method unavailable')
    password = getpass.getpass('Password for mpcload733: ')
    session = api('https://localhost:8081/v1/sessions', {'username': 'mpcload733', 'password': password, 'methodId': local[0]['id'], 'client': 'MOBILE'})
    del password
    def read_id(person):
        try:
            return api('https://localhost:8082/v1/personas/' + person, token=session['accessToken']).get('id') == person
        except (OSError, ValueError):
            return False
    report = classify(rows, read_id)
    print(json.dumps(report, sort_keys=True))
    # Even zero missing rows cannot establish plaintext integrity.
    print('Reconciliation is incomplete without the approved integrity oracle.', file=sys.stderr)
    return 2


if __name__ == '__main__':
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyError, RuntimeError, sqlite3.Error) as error:
        print('Reconciliation stopped:', type(error).__name__, file=sys.stderr)
        sys.exit(1)
