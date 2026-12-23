import React from 'react';
import { AbsoluteFill, Audio, Img, Sequence, interpolate, staticFile, useCurrentFrame } from 'remotion';
import tour from './tour.json';
import { ease, inOut, Pastel, Shot, useSpring, Words } from './parts';
import { ACCENT, INK, MUTED, UI_FONT } from './ui';

// The app tour: per chapter a title and a "lens", a floating card that shows only the part of the real app that
// matters and glides from one detail to the next. Timing comes from the voice (tts.py writes it into tour.json).

const F = (s: number) => Math.round(s * 30);
const L = tour.lines;
const start = (i: number) => F(L[i].at);
const SECONDS = tour.seconds;
export const TOUR_FRAMES = F(SECONDS);

/** Where the lens looks, at a point in the chapter (t: 0..1 of its length). Coordinates are the screen's pixels (1080 x 2400). */
type Key = { t: number; src: string; cx: number; cy: number; w: number };
type Tap = { t: number; src: string; x: number; y: number };
type Note = { t: number; text: string; until?: number };
type Chapter = { title: string; sub: string; keys: Key[]; taps?: Tap[]; notes?: Note[] };

const W = 900;   // the lens on the canvas
const H = 1120;

const CHAPTERS: Record<number, Chapter> = {
  1: { title: 'The calendar', sub: 'Every day at a glance', keys: [
    { t: 0, src: 'calendar', cx: 540, cy: 1150, w: 1080 }, { t: 0.42, src: 'calendar', cx: 640, cy: 860, w: 620 }, { t: 0.78, src: 'calendar', cx: 540, cy: 440, w: 1000 }],
    notes: [{ t: 0.45, text: 'Darker day = more spent', until: 0.74 }, { t: 0.8, text: 'Budget and totals' }] },
  2: { title: 'A day', sub: 'Tap it to see every entry', keys: [
    { t: 0, src: 'light_day', cx: 540, cy: 950, w: 1080 }, { t: 0.4, src: 'light_day', cx: 540, cy: 1700, w: 1080 }],
    taps: [{ t: 0.18, src: 'light_day', x: 980, y: 1090 }], notes: [{ t: 0.5, text: 'Tap an entry to change it' }] },
  3: { title: 'Add an entry', sub: 'Amount, category, save', keys: [
    { t: 0, src: 'light_add', cx: 540, cy: 850, w: 1080 }, { t: 0.42, src: 'light_add', cx: 540, cy: 1780, w: 1080 }, { t: 0.82, src: 'light_add', cx: 540, cy: 2050, w: 1080 }],
    taps: [{ t: 0.28, src: 'light_add', x: 570, y: 930 }, { t: 0.55, src: 'light_add', x: 160, y: 1690 }, { t: 0.63, src: 'light_add', x: 414, y: 1690 }, { t: 0.71, src: 'light_add', x: 414, y: 1996 }, { t: 0.88, src: 'light_add', x: 540, y: 2158 }],
    notes: [{ t: 0.12, text: 'Pick a category', until: 0.4 }, { t: 0.5, text: 'Type the amount' }] },
  4: { title: 'Tell AI', sub: 'Say it in words', keys: [
    { t: 0, src: 'entries', cx: 540, cy: 1040, w: 1080 }, { t: 0.45, src: 'entries', cx: 540, cy: 1100, w: 1080 }, { t: 0.85, src: 'entries', cx: 760, cy: 1000, w: 760 }],
    taps: [{ t: 0.9, src: 'entries', x: 970, y: 1090 }], notes: [{ t: 0.5, text: '3 entries, ready to check' }] },
  5: { title: 'Or speak', sub: 'Tap the microphone', keys: [
    { t: 0, src: 'ask', cx: 540, cy: 1700, w: 1080 }, { t: 0.45, src: 'ask', cx: 820, cy: 1830, w: 560 }],
    taps: [{ t: 0.55, src: 'ask', x: 930, y: 1828 }] },
  6: { title: 'Ask anything', sub: 'Answers from your own numbers', keys: [
    { t: 0, src: 'ask', cx: 540, cy: 1340, w: 1080 }, { t: 0.5, src: 'ask', cx: 540, cy: 1430, w: 880 }],
    notes: [{ t: 0.55, text: 'Can I afford it?' }] },
  7: { title: 'Budgets', sub: 'A warning before you overspend', keys: [
    { t: 0, src: 'budgets', cx: 540, cy: 900, w: 1080 }, { t: 0.5, src: 'budgets', cx: 540, cy: 1460, w: 1080 }],
    notes: [{ t: 0.58, text: 'Over budget' }] },
  8: { title: 'Insights', sub: 'Where it all goes', keys: [
    { t: 0, src: 'charts', cx: 540, cy: 1100, w: 1000 }, { t: 0.55, src: 'charts', cx: 540, cy: 1700, w: 1080 }] },
  9: { title: 'Savings goals', sub: 'Save up, bit by bit', keys: [
    { t: 0, src: 'goals', cx: 540, cy: 760, w: 1080 }, { t: 0.55, src: 'goals', cx: 540, cy: 1500, w: 1080 }],
    taps: [{ t: 0.3, src: 'goals', x: 264, y: 994 }], notes: [{ t: 0.12, text: 'What it takes each month', until: 0.5 }, { t: 0.65, text: 'Reached!' }] },
  10: { title: 'Lending', sub: 'Who owes you, who you owe', keys: [
    { t: 0, src: 'lending', cx: 540, cy: 720, w: 1080 }, { t: 0.55, src: 'lending', cx: 720, cy: 760, w: 720 }],
    taps: [{ t: 0.62, src: 'lending', x: 812, y: 660 }], notes: [{ t: 0.66, text: 'Settle up in one tap' }] },
  11: { title: 'It sets things up', sub: 'Goals, budgets, bills, accounts', keys: [
    { t: 0, src: 'tellsetup', cx: 540, cy: 1340, w: 1080 }, { t: 0.55, src: 'tellsetup', cx: 540, cy: 1250, w: 900 }],
    notes: [{ t: 0.6, text: 'Always asks first · Undo' }] },
  12: { title: 'Accounts', sub: 'Every balance, your net worth', keys: [
    { t: 0, src: 'accounts', cx: 540, cy: 520, w: 980 }, { t: 0.5, src: 'accounts', cx: 540, cy: 1300, w: 1080 }] },
  13: { title: 'Make it yours', sub: 'Designs, dark mode, languages', keys: [
    { t: 0, src: 'light_designs', cx: 540, cy: 900, w: 1080 }, { t: 0.36, src: 'design_AURORA', cx: 540, cy: 1100, w: 1080 }, { t: 0.7, src: 'cal_hi', cx: 540, cy: 900, w: 1080 }],
    taps: [{ t: 0.24, src: 'light_designs', x: 800, y: 800 }], notes: [{ t: 0.72, text: 'हिन्दी · मराठी · English' }] },
};

