import { GUARD, SHIELD } from '../brand.jsx';
import './art.css';

/* Card artwork. Every drawing shares a 427 x 400 stage pinned to the bottom of its card;
   shapes run past the stage on purpose and are cropped by the card. */

function Stage({ name, align = 'xMidYMax', children }) {
  return (
    <svg className={`art art-${name}`} viewBox="0 0 427 400" preserveAspectRatio={`${align} meet`} aria-hidden="true">
      {children}
    </svg>
  );
}

/** A round vault door that rolls aside to show the guard at home. */
export function Vault() {
  const studs = Array.from({ length: 8 }, (_, i) => {
    const angle = (i * Math.PI) / 4 + Math.PI / 8;
    return <circle key={i} cx={Math.cos(angle) * 146} cy={Math.sin(angle) * 146} r="12" />;
  });
  return (
    <Stage name="vault">
      <clipPath id="privacy-hole"><circle cx="213" cy="248" r="180" /></clipPath>
      <circle cx="213" cy="248" r="212" fill="var(--soft)" />
      <circle cx="213" cy="248" r="180" fill="var(--sky)" />
      <g clipPath="url(#privacy-hole)">
        <g className="resident">
          <path d={GUARD} transform="translate(63 147) scale(2.300)" fill="var(--paper)" stroke="var(--paper)" strokeWidth="9" strokeLinejoin="round" />
          <g className="resident-face" fill="var(--ink)">
            <rect x="136" y="236" width="20" height="42" rx="10" />
            <rect x="200" y="236" width="20" height="42" rx="10" />
          </g>
          <path className="resident-check" d="M132 268 163 298 223 233" pathLength="1" fill="none" stroke="var(--ink)" strokeWidth="23" strokeLinecap="round" strokeLinejoin="round" />
        </g>
      </g>
      <g transform="translate(213 248)">
        <g className="door">
          <circle r="184" fill="var(--ink)" />
          <circle r="108" fill="var(--night-raised)" />
          <g fill="var(--night-raised)">{studs}</g>
          <path d={SHIELD} fill="var(--sky)" transform="scale(5.6) translate(-12 -15)" />
        </g>
      </g>
    </Stage>
  );
}

/** One click, and the key snaps in two. */
export function SnappedKey() {
  return (
    <Stage name="key">
      <circle cx="330" cy="330" r="236" fill="var(--coral-deep)" />
      <g transform="translate(104 302) rotate(-37)">
        <g className="key-tip" fill="var(--paper)">
          <path d="M216 -35H404Q430 -35 430 -9V9Q430 35 404 35H374V76Q374 88 362 88H338Q326 88 326 76V35H310V60Q310 72 298 72H274Q262 72 262 60V35H200L222 10L196 -10Z" />
        </g>
        <g className="key-bow">
          <path d="M-46 -104H46Q104 -104 104 -46V-35H216L196 -10L222 10L200 35H104V46Q104 104 46 104H-46Q-104 104 -104 46V-46Q-104 -104 -46 -104Z" fill="var(--paper)" />
          <path className="key-shield" d={SHIELD} fill="var(--ink)" transform="rotate(37) scale(4.6) translate(-12 -15)" />
        </g>
        <g className="key-burst" fill="none" stroke="var(--ink)" strokeWidth="10" strokeLinecap="round">
          <path d="M206 -66V-98M172 -60L156 -86M240 -60L256 -86" />
        </g>
      </g>
      <g className="pointer">
        <g className="pointer-press" strokeLinejoin="round">
          <path d="M0 0V112L29 87L49 130L75 118L56 77H94Z" fill="var(--paper)" stroke="var(--paper)" strokeWidth="34" />
          <path d="M0 0V112L29 87L49 130L75 118L56 77H94Z" fill="var(--ink)" stroke="var(--ink)" strokeWidth="14" />
        </g>
      </g>
    </Stage>
  );
}

function Fob({ name, label, body, text }) {
  return (
    <g className={`fob fob-${name}`}>
      <path
        fillRule="evenodd"
        fill={body}
        d="M150 -57H580Q620 -57 620 -17V17Q620 57 580 57H150Q110 57 110 17V-17Q110 -57 150 -57ZM150 -20A20 20 0 1 0 150 20A20 20 0 1 0 150 -20Z"
      />
      <path d="M150 0A150 150 0 0 0 134 -67.5" fill="none" stroke="var(--butter-deep)" strokeWidth="18" />
      <text x="194" y="16" fill={text}>{label}</text>
    </g>
  );
}

/** Real and fake addresses on one ring, swinging apart. */
export function Fobs() {
  return (
    <Stage name="fobs" align="xMinYMax">
      <g transform="translate(-62 222)">
        <circle r="150" fill="none" stroke="var(--butter-deep)" strokeWidth="18" />
        <Fob name="live" label="bank.com" body="var(--ink)" text="var(--sky)" />
        <Fob name="test" label="bank.win" body="var(--paper)" text="var(--ink)" />
      </g>
    </Stage>
  );
}

/** The price on the receipt rolls, and still lands on 0. */
export function Receipt() {
  return (
    <Stage name="receipt">
      <clipPath id="privacy-reel"><rect x="206" y="146" width="150" height="172" /></clipPath>
      <g transform="rotate(-5 213 400)">
        <g className="paper-feed">
          <path d="M56 46L75 30L94 46L113 30L132 46L151 30L170 46L189 30L208 46L227 30L246 46L265 30L284 46L303 30L322 46L341 30L360 46V520H56Z" fill="var(--paper)" />
          <g className="receipt-row" fill="var(--ink)">
            <text x="84" y="102">Kavach</text>
            <text x="334" y="102" textAnchor="end">free</text>
          </g>
          <path d="M84 128H334" stroke="var(--ink)" strokeWidth="3" strokeDasharray="3 9" strokeLinecap="round" />
          <rect x="72" y="154" width="136" height="46" rx="23" fill="var(--coral)" />
          <text className="receipt-row" x="140" y="185" textAnchor="middle" fill="var(--ink)">price</text>
          <text className="receipt-row" x="84" y="302" fill="var(--ink)">NPR</text>
          <g clipPath="url(#privacy-reel)">
            <g className="reel" fill="var(--ink)">
              {[0, 4, 2, 0].map((digit, i) => (
                <text key={i} x="277" y={302 + i * 190} textAnchor="middle">{digit}</text>
              ))}
            </g>
          </g>
        </g>
        <rect x="14" y="336" width="399" height="200" rx="40" fill="var(--ink)" />
        <rect x="42" y="356" width="343" height="12" rx="6" fill="var(--night-raised)" />
      </g>
    </Stage>
  );
}
