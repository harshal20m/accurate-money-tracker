import React from 'react';
import { AbsoluteFill, Audio, Img, Sequence, interpolate, staticFile, useCurrentFrame } from 'remotion';
import lines from './lines.json';
import { Cutout, DarkStudio, ease, FONT, GRAD, INK, inOut, Pastel, Phone, screen, Shot, TEAL, Touch, useSpring, Words } from './parts';

export const SECONDS = lines.seconds;
const F = (s: number) => Math.round(s * 30);
const at = (i: number) => F(lines.lines[i].at);

// Each scene starts a few frames before its line and overlaps the next one a little (they blur into each other).
const SCENES: [number, number, React.FC<{ length: number }>][] = [];
const scene = (from: number, to: number, c: React.FC<{ length: number }>) => SCENES.push([from, to, c]);

// ---- 1. "Money has always been tracked the same way. Lists. Spreadsheets. Guesswork."
const OldWay: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const rows = ['Groceries', 'Rent', 'Auto', 'Chai', 'Electricity', 'Swiggy', 'Petrol', 'Movie', 'Medicines', 'Phone bill', 'Gift', 'Momos'];
  const blur = 3 + 10 * ease(f, 120, length);
  return (
    <Shot length={length} push={0.1}>
      <Pastel />
      <AbsoluteFill style={{ perspective: 1800 }}>
        <div style={{ position: 'absolute', left: -200, top: -300, width: 1500, transformStyle: 'preserve-3d', transform: `rotateX(52deg) rotateZ(-24deg) translateY(${-420 * (f / length)}px)`, filter: `blur(${blur}px)` }}>
          {Array.from({ length: 30 }, (_, i) => (
            <div key={i} style={{ display: 'flex', gap: 24, marginBottom: 22 }}>
              {[0, 1].map((c) => (
                <div key={c} style={{ flex: 1, background: 'rgba(255,255,255,0.75)', borderRadius: 18, padding: '22px 30px', display: 'flex', justifyContent: 'space-between', fontFamily: 'Consolas, monospace', fontSize: 34, color: '#7A8599' }}>
                  <span>{rows[(i * 2 + c) % rows.length]} ........</span><span>₹ {((i * 37 + c * 91) % 900) + 40}</span>
                </div>
              ))}
            </div>
          ))}
        </div>
      </AbsoluteFill>
      <AbsoluteFill style={{ background: 'radial-gradient(circle at 50% 45%, rgba(238,242,248,0.9) 20%, rgba(238,242,248,0) 65%)' }} />
      <Words text={lines.lines[0].text} at={10} top={760} size={74} weight={300} out={at(1) - 12} />
      <Words text={lines.lines[1].text} at={at(1)} accent={[2]} top={790} size={80} weight={300} per={18} />
    </Shot>
  );
};
scene(0, at(2) + 6, OldWay);

// ---- 2. "Meet Accurate Money Tracker."
const Meet: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const s = useSpring(4, 13, 110);
  const ring = ease(f, 6, 50);
  return (
    <Shot length={length} push={0.04}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 540 - 400, top: 700 - 400, width: 800, height: 800, borderRadius: 400, border: '2px solid rgba(14,140,126,0.35)', transform: `scale(${0.4 + ring})`, opacity: 1 - ring }} />
      <div style={{ position: 'absolute', left: 540 - 170, top: 700 - 170, width: 340, height: 340, transform: `scale(${s})`, filter: `drop-shadow(0 40px 60px rgba(30,60,120,0.35)) blur(${(1 - s) * 10}px)` }}>
        <Img src={staticFile('icons/none.svg')} style={{ width: 340, height: 340 }} />
      </div>
      <Words text="Accurate Money Tracker" at={14} accent={[0]} top={980} size={86} weight={500} per={5} />
    </Shot>
  );
};
scene(at(2) - 6, at(3) + 6, Meet);

