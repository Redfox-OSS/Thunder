import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {C, T, clamp, inOut, lerp, loadFonts, outCubic, outExpo, ramp, smooth} from './util';
import CUTS from './cuts.json';
import {battery} from './battery';
import {AppIcon, Phone} from './Phone';
loadFonts();
// Camera: the point on the phone (dp) held at (sx, sy) on the frame, at s pixels per dp, turned by rx, ry, rz degrees.
type Cam = {x: number; y: number; s: number; rx: number; ry: number; rz: number; sx: number; sy: number};
const cam = (x: number, y: number, s: number, rx = 0, ry = 0, rz = 0, sx = 1345, sy = 540): Cam => ({x, y, s, rx, ry, rz, sx, sy});
const MOVES: [number, number, Cam, Cam?][] = [ // [start, length, where to, where it drifts by the next move]
  [-1, 1, cam(180, 420, 1.16, 54, 0, -40, 1290, 500), cam(180, 520, 1.3, 47, 0, -24, 1320, 520)],
  [T.plugIn + 0.15, T.drop - T.plugIn - 0.15, cam(150, 316, 3.9, 0, 0, 0, 960), cam(150, 316, 4.05, 0, 0, 0, 960)],
  [T.drop + 0.5, 1.5, cam(180, 304, 2.5, 0, -5), cam(180, 304, 2.62, 0, 3)],
  [T.unplugFast - 0.5, 1.2, cam(180, 512, 1.4, 12, -20, 0), cam(180, 512, 1.46, 10, -11, 0)],
  [T.plugFast + 0.2, 1.3, cam(170, 330, 2.1, 6, 12, 0), cam(170, 310, 2.2, 5, 9)],
  [T.climb[0] + 0.6, 1.5, cam(180, 232, 2.35, 7, 9), cam(180, 232, 2.45, 5, 3)],
  [T.unplug - 0.75, 0.9, cam(180, 512, 1.42, 10, 16, 0)],
  [T.unplug + 0.75, 1.3, cam(180, 306, 2.5, 0, 5), cam(180, 306, 2.6, 0, -3)],
  [T.usage - 0.1, 0.9, cam(180, 330, 2.35, 3, -8), cam(180, 452, 2.2, 4, -3)],
  [T.health, 1.2, cam(128, 214, 4.6, 0, 0, 0, 1450), cam(128, 212, 4.8, 0, 0, 0, 1470)],
  [T.hatch + 0.9, 1.4, cam(180, 330, 2.4, 0, 6), cam(180, 336, 2.46, 0, 1)],
  [T.home - 0.1, 1.3, cam(180, 372, 1.5, 9, -20, 2), cam(180, 372, 1.58, 6, -8, 1)],
];
const blend = (a: Cam, b: Cam, k: number): Cam => ({x: lerp(a.x, b.x, k), y: lerp(a.y, b.y, k), s: Math.exp(lerp(Math.log(a.s), Math.log(b.s), k)), rx: lerp(a.rx, b.rx, k), ry: lerp(a.ry, b.ry, k), rz: lerp(a.rz, b.rz, k), sx: lerp(a.sx, b.sx, k), sy: lerp(a.sy, b.sy, k)});
function camera(t: number): Cam {
  let c = MOVES[0][2];
  MOVES.forEach(([at, len, to, drift], i) => { if (t < at) return; const next = MOVES[i + 1]?.[0] ?? T.flood[1], hold = drift ? blend(to, drift, ramp(t, at + len * 0.5, next + 1)) : to; c = blend(c, hold, inOut(ramp(t, at, at + len))); });
  return c;
}
/** The short cut plays pieces of the film back to back; every join lands on a beat. */
export const SHORT = CUTS.short.duration;
const toFilm = (s: number) => { const g = [...CUTS.short.segments].reverse().find(([at]) => s >= at)!; return g[1] + (s - g[0]); };
const SHORT_LINES: [number, number, string[], string?][] = [
  [0.1, 2.0, ['Your battery is', 'hiding things.']], [2.9, 5.7, ['See what’s', 'really going in.']], [6.1, 7.6, ['This charger is slow.'], '3.8 watts'], [8.4, 10.6, ['This one isn’t.'], '23.9 watts'],
  [11.1, 14.1, ['Get told at 80%.']], [14.5, 17.3, ['Find the apps', 'that drained it.']]];
