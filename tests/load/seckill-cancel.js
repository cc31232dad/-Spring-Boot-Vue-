import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';

const unexpectedFailures = new Rate('unexpected_failures');

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: { unexpected_failures: ['rate==0'] },
};
const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const activityId = __ENV.ACTIVITY_ID;
const token = __ENV.TOKEN;

export default function () {
  if (!activityId || !token) throw new Error('ACTIVITY_ID and TOKEN are required');
  const headers = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
  const payload = JSON.stringify({ receiverName: 'cancel-test', receiverPhone: '13800000000', receiverAddress: 'cancel-test' });
  const first = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, payload, { headers });
  const firstSuccess = first.status === 200 && first.json('code') === 0;
  unexpectedFailures.add(!firstSuccess);
  check(first, { 'first rush succeeds': () => firstSuccess });
  if (!firstSuccess) throw new Error(`first rush failed: HTTP ${first.status}, code ${first.json('code')}`);
  const orderId = first.json('data.id');
  const cancel = http.patch(`${baseUrl}/api/orders/${orderId}/cancel`, null, { headers });
  const cancelSuccess = cancel.status === 200 && cancel.json('data.status') === 'CANCELLED';
  unexpectedFailures.add(!cancelSuccess);
  check(cancel, { 'cancel succeeds': () => cancelSuccess });
  if (!cancelSuccess) throw new Error(`cancel failed: HTTP ${cancel.status}`);
  const second = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, payload, { headers });
  const repeatRejected = second.status === 409 && second.json('code') === 1017;
  unexpectedFailures.add(!repeatRejected);
  check(second, { 'repeat rush rejected as already bought': () => repeatRejected });
}
