import importlib.util
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location('reconcile', Path(__file__).with_name('mpc733_reconcile_writes.py'))
r = importlib.util.module_from_spec(spec)
spec.loader.exec_module(r)


class ReconciliationTests(unittest.TestCase):
    def test_confirmed_unmatched_pending_and_missing(self):
        a = '00000000-0000-0000-0000-000000000001'
        b = '00000000-0000-0000-0000-000000000002'
        rows = [('run-1-r', 'register', 'confirmed', a, 201), ('run-1-u', 'update', 'confirmed', a, 200),
                ('run-2-r', 'register', 'pending', None, None), ('run-3-u', 'update', 'confirmed', b, 200)]
        result = r.classify(rows, lambda _: False)
        self.assertEqual(result['indeterminate'], 1)
        self.assertEqual(result['registered_missing_or_unreadable'], 1)
        self.assertEqual(result['update_acknowledged'], 1)
        self.assertEqual(result['update_unmatched'], 1)
        self.assertIn('unverified', result['plaintext_integrity'])


if __name__ == '__main__': unittest.main()
