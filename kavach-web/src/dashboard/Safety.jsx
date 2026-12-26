import { useState } from 'react';
import { SAFETY_ITEMS } from '../../shared/content.js';
import { SafetyArt } from '../home/features/art.jsx';
import { timesLeaked } from '../lib.js';
import { Banner, useAction, Verdict } from './ui.jsx';

export default function Safety({ data, patch, call }) {
  const [password, setPassword] = useState('');
  const [leaks, setLeaks] = useState(null);
  const leak = useAction();
  const list = useAction();
  const done = SAFETY_ITEMS.filter((item) => data.safety[item.id]).length;

  const toggle = (id, value) => list.run(async () => {
    const { safety } = await call('PUT', '/safety', { id, done: value });
    patch(() => ({ safety }));
  });

  return (
    <>
      <Banner title="Safety check" intro="Eight habits that make you a hard target." tone="forest" Art={SafetyArt} center={390} top={216} />
      <div className="grid two">
        <section className="panel">
          <div className="row"><h2>My habits</h2><span className="chip">{done} of {SAFETY_ITEMS.length}</span></div>
          {list.error && <p className="error" role="alert">{list.error}</p>}
          <ul className="habits">
            {SAFETY_ITEMS.map(({ id, title, help }) => (
              <li key={id}>
                <label>
                  <input type="checkbox" checked={Boolean(data.safety[id])} disabled={list.busy} onChange={(event) => toggle(id, event.target.checked)} />
                  <span><b>{title}</b><small>{help}</small></span>
                </label>
              </li>
            ))}
          </ul>
        </section>

        <form className="panel" onSubmit={(event) => { event.preventDefault(); leak.run(async () => setLeaks(await timesLeaked(password))); }}>
          <h2>Has my password leaked?</h2>
          <p className="muted">The password stays in this browser. Kavach turns it into a scrambled code and sends only the first 5 characters of that code to Have I Been Pwned, a public list of leaked passwords.</p>
          <label className="stack">
            Password to check
            <input type="password" autoComplete="off" value={password} maxLength="200" onChange={(event) => { setPassword(event.target.value); setLeaks(null); }} />
          </label>
          {leak.error && <p className="error" role="alert">{leak.error}</p>}
          <button type="submit" className="button" disabled={leak.busy || !password}>Check it</button>
          <div aria-live="polite">
            {leaks !== null && (
              <div className={`answer ${leaks ? 'danger' : 'clear'}`}>
                <Verdict verdict={leaks ? 'danger' : 'clear'} size={56} />
                <p>
                  <b>{leaks ? `Leaked ${leaks.toLocaleString('en-IN')} ${leaks === 1 ? 'time' : 'times'}` : 'Not in any known leak'}</b>
                  {leaks ? 'Stop using it everywhere, starting with your email.' : 'Good. Still use it in one place only.'}
                </p>
              </div>
            )}
          </div>
        </form>
      </div>
    </>
  );
}
