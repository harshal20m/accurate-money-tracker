import React from 'react';
import { AbsoluteFill, Audio, Img, Sequence, interpolate, staticFile, useCurrentFrame } from 'remotion';
import lines from './lines.json';
import { DarkStudio, ease, inOut, Pastel, screen, Shot, Touch, useSpring, Words } from './parts';
import { ACCENT, Bar, Button, Chip, Count, In, INK, Label, LINE, MonthGrid, MUTED, Panel, Row, SOFT, Typed, UI_FONT } from './ui';

export const SECONDS = lines.seconds;
const F = (s: number) => Math.round(s * 30);
const at = (i: number) => F(lines.lines[i].at);
const SCENES: [number, number, React.FC<{ length: number }>][] = [];
const scene = (from: number, to: number, c: React.FC<{ length: number }>) => SCENES.push([from, to, c]);

/** The app panel on a slow 3D camera move: [from]/[to] are rotations in degrees over the scene. */
const Stage: React.FC<{ length: number; rx?: [number, number]; ry?: [number, number]; rz?: [number, number]; children: React.ReactNode }> = ({ length, rx = [10, 4], ry = [-14, -4], rz = [0, 0], children }) => {
  const f = useCurrentFrame();
  const t = inOut(f, 0, length);
  const v = (a: [number, number]) => a[0] + (a[1] - a[0]) * t;
  return <AbsoluteFill style={{ perspective: 2400 }}><AbsoluteFill style={{ transformStyle: 'preserve-3d', transform: `rotateX(${v(rx)}deg) rotateY(${v(ry)}deg) rotateZ(${v(rz)}deg)` }}>{children}</AbsoluteFill></AbsoluteFill>;
};

// ---- 1. "Lists. Spreadsheets. Guesswork." Three beats: each word lands big, the camera jolts with it.
// Each word lands when the voice says it (tts.py writes when each phrase starts).
const PH = (lines.lines[0] as { phrases?: number[] }).phrases ?? [0, 0.8, 1.7];
const BEATS = PH.map((s) => Math.round((lines.lines[0].at + s) * 30) + 2);
const Beat: React.FC<{ word: string; at: number; next?: number; accent?: boolean }> = ({ word, at: a, next, accent }) => {
  const f = useCurrentFrame();
  const inn = ease(f, a, a + 7);
  const out = next === undefined ? 0 : ease(f, next - 2, next + 6);
  const shake = accent && f >= a && f < a + 10 ? Math.sin(f * 2.3) * (a + 10 - f) * 1.6 : 0;
  return (
    <div style={{
      position: 'absolute', left: 0, right: 0, top: 830, textAlign: 'center', fontFamily: UI_FONT, fontSize: accent ? 150 : 112, fontWeight: accent ? 800 : 300, letterSpacing: -3,
      color: accent ? '#0E8C7E' : INK, opacity: inn * (1 - out), transform: `translate(${shake}px, ${-90 * out}px) scale(${1.35 - 0.35 * inn - 0.15 * out})`, filter: `blur(${(1 - inn) * 16 + out * 10}px)`,
    }}>{word}</div>
  );
};
const OldWay: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const rows = ['Groceries', 'Rent', 'Auto', 'Chai', 'Electricity', 'Swiggy', 'Petrol', 'Movie', 'Medicines', 'Phone bill', 'Gift', 'Momos'];
  // the camera jumps a little on every beat, like a cut
  const jolt = BEATS.reduce((s, b, i) => s + ease(f, b, b + 8) * (i === 2 ? 1.6 : 1), 0);
  return (
    <Shot length={length} push={0.12}>
      <Pastel />
      <AbsoluteFill style={{ perspective: 1800 }}>
        <div style={{ position: 'absolute', left: -200, top: -300, width: 1500, transform: `rotateX(${52 - 4 * jolt}deg) rotateZ(${-24 + 5 * jolt}deg) translateY(${-160 * jolt}px) scale(${1 + 0.06 * jolt})`, filter: `blur(${2 + 3 * jolt}px)` }}>
          {Array.from({ length: 30 }, (_, i) => (
            <div key={i} style={{ display: 'flex', gap: 24, marginBottom: 22 }}>
              {[0, 1].map((c) => (
                <div key={c} style={{ flex: 1, background: 'rgba(255,255,255,0.8)', borderRadius: 18, padding: '22px 30px', display: 'flex', justifyContent: 'space-between', fontFamily: 'Consolas, monospace', fontSize: 34, color: '#8A93A3' }}>
                  <span>{rows[(i * 2 + c) % rows.length]} ........</span><span>₹ {((i * 37 + c * 91) % 900) + 40}</span>
                </div>
              ))}
            </div>
          ))}
        </div>
      </AbsoluteFill>
      <AbsoluteFill style={{ background: 'radial-gradient(circle at 50% 47%, rgba(244,246,249,0.96) 24%, rgba(244,246,249,0) 64%)' }} />
      <Beat word="Lists." at={BEATS[0]} next={BEATS[1]} />
      <Beat word="Spreadsheets." at={BEATS[1]} next={BEATS[2]} />
      <Beat word="Guesswork." at={BEATS[2]} accent />
    </Shot>
  );
};
scene(0, at(1) + 6, OldWay);

