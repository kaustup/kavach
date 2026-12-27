import { useRef, useState } from 'react';
import { SAFETY_ITEMS } from '../../shared/content.js';
import { MAX_LENGTH } from '../../shared/scan.js';
import Ribbons from '../home/hero/Ribbons.jsx';
import { ago } from '../lib.js';
import { usePlus } from '../plus.js';
import { Verdict, VERDICT_NAMES } from './ui.jsx';

const WALL = 24;

// What this account holds, as a text file. Only real counts, and none of the messages
// themselves.
function saveReport(lines) {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(new Blob([lines.join('\n')], { type: 'text/plain' }));
  link.download = `kavach-report-${new Date().toISOString().slice(0, 10)}.txt`;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}

export default function Overview({ user, data, checkMessage }) {
  const rush = useRef(false);
  const plus = usePlus();
  const [text, setText] = useState('');
  const { checks, blocked, incidents, safety } = data;
  const caught = checks.filter((check) => check.verdict === 'danger').length;
  const done = SAFETY_ITEMS.filter((item) => safety[item.id]).length;
  const next = SAFETY_ITEMS.find((item) => !safety[item.id]);
  const open = incidents.filter((incident) => incident.status === 'draft').length;

  return (
    <>
      <header className="hero-card" onPointerEnter={() => { rush.current = true; }} onPointerLeave={() => { rush.current = false; }}>
        <Ribbons rush={rush} />
        <div>
          <h1>Namaste, {user.name.split(' ')[0]}</h1>
          <form onSubmit={(event) => { event.preventDefault(); if (text.trim()) checkMessage(text); }}>
            <input aria-label="Link or message to check" placeholder="Paste a link or message" value={text} maxLength={MAX_LENGTH} onChange={(event) => setText(event.target.value)} />
            <button type="submit" className="button">Check it</button>
          </form>
        </div>
      </header>

      <div className="grid">
        <section className="panel night span-2">
          <div className="row">
            <h2>Your last checks</h2>
            <a className="button quiet" href="/dashboard/scan">Open history</a>
          </div>
          <div className="wall">
            {checks.slice(0, WALL).map((check, i) => (
              <span key={check.id} title={`${VERDICT_NAMES[check.verdict]}: ${check.text}`} style={{ animationDelay: `${0.2 + i * 0.03}s` }}><Verdict verdict={check.verdict} size="100%" /></span>
            ))}
            {Array.from({ length: Math.max(0, WALL - checks.length) }, (_, i) => <span key={i} className="empty" />)}
          </div>
          <p className="muted">{checks.length ? `${checks.length} checked, ${caught} with scam signs. Last one: ${ago(checks[0].createdAt).toLowerCase()}.` : 'Nothing checked yet. Each check fills one square.'}</p>
          {plus
            ? <button type="button" className="button after" onClick={() => saveReport([
              'Kavach safety report', new Date().toLocaleDateString('en-GB', { dateStyle: 'long' }), '',
              `Messages and links checked: ${checks.length}`, `With scam signs: ${caught}`, `Safety steps done: ${done} of ${SAFETY_ITEMS.length}`,
              `Numbers to block: ${blocked.length}`, `Reports not sent yet: ${open}`, '', 'Counts from this account. No red flags is not a guarantee.', 'Made with the Kavach Plus demo.',
            ])}>Safety report</button>
            : <a className="button quiet after" href="/plus">Report with Plus</a>}
        </section>

        <a className="panel sky link-panel" href="/dashboard/safety">
          <h2>Safety check</h2>
          <p className="figure">{done}<small> of {SAFETY_ITEMS.length}</small></p>
          <div className="meter" aria-hidden="true"><i style={{ width: `${(done / SAFETY_ITEMS.length) * 100}%` }} /></div>
          <p>{next ? `Next: ${next.title.replace(/^My/, 'my').replace(/^I /, 'I ')}` : 'All done. Look again in a month.'}</p>
        </a>
        <a className="panel butter link-panel" href="/dashboard/numbers">
          <h2>Numbers to block</h2>
          <p className="figure">{blocked.length}</p>
          <p>{blocked.length ? 'Kept on your list.' : 'Look up a caller, then add them here.'}</p>
        </a>
        <a className="panel coral link-panel" href="/dashboard/reports">
          <h2>Reports to send</h2>
          <p className="figure">{open}</p>
          <p>{open ? 'Written, but not sent to the police yet.' : 'Nothing is waiting.'}</p>
        </a>
        <section className="panel">
          <h2>Tell your family</h2>
          <p className="big">Nobody from a bank, wallet or the police ever needs your OTP.</p>
        </section>
      </div>
    </>
  );
}
