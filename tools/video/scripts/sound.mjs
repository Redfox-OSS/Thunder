#!/usr/bin/env node
// Both soundtracks, music and sound effects, made in code: no samples, nothing to license. 100 BPM, locked to src/times.json.
//   node scripts/sound.mjs        public/film.wav (YouTube)      node scripts/sound.mjs short     public/short.wav (social)
// The instruments are the ones made for Zenith's film; the tune, the arrangement and the effects are Thunder's.
import {readFileSync, writeFileSync} from 'node:fs'; import {dirname, join} from 'node:path'; import {fileURLToPath} from 'node:url';
const here = dirname(fileURLToPath(import.meta.url)), read = (f) => JSON.parse(readFileSync(join(here, '../src', f)));
const T = read('times.json'), SHORT = process.argv[2] === 'short', cut = read('cuts.json').short;
const SR = 48000, DURATION = SHORT ? cut.duration : T.duration, N = Math.ceil(SR * DURATION), BEAT = 60 / T.bpm;
let seed = 0x51f15e; const rnd = () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296) * 2 - 1;
const L = new Float32Array(N), R = new Float32Array(N), revL = new Float32Array(N), revR = new Float32Array(N), duck = new Float32Array(N).fill(1);
const midi = (m) => 440 * 2 ** ((m - 69) / 12), clamp = (x, a, b) => Math.min(b, Math.max(a, x)), smooth = (t, a, b) => { const x = clamp((t - a) / (b - a), 0, 1); return x * x * (3 - 2 * x); };

// ── Tiny DSP kit ──
/** polyBLEP sawtooth, band-limited enough for pads and bass. */
function saw(phase, dt) {
  let v = 2 * phase - 1;
  if (phase < dt) { const t = phase / dt; v -= t + t - t * t - 1; }
  else if (phase > 1 - dt) { const t = (phase - 1) / dt; v -= t * t + t + t + 1; }
  return v;
}
/** State-variable low-pass, per voice. */
function makeLP() {
  let low = 0, band = 0;
  return (x, cutoff, q = 0.7) => {
    const f = 2 * Math.sin((Math.PI * Math.min(cutoff, SR / 6)) / SR);
    low += f * band;
    const high = x - low - (1 / q) * band;
    band += f * high;
    return low;
  };
}
function makeHP() {
  let low = 0, band = 0;
  return (x, cutoff, q = 0.7) => {
    const f = 2 * Math.sin((Math.PI * Math.min(cutoff, SR / 6)) / SR);
    low += f * band;
    const high = x - low - (1 / q) * band;
    band += f * high;
    return high;
  };
}
const add = (i, l, r, send = 0) => {
  if (i < 0 || i >= N) return;
  L[i] += l; R[i] += r;
  if (send) { revL[i] += l * send; revR[i] += r * send; }
};

// ── Instruments ──

/** A soft supersaw pad: three detuned voices per note, slow attack, filter that opens with `bright`. */
function pad(notes, start, len, gain, bright = 1, send = 0.55) {
  const s0 = Math.floor(start * SR), n = Math.floor((len + 1.2) * SR);
  notes.forEach((m, k) => {
    const voices = [-0.09, 0, 0.1].map((det, v) => ({f: midi(m + det), ph: (k * 0.31 + v * 0.17) % 1, lp: makeLP(), pan: (v - 1) * 0.5 + (k % 2 ? 0.15 : -0.15)}));
    for (let j = 0; j < n; j++) {
      const t = j / SR;
      const env = smooth(t, 0, 0.6) * (t > len ? Math.exp(-(t - len) * 4) : 1);
      if (env < 1e-4 && t > len) break;
      let l = 0, r = 0;
      for (const vo of voices) {
        const dt = vo.f / SR;
        vo.ph = (vo.ph + dt) % 1;
        const x = vo.lp(saw(vo.ph, dt), 800 + 2400 * bright + 300 * Math.sin(t * 0.7 + k), 0.8);
        l += x * (0.5 - vo.pan * 0.5); r += x * (0.5 + vo.pan * 0.5);
      }
      const g = (gain * env) / voices.length / notes.length * 2.2;
      add(s0 + j, l * g, r * g, send);
    }
  });
}