const NUMBERED = Object.keys(CHAPTERS).map(Number);

/**
 * Every chapter opens on the whole screen, so you see where you are in the app, and then zooms in to what matters:
 * the chapter's own moments move into the rest of its time.
 */
const FULL = 0.3;
const later = (t: number) => FULL + t * (1 - FULL);
const withOverview = (ch: Chapter): Chapter => ({
  ...ch,
  keys: [
    { t: 0, src: ch.keys[0].src, cx: 540, cy: 1200, w: (2400 * W) / H },
    { t: FULL * 0.62, src: ch.keys[0].src, cx: 540, cy: 1200, w: (2400 * W) / H },
    ...ch.keys.map((k) => ({ ...k, t: later(k.t) })),
  ],
  taps: ch.taps?.map((p) => ({ ...p, t: later(p.t) })),
  notes: ch.notes?.map((n) => ({ ...n, t: later(n.t), until: n.until === undefined ? undefined : later(n.until) })),
});

/** The camera between keys, and which screen is showing (with a short crossfade when it changes). */
const camera = (keys: Key[], t: number) => {
  let i = 0;
  while (i < keys.length - 1 && t >= keys[i + 1].t) i++;
  const a = keys[i], b = keys[Math.min(i + 1, keys.length - 1)];
  const span = Math.max(0.0001, b.t - a.t);
  // Hold a moment on each detail, then glide.
  const k = b === a ? 0 : inOut((t - a.t) / span, 0.35, 1);
  const m = (p: number, q: number) => p + (q - p) * k;
  return { cx: m(a.cx, b.cx), cy: m(a.cy, b.cy), w: m(a.w, b.w), src: k < 0.5 ? a.src : b.src, other: k < 0.5 ? b.src : a.src, fade: b.src !== a.src ? 1 - Math.abs(k - 0.5) * 2 : 0 };
};

