import { useCallback, useEffect, useState } from 'react';
import { CYBER_BUREAU } from '../../shared/nepal.js';
import { Guard, Wordmark } from '../home/brand.jsx';
import { api, navigate } from '../lib.js';
import { signOut } from '../signin.js';
import Numbers from './Numbers.jsx';
import Overview from './Overview.jsx';
import Reports from './Reports.jsx';
import Safety from './Safety.jsx';
import Scan from './Scan.jsx';
import Settings from './Settings.jsx';
import { Icon } from './ui.jsx';

const TABS = [
  { id: 'overview', label: 'Overview', icon: 'home', Page: Overview },
  { id: 'scan', label: 'Scam check', icon: 'scan', Page: Scan },
  { id: 'numbers', label: 'Numbers', icon: 'phone', Page: Numbers },
  { id: 'reports', label: 'Reports', icon: 'report', Page: Reports },
  { id: 'safety', label: 'Safety', icon: 'safety', Page: Safety },
  { id: 'settings', label: 'Settings', icon: 'settings', Page: Settings },
];

export default function Dashboard({ path, user, setUser, onSignedOut }) {
  const tab = TABS.find((t) => t.id === path.split('/')[2]) ?? TABS[0];
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [draft, setDraft] = useState(''); // a message typed on the overview, carried to the scam check

  // Every page talks to the server through this, so a session that ended is noticed anywhere.
  const call = useCallback(async (...args) => {
    try {
      return await api(...args);
    } catch (problem) {
      if (problem.status === 401) onSignedOut();
      throw problem;
    }
  }, [onSignedOut]);

  const load = useCallback(() => {
    setError('');
    call('GET', '/state').then(setData, (problem) => setError(problem.message));
  }, [call]);
  useEffect(load, [load]);

  useEffect(() => {
    window.scrollTo(0, 0);
    // On a phone the tabs are a row that scrolls sideways.
    const link = document.querySelector(".sidebar [aria-current]");
    link.parentElement.scrollLeft = link.offsetLeft - (link.parentElement.clientWidth - link.offsetWidth) / 2;
    document.title = `${tab.label} · Kavach`;
    return () => { document.title = 'Kavach: check it before you tap'; };
  }, [tab]);

  const patch = (change) => setData((old) => ({ ...old, ...change(old) }));
  const checkMessage = (text) => {
    setDraft(text);
    navigate('/dashboard/scan');
  };
  const logOut = () => api('POST', '/auth/logout', {}).then(signOut).then(onSignedOut, (problem) => setError(problem.message));

  return (
    <div className="kv-app">
      <aside className="sidebar">
        <a className="sidebar__brand" href="/" aria-label="Kavach home"><Wordmark /></a>
        <nav aria-label="Dashboard">
          {TABS.map(({ id, label, icon }) => (
            <a key={id} href={id === 'overview' ? '/dashboard' : `/dashboard/${id}`} aria-current={tab.id === id ? 'page' : undefined}>
              <Icon name={icon} /><span>{label}</span>
            </a>
          ))}
        </nav>
        <div className="sidebar__help">
          <span className="sidebar__guard"><Guard mood="wink" /></span>
          <b>Cyber Bureau</b>
          {CYBER_BUREAU.phones.map((phone) => <a key={phone} href={`tel:${phone.replace('-', '')}`}>{phone}</a>)}
        </div>
        <div className="sidebar__user">
          <span className="avatar" aria-hidden="true">{[...user.name][0].toUpperCase()}</span>
          <span className="sidebar__name">{user.name}</span>
          <button type="button" className="text-button" onClick={logOut}>Log out</button>
        </div>
      </aside>

      <main className="screen" key={tab.id}>
        {error && <p className="error" role="alert">{error} <button type="button" className="text-button" onClick={load}>Try again</button></p>}
        {data && <tab.Page {...{ user, setUser, data, patch, call, draft, setDraft, checkMessage, onSignedOut }} />}
      </main>
    </div>
  );
}
