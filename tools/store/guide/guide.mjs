// node tools/store/guide/guide.mjs "<Play Store folder>" : writes the step-by-step guide as a PDF.
import { execFileSync } from 'node:child_process'; import { createRequire } from 'node:module'; import http from 'node:http'; import { readFile } from 'node:fs/promises'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const puppeteer = createRequire('/Users/debz/debz/Portfolio Debayan/tools/og/package.json')('puppeteer-core');
const here = path.dirname(fileURLToPath(import.meta.url)), D = process.argv[2], tmp = '/tmp/thunder-guide.html';
execFileSync('python3', [path.join(here, 'guide.py'), D, tmp]);
const srv = http.createServer(async (q, r) => { const p = decodeURIComponent(new URL(q.url, 'http://x').pathname); try { const f = p === '/' ? tmp : p === '/font.ttf' ? path.join(here, '../../../../Bedrock/bedrock/src/main/res/font/br_inter_variable.ttf') : path.join(D, '2 Store images', p.replace('/store/', '')); const b = await readFile(f); r.setHeader('content-type', p === '/' ? 'text/html' : p.endsWith('png') ? 'image/png' : 'font/ttf'); r.end(b); } catch { r.statusCode = 404; r.end(); } }).listen(0, '127.0.0.1'); await new Promise((d) => srv.once('listening', d));
const b = await puppeteer.launch({ executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', headless: 'new' }), p = await b.newPage();
await p.goto(`http://127.0.0.1:${srv.address().port}/`, { waitUntil: 'networkidle0' }); await p.evaluate('document.fonts.ready');
await p.pdf({ path: path.join(D, 'START HERE - Thunder on Google Play.pdf'), format: 'A4', printBackground: true, outline: true, tagged: true, displayHeaderFooter: true, headerTemplate: '<span></span>', footerTemplate: '<div style="width:100%;text-align:center;font:8px sans-serif;color:#6b776f"><span class="pageNumber"></span> of <span class="totalPages"></span></div>', margin: { top: '16mm', bottom: '17mm', left: '17mm', right: '17mm' } });
await b.close(); srv.close();
