"""The 32x and 64x pictures of everything one can hold, and of the effect icons. Both sizes are drawn by the same code, with stitches and hairs counted in pixels.

Places are given in units of the normal 16x texture, so (8, 8) is the middle whatever the size is, and s is how many pixels one such unit takes: 2 or 4."""
import math
import random

import cv2
import numpy as np
from scipy import ndimage

from hd_common import names, read, save

LIGHT = np.array((-.50, -.66, .56))   # from the top left, towards the one who looks


def rgb(c):
    return np.array((c >> 16 & 255, c >> 8 & 255, c & 255), float) if np.isscalar(c) else np.asarray(c, float)


def mix(a, b, t):
    return rgb(a) + (rgb(b) - rgb(a)) * t


def ramp(colors, n):
    """n tones from the darkest to the lightest, through the given colours."""
    c = np.array([rgb(q) for q in colors]); at = np.linspace(0, len(c) - 1, n)
    return np.stack([np.interp(at, np.arange(len(c)), c[:, k]) for k in range(3)], 1)


GREY = ramp((0x8A8A8A, 0xB4B4B4, 0xD2D2D2, 0xEAEAEA, 0xFFFFFF), 11)


class Art:
    def __init__(self, s, n=16):
        self.s, self.n, self.w = s, n, n * s
        self.y, self.x = (np.mgrid[0:self.w, 0:self.w] + .5) / s
        self.py, self.px = np.mgrid[0:self.w, 0:self.w]
        self.c = np.zeros((self.w, self.w, 3)); self.a = np.zeros((self.w, self.w), bool)

    # shapes, all as masks
    def none(self):
        return np.zeros((self.w, self.w), bool)

    def curve(self, pts, closed=True, steps=8):
        """A smooth line through the points (Catmull and Rom). A point with a third value, 0, stays a sharp corner."""
        p = [(q[0], q[1]) for q in pts]; sharp = [len(q) > 2 for q in pts]; n = len(p); out = []
        for i in range(n if closed else n - 1):
            b, c = np.array(p[i]), np.array(p[(i + 1) % n])
            a = np.array(p[(i - 1) % n]) if closed or i else 2 * b - c
            d = np.array(p[(i + 2) % n]) if closed or i + 2 < n else 2 * c - b
            mb = (c - b) if sharp[i] else (c - a) / 2; mc = (c - b) if sharp[(i + 1) % n] else (d - b) / 2
            for k in range(steps):
                t = k / steps
                out.append((2 * t**3 - 3 * t * t + 1) * b + (t**3 - 2 * t * t + t) * mb + (3 * t * t - 2 * t**3) * c + (t**3 - t * t) * mc)
        if not closed: out.append(np.array(p[-1]))
        return np.array(out)

    def poly(self, pts, smooth=False):
        f = 8; p = np.asarray(self.curve(pts) if smooth else [q[:2] for q in pts], float)
        m = np.zeros((self.w * f, self.w * f), np.uint8)
        cv2.fillPoly(m, [np.round(p * self.s * f - .5).astype(np.int32)], 1)
        return m.reshape(self.w, f, self.w, f).mean((1, 3)) >= .5

    def oval(self, cx, cy, rx, ry=None, turn=0):
        c, s = math.cos(turn), math.sin(turn); dx, dy = self.x - cx, self.y - cy
        return ((dx * c + dy * s) / rx)**2 + ((dy * c - dx * s) / (ry or rx))**2 <= 1

    def box(self, x0, y0, x1, y1, r=0):
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        dx = np.abs(self.x - cx) - (x1 - x0) / 2 + r; dy = np.abs(self.y - cy) - (y1 - y0) / 2 + r
        return np.hypot(np.maximum(dx, 0), np.maximum(dy, 0)) + np.minimum(np.maximum(dx, dy), 0) <= r

    def stroke(self, pts, width, end=None, smooth=True):
        """A line that may grow thinner towards its end. Returns the mask, how far along (0 to 1) and how far to the side (-1 to 1)."""
        p = self.curve(pts, False) if smooth and len(pts) > 2 else np.asarray(pts, float); end = width if end is None else end
        seg = np.hypot(*(p[1:] - p[:-1]).T); run = np.concatenate([[0], np.cumsum(seg)]); whole = run[-1]
        best = np.full((self.w, self.w), 1e9); along = np.zeros_like(best); side = np.zeros_like(best)
        for i in range(len(p) - 1):
            a, d = p[i], p[i + 1] - p[i]; l2 = max(d @ d, 1e-9)
            t = np.clip(((self.x - a[0]) * d[0] + (self.y - a[1]) * d[1]) / l2, 0, 1)
            ex, ey = self.x - a[0] - d[0] * t, self.y - a[1] - d[1] * t; r = np.hypot(ex, ey)
            take = r < best; best = np.where(take, r, best)
            along = np.where(take, (run[i] + t * seg[i]) / whole, along); side = np.where(take, np.sign(d[0] * ey - d[1] * ex) * r, side)
        half = (width + (end - width) * along) / 2
        return best <= half, along, side / np.maximum(half, 1e-6)

    def line(self, pts, px=1):
        """A crisp line of whole pixels."""
        m = np.zeros((self.w, self.w), np.uint8); p = np.floor(np.asarray(pts, float) * self.s).astype(np.int32)
        cv2.polylines(m, [p.reshape(-1, 1, 2)], False, 1, px, cv2.LINE_8)
        return m > 0

    def deep(self, mask):
        """How far it is to the edge of the mask, in units."""
        return ndimage.distance_transform_edt(np.pad(mask, 1))[1:-1, 1:-1] / self.s

    def rim(self, mask, px):
        return mask & (self.deep(mask) * self.s < px + .05 if px != 1 else ~ndimage.binary_erosion(mask))

    def grow(self, mask, px=1):
        return ndimage.distance_transform_edt(~mask) < px + .05 if px != 1 else ndimage.binary_dilation(mask)

    def move(self, mask, dx, dy):
        return ndimage.shift(mask.astype(np.uint8), (dy, dx), order=0) > 0

    # light
    def round(self, mask, r, soft=.35):
        """How much more (or less) light a bulging thing catches than a flat one: about -1 to .4."""
        t = np.clip(self.deep(mask) / r, 0, 1); h = r * np.sqrt(1 - (1 - t)**2)
        return self.relief(ndimage.gaussian_filter(h, soft * r * self.s * .5))

    def relief(self, h):
        gy, gx = np.gradient(h, 1 / self.s)
        return (-gx * LIGHT[0] - gy * LIGHT[1] + LIGHT[2]) / np.sqrt(gx * gx + gy * gy + 1) / np.linalg.norm(LIGHT) - LIGHT[2] / np.linalg.norm(LIGHT)

    def noise(self, size, seed, stretch=1):
        """Soft spots about size units wide, from -1 to 1; stretch makes them longer downwards."""
        rng = np.random.default_rng(seed); g = rng.uniform(-1, 1, (64, 64))
        return ndimage.map_coordinates(g, [(self.y / size / stretch + 3) % 60, (self.x / size + 3) % 60], order=1)

    def grain(self, seed, share=1.0):
        """One random value for every pixel, from -1 to 1; with a share, most of them 0."""
        rng = np.random.default_rng(seed); g = rng.uniform(-1, 1, (self.w, self.w))
        return np.where(rng.random((self.w, self.w)) < share, g, 0)

    # paint
    def put(self, mask, color, cover=1.0):
        self.c[mask] = self.c[mask] * (1 - cover) + rgb(color) * cover; self.a |= mask

    def tone(self, mask, colors, value):
        n = len(colors); i = np.clip((np.broadcast_to(value, mask.shape) * n).astype(int), 0, n - 1)
        self.c[mask] = colors[i][mask]; self.a |= mask

    def shade(self, mask, k):
        mask = mask & self.a; self.c[mask] = np.clip(self.c[mask] * k, 0, 255)

    def tint(self, mask, color, cover):
        mask = mask & self.a; self.c[mask] = self.c[mask] * (1 - cover) + rgb(color) * cover

    def border(self, mask, color, px=None, inner=None):
        """A dark outline inside the edge of the mask; its inner pixel is softer where light falls on it."""
        px = px or (3 if self.s == 4 else 1.5); line = self.rim(mask, px)
        self.put(line, color)
        if self.s == 4: self.put(line & ~self.rim(mask, px - 1), inner if inner is not None else mix(color, 0xFFFFFF, .10))
        return line

    def done(self):
        return np.dstack([np.clip(np.round(self.c), 0, 255) * self.a[..., None], self.a * 255]).astype(np.uint8)


DRAWN = set()


def keep(name, big, middle):
    save(name, big.done(), middle.done()); DRAWN.add(name)


def both(name, draw, *more):
    keep(name, draw(4, *more), draw(2, *more))


# ---- instruments -------------------------------------------------------------------------------------------------

def stamp(art, rows, cx, cy, colors):
    """A tiny picture from letters with its middle at (cx, cy)."""
    h, w = len(rows), len(rows[0]); x0, y0 = round(cx * art.s - w / 2), round(cy * art.s - h / 2)
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colors:
                art.c[y0 + y, x0 + x] = rgb(colors[c]); art.a[y0 + y, x0 + x] = True


def dial(art):
    dx, dy = art.x - 8, art.y - 8
    return dx, dy, np.hypot(dx, dy), np.degrees(np.arctan2(dx, -dy)) % 360, (dx * LIGHT[0] + dy * LIGHT[1]) / np.maximum(np.hypot(dx, dy), .01) / .828


SIGNS = {4: (["...aa.aa..", "..aabaabaa".ljust(10), ".aabbabbaa", "..abbcbba.", "..aacccaa.", ".aabcccbaa", ".abbbcbbba", ".aabaaabaa", "..aa...aa.", ".........."],
             ["....b.....", ".b..b..b..", "..b.a.b...", "...aaa....", "bbaacaabb.", "...aaa....", "..b.a.b...", ".b..b..b..", "....b.....", ".........."],
             ["......bbb.", "....bbaab.", "..bbaabab.", ".baaabaab.", ".baabaaab.", "baabaaab..", "bababaab..", ".baaabb...", ".bbbb.....", "b........."],
             ["....b.....", "..b.b.b...", "...bbb....", ".b..b..b..", "bbbbabbbb.", ".b..b..b..", "...bbb....", "..b.b.b...", "....b.....", ".........."]),
         2: (["a.a", ".y.", "a.a"], [".b.", "bab", ".b."], [".aa", "aba", "ba."], ["b.b", ".b.", "b.b"])}
CLOCK = ((0x9AD066, 0x84BE52, 0x6CA83E, 0x57923A), (0xF8DC74, 0xECC650, 0xD8AC38, 0xBE9028), (0xEE9E58, 0xDE8640, 0xC56E30, 0xA65824), (0xBADAF4, 0xA2C8EC, 0x82AEDA, 0x6A96C6))


