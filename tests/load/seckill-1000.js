import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const activityId = __ENV.ACTIVITY_ID;
const tokens = (__ENV.JWT_TOKENS || '').split(',').map((token) => token.trim()).filter(Boolean);

export const options = {
  scenarios: {
    seckill: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 1000),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
  },
};

export default function () {
  if (!activityId || tokens.length === 0) {
    throw new Error('ACTIVITY_ID and JWT_TOKENS are required');
  }
  const token = tokens[(__VU - 1) % tokens.length];
  const response = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, JSON.stringify({
    receiverName: `load-${__VU}`,
    receiverPhone: `138${String(__VU).padStart(8, '0')}`,
    receiverAddress: 'Load test address',
  }), {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
  });
  check(response, {
    'request returned a business response': (result) => result.status === 200,
    'success or expected contention result': (result) => [0, 1017, 1018, 1019].includes(result.json('code')),
  });
}
