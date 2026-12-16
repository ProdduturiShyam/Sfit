import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 15 },
    { duration: '20s', target: 30 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:5000';

export default function () {
  const healthRes = http.get(`${BASE_URL}/api/health`);
  check(healthRes, { 'health 200': (r) => r.status === 200 });

  const prodRes = http.get(`${BASE_URL}/api/products?sort=price-low`);
  check(prodRes, { 'products 200': (r) => r.status === 200 });

  const chatRes = http.post(
    `${BASE_URL}/api/chatbot`,
    JSON.stringify({ message: 'chest 108 cm' }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(chatRes, { 'chatbot 200': (r) => r.status === 200 });

  sleep(0.2);
}
