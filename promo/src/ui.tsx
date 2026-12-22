import React from 'react';
import { useCurrentFrame } from 'remotion';
import { ease, useSpring } from './parts';

// The app's screens rebuilt as moving parts. One accent (the app's teal), everything else ink and white.
export const UI_FONT = "'Manrope', 'Noto Sans Devanagari', sans-serif";
export const INK = '#0F1728';
export const MUTED = '#6A7385';
export const LINE = '#E6E9EF';
export const ACCENT = '#0E8C7E';
export const SOFT = 'rgba(14,140,126,0.10)';
export const money = (n: number) => '₹' + Math.round(n).toLocaleString('en-IN');

/** The app's surface: a big rounded white panel that floats. */
export const Panel: React.FC<{ w: number; h?: number; style?: React.CSSProperties; dark?: boolean; children?: React.ReactNode }> = ({ w, h, style, dark, children }) => (
  <div style={{
    position: 'absolute', width: w, height: h, borderRadius: 56, background: dark ? 'rgba(20,26,40,0.92)' : 'rgba(255,255,255,0.94)', color: dark ? '#fff' : INK,
    boxShadow: dark ? '0 0 0 1.5px rgba(255,255,255,0.10), 0 60px 140px rgba(0,0,0,0.6)' : '0 50px 120px rgba(16,24,40,0.12), 0 8px 24px rgba(16,24,40,0.06)', fontFamily: UI_FONT, overflow: 'hidden', ...style,
  }}>{children}</div>
);

export const Label: React.FC<{ children: React.ReactNode; size?: number; color?: string; weight?: number; style?: React.CSSProperties }> = ({ children, size = 30, color = MUTED, weight = 500, style }) => (
  <div style={{ fontSize: size, color, fontWeight: weight, ...style }}>{children}</div>
);

/** A pill button; [pressed] gives the short squeeze of a real tap. */
export const Button: React.FC<{ children: React.ReactNode; filled?: boolean; pressed?: boolean; style?: React.CSSProperties }> = ({ children, filled = true, pressed, style }) => (
  <div style={{
    display: 'inline-flex', alignItems: 'center', justifyContent: 'center', padding: '22px 40px', borderRadius: 999, fontSize: 34, fontWeight: 700,
    background: filled ? INK : 'transparent', color: filled ? '#fff' : INK, border: filled ? 'none' : `2px solid ${LINE}`, transform: `scale(${pressed ? 0.94 : 1})`, ...style,
  }}>{children}</div>
);

export const Chip: React.FC<{ children: React.ReactNode; on?: boolean; style?: React.CSSProperties }> = ({ children, on, style }) => (
  <div style={{ display: 'inline-flex', alignItems: 'center', gap: 10, padding: '14px 26px', borderRadius: 999, fontSize: 28, fontWeight: 600, background: on ? INK : '#F3F5F8', color: on ? '#fff' : INK, ...style }}>{children}</div>
);

/** An entry row: emoji in a soft square, what and where, the amount. */
export const Row: React.FC<{ icon: string; title: string; sub: string; amount: string; income?: boolean; style?: React.CSSProperties }> = ({ icon, title, sub, amount, income, style }) => (
  <div style={{ display: 'flex', alignItems: 'center', gap: 24, padding: '20px 0', ...style }}>
    <div style={{ width: 76, height: 76, borderRadius: 24, background: '#F3F5F8', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 38 }}>{icon}</div>
    <div style={{ flex: 1 }}>
      <div style={{ fontSize: 34, fontWeight: 700 }}>{title}</div>
      <div style={{ fontSize: 26, color: MUTED }}>{sub}</div>
    </div>
    <div style={{ fontSize: 34, fontWeight: 700, color: income ? ACCENT : INK }}>{income ? '+' : '−'}{amount}</div>
  </div>
);

