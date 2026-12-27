"""Turns the drawn pictures in art/new/ into the game's pictures in assets/gfx/.

python tools/art.py [--sheet preview.jpg] [--stand-in]
Things are drawn on flat magenta: that is taken away, with its tint in the soft edges. A sheet holds six things in 3 columns and 2 rows; each is cut to itself.
--stand-in: plain shapes take the place of drawings that do not exist yet, to try the game out (never for a release: bundleRelease stops at the mark it leaves, assets/gfx/stand-in.txt).
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import binary_dilation, gaussian_filter, label
ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/new"; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); made = []; missing = []

def clear(name):
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32); ground = np.median(rgb[:6].reshape(-1, 3), axis=0)
    # How magenta a place is: red and blue both well over green.
    pink = np.clip((np.minimum(rgb[..., 0], rgb[..., 2]) - rgb[..., 1]) / max(1.0, min(ground[0], ground[2]) - ground[1]), 0, 1); a = 1 - np.clip((pink - .3) / .5, 0, 1)
    out = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .08), 0, 255)
    edge = binary_dilation(a < .98, iterations=2); spill = np.maximum(0, np.minimum(out[..., 0], out[..., 2]) - out[..., 1]) * edge; out[..., 0] -= spill * .8; out[..., 2] -= spill
    a[a < .05] = 0; return np.dstack([out, a * 255]).astype(np.uint8)
def save(im, name): im.save(OUT / f"{name}.png", optimize=True); made.append((name, im.size, (OUT / f"{name}.png").stat().st_size // 1024))
def cells(sheet):
    px = clear(sheet); h, w = px.shape[:2]; solid = px[..., 3] > 40; marks, n = label(solid); sizes = np.bincount(marks.ravel()); ys, xs = np.indices(solid.shape); cut = []
    middle = {k: (xs[marks == k].mean(), ys[marks == k].mean()) for k in range(1, n + 1) if sizes[k] > 60}
    for k in range(6):
        mine = [m for m, (x, y) in middle.items() if int(x * 3 / w) == k % 3 and int(y * 2 / h) == k // 3]; keep = np.isin(marks, mine); q = px.copy(); q[~keep] = 0; yy, xx = np.where(keep)
        cut.append(Image.fromarray(q, "RGBA").crop((int(xx.min()) - 1, int(yy.min()) - 1, int(xx.max()) + 2, int(yy.max()) + 2)))
    return cut
def six(sheet, names, longest, same=False, square=False):
    """The six things of a sheet: all made smaller by one measure (`same`: poses of one figure), or each to its longest side."""
    cut = cells(sheet); one = longest / max(c.height if same else max(c.size) for c in cut)
    for c, name in zip(cut, names):
        if square: q = Image.new("RGBA", (max(c.size),) * 2, (0, 0, 0, 0)); q.paste(c, ((q.width - c.width) // 2, (q.height - c.height) // 2)); c = q      # stones: round, and in the middle
        f = one if same else longest / max(c.size); save(c.resize((max(1, round(c.width * f)), max(1, round(c.height * f))), Image.LANCZOS), name)


INK = [(216, 67, 47), (242, 167, 27), (31, 106, 88), (44, 90, 160), (138, 90, 48), (243, 236, 221)]
def plain(name, w, h, k, word="", round_=.2, nose=False):
    """A stand-in: a rounded shape with a word on it (`nose`: a window at its front, so that one sees where it looks)."""
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); d = ImageDraw.Draw(im); d.rounded_rectangle((3, 3, w - 4, h - 4), min(w, h) * round_, fill=INK[k % 6])
    if nose: d.rounded_rectangle((w * .16, h * .10, w * .84, h * .30), 6, fill=(200, 222, 232))
    if word: d.text((w / 2, h / 2), word, (251, 247, 236) if k % 6 != 5 else (35, 52, 67), ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), max(14, min(w, h) // 2)), anchor="mm")
    save(im, name)
def have(n): e = (ART / f"{n}.png").exists(); (None if e else missing.append(n)); return e

SHEETS = [("trucks", [f"truck{k}" for k in range(6)], 260, False), ("road", ["car0", "car1", "car2", "bus", "blade", "pup"], 260, False), ("houses", [f"house{k}" for k in range(6)], 330, False), ("yard", ["tree0", "tree1", "tree2", "man0", "man1", "coin"], 260, False),
          ("parts1", [f"part{k}" for k in range(6)], 240, False), ("parts2", [f"part{k}" for k in range(6, 12)], 240, False), ("gear", [f"gear{k}" for k in range(5)] + ["clock"], 240, False)]
for sheet, names, size, same in SHEETS:
    if have(sheet): six(sheet, names, size, same)
if have("key-a"): save(Image.open(ART / "key-a.png").convert("RGB"), "title")
if have("hill"): save(Image.open(ART / "hill.png").convert("RGB").resize((768, 1152), Image.LANCZOS), "hill")
def endless(im):
    """The same picture, going on without a seam in both directions: laid over itself, moved by half, with a soft cross between."""
    a = np.asarray(im.convert("RGB").resize((768, 768), Image.LANCZOS)).astype(np.float32); a = a / np.maximum(1, gaussian_filter(a, (110, 110, 0), mode="wrap")) * a.mean((0, 1)); b = np.roll(a, (384, 384), (0, 1)); y, x = np.mgrid[0:768, 0:768] / 767 * 2 - 1; k = np.clip((np.maximum(abs(x), abs(y)) - .62) / .26, 0, 1)[..., None]; return Image.fromarray((a * (1 - k) + b * k).clip(0, 255).astype(np.uint8), "RGB")
for n in ("ground", "grass"):
    if have(n): save(endless(Image.open(ART / f"{n}.png")), n)
mark = OUT / "stand-in.txt"; mark.unlink(missing_ok=True)
if missing: print("not drawn yet:", ", ".join(missing))
if missing and "--stand-in" in sys.argv:
    rng = np.random.default_rng(1)
    def flat(name, w, h, a, b): g = np.linspace(0, 1, h)[:, None, None]; Image.fromarray(np.broadcast_to(np.array(a) * (1 - g) + np.array(b) * g, (h, w, 3)).astype(np.uint8), "RGB").save(OUT / f"{name}.png")
    for n, w, h, a, b in (("key-a", 1024, 1536, (196, 214, 226), (247, 243, 234)), ("hill", 768, 1152, (196, 214, 226), (143, 169, 191))):
        if n in missing: flat("title" if n == "key-a" else n, w, h, a, b)
    for n, c in (("ground", (59, 70, 82)), ("grass", (168, 140, 74))):
        if n in missing: q = np.array(c)[None, None] * (1 + gaussian_filter(rng.standard_normal((512, 512)), (1, 14), mode="wrap")[..., None] * .5); Image.fromarray(q.clip(0, 255).astype(np.uint8), "RGB").save(OUT / f"{n}.png")
    for sheet, names, size, same in SHEETS:
        if sheet in missing:
            for k, n in enumerate(names): w, h = {"trucks": (int(size * .62), size), "road": (int(size * .56), size)}.get(sheet, (size, size)); w, h = {"bus": (100, 260), "blade": (260, 62), "pup": (150, 200)}.get(n, (w, h)); plain(n, w, h, k + (1 if sheet == "trucks" else 0), {"coin": "전", "clock": "시"}.get(n, "" if sheet in ("trucks", "road") else n[-2:].strip("trnke")), .5 if n in ("coin", "clock", "man0", "man1", "tree2") else .2, sheet in ("trucks", "road") and n != "blade")
    mark.write_text("Some pictures are stand-ins: " + ", ".join(missing) + "\n", newline="\n")
if missing and "--stand-in" not in sys.argv: mark.write_text("Not drawn yet: " + ", ".join(missing) + "\n", newline="\n"); print("NOT DRAWN YET: " + ", ".join(missing))
print("\n".join(f"{n} {s} {k} KB" for n, s, k in made if "--stand-in" not in sys.argv))
if "--sheet" in sys.argv:
    W = 1600; board = Image.new("RGB", (W, 2400), (120, 120, 110)); x = y = row = 0
    for n in dict.fromkeys(m[0] for m in made):
        im = Image.open(OUT / f"{n}.png").convert("RGBA"); im.thumbnail((190, 190))
        if x + im.width > W: x = 0; y += row; row = 0
        board.paste(im, (x, y), im); x += im.width + 8; row = max(row, im.height + 8)
    board.crop((0, 0, W, y + row)).save(sys.argv[sys.argv.index("--sheet") + 1], quality=88)
