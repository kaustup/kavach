import { scan } from './scan.js';

// Kavach Plus. It is a demo for the hackathon: no money moves, nothing is charged, and no card,
// PIN or code is ever asked for. Every warning stays free. Plus only adds comfort on top. The
// prices are a plan, not an offer.

export const PLANS = {
  plus: { name: 'Plus', price: 99, line: 'For you', gets: [['Safety report to keep or share', true], ['More looks for the app', false]] },
  family: { name: 'Family', price: 199, line: 'For five phones', gets: [['Everything in Plus', true], ['See that family phones are guarded', false], ['A weekly summary for the family', false]] },
};
export const WAYS = ['Wallet', 'Bank', 'Card'];

// The page that is really being paid on, and one that only looks like a payment page. Both go
// through the same scanner as everything else.
export const PAGES = { real: 'https://kavach.zectra.app/plus', fake: 'https://khalti-bonus.top/pay' };

export function checkPage(which) {
  const result = scan(PAGES[which]);
  return { verdict: result.verdict, host: new URL(PAGES[which]).host, why: result.reasons?.[0]?.title ?? '' };
}

export const receiptNumber = (random = crypto.getRandomValues(new Uint8Array(4))) => `DEMO-${[...random].map((n) => n.toString(16).padStart(2, '0')).join('').toUpperCase()}`;
