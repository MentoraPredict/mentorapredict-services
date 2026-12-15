// Tenant-specific Identity sessions, following the same MOBILE/rotation contract as session.js.
import http from 'k6/http';
import { sessionState } from './session-state.js';
const sessions = {};
export function tokenFor(alias, methodId, identity, username, password) {
  const now = Date.now();
  let session = sessions[alias];
  if (session && now < session.renewAt) return session.accessToken;
  const post = (path, body, endpoint) => http.post(`${identity}${path}`, JSON.stringify(body), {
    headers: { 'Content-Type': 'application/json' }, tags: { endpoint }, redirects: 0,
  });
  let response;
  if (session && now < session.refreshExpiresAt) response = post('/v1/sessions/renewal', { refreshToken: session.refreshToken }, 'session-renewal');
  else response = post('/v1/sessions', { username, password, methodId, client: 'MOBILE' }, 'session-start');
  if (response.status !== 200) { delete sessions[alias]; return null; }
  const state = sessionState(response.json());
  if (!state.accessToken || !state.refreshToken || !Number.isFinite(state.renewAt) || !Number.isFinite(state.refreshExpiresAt)) return null;
  sessions[alias] = state;
  return state.accessToken;
}
