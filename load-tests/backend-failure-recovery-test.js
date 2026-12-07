import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 20,
  duration: '1m',
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export default function () {
  // Test proxy behavior under simulated backend instability
  const res = http.get(`${BASE_URL}/proxy/fault-tolerant`, {
    headers: {
      'X-Simulated-Fault': '500',
    },
    timeout: '3s',
  });

  check(res, {
    'circuit breaker trips or returns valid gateway response': (r) =>
      r.status === 200 || r.status === 502 || r.status === 503 || r.status === 504,
  });

  sleep(0.5);
}

