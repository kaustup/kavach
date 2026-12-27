import { useRef } from 'react';
import { APP_FILE, DownloadIcon, Shield } from '../brand.jsx';
import Ribbons from './Ribbons.jsx';

export default function App({ auth }) {
  // Pointing at the main button hurries the messages along.
  const rush = useRef(false);
  const hurry = (on) => () => { rush.current = on; };

  return (
    <section className="hero" id="home" aria-labelledby="hero-title">
      <div className="stage">
        <Ribbons rush={rush} />
        <div className="content">
          <p>Scam protection made for Nepal</p>
          <h1 id="hero-title">
            <span>Strange message? </span>
            <span>Check it before </span>
            <span>you tap</span>
          </h1>
          <div className="actions">
            <a
              href="/try"
              className="pill primary"
              onPointerEnter={hurry(true)}
              onPointerLeave={hurry(false)}
              onFocus={hurry(true)}
              onBlur={hurry(false)}
            >
              <Shield size={28} />
              <span>Check a message</span>
            </a>
            <a href={APP_FILE} download className="pill app">
              <DownloadIcon />
              <span>Download for Android</span>
            </a>
            <button type="button" className="pill quiet" onClick={() => (auth.signedIn ? auth.dashboard() : auth.signup())}>
              {auth.signedIn ? 'Open dashboard' : 'Create an account'}
            </button>
          </div>
        </div>
      </div>
    </section>
  );
}
