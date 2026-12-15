"""Static k6 inspection only; no VUs or HTTP requests are started."""
import json
import subprocess
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class StaticK6Tests(unittest.TestCase):
    def inspect(self, *extra):
        variables = {
            'PEO_URL': 'https://localhost:8082',
            'IDENTITY_URL_A': 'http://localhost:8081', 'IDENTITY_URL_B': 'http://localhost:8083',
            'LOAD_USERNAME_A': 'load-a', 'LOAD_USERNAME_B': 'load-b',
            'LOAD_PASSWORD_A': 'test-only-a', 'LOAD_PASSWORD_B': 'test-only-b',
            'TENANT_A': '00000000-0000-0000-0000-0000000000c9',
            'TENANT_B': '00000000-0000-0000-0000-0000000000ca',
            'FIXTURE_FILE': './test-module-b-fixture.json',
        }
        cmd = ['k6', 'inspect']
        for key, value in variables.items():
            cmd.extend(['-e', f'{key}={value}'])
        for value in extra:
            cmd.extend(['-e', value])
        return subprocess.run(cmd + ['tests/load/module-b.js'], cwd=ROOT, capture_output=True, text=True)

    def test_load_has_50_vus_and_no_writes(self):
        result = self.inspect('PROFILE=load')
        self.assertEqual(result.returncode, 0, result.stderr)
        scenarios = json.loads(result.stdout)['scenarios']
        self.assertEqual(set(scenarios), {'query', 'list', 'isolation'})
        self.assertEqual(sum(v['vus'] for v in scenarios.values()), 50)
        self.assertTrue(all(v['executor'] == 'constant-vus' and v['duration'] == '5m0s' for v in scenarios.values()))

    def test_combined_academic_load_and_local_restriction(self):
        args = ('PROFILE=load', 'SCENARIOS=query,aca_periods,aca_structure,aca_pagination,aca_denial',
                'ACA_TENANT_ALIAS=A', 'ACA_PERIOD_ID=018f0000-0000-7000-8001-000000000001',
                'ACA_LEVEL_ID=018f0000-0000-7000-8001-000000000002',
                'ACA_COURSE_ID=018f0000-0000-7000-8001-000000000003',
                'ACA_GROUP_ID=018f0000-0000-7000-8001-000000000004')
        result = self.inspect(*args)
        self.assertEqual(result.returncode, 0, result.stderr)
        parsed = json.loads(result.stdout)
        self.assertEqual(sum(s['vus'] for s in parsed['scenarios'].values()), 50)
        self.assertTrue(all(s['duration'] == '5m0s' and s['executor'] == 'constant-vus' for s in parsed['scenarios'].values()))
        self.assertIn('peo_end_to_end_ms{operation:aca_structure}', parsed['thresholds'])
        self.assertNotEqual(self.inspect(*args, 'ACA_PERIOD_ID=bad').returncode, 0)
        self.assertNotEqual(self.inspect(*args, 'ACA_TENANT_ALIAS=').returncode, 0)
        self.assertNotEqual(self.inspect(*args, 'TARGET_ENV=qa', 'IDENTITY_URL_A=https://a.test', 'IDENTITY_URL_B=https://b.test').returncode, 0)

    def test_single_tenant_local_read_smoke(self):
        cmd = ['k6', 'inspect']
        env = {
            'TARGET_ENV': 'local', 'PEO_URL': 'https://localhost:8082',
            'IDENTITY_URL_A': 'https://localhost:8081', 'LOAD_USERNAME_A': 'load-a',
            'LOAD_PASSWORD_A': 'test-only', 'TENANT_A': '00000000-0000-0000-0000-000000000001',
            'ACA_SUBJECT_ID': '00000000-0000-0000-0000-000000000002',
            'PEO_PERSON_ID': '00000000-0000-0000-0000-000000000003',
            'ACA_PERIOD_ID': '00000000-0000-0000-0000-000000000004',
        }
        for key, value in env.items():
            cmd.extend(['-e', f'{key}={value}'])
        result = subprocess.run(cmd + ['tests/load/module-b-local-read-smoke.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        parsed = json.loads(result.stdout)
        scenario = parsed['scenarios']['local_read_smoke']
        self.assertEqual((scenario['vus'], scenario['duration']), (1, '30s'))
        self.assertIn('local_read_samples{endpoint:peo_read}', parsed['thresholds'])
        self.assertIn('local_read_samples{endpoint:aca_read}', parsed['thresholds'])
        self.assertFalse(any(k.startswith('http_req_duration') and 'count>0' in v for k, v in parsed['thresholds'].items()))
        load = subprocess.run(cmd + ['-e', 'PROFILE=load', 'tests/load/module-b-local-read-smoke.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertEqual(load.returncode, 0, load.stderr)
        scenario = json.loads(load.stdout)['scenarios']['local_read_smoke']
        self.assertEqual((scenario['vus'], scenario['duration']), (50, '5m0s'))
        rejected = subprocess.run(cmd + ['-e', 'TARGET_ENV=qa', 'tests/load/module-b-local-read-smoke.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertNotEqual(rejected.returncode, 0)

    def test_gateway_academic_requires_explicit_approved_policy(self):
        args = ('PROFILE=load', 'TARGET_ENV=qa', 'PEO_URL=https://gateway.test/qa',
                'IDENTITY_URL_A=https://gateway.test/qa', 'IDENTITY_URL_B=https://gateway.test/qa',
                'SCENARIOS=aca_periods,aca_structure', 'ACA_TENANT_ALIAS=A',
                'ACA_PERIOD_ID=018f0000-0000-7000-8001-000000000001',
                'ACA_LEVEL_ID=018f0000-0000-7000-8001-000000000002',
                'ACA_COURSE_ID=018f0000-0000-7000-8001-000000000003',
                'ACA_GROUP_ID=018f0000-0000-7000-8001-000000000004')
        self.assertNotEqual(self.inspect(*args).returncode, 0)
        allowed = self.inspect(*args, 'ACA_REMOTE_POLICY_APPROVED=yes')
        self.assertEqual(allowed.returncode, 0, allowed.stderr)
        scenarios = json.loads(allowed.stdout)['scenarios']
        self.assertEqual(sum(s['vus'] for s in scenarios.values()), 50)
        self.assertNotEqual(self.inspect(*args, 'ACA_REMOTE_POLICY_APPROVED=yes', 'SCENARIOS=aca_denial').returncode, 0)

    def test_module_a_still_loads(self):
        result = subprocess.run(['k6', 'inspect', '-e', 'LOAD_USERNAME=test-only', '-e', 'LOAD_PASSWORD=test-only', 'tests/load/module-a.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(set(json.loads(result.stdout)['scenarios']), {'public', 'sign-in', 'authorized'})

    def test_write_load_requires_authorization_and_50_total_vus(self):
        args = ('SCENARIOS=query,list,isolation,register,update', 'TARGET_ENV=local',
                'ALLOW_SYNTHETIC_WRITES=yes', 'WRITE_PEO_URL=https://localhost:8082',
                'WRITE_JOURNAL_ACK=yes', 'RUN_ID=test-run-0001', 'PROFILE=load')
        result = self.inspect(*args)
        self.assertEqual(result.returncode, 0, result.stderr)
        scenarios = json.loads(result.stdout)['scenarios']
        self.assertEqual(sum(s['vus'] for s in scenarios.values()), 50)
        self.assertEqual(set(scenarios), {'query', 'list', 'isolation', 'register', 'update'})
        self.assertTrue(all(s['duration'] == '5m0s' for s in scenarios.values()))
        self.assertNotEqual(self.inspect(*args, 'ALLOW_SYNTHETIC_WRITES=no').returncode, 0)
        self.assertNotEqual(self.inspect(*args, 'WRITE_PEO_URL=https://other.test').returncode, 0)

    def test_single_tenant_write_diagnostic_configuration(self):
        variables = {
            'TARGET_ENV': 'local', 'MPC733_ALLOW_WRITES': 'yes',
            'PEO_URL': 'https://localhost:8082', 'IDENTITY_URL_A': 'https://localhost:8081',
            'MPC733_JOURNAL_URL': 'http://127.0.0.1:19876', 'MPC733_JOURNAL_TOKEN': 'x' * 32,
            'RUN_ID': 'test-run-0001', 'PROFILE': 'load',
            'TENANT_A': '00000000-0000-0000-0000-000000000001',
            'ACA_SUBJECT_ID': '00000000-0000-0000-0000-000000000002',
            'LOAD_USERNAME_A': 'synthetic', 'LOAD_PASSWORD_A': 'test-only',
        }
        cmd = ['k6', 'inspect']
        for key, value in variables.items():
            cmd.extend(['-e', f'{key}={value}'])
        result = subprocess.run(cmd + ['tests/load/module-b-local-write.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        scenario = json.loads(result.stdout)['scenarios']['peo_write_pairs']
        self.assertEqual((scenario['vus'], scenario['duration']), (50, '5m0s'))
        rejected = subprocess.run(cmd + ['-e', 'TARGET_ENV=prod', 'tests/load/module-b-local-write.js'], cwd=ROOT, capture_output=True, text=True)
        self.assertNotEqual(rejected.returncode, 0)

    def test_production_is_smoke_read_only(self):
        remote = ('TARGET_ENV=prod', 'IDENTITY_URL_A=https://identity-a.test',
                  'IDENTITY_URL_B=https://identity-b.test')
        self.assertEqual(self.inspect(*remote, 'PROFILE=smoke').returncode, 0)
        self.assertNotEqual(self.inspect(*remote, 'PROFILE=load').returncode, 0)
        self.assertNotEqual(self.inspect(*remote, 'PROFILE=smoke', 'SCENARIOS=register',
                                          'ALLOW_SYNTHETIC_WRITES=yes',
                                          'WRITE_JOURNAL_ACK=yes',
                                          'WRITE_PEO_URL=https://localhost:8082',
                                          'RUN_ID=test-run-0001').returncode, 0)



if __name__ == '__main__':
    unittest.main()
