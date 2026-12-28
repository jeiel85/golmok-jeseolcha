"""Makes the paper that buttons, panels and bands are torn from (assets/gfx/bar.png, slab.png, band.png: nearly white, coloured in the game), the grain that the snow shader reads (noise.png), and the name of the game cut from paper with snow on it (logo.png)."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from scipy.ndimage import distance_transform_edt, gaussian_filter
ROOT = Path(__file__).resolve().parent.parent; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); rng = np.random.default_rng(7)
def grain(h, w, s): a = gaussian_filter(rng.standard_normal((h, w)), s, mode="wrap"); return (a - a.mean()) / a.std()
def streaks(h, w):
    """Paint brushed onto tissue paper: long soft streaks, a little askew."""
    a = gaussian_filter(rng.standard_normal((h, w)), (1.2, 40), mode="wrap") * 3 + gaussian_filter(rng.standard_normal((h, w)), (3, 90), mode="wrap") * 5; return (a - a.mean()) / a.std()
def torn(mask, rough=1.0):
    """A mask with a torn edge, and how far inside it every place is."""
    h, w = mask.shape; a = np.clip((gaussian_filter(mask.astype(float), 2.5) - .5 + grain(h, w, 1.6) * .06 * rough + grain(h, w, 6) * .09 * rough) * 3 + .5, 0, 1); soft = gaussian_filter(mask.astype(float), 5); a[soft < .10] = 0; a[soft > .90] = 1; return a, distance_transform_edt(a > .5)
def sheet(name, mask, rough=1.0):
    h, w = mask.shape; a, d = torn(mask, rough); core = np.clip(1 - (d - 3.5 - grain(h, w, 4) * 1.6) / 1.6, 0, 1); t = .925 + streaks(h, w) * .011 + grain(h, w, 24) * .012 + grain(h, w, 1) * .008; t = t * (1 - core) + (.985 + grain(h, w, 1) * .012) * core
    Image.fromarray((np.dstack([t, t, t, a]).clip(0, 1) * 255).astype(np.uint8), "RGBA").save(OUT / f"{name}.png", optimize=True)
def box(w, h, m, skew=0):
    im = Image.new("L", (w, h), 0); r = np.random.default_rng(skew + 3); j = lambda: float(r.uniform(-3, 3)); ImageDraw.Draw(im).polygon([(m + j(), m + j()), (w / 2, m + j()), (w - m + j(), m + j()), (w - m + j(), h - m + j()), (w / 2, h - m + j()), (m + j(), h - m + j())], fill=255); return np.asarray(im) > 128
sheet("bar", box(640, 150, 8)); sheet("slab", box(640, 800, 9, 4))
b = np.ones((260, 1100), bool); b[-16:] = False; sheet("band", b, 1.5); im = Image.open(OUT / "band.png"); im.crop((30, 40, 1070, 260)).save(OUT / "band.png", optimize=True)
n = 256; Image.fromarray(np.dstack([np.clip(.5 + grain(n, n, 9) * .19, 0, 1), np.clip(.5 + (grain(n, n, 7) + grain(n, n, 3) * .5) * .17, 0, 1), np.clip(.5 + (grain(n, n, 1.1) * .5 + grain(n, n, 2.6)) * .16, 0, 1)]).__mul__(255).astype(np.uint8), "RGB").save(OUT / "noise.png", optimize=True)

# The name: fat letters scissored from painted paper, in two rows, a white torn sheet behind them, a cap of thick snow on everything that looks up.
W, H = 1500, 900; im = Image.new("RGBA", (W, H), (0, 0, 0, 0)); parts = []
for ch, x, y, turn, col, size in (("골", 575, 235, 4, (242, 167, 27), 330), ("목", 865, 228, -3, (242, 167, 27), 330), ("제", 335, 605, 4, (216, 67, 47), 455), ("설", 725, 616, -2, (216, 67, 47), 455), ("차", 1120, 604, 3, (216, 67, 47), 455)):
    font = ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), size); g = Image.new("L", (W, H), 0); bb = font.getbbox(ch); ImageDraw.Draw(g).text((x - (bb[0] + bb[2]) / 2, y - (bb[1] + bb[3]) / 2), ch, 255, font); g = g.rotate(turn, Image.BICUBIC, center=(x, y)); parts.append((np.asarray(g) > 128, col))
whole = np.any([m for m, _ in parts], 0); far = distance_transform_edt(~whole); back, bd = torn(far < 20, 1.3)
def over(px, a): global im; im.alpha_composite(Image.fromarray(np.dstack([np.broadcast_to(px, (H, W, 3)), np.clip(a, 0, 1) * 255]).clip(0, 255).astype(np.uint8), "RGBA"))
over(np.array([22, 40, 58]), np.roll(np.roll(gaussian_filter(back, 7), 12, 0), 8, 1) * .5); over(np.array([251, 247, 236]) * (1 + grain(H, W, 1.2)[..., None] * .012 + streaks(H, W)[..., None] * .008), back)
for m, col in parts:
    a, d = torn(m, .35); over(np.array([22, 40, 58]), np.roll(np.roll(gaussian_filter(a, 4), 7, 0), 5, 1) * .45 * back); tone = 1 + streaks(H, W) * .055 + grain(H, W, 20) * .03 + grain(H, W, 1) * .015; over(np.array(col)[None, None] * tone[..., None], a)
# Snow: as deep as it likes on each edge that looks up, with a round lower rim and a shadow under it.
deep = np.clip(24 + gaussian_filter(rng.standard_normal(W), 16) * 45, 12, 42); up = np.zeros((H, W)); cols = np.arange(W)
for x in cols:
    m = whole[:, x]; starts = np.flatnonzero(m & ~np.roll(m, 1))
    for y in starts: long = np.flatnonzero(~m[y:]); long = long[0] if len(long) else H - y; e = min(deep[x], long * .5); up[max(0, int(y - 11)):int(y + e), x] = 1
cap = np.clip((gaussian_filter(up, 6.5) - .46) * 5 + .5 + grain(H, W, 1.6) * .05, 0, 1); over(np.array([22, 40, 58]), np.roll(gaussian_filter(cap, 5), 9, 0) * .38 * back); inside = gaussian_filter(cap, 9); lit = np.clip((inside - np.roll(inside, -10, 0)) * -2.4 + .62, 0, 1)[..., None]; over(np.array([169, 191, 209]) * (1 - lit) + np.array([255, 252, 244]) * lit + grain(H, W, 1.3)[..., None] * 2, cap)
im = im.crop(im.getbbox()); im.thumbnail((1200, 760), Image.LANCZOS); im.save(OUT / "logo.png", optimize=True); print({p.stem: (Image.open(p).size, p.stat().st_size // 1024) for p in OUT.glob("*.png") if p.stem in ("bar", "slab", "band", "noise", "logo")})
