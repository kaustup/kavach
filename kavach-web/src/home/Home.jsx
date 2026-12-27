import { useEffect, useRef, useState } from 'react';
import Nav from './nav/App.jsx';
import Hero from './hero/App.jsx';
import Features from './features/App.jsx';
import Phone from './phone/App.jsx';
import Screens from './screens/App.jsx';
import Learn from './learn/App.jsx';
import Try from './try/App.jsx';
import Respond from './respond/App.jsx';
import Plus from './plus/App.jsx';
import Privacy from './privacy/App.jsx';
import Cta from './cta/App.jsx';
import Legal from './legal/App.jsx';
import Footer from './footer/App.jsx';
import './nav/style.css';
import './hero/style.css';
import './features/style.css';
import './phone/style.css';
import './screens/style.css';
import './learn/style.css';
import './try/style.css';
import './respond/style.css';
import './plus/style.css';
import './privacy/style.css';
import './cta/style.css';
import './legal/style.css';
import './footer/style.css';

// auth: { signedIn, login(), signup(), dashboard(tab?) }
export default function Home({ auth }) {
  const root = useRef(null);
  const [theme, setTheme] = useState('light');

  // One page-wide background: light, then dark for privacy, then sky from the call to action on.
  useEffect(() => {
    const privacy = root.current.querySelector('.privacy-root');
    const cta = root.current.querySelector('.cta-root');
    const update = () => {
      const line = window.innerHeight * 0.75;
      const reached = (el) => el.getBoundingClientRect().top < line;
      setTheme(reached(cta) ? 'sky' : reached(privacy) ? 'dark' : 'light');
    };
    update();
    window.addEventListener('scroll', update, { passive: true });
    window.addEventListener('resize', update);
    return () => {
      window.removeEventListener('scroll', update);
      window.removeEventListener('resize', update);
    };
  }, []);

  return (
    <div className="kv-home" data-theme={theme} ref={root}>
      <div className="section-root nav-root"><Nav auth={auth} /></div>
      <main>
        <div className="section-root hero-root"><Hero auth={auth} /></div>
        <div className="section-root features-root"><Features /></div>
        <div className="section-root screens-root"><Screens /></div>
        <div className="section-root phone-root"><Phone /></div>
        <div className="section-root learn-root"><Learn /></div>
        <div className="section-root try-root"><Try auth={auth} /></div>
        <div className="section-root respond-root"><Respond auth={auth} /></div>
        <div className="section-root plus-root"><Plus /></div>
        <div className="section-root privacy-root"><Privacy /></div>
        <div className="section-root cta-root"><Cta auth={auth} /></div>
        <div className="section-root legal-root"><Legal /></div>
      </main>
      <div className="section-root footer-root"><Footer auth={auth} /></div>
    </div>
  );
}
