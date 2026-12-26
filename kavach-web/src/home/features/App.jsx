import { useEffect, useRef, useState } from 'react';
import { ArrowUpRight, Guard } from '../brand.jsx';
import { CallArt, KnownArt, ReportArt, SafetyArt, ScanArt } from './art.jsx';

const cards = [
  { text: 'Paste a link or message and see if it is a scam.', theme: 'sky', Art: ScanArt, href: '/dashboard/scan' },
  { text: 'Look up a number before you call back.', theme: 'night', Art: CallArt, href: '/dashboard/numbers' },
  { text: 'Turn what happened into a clear complaint.', theme: 'white', Art: ReportArt, href: '/dashboard/reports' },
  { text: 'Find the weak spots in your own accounts.', theme: 'green', Art: SafetyArt, href: '/dashboard/safety' },
  { text: 'It knows the scams going around Nepal.', theme: 'grey', Art: KnownArt, href: '/try' },
];

const icons = {
  features: 'M8.5 3h7A5.5 5.5 0 0 1 21 8.5v7a5.5 5.5 0 0 1-5.5 5.5h-7A5.5 5.5 0 0 1 3 15.5v-7A5.5 5.5 0 0 1 8.5 3ZM8 12.4l2.8 2.8L16 9.4',
  right: 'M9 4l8 8-8 8',
  left: 'M15 20l-8-8 8-8',
};

function Icon({ type }) {
  return (
    <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d={icons[type]} stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

// Same breakpoints as style.css.
const cardsInView = () => (window.innerWidth <= 700 ? 1 : window.innerWidth < 1024 ? 2 : 3);

export default function App() {
  const list = useRef(null);
  const drag = useRef(null);
  const suppressClick = useRef(false);
  const [expanded, setExpanded] = useState(false);
  const [perView, setPerView] = useState(cardsInView);
  const [position, setPosition] = useState(0); // measured in cards, fractional while dragging
  const [motion, setMotion] = useState(''); // '', 'dragging' or 'coasting'
  const last = cards.length - perView;
  const clamp = (value) => Math.max(0, Math.min(last, value));
  const shown = clamp(position);
  const index = Math.round(shown);

  useEffect(() => {
    // Fan out once the cards reach the middle of the screen.
    const update = () => {
      if (list.current.getBoundingClientRect().top < window.innerHeight * 0.5) setExpanded(true);
    };
    const resize = () => {
      setPerView(cardsInView());
      update();
    };
    window.addEventListener('scroll', update, { passive: true });
    window.addEventListener('resize', resize);
    update();
    return () => {
      window.removeEventListener('scroll', update);
      window.removeEventListener('resize', resize);
    };
  }, []);

  function goTo(value) {
    setMotion('');
    setPosition(clamp(value));
  }
  function pointerDown(event) {
    if (event.button !== 0) return;
    const [first, second] = list.current.children;
    suppressClick.current = false;
    drag.current = {
      start: event.clientX, from: shown, step: second.offsetLeft - first.offsetLeft,
      last: event.clientX, time: performance.now(), velocity: 0,
    };
  }
  function pointerMove(event) {
    const state = drag.current;
    if (!state) return;
    if (!event.buttons) {
      drag.current = null;
      return;
    }
    const delta = event.clientX - state.start;
    if (Math.abs(delta) > 5 && !suppressClick.current) {
      suppressClick.current = true;
      setMotion('dragging');
      event.currentTarget.setPointerCapture(event.pointerId);
    }
    if (!suppressClick.current) return;
    const now = performance.now();
    state.velocity = (event.clientX - state.last) / Math.max(1, now - state.time);
    state.last = event.clientX;
    state.time = now;
    setPosition(clamp(state.from - delta / state.step));
  }
  function pointerUp(event) {
    const state = drag.current;
    if (!state) return;
    drag.current = null;
    if (!suppressClick.current) return;
    const velocity = performance.now() - state.time < 100 ? state.velocity : 0;
    const target = clamp(state.from - (event.clientX - state.start + velocity * 450) / state.step);
    setMotion('coasting');
    // One card fills a phone screen, so never stop between two.
    setPosition(perView === 1 ? Math.round(target) : target);
  }
  function revealFocused(event, i) {
    if (!event.currentTarget.matches(':focus-visible')) return;
    if (i < shown) goTo(i);
    else if (i > shown + perView - 1) goTo(i - perView + 1);
  }

  return (
    <section id="features" className={`features ${expanded ? 'expanded' : ''}`} aria-labelledby="features-title">
      <div className="intro">
        <div className="headline">
          <h2 id="features-title">One shield,<br />four <Guard mood="wink" /> tools</h2>
          <a className="more" href="/try">Try it now <ArrowUpRight /></a>
        </div>
      </div>
      <div
        className="carousel" role="group" aria-roledescription="carousel" aria-label="What Kavach does"
        onKeyDown={(event) => {
          if (event.key === 'ArrowRight') goTo(index + 1);
          if (event.key === 'ArrowLeft') goTo(index - 1);
        }}
      >
        <div className="toolbar">
          <div className="badge"><Icon type="features" /><h3>Tools</h3></div>
          <div className="arrows">
            <button type="button" aria-label="Previous card" aria-controls="features-cards" onClick={() => goTo(index - 1)} aria-disabled={index === 0}><Icon type="left" /></button>
            <button type="button" aria-label="Next card" aria-controls="features-cards" onClick={() => goTo(index + 1)} aria-disabled={index === last}><Icon type="right" /></button>
          </div>
        </div>
        <div
          className="track-window"
          onPointerDown={pointerDown} onPointerMove={pointerMove} onPointerUp={pointerUp} onPointerCancel={pointerUp}
          onDragStart={(event) => event.preventDefault()}
          onClickCapture={(event) => {
            if (suppressClick.current && event.detail) event.preventDefault();
            suppressClick.current = false;
          }}
        >
          <ul id="features-cards" ref={list} className={motion} style={{ '--position': shown }}>
            {cards.map(({ text, theme, Art, href }, i) => (
              <li key={theme} style={{ '--i': i, zIndex: cards.length - i }}>
                <a className={`card ${theme}`} href={href} draggable="false" onFocus={(event) => revealFocused(event, i)}>
                  <Art />
                  <p>{text}</p>
                </a>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}
