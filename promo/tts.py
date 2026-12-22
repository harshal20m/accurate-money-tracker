"""The voice-over, made on GitHub's server with Kokoro-82M (open source, Apache 2.0: free to use in ads).

    python tts.py src/lines.json public/vo.wav out/voices

Each line is spoken on its own, made a little deeper, and placed at its time ("at", seconds) or right after the line before. Also writes the first two lines in a few other deep voices to compare.
"""
import json, subprocess, sys
from pathlib import Path

import numpy as np
import soundfile as sf
from kokoro import KPipeline

cfg = json.loads(Path(sys.argv[1]).read_text(encoding='utf-8'))
out, samples = Path(sys.argv[2]), Path(sys.argv[3])
samples.mkdir(parents=True, exist_ok=True)
RATE = 24000
pipe = KPipeline(lang_code='a')


def speak(text, voice, speed):
    return np.concatenate([np.asarray(a) for _, _, a in pipe(text, voice=voice, speed=speed)])


def phrase_pause(p):
    """A breath after a phrase: longer after '...' or a question, short after a comma."""
    return 0.28 if p.endswith('...') else 0.25 if p.endswith('?') else 0.08 if p.endswith(',') else 0.18


def say(line, voice, base):
    """A line as a person reads it: phrase by phrase, each with its own breath after it."""
    parts, sp = line.get('say', [line['text']]), base * line.get('speed', 1.0)
    out, starts, n = [], [], 0
    for k, p in enumerate(parts):
        starts.append(round(n / RATE, 2))
        out.append(speak(p.replace('...', ','), voice, sp))
        n += len(out[-1])
        if k < len(parts) - 1:
            out.append(np.zeros(int(phrase_pause(p) * RATE), dtype=np.float32)); n += len(out[-1])
    line['phrases'] = starts  # when each phrase starts, for the words on screen
    return np.concatenate(out)


def deepen(path, factor):
    """Lower the pitch, keep the speed: play slower (lower), then speed up again without changing pitch."""
    tmp = path.with_suffix('.d.wav')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', str(path), '-af',
                    f'asetrate={int(RATE * factor)},aresample={RATE},atempo={1 / factor:.4f},'
                    'equalizer=f=110:t=q:w=1:g=2,equalizer=f=3200:t=q:w=1:g=1.5,acompressor=threshold=-20dB:ratio=2:attack=10:release=120,aecho=0.85:0.6:28|47:0.10|0.06', str(tmp)], check=True)
    tmp.replace(path)


# Each line starts at its time, or just after the line before it ends: never two at once.
# The real times go back into lines.json, so the scenes (and the music) follow the voice.
GAP, TAIL = 0.15, 1.8
lines = cfg['lines']
voiced, t = [], 0.0
for i, line in enumerate(lines):
    p = samples / f'line{i:02d}.wav'
    sf.write(p, say(line, cfg['voice'], cfg['speed']), RATE)
    deepen(p, cfg['deepen'])
    a, _ = sf.read(p, dtype='float32')
    at = round(max(line['at'], t + GAP), 2)
    print(f"{line['at']:5.1f}s -> {at:5.2f}s  +{len(a) / RATE:4.2f}s  {line['text']}")
    line['at'] = at
    t = at + len(a) / RATE
    line['end'] = round(t, 2)
    voiced.append((at, a))
cfg['seconds'] = round(max(cfg['seconds'], t + TAIL), 2)
print('length', cfg['seconds'], 's')
Path(sys.argv[1]).write_text(json.dumps(cfg, ensure_ascii=False, indent=2), encoding='utf-8')
total = np.zeros(int(cfg['seconds'] * RATE) + 1, dtype=np.float32)
for at, a in voiced:
    start = int(at * RATE)
    total[start:start + len(a)] += a[:max(0, len(total) - start)]

total /= max(1e-6, float(np.abs(total).max())) / 0.9
sf.write(out, total, RATE)
print('wrote', out)

# The opening in a few takes of the chosen voice, to compare.
for name, voice, deep in (('fenrir', 'am_fenrir', cfg['deepen']), ('fenrir_natural', 'am_fenrir', 1.0), ('fenrir_onyx', 'am_fenrir,am_onyx', cfg['deepen'])):
    p = samples / f'voice_{name}.wav'
    sf.write(p, np.concatenate([say(lines[0], voice, cfg['speed']), np.zeros(int(0.5 * RATE), dtype=np.float32), say(lines[2], voice, cfg['speed'])]), RATE)
    if deep != 1.0: deepen(p, deep)
