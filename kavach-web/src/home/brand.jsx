// Shared Kavach brand pieces. Kavach means shield, or armour.

// Solid shield in a 24 x 30 box, the same box as the logo.
export const SHIELD = 'M12 1.5C15.2 3.9 18.6 5 22.5 5V14.5C22.5 21.3 18.3 26.2 12 28.5C5.7 26.2 1.5 21.3 1.5 14.5V5C5.4 5 8.8 3.9 12 1.5Z';
const CUT_TICK = 'M6.6 14.6L8.8 12.4L11.1 14.7L15.6 9.8L17.8 11.9L11.2 19.1Z';

// The mascot's outline in a 100 x 100 box. Give it a stroke in its own fill colour to round the
// corners.
export const GUARD = 'M50 9C61 17 74 21 87 21V48C87 70 72 85 50 92C28 85 13 70 13 48V21C26 21 39 17 50 9Z';

// The Kavach shield, in the current text colour.
export function Shield({ size = 24, ...props }) {
  return (
    <svg width={size * 0.8} height={size} viewBox="0 0 24 30" aria-hidden="true" {...props}>
      <path d={SHIELD + CUT_TICK} fill="currentColor" fillRule="evenodd" />
    </svg>
  );
}

export function Wordmark({ className = '' }) {
  return (
    <span className={`kv-wordmark ${className}`}>
      <Shield size={27} />
      <span>Kavach</span>
    </span>
  );
}

// The guard, Kavach's mascot: a shield with a face that ticks itself, blinks and hops. Sits
// inline in headings and scales with the font size. mood: 'tick' | 'hop' | 'wink'.
export function Guard({ mood = 'tick', className = '' }) {
  return (
    <span className={`kv-guard kv-guard--${mood} ${className}`} aria-hidden="true">
      <svg viewBox="0 0 100 100">
        <g className="kv-guard__body">
          <path d={GUARD} className="kv-guard__box" />
          <g className="kv-guard__face">
            <rect x="31" y="36" width="9" height="19" rx="4.5" />
            <rect x="60" y="36" width="9" height="19" rx="4.5" />
          </g>
          <path d="M30 49.5 44 63 70 35" pathLength="1" className="kv-guard__check" />
        </g>
      </svg>
    </span>
  );
}

export { APP_FILE } from '../../shared/app.js';

export function DownloadIcon(props) {
  return (
    <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true" {...props}>
      <path d="M12 4v11m0 0 4.5-4.5M12 15l-4.5-4.5M5 20h14" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function ArrowUpRight(props) {
  return (
    <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true" {...props}>
      <path d="M18 15V6H9m9 0L6.25 17.75" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}
