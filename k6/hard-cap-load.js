// 200 acceptances of 1M by 50 parallel users in a 100M fund: exactly 100 may succeed.
//   k6 run k6/hard-cap-load.js
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';
import { acceptRequest, finalState, prepareFund } from './session.js';

const COUNT = 200;
const AMOUNT = 1000000;
const HARD_CAP = 100000000;

const accepted = new Counter('accepted');
const refused = new Counter('refused_for_capacity');
const latency = new Trend('accept_duration', true);

export const options = {
  setupTimeout: '3m',
  scenarios: { rush: { executor: 'shared-iterations', vus: 50, iterations: COUNT } },
  thresholds: {
    accepted: [`count==${HARD_CAP / AMOUNT}`],
    refused_for_capacity: [`count==${COUNT - HARD_CAP / AMOUNT}`],
    checks: ['rate==1'],
  },
};

export function setup() {
  return prepareFund({ hardCap: HARD_CAP, count: COUNT, amount: AMOUNT });
}

export default function (data) {
  const [method, url, body, params] = acceptRequest(data, data.subscriptions[exec.scenario.iterationInTest]);
  const response = http.request(method, url, body, params);
  latency.add(response.timings.duration);
  if (response.status === 200) accepted.add(1);
  if (response.status === 409 && response.json('code') === 'CAPACITY_EXCEEDED') refused.add(1);
}

export function teardown(data) {
  check(finalState(data), {
    'fund is exactly full': ({ fund }) => fund.committedAmount === HARD_CAP,
    'ledger matches': ({ reconciliation }) => reconciliation.matches,
  });
}
