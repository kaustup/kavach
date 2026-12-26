/* Nepal-specific facts used across Kavach. The Nepali domains were looked up on 2026-12-26: most answered
   under the right name, a few only showed a firewall page. The global ones (Facebook, Instagram, WhatsApp,
   Google) are well known and were not looked up. Open a site yourself before adding it here, because
   Kavach treats everything on this list as real. */

export const ORGANISATIONS = [
  { name: 'eSewa', words: ['esewa'], domains: ['esewa.com.np'] },
  { name: 'Khalti', words: ['khalti'], domains: ['khalti.com'] },
  { name: 'connectIPS', words: ['connectips'], domains: ['connectips.com'] },
  { name: 'Fonepay', words: ['fonepay'], domains: ['fonepay.com'] },
  { name: 'Nabil Bank', words: ['nabilbank'], domains: ['nabilbank.com'] },
  { name: 'NIC Asia Bank', words: ['nicasia'], domains: ['nicasiabank.com'] },
  { name: 'Global IME Bank', words: ['globalime'], domains: ['globalimebank.com'] },
  { name: 'Himalayan Bank', words: ['himalayanbank'], domains: ['himalayanbank.com'] },
  { name: 'Siddhartha Bank', words: ['siddharthabank'], domains: ['siddharthabank.com'] },
  { name: 'Everest Bank', words: ['everestbank'], domains: ['everestbankltd.com'] },
  { name: 'Sanima Bank', words: ['sanimabank'], domains: ['sanimabank.com'] },
  { name: 'Laxmi Sunrise Bank', words: ['laxmisunrise'], domains: ['laxmisunrise.com'] },
  { name: 'Prabhu Bank', words: ['prabhubank'], domains: ['prabhubank.com'] },
  { name: 'Kumari Bank', words: ['kumaribank'], domains: ['kumaribank.com'] },
  { name: 'Machhapuchchhre Bank', words: ['machbank'], domains: ['machbank.com'] },
  { name: 'Citizens Bank', words: ['ctznbank'], domains: ['ctznbank.com'] },
  { name: 'Rastriya Banijya Bank', words: ['rbbnepal'], domains: ['rbb.com.np'] },
  { name: 'Nepal Bank', words: ['nepalbank'], domains: ['nepalbank.com.np'] },
  { name: 'Ncell', words: ['ncell'], domains: ['ncell.com.np'] },
  { name: 'Nepal Telecom', words: ['nepaltelecom'], domains: ['ntc.net.np'] },
  { name: 'Daraz', words: ['daraz'], domains: ['daraz.com.np', 'daraz.com'] },
  { name: 'Nagarik App', words: ['nagarikapp', 'nagarik'], domains: ['nagarikapp.gov.np'] },
  { name: 'Nepal Police', words: ['nepalpolice'], domains: ['nepalpolice.gov.np'] },
  { name: 'Nepal Rastra Bank', words: ['nepalrastra'], domains: ['nrb.org.np'] },
  { name: 'WorldLink', words: ['worldlink'], domains: ['worldlink.com.np'] },
  { name: 'Facebook', words: ['facebook'], domains: ['facebook.com', 'fb.com'] },
  { name: 'Instagram', words: ['instagram'], domains: ['instagram.com'] },
  { name: 'WhatsApp', words: ['whatsapp'], domains: ['whatsapp.com', 'wa.me'] },
  { name: 'Google', words: ['google'], domains: ['google.com', 'google.com.np', 'goo.gl'] },
];

/** From the Cyber Bureau's own website, read on 2026-12-26. */
export const CYBER_BUREAU = {
  name: 'Nepal Police Cyber Bureau',
  phones: ['01-5319044', '9851286770'],
  email: 'cyberbureau@nepalpolice.gov.np',
  site: 'https://cyberbureau.nepalpolice.gov.np/',
  report: 'https://cyberbureau.nepalpolice.gov.np/report-cyber-crime/',
};

export const HELPLINES = [
  { name: 'Nepal Police', number: '100', note: 'Emergencies' },
  { name: 'Child Helpline', number: '1098', note: 'Anyone under 18' },
  { name: 'Women Helpline', number: '1145', note: 'Violence and harassment' },
];