// ---- 2. "Meet Accurate Money Tracker."
const Meet: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const s = useSpring(4, 13, 110);
  const ring = ease(f, 6, 50);
  return (
    <Shot length={length} push={0.04}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 140, top: 300, width: 800, height: 800, borderRadius: 400, border: '2px solid rgba(14,140,126,0.35)', transform: `scale(${0.4 + ring})`, opacity: 1 - ring }} />
      <div style={{ position: 'absolute', left: 370, top: 530, width: 340, height: 340, transform: `scale(${s})`, filter: `drop-shadow(0 40px 60px rgba(16,24,40,0.25)) blur(${(1 - s) * 10}px)` }}>
        <Img src={staticFile('icons/none.svg')} style={{ width: 340, height: 340 }} />
      </div>
      <Words text="Meet" at={10} top={960} size={46} weight={400} color={MUTED} />
      <Words text="Accurate Money Tracker" at={16} accent={[0]} top={1030} size={84} weight={700} per={5} />
    </Shot>
  );
};
scene(at(1) - 6, at(2) + 6, Meet);

// ---- 3. "A calendar that understands your money." The month fills day by day, a tap opens the day.
const Calendar: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const fill = ease(f, 8, 62);
  const sheet = ease(f, 74, 92);
  return (
    <Shot length={length} push={0.05}>
      <Pastel />
      <Stage length={length} rx={[16, 6]} ry={[-18, -6]} rz={[-3, 0]}>
        <In at={0} y={160}>
          <Panel w={900} h={1260} style={{ left: 90, top: 520 }}>
            <div style={{ padding: 40 }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', height: 70 }}>
                <Label size={48} color={INK} weight={800}>December 2026</Label><Label size={40}>🔔  ⚙</Label>
              </div>
              <div style={{ display: 'flex', gap: 16, marginTop: 20, height: 150 }}>
                {[['Spent', 32419], ['Income', 75000], ['Net', 42581]].map(([n, v], i) => (
                  <div key={n} style={{ flex: 1, borderRadius: 30, background: i === 0 ? INK : '#F3F5F8', color: i === 0 ? '#fff' : INK, padding: '22px 24px' }}>
                    <Label size={26} color={i === 0 ? 'rgba(255,255,255,0.7)' : MUTED}>{n}</Label>
                    <div style={{ fontSize: 40, fontWeight: 800, marginTop: 8 }}><Count to={v as number} start={8 + i * 6} end={60} /></div>
                  </div>
                ))}
              </div>
              <div style={{ marginTop: 40 }}><MonthGrid fill={fill} cell={106} selected={f >= 70 ? 19 : undefined} /></div>
            </div>
            <Touch from={[640, 1000]} to={[789, 666]} move={[56, 68]} at={70} />
            <div style={{ position: 'absolute', left: 0, right: 0, top: 1260 - 560 * sheet, height: 600, background: '#fff', borderRadius: '44px 44px 0 0', boxShadow: '0 -20px 60px rgba(16,24,40,0.12)', padding: '28px 40px' }}>
              <div style={{ width: 80, height: 8, borderRadius: 4, background: LINE, margin: '0 auto 24px' }} />
              <Label size={36} color={INK} weight={800}>Saturday, 19 December</Label>
              <Label size={26}>Spent ₹3,868</Label>
              <Row icon="🛵" title="Swiggy" sub="My Bank" amount="₹506" />
              <Row icon="🛍️" title="Amazon" sub="Credit Card" amount="₹2,870" />
              <Row icon="🛒" title="Sabzi and milk" sub="Cash" amount="₹460" />
            </div>
          </Panel>
        </In>
      </Stage>
      <AbsoluteFill style={{ background: 'linear-gradient(#F4F6F9 20%, rgba(244,246,249,0) 30%)' }} />
      <Words text="A calendar that" at={6} top={190} size={56} weight={300} />
      <Words text="understands your money." at={14} accent={[2]} top={262} size={76} weight={700} />
    </Shot>
  );
};
scene(at(2) - 6, at(3) + 6, Calendar);

