import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '30s', target: 20 },  // Ramp-up to 20 users
    { duration: '1m', target: 50 },   // Normal load at 50 users
    { duration: '30s', target: 50 },  // Steady state
    { duration: '20s', target: 0 },   // Ramp-down
  ],
  thresholds: {
    http_req_failed: ['rate<0.02'],    // Error rate must remain below 2%
    http_req_duration: ['p(95)<300', 'p(99)<600'], // P95 < 300ms, P99 < 600ms
  },
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export default function () {
  const params = {
    headers: {
      'User-Agent': 'k6-load-test-agent',
      'X-Forwarded-For': '198.51.100.42',
    },
  };

  const res = http.get(`${BASE_URL}/actuator/health`, params);
  check(res, {
    'status is 200': (r) => r.status === 200,
  });

  sleep(0.5);
}

