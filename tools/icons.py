"""Draws the app icon in every version: a background per design, a coin per currency.

    python tools/icons.py preview out.html     a page with all of them
    python tools/icons.py write                the drawables and mipmaps (run after changing something here)

Units: Android's 108 x 108 icon; launchers show about the middle 72. Never remove a design or currency from the lists
once released: its entry in the manifest is the only way to start the app for whoever has it.
"""
import math, pathlib, re, sys

ROOT = pathlib.Path(__file__).parent.parent
RES = ROOT / 'app/src/main/res'
INK = '#6B1A37'


def lin(x1, y1, x2, y2, *stops): return ('lin', x1, y1, x2, y2, stops)
def rad(cx, cy, r, *stops): return ('rad', cx, cy, r, stops)
def p(d, fill=None, stroke=None, sw=0, eo=False): return dict(d=d, fill=fill, stroke=stroke, sw=sw, eo=eo)
def n(v): return f'{v:.2f}'.rstrip('0').rstrip('.')
def oval(cx, cy, rx, ry=None):
    ry = ry or rx
    return f'M{n(cx-rx)},{n(cy)}a{n(rx)},{n(ry)} 0,1 1,{n(2*rx)} 0a{n(rx)},{n(ry)} 0,1 1,{n(-2*rx)} 0z'
def turned(points, cx, cy, deg, scale=1.0):
    a = math.radians(deg)
    return [(cx + scale*(x*math.cos(a) - y*math.sin(a)), cy + scale*(x*math.sin(a) + y*math.cos(a))) for x, y in points]
FULL = 'M0,0h108v108h-108z'


# ---- the coin's symbols, around 0,0, about 9 high
SYMBOLS = {
    'plain': 'M0,-2.8V2.8',
    'dollar': 'M2.5,-2.2C1.9,-3.7 -2.6,-3.7 -2.6,-1.6C-2.6,0.6 2.8,-0.6 2.8,1.7C2.8,3.8 -2.1,3.8 -2.8,2.1M0,-4.9V4.9',
    'rupee': 'M-2.9,-4.3H3M-2.9,-1.7H3M-2.9,-4.3H-1C2.3,-4.3 2.3,0.9 -1,0.9H-2.6L1.9,4.8',
    'euro': 'M3,-3.1C0.5,-5.1 -2.2,-3.5 -2.2,0C-2.2,3.5 0.5,5.1 3,3.1M-3.8,-1.1H1.4M-3.8,1.1H1.2',
    'pound': 'M2.6,-3C1.6,-5.1 -1.6,-4.7 -1.6,-1.8C-1.6,0.6 -0.6,2.1 -2.6,4.3H2.9M-3.1,0.3H1.6',
    'yen': 'M-3,-4.5L0,-0.3L3,-4.5M0,-0.3V4.7M-2.6,0.6H2.6M-2.6,2.7H2.6',
    'won': 'M-3.8,-4L-1.9,4L0,-3L1.9,4L3.8,-4M-4.4,-0.4H4.4',
    'ruble': 'M-1.3,4.7V-4.4H0.8C4,-4.4 4,0.7 0.8,0.7H-3M-3,2.7H1.2',
    'lira': 'M-1.2,-4.7V4.3C2,4.3 3.5,2.4 3.5,0M-3.2,-0.6L1.7,-2.9M-3.2,1.7L1.7,-0.6',
    'peso': 'M-1.6,4.7V-4.4H0.6C3.5,-4.4 3.5,0.6 0.6,0.6H-1.6M-3.5,-2.8H3.7M-3.5,-0.9H3.7',
    'naira': 'M-2.5,4.5V-4.5L2.5,4.5V-4.5M-4.1,-1H4.1M-4.1,1.1H4.1',
}
COIN = (63.4, 31.6, 9.2)
LETTERS = 'M34.2,52.4L43,30.2L51.8,52.4M37.3,45L48.7,45M63.4,52.4L63.4,46.4'
NOSE = (54, 71.2, 23, 13)


