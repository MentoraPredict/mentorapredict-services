// Sessions of identity-service for the load tests. Every request carries a tag `endpoint`, which the
// thresholds use to look at each route on its own.
import http from 'k6/http';
import { BASE_URL, credentials } from './config.js';

const JSON_HEADERS = { 'Content-Type': 'application/json' };
// A token is renewed this long before it expires.
const MARGIN_MS = 60 * 1000;

export function post(path, body, endpoint) {
  return http.post(`${BASE_URL}${path}`, JSON.stringify(body), { headers: JSON_HEADERS, tags: { endpoint } });
}

export function get(path, endpoint, token) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return http.get(`${BASE_URL}${path}`, { headers, tags: { endpoint } });
}

// Identifier of the LOCAL sign-in method of the installation, which the sign-in needs.
export function localMethodId() {
  const response = get('/v1/login-methods', 'setup');
  if (response.status !== 200) {
    throw new Error(`GET /v1/login-methods answered ${response.status}: is the service up at the BASE_URL?`);
  }
  const method = response.json('methods').find((candidate) => candidate.kind === 'LOCAL');
  if (!method) {
    throw new Error('The installation has no LOCAL sign-in method: create the local accounts provider first.');
  }
  return method.id;
}

// MOBILE is used because it returns the refresh token in the body. WEB keeps it in a Secure cookie,
// which k6 does not send over http.
export function signIn(methodId, endpoint) {
  const { username, password } = credentials();
  return post('/v1/sessions', { methodId, username, password, client: 'MOBILE' }, endpoint);
}

export function renew(refreshToken, endpoint) {
  return post('/v1/sessions/renewal', { refreshToken }, endpoint);
}

export function close(refreshToken, endpoint) {
  return post('/v1/sessions/closure', { refreshToken }, endpoint);
}

// Checks the account once before the load starts: a wrong password locks the account for fifteen
// minutes after five tries, so it must never fail inside the load.
export function assertSignIn(methodId) {
  const response = signIn(methodId, 'setup');
  if (response.status !== 200) {
    const hint = response.status === 403
      ? 'the password is temporary: sign in once from the web and choose a new one'
      : response.status === 401
        ? 'wrong user name or password, or this role cannot sign in with a password here'
        : 'see the answer of the service';
    throw new Error(`The sign-in of the load account answered ${response.status}: ${hint}.`);
  }
  close(response.json('refreshToken'), 'setup');
}

// Session of the current VU. Each VU signs in once and renews before the token expires, so the
// password hash is not part of the load of the routes that only read.
let session = null;

function store(response) {
  const body = response.json();
  session = {
    accessToken: body.accessToken,
    refreshToken: body.refreshToken,
    renewAt: Date.parse(body.expiresAt) - MARGIN_MS,
    refreshExpiresAt: Date.parse(body.refreshExpiresAt) - MARGIN_MS,
  };
}

export function accessToken(methodId) {
  const now = Date.now();
  if (session && now < session.renewAt) {
    return session.accessToken;
  }
  if (session && now < session.refreshExpiresAt) {
    const renewal = renew(session.refreshToken, 'session-renewal');
    if (renewal.status === 200) {
      store(renewal);
      return session.accessToken;
    }
  }
  session = null;
  const response = signIn(methodId, 'session-start');
  if (response.status !== 200) {
    return null;
  }
  store(response);
  return session.accessToken;
}
