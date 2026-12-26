import { useEffect, useRef, useState } from 'react';
import { ArrowUpRight, Guard, Shield } from '../brand.jsx';
import { Fobs, Receipt, SnappedKey, Vault } from './art.jsx';

const CARDS = [
  { tone: 'paper', Art: Vault, title: 'Only you can open your history.', note: 'Or switch it off, and nothing is saved.' },
  { tone: 'coral', Art: SnappedKey, title: 'Your passwords stay on your device.', note: 'The leak check sends 5 characters of a scrambled code.' },
  { tone: 'butter', Art: Fobs, title: 'Tell the real site from its fake twin.', note: 'Links are compared with a list of official addresses.' },
  { tone: 'sky', Art: Receipt, title: 'Free, with no ads and no trackers.', note: 'Delete your account and everything goes with it.' },
];

const cardsPerView = () => (window.innerWidth >= 1024 ? 3 : window.innerWidth >= 768 ? 2 : 1);
const clamp = (n, min, max) => Math.max(min, Math.min(max, n));

function Chevron({ left = false }) {
  return (
    <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d={left ? 'M14.5 6L8.5 12L14.5 18' : 'M9.5 6L15.5 12L9.5 18'} stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export default function Security() {
  const [dark, setDark] = useState(false); // heading rises in
  const [spread, setSpread] = useState(false); // stack fans out into the carousel
  const [perView, setPerView] = useState(cardsPerView);
  const [slide, setSlide] = useState(0);
  const [current, setCurrent] = useState(0); // card that holds the tab stop
  const [playing, setPlaying] = useState(-1); // first card in view on touch screens, where nothing hovers
  const root = useRef(null);
  const rail = useRef(null);
  const list = useRef(null);
  const drag = useRef(null);
  const max = CARDS.length - perView;

  useEffect(() => {
    const update = () => {
      const count = cardsPerView();
      setPerView(count);
      setSlide((n) => Math.min(n, CARDS.length - count));
      if (root.current.getBoundingClientRect().top < window.innerHeight * 0.75) setDark(true);
      if (rail.current.getBoundingClientRect().top < window.innerHeight * 0.83) setSpread(true);
    };
    update();
    window.addEventListener('scroll', update, { passive: true });
    window.addEventListener('resize', update);
    return () => {
      window.removeEventListener('scroll', update);
      window.removeEventListener('resize', update);
    };
  }, []);

  useEffect(() => {
    if (!spread || !window.matchMedia('(hover: none)').matches) return undefined;
    const timer = setTimeout(() => setPlaying(slide), 600);
    return () => clearTimeout(timer);
  }, [spread, slide]);

  const goTo = (n) => {
    const next = clamp(n, 0, max);
    setSpread(true);
    setSlide(next);
    setCurrent(next);
  };

  const onKeyDown = (e) => {
    const next = { ArrowRight: current + 1, ArrowLeft: current - 1, Home: 0, End: CARDS.length - 1 }[e.key];
    if (next === undefined) return;
    e.preventDefault();
    const index = clamp(next, 0, CARDS.length - 1);
    goTo(index);
    setCurrent(index);
    list.current.children[index].firstChild.focus({ preventScroll: true });
  };

  const endDrag = () => {
    drag.current = null;
    list.current.classList.remove('dragging');
    list.current.style.removeProperty('--drag');
  };
  const onPointerDown = (e) => {
    if (e.button !== 0) return;
    const [first, second] = list.current.children;
    drag.current = { x: e.clientX, step: second.offsetLeft - first.offsetLeft, moved: false };
  };
  const onPointerMove = (e) => {
    if (!drag.current) return;
    if (!e.buttons) return endDrag();
    const { x, step, moved } = drag.current;
    const dx = e.clientX - x;
    if (!moved && Math.abs(dx) <= 12) return;
    if (!moved) {
      drag.current.moved = true;
      e.currentTarget.setPointerCapture(e.pointerId);
      list.current.classList.add('dragging');
    }
    list.current.style.setProperty('--drag', `${clamp(dx, (slide - max) * step, slide * step)}px`);
  };
  const onPointerUp = (e) => {
    if (!drag.current) return;
    const { x, step, moved } = drag.current;
    const dx = e.clientX - x;
    endDrag();
    if (moved && Math.abs(dx) > 50) goTo(slide - Math.sign(dx) * Math.max(1, Math.round(Math.abs(dx) / step)));
  };

  return (
    <section id="privacy" ref={root} className={`${dark ? 'dark' : ''} ${spread ? 'spread' : ''}`}>
      <div className="heading-area">
        <div className="heading">
          <h2>Your data,<br /><Guard mood="wink" /> your call</h2>
          <a className="more-link" href="/try">Try it now <ArrowUpRight /></a>
        </div>
      </div>

      <div className="carousel" role="group" aria-roledescription="carousel" aria-labelledby="privacy-label">
        <div className="toolbar">
          <div className="label"><Shield size={26} /><h3 id="privacy-label">Our promises</h3></div>
          <div className="controls">
            <button type="button" aria-label="Previous card" disabled={slide === 0} onClick={() => goTo(slide - 1)}><Chevron left /></button>
            <button type="button" aria-label="Next card" disabled={slide === max} onClick={() => goTo(slide + 1)}><Chevron /></button>
          </div>
        </div>
        <div
          className="rail"
          ref={rail}
          onKeyDown={onKeyDown}
          onPointerDown={onPointerDown}
          onPointerMove={onPointerMove}
          onPointerUp={onPointerUp}
          onPointerCancel={endDrag}
        >
          <ul ref={list} style={{ '--slide': slide }}>
            {CARDS.map(({ tone, Art, title, note }, i) => (
              <li key={tone} style={{ '--i': i }}>
                <figure
                  className={`card ${tone} ${playing >= 0 && i >= playing && i < playing + perView ? 'play' : ''}`}
                  tabIndex={i === current ? 0 : -1}
                  onFocus={() => setCurrent(i)}
                >
                  <figcaption>
                    <p className="title">{title}</p>
                    <p className="note">{note}</p>
                  </figcaption>
                  <Art />
                </figure>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}
