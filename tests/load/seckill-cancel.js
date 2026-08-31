import http from 'k6/http';
import { check } from 'k6';

export const options = { vus: 1, iterations: 1 };
const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const activityId = __ENV.ACTIVITY_ID;
const token = __ENV.TOKEN;

export default function () {
  if (!activityId || !token) throw new Error('ACTIVITY_ID and TOKEN are required');
  const headers = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
  const payload = JSON.stringify({ receiverName: 'cancel-test', receiverPhone: '13800000000', receiverAddress: 'cancel-test' });
  const first = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, payload, { headers });
  check(first, { 'first rush succeeds': (r) => r.status === 200 && r.json('code') === 0 });
  const orderId = first.json('data.id');
  const cancel = http.patch(`${baseUrl}/api/orders/${orderId}/cancel`, null, { headers });
  check(cancel, { 'cancel succeeds': (r) => r.status === 200 && r.json('data.status') === 'CANCELLED' });
  const second = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, payload, { headers });
  check(second, { 'repeat rush rejected': (r) => r.status !== 200 || r.json('code') === 1019 });
}
