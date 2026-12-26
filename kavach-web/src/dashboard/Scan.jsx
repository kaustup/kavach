import { useEffect, useRef, useState } from 'react';
import { MAX_LENGTH } from '../../shared/scan.js';
import { ScanArt } from '../home/features/art.jsx';
import { ago } from '../lib.js';
import Warn from '../Warn.jsx';
import { Banner, ConfirmButton, Icon, useAction, Verdict, VERDICT_NAMES } from './ui.jsx';

export default function Scan({ user, data, patch, call, draft, setDraft }) {
  const [result, setResult] = useState(null);
  const { busy, error, run } = useAction();
  const history = useAction();
  const arrived = useRef(false);

  const check = (text) => run(async () => {
    const answer = await call('POST', '/checks', { text });
    setResult(answer.result);
    if (answer.check) patch((old) => ({ checks: [answer.check, ...old.checks].slice(0, 200) }));
  });

  // A message typed on the overview is checked on arrival.
  useEffect(() => {
    if (arrived.current || !draft.trim()) return;
    arrived.current = true;
    check(draft);
  });

  const remove = (id) => history.run(async () => {
    await call('DELETE', `/checks/${id}`);
    patch((old) => ({ checks: old.checks.filter((row) => row.id !== id) }));
  });
  const clear = () => history.run(async () => {
    await call('DELETE', '/checks');
    patch(() => ({ checks: [] }));
  });

  return (
    <>
      <Banner title="Scam check" intro="Paste a link, SMS or chat message, in English or Nepali." tone="sky" Art={ScanArt} center={345} top={176} />
      <div className="grid two">
        <form className="panel" onSubmit={(event) => { event.preventDefault(); arrived.current = true; check(draft); }}>
          <label className="stack">
            Link or message
            <textarea rows="8" value={draft} maxLength={MAX_LENGTH} spellCheck="false" onChange={(event) => { arrived.current = true; setDraft(event.target.value); }} />
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" className="button" disabled={busy || !draft.trim()}>Check it</button>
        </form>

        <section className={`panel result ${result ? result.verdict : 'mist'}`} aria-live="polite">
          {result ? (
            <>
              <div className="result__head"><Verdict verdict={result.verdict} size={64} /><h2>{result.headline}</h2></div>
              {result.officialLink && <p>The link goes to the real {result.officialLink} address.</p>}
              {result.reasons.length > 0 && (
                <ul className="reasons">{result.reasons.map((reason) => <li key={reason.title}><b>{reason.title}</b><span>{reason.detail}</span></li>)}</ul>
              )}
              <h3>What to do</h3>
              <ul className="dots">{result.advice.map((line) => <li key={line}>{line}</li>)}</ul>
              <Warn key={result.subjects.map((s) => s.value).join()} subjects={result.subjects} />
            </>
          ) : <p className="big">The verdict and the reasons for it show up here.</p>}
        </section>
      </div>

      <section className="panel">
        <div className="row">
          <h2>History</h2>
          {data.checks.length > 0 && <ConfirmButton confirm="Delete all checks?" onConfirm={clear}>Clear history</ConfirmButton>}
        </div>
        {history.error && <p className="error" role="alert">{history.error}</p>}
        {data.checks.length ? (
          <ul className="list">
            {data.checks.map((row) => (
              <li key={row.id}>
                <Verdict verdict={row.verdict} />
                <div className="list__main"><b>{row.text}</b><span>{VERDICT_NAMES[row.verdict]} · {ago(row.createdAt)}</span></div>
                <button type="button" className="icon-button" aria-label={`Delete check: ${row.text.slice(0, 40)}`} onClick={() => remove(row.id)}><Icon name="trash" /></button>
              </li>
            ))}
          </ul>
        ) : <p className="muted">{user.keepHistory ? 'Messages you check are kept here, for you only.' : 'History is off, so nothing is saved. You can switch it on in Settings.'}</p>}
      </section>
    </>
  );
}
