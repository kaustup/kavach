import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { connect } from 'node:net';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { parseNumber } from '../shared/phone.js';
import { codeOf, linkSubject, numberSubject } from '../shared/reports.js';
import { createApi } from './api.mjs';
import { confirmedList } from './confirmed.mjs';
import { addressKey } from './security.mjs';
import { Store } from './store.mjs';

const folder = mkdtempSync(join(tmpdir(), 'kavach-'));
const file = join(folder, 'db.json');
const server = createServer();
let base;
let store;
let confirmed = null;

before(async () => {
  const api = createApi(store = new Store(file), { ipHeader: 'x-real-ip', confirmed: async () => confirmed });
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

const ip = (address) => ({ 'x-real-ip': address });

test('a broken address gets an answer instead of stopping the server', async () => {
  for (const path of ['//', '/\\', 'http://[']) {
    const line = await new Promise((done, fail) => {
      const socket = connect(server.address().port, '127.0.0.1', () => socket.write(`GET ${path} HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n`));
      socket.once('data', (data) => { done(String(data).split('\r\n')[0]); socket.destroy(); });
      socket.once('error', fail);
    });
    assert.match(line, /^HTTP\/1\.1 4\d\d/, path);
  }
  assert.equal((await person()('GET', '/auth/me')).status, 200);
});

test('IPv6 visitors are counted by their network', () => {
  assert.equal(addressKey('2001:db8:1:2:aaaa::1'), addressKey('2001:0db8:0001:0002:ffff:1:2:3'));
  assert.notEqual(addressKey('2001:db8:1:2::1'), addressKey('2001:db8:1:3::1'));
  assert.equal(addressKey('::ffff:1.2.3.4'), '1.2.3.4');
  assert.equal(addressKey('::1'), '0:0:0:0::/64');
});

test('changing address does not allow endless guesses', async () => {
  await person()('POST', '/auth/register', join_('spread'), ip('10.0.0.1'));
  let last;
  for (let i = 0; i < 51; i++) last = await person()('POST', '/auth/login', { email: 'spread@example.com', password: 'nope' }, ip(`10.1.${i}.1`));
  assert.equal(last.status, 429);
});

test('sessions and reports cannot pile up', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('piler'), ip('10.0.0.2'));
  const { user: me } = await user('GET', '/auth/me');
  for (let i = 0; i < 7; i++) await person()('POST', '/auth/login', join_('piler'), ip('10.0.0.2'));
  assert.equal(Object.values(store.data.sessions).filter((s) => s.userId === me.id).length, 5);
  const fresh = person();
  await fresh('POST', '/auth/login', join_('piler'), ip('10.0.0.2'));
  const codes = [];
  for (let i = 0; i < 21; i++) codes.push((await fresh('POST', '/incidents', { type: 'money', what: 'They called and took it.' }, ip('10.0.0.2'))).status);
  assert.deepEqual([codes.filter((c) => c === 200).length, codes.at(-1)], [20, 429]);
});

test('a full store takes nothing new but still lets people delete', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('late'), ip('10.0.0.3'));
  const { blocked } = await user('POST', '/blocked', { number: '9841111112' }, ip('10.0.0.3'));
  Object.defineProperty(store, 'full', { value: true, configurable: true });
  assert.equal((await person()('POST', '/auth/register', join_('later'), ip('10.0.0.3'))).status, 503);
  assert.equal((await user('POST', '/checks', { text: 'hello there' }, ip('10.0.0.3'))).status, 503);
  assert.equal((await user('DELETE', `/blocked/${blocked.id}`, undefined, ip('10.0.0.3'))).status, 200);
  delete store.full;
});

test('odd origins and empty logouts are handled quietly', async () => {
  assert.equal((await person()('POST', '/auth/login', join_('x'), { origin: 'null' })).status, 403);
  let saves = 0;
  const save = store.save;
  store.save = () => { saves++; };
  await person()('POST', '/auth/logout', {});
  store.save = save;
  assert.equal(saves, 0);
});

const REPORTED_LINK = 'https://new-offer-nepal.com/a';

test('confirmed reports reach checks, numbers and the homepage list', async () => {
  const user = person();
  await user('POST', '/auth/register', join_('linked'), ip('10.0.0.9'));
  assert.equal((await user('POST', '/checks', { text: REPORTED_LINK }, ip('10.0.0.9'))).result.verdict, 'clear');
  assert.deepEqual((await user('POST', '/checks', { text: REPORTED_LINK }, ip('10.0.0.9'))).result.subjects, [], 'Nothing to report while Supabase is not set up');
  const number = parseNumber('9807654321');
  confirmed = { [await codeOf(linkSubject(REPORTED_LINK))]: 3, [await codeOf(numberSubject(number))]: 4 };
  const { result, check } = await user('POST', '/checks', { text: REPORTED_LINK }, ip('10.0.0.9'));
  assert.deepEqual([result.verdict, check.verdict, result.reasons[0].title], ['careful', 'careful', '3 people reported this']);
  assert.equal((await user('POST', '/numbers/check', { number: '980-7654321' }, ip('10.0.0.9'))).number.headline, 'People reported this number');
  assert.deepEqual((await person()('GET', '/confirmed')).list, confirmed);
  confirmed = null;
});

test('a slow or broken Supabase never breaks the site', async () => {
  const code = 'a'.repeat(64);
  let answer = [200, JSON.stringify({ [code]: 3, rubbish: 9, ['b'.repeat(64)]: 'x' })];
  const fake = createServer((req, res) => { if (answer) res.writeHead(answer[0]).end(answer[1]); });
  await new Promise((done) => fake.listen(0, '127.0.0.1', done));
  const get = confirmedList({ url: `http://127.0.0.1:${fake.address().port}`, key: 'x', fresh: -1, wait: 200 });
  const quiet = console.error;
  console.error = () => {};
  try {
    assert.deepEqual(await get(), { [code]: 3 });
    for (answer of [[500, ''], [200, '<html>'], [404, '{}'], null]) {
      await get();
      await new Promise((done) => setTimeout(done, answer ? 60 : 260));
      assert.deepEqual(await get(), { [code]: 3 });
    }
    assert.deepEqual(await confirmedList({ url: 'http://127.0.0.1:1', key: 'x', wait: 200 })(), null);
  } finally {
    console.error = quiet;
    fake.closeAllConnections();
    fake.close();
  }
});
