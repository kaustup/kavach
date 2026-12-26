import { useState } from 'react';
import { CATEGORIES } from '../../shared/phone.js';
import { CallArt } from '../home/features/art.jsx';
import { numberSubject } from '../../shared/reports.js';
import { ago, sendReports } from '../lib.js';
import { Banner, Icon, useAction, Verdict } from './ui.jsx';

const labelFor = (id) => CATEGORIES.find((c) => c.id === id)?.label;

export default function Numbers({ data, patch, call }) {
  const [input, setInput] = useState('');
  const [number, setNumber] = useState(null);
  const [category, setCategory] = useState('');
  const { busy, error, run } = useAction();
  const list = useAction();

  const look = (event) => {
    event.preventDefault();
    run(async () => {
      setNumber((await call('POST', '/numbers/check', { number: input })).number);
      setCategory('');
    });
  };
  const report = (event) => {
    event.preventDefault();
    run(async () => {
      const answer = (await call('POST', '/numbers/report', { number: number.key, category })).number;
      setNumber(answer);
      // It is saved here either way, so a problem with the shared list must not look like a failed report.
      if (answer.canShare) await sendReports([numberSubject(answer)]).catch((problem) => { throw new Error(`Saved on this site, but not shared with the app. ${problem.message}`); });
    });
  };
  const unreport = () => run(async () => setNumber((await call('POST', '/numbers/unreport', { number: number.key })).number));
  const block = () => run(async () => {
    const top = Object.entries(number.categories).sort((a, b) => b[1] - a[1])[0]?.[0];
    const { blocked } = await call('POST', '/blocked', { number: number.key, label: labelFor(top) ?? '' });
    patch((old) => ({ blocked: [blocked, ...old.blocked] }));
    setNumber((old) => ({ ...old, blocked: true }));
  });
  const unblock = (row) => list.run(async () => {
    await call('DELETE', `/blocked/${row.id}`);
    patch((old) => ({ blocked: old.blocked.filter((r) => r.id !== row.id) }));
    setNumber((old) => (old?.key === row.key ? { ...old, blocked: false } : old));
  });

  return (
    <>
      <Banner title="Numbers" intro="See if other people reported a caller, and warn the next person." tone="night" Art={CallArt} center={400} top={196} />
      <div className="grid two">
        <form className="panel" onSubmit={look}>
          <label className="stack">
            Phone number
            <input className="large" type="tel" inputMode="tel" autoComplete="off" value={input} maxLength="30" placeholder="98XXXXXXXX" onChange={(event) => setInput(event.target.value)} />
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" className="button" disabled={busy || !input.trim()}>Look it up</button>
        </form>

        <section className={`panel result ${number ? number.verdict : 'mist'}`} aria-live="polite">
          {number ? (
            <>
              <div className="result__head"><Verdict verdict={number.verdict} size={64} /><h2>{number.headline}</h2></div>
              <p><b className="phone">{number.display}</b></p>
              <p>{number.detail}</p>
              {number.reports > 0 && (
                <p className="chips">{Object.entries(number.categories).map(([id, count]) => <span key={id} className="chip">{labelFor(id)} × {count}</span>)}</p>
              )}
              <div className="actions">
                <button type="button" className="button" disabled={busy || number.blocked} onClick={block}>{number.blocked ? 'On your list' : 'Add to my list'}</button>
                {number.reportedByMe && <button type="button" className="button quiet" disabled={busy} onClick={unreport}>Take back my report</button>}
              </div>
              {!number.reportedByMe && number.type !== 'short' && (
                <form className="inline-form" onSubmit={report}>
                  <label className="stack">
                    Did they try something?
                    <select required value={category} onChange={(event) => setCategory(event.target.value)}>
                      <option value="" disabled>Choose what happened</option>
                      {CATEGORIES.map(({ id, label }) => <option key={id} value={id}>{label}</option>)}
                    </select>
                  </label>
                  <button type="submit" className="button" disabled={busy || !category}>Report it</button>
                  {number.canShare && <p className="muted">This also counts in the Kavach app. Only a scrambled code of the number is sent there, never your name, and that part cannot be taken back.</p>}
                </form>
              )}
            </>
          ) : <p className="big">Look up a number to see its reports. Your name is never shown to anyone.</p>}
        </section>
      </div>

      <section className="panel">
        <h2>My block list</h2>
        <p className="muted">A website cannot block calls. To stop these, open each number in your phone’s call log and choose Block.</p>
        {list.error && <p className="error" role="alert">{list.error}</p>}
        {data.blocked.length > 0 && (
          <ul className="list">
            {data.blocked.map((row) => (
              <li key={row.id}>
                <div className="list__main"><b className="phone">{row.display}</b><span>{row.label ? `${row.label} · ` : ''}Added {ago(row.createdAt).toLowerCase()}</span></div>
                <button type="button" className="icon-button" aria-label={`Remove ${row.display}`} onClick={() => unblock(row)}><Icon name="trash" /></button>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
