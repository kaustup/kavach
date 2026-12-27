import { useEffect, useRef, useState } from 'react';
import { CYBER_BUREAU, HELPLINES } from '../../../shared/nepal.js';
import { api } from '../../lib.js';
import { ArrowUpRight, Shield } from '../brand.jsx';

// An oversized checkbox. It ticks on hover or focus, and pops before it acts on click.
function ReadyCheck({ hint, onConfirm }) {
  const [ticked, setTicked] = useState(false);
  const timers = useRef([]);
  useEffect(() => () => timers.current.forEach(clearTimeout), []);

  function confirm() {
    if (ticked) return;
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      onConfirm();
      return;
    }
    setTicked(true);
    timers.current = [setTimeout(onConfirm, 480), setTimeout(() => setTicked(false), 1400)];
  }

  return (
    <button type="button" className={`ready${ticked ? ' is-ticked' : ''}`} onClick={confirm}>
      <svg className="ready-box" viewBox="0 0 100 100" aria-hidden="true">
        <rect className="ready-base" x="5" y="5" width="90" height="90" rx="27" />
        <rect className="ready-fill" x="5" y="5" width="90" height="90" rx="27" />
        <rect className="ready-frame" x="5" y="5" width="90" height="90" rx="27" />
        <path className="ready-mark" d="M28 52.5 44 68 73 35" pathLength="1" />
      </svg>
      <span>
        Keep me safe<span className="sr">, {hint}</span>
      </span>
    </button>
  );
}

function Column({ title, children }) {
  return (
    <div className="column">
      <h3>{title}</h3>
      <ul>{children}</ul>
    </div>
  );
}

// Whether the shared list answers right now, and how many scams are on it. Both come from the
// server, also when the count is 0.
function Live() {
  const [live, setLive] = useState(null);
  useEffect(() => { api('GET', '/health?live=1').then((answer) => setLive(answer.database), () => setLive({ ok: false })); }, []);
  if (!live) return null;
  return (
    <span className={`live${live.ok ? '' : ' is-off'}`}>
      {live.ok ? `Shared list live, ${live.confirmed} confirmed ${live.confirmed === 1 ? 'scam' : 'scams'}` : 'Shared list not answering. Checks still work.'}
    </span>
  );
}

export default function App({ auth }) {
  const start = () => (auth.signedIn ? auth.dashboard() : auth.signup());
  const startLabel = auth.signedIn ? 'Open dashboard' : 'Create an account';

  return (
    <footer className="footer">
      <div className="card">
        <div className="top">
          <a className="logo" href="/" aria-label="Kavach, back to top">
            <Shield size={80} />
          </a>
          <div className="panel">
            <ReadyCheck hint={startLabel.toLowerCase()} onConfirm={start} />
            <div className="panel-bottom">
              <p>
                {auth.signedIn
                  ? 'Your checks, numbers and reports are in the dashboard.'
                  : 'Free account. Check messages and numbers, and keep your reports in one place.'}
              </p>
              <button type="button" className="pill" onClick={start}>{startLabel}</button>
            </div>
          </div>
        </div>

        <nav className="columns" aria-label="Footer">
          <Column title="Kavach">
            <li><a href="/features">Tools</a></li>
            <li><a href="/try">Try it</a></li>
            <li><a href="/plus">Kavach Plus</a></li>
            <li><a href="/privacy">Privacy</a></li>
          </Column>
          <Column title="Call for help">
            {HELPLINES.map(({ name, number }) => <li key={number}><a href={`tel:${number}`}>{name} {number}</a></li>)}
          </Column>
          <Column title="Account">
            {auth.signedIn ? (
              <li><button type="button" onClick={() => auth.dashboard()}>Open dashboard</button></li>
            ) : (
              <>
                <li><button type="button" onClick={() => auth.login()}>Log in</button></li>
                <li><button type="button" onClick={() => auth.signup()}>Create an account</button></li>
              </>
            )}
          </Column>
          <Column title="Cyber Bureau">
            <li><a href={CYBER_BUREAU.report} target="_blank" rel="noreferrer">Report online</a></li>
            {CYBER_BUREAU.phones.map((phone) => <li key={phone}><a href={`tel:${phone.replace('-', '')}`}>{phone}</a></li>)}
          </Column>
        </nav>

        <div className="legal">
          <span>© 2026 Kavach</span>
          <Live />
          <a href="/">Back to top <ArrowUpRight width="18" height="18" /></a>
        </div>

        <div className="cutout" aria-hidden="true">Kavach</div>
      </div>
    </footer>
  );
}
