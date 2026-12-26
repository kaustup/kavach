import { useEffect, useState } from 'react';

const ICONS = {
  home: 'M4 11.200 12 4.500l8 6.700V18a2 2 0 0 1-2 2h-3.500v-5h-5v5H6a2 2 0 0 1-2-2Z',
  scan: 'M7 5h10a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-4l-4.500 3.500V17H7a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3ZM9 11l2.200 2.200L15 9.300',
  phone: 'M9 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM11 18h2',
  report: 'M7 3.500h7L18.500 8v10.500a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2ZM9 12h6M9 16h4',
  safety: 'M12 3.500c2.500 1.900 5 2.700 8 2.700V12c0 4.700-3 7.600-8 9-5-1.400-8-4.300-8-9V6.200c3 0 5.500-.8 8-2.700ZM8.700 12l2.300 2.300 4.300-4.600',
  settings: 'M4 8h9M17 8h3M4 16h3M11 16h9M15 5.800a2.200 2.200 0 1 1 0 4.400 2.200 2.200 0 0 1 0-4.400ZM9 13.800a2.200 2.200 0 1 1 0 4.400 2.200 2.200 0 0 1 0-4.400Z',
  close: 'M6.500 6.500l11 11M17.500 6.500l-11 11',
  trash: 'M5 7h14M10 7V4.500h4V7M7 7l.8 12.500h8.400L17 7M10.300 11v5M13.700 11v5',
  copy: 'M9 9h10v10H9ZM15 9V5H5v10h4',
  check: 'M5 12.500l4.500 4.500L19 7.500',
  out: 'M15 18V6H9m9 0L6.250 17.750',
};

export function Icon({ name, size = 20 }) {
  return (
    <svg className="icon" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <path d={name === 'out' ? 'M18 15V6H9m9 0L6.250 17.750' : ICONS[name]} />
    </svg>
  );
}

/** The coloured header of a dashboard page. Its drawing plays once on arrival, then on hover. */
export function Banner({ title, intro, tone, Art, frame = 'kv-scene', center, top }) {
  const [playing, setPlaying] = useState(false);
  useEffect(() => {
    const start = setTimeout(() => setPlaying(true), 450);
    // The drawings loop every 6 seconds, so this stops on the frame it started from.
    const stop = setTimeout(() => setPlaying(false), 6450);
    return () => {
      clearTimeout(start);
      clearTimeout(stop);
    };
  }, []);
  return (
    <header className={`card panel ${tone} banner ${playing ? 'play' : ''}`}>
      <div className="banner__text">
        <h1>{title}</h1>
        <p>{intro}</p>
      </div>
      <div className="banner__art" aria-hidden="true">
        <div className={frame} style={{ '--center': `${center}px`, '--top': `${top}px` }}><Art /></div>
      </div>
    </header>
  );
}

const FACES = {
  clear: 'M28 50 44 66 73 34',
  careful: 'M50 26V54M50 73V74',
  danger: 'M32 32 68 68M68 32 32 68',
};

export function Verdict({ verdict, size = 44 }) {
  return (
    <svg className={`verdict ${verdict}`} width={size} height={size} viewBox="0 0 100 100" aria-hidden="true">
      <rect width="100" height="100" rx="32" />
      <path d={FACES[verdict]} />
    </svg>
  );
}

export const VERDICT_NAMES = { danger: 'Scam signs', careful: 'Be careful', clear: 'No signs' };

export function CopyButton({ text, label = 'Copy' }) {
  const [state, setState] = useState('');
  useEffect(() => {
    if (!state) return undefined;
    const timer = setTimeout(() => setState(''), 1800);
    return () => clearTimeout(timer);
  }, [state]);
  const copy = () => navigator.clipboard.writeText(text).then(() => setState('Copied'), () => setState('Select the text to copy it'));
  return <button type="button" className="button quiet" onClick={copy}><Icon name={state === 'Copied' ? 'check' : 'copy'} /><span aria-live="polite">{state || label}</span></button>;
}

/** Asks once more before it does something that cannot be undone. */
export function ConfirmButton({ children, confirm, onConfirm, className = 'button quiet', ...props }) {
  const [asking, setAsking] = useState(false);
  useEffect(() => {
    if (!asking) return undefined;
    const timer = setTimeout(() => setAsking(false), 4000);
    return () => clearTimeout(timer);
  }, [asking]);
  return (
    <button {...props} type="button" className={`${className}${asking ? ' asking' : ''}`} aria-label={asking ? confirm : props['aria-label']} onBlur={() => setAsking(false)} onClick={() => (asking ? (setAsking(false), onConfirm()) : setAsking(true))}>
      {asking ? confirm : children}
    </button>
  );
}

/** Runs an action, keeping track of whether it is busy and what went wrong. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const run = async (action) => {
    setBusy(true);
    setError('');
    try {
      return await action();
    } catch (problem) {
      setError(problem.message);
      return undefined;
    } finally {
      setBusy(false);
    }
  };
  return { busy, error, run, setError };
}