const Lens: React.FC<{ ch: Chapter; length: number }> = ({ ch: raw, length }) => {
  const ch = withOverview(raw);
  const f = useCurrentFrame();
  const t = f / length;
  const cam = camera(ch.keys, t);
  const scale = W / cam.w;
  const left = W / 2 - cam.cx * scale;
  const top = H / 2 - cam.cy * scale;
  const inn = useSpring(2, 18, 90);
  const sway = Math.sin(f / 45) * 4;
  const srcs = Array.from(new Set(ch.keys.map((k) => k.src)));
  return (
    <AbsoluteFill style={{ perspective: 2400 }}>
      <div style={{
        position: 'absolute', left: (1080 - W) / 2, top: 560, width: W, height: H, borderRadius: 56, overflow: 'hidden', background: '#fff',
        boxShadow: '0 60px 140px rgba(16,24,40,0.18), 0 10px 30px rgba(16,24,40,0.08), 0 0 0 1.5px rgba(16,24,40,0.05)',
        transform: `translateY(${(1 - inn) * 140}px) rotateX(${(1 - inn) * 14 + 2}deg) rotateY(${sway}deg)`, opacity: Math.min(1, inn * 1.4),
      }}>
        {/* A soft, blurred copy fills the sides while the whole screen shows. */}
        <Img src={staticFile(`tour/${cam.src}.png`)} style={{ position: 'absolute', inset: -80, width: W + 160, height: H + 160, objectFit: 'cover', filter: 'blur(40px) saturate(1.1)', opacity: 0.75 }} />
        {srcs.map((s) => (
          <Img key={s} src={staticFile(`tour/${s}.png`)} style={{
            position: 'absolute', left, top, width: 1080 * scale, height: 2400 * scale, maxWidth: 'none',
            opacity: s === cam.src ? 1 : s === cam.other ? cam.fade * 0.9 : 0, zIndex: s === cam.src ? 1 : 0,
            filter: s === cam.src ? 'none' : 'blur(6px)',
          }} />
        ))}
        {(ch.taps ?? []).filter((p) => p.src === cam.src).map((p, i) => {
          const at = Math.round(p.t * length);
          const shown = ease(f, at - 10, at - 2) * (1 - ease(f, at + 14, at + 22));
          const ring = interpolate(f, [at, at + 18], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' });
          const x = left + p.x * scale, y = top + p.y * scale;
          const press = f >= at && f < at + 7 ? 0.8 : 1;
          return (
            <React.Fragment key={i}>
              <div style={{ position: 'absolute', left: x - 38, top: y - 38, width: 76, height: 76, borderRadius: 38, background: 'rgba(15,23,40,0.22)', border: '3px solid rgba(15,23,40,0.5)', opacity: shown, transform: `scale(${press})` }} />
              {f >= at && f < at + 20 && <div style={{ position: 'absolute', left: x - 38, top: y - 38, width: 76, height: 76, borderRadius: 38, border: `3px solid rgba(14,140,126,${0.8 * (1 - ring)})`, transform: `scale(${1 + ring * 1.9})` }} />}
            </React.Fragment>
          );
        })}
      </div>
      {(ch.notes ?? []).map((n, i) => {
        const a = Math.round(n.t * length), b = Math.round((n.until ?? 1.2) * length);
        const s = ease(f, a, a + 10) * (1 - ease(f, b - 8, b));
        return (
          <div key={i} style={{
            position: 'absolute', left: 0, right: 0, top: 1610, display: 'flex', justifyContent: 'center', opacity: s, transform: `translateY(${(1 - s) * 30}px) scale(${0.92 + 0.08 * s})`,
          }}>
            <div style={{ background: INK, color: '#fff', borderRadius: 999, padding: '22px 40px', fontFamily: UI_FONT, fontSize: 38, fontWeight: 700, boxShadow: '0 20px 50px rgba(16,24,40,0.25)' }}>{n.text}</div>
          </div>
        );
      })}
    </AbsoluteFill>
  );
};

/** "03" and the title, at the top of each chapter. */
const Header: React.FC<{ n: number; ch: Chapter }> = ({ n, ch }) => {
  const s = useSpring(0, 16, 120);
  return (
    <>
      <div style={{ position: 'absolute', left: 0, right: 0, top: 200, display: 'flex', justifyContent: 'center', opacity: s, transform: `translateY(${(1 - s) * 20}px)` }}>
        <div style={{ fontFamily: UI_FONT, fontSize: 30, fontWeight: 800, color: ACCENT, letterSpacing: 4, background: 'rgba(14,140,126,0.10)', borderRadius: 999, padding: '10px 26px' }}>
          {String(NUMBERED.indexOf(n) + 1).padStart(2, '0')} / {NUMBERED.length}
        </div>
      </div>
      <Words text={ch.title} at={3} top={275} size={86} weight={800} per={3} />
      <Words text={ch.sub} at={10} top={385} size={46} weight={300} color={MUTED} per={3} />
    </>
  );
};

/** Thin progress dots, one per chapter. */
const Progress: React.FC<{ n: number }> = ({ n }) => (
  <div style={{ position: 'absolute', left: 0, right: 0, top: 1790, display: 'flex', justifyContent: 'center', gap: 10 }}>
    {NUMBERED.map((k) => <div key={k} style={{ width: k === n ? 46 : 14, height: 14, borderRadius: 7, background: k === n ? ACCENT : k < n ? 'rgba(14,140,126,0.45)' : 'rgba(15,23,40,0.15)' }} />)}
  </div>
);

const ChapterScene: React.FC<{ n: number; length: number }> = ({ n, length }) => (
  <Shot length={length} push={0.02}>
    <Pastel warm={n % 2 === 0} />
    <Header n={n} ch={CHAPTERS[n]} />
    <Lens ch={CHAPTERS[n]} length={length} />
    <Progress n={n} />
  </Shot>
);

const Intro: React.FC<{ length: number }> = ({ length }) => {
  const s = useSpring(4, 13, 110);
  return (
    <Shot length={length} push={0.04}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 370, top: 560, width: 340, height: 340, transform: `scale(${s})`, filter: 'drop-shadow(0 40px 60px rgba(16,24,40,0.25))' }}>
        <Img src={staticFile('icons/none.svg')} style={{ width: 340, height: 340 }} />
      </div>
      <Words text="How to use" at={10} top={980} size={46} weight={400} color={MUTED} />
      <Words text="Accurate Money Tracker" at={16} accent={[0]} top={1050} size={84} weight={800} per={4} />
    </Shot>
  );
};

