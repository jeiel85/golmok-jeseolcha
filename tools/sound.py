"""Makes every sound and the music of the game (assets/sound/*.ogg). Nothing is recorded or taken from elsewhere: snow, an engine, a blade on the road, horns and a small village band (accordion, tuba, clarinet, glockenspiel, woodblocks, snare) are worked out here.

python tools/sound.py [name ...]     (needs numpy, scipy and ffmpeg)
"""
import subprocess, sys
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
R = 44100; OUT = Path(__file__).resolve().parent.parent / "assets/sound"; rng = np.random.default_rng(3)

def t(s): return np.arange(int(R * s)) / R
def noise(s): return rng.standard_normal(int(R * s))
def band(x, lo, hi, order=2):
    lo = max(lo, 20); hi = min(hi, R / 2 - 200); return sosfilt(butter(order, [lo, hi], "band", fs=R, output="sos"), x)
def low(x, f, order=2): return sosfilt(butter(order, f, "low", fs=R, output="sos"), x)
def high(x, f, order=2): return sosfilt(butter(order, f, "high", fs=R, output="sos"), x)
def decay(s, k, attack=.001): x = t(s); return np.exp(-k * x) * np.minimum(1, x / attack)
def mix(*parts):
    """(when, sound, how loud) laid over one another."""
    n = max(int(R * a) + len(x) for a, x, _ in parts); out = np.zeros(n)
    for a, x, g in parts: i = int(R * a); out[i:i + len(x)] += x * g
    return out
def room(x, s=.5, wet=.25, tone=3500):
    ir = low(noise(s) * np.exp(-6.5 / s * t(s)), tone); ir /= np.sqrt((ir ** 2).sum()); return mix((0, x, 1), (.012, fftconvolve(x, ir), wet))
def grains(s, count, lo, hi, k, shape=lambda u: 1):
    """Many tiny clicks: thick at first, then thinning out."""
    out = np.zeros(int(R * s))
    for _ in range(count):
        u = rng.random() ** 1.8; at = int(u * s * R * .9); f = rng.uniform(lo, hi); d = rng.uniform(.01, .05); g = np.sin(2 * np.pi * f * t(d) + rng.random() * 6) * decay(d, k / d, .0004) * rng.uniform(.3, 1) * shape(u); end = min(len(out), at + len(g)); out[at:end] += g[:end - at]
    return out
def boom(f0, f1, s, k): x = t(s); f = f1 + (f0 - f1) * np.exp(-x * 14); return np.sin(2 * np.pi * np.cumsum(f) / R) * decay(s, k, .003)
def pluck(f, s, bright=.5, damp=.996):
    """A string, plucked (Karplus and Strong)."""
    n = int(R / f); buf = low(rng.uniform(-1, 1, n), 800 + bright * 7000); out = np.empty(int(R * s)); prev = 0.0
    whole = len(out) // n + 1; line = buf.copy(); parts = []
    for _ in range(whole): parts.append(line); line = damp * .5 * (line + np.roll(line, 1))
    return np.concatenate(parts)[:len(out)] * np.minimum(1, t(s)[:len(out)] / .001)
def bar(f, s, k=7): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-k * x) + .35 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-k * 3 * x) + .1 * np.sin(2 * np.pi * f * 9.2 * x) * np.exp(-k * 7 * x)) * np.minimum(1, x / .0015)
def hz(n): return 440 * 2 ** ((n - 69) / 12)

def save(name, x, peak=.85, loop=False, quality=4):
    x = np.asarray(x, float); x = x / max(1e-9, np.abs(x).max()) * peak
    if not loop: n = min(len(x), 900); x[-n:] *= np.linspace(1, 0, n)
    raw = (np.clip(np.tanh(x * 1.05), -1, 1) * 32000).astype("<i2").tobytes(); path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(R), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", str(path)], input=raw, check=True)
    print(f"{name:10} {len(x) / R:5.2f} s {path.stat().st_size // 1024:4} KB")

def reed(f, s, soft=.5):
    """A note of an accordion: two reeds a little apart, swelling and falling."""
    x = t(s); env = np.minimum(1, x / .04) * np.minimum(1, (s - x) / .07).clip(0, 1); out = np.zeros(len(x))
    for d in (-.0024, .0031):
        for k in range(1, 9): out += np.sin(2 * np.pi * f * (1 + d) * k * x + k * d * 900) * (.62 if k % 2 else .4) / k ** (1.15 + soft)
    return out * env
def tuba(f, s):
    """A tuba: a soft blow, then a round tone that opens and closes."""
    x = t(s); e = np.minimum(1, x / .025) * np.exp(-1.6 * x) * np.minimum(1, (s - x) / .06).clip(0, 1); y = sum(np.sin(2 * np.pi * f * k * x + k * .3) * np.exp(-(k - 1) * (.55 + 1.6 * x)) for k in range(1, 8)); return y * e + low(noise(s), 380) * np.exp(-50 * x) * .5
