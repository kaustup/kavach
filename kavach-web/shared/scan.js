import { ORGANISATIONS } from './nepal.js';
import { linkSubject } from './reports.js';

/* The scam checker. Plain rules, no network and no AI, so every verdict can be explained and the
   same code runs in the browser and on the server. It looks for warning signs. Finding none
   is not proof that something is safe, and the wording always says so. */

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
  String.raw`(?:https?:\/\/|www\.)[^\s<>"'“”]+|(?<![@\w.-])(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+(?:${[...RISKY_ENDINGS].join('|')}|${COMMON_ENDINGS})(?![\w-])(?:[\/?#:][^\s<>"'“”]*)?`,
  'gi',
);

const clip = (text, max) => (text.length > max ? `${text.slice(0, max - 1)}…` : text);

/** The part of a hostname somebody had to register: login.esewa.com.np gives esewa.com.np. */
export function registrable(host) {
  const parts = host.split('.');
  const deep = parts.length > 2 && parts.at(-1).length === 2 && SECOND_LEVEL.has(parts.at(-2));
  return parts.slice(deep ? -3 : -2).join('.');
}

/** Undoes the usual letter swaps: 0 for o, 1 for l, rn for m. */
const unmask = (text) => text.replace(/0/g, 'o').replace(/[1|]/g, 'l').replace(/3/g, 'e').replace(/5/g, 's').replace(/4/g, 'a').replace(/rn/g, 'm').replace(/vv/g, 'w');