/** Round sub bass with a little bite, plucked on eighths. */
function bass(m, start, len, gain) {
  const s0 = Math.floor(start * SR), n = Math.floor((len + 0.05) * SR);
  const f = midi(m), lp = makeLP();
  let ph = 0;
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const env = smooth(t, 0, 0.006) * Math.exp(-t * 2.2) * (1 - smooth(t, len - 0.03, len + 0.05));
    ph = (ph + f / SR) % 1;
    const x = Math.sin(2 * Math.PI * ph) * 0.7 + lp(saw(ph, f / SR), 420 + 1400 * Math.exp(-t * 12), 1.1) * 0.7;
    const v = Math.tanh(x * 1.4) * gain * env;
    add(s0 + j, v, v);
  }
}

function kick(start, gain) {
  const s0 = Math.floor(start * SR), n = Math.floor(0.5 * SR);
  let ph = 0;
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const f = 44 + 120 * Math.exp(-t * 38);
    ph += f / SR;
    const v = (Math.sin(2 * Math.PI * ph) * Math.exp(-t * 7.5) + (t < 0.004 ? rnd() * 0.25 * (1 - t / 0.004) : 0)) * gain;
    add(s0 + j, v, v);
  }
  // Duck the pad and bass under each kick, a gentle pump.
  const dn = Math.floor(0.42 * SR);
  for (let j = 0; j < dn && s0 + j < N; j++) {
    const t = j / SR;
    duck[s0 + j] = Math.min(duck[s0 + j], 1 - 0.42 * Math.exp(-t * 9) * smooth(t, 0, 0.004) - 0.42 * (t < 0.004 ? 1 - t / 0.004 : 0));
  }
}

function hat(start, gain, open = false) {
  const s0 = Math.floor(start * SR), n = Math.floor((open ? 0.32 : 0.07) * SR);
  const hp = makeHP();
  const pan = open ? 0.25 : -0.2;
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const v = hp(rnd(), 8000, 0.9) * Math.exp(-t * (open ? 11 : 60)) * gain;
    add(s0 + j, v * (1 - pan), v * (1 + pan), 0.08);
  }
}

/** A soft clap: three quick noise bursts and a tail, band-passed. */
function clap(start, gain) {
  const s0 = Math.floor(start * SR), n = Math.floor(0.35 * SR);
  const hp = makeHP(), lp = makeLP();
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const bursts = [0, 0.011, 0.023].reduce((a, o) => a + (t >= o ? Math.exp(-(t - o) * 180) : 0), 0);
    const env = bursts * 0.7 + Math.exp(-t * 16) * 0.5;
    const v = lp(hp(rnd(), 900), 3200) * env * gain;
    add(s0 + j, v, v, 0.35);
  }
}

/** Glassy pluck for the arps: triangle plus a fifth partial, quick filter decay. */
function pluck(m, start, gain, pan = 0, send = 0.4) {
  const s0 = Math.floor(start * SR), n = Math.floor(0.9 * SR);
  const f = midi(m), lp = makeLP();
  let ph = 0;
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    ph = (ph + f / SR) % 1;
    const tri = 1 - 4 * Math.abs(ph - 0.5);
    const x = lp(tri + 0.3 * Math.sin(2 * Math.PI * ph * 3), 900 + 4200 * Math.exp(-t * 18));
    const v = x * Math.exp(-t * 6) * smooth(t, 0, 0.002) * gain;
    add(s0 + j, v * (1 - pan), v * (1 + pan), send);
  }
}

/** Bell: two inharmonic sines, long ring. For the top line and the end card shimmer. */
function bell(m, start, gain, pan = 0, decay = 2.2) {
  const s0 = Math.floor(start * SR), n = Math.floor(decay * 2.2 * SR);
  const f = midi(m);
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const x = Math.sin(2 * Math.PI * f * t) + 0.35 * Math.sin(2 * Math.PI * f * 2.76 * t) * Math.exp(-t * 3) + 0.15 * Math.sin(2 * Math.PI * f * 5.4 * t) * Math.exp(-t * 7);
    const v = x * Math.exp(-t / decay * 1.6) * smooth(t, 0, 0.003) * gain;
    add(s0 + j, v * (1 - pan), v * (1 + pan), 0.6);
  }
}

