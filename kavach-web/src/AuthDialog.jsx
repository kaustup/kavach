import { useEffect, useRef, useState } from 'react';
import { Guard } from './home/brand.jsx';
import { Icon } from './dashboard/ui.jsx';
import { api, navigate } from './lib.js';
import { enterCode, goGoogle, sendLink } from './signin.js';

const GoogleMark = () => (
  <svg viewBox="0 0 48 48" width="20" height="20" aria-hidden="true">
    <path fill="#4285F4" d="M45.1 24.5c0-1.6-.1-3.100-.4-4.500H24v8.500h11.800a10 10 0 0 1-4.400 6.600v5.500h7.100c4.200-3.800 6.600-9.500 6.600-16.100Z" />
    <path fill="#34A853" d="M24 46c5.900 0 10.900-2 14.500-5.400l-7.100-5.500c-2 1.300-4.500 2.100-7.400 2.100-5.700 0-10.500-3.900-12.300-9H4.300v5.700A22 22 0 0 0 24 46Z" />
    <path fill="#FBBC05" d="M11.700 28.200a13 13 0 0 1 0-8.400v-5.700H4.300a22 22 0 0 0 0 19.800Z" />
    <path fill="#EA4335" d="M24 10.800c3.200 0 6.100 1.100 8.400 3.300l6.300-6.300A22 22 0 0 0 4.300 14.100l7.400 5.700c1.800-5.200 6.600-9 12.300-9Z" />
  </svg>
);

export default function AuthDialog({ mode, onUser, onClose, problem = '' }) {
  const dialog = useRef(null);
  const [error, setError] = useState(problem);
  const [way, setWay] = useState('password'); // or 'email', and then 'code'
  const [address, setAddress] = useState('');
  const [busy, setBusy] = useState(false);
  const joining = mode === 'signup';

  // A native modal keeps focus inside and closes on Escape.
  useEffect(() => {
    const el = dialog.current;
    el.showModal();
    return () => el.close();
  }, []);

  const byGoogle = async () => {
    setBusy(true);
    setError('');
    try { await goGoogle(); } catch (failure) { setError(failure.message); setBusy(false); }
  };

  const byEmail = async (event) => {
    event.preventDefault();
    const { email, code } = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError('');
    try {
      if (way === 'email') {
        await sendLink(email.trim());
        setAddress(email.trim());
        setWay('code');
      } else {
        onUser(await enterCode(address, code.replace(/\s/g, '')));
        return;
      }
    } catch (failure) {
      setError(failure.message);
    }
    setBusy(false);
  };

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

        {way !== 'code' && <button type="button" className="button quiet wide google" disabled={busy} onClick={byGoogle}><GoogleMark /> Continue with Google</button>}

        {way !== 'password' && (
          <form onSubmit={byEmail} key={way}>
            {way === 'email' && <label>Email<input name="email" type="email" autoComplete="email" required maxLength="254" autoFocus /></label>}
            {way === 'code' && (
              <label>
                Code from the email
                <input name="code" inputMode="numeric" autoComplete="one-time-code" required pattern="[0-9 ]{6,12}" maxLength="12" autoFocus />
                <small>Sent to {address}. You can also open its link in this browser. Never tell anyone the code.</small>
              </label>
            )}
            {error && <p className="error" role="alert">{error}</p>}
            <button type="submit" className="button wide" disabled={busy}>{way === 'email' ? 'Email me a link' : 'Log in'}</button>
            <button type="button" className="text-button" onClick={() => { setWay('password'); setError(''); setBusy(false); }}>Use a password</button>
          </form>
        )}

        {way === 'password' && <form onSubmit={submit}>
          {joining && <label>Name<input name="name" autoComplete="name" required maxLength="60" /></label>}
          <label>Email<input name="email" type="email" autoComplete="email" required maxLength="254" /></label>
          <label>
            Password
            <input name="password" type="password" autoComplete={joining ? 'new-password' : 'current-password'} required minLength={joining ? 10 : undefined} maxLength="200" />
            {joining && <small>At least 10 characters. A few random words work well.</small>}
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" className="button wide" disabled={busy}>{joining ? 'Create account' : 'Log in'}</button>
          <button type="button" className="button quiet wide" onClick={() => { setWay('email'); setError(''); }}>Email me a link instead</button>
        </form>}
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
