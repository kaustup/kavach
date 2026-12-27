import { useEffect, useMemo, useRef, useState } from 'react';
import { APP_FILE, ArrowUpRight, DownloadIcon, Guard } from '../brand.jsx';

const TONGUES = [['English', 'en'], ['Roman Nepali', 'ne-Latn'], ['नेपाली', 'ne']];
// A text is one string for all languages, or one for each.
const read = (text, tongue) => (Array.isArray(text) ? text[tongue] : text);
const WORDS = {
  scamOrReal: ['Scam or real?', 'Scam ki asli?', 'ठगी कि सक्कली?'],
  verdict: [['Scam', 'Scam', 'ठगी'], ['Real', 'Asli', 'सक्कली']],
  truth: [['True', 'Sahi', 'सही'], ['False', 'Galat', 'गलत']],
  right: ['Correct!', 'Sahi!', 'सही!'],
  wrong: ['Not quite', 'Milena', 'मिलेन'],
  next: ['Continue', 'Agadi badha', 'अगाडि बढ्नुहोस्'],
  again: ['Play again', 'Pheri khela', 'फेरि खेल्नुहोस्'],
  onward: ['Next unit', 'Arko unit', 'अर्को एकाइ'],
  unit: ['Unit', 'Unit', 'एकाइ'],
  demo: ['Demo', 'Demo', 'डेमो'],
  pick: ['Choose a unit', 'Unit chhana', 'एकाइ छान्नुहोस्'],
};
const digits = (value, tongue) => (tongue === 2 ? String(value).replace(/\d/g, (d) => '०१२३४५६७८९'[d]) : String(value));

// One drawing for each unit, the same signs as in the app.
const SIGNS = [
  'M8 5v14M16 5v14',
  'M12 15.500a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM11 12.500l8-8M16 7.500l3 3',
  'M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1',
  'M4 7.500h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2h10M15.500 13.500h.1',
  'M12 3.500l8 4.200v8.600l-8 4.200-8-4.200V7.700ZM4 7.700l8 4.300 8-4.300M12 12v8.500',
  'M6.500 3.500h3l1.500 4-2 1.500a11 11 0 0 0 6 6l1.500-2 4 1.500v3a2 2 0 0 1-2.200 2A16 16 0 0 1 4.500 5.700a2 2 0 0 1 2-2.200Z',
  'M6 11h12v9H6ZM8.500 11V8a3.500 3.500 0 0 1 7 0v3',
  'M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6ZM6.500 6.500l3.300 3.300M14.200 14.200l3.300 3.300M17.500 6.500l-3.300 3.300M9.800 14.200l-3.300 3.300',
];
const Sign = ({ d, size = 26 }) => <svg className="sign" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true"><path d={d} /></svg>;
const TICK = 'M5 12.500l4.500 4.500L19 7.500';
const CROSS = 'M6.500 6.500l11 11M17.500 6.500l-11 11';

// The right answer comes first in the lessons, so three options are turned by a different
// amount each time.
function optionsOf(question, turn) {
  if (question.k === 'V' || question.k === 'R') return { list: WORDS.verdict, order: [0, 1], right: question.k === 'V' ? 0 : 1 };
  if (question.k === 'Y' || question.k === 'N') return { list: WORDS.truth, order: [0, 1], right: question.k === 'Y' ? 0 : 1 };
  const list = question.options;
  return { list, order: list.map((_, i) => (i + 1 + (turn * 2 + 1)) % list.length), right: 0 };
}

// The message of a question. After the answer, the words that warn are marked.
function Note({ question, tongue, told }) {
  const parts = read(question.note, tongue).split(/(\[[^\]]*\]|\{[^}]*\})/);
  return (
    <figure>
      <figcaption>{read(question.from, tongue)}<span>{WORDS.demo[tongue]}</span></figcaption>
      <blockquote>
        {parts.map((part, i) => (part[0] === '[' && told ? <mark key={i}>{part.slice(1, -1)}</mark> : part.replace(/[[\]{}]/g, '')))}
      </blockquote>
    </figure>
  );
}

const LENGTH = 6;

