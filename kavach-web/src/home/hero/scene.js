/* The hero animation: paper ribbons sweeping across the stage, two of them carrying messages,
   links and codes that turn from grey to checked where the ribbon twists over, at the middle of the stage.
   Every other ribbon shows its dark back wherever it passes behind the headline. */

const TAU = Math.PI * 2;
const SAMPLES = 84;

const clamp = (n) => (n < 0 ? 0 : n > 1 ? 1 : n);
const smooth = (n) => { const c = clamp(n); return c * c * (3 - 2 * c); };
const easeOut = (n) => 1 - (1 - clamp(n)) ** 4;
/** Overshoots a little before it settles on 1. */
const pop = (n) => { const c = clamp(n) - 1; return 1 + 2.7 * c ** 3 + 1.7 * c ** 2; };

/* Control points are [x, y, width]: x and y as fractions of the stage, width in design pixels.
   `twists` are the places along the ribbon where it turns over; `colors` has one entry per stretch
   between them, and `layers` says how high each stretch is stacked, which is what weaves them. */
const WIDE = {
  size: [1344, 729],
  item: 0.96,
  ribbons: [
    { pts: [[-0.08, 0.4, 210], [0.12, 0.56, 200], [0.36, 0.34, 190], [0.62, 0.62, 200], [0.86, 0.42, 200], [1.08, 0.62, 230]],
      twists: [0.2, 0.8], colors: ['green', 'greenBack', 'green'], layers: [1, 0, 1], sway: [0.02, 0.09], rate: 0.31, phase: 0.4 },
    { pts: [[-0.06, 1.12, 190], [0.12, 0.88, 170], [0.36, 0.62, 150], [0.62, 0.4, 150], [0.86, 0.16, 170], [1.06, -0.14, 200]],
      twists: [0.25, 0.77], colors: ['butter', 'butterBack', 'butter'], layers: [3, 0, 2], sway: [0.03, 0.08], rate: 0.27, phase: 2.1 },
    { pts: [[-0.04, -0.16, 150], [0.12, 0.1, 140], [0.34, 0.42, 120], [0.62, 0.66, 130], [0.86, 0.86, 170], [1.08, 1.1, 200]],
      twists: [0.23, 0.76], colors: ['coral', 'coralBack', 'coral'], layers: [2, 0, 5], sway: [0.03, 0.08], rate: 0.24, phase: 4 },
    { pts: [[0.16, -0.14, 44], [0.2, 0.2, 44], [0.32, 0.72, 40], [0.6, 0.84, 40], [0.84, 0.5, 44], [0.9, -0.14, 44]],
      twists: [0.2, 0.82], colors: ['paper', 'paperBack', 'paper'], layers: [5, 1, 3], sway: [0.03, 0.07], rate: 0.36, phase: 1.2 },
    { pts: [[-0.1, 1.02, 150], [0.05, 0.62, 146], [0.22, 0.19, 128], [0.5, 0.08, 108], [0.78, 0.19, 128], [0.95, 0.62, 146], [1.1, 1.02, 150]],
      twists: [0.5], colors: ['slate', 'sky'], layers: [4, 4], sway: [0.006, 0.014], rate: 0.5, phase: 0, items: 11, solved: 'onSky' },
    { pts: [[-0.1, -0.1, 150], [0.045, 0.32, 146], [0.2, 0.785, 128], [0.5, 0.92, 108], [0.8, 0.785, 128], [0.955, 0.32, 146], [1.1, -0.1, 150]],
      twists: [0.5], colors: ['slate', 'leaf'], layers: [3, 6], sway: [0.006, 0.014], rate: 0.5, phase: 2.6, items: 11, offset: 0.05, solved: 'onLeaf' },
  ],
};