/** Filtered noise sweeping up into the drop. */
function riser(start, end, gain) {
  const s0 = Math.floor(start * SR), n = Math.floor((end - start) * SR);
  const lp = makeLP(), hp = makeHP();
  for (let j = 0; j < n; j++) {
    const u = j / n;
    const v = hp(lp(rnd(), 400 + 9000 * u ** 2, 1.4), 200 + 2000 * u) * u ** 2.2 * gain;
    const w = Math.sin(u * Math.PI * 6) * 0.3;
    add(s0 + j, v * (1 - w), v * (1 + w), 0.5);
  }
}

/** A soft low swell for the very start, as the laptop rises out of black. */
function swell(start, len, gain) {
  const s0 = Math.floor(start * SR), n = Math.floor(len * SR);
  for (let j = 0; j < n; j++) {
    const t = j / SR;
    const env = smooth(t, 0, len * 0.6) * (1 - smooth(t, len * 0.7, len));
    const v = (Math.sin(2 * Math.PI * midi(26) * t) * 0.6 + Math.sin(2 * Math.PI * midi(38) * t) * 0.3) * env * gain;
    add(s0 + j, v, v);
  }
}

// ── Sound effects ──
/** One rounded blip whose pitch slides from f0 to f1. Bubbles, ticks and pops are all made of these. */
function blip(start, f0, f1, len, gain, pan = 0, send = 0.15) { const s0 = Math.floor(start * SR), n = Math.floor(len * SR); let ph = 0; for (let j = 0; j < n; j++) { const u = j / n; ph += (f0 * (f1 / f0) ** u) / SR; const v = Math.sin(6.28318 * ph) * Math.sin(Math.PI * Math.min(1, u * 6) / 2) * (1 - u) ** 1.6 * gain; add(s0 + j, v * (1 - pan), v * (1 + pan), send); } }
/** Band-passed noise shaped like a passing hand: camera moves. */
function whoosh(start, len, gain, dir = 1, f = 900) { const s0 = Math.floor(start * SR), n = Math.floor(len * SR), lp = makeLP(), hp = makeHP(); for (let j = 0; j < n; j++) { const u = j / n, c = f * (0.5 + 2.4 * Math.sin(Math.PI * u)), v = hp(lp(rnd(), c, 1.1), c * 0.35) * Math.sin(Math.PI * u) ** 2 * gain, p = dir * (u - 0.5) * 1.2; add(s0 + j, v * (1 - p), v * (1 + p), 0.25); } }
/** Liquid thrown against glass: dark noise that wobbles as it settles. */
function slosh(start, len, gain) { const s0 = Math.floor(start * SR), n = Math.floor(len * SR), lp = makeLP(), hp = makeHP(); for (let j = 0; j < n; j++) { const t = j / SR, w = 0.5 + 0.5 * Math.sin(t * 7.5 - 0.6), v = hp(lp(rnd(), 260 + 900 * w * Math.exp(-t * 1.2), 1.6), 110) * smooth(t, 0, 0.05) * Math.exp(-t * 1.9) * (0.35 + 0.65 * w) * gain, p = 0.5 * Math.sin(t * 7.5); add(s0 + j, v * (1 - p), v * (1 + p), 0.25); } }
/** A plug finding its port: a scrape, the hard click, and the body of the phone answering. */
function plugIn(at, big) { const s0 = Math.floor((at - 0.09) * SR), hp = makeHP(); for (let j = 0; j < 0.09 * SR; j++) { const v = hp(rnd(), 3200) * (j / (0.09 * SR)) ** 2 * 0.07; add(s0 + j, v, v, 0.1); }
  for (const [d, g] of [[0, 1], [0.022, 0.6]]) { const h = makeHP(), a = Math.floor((at + d) * SR); for (let j = 0; j < 0.02 * SR; j++) { const v = h(rnd(), 1800) * Math.exp(-j / SR * 420) * 0.75 * g; add(a + j, v, v, 0.3); } blip(at + d, 2300, 1500, 0.03, 0.2 * g); }
  blip(at, 150, 62, 0.22, big ? 0.6 : 0.3, 0, 0.1); if (big) zap(at + 0.03, 0.42, 0.17); }
