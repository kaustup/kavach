import { useEffect, useRef, useState } from 'react';
import { CYBER_BUREAU } from '../../../shared/nepal.js';
import { Guard } from '../brand.jsx';
import { MoneyArt, ProofArt, SendArt } from './Art.jsx';

const STEPS = [
  {
    id: 'starter',
    name: 'Stop the money',
    step: '1',
    when: 'right away',
    lead: 'Call your bank or wallet',
    facts: ['Use the number inside its official app', 'Ask them to freeze the account', 'Change your PIN and password'],
    action: 'Check the message',
    href: '/try',
    Art: MoneyArt,
  },
  {
    id: 'pro',
    name: 'Keep the proof',
    step: '2',
    when: 'before you block',
    lead: 'Screenshot everything',
    facts: ['The chat, the number and the link', 'The payment receipt', 'Dates and times, while you remember'],
    action: 'Write it up',
    href: '/dashboard/reports',
    Art: ProofArt,
  },
  {
    id: 'scale',
    name: 'Report it',
    step: '3',
    when: 'the same day',
    lead: 'Tell the Cyber Bureau',
    facts: [`Phone ${CYBER_BUREAU.phones.join(' or ')}`, CYBER_BUREAU.email, 'Or visit your nearest police office'],
    action: 'Open the police form',
    href: CYBER_BUREAU.report,
    Art: SendArt,
  },
];

const PLAY_MS = 2000; // longest artwork animation, delays included
const DRIFT = 149; // how far the heading follows the scroll

function Step({ id, name, step, when, lead, facts, action, href, Art, revealed }) {
  const [playing, setPlaying] = useState(false);
  const play = () => setPlaying(true);

  // Always let the artwork finish, so it never snaps back when the pointer leaves.
  useEffect(() => {
    if (!playing) return;
    const timer = setTimeout(() => setPlaying(false), PLAY_MS);
    return () => clearTimeout(timer);
  }, [playing]);

  // Once on arrival too, which is the only time touch screens would see it.
  useEffect(() => {
    if (!revealed) return;
    const timer = setTimeout(play, 350);
    return () => clearTimeout(timer);
  }, [revealed]);

  return (
    <article className={`card ${id} ${playing ? 'playing' : ''}`} onPointerEnter={play} onFocus={play}>
      <div className="copy">
        <h3>{name}</h3>
        <p className="price">{step}<span> {when}</span></p>
        <p className="credits">{lead}</p>
        <ul>
          {facts.map((fact) => <li key={fact}>{fact}</li>)}
        </ul>
        <a className="go" href={href} {...(href.startsWith('http') && { target: '_blank', rel: 'noreferrer' })}>{action}</a>
      </div>
      <Art />
    </article>
  );
}

export default function Respond() {
  const section = useRef(null);
  const heading = useRef(null);
  const cards = useRef(null);
  const [revealed, setRevealed] = useState(false);

  useEffect(() => {
    const drift = () => {
      const passed = -section.current.getBoundingClientRect().top;
      heading.current.style.setProperty('--drift', `${Math.min(Math.max(passed, 0), DRIFT)}px`);
    };
    drift();
    window.addEventListener('scroll', drift, { passive: true });
    return () => window.removeEventListener('scroll', drift);
  }, []);

  // Deal the cards out once their top edge is well inside the window.
  useEffect(() => {
    const observer = new IntersectionObserver(
      ([entry]) => entry.isIntersecting && setRevealed(true),
      { rootMargin: '0px 0px -38% 0px' },
    );
    observer.observe(cards.current);
    return () => observer.disconnect();
  }, []);

  return (
    <section id="respond" ref={section} aria-labelledby="respond-title">
      <div className="intro">
        <div className="heading" ref={heading}>
          <h2 id="respond-title">
            Already scammed? <span className="keep"><Guard mood="hop" /> Do this</span>
          </h2>
          <p>It happens to careful people too. Being quick matters more than being embarrassed.</p>
        </div>
      </div>
      <div className={`cards ${revealed ? 'revealed' : ''}`} ref={cards} onFocus={() => setRevealed(true)}>
        {STEPS.map((step) => <Step key={step.id} {...step} revealed={revealed} />)}
      </div>
      <p className="note">
        <span>In danger right now? Call 100.</span> <span>Under 18? Call 1098.</span>{' '}
        <span>Violence or harassment? Call 1145.</span>
      </p>
    </section>
  );
}
