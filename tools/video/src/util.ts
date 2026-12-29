import {continueRender, delayRender, staticFile} from 'remotion';
import T from './times.json';
export {T};
export const FPS = 60;
export const C = {bg: '#111112', surface: '#1A1A1C', raised: '#232326', high: '#2D2D31', text: '#F3F2EF', dim: 'rgba(243,242,239,.64)', faint: 'rgba(243,242,239,.42)', main: '#5CC28A', soft: '#BDEBD0', deep: '#184D31', partner: '#C6D25C', ink: '#04231A'};
export const lerp = (a: number, b: number, t: number) => a + (b - a) * t;
export const clamp = (x: number, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const ramp = (t: number, a: number, b: number) => clamp((t - a) / (b - a));
export const smooth = (x: number) => x * x * (3 - 2 * x);
export const outCubic = (x: number) => 1 - (1 - clamp(x)) ** 3;
export const outExpo = (x: number) => (x >= 1 ? 1 : 1 - 2 ** (-10 * clamp(x)));
/** Long camera moves: slow away, slow in. */
export const inOut = (x: number) => { x = clamp(x); return x < 0.5 ? 8 * x ** 4 : 1 - (-2 * x + 2) ** 4 / 2; };
export const mix = (a: string, b: string, t: number) => { const p = (h: string) => (h[0] === '#' ? [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16)) : h.match(/\d+/g)!.map(Number)); const x = p(a), y = p(b); return `rgb(${x.map((v, i) => Math.round(lerp(v, y[i], t))).join(',')})`; };
export const int = (n: number) => Math.round(Math.abs(n)).toLocaleString('en-US');
let started = false;
export function loadFonts() {
  if (started || typeof document === 'undefined') return; started = true;
  const h = delayRender('Inter');
  new FontFace('Inter', `url(${staticFile('br_inter_variable.ttf')})`, {weight: '100 900'}).load().then((f) => { document.fonts.add(f); continueRender(h); });
}
