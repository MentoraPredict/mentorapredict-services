import base64
import hashlib
import html
import http.cookiejar
import json
import os
import re
import socket
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
project = 'mpc575auth' + uuid.uuid4().hex[:8]

def port():
    with socket.socket() as s:
        s.bind(('127.0.0.1', 0))
        return s.getsockname()[1]

kc_port, db_port, peo_port = port(), port(), port()
base = f'http://localhost:{kc_port}'
tenant_a, tenant_b = str(uuid.uuid4()), str(uuid.uuid4())
env = os.environ.copy()
for name in list(env):
    if name.startswith(('SPRING_', 'DB_', 'PEO_', 'OIDC_', 'MENTORA_', 'KAFKA_', 'FLYWAY_', 'KEYCLOAK_')) or name in ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS'):
        del env[name]
env.update(KEYCLOAK_PORT=str(kc_port), PEO_DB_PORT=str(db_port),
           KEYCLOAK_DB_PASSWORD='synthetic-local-only', KEYCLOAK_ADMIN_USERNAME='synthetic-admin',
           KEYCLOAK_ADMIN_PASSWORD='synthetic-local-only')

def wait_url(url, timeout=240):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        try:
            with urllib.request.urlopen(url, timeout=3) as response:
                if response.status == 200:
                    return
        except (OSError, urllib.error.URLError):
            time.sleep(2)
    raise RuntimeError('Timeout waiting for ' + url)

def call(url, method='GET', data=None, token=None):
    headers = {}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    if isinstance(data, (dict, list)):
        data = json.dumps(data).encode()
        headers['Content-Type'] = 'application/json'
    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()

def form(url, values):
    data = urllib.parse.urlencode(values).encode()
    with urllib.request.urlopen(urllib.request.Request(url, data=data), timeout=20) as response:
        return json.load(response)

def admin_request(path, method='GET', body=None):
    status, content = call(base + '/admin/realms/mentora' + path, method, body, admin)
    if status not in (200, 201, 204):
        raise RuntimeError(f'Keycloak admin {method} {path}: HTTP {status}')
    return json.loads(content) if content else None

def create_user(role, tenant):
    name = 'synthetic-' + uuid.uuid4().hex
    admin_request('/users', 'POST', {'username': name, 'enabled': True,
        'email': name + '@example.test', 'emailVerified': True, 'firstName': 'Synthetic',
        'lastName': 'User', 'attributes': {'tid': [tenant]},
        'credentials': [{'type': 'password', 'value': 'synthetic-only-password', 'temporary': False}]})
    user = admin_request('/users?username=' + name + '&exact=true')[0]['id']
    role_data = admin_request('/roles/' + role)
    admin_request('/users/' + user + '/role-mappings/realm', 'POST', [role_data])
    return name

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if newurl.startswith('http://localhost:5173/'):
            return None
        return super().redirect_request(req, fp, code, msg, headers, newurl)

def sign_in(username):
    verifier = base64.urlsafe_b64encode(os.urandom(32)).rstrip(b'=').decode()
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b'=').decode()
    redirect = 'http://localhost:5173/callback'
    params = {'client_id': 'mentora-web', 'response_type': 'code', 'scope': 'openid',
              'redirect_uri': redirect, 'code_challenge': challenge, 'code_challenge_method': 'S256'}
    cookies = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cookies), NoRedirect())
    with opener.open(base + '/realms/mentora/protocol/openid-connect/auth?' + urllib.parse.urlencode(params)) as response:
        page = response.read().decode()
        raw_cookies = response.headers.get_all('Set-Cookie', [])
    action = re.search(r'<form[^>]*\bid="kc-form-login"[^>]*\baction="([^"]+)"', page)
    if not action:
        action = re.search(r'<form[^>]*\baction="([^"]+)"[^>]*\bid="kc-form-login"', page)
    if not action:
        raise RuntimeError('Keycloak login form not found')
    data = urllib.parse.urlencode({'username': username, 'password': 'synthetic-only-password'}).encode()
    try:
        cookie_header = '; '.join(item.split(';', 1)[0] for item in raw_cookies)
        opener.open(urllib.request.Request(html.unescape(action.group(1)), data=data, headers={'Cookie': cookie_header}), timeout=20)
        raise RuntimeError('Login did not redirect to callback')
    except urllib.error.HTTPError as response:
        location = response.headers.get('Location', '')
        if response.code not in (302, 303) or not location.startswith(redirect):
            raise RuntimeError('Keycloak login did not produce authorization code')
    code = urllib.parse.parse_qs(urllib.parse.urlparse(location).query)['code'][0]
    return form(base + '/realms/mentora/protocol/openid-connect/token',
        {'grant_type': 'authorization_code', 'client_id': 'mentora-web', 'code': code,
         'redirect_uri': redirect, 'code_verifier': verifier})['access_token']

