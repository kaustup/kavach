import { CATEGORIES, parseNumber, rateNumber } from '../shared/phone.js';
import { INCIDENT_TYPES, SAFETY_ITEMS } from '../shared/content.js';
import { numberSubject, peopleFor } from '../shared/reports.js';
import { MAX_LENGTH, scan, withPeople } from '../shared/scan.js';
import { Limiter, addressKey, hashPassword, hashToken, randomToken, verifyPassword } from './security.mjs';

const SESSION_DAYS = 14;
const SESSION_MS = SESSION_DAYS * 24 * 60 * 60 * 1000;
const MAX_CHECKS = 200;
const MAX_ROWS = 200;
const MAX_INCIDENTS = 20;
const MAX_SESSIONS = 5;

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

const now = () => new Date().toISOString();
const clean = (value, max) => (typeof value === 'string' ? value.trim().slice(0, max) : '');
const isEmail = (value) => value.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
const known = (list, id) => list.some((item) => item.id === id);

function readBody(req, limit = 40_000) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size <= limit) chunks.push(chunk);
    });
    req.on('error', reject);
    req.on('end', () => {
      if (size > limit) return reject(new HttpError(413, 'That is too long.'));
      if (!size) return resolve({});
      try {
        const body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        if (!body || typeof body !== 'object' || Array.isArray(body)) throw new Error('not an object');
        resolve(body);
      } catch {
        reject(new HttpError(400, 'That request could not be read.'));
      }
    });
  });
}

function checkPassword(password) {
  if (typeof password !== 'string' || password.length < 10) throw new HttpError(400, 'Use a password with at least 10 characters.');
  if (password.length > 200) throw new HttpError(400, 'That password is too long.');
  return password;
}

function checkName(value) {
  const name = clean(value, 60);
  if (!name) throw new HttpError(400, 'Enter your name.');
  return name;
}

