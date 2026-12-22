import React from 'react';
import { AbsoluteFill, Audio, Img, Sequence, interpolate, staticFile, useCurrentFrame } from 'remotion';
import { Backdrop, BEAT, ease, FONT, GOLD, Headline, MINT, Phone, Pill, screen, Sub, useSpring } from './parts';

// 30 s at 30 fps = 900 frames. A beat is 15 frames; every scene starts on a beat (see music.py).
const SCENES = {
  hook: [0, 90], calendar: [90, 180], tell: [180, 300], ask: [300, 390], budgets: [390, 480], lending: [480, 570],
  designs: [570, 660], languages: [660, 735], widgets: [735, 795], privacy: [795, 840], end: [840, 900],
} as const;

const DESIGNS = ['AURORA', 'CITY_LIGHTS', 'BLOCK_PRINT', 'GREAT_WAVES', 'BOTANICAL', 'MOUNTAIN_DAWN', 'POP_SHAPES', 'MIDNIGHT_GOLD'];
const ICONS = ['none', 'aurora', 'city_lights', 'block_print', 'great_waves', 'botanical', 'mountain_dawn', 'pop_shapes', 'midnight_gold'];

// ---- 0–3 s: the question everyone knows
const Hook: React.FC = () => {
  const frame = useCurrentFrame();
  const coins = Array.from({ length: 16 }, (_, i) => i);
  const icon = useSpring(58, 10, 140);
  return (
    <AbsoluteFill>
      <Backdrop from="#0B1E2D" to="#062A27" />
      {coins.map((i) => {
        const x = (i * 137) % 1000 + 40;
        const start = (i * 7) % 40;
        const y = interpolate(frame - start, [0, 70], [-200, 2100], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });
        const spin = (frame - start) * 9 + i * 40;
        return (
          <div key={i} style={{
            position: 'absolute', left: x, top: y, width: 90, height: 90, borderRadius: 45, transform: `rotateY(${spin}deg) scale(${0.6 + (i % 4) * 0.15})`,
            background: `radial-gradient(circle at 35% 30%, #FFE58C, ${GOLD} 55%, #D98E12)`, boxShadow: '0 10px 30px rgba(0,0,0,0.35)',
            display: 'flex', alignItems: 'center', justifyContent: 'center', fontFamily: FONT, fontWeight: 800, fontSize: 48, color: '#7A3E00', opacity: frame > 56 ? 0.25 : 1,
          }}>₹</div>
        );
      })}
      <Headline words={['Where', 'did', 'my', 'money', 'go?']} accent={[3]} accentColor={GOLD} top={560} size={150} stagger={6} />
      <div style={{ position: 'absolute', left: 540 - 170, top: 1180, width: 340, height: 340, transform: `scale(${icon}) rotate(${(1 - icon) * -30}deg)`, filter: 'drop-shadow(0 40px 60px rgba(0,0,0,0.5))' }}>
        <Img src={staticFile('icons/none.svg')} style={{ width: 340, height: 340 }} />
      </div>
    </AbsoluteFill>
  );
};

// ---- 3–6 s: the calendar
const Calendar: React.FC = () => {
  const frame = useCurrentFrame();
  const rise = useSpring(0, 15, 90);
  const day = ease(frame, 48, 66);
  return (
    <AbsoluteFill>
      <Backdrop from="#0E1B3D" to="#0B3B3A" />
      <Headline words={['Every', 'day', 'at', 'a', 'glance']} accent={[1]} top={150} size={104} />
      <Sub text="Your spending on a calendar" top={400} />
      <div style={{ position: 'absolute', left: 540 - 308, top: 520 + (1 - rise) * 900 }}>
        <Phone src={screen('cal_AURORA')} rotateY={(1 - rise) * 35 + 8 * Math.sin(frame / 25)} rotateX={6}>
          <Img src={screen('day')} style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover', opacity: day }} />
        </Phone>
      </div>
      <Pill text="📅 Tap a day" delay={50} style={{ left: 640, top: 1620 }} />
    </AbsoluteFill>
  );
};

