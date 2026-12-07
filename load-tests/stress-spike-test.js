import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 10 },   // Warm-up baseline
    { duration: '10s', target: 150 },  // Sudden sharp spike
    { duration: '30s', target: 150 },  // Peak traffic burst
    { duration: '10s', target: 20 },   // Fast drop to observe recovery
    { duration: '20s', target: 0 },    // Cooldown
  ],
  thresholds: {
    http_req_failed: ['rate<0.05'],    // Max 5% failure during extreme surge
    http_req_duration: ['p(95)<800'],
  },
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export default function () {
  const res = http.get(`${BASE_URL}/actuator/health`);
  check(res, {
    'system responds during burst': (r) => r.status === 200 || r.status === 429,
  });
  sleep(0.1);
}

