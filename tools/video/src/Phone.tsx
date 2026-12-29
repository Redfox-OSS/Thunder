import React from 'react';
import {C, T, clamp, int, lerp, mix, outCubic, outExpo, ramp, smooth} from './util';
import {battery} from './battery';
import {Cell} from './Cell';
// The phone and Thunder's screens, laid out in the app's own dp (360 x 780).
const icons = {
  now: 'M6,4h3a2,2 0 0 1 2,2v3a2,2 0 0 1 -2,2h-3a2,2 0 0 1 -2,-2v-3a2,2 0 0 1 2,-2z M15,4h3a2,2 0 0 1 2,2v3a2,2 0 0 1 -2,2h-3a2,2 0 0 1 -2,-2v-3a2,2 0 0 1 2,-2z M6,13h3a2,2 0 0 1 2,2v3a2,2 0 0 1 -2,2h-3a2,2 0 0 1 -2,-2v-3a2,2 0 0 1 2,-2z M15,13h3a2,2 0 0 1 2,2v3a2,2 0 0 1 -2,2h-3a2,2 0 0 1 -2,-2v-3a2,2 0 0 1 2,-2z',
  charging: 'M13,3 L5,13.5 L11,13.5 L10,21 L18,10.5 L12,10.5 Z', usage: 'M12,3 A9,9 0 1 0 21,12 L12,12 Z M15,3.5 A9,9 0 0 1 20.5,9 L15,9 Z',
  health: 'M12,20 C12,20 4.5,15.6 4.5,10 A4.5,4.5 0 0 1 12,7 A4.5,4.5 0 0 1 19.5,10 C19.5,15.6 12,20 12,20 Z', history: 'M12,3.5 A8.5,8.5 0 1 1 3.5,12 M3.5,12 L3.5,7.5 M3.5,12 L7,10 M12,7.5 L12,12 L15,14',
  gear: 'M12.2 2.5h-.4a2 2 0 0 0-2 2v.2a2 2 0 0 1-1 1.7l-.4.3a2 2 0 0 1-2 0l-.2-.1a2 2 0 0 0-2.7.7l-.2.4a2 2 0 0 0 .7 2.7l.2.1a2 2 0 0 1 1 1.7v.5a2 2 0 0 1-1 1.8l-.2.1a2 2 0 0 0-.7 2.7l.2.4a2 2 0 0 0 2.7.7l.2-.1a2 2 0 0 1 2 0l.4.3a2 2 0 0 1 1 1.7v.2a2 2 0 0 0 2 2h.4a2 2 0 0 0 2-2v-.2a2 2 0 0 1 1-1.7l.4-.3a2 2 0 0 1 2 0l.2.1a2 2 0 0 0 2.7-.7l.2-.4a2 2 0 0 0-.7-2.7l-.2-.1a2 2 0 0 1-1-1.8v-.5a2 2 0 0 1 1-1.7l.2-.1a2 2 0 0 0 .7-2.7l-.2-.4a2 2 0 0 0-2.7-.7l-.2.1a2 2 0 0 1-2 0l-.4-.3a2 2 0 0 1-1-1.7v-.2a2 2 0 0 0-2-2z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z',
};
const Icon: React.FC<{d: string; size?: number; color?: string; w?: number}> = ({d, size = 24, color = C.dim, w = 1.75}) => <svg width={size} height={size} viewBox="0 0 24 24" style={{display: 'block'}}><path d={d} fill="none" stroke={color} strokeWidth={w} strokeLinecap="round" strokeLinejoin="round" /></svg>;
const Readout: React.FC<{label: string; value: string; unit?: string; accent?: number}> = ({label, value, unit, accent = 0}) => (
  <div><div style={{font: '500 13px/18px Inter', color: accent > 0.5 ? C.soft : C.dim}}>{label}</div>
    <div style={{display: 'flex', alignItems: 'flex-end', whiteSpace: 'nowrap', marginTop: 1}}><span style={{font: '300 32px/36px Inter', letterSpacing: '-.03em', color: C.text}}>{value}</span>{unit && <span style={{font: '400 15px/21px Inter', color: C.dim, margin: '0 0 3px 5px'}}>{unit}</span>}</div></div>);