def nose():
    x, y, rx, ry = NOSE
    return [
        p(oval(x, y + 2, rx, ry), '#E8728D'),
        p(oval(x, y, rx, ry), lin(x-rx*.5, y-ry, x+rx*.4, y+ry, (0, '#FFD3DC'), (1, '#F68BA4'))),
        p(f'M{n(x-rx*.62)},{n(y-ry*.62)}Q{n(x-rx*.2)},{n(y-ry*.95)} {n(x+rx*.25)},{n(y-ry*.86)}', None, '#99FFFFFF', 2),
        p(oval(x-8.4, y, 3.6, 5.8), INK), p(oval(x+8.4, y, 3.6, 5.8), INK),
    ]
def symbol(name):
    """The strokes of a symbol moved onto the coin."""
    x, y, r = COIN; k = 1.04
    out, at = [], [0]
    for c, args in re.findall(r'([MLHVCQ])([^MLHVCQ]*)', SYMBOLS[name]):
        v = [float(a) for a in re.findall(r'-?[\d.]+', args)]
        if c == 'H': out.append('H' + n(x + v[0]*k))
        elif c == 'V': out.append('V' + n(y + v[0]*k))
        else: out.append(c + ' '.join(f'{n(x+v[i]*k)},{n(y+v[i+1]*k)}' for i in range(0, len(v), 2)))
    return ''.join(out)
def coin(name):
    x, y, r = COIN
    return [p(oval(x, y + .8, r), '#D98E12'), p(oval(x, y, r), lin(x-r*.6, y-r, x+r*.6, y+r, (0, '#FFE58C'), (1, '#FFBC33'))),
            p(oval(x, y, r - 1.3), None, '#E9A520', .9), p(symbol(name), None, '#7A3E00', 1.75 if name != 'plain' else 2.2)]
def front(name, letters='#FFFFFF'): return [p(LETTERS, None, letters, 5.4)] + coin(name) + nose()
def mono(name):
    x, y, r = COIN; nx, ny, rx, ry = NOSE; b = '#000000'
    return [p(LETTERS, None, b, 5.4), p(oval(x, y, r - .9), None, b, 1.8), p(symbol(name), None, b, 1.75),
            p(oval(nx, ny, rx, ry) + oval(nx-8.4, ny, 3.6, 5.8) + oval(nx+8.4, ny, 3.6, 5.8), b, eo=True)]


# ---- a background per design: its colours and what one remembers of it, deep enough for white letters
def stars(points, c='#CCFFFFFF'): return [p(oval(x, y, r), c) for x, y, r in points]
def leaf(cx, cy, deg, s, c, vein):
    a = turned([(0, 0), (7, -9), (0, -26), (-7, -9)], cx, cy, deg, s); f = lambda q: f'{n(q[0])},{n(q[1])}'
    tip = turned([(0, -22)], cx, cy, deg, s)[0]
    return [p(f'M{f(a[0])}Q{f(turned([(11,-11)],cx,cy,deg,s)[0])} {f(a[2])}Q{f(turned([(-11,-11)],cx,cy,deg,s)[0])} {f(a[0])}z', c), p(f'M{f(a[0])}L{f(tip)}', None, vein, .8)]
def flower(cx, cy, s, petal, heart):
    out = []
    for i in range(8):
        a, b, t = turned([(3.2, -5), (-3.2, -5), (0, -10)], cx, cy, i*45, s); f = lambda q: f'{n(q[0])},{n(q[1])}'
        out.append(f'M{n(cx)},{n(cy)}Q{f(a)} {f(t)}Q{f(b)} {n(cx)},{n(cy)}z')
    return [p(''.join(out), petal), p(oval(cx, cy, 2.1*s), heart)]
def aurora():
    return [p(FULL, lin(0, 0, 0, 108, (0, '#1B1B4B'), (.55, '#0E3A4C'), (1, '#071C26'))),
            p('M0,34C20,10 40,46 62,26C82,8 96,30 108,16V52C90,60 74,40 56,56C36,72 18,50 0,64z', lin(0, 10, 0, 66, (0, '#0034E0A1'), (.5, '#C034E0A1'), (1, '#0034E0A1'))),
            p('M0,20C26,2 46,30 72,12C88,2 100,12 108,6V30C88,40 70,24 48,40C28,52 12,34 0,44z', lin(0, 4, 0, 46, (0, '#008F6BFF'), (.5, '#B08F6BFF'), (1, '#008F6BFF'))),
            p('M0,108V88L8,76L15,87L24,72L33,86L42,78L52,90L62,77L72,88L82,72L91,86L99,76L108,88V108z', '#051219')] + stars([(25, 24, .7), (52, 21, .6), (82, 42, .7), (28, 60, .6), (84, 60, .6)])
