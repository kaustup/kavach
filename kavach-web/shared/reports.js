import { CYBER_BUREAU, HELPLINES, ORGANISATIONS } from './nepal.js';
import { parseNumber } from './phone.js';

// Scam reports that the website and the Android app share. This must match data/Shared.kt in
// the app: both turn the same link or number into the same code, and only that code is ever
// sent.

// The Supabase project. This key is the publishable one, which is meant to be seen by
// everybody. It can send one report or read the confirmed list, and nothing else. Never put a
// secret key here.
const fromEnv = [process.env.SUPABASE_URL, process.env.SUPABASE_PUBLISHABLE_KEY]; // Vite writes these in when it builds the pages.
if (fromEnv[1] && !fromEnv[1].startsWith('sb_publishable_')) throw new Error('SUPABASE_PUBLISHABLE_KEY must start with sb_publishable_. Never put a secret key here.');
export const PROJECT = fromEnv[0] && fromEnv[1] ? { url: fromEnv[0].replace(/\/+$/, ''), key: fromEnv[1] } : { url: 'https://iwldqwxvgmgyflchlqkx.supabase.co', key: 'sb_publishable_D5G0N6awtWKAtU36MbxQVw_mZ9EXjMv' };

// Sites where anyone can put a page. Only the one page is reported there, never the whole site.
const PAGES = new Set(['bit.ly', 'tinyurl.com', 't.co', 'goo.gl', 'is.gd', 'cutt.ly', 'rb.gy', 'ow.ly', 'shorturl.at', 'tiny.cc', 'rebrand.ly', 't.ly', 's.id', 'forms.gle', 'docs.google.com', 'sites.google.com', 't.me', 'telegram.me', 'wa.me', 'chat.whatsapp.com']);

// Big sites that a group of people could otherwise get flagged for everyone.
const WELL_KNOWN = ['youtube.com', 'youtu.be', 'gmail.com', 'yahoo.com', 'microsoft.com', 'live.com', 'outlook.com', 'office.com', 'apple.com', 'icloud.com', 'linkedin.com', 'twitter.com', 'x.com', 'tiktok.com', 'wikipedia.org', 'github.com', 'viber.com', 'zoom.us', 'netflix.com', 'amazon.com', 'paypal.com'];

const SAFE = [...ORGANISATIONS.flatMap((org) => org.domains), ...WELL_KNOWN, 'gov.np', 'edu.np'];
const HELP = new Set([...HELPLINES.map((h) => h.number), ...CYBER_BUREAU.phones].map((n) => parseNumber(n)?.key));

// What gets reported for a link, or null for addresses that nobody can report.
export function linkSubject(link) {
  const rest = link.trim().replace(/[).,;!?।\]}]+$/, '').replace(/^https?:\/\//i, '').replace(/\\/g, '/');
  const end = rest.search(/[/?#]/);
  const authority = end < 0 ? rest : rest.slice(0, end);
  const host = authority.slice(authority.lastIndexOf('@') + 1).split(':')[0].replace(/\.+$/, '');
  if (!host.includes('.') || !URL.canParse(`https://${host}`)) return null;
  const name = new URL(`https://${host}`).hostname.replace(/^www\./, '');
  if (PAGES.has(name)) {
    const page = end < 0 ? '' : rest.slice(end).split(/[?#]/)[0].replace(/\/+$/, '');
    // These two only wrap another address, so the page alone does not say which one.
    if (page.length < 2 || page.startsWith('/share/') || (name === 'docs.google.com' && !page.startsWith('/forms/d/'))) return null;
    return { kind: 'link', value: name + page };
  }
  return SAFE.some((d) => name === d || name.endsWith(`.${d}`)) ? null : { kind: 'link', value: name };
}

// What gets reported for a phone number that parseNumber understood, or null for helplines.
export const numberSubject = ({ key, type }) => (type === 'short' || HELP.has(key) ? null : { kind: 'number', value: key });

export async function codeOf({ kind, value }) {
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`kavach:${kind}:${value}`));
  return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

// How many people reported any of these, going by the confirmed list.
export async function peopleFor(subjects, list) {
  const codes = await Promise.all(subjects.map(codeOf));
  return Math.max(0, ...codes.map((code) => (Object.hasOwn(list, code) ? list[code] : 0)));
}