// ---- 3. "A calendar that understands your money." The camera glides over a tilted wall of calendars.
const Wall: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const tiles = ['light_cal', 'cal_AURORA', 'light_day', 'cal_CITY_LIGHTS', 'cal_BLOCK_PRINT', 'light_cal', 'cal_GREAT_WAVES', 'cal_BOTANICAL', 'light_day', 'cal_MIDNIGHT_GOLD', 'light_cal', 'cal_POP_SHAPES', 'cal_MOUNTAIN_DAWN', 'light_cal', 'cal_AURORA', 'light_day'];
  const glide = inOut(f, 0, length);
  return (
    <Shot length={length} push={0.08}>
      <Pastel />
      <AbsoluteFill style={{ perspective: 2000 }}>
        <div style={{ position: 'absolute', left: -560, top: 80, transformStyle: 'preserve-3d', transform: `rotateX(42deg) rotateZ(-26deg) translate(${-160 + 380 * glide}px, ${-260 + 260 * glide}px)`, display: 'grid', gridTemplateColumns: 'repeat(4, 420px)', gap: 50 }}>
          {tiles.map((t, i) => {
            const row = Math.floor(i / 4);
            return <Phone key={i} src={screen(t)} height={880} style={{ filter: `blur(${Math.abs(row - 1.5) * 3}px)` }} />;
          })}
        </div>
      </AbsoluteFill>
      <AbsoluteFill style={{ background: 'linear-gradient(#EEF2F8 18%, rgba(238,242,248,0) 34%)' }} />
      <Words text={lines.lines[3].text} at={6} accent={[5]} top={170} size={70} weight={300} />
    </Shot>
  );
};
scene(at(3) - 6, at(4) + 6, Wall);

// ---- 4. "Just tell it what you spent." Typed in words, three entries float out.
const Entry: React.FC<{ icon: string; name: string; cat: string; amount: string; delay: number; x: number; y: number; tilt: number }> = ({ icon, name, cat, amount, delay, x, y, tilt }) => {
  const s = useSpring(delay, 14, 120);
  const f = useCurrentFrame();
  return (
    <div style={{
      position: 'absolute', left: x, top: y + (1 - s) * 120 + 8 * Math.sin((f + delay * 7) / 18), width: 600, padding: '26px 30px', borderRadius: 34, background: 'rgba(255,255,255,0.92)',
      boxShadow: '0 30px 70px rgba(30,50,100,0.22)', display: 'flex', alignItems: 'center', gap: 24, fontFamily: FONT, opacity: s, transform: `perspective(1400px) rotateY(${tilt * (1 - s * 0.6)}deg) scale(${0.85 + 0.15 * s})`, filter: `blur(${(1 - s) * 8}px)`,
    }}>
      <div style={{ width: 84, height: 84, borderRadius: 26, background: '#E6F4F1', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 46 }}>{icon}</div>
      <div style={{ flex: 1 }}>
        <div style={{ fontSize: 40, fontWeight: 600, color: INK }}>{name}</div>
        <div style={{ fontSize: 30, color: '#6B7890' }}>{cat}</div>
      </div>
      <div style={{ fontSize: 42, fontWeight: 600, color: '#C2412D' }}>−{amount}</div>
    </div>
  );
};
const Tell: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const text = 'chai 20, auto 80, momos 120';
  const typed = text.slice(0, Math.max(0, Math.floor((f - 14) / 1.3)));
  const phone = useSpring(0, 20, 70);
  return (
    <Shot length={length} push={0.05}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 470, top: 640 + (1 - phone) * 300, transform: `perspective(2200px) rotateY(${-24 + 8 * (f / length)}deg) rotateX(6deg)`, filter: 'blur(2px)', opacity: 0.9 }}>
        <Phone src={screen('light_tell')} height={1160} />
      </div>
      <div style={{ position: 'absolute', left: 70, right: 70, top: 470, padding: '30px 120px 30px 40px', borderRadius: 44, background: 'rgba(255,255,255,0.9)', boxShadow: '0 24px 60px rgba(30,50,100,0.18)', fontFamily: FONT, fontSize: 46, color: INK, opacity: ease(f, 4, 14) }}>
        ✨ {typed}<span style={{ opacity: f % 16 < 8 && f < 58 ? 1 : 0, color: TEAL }}>|</span>
        <div style={{ position: 'absolute', right: 24, top: 18, width: 84, height: 84, borderRadius: 42, background: GRAD, color: '#fff', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 40 }}>➤</div>
      </div>
      <Touch from={[700, 900]} to={[948, 532]} move={[44, 58]} at={60} />
      <Entry icon="☕" name="Chai" cat="Coffee" amount="₹20" delay={64} x={80} y={700} tilt={-30} />
      <Entry icon="🛺" name="Auto" cat="Taxi & ride-hailing" amount="₹80" delay={70} x={130} y={900} tilt={-24} />
      <Entry icon="🥟" name="Momos" cat="Restaurants" amount="₹120" delay={76} x={80} y={1100} tilt={-30} />
      <Words text={lines.lines[4].text} at={4} accent={[1]} top={210} size={72} weight={300} />
    </Shot>
  );
};
scene(at(4) - 6, at(5) + 6, Tell);