// ---- 6–10 s: just say it
const Tell: React.FC = () => {
  const frame = useCurrentFrame();
  const text = 'chai 20, auto 80, momos 120';
  const typed = text.slice(0, Math.max(0, Math.floor((frame - 12) / 1.6)));
  const show = ease(frame, 64, 80);
  const tilt = useSpring(0, 16, 100);
  return (
    <AbsoluteFill>
      <Backdrop from="#1A1240" to="#0B2E3A" glow="#8B6BFF" glow2={MINT} />
      <Headline words={['Just', 'say', 'what', 'you', 'spent']} accent={[1]} accentColor="#B9A6FF" top={150} size={104} />
      <div style={{
        position: 'absolute', top: 430, left: 90, right: 90, padding: '30px 40px', borderRadius: 40, background: 'rgba(255,255,255,0.12)', border: '2px solid rgba(255,255,255,0.25)',
        fontFamily: FONT, fontSize: 52, color: '#fff', backdropFilter: 'blur(10px)', opacity: ease(frame, 0, 10),
      }}>
        ✨ {typed}<span style={{ opacity: frame % 16 < 8 ? 1 : 0 }}>|</span>
      </div>
      <div style={{ position: 'absolute', left: 540 - 300, top: 640 + (1 - tilt) * 400, opacity: tilt }}>
        <Phone src={screen('tell_entries')} height={1270} rotateY={-10 + 6 * Math.sin(frame / 30)} rotateX={4} zoom={1.35 - 0.35 * show} focus="50% 30%">
          <div style={{ position: 'absolute', inset: 0, background: '#0B1E2D', opacity: 0.8 * (1 - show) }} />
        </Phone>
      </div>
      <Pill text="3 entries ✓" delay={78} style={{ left: 600, top: 760 }} bg="#B9A6FF" color="#1A1240" />
    </AbsoluteFill>
  );
};

// ---- 10–13 s: ask your money
const Ask: React.FC = () => {
  const frame = useCurrentFrame();
  const swap = ease(frame, 46, 60);
  const s = useSpring(0, 15, 110);
  return (
    <AbsoluteFill>
      <Backdrop from="#0B2B33" to="#1B1446" />
      <Headline words={['Ask', 'your', 'money', 'anything']} accent={[2]} top={150} size={104} />
      <Pill text="“Where did my money go?”" delay={6} style={{ left: 110, top: 430 }} bg="#fff" color="#0B2B33" />
      <div style={{ position: 'absolute', left: 540 - 300, top: 600, transform: `scale(${0.85 + 0.15 * s})`, opacity: s }}>
        <Phone src={screen('tell_ask')} height={1270} rotateY={8 - 6 * Math.sin(frame / 30)} rotateX={4}>
          {/* The emulator has no AI model, so the app shows a box about it at the top: faded out, the chat stays. */}
          <div style={{ position: 'absolute', left: 0, right: 0, top: '7%', height: '41%', background: 'linear-gradient(#0E2433 80%, rgba(14,36,51,0))' }} />
          <Img src={screen('charts')} style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover', opacity: swap }} />
        </Phone>
      </div>
    </AbsoluteFill>
  );
};

// ---- 13–16 s: budgets
const Budgets: React.FC = () => {
  const frame = useCurrentFrame();
  const s = useSpring(0, 14, 100);
  return (
    <AbsoluteFill>
      <Backdrop from="#2B0F2E" to="#0D2A3B" glow="#FF7A66" />
      <Headline words={['Budgets', 'that', 'warn', 'you']} accent={[2]} accentColor="#FF9F8A" top={150} size={104} />
      <div style={{ position: 'absolute', left: 540 - 300, top: 520 + (1 - s) * 700 }}>
        <Phone src={screen('budgets')} height={1270} rotateY={-6 + 4 * Math.sin(frame / 28)} rotateZ={-2} />
      </div>
      <Pill text="🔔 Shopping: 154% used" delay={40} style={{ left: 120, top: 1600 }} bg="#FF7A66" color="#fff" />
    </AbsoluteFill>
  );
};

