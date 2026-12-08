import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const tenantId = __ENV.TENANT_ID;
const classroomId = __ENV.AULA_ID;

export const options = {
  scenarios: {
    classroom_roll_call: {
      executor: 'per-vu-iterations',
      vus: 40,
      iterations: 1,
      maxDuration: '2m',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<300'],
    http_req_failed: ['rate<0.01'],
  },
};

export function setup() {
  if (!tenantId || !classroomId) {
    throw new Error('TENANT_ID and AULA_ID must be supplied as UUIDs');
  }

  const response = http.post(
    `${baseUrl}/v1/sesiones`,
    JSON.stringify({ aulaId: classroomId, fecha: new Date().toISOString().slice(0, 10) }),
    { headers: { 'Content-Type': 'application/json', 'X-Tenant-Id': tenantId } },
  );
  check(response, { 'session opened': (r) => r.status === 201 });
  if (response.status !== 201) {
    throw new Error(`Could not open attendance session: ${response.status} ${response.body}`);
  }
  return { sessionId: response.json('id') };
}

export default function (data) {
  const studentId = `00000000-0000-4000-8000-${String(__VU).padStart(12, '0')}`;
  const response = http.post(
    `${baseUrl}/v1/asistencias`,
    JSON.stringify({
      sesionId: data.sessionId,
      estudianteId: studentId,
      estado: 'PRESENTE',
    }),
    { headers: { 'Content-Type': 'application/json', 'X-Tenant-Id': tenantId } },
  );
  check(response, { 'attendance recorded': (r) => r.status === 201 });
}
