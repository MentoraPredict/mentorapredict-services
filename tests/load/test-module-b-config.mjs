import assert from 'node:assert/strict';
import { moduleBConfig } from './lib/module-b-config.js';
const base = { PEO_URL: 'https://localhost:8082', IDENTITY_URL_A: 'http://localhost:8081', IDENTITY_URL_B: 'http://localhost:8083', LOAD_USERNAME_A: 'load-a', LOAD_USERNAME_B: 'load-b', LOAD_PASSWORD_A: 'test-only-a', LOAD_PASSWORD_B: 'test-only-b' };
const write = { TARGET_ENV: 'local', ALLOW_SYNTHETIC_WRITES: 'yes', WRITE_PEO_URL: base.PEO_URL, WRITE_JOURNAL_ACK: 'yes', SCENARIOS: 'query,list,isolation,register,update' };
const load = moduleBConfig({ ...base, ...write, PROFILE: 'load' });
assert.equal(Object.values(load.scenarios).reduce((sum, scenario) => sum + scenario.vus, 0), 50);
assert.ok(Object.values(load.scenarios).every((s) => s.executor === 'constant-vus' && s.duration === '5m'));
assert.equal(Object.values(moduleBConfig(base).scenarios).reduce((sum, scenario) => sum + scenario.vus, 0), 5);
const qa = { ...base, ...write, TARGET_ENV: 'qa', PEO_URL: 'https://qa.example.test', WRITE_PEO_URL: 'https://qa.example.test', IDENTITY_URL_A: 'https://id-a.example.test', IDENTITY_URL_B: 'https://id-b.example.test', PROFILE: 'load' };
assert.equal(Object.values(moduleBConfig(qa).scenarios).reduce((sum, s) => sum + s.vus, 0), 50);
const prod = { ...qa, TARGET_ENV: 'prod', PROFILE: 'smoke', SCENARIOS: 'query,list,isolation' };
assert.ok(moduleBConfig(prod).scenarios.query);
for (const env of [
  { ...prod, PROFILE: 'load' },
  { ...prod, SCENARIOS: 'register' },
  { ...write, TARGET_ENV: '' },
  { ...write, ALLOW_SYNTHETIC_WRITES: '' },
  { ...write, WRITE_PEO_URL: 'https://other.example.test' },
  { ...write, WRITE_JOURNAL_ACK: '' },
  { PROFILE: 'stress' },
  { SCENARIOS: 'query,unknown' },
  { LOAD_USERNAME_A: 'rector' },
  { PEO_URL: 'http://localhost:8082' },
  { TARGET_ENV: 'local', PEO_URL: 'https://remote.test' },
  { IDENTITY_URL_B: 'https://remote.test' },
]) assert.throws(() => moduleBConfig({ ...base, ...env }));
const remote = { ...base, TARGET_ENV: 'qa', PEO_URL: 'https://gateway.test/qa', IDENTITY_URL_A: 'https://gateway.test/qa', IDENTITY_URL_B: 'https://gateway.test/qa' };
assert.equal(moduleBConfig(remote).base, 'https://gateway.test/qa');
assert.ok(moduleBConfig({ ...remote, SCENARIOS: 'aca_periods', ACA_TENANT_ALIAS: 'A', ACA_REMOTE_POLICY_APPROVED: 'yes' }).scenarios.aca_periods);
assert.throws(() => moduleBConfig({ ...remote, SCENARIOS: 'aca_denial', ACA_TENANT_ALIAS: 'A', ACA_REMOTE_POLICY_APPROVED: 'yes' }));
assert.throws(() => moduleBConfig({ ...remote, PEO_URL: 'https://gateway.test/qa/../prod' }));
assert.throws(() => moduleBConfig({ ...remote, IDENTITY_URL_A: 'https://gateway.test/qa/../prod' }));
console.log('Module B configuration checks passed');