// ---- 4. "Just tell it what you spent." Words in, three entries out, saved with one tap.
const Draft: React.FC<{ at: number; icon: string; name: string; cat: string; amount: string }> = ({ at: a, icon, name, cat, amount }) => (
  <In at={a} y={50}>
    <div style={{ border: `2px solid ${LINE}`, borderRadius: 32, padding: '6px 28px 20px', marginBottom: 18, background: '#fff' }}>
      <Row icon={icon} title={name} sub={cat} amount={amount} />
      <div style={{ display: 'flex', gap: 12 }}><Chip on>{cat.split(' ')[0]}</Chip><Chip>Cash</Chip><Chip>Today</Chip></div>
    </div>
  </In>
);
const Tell: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const sent = f >= 56;
  const saved = f >= 100;
  return (
    <Shot length={length} push={0.05}>
      <Pastel warm={false} />
      <Stage length={length} rx={[8, 4]} ry={[16, 6]}>
        <In at={0} y={140}>
          <Panel w={900} h={1260} style={{ left: 90, top: 520 }}>
            <div style={{ padding: '36px 40px', display: 'flex', alignItems: 'center', gap: 18 }}>
              <Label size={44} color={INK} weight={800}>✨ Tell AI</Label>
            </div>
            <div style={{ padding: '0 40px' }}>
              {sent && <In at={56} y={30} style={{ display: 'flex', justifyContent: 'flex-end' }}><div style={{ background: INK, color: '#fff', borderRadius: '34px 34px 8px 34px', padding: '20px 30px', fontSize: 32, fontWeight: 600 }}>chai 20, auto 80, momos 120</div></In>}
              {f >= 60 && f < 70 && <Label size={30} style={{ marginTop: 26 }}>Reading…</Label>}
              <div style={{ marginTop: 26 }}>
                {f >= 68 && <Label size={28} color={ACCENT} weight={700} style={{ marginBottom: 14 }}>3 entries found</Label>}
                {f >= 68 && <Draft at={68} icon="☕" name="Chai" cat="Coffee" amount="₹20" />}
                {f >= 74 && <Draft at={74} icon="🛺" name="Auto" cat="Taxi & ride-hailing" amount="₹80" />}
                {f >= 80 && <Draft at={80} icon="🥟" name="Momos" cat="Restaurants" amount="₹120" />}
              </div>
            </div>
            {!sent && (
              <div style={{ position: 'absolute', left: 40, right: 40, bottom: 50, border: `3px solid ${INK}`, borderRadius: 40, padding: '28px 130px 28px 32px', fontSize: 34, fontWeight: 600, minHeight: 50 }}>
                <Typed text="chai 20, auto 80, momos 120" start={8} speed={1.3} />
                <div style={{ position: 'absolute', right: 14, top: 12, width: 80, height: 80, borderRadius: 40, background: ACCENT, color: '#fff', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 34 }}>➤</div>
              </div>
            )}
            {f >= 88 && <In at={88} style={{ position: 'absolute', left: 40, right: 40, bottom: 50 }}><Button pressed={f >= 98 && f < 104} style={{ width: '100%', boxSizing: 'border-box', background: saved ? ACCENT : INK }}>{saved ? '✓ 3 entries added' : 'Save 3 entries'}</Button></In>}
            <Touch from={[600, 1300]} to={[780, 1158]} move={[40, 52]} at={54} />
            <Touch from={[700, 1300]} to={[450, 1170]} move={[90, 98]} at={98} />
          </Panel>
        </In>
      </Stage>
      <AbsoluteFill style={{ background: 'linear-gradient(#F4F6F9 20%, rgba(244,246,249,0) 30%)' }} />
      <Words text="Just tell it" at={4} accent={[1]} top={180} size={88} weight={700} />
      <Words text="what you spent." at={12} top={290} size={60} weight={300} />
    </Shot>
  );
};
scene(at(3) - 6, at(4) + 6, Tell);

