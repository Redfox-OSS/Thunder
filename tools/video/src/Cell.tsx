import React from 'react';
import {C, clamp, mix} from './util';
// Thunder's battery cell, ported from ui/kit/Cell.kt: two waves, light inside the liquid, bubbles, level marks. Units are dp.
const wavePath = (w: number, h: number, y: number, amp: number, cycles: number, phase: number, tilt = 0) => {
  let d = `M0 ${h}`; for (let i = 0; i <= 80; i++) { const x = (w * i) / 80; d += `L${x.toFixed(2)} ${(y + amp * Math.sin((x / w) * cycles * 6.28318 + phase * 6.28318) + tilt * (i / 80 - 0.5)).toFixed(2)}`; }
  return d + `L${w} ${h}Z`;
};
export type Band = {f: number; color: string; drop: number};
export const Cell: React.FC<{w?: number; h?: number; level: number; charging: number; wave: number; flow: number; slosh?: number; tilt?: number; health?: number; lost?: number; bands?: Band[]; bandsOpacity?: number; label?: React.ReactNode; id?: string}> =
({w = 112, h = 300, level, charging, wave, flow, slosh = 0, tilt = 0, health = 0, lost = 0, bands, bandsOpacity = 1, label, id = 'c'}) => {
  const head = 0.93 + 0.07 * health, top = h * (1 - level * head), surf = mix(mix(C.main, C.soft, 0.35), C.soft, charging), floor = mix(C.main, C.deep, 0.45);
  const amp = 4.5 * (0.7 + 0.3 * charging) * (1 + slosh), front = wavePath(w, h, top, amp, 1.15, wave, tilt * 16);
  const liquid = level > 0.005;
  return (
    <div style={{position: 'relative', width: w, height: h}}>
      <svg width={w} height={h} viewBox={`0 0 ${w} ${h}`} style={{position: 'absolute', inset: 0, borderRadius: 18, display: 'block', overflow: 'hidden', background: C.surface}}>
        <defs>
          <linearGradient id={id + 'g'} gradientUnits="userSpaceOnUse" x1="0" x2="0" y1={top - amp} y2={h}><stop offset="0" stopColor={surf} /><stop offset=".5" stopColor={C.main} /><stop offset="1" stopColor={floor} /></linearGradient>
          <radialGradient id={id + 'p'} gradientUnits="userSpaceOnUse" cx={w * 0.95} cy={top + w * 0.15} r={w * 1.1}><stop offset="0" stopColor={C.partner} stopOpacity=".42" /><stop offset="1" stopColor={C.partner} stopOpacity="0" /></radialGradient>
          <radialGradient id={id + 's'} gradientUnits="userSpaceOnUse" cx={w * 0.1} cy={h * 0.92} r={w * 0.9}><stop offset="0" stopColor={surf} stopOpacity=".3" /><stop offset="1" stopColor={surf} stopOpacity="0" /></radialGradient>
          <clipPath id={id + 'c'}><path d={front} /></clipPath>
        </defs>
        {lost > 0 && <g clipPath={`inset(0 0 0 0)`}>
          <clipPath id={id + 'l'}><rect width={w} height={h * 0.046 * lost} /></clipPath>
          <g clipPath={`url(#${id}l)`}>{Array.from({length: 40}, (_, i) => <line key={i} x1={-60 + i * 9} y1={20} x2={-60 + i * 9 + 24} y2={-4} stroke={C.text} strokeOpacity=".16" strokeWidth="3" />)}</g>
          <line x1="0" x2={w * lost} y1={h * 0.046} y2={h * 0.046} stroke={C.text} strokeOpacity=".5" strokeDasharray="5 5" />
        </g>}
        {liquid && <>
          <path d={wavePath(w, h, top - amp * 0.6, amp * 0.85, 0.85, -wave * 0.8 + 0.35, -tilt * 10)} fill={surf} opacity=".38" />
          <path d={front} fill={`url(#${id}g)`} />
          <g clipPath={`url(#${id}c)`}><rect width={w} height={h} fill={`url(#${id}p)`} /><rect width={w} height={h} fill={`url(#${id}s)`} />
            {Array.from({length: 10}, (_, i) => { const s = (i * 0.7548777) % 1, p = (flow * (0.6 + (i % 4) * 0.15) + s * 2.3) % 1; return <circle key={i} cx={w * (0.12 + s * 0.76) + Math.sin(flow * 4 + i) * 3} cy={h - p * (h - top)} r={1 + (i % 3) * 0.5} fill={C.text} opacity={(1 - charging) * 0.22 * clamp(p / 0.2) * clamp((1 - p) / 0.2)} />; })}
            {charging > 0 && Array.from({length: 14}, (_, i) => { const s = i * 0.6180339, p = (flow * (0.7 + ((i * 53) % 10) / 16) + s * 1.7) % 1, span = Math.max(0, h - top - 12); return <circle key={i} cx={14 + (s % 1) * (w - 28) + Math.sin((flow * 3 + i) * 1.3) * 2} cy={h - 6 - p * span} r={1.6 + ((i * 37) % 7) / 2.4} fill={C.text} opacity={charging * 0.55 * clamp(p / 0.15) * clamp((1 - p) / 0.2)} />; })}
          </g>
        </>}
        {bands && bandsOpacity > 0 && (() => { const sum = bands.reduce((a, b) => a + b.f, 0); let y = h; return <g opacity={bandsOpacity}>{bands.map((b, i) => { const bh = (h * 0.8 * b.f) / sum; y -= bh; return b.drop > 0 && <rect key={i} x="0" y={y - (1 - b.drop) * (y + bh + 20)} width={w} height={bh - 2} fill={b.color} />; })}</g>; })()}
        {Array.from({length: 9}, (_, i) => { const y = h * (1 - (i + 1) / 10), l = i === 4 ? 12 : 6; return <line key={i} x1={w - 8 - l} x2={w - 8} y1={y} y2={y} stroke={C.text} strokeOpacity={i === 4 ? 0.3 : 0.18} strokeLinecap="round" />; })}
      </svg>
      <div style={{position: 'absolute', inset: 0, borderRadius: 18, boxShadow: 'inset 0 0 0 1px rgba(255,255,255,.10)'}} />
      {label && <div style={{position: 'absolute', left: 0, right: 0, textAlign: 'center', top: (() => { const y = top - 40 - 10; return y < 10 ? top + 12 : y; })()}}>{label}</div>}
    </div>
  );
};
