import { useEffect, useRef, useState } from 'react';
import { flushSync } from 'react-dom';
import { APP_FILE, Wordmark } from '../brand.jsx';
import { MessageArt, PhoneArt, ReportArt, SafetyArt } from './art.jsx';

const features = [
  { name: 'Scam check', note: 'Links and messages', href: '/dashboard/scan', Art: MessageArt },
  { name: 'Number check', note: 'Who is calling?', href: '/dashboard/numbers', Art: PhoneArt },
  { name: 'Report help', note: 'Write up what happened', href: '/dashboard/reports', Art: ReportArt },
  { name: 'Safety check', note: 'Passwords and phone', href: '/dashboard/safety', Art: SafetyArt },
];
const links = [
  ['The app', '/app'],
  ['Learn', '/learn'],
  ['Try it', '/try'],
  ['Get help', '/respond'],
  ['Plus', '/plus'],
  ['Privacy', '/privacy'],
];

function FeatureLinks({ onChoose }) {
  return (
    <ul className="feature-list">
      {features.map(({ name, note, href, Art }) => (
        <li key={name}>
          <a href={href} className="feature" onClick={onChoose}>
            <Art />
            <span className="feature-text">
              <span className="feature-name">{name}</span>
              <span className="feature-note">{note}</span>
            </span>
          </a>
        </li>
      ))}
    </ul>
  );
}

function Chevron() {
  return (
    <svg className="chevron" width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="m6 9.5 6 6 6-6" />
    </svg>
  );
}

