import { createReadStream, existsSync, statSync } from 'node:fs';
import { createServer } from 'node:http';
import { pipeline } from 'node:stream';
import { extname, join, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { APP_FILE } from '../shared/app.js';
import { PROJECT } from '../shared/reports.js';
import { createApi } from './api.mjs';
import { confirmedList } from './confirmed.mjs';
import { Store } from './store.mjs';

// One process serves the site and its API. `npm run dev` adds Vite's live reload; `npm start`
// serves dist/.

const root = resolve(fileURLToPath(import.meta.url), '../..');
const dev = process.argv.includes('--dev');
const tunnel = process.argv.includes('--tunnel'); // `npm run share`: visitors arrive through a Cloudflare tunnel
const proxy = process.argv.includes('--proxy'); // Behind nginx, which must set X-Real-IP itself
const port = Number(process.env.PORT || 5180);
const host = process.env.HOST || '127.0.0.1';
const dist = join(root, 'dist');

const store = new Store(resolve(root, process.env.DATA_FILE || 'data/kavach.json'));
const apk = () => {
  const file = join(dist, APP_FILE);
  return existsSync(file) ? { file: APP_FILE, bytes: statSync(file).size } : null;
};
const api = createApi(store, { confirmed: confirmedList(), project: PROJECT, apk, secureCookies: tunnel || proxy || process.env.SECURE_COOKIES === '1', ipHeader: tunnel ? 'cf-connecting-ip' : proxy ? 'x-real-ip' : null });

const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png', '.webp': 'image/webp', '.woff2': 'font/woff2', '.apk': 'application/vnd.android.package-archive' };
const HEADERS = {
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'no-referrer',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
  'Cross-Origin-Opener-Policy': 'same-origin',
  ...(proxy || tunnel ? { 'Strict-Transport-Security': 'max-age=31536000' } : {}),
};
const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
  'font-src https://fonts.gstatic.com',
  "img-src 'self' data:",
  `connect-src 'self' https://api.pwnedpasswords.com ${PROJECT.url}`,
  "frame-ancestors 'none'",
  "base-uri 'none'",
  "form-action 'self'",
].join('; ');

function serveStatic(req, res) {
  if (req.method !== 'GET' && req.method !== 'HEAD') return res.writeHead(405).end();
  let path;
  try {
    path = decodeURIComponent(new URL(req.url, 'http://local').pathname);
  } catch {
    return res.writeHead(400).end();
  }
  let file = resolve(dist, `.${path}`);
  const inside = file.startsWith(dist + sep);
  // Page addresses like /dashboard/scan have no file of their own: the app handles them.
  if (!inside || !existsSync(file) || !statSync(file).isFile()) {
    if (extname(path)) return res.writeHead(404).end('Not found');
    file = join(dist, 'index.html');
  }
  res.writeHead(200, {
    'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream',
    'Cache-Control': path.startsWith('/assets/') ? 'public, max-age=31536000, immutable' : 'no-cache',
    'Content-Security-Policy': CSP,
  });
  if (req.method === 'HEAD') return res.end();
  pipeline(createReadStream(file), res, () => {}); // Closes the file when the visitor leaves early.
}

const server = createServer();
let site = serveStatic;
if (dev) {
  const { createServer: createVite } = await import('vite');
  const vite = await createVite({ root, server: { middlewareMode: true, hmr: { server } }, appType: 'spa' });
  site = vite.middlewares;
} else if (!existsSync(join(dist, 'index.html'))) {
  console.error('Nothing is built yet. Run "npm run build" first, or use "npm run dev".');
  process.exit(1);
}

server.on('request', async (req, res) => {
  for (const [name, value] of Object.entries(HEADERS)) res.setHeader(name, value);
  try {
    if (!(await api(req, res))) site(req, res);
  } catch (error) {
    console.error('[kavach]', error);
    if (res.headersSent) res.destroy();
    else res.writeHead(500).end();
  }
});
server.listen(port, host, () => console.log(`Kavach is running at http://localhost:${port}`));
