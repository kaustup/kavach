import { useEffect, useState } from 'react';
import { codeOf, PROJECT } from '../shared/reports.js';

/** Calls Kavach's own server. Throws an Error whose message can be shown as it is. */
export async function api(method, path, body) {
  let response;
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers: body ? { 'Content-Type': 'application/json' } : undefined,
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error('Could not reach Kavach. Check your connection and try again.');
  }
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(data.error ?? 'Something broke on our side. Try again.');
    error.status = response.status;
    throw error;
  }
  return data;
}

/**
 * Tells everyone on Kavach about a scam. It goes straight from the visitor to Supabase, because the
 * database counts each connection once and would otherwise see every visitor as this server.
 */
export async function sendReports(subjects) {
  for (const subject of subjects) {
    let response;
    try {
      response = await fetch(`${PROJECT.url}/rest/v1/rpc/kavach_report`, {
        method: 'POST',
        headers: { apikey: PROJECT.key, 'Content-Type': 'application/json' },
        body: JSON.stringify({ p_hash: await codeOf(subject), p_kind: subject.kind }),
        referrerPolicy: 'no-referrer',
      });
    } catch {
      throw new Error('Could not reach the shared reports. Check your connection and try again.');
    }
    const answer = await response.json().catch(() => null);
    if (answer === 'limit') throw new Error('That is enough reports from this connection for today. Try again tomorrow.');
    if (!response.ok || answer !== 'ok') throw new Error('The shared reports are not answering. Try again later.');
  }
}

export function navigate(path, { replace = false } = {}) {
  if (window.location.pathname === path) window.dispatchEvent(new Event('kavach:again'));
  else window.history[replace ? 'replaceState' : 'pushState'](null, '', path);
  window.dispatchEvent(new PopStateEvent('popstate'));
}

export function usePath() {
  const [path, setPath] = useState(window.location.pathname);
  useEffect(() => {
    const sync = () => setPath(window.location.pathname);
    window.addEventListener('popstate', sync);
    return () => window.removeEventListener('popstate', sync);
  }, []);
  return path.replace(/\/+$/, '') || '/';
}

/**
 * How often a password shows up in known leaks. Only the first 5 characters of its SHA-1 code are
 * sent to haveibeenpwned.com, which answers with every leaked code that starts the same way.
 */
export async function timesLeaked(password) {
  const bytes = await crypto.subtle.digest('SHA-1', new TextEncoder().encode(password));
  const hash = [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, '0')).join('').toUpperCase();
  let response;
  try {
    response = await fetch(`https://api.pwnedpasswords.com/range/${hash.slice(0, 5)}`, { referrerPolicy: 'no-referrer' });
  } catch {
    throw new Error('Could not reach the leak list. Check your connection and try again.');
  }
  if (!response.ok) throw new Error('The leak list is not answering. Try again in a minute.');
  const line = (await response.text()).split('\n').find((row) => row.startsWith(`${hash.slice(5)}:`));
  return line ? Number(line.split(':')[1]) : 0;
}

export function ago(iso) {
  const minutes = Math.round((Date.now() - Date.parse(iso)) / 60_000);
  if (minutes < 1) return 'Just now';
  if (minutes < 60) return `${minutes} min ago`;
  if (minutes < 60 * 24) return `${Math.round(minutes / 60)} h ago`;
  return new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
}