function distance(a, b) {
  let row = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const next = [i];
    for (let j = 1; j <= b.length; j++) {
      next[j] = Math.min(next[j - 1] + 1, row[j] + 1, row[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    }
    row = next;
  }
  return row[b.length];
}

const isOfficial = (host) => ORGANISATIONS.find((org) => org.domains.some((d) => host === d || host.endsWith(`.${d}`)));

/** Finds the organisation a hostname is dressed up as. */
function impersonated(host) {
  const words = host.split(/[.-]/).filter(Boolean);
  const joined = host.replace(/[.-]/g, '');
  for (const org of ORGANISATIONS) {
    for (const word of org.words) {
      if (joined.includes(word) || unmask(joined).includes(word)) return org;
      const close = (part) => Math.abs(part.length - word.length) <= 1 && part[0] === word[0] && distance(part, word) === 1;
      if (word.length >= 5 && words.some(close)) return org;
    }
  }
  return null;
}

/** Checks one link. Returns { url, host, official, signs } or null when it is not a web address. */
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

  if (!official) {
    const org = impersonated(host);
    if (org) add(60, `Pretends to be ${org.name}`, `The real address is ${org.domains[0]}. This link opens ${registrable(host)}.`);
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
    if (/(log-?in|sign-?in|verif|kyc|update|secure|account|unlock|reward|gift|bonus|claim|prize|lucky)/.test(host + path)) {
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

/* "Never share your OTP" must not count as asking for it. The negation has to sit right on the verb,
   so "do not ignore this, share your OTP" still counts. */
const WARNING_OFF = /\b(?:never|do not|don'?t|not to|avoid)\s+(?:\w+\s+)?(?:send|shar|giv|tell|provid|forward|reply|enter|submit|install|download)\w*|\b(?:nadinu|nabhannu|napathau)\w*|नदिनु|नभन्नु|नपठाउनु/i;

const SECRET = String.raw`\b(?:otp|m-?pin|pin|cvv|passcode|password|verification code|security code|6[- ]?digit code)\b|ओटीपी|पासवर्ड|पिन नम्बर|पिन कोड`;
const ASK = String.raw`\b(?:send|share|give|tell|provide|forward|reply|enter|confirm|submit|bhannu\w*|dinu\w*|pathau\w*|pathaidinu\w*)\b|पठाउ|दिनुहोस|दिनुस|भन्नुहोस|भन्नुस`;

const both = (a, b) => (text) => new RegExp(a, 'i').test(text) && new RegExp(b, 'i').test(text);
const any = (pattern) => (text) => pattern.test(text);

const MESSAGE_RULES = [
  { points: 60, excusable: true, title: 'Asks for a secret code', detail: 'No bank, wallet or police officer needs your OTP, PIN or password. Whoever has it can empty your account.', test: both(SECRET, ASK) },
  { points: 50, excusable: true, title: 'Wants control of your device', detail: 'Screen-sharing apps let a stranger use your phone and read your codes.', test: any(/\b(any ?desk|team ?viewer|quick ?support|rust ?desk|screen ?shar\w*|remote (?:access|control))\b/i) },
  { points: 50, title: 'Threatens you', detail: 'Police do not settle cases over the phone or for a transfer. Threats are there to stop you thinking.', test: any(/\b(arrest(?:ed)? (?:warrant|you)|digital arrest|warrant (?:against|in) you\w*|leak (?:your|the) (?:photo|video|pic)\w*|(?:your|ur) (?:private|nude) (?:photo|video|pic)\w*|legal action against you)\b|पक्राउ पुर्जी|भाइरल (?:गरिदिन्छु|गर्दिन्छु|बनाइदिन्छु)/i) },
  { points: 35, title: 'Says you won something', detail: 'You cannot win a draw you never entered. The next step is always a fee.', test: any(/\b(you(?:'ve| have)? won|you are (?:the |a |our )?(?:lucky )?winner|lucky (?:draw|winner)|lottery|jackpot|prize money|puraskar|chitthaa? paryo)\b|उपहार जित्नु|पुरस्कार|चिट्ठा/i) },
  { points: 35, title: 'Wants money first', detail: 'Paying a fee to receive money, a parcel or a job is the oldest trick there is.', test: any(/\b((?:processing|registration|clearance|customs|delivery|release|activation|service|advance|security)[- ](?:fee|charge|deposit|payment)s?|pay (?:a |the )?(?:small )?(?:fee|tax|charge)|advance (?:pathau\w*|tir\w*))\b|दस्तुर|अग्रिम भुक्तानी/i) },
  { points: 35, title: 'Promises money that is too good', detail: 'Guaranteed profit does not exist. Real employers do not hire strangers by text.', test: any(/\b(guaranteed (?:profit|return|income)s?|double your (?:money|investment)|(?:daily|weekly) (?:profit|income|earning)s?|earn (?:rs\.?|npr|\$|up ?to)? ?[\d,]+|work from home|part[- ]?time job|like (?:and subscribe|youtube videos?)|no (?:experience|investment) (?:needed|required)|crypto (?:trading|investment)|ghar(?:mai|ma) basera)\b|घरमै बसेर|दैनिक कमाइ/i) },
  { points: 30, title: 'Says your account is in trouble', detail: 'Fake KYC and blocked-account messages are among the scams the Cyber Bureau keeps making arrests for.', test: any(/\b(kyc|(?:account|wallet|card|sim|number|khata)[\w ]{0,30}(?:block|suspend|expire|deactivat|limit|clos|lock|band)\w*|(?:block|suspend|deactivat|lock)\w*[\w ]{0,20}(?:account|wallet|card|sim))\b|खाता (?:बन्द|ब्लक|रोक्का)|केवाईसी/i) },
  { points: 30, title: 'Claims a relative or friend needs money', detail: 'Call them on the number you already have before you send anything.', test: any(/\b((?:this is )?my new number|(?:i(?:'m| am)|he is|she is) (?:in|at) (?:the )?hospital|had an accident|send (?:me )?(?:some )?money|need money urgently|paisa (?:pathau\w*|halidinu\w*|chahiyo))\b|पैसा पठाउ|दुर्घटना/i) },
  { points: 25, title: 'Mentions a parcel you must pay for', detail: 'Check with the courier using the number on its own website.', test: any(/\b((?:parcel|package|shipment|courier)[\w ,.']{0,40}(?:held|hold|stuck|pending|customs|undeliver\w*|fail\w*)|customs (?:office|department))\b|भन्सार/i) },
  { points: 15, title: 'Rushes you', detail: 'Hurry is a tool. A real organisation gives you time to check.', test: any(/\b(urgent(?:ly)?|immediately|right now|act now|within \d+ ?(?:hour|hr|minute|min)s?|last chance|final (?:notice|warning)|today only|expires? (?:today|soon)|turunta?i?|chhito)\b|तुरुन्त|छिटो|आजै/i) },
  { points: 10, title: 'Moves the chat somewhere else', detail: 'Scammers prefer WhatsApp and Telegram because they are harder to trace.', test: any(/\b((?:contact|message|text|add|join|chat|reply)[\w ]{0,25}(?:whats ?app|telegram|viber)|t\.me\/|wa\.me\/)/i) },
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

/** Checks a link or a whole message. */
export function scan(input) {
  const text = String(input ?? '').normalize('NFKC').replace(/[\u200b-\u200f\u2060\ufeff]/g, '').trim().slice(0, MAX_LENGTH);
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

/** Adds what other people reported. Reports alone only ever say "be careful". Calling it a scam also takes
    the rules above, because reports can be false. */
export function withPeople(result, people) {
  if (!people) return result;
  const score = Math.min(100, result.score + REPORTED);
  const verdict = verdictFor(score);
  const reason = { points: REPORTED, title: people === 1 ? '1 person reported this' : `${people} people reported this`, detail: 'Other people using Kavach say it is a scam. Nobody has checked their reports.' };
  return { ...result, score, verdict, headline: HEADLINES[verdict], reasons: [reason, ...result.reasons], advice: ADVICE[verdict], officialLink: null };
}