def season_clock(s, k):
    art = Art(s); dx, dy, r, a, lit = dial(art); line = 1 / s
    art.put(r <= 7.98, 0x5A4127); art.put((r <= 7.98) & (lit < -.2) & (r > 7.5), 0x452F1B)
    ring = (r > 5.95) & (r <= 7.45); t = (r - 6.7) / .75
    gold = ramp((0x7A5018, 0xA87828, 0xD8A23E, 0xF2CC68, 0xFFF0B4), 8)
    art.tone(ring, gold, .47 + .30 * t * lit + .20 * lit * (1 - t * t))
    if s == 4:
        for i in range(32):   # a fluted rim, with longer notches at the four feasts of the year
            an = math.radians(i * 11.25); ux, uy = math.sin(an), -math.cos(an); long = i % 8 == 0
            if not long: p, q = (6.4, 7.1) if i % 2 == 0 else (6.7, 6.8); art.shade(ring & art.line([(8 + ux * p - .12, 8 + uy * p - .12), (8 + ux * q - .12, 8 + uy * q - .12)]), .66)
            else: stamp(art, [".dd.", "dlgd", "dggd", ".dd."], 8 + ux * 6.75, 8 + uy * 6.75, dict(d=0x6B4516, l=0xFFF6D0, g=CLOCK[i // 8][3]))
    else:
        for i in range(8):
            an = math.radians(i * 45); art.shade(ring & art.line([(8 + math.sin(an) * 6.7 - .2, 8 - math.cos(an) * 6.7 - .2)] * 2), .72)
    art.put((r <= (6.12 if s == 4 else 5.98)), 0x4A341E)
    face = r <= 5.86 - (0 if s == 4 else .38); q = (a // 90).astype(int)
    for i in range(4):
        part = face & (q == i); light, body, dark, deep = CLOCK[i]
        art.put(part, body); art.put(part & (r > 3.9), dark); art.put(part & (r < 1.9), light)
        if s == 4:
            art.put(part & (np.abs(r - 3.9) < .13), deep); art.put(part & (np.abs(r - 3.66) < .13), light)
            art.put(part & (r > 5.0) & (np.floor(a / 5.625) % 2 == 0), mix(dark, deep, .55)); art.put(part & (np.abs(r - 5.0) < .13), deep)
        else: art.put(part & (r > 3.4) & (r <= 3.9), dark)
    shadow = face & (np.hypot(dx - .32, dy - .42) > 5.75 - line); art.shade(shadow, .80)
    for m in (np.abs(dx) < line * .6, np.abs(dy) < line * .6): art.put(face & m & (r > .5), 0x5A4127, .8 if s == 4 else .5)
    for i, (sx, sy) in enumerate(((1, -1), (1, 1), (-1, 1), (-1, -1))):
        light, body, dark, deep = CLOCK[i]
        if s == 4: stamp(art, SIGNS[s][i], 8 + sx * 1.95 + .12, 8 + sy * 1.95 + .12, dict(a=mix(light, 0xFFFFFF, .62), b=mix(deep, 0, .12) if i != 3 else 0xFFFFFF, c=deep if i != 0 else 0xF2D24A))
        else: stamp(art, SIGNS[s][i], 8 + sx * 2 + .25, 8 + sy * 2 + .25, dict(a=mix(light, 0xFFFFFF, .5), b=mix(deep, 0, .1) if i != 3 else 0xFFFFFF, y=0xF2D24A))
    an = math.radians(k * 22.5); ux, uy = math.sin(an), -math.cos(an)
    def hand(ox, oy, fat):
        px, py = dx - ox, dy - oy; along = px * ux + py * uy; side = np.abs(px * uy - py * ux)
        w = np.where(along < 3.1, .30 + .10 * along / 3.1, np.maximum(0, 1.02 * (4.95 - along) / 1.85)) if s == 4 else np.where(along < 3.4, .40, .72 * (5.1 - along) / 1.7)
        return (along > -1.3) & (along < 5) & (side <= w + fat), along, px * uy - py * ux
    m, along, side = hand(.28, .42, .06); art.shade(m & face, .70)
    m, along, side = hand(0, 0, .04 if s == 4 else .06); art.put(m, 0x2E2014)
    if s == 4:
        up = side * np.sign(uy * LIGHT[0] - ux * LIGHT[1]) > .05
        art.put(m & up & ~art.rim(m, 1), 0x7A5E40)
    art.put(r < (.95 if s == 4 else .8), 0x4A341E); hub = r < (.72 if s == 4 else .55); art.tone(hub, gold, .55 + .45 * lit * np.minimum(r / .6, 1))
    if s == 4:
        glare = face & (np.abs(r - 5.2) < .30) & (np.abs((a - 318 + 180) % 360 - 180) < 24); art.tint(glare, 0xFFFFFF, .5)
        glare = face & (np.abs(r - 5.2) < .30) & (np.abs((a - 349 + 180) % 360 - 180) < 3); art.tint(glare, 0xFFFFFF, .5)
    return art


def barometer(s, k):
    art = Art(s); dx, dy, r, a, lit = dial(art); line = 1 / s
    art.put(r <= 7.85, 0x6A3519); art.put((r <= 7.85) & (r > 7.4) & (lit < -.1), 0x52270F)
    copper = ramp((0x6E3519, 0x9A5430, 0xC8703C, 0xE89A60, 0xFFD2A0), 8)
    ring = (r > 6.1) & (r <= 7.35); t = (r - 6.72) / .62
    art.tone(ring, copper, .48 + .32 * t * lit + .16 * lit)
    inner = (r > 5.45) & (r <= 6.1); art.tone(inner, copper, .28 - .24 * lit)
    art.put(np.abs(r - 6.1) < line * .6, 0x6A3519)
    if s == 4:
        for i in range(8):   # screws
            an = math.radians(22.5 + i * 45); stamp(art, [".dd.", "dlmd", "dmkd", ".dd."], 8 + 6.72 * math.sin(an), 8 - 6.72 * math.cos(an), dict(d=0x6A3519, l=0xFFE0B8, m=0xE89A60, k=0x9A5430))
    art.put(r <= 5.45, 0x7A4A2A)
    face = r <= 5.45 - line; enamel = ramp((0xC9B896, 0xDDD0B2, 0xEDE3CC, 0xF6F0E0, 0xFFFCF2), 9)
    art.tone(face, enamel, .66 - .10 * (dx + dy) / 8 - .42 * np.clip((np.hypot(dx - .35, dy - .5) - 4.85) / .6, 0, 1))
    turn = (a + 180) % 360 - 180; scale = face & (np.abs(turn) <= 101)
    if s == 4:   # the arc runs from rain to sun
        arc = scale & (r > 4.28) & (r <= 4.86)
        for lo, hi, c in ((-101, -62, 0x5E9AD0), (-62, -25, 0x94BCCC), (-25, 25, 0xD2C6A4), (25, 62, 0xE8C26A), (62, 101, 0xE0A02C)): art.put(arc & (turn >= lo) & (turn <= hi), c)
        for i in range(-9, 10):
            if i % 5: u, v = int((8 + 3.95 * math.sin(math.radians(i * 10))) * s), int((8 - 3.95 * math.cos(math.radians(i * 10))) * s); art.put((art.px == u) & (art.py == v), 0x9A8A72)
    for i in range(-2, 3):
        an = math.radians(i * 50); ux, uy = math.sin(an), -math.cos(an); p, q = (3.75, 4.85) if s == 4 else (4.1, 4.6)
        along = dx * ux + dy * uy; art.put(face & (along > p) & (along < q) & (np.abs(dx * uy - dy * ux) < (.27 if s == 4 else .36)), 0x4E3C2A)
    if s == 4:
        stamp(art, ["...d...", "..dbd..", "..dbd..", ".dbbbd.", ".dwbbd.", ".dbbbd.", "..ddd.."], 5.5, 11.1, dict(d=0x2F62A0, b=0x5E9AD0, w=0xD8F0FF))
        stamp(art, ["....o....", ".o.....o.", "...ooo...", "..oyyyo..", "o.oywyo.o", "..oyyyo..", "...ooo...", ".o.....o.", "....o...."], 10.6, 11.1, dict(o=0xC47E18, y=0xF6C040, w=0xFFF0B0))
    else:
        stamp(art, [".b..", ".bb.", "bbbb", "bwbb", ".bb."], 5.5, 11.1, dict(b=0x4E8AC4, w=0xD0ECFF)); stamp(art, [".oo.", "oyyo", "oyyo", ".oo."], 10.6, 11.2, dict(o=0xD8962A, y=0xFFD868))
    an = math.radians((k - 2) * 50); ux, uy = math.sin(an), -math.cos(an)
    def hand(ox, oy, fat):
        px, py = dx - ox, dy - oy; along = px * ux + py * uy; side = px * uy - py * ux
        return (along > -1.7) & (along < 4.1) & (np.abs(side) <= (.36 - .22 * np.clip(along, 0, 4) / 4) + fat) | (np.hypot(px + ux * 1.6, py + uy * 1.6) < .5 + fat), side
    fat = 0 if s == 4 else .14
    m, side = hand(.25, .4, fat); art.shade(m & face, .78)
    m, side = hand(0, 0, fat); art.put(m, 0xB02A20)
    if s == 4: art.put(m & (side * (uy * LIGHT[0] - ux * LIGHT[1]) > .02), 0xE25A44); art.put(m & (np.hypot(dx + ux * 1.6, dy + uy * 1.6) < .6) & (side * (uy * LIGHT[0] - ux * LIGHT[1]) <= .1), 0x7E1C16)
    art.put(r < (.98 if s == 4 else .85), 0x3A2A1A); hub = r < (.72 if s == 4 else .5); art.tone(hub, copper, .55 + .45 * lit * np.minimum(r / .6, 1))
    if s == 4: art.tint(face & (np.abs(r - 4.95) < .24) & (np.abs((a - 322 + 180) % 360 - 180) < 16), 0xFFFFFF, .7)
    return art


def thermometer(s, i):
    art = Art(s); cold = i < 2; big = s == 4; line = 1 / s
    wood = ramp((0x5E4226, 0x7A5A38, 0x8A6E4A, 0xA88A60, 0xC2A678), 6)
    back = art.box(6, .6, 11, 13, 1.2) | art.oval(8.5, 12.95, 4.3, 2.95) & (art.x > 8)
    for y in (3, 6, 9): back |= art.box(10, y, 12, y + 1, .25)
    art.tone(back, wood, .5 + .35 * art.noise(.45, 5, 5) - .15 * (art.x > 11.4)); art.border(back, 0x4A3420, 1 if big else 1)
    for y in (3, 6, 9): art.put(art.box(10, y + .2, 11.6, y + .2 + line) & back, 0x4A3420); art.put(art.box(10, y + .2 + line, 11.6, y + .2 + 2 * line) & back, 0xC2A678)
    if big:
        for y in (1.5, 4.5, 7.5, 10.5): art.put(art.box(10, y, 10.6, y + line), 0x4A3420)
    tube = art.box(5, 0, 10, 13, 2.3); bulb = art.oval(7.5, 12.95, 4.35, 3.02); frame = tube | bulb
    art.put(frame, 0x5A4630); art.put(frame & ~art.move(frame, 0, -1) & (art.y > 12), 0x3E2E1C)
    glass = art.box(5 + .75, .75, 10 - .75, 13, 1.6) | art.oval(7.5, 12.95, 3.6, 2.28)
    pale = ramp((0xA8C2CE, 0xC6DAE4, 0xDCE9F0, 0xEAF2F6, 0xFFFFFF), 7)
    art.tone(glass, pale, .72 - .10 * (art.x - 7.5)); art.put(glass & ~art.move(glass, -1, 0), 0xB4CAD6); art.put(glass & ~art.move(glass, 1, 0), 0xFFFFFF)
    if big: art.put(art.box(6.0, 1.5, 6.25, 8.4) | art.box(6.0, 9.0, 6.25, 9.8), 0xFFFFFF); art.put(art.box(8.75, 1.6, 9, 10.2), 0xC6DAE4)
    cols = ramp((0x1E4C88, 0x2C6AB4, 0x3E86D8, 0x62A4E8, 0x9CCBF6, 0xE4F4FF) if cold else (0x841C16, 0xAA281E, 0xD23A2C, 0xE85A46, 0xF68E76, 0xFFE2D6), 8)
    ball = art.oval(7.5, 13, 3.1, 1.8); dx, dy = (art.x - 7.5) / 3.1, (art.y - 13) / 1.8
    if big: art.put(glass & (art.y > 11) & ~ball, 0xF4FAFC); art.put(art.grow(ball) & glass & ~ball & (art.x + art.y > 20.5), 0x9DB8C6)
    art.tone(ball, cols, .52 - .34 * (dx * .75 + dy * .65) - .30 * np.clip(dx * dx + dy * dy - .45, 0, 1))
    top = 10 - 2 * i; col = art.box(6.85 if big else 7, top, 8.1 if big else 8, 12.4, .5 if big else 0)
    if big: art.put(art.grow(col) & glass & ~ball, 0xAEC4D0)
    art.put(col, cols[3]); col &= ~art.oval(7.5, 13, 2.7, 1.5); art.put(col & ~art.move(col, -1, 0), cols[1])
    if big: art.put(col & ~art.move(col, 1, 0), cols[5]); art.put(art.oval(5.6, 12.15, .62, .42, -.5), 0xFFFFFF); art.put(art.oval(5.15, 13.1, .22, .22), cols[6]); art.tint(art.oval(8.9, 14.05, 1.1, .3, -.25), cols[6], .7)
    else: art.put((art.px == 10) & ((art.py == 24) | (art.py == 25)) | (art.px == 11) & (art.py == 24), cols[7])
    return art


BANDS = ((0x3C7A1E, 0x5FA832, 0x86CC52), (0xA87414, 0xE0A82C, 0xF8D060), (0x8A360E, 0xC85A1E, 0xE88444), (0x3A6CA0, 0x5E9AD0, 0x94C4EC))


def sprig(art, tones, s):
    d, m, l = tones
    for pts, w in (([(7.6, 13), (7.45, 10.6), (7.5, 8.3)], .62), ([(7.5, 11.8), (6.0, 11.0), (5.4, 9.6)], .5), ([(7.5, 11.4), (9.1, 10.6), (9.6, 9.2)], .5)):
        art.put(art.stroke(pts, w, w * .7)[0], m); art.put(art.stroke([(x + .12, y + .06) for x, y in pts], w * .4)[0], d)
    for x, y, rx, ry, turn in ((7.5, 8.6, .75, 1.25, 0), (5.2, 9.4, .7, 1.15, -.5), (9.8, 9.0, .7, 1.15, .5), (6.2, 12.2, 1.1, .5, .35), (8.8, 12.4, 1.1, .5, -.35)):
        leaf = art.oval(x, y, rx, ry, turn); art.put(art.grow(leaf), d); art.put(leaf, m); art.put(leaf & art.oval(x - .22, y - .2, rx * .75, ry * .8, turn), l)
        if s == 4: art.put(leaf & (np.abs((art.x - x) * math.cos(turn) + (art.y - y) * math.sin(turn)) < .13) if rx < ry else leaf & (np.abs((art.y - y) * math.cos(turn) - (art.x - x) * math.sin(turn)) < .13), d)


def sun(art, tones, s, cx=7.5, cy=10.4):
    d, m, l = tones; dx, dy = art.x - cx, art.y - cy; r = np.hypot(dx, dy); a = np.degrees(np.arctan2(dx, -dy)) % 360
    for k in range(12):
        an = math.radians(k * 30); long = 2.95 if k % 2 == 0 else 2.45; ux, uy = math.sin(an), -math.cos(an); along, side = dx * ux + dy * uy, np.abs(dx * uy - dy * ux)
        art.put((along > 1.95) & (along < long) & (side < (.34 if k % 2 == 0 else .2) * (long + .25 - along) / .8), mix(d, m, .5 if k % 2 == 0 else .1))
    art.put(r < 1.75, d); art.put(r < 1.5, m); art.put((r < 1.5) & (np.hypot(dx + .35, dy + .4) < 1.2), l); art.put(art.oval(cx - .55, cy - .6, .4, .3, -.6), 0xFFF6D0)


def maple(art, tones, s, cx=7.6, cy=10.2, k=1.0, turn=.25):
    d, m, l = tones
    out = [(0, -2.7), (.45, -1.75), (1.05, -2.0), (.95, -1.1), (2.3, -1.35), (1.95, -.65), (2.65, -.1), (1.5, .45), (1.65, 1.0), (.5, .85), (.12, 1.2)]
    pts = out + [(-x, y) for x, y in out[::-1]]; c, q = math.cos(turn), math.sin(turn); at = lambda x, y: (cx + k * (x * c - y * q), cy + k * (x * q + y * c))
    stem = art.stroke([at(0, .6), at(.02, 1.7), at(-.25, 2.75)], .42, .34)[0]; art.put(stem, d)
    leaf = art.poly([at(*p) for p in pts]); art.put(leaf, m); art.put(leaf & (art.x * .5 + art.y * .7 < (cx * .5 + cy * .7) - .1), l); art.put(art.rim(leaf, 1), d)
    for p in ((0, -1.9), (1.6, -.75), (-1.6, -.75), (1.1, .55), (-1.1, .55)): art.put(art.line([at(0, .8), at(*p)]) & leaf, d)


def flake(art, tones, s, cx=7.5, cy=10.5, k=1.0):
    d, m, l = tones; n = art.none(); light = art.none(); f = 1 / s
    for i in range(6):
        an = math.radians(i * 60); ux, uy = math.sin(an), -math.cos(an); at = lambda p, q: (cx + k * (ux * p + uy * q), cy + k * (uy * p - ux * q))
        n |= art.stroke([at(0, 0), at(2.65, 0)], .5 if s == 4 else .55)[0]
        if s == 4:
            for q in (-1, 1): n |= art.stroke([at(1.35, 0), at(2.05, q * .75)], .36)[0]
            light |= art.line([(at(.3, 0)[0] - .06, at(.3, 0)[1] - .06), (at(2.2, 0)[0] - .06, at(2.2, 0)[1] - .06)])
    art.put(n, d if s == 4 else m); art.put(light & n, l); art.put(art.oval(cx, cy, .55 * k), d); art.put(art.oval(cx, cy, .32 * k), 0xF4FBFF)


SMALL = (["....lm....", "...lmmd...", "lm.lmmd.lm", "lmd.md.lmd", ".md.dd.md.", "..d.dd.d..", "...dddd...", "lm..dd..lm", ".lmmddmmd.", "..dd..dd.."],
         ["....m....m..", ".m..m...m...", "..m..mm.....", "....llmm..mm", "...lllmmm...", "mm.llmmmm...", "...lmmmmd.mm", "...mmmmdd...", "mm..mmdd....", ".....mm..m..", "...m...m..m.", "..m....m...."],
         [".....d......", "..d.dld..d..", "..dddlddld..", "..dlldldld..", "ddldldlddldd", ".dlldldldmd.", "..ddlddmdd..", "..dlldmmmd..", "...dddmddd..", ".....d......", "....d.......", "...dd......."],
         [".....m.....", "...m.m.m...", ".m..mmm..m.", "..m..m..m..", "...m.m.m...", "mmmmmlmmmmm", "...m.m.m...", "..m..m..m..", ".m..mmm..m.", "...m.m.m...", ".....m....."])


def calendar(s, i):
    art = Art(s); big = s == 4; line = 1 / s; tones = BANDS[i]; d, m, l = tones
    whole = art.box(1, 3, 14, 15, .8); art.tone(whole, ramp((0x5E4429, 0x6E5236, 0x7E6042), 4), .5 + .4 * np.where((art.x < 1.8) | (art.x > 13.2), art.noise(.3, 2, 6), art.noise(2, 3, .15))); art.put(whole & (art.y > 15 - line) | whole & (art.x > 14 - line), 0x4A331E)
    if big: art.put(whole & (art.x < 1 + line) | whole & (art.y < 3 + line), 0x8E7050)
    paper = art.box(1.75, 5, 13.25, 14.25, .3); cream = ramp((0xC4B086, 0xD8C8A2, 0xE8DCC0, 0xF2E8D0, 0xFBF5E6), 8)
    art.tone(paper, cream, .74 + .10 * art.noise(1.6, 11) + .07 * art.grain(12 + i, .16) - .012 * (art.x + art.y - 16))
    for k, c in enumerate((0xC4B086, 0xEADFC6, 0xC4B086) if big else (0xCDBB94,)): art.put(paper & (art.py == art.py[paper].max() - k), c)
    if big: art.put(paper & (art.px == art.px[paper].max()), 0xD8C8A2)
    band = art.box(1.75, 3.6, 13.25, 6, .3); art.put(band, m); art.put(band & (art.y < 3.6 + line), l); art.put(band & (art.y > 6 - line), d)
    if big:
        for x in range(52): art.put((art.py == 19) & (art.px == x) & band, l if x % 4 in (0, 1) else d); art.put((art.py == 20) & (art.px == x) & band, d if x % 4 in (0, 1) else m)
    art.shade(art.box(1.75, 6, 13.25, 6 + (2 if big else 1) * line), .90)
    if big:   # a corner that curls up, and a few dates already crossed out
        curl = art.poly([(13.25, 12.2), (13.25, 13.5), (11.1, 13.5)]); art.put(curl, 0xC4B086); art.put(art.poly([(13.1, 12.25), (11.2, 13.45), (11.6, 12.5)]), 0xFFFBF0); art.put(art.line([(13.1, 12.15), (11.5, 12.4), (11.0, 13.4)]), 0xAE9A72)
        for x in range(7): art.put(art.box(2.5 + x * 1.5, 6.95, 3.0 + x * 1.5, 7.45), m if x == i + 1 else 0xC9B78F)
    (sprig, sun, maple, flake)[i](art, tones, s) if big else stamp(art, SMALL[i], 7.5, 10.4, dict(d=d, m=m, l=l))
    for x in (3.5, 10.5):
        steel = ramp((0x56565A, 0x7E7E82, 0x9E9EA2, 0xC4C4C8, 0xF4F4F8), 6)
        art.put(art.oval(x, 4.35, .62, .5), d if not big else mix(d, 0, .45))
        o = art.oval(x, 2.55, .95, 1.95); hole = art.oval(x, 2.55, .95 - .58, 1.95 - .6)
        ring = o & ~hole & ~((art.x > x) & (art.y > 3.75))
        art.tone(ring, steel, .62 - .42 * (art.x - x) - .16 * (art.y - 2.4))
        if big: art.put(o & ~hole & (art.x > x + .55) & (art.y > 1.6) & ring, 0x6C6C70)
    return art


# ---- glass -------------------------------------------------------------------------------------------------------

def vessel(art, half, mid):
    return art.poly([(mid + x, y, *q) for x, y, *q in half] + [(mid - x, y, *q) for x, y, *q in half[::-1]], True)


def cork(art, x0, y0, x1, y1, seed):
    m = art.box(x0, y0, x1, y1, .35); tones = ramp((0x6A4626, 0x8A6240, 0xB88A5C, 0xD0A878, 0xE8CCA0), 7)
    art.tone(m, tones, .62 - .5 * (art.x - (x0 + x1) / 2) / (x1 - x0) + .10 * art.noise(.4, seed, .5) + .16 * art.grain(seed, .3)); art.border(m, 0x7A5434, 1)
    if art.s == 4: art.put(m & art.box(x0 + .5, y0 + .25, x1 - .7, y0 + .5), 0xF0D8B0)


def leaf_bit(art, x, y, turn, a, b, r=.95):
    m = art.oval(x, y, r, r * .46, turn); art.put(m, a); art.put(m & ~art.move(m, 1, 1), b)
    if art.s == 4: art.put(art.line([(x - .7 * r * math.cos(turn), y - .7 * r * math.sin(turn)), (x + .7 * r * math.cos(turn), y + .7 * r * math.sin(turn))]) & m, mix(a, 0, .35))


STEEP, TALL = ([(1.7, 2.75, 0), (1.7, 4.2), (2.5, 5.3), (4.35, 6.6), (5.4, 8.3), (5.5, 9.4), (5.5, 10.6), (5.05, 12.5), (3.9, 14.3), (2.6, 14.98, 0)],
               [(3.3, 5.0, 0), (4.5, 5.9), (5.4, 7.5), (5.5, 8.8), (5.5, 11.0), (4.9, 13.1), (3.8, 14.4), (2.6, 14.98, 0)])


def bottle(s, kind, steam, drink, mid=7.5, half=None):
    art = Art(s); big = s == 4; line = 1 / s; half = half or (TALL if steam else STEEP); px = 3 if big else 1.5
    deep, low, body, high, bright = drink
    if steam:
        for pts, w in (([(5.7, 3.6), (5.0, 2.7), (5.9, 1.8), (5.1, .9), (4.7, .1)], .95), ([(8.6, 3.9), (9.3, 3.0), (8.3, 2.1), (8.9, 1.2), (9.5, .5)], .85)):
            m, along, side = art.stroke(pts, w, .35); art.put(m, 0xD4DEE6); art.put(m & (side * np.sign(pts[0][0] - 7) < .1), 0xF8FBFD)
    cork(art, *((mid - 1.35, 3.75, mid + 1.35, 5.6) if steam else (mid - 1.7, .95, mid + 1.8, 3.3)), 31)
    out = vessel(art, half, mid); d = art.deep(out); inside = d * s > px
    art.put(out, 0x6E8C98); art.put(out & ~art.move(out, -1, -1) & (art.y > 8), 0x55707C); rim = out & ~inside
    if big: art.put(rim & (d * s > 1.05) & (d * s <= 2.05) & ((art.x < mid) & (art.y < 12.5) | (art.y < 7)), 0x9CB8C4); art.put(rim & (d * s > 2.05), 0x86A4B0)
    pale = ramp((0x9FC0CC, 0xBCD8E2, 0xD8ECF2, 0xEEF8FB, 0xFFFFFF), 7); art.tone(inside, pale, .62 - .06 * (art.x - mid) + .5 * (d < .9) * (art.x < mid) - .2 * (d < 1) * (art.x > mid))
    level = 7.45; wide = np.abs(art.x - mid)[inside & (np.abs(art.y - level) < line)].max() + .12
    dip = .62 if big else .5; top = art.oval(mid, level, wide, dip); tea = inside & ((art.y > level) | top)
    tones = ramp((deep, low, body, high, bright), 10)
    dx, dy = (art.x - mid) / 5, (art.y - 11) / 3.6
    art.tone(tea, tones, .56 - .20 * dx - .16 * dy - .16 * np.clip(dx * dx + dy * dy - .55, 0, 1) + .20 * np.exp(-((dx - .25)**2 / .09 + (dy - .45)**2 / .05)) + (.05 * art.noise(1.2, 8) if kind != 'warped' else .085 * np.sin(1.5 * art.y + 1.6 * np.sin(art.x * .75 + 1) + .9 * np.sin(art.y * .8 + art.x * .4))))
    if big: art.put(tea & ~art.move(inside, -1, 0) & (art.y > level + .6), low); art.put(tea & (d * s <= px + 1.05) & (art.x > mid) & (art.y > 9) & (art.y < 13), high)
    surface = top & inside; art.put(surface, high); art.put(surface & (art.y < level - dip * .35), mix(high, bright, .6)); art.put(tea & ~surface & art.move(surface, 0, 1), low)
    if big: art.put(art.rim(surface, 1) & (art.y < level), bright)
    if kind == 'herb':
        leaf_bit(art, 9.7, 12.6, -.5, 0x6E7A2A, 0x9AA840); leaf_bit(art, 5.3, 13.0, .5, 0x5E6A24, 0x8A983A, .85)
        if big:   # a flower of camomile
            stamp(art, ["...ww....", ".wwww.ww.", ".wwwwwwws", "..wwyyws.", "wwwyyYwws", "wwwyyywws", "..wwwwws.", ".wwswwws.", "..ss.ws.."], 7.6, 11.2, dict(w=0xFFFDF2, s=0xE8D9A8, y=0xF0B020, Y=0xC88010))
        else: stamp(art, [".w.", "wyw", ".w."], 7.75, 11.25, dict(w=0xFFF8E0, y=0xE09A18))
    if kind == 'berry':
        for x, y, r in ((6.0, 12.7, .95), (7.9, 13.2, .9), (9.3, 12.2, .8)):
            if big: m = art.oval(x, y, r); art.put(m, 0x6E1622); art.put(m & art.oval(x - .18, y - .2, r * .72), 0x9C2430); art.put(art.oval(x - .35, y - .4, .2), 0xF0A8A0); art.put(art.oval(x + .3, y - .05, .16), 0x3E0A14)
            else: stamp(art, ["lm.", "mmk", ".kk"], x, y - .2, dict(l=0xF0A8A0, m=0x9C2430, k=0x6E1622))
    if kind == 'warped' and big:   # spores that drift in it
        for x, y, r in ((5.3, 12.2, .5), (9.0, 12.9, .4), (10.8, 10.4, .34), (7.2, 11.3, .3), (4.9, 9.7, .26), (9.4, 9.9, .22), (6.8, 13.4, .26)): art.put(art.oval(x, y, r + .25) & tea, mix(body, high, .45)); art.put(art.oval(x, y, r), mix(high, bright, .35)); art.put(art.oval(x - .1, y - .1, r * .4), 0xF2FFFC)
    if kind != 'ice' and not (kind == 'warped' and big):   # bubbles
        for x, y, r in ((7.6, 9.5, .34), (9.0, 8.9, .26), (6.7, 10.9, .26), (9.6, 10.6, .30)):
            if big: m = art.oval(x, y, r); art.put(m, high); art.put(m & ~art.move(m, 1, 1), bright)
            elif r > .28: art.put((art.px == int(x * s)) & (art.py == int(y * s)), bright)
    return art, mid, d, inside, tea


def shine(art, mid, d, inside, strong=0xFFFFFF, y0=8.1, y1=11.6):
    """Light on the glass: a long streak on the left, a small one under it and a thin edge on the right."""
    s = art.s; px = d * s
    if s == 4:
        band = inside & (px > 4.05) & (px <= 6.05) & (art.x < mid) & (art.y > y0) & (art.y < y1); art.put(band, strong)
        art.put(inside & (px > 4.05) & (px <= 5.4) & (art.x < mid) & (art.y > y1 + .5) & (art.y < y1 + 1.2), strong)
    else: art.put(inside & (px > 2.3) & (px <= 3.3) & (art.x < mid) & (art.y > y0) & (art.y < y1), strong)


DRINKS = dict(herb=(0x7E5A18, 0x9C7424, 0xD0A23C, 0xE8C860, 0xFFF0B0), berry=(0x6A1A20, 0x8C2A2C, 0xC8463E, 0xE87C6C, 0xFFC8BC), warped=(0x0C463F, 0x14685E, 0x22A898, 0x6CE8D4, 0xD4FFF6), ice=(0x8A4E20, 0xA8652E, 0xD8924A, 0xF0C078, 0xFFE8C0))


def tea(s, kind, steam=False):
    art, mid, d, inside, liquid = bottle(s, kind, steam, DRINKS[kind]); shine(art, mid, d, inside)
    if not steam:   # the neck
        if s == 4: art.put(art.box(6.75, 3.5, 7.0, 5.2) & inside, 0xFFFFFF); art.put(art.box(8.4, 3.6, 8.65, 4.6) & inside, 0xA8C6D2); art.put(art.box(5.6, 2.75, 9.4, 3.5, .3), 0x6E8C98); art.put(art.box(5.85, 3.0, 8.6, 3.25), 0xB4CED8)
    return art


def cube(art, x, y, r, turn, deep=False):
    """A block of ice in a drink: a light top, two sides and a bright edge."""
    c, q = math.cos(turn), math.sin(turn); at = lambda u, v: (x + r * (u * c - v * q), y + r * (u * q + v * c))
    m = art.poly([at(-1, -1), at(1, -1), at(1, 1), at(-1, 1)]); k = lambda a: {0xC4E6F6: 0xF2CB92, 0x94C8E4: 0xE4AE6C, 0xF4FCFF: 0xFFE9C4, 0x5E9CC4: 0xC88444, 0xFFFFFF: 0xFFF6E2}[a] if deep else a
    art.put(m, k(0xC4E6F6)); art.put(m & art.poly([at(-1, 1), at(1, 1), at(1, -1), at(.4, .4)]), k(0x94C8E4)); art.put(m & art.poly([at(-.95, -.95), at(.45, -.95), at(-.95, .45)]), k(0xF4FCFF))
    art.put(art.rim(m, 1), k(0x5E9CC4)); art.put(m & art.line([at(-.9, -.85), at(.8, -.85)]), k(0xFFFFFF)); art.put(m & art.line([at(-.85, -.85), at(-.85, .7)]), k(0xFFFFFF))


def iced_tea(s):
    half = [(1.75, 2.75, 0), (1.75, 4.2), (2.7, 5.1), (4.7, 6.2), (5.75, 7.8), (5.85, 9.2), (5.85, 10.6), (5.4, 12.5), (4.6, 14.2), (3.4, 14.98, 0)]
    art, mid, d, inside, liquid = bottle(s, 'ice', False, DRINKS['ice'], 7.85, half)
    for x, y, r, turn, deep in ((9.3, 11.0, 1.3, .5, True), (6.0, 11.9, 1.0, -.35, True), (7.9, 7.1, 1.4, .72, False), (5.0, 7.9, 1.4, .22, False), (10.7, 8.0, 1.35, -.2, False)): cube(art, x, y, r, turn, deep)
    shine(art, mid, d, inside, y0=9.0, y1=11.8)
    if s == 4: art.put(art.box(7.1, 3.5, 7.35, 5.0) & inside, 0xFFFFFF); art.put(art.box(5.85, 2.75, 9.85, 3.5, .3), 0x6E8C98); art.put(art.box(6.1, 3.0, 9.0, 3.25), 0xB4CED8)
    return art


GLOWS = dict(firefly=(0x7E9A2C, 0xC8E850, 0xF4FF8A), amber_firefly=(0xA8621C, 0xF0962C, 0xFFD890), blue_firefly=(0x2E6CB0, 0x58A8F8, 0xD8F4FF), glowworm=(0x1E8C58, 0x3CE08C, 0xD0FFE0))


def jar(s, kind):
    art = Art(s); big = s == 4; far, deep, bright = GLOWS[kind]; worm = kind == 'glowworm'
    half = [(3.0, 3.0, 0), (3.05, 3.6), (4.2, 4.3), (4.95, 5.6), (5.0, 8), (5.0, 12.6), (4.7, 14.1), (3.6, 14.98, 0)]
    out = vessel(art, half, 8); d = art.deep(out); inside = d * s > (3 if big else 1.5)
    art.put(out, 0x6E8C98); art.put(out & ~art.move(out, -1, -1) & (art.y > 5), 0x55707C)
    if big: art.put(out & (d * s > 1.05) & (d * s < 2.05) & (art.x < 8) & (art.y > 4) & (art.y < 13.8), 0xA4C0CC); art.put(out & (d * s >= 2.05) & ~inside, 0x7E9CA8)
    night = ramp((0x1A2C30, 0x243C40, 0x2E4A4C, 0x3A5C5E), 5); lights = ((7.9, 6.7), (10.4, 8.4), (5.7, 10.4))
    art.tone(inside, night, .25 + .045 * (art.y - 4) + .06 * art.noise(1.5, 4) - .25 * (d < (1.1 if big else .9)))
    halo = [np.hypot(art.x - x, art.y - y) for x, y in lights]; r = np.minimum.reduce(halo)
    art.tint(inside & (r < 2.3), far, .20); art.tint(inside & (r < 1.65), far, .38); art.tint(inside & (r < 1.05), deep, .55)
    rng = random.Random(7); blades = [(x, rng.uniform(1.4, 3.9), rng.uniform(-.7, .7), rng.randrange(3)) for x in np.linspace(4.2, 11.8, 17 if big else 10)]; rng.shuffle(blades)
    art.put(inside & (art.y > 13.6), 0x3A6A28)
    for x, h, lean, tone in blades:
        near = min(math.hypot(x + lean - u, 14.4 - h - v) for u, v in lights); c = (0x356224, 0x4E8A34, 0x6AA648)[tone]
        m, along, side = art.stroke([(x, 14.6), (x + lean * .3, 14.4 - h * .55), (x + lean, 14.4 - h)], .85 if big else .95, .28); m &= inside
        art.put(m, c); art.put(m & (side * (1 if lean <= 0 else 1) < -.05), mix(c, 0xB8E488, .42))
        if near < 2.2: art.tint(m & (r < 2), deep, .35)
    for i, (x, y) in enumerate(lights):
        skin = dict(k=0x2A1E16, d=0x6A4A2A, w=mix(far, 0xE8F6FA, .68), g=deep, b=bright, Y=0xFFFFFF)
        rows = (["........bb.", ".....gbbYbk", "..gbbYbgbb.", "gbYbgbbg...", ".gbbg......"] if big else ["..b", "gbg", "b.."]) if worm else \
            ["...ww....", "..www.ww.", "...wwww..", ".kkdggb..", "kkkdgbYbg", ".kkdgbYbg", "..k..ggg."] if big else [".g.", "gbg", ".g."]
        stamp(art, rows if i != 1 else [q[::-1] for q in rows], x, y, skin)
    if big:
        for x, y in ((9.6, 5.7), (6.4, 8.4), (9.2, 10.2), (10.6, 11.0), (5.4, 7.0)): art.put((art.px == int(x * s)) & (art.py == int(y * s)), deep)
        art.put(inside & (d * s > 4.05) & (d * s < 6.05) & (art.x < 8) & (art.y > 4.6) & (art.y < 8.3), 0xE8F6FA); art.put(inside & (d * s > 4.05) & (d * s < 5.3) & (art.x < 8) & (art.y > 8.8) & (art.y < 9.5), 0xE8F6FA)
        art.tint(inside & (d * s > 4.05) & (d * s < 5.05) & (art.x > 8) & (art.y > 5.4) & (art.y < 12.6), 0xA8D0DC, .45)
        art.put(art.box(4.95, 3.0, 11.05, 3.95, .35), 0x6E8C98); art.put(art.box(5.2, 3.25, 10.6, 3.5), 0xC4DCE4); art.put(art.box(5.2, 3.5, 10.8, 3.75), 0x8CAAB6)
    else: art.put(inside & (d * s > 2.3) & (d * s < 3.3) & (art.x < 8) & (art.y > 5) & (art.y < 8), 0xE8F6FA); art.put(art.box(5.2, 3.0, 10.4, 3.5), 0xA4C0CC)
    cork(art, 5, 1, 11, 3.1, 12)
    return art


# ---- odds and ends -----------------------------------------------------------------------------------------------

def cells(art, count, seed, squash=1.0):
    """Distance to the nearest and to the next of count random points, and which one is the nearest: clods, grains of leather, stones."""
    rng = np.random.default_rng(seed); p = rng.uniform(0, art.n, (count, 2)); d = np.hypot(art.x[..., None] - p[:, 0], (art.y[..., None] - p[:, 1]) * squash)
    near = np.sort(d, 2); return near[..., 0], near[..., 1], d.argmin(2)


def mud_ball(s):
    art = Art(s); big = s == 4; cx, cy = 7.95, 8.5; r = np.hypot(art.x - cx, art.y - cy); a = np.arctan2(art.y - cy, art.x - cx)
    edge = 4.95 + .13 * np.sin(a * 3 - .6) + .10 * np.sin(a * 7 + .7); m = r <= edge
    tones = ramp((0x241609, 0x382618, 0x463120, 0x57402B, 0x6B4D33, 0x8A6A4A, 0xA88C6C), 10)
    n, o, which = cells(art, 60, 5); own = np.random.default_rng(6).uniform(-1, 1, 60)[which]
    lump = ndimage.gaussian_filter(np.sqrt(np.clip((o - n) / 1.1, 0, 1)), .25 * s)
    h = np.sqrt(np.clip(1 - (r / 5.5)**2, 0, 1)) * 5.2 + .42 * lump + .12 * art.noise(.8, 4)
    art.tone(m, tones, .50 + .62 * art.relief(h) + .03 * own - .10 * ((o - n) < (.13 if big else .2)) + .03 * art.grain(8, .3))
    art.put(art.rim(m, 2 if big else 1), 0x2C1D12)
    if big:
        lit = art.rim(m, 2) & ~art.rim(m, 1) & (art.x + art.y < 14.5); art.put(lit, 0x4A3420)
        for x, y, w in ((5.4, 5.6, .55), (6.6, 4.9, .4), (4.7, 7.0, .3), (7.6, 6.5, .3)): art.put(art.oval(x, y, w, w * .5, -.7) & m, 0xB49C80); art.put(art.oval(x - .05, y - .07, w * .45, .13, -.7) & m, 0xDCCBB4)
        for x, y, w, c in ((9.6, 7.2, .5, 0x8A8078), (7.0, 10.4, .42, 0x7A7068), (10.6, 10.2, .36, 0x6E645C)): p = art.oval(x, y, w, w * .8); art.put(art.grow(p), 0x2C1D12); art.put(p, c); art.put(p & ~art.move(p, 1, 1), mix(c, 0xFFFFFF, .35))
        for p, q in (((9.0, 4.9), (10.5, 5.7)), ((4.4, 9.6), (5.6, 10.8)), ((8.6, 12.0), (9.9, 11.5))): art.put(art.line([p, q]), 0xA08A50); art.put(art.move(art.line([p, q]), 0, 1), 0x2C1D12)
    else: art.put(art.oval(5.5, 5.7, .55, .3, -.7), 0xB49C80)
    return art


def sled(s):
    art = Art(s); big = s == 4; line = 1 / s; oak = ramp((0x7E5A30, 0xA67E48, 0xC29A62, 0xD8B67E, 0xEED6A4), 8); bent = ramp((0x3E2914, 0x573A20, 0x6B4A2B, 0x86623C, 0xA47E52), 7)
    for x in (1.1, 4.1, 9.1, 12.1):   # legs with a strut each
        leg = art.box(x, 8.5, x + 1.05, 12.4); art.tone(leg, bent, .52 - .5 * (art.x - x - .5) + .15 * art.noise(.3, 3, 5)); art.put(art.rim(leg, 1) & ((art.x > x + .8) | (art.x < x + line)), 0x4A3018) if big else None
        if big: st = art.stroke([(x + .5, 10.9), (x + (1.9 if x < 8 else -.9), 9.1)], .42)[0]; art.put(st, 0x573A20); art.put(st & ~art.move(st, 1, 1), 0x86623C); art.put(leg, art.c[leg])
    art.shade(art.a & (art.y < 9.0 + 2 * line) & (art.y > 8.9), .62)
    path = [(.4, 12.45, 0), (6, 12.5), (11.2, 12.5), (13.7, 11.8), (15.0, 9.9), (15.25, 7.4), (14.6, 5.3), (13.6, 4.55)]
    iron = art.stroke([(1.0, 13.35), (6, 13.4), (11.5, 13.35), (14.0, 12.5), (15.3, 10.6)], .8, .45)[0] if big else art.move(art.stroke(path, 1.25, .95)[0], 0, 1) & (art.x > .9) & (art.y > 10)
    art.put(iron, 0x3E342E if big else 0x6A6662); art.put(iron & ~art.move(iron, 0, 1), 0x8C8A88) if big else None; art.put(iron & (art.y > 12.9) & art.move(iron, 0, 1) & ~art.move(iron, 0, 2) & (art.px % 9 < 5), 0x5E5854) if big else None
    run, along, side = art.stroke(path, 1.25, .95); art.tone(run, bent, .55 - .26 * side + .20 * art.noise(.5, 9) * (np.abs(side) < .7) - .16 * (np.abs(side - .15 - .12 * np.sin(along * 30)) < .14))
    art.put(art.rim(run, 1), 0x422C16); art.put(run & ~art.rim(run, 1) & (side < -.3) & (art.y > 5.5), 0x9A7448) if big else None
    tip = art.oval(13.75, 4.75, .85 if big else .9); art.put(tip, 0x422C16); art.put(art.oval(13.7, 4.7, .5), 0x9A7448); art.put(art.oval(13.8, 4.8, .22), 0x573A20)
    deck = art.box(0, 5.95, 13, 9, .25); art.put(deck, 0x5E4022)
    for k in range(3):
        y0 = 6.0 + k * 1.0; board = art.box(line * (1 + (k == 1)), y0 + line * (k == 0), 13 - line * (1 + (k == 1)), y0 + 1 - line) if big else art.box(line * (k == 1), y0, 13 - line * (k == 1), y0 + 1 - line * (k == 2))
        rings = np.sin((art.y * 9 + 1.6 * art.noise(2.4, 20 + k, .5) + k) * 2.2); art.tone(board, oak, .56 - .10 * k + .13 * rings + .10 * art.noise(1.8, 40 + k, .2)); art.put(board & ~art.move(board, 0, 1), oak[6 - k]); art.put(board & ~art.move(board, 0, -1), oak[1] if big else mix(oak[1], oak[2], .4))
        if big:
            for x in (1.5, 4.5, 9.5, 12.4): q = art.box(x, y0 + .375, x + .5, y0 + .75); art.put(q, 0x4A3A2E); art.put(q & ~art.move(q, 1, 0) & ~art.move(q, 0, 1), 0xB8B0A8)
    if big: art.put(art.oval(7.2, 7.45, .42, .22), oak[0]); art.put(art.oval(2.9, 6.5, .34, .18), oak[1])
    rope, along, side = art.stroke([(10.3, 6.4), (10.6, 5.3), (11.6, 4.1), (12.9, 3.5), (13.8, 4.1), (13.6, 5.2)], .92 if big else 1.1); twist = np.floor(along * (17 if big else 9) + side * .5) % 2
    art.put(rope, 0xB03A2A); art.put(rope & (twist == 0), 0xD8604A); art.put(rope & (side > .45), 0x7E241A); art.put(rope & (side < -.5) & (twist == 0), 0xF09078) if big else None
    if big: knot = art.oval(10.35, 6.6, .75, .55); art.put(knot, 0x7E241A); art.put(art.oval(10.28, 6.5, .5, .34), 0xD8604A)
    return art


def icicle(s):
    art = Art(s); big = s == 4; line = 1 / s; tones = ramp((0x7CB2DC, 0xA8D4F2, 0xCAE6FA, 0xE4F4FE, 0xFFFFFF), 8)
    def spike(pts, seed):
        m = art.poly(pts, True); d = art.deep(m); left = np.cumsum(m, 1); wide = np.maximum(m.sum(1, keepdims=True), 1); t = left / wide
        ring = .09 * np.sin(art.y * 3.3 + seed + 2 * t) + .07 * np.sin(art.y * 5.9 + seed * 2)
        v = np.where(t < .24, .30, np.where(t < .50, .86, np.where(t < .72, .52, .16))) + ring + .04 * (14 - art.y) / 14
        art.tone(m, tones, v); edge = art.rim(m, 2 if big else 1); art.put(edge, 0x5C94C4)
        if big: art.put(edge & ~art.rim(m, 1) & (t < .5), 0x84B8E0); art.put(edge & (t > .6) & (art.rim(m, 1)), 0x4478AA)
        return m, t
    for pts, seed, cx in (([(10.6, 2, 0), (10.9, 4), (11.4, 5.7), (12.2, 7.1, 0), (13.2, 5.6), (13.75, 4), (14, 2, 0)], 3, 12.3), ([(6.1, 2, 0), (6.7, 4), (7.1, 6), (7.5, 7.6), (8.3, 9.2, 0), (9.2, 7.4), (9.7, 5), (10.2, 2, 0)], 8, 8.3),
                          ([(1.05, 2, 0), (1.9, 4), (2.2, 7), (2.9, 9.8), (3.5, 12), (4.35, 14.2, 0), (5.1, 11.6), (5.6, 9), (6.0, 5.6), (6.5, 2, 0)], 1, 4.0)):
        m, t = spike(pts, seed)
        if big:
            streak = m & (t > .30) & (t < .44) & (art.y > 3.6) & (art.y < {1: 8.6, 8: 6.4, 3: 5.0}[seed]); art.put(streak, 0xFFFFFF)
            for y in (4.6, 7.2, 9.4): b = art.oval(cx + .75 * (1 - y / 14), y, .16, .26); art.put(b & m & (t > .5) & (t < .9), 0xF2FBFF)
    slab = art.box(1, 1, 14, 3.2, .4); lump = slab | (art.y > 2) & (art.y < 3.2 + .55 * np.sin(art.x * 1.9)) & (art.x > 1.4) & (art.x < 13.6)
    art.tone(lump, tones, .62 - .22 * (art.y - 2) + .30 * np.clip(art.noise(.9, 17, 1.6), -.6, 1) - .2 * (art.x > 13)); low = lump & ~art.move(lump, 0, -1); art.put(lump & art.move(low, 0, 0), 0x8CC0E6)
    edge = art.rim(slab, 2 if big else 1) & ((art.y < 1 + 2 * line) | (art.x < 1 + 2 * line) | (art.x > 14 - 2 * line)); art.put(edge, 0x5C94C4)
    if big:
        art.put(edge & (art.y > 1 + line) & (art.x < 13.4), 0x84B8E0); art.put(art.box(1.7, 1.55, 12.6, 1.8), 0xFFFFFF); art.put(art.box(5.2, 1.55, 5.7, 1.8) | art.box(9.4, 1.55, 10.4, 1.8), 0xCAE6FA)
        for p, q in (((4.7, 1.9), (5.5, 3.0)), ((8.8, 1.9), (9.3, 2.8)), ((11.5, 2.0), (11.0, 2.9))): art.put(art.line([p, q]), 0x7CB2DC)
    return art


def flask(s):
    art = Art(s); big = s == 4; hide = ramp((0x452612, 0x5E3820, 0x7C4C2A, 0x9A6238, 0xB47A4A, 0xC89464, 0xE4BC8E), 10); line = 1 / s
    strap, along, side = art.stroke([(8.0, 4.1), (9.6, 3.4), (11.3, 3.9), (12.5, 5.6), (12.3, 7.5), (11.2, 8.6)], 1.15 if big else 1.1); art.put(strap, 0x3A2213); core = strap & (np.abs(side) < .5)
    art.put(core, 0x7C4C2A); art.put(strap & (side < -.05) & (side > -.5), 0xA06A40)
    if big: art.put(core & (np.abs(side) < .22) & (np.floor(along * 26) % 2 == 0), 0xE0C090)
    cork(art, 4.35, 1, 7.65, 3.1, 8)
    neck = art.box(3.95, 2.7, 8.05, 4.9, .4); art.tone(neck, hide, .62 - .12 * (art.x - 5.6)); art.put(art.rim(neck, 1), 0x3C2415)
    if big: art.put(art.box(4.2, 3.0, 7.0, 3.25), 0xE4BC8E); art.put(art.box(4.2, 3.75, 7.8, 4.0), 0x452612)
    body = art.oval(6.5, 9.5, 5.5); dx, dy = art.x - 6.5, art.y - 9.5; r = np.hypot(dx, dy)
    n, o, which = cells(art, 900 if big else 300, 21); own = np.random.default_rng(9).uniform(-1, 1, 900)[which]
    h = np.sqrt(np.clip(1 - (r / 5.9)**2, 0, 1)) * 3.6 - .30 * np.exp(-((r - 4.05) / .22)**2) + .22 * np.exp(-((r - 4.6) / .4)**2)
    art.tone(body, hide, .52 + .72 * art.relief(h) + .035 * own - .05 * (o - n < .12)); edge = art.border(body, 0x3C2415, None, 0x54321B)
    glow = np.hypot(dx + 1.9, dy + 2.2); art.put(body & (glow < .62), hide[8]) if not big else None
    if big:
        for i in range(34):   # a seam all around
            an = i / 34 * 2 * math.pi; x, y = 6.5 + 4.05 * math.cos(an), 9.5 + 4.05 * math.sin(an); u, v = -math.sin(an), math.cos(an)
            if i % 2 == 0: st = art.line([(x - .22 * u, y - .22 * v), (x + .22 * u, y + .22 * v)]); art.put(art.move(st, 1, 1) & body & ~edge, 0x452612); art.put(st, 0xE8CC9C if x + y < 17.5 else 0xC09A68)
        for i in range(8):   # a pressed flower of eight petals
            an = i * math.pi / 4; p = art.oval(6.5 + 1.45 * math.cos(an), 9.5 + 1.45 * math.sin(an), .95, .42, an); e = art.rim(p, 1); art.shade(e & (art.x * .5 + art.y * .7 < (6.5 + 1.45 * math.cos(an)) * .5 + (9.5 + 1.45 * math.sin(an)) * .7), .70); art.tint(e & (art.x * .5 + art.y * .7 >= (6.5 + 1.45 * math.cos(an)) * .5 + (9.5 + 1.45 * math.sin(an)) * .7), 0xF0CCA0, .34)
        p = art.oval(6.5, 9.5, .5); art.put(p, 0x5E3820); art.put(art.oval(6.4, 9.4, .3), 0xD8A878)
        for x, y, w in ((3.9, 6.6, .75),): art.put(art.oval(x, y, w, .3, -.8), 0xF0D2AC)
        art.put(art.oval(3.1, 8.0, .16, .3, .2), 0xE4BC8E)
    else:
        for i in range(12): an = i * math.pi / 6 + .2; art.put((art.px == int((6.5 + 3.9 * math.cos(an)) * s)) & (art.py == int((9.5 + 3.9 * math.sin(an)) * s)), 0xD8B484)
    return art


def fan(s):
    art = Art(s); big = s == 4; line = 1 / s; px, py = 8.0, 12.6; dx, dy = art.x - px, art.y - py; r = np.hypot(dx, dy); a = np.degrees(np.arctan2(dx, -dy)); half, n = 57, 14
    fold = (a + half) / (2 * half) * n; k = np.floor(fold).astype(int); f = fold - k; reach = 11.75 - 2.35 * (a / half)**2
    whole = (np.abs(a) <= half) & (r <= reach - .30 * np.abs(f - .5) * 2 * (1 if big else .6)) & (dy < .2)
    handle = art.box(6.85, 11.2, 9.15, 15, .5); paper = whole & (r > 3.9)
    sticks = whole & (r <= 4.2) & (r > .5)
    cream = ramp((0xC8A878, 0xDFC79A, 0xF4E2C0, 0xFFF1D2, 0xFFFBEE), 8)
    art.put(whole, 0x6B4A2B); art.tone(paper, cream, np.where(f < .5, .86, .52) - .16 * np.abs(a / half)**2 - .10 * (r < 4.8) + .05 * art.noise(.7, 5) + .04 * art.grain(5, .2) - (.10 if big else 0) * (f > .86))
    if big: art.put(paper & (f < line / r * 180 / math.pi / (2 * half / n) * .8) & (k > 0), 0xC8A878)
    # a twig of red flowers over the folds, and two painted bands
    red = art.none(); q = reach - r
    art.put(paper & (q > .95) & (q < (1.22 if big else 1.3)), 0xD8604A)
    if big: art.put(paper & (q > 1.45) & (q < 1.7), 0xE89A80); art.put(paper & (r < 4.75) & (r > 4.45), 0xD8604A)
    for an, rr, size in ((-40, 7.0, .95), (-17, 8.3, 1.15), (7, 6.6, 1.0), (27, 8.2, 1.1), (45, 6.7, .9)):
        x, y = px + rr * math.sin(math.radians(an)), py - rr * math.cos(math.radians(an))
        if big:
            for j in range(5):
                b = math.radians(j * 72 + an); m = art.oval(x + size * .56 * math.sin(b), y - size * .56 * math.cos(b), size * .40, size * .48, b); art.put(m & paper, np.where((f < .5)[m & paper][:, None], rgb(0xE06A52), rgb(0xB84430))); art.put(m & paper & art.oval(x + size * .7 * math.sin(b) - .1, y - size * .7 * math.cos(b) - .1, size * .16), 0xF4A48C)
            art.put(art.oval(x, y, size * .27), 0xF6C84A); art.put(art.oval(x + .08, y + .08, .12), 0xA8641C)
        else: stamp(art, [".r.", "ryr", ".r."], x, y, dict(r=0xD05440, y=0xF6C84A))
    if big:
        for an, rr in ((-30, 5.6), (-4, 9.6), (17, 5.7), (38, 9.3), (-50, 8.2), (52, 8.2), (-28, 9.7), (14, 9.5)):
            x, y = px + rr * math.sin(math.radians(an)), py - rr * math.cos(math.radians(an)); m = art.box(x - .25, y - .25, x + .25, y + .25); art.put(m & paper, 0xD8604A)
    g = (a + half) / (2 * half) * (9 if big else 5); g -= np.floor(g); art.tone(sticks, ramp((0x5E4226, 0x8A6240, 0xA67E48, 0xC8A068, 0xE6C890), 6), np.where(g < .35, .88, np.where(g < .75, .60, .36)) - .16 * (r < 2)); art.put(sticks & (g * r > (g.max() - .12) * r) & (r > 1.8), 0x4A3018) if big else None
    edge = art.rim(whole, 2 if big else 1); art.put(edge & ((r > 3.9) | (np.abs(a) > half - 8)), 0x6B4A2B)
    if big: art.put(edge & ~art.rim(whole, 1) & (r > reach - 1), 0x94704A)
    art.tone(handle, ramp((0x5E4226, 0x8A6240, 0xA67E48, 0xC8A068, 0xE6C890), 7), .58 - .42 * (art.x - 8) + .10 * art.noise(.3, 6, 5)); art.put(art.rim(handle, 1), 0x5A3C20); art.put(handle & (art.y > 14.25), 0x6B4A2B); art.put(handle & (art.y > 15 - line), 0x4A3018)
    if big: art.put(art.box(6.85, 13.0, 9.15, 13.5), 0xB84430); art.put(art.box(7.1, 13.0, 8.2, 13.25), 0xE88A74)
    art.put(art.oval(px, py - .3, .78 if big else .6), 0x4A3018); art.put(art.oval(px - .06, py - .36, .5 if big else .4), 0xD8A23E)
    if big: art.put(art.oval(px - .2, py - .5, .2), 0xFFF0B4)
    return art


# ---- effects -----------------------------------------------------------------------------------------------------

def warmed(s):
    art = Art(s, 18); big = s == 4
    flame = art.poly([(8.4, 1.6, 0), (9.0, 3.8), (10.4, 5.7), (11.7, 5.6), (12.5, 3.6, 0), (13.5, 5.8), (14.4, 8.4), (14.6, 11.2), (13.4, 14.2), (10.6, 15.9), (7.6, 15.9), (4.9, 14.5), (3.8, 11.6), (4.1, 9.0), (5.6, 7.1), (7.4, 4.8)], True)
    mid = art.poly([(8.3, 5.0, 0), (8.9, 7.0), (10.4, 8.0), (12.2, 6.6, 0), (12.9, 8.6), (13.2, 11.0), (12.2, 13.4), (10.0, 14.9), (8.0, 14.9), (5.8, 13.4), (5.0, 11.2), (5.6, 8.9), (7.2, 7.2)], True)
    inner = art.poly([(8.4, 8.0, 0), (9.3, 9.4), (10.8, 10.2), (11.2, 12.0), (10.2, 14.0), (8.9, 14.5), (7.4, 14.0), (6.5, 12.2), (6.9, 10.2)], True)
    heart = art.poly([(8.7, 10.4, 0), (9.6, 11.8), (9.5, 13.4), (8.8, 14.0), (8.0, 13.4), (7.8, 12.0)], True)
    art.tone(flame, ramp((0x9E2A14, 0xC23E1C, 0xE0552A, 0xF07A3C), 6), .62 - .05 * (art.x - 9) + .03 * (9 - art.y))
    if big: art.put(art.rim(flame, 1), 0x8E2412)
    art.put(art.grow(mid) & flame & ~mid, 0xEA6E28) if big else None
    art.tone(mid, ramp((0xE8761E, 0xF59A2E, 0xFFB848), 4), .62 - .05 * (art.x - 9)); art.put(art.grow(inner) & mid & ~inner, 0xFFC04A) if big else None
    art.tone(inner, ramp((0xFFC840, 0xFFD85A, 0xFFE98A), 3), .6 - .12 * (art.x - 9)); art.put(heart, 0xFFF8D8)
    if big:
        for p in ([(6.0, 9.2), (5.1, 10.8), (5.3, 12.6)], [(8.2, 3.6), (7.4, 5.6), (6.3, 7.2)], [(12.7, 5.2), (13.2, 7.0), (13.5, 8.8)]): art.put(art.stroke(p, .32, .2)[0] & flame, 0xFF9C5C)
        for x, y, r, c in ((5.4, 4.6, .3, 0xF59A2E), (10.9, 2.6, .26, 0xFFD85A), (14.6, 4.0, .22, 0xE0552A)): art.put(art.oval(x, y, r), c)
    return art


def refreshed(s):
    art = Art(s, 18); big = s == 4
    drop = art.poly([(8.5, 1.6, 0), (9.5, 4.2), (11.4, 7.2), (13.0, 10.0), (13.4, 12.6), (11.9, 14.9), (8.8, 15.95), (5.4, 15.2), (3.7, 12.8), (3.9, 10.0), (5.6, 7.1), (7.6, 4.0)], True)
    h = np.hypot((art.x - 8.5) / 5, (art.y - 11) / 5); tones = ramp((0x24609E, 0x3A8CCB, 0x58B8E8, 0x8AD4F6, 0xC8EEFF), 9)
    art.tone(drop, tones, .62 - .045 * (art.x - 8.5) - .05 * (art.y - 10.5) - .18 * np.clip(h * h - .55, 0, 1) + .16 * np.exp(-((art.x - 11)**2 + (art.y - 13.6)**2) / 1.6)); art.border(drop, 0x1B4A86, None, 0x27609F)
    art.put(drop & (art.deep(drop) * s > (3 if big else 1.5)) & (art.deep(drop) * s <= (5 if big else 2.5)) & (art.x < 8.2) & (art.y > 6.2) & (art.y < 12.4), 0xE8F8FF)
    if big: flake(art, (0xD8F2FF, 0xF0FBFF, 0xFFFFFF), s, 8.9, 11.0, .98)
    else: stamp(art, ["..w..", "w.w.w", ".www.", "wwwww", ".www.", "w.w.w", "..w.."], 9, 11.25, dict(w=0xF0FBFF))
    return art


# ---- cloth -------------------------------------------------------------------------------------------------------
# Clothes are two pictures: a grey one that the game dyes, and a trim that keeps its own colours.

STITCH = {4: ["LdDdLD", "LldlLD", "dLlLdD", "DdLdDD"], 2: ["LdLD", "lLlD", "d.dD"]}


def knit(art, u, v):
    """Rows of V stitches, 6 by 4 pixels or 4 by 3 in the middle size. Returns the light, the column and the row; u and v are places on the cloth in pixels."""
    tile = np.array([[dict(D=-.30, d=-.15, l=.08, L=.18).get(c, 0) for c in r] for r in STITCH[art.s]]) * (1 if art.s == 4 else .85); h, w = tile.shape
    k, r = np.floor(u / w).astype(int), np.floor(v / h).astype(int); return tile[np.floor(v - r * h).astype(int) % h, np.floor(u - k * w).astype(int) % w], k, r


def rib(art, u, wide):
    p = (u % wide) / wide; return np.where(p < .26, -.34, np.where(p < .52, .10, np.where(p < .78, .16, -.06)))


def weave(art, seed):
    """Linen: threads over and under, with a few thick ones."""
    rng = np.random.default_rng(seed); a, b = rng.uniform(-1, 1, art.w), rng.uniform(-1, 1, art.w); over = (art.px + art.py) % 2 == 0; k = .040 if art.s == 4 else .025
    return np.where(over, k, -k) + np.where(over, .050 * a[art.px], .050 * b[art.py]) * (1 if art.s == 4 else .5)


def crease(art, pts, width, depth):
    """A fold: dark in the valley, light on the ridge that faces the sun."""
    m, along, side = art.stroke(pts, width, width * .35); fade = np.sin(np.clip(along, 0, 1) * math.pi * .86 + .3)
    return np.where(m, np.where(np.abs(side) < .34, -1.0, np.where(side < 0, -.28, .55)) * depth * fade, 0)


def body(art, mask, base=.70, wide=1.7, amp=.62):
    return base + amp * art.round(mask, wide)


def fur(art, mask, tones, value, seed, flow, long=6.0, every=3.0, rough=.13, stray=2.2):
    """Tufts that overlap like tiles. flow gives the direction of the hair at a place; value is how light it is there. Hairs end at most stray pixels outside of the mask. Returns all that is covered."""
    s = art.s; f = s / 4; far = art.grow(mask, stray if s == 4 else 1); old_c, old_a = art.c.copy(), art.a.copy(); long, every = long * (f if s == 4 else .62), every * (1 if s == 4 else .62); rng = random.Random(seed); m = np.zeros((art.w, art.w), np.uint8); hair = []
    for j in range(int(art.w / every) + 1):
        for i in range(int(art.w / every) + 1):
            x, y = (i + rng.uniform(.1, .9) + .5 * (j % 2)) * every, (j + rng.uniform(.1, .9)) * every
            if 0 <= x < art.w and 0 <= y < art.w and mask[int(y), int(x)]:
                dx, dy = flow(x / s, y / s); q = math.hypot(dx, dy) or 1; turn = rng.uniform(-.45, .45); dx, dy = (dx * math.cos(turn) - dy * math.sin(turn)) / q, (dx * math.sin(turn) + dy * math.cos(turn)) / q
                hair.append((x * dx + y * dy, x, y, dx, dy, rng.uniform(.75, 1.25) * long, rng.uniform(-rough, rough)))
    art.tone(mask, tones, value - .18); cover = mask.copy(); n = len(tones)
    for _, x, y, dx, dy, l, odd in sorted(hair, reverse=True):
        v = value[min(art.w - 1, int(y)), min(art.w - 1, int(x))] + odd; nx, ny = -dy, dx; w = 1.5 * (1 if s == 4 else .6); bend = rng.uniform(-.8, .8) * f
        tip = (x + dx * l + nx * bend, y + dy * l + ny * bend); mid = (x + dx * l * .5, y + dy * l * .5)
        def lay(p, c, thick=0):
            p = [np.array(q) - .5 for q in p]
            b = np.zeros_like(m); cv2.polylines(b, [np.round(np.array(p)).astype(np.int32)], False, 1, 1) if len(p) < 3 else cv2.fillPoly(b, [np.round(np.array(p)).astype(np.int32)], 1)
            b = b > 0; art.c[b] = tones[min(n - 1, max(0, int(c * n)))]; cover[b] = True
        if s == 4:
            lay([(x + nx * w + 1, y + ny * w + 1), (tip[0] + 1, tip[1] + 1)], v - .24)
            lay([(x - nx * w, y - ny * w), (x + nx * w, y + ny * w), (mid[0] + nx * w * .8, mid[1] + ny * w * .8), tip, (mid[0] - nx * w * .8, mid[1] - ny * w * .8)], v)
            side = -1 if nx * LIGHT[0] + ny * LIGHT[1] < 0 else 1; lay([(x + nx * w * side, y + ny * w * side), tip], v + .16)
        else: lay([(x + 1, y + 1), (tip[0] + 1, tip[1] + 1)], v - .16); lay([(x, y), tip], v + .05)
    cover &= far; art.c[~far] = old_c[~far]; art.a = old_a | cover; return cover


def ragged(art, cover, color, inner):
    """The outline of something hairy."""
    art.put(art.rim(cover, 1), color)
    if art.s == 4: art.put(art.rim(cover, 2) & ~art.rim(cover, 1), inner, .55)


FUR = ramp((0x8C8272, 0xBFB5A4, 0xE6DED0, 0xFBF7EE, 0xFFFFFF), 9)
CREAM = ramp((0x9C8460, 0xC8AE88, 0xE4D2B4, 0xF2E6D0, 0xFFFAEE), 9)
EDGE, SOFT = 0x5C5C5C, 0x747474


def stitched(art, cells, x0, y0, tint=None):
    """Cross stitch. Every letter is one cross: two pixels wide in the big picture, one in the middle one. x0, y0 in units."""
    k = art.s // 2; colors = dict(r=(0xE04A42, 0xC22A2A, 0x98201F), k=(0x4A4340, 0x26201F, 0x14100F), y=(0xF4CC5A, 0xE0A82C, 0xB47E18))
    for j, row in enumerate(cells):
        for i, c in enumerate(row):
            if c in colors:
                x, y = round(x0 * art.s) + i * k, round(y0 * art.s) + j * k; light, mid, dark = colors[c]
                if not (0 <= x < art.w - k + 1 and 0 <= y < art.w - k + 1): continue
                if k == 2: art.c[y, x], art.c[y, x + 1], art.c[y + 1, x], art.c[y + 1, x + 1] = (rgb(q) for q in ((light, mid, mid, dark) if (i + j) % 2 else (mid, light, dark, mid)))
                else: art.c[y, x] = rgb(mid)
                art.a[y:y + k, x:x + k] = True


def mirror(half):
    return [r + r[::-1] for r in half]


def dressed(name, draw, *more):
    """Draws both pictures of one piece of clothing in both sizes; draw gets the grey one and the trim."""
    big, middle = [[Art(s), Art(s)] for s in (4, 2)]
    for grey, trim in (big, middle): draw(grey, trim, *more)
    for k, part in enumerate(('', '_trim')): keep(f'item/{name}{part}', big[k], middle[k])


# ---- warm clothes ------------------------------------------------------------------------------------------------

def dome(art, cx, half, count):
    """Columns that run together towards the crown, as on a knitted cap. half is the width at every height."""
    return np.arcsin(np.clip((art.x - cx) / np.maximum(half, .2), -.999, .999)) / math.pi * count


def warm_hat(g, t):
    s = g.s; big = s == 4
    cap = g.poly([(.9, 10.6, 0), (1.2, 7.9), (2.1, 5.5), (4.0, 3.7), (7.5, 2.8), (11.0, 3.7), (12.9, 5.5), (13.8, 7.9), (14.1, 10.6, 0)], True)
    half = 6.75 * np.sqrt(np.clip(1 - ((10.2 - g.y) / 7.6)**2, 0, 1)); u = dome(g, 7.5, half, 13 if big else 9); wide = 6 if big else 4
    st, col, row = knit(g, u * wide + .5 * wide, g.y * s); v = body(g, cap, .70, 3.4, .74) + st
    if big: v -= .22 * np.isin(row, (5, 9)) + .24 * ((row > 5) & (row < 9) & ((col + row) % 4 == 0) | (row > 5) & (row < 9) & ((col - row) % 4 == 0))
    else: v -= .15 * np.isin(row, (4, 6))
    g.tone(cap, GREY, v); g.border(cap, EDGE, None, SOFT)
    b = t.oval(7.5, 2.2, 2.2, 1.95)
    c = fur(t, b, FUR, .60 + .62 * t.round(t.oval(7.5, 2.1, 2.5), 2.4), 4, lambda x, y: (x - 7.5 + .01, y - 2.2), 3.6, 2.3, .13, 1.1); ragged(t, c, 0x8C8272, 0xBFB5A4)
    flaps = t.box(1.1, 11, 4.4, 15.2, 1.3) | t.box(10.6, 11, 13.9, 15.2, 1.3); c = fur(t, flaps, FUR, .54 + .5 * t.round(flaps, 1.2) - .24 * np.clip((13.4 - t.y) / 1.2, 0, 1), 5, lambda x, y: (.15 if x < 7 else -.15, 1), 4.5, 2.8); ragged(t, c, 0x7E7464, 0xA89E8C)
    brim = t.box(.75, 9.15, 14.25, 12.3, 1.45); c = fur(t, brim, FUR, .58 + .62 * t.round(brim, 1.7), 6, lambda x, y: ((x - 7.5) * .05, 1), 4.2, 2.7); ragged(t, c, 0x8C8272, 0xBFB5A4)


def scarf(g, t):
    s = g.s; big = s == 4
    def band(pts, width, dark=0.0, end=None, hide=None):
        m, along, side = g.stroke(pts, width, end); p = g.curve(pts, False); length = np.hypot(*(p[1:] - p[:-1]).T).sum() * s
        if hide is not None: m &= hide
        ribs = side * width / 2 * s / (3.6 if big else 2.6) + 20.5; k = np.floor(ribs); f = ribs - k; run = along * length / (3.0 if big else 2.4) + .5 * (k % 2) + (f - .5) * .6
        v = .74 - .20 * side - .34 * np.clip(np.abs(side) - .55, 0, 1) + dark + np.where(f < .28, -.36, np.where(f < .62, .12, 0)) - .11 * (run % 1 < .34) * (f >= .28)
        q = (along * length / s + .4) % 3.4; v -= .22 * ((q > 1.0) & (q < 1.55) | (q > 2.1) & (q < 2.65)) if big else .20 * ((q > 1.4) & (q < 2.0))
        g.tone(m, GREY, v); g.border(m, EDGE, None, SOFT)
    band([(3.0, 5.2), (3.2, 3.6), (5.2, 2.45), (7.6, 2.5), (9.9, 3.4), (10.6, 5.0)], 2.7, -.13)
    band([(8.4, 7.0), (7.9, 9.0), (8.6, 11.2), (9.4, 12.8), (9.5, 14.5)], 4.3, 0, 5.2, g.y < 14.35)
    for i in range(10 if big else 6):   # tassels
        x = 7.1 + i * .54 if big else 7.25 + i * .9; m = g.stroke([(x, 13.9), (x + .12 * math.sin(i * 2.2), 14.9), (x + .25 * math.sin(i * 1.7), 15.85)], .56 if big else .6, .36)[0]; g.put(m, (0xCACACA, 0xA8A8A8, 0xE2E2E2)[i % 3]); g.put(g.rim(m, 1) & (g.x > x + .05), 0x6E6E6E)
    if big: g.put(g.box(6.95, 14.1, 12.1, 14.6) & g.a, 0x7C7C7C); g.put(g.box(6.95, 14.1, 12.1, 14.35) & g.a, 0xA8A8A8)
    band([(1.95, 4.6), (2.9, 6.5), (5.2, 7.6), (7.8, 7.7), (10.2, 6.5), (11.3, 4.4)], 3.1)
    band([(7.0, 6.1), (8.2, 7.6), (8.9, 9.3)], 3.4, .05, 3.0)
    for p, w, d in (([(7.4, 9.4), (7.9, 11.0), (8.8, 12.8)], .9, .3), ([(3.2, 6.1), (5.0, 7.0), (6.4, 7.2)], .7, .28)): g.shade(g.stroke(p, w, w * .3)[0] & ~g.rim(g.a, 3 if big else 1), .88)


def mittens(g, t):
    s = g.s; big = s == 4
    right = g.poly([(10.4, 12, 0), (10.1, 8.6), (10.2, 6.2), (11.1, 4.2), (13.0, 3.05), (14.9, 3.9), (15.85, 6.0), (15.8, 8.6), (15.4, 12, 0)], True)
    left = g.poly([(2.9, 12, 0), (2.7, 10.3), (1.2, 9.2), (.2, 7.7), (.3, 5.9), (1.5, 5.1), (2.8, 5.7), (3.9, 7.0), (4.1, 4.6), (4.9, 2.2), (6.8, 1.05), (8.8, 1.9), (9.85, 4.2), (9.95, 7.4), (9.6, 9.8), (9.3, 12, 0)], True)
    for m, cx, dark, seed in ((right, 13.0, -.09, 1), (left, 7.0, 0, 2)):
        st, col, row = knit(g, (g.x - cx) * s + 60 + (3 if big else 2), g.y * s + 12); v = body(g, m, .72 + dark, 2.0, .70) + st
        if big:
            col -= 10; v -= .30 * np.isin(row, (10, 12)) * (col % 2 == 0) + .20 * (row == 11)   # a band of darker stitches above the cuff
        else: v -= .30 * ((g.py == 19) & (g.px % 2 == 0))
        if seed == 2: v += crease(g, [(3.9, 7.0), (4.1, 8.4), (3.6, 10.0)], 1.0, .30)
        g.tone(m, GREY, v); g.border(m, EDGE, None, SOFT)
    for x0, x1, seed in ((10.3, 15.75, 8), (2.35, 9.9, 9)):
        m = t.box(x0, 11.1, x1, 15.3, 1.4); c = fur(t, m, FUR, .56 + .62 * t.round(m, 1.8), seed, lambda x, y: ((x - (x0 + x1) / 2) * .08, 1), 4.6, 2.8); ragged(t, c, 0x8C8272, 0xBFB5A4)


def felt_boots(g, t):
    s = g.s; big = s == 4
    for x, seed in ((7, 1), (0, 2)):
        m = g.poly([(2.05 + x, 3, 0), (2.0 + x, 6), (2.05 + x, 9), (1.9 + x, 12), (1.9 + x, 14.1), (2.4 + x, 14.95), (5 + x, 14.95), (8.0 + x, 14.95), (8.98 + x, 14.2), (8.85 + x, 12.4), (7.8 + x, 11.0), (6.85 + x, 9.9), (6.7 + x, 7), (6.8 + x, 3, 0)], True) & (g.x < 15.97)
        v = body(g, m, .74, 2.6, .95) - .05 * (g.x - 4.4 - x) + .07 * g.noise(.9, seed) + .06 * g.grain(seed, .35) + .05 * g.noise(.35, seed + 5)
        v += crease(g, [(6.7 + x, 9.0), (5.3 + x, 9.9), (3.7 + x, 10.0)], 1.1, .24) + crease(g, [(7.3 + x, 10.8), (6.0 + x, 11.6), (4.6 + x, 11.6)], 1.0, .20) + crease(g, [(6.6 + x, 6.6), (5.4 + x, 7.2), (4.4 + x, 7.1)], .8, .14)
        g.tone(m, GREY, v); edge = g.border(m, EDGE, None, SOFT); inside = m & ~edge
        sole = m & (g.y > 13.95); g.put(sole, 0x808080); g.put(sole & (g.y < 14.2 if big else False), 0xA6A6A6); g.put(m & (g.y > 14.7), EDGE); g.put(g.rim(m, 1) & (g.y > 13.9), 0x4E4E4E)
        if big:
            for i in range(9): g.put(g.box(2.7 + x + i * .72, 13.45, 3.05 + x + i * .72, 13.7) & inside, 0xF4F4F4); g.put(g.box(2.7 + x + i * .72, 13.7, 3.05 + x + i * .72, 13.95) & inside, 0x9A9A9A)
            for i in range(9): g.put(g.box(3.0 + x, 5.5 + i * .78, 3.25 + x, 5.9 + i * .78) & inside, 0x9E9E9E)
        else: g.put((g.py == 27) & (g.px % 2 == 0) & inside, 0xF4F4F4)
    for x, seed in ((7, 3), (0, 4)):
        m = t.box(1.35 + x, 1.35, 7.35 + x, 4.8, 1.3); c = fur(t, m, FUR, .56 + .62 * t.round(m, 1.6), seed + 20, lambda q, y: ((q - 4.4 - x) * .10, 1), 4.2, 2.7); ragged(t, c, 0x8C8272, 0xBFB5A4)


# ---- light clothes -----------------------------------------------------------------------------------------------

CROWN = [(3.3, 8.2, 0), (3.5, 5.2), (4.3, 3.1), (6.0, 2.2), (8, 2.02), (10.0, 2.2), (11.7, 3.1), (12.5, 5.2), (12.7, 8.2, 0), (11.4, 9.4), (8, 9.85), (4.6, 9.4)]


def straw_hat(g, t):
    s = g.s; big = s == 4; dx, dy = (g.x - 8) / 7.95, (g.y - 10.7) / 3.25; r = np.hypot(dx, dy); a = np.arctan2(dy, dx); wave = .018 * np.sin(a * 23) + .014 * np.sin(a * 37 + 1)
    brim = r < 1 + wave * big; rings = r * (8.0 if big else 4.2); k = np.floor(rings); f = rings - k; twist = (a * (4 + k * 3.1) * (1.35 if big else .7) + k * .5 + (f - .5) * 1.1) % 1
    v = .74 - .20 * dx - .10 * dy + np.where(f < .22, -.34, 0) + np.where(twist < .22, -.22, np.where(twist < .55, .14, 0)) - .10 * np.clip(r - .85, 0, 1) * 4 * (dy > 0)
    g.tone(brim, GREY, v); g.shade(brim & (np.hypot((g.x - 8.5) / 5.3, (g.y - 10.0) / 1.75) < 1), .82); g.border(brim, EDGE, 2 if big else 1, 0x8A8A8A)
    crown = g.poly(CROWN, True)
    bow = (np.clip(1 - ((g.x - 8) / 5)**2, 0, 1))**.5; rows = (g.y - bow * .9) * (1.65 if big else 1.0); k = np.floor(rows); f = rows - k; u = np.arcsin(np.clip((g.x - 8) / 4.9, -1, 1)) * (5.2 if big else 3.0); twist = (u + k * .5 + np.where(k % 2 == 0, f - .5, .5 - f) * 1.0) % 1
    v = body(g, crown, .73, 3.0, .66) + np.where(f < .20, -.34, 0) + np.where(twist < .22, -.18, np.where(twist < .55, .10, 0)); g.tone(crown, GREY, v); g.border(crown, EDGE, 2 if big else 1, 0x8A8A8A)
    if big:   # ends of straw that stick out
        for p, q in (((.9, 12.2), (.6, 12.5)), ((3.1, 13.2), (2.9, 13.6)), ((12.7, 13.3), (13.1, 13.6)), ((15.1, 11.9), (15.5, 12.2)), ((14.6, 8.8), (15.0, 8.5)), ((9.9, 2.5), (10.3, 1.9))): m = g.line([p, q]); g.put(m & ~g.a, 0x9A9A9A)
    ribbon = t.poly(CROWN, True)
    ribbon &= (t.y > 6.55 + .95 * np.clip(1 - ((t.x - 8) / 4.8)**2, 0, 1)**.5)
    dx = (t.x - 8) / 4.8; t.tone(ribbon, ramp((0x6E1418, 0x961C20, 0xC22A2A, 0xDC4A40, 0xF08070), 8), .60 - .30 * dx - .5 * np.clip(np.abs(dx) - .72, 0, 1) + (.06 * np.where(t.px % 2 == 0, 1, -1) if big else 0) + .22 * np.exp(-((dx + .42) / .13)**2))
    e = ribbon & ~t.move(ribbon, 0, -1); t.put(e, 0x6E1418); t.put(ribbon & ~t.move(ribbon, 0, 1), 0xE8685A if big else 0xD04038)
    t.put(ribbon & (np.abs(t.x - 8) > 4.25), 0x26201F)
    if big:   # crosses along the band, and a small bow
        top = 6.55 + .95 * np.clip(1 - ((t.x - 8) / 4.8)**2, 0, 1)**.5
        for x in range(16, 50, 4):
            y = int((top[0, x] + 1.05) * 4)
            for i, j in ((0, 0), (1, 1), (1, -1), (-1, 1), (-1, -1)):
                if ribbon[min(63, y + j), x + i]: t.put((t.px == x + i) & (t.py == y + j), 0xFFE9C8 if (x // 4) % 2 else 0x26201F)
        for pts in ([(12.1, 8.3), (13.3, 7.3), (13.5, 8.6)], [(12.1, 8.5), (12.5, 9.9), (13.2, 10.9)], [(12.0, 8.5), (11.6, 9.8), (11.7, 11.0)]): m, al, sd = t.stroke(pts, .95, .8); t.put(m, 0xC22A2A); t.put(m & (sd > .25), 0x8E1C20); t.put(m & (sd < -.5), 0xE8685A)
        t.put(t.oval(12.1, 8.4, .55), 0x7E181C); t.put(t.oval(12.0, 8.3, .35), 0xDC4A40)


PLACKET = ["r...k", "k..kr", "r.krk", "kkr.r", "r.krk", "k..kr", "r...k", "kr..r"]
CUFF, HEM = ["kkkkkkk", "r.rkr.r", "krk.krk", "r.rkr.r", "kkkkkkk"], ["kkkkkkkkkkkkkk", "r..r..rr..r..r", ".rkr.rkkr.rkr.", "r..r..rr..r..r", "kkkkkkkkkkkkkk"]


def linen_shirt(g, t):
    s = g.s; big = s == 4; line = 1 / s
    def shirt(a):
        sl = a.poly([(4.6, 1.35), (3.0, 2.2), (1.2, 3.5), (.25, 5.0), (.15, 7.5), (.75, 9.85, 0), (4.6, 9.85, 0), (5.0, 6)], True); sr = sl[:, ::-1]
        tr = a.poly([(4.5, 1.2), (6.0, 1.6), (8, 2.0), (10.0, 1.6), (11.5, 1.2), (12.1, 2.6), (11.8, 5.5), (11.85, 9), (12.15, 13), (12.1, 15.95, 0), (3.9, 15.95, 0), (3.85, 13), (4.15, 9), (4.2, 5.5), (3.9, 2.6)], True)
        return sl, sr, tr
    sl, sr, tr = shirt(g); w = weave(g, 3)
    for m, k in ((sl, 1), (sr, -1)):
        at = lambda p: [(x if k > 0 else 16 - x, y) for x, y in p]
        v = body(g, m, .77 if k > 0 else .71, 1.9, .60) + w + k * (crease(g, at([(4.2, 3.6), (3.0, 5.2), (2.6, 7.4)])[::k], 1.0, .20) + crease(g, at([(1.5, 4.4), (1.3, 6.0), (1.7, 7.4)])[::k], .8, .16)) + .03 * g.noise(1.4, 5)
        g.tone(m, GREY, v); g.border(m, EDGE, None, SOFT)
    v = body(g, tr, .77, 2.2, .52) + w + .04 * g.noise(1.6, 6) - .05 * (g.x - 8) / 4
    for p, d in (([(5.0, 9.0), (5.3, 11.0), (5.0, 13.0)], .24), ([(10.9, 8.4), (10.6, 10.6), (11.2, 12.8)], .24), ([(4.6, 5.0), (5.2, 6.4), (5.2, 8.2)], .18), ([(11.5, 4.8), (10.9, 6.2), (10.9, 7.6)], .18)): v += crease(g, p, .95, d)
    g.tone(tr, GREY, v); g.border(tr, EDGE, None, SOFT); g.put(tr & (g.y > 15 - line) & (g.y < 15.3) & ~g.rim(tr, 2), 0xB0B0B0)
    # the collar stands up around a dark opening
    back = g.oval(8, 1.9, 2.75, 1.05); g.put(back, 0x7A7A7A); g.put(back & ~g.oval(8, 2.2, 2.45, .95), 0xC2C2C2); g.put(g.rim(back, 2 if big else 1) & (g.y < 1.9), EDGE)
    _, _, tt = shirt(t); x0 = 5.5
    rows = mirror([PLACKET[i % 8] for i in range(18)]); rows = [r if i > 5 else r[:4] + 'kk' + r[6:] for i, r in enumerate(rows)]; stitched(t, rows, x0, 3.25)
    col = t.oval(8, 1.9, 3.05, 1.75) & ~t.oval(8, 1.35, 2.5, 1.25) & (t.y > 1.5); cell = ((t.px // (s // 2)) + (t.py // (s // 2))); t.put(col, 0xC22A2A); t.put(col & (cell % 2 == 0), 0x26201F); t.put(col & (cell % 4 == 1), 0xE04A42) if big else None
    if big:
        for x in (7.35, 8.65):   # cords with tassels
            m = t.line([(8, 3.9), (x, 5.2), (x, 6.4)]); t.put(t.move(m, 1, 0) & ~m, 0x5E1214); t.put(m, 0xF4EAD8); t.put(t.box(x - .25, 6.4, x + .3, 7.3), 0xE04A42); t.put(t.box(x - .25, 6.4, x + .3, 6.65), 0x26201F); t.put(t.box(x + .05, 6.65, x + .3, 7.3), 0x98201F)
    stitched(t, [r if big else r[:6] for r in CUFF], .95 if big else 1.0, 6.95); stitched(t, [r if big else r[5::-1] for r in CUFF], 11.55 if big else 12.0, 6.95)
    stitched(t, HEM, 4.5, 12.5)


def sandals(g, t):
    s = g.s; big = s == 4
    for k in (0, 1):
        at = lambda p: [((x * 1.07 - .05 if not k else 16.05 - x * 1.07), *q) for x, *q in p]
        sole = g.poly(at([(3.1, 1.05), (4.4, 1.05), (5.4, 1.5), (6.05, 2.8), (6.35, 4.6), (6.1, 6.6), (5.7, 8.6), (5.7, 10.6), (5.72, 12.8), (5.2, 14.5), (4.0, 15.0), (2.6, 14.6), (1.9, 13.0), (1.95, 11), (1.6, 8.8), (1.0, 6.4), (.95, 4.0), (1.5, 2.1)]), True); foot = g.deep(sole) > .75
        cx = 4.0 if not k else 12.0; v = .80 + .05 * g.noise(1.1, 3 + k) + .05 * g.grain(4 + k, .25) - .06 * (g.x - cx) - .22 * np.exp(-(((g.x - cx) / 1.3)**2 + ((g.y - 4.4) / 1.6)**2)) - .20 * np.exp(-(((g.x - cx) / 1.0)**2 + ((g.y - 12.5) / 1.2)**2)) - .10 * np.exp(-(((g.x - cx) / .9)**2 + ((g.y - 8.4) / 1.4)**2))
        g.tone(sole, GREY, v); g.border(sole, EDGE, None, SOFT); side = sole & g.move(g.rim(sole, 3 if big else 1), 0, -1) & (g.y > 13); g.put(side, 0x6E6E6E)
        if big:
            lane = foot & ~(g.deep(sole) > 1.01); an = np.arctan2(g.y - 8, (g.x - cx) * 2.6); g.put(lane, 0xB8B8B8); g.put(lane & (np.floor(an * 11) % 2 == 0), 0xFFFFFF)
        def strap(pts, w, seed):
            m, along, sd = g.stroke(at(pts), w); m &= g.grow(sole, 1) if big else sole; up = sd * (1 if not k else -1); g.shade(g.move(m, 1 if big else 0, 2 if big else 1) & sole & ~m, .72)
            g.tone(m, ramp((0x6A6A6A, 0x808080, 0x9A9A9A, 0xB4B4B4, 0xD0D0D0), 6), .68 - .22 * sd * np.sign(pts[-1][0] - pts[0][0]) * (1 if not k else -1) + .06 * g.noise(.5, seed)); g.put(g.rim(m, 1), 0x565656)
            if big: g.put(m & ~g.rim(m, 1) & (np.abs(np.abs(sd) - .5) < .13) & (np.floor(along * 9) % 2 == 0), 0xD8D8D8)
        strap([(3.7, 4.5), (3.75, 6.8), (3.8, 9.6)], 1.15 if big else 1, 1); strap([(1.1, 4.95), (3.6, 4.15), (6.2, 4.95)], 2.1, 2); strap([(1.6, 9.55), (3.8, 10.05), (5.85, 9.55)], 1.6, 4)
        if big:   # a star cut into the wide strap
            b = (3.9, 4.2) if not k else (12.1, 4.2); stamp(g, ["..d..", ".dld.", "dl.ld", ".dld.", "..d.."], *b, dict(d=0x565656, l=0xD8D8D8))
        if big:
            x = 2.35 if not k else 13.65; f = g.box(x - .55, 9.15, x + .55, 10.6, .2); g.put(f, 0x565656); h = g.box(x - .32, 9.4, x + .32, 10.35); g.put(h, 0xE8E8E8); g.put(g.box(x - .07, 9.65, x + .32, 10.1), 0x747474)


# ---- worn under the armour ---------------------------------------------------------------------------------------

def suit(a):
    sleeve = a.poly([(4.9, 1.4), (3.0, 1.95), (1.6, 2.7), (1.05, 4.2), (1.02, 7.98, 0), (4.95, 7.98, 0), (5.3, 5)], True)
    torso = a.poly([(4.6, 1.05), (8, 1.5), (11.4, 1.05), (12.1, 2.4), (11.9, 5), (11.85, 8), (11.98, 10), (11.98, 15.97, 0), (4.02, 15.97, 0), (4.02, 10), (4.15, 8), (4.1, 5), (3.9, 2.4)], True)
    collar = a.oval(8, 1.55, 3.75, 1.75) & ~a.oval(8, 1.15, 2.95, 1.05) & (a.y > 1.15); hole = a.oval(8, 1.45, 3.0, .85)
    gap = a.box(7.5, 10, 8.5, 16) | a.poly([(8, 9.2), (8.5, 10.4), (7.5, 10.4)])
    cuffs = (a.box(1.02, 6.75, 4.95, 7.98, .3), a.box(11.05, 6.75, 14.98, 7.98, .3)); ankles = (a.box(4.02, 13.95, 7.6, 15.4, .3), a.box(8.4, 13.95, 11.98, 15.4, .3))
    return sleeve, sleeve[:, ::-1], torso, collar, hole, gap, cuffs, ankles


def hem(t, m):
    """The outline of a collar or a cuff; in the middle size only its lower edge, or nothing else would be left."""
    return t.rim(m, 1) if t.s == 4 else m & ~t.move(m, 0, -1)


def undersuit(g, t, kind):
    s = g.s; big = s == 4; line = 1 / s; sl, sr, torso, collar, hole, gap, cuffs, ankles = suit(g); legs = torso & (g.y > 9.5)
    def stuff(m, cx, seed):
        u, v = (g.x - cx) * s + 64, g.y * s
        if kind == 'wool': return knit(g, u + (3 if big else 2) - (2 if cx == 5.8 and not big else 0), v)[0]
        if kind == 'linen': return weave(g, seed) * 1.3
        if kind == 'ice':   # quilted, every diamond a pillow
            q = 10 if big else 6; a_, b_ = (u + v + 3) % q, (u - v + 3) % q; e = np.minimum(np.minimum(a_, q - 1 - a_), np.minimum(b_, q - 1 - b_)); return np.where(e < 1, -.30, 0) + .20 * ((a_ < q * .45) & (b_ > q * .0)) - .10 * (a_ > q * .75)
        if kind == 'all_season':   # padded rolls with a seam between them
            q = 8 if big else 4; p = (v + (2 if big else 0) + .012 * (g.x - 8)**2 * s * (m is torso)) % q; return np.where(p < 1, -.42, np.where(p < q * .45, .12, np.where(p > q * .8, -.12, 0)))
        return 0 * u
    whole = sl | sr | torso
    if kind == 'fur':
        for m, cx, seed in ((sl, 3, 1), (sr, 13, 2), (torso & ~gap, 8, 3)):
            inner = m & (g.deep(whole if cx == 8 else m) * s > 1.5); v = (body(g, m, .74 if cx != 13 else .68, 1.8, .60) if cx != 8 else np.where(g.y > 10.2, body(g, m, .74, 1.3, .5), body(g, torso, .74, 1.8, .6))) + .10 * g.noise(1.3, seed)
            g.tone(m, GREY, v - .1); fur(g, inner, GREY, v, seed, lambda x, y: ((x - cx) * .12, 1), 7.0, 3.3, .22, 0)
            edge = torso if cx == 8 else m; g.put(g.rim(edge, 3 if big else 1), SOFT if big else EDGE); g.put(g.rim(edge, 2), EDGE) if big else None; g.put(g.rim(m, 1) & (cx == 8) & (g.y > 10), SOFT) if big else None
        g.a &= whole
    else:
        for m, cx, seed, base in ((sl, 3, 1, .76), (sr, 13, 2, .70), (torso, 8, 3, .76)):
            v = body(g, m, base, 1.8, .62) + stuff(m, cx, seed)
            if cx == 8:
                v = np.where(g.y > 10.2, np.where(g.x < 8, body(g, m & ~gap & (g.x < 8), base, 1.5, .6), body(g, m & ~gap & (g.x > 8), base - .05, 1.5, .6)) + stuff(m, 5.8, 3), v)
                if kind != 'ice': v += crease(g, [(4.9, 9.0), (6.2, 9.8), (7.3, 10.2)], .9, .20) + crease(g, [(11.1, 8.9), (9.8, 9.8), (8.7, 10.2)][::-1], .9, -.20)
            elif kind != 'ice': v += crease(g, [(cx + 1.2, 3.6), (cx + .2, 4.6), (cx - .6, 4.9)] if cx < 8 else [(cx - 1.2, 3.6), (cx - .2, 4.6), (cx + .6, 4.9)], .9, .18)
            g.tone(m, GREY, v); g.border(m, EDGE, None, SOFT)
    g.put(gap, EDGE); g.put(gap & (g.x > 7.5 + line * 1.5) & (g.x < 8.5 - line * 1.5) & (g.y > 10.6), 0x4C4C4C) if big else None
    g.put(g.rim(torso, 2 if big else 1) & (g.y > 15), EDGE); g.put(hole, 0x4C4C4C); g.put(hole & (g.y < 1.1 + line), EDGE)
    if kind == 'all_season' and big: g.put(g.box(7.75, 3, 8.25, 9.4), 0x8E8E8E); g.put(g.box(7.75, 3, 8.0, 9.4) & (g.py % 2 == 0), 0xD2D2D2)
    # what keeps its own colour
    ends = list(cuffs) + list(ankles); sl, sr, torso, collar, hole, gap, cuffs, ankles = suit(t); u = t.x * s
    if kind == 'wool':
        tones = ramp((0x8E7A5E, 0xBCA98C, 0xE6DCCA, 0xF4EEE2, 0xFFFDF8), 9); wide = 4 if big else 2
        for m in ends + [collar]: t.tone(m, tones, .66 + .5 * t.round(m, .9) + rib(t, u, wide) * (.9 if big else .6)); t.put(hem(t, m), 0x8E7A5E)
        strip = t.box(7.05, 3.2, 8.95, 9.1); t.put(strip & ((t.x < 7.05 + line) | (t.x > 8.95 - line)) & (t.py % 2 == 0), 0xA08C6E) if big else None
        for y in (4.4, 6.4, 8.4): button(t, 8, y, 0x7A4A2A)
    elif kind == 'fur':
        for i, m in enumerate(ends + [t.oval(8, 1.9, 4.3, 1.6) & ~t.oval(8, .95, 2.75, .95) & (t.y > .9)]):
            cx = t.x[m].mean(); c = fur(t, m & (t.deep(m) * s > (1 if i < 4 else 0)), CREAM, .60 + .5 * t.round(m, 1.0), 30 + i, (lambda x, y: ((x - cx) * .2, 1)) if i < 4 else (lambda x, y: ((x - 8) * .28, 1)), 4.0 if i == 4 else 2.6, 2.6); c &= t.y < 15.6; t.a &= t.y < 15.6; ragged(t, c, 0x9C8460, 0xC8AE88)
        for y in (4.9, 7.0, 9.0):   # toggles of horn on loops
            if big: t.put(t.line([(6.9, y + .25), (9.1, y - .15)]), 0x5A3A22); t.put(t.line([(6.9, y - .05), (9.1, y + .15)]), 0x5A3A22)
            m = t.stroke([(7.5, y - .35), (8.5, y + .35)], .75)[0]; t.put(t.grow(m), 0x5A3A22) if big else None; t.put(m, 0xE4D2B4); t.put(m & ~t.move(m, 0, 1), 0xFFFAEE)
    elif kind == 'linen':
        tones = ramp((0x8C7E60, 0xB0A282, 0xC9BB9C, 0xDED2B8, 0xF0E8D4), 8)
        for m in ends + [collar]: t.tone(m, tones, .56 + .5 * t.round(m, .9) + weave(t, 8) * 1.4); t.put(hem(t, m), 0x8C7E60)
        for m in ends:   # a row of crosses
            ys, xs = np.nonzero(m); k = s // 2; stitched(t, ["r.k.r"], (xs.min() + (np.ptp(xs) + 1 - 5 * k) // 2) / s, ((ys.min() + ys.max() + 1) // 2 - (1 if big else 0)) / s)
        cell = t.px // (s // 2) + t.py // (s // 2); inner = collar & ~hem(t, collar); t.put(inner & (cell % 2 == 0), 0xB8323A); t.put(inner & (cell % 4 == 1), 0x2A2622)
        stitched(t, mirror(["k.r", "rk.", ".rk", "r.r", ".kr", "..k"]) if big else mirror(["kr", ".k"]), 8 - (1.5 if big else 1), 3.35)
        if big:
            for a_, b_ in (((7.0, 6.4), (9.0, 7.3)), ((9.0, 6.4), (7.0, 7.3)), ((7.0, 7.7), (9.0, 8.6)), ((9.0, 7.7), (7.0, 8.6))): m = t.line([a_, b_]); t.put(t.move(m, 0, 1), 0x8C7E60); t.put(m, 0xE6DAC0)
            for x, y in ((6.9, 6.4), (9.0, 6.4), (6.9, 7.7), (9.0, 7.7), (6.9, 8.7), (9.0, 8.7)): t.put(t.box(x - .25, y - .25, x + .25, y + .25), 0x8C7E60); t.put(t.box(x - .25, y - .25, x, y), 0xF0E8D4)
        else:
            for x, y in ((7, 5), (8, 6), (7, 7), (8, 8)): t.put(t.box(x, y, x + 1, y + .5), 0xC9BB9C); t.put(t.box(x, y + .5, x + 1, y + 1), 0x9C8E70)
    elif kind == 'ice':
        tones = ramp((0x4A94CC, 0x7CC0EA, 0xAEDCF6, 0xE2F6FF, 0xFFFFFF), 8)
        for m in ends + [collar]:
            edge = hem(t, m); shard = np.abs(((t.x * 1.6 + t.y * .7) % 1) - .5) * 2; t.tone(m, tones, .30 + .62 * shard * (t.y - t.y[m].min()) / np.ptp(t.y[m]) + .15); t.put(edge, 0x4A94CC)
            if big: t.put(m & ~edge & (t.py == t.py[m].min() + 1), 0xF2FCFF)
        if big: flake(t, (0x5AA6DC, 0x8CCBF0, 0xFFFFFF), s, 8, 6.0, .82)
        else: stamp(t, ["..b..", "w.b.w", ".wbw.", "bbwbb", ".wbw.", "w.b.w", "..b.."], 8, 6, dict(w=0xF2FCFF, b=0x5AA6DC))
        for x, y, k in ((6.2, 9.3, .8), (9.9, 8.7, .9), (5.5, 11.9, .9), (10.4, 12.6, .8), (2.6, 4.6, .8), (13.2, 5.4, .8), (5.3, 3.9, .6), (10.7, 4.0, .6)):   # crystals
            m = t.poly([(x, y - .85 * k), (x + .5 * k, y), (x, y + .85 * k), (x - .5 * k, y)]); t.put(m, 0x7CC0EA); t.put(m & (t.x < x), 0xF2FCFF); t.put(m & (t.x >= x) & (t.y < y), 0xBCE4FA)
    else:
        warm, gold, cold = (ramp(c, 7) for c in ((0x9A5A14, 0xD8862A, 0xF0A03C, 0xFFD08A), (0x9A8038, 0xC8AE5A, 0xE8D48A, 0xFFF4C4), (0x1E6E9E, 0x3A98CC, 0x58B8E8, 0xB0E4FF)))
        for m in ends + [collar]:
            v = .60 + .5 * t.round(m, .9) + rib(t, u, 4 if big else 2) * .55
            if m is collar: t.tone(m & (t.x < 6.67), warm, v); t.tone(m & (t.x >= 6.67) & (t.x < 9.33), gold, v); t.tone(m & (t.x >= 9.33), cold, v); e = hem(t, m); t.put(e & (t.x < 6.67), 0x7E4A12); t.put(e & (t.x >= 6.67) & (t.x < 9.33), 0x7E6828); t.put(e & (t.x >= 9.33), 0x1A5A84)
            else: t.tone(m, gold, v); t.put(hem(t, m), 0x7E6828)
        for y in (4.55, 6.55):   # clasps
            if not big: stamp(t, ["llmk", "kkkk"], 8, y + .2, dict(l=0xFFF4C4, m=0xE8D48A, k=0xA08838)); continue
            m = t.box(6.95, y - .6, 9.05, y + .6, .3); t.put(m, 0x7E6828); m = t.box(6.95 + line, y - .6 + line, 9.05 - line, y + .6 - line); t.put(m, 0xE8D48A); t.put(m & (t.x > 8), 0xC8AE5A); t.put(m & (t.y < y - .6 + 2 * line), 0xFFF4C4) if big else None; t.put(t.box(7.8, y - .25, 8.2, y + .25), 0x5E4C18) if big else None
        for x, tones, dark in ((5.5, warm, 0x7E4A12), (10.5, cold, 0x1A5A84)):   # a warm patch over the heart of one side, a cold one on the other
            m = t.box(x - .78, 4.7, x + .78, 7.3, .35) if big else t.box(x - .5, 4.9, x + .5, 7.1); t.tone(m, tones, .62 - .12 * (t.x - x) - .10 * (t.y - 6)); t.put(t.rim(m, 1) if big else m & ~t.move(m, 0, -1), dark)
            if big: stamp(t, [".w..", ".ww.", "w.w.", "wyyw", "wyyw", ".ww."] if x < 8 else ["w..w", ".ww.", "wwww", "wwww", ".ww.", "w..w"], x, 6, dict(w=0xFFF2D0 if x < 8 else 0xF2FCFF, y=0xE0552A))


def button(t, x, y, color):
    if t.s == 4: stamp(t, [".kddk.", "dllmmk", "dlommk", "dmmomk", "kmmmkk", ".kkkk."], x, y, dict(k=mix(color, 0, .5), d=mix(color, 0, .2), m=color, l=mix(color, 0xFFD8A8, .5), o=0x2E1A0E))
    else: stamp(t, ["lm", "mk"], x, y, dict(m=color, k=mix(color, 0, .35), l=mix(color, 0xFFD8A8, .5)))


# ---- everything --------------------------------------------------------------------------------------------------

def draw():
    for i in range(16): both(f'item/season_clock_{i}', season_clock, i)
    for i in range(5): both(f'item/barometer_{i}', barometer, i); both(f'item/thermometer_{i}', thermometer, i)
    for i in range(4): both(f'item/calendar_{i}', calendar, i)
    for kind in GLOWS: both(f'item/{kind}_jar', jar, kind)
    for kind in ('herb', 'berry'): both(f'item/{kind}_tea', tea, kind, True); both(f'item/cold_{kind}_tea', tea, kind)
    both('item/warped_juice', tea, 'warped')
    for thing in (iced_tea, mud_ball, sled, icicle, flask, fan): both('item/' + thing.__name__, thing)
    for thing in (warmed, refreshed): both('mob_effect/' + thing.__name__, thing)
    for thing in (warm_hat, scarf, mittens, felt_boots, straw_hat, linen_shirt, sandals): dressed(thing.__name__, thing)
    for kind in ('wool', 'fur', 'linen', 'ice', 'all_season'): dressed(kind + '_undersuit', undersuit, kind)


if __name__ == '__main__':
    draw(); missing = set(names('item') + names('mob_effect')) - DRAWN
    if missing: print('left to hd_base and the hd_part_ scripts:', *sorted(missing))