// ---- 5. "Ask where it went." A question, and an answer that draws itself.
const Ask: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const parts = [{ v: 57, o: 1, n: 'Bills', a: '₹18,547' }, { v: 24, o: 0.6, n: 'Shopping', a: '₹7,726' }, { v: 14, o: 0.35, n: 'Food & drink', a: '₹4,693' }, { v: 5, o: 0.15, n: 'Other', a: '₹1,453' }];
  const grow = inOut(f, 18, 52);
  const R = 150, C = 2 * Math.PI * R;
  let start = 0;
  return (
    <Shot length={length} push={0.06}>
      <Pastel />
      <Stage length={length} rx={[6, 2]} ry={[-12, -2]}>
        <Panel w={900} h={1260} style={{ left: 90, top: 520 }}>
          <div style={{ padding: '36px 40px' }}>
            <Label size={44} color={INK} weight={800}>✨ Tell AI</Label>
            <In at={2} y={30} style={{ display: 'flex', justifyContent: 'flex-end', marginTop: 30 }}>
              <div style={{ background: INK, color: '#fff', borderRadius: '34px 34px 8px 34px', padding: '20px 30px', fontSize: 32, fontWeight: 600 }}>Where did my money go?</div>
            </In>
            <In at={12} y={40} style={{ marginTop: 30 }}>
              <div style={{ border: `2px solid ${LINE}`, borderRadius: '34px 34px 34px 8px', padding: 34 }}>
                <div style={{ fontSize: 32, fontWeight: 600, lineHeight: 1.35 }}><Typed text="Most went to Bills: ₹18,547 this month." start={14} speed={0.9} caret={false} /></div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 34, marginTop: 30 }}>
                  <svg viewBox="0 0 360 360" width={300} height={300}>
                    {parts.map((p) => {
                      const len = (C * p.v * grow) / 100;
                      const el = <circle key={p.n} cx={180} cy={180} r={R} fill="none" stroke={ACCENT} strokeOpacity={p.o} strokeWidth={50} strokeDasharray={`${Math.max(0, len - 5)} ${C}`} strokeDashoffset={(-start * C) / 100} transform="rotate(-90 180 180)" />;
                      start += p.v * grow;
                      return el;
                    })}
                    <text x={180} y={175} textAnchor="middle" fontFamily={UI_FONT} fontSize={26} fill={MUTED}>Spent</text>
                    <text x={180} y={212} textAnchor="middle" fontFamily={UI_FONT} fontSize={36} fontWeight={800} fill={INK}>₹{Math.round(32419 * grow).toLocaleString('en-IN')}</text>
                  </svg>
                  <div style={{ flex: 1 }}>
                    {parts.map((p, i) => (
                      <In key={p.n} at={30 + i * 5} y={20}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 14, fontSize: 28, padding: '8px 0' }}>
                          <div style={{ width: 18, height: 18, borderRadius: 9, background: ACCENT, opacity: p.o }} /><div style={{ flex: 1 }}>{p.n}</div><b>{p.v}%</b>
                        </div>
                      </In>
                    ))}
                  </div>
                </div>
              </div>
            </In>
          </div>
        </Panel>
      </Stage>
      <AbsoluteFill style={{ background: 'linear-gradient(#F4F6F9 20%, rgba(244,246,249,0) 30%)' }} />
      <Words text="Ask where it went." at={4} accent={[3]} top={220} size={84} weight={700} />
    </Shot>
  );
};
scene(at(4) - 6, at(5) + 6, Ask);