const LINES: [number, number, string[], string?][] = [
  [0.7, 4.3, ['Your battery is', 'hiding things', 'from you.']],
  [7.2, 10.4, ['See what’s', 'really going in.']],
  [T.plugSlow, T.unplugSlow + 0.1, ['This charger', 'is slow.'], '3.8 watts'],
  [T.plugFast, 17.9, ['This one', 'isn’t.'], '23.9 watts'],
  [T.climb[0] + 0.6, T.unplug - 0.5, ['Get told', 'at 80%.']],
  [T.unplug + 0.9, T.usage - 0.3, ['Know how long', 'it will last.']],
  [T.usage + 0.3, T.health - 0.3, ['Find the apps', 'that drained it.']],
  [T.health + 0.6, T.home - 0.3, ['Measure what', 'it still holds.']],
  [T.home + 0.5, T.flood[0] + 0.1, ['Keep it', 'in sight.']],
];
const Line: React.FC<{t: number; tall?: boolean}> = ({t, tall}) => <>{(tall ? SHORT_LINES : LINES).filter(([a, b]) => t >= a && t < b + 0.35).map(([a, b, rows, sub]) => { const out = smooth(ramp(t, b, b + 0.3)); let k = 0; return (
  <div key={a} style={{position: 'absolute', left: tall ? 72 : 112, top: tall ? 64 : 0, bottom: tall ? undefined : 0, width: tall ? 940 : 760, display: 'flex', flexDirection: 'column', justifyContent: 'center', opacity: 1 - out, transform: `translateY(${-out * 26}px)`, filter: `blur(${out * 6}px)`}}>
    {rows.map((r) => <div key={r} style={{font: tall ? '500 98px/106px Inter' : '500 100px/108px Inter', letterSpacing: '-.04em', color: C.text, whiteSpace: 'nowrap'}}>{r.split(' ').map((w, i) => { const p = outExpo(ramp(t, a + k++ * 0.075, a + k * 0.075 + 0.75)); return <span key={i} style={{display: 'inline-block', marginRight: '.24em', opacity: clamp(p * 1.4), transform: `translateY(${(1 - p) * 54}px)`, filter: `blur(${(1 - p) * 9}px)`}}>{w}</span>; })}</div>)}
    {sub && <div style={{font: '300 46px/60px Inter', letterSpacing: '-.02em', color: C.soft, marginTop: tall ? 6 : 20, opacity: outCubic(ramp(t, a + 0.45, a + 0.9))}}>{sub}</div>}
  </div>); })}</>;

const big = (y: number, amp: number, c: number, ph: number) => { let d = 'M0 1400'; for (let i = 0; i <= 160; i++) d += `L${i * 12} ${(y + amp * Math.sin((i / 160) * c * 6.283 + ph) + amp * 0.35 * Math.sin((i / 160) * c * 14 + ph * 1.7)).toFixed(1)}`; return d + 'L1920 1400Z'; };
const End: React.FC<{t: number; end: number; tall?: boolean}> = ({t, end, tall}) => { const H = tall ? 1350 : 1080, k0 = tall ? 0.86 : 1; if (t < T.flood[0]) return null; const p = inOut(ramp(t, T.flood[0], T.flood[1])), y = lerp(H + 100, -130, p), a = 46 * (1 - 0.4 * p), it = (i: number, d = 34): React.CSSProperties => { const k = outExpo(ramp(t, T.logo + i * 0.13, T.logo + i * 0.13 + 0.9)); return {opacity: clamp(k * 1.3), transform: `translateY(${(1 - k) * d}px)`}; }; const pop = ramp(t, T.logo, T.logo + 0.9), sc = 1 - Math.exp(-6 * pop) * Math.cos(pop * 9) * (1 - pop) * 0.5;
  return <AbsoluteFill><svg width="1920" height={H} style={{position: 'absolute'}}><defs><linearGradient id="eg" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="#B7E3A5" /><stop offset=".45" stopColor="#6FCB92" /><stop offset="1" stopColor="#3E9468" /></linearGradient><radialGradient id="ep" cx=".95" cy=".05" r=".8"><stop offset="0" stopColor={C.partner} stopOpacity=".45" /><stop offset="1" stopColor={C.partner} stopOpacity="0" /></radialGradient><clipPath id="ec"><path d={big(y, a, 1.15, t * 4.2)} /></clipPath></defs>
      <path d={big(y - 46, a, 0.85, -t * 3.4 + 1)} fill="#9BDDB3" opacity=".38" /><g clipPath="url(#ec)"><rect width="1920" height={H} fill="url(#eg)" /><rect width={tall ? 1080 : 1920} height={H} fill="url(#ep)" />
      {Array.from({length: 46}, (_, i) => { const s = (i * 0.6180339) % 1, sp = 0.10 + ((i * 53) % 10) / 55, fast = 1 + 2.4 * (1 - smooth(ramp(t, T.flood[1] - 0.4, T.flood[1] + 1.6))), q = (((t - T.flood[0]) * sp * fast + i * 0.37) % 1); return <circle key={i} cx={s * (tall ? 1080 : 1920) + Math.sin(t * 1.4 + i) * 12} cy={H + 40 - q * (H + 100)} r={5 + ((i * 37) % 9) * 2.6} fill="#F6FFF8" opacity={0.36 * clamp(q / 0.1) * clamp((1 - q) / 0.25)} />; })}</g></svg>
    {t >= T.logo && <AbsoluteFill style={{alignItems: 'center', justifyContent: 'center', color: C.ink, zoom: k0} as React.CSSProperties}>
      <div style={{width: 190, height: 190, borderRadius: 46, overflow: 'hidden', transform: `scale(${sc})`, opacity: clamp(pop * 8), boxShadow: '0 30px 70px rgba(4,35,26,.35)'}}><AppIcon size={190} bg="#111112" /></div>
      <div style={{...it(1), font: '500 148px/160px Inter', letterSpacing: '-.045em', marginTop: 26}}>Thunder</div>
      <div style={{...it(2), font: '500 42px/54px Inter', letterSpacing: '-.02em', marginTop: 4}}>See what your battery is really doing.</div>
      <div style={{...it(4), font: '500 28px/38px Inter', marginTop: 40, color: '#063626'}}>No internet permission. Nothing leaves your phone.</div></AbsoluteFill>}
    <AbsoluteFill style={{background: '#000', opacity: smooth(ramp(t, end - 0.7, end - 0.05))}} /></AbsoluteFill>; };

