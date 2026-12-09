// Settings shared by the load tests of module A: identity-service and, when the target is the API
// Gateway, the api-authorizer that protects it.

export function env(name, fallback) {
  const value = __ENV[name];
  if (value !== undefined && value !== '') {
    return value;
  }
  if (fallback === undefined) {
    throw new Error(`${name} is required`);
  }
  return fallback;
}

export const BASE_URL = env('BASE_URL', 'http://localhost:8081').replace(/\/+$/, '');

// A load test fills the database with sessions and can lock accounts. Only the local stack and QA are
// valid targets, and QA has to be named, because its address does not tell it apart from production.
function assertSafeTarget() {
  const host = BASE_URL.replace(/^https?:\/\//, '').split(/[/:]/)[0];
  if (host === 'localhost' || host === '127.0.0.1') {
    return;
  }
  if (env('TARGET_ENV', '') !== 'qa') {
    throw new Error(
      `BASE_URL ${BASE_URL} is not local. Load tests run only against the local stack or QA: ` +
        'set TARGET_ENV=qa to confirm that the target is QA.',
    );
  }
}
assertSafeTarget();

export const SCENARIO_NAMES = ['public', 'sign-in', 'authorized'];

export function selectedScenarios() {
  const selected = env('SCENARIOS', SCENARIO_NAMES.join(','))
    .split(',')
    .map((name) => name.trim())
    .filter(Boolean);
  const unknown = selected.filter((name) => !SCENARIO_NAMES.includes(name));
  if (unknown.length > 0 || selected.length === 0) {
    throw new Error(`SCENARIOS must list some of ${SCENARIO_NAMES.join(', ')}; got '${unknown.join(',')}'`);
  }
  return selected;
}

// Requests per second of each scenario at the base of every profile. A sign-in costs a password hash,
// so it gets a much lower rate than the routes that only read.
const BASE_RATES = {
  smoke: { public: 5, 'sign-in': 1, authorized: 3 },
  load: { public: 40, 'sign-in': 4, authorized: 20 },
  stress: { public: 40, 'sign-in': 4, authorized: 20 },
};

const PROFILES = {
  smoke: { duration: '1m', vus: 10, maxVus: 30 },
  load: { duration: '5m', vus: 40, maxVus: 150 },
  // Doubles and then quadruples the rate of load to find where the service stops answering in time.
  stress: {
    vus: 60,
    maxVus: 400,
    stages: (rate) => [
      { duration: '2m', target: rate },
      { duration: '3m', target: rate },
      { duration: '2m', target: rate * 2 },
      { duration: '3m', target: rate * 2 },
      { duration: '2m', target: rate * 4 },
      { duration: '3m', target: rate * 4 },
      { duration: '1m', target: 0 },
    ],
  },
};

export const PROFILE = env('PROFILE', 'smoke');
if (!PROFILES[PROFILE]) {
  throw new Error(`PROFILE '${PROFILE}' is unknown: use one of ${Object.keys(PROFILES).join(', ')}`);
}
const profile = PROFILES[PROFILE];
// RATE_FACTOR scales every rate, for a QA that is smaller or bigger than the one the rates assume.
const RATE_FACTOR = Number(env('RATE_FACTOR', '1'));
if (!(RATE_FACTOR > 0)) {
  throw new Error('RATE_FACTOR must be a positive number');
}

// DURATION shortens or lengthens the profiles that run at a constant rate, for example 20s.
const DURATION = env('DURATION', profile.duration || '');

function seconds(duration) {
  const match = /^(\d+)(s|m|h)$/.exec(duration);
  return Number(match[1]) * { s: 1, m: 60, h: 3600 }[match[2]];
}

function rateOf(name) {
  return Math.max(1, Math.round(BASE_RATES[PROFILE][name] * RATE_FACTOR));
}

// Requests that k6 should start in the whole run. A run that could not start them, for lack of free
// VUs, must not pass: that is what `dropped_iterations` counts.
function expectedIterations(name) {
  const rate = rateOf(name);
  if (!profile.stages) {
    return rate * seconds(DURATION);
  }
  let previous = 1;
  let total = 0;
  for (const stage of profile.stages(rate)) {
    total += seconds(stage.duration) * ((previous + stage.target) / 2);
    previous = stage.target;
  }
  return total;
}

export function scenarioOf(name, exec) {
  const rate = rateOf(name);
  const common = { exec, preAllocatedVUs: profile.vus, maxVUs: profile.maxVus, gracefulStop: '10s' };
  if (profile.stages) {
    return { ...common, executor: 'ramping-arrival-rate', startRate: 1, timeUnit: '1s', stages: profile.stages(rate) };
  }
  return { ...common, executor: 'constant-arrival-rate', rate, timeUnit: '1s', duration: DURATION };
}

export function totalExpectedIterations(names) {
  return names.reduce((sum, name) => sum + expectedIterations(name), 0);
}

// 95th percentile, in milliseconds, that each kind of request has to meet.
export const P95_MS = {
  public: Number(env('P95_PUBLIC_MS', '300')),
  authorized: Number(env('P95_AUTHORIZED_MS', '500')),
  signIn: Number(env('P95_SIGN_IN_MS', '1500')),
  session: Number(env('P95_SESSION_MS', '500')),
};

// Account of the load test: a real one, with the role ADM and a password that is not temporary.
export function credentials() {
  return { username: env('LOAD_USERNAME'), password: env('LOAD_PASSWORD') };
}