export default function App({ auth }) {
  const [open, setOpen] = useState(false); // features dropdown
  const [panel, setPanel] = useState(false); // small-screen menu
  const [scrolled, setScrolled] = useState(false); // page content is passing under the bar
  const [indicator, setIndicator] = useState({ left: 0, width: 0, shown: false, jump: true });
  const featuresItem = useRef(null);
  const featuresButton = useRef(null);
  const toggle = useRef(null);
  const closeTimer = useRef(null);
  const pointer = useRef('mouse');

  const highlight = (el) =>
    setIndicator((v) =>
      el
        ? { left: el.offsetLeft, width: el.offsetWidth, shown: true, jump: !v.shown }
        : { ...v, shown: false },
    );

  const closeDropdown = () => {
    clearTimeout(closeTimer.current);
    setOpen(false);
    highlight(null);
  };

  // Mouse only: touch and keyboard go through the button's click.
  const enter = (e, hasMenu) => {
    if (e.pointerType !== 'mouse') return;
    clearTimeout(closeTimer.current);
    highlight(e.currentTarget);
    setOpen(hasMenu);
  };
  const leave = (e) => {
    if (e.pointerType !== 'mouse') return;
    closeTimer.current = setTimeout(closeDropdown, 180);
  };

  const onFeaturesClick = (e) => {
    // Hover has already opened it for a mouse, so a click must not shut it again.
    const next = e.detail > 0 && pointer.current === 'mouse' ? true : !open;
    clearTimeout(closeTimer.current);
    setOpen(next);
    highlight(next ? featuresItem.current : null);
  };

  const onFeaturesKey = (e) => {
    if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
    e.preventDefault();
    flushSync(() => {
      setOpen(true);
      highlight(featuresItem.current);
    });
    const stops = [featuresButton.current, ...featuresItem.current.querySelectorAll('a')];
    const step = e.key === 'ArrowDown' ? 1 : -1;
    stops[(stops.indexOf(document.activeElement) + step + stops.length) % stops.length].focus();
  };

  useEffect(() => {
    if (!open && !panel) return;
    const onKey = (e) => {
      if (e.key !== 'Escape') return;
      if (panel) {
        setPanel(false);
        toggle.current.focus();
      } else {
        if (featuresItem.current.contains(document.activeElement)) featuresButton.current.focus();
        closeDropdown();
      }
    };
    const onDown = (e) => {
      if (open && !featuresItem.current.contains(e.target)) closeDropdown();
    };
    window.addEventListener('keydown', onKey);
    window.addEventListener('pointerdown', onDown);
    return () => {
      window.removeEventListener('keydown', onKey);
      window.removeEventListener('pointerdown', onDown);
    };
  }, [open, panel]);

  useEffect(() => {
    const update = () => setScrolled(window.scrollY > 24);
    update();
    window.addEventListener('scroll', update, { passive: true });
    return () => window.removeEventListener('scroll', update);
  }, []);

  useEffect(() => () => clearTimeout(closeTimer.current), []);

  const closePanel = () => setPanel(false);
  const leftFor = (e) => e.relatedTarget && !e.currentTarget.contains(e.relatedTarget);

  return (
    <div className="header-section">
      <div className={`backdrop ${panel ? 'is-open' : ''}`} onClick={closePanel} />
      <header onBlur={(e) => leftFor(e) && closePanel()}>
        <div className="bar">
          <a href="/" className={`brand ${scrolled ? 'is-raised' : ''}`} aria-label="Kavach home" onClick={closePanel}>
            <Wordmark />
          </a>

          <nav className="desktop-nav" aria-label="Main">
            <span
              className={`indicator ${indicator.shown ? 'is-shown' : ''} ${indicator.jump ? 'is-jump' : ''}`}
              style={{ width: indicator.width, transform: `translateX(${indicator.left}px)` }}
            />
            <ul className="nav-items" onPointerLeave={leave}>
              <li
                ref={featuresItem}
                onPointerEnter={(e) => enter(e, true)}
                onKeyDown={onFeaturesKey}
                onBlur={(e) => leftFor(e) && closeDropdown()}
              >
                <button
                  type="button"
                  ref={featuresButton}
                  className="nav-control"
                  aria-expanded={open}
                  aria-controls="nav-features"
                  onPointerDown={(e) => { pointer.current = e.pointerType; }}
                  onClick={onFeaturesClick}
                >
                  Features
                  <Chevron />
                </button>
                <div id="nav-features" className={`dropdown-bridge ${open ? 'is-open' : ''}`}>
                  <div className="dropdown">
                    <FeatureLinks onChoose={closeDropdown} />
                  </div>
                </div>
              </li>
              {links.map(([name, href]) => (
                <li key={name} onPointerEnter={(e) => enter(e, false)}>
                  <a className="nav-control" href={href}>{name}</a>
                </li>
              ))}
            </ul>
          </nav>

          <div className="actions">
            {auth.signedIn ? (
              <button type="button" className="pill solid" onClick={() => auth.dashboard()}>Open dashboard</button>
            ) : (
              <>
                <button type="button" className="pill quiet bar-login" onClick={() => auth.login()}>Log in</button>
                <button type="button" className="pill solid" onClick={() => auth.signup()}>Create an account</button>
              </>
            )}
            <button
              type="button"
              ref={toggle}
              className={`menu-toggle ${panel ? 'is-open' : ''}`}
              aria-label={panel ? 'Close menu' : 'Open menu'}
              aria-expanded={panel}
              aria-controls="nav-panel"
              onClick={() => setPanel(!panel)}
            >
              <i /><i /><i />
            </button>
          </div>
        </div>

        <nav id="nav-panel" className={`panel ${panel ? 'is-open' : ''}`} aria-label="Menu" inert={!panel}>
          <a className="panel-link" href="/features" onClick={closePanel}>Features</a>
          <FeatureLinks onChoose={closePanel} />
          {links.map(([name, href]) => (
            <a key={name} className="panel-link" href={href} onClick={closePanel}>{name}</a>
          ))}
          <a className="panel-link" href={APP_FILE} download onClick={closePanel}>Download the app</a>
          {!auth.signedIn && (
            <button
              type="button"
              className="pill panel-login"
              onClick={() => { closePanel(); auth.login(); }}
            >
              Log in
            </button>
          )}
        </nav>
      </header>
    </div>
  );
}
