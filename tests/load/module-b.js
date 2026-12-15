// Module B: PEO and authorized academic facade reads.
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import encoding from 'k6/encoding';
import { Counter, Rate, Trend } from 'k6/metrics';
import { moduleBConfig } from './lib/module-b-config.js';
import { tokenFor } from './lib/module-b-session.js';
import { validPage, validPeriod, validStructure, validNextPage } from './lib/module-b-academic.js';

const cfg = moduleBConfig(__ENV);
if (!__ENV.FIXTURE_FILE) throw new Error('FIXTURE_FILE is required');
const fixture = JSON.parse(open(__ENV.FIXTURE_FILE).replace(/^\uFEFF/, ''));
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
for (const alias of ['A', 'B']) {
  if (!uuid.test(__ENV[`TENANT_${alias}`] || '') || !Array.isArray(fixture[alias]) || fixture[alias].length !== 100 || fixture[alias].some((id) => !uuid.test(id))) throw new Error('Valid tenant and 100 fixture UUIDs required');
}
if (__ENV.TENANT_A.toLowerCase() === __ENV.TENANT_B.toLowerCase() || new Set([...fixture.A, ...fixture.B].map((x) => x.toLowerCase())).size !== 200) throw new Error('Tenants and fixture IDs must be distinct');
const academic = cfg.selected.some((name) => name.startsWith('aca_'));
const academicFixture = academic ? { period: __ENV.ACA_PERIOD_ID, level: __ENV.ACA_LEVEL_ID, course: __ENV.ACA_COURSE_ID, group: __ENV.ACA_GROUP_ID } : null;
if (academic && Object.values(academicFixture).some((id) => !uuid.test(id || ''))) throw new Error('Four academic fixture UUIDs required');
if (academic && new Set(Object.values(academicFixture).map((id) => id.toLowerCase())).size !== 4) throw new Error('Academic fixture IDs must differ');
if (cfg.selected.some((s) => ['register', 'update'].includes(s)) && !/^[a-zA-Z0-9_-]{8,64}$/.test(__ENV.RUN_ID || '')) throw new Error('Unique RUN_ID required for writes');
const elapsed = new Trend('peo_end_to_end_ms', true);
const errors5xx = new Rate('peo_http_5xx');
const samples = new Counter('peo_samples');
const violations = new Counter('peo_isolation_violations');
const uncertain = new Counter('peo_write_indeterminate');
const writes = new Counter('peo_writes_confirmed');
const thresholds = { checks: ['rate==1'], peo_isolation_violations: ['count==0'], peo_write_indeterminate: ['count==0'] };
for (const name of cfg.selected) {
  const write = name === 'register' || name === 'update';
  thresholds[`peo_end_to_end_ms{operation:${name}}`] = [`p(95)<=${write ? 600 : 300}`, `p(99)<=${write ? 1500 : 800}`];
  thresholds[`peo_http_5xx{operation:${name}}`] = ['rate<=0.01'];
  thresholds[`peo_samples{operation:${name}}`] = ['count>0'];
}
export const options = { scenarios: cfg.scenarios, thresholds, summaryTrendStats: ['count', 'avg', 'min', 'med', 'p(95)', 'p(99)', 'max'], tags: { profile: cfg.profile } };
const identity = (a) => __ENV[`IDENTITY_URL_${a}`].replace(/\/$/, '');
function access(alias, data) {
  const token = tokenFor(alias, data[alias], identity(alias), __ENV[`LOAD_USERNAME_${alias}`], __ENV[`LOAD_PASSWORD_${alias}`]);
  if (!token) { check(null, { 'Identity session available': () => false }); throw new Error(`Identity session failed for tenant ${alias}`); }
  let claims;
  try { claims = JSON.parse(encoding.b64decode(token.split('.')[1], 'rawurl', 's')); } catch (_) { throw new Error('Invalid JWT'); }
  if (String(claims.tid).toLowerCase() !== __ENV[`TENANT_${alias}`].toLowerCase()) throw new Error('Identity tenant mismatch');
  return token;
}
export function setup() {
  violations.add(0); uncertain.add(0);
  const data = {};
  for (const alias of ['A', 'B']) {
    const res = http.get(`${identity(alias)}/v1/login-methods`, { tags: { endpoint: 'setup' }, redirects: 0 });
    if (res.status !== 200) throw new Error('Identity methods unavailable');
    const method = res.json('methods').find((m) => m.kind === 'LOCAL');
    if (!method) throw new Error('LOCAL Identity method unavailable');
    data[alias] = method.id;
    access(alias, data);
  }
  for (const alias of ['A', 'B']) {
    const token = access(alias, data);
    const response = http.get(`${cfg.base}/v1/personas/${fixture[alias][0]}`, { headers: { Authorization: `Bearer ${token}` }, tags: { endpoint: 'setup' }, redirects: 0 });
    if (response.status !== 200 || !validId(response, fixture[alias][0])) throw new Error('PEO authorization or fixture precheck failed');
  }
  if (academic) {
    const token = access(__ENV.ACA_TENANT_ALIAS, data);
    const response = http.get(`${cfg.base}/v1/academico/periodos/${academicFixture.period}`, { headers: { Authorization: `Bearer ${token}` }, tags: { endpoint: 'setup' }, redirects: 0 });
    let body = null; try { body = response.json(); } catch (_) { /* precheck fails */ }
    if (response.status !== 200 || !validPeriod(body) || body.id !== academicFixture.period) throw new Error('Academic policy or fixture precheck failed');
  }
  return data;
}
function request(operation, method, path, token, body) {
  const start = Date.now();
  const response = http.request(method, cfg.base + path, body ? JSON.stringify(body) : null, {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    tags: { endpoint: operation, operation }, redirects: 0,
    responseCallback: http.expectedStatuses(200, 201, 404),
  });
  elapsed.add(Date.now() - start, { operation });
  errors5xx.add(response.status >= 500 && response.status <= 599, { operation });
  samples.add(1, { operation });
  return response;
}
function index() { return (exec.vu.idInInstance - 1) % 100; }
function alias() { return exec.vu.idInInstance % 2 ? 'A' : 'B'; }
function other(a) { return a === 'A' ? 'B' : 'A'; }
function validId(response, id) { try { return response.json('id') === id; } catch (_) { return false; } }
export function query(data) {
  const a = alias(); const id = fixture[a][index()];
  const r = request('query', 'GET', `/v1/personas/${id}`, access(a, data));
  check(r, { 'own person': (x) => x.status === 200 && validId(x, id) });
}
export function list(data) {
  const a = alias();
  const r = request('list', 'GET', '/v1/personas?filtro%5Bpagina%5D=0&filtro%5Btamano%5D=100', access(a, data));
  let items = []; try { items = r.json('elementos'); } catch (_) { /* failed check */ }
  const ok = Array.isArray(items) && !items.some((item) => fixture[other(a)].includes(item.id));
  if (!ok) violations.add(1);
  check(r, { 'own list without foreign IDs': (x) => x.status === 200 && ok });
}
export function isolation(data) {
  const a = alias(); const id = fixture[other(a)][index()]; const token = access(a, data);
  const r = request('isolation', 'GET', `/v1/personas/${id}`, token);
  const listResponse = request('isolation', 'GET', `/v1/personas?filtro%5Bid%5D=${id}`, token);
  let items = null; try { items = listResponse.json('elementos'); } catch (_) { /* failed check */ }
  const ok = r.status === 404 && listResponse.status === 200 && Array.isArray(items) && items.length === 0;
  if (!ok) violations.add(1);
  check(r, { 'cross-tenant person and filtered list denied': () => ok });
}
function write(data, operation) {
  const a = alias(); const token = access(a, data); const id = fixture[a][index()];
  const key = `${__ENV.RUN_ID}-${operation}-${exec.vu.idInTest}-${exec.scenario.iterationInTest}`;
  const body = { datosPersonales: `MPC730 synthetic ${key}` };
  console.log(JSON.stringify({ event: 'write_intent', key, tenant: a, id: operation === 'update' ? id : null }));
  const r = request(operation, operation === 'register' ? 'POST' : 'PUT', operation === 'register' ? '/v2/personas' : `/v2/personas/${id}`, token, body);
  let resultId = null; try { resultId = r.json('id'); } catch (_) { /* indeterminate */ }
  const ok = r.status === (operation === 'register' ? 201 : 200) && uuid.test(resultId || '') && (operation === 'register' || resultId === id);
  if (!ok) {
    uncertain.add(1); console.log(JSON.stringify({ event: 'write_indeterminate', key, tenant: a, status: r.status, id: operation === 'update' ? id : null }));
    check(r, { 'write confirmed': () => false }); exec.test.abort('Write requires manual reconciliation'); return;
  }
  writes.add(1, { operation });
  console.log(JSON.stringify({ event: 'write_confirmed', key, tenant: a, id: resultId }));
  const read = http.get(`${cfg.base}/v1/personas/${resultId}`, { headers: { Authorization: `Bearer ${token}` }, tags: { endpoint: 'write-reconciliation' }, redirects: 0 });
  check(read, { 'write exists': (x) => x.status === 200 && validId(x, resultId) });
}
export function register(data) { write(data, 'register'); }
export function update(data) { write(data, 'update'); }

