import { useEffect, useRef } from 'react';
import { drawScene } from './scene.js';

const COLORS = ['night', 'sky', 'paper', 'paperBack', 'green', 'greenBack', 'leaf', 'butter', 'butterBack', 'coral', 'coralBack', 'slate', 'grey', 'greyDeep', 'skySoft', 'pine', 'pineSoft'];

function readPalette(el) {
  const style = getComputedStyle(el);
  const c = Object.fromEntries(COLORS.map((name) => [name, style.getPropertyValue(`--${name.replace(/[A-Z]/g, (l) => `-${l.toLowerCase()}`)}`).trim()]));
  return {
    ...c,
    waiting: { body: c.grey, ink: c.slate, mid: c.greyDeep },
    onSky: { body: c.pine, ink: c.sky, mid: c.pineSoft },
    onLeaf: { body: c.sky, ink: c.night, mid: c.skySoft },
  };
}

/** Plays the ribbon scene. `rush` is a ref: while true, the items travel faster. */
export default function Ribbons({ rush }) {
  const canvas = useRef(null);

  useEffect(() => {
    const el = canvas.current;
    const ctx = el.getContext('2d', { alpha: false });
    const palette = readPalette(el);
    const still = matchMedia('(prefers-reduced-motion: reduce)');
    let width = 0, height = 0, frame = 0, last = 0, visible = true;
    let time = 0, flow = 0.02, speed = 1;

    const paint = () => {
      if (!width || !height) return;
      if (still.matches) drawScene(ctx, width, height, palette, 3, 0.02, 9);
      else drawScene(ctx, width, height, palette, time, flow, time);
    };
    const tick = (now) => {
      const dt = Math.min(0.05, (now - last) / 1000);
      last = now;
      speed += ((rush.current ? 3.4 : 1) - speed) * Math.min(1, dt * 4);
      time += dt;
      flow += (dt * speed) / 36;
      paint();
      frame = requestAnimationFrame(tick);
    };
    const sync = () => {
      cancelAnimationFrame(frame);
      if (still.matches) paint();
      else if (visible && !document.hidden) {
        last = performance.now();
        frame = requestAnimationFrame(tick);
      }
    };

    const resize = new ResizeObserver(() => {
      const ratio = Math.min(2, Math.max(1.5, devicePixelRatio || 1));
      width = el.clientWidth;
      height = el.clientHeight;
      el.width = Math.round(width * ratio);
      el.height = Math.round(height * ratio);
      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
      paint();
    });
    const seen = new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; sync(); });
    resize.observe(el);
    seen.observe(el);
    document.addEventListener('visibilitychange', sync);
    still.addEventListener('change', sync);
    document.fonts?.ready.then(() => still.matches && paint());
    return () => {
      cancelAnimationFrame(frame);
      resize.disconnect();
      seen.disconnect();
      document.removeEventListener('visibilitychange', sync);
      still.removeEventListener('change', sync);
    };
  }, [rush]);

  return <canvas className="ribbons" ref={canvas} aria-hidden="true" />;
}