export const Film: React.FC<{bare?: boolean; at?: number; tall?: boolean}> = ({bare, at, tall}) => {
  const f = useCurrentFrame(), {fps} = useVideoConfig(), own = f / fps, t = at ?? (tall ? toFilm(own) : own), c = camera(t), b = battery(t);
  if (tall) { const wide = t > T.plugIn + 1.5 ? smooth(clamp((2.05 - c.s) / 0.5)) : 0; c.sx = 540 + (c.sx - 1345) * 0.4 * (t < 5 ? 1 : 0); c.sy = lerp(lerp(850, 905, clamp((2.6 - c.s) / 0.6)), 838, wide); c.s = Math.min(3.05, c.s * lerp(1, 0.97, wide)); }
  const hit = [T.drop, T.plugFast].reduce((a, h) => a + (t >= h ? Math.exp(-(t - h) * 5) : 0), 0), shake = hit * Math.sin(t * 70) * 3, light = clamp(ramp(t, T.plugIn, T.plugIn + 0.6)) * (0.55 + 0.45 * b.charging) + hit * 0.5;
  return <AbsoluteFill style={{background: '#070808', overflow: 'hidden'}}>
    {!bare && <Audio src={staticFile(tall ? 'short.m4a' : 'film.m4a')} />}
    <AbsoluteFill style={{background: `radial-gradient(60% 75% at ${tall ? 50 : 70}% ${tall ? 62 : 50}%, #1b1e1d 0%, #0d0f0e 55%, #070808 100%)`, opacity: tall ? 1 : smooth(ramp(t, 0, 1.2))}} />
    <AbsoluteFill style={{background: `radial-gradient(${tall ? 80 : 46}% ${tall ? 50 : 62}% at ${tall ? 50 : 70}% ${tall ? 64 : 58}%, rgba(92,194,138,.26), rgba(92,194,138,0) 100%)`, opacity: light}} />
    {t < T.flood[1] + 0.1 && <AbsoluteFill style={{perspective: 2600, perspectiveOrigin: `${c.sx}px ${c.sy}px`, opacity: tall ? smooth(ramp(own, 0, 0.25)) : smooth(ramp(t, 0.1, 1.3))}}>
      <div style={{position: 'absolute', left: c.sx, top: c.sy + shake, width: 0, height: 0, transformStyle: 'preserve-3d', transform: `rotateX(${c.rx}deg) rotateY(${c.ry}deg) rotateZ(${c.rz}deg) scale3d(${c.s / 3},${c.s / 3},${c.s / 3})`}}>
        <div style={{position: 'absolute', left: -c.x, top: -c.y, width: 360, height: 780, zoom: 3, transformStyle: 'preserve-3d'} as React.CSSProperties}><Phone t={t} /></div></div></AbsoluteFill>}
    {!bare && <><AbsoluteFill style={{background: tall ? 'linear-gradient(180deg, rgba(7,8,8,1) 0%, rgba(7,8,8,.98) 22%, rgba(7,8,8,0) 31%)' : 'linear-gradient(90deg, rgba(7,8,8,.92) 0%, rgba(7,8,8,.75) 30%, rgba(7,8,8,0) 46%)', opacity: tall ? 1 : smooth(ramp(t, T.drop + 0.6, T.drop + 1.4))}} /><Line t={tall ? own : t} tall={tall} /></>}
    <AbsoluteFill style={{background: C.soft, opacity: 0.22 * [T.plugIn, T.drop, T.plugFast].reduce((a, h) => a + (t >= h ? Math.exp(-(t - h) * 11) : 0), 0), mixBlendMode: 'screen'}} />
    <End t={t} tall={tall} end={tall ? toFilm(SHORT) : T.duration} />
  </AbsoluteFill>;
};