def botanical():
    d, v = '#4F6E4C', '#7FA07A'
    return [p(FULL, lin(0, 0, 108, 108, (0, '#7C9B73'), (1, '#466443')))] + sum([leaf(*a, d, v) for a in [(18, 40, 35, 1.1), (17, 58, 70, 1), (92, 70, -40, 1.1), (88, 88, -75, 1), (24, 92, 20, .9), (88, 30, -150, .9), (74, 18, 160, .8)]], [])
def city():
    w = [p(''.join(f'M{x},{y}h1.8v2.4h-1.8z' for x, y in [(23,74),(27,80),(23,84),(35,82),(39,88),(74,80),(78,86),(84,74),(88,80),(84,86),(31,90),(70,90)]), '#FFFFD27A')]
    return [p(FULL, lin(0, 0, 0, 108, (0, '#2A1C5C'), (.55, '#7A3A78'), (1, '#E0667C'))), p(oval(28, 27, 6.5), '#FFFBE6C2'),
            p('M0,108V74H8V64H14V70H20V66H31V78H43V84H66V76H72V70H81V62H86V70H92V60H100V72H108V108z', '#241748')] + w + stars([(45, 21, .6), (82, 24, .7), (88, 44, .6), (22, 48, .6)])
def dawn():
    return [p(FULL, lin(0, 0, 0, 108, (0, '#4B5D92'), (.5, '#B9748D'), (.8, '#F0A07C'))), p(oval(30, 44, 9), '#80FFE3B0'),
            p('M0,66L16,52L30,66L48,50L64,66L84,48L108,68V108H0z', '#7F5E7F9E'), p('M0,82L20,66L40,80L60,68L82,82L108,66V108H0z', '#FF4A5480')]
def block():
    return [p(FULL, lin(0, 0, 108, 108, (0, '#2C4F95'), (1, '#1B2F66')))] + sum([flower(x, y, s, '#66F6EBD6', '#FFC8492F') for x, y, s in [(23, 27, .95), (86, 47, .95), (22, 56, .8), (24, 86, .95), (86, 88, .95), (88, 20, .8)]], [])
def waves():
    out = [p(FULL, lin(0, 0, 0, 108, (0, '#3C93A8'), (1, '#0F4259'))), p(oval(28, 32, 10), '#FFE4674F')]
    for r, y in enumerate(range(58, 112, 9)):
        for x in range(0 if r % 2 else 9, 118, 18):
            out += [p(oval(x, y, 9.6), ['#2F8298', '#287890', '#206C85', '#195F79', '#13536C', '#0F475F'][r])] + [p(oval(x, y, k), None, '#73F3E3BC', .8) for k in (9.2, 6, 2.8)]
    return out
def pop():
    return [p(FULL, lin(0, 0, 108, 108, (0, '#7C6BFF'), (1, '#4338C8'))), p(oval(86, 80, 13), '#FFFF7A66'), p(oval(23, 72, 5), None, '#FF35D0BA', 2.6), p('M80,46l8,3l-6,6z', '#FFFFC53D'),
            p('M22,30q3,-5 6,0t6,0', None, '#FFFF9FB2', 2.4), p('M26,88l7,0M29.5,84.5l0,7', None, '#FFFFC53D', 2.6), p(oval(50, 21, 1.6), '#FF35D0BA'), p('M84,22l6,6M90,22l-6,6', None, '#FF7DE3D3', 2.2)]
def gold():
    rings = [p(f'M{n(86-r*1.25)},{n(24)}C{n(86-r*1.2)},{n(24-r*.9)} {n(86+r*.9)},{n(24-r*1.1)} {n(86+r*1.2)},{n(24)}C{n(86+r)},{n(24+r*.95)} {n(86-r)},{n(24+r*1.25)} {n(86-r*1.25)},{n(24)}z', None, '#A6D9A94E', .8) for r in range(5, 78, 6)]
    return [p(FULL, lin(0, 0, 108, 108, (0, '#23222A'), (1, '#0B0B0F')))] + rings
