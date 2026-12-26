import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { createApi } from './api.mjs';
import { Store } from './store.mjs';

const folder = mkdtempSync(join(tmpdir(), 'kavach-'));
const file = join(folder, 'db.json');
const server = createServer();
let base;

before(async () => {
  const api = createApi(new Store(file));
  server.on('request', async (req, res) => (await api(req, res)) || res.writeHead(404).end());
  await new Promise((done) => server.listen(0, '127.0.0.1', done));
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => {
  server.close();
  rmSync(folder, { recursive: true, force: true });
});

function person() {
  let cookie = '';
  return async (method, path, body, headers = {}) => {
    const res = await fetch(`${base}/api${path}`, { method, headers: { cookie, ...headers }, body: body ? JSON.stringify(body) : undefined });
    const set = res.headers.get('set-cookie');
    if (set) cookie = set.split(';')[0];
    return { status: res.status, set, ...(await res.json()) };
  };
}
const join_ = (name) => ({ name, email: `${name}@example.com`, password: 'a long test phrase' });

test('sign up, log out and log back in', async () => {
  const asha = person();
  const made = await asha('POST', '/auth/register', join_('asha'));
  assert.equal(made.status, 200);
  assert.match(made.set, /HttpOnly; SameSite=Strict/);
  assert.equal((await asha('GET', '/auth/me')).user.name, 'asha');
  assert.equal((await person()('POST', '/auth/register', join_('asha'))).status, 409);
  await asha('POST', '/auth/logout', {});
  assert.equal((await asha('GET', '/auth/me')).user, null);
  assert.equal((await asha('GET', '/state')).status, 401);
  assert.equal((await asha('POST', '/auth/login', { ...join_('asha'), password: 'wrong password' })).status, 401);
  assert.equal((await asha('POST', '/auth/login', join_('asha'))).status, 200);
  assert.ok(!readFileSync(file, 'utf8').includes('a long test phrase'));
});

test('weak or broken sign-ups are refused', async () => {
  const anyone = person();
  assert.equal((await anyone('POST', '/auth/register', { ...join_('b'), password: 'short' })).status, 400);
  assert.equal((await anyone('POST', '/auth/register', { ...join_('b'), email: 'nope' })).status, 400);
  assert.equal((await anyone('POST', '/auth/register', { ...join_('b'), name: ' ' })).status, 400);
});

test('guessing a password gets locked out', async () => {
  await person()('POST', '/auth/register', join_('locked'));
  const thief = person();
  const codes = [];
  for (let i = 0; i < 9; i++) codes.push((await thief('POST', '/auth/login', { email: 'locked@example.com', password: `guess ${i}` })).status);
  assert.deepEqual(codes, [...Array(8).fill(401), 429]);
});

test('requests from another site are refused', async () => {
  const user = person();
  assert.equal((await user('POST', '/auth/register', join_('csrf'), { origin: 'https://evil.example' })).status, 403);
});

test('people only see and change their own things', async () => {
  const [one, two] = [person(), person()];
  await one('POST', '/auth/register', join_('one'));
  await two('POST', '/auth/register', join_('two'));
  const { check, result } = await one('POST', '/checks', { text: 'Send me your OTP' });
  assert.equal(result.verdict, 'danger');
  const { incident } = await one('POST', '/incidents', { type: 'money', what: 'They called and took it.', amount: '5000' });
  const { blocked } = await one('POST', '/blocked', { number: '9841111111' });
  const state = await two('GET', '/state');
  assert.deepEqual([state.checks, state.incidents, state.blocked], [[], [], []]);
  assert.equal((await two('DELETE', `/checks/${check.id}`)).status, 404);
  assert.equal((await two('DELETE', `/incidents/${incident.id}`)).status, 404);
  assert.equal((await two('PATCH', `/incidents/${incident.id}`, { status: 'sent' })).status, 404);
  assert.equal((await two('DELETE', `/blocked/${blocked.id}`)).status, 404);
  assert.equal((await one('PATCH', `/incidents/${incident.id}`, { status: 'sent' })).incident.status, 'sent');
  assert.equal((await one('GET', '/state')).checks.length, 1);
});

test('reports about one number add up, once per person', async () => {
  let last;
  for (const [name, form] of [['r1', '9800000001'], ['r2', '+977 980-0000001'], ['r3', '00977 9800000001']]) {
    const user = person();
    await user('POST', '/auth/register', join_(name));
    last = await user('POST', '/numbers/report', { number: form, category: 'kyc' });
    assert.equal(last.status, 200);
    assert.equal((await user('POST', '/numbers/report', { number: form, category: 'kyc' })).status, 409);
  }
  assert.equal(last.number.reports, 3);
  assert.equal(last.number.verdict, 'danger');
  assert.ok(!JSON.stringify(last).includes('r1@example.com'));
});

test('history can be switched off', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('quiet'));
  await user('PATCH', '/account', { keepHistory: false });
  assert.equal((await user('POST', '/checks', { text: 'private words here' })).check, null);
  assert.deepEqual((await user('GET', '/state')).checks, []);
  assert.ok(!readFileSync(file, 'utf8').includes('private words here'));
});

test('changing the password logs out other devices', async () => {
  const [laptop, phone] = [person(), person()];
  await laptop('POST', '/auth/register', join_('mover'));
  await phone('POST', '/auth/login', join_('mover'));
  assert.equal((await laptop('POST', '/account/password', { current: 'nope', next: 'another long phrase' })).status, 403);
  assert.equal((await laptop('POST', '/account/password', { current: 'a long test phrase', next: 'another long phrase' })).status, 200);
  assert.equal((await phone('GET', '/auth/me')).user, null);
  assert.ok((await laptop('GET', '/auth/me')).user);
});

test('deleting an account removes everything', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('leaving'));
  await user('POST', '/checks', { text: 'remember-this-text' });
  await user('POST', '/numbers/report', { number: '9811111111', category: 'otp' });
  assert.equal((await user('POST', '/account/delete', { password: 'wrong' })).status, 403);
  assert.equal((await user('POST', '/account/delete', { password: 'a long test phrase' })).status, 200);
  const saved = readFileSync(file, 'utf8');
  for (const trace of ['leaving@example.com', 'remember-this-text', '+9779811111111']) assert.ok(!saved.includes(trace), trace);
});

test('bad input gets a clear answer', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('typo'));
  assert.equal((await user('POST', '/checks', { text: '  ' })).status, 400);
  assert.equal((await user('POST', '/numbers/check', { number: 'abc' })).status, 400);
  assert.equal((await user('POST', '/incidents', { type: 'money', what: 'x' })).status, 400);
  assert.equal((await user('POST', '/incidents', { type: 'money', what: 'long enough text', amount: 'lots' })).status, 400);
  assert.equal((await user('PUT', '/safety', { id: '__proto__', done: true })).status, 400);
  assert.equal((await user('GET', '/nothing')).status, 404);
  const broken = await fetch(`${base}/api/auth/login`, { method: 'POST', body: '{oops' });
  assert.equal(broken.status, 400);
});
