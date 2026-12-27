import { useSyncExternalStore } from 'react';
import { PLANS, receiptNumber } from '../shared/plus.js';

const KEY = 'kavach.plus';
const read = () => localStorage.getItem(KEY);

// The demo membership of this browser: { plan, number, at }, or null.
export function usePlus() {
  const saved = useSyncExternalStore((tell) => {
    window.addEventListener('kavach:plus', tell);
    window.addEventListener('storage', tell);
    return () => { window.removeEventListener('kavach:plus', tell); window.removeEventListener('storage', tell); };
  }, read);
  try {
    const plus = JSON.parse(saved);
    return PLANS[plus?.plan] ? plus : null;
  } catch { return null; }
}

export function startPlus(plan) {
  const plus = { plan, number: receiptNumber(), at: new Date().toISOString() };
  localStorage.setItem(KEY, JSON.stringify(plus));
  window.dispatchEvent(new Event('kavach:plus'));
  return plus;
}

export function endPlus() {
  localStorage.removeItem(KEY);
  window.dispatchEvent(new Event('kavach:plus'));
}