/** Electricity: a buzzing saw, chopped by noise, falling away. */
function zap(start, len, gain) { const s0 = Math.floor(start * SR), n = Math.floor(len * SR), hp = makeHP(); let ph = 0, hold = 0; for (let j = 0; j < n; j++) { const u = j / n; if (j % 90 === 0) hold = rnd() > -0.25 + u ? 1 : 0.12; ph = (ph + (100 + 1500 * (1 - u) ** 3) / SR) % 1; const v = hp((2 * ph - 1) * 0.6 + rnd() * 0.5, 900 + 1600 * (1 - u)) * hold * (1 - u) ** 2 * gain, p = Math.sin(u * 40) * 0.5; add(s0 + j, v * (1 - p), v * (1 + p), 0.35); } }
function unplug(at) { blip(at, 1500, 500, 0.035, 0.28); blip(at + 0.02, 420, 170, 0.16, 0.24, 0, 0.3); const h = makeHP(), a = Math.floor(at * SR); for (let j = 0; j < 0.02 * SR; j++) { const v = h(rnd(), 2200) * Math.exp(-j / SR * 350) * 0.4; add(a + j, v, v, 0.3); } }
/** Bubbles while charging: how many depends on the current, so the fast charger really does boil. */
function bubbles(a, b, perSecond, gain) { for (let t = a + 0.05; t < b; t += (0.35 + 0.65 * Math.abs(rnd())) * 1.6 / perSecond) { const f = 330 + 560 * Math.abs(rnd()); blip(t, f, f * (1.7 + Math.abs(rnd())), 0.035 + 0.05 * Math.abs(rnd()), gain * (0.4 + 0.6 * Math.abs(rnd())), rnd() * 0.6, 0.3); } }
function scratch(at, i) { const s0 = Math.floor(at * SR), bp = makeLP(), hp = makeHP(); for (let j = 0; j < 0.05 * SR; j++) { const u = j / (0.05 * SR), v = hp(bp(rnd(), 2600 + i * 160, 1.5), 1300) * Math.sin(Math.PI * u) * 0.45; add(s0 + j, v * (1 - i * 0.06), v * (0.7 + i * 0.06), 0.25); } }
/** The alarm, as the phone plays it: two bright notes, twice, with the buzz of the motor underneath. */
function alarm(at) { [[0, 83], [0.13, 88], [0.45, 83], [0.58, 88]].forEach(([d, m]) => bell(m, at + d, 0.17, 0, 0.7)); for (const d of [0, 0.45]) { const s0 = Math.floor((at + d) * SR); for (let j = 0; j < 0.26 * SR; j++) { const t = j / SR, v = Math.tanh(Math.sin(6.28318 * 168 * t) * 2.5) * smooth(t, 0, 0.02) * (1 - smooth(t, 0.2, 0.26)) * 0.075; add(s0 + j, v, v); } } }
/** Wooden, round, with a small thud: a layer landing on the one below. */
function mallet(m, at, gain) { const s0 = Math.floor(at * SR), f = midi(m); for (let j = 0; j < 0.7 * SR; j++) { const t = j / SR, v = (Math.sin(6.28318 * f * t) * Math.exp(-t * 7) + 0.4 * Math.sin(6.28318 * f * 3.93 * t) * Math.exp(-t * 28)) * smooth(t, 0, 0.002) * gain; add(s0 + j, v, v, 0.35); } blip(at, 130, 70, 0.12, gain * 1.3); }

