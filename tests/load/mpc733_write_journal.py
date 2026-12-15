"""Durable local MPC-733 operation journal; records metadata, never credentials or payloads."""
import json
import os
import re
import sqlite3
import sys
import uuid
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

KEY = re.compile(r'^[A-Za-z0-9_-]{8,100}$')


class Journal:
    def __init__(self, path):
        self.path = str(path)
        with self.connect() as db:
            db.execute('CREATE TABLE IF NOT EXISTS operations (key TEXT PRIMARY KEY, kind TEXT NOT NULL, status TEXT NOT NULL, person_id TEXT, http_status INTEGER)')
            db.execute("CREATE UNIQUE INDEX IF NOT EXISTS unique_registered_id ON operations(person_id) WHERE kind='register' AND status='confirmed'")

    @contextmanager
    def connect(self):
        db = sqlite3.connect(self.path, timeout=30)
        try:
            db.execute('PRAGMA synchronous=FULL')
            with db:
                yield db
        finally:
            db.close()

    def begin(self, key, kind, person_id=None):
        if not KEY.fullmatch(key or '') or kind not in ('register', 'update'):
            raise ValueError('invalid intent')
        if kind == 'register' and person_id is not None:
            raise ValueError('register has no assigned ID')
        if kind == 'update':
            person_id = str(uuid.UUID(person_id))
        with self.connect() as db:
            db.execute('INSERT INTO operations VALUES (?, ?, ?, ?, NULL)', (key, kind, 'pending', person_id))

    def finish(self, key, status, person_id, http_status):
        if not KEY.fullmatch(key or '') or status not in ('confirmed', 'uncertain') or type(http_status) is not int or not 0 <= http_status <= 599:
            raise ValueError('invalid result')
        if person_id is not None:
            person_id = str(uuid.UUID(person_id))
        with self.connect() as db:
            row = db.execute('SELECT kind,status,person_id FROM operations WHERE key=?', (key,)).fetchone()
            if not row or row[1] != 'pending':
                raise ValueError('missing or finalized intent')
            kind, _, expected = row
            if status == 'confirmed' and (not person_id or http_status != (201 if kind == 'register' else 200) or (kind == 'update' and expected != person_id)):
                raise ValueError('unverifiable confirmation')
            changed = db.execute("UPDATE operations SET status=?, person_id=?, http_status=? WHERE key=? AND status='pending'", (status, person_id or expected, http_status, key)).rowcount
            if changed != 1:
                raise ValueError('intent finalized concurrently')


def serve(path, token, port):
    journal = Journal(path)
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass
        def do_POST(self):
            if self.headers.get('X-Journal-Token') != token:
                self.send_error(403); return
            try:
                length = int(self.headers.get('Content-Length', '0'))
                if length <= 0 or length > 2048:
                    raise ValueError('invalid body')
                obj = json.loads(self.rfile.read(length))
                if self.path == '/intent' and set(obj) <= {'key', 'kind', 'person_id'}:
                    journal.begin(obj['key'], obj['kind'], obj.get('person_id'))
                elif self.path == '/result' and set(obj) == {'key', 'status', 'person_id', 'http_status'}:
                    journal.finish(obj['key'], obj['status'], obj['person_id'], obj['http_status'])
                else:
                    raise ValueError('invalid request')
                self.send_response(204); self.end_headers()
            except (KeyError, TypeError, ValueError, sqlite3.Error, json.JSONDecodeError):
                self.send_error(400)
    ThreadingHTTPServer(('127.0.0.1', port), Handler).serve_forever()


if __name__ == '__main__':
    os.umask(0o077)
    target = Path(sys.argv[1])
    secret = os.environ.get('MPC733_JOURNAL_TOKEN', '')
    if len(secret) < 32 or not target.parent.is_dir():
        raise SystemExit('Private journal directory and in-memory authentication token required')
    serve(target, secret, int(sys.argv[2]))
