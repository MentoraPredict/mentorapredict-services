// Local-only synthetic PEO write diagnostic with external durable intent journal.
import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import encoding from 'k6/encoding';
import { Counter, Rate, Trend } from 'k6/metrics';
import { tokenFor } from './lib/module-b-session.js';

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const peo = (__ENV.PEO_URL || '').replace(/\/$/, '');
const identity = (__ENV.IDENTITY_URL_A || '').replace(/\/$/, '');
const journal = __ENV.MPC733_JOURNAL_URL || '';
const run = __ENV.RUN_ID || '';
const profile = __ENV.PROFILE || '';
if (__ENV.TARGET_ENV !== 'local' || __ENV.MPC733_ALLOW_WRITES !== 'yes' ||
    !/^https:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?$/i.test(peo) ||
    !/^https?:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?$/i.test(identity) ||
    !/^http:\/\/127\.0\.0\.1:[0-9]+$/.test(journal) ||
    !/^[A-Za-z0-9_-]{8,40}$/.test(run) || !['smoke', 'load'].includes(profile) ||
    (__ENV.MPC733_JOURNAL_TOKEN || '').length < 32) throw new Error('Invalid local write configuration');
if (![__ENV.TENANT_A, __ENV.ACA_SUBJECT_ID].every((v) => uuid.test(v || '')) ||
    !__ENV.LOAD_USERNAME_A || !__ENV.LOAD_PASSWORD_A || __ENV.LOAD_USERNAME_A.trim().toLowerCase() === 'rector') throw new Error('Invalid identity configuration');
const duration = new Trend('mpc733_write_duration', true);
const failures = new Rate('mpc733_write_5xx');
const count = new Counter('mpc733_write_samples');
const uncertain = new Counter('mpc733_write_uncertain');
export const options = {
  scenarios: { peo_write_pairs: { executor: 'constant-vus', vus: profile === 'load' ? 50 : 1, duration: profile === 'load' ? '5m' : '10s', exec: 'writePair', gracefulStop: '10s' } },
  thresholds: { checks: ['rate==1'], mpc733_write_uncertain: ['count==0'],
    'mpc733_write_samples{operation:register}': ['count>0'], 'mpc733_write_samples{operation:update}': ['count>0'],
    'mpc733_write_5xx{operation:register}': ['rate<=0.01'], 'mpc733_write_5xx{operation:update}': ['rate<=0.01'] },
  summaryTrendStats: ['count','avg','med','p(95)','p(99)','max'],
};
function credentials(data) {
  const jwt = tokenFor('A', data.methodId, identity, __ENV.LOAD_USERNAME_A, __ENV.LOAD_PASSWORD_A);
  if (!jwt) throw new Error('Identity session unavailable');
  let claims; try { claims = JSON.parse(encoding.b64decode(jwt.split('.')[1], 'rawurl', 's')); } catch (_) { throw new Error('Invalid JWT'); }
  if (String(claims.tid).toLowerCase() !== __ENV.TENANT_A.toLowerCase() || String(claims.sub).toLowerCase() !== __ENV.ACA_SUBJECT_ID.toLowerCase()) throw new Error('JWT tenant or subject mismatch');
  return jwt;
}
export function setup() {
  uncertain.add(0);
  const response = http.get(`${identity}/v1/login-methods`, { tags: { endpoint: 'setup' }, redirects: 0 });
  if (response.status !== 200) throw new Error('Identity methods unavailable');
  const methods = response.json('methods').filter((m) => m.kind === 'LOCAL');
  if (methods.length !== 1) throw new Error('LOCAL method unavailable');
  const data = { methodId: methods[0].id }; credentials(data); return data;
}
function record(path, value) {
  const response = http.post(`${journal}${path}`, JSON.stringify(value), { headers: { 'Content-Type': 'application/json', 'X-Journal-Token': __ENV.MPC733_JOURNAL_TOKEN }, tags: { endpoint: 'journal' }, redirects: 0 });
  if (response.status !== 204) exec.test.abort('Durable write journal unavailable');
}
function write(operation, key, id, jwt, value) {
  record('/intent', { key, kind: operation, person_id: id });
  const response = http.request(operation === 'register' ? 'POST' : 'PUT', peo + '/v2/personas' + (id ? '/' + id : ''), JSON.stringify({ datosPersonales: value }), {
    headers: { Authorization: `Bearer ${jwt}`, 'Content-Type': 'application/json' }, tags: { endpoint: operation }, redirects: 0,
  });
  duration.add(response.timings.duration, { operation });
  failures.add(response.status >= 500 && response.status <= 599, { operation });
  count.add(1, { operation });
  let returned; try { returned = response.json('id'); } catch (_) { returned = null; }
  const confirmed = response.status === (operation === 'register' ? 201 : 200) && uuid.test(returned || '') && (!id || returned === id);
  record('/result', { key, status: confirmed ? 'confirmed' : 'uncertain', person_id: confirmed ? returned : id, http_status: response.status });
  if (!confirmed) { uncertain.add(1); check(null, { 'write confirmed': () => false }); exec.test.abort('Write result requires reconciliation'); }
  check(response, { 'write confirmed': () => confirmed });
  return returned;
}
export function writePair(data) {
  const started = Date.now();
  const jwt = credentials(data);
  const key = `${run}-${exec.vu.idInTest}-${exec.scenario.iterationInTest}`;
  const id = write('register', key + '-r', null, jwt, `MPC733 synthetic ${key} initial`);
  write('update', key + '-u', id, jwt, `MPC733 synthetic ${key} updated`);
  const remaining = 5000 - (Date.now() - started);
  if (remaining > 0) sleep(remaining / 1000);
}
