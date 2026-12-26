import { CYBER_BUREAU } from './nepal.js';

export const SAFETY_ITEMS = [
  { id: 'wallet-lock', title: 'My wallet and bank apps have their own lock', help: 'Turn on fingerprint or PIN lock inside each app, not just on the phone.' },
  { id: 'two-step', title: 'Two-step login is on for my email and Facebook', help: 'Your email can reset every other password, so protect it first.' },
  { id: 'unique', title: 'I use a different password for my email', help: 'If one site leaks, the thief tries the same password everywhere.' },
  { id: 'stores', title: 'I only install apps from the Play Store or App Store', help: 'Apps sent over WhatsApp or a link can read your SMS codes.' },
  { id: 'updates', title: 'My phone installs updates by itself', help: 'Most attacks use holes that an update has already closed.' },
  { id: 'sms', title: 'I checked which apps can read my SMS', help: 'On Android: Settings, Apps, Permissions, SMS. Remove anything that does not need it.' },
  { id: 'wifi', title: 'I do not open my bank on public Wi-Fi', help: 'Switch to mobile data for anything with money.' },
  { id: 'family', title: 'My family knows never to share an OTP', help: 'Parents and grandparents get these calls the most. Agree on a rule together.' },
];

export const INCIDENT_TYPES = [
  { id: 'money', label: 'Money taken by a scam' },
  { id: 'account', label: 'Account hacked or stolen' },
  { id: 'fake-profile', label: 'Fake profile of me' },
  { id: 'harassment', label: 'Harassment or blackmail' },
  { id: 'fake-site', label: 'Fake website or app' },
  { id: 'other', label: 'Something else' },
];

const orBlank = (value) => value || '(fill in)';

/** The complaint as plain text, ready to paste into an email or the Cyber Bureau's form. */
export function complaintText(incident, user) {
  const type = INCIDENT_TYPES.find((t) => t.id === incident.type)?.label ?? 'Something else';
  return `To: ${CYBER_BUREAU.name}
Subject: Complaint: ${type}

My name: ${user.name}
My email: ${user.email}
My phone number: (fill in)

What kind of incident: ${type}
Date it happened: ${orBlank(incident.when)}
Money lost: ${incident.amount ? `NPR ${incident.amount.toLocaleString('en-IN')}` : 'None'}
Number, account or link used against me: ${orBlank(incident.contact)}

What happened:
${incident.what}

Proof I have kept:
${orBlank(incident.evidence)}

I confirm that this is true to the best of my knowledge.`;
}
