"""The ad's music, made by code (no samples, so no rights of others): 30 s at 120 BPM in A minor.

    python music.py public/beat.wav

Only Python's own modules. A beat lasts 0.5 s = 15 video frames at 30 fps; the scenes cut on beats.
"""
import math, random, struct, sys, wave

RATE = 44100
BPM = 120
BEAT = 60 / BPM
LENGTH = 30.0
N = int(RATE * LENGTH)
left = [0.0] * N
right = [0.0] * N
rnd = random.Random(7)


def add(start, samples, gain=1.0, pan=0.0):
    i0 = int(start * RATE)
    lg, rg = gain * (1 - max(0, pan)), gain * (1 + min(0, pan))
    for k, v in enumerate(samples):
        i = i0 + k
        if i >= N: break
        left[i] += v * lg
        right[i] += v * rg


def kick():
    out, phase = [], 0.0
    for k in range(int(0.35 * RATE)):
        t = k / RATE
        phase += 2 * math.pi * (45 + 110 * math.exp(-t * 28)) / RATE
        out.append(math.sin(phase) * math.exp(-t * 9) + (0.4 * math.exp(-t * 400) if k < 200 else 0))
    return out


def noise(length, decay, tone=0.0):
    out, last = [], 0.0
    for k in range(int(length * RATE)):
        t = k / RATE
        n = rnd.uniform(-1, 1)
        hp = n - last; last = n  # brighter
        out.append((hp * (1 - tone) + math.sin(2 * math.pi * 190 * t) * tone) * math.exp(-t * decay))
    return out


def note(freq, length, kind='pluck'):
    out = []
    for k in range(int(length * RATE)):
        t = k / RATE
        if kind == 'bass':
            v = math.tanh(2.2 * math.sin(2 * math.pi * freq * t)) * min(1, t * 200) * math.exp(-t * 2.2)
        elif kind == 'pad':
            v = sum(math.sin(2 * math.pi * freq * d * t) for d in (1, 1.004, 0.996)) / 3 * min(1, t * 3) * min(1, (length - t) * 4)
        else:  # pluck: a few harmonics that fade fast
            v = sum(math.sin(2 * math.pi * freq * h * t) / h for h in (1, 2, 3, 4)) * math.exp(-t * 7) * min(1, t * 400)
        out.append(v)
    return out


def riser(length):
    out = []
    for k in range(int(length * RATE)):
        t = k / RATE
        f = 200 + 1800 * (t / length) ** 2
        out.append((rnd.uniform(-1, 1) * 0.5 + math.sin(2 * math.pi * f * t) * 0.3) * (t / length) ** 2)
    return out


hz = lambda m: 440 * 2 ** ((m - 69) / 12)
KICK, CLAP, HAT, OPEN = kick(), noise(0.25, 18, 0.25), noise(0.05, 90), noise(0.18, 22)

# Am - F - C - G, a bar each (4 beats = 2 s)
CHORDS = [(57, 60, 64), (53, 57, 60), (48, 52, 55), (55, 59, 62)]
ROOTS = [45, 41, 36, 43]
bars = int(LENGTH / (4 * BEAT))
for bar in range(bars):
    t0 = bar * 4 * BEAT
    c = CHORDS[bar % 4]
    intro = bar < 1          # the hook: sparse
    outro = bar >= bars - 1  # the end card: one hit and the pad
    for b in range(4):
        t = t0 + b * BEAT
        if not outro or b == 0:
            add(t, KICK, 0.9 if not intro or b in (0, 2) else 0.6)
        if not intro and not outro:
            if b in (1, 3): add(t, CLAP, 0.45, 0.1)
            add(t + BEAT / 2, HAT, 0.22, -0.3)
            if b == 3 and bar % 2 == 1: add(t + BEAT / 2, OPEN, 0.18, -0.3)
        # bass on the beat and the "and"
        if not intro and not outro:
            add(t, note(hz(ROOTS[bar % 4]), BEAT * 0.9, 'bass'), 0.38)
            add(t + BEAT / 2, note(hz(ROOTS[bar % 4] + (12 if b % 2 else 0)), BEAT * 0.45, 'bass'), 0.25)
    # arpeggio in eighths
    arp = [c[0], c[1], c[2], c[1] + 12, c[2], c[1], c[0] + 12, c[2]]
    if not outro:
        for i, m in enumerate(arp):
            add(t0 + i * BEAT / 2, note(hz(m + 12), BEAT * 0.9), 0.11 if not intro else 0.07, 0.35 if i % 2 else -0.35)
    for m in c: add(t0, note(hz(m), 4 * BEAT, 'pad'), 0.06)

# a rise into the first drop (3 s) and into the end card
add(3.0 - 1.5, riser(1.5), 0.25)
add(28.0 - 1.0, riser(1.0), 0.2)
add(28.0, KICK, 1.0)
for m in (57, 60, 64, 69): add(28.0, note(hz(m), 2.0, 'pad'), 0.09)
add(28.0, note(hz(81), 1.6), 0.15)

# soft limiter, short fades, 16-bit
peak = max(max(abs(v) for v in left), max(abs(v) for v in right))
with wave.open(sys.argv[1], 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(RATE)
    frames = bytearray()
    for i in range(N):
        fade = min(1, i / (0.02 * RATE), (N - i) / (0.6 * RATE))
        for v in (left[i], right[i]):
            frames += struct.pack('<h', int(32767 * 0.9 * math.tanh(1.4 * v / peak) / math.tanh(1.4) * fade))
    w.writeframes(bytes(frames))
print('wrote', sys.argv[1], f'{LENGTH:.0f} s, {BPM} BPM')
