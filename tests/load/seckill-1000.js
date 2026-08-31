import http from 'k6/http';
import { check } from 'k6';
import { SharedArray } from 'k6/data';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const activityId = __ENV.ACTIVITY_ID;
const tokenFile = __ENV.TOKEN_FILE || 'tests/load/output/buyer-tokens.json';
const tokens = new SharedArray('buyer tokens', () => JSON.parse(open(tokenFile)));

export const options = {
  scenarios: {
    seckill: {
      executor: 'shared-iterations',
      vus: Number(__ENV.VUS || 1000),
      iterations: tokens.length,
      maxDuration: __ENV.MAX_DURATION || '2m',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
    unexpected_failures: ['rate<0.01'],
  },
};

export default function () {
  if (!activityId || tokens.length === 0) {
    throw new Error('ACTIVITY_ID and TOKEN_FILE are required');
  }
  const token = tokens[__ITER];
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
