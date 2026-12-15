// Local diagnostic: one authorized Identity session, read-only PEO and ACA.
import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import encoding from 'k6/encoding';
import { tokenFor } from './lib/module-b-session.js';
import { validPeriod } from './lib/module-b-academic.js';

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const peo = (__ENV.PEO_URL || '').replace(/\/$/, '');
const identity = (__ENV.IDENTITY_URL_A || '').replace(/\/$/, '');
if (__ENV.TARGET_ENV !== 'local' || !/^https:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?$/i.test(peo) ||
    !/^https?:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?$/i.test(identity)) throw new Error('Local loopback Identity and HTTPS PEO are required');
for (const name of ['TENANT_A', 'ACA_SUBJECT_ID', 'PEO_PERSON_ID', 'ACA_PERIOD_ID']) {
  if (!uuid.test(__ENV[name] || '')) throw new Error(`${name} must be a UUID`);
}
if (!__ENV.LOAD_USERNAME_A || !__ENV.LOAD_PASSWORD_A || __ENV.LOAD_USERNAME_A.trim().toLowerCase() === 'rector') throw new Error('Dedicated authorized load account required');
const profile = __ENV.PROFILE || 'smoke';
if (!['smoke', 'load'].includes(profile)) throw new Error('PROFILE must be smoke or load');
const samples = new Counter('local_read_samples');
export const options = {
  scenarios: { local_read_smoke: { executor: 'constant-vus', vus: profile === 'load' ? 50 : 1, duration: profile === 'load' ? '5m' : '30s', exec: 'readSmoke', gracefulStop: '10s' } },
  thresholds: { checks: ['rate==1'], 'local_read_samples{endpoint:peo_read}': ['count>0'], 'local_read_samples{endpoint:aca_read}': ['count>0'] },
  summaryTrendStats: ['count', 'avg', 'med', 'p(95)', 'p(99)', 'max'],
};
function token(data) {
  const value = tokenFor('A', data.methodId, identity, __ENV.LOAD_USERNAME_A, __ENV.LOAD_PASSWORD_A);
  if (!value) { check(null, { 'session valid': () => false }); throw new Error('Identity authentication failed'); }
  let claims;
  try { claims = JSON.parse(encoding.b64decode(value.split('.')[1], 'rawurl', 's')); } catch (_) { throw new Error('Invalid JWT'); }
  if (String(claims.tid).toLowerCase() !== __ENV.TENANT_A.toLowerCase() || String(claims.sub).toLowerCase() !== __ENV.ACA_SUBJECT_ID.toLowerCase()) {
    check(null, { 'tenant and subject match': () => false }); throw new Error('Identity does not match authorized tenant and subject');
  }
  return value;
}
export function setup() {
  const r = http.get(`${identity}/v1/login-methods`, { tags: { endpoint: 'setup' }, redirects: 0 });
  if (r.status !== 200) throw new Error('Identity methods unavailable');
  const method = r.json('methods').find((m) => m.kind === 'LOCAL');
  if (!method) throw new Error('LOCAL login unavailable');
  const data = { methodId: method.id };
  token(data);
  return data;
}
export function readSmoke(data) {
  const headers = { Authorization: `Bearer ${token(data)}` };
  const person = http.get(`${peo}/v1/personas/${__ENV.PEO_PERSON_ID}`, { headers, tags: { endpoint: 'peo_read' }, redirects: 0 });
  samples.add(1, { endpoint: 'peo_read' });
  let personBody = null; try { personBody = person.json(); } catch (_) { /* check fails */ }
  check(person, { 'own PEO person': () => person.status === 200 && personBody && personBody.id === __ENV.PEO_PERSON_ID });
  const period = http.get(`${peo}/v1/academico/periodos/${__ENV.ACA_PERIOD_ID}`, { headers, tags: { endpoint: 'aca_read' }, redirects: 0 });
  samples.add(1, { endpoint: 'aca_read' });
  let periodBody = null; try { periodBody = period.json(); } catch (_) { /* check fails */ }
  check(period, { 'authorized ACA period': () => period.status === 200 && validPeriod(periodBody) && periodBody.id === __ENV.ACA_PERIOD_ID });
}
