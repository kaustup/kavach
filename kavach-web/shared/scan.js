import { ORGANISATIONS, SHARED_OFFICIAL } from './nepal.js';
import { linkSubject } from './reports.js';
import RULES from './rules.js';

// The scam checker. Plain rules, no network and no AI, so every verdict can be explained and
// the same code runs in the browser and on the server. The rules come from the app
// (tools/sync-rules.py). It looks for warning signs. Finding none is not proof that something
// is safe, and the wording always says so.

export const MAX_LENGTH = 4000;
export const DANGER_AT = 50;
export const CAREFUL_AT = 20;
const REPORTED = 30;

const SECOND_LEVEL = new Set(['com', 'org', 'net', 'gov', 'edu', 'mil', 'co', 'ac', 'info', 'name', 'coop']);
const SHORTENERS = new Set(['bit.ly', 'tinyurl.com', 't.co', 'goo.gl', 'is.gd', 'cutt.ly', 'rb.gy', 'ow.ly', 'shorturl.at', 'tiny.cc', 'rebrand.ly', 't.ly', 's.id']);
const RISKY_ENDINGS = new Set(['top', 'xyz', 'win', 'click', 'icu', 'buzz', 'cyou', 'sbs', 'vip', 'loan', 'gq', 'cf', 'tk', 'ml', 'ga', 'work', 'live', 'online', 'site', 'shop', 'club', 'rest', 'monster', 'zip', 'mov', 'cfd', 'lol', 'support']);
const FREE_HOSTS = ['weebly.com', 'wixsite.com', 'blogspot.com', 'web.app', 'firebaseapp.com', 'netlify.app', 'vercel.app', 'github.io', 'pages.dev', 'workers.dev', 'glitch.me', '000webhostapp.com', 'ngrok-free.app', 'trycloudflare.com'];
const COMMON_ENDINGS = 'com|net|org|np|in|info|biz|co|io|app|dev|me|ly|gl|gd|gy|at|cc|to|page|link|store|tech|pro|us|uk|cn|ru|ph|pk|bd|id';

const LINK = new RegExp(
  String.raw`(?:https?:\/\/|www\.)[^\s<>"'“”]+|(?<![@\w.-])(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.){1,40}(?:${[...RISKY_ENDINGS].join('|')}|${COMMON_ENDINGS})(?![\w-])(?:[\/?#:][^\s<>"'“”]*)?`,
  'gi',
);

const clip = (text, max) => (text.length > max ? `${text.slice(0, max - 1)}…` : text);

// The part of a hostname somebody had to register: login.esewa.com.np gives esewa.com.np.
export function registrable(host) {
  const parts = host.split('.');
  const deep = parts.length > 2 && parts.at(-1).length === 2 && SECOND_LEVEL.has(parts.at(-2));
  return parts.slice(deep ? -3 : -2).join('.');
}

// Letters of other alphabets that look like ours.
const STRANGE = '\u0430\u0435\u043e\u0440\u0441\u0445\u0443\u0456\u0458\u0455\u04bb\u0501\u051b\u051d\u0432\u043a\u043c\u043d\u0442\u03b1\u03bf\u03c1\u03bd\u03b9\u03ba\u0261\u0131\u0142\u00f8';
const FAMILIAR = 'aeopcxyijshdqwbkmhtaopvikgilo';

// Undoes the usual letter swaps: 0 for o, 1 for l, rn for m, and letters of other alphabets or
// with accents.
const unmask = (text) => [...text.normalize('NFD').replace(/[\u0300-\u036f]/g, '')].map((c) => (STRANGE.includes(c) ? FAMILIAR[STRANGE.indexOf(c)] : c)).join('')
  .replace(/0/g, 'o').replace(/1/g, 'l').replace(/3/g, 'e').replace(/5/g, 's').replace(/4/g, 'a').replace(/rn/g, 'm').replace(/vv/g, 'w');

