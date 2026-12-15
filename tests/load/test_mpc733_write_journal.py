import importlib.util
from contextlib import closing
import sqlite3
import tempfile
import unittest
import uuid
from pathlib import Path

spec = importlib.util.spec_from_file_location('journal', Path(__file__).with_name('mpc733_write_journal.py'))
j = importlib.util.module_from_spec(spec)
spec.loader.exec_module(j)


class JournalTests(unittest.TestCase):
    def test_pending_is_durable_and_duplicate_intent_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'journal.sqlite'
            journal = j.Journal(path)
            journal.begin('run-1234-1', 'register')
            with self.assertRaises(sqlite3.IntegrityError):
                journal.begin('run-1234-1', 'register')
            with closing(sqlite3.connect(path)) as db:
                self.assertEqual(db.execute('SELECT status FROM operations').fetchone()[0], 'pending')
            person = str(uuid.uuid4())
            j.Journal(path).finish('run-1234-1', 'confirmed', person, 201)
            with self.assertRaises(ValueError):
                journal.finish('run-1234-1', 'confirmed', person, 201)

    def test_duplicate_registered_id_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            journal = j.Journal(Path(directory) / 'journal.sqlite')
            person = str(uuid.uuid4())
            journal.begin('run-1234-1', 'register')
            journal.finish('run-1234-1', 'confirmed', person, 201)
            journal.begin('run-1234-2', 'register')
            with self.assertRaises(sqlite3.IntegrityError):
                journal.finish('run-1234-2', 'confirmed', person, 201)
            with journal.connect() as db:
                self.assertEqual(db.execute("SELECT status FROM operations WHERE key='run-1234-2'").fetchone()[0], 'pending')

    def test_uncertain_and_update_id_validation(self):
        with tempfile.TemporaryDirectory() as directory:
            journal = j.Journal(Path(directory) / 'journal.sqlite')
            person = str(uuid.uuid4())
            journal.begin('run-1234-2', 'update', person)
            with self.assertRaises(ValueError):
                journal.finish('run-1234-2', 'confirmed', str(uuid.uuid4()), 200)
            journal.finish('run-1234-2', 'uncertain', None, 0)
            with journal.connect() as db:
                self.assertEqual(db.execute('SELECT status,person_id FROM operations').fetchone(), ('uncertain', person))


if __name__ == '__main__': unittest.main()
