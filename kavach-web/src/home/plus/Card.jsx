import { useMemo } from 'react';
import { Shield } from '../brand.jsx';

const WIDE = 46;
const TALL = 28;
const STEP = 14; // One diamond and the next.

// Dhaka cloth: stepped diamonds, thread by thread. The ring a thread lies on gives its colour.
function threads() {
  const all = [];
  for (let y = 0; y < TALL; y += 1) {
    for (let x = 0; x < WIDE; x += 1) {
      const ring = Math.abs((x % STEP) - STEP / 2) + Math.abs(((y + STEP / 2) % STEP) - STEP / 2);
      const colour = ['paper', null, 'sky', 'sky', null, 'coral', null, 'deep', 'deep', null, 'butter', null, null, 'paper', 'paper'][ring];
      if (colour) all.push({ x, y, colour });
    }
  }
  return all;
}

export default function Card({ plan, member }) {
  const cloth = useMemo(threads, []);
  return (
    <div className="plus-card" key={plan}>
      <svg className="plus-card__cloth" viewBox={`0 0 ${WIDE} ${TALL}`} preserveAspectRatio="xMaxYMid slice" aria-hidden="true">
        {Array.from({ length: TALL }, (_, row) => (
          <g key={row} style={{ '--row': row }} className={row % 2 ? 'left' : ''}>
            {cloth.filter((t) => t.y === row).map((t) => <rect key={t.x} x={t.x} y={t.y} width=".88" height=".88" className={t.colour} />)}
          </g>
        ))}
      </svg>
      <div className="plus-card__text">
        <span className="plus-card__brand"><Shield size={26} /> Kavach</span>
        <strong>{plan}</strong>
        <span>{member ? member : 'Demo card'}</span>
      </div>
    </div>
  );
}
