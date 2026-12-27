import { PROJECT } from '../shared/reports.js';
import { api } from './lib.js';

// Signing in with an emailed link or code, at Supabase: the same account as in the app. It
// opens a session on Kavach's own server too. The Supabase session stays in this browser, so
// that the family and devices saved by the app can be shown.

const VERIFIER = 'kavach.verifier';
const SESSION = 'kavach.session';
const back = () => `${window.location.origin}/auth/callback`;
const url64 = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

// Only the browser that asked for the link can use it: it keeps a secret and sends its
// scrambled form along (PKCE).
async function challenge() {
  const verifier = url64(crypto.getRandomValues(new Uint8Array(48)));
  localStorage.setItem(VERIFIER, verifier);
  return url64(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))));
}

async function call(path, { body, token, method = body ? 'POST' : 'GET' } = {}) {
  let response;
  try {
    response = await fetch(`${PROJECT.url}${path}`, {
      method,
      headers: { apikey: PROJECT.key, 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      body: body ? JSON.stringify(body) : undefined,
      referrerPolicy: 'no-referrer',
    });
  } catch {
    throw new Error('Could not reach the sign-in service. Check your connection and try again.');
  }
  const data = await response.json().catch(() => ({}));
  return { status: response.status, ok: response.ok, data };
}

async function ask(path, body) {
  const { status, ok, data } = await call(`/auth/v1${path}`, { body });
  if (ok) return data;
  if (status === 429) throw new Error('Too many emails for now. Try again in an hour, or use a password.');
  if (data.error_code === 'email_address_not_authorized') throw new Error('Kavach cannot email this address yet. Use a password instead.');
  if (['otp_expired', 'flow_state_expired', 'flow_state_not_found'].includes(data.error_code)) throw new Error('That code or link has run out. Ask for a new one.');
  throw new Error('That did not work. Ask for a new email, or use a password.');
}

export const sendLink = async (email) => ask(`/otp?redirect_to=${encodeURIComponent(back())}`, { email, create_user: true, code_challenge: await challenge(), code_challenge_method: 's256' });

function keep(session) {
  localStorage.setItem(SESSION, JSON.stringify({ access: session.access_token, refresh: session.refresh_token, until: Date.now() + session.expires_in * 1000 }));
  return session.access_token;
}

async function finish(session) {
  localStorage.removeItem(VERIFIER);
  if (!session.access_token) throw new Error('That did not work. Ask for a new email.');
  const { user } = await api('POST', '/auth/email', { token: session.access_token });
  keep(session);
  return user;
}

export const enterCode = async (email, code) => finish(await ask('/verify', { type: 'email', email, token: code }));

// The link was asked for in the Kavach app, or in another browser: this one does not hold the
// secret that belongs to it. Gives the address that hands it to the app. It is of no use to
// anybody without that secret.
export function forApp(search) {
  const code = new URLSearchParams(search).get('code');
  return code && /^[\w-]{8,200}$/.test(code) && !localStorage.getItem(VERIFIER) ? `kavach://auth-callback?code=${code}` : null;
}

// Finishes a sign-in after the link in the email was opened, or on the way back from Google.
export async function openLink(search) {
  const query = new URLSearchParams(search);
  const code = query.get('code');
  if (!code) throw new Error(query.get('error') === 'access_denied' && !query.get('error_code') ? 'Google sign-in was cancelled.' : 'That link has run out. Ask for a new one.');
  const verifier = localStorage.getItem(VERIFIER);
  if (!verifier) throw new Error('Open the link in the browser where you asked for it, or type the code.');
  return finish(await ask('/token?grant_type=pkce', { auth_code: code, code_verifier: verifier }));
}

// Whether the owner of the project has switched Google on. Without it the way to Google ends on
// a page full of code.
export const hasGoogle = async () => Boolean((await ask('/settings')).external?.google);
export async function goGoogle() {
  if (!await hasGoogle()) throw new Error('Google login is not ready yet. Please use your email.');
  const query = new URLSearchParams({ provider: 'google', redirect_to: back(), code_challenge: await challenge(), code_challenge_method: 's256' });
  window.location.assign(`${PROJECT.url}/auth/v1/authorize?${query}`);
}

const saved = () => { try { return JSON.parse(localStorage.getItem(SESSION)); } catch { return null; } };

// A token that still works, or null when nobody signed in by email here.
async function token() {
  const session = saved();
  if (!session) return null;
  if (session.until > Date.now() + 60_000) return session.access;
  const { status, ok, data } = await call('/auth/v1/token?grant_type=refresh_token', { body: { refresh_token: session.refresh } });
  if (ok && data.access_token) return keep(data);
  if (status >= 400 && status < 500 && status !== 429) localStorage.removeItem(SESSION);
  return null;
}

// What the app saved to this account: names with the last two digits of their numbers, and
// phones. Null when signed in with a password.
export async function fromApp() {
  const pass = await token();
  if (!pass) return null;
  const [family, devices] = await Promise.all([
    call('/rest/v1/family_members?select=slot,name,number_hint,is_primary,updated_at&order=slot', { token: pass }),
    call('/rest/v1/devices?select=id,label,app_version,last_seen&order=last_seen.desc', { token: pass }),
  ]);
  if (family.status === 404 || devices.status === 404) return { ready: false, family: [], devices: [] };
  if (!family.ok || !devices.ok) throw new Error('Could not load what the app saved. Try again later.');
  return { ready: true, family: family.data, devices: devices.data };
}

// Takes the family names off the account again. The phone keeps its own list.
export async function forgetFamily() {
  const pass = await token();
  const answer = pass && await call('/rest/v1/family_members?slot=gte.1', { method: 'DELETE', token: pass });
  if (!answer?.ok) throw new Error('Could not delete them. Try again later.');
}

// Signs this browser out at Supabase. The site's own session is closed by the server.
export async function signOut() {
  const session = saved();
  localStorage.removeItem(SESSION);
  if (session) await call('/auth/v1/logout?scope=local', { method: 'POST', body: {}, token: session.access }).catch(() => {});
}
