// k6 load test of module A: identity-service, and the api-authorizer in front of it when BASE_URL is
// the API Gateway. See tests/load/README.md.
//
//   k6 run tests/load/module-a.js                       smoke against the local stack
//   k6 run -e PROFILE=load -e SCENARIOS=public tests/load/module-a.js
//
// Three scenarios run at the same time, each at its own rate (requests per second, whatever the latency):
//   public      GET /v1/login-methods and GET /oauth2/jwks, with no token
//   sign-in     a whole session: POST /v1/sessions, /v1/sessions/renewal and /v1/sessions/closure
//   authorized  GET /v1/roles and GET /v1/permissions with a token (the authorizer validates it)
import { check } from 'k6';
import exec from 'k6/execution';
import {
  LIMITS_MS,
  SIGN_IN_MAX_FAILURE,
  PROFILE,
  scenarioOf,
  selectedScenarios,
  totalExpectedIterations,
  credentials,
} from './lib/config.js';
import { accessToken, assertSignIn, close, get, localMethodId, renew, signIn } from './lib/session.js';

const SCENARIOS = selectedScenarios();
const needsAccount = SCENARIOS.includes('sign-in') || SCENARIOS.includes('authorized');
if (needsAccount) {
  credentials(); // fails now, with the name of the missing variable, and not in the middle of the run
}

const EXEC = { public: 'publicRoutes', 'sign-in': 'signInLifecycle', authorized: 'authorizedReads' };

function thresholds() {
  const limits = {
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
    // 5 % of the requests may stay unstarted, as k6 had no free VU for them.
    dropped_iterations: [`count<${Math.ceil(totalExpectedIterations(SCENARIOS) * 0.05)}`],
  };
  const limit = (tag, p95, p99) => {
    limits[`http_req_duration{endpoint:${tag}}`] = [`p(95)<${p95}`, `p(99)<${p99}`];
  };
  const read = (tag) => limit(tag, LIMITS_MS.readP95, LIMITS_MS.readP99);
  if (SCENARIOS.includes('public')) {
    read('login-methods');
    read('jwks');
  }
  if (SCENARIOS.includes('sign-in')) {
    limit('sign-in', LIMITS_MS.signInP95, LIMITS_MS.writeP99);
    limit('renewal', LIMITS_MS.renewalP95, LIMITS_MS.writeP99);
    limit('closure', LIMITS_MS.writeP95, LIMITS_MS.writeP99);
    limits['http_req_failed{endpoint:sign-in}'] = [`rate<${SIGN_IN_MAX_FAILURE}`];
  }
  if (SCENARIOS.includes('authorized')) {
    read('roles');
    read('permissions');
    // A VU signs in once and renews now and then: those requests are counted as errors, not as latency.
    limits['http_req_failed{endpoint:session-start}'] = ['rate<0.01'];
    limits['http_req_failed{endpoint:session-renewal}'] = ['rate<0.01'];
  }
  return limits;
}

export const options = {
  scenarios: Object.fromEntries(SCENARIOS.map((name) => [name, scenarioOf(name, EXEC[name])])),
  thresholds: thresholds(),
  setupTimeout: '2m',
  summaryTrendStats: ['count', 'avg', 'min', 'med', 'p(95)', 'p(99)', 'max'],
  tags: { profile: PROFILE },
};

export function setup() {
  if (!needsAccount) {
    return { methodId: null };
  }
  const methodId = localMethodId();
  assertSignIn(methodId);
  return { methodId };
}

export function publicRoutes() {
  if (Math.random() < 0.6) {
    const response = get('/v1/login-methods', 'login-methods');
    check(response, {
      'login-methods 200': (r) => r.status === 200 && Array.isArray(r.json('methods')),
    });
  } else {
    const response = get('/oauth2/jwks', 'jwks');
    check(response, { 'jwks 200': (r) => r.status === 200 && Array.isArray(r.json('keys')) });
  }
}

// One complete session per iteration, and it is closed at the end, so the run leaves no session open.
export function signInLifecycle(data) {
  const opened = signIn(data.methodId, 'sign-in');
  const ok = check(opened, {
    'sign-in 200': (r) => r.status === 200 && Boolean(r.json('refreshToken')),
  });
  if (!ok) {
    return;
  }
  let refreshToken = opened.json('refreshToken');
  const renewed = renew(refreshToken, 'renewal');
  check(renewed, { 'renewal 200': (r) => r.status === 200 && Boolean(r.json('refreshToken')) });
  if (renewed.status === 200) {
    // Every refresh token serves once: the next one is the one of the answer.
    refreshToken = renewed.json('refreshToken');
  }
  const closed = close(refreshToken, 'closure');
  check(closed, { 'closure 204': (r) => r.status === 204 });
}

export function authorizedReads(data) {
  const token = accessToken(data.methodId);
  if (!token) {
    return;
  }
  const route = exec.scenario.iterationInTest % 2 === 0 ? 'roles' : 'permissions';
  const response = get(`/v1/${route}`, route, token);
  check(response, { [`${route} 200`]: (r) => r.status === 200 });
}
