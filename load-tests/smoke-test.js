import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 5,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'], // < 1% error rate
    http_req_duration: ['p(95)<200'], // 95% of requests under 200ms
  },
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export default function () {
  // Test Actuator Health
  const healthRes = http.get(`${BASE_URL}/actuator/health`);
  check(healthRes, {
    'health check status is 200': (r) => r.status === 200,
  });

  // Test Proxy Pass-Through
  const proxyRes = http.get(`${BASE_URL}/proxy/test`, {
    headers: { 'X-Tenant-Domain': 'api.alpha.org' },
  });
  check(proxyRes, {
    'proxy returned valid response or circuit break': (r) => r.status === 200 || r.status === 503,
  });

  sleep(1);
}

