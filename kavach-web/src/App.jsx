import { useCallback, useEffect, useState } from 'react';
import AuthDialog from './AuthDialog.jsx';
import Dashboard from './dashboard/Dashboard.jsx';
import Home from './home/Home.jsx';
import { api, navigate, usePath } from './lib.js';
import OpenApp from './OpenApp.jsx';
import { forApp, openLink } from './signin.js';

const SECTIONS = ['/features', '/app', '/learn', '/try', '/respond', '/plus', '/privacy'];

export default function App() {
  const path = usePath();
  const [user, setUser] = useState(undefined); // undefined until the server has answered
  const inDashboard = path === '/dashboard' || path.startsWith('/dashboard/');
  const [problem, setProblem] = useState('');
  const [toApp, setToApp] = useState(null);
  const dialog = path === '/signup' ? 'signup' : path === '/login' || (inDashboard && user === null) ? 'login' : null;

  useEffect(() => {
    api('GET', '/auth/me').then((data) => setUser(data.user), () => setUser(null));
  }, []);

  // The link in a sign-in email leads here. Its code works once, so it leaves the address bar right away.
  useEffect(() => {
    const { search } = window.location;
    // Supabase leads to the front page when it does not know the address that was asked for.
    if (path !== '/auth/callback' && !(path === '/' && /[?&]code=/.test(search))) return;
    if (!search) return;
    window.history.replaceState(null, '', path);
    const app = /android/i.test(navigator.userAgent) && forApp(search);
    if (app) { setToApp(app); return; }
    openLink(search).then((who) => { setUser(who); navigate('/dashboard', { replace: true }); }, (failure) => { setProblem(failure.message); navigate('/login', { replace: true }); });
  }, [path]);

  // Links inside the site change the page without reloading it.
  useEffect(() => {
    const onClick = (event) => {
      const link = event.target.closest?.('a[href]');
      if (!link || event.defaultPrevented || event.button || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      if (link.target || link.hasAttribute('download') || link.origin !== window.location.origin || !link.href.startsWith('http')) return;
      event.preventDefault();
      navigate(link.pathname);
    };
    document.addEventListener('click', onClick);
    return () => document.removeEventListener('click', onClick);
  }, []);

  // /try, /privacy and so on are places on the homepage.
  useEffect(() => {
    if (inDashboard || dialog) return undefined;
    const go = (behavior) => {
      if (SECTIONS.includes(path)) document.getElementById(path.slice(1))?.scrollIntoView({ behavior });
      else window.scrollTo({ top: 0, behavior });
    };
    const again = () => go('smooth');
    const timer = setTimeout(() => go(SECTIONS.includes(path) ? 'smooth' : 'instant'), 50);
    window.addEventListener('kavach:again', again);
    return () => {
      clearTimeout(timer);
      window.removeEventListener('kavach:again', again);
    };
  }, [path, inDashboard, dialog]);

  useEffect(() => {
    if ((path === '/login' || path === '/signup') && user) navigate('/dashboard', { replace: true });
  }, [path, user]);

  const close = useCallback(() => navigate('/', { replace: true }), []);
  const signedOut = useCallback(() => {
    setUser(null);
    navigate('/', { replace: true });
  }, []);

  if (inDashboard && user === undefined) return null;
  if (inDashboard && user) return <Dashboard path={path} user={user} setUser={setUser} onSignedOut={signedOut} />;

  const auth = {
    signedIn: Boolean(user),
    login: () => navigate('/login'),
    signup: () => navigate('/signup'),
    dashboard: () => navigate('/dashboard'),
  };
  return (
    <>
      <Home auth={auth} />
      {toApp && <OpenApp link={toApp} onClose={() => { setToApp(null); close(); }} />}
      {dialog && user === null && <AuthDialog key={dialog} mode={dialog} problem={problem} onUser={setUser} onClose={close} />}
    </>
  );
}
