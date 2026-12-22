import React from 'react';
import { AbsoluteFill, Easing, Img, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig } from 'remotion';

export const FONT = "'Poppins', 'Noto Sans Devanagari', sans-serif";
export const INK = '#13233A';
export const TEAL = '#0E8C7E';
export const GRAD = 'linear-gradient(90deg, #0E8C7E, #4F5BD5)';

export const screen = (name: string) => staticFile(`screens/${name}.png`);

const clamp = { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' } as const;
/** Smooth 0..1 between two frames (an ease-out like a real camera). */
export const ease = (f: number, from: number, to: number, a = 0, b = 1) => interpolate(f, [from, to], [a, b], { ...clamp, easing: Easing.bezier(0.25, 1, 0.3, 1) });
export const inOut = (f: number, from: number, to: number, a = 0, b = 1) => interpolate(f, [from, to], [a, b], { ...clamp, easing: Easing.bezier(0.65, 0, 0.35, 1) });

export const useSpring = (delay = 0, damping = 18, stiffness = 90) => {
  const f = useCurrentFrame();
  const { fps } = useVideoConfig();
  return spring({ frame: f - delay, fps, config: { damping, stiffness, mass: 1 } });
};

/** Soft light pastels that drift slowly, like the reference's studio light. */
export const Pastel: React.FC<{ warm?: boolean }> = ({ warm = true }) => {
  const f = useCurrentFrame();
  return (
    <AbsoluteFill style={{ background: '#EEF2F8', overflow: 'hidden' }}>
      <Blob x={20 + 6 * Math.sin(f / 70)} y={18} size={1100} color="#9DB8F2" opacity={0.55} />
      <Blob x={85} y={75 + 5 * Math.cos(f / 60)} size={1000} color={warm ? '#F4B8A8' : '#A8E6DA'} opacity={0.45} />
      <Blob x={10} y={95} size={900} color="#B9C7F7" opacity={0.4} />
      <AbsoluteFill style={{ background: 'radial-gradient(circle at 50% 40%, rgba(255,255,255,0.75), rgba(255,255,255,0) 60%)' }} />
    </AbsoluteFill>
  );
};

/** Near black with glowing light streaks sweeping past, like a product shot in a dark studio. */
export const DarkStudio: React.FC = () => {
  const f = useCurrentFrame();
  const sweep = (f % 240) / 240;
  return (
    <AbsoluteFill style={{ background: 'radial-gradient(circle at 50% 45%, #0B1630, #03050B 70%)', overflow: 'hidden' }}>
      {[0, 1, 2].map((i) => (
        <svg key={i} viewBox="0 0 1080 1920" style={{ position: 'absolute', inset: 0, filter: `blur(${i === 1 ? 2 : 8}px)`, opacity: 0.9 - i * 0.2 }}>
          <defs>
            <linearGradient id={`s${i}`} x1="0" x2="1">
              <stop offset={Math.max(0, sweep - 0.3 + i * 0.1)} stopColor="#1E4BFF" stopOpacity="0" />
              <stop offset={Math.min(1, sweep + i * 0.1)} stopColor={i === 2 ? '#FF6A88' : '#5EEAD4'} stopOpacity="1" />
              <stop offset={Math.min(1, sweep + 0.25 + i * 0.1)} stopColor="#1E4BFF" stopOpacity="0" />
            </linearGradient>
          </defs>
          <path d={`M-100 ${1500 - i * 260} C 300 ${1150 - i * 200}, 600 ${1900 - i * 150}, 1200 ${1300 - i * 260}`} fill="none" stroke={`url(#s${i})`} strokeWidth={i === 1 ? 10 : 26} />
        </svg>
      ))}
    </AbsoluteFill>
  );
};

const Blob: React.FC<{ x: number; y: number; size: number; color: string; opacity: number }> = ({ x, y, size, color, opacity }) => (
  <div style={{ position: 'absolute', left: `${x}%`, top: `${y}%`, width: size, height: size, marginLeft: -size / 2, marginTop: -size / 2, borderRadius: '50%', background: color, opacity, filter: 'blur(160px)' }} />
);

/**
 * A line that appears word by word, each word coming out of a blur; the [accent] word is in the brand gradient.
 * Thin and calm, like the reference.
 */
export const Words: React.FC<{ text: string; at?: number; accent?: number[]; size?: number; top?: number; color?: string; weight?: number; out?: number; per?: number }> = ({
  text, at = 0, accent = [], size = 70, top = 260, color = INK, weight = 400, out, per = 4,
}) => {
  const f = useCurrentFrame();
  const words = text.split(' ');
  const leave = out === undefined ? 1 : 1 - ease(f, out, out + 10);
  return (
    <div style={{ position: 'absolute', top, left: 80, right: 80, textAlign: 'center', fontFamily: FONT, fontSize: size, fontWeight: weight, lineHeight: 1.18, letterSpacing: -0.5, color, opacity: leave, filter: `blur(${(1 - leave) * 12}px)` }}>
      {words.map((w, i) => {
        const p = ease(f, at + i * per, at + i * per + 16);
        const style: React.CSSProperties = { display: 'inline-block', marginRight: '0.26em', opacity: p, filter: `blur(${(1 - p) * 14}px)`, transform: `translateY(${(1 - p) * 24}px)` };
        return accent.includes(i)
          ? <span key={i} style={{ ...style, backgroundImage: GRAD, WebkitBackgroundClip: 'text', backgroundClip: 'text', color: 'transparent', fontWeight: Math.max(weight, 600) }}>{w}</span>
          : <span key={i} style={style}>{w}</span>;
      })}
    </div>
  );
};

/** A phone with a real screen. [zoom]/[focus] show a part up close; [children] lie on the screen. */
export const Phone: React.FC<{ src: string; height?: number; style?: React.CSSProperties; dark?: boolean; children?: React.ReactNode }> = ({ src, height = 1300, style, dark, children }) => {
  const width = (height * 1080) / 2400;
  const b = Math.round(height * 0.012);
  return (
    <div style={{ position: 'relative', width: width + 2 * b, height: height + 2 * b, ...style }}>
      <div style={{ position: 'absolute', inset: 0, borderRadius: height * 0.065, background: dark ? 'linear-gradient(145deg,#2B2F3A,#05060A 50%,#3B4152)' : 'linear-gradient(145deg,#E8EBF0,#B9BEC8 50%,#F4F6F9)', boxShadow: dark ? '0 0 0 2px rgba(120,160,255,0.25), 0 60px 140px rgba(0,0,0,0.7)' : '0 50px 120px rgba(40,60,110,0.28), 0 10px 30px rgba(40,60,110,0.12)' }} />
      <div style={{ position: 'absolute', left: b, top: b, width, height, borderRadius: height * 0.058, overflow: 'hidden', background: '#000' }}>
        <Img src={src} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
        {children}
        <div style={{ position: 'absolute', inset: 0, background: 'linear-gradient(120deg, rgba(255,255,255,0.16), rgba(255,255,255,0) 30%)' }} />
      </div>
    </div>
  );
};

/** A piece of a screen, cut out and floating: x, y, w, h in the screen's own pixels (1080 x 2400). */
export const Cutout: React.FC<{ src: string; x: number; y: number; w: number; h: number; scale?: number; radius?: number; style?: React.CSSProperties }> = ({ src, x, y, w, h, scale = 1, radius = 28, style }) => (
  <div style={{ width: w * scale, height: h * scale, borderRadius: radius, overflow: 'hidden', boxShadow: '0 30px 70px rgba(30,50,100,0.25)', background: '#fff', ...style }}>
    <Img src={src} style={{ width: 1080 * scale, height: 2400 * scale, marginLeft: -x * scale, marginTop: -y * scale, maxWidth: 'none' }} />
  </div>
);

/** A finger's touch: a soft dot that moves, presses ([at]) and sends out a ring. */
export const Touch: React.FC<{ from: [number, number]; to: [number, number]; move: [number, number]; at: number; dark?: boolean }> = ({ from, to, move, at, dark }) => {
  const f = useCurrentFrame();
  const p = inOut(f, move[0], move[1]);
  const x = from[0] + (to[0] - from[0]) * p;
  const y = from[1] + (to[1] - from[1]) * p;
  const shown = ease(f, move[0] - 8, move[0]) * (1 - ease(f, at + 14, at + 24));
  const press = f >= at && f < at + 8 ? 0.8 : 1;
  const ring = interpolate(f, [at, at + 18], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });
  const c = dark ? '255,255,255' : '20,35,58';
  return (
    <>
      <div style={{ position: 'absolute', left: x - 34, top: y - 34, width: 68, height: 68, borderRadius: 34, background: `rgba(${c},0.28)`, border: `3px solid rgba(${c},0.55)`, transform: `scale(${press})`, opacity: shown, backdropFilter: 'blur(4px)' }} />
      {f >= at && <div style={{ position: 'absolute', left: x - 34, top: y - 34, width: 68, height: 68, borderRadius: 34, border: `3px solid rgba(${c},${0.6 * (1 - ring)})`, transform: `scale(${1 + ring * 1.8})` }} />}
    </>
  );
};

/** A scene comes in out of a blur with a slow camera push, and leaves into a blur. */
export const Shot: React.FC<{ length: number; children: React.ReactNode; push?: number }> = ({ length, children, push = 0.06 }) => {
  const f = useCurrentFrame();
  const inn = ease(f, 0, 12);
  const out = 1 - ease(f, length - 8, length);
  const s = 1 + push * (f / length);
  return <AbsoluteFill style={{ opacity: Math.min(inn, out), filter: `blur(${(1 - Math.min(inn, out)) * 18}px)`, transform: `scale(${s})` }}>{children}</AbsoluteFill>;
};
