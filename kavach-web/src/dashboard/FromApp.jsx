import { useEffect, useState } from 'react';
import { forgetFamily, fromApp } from '../signin.js';
import { ConfirmButton, useAction } from './ui.jsx';

const day = (time) => new Date(time).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });

// The family names and phones the Kavach app saved to the same account. Full numbers never
// leave the phone.
export default function FromApp() {
  const [saved, setSaved] = useState(undefined);
  const work = useAction();
  const { run } = work;
  const load = () => run(async () => setSaved(await fromApp()));
  useEffect(() => { load(); }, []); // Once, when the page opens.

  return (
    <section className="panel">
      <h2>From your app</h2>
      {saved === undefined && !work.error && <p className="muted" role="status">Loading</p>}
      {saved === null && <p>Log in with an emailed link, here and in the app. Then your family list and phones show up here.</p>}
      {saved && !saved.ready && <p>Sync is not switched on yet.</p>}
      {saved?.ready && (
        <>
          <h3>Family</h3>
          {saved.family.length === 0 ? <p className="muted">Nobody yet. In the app open Settings, Account and tap Save family.</p> : (
            <ul className="synced">{saved.family.map((one) => <li key={one.slot}><b>{one.name}</b><span>{one.number_hint}{one.is_primary && ', first to call'}</span></li>)}</ul>
          )}
          <h3>Phones</h3>
          {saved.devices.length === 0 ? <p className="muted">No phone yet.</p> : (
            <ul className="synced">{saved.devices.map((one) => <li key={one.id}><b>{one.label}</b><span>Kavach {one.app_version}, last seen {day(one.last_seen)}</span></li>)}</ul>
          )}
          <p className="muted">Full phone numbers stay on the phone.</p>
        </>
      )}
      {work.error && <p className="error" role="alert">{work.error}</p>}
      <div className="synced-buttons">
        {saved?.family.length > 0 && <ConfirmButton confirm="Yes, remove them here" onConfirm={() => run(async () => { await forgetFamily(); setSaved(await fromApp()); })}>Remove family from account</ConfirmButton>}
        {(saved?.ready || work.error) && <button type="button" className="button quiet" onClick={load} disabled={work.busy}>Refresh</button>}
      </div>
    </section>
  );
}
