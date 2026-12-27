import { useState } from 'react';
import { Vault } from '../home/privacy/art.jsx';
import { signOut } from '../signin.js';
import FromApp from './FromApp.jsx';
import { Banner, useAction } from './ui.jsx';

export default function Settings({ user, setUser, call, onSignedOut }) {
  const profile = useAction();
  const secret = useAction();
  const leaving = useAction();
  const [saved, setSaved] = useState('');

  const save = (change, message) => profile.run(async () => {
    setSaved('');
    setUser((await call('PATCH', '/account', change)).user);
    setSaved(message);
  });
  const changePassword = (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    secret.run(async () => {
      setSaved('');
      await call('POST', '/account/password', Object.fromEntries(new FormData(form)));
      form.reset();
      setUser({ ...user, hasPassword: true });
      setSaved('Password changed. Your other devices were logged out.');
    });
  };
  const removeAccount = (event) => {
    event.preventDefault();
    const password = new FormData(event.currentTarget).get('password');
    leaving.run(async () => {
      await call('POST', '/account/delete', { password });
      await signOut();
      onSignedOut();
    });
  };

  return (
    <>
      <Banner title="Settings" intro="Your account, and what Kavach keeps." tone="butter" Art={Vault} frame="kv-stage" center={248} top={36} />
      <p className="saved" role="status">{saved}</p>
      <div className="grid two">
        <section className="panel">
          <h2>Profile</h2>
          <form onSubmit={(event) => { event.preventDefault(); save({ name: new FormData(event.currentTarget).get('name') }, 'Name saved.'); }}>
            <label className="stack">Name<input name="name" defaultValue={user.name} required maxLength="60" autoComplete="name" /></label>
            <p className="muted">Logged in as {user.email}</p>
            <button type="submit" className="button" disabled={profile.busy}>Save name</button>
          </form>
          <ul className="habits">
            <li>
              <label>
                <input type="checkbox" checked={user.keepHistory} disabled={profile.busy} onChange={(event) => save({ keepHistory: event.target.checked }, event.target.checked ? 'History is on.' : 'History is off. New checks are not saved.')} />
                <span><b>Keep a history of my checks</b><small>Switching it off does not delete old checks. You can clear those on the Scam check page.</small></span>
              </label>
            </li>
          </ul>
          {profile.error && <p className="error" role="alert">{profile.error}</p>}
        </section>

        <FromApp />

        <form className="panel" onSubmit={changePassword}>
          <h2>Password</h2>
          <input type="text" name="username" autoComplete="username" value={user.email} readOnly hidden />
          {user.hasPassword && <label className="stack">Current password<input name="current" type="password" autoComplete="current-password" required maxLength="200" /></label>}
          <label className="stack">New password<input name="next" type="password" autoComplete="new-password" required minLength="10" maxLength="200" /><small>At least 10 characters.</small></label>
          {secret.error && <p className="error" role="alert">{secret.error}</p>}
          <button type="submit" className="button" disabled={secret.busy}>{user.hasPassword ? 'Change password' : 'Set a password'}</button>
        </form>

        <form className="panel coral" onSubmit={removeAccount}>
          <h2>Delete my account</h2>
          <p>Your checks, block list, number reports and complaints are deleted with it. This cannot be undone.</p>
          {user.hasPassword
            ? <label className="stack">Your password<input name="password" type="password" autoComplete="current-password" required maxLength="200" /></label>
            : <label className="stack">Type {user.email}<input name="password" type="email" autoComplete="off" required maxLength="254" /></label>}
          {leaving.error && <p className="error" role="alert">{leaving.error}</p>}
          <button type="submit" className="button" disabled={leaving.busy}>Delete everything</button>
        </form>
      </div>
    </>
  );
}
