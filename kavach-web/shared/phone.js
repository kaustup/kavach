/* Phone numbers: tidying them into one form, so reports about the same number add up. */

const DEVANAGARI = '०१२३४५६७८९';

export const CATEGORIES = [
  { id: 'kyc', label: 'Fake bank or KYC call' },
  { id: 'otp', label: 'Asked for an OTP or PIN' },
  { id: 'prize', label: 'Prize or lottery' },
  { id: 'job', label: 'Fake job or investment' },
  { id: 'impersonation', label: 'Pretended to be someone' },
  { id: 'harassment', label: 'Harassment or threats' },
  { id: 'other', label: 'Something else' },
];

/** Returns { key, display, type } or null. Types: mobile, landline, foreign, short. */
export function parseNumber(input) {
  const ascii = String(input ?? '').trim().replace(/[०-९]/g, (d) => DEVANAGARI.indexOf(d));
  if (!ascii || /[^\d\s()+.-]/.test(ascii) || ascii.lastIndexOf('+') > 0) return null;
  let digits = ascii.replace(/\D/g, '');
  let international = ascii.startsWith('+');
  if (!international && digits.startsWith('00')) {
    international = true;
    digits = digits.slice(2);
  }

  if (digits.startsWith('977') && (international || digits.length >= 11)) {
    digits = digits.slice(3).replace(/^0/, '');
    international = false;
    if (!/^9\d{9}$/.test(digits)) digits = `0${digits}`;
  }
  if (international) {
    if (digits.length < 8 || digits.length > 15) return null;
    return { key: `+${digits}`, display: `+${digits}`, type: 'foreign' };
  }
  if (/^9[678]\d{8}$/.test(digits)) return { key: `+977${digits}`, display: `${digits.slice(0, 3)}-${digits.slice(3)}`, type: 'mobile' };
  if (/^0\d{7,9}$/.test(digits)) {
    const area = digits.startsWith('01') ? 2 : 3;
    return { key: `+977${digits.slice(1)}`, display: `${digits.slice(0, area)}-${digits.slice(area)}`, type: 'landline' };
  }
  if (/^\d{3,6}$/.test(digits)) return { key: digits, display: digits, type: 'short' };
  return null;
}

/** Turns a number and its report count into something a person can act on. */
export function rateNumber(type, reports, people = 0) {
  if (reports >= 3) return { verdict: 'danger', headline: 'Several people reported this number', detail: 'Do not answer or call back. Reports come from Kavach users and are not checked by the police.' };
  if (people > 0) return { verdict: 'careful', headline: 'People reported this number', detail: `${people === 1 ? 'One person' : `${people} people`} on Kavach reported it from the app or this site. Let it ring out unless you know who it is. Nobody has checked their reports.` };
  if (reports > 0) return { verdict: 'careful', headline: reports === 1 ? 'One person reported this number' : `${reports} people reported this number`, detail: 'Let it ring out unless you know who it is. Reports come from Kavach users and are not verified.' };
  if (type === 'foreign') return { verdict: 'careful', headline: 'This is a foreign number', detail: 'Nobody has reported it here. If you do not know anyone there, do not call back: some missed calls are bait for expensive calls.' };
  return { verdict: 'clear', headline: 'No reports yet', detail: 'Nobody on Kavach has reported this number. New scam numbers appear daily, so still keep your codes to yourself.' };
}