// ---- 6. "Budgets that warn you, before it's too late." Dark studio; bars grow, one runs over, a notification drops in.
const Warn: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const note = useSpring(64, 15, 140);
  const items: [string, string, number, string][] = [['🛒', 'Groceries', 0.48, '₹2,901 of ₹6,000'], ['🍽️', 'Restaurants', 0.31, '₹949 of ₹3,000'], ['🛍️', 'Shopping', 1.54, '₹2,726 over']];
  return (
    <Shot length={length} push={0.05}>
      <DarkStudio />
      <Stage length={length} rx={[24, 8]} ry={[-26, -6]} rz={[8, 2]}>
        <In at={0} y={180}>
          <Panel w={880} h={940} dark style={{ left: 100, top: 660 }}>
            <div style={{ padding: 44 }}>
              <Label size={46} color="#fff" weight={800}>Budgets</Label>
              <Label size={28} color="rgba(255,255,255,0.6)">December 2026</Label>
              {items.map(([icon, n, v, sub], i) => (
                <div key={n} style={{ marginTop: 44 }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 34, fontWeight: 700, marginBottom: 14 }}><span>{icon}  {n}</span><span>{Math.round(v * 100 * ease(f, 12 + i * 8, 52 + i * 8))}%</span></div>
                  <Bar to={v} start={12 + i * 8} end={52 + i * 8} dark />
                  <div style={{ fontSize: 26, color: v > 1 ? '#fff' : 'rgba(255,255,255,0.55)', marginTop: 10, fontWeight: v > 1 ? 700 : 500 }}>{sub}</div>
                </div>
              ))}
            </div>
          </Panel>
        </In>
      </Stage>
      <div style={{ position: 'absolute', left: 70, right: 70, top: 470 + (1 - note) * -180, opacity: note, padding: '26px 30px', borderRadius: 40, background: 'rgba(255,255,255,0.14)', border: '1.5px solid rgba(255,255,255,0.25)', backdropFilter: 'blur(20px)', display: 'flex', gap: 24, alignItems: 'center', fontFamily: UI_FONT, color: '#fff' }}>
        <Img src={staticFile('icons/none.svg')} style={{ width: 84, height: 84, borderRadius: 22 }} />
        <div><div style={{ fontSize: 32, fontWeight: 800 }}>Shopping budget: 154% used</div><div style={{ fontSize: 26, opacity: 0.75 }}>₹2,726 over for December · now</div></div>
      </div>
      <Words text="Budgets that warn you," at={6} accent={[2]} top={170} size={66} weight={700} color="#fff" />
      <Words text="before it's too late." at={18} top={260} size={56} weight={300} color="rgba(255,255,255,0.8)" />
    </Shot>
  );
};
scene(at(5) - 6, at(6) + 6, Warn);

// ---- 7. "Make it yours. Eight designs. Three languages." A tap changes the whole look, then the language.
const DESIGNS = ['cal_AURORA', 'cal_CITY_LIGHTS', 'cal_BLOCK_PRINT', 'cal_GREAT_WAVES', 'cal_BOTANICAL', 'cal_MOUNTAIN_DAWN', 'cal_POP_SHAPES', 'cal_MIDNIGHT_GOLD'];
const HEADS: Record<string, string[]> = {
  en: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'], hi: ['रवि', 'सोम', 'मंगल', 'बुध', 'गुरु', 'शुक्र', 'शनि'], mr: ['रवि', 'सोम', 'मंगळ', 'बुध', 'गुरु', 'शुक्र', 'शनि'],
};
const Yours: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const design = f >= 18 && f < 66 ? DESIGNS[Math.min(7, Math.floor((f - 18) / 6))] : null;
  const lang = f < 84 ? 'en' : f < 104 ? 'hi' : 'mr';
  const title = { en: 'December 2026', hi: 'दिसंबर 2026', mr: 'डिसेंबर 2026' }[lang];
  const shown = design ? 1 - ease(f, 62, 68) : 0;
  return (
    <Shot length={length} push={0.05}>
      <Pastel warm={false} />
      <Stage length={length} rx={[6, 3]} ry={[12, -6]}>
        <Panel w={820} h={1180} style={{ left: 130, top: 480 }}>
          <div style={{ padding: 36 }}>
            <Label size={46} color={INK} weight={800}>{title}</Label>
            <div style={{ marginTop: 30 }}><MonthGrid fill={1} cell={96} heads={HEADS[lang]} /></div>
          </div>
          {design && <Img src={screen(design)} style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover', objectPosition: 'top', opacity: shown }} />}
        </Panel>
      </Stage>
      <div style={{ position: 'absolute', left: 0, right: 0, top: 1720, display: 'flex', justifyContent: 'center', gap: 18, fontFamily: UI_FONT }}>
        {f < 70
          ? DESIGNS.map((d, i) => <div key={d} style={{ width: 84, height: 84, borderRadius: 42, overflow: 'hidden', border: design === d ? `4px solid ${INK}` : '4px solid #fff', boxShadow: '0 10px 24px rgba(16,24,40,0.15)' }}><Img src={screen(d)} style={{ width: 84 * 4, marginLeft: -40, marginTop: -60 }} /></div>)
          : [['English', 'en'], ['हिन्दी', 'hi'], ['मराठी', 'mr']].map(([w, k]) => <In key={k} at={70} y={20}><Chip on={lang === k} style={{ fontSize: 36, padding: '18px 34px' }}>{w}</Chip></In>)}
      </div>
      <Touch from={[540, 1600]} to={[155, 1762]} move={[4, 14]} at={16} />
      <Touch from={[540, 1600]} to={[540, 1762]} move={[72, 80]} at={82} />
      <Touch from={[540, 1600]} to={[750, 1762]} move={[90, 100]} at={102} />
      <Words text="Make it yours." at={4} accent={[2]} top={170} size={88} weight={700} />
      <Words text="Eight designs. Three languages." at={40} top={290} size={48} weight={300} color={MUTED} />
    </Shot>
  );
};
scene(at(6) - 6, at(7) + 6, Yours);