// ---- 5. "Ask where it went." The answer builds itself.
const Ask: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const parts = [{ v: 57, c: '#FFB547', n: 'Bills', a: '₹18,547' }, { v: 24, c: '#B46BE8', n: 'Shopping', a: '₹7,726' }, { v: 14, c: '#F06A6A', n: 'Food & drink', a: '₹4,693' }, { v: 5, c: '#35C0A8', n: 'Other', a: '₹1,453' }];
  const grow = inOut(f, 16, 50);
  let start = 0;
  const R = 230, C = 2 * Math.PI * R;
  return (
    <Shot length={length} push={0.06}>
      <Pastel />
      <div style={{ position: 'absolute', right: 80, top: 420, padding: '26px 38px', borderRadius: '40px 40px 10px 40px', background: GRAD, color: '#fff', fontFamily: FONT, fontSize: 44, opacity: ease(f, 2, 12), transform: `translateY(${(1 - ease(f, 2, 12)) * 30}px)` }}>Where did my money go?</div>
      <div style={{ position: 'absolute', left: 540 - 300, top: 640, width: 600, height: 600, transform: `perspective(1600px) rotateX(${18 - 12 * grow}deg) rotateZ(${-20 + 20 * grow}deg)` }}>
        <svg viewBox="0 0 600 600" width={600} height={600} style={{ filter: 'drop-shadow(0 30px 40px rgba(30,50,100,0.25))' }}>
          {parts.map((p) => {
            const len = (C * p.v * grow) / 100;
            const el = <circle key={p.n} cx={300} cy={300} r={R} fill="none" stroke={p.c} strokeWidth={70} strokeDasharray={`${Math.max(0, len - 6)} ${C}`} strokeDashoffset={-start * C / 100} transform="rotate(-90 300 300)" strokeLinecap="butt" />;
            start += p.v * grow;
            return el;
          })}
        </svg>
        <div style={{ position: 'absolute', inset: 0, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', fontFamily: FONT, color: INK }}>
          <div style={{ fontSize: 34, color: '#6B7890' }}>Spent this month</div>
          <div style={{ fontSize: 66, fontWeight: 600 }}>₹{Math.round(32419 * grow).toLocaleString('en-IN')}</div>
        </div>
      </div>
      {parts.map((p, i) => <Legend key={p.n} {...p} delay={40 + i * 5} y={1320 + i * 118} />)}
      <Words text={lines.lines[5].text} at={4} accent={[3]} top={210} size={80} weight={300} />
    </Shot>
  );
};
const Legend: React.FC<{ n: string; a: string; c: string; v: number; delay: number; y: number }> = ({ n, a, c, v, delay, y }) => {
  const s = useSpring(delay, 15, 140);
  return (
    <div style={{ position: 'absolute', left: 170, right: 170, top: y, display: 'flex', alignItems: 'center', gap: 22, padding: '18px 30px', borderRadius: 28, background: 'rgba(255,255,255,0.85)', fontFamily: FONT, fontSize: 36, color: INK, opacity: s, transform: `translateX(${(1 - s) * 80}px)` }}>
      <div style={{ width: 22, height: 22, borderRadius: 11, background: c }} /><div style={{ flex: 1 }}>{n}</div><div style={{ color: '#6B7890' }}>{v}%</div><div style={{ fontWeight: 600 }}>{a}</div>
    </div>
  );
};
scene(at(5) - 6, at(6) + 6, Ask);

// ---- 6. "Budgets that warn you, before it's too late." A dark studio, a phone turning in the light.
const Warn: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const t = f / length;
  const alert = useSpring(56, 14, 130);
  return (
    <Shot length={length} push={0.05}>
      <DarkStudio />
      <div style={{ position: 'absolute', left: 540 - 300, top: 560, transform: `perspective(1800px) rotateX(${26 - 14 * t}deg) rotateY(${-30 + 22 * t}deg) rotateZ(${12 - 8 * t}deg)` }}>
        <Phone src={screen('budgets')} height={1240} dark />
      </div>
      <div style={{
        position: 'absolute', left: 110, right: 110, top: 1500, padding: '30px 36px', borderRadius: 36, background: 'rgba(255,255,255,0.12)', border: '1.5px solid rgba(255,255,255,0.3)', backdropFilter: 'blur(18px)',
        fontFamily: FONT, color: '#fff', display: 'flex', gap: 24, alignItems: 'center', opacity: alert, transform: `translateY(${(1 - alert) * 80}px)`,
      }}>
        <div style={{ fontSize: 54 }}>🔔</div>
        <div><div style={{ fontSize: 38, fontWeight: 600 }}>Shopping: 154% used</div><div style={{ fontSize: 30, opacity: 0.75 }}>₹2,726 over your budget</div></div>
      </div>
      <Words text={lines.lines[6].text} at={6} accent={[2]} top={190} size={70} weight={300} color="#fff" />
    </Shot>
  );
};
scene(at(6) - 6, at(7) + 6, Warn);

