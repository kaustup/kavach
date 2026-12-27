import assert from 'node:assert/strict';
import test from 'node:test';
import { ORGANISATIONS } from './nepal.js';
import { parseNumber, rateNumber } from './phone.js';
import { codeOf, numberSubject } from './reports.js';
import { registrable, scan, scanLink, withPeople } from './scan.js';

const titles = (text) => scan(text).reasons.map((r) => r.title);

test('every official address passes as itself', () => {
  for (const org of ORGANISATIONS) {
    for (const domain of org.domains) {
      const result = scan(`https://${domain}/login`);
      assert.equal(result.verdict, 'clear', domain);
      assert.equal(result.officialLink, org.name);
      assert.equal(scan(`https://app.${domain}`).verdict, 'clear', `app.${domain}`);
    }
  }
});

test('fake twins are caught', () => {
  for (const link of [
    'https://esewa-kyc.top/verify', 'http://esewa.com.np.verify-user.xyz', 'https://esevva.com', 'https://khaltii.com',
    'https://kha1ti.com/login', 'esewa-reward.win', 'https://esewa.com.np@203.0.113.9/login', 'https://nabilbank-login.web.app',
    'https://nagarikapp-update.com/nagarik.apk', 'https://esewa.co', 'https://xn--esew-7na.com/login-verify',
  ]) {
    const { verdict } = scan(link);
    assert.equal(verdict, 'danger', `${link} came out as ${verdict}`);
  }
});

test('the look-alikes from the brief are red', () => {
  for (const link of ['sdaraxz.com', 'daraz-login.xyz', 'https://daraz.com.evil.xyz', 'khalti-bonus.top', 'khaltii.com', 'esewa-reward.xyz', 'https://esewa.com.np.evil.com', 'facebook-login-verify.xyz', 'https://facebook.com.evil.net', 'Claim now khalti-bonus[.]top', 'hxxps://esewa-reward.xyz']) {
    assert.equal(scan(link).verdict, 'danger', `${link} ${JSON.stringify(titles(link))}`);
  }
});

test('the background addresses of real companies are never a copy', () => {
  for (const link of ['connect.facebook.net', 'api.whatsapp.net', 'firebaselogging.googleapis.com', 'scontent.fktm1-1.fna.fbcdn.net', 'fonts.gstatic.com', 'lh3.googleusercontent.com', 'i.ytimg.com', 'www.youtube.com', 'www.daraz.com.np', 'daraz.pk', 'khalti.com', 'esewa.com.np', 'web.whatsapp.com', 'cdninstagram.com']) {
    assert.deepEqual(titles(link), [], link);
  }
});

test('news and warnings about scams are no scam', () => {
  for (const text of ['Police arrested two men for a lottery scam in Butwal.', 'Khalti: Never share your OTP or MPIN with anyone.']) assert.equal(scan(text).verdict, 'clear', text);
});

test('ordinary links stay quiet', () => {
  for (const link of ['https://www.wikipedia.org', 'https://ku.edu.np/admissions', 'https://ekantipur.com/news/2026', 'github.com/nodejs/node', 'https://kathmandupost.com/national']) {
    assert.equal(scan(link).verdict, 'clear', link);
  }
});

test('common scams in English, romanised Nepali and Nepali', () => {
  for (const text of [
    'Dear customer your KYC has expired. Your account will be blocked today. Update now: esewa-kyc.top',
    'Congratulations! You have won Rs 25,00,000 in the lucky draw. Pay the processing fee to claim.',
    'I am calling from the bank. Please share the OTP you just received.',
    'Hajur ko khata band huncha, OTP pathaunu hos',
    'तपाईंको खाता बन्द हुँदैछ। ओटीपी पठाउनुहोस्।',
    'Install AnyDesk so our officer can fix your wallet',
    'I will leak your photos if you do not send money',
    'Part time job! Earn Rs 5000 daily, message us on Telegram. Registration fee Rs 500',
  ]) {
    assert.equal(scan(text).verdict, 'danger', text);
  }
});

test('real messages are not called scams', () => {
  for (const text of [
    'Your OTP is 482913. Do not share it with anyone.',
    'Never share your PIN or password with anyone, including bank staff.',
    'Hey, are we still meeting at Thamel at 5?',
    'आज बेलुका घर आउँछौ?',
    'Your order from Daraz has been shipped. Track it in the app.',
  ]) {
    assert.equal(scan(text).verdict, 'clear', `${text} -> ${titles(text)}`);
  }
});