const TALL = {
  size: [350, 546],
  item: 0.5,
  ribbons: [
    { pts: [[-0.2, 0.06, 96], [0.15, 0.16, 90], [0.62, 0.36, 80], [0.4, 0.62, 80], [0.8, 0.86, 90], [1.2, 0.96, 100]],
      twists: [0.24, 0.77], colors: ['green', 'greenBack', 'green'], layers: [1, 0, 1], sway: [0.05, 0.03], rate: 0.31, phase: 0.4 },
    { pts: [[-0.2, 1.02, 84], [0.1, 0.88, 80], [0.4, 0.62, 66], [0.6, 0.4, 66], [0.88, 0.14, 80], [1.15, -0.06, 90]],
      twists: [0.22, 0.8], colors: ['butter', 'butterBack', 'butter'], layers: [3, 0, 2], sway: [0.05, 0.03], rate: 0.27, phase: 2.1 },
    { pts: [[0.3, -0.12, 60], [0.2, 0.1, 60], [0.2, 0.4, 54], [0.75, 0.6, 54], [0.8, 0.88, 64], [0.55, 1.12, 70]],
      twists: [0.18, 0.82], colors: ['coral', 'coralBack', 'coral'], layers: [2, 0, 3], sway: [0.05, 0.03], rate: 0.24, phase: 4 },
    { pts: [[-0.24, 0.27, 70], [0.02, 0.165, 66], [0.24, 0.095, 60], [0.5, 0.075, 54], [0.76, 0.095, 60], [0.98, 0.165, 66], [1.24, 0.27, 70]],
      twists: [0.5], colors: ['slate', 'sky'], layers: [4, 4], sway: [0.01, 0.01], rate: 0.5, phase: 0, items: 7, solved: 'onSky' },
    { pts: [[-0.24, 0.7, 70], [0.02, 0.825, 66], [0.24, 0.905, 60], [0.5, 0.925, 54], [0.76, 0.905, 60], [0.98, 0.825, 66], [1.24, 0.7, 70]],
      twists: [0.5], colors: ['slate', 'leaf'], layers: [4, 4], sway: [0.01, 0.01], rate: 0.5, phase: 2.6, items: 7, offset: 0.07, solved: 'onLeaf' },
  ],
};

/* ---------- ribbons ---------- */

function spline(a, b, c, d, t) {
  return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
}

const makeTrack = () => ({
  x: new Float64Array(SAMPLES + 1), y: new Float64Array(SAMPLES + 1), nx: new Float64Array(SAMPLES + 1),
  ny: new Float64Array(SAMPLES + 1), half: new Float64Array(SAMPLES + 1), at: new Float64Array(SAMPLES + 1), length: 0,
});

/** Works out where a ribbon is at time t: centre line, normals, half width and distance along it (0 to 1). */
function trace(track, ribbon, w, h, unit, t) {
  const { pts, sway, rate, phase } = ribbon;
  const last = pts.length - 1;
  const moved = pts.map((p, i) => {
    const wave = t * rate + phase - i * 0.95;
    return [(p[0] + Math.cos(wave * 0.8) * sway[0]) * w, (p[1] + Math.sin(wave) * sway[1]) * h,
      p[2] * unit * (ribbon.items ? 1 : 1 + 0.22 * Math.sin(wave * 1.3 + 1)) * 0.5];
  });
  let length = 0;
  for (let i = 0; i <= SAMPLES; i++) {
    const u = (i / SAMPLES) * last;
    const k = Math.min(last - 1, Math.floor(u));
    const a = moved[Math.max(0, k - 1)], b = moved[k], c = moved[k + 1], d = moved[Math.min(last, k + 2)];
    track.x[i] = spline(a[0], b[0], c[0], d[0], u - k);
    track.y[i] = spline(a[1], b[1], c[1], d[1], u - k);
    track.half[i] = spline(a[2], b[2], c[2], d[2], u - k);
    if (i) length += Math.hypot(track.x[i] - track.x[i - 1], track.y[i] - track.y[i - 1]);
    track.at[i] = length;
  }
  for (let i = 0; i <= SAMPLES; i++) {
    const p = Math.max(0, i - 1), n = Math.min(SAMPLES, i + 1);
    const dx = track.x[n] - track.x[p], dy = track.y[n] - track.y[p], len = Math.hypot(dx, dy) || 1;
    track.nx[i] = -dy / len;
    track.ny[i] = dx / len;
    track.at[i] /= length;
  }
  track.length = length;
}

const spot = { x: 0, y: 0, nx: 0, ny: 0, half: 0 };
function locate(track, at) {
  let lo = 0, hi = SAMPLES;
  while (hi - lo > 1) { const mid = (lo + hi) >> 1; if (track.at[mid] > at) hi = mid; else lo = mid; }
  const f = clamp((at - track.at[lo]) / (track.at[hi] - track.at[lo] || 1));
  for (const key of ['x', 'y', 'nx', 'ny', 'half']) spot[key] = track[key][lo] + (track[key][hi] - track[key][lo]) * f;
  return spot;
}

/** 1 when the ribbon lies flat, 0 when it is edge on, -1 when it shows its back. */
function facing(ribbon, track, at, unit) {
  const reach = (ribbon.items ? 250 : 420) * unit / track.length;
  let turns = 0;
  for (const twist of ribbon.twists) turns += smooth((at - twist) / reach + 0.5);
  return Math.cos(turns * Math.PI);
}

