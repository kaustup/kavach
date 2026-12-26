import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { GUARD } from '../brand.jsx';

// Repeatable pseudo-random number in 0..1 for a tile position.
const noise = (a, b) => {
  const n = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
  return n - Math.floor(n);
};

/** Shields stacked like armour, in a valley: low under the button, tall at the page edges. */
function layout(width) {
  const small = width < 768;
  const size = small ? 44 : 64;
  const pitch = size + (small ? 6 : 8);
  const half = Math.ceil(width / 2 / pitch);
  const tiles = [];
  for (let i = -half; i < half; i++) {
    const x = (i + 0.5) * pitch;
    const reach = Math.abs(x) / (width / 2);
    let rows = 1 + Math.round(reach ** 2.4 * (small ? 4 : 3) + (noise(i, 9) - 0.5) * 0.9);
    // Beside the headline there is room for the columns to climb higher.
    const clear = Math.abs(x) - 560;
    if (clear > 0) rows = Math.min(7, 2 + Math.round(Math.ceil(clear / pitch) * 1.4));
    rows = Math.max(1, rows);
    for (let row = 0; row < rows; row++) {
      // The stride keeps white tiles apart; the noise stops it reading as a pattern.
      const step = (((i * 2 + row * 3) % 7) + 7) % 7;
      const pick = noise(i, row + 1);
      const tone = step === 0 || (step === 1 && pick < 0.6) ? 'paper' : step === 5 && pick < 0.55 ? 'ink' : 'shade';
      tiles.push({
        id: `${i}:${row}`,
        x,
        y: row * pitch,
        tone,
        rest: noise(row + 3, i) < 0.11 ? 'face' : 'tick',
      });
    }
  }
  return { size, tiles };
}

const still = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Decorative. Ticks itself in a wave on entry; tiles wake under the pointer, and a press sends a new wave. */
export default function ShieldField() {
  const field = useRef(null);
  const started = useRef(false);
  const timers = useRef(new Map());
  const [width, setWidth] = useState(0);
  const { size, tiles } = useMemo(() => layout(width), [width]);

  const later = (tile, state, ms) => {
    clearTimeout(timers.current.get(tile));
    timers.current.set(tile, setTimeout(() => { tile.dataset.state = state; }, ms));
  };
  const wake = (tile) => {
    tile.dataset.state = tile.dataset.rest === 'tick' ? 'face' : 'tick';
    later(tile, tile.dataset.rest, 1100);
  };

  useLayoutEffect(() => {
    const measure = () => setWidth(field.current.clientWidth);
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(field.current);
    return () => observer.disconnect();
  }, []);

  // Tiles added by a resize join in their resting state.
  useLayoutEffect(() => {
    if (!started.current && !still()) return;
    for (const tile of field.current.children) tile.dataset.state ??= tile.dataset.rest;
  }, [tiles]);

  useEffect(() => {
    const pending = timers.current;
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      started.current = true;
      for (const tile of field.current.children) {
        if (tile.dataset.state) continue;
        const { x, y } = tile.dataset;
        later(tile, tile.dataset.rest, 150 + Math.abs(x) * 1.3 + y * 1.6);
      }
    }, { rootMargin: '0px 0px -12% 0px' });
    observer.observe(field.current);
    return () => {
      observer.disconnect();
      pending.forEach(clearTimeout);
      pending.clear();
    };
  }, []);

  const onPointerOver = (event) => {
    const tile = event.target.closest('.tile');
    if (tile?.dataset.state && !still()) wake(tile);
  };
  const onPointerDown = (event) => {
    const origin = event.target.closest('.tile');
    if (!origin || still()) return;
    for (const tile of field.current.children) {
      const far = Math.hypot(tile.dataset.x - origin.dataset.x, tile.dataset.y - origin.dataset.y);
      clearTimeout(timers.current.get(tile));
      timers.current.set(tile, setTimeout(wake, far * 1.1, tile));
    }
  };

  return (
    <div className="field" ref={field} aria-hidden="true" onPointerOver={onPointerOver} onPointerDown={onPointerDown}>
      {width > 0 && tiles.map(({ id, x, y, tone, rest }) => (
        <span
          key={id}
          className={`tile ${tone}`}
          data-x={x}
          data-y={y}
          data-rest={rest}
          style={{ width: size, height: size, bottom: y, left: `calc(50% + ${x - size / 2}px)` }}
        >
          <svg viewBox="0 0 100 100">
            <path d={GUARD} className="box" />
            <path d={GUARD} className="fill" />
            <g className="face">
              <rect x="29" y="35" width="10" height="21" rx="5.5" />
              <rect x="61" y="35" width="10" height="21" rx="5.5" />
            </g>
            <path d="M30 49.5 44 63 70 35" pathLength="1" className="check" />
          </svg>
        </span>
      ))}
    </div>
  );
}
