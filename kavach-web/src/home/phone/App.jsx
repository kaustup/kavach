import { useEffect, useRef, useState } from 'react';
import { Guard } from '../brand.jsx';
import { CallerArt, FamilyArt, FileArt, PanelArt, QrArt, SiteArt } from './art.jsx';

const SIGNS = [
  { name: 'Stranger calling', icon: 'M6.500 3.500h3l1.500 4-2 1.500a11 11 0 0 0 6 6l1.500-2 4 1.500v3a2 2 0 0 1-2.200 2A16 16 0 0 1 4.500 5.700a2 2 0 0 1 2-2.200Z' },
  { name: 'Secret code arrived', icon: 'M12 15.500a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM11 12.500l8-8M16 7.500l3 3' },
  { name: 'Wallet app open', icon: 'M4 7.500h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2h10M15.500 13.500h.1' },
];

const CARDS = [
  { tone: 'forest', Art: SiteArt, title: 'Safe Mode', text: 'Blocks more than 500,000 listed scam domains and many ad servers, right on the phone. No list knows them all.' },
  { tone: 'coral', Art: FileArt, title: 'Download Guard', text: 'Checks every new file and warns you. It cannot block an install for you.' },
  { tone: 'mist', Art: CallerArt, title: 'Caller check', text: 'Shows if a number was reported. Names come only from your own contacts.' },
  { tone: 'paper', Art: FamilyArt, title: 'Ask family first', text: 'Send the result to someone you trust. Wait for “stop” or “go”.' },
  { tone: 'butter', Art: QrArt, title: 'Payment QR check', text: 'See who gets the money before you pay.' },
  { tone: 'sky', Art: PanelArt, title: 'Floating guard', text: 'A small tab in every app. Red means scam. It can read the answer aloud.' },
];

// The scam call stop: the signs light up one by one, and the second one brings the cover down.
function StopScreen() {
  const screen = useRef(null);
  const [seen, setSeen] = useState(false);

  // The animation waits on its first frame until the drawing is on screen, then plays once.
  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      setSeen(true);
    }, { threshold: 0.5 });
    observer.observe(screen.current);
    return () => observer.disconnect();
  }, []);

  return (
    <div className={`screen ${seen ? 'seen' : ''}`} ref={screen}>
      <span className="cover" aria-hidden="true" />
      <div className="words">
        <p className="calling" aria-hidden="true">Unknown number</p>
        <p className="stop">Stop.<br />Hang up.</p>
      </div>
      <ul aria-label="The three signs">
        {SIGNS.map(({ name, icon }, i) => (
          <li key={name} style={{ '--i': i }}>
            <svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true"><path d={icon} /></svg>
            <span>{name}</span>
            <svg className="tick" width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12.500l4.500 4.500L19 7.500" /></svg>
          </li>
        ))}
      </ul>
    </div>
  );
}

// What the Android app does while the phone is in use.
export default function Phone() {
  return (
    <section id="phone" aria-labelledby="phone-title">
      <div className="heading">
        <h2 id="phone-title">New in the <span className="keep"><Guard mood="hop" /> app</span></h2>
        <p>It watches quietly and speaks up when something is wrong.</p>
      </div>

      <div className="grid">
        <article className="card night">
          <div className="copy">
            <h3>Scam call stop</h3>
            <p className="lead">If a secret code arrives while a stranger is on the phone, Kavach covers the screen and says “Stop. Hang up.”</p>
            <p>It looks for three signs: a stranger calling, a code arriving and a wallet app opening. Kavach never hears the call.</p>
            <p>It cannot block a payment in another app. It gives you a moment to think.</p>
          </div>
          <StopScreen />
        </article>

        {CARDS.map(({ tone, Art, title, text }) => (
          <article key={tone} className={`card ${tone}`}>
            <div className="copy">
              <h3>{title}</h3>
              <p>{text}</p>
            </div>
            <Art />
          </article>
        ))}
      </div>

      <p className="note">Each of these is off until you allow it.</p>
    </section>
  );
}
