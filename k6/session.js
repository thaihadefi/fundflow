// Shared by the k6 scripts: logs in the demo accounts and prepares subscriptions ready to accept.
import http from 'k6/http';
import { fail } from 'k6';

const API = `${__ENV.BASE_URL || 'http://localhost:8088'}/api/v1`;

/** Logs in and returns the headers that every later request of this user needs. */
function login(email) {
  const jar = new http.CookieJar();
  const token = () => jar.cookiesForURL(API)['XSRF-TOKEN'][0];

  http.get(`${API}/auth/me`, { jar }); // sets the CSRF cookie
  const response = http.post(`${API}/auth/login`, { email, password: 'demo1234' }, {
    jar, headers: { 'X-XSRF-TOKEN': token() },
  });
  if (response.status !== 200) fail(`Cannot log in ${email}: ${response.status}. Is the demo profile on?`);
  http.get(`${API}/auth/me`, { jar }); // logging in replaces the CSRF token

  return {
    'Content-Type': 'application/json',
    'X-XSRF-TOKEN': token(),
    Cookie: `SESSION=${jar.cookiesForURL(API).SESSION[0]}; XSRF-TOKEN=${token()}`,
  };
}

export function send(user, path, body, extraHeaders = {}) {
  return http.post(`${API}${path}`, JSON.stringify(body || {}), { headers: { ...user, ...extraHeaders } });
}

function must(response) {
  if (response.status >= 300) fail(`${response.request.url}: ${response.status} ${response.body}`);
  return response.json('data');
}

/** A new open fund with `count` subscriptions of `amount`, all waiting for the fund manager. */
export function prepareFund({ hardCap, count, amount }) {
  const manager = login('manager@demo.example');
  const compliance = login('compliance@demo.example');
  const investor = login('an@demo.example');

  const fund = must(send(manager, '/funds', { name: `Load test fund ${new Date().toISOString().slice(11, 19)}`, hardCap, currency: 'USD', minTicket: 1 }));
  must(send(manager, `/funds/${fund.id}/open`));
  const subscriptions = [];
  for (let i = 0; i < count; i++) {
    const { subscription } = must(send(investor, '/subscriptions', { fundId: fund.id, amount }, { 'Idempotency-Key': `${fund.id}-${i}` }));
    const approved = must(send(compliance, `/subscriptions/${subscription.id}/approve`, { version: subscription.version }));
    subscriptions.push({ id: approved.id, version: approved.version });
  }
  return { manager, fundId: fund.id, subscriptions, amount };
}

export function acceptRequest({ manager, amount }, { id, version }) {
  return ['POST', `${API}/subscriptions/${id}/accept`, JSON.stringify({ version, amount }), { headers: manager }];
}

export function finalState({ manager, fundId }) {
  const read = (path) => must(http.get(`${API}/funds/${fundId}${path}`, { headers: manager }));
  return { fund: read(''), reconciliation: read('/reconciliation') };
}