def emerald():
    x, y = 54, 122; ray = lambda deg, a, b: f'M{n(x+math.cos(math.radians(deg))*a)},{n(y-math.sin(math.radians(deg))*a)}L{n(x+math.cos(math.radians(deg))*b)},{n(y-math.sin(math.radians(deg))*b)}'
    return [p(FULL, lin(0, 0, 108, 108, (0, '#14614B'), (1, '#062119')))] + [p(oval(x, y, r), None, '#A6E0C27A', w) for r, w in ((46, 1), (49, .5), (74, .9), (100, 1.1), (103, .5))] + \
        [p(''.join(ray(d, 49, 100) for d in range(6, 180, 12)), None, '#8CE0C27A', .8), p(''.join(ray(d, 74, 112) for d in range(0, 181, 12)), None, '#66E0C27A', .6)]
def rose():
    def thread(y, i): return 'M' + 'L'.join(f'{n(x)},{n(y + (i-5)*2.6*(.25+.75*abs(math.sin(x/38+.8))) + 11*math.sin(x/27+.6+i*.05))}' for x in range(-4, 113, 6))
    return [p(FULL, lin(0, 0, 108, 108, (0, '#5E2A40'), (1, '#1B0C14')))] + [p(thread(y, i), None, '#A6F0B3A4' if i % 4 == 2 else '#66F0B3A4', 1.1 if i % 4 == 2 else .6) for y in (30, 84) for i in range(11)]
def celestial():
    return [p(FULL, lin(0, 0, 0, 108, (0, '#26357F'), (1, '#0A1036')))] + [p(oval(26, 80, r), None, '#80F2D896', .8) for r in (14, 24, 36, 50)] + \
        [p('M29,68.6A12,12 0,1 0 37.4,83A13.5,13.5 0,0 1 29,68.6z', '#FFF7E4B0'), p(oval(59.9, 68.0, 1.9), '#FFB9C8FF'), p(oval(33, 44.7, 2.2), '#FFF2D896')] + stars([(22, 24, .9), (47, 19, .7), (88, 58, .9), (80, 88, .8), (90, 26, .7), (24, 40, .6), (70, 94, .7)])
def marble():
    veins = [('M-2,46L12,38L20,40L31,28L44,24L52,14L64,10L74,-2', 1.6, 'D9'), ('M31,28L36,14L46,4L48,-2', .8, '99'), ('M110,58L97,62L90,72L78,76L70,88L55,92L46,103L38,110', 1.7, 'D9'), ('M90,72L98,84L96,96L104,108', .8, '99'), ('M-2,84L10,80L18,86L30,82', .9, '80'), ('M110,28L99,34L93,30', .8, '80')]
    return [p(FULL, lin(0, 0, 108, 108, (0, '#3A3C45'), (1, '#0D0E10')))] + [p(d, None, '#14FFFFFF', w*6) for d, w, a in veins] + [p(d, None, f'#{a}E6EAF1', w) for d, w, a in veins]
def amethyst():
    def crystal(x, y, deg, long, wide):
        f = lambda *q: 'M' + 'L'.join(f'{n(a)},{n(b)}' for a, b in turned(q, x, y, deg)) + 'z'; l, r, m, t = -wide/2, wide/2, -wide*.1, -long+wide
        return [p(f((l, 0), (l, t), (0, -long), (m, t+1), (m, 0)), '#FF9A72E6'), p(f((m, 0), (m, t+1), (0, -long), (r, t), (r, 0)), '#FF5A349F'), p(f((l, t), (0, -long), (m, t+1)), '#FFD9C2FF')]
    out = [p(FULL, lin(0, 0, 108, 108, (0, '#5B34A8'), (1, '#170B2C')))]
    for q in ((14, 104, -14, 42, 12), (40, 108, 16, 34, 11), (27, 110, 2, 52, 14), (98, 106, 12, 38, 12), (80, 110, -14, 30, 10), (90, 110, -2, 46, 13), (100, -4, 205, 30, 10), (90, -6, 178, 26, 9)): out += crystal(*q)
    return out + stars([(24, 26, 1), (44, 20, .7), (88, 44, .8), (22, 50, .7)])