// The real lessons of the app, playable here. Nothing is saved or sent.
export default function Learn() {
  const root = useRef(null);
  const go = useRef(null);
  const [units, setUnits] = useState(null);
  const [tongue, setTongue] = useState(0);
  const [unit, setUnit] = useState(0);
  const [turn, setTurn] = useState(0);
  const [chosen, setChosen] = useState(null);
  const [score, setScore] = useState(0);
  const [done, setDone] = useState([]);

  // The lessons are only fetched when somebody comes near them.
  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      import('./questions.json').then((file) => setUnits(file.default));
    }, { rootMargin: '600px' });
    observer.observe(root.current);
    return () => observer.disconnect();
  }, []);

  // Six questions of a unit, spread over all its levels.
  const round = useMemo(() => {
    const all = units?.[unit].questions ?? [];
    return Array.from({ length: Math.min(LENGTH, all.length) }, (_, i) => all[Math.floor((i * all.length) / LENGTH)]);
  }, [units, unit]);
  const question = round[turn];
  const told = chosen !== null;
  const { list, order, right } = question ? optionsOf(question, turn) : { list: [], order: [], right: 0 };
  const say = (text) => read(text, tongue);

  const start = (number) => { setUnit(number); setTurn(0); setChosen(null); setScore(0); };
  const answer = (i) => {
    if (told) return;
    setChosen(i);
    if (i === right) setScore((n) => n + 1);
    requestAnimationFrame(() => go.current?.focus({ preventScroll: true }));
  };
  const next = () => {
    setChosen(null);
    setTurn((n) => n + 1);
    if (turn + 1 === round.length) setDone((all) => [...new Set([...all, unit])]);
  };

  return (
    <section id="learn" aria-labelledby="learn-title" ref={root}>
      <div className="heading">
        <h2 id="learn-title">Learn it in <span className="keep">your <Guard mood="hop" /> language</span></h2>
        <p>Real lessons from the app. Play one now.</p>
      </div>

      <div className="board" lang={TONGUES[tongue][1]}>
        <div className="side">
          <div className="tongues" role="radiogroup" aria-label="Language">
            {TONGUES.map(([name, code], i) => (
              <button key={code} type="button" role="radio" lang={code} aria-checked={tongue === i} onClick={() => setTongue(i)}>{name}</button>
            ))}
          </div>
          <ol className="path" aria-label={WORDS.pick[tongue]}>
            {SIGNS.map((d, i) => (
              <li key={d} style={{ '--x': [0, 1, 0, -1][i % 4] }}>
                <button type="button" className={done.includes(i) ? 'done' : ''} aria-current={unit === i} aria-label={units ? `${WORDS.unit[tongue]} ${digits(i + 1, tongue)}, ${say(units[i].title)}` : undefined} onClick={() => start(i)}>
                  <Sign d={done.includes(i) ? TICK : d} size={30} />
                </button>
              </li>
            ))}
          </ol>
        </div>

        <div className="play">
          {!units && <p className="wait"><Guard mood="hop" /></p>}
          {units && (
            <>
              <div className="top">
                <p>{WORDS.unit[tongue]} {digits(unit + 1, tongue)}<b>{say(units[unit].title)}</b></p>
                <div className="bar" role="progressbar" aria-valuemin={0} aria-valuemax={round.length} aria-valuenow={turn}><span style={{ '--part': (turn + (told ? 1 : 0)) / round.length }} /></div>
              </div>
              {question ? (
                <div className="question" key={`${unit}-${turn}`}>
                  <h3>{say(question.ask ?? WORDS.scamOrReal)}</h3>
                  {question.note && <Note question={question} tongue={tongue} told={told} />}
                  <div className={`options ${order.length === 2 ? 'two' : ''}`}>
                    {order.map((i) => (
                      <button key={i} type="button" aria-disabled={told} onClick={() => answer(i)} className={!told ? '' : i === right ? 'right' : i === chosen ? 'wrong' : 'rest'}>
                        <span className="dot">{told && (i === right || i === chosen) && <Sign d={i === right ? TICK : CROSS} size={20} />}</span>
                        {say(list[i])}
                      </button>
                    ))}
                  </div>
                </div>
              ) : (
                <div className="end" key={`${unit}-end`}>
                  <p className="face"><Guard mood="tick" /></p>
                  <h3>{digits(score, tongue)} / {digits(round.length, tongue)}</h3>
                  <div>
                    <button type="button" className="go" onClick={() => start((unit + 1) % units.length)}>{WORDS.onward[tongue]}<ArrowUpRight /></button>
                    <button type="button" className="quiet" onClick={() => start(unit)}>{WORDS.again[tongue]}</button>
                  </div>
                </div>
              )}
              <div className={`answer ${told ? 'open' : ''} ${chosen === right ? 'good' : 'bad'}`} aria-live="polite">
                {told && (
                  <>
                    <div><strong>{WORDS[chosen === right ? 'right' : 'wrong'][tongue]}</strong><p>{say(question.why)}</p></div>
                    <button type="button" className="go" ref={go} onClick={next}>{WORDS.next[tongue]}</button>
                  </>
                )}
              </div>
            </>
          )}
        </div>
      </div>

      <p className="more"><a href={APP_FILE} download><DownloadIcon />Get all 48 levels in the app</a></p>
    </section>
  );
}