// ── The tune: Em9, Cmaj7, G, D ──
const CH = [{r: 40, p: [59, 62, 66, 67], a: [64, 67, 71, 74, 78, 74, 71, 67]}, {r: 36, p: [59, 60, 64, 67], a: [60, 64, 67, 71, 76, 71, 67, 64]}, {r: 43, p: [59, 62, 67, 71], a: [62, 67, 71, 74, 79, 74, 71, 67]}, {r: 38, p: [57, 62, 66, 69], a: [62, 66, 69, 74, 78, 74, 69, 66]}];
const LEAD = [[[83, 0], [79, 1.5], [78, 2.5]], [[76, 0], [79, 1.5], [83, 3]], [[86, 0], [83, 1.5], [79, 2.5]], [[81, 0], [78, 2], [74, 3]]];
/** kind: full (drive), peak (drive with the lead), calm (half time), slow (the bad charger: the beat can barely turn over). */
function groove(t0, beats, kind, c0 = 0) { for (let b = 0; b < beats; b++) { const t = t0 + b * BEAT, i = b % 4, ch = CH[(c0 + Math.floor(b / 4)) % 4], full = kind === 'full' || kind === 'peak', left = Math.min(4, beats - b);
  if (i === 0) pad(ch.p, t, left * BEAT, kind === 'slow' ? 0.2 : 0.23, full ? 0.95 : kind === 'calm' ? 0.55 : 0.08);
  if (kind === 'slow') { if (i === 0 || i === 2) kick(t, 0.2); bass(ch.r - 12, t, BEAT * 0.9, i % 2 ? 0.06 : 0.12); continue; }
  if (full || i % 2 === 0) kick(t, full ? 0.5 : 0.36);
  if (full ? i % 2 === 1 : i === 2) clap(t, full ? 0.32 : 0.2);
  for (const [o, m, l] of full ? [[0, 0, 0.4], [0.5, 12, 0.3], [0.75, 0, 0.22]] : [[0, 0, 0.85]]) bass(ch.r - 12 + m, t + o * BEAT, l * BEAT, full ? 0.24 : 0.19);
  for (let s = 0; s < 4; s++) { if (full) hat(t + s * BEAT / 4, s === 2 ? 0.13 : 0.055, s === 2 && i === 3); else if (s === 2) hat(t + s * BEAT / 4, 0.07);
    if (full || s % 2 === 0) pluck(ch.a[(i * 4 + s) % 8] + (kind === 'peak' && i > 1 ? 12 : 0), t + s * BEAT / 4, full ? 0.115 : 0.075, Math.sin((b * 4 + s) * 0.9) * 0.6); }
  if (kind === 'peak' && i === 0) LEAD[(c0 + Math.floor(b / 4)) % 4].forEach(([m, d]) => d < left && bell(m, t + d * BEAT, 0.08, d > 1 ? 0.3 : -0.3)); } }
function ending(at, end) { pad([52, 59, 64, 67, 71, 78], at, end - at - 0.6, 0.32, 0.7, 0.75); bass(28, at, 3, 0.26); kick(at, 0.6); [76, 79, 83, 88, 91].forEach((m, i) => bell(m, at + 0.1 + i * 0.13, 0.07, (i - 2) * 0.25, 2.4)); }