function drawStretch(ctx, ribbon, track, index, reveal, unit) {
  const from = index ? ribbon.twists[index - 1] : 0;
  const to = Math.min(reveal, ribbon.twists[index] ?? 1);
  if (to <= from) return;
  const steps = Math.max(2, Math.ceil((to - from) * SAMPLES * 2.5));
  ctx.beginPath();
  for (let side = 1; side >= -1; side -= 2) {
    for (let i = 0; i <= steps; i++) {
      const at = from + (to - from) * (side > 0 ? i : steps - i) / steps;
      const p = locate(track, at);
      const half = p.half * Math.abs(facing(ribbon, track, at, unit)) * side;
      ctx.lineTo(p.x + p.nx * half, p.y + p.ny * half);
    }
  }
  ctx.fill();
}

/* ---------- things to check, each drawn about 100 units across ---------- */

function box(ctx, x, y, w, h, r) {
  ctx.beginPath();
  ctx.roundRect(x, y, w, h, r);
}

function tick(ctx, scale, width, progress) {
  if (progress <= 0) return;
  const p = clamp(progress);
  const [ax, ay, bx, by, cx, cy] = [-21, 2, -6, 17, 22, -14].map((n) => n * scale);
  const first = clamp(p / 0.35), second = clamp((p - 0.35) / 0.65);
  ctx.beginPath();
  ctx.moveTo(ax, ay);
  ctx.lineTo(ax + (bx - ax) * first, ay + (by - ay) * first);
  if (second) ctx.lineTo(bx + (cx - bx) * second, by + (cy - by) * second);
  ctx.lineWidth = width;
  ctx.stroke();
}

const guardShape = new Path2D('M0 -44C12 -35 26 -31 40 -31V-3C40 20 24 36 0 44C-24 36 -40 20 -40 -3V-31C-26 -31 -12 -35 0 -44Z');

const ITEMS = [
  /* The guard: waits with its eyes open, then ticks itself. */
  function guard(ctx, tone, done) {
    ctx.fillStyle = ctx.strokeStyle = tone.body;
    ctx.lineWidth = 10;
    ctx.fill(guardShape);
    ctx.stroke(guardShape);
    ctx.fillStyle = ctx.strokeStyle = tone.ink;
    if (done > 0) return tick(ctx, 1, 11, done * 1.3);
    box(ctx, -20, -15, 10, 21, 5);
    ctx.fill();
    box(ctx, 10, -15, 10, 21, 5);
    ctx.fill();
  },
  /* A text message: its lines give way to a tick. */
  function message(ctx, tone, done) {
    ctx.fillStyle = tone.body;
    box(ctx, -62, -46, 124, 80, 26);
    ctx.fill();
    ctx.beginPath();
    ctx.moveTo(-40, 26); ctx.lineTo(-40, 54); ctx.lineTo(-8, 30);
    ctx.fill();
    if (done > 0) {
      ctx.strokeStyle = tone.ink;
      ctx.translate(0, -7);
      return tick(ctx, 1, 11, done * 1.3);
    }
    ctx.fillStyle = tone.ink;
    box(ctx, -40, -25, 80, 11, 5.5);
    ctx.fill();
    box(ctx, -40, -3, 50, 11, 5.5);
    ctx.fill();
  },
  /* A one-time code: the digits hide themselves. */
  function code(ctx, tone, done) {
    ctx.fillStyle = tone.body;
    box(ctx, -84, -38, 168, 76, 26);
    ctx.fill();
    ctx.fillStyle = tone.ink;
    ctx.font = "600 46px 'Geist', 'Segoe UI', sans-serif";
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ['4', '8', '2', '9'].forEach((digit, i) => {
      const x = -51 + i * 34;
      const hidden = pop(done * 2.4 - i * 0.35);
      if (hidden <= 0.02) return ctx.fillText(digit, x, 3);
      ctx.beginPath();
      ctx.arc(x, 0, Math.max(0, 11 * hidden), 0, TAU);
      ctx.fill();
    });
  },
  /* A padlock that clicks shut. */
  function lock(ctx, tone, done) {
    const open = 1 - pop(done * 1.8);
    ctx.strokeStyle = tone.body;
    ctx.lineWidth = 13;
    ctx.beginPath();
    ctx.moveTo(-23, -4);
    ctx.lineTo(-23, -22 - 14 * open);
    ctx.arc(0, -22 - 14 * open, 23, Math.PI, 0);
    ctx.lineTo(23, open > 0.3 ? -22 - 6 * open : -4);
    ctx.stroke();
    ctx.fillStyle = tone.body;
    box(ctx, -44, -10, 88, 62, 20);
    ctx.fill();
    ctx.strokeStyle = ctx.fillStyle = tone.ink;
    ctx.translate(0, 19);
    if (done > 0) return tick(ctx, 0.75, 9, done * 1.3);
    box(ctx, -5, -13, 10, 24, 5);
    ctx.fill();
  },
  /* A phone. */
  function phone(ctx, tone, done) {
    ctx.fillStyle = tone.body;
    box(ctx, -36, -58, 72, 116, 20);
    ctx.fill();
    ctx.fillStyle = tone.mid;
    box(ctx, -25, -46, 50, 78, 11);
    ctx.fill();
    ctx.fillStyle = ctx.strokeStyle = tone.ink;
    box(ctx, -9, 41, 18, 7, 3.5);
    ctx.fill();
    ctx.translate(0, -8);
    if (done > 0) return tick(ctx, 0.7, 9, done * 1.3);
    box(ctx, -13, -11, 8, 18, 4);
    ctx.fill();
    box(ctx, 5, -11, 8, 18, 4);
    ctx.fill();
  },
  /* A web address: the marker runs to the end and ticks. */
  function link(ctx, tone, done) {
    const x = -46 + 92 * smooth(done * 1.3);
    ctx.fillStyle = tone.body;
    box(ctx, -80, -36, 160, 72, 36);
    ctx.fill();
    ctx.fillStyle = tone.mid;
    box(ctx, -56, -6, 112, 12, 6);
    ctx.fill();
    ctx.fillStyle = tone.ink;
    ctx.beginPath();
    ctx.arc(x, 0, 27, 0, TAU);
    ctx.fill();
    ctx.strokeStyle = tone.body;
    if (done > 0.6) {
      ctx.translate(x, 0);
      return tick(ctx, 0.56, 7, (done - 0.6) * 3);
    }
    ctx.lineWidth = 7;
    ctx.beginPath();
    ctx.moveTo(x - 4, -9); ctx.lineTo(x + 5, 0); ctx.lineTo(x - 4, 9);
    ctx.stroke();
  },
];