// ---- 8. "Split the bill, and know who owes you." An amount, Split, three friends, one pays back.
const KEYS = ['1', '2', '0', '0'];
const Split: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const typed = KEYS.slice(0, Math.max(0, Math.min(4, Math.floor((f - 4) / 5)))).join('');
  const amount = typed ? Number(typed).toLocaleString('en-IN') : '0';
  const split = f >= 34;
  const paid = f >= 86;
  const friends: [string, string][] = [['R', 'Raj'], ['A', 'Amit'], ['N', 'Neha']];
  return (
    <Shot length={length} push={0.05}>
      <Pastel />
      <Stage length={length} rx={[10, 4]} ry={[-14, -4]}>
        <Panel w={900} h={1220} style={{ left: 90, top: 540 }}>
          <div style={{ padding: 40 }}>
            <div style={{ display: 'flex', gap: 12 }}><Chip on>Expense</Chip><Chip>Income</Chip><Chip>Transfer</Chip></div>
            <div style={{ textAlign: 'right', fontSize: 110, fontWeight: 800, marginTop: 30 }}>₹{amount}</div>
            <div style={{ display: 'flex', gap: 12, marginTop: 10 }}><Chip>🍽️ Restaurants</Chip><Chip on={split}>👥 Split</Chip></div>
            {split && (
              <div style={{ marginTop: 30 }}>
                {friends.map(([l, n], i) => (
                  <In key={n} at={38 + i * 6} y={30}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 22, padding: '16px 0', borderBottom: `2px solid ${LINE}` }}>
                      <div style={{ width: 76, height: 76, borderRadius: 38, background: i === 2 && paid ? ACCENT : INK, color: '#fff', fontSize: 34, fontWeight: 800, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>{i === 2 && paid ? '✓' : l}</div>
                      <div style={{ flex: 1, fontSize: 34, fontWeight: 700 }}>{n}</div>
                      <div style={{ fontSize: 30, color: i === 2 && paid ? ACCENT : MUTED, fontWeight: 600 }}>{i === 2 && paid ? 'paid back ₹300' : 'owes you ₹300'}</div>
                    </div>
                  </In>
                ))}
                <In at={58} y={20}><div style={{ marginTop: 26, padding: '22px 28px', borderRadius: 28, background: SOFT, fontSize: 30, fontWeight: 600 }}>Your share ₹300 · they owe you {paid ? '₹600' : '₹900'}</div></In>
                <In at={64} y={20} style={{ marginTop: 26 }}><Button pressed={f >= 82 && f < 88} filled={!paid}>{paid ? 'Settled with Neha' : 'Settle up with Neha'}</Button></In>
              </div>
            )}
          </div>
          <Touch from={[500, 1100]} to={[560, 425]} move={[22, 30]} at={32} />
          <Touch from={[700, 1100]} to={[330, 1010]} move={[72, 80]} at={82} />
        </Panel>
      </Stage>
      <AbsoluteFill style={{ background: 'linear-gradient(#F4F6F9 20%, rgba(244,246,249,0) 30%)' }} />
      <Words text="Split the bill," at={4} top={180} size={60} weight={300} />
      <Words text="know who owes you." at={14} accent={[2]} top={260} size={80} weight={700} />
    </Shot>
  );
};
scene(at(7) - 6, at(8) + 6, Split);