function responseBody(response) { try { return response.json(); } catch (_) { return null; } }
export function aca_periods(data) {
  const token = access(__ENV.ACA_TENANT_ALIAS, data);
  const one = request('aca_periods', 'GET', `/v1/academico/periodos/${academicFixture.period}`, token);
  const period = responseBody(one);
  check(one, { 'academic period matches fixture': () => one.status === 200 && validPeriod(period) && period.id === academicFixture.period });
  const page = request('aca_periods', 'GET', '/v1/academico/periodos?tamano=50', token);
  check(page, { 'academic period page valid': () => page.status === 200 && validPage(responseBody(page)) });
}
export function aca_structure(data) {
  const token = access(__ENV.ACA_TENANT_ALIAS, data);
  const r = request('aca_structure', 'GET', '/v1/academico/estructura', token);
  check(r, { 'academic structure and references': () => r.status === 200 && validStructure(responseBody(r), academicFixture) });
}
export function aca_pagination(data) {
  const token = access(__ENV.ACA_TENANT_ALIAS, data);
  const r = request('aca_pagination', 'GET', '/v1/academico/periodos?tamano=1', token);
  const first = responseBody(r);
  if (r.status !== 200 || !validPage(first) || !first.siguienteToken) {
    check(r, { 'academic pagination has next page': () => false }); return;
  }
  const next = request('aca_pagination', 'GET', `/v1/academico/periodos?tamano=1&token=${encodeURIComponent(first.siguienteToken)}`, token);
  check(next, { 'academic next page valid and distinct': () => next.status === 200 && validNextPage(first, responseBody(next)) });
}
export function aca_denial(data) {
  const unauthorized = other(__ENV.ACA_TENANT_ALIAS);
  const token = access(unauthorized, data);
  const r = request('aca_denial', 'GET', `/v1/academico/periodos/${academicFixture.period}`, token);
  const ok = r.status === 403;
  if (!ok) violations.add(1);
  check(r, { 'academic foreign tenant denied by policy': () => ok });
}