def classic():
    return [p(FULL, lin(0, 0, 108, 108, (0, '#19C2AF'), (1, '#005B53'))), p(oval(54, 52, 46), rad(54, 50, 46, (0, '#33FFFFFF'), (1, '#00FFFFFF')))]
DESIGNS = {'none': classic, 'aurora': aurora, 'botanical': botanical, 'city_lights': city, 'mountain_dawn': dawn, 'block_print': block, 'great_waves': waves, 'pop_shapes': pop, 'midnight_gold': gold,
           'emerald_deco': emerald, 'rose_noir': rose, 'celestial': celestial, 'black_marble': marble, 'amethyst': amethyst}


# ---- output
def argb(c): return ('#FF' + c[1:]) if len(c) == 7 else c
def css(c): c = argb(c); return f'#{c[3:]}{c[1:3]}'
def svg(parts, ids):
    out = ''
    for q in parts:
        def paint(f):
            if f is None: return 'none'
            if isinstance(f, str): return css(f)
            i = f'g{len(ids)}'; stops = ''.join(f'<stop offset="{o}" stop-color="{css(c)}"/>' for o, c in f[-1])
            ids.append((f'<linearGradient id="{i}" gradientUnits="userSpaceOnUse" x1="{f[1]}" y1="{f[2]}" x2="{f[3]}" y2="{f[4]}">{stops}</linearGradient>') if f[0] == 'lin' else f'<radialGradient id="{i}" gradientUnits="userSpaceOnUse" cx="{f[1]}" cy="{f[2]}" r="{f[3]}">{stops}</radialGradient>')
            return f'url(#{i})'
        out += f'<path d="{q["d"]}" fill="{paint(q["fill"])}" stroke="{paint(q["stroke"])}" stroke-width="{q["sw"]}" stroke-linecap="round" stroke-linejoin="round"{" fill-rule=evenodd" if q["eo"] else ""}/>'
    return out
