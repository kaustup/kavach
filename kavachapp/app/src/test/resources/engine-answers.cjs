// Writes engine-answers.tsv: what the team's original engine says. Run: node engine-answers.cjs <path to kavach-main/backend/src/engine.js>
const fs = require('fs'), path = require('path');
const e = require(path.resolve(process.argv[2]));
const messages = [
  'URGENT! Your eSewa account will be blocked. Share your OTP now at esewa-reward.xyz',
  'Dear customer, your statement is ready in the mobile app. Never share your OTP with anyone. - Nabil Bank',
  'You won eSewa reward! Share OTP at esewa-reward.xyz', 'Instant loan approved, pay the deposit fee now', 'Pay a small processing fee to get your parcel',
  'Part time job! Earn Rs 5000 daily, message us on Telegram. Registration fee Rs 500', 'earn rs 5 daily income online job',
  'Hajur ko khata band huncha, OTP pathau turuntai', 'eSewaको KYC अपडेट esewa-kyc.top', 'तपाईंको खाता बन्द हुँदैछ। ओटीपी पठाउनुहोस्।',
  'Hey, are we still meeting at Thamel at 5?', 'Your order from Daraz has been shipped. Track it in the app.', 'See khalti.com and https://esewa.com.np/pay today',
  'You are a winner of the lottery, last chance, send your pin immediately. Claim: http://nabil-bonus.top/gift?x=1.', 'Wallet suspended', 'Meet at bit.ly/abc, or nepse.live',
  'The PIN is safe', 'puraskar prize gift card cashback within 24 hours', '',
];
const links = [
  'https://esewa.com.np/login', 'https://esewa-reward.xyz/claim?otp=1', 'https://xn--eswa-43d.com/login', 'https://khalti-bonus.top/claim', 'http://203.0.113.9/verify',
  'https://bit.ly/abc', 'https://esevva.com', 'https://khaltii.com', 'https://a.b.c.d.example.com', 'https://github.com/nodejs/node', 'https://www.wikipedia.org', 'https://ku.edu.np/admissions',
  'https://ekantipur.com/news/2026', 'https://kathmandupost.com/national', 'https://user@evil.site/gift', 'HTTPS://ESEWA.COM.NP', 'https://news.google.com', 'https://mail.yahoo.com', 'https://apple.com',
  'https://meroshare.cdsc.com.np/#/login', 'https://imepay-gift.online', 'https://facebook.com/kavach', 'https://example.com/?utm_source=reward&x=2', 'youtube.com', 'https://setopati.com', 'https://hamrobazaar.com', 'https://onlinekhabar.com/login',
];
const qr = [
  e.buildEmvcoQr({ name: 'HIMALAYAN JAVA', accountId: '9800000001', merchantCategory: '5814' }),
  e.buildEmvcoQr({ name: 'R SHRESTHA', accountId: '9841000000', amount: 5000, merchantCategory: '0000' }),
  e.buildEmvcoQr({ name: 'SHOP', accountId: '9800000001' }).replace('SHOP', 'SCAM'),
  e.buildEmvcoQr({ name: 'MOMO GHAR', accountId: '9800000002', amount: 250.5 }),
];
const line = (kind, input, r) => [kind, input, r.score, r.verdict, r.reasons.filter((x) => x.weight).map((x) => x.code + ':' + x.weight).sort().join(',')].join('\t');
const out = [...messages.map((m) => line('message', m, e.analyzeMessage(m))), ...links.map((l) => line('link', l, e.analyzeUrl(l))), ...qr.map((q) => line('qr', q, e.analyzeQr(q)))];
fs.writeFileSync(path.join(__dirname, 'engine-answers.tsv'), out.join('\n') + '\n');
