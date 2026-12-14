"""Export confirmed MPC-730 IDs for k6; read-only, no credentials."""
import argparse
import json
import sqlite3
import uuid
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('inventory')
args = parser.parse_args()
uri = Path(args.inventory).resolve().as_uri() + '?mode=ro'
with sqlite3.connect(uri, uri=True) as db:
    rows = db.execute('SELECT alias,n,status,id FROM items ORDER BY alias,n').fetchall()
expected = {(a, n) for a in ('A', 'B') for n in range(1, 101)}
if len(rows) != 200 or {(a, n) for a, n, _, _ in rows} != expected or any(s != 'confirmed' for _, _, s, _ in rows):
    raise SystemExit('Inventory is incomplete or indeterminate')
ids = {a: [str(uuid.UUID(person)) for owner, _, _, person in rows if owner == a] for a in ('A', 'B')}
if len(set(ids['A'] + ids['B'])) != 200:
    raise SystemExit('Duplicate IDs')
print(json.dumps(ids))