def vector(parts, note):
    out = ['<?xml version="1.0" encoding="utf-8"?>', f'<!-- {note} Made by tools/icons.py: change it there. -->', '<vector xmlns:android="http://schemas.android.com/apk/res/android"', '    xmlns:aapt="http://schemas.android.com/aapt"', '    android:width="108dp"', '    android:height="108dp"', '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    col = lambda c: c if c.startswith('@') else argb(c)
    for q in parts:
        a = f'    <path android:pathData="{q["d"]}"'
        if q['stroke']: a += f' android:strokeColor="{col(q["stroke"])}" android:strokeWidth="{n(q["sw"])}" android:strokeLineCap="round" android:strokeLineJoin="round"'
        if q['eo']: a += ' android:fillType="evenOdd"'
        f = q['fill']
        if isinstance(f, tuple):
            pos = f'android:startX="{n(f[1])}" android:startY="{n(f[2])}" android:endX="{n(f[3])}" android:endY="{n(f[4])}" android:type="linear"' if f[0] == 'lin' else f'android:centerX="{n(f[1])}" android:centerY="{n(f[2])}" android:gradientRadius="{n(f[3])}" android:type="radial"'
            out += [a + '>', f'        <aapt:attr name="android:fillColor"><gradient {pos}>'] + [f'            <item android:color="{argb(c)}" android:offset="{o}" />' for o, c in f[-1]] + ['        </gradient></aapt:attr>', '    </path>']
        else: out.append(a + (f' android:fillColor="{col(f)}"' if f else '') + ' />')
    return '\n'.join(out + ['</vector>', ''])
def preview(path):
    def icon(bg, fg, size, round_=False):
        ids = []; body = svg(bg, ids) + svg(fg, ids); k = f'c{icon.i}'; icon.i += 1
        for j in range(len(ids)): body = body.replace(f'url(#g{j})', f'url(#{k}g{j})')
        defs = ''.join(ids).replace('id="g', f'id="{k}g')
        shape = '<circle cx="54" cy="54" r="36"/>' if round_ else '<rect x="18" y="18" width="72" height="72" rx="20"/>'
        return f'<svg width="{size}" height="{size}" viewBox="18 18 72 72"><defs>{defs}<clipPath id="{k}">{shape}</clipPath></defs><g clip-path="url(#{k})">{body}</g></svg>'
    icon.i = 0
    names = {'none': 'Classic', 'aurora': 'Aurora', 'botanical': 'Botanical', 'city_lights': 'City lights', 'mountain_dawn': 'Mountain dawn', 'block_print': 'Block print', 'great_waves': 'Great waves', 'pop_shapes': 'Pop shapes', 'midnight_gold': 'Midnight gold', 'emerald_deco': 'Emerald deco', 'rose_noir': 'Rose noir', 'celestial': 'Celestial', 'black_marble': 'Black marble', 'amethyst': 'Amethyst'}
    h = '<meta charset=utf-8><body style="margin:0;background:#F3F1EC;font:600 19px Segoe UI;color:#222;width:1300px;padding:28px"><h2 style="margin:0 0 16px">The background follows your design</h2><div style="display:grid;grid-template-columns:repeat(3,1fr);gap:18px">'
    for d, f in DESIGNS.items(): h += f'<div style="background:#fff;border-radius:22px;padding:18px"><div style="display:flex;gap:16px;align-items:end">{icon(f(), front("rupee"), 190)}{icon(f(), front("rupee"), 100, True)}{icon(f(), front("rupee"), 48, True)}</div><div style="margin-top:10px">{names[d]}</div></div>'
    h += '</div><h2 style="margin:26px 0 16px">The coin follows your currency</h2><div style="display:flex;gap:10px">'
    h += ''.join(f'<div style="text-align:center;font-size:14px">{icon(classic(), front(s), 106)}<br>{s}</div>' for s in SYMBOLS)
    pathlib.Path(path).write_text(h + '</div>', encoding='utf-8')

def alias(design, symbol): return '.MainActivity' if (design, symbol) == ('none', 'dollar') else f'.icon.{design}_{symbol}'
def write():
    draw = RES / 'drawable'; mip = RES / 'mipmap-anydpi'
    def put(f, text): f.write_text(text, encoding='utf-8', newline='\n')
    back = lambda d: 'ic_launcher_background' if d == 'none' else f'ic_icon_back_{d}'
    for d, f in DESIGNS.items(): put(draw / f'{back(d)}.xml', vector(f(), 'The app icon\'s background for a design.'))
    for s in SYMBOLS:
        put(draw / f'ic_icon_front_{s}.xml', vector(front(s), '"Ai" with a coin as its dot, and a pig\'s nose.'))
        put(draw / f'ic_icon_mono_{s}.xml', vector(mono(s), 'One-colour version for themed icons.'))
    put(draw / 'ic_splash.xml', vector(front('plain', '@color/splash_letters'), 'The start picture.'))
    def adaptive(d, s): return f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/{back(d)}" />
    <foreground android:drawable="@drawable/ic_icon_front_{s}" />
    <monochrome android:drawable="@drawable/ic_icon_mono_{s}" />
</adaptive-icon>
'''
    for f in ('ic_launcher', 'ic_launcher_round'): put(mip / f'{f}.xml', adaptive('none', 'dollar'))
    out = []
    for d in DESIGNS:
        for s in SYMBOLS:
            main = (d, s) == ('none', 'dollar'); icon = 'ic_launcher' if main else f'ic_icon_{d}_{s}'
            if not main: put(mip / f'{icon}.xml', adaptive(d, s))
            out.append(f'''        <activity-alias android:name="{alias(d, s)}" android:targetActivity=".AppActivity" android:exported="true" android:enabled="{str(main).lower()}" android:icon="@mipmap/{icon}">
            <intent-filter><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent-filter>
        </activity-alias>''')
    m = ROOT / 'app/src/main/AndroidManifest.xml'; t = m.read_text(encoding='utf-8')
    a, b = '<!-- icons: made by tools/icons.py -->', '<!-- icons end -->'
    put(m, t[:t.index(a) + len(a)] + '\n' + '\n'.join(out) + '\n        ' + t[t.index(b):])


if __name__ == '__main__':
    if sys.argv[1] == 'preview': preview(sys.argv[2])
    else: write()
