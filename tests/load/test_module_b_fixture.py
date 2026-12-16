import importlib.util
import json
import sqlite3
import unittest
import uuid
from urllib.parse import parse_qs, urlsplit
from pathlib import Path

spec = importlib.util.spec_from_file_location('fixture', Path(__file__).with_name('module_b_fixture.py'))
f = importlib.util.module_from_spec(spec)
spec.loader.exec_module(f)


class FixtureTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(':memory:')
        self.manifest = json.loads(f.MANIFEST.read_text(encoding='utf-8'))
        self.endpoints = {a: {'tenant': str(uuid.uuid4()), 'base': 'https://example.test', 'ca': 'ca.pem'} for a in ('A', 'B')}
        self.tokens = {'A': 'a', 'B': 'b'}
        f.prepare(self.db, self.endpoints, self.manifest)
        self.remote = {}
        self.posts = 0

    def transport(self, base, ca, token, path, body=None):
        if body is not None:
            self.posts += 1
            person = str(uuid.uuid4())
            self.remote[person] = token
            return 201, {'id': person}
        if path.startswith('/v1/personas?'):
            page = int(parse_qs(urlsplit(path).query)['filtro[pagina]'][0])
            ids = [person for person, owner in self.remote.items() if owner == token]
            return 200, {'pagina': page, 'tamano': 100, 'totalPaginas': (len(ids) + 99) // 100, 'elementos': [{'id': person} for person in ids[page * 100:(page + 1) * 100]]}
        person = path.rsplit('/', 1)[-1]
        return (200, {'id': person}) if self.remote.get(person) == token else (404, None)

    def test_reproducible_resume_and_isolation(self):
        self.assertEqual(len({r[0] for r in self.db.execute('SELECT value FROM items')}), 200)
        f.generate(self.db, self.endpoints, self.tokens, self.transport)
        f.generate(self.db, self.endpoints, self.tokens, self.transport)
        self.assertEqual(self.posts, 200)
        self.assertIn('unproven', f.verify(self.db, self.endpoints, self.tokens, self.transport))
        def leaks(base, ca, token, path, body=None):
            return 200, {'id': path.rsplit('/', 1)[-1]}
        with self.assertRaises(RuntimeError):
            f.verify(self.db, self.endpoints, self.tokens, leaks)

    def test_list_leak_and_wrong_origin_fail_closed(self):
        f.generate(self.db, self.endpoints, self.tokens, self.transport)
        def leak_list(base, ca, token, path, body=None):
            code, response = self.transport(base, ca, token, path, body)
            if path.startswith('/v1/personas?') and token == 'a':
                foreign = next(person for person, owner in self.remote.items() if owner == 'b')
                response['elementos'].append({'id': foreign})
            return code, response
        with self.assertRaisesRegex(RuntimeError, 'Cross-tenant ID in list'):
            f.verify(self.db, self.endpoints, self.tokens, leak_list)
        self.endpoints['B']['base'] = 'https://other.example.test'
        with self.assertRaisesRegex(ValueError, 'same PEO origin'):
            f.prepare(self.db, self.endpoints, self.manifest)

    def test_cross_tenant_leak_on_second_page(self):
        f.generate(self.db, self.endpoints, self.tokens, self.transport)
        self.remote[str(uuid.uuid4())] = 'a'
        def leak_later(base, ca, token, path, body=None):
            code, response = self.transport(base, ca, token, path, body)
            if path.startswith('/v1/personas?') and token == 'a' and 'pagina%5D=1' in path:
                response['elementos'].append({'id': next(p for p, owner in self.remote.items() if owner == 'b')})
            return code, response
        with self.assertRaisesRegex(RuntimeError, 'Cross-tenant ID in list'):
            f.verify(self.db, self.endpoints, self.tokens, leak_later)

    def test_inventory_contains_no_credentials_or_configuration(self):
        f.generate(self.db, self.endpoints, self.tokens, self.transport)
        dump = '\n'.join(self.db.iterdump())
        self.assertNotIn('https://example.test', dump)
        self.assertNotIn('ca.pem', dump)
        self.assertNotIn(self.endpoints['A']['tenant'], dump)
        self.assertNotIn('Bearer', dump)
        self.assertNotIn('"a"', dump)
        self.assertNotIn('"b"', dump)

    def test_uncertain_write_is_never_retried(self):
        def lost(*args):
            raise TimeoutError()
        with self.assertRaises(TimeoutError):
            f.generate(self.db, self.endpoints, self.tokens, lost)
        with self.assertRaises(RuntimeError):
            f.generate(self.db, self.endpoints, self.tokens, self.transport)
        self.assertEqual(self.posts, 0)

    def test_binding_and_incomplete_verification(self):
        with self.assertRaises(RuntimeError):
            f.verify(self.db, self.endpoints, self.tokens, self.transport)
        self.endpoints['A']['tenant'] = str(uuid.uuid4())
        with self.assertRaises(ValueError):
            f.prepare(self.db, self.endpoints, self.manifest)


if __name__ == '__main__':
    unittest.main()
