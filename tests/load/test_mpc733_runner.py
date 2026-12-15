import importlib.util
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location('runner', Path(__file__).with_name('mpc733_run_local.py'))
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class SummaryTests(unittest.TestCase):
    def test_k6_summary_with_dictionary_checks(self):
        report = {'root_group': {'checks': {'check name': {'passes': 3, 'fails': 0}}},
                  'metrics': {'checks': {'passes': 3, 'fails': 0, 'value': 1}}}
        self.assertTrue(runner.checks_passed(report))
        report['metrics']['checks']['fails'] = 1
        self.assertFalse(runner.checks_passed(report))
        self.assertFalse(runner.checks_passed({'metrics': {}}))


if __name__ == '__main__':
    unittest.main()