// ---- 16–19 s: lending and splitting
const Lending: React.FC = () => {
  const frame = useCurrentFrame();
  const s = useSpring(0, 14, 100);
  return (
    <AbsoluteFill>
      <Backdrop from="#0B2D27" to="#132044" glow={GOLD} />
      <Headline words={['Know', 'who', 'owes', 'you']} accent={[2]} accentColor={GOLD} top={150} size={104} />
      <Sub text="Split bills with friends, settle up in one tap" top={400} />
      <div style={{ position: 'absolute', left: 540 - 300, top: 560 + (1 - s) * 700 }}>
        <Phone src={screen('lending')} height={1270} rotateY={6 - 4 * Math.sin(frame / 28)} rotateZ={2} />
      </div>
      <Pill text="🤝 Settle up" delay={36} style={{ left: 620, top: 1640 }} bg={GOLD} color="#3A2600" />
    </AbsoluteFill>
  );
};

// ---- 19–22 s: eight designs on a turning ring
const Designs: React.FC = () => {
  const frame = useCurrentFrame();
  const turn = frame * 2.2;
  return (
    <AbsoluteFill>
      <Backdrop from="#120F2A" to="#2A1145" glow="#FF9FB2" />
      <Headline words={['8', 'designs.', 'Your', 'style.']} accent={[0, 1]} accentColor="#FFB3C3" top={150} size={110} />
      <div style={{ position: 'absolute', left: 540, top: 1150, transformStyle: 'preserve-3d', transform: 'perspective(2400px) rotateX(-6deg)' }}>
        {DESIGNS.map((d, i) => {
          const a = i * 45 + turn;
          return (
            <div key={d} style={{ position: 'absolute', left: -190, top: -420, transformStyle: 'preserve-3d', transform: `rotateY(${a}deg) translateZ(560px)`, backfaceVisibility: 'hidden' }}>
              <Phone src={screen(`cal_${d}`)} height={820} />
            </div>
          );
        })}
      </div>
    </AbsoluteFill>
  );
};

// ---- 22–24.5 s: languages
const Languages: React.FC = () => {
  const frame = useCurrentFrame();
  const words = ['Hello', 'नमस्ते', 'नमस्कार'];
  const which = Math.min(2, Math.floor(frame / 20));
  const p = useSpring(which * 20, 12, 180);
  const s = useSpring(0, 14, 100);
  return (
    <AbsoluteFill>
      <Backdrop from="#0F2C2A" to="#2D1B0E" glow="#FFB259" />
      <div style={{ position: 'absolute', top: 170, left: 0, right: 0, textAlign: 'center', fontFamily: FONT, fontWeight: 800, fontSize: 150, color: '#fff', transform: `scale(${0.8 + 0.2 * Math.min(1, p)})` }}>
        {words[which]}
      </div>
      <Sub text="English · हिन्दी · मराठी" top={420} size={56} color={MINT} delay={4} />
      <div style={{ position: 'absolute', left: 540 - 300, top: 560 + (1 - s) * 700 }}>
        <Phone src={screen('cal_hi')} height={1270} rotateY={-8 + 4 * Math.sin(frame / 25)} />
      </div>
    </AbsoluteFill>
  );
};

// ---- 24.5–26.5 s: widgets
const Widgets: React.FC = () => {
  const items = [
    { src: 'widget_today_preview', left: 90, top: 560, w: 400, delay: 0 },
    { src: 'widget_budget_preview', left: 530, top: 600, w: 470, delay: 6 },
    { src: 'widget_heatmap_preview', left: 230, top: 1040, w: 620, delay: 12 },
  ];
  return (
    <AbsoluteFill>
      <Backdrop from="#3A1F4F" to="#C25B7A" glow="#FFC2D1" />
      <Headline words={['Right', 'on', 'your', 'home', 'screen']} accent={[3, 4]} accentColor="#FFE58C" top={170} size={100} />
      {items.map((it) => <Pop key={it.src} {...it} />)}
    </AbsoluteFill>
  );
};
const Pop: React.FC<{ src: string; left: number; top: number; w: number; delay: number }> = ({ src, left, top, w, delay }) => {
  const s = useSpring(delay, 10, 160);
  return <Img src={screen(src)} style={{ position: 'absolute', left, top, width: w, transform: `scale(${s})`, filter: 'drop-shadow(0 30px 50px rgba(0,0,0,0.35))' }} />;
};