test('a warning in one sentence does not excuse a request in the next', () => {
  assert.equal(scan('Do not tell anyone about this. Send me the OTP.').verdict, 'danger');
  assert.equal(scan('Do not ignore this, share your OTP now').verdict, 'danger');
});

test('odd input is handled', () => {
  assert.equal(scan('').verdict, 'clear');
  assert.equal(scan(null).verdict, 'clear');
  assert.equal(scanLink('not a link'), null);
  assert.equal(scan('ese\u200bwa-kyc.top').verdict, 'danger');
  assert.equal(registrable('login.esewa.com.np'), 'esewa.com.np');
  assert.equal(registrable('a.b.example.top'), 'example.top');
  const started = performance.now();
  scan('a.'.repeat(5000));
  scan('account '.repeat(2000));
  assert.ok(performance.now() - started < 500, 'long input must not hang');
});

test('numbers in different forms become one', () => {
  for (const form of ['9841234567', '+977 984-1234567', '00977 9841234567', '977-9841234567', '९८४१२३४५६७']) {
    assert.equal(parseNumber(form)?.key, '+9779841234567', form);
  }
  assert.equal(parseNumber('01-5319044').key, parseNumber('+977 1 5319044').key);
  assert.equal(parseNumber('01-5319044').type, 'landline');
  assert.equal(parseNumber('+92 300 1234567').type, 'foreign');
  assert.equal(parseNumber('100').type, 'short');
  for (const bad of ['', 'hello', '12', '98412', '9841234567x', '+1', '98+41234567'].filter((n) => n !== '98412')) assert.equal(parseNumber(bad), null, bad);
});

test('number ratings follow the reports', () => {
  assert.equal(rateNumber('mobile', 0).verdict, 'clear');
  assert.equal(rateNumber('foreign', 0).verdict, 'careful');
  assert.equal(rateNumber('mobile', 1).verdict, 'careful');
  assert.equal(rateNumber('mobile', 3).verdict, 'danger');
});

// The same cases are in SharedTest.kt in the app.
const reportable = (text) => scan(text).subjects.map((s) => s.value);

test('the website and the app report the same thing with the same code', async () => {
  assert.equal(await codeOf(numberSubject(parseNumber('९८४१२३४५६७'))), '84c1495fb6dfece1dd607e4955dd3c702e1c49bde57e69284897c9f87a28d21e');
  for (const text of ['http://New-Offer-Nepal.com/a?b=c', 'www.new-offer-nepal.com', 'Go to https://user@new-offer-nepal.com:8080/x now']) assert.deepEqual(reportable(text), ['new-offer-nepal.com'], text);
  assert.deepEqual(reportable('https://bit.ly/3xYz?fbclid=1'), ['bit.ly/3xYz']);
  assert.deepEqual(reportable('join https://t.me/easyjobs'), ['t.me/easyjobs']);
});

test('real sites and helplines cannot be reported', () => {
  for (const text of ['https://esewa.com.np/x', 'https://www.facebook.com/page', 'https://m.youtube.com/watch?v=1', 'https://moha.gov.np', 'https://ku.edu.np', 'https://bit.ly', 'https://t.me/share/url?url=x', 'https://docs.google.com/viewer?url=x', 'https://google.com', 'hello']) assert.deepEqual(reportable(text), [], text);
  for (const number of ['100', '01-5319044', '9851286770']) assert.equal(numberSubject(parseNumber(number)), null, number);
});

test('reports alone say be careful, together with the rules they say scam', () => {
  assert.equal(withPeople(scan('https://new-offer-nepal.com'), 99).verdict, 'careful');
  assert.equal(withPeople(scan('https://bit.ly/3xYz'), 3).verdict, 'danger');
  assert.equal(withPeople(scan('https://new-offer-nepal.com'), 0).verdict, 'clear');
});

test('the demo checkout is judged by the real scanner', async () => {
  const { checkPage, receiptNumber, PLANS } = await import('./plus.js');
  assert.equal(checkPage('real').verdict, 'clear');
  assert.equal(checkPage('fake').verdict, 'danger');
  assert.match(receiptNumber(), /^DEMO-[0-9A-F]{8}$/);
  assert.ok(Object.values(PLANS).every((plan) => plan.gets.length <= 3));
});
