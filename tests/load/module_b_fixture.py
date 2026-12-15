"""MPC-730 PEO fixture: fail closed on uncertain writes. Standard library only."""
import argparse
import base64
import getpass
import hashlib
import json
import sqlite3
import ssl
import urllib.error
import urllib.request
import uuid
from pathlib import Path
from urllib.parse import urlsplit

MANIFEST = Path(__file__).with_name('module-b-seed.json')


def call(base, ca, token, path, body=None):
    url = urlsplit(base)
    if url.scheme != 'https' or not url.hostname or url.username or url.password or url.query or url.fragment or url.path not in ('', '/'):
        raise ValueError('PEO base must be an HTTPS origin')
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(base.rstrip('/') + path, data=data,
                                 headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None
    opener = urllib.request.build_opener(urllib.request.HTTPSHandler(context=ssl.create_default_context(cafile=ca)), NoRedirect())
    try:
        with opener.open(req, timeout=20) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as exc:
        return exc.code, None


def prepare(db, endpoints, manifest):
    if set(endpoints) != {'A', 'B'} or any(set(endpoints[a]) != {'base', 'ca', 'tenant'} for a in ('A', 'B')):
        raise ValueError('Configuration must contain only base, ca and tenant for A and B')
    for alias in ('A', 'B'):
        url = urlsplit(endpoints[alias]['base'])
        if url.scheme != 'https' or not url.hostname or url.username or url.password or url.query or url.fragment or url.path not in ('', '/'):
            raise ValueError('PEO base must be an HTTPS origin')
    if endpoints['A']['base'].rstrip('/').lower() != endpoints['B']['base'].rstrip('/').lower():
        raise ValueError('Both tenants must use the same PEO origin')
    if endpoints['A']['ca'] != endpoints['B']['ca']:
        raise ValueError('Both tenants must use the same PEO trust anchor')
    tenants = manifest['tenants']
    if [x['alias'] for x in tenants] != ['A', 'B'] or any(x['personas'] != 100 for x in tenants):
        raise ValueError('Unexpected manifest')
    if manifest.get('person_value_template') != 'MPC730 synthetic {tenant} {index:04d}':
        raise ValueError('Unexpected synthetic value template')
    for alias in ('A', 'B'):
        endpoints[alias]['tenant'] = str(uuid.UUID(endpoints[alias]['tenant']))
    if endpoints['A']['tenant'] == endpoints['B']['tenant']:
        raise ValueError('Tenants must be distinct')
    db.execute('CREATE TABLE IF NOT EXISTS settings (value TEXT NOT NULL)')
    db.execute('CREATE TABLE IF NOT EXISTS items (alias TEXT NOT NULL, n INTEGER NOT NULL, value TEXT NOT NULL, status TEXT NOT NULL, id TEXT UNIQUE, PRIMARY KEY(alias,n))')
    binding = hashlib.sha256(json.dumps({'endpoints': endpoints, 'manifest': manifest}, sort_keys=True).encode()).hexdigest()
    row = db.execute('SELECT value FROM settings').fetchone()
    if row and row[0] != binding:
        raise ValueError('Inventory binding differs; do not reuse it')
    if not row:
        db.execute('INSERT INTO settings VALUES (?)', (binding,))
        for tenant in tenants:
            for n in range(1, tenant['personas'] + 1):
                value = manifest['person_value_template'].format(tenant=tenant['alias'], index=n)
                db.execute('INSERT INTO items VALUES (?, ?, ?, ?, NULL)', (tenant['alias'], n, value, 'new'))
        db.commit()
    rows = db.execute('SELECT alias,n,value,status,id FROM items ORDER BY alias,n').fetchall()
    expected_values = {(a, n): f'MPC730 synthetic {a} {n:04d}' for a in ('A', 'B') for n in range(1, 101)}
    if len(rows) != 200 or any(expected_values.get((a, n)) != value for a, n, value, _, _ in rows):
        raise ValueError('Inventory contains invalid synthetic values')
    return rows


def generate(db, endpoints, tokens, transport=call):
    if db.execute("SELECT count(*) FROM items WHERE status NOT IN ('new','confirmed')").fetchone()[0]:
        raise RuntimeError('Indeterminate write: reconcile manually before resuming')
    for alias, n, value, status, person in db.execute('SELECT alias,n,value,status,id FROM items ORDER BY alias,n').fetchall():
        if status == 'confirmed':
            code, result = transport(endpoints[alias]['base'], endpoints[alias]['ca'], tokens[alias], '/v1/personas/' + person)
            if code != 200 or not isinstance(result, dict) or result.get('id') != person:
                raise RuntimeError('Confirmed ID cannot be read; stop')
            continue
        # Persist intent before sending; a crash or any error leaves it indeterminate.
        changed = db.execute("UPDATE items SET status='pending' WHERE alias=? AND n=? AND status='new' AND NOT EXISTS (SELECT 1 FROM items WHERE status='pending')", (alias, n)).rowcount
        db.commit()
        if changed != 1:
            raise RuntimeError('Concurrent or indeterminate write')
        code, result = transport(endpoints[alias]['base'], endpoints[alias]['ca'], tokens[alias], '/v2/personas', {'datosPersonales': value})
        if code != 201 or not isinstance(result, dict):
            raise RuntimeError('Write outcome indeterminate; reconcile manually')
        person = str(uuid.UUID(result['id']))
        db.execute("UPDATE items SET status='confirmed', id=? WHERE alias=? AND n=? AND status='pending'", (person, alias, n))
        db.commit()


def verify(db, endpoints, tokens, transport=call):
    rows = db.execute('SELECT alias,n,status,id FROM items ORDER BY alias,n').fetchall()
    if len(rows) != 200 or any(status != 'confirmed' or not person for _, _, status, person in rows):
        raise RuntimeError('Inventory not fully confirmed')
    if len({r[3] for r in rows}) != 200:
        raise RuntimeError('Duplicate IDs')
    for alias, _, _, person in rows:
        other = 'B' if alias == 'A' else 'A'
        code, result = transport(endpoints[alias]['base'], endpoints[alias]['ca'], tokens[alias], '/v1/personas/' + person)
        if code != 200 or not isinstance(result, dict) or result.get('id') != person:
            raise RuntimeError('Own-tenant read failed')
        code, _ = transport(endpoints[other]['base'], endpoints[other]['ca'], tokens[other], '/v1/personas/' + person)
        if code != 404:
            raise RuntimeError('Cross-tenant read did not return 404')
    expected = {alias: {person for owner, _, _, person in rows if owner == alias} for alias in ('A', 'B')}
    for alias in ('A', 'B'):
        other = 'B' if alias == 'A' else 'A'
        seen = set()
        page = 0
        total = None
        while True:
            path = '/v1/personas?filtro%5Bpagina%5D=' + str(page) + '&filtro%5Btamano%5D=100'
            code, result = transport(endpoints[alias]['base'], endpoints[alias]['ca'], tokens[alias], path)
            if code != 200 or not isinstance(result, dict) or result.get('pagina') != page or result.get('tamano') != 100:
                raise RuntimeError('Invalid list response')
            pages = result.get('totalPaginas')
            elements = result.get('elementos')
            if type(pages) is not int or not 0 <= pages <= 10000 or not isinstance(elements, list):
                raise RuntimeError('Invalid pagination')
            if total is None:
                total = pages
            if total != pages:
                raise RuntimeError('List changed during verification')
            for item in elements:
                if not isinstance(item, dict) or not isinstance(item.get('id'), str):
                    raise RuntimeError('Invalid list item')
                person = str(uuid.UUID(item['id']))
                if person in expected[other]:
                    raise RuntimeError('Cross-tenant ID in list')
                seen.add(person)
            page += 1
            if page >= total:
                break
        if not expected[alias].issubset(seen):
            raise RuntimeError('Own fixture missing from list')
    return 'Own and cross-tenant ID and list checks passed; plaintext integrity remains unproven.'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['generate', 'verify'])
    parser.add_argument('--config', required=True, help='JSON A/B: base, ca, authoritative tenant; no secrets')
    parser.add_argument('--inventory', required=True, help='Private persistent SQLite inventory')
    args = parser.parse_args()
    endpoints = json.loads(Path(args.config).read_text(encoding='utf-8'))
    manifest = json.loads(MANIFEST.read_text(encoding='utf-8'))
    tokens = {alias: getpass.getpass('Bearer ' + alias + ': ') for alias in ('A', 'B')}
    for alias in ('A', 'B'):
        # Routing guard only: PEO independently validates signature, issuer and authorization.
        payload = tokens[alias].split('.')[1]
        claims = json.loads(base64.urlsafe_b64decode(payload + '=' * (-len(payload) % 4)))
        if str(uuid.UUID(claims['tid'])) != str(uuid.UUID(endpoints[alias]['tenant'])):
            raise ValueError('Token tenant differs from authoritative installation')
    with sqlite3.connect(args.inventory, timeout=10) as db:
        prepare(db, endpoints, manifest)
        if args.action == 'generate':
            generate(db, endpoints, tokens)
            print('Writes confirmed; run verify. Plaintext integrity is not exposed by v1.')
        else:
            print(verify(db, endpoints, tokens))


if __name__ == '__main__':
    main()
