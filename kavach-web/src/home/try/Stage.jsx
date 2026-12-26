import { GUARD } from '../brand.jsx';

const WORDS = { danger: 'scam', careful: 'careful', clear: 'no signs' };
const MARKS = { danger: 'M247 139 313 205M313 139 247 205', careful: 'M280 132V178M280 208V209', clear: 'M233 175 267 208 329 139' };

/** A message slides into the guard, and a verdict comes out. */
export default function Stage({ playing, text, verdict }) {
  const preview = [...text.replace(/\s+/g, ' ')].slice(0, 13).join('');
  return (
    <svg className={`art ${playing ? 'playing' : ''}`} viewBox="0 0 560 320" aria-hidden="true">
      <circle className="ground" cx="280" cy="640" r="430" />

      <g className="lean-in">
        <g className="message">
          <rect x="-60" y="64" width="310" height="132" rx="28" />
          <text x="26" y="112" className="name">message</text>
          <text x="26" y="156" className="value">{preview}…</text>
        </g>
      </g>

      <g className="lean-out">
        <g className="result">
          <path d="M338 128h254a28 28 0 0 1 28 28v76a28 28 0 0 1-28 28H338a28 28 0 0 1-28-28v-76a28 28 0 0 1 28-28z" />
          <text x="400" y="176" className="name">verdict</text>
          <text x="400" y="218" className="value">{WORDS[verdict]}</text>
        </g>
      </g>

      <g className="guard">
        <path d={GUARD} transform="translate(162 54) scale(2.360)" className="body" />
        <g className="eyes">
          <rect x="237" y="146" width="20" height="43" rx="10" />
          <rect x="303" y="146" width="20" height="43" rx="10" />
        </g>
        <path d={MARKS[verdict]} pathLength="1" className="mark" />
      </g>
    </svg>
  );
}