// ---- 9. "The AI lives on your phone. Your data never leaves it." Flight mode on, it still answers.
const Private: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const off = ease(f, 32, 40);
  return (
    <Shot length={length} push={0.06}>
      <Pastel warm={false} />
      <Stage length={length} rx={[8, 2]} ry={[10, -4]}>
        <Panel w={900} h={1180} style={{ left: 90, top: 560 }}>
          <div style={{ padding: 40 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: '26px 32px', borderRadius: 32, background: '#F3F5F8' }}>
              <div><div style={{ fontSize: 34, fontWeight: 800 }}>✈  Flight mode</div><div style={{ fontSize: 26, color: MUTED }}>{off > 0.5 ? 'No internet' : 'Off'}</div></div>
              <div style={{ width: 120, height: 64, borderRadius: 32, background: off > 0.5 ? ACCENT : '#D5DAE2', position: 'relative' }}>
                <div style={{ position: 'absolute', top: 6, left: 6 + 56 * off, width: 52, height: 52, borderRadius: 26, background: '#fff' }} />
              </div>
            </div>
            {f >= 50 && <In at={50} y={30} style={{ display: 'flex', justifyContent: 'flex-end', marginTop: 50 }}><div style={{ background: INK, color: '#fff', borderRadius: '34px 34px 8px 34px', padding: '20px 30px', fontSize: 32, fontWeight: 600 }}>coffee 120</div></In>}
            {f >= 64 && <In at={64} y={40} style={{ marginTop: 26 }}><div style={{ border: `2px solid ${LINE}`, borderRadius: '34px 34px 34px 8px', padding: '6px 30px' }}><Row icon="☕" title="Coffee" sub="Saved on this phone" amount="₹120" /></div></In>}
            {f >= 84 && <In at={84} y={30} style={{ marginTop: 50, textAlign: 'center' }}><div style={{ fontSize: 120 }}>🔒</div><div style={{ fontSize: 30, color: MUTED, fontWeight: 600 }}>No account · No ads · No tracking</div></In>}
          </div>
          <Touch from={[500, 900]} to={[770, 148]} move={[18, 28]} at={30} />
        </Panel>
      </Stage>
      <AbsoluteFill style={{ background: 'linear-gradient(#F4F6F9 20%, rgba(244,246,249,0) 30%)' }} />
      <Words text="The AI lives on your phone." at={4} accent={[4]} top={190} size={66} weight={700} />
      <Words text="Your data never leaves it." at={F(1.9)} top={290} size={52} weight={300} color={MUTED} />
    </Shot>
  );
};
scene(at(8) - 6, at(9) + 6, Private);

// ---- 10. "Accurate Money Tracker. Every rupee, in its place."
const End: React.FC<{ length: number }> = ({ length }) => {
  const f = useCurrentFrame();
  const icons = ['none', 'aurora', 'city_lights', 'block_print', 'great_waves', 'botanical', 'mountain_dawn', 'pop_shapes', 'midnight_gold', 'none'];
  const icon = icons[Math.min(icons.length - 1, Math.floor(f / 4))];
  const s = useSpring(0, 12, 120);
  return (
    <Shot length={length + 20} push={0.03}>
      <Pastel warm={false} />
      <div style={{ position: 'absolute', left: 350, top: 560, width: 380, height: 380, transform: `scale(${s})`, filter: 'drop-shadow(0 40px 70px rgba(16,24,40,0.3))' }}>
        <Img src={staticFile(`icons/${icon}.svg`)} style={{ width: 380, height: 380 }} />
      </div>
      <Words text="Accurate Money Tracker" at={6} accent={[0]} top={1020} size={84} weight={800} per={4} />
      <Words text="Every rupee, in its place." at={F(1.6)} top={1250} size={52} weight={300} color={MUTED} />
      <div style={{ position: 'absolute', left: 0, right: 0, top: 1560, textAlign: 'center', fontFamily: UI_FONT, fontSize: 34, color: INK, fontWeight: 700, letterSpacing: 1, opacity: ease(f, 70, 84) }}>FREE · GITHUB.COM/HARSHAL20M</div>
    </Shot>
  );
};
scene(at(9) - 6, F(SECONDS), End);

const speaking = (frame: number) => lines.lines.some((l) => frame >= F(l.at) - 6 && frame <= ((l as { end?: number }).end !== undefined ? F((l as { end?: number }).end!) : F(l.at) + F(l.text.split(' ').length * 0.42)) + 6);

export const Ad: React.FC = () => (
  <AbsoluteFill style={{ background: '#F4F6F9' }}>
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