const Rows: React.FC<{items: [string, string, string?][]; accent?: number}> = ({items, accent = 0}) => <div style={{position: 'absolute', left: 156, top: 151, height: 300, display: 'flex', flexDirection: 'column', justifyContent: 'space-between'}}>{items.map(([l, v, u], i) => <Readout key={i} label={l} value={v} unit={u} accent={i === 0 ? accent : 0} />)}</div>;
const Sentence: React.FC<{children: React.ReactNode}> = ({children}) => <div style={{position: 'absolute', left: 20, right: 20, top: 474, font: '400 15px/21px Inter', color: C.dim}}>{children}</div>;
const B: React.FC<{children: React.ReactNode}> = ({children}) => <span style={{color: C.text, fontWeight: 500}}>{children}</span>;
const Title: React.FC<{children: string}> = ({children}) => <div style={{position: 'absolute', left: 20, top: 93, font: '500 28px/34px Inter', letterSpacing: '-.02em', color: C.text}}>{children}</div>;
const Section: React.FC<{children: string; y: number}> = ({children, y}) => <div style={{position: 'absolute', left: 24, top: y, font: '500 15px/20px Inter', color: C.text}}>{children}</div>;
const card: React.CSSProperties = {position: 'absolute', background: C.surface, borderRadius: 22, boxShadow: 'inset 0 0 0 1px rgba(255,255,255,.07)'};
const Tile: React.FC<{x: number; label: string; value: string; unit: string; note: string; y?: number}> = ({x, label, value, unit, note, y = 568}) => <div style={{...card, left: x, top: y, width: 156, height: 118, padding: 16}}><div style={{font: '500 13px/18px Inter', color: C.dim}}>{label}</div><div style={{marginTop: 14, color: C.text, font: '300 26px/30px Inter', letterSpacing: '-.02em'}}>{value}<span style={{font: '400 13px/18px Inter', color: C.dim, letterSpacing: 0}}> {unit}</span></div><div style={{font: '400 13px/18px Inter', color: C.dim, marginTop: 2}}>{note}</div></div>;

