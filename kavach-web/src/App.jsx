import { useCallback, useEffect, useState } from 'react';
import AuthDialog from './AuthDialog.jsx';
import Dashboard from './dashboard/Dashboard.jsx';
import Home from './home/Home.jsx';
import { api, navigate, usePath } from './lib.js';

const SECTIONS = ['/features', '/try', '/respond', '/privacy'];

export default function App() {
  const path = usePath();
  const [user, setUser] = useState(undefined); // undefined until the server has answered
  const inDashboard = path === '/dashboard' || path.startsWith('/dashboard/');
  const dialog = path === '/signup' ? 'signup' : path === '/login' || (inDashboard && user === null) ? 'login' : null;

  useEffect(() => {
    api('GET', '/auth/me').then((data) => setUser(data.user), () => setUser(null));
  }, []);

  // Links inside the site change the page without reloading it.
  useEffect(() => {
    const onClick = (event) => {
      const link = event.target.closest?.('a[href]');
      if (!link || event.defaultPrevented || event.button || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      if (link.target || link.origin !== window.location.origin || !link.href.startsWith('http')) return;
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
      {dialog && user === null && <AuthDialog key={dialog} mode={dialog} onUser={setUser} onClose={close} />}
    </>
  );
}
