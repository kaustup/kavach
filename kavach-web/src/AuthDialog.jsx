import { useEffect, useRef, useState } from 'react';
import { Guard } from './home/brand.jsx';
import { Icon } from './dashboard/ui.jsx';
import { api, navigate } from './lib.js';

export default function AuthDialog({ mode, onUser, onClose }) {
  const dialog = useRef(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const joining = mode === 'signup';

  // A native modal keeps focus inside and closes on Escape.
  useEffect(() => {
    const el = dialog.current;
    el.showModal();
    return () => el.close();
  }, []);

  const submit = async (event) => {
    event.preventDefault();
    const { name, email, password } = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError('');
    try {
      const { user } = await api('POST', joining ? '/auth/register' : '/auth/login', { name, email, password });
      onUser(user);
    } catch (problem) {
      setError(problem.message);
      setBusy(false);
    }
  };

  return (
    <dialog
      ref={dialog}
      className="kv-dialog"
      aria-labelledby="auth-title"
      onCancel={(event) => { event.preventDefault(); onClose(); }}
      onPointerDown={(event) => event.target === dialog.current && onClose()}
    >
      <div className="kv-dialog__body">
        <button type="button" className="icon-button kv-dialog__close" aria-label="Close" onClick={onClose}><Icon name="close" /></button>
        <span className="kv-dialog__guard"><Guard mood="hop" /></span>
        <h2 id="auth-title">{joining ? 'Create your account' : 'Welcome back'}</h2>
        <p className="muted">{joining ? 'Free. Only your name, an email and a password.' : 'Log in to see your checks, numbers and reports.'}</p>

        <form onSubmit={submit}>
          {joining && <label>Name<input name="name" autoComplete="name" required maxLength="60" /></label>}
          <label>Email<input name="email" type="email" autoComplete="email" required maxLength="254" /></label>
          <label>
            Password
            <input name="password" type="password" autoComplete={joining ? 'new-password' : 'current-password'} required minLength={joining ? 10 : undefined} maxLength="200" />
            {joining && <small>At least 10 characters. A few random words work well.</small>}
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" className="button wide" disabled={busy}>{joining ? 'Create account' : 'Log in'}</button>
        </form>
        <p className="kv-dialog__switch">
          {joining ? 'Already have an account?' : 'New to Kavach?'}{' '}
          <button type="button" className="text-button" onClick={() => navigate(joining ? '/login' : '/signup', { replace: true })}>
            {joining ? 'Log in' : 'Create an account'}
          </button>
        </p>
      </div>
    </dialog>
  );
}