const STEM = process.env.STEM;
if (STEM !== 'music') {
// ── The picture's sounds, in film time. The short cut keeps the ones its pieces contain ──
const place = (t) => { if (!SHORT) return t; const g = cut.segments.find(([, from, len]) => t >= from - 0.01 && t < from + len - 0.02); return g ? g[0] + t - g[1] : null; };
const at = (t, f) => { const p = place(t); if (p !== null) f(p); };
const span = (a, b, f) => { if (!SHORT) return f(a, b); for (const [s, from, len] of cut.segments) { const x = Math.max(a, from), y = Math.min(b, from + len); if (y > x) f(s + x - from, s + y - from); } };
at(T.plugIn, (t) => { plugIn(t, true); [71, 76, 83].forEach((m, i) => bell(m, t + 0.12 + i * 0.1, 0.09, (i - 1) * 0.3, 1.2)); whoosh(t + 0.35, 1.4, 0.35, 1, 700); });
at(T.drop, (t) => { slosh(t, 2.2, 0.75); blip(t, 90, 34, 0.7, 0.55); for (let i = 0; i < 22; i++) blip(t + 1.2 * (i / 22) ** 1.5, 1300 + i * 70, 1500 + i * 70, 0.018, 0.045, Math.sin(i) * 0.5); });
span(T.drop + 0.2, T.unplugFast, (a, b) => bubbles(a, b, 16, 0.32)); at(T.unplugFast, unplug); at(T.unplugFast - 0.45, (t) => whoosh(t, 0.9, 0.25, -1));
at(T.plugSlow, (t) => plugIn(t, false)); span(T.plugSlow + 0.4, T.unplugSlow, (a, b) => bubbles(a, b, 3, 0.34)); at(T.unplugSlow, unplug);
at(T.plugFast, (t) => { plugIn(t, true); slosh(t, 2, 0.7); blip(t, 90, 34, 0.7, 0.5); }); span(T.plugFast + 0.1, T.climb[1] + 0.3, (a, b) => bubbles(a, b, 18, 0.32)); span(T.climb[1] + 0.3, T.unplug, (a, b) => bubbles(a, b, 8, 0.22));
for (let i = 0; i <= 18; i++) at(T.climb[0] + (T.climb[1] - T.climb[0]) * (i / 18), (t) => pluck([64, 66, 67, 71, 74, 76, 78, 79, 83, 86, 88][Math.floor(i * 10 / 18)] + 0, t, 0.1, (i / 9 - 1) * 0.6, 0.5));
at(T.alarm, alarm); at(T.unplug, (t) => { unplug(t); slosh(t, 1.6, 0.4); }); at(T.unplug - 0.7, (t) => whoosh(t, 0.8, 0.22, -1)); at(T.unplug + 0.8, (t) => whoosh(t, 1.1, 0.22));
at(T.usage, (t) => { blip(t, 900, 700, 0.03, 0.14); whoosh(t, 0.7, 0.2); }); T.bands.forEach((b, i) => at(b, (t) => mallet([64, 67, 71, 74, 79][i], t, 0.3)));
at(T.health, (t) => { blip(t, 900, 700, 0.03, 0.14); slosh(t + 0.1, 1.5, 0.5); whoosh(t, 1.2, 0.3, 1, 700); }); for (let i = 0; i < 8; i++) at(T.hatch + i * 0.062, (t) => scratch(t, i)); at(T.hatch + 0.9, (t) => whoosh(t, 1.2, 0.22, -1));
at(T.home, (t) => { blip(t, 900, 700, 0.03, 0.14); whoosh(t - 0.05, 1.1, 0.3, -1); }); T.widgets.forEach((w, i) => at(w, (t) => { blip(t + 0.05, 380 + i * 70, 760 + i * 120, 0.09, 0.42, i % 2 ? 0.3 : -0.3, 0.4); })); at(T.card, (t) => blip(t + 0.05, 500, 1100, 0.11, 0.45, 0, 0.4)); at(T.card + 0.8, (t) => whoosh(t, 0.7, 0.14, -1, 1300));
} const flood = SHORT ? 17.4 : T.flood[0], logo = SHORT ? cut.segments[4][0] + T.logo - cut.segments[4][1] : T.logo; if (STEM !== 'music') { slosh(flood, 2, 1); whoosh(flood, logo - flood + 0.2, 0.7, 1, 500); bubbles(flood + 0.2, logo + 0.5, 30, 0.13); bubbles(logo + 0.5, DURATION - 0.8, 6, 0.07); blip(logo, 95, 32, 1.1, 0.6); }