function drawItems(ctx, ribbon, track, index, reveal, scene, unit, flow, palette) {
  const count = ribbon.items;
  for (let i = 0; i < count; i++) {
    const at = (i / count + flow + (ribbon.offset || 0)) % 1;
    if ((at >= 0.5) !== (index === 1) || at > reveal - 0.04) continue;
    // Number the items in one endless line, so neighbours always differ.
    const serial = i - count * Math.floor(i / count + flow + (ribbon.offset || 0)) + (ribbon.offset ? 3 : 0);
    const kind = ((serial % ITEMS.length) + ITEMS.length) % ITEMS.length;
    const turn = facing(ribbon, track, at, unit);
    const p = locate(track, at);
    const grown = scene.item * unit * (p.half / (52 * unit * (scene === TALL ? 0.54 : 1))) ** 0.7 * (0.62 + 0.38 * Math.abs(turn));
    const done = index ? clamp(((at - 0.5) * track.length - 40 * unit) / (210 * unit)) : 0;
    ctx.save();
    ctx.transform(p.ny * grown, -p.nx * grown, p.nx * grown * Math.abs(turn), p.ny * grown * Math.abs(turn), p.x, p.y);
    ITEMS[kind](ctx, index ? palette[ribbon.solved] : palette.waiting, done);
    ctx.restore();
  }
}

/* ---------- the frame ---------- */

const tracks = Array.from({ length: 6 }, makeTrack);

/**
 * Draws one frame. t: seconds of sway, flow: laps the items have travelled,
 * intro: seconds since the ribbons started sweeping in.
 */
export function drawScene(ctx, w, h, palette, t, flow, intro) {
  const scene = w / h > 1.15 ? WIDE : TALL;
  const unit = Math.min(w / scene.size[0], h / scene.size[1]);
  ctx.fillStyle = palette.night;
  ctx.fillRect(0, 0, w, h);
  ctx.lineCap = ctx.lineJoin = 'round';
  scene.ribbons.forEach((ribbon, i) => trace(tracks[i], ribbon, w, h, unit, t));
  for (let layer = 0; layer <= 6; layer++) {
    scene.ribbons.forEach((ribbon, i) => {
      const reveal = easeOut((intro - i * 0.12) / 2);
      ribbon.layers.forEach((own, index) => {
        if (own !== layer || !reveal) return;
        ctx.fillStyle = palette[ribbon.colors[index]];
        drawStretch(ctx, ribbon, tracks[i], index, reveal, unit);
        if (ribbon.items) drawItems(ctx, ribbon, tracks[i], index, reveal, scene, unit, flow, palette);
      });
    });
  }
}