def clarinet(f, s, loud=.5):
    """A clarinet: the odd partials only, a little breath, a sway on long notes."""
    x = t(s); v = 1 + .0035 * np.minimum(1, np.maximum(0, x - .22) / .3) * np.sin(2 * np.pi * 5.3 * x); p = 2 * np.pi * np.cumsum(f * v * (1 - .012 * np.exp(-60 * x))) / R; y = sum(a * np.sin(k * p) for k, a in ((1, 1), (3, .52 * loud + .1), (5, .30 * loud), (7, .18 * loud), (2, .05), (9, .08 * loud))); return (y + band(noise(s), 900, 4000) * .03) * np.minimum(1, x / .022) * np.minimum(1, (s - x) / .04).clip(0, 1)
def bell(f, s=1.2, hard=.6): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-3.4 * x) + hard * .45 * np.sin(2 * np.pi * f * 2.76 * x) * np.exp(-8 * x) + hard * .3 * np.sin(2 * np.pi * f * 5.4 * x) * np.exp(-19 * x)) * np.minimum(1, x / .001) * np.minimum(1, (s - x) / .02).clip(0, 1)
def wood(f, s=.09): return mix((0, bar(f, s, 34), .9), (0, band(noise(.015), 800, 4200) * decay(.015, 240, .0004), .6))
def snare(s=.13, loud=1.0): return mix((0, high(noise(s), 1800) * decay(s, 34, .001), .8 * loud), (0, boom(230, 170, .08, 42), .5))
def crunch(s, tone=2600, k=20):
    """Snow that is pressed: many small dry breaks, and the dull sound under them."""
    return mix((0, grains(s, int(420 * s) + 20, 900, tone, 5), .5), (0, band(noise(s), 260, 1500) * decay(s, k, .004), .8))
def horn(f, s, wah=.0): x = t(s); p = 2 * np.pi * np.cumsum(f * (1 + wah * np.sin(np.pi * x / s))) / R; y = np.tanh(2.4 * (np.sin(p) + .6 * np.sin(2 * p + .5) + .4 * np.sin(3 * p))); return low(y, 2600) * np.minimum(1, x / .012) * np.minimum(1, (s - x) / .03).clip(0, 1)
def ring(x, n):
    """A stretch of sound whose end runs into its beginning (n: how much of it is laid over)."""
    y = x[:-n].copy(); k = np.linspace(0, 1, n); y[:n] = y[:n] * np.sqrt(k) + x[-n:] * np.sqrt(1 - k); return y