// ── The arrangement ──
if (STEM === 'fx') {} else if (SHORT) { swell(0, 2.4, 0.12); pad(CH[0].p, 0, 2.2, 0.2, 0.3); riser(0.7, 2.4, 0.2); groove(2.4, 6, 'full', 0); groove(6, 2, 'slow', 1); riser(7.2, 8.4, 0.2); groove(8.4, 4, 'peak', 2); groove(10.8, 4, 'full', 3); groove(13.2, 2, 'calm', 0); groove(14.4, 5, 'peak', 1); ending(logo, DURATION); }
else { swell(0, 4.2, 0.13); pad(CH[0].p, 0.2, 2.6, 0.17, 0.12); pad(CH[1].p, 3, 1.4, 0.18, 0.2); [71, 74, 78].forEach((m, i) => bell(m, 0.8 + i * 0.6, 0.05, (i - 1) * 0.4, 1.8)); pad(CH[3].p, 4.4, 1.5, 0.24, 0.6); riser(4.4, 6, 0.2);
  const B = (n) => T.drop + n * 4 * BEAT; groove(B(0), 8, 'full', 0); groove(B(2), 6, 'slow', 2); riser(14.5, 15.6, 0.22); groove(B(4), 4, 'peak', 0); groove(B(5), 4, 'full', 1); groove(B(6), 4, 'calm', 2); groove(B(7), 8, 'calm', 0); groove(B(9), 8, 'full', 2); groove(B(11), 8, 'calm', 0); groove(B(13), 7, 'peak', 2); ending(logo, DURATION); }

// ── Mix ──
for (let i = 0; i < N; i++) { L[i] *= 0.62 + 0.38 * duck[i]; R[i] *= 0.62 + 0.38 * duck[i]; }
// Reverb: a small Freeverb (8 combs and 4 all-passes per side), pre-delay 18 ms.
function freeverb(inp, spread) {
  const combs = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617].map((d) => ({buf: new Float32Array(d + spread), i: 0, store: 0}));
  const aps = [556, 441, 341, 225].map((d) => ({buf: new Float32Array(d + spread), i: 0}));
  const out = new Float32Array(N);
  const pre = Math.floor(0.018 * SR);
  const feedback = 0.86, damp = 0.32;
  for (let n = 0; n < N; n++) {
    const x = (n >= pre ? inp[n - pre] : 0) * 0.015;
    let y = 0;
    for (const c of combs) {
      const o = c.buf[c.i];
      c.store = o * (1 - damp) + c.store * damp;
      c.buf[c.i] = x + c.store * feedback;
      c.i = (c.i + 1) % c.buf.length;
      y += o;
    }
    for (const a of aps) {
      const b = a.buf[a.i];
      a.buf[a.i] = y + b * 0.5;
      a.i = (a.i + 1) % a.buf.length;
      y = b - y;
    }
    out[n] = y;
  }
  return out;
}
const wetL = freeverb(revL, 0), wetR = freeverb(revR, 23); let peak = 0;
for (let i = 0; i < N; i++) { const t = i / SR, g = smooth(t, 0, SHORT ? 0.05 : 0.5) * (1 - smooth(t, DURATION - 1.6, DURATION - 0.05)); L[i] = Math.tanh((L[i] + wetL[i] * 0.85) * 1.15) * g; R[i] = Math.tanh((R[i] + wetR[i] * 0.85) * 1.15) * g; peak = Math.max(peak, Math.abs(L[i]), Math.abs(R[i])); }
if (STEM) peak = 0.89; const data = Buffer.alloc(N * 4 + 44); data.write('RIFF', 0); data.writeUInt32LE(36 + N * 4, 4); data.write('WAVEfmt ', 8); data.writeUInt32LE(16, 16); data.writeUInt16LE(1, 20); data.writeUInt16LE(2, 22); data.writeUInt32LE(SR, 24); data.writeUInt32LE(SR * 4, 28); data.writeUInt16LE(4, 32); data.writeUInt16LE(16, 34); data.write('data', 36); data.writeUInt32LE(N * 4, 40);
for (let i = 0; i < N; i++) { data.writeInt16LE(Math.round(L[i] / peak * 0.89 * 32767), 44 + i * 4); data.writeInt16LE(Math.round(R[i] / peak * 0.89 * 32767), 46 + i * 4); }
writeFileSync(join(here, '../public', (SHORT ? 'short' : 'film') + (STEM ? '-' + STEM : '') + '.wav'), data); console.log(SHORT ? 'short' : 'film', DURATION, 's, peak', peak.toFixed(2));