// One label of a hostname from its xn-- form (RFC 3492). Returns it unchanged when it makes no
// sense.
function fromPunycode(label) {
  if (!label.startsWith('xn--')) return label;
  const input = label.slice(4);
  const cut = input.lastIndexOf('-');
  const out = cut > 0 ? [...input.slice(0, cut)] : [];
  let n = 128, i = 0, bias = 72;
  for (let at = cut > 0 ? cut + 1 : 0; at < input.length;) {
    const before = i;
    for (let w = 1, k = 36; ; k += 36) {
      if (at >= input.length) return label;
      const c = input.charCodeAt(at++);
      const digit = c >= 97 && c <= 122 ? c - 97 : c >= 48 && c <= 57 ? c - 22 : -1;
      if (digit < 0) return label;
      i += digit * w;
      const t = k <= bias ? 1 : k >= bias + 26 ? 26 : k - bias;
      if (digit < t) break;
      w *= 36 - t;
      if (w > 2 ** 31) return label;
    }
    const size = out.length + 1;
    let delta = before === 0 ? Math.floor((i - before) / 700) : (i - before) >> 1;
    delta += Math.floor(delta / size);
    let k = 0;
    for (; delta > 455; k += 36) delta = Math.floor(delta / 35);
    bias = k + Math.floor((36 * delta) / (delta + 38));
    n += Math.floor(i / size);
    i %= size;
    if (n > 0x10ffff) return label;
    out.splice(i++, 0, String.fromCodePoint(n));
  }
  return out.join('');
}

// How many letters were added, dropped, changed or swapped with their neighbour.
function distance(a, b) {
  const d = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (__, j) => (i === 0 ? j : j === 0 ? i : 0)));
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      d[i][j] = Math.min(d[i][j - 1] + 1, d[i - 1][j] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
    }
  }
  return d[a.length][b.length];
}

const KEYS = ['qwertyuiop', 'asdfghjkl', 'zxcvbnm'];
// Next to each other on the keyboard.
function near(a, b) {
  const at = (c) => { const row = KEYS.findIndex((keys) => keys.includes(c)); return row < 0 ? null : [row, KEYS[row].indexOf(c) + row * 0.5]; };
  const x = at(a), y = at(b);
  return Boolean(x && y) && Math.abs(x[0] - y[0]) <= 1 && Math.abs(x[1] - y[1]) <= 1;
}

// The names copied most, which people type themselves. For these a second changed letter still
// counts.
const COPIED = new Set(['daraz', 'khalti', 'esewa', 'fonepay', 'connectips', 'facebook', 'instagram', 'whatsapp']);
// Words and names of their own that only happen to be close to one of ours.
const OWN_WORDS = new Set('faraz daria darwaz karaz google goggle goggles googly essay facebooks sebum sedan halts khalsa ncell cell'.split(' '));

// Whether `word` is `name` with a slip that is easy to overlook, such as khaltii, khatli, fsraz
// or sdaraxz.
function copies(word, name) {
  if (name.length < 5 || word === name || OWN_WORDS.has(word) || word.length < 4) return false;
  const longer = word.length - name.length;
  if (longer < -1 || longer > 2) return false;
  const steps = distance(word, name);
  if (steps === 1) return word[0] === name[0] || (longer === 1 && word.endsWith(name)) || (longer === 0 && near(word[0], name[0]) && COPIED.has(name));
  if (steps !== 2 || !COPIED.has(name)) return false;
  // Two letters put in between: s-daraz-x. Or two keys next to the right ones: fsraz.
  if (longer === 2) { let i = 0; for (const c of word) if (c === name[i]) i++; return i === name.length; }
  return longer === 0 && [...word].every((c, i) => c === name[i] || near(c, name[i]));
}

const under = (host, domain) => host === domain || host.endsWith(`.${domain}`);
const isOfficial = (host) => ORGANISATIONS.find((org) => org.domains.some((d) => under(host, d)));
// The company's own address, or one where it lets others put things. Neither pretends to be
// anybody.
export const isGenuine = (host) => Boolean(isOfficial(host)) || SHARED_OFFICIAL.some((d) => under(host, d));

// Finds the organisation a hostname is dressed up as.
function impersonated(host) {
  const plain = host.split('.').map(fromPunycode).join('.');
  // The ending itself, such as .com, is no part of the name.
  const words = new Set(plain.split(/[.-]/).filter(Boolean).slice(0, -1).flatMap((word) => [word, unmask(word)]));
  const joined = plain.replace(/[.-]/g, '');
  const unmasked = unmask(joined);
  return ORGANISATIONS.find((org) => org.words.some((word) => (
    // "cancellation" is no copy of Ncell.
    ((joined.includes(word) || unmasked.includes(word)) && !(word === 'ncell' && joined.includes('cancell')))
    || [...words].some((part) => copies(part, word))))) ?? null;
}