// ---- 7. "Make it yours. Eight designs. Three languages." One tap, and the app changes its whole look.
const Yours: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const looks = ['light_cal', 'cal_AURORA', 'cal_CITY_LIGHTS', 'cal_BLOCK_PRINT', 'cal_GREAT_WAVES', 'cal_BOTANICAL', 'cal_MOUNTAIN_DAWN', 'cal_POP_SHAPES', 'cal_MIDNIGHT_GOLD', 'cal_hi'];
  const step = f < 26 ? 0 : Math.min(looks.length - 1, 1 + Math.floor((f - 26) / 8));
  const flip = f >= 26 ? ((f - 26) % 8) / 8 : 1;
  const langs = [['English', 0], ['हिन्दी', 1], ['मराठी', 2]] as const;
  return (
    <Shot length={length} push={0.05}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 540 - 285, top: 520, transform: `perspective(2000px) rotateY(${12 * Math.sin(f / 30)}deg) rotateX(4deg) scale(${1 - 0.02 * Math.sin(flip * Math.PI)})` }}>
        <Phone src={screen(looks[step])} height={1180} />
      </div>
      <Touch from={[820, 1500]} to={[540, 1250]} move={[8, 22]} at={24} />
      {langs.map(([w, i]) => {
        const s = ease(f, 84 + i * 6, 98 + i * 6);
        const pos = [[70, 900], [760, 1040], [90, 1460]][i];
        return <div key={w} style={{ position: 'absolute', left: pos[0], top: pos[1] + 6 * Math.sin((f + i * 20) / 16), padding: '22px 36px', borderRadius: 999, background: 'rgba(255,255,255,0.92)', boxShadow: '0 20px 50px rgba(30,50,100,0.2)', fontFamily: FONT, fontSize: 44, fontWeight: 600, color: INK, opacity: s, transform: `scale(${0.7 + 0.3 * s})`, filter: `blur(${(1 - s) * 8}px)` }}>{w}</div>;
      })}
      <Words text="Make it yours." at={4} accent={[2]} top={190} size={80} weight={300} />
      <Words text="Eight designs. Three languages." at={44} top={310} size={52} weight={400} color="#4A5870" />
    </Shot>
  );
};
scene(at(7) - 6, at(8) + 6, Yours);

