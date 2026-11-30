import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter, Rate } from 'k6/metrics';
import { SharedArray } from 'k6/data';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const activityId = __ENV.ACTIVITY_ID;
const tokenFile = __ENV.TOKEN_FILE;
const unexpectedFailures = new Rate('unexpected_failures');
const businessSuccesses = new Counter('business_successes');
const soldOutResults = new Counter('business_sold_out');
const alreadyBoughtResults = new Counter('business_already_bought');
const notPublishableResults = new Counter('business_not_publishable');
const orderFailedResults = new Counter('business_order_failed');
const authFailures = new Counter('auth_failures');
const httpFailures = new Counter('http_failures');
const transportFailures = new Counter('transport_failures');

if (!tokenFile) {
  throw new Error('TOKEN_FILE must be an absolute path to the prepared buyer token JSON');
}
const isAbsoluteTokenPath = (tokenFile.length > 2 && tokenFile[1] === ':' && (tokenFile[2] === '\\' || tokenFile[2] === '/'))
  || tokenFile[0] === '/' || tokenFile.startsWith('\\\\');
if (!isAbsoluteTokenPath) {
  throw new Error('TOKEN_FILE must be an absolute path; resolve tests/load/output/buyer-tokens.json before running k6');
}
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
  // shared-iterations gives __ITER per VU; iterationInTest is the global index.
  const tokenIndex = exec.scenario.iterationInTest;
  const token = tokens[tokenIndex];
  if (!token) {
    transportFailures.add(1);
    unexpectedFailures.add(true);
    return;
  }
  const response = http.post(`${baseUrl}/api/seckill/${activityId}/rush`, JSON.stringify({
    receiverName: `load-${tokenIndex + 1}`,
    receiverPhone: `138${String(tokenIndex + 1).padStart(8, '0')}`,
    receiverAddress: 'Load test address',
  }), {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
  });

  let code;
  let parseFailed = false;
  try {
    code = response.json('code');
  } catch (_) {
    parseFailed = true;
    transportFailures.add(1);
  }
  const expectedStatus = code === 0 ? response.status === 200 : response.status === 409;
  if (response.status === 401 || response.status === 403) authFailures.add(1);
  else if (response.status !== 200 && response.status !== 409) httpFailures.add(1);
  const expectedBusinessResult = !parseFailed && expectedStatus && [0, 1016, 1017, 1018, 1019].includes(code);
  unexpectedFailures.add(!expectedBusinessResult);
  if (code === 0) businessSuccesses.add(1);
  if (code === 1016) soldOutResults.add(1);
  if (code === 1017) alreadyBoughtResults.add(1);
  if (code === 1018) notPublishableResults.add(1);
  if (code === 1019) orderFailedResults.add(1);
  check(response, {
    'request returned an expected HTTP response': () => expectedStatus,
    'success or expected business result': () => expectedBusinessResult,
  });
}
