import React from 'react';
import { AbsoluteFill, Img, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig, Easing } from 'remotion';

export const FPS = 30;
export const BEAT = 15; // frames: 120 BPM
export const MINT = '#5EEAD4';
export const GOLD = '#FFC83D';
export const FONT = "'Poppins', 'Noto Sans Devanagari', sans-serif";

export const screen = (name: string) => staticFile(`screens/${name}.png`);

/** 0 to 1 with a soft bounce, starting at [delay] frames. */
export const useSpring = (delay = 0, damping = 14, stiffness = 120) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  return spring({ frame: frame - delay, fps, config: { damping, stiffness, mass: 0.8 } });
};

export const ease = (frame: number, from: number, to: number, a = 0, b = 1) =>
  interpolate(frame, [from, to], [a, b], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: Easing.bezier(0.22, 1, 0.36, 1) });

/** A moving gradient with soft glows, in the app's colours. */
export const Backdrop: React.FC<{ from: string; to: string; glow?: string; glow2?: string }> = ({ from, to, glow = MINT, glow2 = '#8B6BFF' }) => {
  const f = useCurrentFrame();
  const x = 30 + 12 * Math.sin(f / 40);
  const y = 25 + 8 * Math.cos(f / 50);
  return (
    <AbsoluteFill style={{ background: `linear-gradient(160deg, ${from}, ${to})` }}>
      <div style={{ position: 'absolute', left: `${x}%`, top: `${y}%`, width: 900, height: 900, marginLeft: -450, marginTop: -450, borderRadius: '50%', background: glow, opacity: 0.22, filter: 'blur(140px)' }} />
      <div style={{ position: 'absolute', left: `${100 - x}%`, top: `${70 - y / 2}%`, width: 800, height: 800, marginLeft: -400, marginTop: -400, borderRadius: '50%', background: glow2, opacity: 0.2, filter: 'blur(140px)' }} />
    </AbsoluteFill>
  );
};

/** A phone with a real screen of the app. Height 1300 by default; [tilt] turns it in 3D. */
export const Phone: React.FC<{ src: string; height?: number; style?: React.CSSProperties; rotateY?: number; rotateX?: number; rotateZ?: number; zoom?: number; focus?: string; children?: React.ReactNode }> = ({
  src, height = 1300, style, rotateY = 0, rotateX = 0, rotateZ = 0, zoom = 1, focus = '50% 50%', children,
}) => {
  const width = (height * 1080) / 2400;
  const frame = 16;
  return (
    <div style={{ width: width + 2 * frame, height: height + 2 * frame, transform: `perspective(2600px) rotateY(${rotateY}deg) rotateX(${rotateX}deg) rotateZ(${rotateZ}deg)`, ...style }}>
      <div style={{
        position: 'absolute', inset: 0, borderRadius: 78, background: 'linear-gradient(145deg, #3a3d44, #0d0e11 45%, #2b2d33)',
        boxShadow: '0 60px 120px rgba(0,0,0,0.45), 0 0 0 2px rgba(255,255,255,0.08) inset',
      }} />
      <div style={{ position: 'absolute', left: frame, top: frame, width, height, borderRadius: 64, overflow: 'hidden', background: '#000' }}>
        {/* [zoom] enlarges the screen around [focus], to show one part of it up close. */}
        <Img src={src} style={{ width: '100%', height: '100%', objectFit: 'cover', transform: `scale(${zoom})`, transformOrigin: focus }} />
        {children}
        <div style={{ position: 'absolute', top: 22, left: '50%', width: 26, height: 26, marginLeft: -13, borderRadius: 13, background: '#050505' }} />
        <div style={{ position: 'absolute', inset: 0, background: 'linear-gradient(115deg, rgba(255,255,255,0.10), rgba(255,255,255,0) 35%)' }} />
      </div>
    </div>
  );
};

/** Big words that rise in one after another; [accent] words are coloured. */
export const Headline: React.FC<{ words: string[]; accent?: number[]; delay?: number; size?: number; top?: number; color?: string; accentColor?: string; stagger?: number }> = ({
  words, accent = [], delay = 0, size = 112, top = 190, color = '#fff', accentColor = MINT, stagger = 4,
}) => {
  const frame = useCurrentFrame();
  return (
    <div style={{ position: 'absolute', top, left: 70, right: 70, textAlign: 'center', fontFamily: FONT, fontWeight: 800, fontSize: size, lineHeight: 1.08, letterSpacing: -2, color }}>
      {words.map((w, i) => {
        const p = ease(frame, delay + i * stagger, delay + i * stagger + 14);
        return (
          <span key={i} style={{ display: 'inline-block', marginRight: '0.24em', opacity: p, transform: `translateY(${(1 - p) * 70}px) scale(${0.9 + 0.1 * p})`, color: accent.includes(i) ? accentColor : undefined }}>
            {w}
          </span>
        );
      })}
    </div>
  );
};

export const Sub: React.FC<{ text: string; delay?: number; top?: number; size?: number; color?: string }> = ({ text, delay = 8, top = 450, size = 44, color = 'rgba(255,255,255,0.82)' }) => {
  const frame = useCurrentFrame();
  const p = ease(frame, delay, delay + 16);
  return (
    <div style={{ position: 'absolute', top, left: 80, right: 80, textAlign: 'center', fontFamily: FONT, fontWeight: 500, fontSize: size, color, opacity: p, transform: `translateY(${(1 - p) * 30}px)` }}>
      {text}
    </div>
  );
};

/** A rounded label that pops on the beat. */
export const Pill: React.FC<{ text: string; delay?: number; style?: React.CSSProperties; bg?: string; color?: string }> = ({ text, delay = 0, style, bg = MINT, color = '#06302B' }) => {
  const s = useSpring(delay, 11, 170);
  return (
    <div style={{
      position: 'absolute', padding: '22px 38px', borderRadius: 999, background: bg, color, fontFamily: FONT, fontWeight: 700, fontSize: 44,
      boxShadow: '0 24px 50px rgba(0,0,0,0.3)', transform: `scale(${s})`, opacity: Math.min(1, s * 1.5), whiteSpace: 'nowrap', ...style,
    }}>
      {text}
    </div>
  );
};

/** A flash that covers the cut between scenes. */
export const Flash: React.FC<{ at: number }> = ({ at }) => {
  const frame = useCurrentFrame();
  const o = interpolate(frame, [at - 3, at, at + 6], [0, 0.55, 0], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });
  return <AbsoluteFill style={{ background: '#fff', opacity: o, pointerEvents: 'none' }} />;
};