/** December 2026 as the app shows it, filling with each day's spending one after another. */
export const DAYS: Record<number, number> = { 1: 138, 2: 291, 3: 14400, 4: 1400, 5: 2800, 6: 3400, 7: 1600, 9: 746, 12: 583, 15: 2100, 17: 92, 18: 317, 19: 3900, 20: 643 };
const short = (n: number) => (n >= 1000 ? (n / 1000).toFixed(1).replace('.0', '') + 'K' : String(n));
export const MonthGrid: React.FC<{ fill: number; selected?: number; cell?: number; heads?: string[]; today?: number }> = ({ fill, selected, cell = 96, heads = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'], today = 22 }) => {
  const max = 14400;
  return (
    <div>
      <div style={{ display: 'grid', gridTemplateColumns: `repeat(7, ${cell}px)`, gap: 10, marginBottom: 10 }}>
        {heads.map((d) => <div key={d} style={{ textAlign: 'center', fontSize: 24, color: MUTED, fontWeight: 600 }}>{d}</div>)}
      </div>
      <div style={{ display: 'grid', gridTemplateColumns: `repeat(7, ${cell}px)`, gap: 10 }}>
        {Array.from({ length: 35 }, (_, i) => {
          const day = i - 1; // December 2026 starts on a Tuesday
          if (day < 1 || day > 31) return <div key={i} />;
          const v = DAYS[day] ?? 0;
          const shown = Math.max(0, Math.min(1, fill * 34 - day));
          const heat = v ? (0.15 + 0.85 * Math.sqrt(v / max)) * shown : 0;
          const strong = heat > 0.6;
          return (
            <div key={i} style={{
              height: cell * 1.08, borderRadius: 22, background: heat ? `rgba(14,140,126,${heat})` : '#F3F5F8', color: strong ? '#fff' : INK,
              display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'space-between', padding: '10px 0', boxSizing: 'border-box',
              outline: day === selected ? `4px solid ${INK}` : day === today ? `3px solid ${ACCENT}` : 'none', outlineOffset: -3,
            }}>
              <span style={{ fontSize: 30, fontWeight: 700 }}>{day}</span>
              <span style={{ fontSize: 20, fontWeight: 600, opacity: v ? shown : 0 }}>{v ? short(v) : ''}</span>
            </div>
          );
        })}
      </div>
    </div>
  );
};

/** A number that counts up to [to] between two frames. */
export const Count: React.FC<{ to: number; from?: number; start: number; end: number }> = ({ to, from = 0, start, end }) => {
  const f = useCurrentFrame();
  return <>{money(from + (to - from) * ease(f, start, end))}</>;
};

/** Text that types itself, with a blinking caret while it does. */
export const Typed: React.FC<{ text: string; start: number; speed?: number; caret?: boolean }> = ({ text, start, speed = 1.4, caret = true }) => {
  const f = useCurrentFrame();
  const n = Math.max(0, Math.floor((f - start) / speed));
  const done = n >= text.length;
  return <>{text.slice(0, n)}{caret && !done && f >= start - 6 && <span style={{ color: ACCENT, opacity: f % 14 < 7 ? 1 : 0 }}>|</span>}</>;
};

/** Something that springs in: up, out of a blur. */
export const In: React.FC<{ at: number; children: React.ReactNode; y?: number; style?: React.CSSProperties; from?: number }> = ({ at, children, y = 60, style, from = 0.92 }) => {
  const s = useSpring(at, 16, 120);
  return <div style={{ opacity: Math.min(1, s * 1.3), transform: `translateY(${(1 - s) * y}px) scale(${from + (1 - from) * s})`, filter: `blur(${(1 - Math.min(1, s)) * 10}px)`, ...style }}>{children}</div>;
};

/** The thin bar of a budget, growing to [to] (past 1 it turns into the warning). */
export const Bar: React.FC<{ to: number; start: number; end: number; dark?: boolean }> = ({ to, start, end, dark }) => {
  const f = useCurrentFrame();
  const v = to * ease(f, start, end);
  const over = v > 1;
  return (
    <div style={{ height: 16, borderRadius: 8, background: dark ? 'rgba(255,255,255,0.12)' : '#EEF1F5', overflow: 'hidden' }}>
      <div style={{ width: `${Math.min(1, v) * 100}%`, height: '100%', borderRadius: 8, background: over ? (dark ? '#fff' : INK) : ACCENT }} />
    </div>
  );
};