// Builds the /api handler. Returns false when the path is not an API path.
export function createApi(store, { secureCookies = false, ipHeader = null, confirmed = async () => null, project = null, apk = () => null } = {}) {
  const { data } = store;
  const loginTries = new Limiter(8, 15 * 60_000);
  const accountTries = new Limiter(50, 60 * 60_000); // For one account, from everywhere together.
  const signups = new Limiter(20, 60 * 60_000);
  const writes = new Limiter(120, 60_000);
  const reporting = new Limiter(10, 60 * 60_000);
  const lookups = new Limiter(30, 60_000);
  const started = Date.now();
  let live = null; // The last look at the database, so that many visitors cost one question.

  async function askProject(path, { token, ...options } = {}) {
    if (!project) throw new HttpError(503, 'Shared reports are not set up here.');
    try {
      return await fetch(`${project.url}${path}`, {
        ...options, redirect: 'error', signal: AbortSignal.timeout(5000),
        headers: { apikey: project.key, 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      });
    } catch {
      throw new HttpError(503, 'The shared database is not answering. Try again later.');
    }
  }

  async function lookLive() {
    if (live && Date.now() - live.at < 15_000) return live.view;
    const began = Date.now();
    const view = await askProject('/rest/v1/rpc/kavach_scams').then(async (answer) => {
      const list = answer.ok ? await answer.json() : null;
      return { ok: Boolean(list), ms: Date.now() - began, confirmed: list ? Object.keys(list).length : null };
    }).catch(() => ({ ok: false, ms: Date.now() - began, confirmed: null }));
    live = { at: Date.now(), view };
    return view;
  }

  const cookie = (value, age) =>
    `kavach_session=${value}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${age}${secureCookies ? '; Secure' : ''}`;

  function openSession(res, user) {
    const token = randomToken();
    for (const [key, session] of Object.entries(data.sessions)) if (session.until <= Date.now()) delete data.sessions[key];
    const mine = Object.entries(data.sessions).filter(([, session]) => session.userId === user.id).sort(([, a], [, b]) => b.until - a.until);
    for (const [key] of mine.slice(MAX_SESSIONS - 1)) delete data.sessions[key];
    data.sessions[hashToken(token)] = { userId: user.id, until: Date.now() + SESSION_MS };
    res.setHeader('Set-Cookie', cookie(token, SESSION_MS / 1000));
  }

  function sessionKey(req) {
    const token = /(?:^|;\s*)kavach_session=([\w-]+)/.exec(req.headers.cookie ?? '')?.[1];
    return token ? hashToken(token) : null;
  }

  function currentUser(req) {
    const session = data.sessions[sessionKey(req)];
    if (!session || session.until <= Date.now()) return null;
    return data.users.find((user) => user.id === session.userId) ?? null;
  }

  const endSessions = (userId, except) => {
    for (const [key, session] of Object.entries(data.sessions)) if (session.userId === userId && key !== except) delete data.sessions[key];
  };

  const userView = (user) => ({ id: user.id, name: user.name, email: user.email, keepHistory: user.keepHistory, createdAt: user.createdAt, hasPassword: Boolean(user.hash) });
  const own = (list, user) => list.filter((row) => row.userId === user.id).map(({ userId, ...row }) => row);

  async function numberView(key, display, type, user) {
    const list = await confirmed();
    const subject = list && numberSubject({ key, type });
    const people = subject ? await peopleFor([subject], list) : 0;
    const reports = data.numberReports.filter((report) => report.key === key);
    const categories = {};
    for (const report of reports) categories[report.category] = (categories[report.category] ?? 0) + 1;
    return {
      key,
      display,
      type,
      reports: reports.length,
      categories,
      lastReported: reports.map((r) => r.createdAt).sort().at(-1) ?? null,
      reportedByMe: reports.some((r) => r.userId === user.id),
      blocked: data.blocked.some((row) => row.userId === user.id && row.key === key),
      canShare: Boolean(subject),
      ...rateNumber(type, reports.length, people),
    };
  }

  const needNumber = (value) => {
    const number = parseNumber(value);
    if (!number) throw new HttpError(400, 'Enter a full phone number, like 9841234567 or +977 1 5319044.');
    return number;
  };

  const needRoom = () => {
    if (store.full) throw new HttpError(503, 'Kavach is full right now. Try again later.');
  };

  const removeOwn = (name, user, test) => {
    const before = data[name].length;
    data[name] = data[name].filter((row) => !(row.userId === user.id && test(row)));
    if (data[name].length === before) throw new HttpError(404, 'That was already removed.');
  };

  // Each route: method, path pattern, needs an account?, handler({ user, body, param, req, res
  // }).
  const routes = [
    ['POST', /^\/auth\/register$/, false, async ({ body, res, ip }) => {
      if (!signups.allow(ip)) throw new HttpError(429, 'Too many new accounts from here. Try again in an hour.');
      needRoom();
      const email = clean(body.email, 300).toLowerCase();
      if (!isEmail(email)) throw new HttpError(400, 'Enter a valid email address.');
      const name = checkName(body.name);
      const secret = await hashPassword(checkPassword(body.password));
      if (data.users.some((user) => user.email === email)) throw new HttpError(409, 'That email already has an account. Log in instead.');
      const user = { id: store.id(), name, email, ...secret, keepHistory: true, safety: {}, createdAt: now() };
      data.users.push(user);
      openSession(res, user);
      store.save();
      return { user: userView(user) };
    }],

    ['POST', /^\/auth\/login$/, false, async ({ body, res, ip }) => {
      const email = clean(body.email, 300).toLowerCase();
      const key = `${ip} ${email}`;
      if (!loginTries.allow(key) || !accountTries.allow(email)) throw new HttpError(429, 'Too many tries. Wait 15 minutes and try again.');
      const user = data.users.find((row) => row.email === email);
      const password = typeof body.password === 'string' ? body.password.slice(0, 200) : '';
      // Unknown emails do the same work, so timing does not reveal who has an account.
      const right = await verifyPassword(password, user?.salt ?? '00'.repeat(16), user?.hash ?? '00'.repeat(32));
      if (!user || !right) throw new HttpError(401, 'That email and password do not match.');
      loginTries.clear(key);
      openSession(res, user);
      store.save();
      return { user: userView(user) };
    }],

    // Signed in with an emailed link or code at Supabase. The token is checked there and not
    // kept: from here on the site's own cookie counts.
    ['POST', /^\/auth\/email$/, false, async ({ body, res, ip }) => {
      if (!loginTries.allow(ip)) throw new HttpError(429, 'Too many tries. Wait 15 minutes and try again.');
      const token = clean(body.token, 4000);
      if (!/^[\w-]+\.[\w-]+\.[\w-]+$/.test(token)) throw new HttpError(400, 'That sign-in could not be read. Ask for a new email.');
      const answer = await askProject('/auth/v1/user', { token });
      const who = answer.ok ? await answer.json().catch(() => null) : null;
      const email = clean(who?.email, 300).toLowerCase();
      if (!who?.id || !who.email_confirmed_at || !isEmail(email)) throw new HttpError(401, 'That sign-in has run out. Ask for a new email.');
      let user = data.users.find((row) => row.authId === who.id) ?? data.users.find((row) => row.email === email && !row.authId);
      if (!user) {
        needRoom();
        user = { id: store.id(), name: email.split('@')[0].slice(0, 60), email, authId: who.id, keepHistory: true, safety: {}, createdAt: now() };
        data.users.push(user);
      } else if (!user.authId) {
        // Nobody proved that they own the address when this account was made with a password. Now somebody did, so the old way in is closed.
        user.authId = who.id;
        delete user.salt;
        delete user.hash;
        endSessions(user.id);
      }
      openSession(res, user);
      store.save();
      return { user: userView(user) };
    }],

    ['GET', /^\/health$/, false, async ({ query, ip }) => {
      const view = { ok: true, service: 'kavach-web', upSeconds: Math.round((Date.now() - started) / 1000), apk: apk() };
      if (query.get('live') !== '1') return view;
      if (!lookups.allow(ip)) throw new HttpError(429, 'Slow down a little and try again in a minute.');
      const database = await lookLive();
      return { ...view, ok: database.ok, database };
    }],

    // The confirmed scams as scrambled codes with the number of people, nothing else.
    ['GET', /^\/scams$/, false, async () => {
      const list = await confirmed();
      if (!list) throw new HttpError(503, 'The shared list is not answering. Try again later.');
      return { count: Object.keys(list).length, scams: list };
    }],

    // One report, as a scrambled code. The pages send theirs straight to the database, which
    // counts connections; everything that comes this way counts as one connection there, so it
    // can never confirm a scam alone.
    ['POST', /^\/report$/, false, async ({ body, ip }) => {
      if (!/^[0-9a-f]{64}$/.test(body.hash ?? '')) throw new HttpError(400, 'Send the SHA-256 code, never the link or number itself.');
      if (!['link', 'number', 'file'].includes(body.kind)) throw new HttpError(400, 'kind must be link, number or file.');
      if (Object.keys(body).some((name) => name !== 'hash' && name !== 'kind')) throw new HttpError(400, 'Only hash and kind are taken.');
      if (!reporting.allow(ip)) throw new HttpError(429, 'That is enough reports for now. Try again in an hour.');
      const answer = await askProject('/rest/v1/rpc/kavach_report', { method: 'POST', body: JSON.stringify({ p_hash: body.hash, p_kind: body.kind }) });
      const word = await answer.json().catch(() => null);
      if (word === 'limit') throw new HttpError(429, 'That is enough reports for today. Try again tomorrow.');
      if (!answer.ok || word !== 'ok') throw new HttpError(502, 'The shared database did not take that report.');
      return { ok: true };
    }],

    ['POST', /^\/auth\/logout$/, false, async ({ req, res }) => {
      const key = sessionKey(req);
      res.setHeader('Set-Cookie', cookie('', 0));
      if (key && Object.hasOwn(data.sessions, key)) {
        delete data.sessions[key];
        store.save();
      }
      return { ok: true };
    }],

    ['GET', /^\/auth\/me$/, false, async ({ user }) => ({ user: user ? userView(user) : null })],

    ['GET', /^\/state$/, true, async ({ user }) => ({
      checks: own(data.checks, user),
      blocked: own(data.blocked, user),
      incidents: own(data.incidents, user),
      safety: user.safety,
    })],

    ['PATCH', /^\/account$/, true, async ({ user, body }) => {
      if (body.name !== undefined) user.name = checkName(body.name);
      if (typeof body.keepHistory === 'boolean') user.keepHistory = body.keepHistory;
      return { user: userView(user) };
    }],

    ['POST', /^\/account\/password$/, true, async ({ user, body, req, ip }) => {
      const key = `${ip} ${user.email}`;
      if (!loginTries.allow(key)) throw new HttpError(429, 'Too many tries. Wait 15 minutes and try again.');
      // Whoever signed in by email has none yet and may set a first one.
      if (user.hash && !(await verifyPassword(String(body.current ?? '').slice(0, 200), user.salt, user.hash))) throw new HttpError(403, 'Your current password is not right.');
      Object.assign(user, await hashPassword(checkPassword(body.next)));
      loginTries.clear(key);
      endSessions(user.id, sessionKey(req));
      return { ok: true };
    }],

    ['POST', /^\/account\/delete$/, true, async ({ user, body, res, ip }) => {
      const key = `${ip} ${user.email}`;
      if (!loginTries.allow(key)) throw new HttpError(429, 'Too many tries. Wait 15 minutes and try again.');
      // Whoever has no password types the email address instead.
      const sure = user.hash ? await verifyPassword(String(body.password ?? '').slice(0, 200), user.salt, user.hash) : clean(body.password, 300).toLowerCase() === user.email;
      if (!sure) throw new HttpError(403, user.hash ? 'That password is not right.' : 'That is not the email address of this account.');
      for (const name of ['checks', 'numberReports', 'blocked', 'incidents']) data[name] = data[name].filter((row) => row.userId !== user.id);
      data.users = data.users.filter((row) => row.id !== user.id);
      endSessions(user.id);
      res.setHeader('Set-Cookie', cookie('', 0));
      return { ok: true };
    }],

    // The list the homepage checker compares with in the visitor's own browser.
    ['GET', /^\/confirmed$/, false, async () => ({ list: await confirmed() })],

    ['POST', /^\/checks$/, true, async ({ user, body }) => {
      const text = clean(body.text, MAX_LENGTH);
      if (!text) throw new HttpError(400, 'Paste a link or a message first.');
      const plain = scan(text);
      const list = plain.subjects.length ? await confirmed() : null;
      const result = list ? withPeople(plain, await peopleFor(plain.subjects, list)) : { ...plain, subjects: [] };
      const check = { id: store.id(), kind: result.kind, verdict: result.verdict, score: result.score, headline: result.headline, text: text.slice(0, 280), signs: result.reasons.map((r) => r.title), createdAt: now() };
      if (user.keepHistory) {
        needRoom();
        data.checks.unshift({ ...check, userId: user.id });
        const mine = data.checks.filter((row) => row.userId === user.id);
        if (mine.length > MAX_CHECKS) {
          const drop = new Set(mine.slice(MAX_CHECKS).map((row) => row.id));
          data.checks = data.checks.filter((row) => !drop.has(row.id));
        }
      }
      return { result, check: user.keepHistory ? check : null };
    }],
    ['DELETE', /^\/checks$/, true, async ({ user }) => {
      data.checks = data.checks.filter((row) => row.userId !== user.id);
      return { ok: true };
    }],
    ['DELETE', /^\/checks\/([\w-]+)$/, true, async ({ user, param }) => {
      removeOwn('checks', user, (row) => row.id === param);
      return { ok: true };
    }],

    ['POST', /^\/numbers\/check$/, true, async ({ user, body }) => {
      const { key, display, type } = needNumber(body.number);
      return { number: await numberView(key, display, type, user) };
    }],
    ['POST', /^\/numbers\/report$/, true, async ({ user, body }) => {
      const { key, display, type } = needNumber(body.number);
      if (type === 'short') throw new HttpError(400, 'Short numbers like 100 or 1498 are service lines and cannot be reported here.');
      if (!known(CATEGORIES, body.category)) throw new HttpError(400, 'Choose what happened.');
      if (data.numberReports.some((r) => r.key === key && r.userId === user.id)) throw new HttpError(409, 'You already reported this number.');
      if (data.numberReports.filter((r) => r.userId === user.id).length >= MAX_ROWS) throw new HttpError(429, 'You have reached the report limit.');
      needRoom();
      data.numberReports.push({ userId: user.id, key, category: body.category, createdAt: now() });
      return { number: await numberView(key, display, type, user) };
    }],
    ['POST', /^\/numbers\/unreport$/, true, async ({ user, body }) => {
      const { key, display, type } = needNumber(body.number);
      removeOwn('numberReports', user, (row) => row.key === key);
      return { number: await numberView(key, display, type, user) };
    }],
    ['POST', /^\/blocked$/, true, async ({ user, body }) => {
      const { key, display } = needNumber(body.number);
      const mine = data.blocked.filter((row) => row.userId === user.id);
      if (mine.some((row) => row.key === key)) throw new HttpError(409, 'That number is already on your list.');
      if (mine.length >= MAX_ROWS) throw new HttpError(429, 'Your list is full.');
      needRoom();
      const row = { id: store.id(), key, display, label: clean(body.label, 60), createdAt: now() };
      data.blocked.unshift({ ...row, userId: user.id });
      return { blocked: row };
    }],
    ['DELETE', /^\/blocked\/([\w-]+)$/, true, async ({ user, param }) => {
      removeOwn('blocked', user, (row) => row.id === param);
      return { ok: true };
    }],

    ['POST', /^\/incidents$/, true, async ({ user, body }) => {
      if (!known(INCIDENT_TYPES, body.type)) throw new HttpError(400, 'Choose what happened.');
      const what = clean(body.what, 4000);
      if (what.length < 10) throw new HttpError(400, 'Describe what happened in a sentence or two.');
      const when = clean(body.when, 10);
      if (when && !(/^\d{4}-\d{2}-\d{2}$/.test(when) && !Number.isNaN(Date.parse(when)))) throw new HttpError(400, 'Enter a valid date.');
      const amount = body.amount === '' || body.amount == null ? 0 : Number(body.amount);
      if (!Number.isFinite(amount) || amount < 0 || amount > 1e10) throw new HttpError(400, 'Enter the amount as a number.');
      if (data.incidents.filter((row) => row.userId === user.id).length >= MAX_INCIDENTS) throw new HttpError(429, 'You have reached the report limit. Delete an old one first.');
      needRoom();
      const row = { id: store.id(), type: body.type, what, when, amount, contact: clean(body.contact, 300), evidence: clean(body.evidence, 1000), status: 'draft', createdAt: now() };
      data.incidents.unshift({ ...row, userId: user.id });
      return { incident: row };
    }],
    ['PATCH', /^\/incidents\/([\w-]+)$/, true, async ({ user, param, body }) => {
      const row = data.incidents.find((r) => r.id === param && r.userId === user.id);
      if (!row) throw new HttpError(404, 'That report was removed.');
      if (!['draft', 'sent', 'closed'].includes(body.status)) throw new HttpError(400, 'Unknown status.');
      row.status = body.status;
      const { userId, ...view } = row;
      return { incident: view };
    }],
    ['DELETE', /^\/incidents\/([\w-]+)$/, true, async ({ user, param }) => {
      removeOwn('incidents', user, (row) => row.id === param);
      return { ok: true };
    }],

    ['PUT', /^\/safety$/, true, async ({ user, body }) => {
      if (!known(SAFETY_ITEMS, body.id) || typeof body.done !== 'boolean') throw new HttpError(400, 'Unknown item.');
      user.safety = { ...user.safety, [body.id]: body.done };
      return { safety: user.safety };
    }],
  ];

  function send(res, status, body) {
    res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify(body));
  }

  return async function handle(req, res) {
    let pathname, query;
    try {
      ({ pathname, searchParams: query } = new URL(req.url, 'http://local'));
    } catch {
      send(res, 400, { error: 'That address could not be read.' });
      return true;
    }
    if (!pathname.startsWith('/api/')) return false;
    const path = pathname.slice(4).replace(/\/$/, '');
    try {
      const matches = routes.filter(([, pattern]) => pattern.test(path));
      const route = matches.find(([method]) => method === req.method);
      if (!route) throw new HttpError(matches.length ? 405 : 404, 'There is nothing here.');
      const [method, pattern, needsAccount, run] = route;
      // Behind a proxy every request comes from the proxy, which puts the visitor in a header.
      const ip = addressKey((ipHeader && req.headers[ipHeader]) || (req.socket.remoteAddress ?? ''));

      if (method !== 'GET') {
        // The cookie is SameSite=Strict already; this also refuses other sites on browsers that ignore it.
        const origin = req.headers.origin;
        if (origin && (!URL.canParse(origin) || new URL(origin).host !== req.headers.host)) throw new HttpError(403, 'That request came from another site.');
        if (!writes.allow(ip)) throw new HttpError(429, 'Slow down a little and try again in a minute.');
      }
      let user = currentUser(req);
      if (needsAccount && !user) throw new HttpError(401, 'Log in first.');
      const body = method === 'GET' || method === 'DELETE' ? {} : await readBody(req);
      // The account may have been closed while a slow request was still arriving.
      user = currentUser(req);
      if (needsAccount && !user) throw new HttpError(401, 'Log in first.');
      const result = await run({ req, res, user, body, ip, query, param: pattern.exec(path)[1] });
      if (method !== 'GET' && needsAccount) store.save();
      send(res, 200, result);
    } catch (error) {
      if (!(error instanceof HttpError)) console.error('[kavach]', error);
      send(res, error.status ?? 500, { error: error instanceof HttpError ? error.message : 'Something broke on our side. Try again.' });
    }
    return true;
  };
}
