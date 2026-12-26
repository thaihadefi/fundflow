// Two 80M subscriptions are accepted at the same moment in a 100M fund: exactly one may succeed.
//   k6 run k6/hard-cap-race.js
import http from 'k6/http';
import { check } from 'k6';
import { acceptRequest, finalState, prepareFund } from './session.js';

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: { checks: ['rate==1'] }, // any failed check makes k6 exit with an error
};

export function setup() {
  return prepareFund({ hardCap: 100000000, count: 2, amount: 80000000 });
}

export default function (data) {
  // batch() sends both requests in parallel.
  const responses = http.batch(data.subscriptions.map((id) => acceptRequest(data, id)));
  const instances = responses.map((r) => r.headers['X-Served-By']);
  console.log(responses.map((r, i) => `${instances[i]} -> ${r.status} ${r.json('code')}`).join(' | '));

  check(instances, {
    'two different upstreams': (hosts) => hosts.length === 2 && hosts.every(Boolean) && hosts[0] !== hosts[1],
  });
  check(responses, {
    'exactly one accepted': (rs) => rs.filter((r) => r.status === 200).length === 1,
    'the other refused for capacity': (rs) =>
      rs.filter((r) => r.status === 409 && r.json('code') === 'CAPACITY_EXCEEDED').length === 1,
  });
  check(finalState(data), {
    'committed amount is 80M': ({ fund }) => fund.committedAmount === 80000000,
    'ledger matches': ({ reconciliation }) => reconciliation.matches,
  });
}