// ---- 8. "Split the bill, and know who owes you."
const Person: React.FC<{ letter: string; name: string; text: string; color: string; delay: number; x: number; y: number; settled?: number }> = ({ letter, name, text, color, delay, x, y, settled = 0 }) => {
  const s = useSpring(delay, 14, 120);
  const f = useCurrentFrame();
  return (
    <div style={{ position: 'absolute', left: x, top: y + 6 * Math.sin((f + delay * 5) / 17), width: 620, padding: '24px 28px', borderRadius: 34, background: 'rgba(255,255,255,0.93)', boxShadow: '0 28px 60px rgba(30,50,100,0.2)', display: 'flex', alignItems: 'center', gap: 24, fontFamily: FONT, opacity: s, transform: `translateY(${(1 - s) * 90}px) scale(${0.9 + 0.1 * s})`, filter: `blur(${(1 - s) * 8}px)` }}>
      <div style={{ width: 90, height: 90, borderRadius: 45, background: color, color: '#fff', fontSize: 44, fontWeight: 600, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>{letter}</div>
      <div style={{ flex: 1 }}><div style={{ fontSize: 40, fontWeight: 600, color: INK }}>{name}</div><div style={{ fontSize: 32, color: settled > 0.5 ? TEAL : '#2E8B57' }}>{settled > 0.5 ? '✓ Settled' : text}</div></div>
    </div>
  );
};
const Split: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const bill = useSpring(6, 15, 120);
  const done = f > 78 ? 1 : 0;
  return (
    <Shot length={length} push={0.05}>
      <Pastel />
      <div style={{ position: 'absolute', left: 500, top: 520, transform: 'perspective(2000px) rotateY(-26deg)', filter: 'blur(5px)', opacity: 0.55 }}>
        <Phone src={screen('light_lending')} height={1100} />
      </div>
      <div style={{ position: 'absolute', left: 80, top: 470, width: 620, padding: '30px 34px', borderRadius: 36, background: GRAD, color: '#fff', fontFamily: FONT, opacity: bill, transform: `translateY(${(1 - bill) * 60}px)` }}>
        <div style={{ fontSize: 34, opacity: 0.85 }}>Dinner · split with 3</div><div style={{ fontSize: 56, fontWeight: 600 }}>₹1,200 → ₹300 each</div>
      </div>
      <Person letter="R" name="Raj" text="owes you ₹300" color="#C2185B" delay={22} x={140} y={760} />
      <Person letter="A" name="Amit" text="owes you ₹300" color="#2E7D32" delay={28} x={240} y={960} />
      <Person letter="N" name="Neha" text="owes you ₹300" color="#3949AB" delay={34} x={140} y={1160} settled={done} />
      <div style={{ position: 'absolute', left: 560, top: 1365, padding: '22px 40px', borderRadius: 999, background: done ? TEAL : '#fff', color: done ? '#fff' : TEAL, border: `3px solid ${TEAL}`, fontFamily: FONT, fontSize: 40, fontWeight: 600, opacity: ease(f, 44, 54) }}>{done ? 'Paid back ✓' : 'Settle up'}</div>
      <Touch from={[900, 1700]} to={[700, 1405]} move={[56, 72]} at={74} />
      <Words text={lines.lines[8].text} at={4} accent={[6]} top={200} size={66} weight={300} />
    </Shot>
  );
};
scene(at(8) - 6, at(9) + 6, Split);

// ---- 9. "The AI lives on your phone. Your data never leaves it."
const Private: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const s = useSpring(4, 16, 90);
  return (
    <Shot length={length} push={0.06}>
      <Pastel warm={false} />
      {[0, 1, 2].map((i) => {
        const r = ((f + i * 30) % 90) / 90;
        return <div key={i} style={{ position: 'absolute', left: 540 - 380, top: 1060 - 380, width: 760, height: 760, borderRadius: 380, border: '2px solid rgba(14,140,126,0.4)', transform: `scale(${0.5 + r})`, opacity: 1 - r }} />;
      })}
      <div style={{ position: 'absolute', left: 540 - 250, top: 560 + (1 - s) * 200, opacity: s, transform: 'perspective(1800px) rotateX(8deg)' }}>
        <Phone src={screen('light_tell')} height={1000}>
          <div style={{ position: 'absolute', inset: 0, background: 'rgba(238,242,248,0.55)', backdropFilter: 'blur(6px)' }} />
          <div style={{ position: 'absolute', left: 0, right: 0, top: 380, textAlign: 'center', fontSize: 170 }}>🔒</div>
        </Phone>
      </div>
      <div style={{ position: 'absolute', left: 0, right: 0, top: 1660, textAlign: 'center', fontFamily: FONT, fontSize: 38, color: '#4A5870', opacity: ease(f, 70, 84) }}>No account · No ads · No tracking</div>
      <Words text="The AI lives on your phone." at={4} accent={[4]} top={200} size={72} weight={300} />
      <Words text="Your data never leaves it." at={F(1.9)} accent={[3]} top={300} size={60} weight={300} color="#4A5870" />
    </Shot>
  );
};
scene(at(9) - 6, at(10) + 6, Private);