S = {}
S["smash"] = lambda: (mix((0, boom(190, 62, .3, 14), 1.1), (0, crunch(.42, 4200, 12), 1), (.03, crunch(.3, 3000, 14), .6), (.02, mix((0, bar(620, .2, 14), .3), (.07, bar(505, .3, 12), .25)), .8)), .92)
S["honk"] = lambda: (mix((0, horn(392, .11), .7), (0, horn(494, .11), .5), (.15, horn(392, .2), .7), (.15, horn(494, .2), .5)), .55)
S["bump"] = lambda: (mix((0, boom(150, 55, .2, 20), 1), (0, wood(210, .1), .7), (0, crunch(.16, 2000, 24), .5)), .8)
S["coin"] = lambda: (mix((0, bell(1760, .5), .7), (.055, bell(2349, .7), .7)), .55)
S["tick"] = lambda: (wood(1050, .06), .6)
S["times"] = lambda: (room(mix((0, bell(1175, .8), .7), (.05, bell(1568, .9), .7), (0, snare(.08, .6), .3)), .4, .2), .65)
S["turbo"] = lambda: (room(mix((0, band(np.sign(np.sin(2 * np.pi * np.cumsum(70 + 190 * (t(.9) / .9) ** .5) / R)) * 1.0, 60, 1500) * np.minimum(1, t(.9) / .05) * np.exp(-1.6 * t(.9)), .8), (0, band(noise(.9), 700, 5200) * np.sin(np.pi * (t(.9) / .9) ** .5) ** 2, .5), (.06, horn(294, .5, .02), .35), (.06, horn(440, .5, .02), .3), (0, boom(160, 48, .4, 9), 1)), .5, .2), .95)
S["ball"] = lambda: (mix((0, boom(120, 70, .3, 10), .8), (.02, crunch(.4, 1600, 8), .8), (0, np.sin(2 * np.pi * np.cumsum(300 + 260 * t(.25) / .25) / R) * decay(.25, 12, .01), .3)), .7)
S["fire"] = lambda: (mix((0, low(noise(.95), 900) * np.sin(np.pi * np.minimum(1, t(.95) / .95) ** .55) ** 1.2, 1), (0, band(noise(.95), 1500, 6000) * np.sin(np.pi * (t(.95) / .95) ** .5) ** 2, .35), (0, boom(110, 50, .3, 10), .6)), .75)
S["enough"] = lambda: (room(mix(*[(a, bell(hz(n), 1.1), .5) for a, n in ((0, 74), (.09, 78), (.18, 81), (.30, 86))], (0, snare(.1), .4), (.18, snare(.12), .5), (.3, horn(294, .3), .25), (.3, horn(370, .3), .25)), .5, .22), .8)
S["bus"] = lambda: (room(mix((0, horn(233, .22), .6), (0, horn(294, .22), .5), (.30, horn(233, .55), .7), (.30, horn(294, .55), .6), (.30, horn(349, .55), .4), (.1, low(np.tanh(3 * np.sin(2 * np.pi * np.cumsum(52 + 30 * t(1.4)) / R)), 420) * np.sin(np.pi * t(1.4) / 1.4) ** .6, .5)), .4, .15), .85)
S["part"] = lambda: (mix((0, wood(640, .05), .5), (.06, wood(720, .05), .5), (.12, wood(810, .05), .6), (.2, bar(1180, .5, 9), .6), (.2, bar(1770, .4, 12), .4), (.2, boom(170, 90, .12, 28), .8)), .75)
S["lost"] = lambda: (room(mix(*[(a, clarinet(hz(n), d, .6), .5) for a, n, d in ((0, 69, .22), (.24, 68, .22), (.48, 67, .22), (.72, 62, .9))], (.72, tuba(hz(38), .9), .8), (1.0, crunch(.5, 1500, 7), .35)), .6, .22), .85)
S["over"] = lambda: (room(mix(*[(a, bell(hz(n), 1.6), .5) for a, n in ((0, 86), (.18, 81), (.36, 78), (.54, 74))], (.54, tuba(hz(38), .8), .7), (.54, reed(hz(62), .9), .12), (.54, reed(hz(66), .9), .12), (.54, reed(hz(69), .9), .12)), .7, .22), .8)
S["button"] = lambda: (mix((0, crunch(.07, 2600, 50), .8), (0, wood(560, .06), .7)), .5)
def engine():
    s = 1.2; x = t(s + .2); f = 48.0; puff = np.maximum(0, np.sin(2 * np.pi * f / 2 * x)) ** 6; body = low(noise(s + .2), 700) * puff * 1.6 + sum(np.sin(2 * np.pi * f * k * x + k) / k for k in (1, 2, 3, 4, 6)) * (.35 + .4 * puff) + np.tanh(3 * np.sin(2 * np.pi * f / 2 * x)) * .25; return ring(low(body, 1300), int(.2 * R))
S["engine"] = lambda: (engine(), .7, True)
S["scrape"] = lambda: (ring(mix((0, band(noise(1.8), 500, 2600), .8), (0, high(noise(1.8), 3200), .16), (0, grains(1.8, 900, 700, 3000, 5, lambda u: 1), .5)) * (1 + .22 * np.interp(np.arange(int(1.8 * R)), np.linspace(0, 1.8 * R, 40), rng.standard_normal(40))), int(.3 * R)), .6, True)

