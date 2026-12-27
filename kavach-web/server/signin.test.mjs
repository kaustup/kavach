import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';

// The browser's side of the shared account, against a stand-in for Supabase. Nothing here
// touches the internet.
const store = new Map();
globalThis.localStorage = { getItem: (k) => store.get(k) ?? null, setItem: (k, v) => store.set(k, String(v)), removeItem: (k) => store.delete(k) };
globalThis.window = { location: { origin: 'https://kavach.example', assign(url) { this.went = url; } } };
let asked = [];
let answers = {};
globalThis.fetch = async (url, options = {}) => {
  const { pathname, search } = new URL(url, 'https://kavach.example');
  asked.push({ path: pathname + search, method: options.method ?? 'GET', token: options.headers?.Authorization });
  const [status, body] = answers[pathname] ?? [200, {}];
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
};
const { enterCode, forApp, forgetFamily, goGoogle, hasGoogle, fromApp, openLink, signOut } = await import('../src/signin.js');
const session = { access_token: 'a1', refresh_token: 'r1', expires_in: 3600 };

beforeEach(() => { store.clear(); asked = []; answers = { '/auth/v1/verify': [200, session], '/api/auth/email': [200, { user: { email: 'x@example.com' } }] }; });

test('after the code, what the app saved is shown with the same account', async () => {
  assert.equal((await enterCode('x@example.com', '123456')).email, 'x@example.com');
  answers['/rest/v1/family_members'] = [200, [{ slot: 1, name: 'Aama', number_hint: '********67', is_primary: true }]];
  answers['/rest/v1/devices'] = [200, [{ id: 'd', label: 'Android 15', app_version: '2.11' }]];
  const saved = await fromApp();
  assert.deepEqual([saved.ready, saved.family[0].name, saved.devices[0].app_version], [true, 'Aama', '2.11']);
  assert.ok(asked.filter((a) => a.path.startsWith('/rest/')).every((a) => a.token === 'Bearer a1'));
});

test('without an emailed sign-in there is nothing to show and nothing is asked', async () => {
  assert.equal(await fromApp(), null);
  assert.equal(asked.length, 0);
});

test('tables that do not exist yet are said to be missing, other trouble is an error', async () => {
  await enterCode('x@example.com', '123456');
  answers['/rest/v1/family_members'] = [404, { code: 'PGRST205' }];
  assert.equal((await fromApp()).ready, false);
  answers['/rest/v1/family_members'] = [500, {}];
  await assert.rejects(fromApp, /Could not load/);
});

test('an old token is renewed, and a refused one is forgotten', async () => {
  store.set('kavach.session', JSON.stringify({ access: 'old', refresh: 'r0', until: 0 }));
  answers['/auth/v1/token'] = [200, { ...session, access_token: 'a2' }];
  answers['/rest/v1/family_members'] = answers['/rest/v1/devices'] = [200, []];
  assert.equal((await fromApp()).ready, true);
  assert.equal(asked.at(-1).token, 'Bearer a2');
  store.set('kavach.session', JSON.stringify({ access: 'old', refresh: 'r0', until: 0 }));
  answers['/auth/v1/token'] = [400, { error_code: 'refresh_token_not_found' }];
  assert.equal(await fromApp(), null);
  assert.equal(store.has('kavach.session'), false);
});

test('logging out ends the session there too, and a link needs the browser that asked', async () => {
  await enterCode('x@example.com', '123456');
  await signOut();
  assert.equal(store.has('kavach.session'), false);
  assert.match(asked.at(-1).path, /logout\?scope=local/);
  await assert.rejects(forgetFamily, /Could not delete/);
  await assert.rejects(() => openLink('?code=abc'), /browser where you asked/);
});

test('Google opens only when it is switched on, and comes back to the same sign-in', async () => {
  answers['/auth/v1/settings'] = [200, { external: { google: false, email: true } }];
  assert.equal(await hasGoogle(), false);
  await assert.rejects(goGoogle(), /not ready yet/);
  answers['/auth/v1/settings'] = [200, { external: { google: true, email: true } }];
  assert.equal(await hasGoogle(), true);
  await goGoogle();
  const went = new URL(window.location.went);
  assert.equal(went.pathname, '/auth/v1/authorize');
  assert.deepEqual(['provider', 'redirect_to', 'code_challenge_method'].map((k) => went.searchParams.get(k)), ['google', 'https://kavach.example/auth/callback', 's256']);
  answers['/auth/v1/token'] = [200, session];
  assert.equal(forApp('?code=good-code-1'), null, 'this browser asked');
  assert.equal((await openLink('?code=good-code-1')).email, 'x@example.com');
  await assert.rejects(() => openLink('?error=access_denied'), /cancelled/);
});

test('a link the app asked for is handed to the app', () => {
  assert.equal(forApp('?code=good-code-1'), 'kavach://auth-callback?code=good-code-1');
  assert.equal(forApp('?code=bad"code<1'), null);
  assert.equal(forApp(''), null);
});