// ---- 10. "Accurate Money Tracker. Every rupee, in its place."
const End: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const icons = ['none', 'aurora', 'city_lights', 'block_print', 'great_waves', 'botanical', 'mountain_dawn', 'pop_shapes', 'midnight_gold', 'none'];
  const icon = icons[Math.min(icons.length - 1, Math.floor(f / 4))];
  const s = useSpring(0, 12, 120);
  return (
    <Shot length={length + 20} push={0.03}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 540 - 190, top: 520, width: 380, height: 380, transform: `scale(${s})`, filter: 'drop-shadow(0 40px 70px rgba(30,60,120,0.35))' }}>
        <Img src={staticFile(`icons/${icon}.svg`)} style={{ width: 380, height: 380 }} />
      </div>
      <Words text="Accurate Money Tracker" at={6} accent={[0]} top={980} size={86} weight={500} per={4} />
      <Words text="Every rupee, in its place." at={F(1.6)} top={1140} size={56} weight={300} color="#4A5870" />
      <div style={{ position: 'absolute', left: 0, right: 0, top: 1500, textAlign: 'center', fontFamily: FONT, fontSize: 38, color: TEAL, fontWeight: 600, opacity: ease(f, 70, 84) }}>Free · github.com/harshal20m</div>
    </Shot>
  );
};
scene(at(10) - 6, F(SECONDS), End);

/** Music a little quieter while the voice speaks. */
const speaking = (frame: number) => lines.lines.some((l) => frame >= F(l.at) - 6 && frame <= F(l.at) + F(l.text.split(' ').length * 0.42) + 6);

export const Ad: React.FC = () => (
  <AbsoluteFill style={{ background: '#EEF2F8' }}>
    <Audio src={staticFile('music.wav')} volume={(f) => interpolate(speaking(f) ? 1 : 0, [0, 1], [0.6, 0.28])} />
    <Audio src={staticFile('vo.wav')} volume={1} />
    {SCENES.map(([from, to, Part], i) => (
      <Sequence key={i} from={from} durationInFrames={to - from}>
        <Part length={to - from} />
      </Sequence>
    ))}
  </AbsoluteFill>
);

export const FRAMES = F(SECONDS);
export { Cutout };