const Private: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  return (
    <Shot length={length} push={0.05}>
      <Pastel warm={false} />
      {[0, 1, 2].map((i) => {
        const r = ((f + i * 30) % 90) / 90;
        return <div key={i} style={{ position: 'absolute', left: 540 - 300, top: 900 - 300, width: 600, height: 600, borderRadius: 300, border: '2px solid rgba(14,140,126,0.4)', transform: `scale(${0.5 + r})`, opacity: 1 - r }} />;
      })}
      <div style={{ position: 'absolute', left: 0, right: 0, top: 790, textAlign: 'center', fontSize: 190 }}>🔒</div>
      <Words text="Stays on your phone." accent={[3]} at={4} top={1180} size={80} weight={800} />
      <Words text="No account · No ads · No tracking" at={20} top={1300} size={44} weight={400} color={MUTED} />
    </Shot>
  );
};

const End: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const icons = ['none', 'aurora', 'city_lights', 'block_print', 'great_waves', 'botanical', 'mountain_dawn', 'pop_shapes', 'midnight_gold', 'none'];
  const s = useSpring(0, 12, 120);
  return (
    <Shot length={length + 30} push={0.03}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 350, top: 560, width: 380, height: 380, transform: `scale(${s})`, filter: 'drop-shadow(0 40px 70px rgba(16,24,40,0.3))' }}>
        <Img src={staticFile(`icons/${icons[Math.min(icons.length - 1, Math.floor(f / 4))]}.svg`)} style={{ width: 380, height: 380 }} />
      </div>
      <Words text="Accurate Money Tracker" at={6} accent={[0]} top={1020} size={84} weight={800} per={4} />
      <Words text="Every rupee, in its place." at={F(1.6)} top={1250} size={52} weight={300} color={MUTED} />
      <div style={{ position: 'absolute', left: 0, right: 0, top: 1560, textAlign: 'center', fontFamily: UI_FONT, fontSize: 34, color: INK, fontWeight: 700, letterSpacing: 1, opacity: ease(f, 70, 84) }}>FREE · GITHUB.COM/HARSHAL20M</div>
    </Shot>
  );
};

const SCENES: [number, number, React.FC<{ length: number }>][] = [];
SCENES.push([0, start(1) + 6, Intro]);
NUMBERED.forEach((n) => {
  const S: React.FC<{ length: number }> = ({ length }) => <ChapterScene n={n} length={length} />;
  SCENES.push([start(n) - 6, start(n + 1) + 6, S]);
});
SCENES.push([start(14) - 6, start(15) + 6, Private]);
SCENES.push([start(15) - 6, TOUR_FRAMES, End]);

const speaking = (frame: number) => L.some((l) => frame >= F(l.at) - 6 && frame <= ((l as { end?: number }).end !== undefined ? F((l as { end?: number }).end!) : F(l.at) + F(l.text.split(' ').length * 0.42)) + 6);

export const Tour: React.FC = () => (
  <AbsoluteFill style={{ background: '#F4F6F9' }}>
    <Audio src={staticFile('music_tour.wav')} volume={(f) => interpolate(speaking(f) ? 1 : 0, [0, 1], [0.5, 0.22])} />
    <Audio src={staticFile('vo_tour.wav')} volume={1} />
    {SCENES.map(([from, to, Part], i) => (
      <Sequence key={i} from={from} durationInFrames={to - from}>
        <Part length={to - from} />
      </Sequence>
    ))}
  </AbsoluteFill>
);
