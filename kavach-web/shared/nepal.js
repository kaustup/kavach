// Nepal-specific facts used across Kavach. The Nepali domains were looked up on 2026-12-26:
// most answered under the right name, a few only showed a firewall page. The global ones
// (Facebook, Instagram, WhatsApp, Google) are well known and were not looked up. Open a site
// yourself before adding it here, because Kavach treats everything on this list as real.

export { ORGANISATIONS, SHARED_OFFICIAL } from './organisations.js';

// From the Cyber Bureau's own website, read on 2026-12-26.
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
