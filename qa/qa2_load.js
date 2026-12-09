// QA2 Performance: the gateway adds no more than 30 ms at p95 to a tool
// call at 100 calls per second. Two identical constant-rate scenarios hit
// the same mock tool, first directly, then through AgentGate; the
// difference of the p95 latencies is the gateway overhead.
//   docker compose --profile qa run --rm k6
import http from 'k6/http';
import encoding from 'k6/encoding';
import { check } from 'k6';
import { Trend } from 'k6/metrics';

const GATEWAY = __ENV.GATEWAY_URL || 'http://localhost:8080';
const TOOLS = __ENV.TOOLS_URL || 'http://localhost:8081';
const AUTH = __ENV.AUTH_URL || 'http://localhost:9000';
const RATE = Number(__ENV.RATE || 100);
const DURATION = __ENV.DURATION || '60s';

const direct = new Trend('latency_direct', true);
const gateway = new Trend('latency_gateway', true);

export const options = {
  scenarios: {
    direct: { executor: 'constant-arrival-rate', rate: RATE, timeUnit: '1s', duration: DURATION,
              preAllocatedVUs: 50, maxVUs: 200, exec: 'directCall' },
    gateway: { executor: 'constant-arrival-rate', rate: RATE, timeUnit: '1s', duration: DURATION,
               preAllocatedVUs: 50, maxVUs: 200, exec: 'gatewayCall', startTime: '70s' },
  },
  thresholds: {
    'checks': ['rate>0.99'],
  },
};

export function setup() {
  const basic = encoding.b64encode('support-bot:' + __ENV.SUPPORT_BOT_SECRET);
  const res = http.post(AUTH + '/oauth2/token', 'grant_type=client_credentials&scope=agentgate.tools.read',
    { headers: { Authorization: 'Basic ' + basic, 'Content-Type': 'application/x-www-form-urlencoded' } });
  return { token: res.json('access_token') };
}

export function directCall() {
  const sku = 'SKU-' + Math.floor(Math.random() * 1000);
  const res = http.get(TOOLS + '/inventory/' + sku);
  direct.add(res.timings.duration);
  check(res, { 'direct 200': r => r.status === 200 });
}

export function gatewayCall(data) {
  const sku = 'SKU-' + Math.floor(Math.random() * 1000);
  const res = http.post(GATEWAY + '/api/gateway/calls',
    JSON.stringify({ toolName: 'check_inventory', arguments: { sku } }),
    { headers: { Authorization: 'Bearer ' + data.token, 'Content-Type': 'application/json' } });
  gateway.add(res.timings.duration);
  check(res, { 'gateway executed': r => r.status === 200 && r.json('outcome') === 'EXECUTED' });
}

export function handleSummary(data) {
  const p95Direct = data.metrics.latency_direct.values['p(95)'];
  const p95Gateway = data.metrics.latency_gateway.values['p(95)'];
  const overhead = p95Gateway - p95Direct;
  const result = {
    rate: RATE, duration: DURATION,
    p95DirectMs: p95Direct, p95GatewayMs: p95Gateway, p95OverheadMs: overhead,
    pass: overhead <= 30,
  };
  return {
    stdout: '\nQA2 ' + JSON.stringify(result, null, 2) + '\n',
    [(__ENV.RESULTS_DIR || '/qa/results') + '/qa2-result.json']: JSON.stringify({ result, k6: data }, null, 2),
  };
}
