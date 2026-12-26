import { useState } from 'react';
import { complaintText, INCIDENT_TYPES } from '../../shared/content.js';
import { CYBER_BUREAU, HELPLINES } from '../../shared/nepal.js';
import { ReportArt } from '../home/features/art.jsx';
import { ago } from '../lib.js';
import { Banner, ConfirmButton, CopyButton, Icon, useAction } from './ui.jsx';

const STATUS = { draft: 'Not sent yet', sent: 'Marked as sent', closed: 'Closed' };
const labelFor = (id) => INCIDENT_TYPES.find((t) => t.id === id)?.label;

export default function Reports({ user, data, patch, call }) {
  const [openId, setOpenId] = useState(data.incidents[0]?.id ?? null);
  const { busy, error, run } = useAction();
  const saved = useAction();
  const today = new Date().toLocaleDateString('en-CA');

  const submit = (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    run(async () => {
      const { incident } = await call('POST', '/incidents', Object.fromEntries(new FormData(form)));
      patch((old) => ({ incidents: [incident, ...old.incidents] }));
      setOpenId(incident.id);
      form.reset();
    });
  };
  const setStatus = (row, status) => saved.run(async () => {
    const { incident } = await call('PATCH', `/incidents/${row.id}`, { status });
    patch((old) => ({ incidents: old.incidents.map((r) => (r.id === row.id ? incident : r)) }));
  });
  const remove = (row) => saved.run(async () => {
    await call('DELETE', `/incidents/${row.id}`);
    patch((old) => ({ incidents: old.incidents.filter((r) => r.id !== row.id) }));
  });

  return (
    <>
      <Banner title="Reports" intro="Answer a few questions and get a complaint you can send to the Cyber Bureau." tone="coral" Art={ReportArt} center={380} top={196} />
      <div className="grid two">
        <form className="panel" onSubmit={submit}>
          <h2>What happened?</h2>
          <label className="stack">
            Kind of incident
            <select name="type" required defaultValue="">
              <option value="" disabled>Choose one</option>
              {INCIDENT_TYPES.map(({ id, label }) => <option key={id} value={id}>{label}</option>)}
            </select>
          </label>
          <label className="stack">Tell it in order<textarea name="what" rows="6" required minLength="10" maxLength="4000" placeholder="Who contacted you, what they said, and what you did" /></label>
          <div className="pair">
            <label className="stack">Date<input name="when" type="date" max={today} /></label>
            <label className="stack">Money lost, in NPR<input name="amount" type="number" min="0" max="10000000000" step="any" inputMode="decimal" /></label>
          </div>
          <label className="stack">Their number, account or link<input name="contact" maxLength="300" autoComplete="off" /></label>
          <label className="stack">Proof you have kept<input name="evidence" maxLength="1000" autoComplete="off" placeholder="Screenshots, receipt, call log" /></label>
          <p className="muted">Never write your PIN, password or OTP here.</p>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" className="button" disabled={busy}>Write my complaint</button>
        </form>

        <section className="panel night">
          <h2>Where to send it</h2>
          <p>Kavach does not send anything for you. Copy the text into the police form, or email it.</p>
          <div className="actions">
            <a className="button" href={CYBER_BUREAU.report} target="_blank" rel="noreferrer">Open the police form <Icon name="out" /></a>
            <a className="button quiet" href={`mailto:${CYBER_BUREAU.email}`}>Email them</a>
          </div>
          <ul className="contacts">
            {CYBER_BUREAU.phones.map((phone) => <li key={phone}><span>Cyber Bureau</span><a href={`tel:${phone.replace('-', '')}`}>{phone}</a></li>)}
            {HELPLINES.map(({ name, number, note }) => <li key={number}><span>{name}<small>{note}</small></span><a href={`tel:${number}`}>{number}</a></li>)}
          </ul>
        </section>
      </div>

      {(data.incidents.length > 0 || saved.error) && (
        <section className="panel">
          <h2>My reports</h2>
          {saved.error && <p className="error" role="alert">{saved.error}</p>}
          <ul className="list">
            {data.incidents.map((row) => {
              const open = row.id === openId;
              const text = complaintText(row, user);
              return (
                <li key={row.id} className="incident">
                  <button type="button" className="incident__head" aria-expanded={open} onClick={() => setOpenId(open ? null : row.id)}>
                    <span className="list__main"><b>{labelFor(row.type)}</b><span>{row.what}</span></span>
                    <span className={`chip ${row.status}`}>{STATUS[row.status]}</span>
                    <span className="muted when">{ago(row.createdAt)}</span>
                  </button>
                  {open && (
                    <div className="incident__body">
                      <pre tabIndex="0">{text}</pre>
                      <div className="actions">
                        <CopyButton text={text} label="Copy complaint" />
                        <a className="button quiet" download="kavach-complaint.txt" href={`data:text/plain;charset=utf-8,${encodeURIComponent(text)}`} target="_self">Download</a>
                        {row.status === 'draft' && <button type="button" className="button" disabled={saved.busy} onClick={() => setStatus(row, 'sent')}>I sent it</button>}
                        {row.status === 'sent' && <button type="button" className="button" disabled={saved.busy} onClick={() => setStatus(row, 'closed')}>Close it</button>}
                        {row.status === 'closed' && <button type="button" className="button quiet" disabled={saved.busy} onClick={() => setStatus(row, 'draft')}>Reopen</button>}
                        <ConfirmButton confirm="Delete for good?" onConfirm={() => remove(row)}>Delete</ConfirmButton>
                      </div>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      )}
    </>
  );
}