export const APPS: [string, string, number, string, string][] = [
  ['Browser', '1 h 5 m', 412, '#4C8DF6', 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18'], ['Videos', '48 m', 388, '#E8505B', 'M9 6.5v11l9-5.5z'], ['Messages', '37 m', 201, '#35B56A', 'M4 6h16v10H11l-4 4v-4H4z'], ['Maps', '22 m', 176, '#E3A33B', 'M12 21s6-6.2 6-11a6 6 0 0 0-12 0c0 4.800 6 11 6 11zM12 12.200a2.200 2.200 0 1 0 0-4.400 2.200 2.200 0 0 0 0 4.400z'], ['Music', '18 m', 94, '#9A7BF0', 'M9 18V6l10-2v11M9 18a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM19 15a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z']];
const bandColor = [mix(C.main, C.deep, 0.35), C.main, mix(C.main, C.soft, 0.3), mix(C.main, C.soft, 0.55), mix(C.main, C.soft, 0.8)];
const show = (t: number, a: number, b: number) => clamp(ramp(t, a, a + 0.28) - ramp(t, b - 0.02, b + 0.2));

const Status: React.FC<{t: number}> = ({t}) => { const b = battery(t), charging = b.plugged; return (
  <div style={{position: 'absolute', left: 0, right: 0, top: 0, height: 34, color: C.text, zIndex: 5}}>
    <span style={{position: 'absolute', left: 24, top: 9, font: '600 14px/18px Inter'}}>9:41</span>
    <span style={{position: 'absolute', left: 60, top: 9, width: 26, textAlign: 'center', font: '700 9px/9px Inter'}}>{Math.round(Math.abs(b.ma))}<br /><span style={{fontSize: 6.5}}>mA</span></span>
    <svg width="54" height="16" viewBox="0 0 54 16" style={{position: 'absolute', right: 20, top: 10}}><path d="M2 6a9 9 0 0 1 13 0L8.500 13z" fill={C.text} /><rect x="24" y="2" width="28" height="12" rx="6" fill="rgba(243,242,239,.3)" /><rect x="24" y="2" width={28 * Math.max(0.3, b.level)} height="12" rx="6" fill={charging ? C.main : C.text} /></svg>
  </div>); };

const Home: React.FC<{t: number}> = ({t}) => {
  const b = battery(t), W = (i: number): React.CSSProperties => { const p = outExpo(ramp(t, T.widgets[i], T.widgets[i] + 0.7)); return {...card, position: 'absolute', left: i % 2 ? 184 : 20, top: i < 2 ? 210 : 340, width: 156, height: 118, padding: '14px 16px', opacity: clamp(p * 1.6), transform: `translateY(${(1 - p) * 40}px) scale(${0.9 + 0.1 * p})`}; };
  const w = (i: number, l: string, v: string, u: string, n: string, bar?: number) => <div key={i} style={W(i)}><div style={{font: '500 13px/17px Inter', color: C.dim}}>{l}</div><div style={{font: '400 34px/39px Inter', color: C.text, letterSpacing: '-.02em'}}>{v}<span style={{fontSize: 15, color: C.dim, letterSpacing: 0}}> {u}</span></div><div style={{font: '400 12px/16px Inter', color: C.dim}}>{n}</div>{bar && <div style={{marginTop: 7, height: 6, borderRadius: 3, background: C.high}}><div style={{width: `${bar * 100}%`, height: 6, borderRadius: 3, background: l === 'Health' ? C.main : C.soft}} /></div>}</div>;
  const c = outExpo(ramp(t, T.card, T.card + 0.8)), drag = smooth(ramp(t, T.card + 0.75, T.card + 1.5));
  return <div style={{position: 'absolute', inset: 0, background: 'radial-gradient(120% 60% at 85% 8%, #4f7f6d 0%, rgba(79,127,109,0) 70%), radial-gradient(130% 70% at 0% 100%, #15382d 0%, rgba(21,56,45,0) 75%), linear-gradient(#1b3a3a, #0c1917)'}}>
    <div style={{position: 'absolute', left: 24, top: 72, color: C.text, font: '300 64px/70px Inter', letterSpacing: '-.04em'}}>9:41<div style={{font: '400 15px/20px Inter', letterSpacing: 0, color: C.dim, marginTop: 6}}>Tuesday, 29 December</div></div>
    {w(0, 'Battery', '62', '%', '10 h 42 m left', 0.62)}{w(1, 'Using', '2.2', 'W', `−${int(b.ma)} mA`)}{w(2, 'Temperature', '36.2', '°C', '3.88 V')}{w(3, 'Health', '95', '%', '5,723 mAh', 0.95)}
    <div style={{position: 'absolute', left: 26, right: 26, bottom: 44, display: 'flex', justifyContent: 'space-between'}}>
      {[1, 4, 2].map((k) => <div key={k} style={{width: 58, height: 58, borderRadius: 29, background: APPS[k === 1 ? 0 : k === 4 ? 4 : 2][3], display: 'grid', placeItems: 'center'}}><Icon d={APPS[k === 1 ? 0 : k === 4 ? 4 : 2][4]} color="#fff" size={28} /></div>)}
      <div style={{width: 58, height: 58, borderRadius: 29, overflow: 'hidden'}}><AppIcon size={58} /></div>
    </div>
    <div style={{position: 'absolute', left: lerp(212, 32, drag), top: lerp(500, 540, drag), width: 96, height: 100, borderRadius: 16, background: 'rgba(35,35,38,.94)', boxShadow: `inset 0 0 0 1px rgba(255,255,255,.11), 0 ${10 + 10 * Math.sin(drag * 3.14)}px ${26 + 18 * Math.sin(drag * 3.14)}px rgba(0,0,0,.4)`, opacity: clamp(c * 2), transform: `scale(${0.7 + 0.3 * c + 0.05 * Math.sin(drag * 3.14)})`, padding: '9px 12px', font: '400 15px/21px Inter', color: C.text}}>
      {[[`−${int(b.ma)}`, 'mA'], ['−2.2', 'W'], ['3.88', 'V'], ['36.2', '°C']].map(([v, u]) => <div key={u}>{v}<span style={{fontSize: 11, color: C.dim}}> {u}</span></div>)}<div style={{position: 'absolute', right: 11, top: 11, width: 7, height: 7, borderRadius: 4, background: C.faint}} /></div>
  </div>;
};
export const AppIcon: React.FC<{size: number; bg?: string}> = ({size, bg = '#63D687'}) => <svg width={size} height={size} viewBox="0 0 104 104" style={{display: 'block'}}><rect width="104" height="104" fill={bg} /><g fill="#fff" stroke="#fff" strokeLinejoin="round" strokeLinecap="round"><rect x="34" y="24" width="36" height="56" rx="9" fill="none" strokeWidth="7" /><path d="M54 37 L45 53 L52 53 L50 66 L59 50 L52 50 Z" strokeWidth="3.500" /></g></svg>;

const App: React.FC<{t: number}> = ({t}) => {
  const b = battery(t), now = show(t, -1, T.usage), use = show(t, T.usage, T.health), hea = show(t, T.health, 999);
  const w = Math.abs(b.ma) * (b.plugged ? 4.012 : 3.875) / 1000, bandsIn = T.bands.map((x) => outExpo(ramp(t, x - 0.18, x + 0.25)));
  const usedNow = APPS.reduce((a, x, i) => a + x[2] * outCubic(ramp(t, T.bands[i], T.bands[i] + 0.35)), 0), n = T.bands.filter((x) => t >= x).length;
  const liquid = b.level * (1 - smooth(ramp(t, T.usage, T.usage + 0.55))) + 0.954 * outCubic(ramp(t, T.health + 0.15, T.health + 1.1));
  const eta = !b.plugged ? '' : b.fast ? (t < T.climb[0] ? '39 m' : `${Math.max(14, Math.round(lerp(39, 14, ramp(t, T.climb[0], T.climb[1]))))} m`) : '3 h 28 m';
  const lvl = Math.round(b.level * 100), hp = outCubic(ramp(t, T.health + 0.2, T.health + 1.2)), page = (o: number): React.CSSProperties => ({position: 'absolute', inset: 0, opacity: o, transform: `translateX(${(1 - o) * 14}px)`});
  const tab = lerp(lerp(0, 2, smooth(ramp(t, T.usage - 0.12, T.usage + 0.3))), 3, smooth(ramp(t, T.health - 0.12, T.health + 0.3)));
  const pct = (v: number) => <span style={{color: C.text, font: '300 32px/36px Inter', letterSpacing: '-.03em'}}>{v}<span style={{font: '500 19px/24px Inter', color: C.dim}}> %</span></span>;
  return <div style={{position: 'absolute', inset: 0, background: C.bg}}>
    <div style={{position: 'absolute', right: 22, top: 49}}><Icon d={icons.gear} color={C.text} size={22} w={1.6} /></div>
    <div style={page(now)}><Title>Now</Title>
      <Rows accent={b.charging} items={[[b.plugged ? 'Charging' : 'Draining', (b.ma < 0 ? '−' : '') + int(b.ma), 'mA'], ['Power', w.toFixed(1), 'W'], ['Temperature', b.plugged ? '34.6' : '36.2', '°C'], ['Voltage', b.plugged ? '4.01' : '3.88', 'V']]} />
      <Sentence>{b.plugged ? <><B>{b.fast ? 'Fast charging.' : 'Slow charging.'}</B> Full in <B>{eta}</B>.</> : t > T.unplug ? <>At this rate, <B>10 h 42 m</B> left. Screen on uses <B>14.4%</B> an hour, screen off <B>2.0%</B>.</> : <>At this rate, <B>4 h 30 m</B> left.</>}</Sentence>
      <Section y={536}>{b.plugged ? 'Since plugged in' : 'Since unplugged'}</Section>
      <Tile x={20} label="Screen on" value={t > T.unplug ? '−14.4' : b.plugged ? '4 m' : '−14.4'} unit={b.plugged ? '' : '%/h'} note={b.plugged ? '380 mAh' : '1 h 48 m'} /><Tile x={184} label="Screen off" value={b.plugged ? '8 m' : '−2.0'} unit={b.plugged ? '' : '%/h'} note={b.plugged ? '770 mAh' : '4 h 5 m'} />
    </div>
    <div style={page(use)}><Title>Usage</Title>
      <Rows items={[['Used today', int(usedNow), 'mAh'], ['Of a full charge', (usedNow / 57.23).toFixed(1), '%'], ['Screen time', ['0 m', '1 h 5 m', '1 h 53 m', '2 h 30 m', '2 h 52 m', '3 h 10 m'][n]], ['Apps', String(n)]]} />
      <Sentence>{n > 0 && <span style={{opacity: outCubic(ramp(t, T.bands[4], T.bands[4] + 0.4))}}><B>Browser</B> used the most: <B>412 mAh</B> in 1 h 5 m.</span>}</Sentence><Section y={526}>App breakdown</Section>
      <div style={{...card, left: 20, top: 558, width: 320, height: 345}}>{APPS.map((a, i) => { const p = outExpo(ramp(t, T.bands[i], T.bands[i] + 0.6)); return <div key={i} style={{position: 'absolute', left: 16, right: 16, top: i * 64, height: 64, opacity: p, transform: `translateY(${(1 - p) * 22}px)`}}>
        <div style={{position: 'absolute', left: 0, top: 15, width: 34, height: 34, borderRadius: 17, background: a[3], display: 'grid', placeItems: 'center'}}><Icon d={a[4]} color="#fff" size={19} w={2} /></div><div style={{position: 'absolute', left: 23, top: 38, width: 12, height: 12, borderRadius: 6, background: bandColor[i], boxShadow: `0 0 0 2px ${C.surface}`}} />
        <div style={{position: 'absolute', left: 46, top: 12, font: '500 15px/20px Inter', color: C.text}}>{a[0]}<div style={{font: '400 13px/18px Inter', color: C.dim}}>{a[1]} on screen</div></div><div style={{position: 'absolute', right: 0, top: 22, font: '400 15px/20px Inter', color: C.dim}}>{a[2]} mAh</div>{i < 4 && <div style={{position: 'absolute', left: 46, right: -16, bottom: 0, height: 1, background: 'rgba(255,255,255,.06)'}} />}</div>; })}</div>
    </div>
    <div style={page(hea)}><Title>Health</Title>
      <Rows items={[['Health', String(Math.round(95 * hp)), '%'], ['Holds now', int(5723 * hp), 'mAh'], ['Built for', '6,000', 'mAh'], ['Cycles', '184']]} />
      <Sentence>The hatched band is the <B>277 mAh</B> your battery has lost since new. Measured from <B>5</B> full charges.</Sentence><Section y={556}>Capacity over time</Section>
      <div style={{...card, left: 20, top: 588, width: 320, height: 230}}><svg width="320" height="200" style={{position: 'absolute', top: 30}}><path d="M16 120L88 98L160 34L232 142L304 60" fill="none" stroke={C.main} strokeWidth="2" strokeDasharray="500" strokeDashoffset={500 * (1 - outCubic(ramp(t, T.health + 2.2, T.health + 3.6)))} strokeLinejoin="round" /></svg></div>
    </div>
    <div style={{position: 'absolute', left: 20, top: 151}}><Cell level={liquid} charging={b.charging} wave={b.wave} flow={b.flow} slosh={b.slosh} tilt={b.tilt} health={hea} lost={t < T.hatch - 0.05 ? 0 : outCubic(ramp(t, T.hatch, T.hatch + 0.5))} bands={t > T.usage - 0.1 && t < T.health + 0.6 ? APPS.map((a, i) => ({f: a[2], color: bandColor[i], drop: bandsIn[i]})) : undefined} bandsOpacity={1 - smooth(ramp(t, T.health, T.health + 0.45))}
      label={t < T.usage + 0.05 ? <span style={{opacity: outCubic(ramp(t, T.drop - 0.1, T.drop + 0.4)) * now}}>{pct(lvl)}</span> : t > T.health + 0.1 ? <span style={{opacity: hp}}>{pct(Math.round(95 * hp))}</span> : undefined} />
      {use > 0 && t > T.bands[0] && <div style={{position: 'absolute', left: 0, right: 0, top: 18, textAlign: 'center', opacity: use, font: '500 19px/24px Inter', color: C.text}}>{int(usedNow)}<span style={{font: '400 13px/18px Inter', color: C.dim}}> mAh</span></div>}
    </div>
    <div style={{position: 'absolute', left: 20, top: 689, width: 320, height: 64, borderRadius: 32, background: 'rgba(32,32,35,.94)', boxShadow: 'inset 0 0 0 1px rgba(255,255,255,.12), 0 12px 30px rgba(0,0,0,.45)'}}>
      <div style={{position: 'absolute', left: 6 + tab * 61.5, top: 6, width: 62, height: 52, borderRadius: 26, background: '#24402F'}} />{(['now', 'charging', 'usage', 'health', 'history'] as const).map((k, i) => <div key={k} style={{position: 'absolute', left: 6 + i * 61.5 + 20, top: 21}}><Icon d={icons[k]} size={22} color={Math.abs(tab - i) < 0.5 ? C.soft : C.dim} /></div>)}</div>
  </div>;
};

const Notice: React.FC<{t: number}> = ({t}) => { const p = outExpo(ramp(t, T.alarm - 0.05, T.alarm + 0.55)) * (1 - smooth(ramp(t, T.unplug - 0.55, T.unplug - 0.2))); if (p <= 0) return null; const ring = Math.sin((t - T.alarm) * 40) * Math.exp(-(t - T.alarm) * 5) * 3; return (
  <div style={{position: 'absolute', left: 10, top: 40, width: 340, height: 84, borderRadius: 26, background: '#2A2A2E', boxShadow: `inset 0 0 0 1px rgba(255,255,255,.12), 0 ${26 * p}px ${60 * p}px rgba(0,0,0,.6)`, transform: `translate3d(${ring}px, ${(1 - p) * -130}px, ${60 * p}px) scale(${1 + 0.06 * p})`, zIndex: 9}}>
    <div style={{position: 'absolute', left: 14, top: 20, width: 44, height: 44, borderRadius: 22, overflow: 'hidden'}}><AppIcon size={44} /></div><div style={{position: 'absolute', left: 70, top: 14, right: 14, color: C.text, font: '500 16px/21px Inter'}}>Charged to 80%<div style={{font: '400 13px/18px Inter', color: C.dim}}>You asked to know at 80%. Unplug now to go easy on the battery.</div></div></div>); };

const Cable: React.FC<{p: number; fast: boolean; t: number}> = ({p, fast, t}) => { if (p <= 0.001) return null; const body = fast ? '#E9ECE8' : '#3A3B3E', edge = fast ? '#B4BBB5' : '#232427', b = battery(t); return (
  <div style={{position: 'absolute', left: 180 - 60, top: 800 - 13, width: 120, height: 900, transform: `translate3d(0, ${(1 - p) * 300}px, -5px)`, opacity: clamp(p * 5)}}>
    <svg width="120" height="900" viewBox="0 0 120 900"><defs><linearGradient id={'cb' + fast} x1="0" x2="1"><stop offset="0" stopColor={edge} /><stop offset=".35" stopColor={body} /><stop offset="1" stopColor={edge} /></linearGradient></defs>
      <rect x="47" y="0" width="26" height="22" rx="4" fill="#AEB4B0" /><rect x="47" y="0" width="26" height="22" rx="4" fill="none" stroke="#6f7672" /><rect x="41" y="18" width="38" height="58" rx="11" fill={`url(#cb${fast})`} /><path d="M54 76h12l-1.500 26h-9z" fill={edge} /><rect x={fast ? 55 : 56.500} y="100" width={fast ? 10 : 7} height="800" fill={`url(#cb${fast})`} />
      {b.plugged && p > 0.98 && Array.from({length: 9}, (_, i) => { const y = 880 - ((b.flow * 260 + i * 95) % 860); return <rect key={i} x="58" y={y} width="4" height={fast ? 46 : 14} rx="2" fill={C.main} opacity={fast ? 0.85 : 0.6} />; })}
      <text x="60" y="53" textAnchor="middle" fontFamily="Inter" fontWeight="600" fontSize="13" fill={fast ? '#1E2A22' : '#D9DAD6'}>{fast ? '25W' : '5W'}</text></svg></div>); };

/** 0 out, 1 in. The plug eases up to the port, then snaps home. */
export const plugAt = (t: number, inAt: number, outAt: number) => { const a = ramp(t, inAt - 0.75, inAt); return clamp((a < 1 ? 0.9 * smooth(clamp(a / 0.82)) + 0.1 * clamp((a - 0.82) / 0.18) ** 3 : 1) - outCubic(ramp(t, outAt, outAt + 0.5))); };

export const Phone: React.FC<{t: number}> = ({t}) => {
  const wake = smooth(ramp(t, T.plugIn + 0.05, T.plugIn + 0.6)), home = smooth(ramp(t, T.home - 0.05, T.home + 0.45));
  return <div style={{position: 'absolute', left: -10, top: -10, width: 380, height: 800, transformStyle: 'preserve-3d'}}>
    <div style={{position: 'absolute', inset: 0, transformStyle: 'preserve-3d', left: 0}}>
      <div style={{position: 'absolute', left: 10, top: 0, transformStyle: 'preserve-3d'}}><Cable t={t} fast p={Math.max(plugAt(t, T.plugIn, T.unplugFast), plugAt(t, T.plugFast, T.unplug))} /><Cable t={t} fast={false} p={plugAt(t, T.plugSlow, T.unplugSlow)} /></div>
      {Array.from({length: 13}, (_, i) => <div key={i} style={{position: 'absolute', inset: i === 0 || i === 12 ? 0.8 : 0, borderRadius: 54, transform: `translateZ(${-i * 0.85}px)`, background: i === 0 ? '#0a0a0b' : i % 12 === 1 ? '#8b918d' : i > 10 ? '#3f4442' : '#5b615e', backfaceVisibility: 'visible'}} />)}
    </div>
    <div style={{position: 'absolute', inset: 0, borderRadius: 54, boxShadow: 'inset 0 0 0 1.500px #9aa19d, inset 0 0 0 3px #2a2c2b', background: '#060607', transform: 'translateZ(.4px)'}} />
    <div style={{position: 'absolute', left: 10, top: 10, width: 360, height: 780, borderRadius: 44, overflow: 'hidden', background: '#050506', transform: 'translateZ(.8px)'}}>
      <div style={{position: 'absolute', inset: 0, opacity: wake}}>
        {home > 0 && <div style={{position: 'absolute', inset: 0, transform: `scale(${1.12 - 0.12 * home})`}}><Home t={t} /></div>}
        {home < 1 && <div style={{position: 'absolute', inset: 0, opacity: 1 - ramp(home, 0.35, 1), transform: `scale(${1 - 0.45 * home}) translateY(${home * 120}px)`, borderRadius: 44 * Math.min(1, home * 4), overflow: 'hidden'}}><App t={t} /></div>}
        <Status t={t} />
      </div>
      <div style={{position: 'absolute', left: 174, top: 11, width: 12, height: 12, borderRadius: 6, background: '#000', boxShadow: 'inset 0 0 0 1.500px #17181a', zIndex: 8}} />
      {wake > 0 && <div style={{position: 'absolute', left: 120, right: 120, bottom: 7, height: 4, borderRadius: 2, background: C.text, opacity: 0.7 * wake}} />}
      <div style={{position: 'absolute', inset: 0, background: 'linear-gradient(115deg, rgba(255,255,255,.13) 0%, rgba(255,255,255,.03) 32%, rgba(255,255,255,0) 33%)', opacity: 1 - wake * 0.85}} />
    </div>
    <div style={{position: 'absolute', left: 10, top: 10, transformStyle: 'preserve-3d', transform: 'translateZ(2px)'}}><Notice t={t} /></div>
  </div>;
};