// ---- 26.5–28 s: privacy
const Privacy: React.FC = () => {
  const s = useSpring(0, 10, 150);
  return (
    <AbsoluteFill>
      <Backdrop from="#06141F" to="#0A2E2A" />
      <div style={{ position: 'absolute', left: 540 - 130, top: 430, width: 260, height: 260, borderRadius: 80, background: 'rgba(94,234,212,0.15)', border: `3px solid ${MINT}`, display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 140, transform: `scale(${s})` }}>🔒</div>
      <Headline words={['AI', 'on', 'your', 'phone.']} accent={[0]} top={800} size={110} stagger={3} />
      <Headline words={['Your', 'data', 'stays', 'there.']} accent={[3]} top={1060} size={110} delay={10} stagger={3} />
      <Sub text="No account · No ads · No tracking" top={1420} delay={18} size={50} />
    </AbsoluteFill>
  );
};

// ---- 28–30 s: the end card; the icon runs through every design
const End: React.FC = () => {
  const frame = useCurrentFrame();
  const s = useSpring(0, 11, 130);
  const icon = ICONS[Math.min(ICONS.length - 1, Math.floor(frame / 4)) % ICONS.length];
  return (
    <AbsoluteFill>
      <Backdrop from="#062A27" to="#0B1E2D" />
      <div style={{ position: 'absolute', left: 540 - 200, top: 420, width: 400, height: 400, transform: `scale(${s})`, filter: 'drop-shadow(0 40px 70px rgba(0,0,0,0.5))' }}>
        <Img src={staticFile(`icons/${frame < 36 ? icon : 'none'}.svg`)} style={{ width: 400, height: 400 }} />
      </div>
      <Headline words={['Accurate', 'Money', 'Tracker']} accent={[0]} top={900} size={112} stagger={3} />
      <Sub text="Free · Calendar-first · AI on your phone" top={1170} delay={8} size={46} />
      <Pill text="Get it on GitHub → harshal20m" delay={16} style={{ left: 155, top: 1380 }} />
    </AbsoluteFill>
  );
};

const PARTS: Record<keyof typeof SCENES, React.FC> = {
  hook: Hook, calendar: Calendar, tell: Tell, ask: Ask, budgets: Budgets, lending: Lending, designs: Designs, languages: Languages, widgets: Widgets, privacy: Privacy, end: End,
};

/** Each scene slides in from below over the one before, on the beat. */
const Enter: React.FC<{ children: React.ReactNode; first: boolean }> = ({ children, first }) => {
  const frame = useCurrentFrame();
  const p = first ? 1 : ease(frame, 0, 8);
  return <AbsoluteFill style={{ transform: `translateY(${(1 - p) * 120}px) scale(${1.06 - 0.06 * p})`, opacity: p }}>{children}</AbsoluteFill>;
};

export const Ad: React.FC = () => (
  <AbsoluteFill style={{ background: '#000' }}>
    <Audio src={staticFile('beat.wav')} />
    {(Object.keys(SCENES) as (keyof typeof SCENES)[]).map((k, i) => {
      const [from, to] = SCENES[k];
      const Part = PARTS[k];
      // A few frames longer, so the next scene can come in over it.
      return (
        <Sequence key={k} from={from} durationInFrames={to - from + (k === 'end' ? 0 : 8)} name={k}>
          <Enter first={i === 0}><Part /></Enter>
        </Sequence>
      );
    })}
  </AbsoluteFill>
);

export { BEAT };