const SPACED_DOT = new RegExp(String.raw`(?<![a-z0-9.\-])([a-z0-9][a-z0-9\-]{3,60})(?: dot | ?\. | \.)(${[...RISKY_ENDINGS].join('|')}|com|net|org)(?![a-z0-9])`, 'gi');
// Writes addresses that were broken up to get past a filter as they are meant:
// "khalti-bonus[.]top", "hxxps://".
const rejoin = (text) => text.replace(/\bhxxps?(?=:\/\/)/gi, (s) => s.replace(/x/g, 't').replace(/X/g, 't'))
  .replace(/(?<=[a-z0-9]) ?(?:[[({] ?(?:\.|dot) ?[\])}]) ?(?=[a-z0-9])/gi, '.')
  // "I like khalti . top service" is a sentence. A name with a dash, or one that copies somebody, is an address.
  .replace(SPACED_DOT, (whole, name, ending) => (name.includes('-') || impersonated(`${name.toLowerCase()}.x`) ? `${name}.${ending}` : whole));

// Checks one link. Returns { url, host, official, signs } or null when it is not a web address.
export function scanLink(raw) {
  const text = raw.trim().replace(/[).,;!?।\]}]+$/, '');
  const spelledOut = /^https?:\/\//i.test(text);
  let url;
  try {
    url = new URL(spelledOut ? text : `https://${text}`);
  } catch {
    return null;
  }
  const host = url.hostname.toLowerCase().replace(/^www\./, '').replace(/\.$/, '');
  if (!host.includes('.') && !host.startsWith('[')) return null;

  const signs = [];
  const add = (points, title, detail) => signs.push({ points, title, detail });
  const official = isOfficial(host);
  const path = decodeSafely(`${url.pathname}${url.search}`).toLowerCase();

  if (url.username || url.password) {
    add(50, 'The address hides where it goes', `Everything before the @ is a decoy. This link really opens ${host}.`);
  }
  if (/\.(apk|exe|scr|msi|bat|dmg|jar)(?:$|[?#])/.test(path)) {
    add(50, 'It downloads an app file', 'Apps sent as a link can read your SMS codes. Install only from the Play Store or App Store.');
  }

  const bait = /(log-?in|sign-?in|verif|kyc|update|secure|account|unlock|reward|gift|bonus|claim|prize|lucky)/;
  if (!official && isGenuine(host)) {
    // Only what somebody put there can be a reason, never the address of the company.
    if (bait.test(path)) add(15, 'Asks you to log in, verify or claim', 'Open the official app yourself instead of using this link.');
  } else if (!official) {
    const org = impersonated(host);
    // facebook.com.evil.net, or the name of a bank, is a copy. A site with "google" in its name may be honest, so it takes a second sign.
    if (org) add(org.global && !org.domains.some((d) => `${host}`.includes(`${d}.`)) ? 40 : 60, `Pretends to be ${org.name}`, `The real address is ${org.domains[0]}. This link opens ${registrable(host)}.`);
    if (/^\d{1,3}(\.\d{1,3}){3}$/.test(host) || host.startsWith('[')) {
      add(40, 'Uses a number instead of a name', 'Real companies use a named address, not a bare server number.');
    }
    if (host.split('.').some((part) => part.startsWith('xn--'))) {
      add(40, 'Uses look-alike letters', 'Some letters in this address come from another alphabet and only look familiar.');
    }
    if (SHORTENERS.has(host)) {
      add(20, 'Hides the real address', 'A short link does not show where it goes until you open it.');
    }
    const ending = host.split('.').at(-1);
    if (RISKY_ENDINGS.has(ending)) {
      add(20, `Ends in .${ending}`, 'Cheap endings like this are common in throwaway scam sites.');
    }
    if (FREE_HOSTS.some((free) => host.endsWith(`.${free}`))) {
      add(15, 'Sits on a free website builder', 'Banks, wallets and government offices run on their own address.');
    }
    if (bait.test(host + path)) {
      add(15, 'Asks you to log in, verify or claim', 'Open the official app yourself instead of using this link.');
    }
    if (host.split('.').length > 4) {
      add(10, 'Has an unusually long address', `Only the last part counts. Here that is ${registrable(host)}.`);
    }
  }
  if (spelledOut && url.protocol === 'http:') {
    add(10, 'Is not encrypted', 'Anyone on the same Wi-Fi could read what you type there.');
  }
  return { url: clip(text, 200), host, official: official?.name ?? null, signs };
}

function decodeSafely(text) {
  try {
    return decodeURIComponent(text);
  } catch {
    return text;
  }
}

// "Never share your OTP" must not count as asking for it. The negation has to sit right on the
// verb, so "do not ignore this, share your OTP" still counts.
const rx = (pattern) => new RegExp(pattern, 'i');
const WARNING_OFF = rx(RULES.warningOff);
const SECRET = rx(RULES.secret);
const PASS_ON = rx(RULES.passOn);
const TYPE_IN = rx(RULES.typeIn);
const CODE_DIGITS = /(?<![0-9०-९A-Za-z])(?<![0-9०-९][- ])(?:[0-9०-९]{4,8}|[0-9०-९]{3}[- ][0-9०-९]{3})(?![0-9०-९A-Za-z]|[- ][0-9०-९])/;

// "Use OTP 482913 to confirm your payment" hands over a code. Only asking to pass one on is a
// scam.
const asksForCode = (sentence) => SECRET.test(sentence) && (PASS_ON.test(sentence) || (TYPE_IN.test(sentence) && !CODE_DIGITS.test(sentence)));

const MESSAGE_RULES = [
  { ...RULES.asksForCode, excusable: true, test: asksForCode },
  ...RULES.rules.map((rule) => {
    const patterns = rule.patterns.map(rx);
    return { ...rule, test: (sentence) => patterns.every((pattern) => pattern.test(sentence)) };
  }),
];

const ADVICE = {
  danger: ['Do not tap, reply or pay.', 'Block the sender and keep a screenshot.', 'Already shared a code or sent money? Call your bank or wallet now, then the Cyber Bureau.'],
  careful: ['Do not use the link or number in the message.', 'Open the official app yourself, or call a number you already trust.', 'If it pushes you to hurry, that is your answer.'],
  clear: ['Kavach found no known warning signs. That is not a guarantee.', 'Still keep every OTP, PIN and password to yourself.'],
};

const HEADLINES = {
  danger: 'This looks like a scam',
  careful: 'Be careful with this one',
  clear: 'No warning signs found',
};

export const verdictFor = (score) => (score >= DANGER_AT ? 'danger' : score >= CAREFUL_AT ? 'careful' : 'clear');

// Checks a link or a whole message.
export function scan(input) {
  const text = rejoin(String(input ?? '').slice(0, MAX_LENGTH).normalize('NFKC').replace(/[\u200b-\u200f\u2060\ufeff]/g, '')).trim();
  const links = [];
  const subjects = [];
  for (const match of text.match(LINK) ?? []) {
    const link = scanLink(match);
    if (link && !links.some((seen) => seen.url === link.url)) links.push(link);
    const subject = link && linkSubject(match);
    if (subject && subjects.length < 5 && !subjects.some((seen) => seen.value === subject.value)) subjects.push(subject);
  }
  const prose = text.replace(LINK, ' ');
  const kind = links.length === 1 && !prose.trim() ? 'link' : 'message';

  const found = new Map();
  const note = ({ points, title, detail }) => {
    if ((found.get(title)?.points ?? 0) < points) found.set(title, { points, title, detail });
  };
  links.forEach((link) => link.signs.forEach(note));

  // One sentence at a time, so a warning in one cannot excuse a request in the next.
  const sentences = prose.split(/[.!?।\n]+/).filter((s) => s.trim());
  for (const rule of MESSAGE_RULES) {
    if (sentences.some((sentence) => rule.test(sentence) && !(rule.excusable && WARNING_OFF.test(sentence)))) note(rule);
  }

  const reasons = [...found.values()].sort((a, b) => b.points - a.points);
  const score = Math.min(100, reasons.reduce((sum, r) => sum + r.points, 0));
  const verdict = verdictFor(score);
  const officialLink = links.length > 0 && links.every((l) => l.official) ? links[0].official : null;
  return {
    kind,
    verdict,
    score,
    headline: HEADLINES[verdict],
    reasons,
    advice: ADVICE[verdict],
    links: links.map(({ url, host, official }) => ({ url, host, official })),
    officialLink,
    subjects,
  };
}

// Adds what other people reported. Reports alone only ever say "be careful". Calling it a scam
// also takes the rules above, because reports can be false.
export function withPeople(result, people) {
  if (!people) return result;
  const score = Math.min(100, result.score + REPORTED);
  const verdict = verdictFor(score);
  const reason = { points: REPORTED, title: people === 1 ? '1 person reported this' : `${people} people reported this`, detail: 'Other people using Kavach say it is a scam. Nobody has checked their reports.' };
  return { ...result, score, verdict, headline: HEADLINES[verdict], reasons: [reason, ...result.reasons], advice: ADVICE[verdict], officialLink: null };
}