def village(calm):
    """The band of the village. The morning: a brisk march in D that hurries a little ahead. The town: the same tune, slow, half asleep, on bells and an accordion. The end runs into the beginning."""
    global rng; rng = np.random.default_rng(4 if calm else 11); bpm = 84 if calm else 138; beat = 60 / bpm; bars = 16 if calm else 32; total = int(R * beat * 4 * bars); out = np.zeros(total + R * 4)
    def at(b, x, g): i = max(0, int((b + rng.normal(0, .005)) * beat * R)); out[i:i + len(x)] += x[:len(out) - i] * g
    chords = {"D": (38, 45, (62, 66, 69)), "G": (43, 38, (62, 67, 71)), "A": (45, 40, (61, 64, 69)), "Bm": (47, 42, (62, 66, 71)), "Em": (40, 47, (64, 67, 71)), "E": (40, 47, (64, 68, 71))}
    A = "D D G D Bm Em A A D D G D Bm A D D".split(); B = "G G D D E E A A G G D Bm Em A D D".split()
    a = [(0, 69, 1), (1, 74, 1), (2, 74, .5), (2.5, 76, .5), (3, 78, 1), (4, 76, .5), (4.5, 74, .5), (5, 78, 1), (6, 81, 2), (8, 83, 1), (9, 79, 1), (10, 83, .5), (10.5, 81, .5), (11, 79, 1), (12, 78, 1), (13, 81, 1), (14, 74, 2), (16, 74, .5), (16.5, 76, .5), (17, 78, 1), (18, 74, 1), (19, 71, 1), (20, 76, .5), (20.5, 78, .5), (21, 79, 1), (22, 76, 1), (23, 71, 1), (24, 73, 1), (25, 76, 1), (26, 81, 1), (27, 79, 1), (28, 78, .5), (28.5, 79, .5), (29, 78, .5), (29.5, 76, .5), (30, 73, 1), (31, 71, 1)]
    a = a + [(b + 32, n, d) for b, n, d in a[:24]] + [(56 + b, n, d) for b, n, d in ((0, 78, .5), (.5, 76, .5), (1, 74, 1), (2, 73, 1), (3, 76, 1), (4, 74, 1), (5, 81, 1), (6, 86, 1.5))]
    b_ = [(0, 83, 1.5), (1.5, 81, .5), (2, 79, 1), (3, 83, 1), (4, 86, 2), (6, 83, 2), (8, 81, 1.5), (9.5, 79, .5), (10, 78, 1), (11, 81, 1), (12, 86, 3), (16, 83, 1), (17, 80, .5), (17.5, 83, .5), (18, 88, 2), (20, 86, .5), (20.5, 85, .5), (21, 83, 1), (22, 80, 2), (24, 81, 1), (25, 85, 1), (26, 88, 1), (27, 85, 1), (28, 81, 3), (32, 83, 1.5), (33.5, 81, .5), (34, 79, 1), (35, 83, 1), (36, 86, 2), (38, 88, 1), (39, 86, 1), (40, 85, .5), (40.5, 86, .5), (41, 81, 1), (42, 78, 2), (44, 83, 1), (45, 78, 1), (46, 74, 2), (48, 79, 1), (49, 76, 1), (50, 83, 1), (51, 79, 1), (52, 81, 1), (53, 79, .5), (53.5, 76, .5), (54, 73, 2), (56, 74, 1), (57, 78, 1), (58, 81, 1), (59, 78, 1), (60, 86, 1), (61, 81, 1), (62, 74, 1.5)]
    if calm:
        for b, c in enumerate(A): r, f, up = chords[c]; at(b * 4, tuba(hz(r), beat * 1.8), .34); at(b * 4 + 2, tuba(hz(f), beat * 1.4), .22); [at(b * 4 + k, reed(hz(n), beat * .8, .9), .030) for k in (1, 3) for n in up]
        for k, (b, n, d) in enumerate(a): at(b, bell(hz(n), min(2.4, d * beat + 1.0), .4), .26); (at(b, clarinet(hz(n - 12), d * beat * .92, .2), .07) if b >= 32 else None)
    else:
        for b, c in enumerate(A + B):
            r, f, up = chords[c]; at(b * 4, tuba(hz(r), beat * .9), .62); at(b * 4 + 2, tuba(hz(f), beat * .8), .52)
            for k in (1, 3): [at(b * 4 + k, reed(hz(n), .12, .6), .055) for n in up]; at(b * 4 + k, snare(.10), .20)
            for k in (.5, 1.5, 2.5, 3.5): at(b * 4 + k, wood(900 if k in (.5, 2.5) else 700, .05), .10)
            at(b * 4, boom(120, 58, .16, 20), .5); at(b * 4 + 2, boom(120, 58, .14, 22), .35)
            if b % 8 == 7: [at(b * 4 + 2 + k * .25, snare(.07), .10 + .03 * k) for k in range(8)]
        for j, (b, n, d) in enumerate(a): at(b, clarinet(hz(n), d * beat * .86, .6), .20); (at(b, bell(hz(n + 12), .5, .5), .10) if b >= 32 else None)
        for b, n, d in b_: at(64 + b, reed(hz(n), d * beat * .9, .35), .12); at(64 + b, bell(hz(n), .7, .5), .16)
        for b, n, d in ((0, 71, 4), (4, 74, 4), (8, 69, 4), (12, 66, 4), (16, 71, 4), (20, 68, 4), (24, 69, 4), (28, 73, 3), (32, 71, 4), (36, 74, 4), (40, 69, 4), (44, 66, 4), (48, 67, 4), (52, 69, 4), (56, 66, 4), (60, 69, 2)): at(64 + b, clarinet(hz(n), d * beat * .94, .3), .09)
    ir = low(noise(.6) * np.exp(-8 * t(.6)), 3400); ir /= np.sqrt((ir ** 2).sum()); out = out + fftconvolve(out, ir)[:len(out)] * (.20 if calm else .10); loop = out[:total].copy(); tail = out[total:]; m = min(len(tail), len(loop)); loop[:m] += tail[:m]; return loop
S["town"] = lambda: (village(True), .6, True, 3)
S["morning"] = lambda: (village(False), .6, True, 3)

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or S: x, peak, *more = S[name](); save(name, x, peak, *more)
