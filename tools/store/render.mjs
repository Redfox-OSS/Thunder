// node tools/store/render.mjs <output folder> : renders the Google Play icon, feature graphic and screenshots with headless Chrome.
import { spawnSync } from 'node:child_process'; import { createRequire } from 'node:module'; import http from 'node:http'; import { readFile, mkdir } from 'node:fs/promises'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const puppeteer = createRequire('/Users/debz/debz/Portfolio Debayan/tools/og/package.json')('puppeteer-core');
const root = path.dirname(fileURLToPath(import.meta.url)), out = process.argv[2], font = path.join(root, '../../../Bedrock/bedrock/src/main/res/font/br_inter_variable.ttf');
const srv = http.createServer(async (q, r) => { try { const p = new URL(q.url, 'http://x').pathname; const b = await readFile(p === '/font.ttf' ? font : path.join(root, decodeURIComponent(p))); r.setHeader('content-type', p.endsWith('.html') ? 'text/html' : p.endsWith('.png') ? 'image/png' : 'font/ttf'); r.end(b); } catch { r.statusCode = 404; r.end(); } }).listen(0, '127.0.0.1'); await new Promise((d) => srv.once('listening', d));
const br = await puppeteer.launch({ executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', headless: 'new' });
const names = { phone: ['now', 'charging', 'health', 'usage', 'alarms', 'screen-off', 'history', 'private'], tablet: ['now', 'health', 'charging', 'history'] };
const dims = { phone: [1080, 1920], tablet: [1440, 2560], feature: [1024, 500], icon: [512, 512] };
for (const set of ['phone', 'tablet', 'feature', 'icon']) {
  const [w, h] = dims[set], list = names[set] ?? [set], p = await br.newPage(); p.on('pageerror', (e) => { console.error(e); process.exitCode = 1; });
  await p.setViewport({ width: w * list.length, height: h }); await p.goto(`http://127.0.0.1:${srv.address().port}/store.html?set=${set}`); await p.evaluate('window.ready');
  const dir = names[set] ? path.join(out, set === 'phone' ? 'screenshots-phone' : 'screenshots-tablet') : out; await mkdir(dir, { recursive: true });
  for (const [i, n] of list.entries()) { const f = path.join(dir, names[set] ? `${String(i + 1).padStart(2, '0')}-${n}.png` : set === 'icon' ? 'icon-512.png' : 'feature-graphic.png');
    await p.screenshot({ path: f, clip: { x: i * w, y: 0, width: w, height: h } });
    // Play wants 24-bit PNGs without alpha, except the icon, which is 32-bit
    spawnSync('magick', set === 'icon' ? [f, '-alpha', 'set', `PNG32:${f}`] : [f, '-alpha', 'off', `PNG24:${f}`]); }
}
await br.close(); srv.close();
