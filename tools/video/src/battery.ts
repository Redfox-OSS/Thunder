import {FPS, T, clamp, lerp, outCubic, ramp, smooth} from './util';
// What the phone's battery is doing at every moment. Wave and bubble flow are added up frame by frame, exactly as Cell.kt does,
// so a change of charger speeds the bubbles up without a jump.
export type Bat = {level: number; ma: number; plugged: boolean; fast: boolean; charging: number; wave: number; flow: number; slosh: number; tilt: number};

const plugged = (t: number) => (t >= T.plugIn && t < T.unplugFast) || (t >= T.plugSlow && t < T.unplugSlow) || (t >= T.plugFast && t < T.unplug);
const fast = (t: number) => !(t >= T.unplugFast && t < T.plugFast);
function level(t: number) {
  if (t < T.drop) return 0.43 * outCubic(ramp(t, T.drop - 0.35, T.drop + 0.9));
  if (t < T.climb[0]) return 0.43 * outCubic(ramp(t, T.drop - 0.35, T.drop + 0.9));
  if (t < T.unplug) return lerp(0.43, 0.8, smooth(ramp(t, T.climb[0], T.climb[1])));
  return lerp(0.8, 0.62, smooth(ramp(t, T.unplug + 1.0, T.unplug + 2.8)));
}
/** The reading, refreshed a few times a second like the app's. */
function current(t: number) {
  const step = Math.floor(t / 0.3), n = Math.sin(step * 12.9898) * 43758.5453, j = (n - Math.floor(n)) * 2 - 1;
  if (t < T.drop) return 0;
  if (t < T.unplugFast) return Math.round((5956 + j * 55) * outCubic(ramp(t, T.drop, T.drop + 1.3)));
  if (t < T.plugSlow) return Math.round(-548 + j * 22);
  if (t < T.unplugSlow) return Math.round((940 + j * 18) * outCubic(ramp(t, T.plugSlow, T.plugSlow + 0.6)));
  if (t < T.plugFast) return Math.round(-548 + j * 22);
  if (t < T.climb[0]) return Math.round((5956 + j * 55) * outCubic(ramp(t, T.plugFast, T.plugFast + 0.8)));
  if (t < T.unplug) return Math.round(lerp(5956, 3420, ramp(t, T.climb[0], T.climb[1])) + j * 40);
  return Math.round(-572 + j * 16);
}
const hits: [number, number][] = [[T.drop, 1.7], [T.unplugFast, 0.5], [T.plugSlow, 0.35], [T.unplugSlow, 0.4], [T.plugFast, 1.5], [T.unplug, 0.7], [T.health + 0.5, 0.9]];
const table: Bat[] = [];
let wave = 0, flow = 0, ch = 0;
for (let f = 0; f <= (T.duration + 1) * FPS; f++) {
  const t = f / FPS, dt = 1 / FPS, on = plugged(t) && t < T.usage, ma = current(t);
  ch = clamp(ch + (on ? dt : -dt) / 0.4);
  wave += dt * lerp(0.55, 0.95, ch);
  flow += dt * (ch > 0 ? Math.min(1.1, 0.12 + Math.abs(ma) / 3500) * lerp(0.3, 1, ch) : 0.05);
  const slosh = hits.reduce((a, [h, k]) => a + (t >= h ? k * Math.exp(-(t - h) * 1.5) : 0), 0);
  const tilt = hits.reduce((a, [h, k]) => a + (t >= h ? k * Math.exp(-(t - h) * 1.7) * Math.sin((t - h) * 7.5) : 0), 0);
  table.push({level: level(t), ma, plugged: on, fast: fast(t), charging: ch, wave, flow, slosh, tilt});
}
export const battery = (t: number) => table[Math.min(table.length - 1, Math.max(0, Math.round(t * FPS)))];