with tempfile.TemporaryDirectory(prefix=project) as tmp:
    override = Path(tmp) / 'override.yml'
    override.write_text('services:\n  people-postgres:\n    container_name: ' + project + '-people-postgres\n', encoding='utf-8')
    empty_env = Path(tmp) / 'empty.env'
    empty_env.write_text('', encoding='utf-8')
    compose = ['docker', 'compose', '--env-file', str(empty_env), '-p', project, '-f', str(ROOT / 'compose.yml'), '-f', str(override), '--profile', 'keycloak']
    app = None
    log = None
    try:
        subprocess.run(compose + ['up', '-d', '--pull', 'never', 'keycloak', 'people-postgres'], env=env, check=True, stdout=subprocess.DEVNULL)
        wait_url(base + '/realms/mentora/.well-known/openid-configuration')
        admin = form(base + '/realms/master/protocol/openid-connect/token',
            {'grant_type': 'password', 'client_id': 'admin-cli', 'username': env['KEYCLOAK_ADMIN_USERNAME'], 'password': env['KEYCLOAK_ADMIN_PASSWORD']})['access_token']
        users = [(create_user('ADM', tenant_a), 'ADM A'), (create_user('ADM', tenant_b), 'ADM B'), (create_user('EST', tenant_a), 'EST A')]
        tokens = [sign_in(name) for name, _ in users]
        print('PASS Keycloak real authorization-code + PKCE: three synthetic users', flush=True)
        app_env = env.copy()
        app_env.update(SPRING_PROFILES_ACTIVE='dev', SERVER_PORT=str(peo_port), PEO_DB_PORT=str(db_port),
                       DB_URL=f'jdbc:postgresql://127.0.0.1:{db_port}/people',
                       DB_USER='peo_app', DB_PASSWORD='peo_app',
                       DB_MIGRATION_USER='peo_migrator', DB_MIGRATION_PASSWORD='peo_migrator',
                       OIDC_ISSUER_URI=base + '/realms/mentora',
                       OIDC_JWK_SET_URI=base + '/realms/mentora/protocol/openid-connect/certs',
                       MENTORA_API_AUDIENCE='mentora-api', PEO_EVENTS_RELAY_ENABLED='false')
        log = open(Path(tmp) / 'peo.log', 'w', encoding='utf-8')
        settings = subprocess.run(['java', '-XshowSettings:properties', '-version'], capture_output=True, text=True, check=True)
        java_home = re.search(r'^\s*java.home\s*=\s*(.+)$', settings.stderr, re.MULTILINE).group(1).strip()
        java_exe = str(Path(java_home) / 'bin' / ('java.exe' if os.name == 'nt' else 'java'))
        app = subprocess.Popen([java_exe, '-jar', str(ROOT / 'services/people-service/build/libs/people-service.jar')], env=app_env, stdout=log, stderr=subprocess.STDOUT)
        wait_url(f'http://127.0.0.1:{peo_port}/actuator/health/readiness', 180)
        api = f'http://127.0.0.1:{peo_port}/v1/personas'
        status, body = call(api, 'POST', {'datosCifrados': 'AQIDBA=='}, tokens[0])
        if status != 201: raise RuntimeError(f'PEO create: HTTP {status}')
        person = json.loads(body)['id']
        checks = [('authorized', call(api + '/' + person, token=tokens[0])[0], 200),
                  ('insufficient role', call(api + '/' + person, token=tokens[2])[0], 403),
                  ('cross tenant', call(api + '/' + person, token=tokens[1])[0], 404),
                  ('invalid token', call(api + '/' + person, token=tokens[0][:-5] + 'abcde')[0], 401)]
        for label, actual, expected in checks:
            print(f'{"PASS" if actual == expected else "FAIL"} {label}: HTTP {actual} expected {expected}', flush=True)
        if any(actual != expected for _, actual, expected in checks): raise RuntimeError('Unexpected PEO response')
        realm = admin_request('')
        realm['accessTokenLifespan'] = 1
        admin_request('', 'PUT', realm)
        expired_token = sign_in(users[0][0])
        print('Waiting for token expiry plus the validator clock tolerance', flush=True)
        time.sleep(65)
        expired_status = call(api + '/' + person, token=expired_token)[0]
        print(f'{"PASS" if expired_status == 401 else "FAIL"} expired Keycloak token: HTTP {expired_status} expected 401', flush=True)
        if expired_status != 401: raise RuntimeError('Expired token was not rejected')
    finally:
        if app:
            app.terminate()
            try: app.wait(timeout=20)
            except subprocess.TimeoutExpired:
                app.kill()
                app.wait()
        if log:
            log.close()
        subprocess.run(compose + ['stop', 'keycloak', 'keycloak-postgres', 'people-postgres'], env=env, check=False, stdout=subprocess.DEVNULL)
        print('Isolated Compose project stopped:', project, '(containers, volumes and network retained)', flush=True)
