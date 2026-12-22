"""The ad's music, made by code (no samples, so no rights of others): calm and cinematic, under a voice.

    python music.py public/music.wav [src/lines.json]

With lines.json (as tts.py left it), length and turns follow the voice.

Only Python's own modules. 37 s, 96 BPM, A minor: soft pads, a piano-like arpeggio, a low pulse from the
calendar on, and soft hits where the story turns (the icon, the dark scene, the end).
"""
import json, math, random, struct, sys, wave

RATE = 44100
LENGTH = 37.0
T = [l['at'] for l in json.load(open(sys.argv[2], encoding='utf-8'))['lines']] if len(sys.argv) > 2 else None
if T: LENGTH = json.load(open(sys.argv[2], encoding='utf-8'))['seconds']
# Which lines the music turns at: the ad's by default, or a "music" map in the json (an index past the end = none).
M = (json.load(open(sys.argv[2], encoding='utf-8')).get('music') if T else None) or {'logo': 1, 'cal': 2, 'dark': 5, 'light': 6, 'end': 9}
at = lambda k, d: (T[M[k]] - d) if T and M[k] < len(T) else None
if T:
    END = at('end', 0.2)
    LOGO, CAL = at('logo', 0.2) or 0.0, at('cal', 0.2)
    DARK, LIGHT = at('dark', 0.1) or END, at('light', 0.1) or END
else:
    LOGO, CAL, DARK, LIGHT, END = 6.2, 8.4, 17.2, 21.0, 32.6
BEAT = 60 / 96
N = int(RATE * LENGTH)
L = [0.0] * N
R = [0.0] * N
rnd = random.Random(3)
HITS = (LOGO, DARK, END)  # where the story turns


def add(start, samples, gain=1.0, pan=0.0):
    i0 = int(start * RATE)
    lg, rg = gain * (1 - max(0, pan)), gain * (1 + min(0, pan))
    for k, v in enumerate(samples):
        i = i0 + k
        if i >= N: break
        if i >= 0: L[i] += v * lg; R[i] += v * rg


hz = lambda m: 440 * 2 ** ((m - 69) / 12)


def pad(freq, length):
    out = []
    for k in range(int(length * RATE)):
        t = k / RATE
        env = min(1, t / 1.2) * min(1, (length - t) / 1.0)
        v = sum(math.sin(2 * math.pi * freq * d * t + d) for d in (1, 1.003, 0.997, 2.001)) / 4
        out.append(v * env * (0.8 + 0.2 * math.sin(2 * math.pi * 0.25 * t)))
    return out


def piano(freq, length=1.6):
    out = []
    for k in range(int(length * RATE)):
        t = k / RATE
        v = sum(math.sin(2 * math.pi * freq * h * t) * math.exp(-t * (2.5 + h)) / h for h in (1, 2, 3, 4))
        out.append(v * min(1, t * 300))
    return out


def pulse(freq):
    out, phase = [], 0.0
    for k in range(int(0.45 * RATE)):
        t = k / RATE
        phase += 2 * math.pi * (freq + 60 * math.exp(-t * 30)) / RATE
        out.append(math.sin(phase) * math.exp(-t * 7))
    return out


def hit(length=3.0):
    out, phase, last = [], 0.0, 0.0
    for k in range(int(length * RATE)):
        t = k / RATE
        phase += 2 * math.pi * (38 + 70 * math.exp(-t * 12)) / RATE
        n = rnd.uniform(-1, 1); last = 0.97 * last + 0.03 * n
        out.append(math.sin(phase) * math.exp(-t * 1.6) + last * 3 * math.exp(-t * 2.5))
    return out


def swell(length):
    out, last = [], 0.0
    for k in range(int(length * RATE)):
        t = k / RATE
        n = rnd.uniform(-1, 1); last = 0.9 * last + 0.1 * n
        out.append(last * 2 * (t / length) ** 2.5)
    return out


CHORDS = [(57, 60, 64), (53, 57, 60), (48, 52, 55), (55, 59, 62)]  # Am F C G
ROOTS = [33, 29, 36, 31]
BAR = 4 * BEAT
for b in range(int(LENGTH / BAR) + 1):
    t0 = b * BAR
    c = CHORDS[b % 4]
    for m in c: add(t0, pad(hz(m), BAR + 0.8), 0.05)
    add(t0, pad(hz(ROOTS[b % 4] + 12), BAR + 0.8), 0.05)
    # the arpeggio gets busier as the story goes on
    steps = 4 if t0 < 6 else 8
    for i in range(steps):
        m = [c[0], c[2], c[1] + 12, c[2] + 12, c[0] + 12, c[2], c[1] + 12, c[0] + 24][i] + 12
        if t0 + i * BAR / steps < LENGTH - 2.5:
            add(t0 + i * BAR / steps, piano(hz(m)), 0.07 if t0 < 6 else 0.085, 0.4 if i % 2 else -0.4)
    # a soft low pulse on the beats, from the calendar to the end card
    if CAL <= t0 < END - 0.6:
        for k in range(4):
            if not (DARK <= t0 + k * BEAT < LIGHT): add(t0 + k * BEAT, pulse(hz(ROOTS[b % 4] + 12)), 0.22)
for at in HITS:
    add(at - 1.6, swell(1.6), 0.16)
    add(at, hit(), 0.55)
# the dark scene: deeper, slower
for k in range(6):
    add(DARK + k * BEAT * 1.0, pulse(hz(33)), 0.3)
add(END, pad(hz(69), 4.2), 0.07)
add(END, piano(hz(81), 3.0), 0.12)

peak = max(max(abs(v) for v in L), max(abs(v) for v in R))
with wave.open(sys.argv[1], 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(RATE)
    data = bytearray()
    for i in range(N):
        fade = min(1, i / (0.4 * RATE), (N - i) / (1.5 * RATE))
        for v in (L[i], R[i]):
            data += struct.pack('<h', int(32767 * 0.88 * math.tanh(1.2 * v / peak) / math.tanh(1.2) * fade))
    w.writeframes(bytes(data))
print('wrote', sys.argv[1])
