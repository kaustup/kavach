import { useEffect, useMemo, useRef, useState } from 'react';
import { peopleFor } from '../../../shared/reports.js';
import { MAX_LENGTH, scan, withPeople } from '../../../shared/scan.js';
import { api } from '../../lib.js';
import Warn from '../../Warn.jsx';
import { Guard } from '../brand.jsx';
import { SAMPLES } from './samples.js';
import Stage from './Stage.jsx';

/** The live checker. It runs in the browser, so nothing typed here is sent anywhere.
    The list of reported scams is fetched as a whole and compared here too. */
export default function Try({ auth }) {
  const stage = useRef(null);
  const [text, setText] = useState(SAMPLES[0].text);
  const [checked, setChecked] = useState(SAMPLES[0].text);
  const [run, setRun] = useState(0); // each new run replays the drawing; 0 is the finished picture
  const [list, setList] = useState(null); // null while sharing is not available
  const [people, setPeople] = useState({ of: '', count: 0 });
  const plain = useMemo(() => scan(checked), [checked]);
  const result = people.of === checked ? withPeople(plain, people.count) : plain;

  // Without the list the checker still works, it just knows nothing about reports.
  useEffect(() => { api('GET', '/confirmed').then((answer) => setList(answer.list), () => {}); }, []);
  useEffect(() => {
    let current = true;
    peopleFor(plain.subjects, list ?? {}).then((count) => current && setPeople({ of: checked, count }), () => {});
    return () => { current = false; };
  }, [plain, list, checked]);

  const check = (value) => {
    if (!value.trim()) return;
    setChecked(value);
    setRun((n) => n + 1);
  };

  // Play once when the artwork first scrolls into view.
  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      setRun((n) => n || 1);
    }, { threshold: 0.3 });
    observer.observe(stage.current);
    return () => observer.disconnect();
  }, []);

  return (
    <section id="try" aria-labelledby="try-title">
      <div className="heading">
        <h2 id="try-title">
          Paste it here,<br /> <span className="keep">get a <Guard mood="wink" /> verdict</span>
        </h2>
        <p>Links, SMS and chat messages, in English or Nepali. Nothing you paste here leaves your browser. If you report a link, only a scrambled code of it is sent.</p>
      </div>

      <div className="panel">
        <form className="request" onSubmit={(event) => { event.preventDefault(); check(text); }}>
          <div className="samples" role="group" aria-label="Try an example">
            {SAMPLES.map((sample) => (
              <button key={sample.id} type="button" aria-pressed={text === sample.text} onClick={() => { setText(sample.text); check(sample.text); }}>
                {sample.label}
              </button>
            ))}
          </div>
          <label htmlFor="try-text">Link or message</label>
          <textarea
            id="try-text"
            value={text}
            maxLength={MAX_LENGTH}
            spellCheck="false"
            placeholder="Paste the message you got"
            onChange={(event) => setText(event.target.value)}
          />
          <div className="key">
            <p>{auth.signedIn ? 'Checks you run in the dashboard are saved to your history.' : 'With an account you can also check phone numbers and write up a report.'}</p>
            <button type="submit" disabled={!text.trim()}>Check it</button>
          </div>
        </form>

        <div className={`stage ${result.verdict}`} ref={stage}>
          <Stage key={run} playing={run > 0} text={checked} verdict={result.verdict} />
        </div>

        <div className="response" aria-live="polite">
          <h3>{result.headline}</h3>
          <ul key={run} className={run > 0 ? 'playing' : ''}>
            {result.reasons.slice(0, 3).map((reason, i) => (
              <li key={reason.title} style={{ '--i': i }}><b>{reason.title}</b><span>{reason.detail}</span></li>
            ))}
            {!result.reasons.length && result.advice.map((line, i) => <li key={line} style={{ '--i': i }}><span>{line}</span></li>)}
          </ul>
          {result.reasons.length > 0 && <p>{result.advice[0]}</p>}
          {list && <Warn key={checked} subjects={result.subjects} />}
        </div>
      </div>
    </section>
  );
}
