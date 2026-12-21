"""Draws the 32x and 64x versions of the textures that came with 1.8: ash and meteorites, mushrooms and berry bushes, the sap tap, the star
lantern and the star shard, the hammock, swimwear and swim rings, and their particles. hd.py runs it after the other hd scripts.

As there, every picture is drawn twice by the same code, with s = 2 or 4 pixels for one pixel of the normal texture, and places are given in
pixels of the normal texture. Shapes, colours and the areas that models use stay where tools/part_*.py put them; only detail is added.
Pass names to draw only some of them, and --sheet to compare all sizes in /tmp/hd_part_world.png."""
import math
import random
import sys

import numpy as np
from scipy import ndimage

import part_leisure
import part_nature
import part_world
from hd_blocks import Line, curve, noise as seamless
from hd_common import read, save, sheet
from hd_items import LIGHT, mix, ramp, rgb

# ---------------------------------------------------------------- tools


class Pic:
    """A picture of w x h pixels of the normal texture, drawn s times finer. x and y are the middles of its pixels, in normal pixels."""

    def __init__(self, s, w=16, h=16):
        self.s, self.w, self.h = s, w, h
        self.y, self.x = (np.mgrid[0:h * s, 0:w * s] + .5) / s
        self.c = np.zeros((h * s, w * s, 3))
        self.a = np.zeros((h * s, w * s))

    def none(self):
        return np.zeros(self.x.shape, bool)

    # shapes, all as masks
    def oval(self, cx, cy, rx, ry=None, turn=0.):
        c, s = math.cos(turn), math.sin(turn)
        dx, dy = self.x - cx, self.y - cy
        return ((dx * c + dy * s) / rx) ** 2 + ((dy * c - dx * s) / (ry or rx)) ** 2 <= 1

    def box(self, x0, y0, x1, y1):
        return (self.x > x0) & (self.x < x1) & (self.y > y0) & (self.y < y1)

    def poly(self, points, smooth=False):
        """A filled outline, exact to an eighth of a fine pixel."""
        import cv2
        f = 8
        p = np.asarray(curve(points, closed=True) if smooth else points, float)
        m = np.zeros((self.h * self.s * f, self.w * self.s * f), np.uint8)
        cv2.fillPoly(m, [np.round(p * self.s * f - .5).astype(np.int32)], 1)
        return m.reshape(self.h * self.s, f, self.w * self.s, f).mean((1, 3)) >= .5

    def stroke(self, points, width, end=None):
        """A line that may grow thinner towards its end: the mask, how far along it is (0 to 1) and to which side (-1 to 1)."""
        line = Line(points, self.x, self.y)
        end = width if end is None else end
        half = (width + (end - width) * line.along) / 2
        return line.far <= half, line.along, line.side / np.maximum(half, 1e-6)

    def deep(self, mask):
        """How far it is to the edge of the mask, in normal pixels."""
        return ndimage.distance_transform_edt(np.pad(mask, 1))[1:-1, 1:-1] / self.s

    def rim(self, mask, px=1):
        return mask & ~ndimage.binary_erosion(mask, iterations=px)

    def grow(self, mask, px=1):
        return ndimage.binary_dilation(mask, iterations=px)

    def move(self, mask, dx, dy):
        return ndimage.shift(mask.astype(np.uint8), (dy, dx), order=0) > 0

    # light
    def relief(self, height):
        """How much more light a surface of this height catches than a flat one: about -1 to .4."""
        gy, gx = np.gradient(height, 1 / self.s)
        n = np.linalg.norm(LIGHT)
        return (-gx * LIGHT[0] - gy * LIGHT[1] + LIGHT[2]) / np.sqrt(gx * gx + gy * gy + 1) / n - LIGHT[2] / n

    def dome(self, mask, r):
        """The light on something that bulges r pixels deep from its edge."""
        t = np.clip(self.deep(mask) / r, 0, 1)
        return self.relief(ndimage.gaussian_filter(r * np.sqrt(1 - (1 - t) ** 2), .2 * r * self.s))

    def grain(self, seed, share=1.):
        """A random value from -1 to 1 for each pixel; with a share, most of them 0."""
        rng = np.random.default_rng(seed)
        g = rng.uniform(-1, 1, self.x.shape)
        return np.where(rng.random(self.x.shape) < share, g, 0)

    def seamless(self, cells, seed, push=(0, 0)):
        """Soft noise from -1 to 1 that fits together at all edges."""
        return seamless(self.s, cells, seed, self.w, self.h, push) * 2 - 1

    # paint
    def put(self, mask, color, alpha=255.):
        color = np.asarray(rgb(color) if np.isscalar(color) else color, float)
        self.c[mask] = color[mask] if color.ndim == 3 else color
        self.a[mask] = np.broadcast_to(alpha, mask.shape)[mask]

    def tone(self, mask, colors, index, alpha=255.):
        """Paints with the nearest of a row of colours."""
        i = np.broadcast_to(np.clip(np.round(index), 0, len(colors) - 1).astype(int), mask.shape)
        self.c[mask] = colors[i[mask]]
        self.a[mask] = np.broadcast_to(alpha, mask.shape)[mask]

    def shade(self, mask, k):
        self.c[mask] = np.clip(self.c[mask] * k, 0, 255)

    def tint(self, mask, color, cover):
        self.c[mask] = self.c[mask] * (1 - cover) + rgb(color) * cover

    def done(self):
        a = np.clip(np.round(self.a), 0, 255)
        return np.dstack([np.clip(np.round(self.c), 0, 255) * (a > 0)[..., None], a]).astype(np.uint8)


def up(values, s, order=3, wrap=True):
    """A field of the normal texture made s times finer and smooth; with wrap it fits together at the edges."""
    a = np.asarray(values, float)
    h, w = a.shape
    y, x = (np.mgrid[0:h * s, 0:w * s] + .5) / s - .5
    if wrap:
        return ndimage.map_coordinates(np.pad(a, 4, mode='wrap'), [y + 4, x + 4], order=order, mode='nearest')
    return ndimage.map_coordinates(a, [y, x], order=order, mode='nearest')


def around(p, cx, cy, size=16):
    """How far a point lies from every pixel on a picture that repeats at its edges."""
    return (p.x - cx + size / 2) % size - size / 2, (p.y - cy + size / 2) % size - size / 2


def smoothstep(a, b, v):
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


DRAWN = {}


def drawn(*names, soft=False):
    """Registers a function that draws some textures: it gets s and the name and returns a Pic."""
    def take(draw):
        for name in names:
            DRAWN[name] = (draw, soft)
        return draw
    return take


# ---------------------------------------------------------------- ash and meteorites

ASH = ramp((0x55504E, 0x6B6664, 0x757070, 0x7F7A78, 0x888381, 0x938E8B, 0xA7A19D), 9)


@drawn('block/ash')
def ash(s, name):
    """Fine ash with flakes lying on it, a few with their light edge up, and specks of coal; soft ripples where the wind blew it."""
    p = Pic(s)
    soft = up(part_world.noise(77, 1), s)
    ripple = np.sin((p.x * .5 + p.y + p.seamless(3, 7) * 1.6) * math.pi / 2)
    v = soft + p.seamless(8, 3) * .06 + p.seamless(16, 4) * .05 + ripple * .045 + p.grain(5, .25) * .05
    t = .7 + v * 7.2
    rng = random.Random(77)
    flakes, under = p.none(), p.none()
    for _ in range(26):
        cx, cy = rng.uniform(0, 16), rng.uniform(0, 16)
        dx, dy = around(p, cx, cy)
        turn, rx, ry = rng.uniform(0, math.pi), rng.uniform(.35, .75), rng.uniform(.22, .42)
        c, sn = math.cos(turn), math.sin(turn)
        inside = ((dx * c + dy * sn) / rx) ** 2 + ((dy * c - dx * sn) / ry) ** 2 <= 1
        below = ((dx * c + dy * sn - .5 / s * (c + sn)) / rx) ** 2 + ((dy * c - dx * sn - .5 / s * (c - sn)) / ry) ** 2 <= 1.6
        flakes |= inside
        under |= below & ~inside
        t = np.where(inside, t + 1.6 + (dy < -ry * .3) * 1.0, t)
    t = np.where(under & ~flakes, t - 1.8, t)
    coal = (p.grain(9) > .985 - .01 * (s == 2)) & ~flakes
    t = np.where(coal, 0, t)
    t = np.where(soft < .06, np.minimum(t, 1), t)
    p.tone(p.x >= 0, ASH, t)
    return p


ROCK = ramp(part_world.ROCK, 11)
METAL = ramp((0x4A5468, 0x6E7C92, 0x9FB0C6, 0xD6E4F2, 0xF4FAFF), 9)


def stone(p):
    """The stone of part_world.rock, finer: the same thumb marks that melting leaves, each with its lit lower rim."""
    rng = random.Random(41)
    a = [[rng.random() for _ in range(16)] for _ in range(16)]
    for _ in range(2):
        a = [[(2 * a[y][x] + a[y][x - 1] + a[y][(x + 1) % 16] + a[y - 1][x] + a[(y + 1) % 16][x]) / 6 for x in range(16)] for y in range(16)]
    a = np.array(a)
    a = (a - a.min()) / (a.max() - a.min())
    v = .25 + .5 * (up(a, p.s) + p.seamless(10, 41) * .06)
    for cx, cy, r in ((3, 3, 2.6), (10, 2, 2.0), (13, 8, 2.7), (6, 9, 3.0), (2, 13, 2.0), (11, 14, 2.4)):
        dx, dy = around(p, cx + .5, cy + .5)
        d = np.hypot(dx, dy)
        inside = np.clip(1 - d / r, 0, 1)
        v = v - .32 * inside - np.where(d < r, .10 - .16 * smoothstep(-.6, .6, dy / max(r, 1)), 0)
        v = v + .18 * np.where((d >= r) & (d < r + 1.1), smoothstep(-.2, .8, dy / r) * (1 - smoothstep(r + .3, r + 1.1, d)), 0)
    return .45 + 1.5 * (v - .42)


def crust(p, v, seed):
    """Fused crust: a fine crackle and a dull shine on the raised parts, and specks of metal."""
    bumps = p.relief(ndimage.gaussian_filter(v, .5 * p.s) * 2.2)
    t = v * 10.6 + bumps * 4.0 + p.seamless(8, seed + 4) * .8 + p.grain(seed, .3) * .5
    net = p.seamless(5, seed + 1)
    crackle = (np.abs(net) < .03 * (4 / p.s)) & (p.seamless(3, seed + 2) > -.2)
    t = np.where(crackle, t - 2.2, t)
    specks = p.grain(seed + 3) > (.992 if p.s == 4 else .985)
    return t, specks


@drawn('block/meteorite', 'block/meteoric_ore')
def meteorite(s, name):
    p = Pic(s)
    v = stone(p)
    t, specks = crust(p, v, 41)
    p.tone(p.x >= 0, ROCK, t)
    p.put(specks, METAL[5 if s == 4 else 4])
    if name.endswith('ore'):
        nuggets(p)
    return p


def nuggets(p):
    """The lumps of iron at the same places as in part_world: polished and with the cross pattern that cut meteoric iron shows."""
    old = read('block/meteoric_ore')[..., :3].astype(int)
    rock_colors = {tuple(rgb(c).astype(int)) for c in part_world.ROCK}
    metal = np.array([[tuple(old[y, x]) not in rock_colors for x in range(16)] for y in range(16)])
    gold = np.array([[tuple(old[y, x]) == (0xE8, 0xC0, 0x5A) for x in range(16)] for y in range(16)])
    iron = metal & ~gold
    labels, count = ndimage.label(iron)
    for i in range(1, count + 1):
        part = up((labels == i).astype(float), p.s, order=1, wrap=False) > .45
        part = ndimage.binary_closing(part, iterations=p.s // 2)
        light = p.dome(part, 1.1)
        cross = (np.abs(np.sin((p.x + p.y) * 2.6)) < .18) | (np.abs(np.sin((p.x - p.y) * 2.6 + 1)) < .18)
        t = 4.2 + light * 6 + np.where(cross, -.8, 0)
        shadow = p.move(part, p.s // 2, p.s // 2) & ~part
        p.shade(shadow, .7)
        p.tone(part, METAL, t)
        p.put(p.rim(part) & (p.y > np.average(p.y[part])) & part, METAL[0])
        glint = part & (light > .3)
        p.put(glint & (p.grain(i * 7) > .5), METAL[8])
    vein = up(gold.astype(float), p.s, order=1, wrap=False) > .5
    p.tone(vein, ramp((0xA67C2A, 0xE8C05A, 0xFFF0A8), 5), 2 + (p.x % 1 < .5) - (p.y % 2 > 1.6) * 2)


HOT = {1: (0x3A1A18, 0x6E2416, 0x9C3414, 0xB84418), 2: (0x6E2416, 0xC4481A, 0xF08024, 0xFFB050), 3: (0xA83A14, 0xF58A28, 0xFFE07A, 0xFFF6D0)}


def crack_paths():
    """The ways that part_world.cracks walks, as lines that may run over the edges."""
    r = random.Random(5)
    paths = []
    for x, y, dx, dy in ((2, 0, 0.35, 1), (11, 0, -0.45, 1), (0, 6, 1, 0.3), (0, 12, 1, -0.35)):
        px, py, path = float(x), float(y), []
        for _ in range(17):
            path.append((int(px) + .5, int(py) + .5))
            px += dx + r.uniform(-0.6, 0.6) * (dx == 0.35 or dx == -0.45)
            py += dy + r.uniform(-0.6, 0.6) * (dy == 0.3 or dy == -0.35)
        paths.append(path)
    return paths


@drawn('block/hot_meteorite_1', 'block/hot_meteorite_2', 'block/hot_meteorite_3')
def hot_meteorite(s, name):
    """The glow lies in the same cracks as in the normal texture: brightest in the middle of each, fading into the stone beside it."""
    heat = int(name[-1])
    p = Pic(s)
    v = stone(p)
    t, specks = crust(p, v, 41)
    far = np.full(p.x.shape, 9.)
    for path in crack_paths():
        line = np.array(path)
        for ox in (-16, 0, 16):
            for oy in (-16, 0, 16):
                far = np.minimum(far, Line(line + (ox, oy), p.x, p.y).far)
    wobble = p.seamless(6, 5) * .12
    d = far + wobble
    lines = 1 - .5 * smoothstep(.28, .55, d) - .5 * smoothstep(.9, 1.35, d)
    h = lines + (.28 * (heat - 1) * v if heat > 1 else 0)
    p.tone(p.x >= 0, ROCK, t)
    p.c += np.array((22, 5, 0)) * (heat - 1)
    p.put(specks, METAL[4])
    glow = ramp(HOT[heat], 10)
    g = np.where(h >= .95, np.where(v > .22, 6.5, 3.5) + (d < .18) * 2.6 + (h - .95) * 4, np.where(h > .62, 3 + (h - .62) * 4, 1 + (h - .45) * 9))
    g = g + p.grain(heat, .4) * .4
    p.tone(h >= .45, glow, g)
    edge = (h < .45) & (h > .36)
    p.shade(edge, .78 if heat == 1 else .9)
    return p


# ---------------------------------------------------------------- mushrooms
# One atlas for each kind, as in part_nature: the cap from above (0,0 8x8), its rim (0,8 8x3), the underside (8,0 8x8), the stem (8,8 4x8),
# and a skirt over a cup (12,8 4x8). The boxes of a model take the middle of the cap and the underside, so both are drawn around their middle.

WHITE = 0xFFFFFF


@drawn(*[f'block/{n}' for n in part_nature.SHADES])
def mushroom(s, name):
    kind = name.split('/')[1]
    c = part_nature.SHADES[kind]
    p = Pic(s)
    cap_top(p, kind, c)
    cap_rim(p, kind, c)
    underside(p, kind, c)
    stem(p, kind, c)
    skirt_and_cup(p)
    return p


def cap_ramp(c):
    a, b, l, d = c['cap']
    return ramp((mix(d, 0, .25), d, b, a, l, mix(l, WHITE, .35)), 11)   # d 2, b 4, a 6, l 8


def cap_top(p, kind, c):
    where = p.box(0, 0, 8, 8)
    dx, dy = p.x - 4, p.y - 4
    far, turn = np.hypot(dx, dy), np.arctan2(dy, dx)
    step = smoothstep
    if kind == 'chanterelle':   # a funnel with a wavy rim: dark in its throat
        f = far + .22 * np.sin(5 * turn + 1) + .1 * np.sin(9 * turn)
        t = 2 + 2 * step(1., 1.4, f) + 2 * step(2.1, 2.5, f) + 2 * step(3.4, 3.8, f)
        t = t + np.clip(dx * .5 + dy * .66, -3, 3) / 3 * .9 * step(.5, 2.5, far)   # the far wall of the funnel catches the light
        t = t + np.cos(turn * 23) * .5 * step(1.5, 3, f)
    else:
        if kind in ('porcini', 'birch_bolete'):
            t = 6 - 2 * step(3., 3.6, far)
        elif kind == 'russula':
            t = 2 + 2 * step(.8, 1.2, far) + 2 * step(1.8, 2.2, far) + 2 * step(3.6, 4., far)
        else:
            t = 4 + 2 * step(1.4, 1.8, far) + 2 * step(3.4, 3.8, far)
        t = t - np.clip(dx * .5 + dy * .66, -4, 4) / 4 * 1.2 * step(1, 3.5, far)   # a dome, lit from the top left
        shine = np.hypot(p.x - 2.1, p.y - 2.1)
        t = np.maximum(t, 8.3 - 2.6 * smoothstep(.4, 1.35, shine))
        t = t + (shine < .4) * 1.0
    if kind == 'porcini':   # smooth and slightly greasy, with soft dents
        t = t + p.seamless(6, 11) * .9
    elif kind == 'birch_bolete':   # dry felt with fine fibres running out
        t = t + p.seamless(8, 12) * .6 + np.sin(turn * 31 + far * 2) * .45 * step(1, 3, far)
    elif kind == 'death_cap':   # dark fibres that run out from the middle
        fibre = np.abs(np.sin(turn * 13 + np.sin(far * 1.7) * .6)) > .93
        t = t - fibre * 1.1 * step(.8, 2.2, far)
    elif kind == 'russula':   # the skin cracks into little fields towards the rim
        cells = np.abs(p.seamless(6, 13)) < .07 * 4 / p.s
        t = t - cells * 1.4 * step(2.2, 3.2, far)
    p.tone(where, cap_ramp(c), t + p.grain(len(kind), .3) * .35)


def cap_rim(p, kind, c):
    """The side of a cap: lit at its upper edge, dark where it turns under."""
    where = p.box(0, 8, 8, 11)
    v = (p.y - 8) / 3
    low = 2 if kind in ('porcini', 'birch_bolete') else 4
    t = np.interp(v, (0, .3, .55, .75, 1), (7.4, 6.4, 5.6, low + 1, low))
    streaks = ndimage.gaussian_filter1d(p.grain(30 + len(kind)), p.s * .4, axis=1)
    t = t + streaks * 6 + p.seamless(4, 31) * .4
    if kind == 'chanterelle':
        t = t + np.sin(p.x * 3.1) * .7 * (v > .35)
    t = np.where(v < .5 / p.s * 2 + .02, 8, t)
    p.tone(where, cap_ramp(c), t)


def underside(p, kind, c):
    u, v = c['under']
    colors = ramp((mix(v, 0, .3), v, mix(v, u, .5), u, mix(u, WHITE, .4)), 9)   # v 2, u 6
    where = p.box(8, 0, 16, 8)
    dx, dy = p.x - 12, p.y - 4
    far, turn = np.hypot(dx, dy), np.arctan2(dy, dx)
    if kind in ('porcini', 'birch_bolete'):   # the mouths of the tubes, tight near the stem
        pitch = 1.0
        gy = p.y / (pitch * .866)
        row = np.floor(gy)
        gx = p.x / pitch + .5 * (row % 2)
        jit = p.seamless(10, 21) * .18
        ox, oy = gx - np.round(gx) + jit, (gy - row - .5) * .866
        hole = np.hypot(ox, oy) < .3 + .05 * p.seamless(6, 22)
        t = 6 - 4.2 * hole + p.seamless(5, 23) * .5 - .8 * step_in(far, 1.4)
        t = t + np.where(hole, (oy > 0) * .9, 0)
    else:
        count = 10 if kind == 'chanterelle' else 16
        phase = turn * count
        if kind == 'chanterelle':   # the ridges fork towards the rim
            phase = np.where(far > 2.4, turn * count * 2, phase)
        ridge = np.cos(phase)
        t = 4.2 + ridge * 2.6 + np.sin(phase) * .8 - 1.4 * step_in(far, 1.1)
        t = np.where(far > 3.85, 5.4, t)
    p.tone(where, colors, t + p.grain(40, .2) * .3)


def step_in(far, r):
    """1 near the middle, where the stem grows from, 0 further out."""
    return 1 - smoothstep(r * .6, r, far)


def stem(p, kind, c):
    s0, s1, s2 = c['stem']
    where = p.box(8, 8, 12, 16)
    u = (p.x - 10) / 2
    if kind == 'birch_bolete':
        colors = ramp((mix(s1, 0, .2), s1, s0, mix(s0, WHITE, .4)), 9)
    else:
        colors = ramp((mix(s2, 0, .15), s2, s1, s0, mix(s0, WHITE, .4)), 9)
    base = 5.4 if kind != 'birch_bolete' else 4.8
    t = base + .9 - 2.4 * (u + .35) ** 2 + ndimage.gaussian_filter1d(p.grain(50 + len(kind)), p.s * .5, axis=1) * 5
    t = t - .8 * smoothstep(14.5, 16, p.y)
    if kind == 'porcini':   # a fine white net on the upper part
        net = (np.abs(np.sin((p.x * 1.1 + p.y * .7) * 2.4)) < .22) | (np.abs(np.sin((p.x * 1.1 - p.y * .7) * 2.4)) < .22)
        t = np.where(net & (p.y < 13.4), t + 1.6, np.where(p.y < 13.4, t - .7, t))
    elif kind == 'death_cap':   # faint bands like snake skin
        t = t - (np.sin(p.y * 3.2 + np.sin(p.x * 2.4) * 1.2) > .75) * 1.1
    p.tone(where, colors, t)
    if kind == 'birch_bolete':   # dark scales in rows, more of them below
        dark = ramp((mix(s2, 0, .3), s2, mix(s2, s1, .4)), 5)
        rng = random.Random(54)
        scale = p.none()
        for _ in range(46):
            x, y = rng.uniform(8.2, 11.8), rng.uniform(8.4, 15.8)
            scale |= p.oval(x, y, rng.uniform(.17, .28), rng.uniform(.3, .5), rng.uniform(-.3, .3))
        p.tone(where & scale, dark, 2 + u * -1.2 + p.grain(53, .3))


def skirt_and_cup(p):
    """A pleated skirt that hangs from the stem, and below it the torn cup the stem stands in."""
    colors = ramp((0xB4B69E, 0xCED0BA, 0xE0E2CC, 0xF2F2E6, 0xFAFAEE, 0xFFFFFA), 11)   # CED0BA 2, E0E2CC 4, F2F2E6 6, FAFAEE 8
    skirt = p.box(12, 8, 16, 12)
    fold = np.cos((p.x - 12) * math.pi + .3 * np.sin(p.y * 2))
    t = 6 + fold * 2.2 - smoothstep(10.6, 12, p.y) * 2 + (p.y < 8 + 1 / p.s) * 1.5
    p.tone(skirt, colors, t + p.grain(61, .2) * .3)
    cup = p.box(12, 12, 16, 16)
    wrinkle = np.sin((p.x + p.y) * 2.1 + p.seamless(4, 62) * 2)
    t = 5 + wrinkle * 1.8 + p.seamless(6, 63) * .8 - smoothstep(14.5, 16, p.y) * 1.5
    torn = (p.y < 12.6 + .35 * np.sin(p.x * 4.4)) & cup
    p.tone(cup, colors, t)
    p.tone(torn, colors, 8.4)


# ---------------------------------------------------------------- berry bushes

def bush_parts(name, turn):
    """The twigs and leaves of part_nature.bush_picture, in its order: twigs as lines, leaves as (x, y, big, flipped)."""
    c = part_nature.BUSHES[name]
    r = random.Random(name + str(turn))
    top = 16 - c['high']
    parts = []
    if name == 'wild_strawberry':
        for i, x in enumerate((2, 5, 8, 11, 14)):
            y = top + 1 + (i * 2 + turn) % 3
            parts.append(('twig', [(x + .5 + (8 - x) * (t - y) / max(1, 16 - y) * .7, t + .5) for t in (y, 16.4)]))
            parts.append(('leaf', (x, y + 1, 2, i % 2)))
        for x in (4, 8, 12):
            parts.append(('leaf', (x, 13, 2, x % 8 == 0)))
        return parts
    stems = 5
    for i in range(stems):
        foot = 3.5 + i * 9 / (stems - 1)
        tip = 1.2 + i * 13.2 / (stems - 1) + r.random() - .5
        y0 = top + 2 + r.random() * 3 + (0 if 0 < i < stems - 1 else 3 + 2 * r.random())
        points = []
        for t in range(40):
            f = t / 39
            arch = f ** 1.6 if name != 'blueberry' else f
            points.append((foot + (tip - foot) * arch, 15.9 - (15.9 - y0) * (1 - (1 - f) ** 1.7)))
        parts.append(('twig', [(x + .5, y + .5) for x, y in points[::3] + [points[-1]]] + [(foot + .5, 16.6)][:0]))
        for n, f in enumerate((5, 12, 20, 28, 39) if name == 'blueberry' else (4, 11, 19, 29, 39)):
            x, y = points[f]
            parts.append(('leaf', (x + (1 if n % 2 else -1), y, 1 if name == 'blueberry' or n in (1, 4) else 2, (n + i) % 2)))
    return parts


def leaf_cells(x, y, big, flip):
    """The pixels of one leaf in part_nature, as offsets with their tone: 1 dark, 2 middle, 3 light."""
    cells = [(0, -1, 3), (0, 0, 2), (-1, 0, 2 if flip else 1), (1, 0, 1 if flip else 2), (0, 1, 1)]
    if big > 1:
        cells += [(-1, -1, 3 if flip else 2), (1, -1, 2 if flip else 3), (2 if flip else -2, 0, 1)]
    return int(x), int(y), cells


@drawn(*[f'block/{n}_bush_{t}' for n in part_nature.BUSHES for t in (0, 1)])
def bush(s, name):
    kind, turn = name.split('/')[1].rsplit('_bush_')
    c = part_nature.BUSHES[kind]
    a, b, l = c['leaf']
    leaf_colors = ramp((mix(b, 0, .3), b, a, l, mix(l, 0xFFFFE0, .3)), 9)   # b 2, a 4, l 6
    twig = c['twig']
    twig_colors = ramp((mix(twig, 0, .45), mix(twig, 0, .2), twig, mix(twig, WHITE, .3)), 7)
    p = Pic(s)
    thorny = kind in ('raspberry', 'blackberry')
    for what, part in bush_parts(kind, int(turn)):
        if what == 'twig':
            width = .9 if kind != 'wild_strawberry' else .75
            mask, along, side = p.stroke(curve(part, steps=4), width, width * .7)
            mask &= (p.y < 16)
            p.tone(mask, twig_colors, 4 - side * 1.4 + p.grain(7, .2) * .4)
            if thorny and s == 4:
                line = curve(part, steps=4)
                for k in range(3, len(line) - 2, 5):
                    (x0, y0), (x1, y1) = line[k], line[k + 1]
                    nx, ny = -(y1 - y0), x1 - x0
                    n = math.hypot(nx, ny) or 1
                    sign = 1 if k % 10 < 5 else -1
                    q = p.stroke([(x0 + nx / n * .3 * sign, y0 + ny / n * .3 * sign), (x0 + nx / n * .62 * sign + (x1 - x0) * .4, y0 + ny / n * .62 * sign + (y1 - y0) * .4)], .22, .05)[0]
                    p.tone(q & (p.y < 16), twig_colors, 1)
        else:
            leaf(p, *leaf_cells(*part), leaf_colors)
    return p


def leaf(p, x, y, cells, colors):
    """Three leaflets that grow from one point, each over the pixels of the normal leaf, with a light midrib, side veins and toothed edges."""
    cx, cy = x + .5, y + .5
    light = np.array((-.6, -.8))
    whole, tone = p.none(), np.zeros(p.x.shape)
    for dx, dy, role in sorted(cells, key=lambda q: q[2]):
        if dx == dy == 0:
            continue
        reach = math.hypot(dx, dy)
        ux, uy = dx / reach, dy / reach
        along = ((p.x - cx) * ux + (p.y - cy) * uy + .05) / (reach + .55)
        side = ((p.x - cx) * -uy + (p.y - cy) * ux)
        wide = (.74 if reach < 1.2 else .62) * np.sin(np.pi * np.clip(along, 0, 1) ** 1.25) ** .5
        teeth = 1 - .1 * (np.sin(along * 20) > .3) * (p.s == 4)
        mask = (along > 0) & (along < 1) & (np.abs(side) < wide * teeth)
        mask &= (p.x > 0) & (p.x < 16) & (p.y > 0) & (p.y < 16)
        t = role * 2 + np.sign(side) * (-uy * light[0] + ux * light[1]) * 1.1
        if p.s == 4:
            t = t + (np.abs(side) < .09) * 1.1
            vein = np.abs(((along * (reach + .45) * 2.4 - np.abs(side) * 1.4) % 1) - .5) < .1
            t = t + vein * (np.abs(side) > .15) * .6
        t = t - (np.abs(side) > wide * teeth - 1.1 / p.s) * (np.sign(side) * (-uy * light[0] + ux * light[1]) < 0) * 1.2
        tone = np.where(mask, t, tone)
        whole |= mask
    middle = p.oval(cx, cy, .42)
    tone = np.where(middle & ~whole, 3.6, tone)
    whole |= middle & (p.x < 16) & (p.y < 16)
    p.tone(whole, colors, tone)


SWATCH = {'wild_strawberry': 0, 'blueberry': 4, 'raspberry': 8, 'blackberry': 12}


@drawn('block/wild_berries')
def wild_berries(s, name):
    """Skins of the four berries, the green on top of them and the four flowers. Models take small parts of each square,
    so the skins are patterns rather than pictures of a berry."""
    p = Pic(s)
    # strawberry: red with seeds sunk in little pits
    box = p.box(0, 0, 4, 4)
    red = ramp((0x8E1418, 0xC8242A, 0xE83A34, 0xF4705C, 0xFFC0A8), 9)   # C8242A 2, E83A34 4
    t = 4 - .9 * (p.x + p.y) / 8 + p.seamless(4, 70) * .5
    gx, gy = p.x / .8, p.y / .8 + .5 * (np.floor(p.x / .8) % 2)
    ox, oy = (gx % 1 - .5) * .8, (gy % 1 - .5) * .8
    wob = p.seamless(6, 75) * .12
    pit = np.hypot(ox + wob, oy * .8 - wob)
    t = np.where(pit < .22, t - 1.4, t)
    p.tone(box, red, t + (pit > .26) * (pit < .4) * (oy > 0) * .8)
    p.tone(box & (pit < .12), ramp((0xC8962C, 0xF6C860, 0xFFF0B0), 5), 2 - oy * 8)
    # blueberry: dark blue under a dusty bloom
    box = p.box(4, 0, 8, 4)
    blue = ramp((0x262E6A, 0x343E84, 0x4C5CAE, 0x7C92D8, 0xA8B8E8), 9)   # 343E84 2, 4C5CAE 4, 7C92D8 6
    t = 6.4 - ((p.x - 4) + p.y) * .62 + p.seamless(5, 71) * .6
    bloom = p.seamless(16, 72) > .35
    p.tone(box, blue, t + bloom * .9 + p.grain(73, .15) * .5)
    # raspberry and blackberry: round drupelets, each with its own shine
    for x0, colors in ((8, ramp((0x8A1838, 0xC42C50, 0xE84C6C, 0xF68CA0, 0xFFD6E0), 9)), (12, ramp((0x140E1C, 0x261C34, 0x3A2C4A, 0x6C5A88, 0xB8A8D8), 9))):
        box = p.box(x0, 0, x0 + 4, 4)
        pitch = .7
        row = np.floor(p.y / (pitch * .87))
        gx = p.x / pitch + .5 * (row % 2)
        ox, oy = (gx - np.floor(gx) - .5) * pitch, (p.y / (pitch * .87) - row - .5) * pitch * .87
        d = np.hypot(ox, oy) / (pitch * .5)
        t = 4.3 + (-ox * .6 - oy * .8) / (pitch * .5) * 1.5 - d * d * 1.6
        t = np.where(d > .97, 1.2, t)
        t = np.where(np.hypot(ox + .1, oy + .1) < .08 + .04 * (s == 2), 6.6, t)
        p.tone(box, colors, t)
    # the green on top: sepals from the middle
    for x0 in SWATCH.values():
        box = p.box(x0, 4, x0 + 2, 6)
        dx, dy = p.x - x0 - .5, p.y - 4.5
        star = np.cos(np.arctan2(dy, dx) * 5) * .5 + .5
        green = ramp((0x2E5A1E, 0x4A8030, 0x5E9A3E, 0x7CB854, 0xA8D880), 9)
        p.tone(box, green, 4 + star * 1.6 * (np.hypot(dx, dy) < .5) - np.hypot(dx, dy) * .8 + p.seamless(4, 74) * .6)
    # the flowers, each 3 x 3
    flower(p, 0, (0xD6D6D6, 0xF2F2F2, WHITE), (0xC89A1E, 0xF2C838, 0xFFF0A0), petals=5)
    bell(p, 4)
    flower(p, 8, (0xD8D4D2, 0xF6F2F0, WHITE), (0xA8A870, 0xD8D8A0, 0xF0F0C8), petals=5, stamens=True)
    flower(p, 12, (0xD8B4C2, 0xF6DCE6, 0xFFF4F8), (0x9C8A60, 0xC8B88A, 0xE8DCB8), petals=5, stamens=True)
    return p


def flower(p, x0, petal, middle, petals=5, stamens=False):
    box = p.box(x0, 8, x0 + 3, 11)
    dx, dy = p.x - x0 - 1.5, p.y - 9.5
    far, turn = np.hypot(dx, dy), np.arctan2(dy, dx) + math.pi / 2
    lobe = np.cos(turn * petals / 2) ** 2
    edge = 1.05 + .45 * lobe
    colors = ramp(petal, 7)
    t = 4 + (-dx * .5 - dy * .66) * .9 - (far > edge - .25) * 1.5 * (dx + dy > 0)
    t = np.where(far > edge, 1.5, t)
    t = t - (np.abs(np.sin(turn * petals / 2)) < .12) * (far > .5) * 1.2
    p.tone(box, colors, t)
    heart = far < .55
    dots = (p.grain(x0 + 80) > .3) if stamens else np.zeros(p.x.shape, bool)
    p.tone(box & heart, ramp(middle, 7), 4 - (dx + dy) * 2 + dots * 2)


def bell(p, x0):
    """The pink bell of a blueberry flower, seen from the side, with its little lobes at the mouth."""
    box = p.box(x0, 8, x0 + 3, 11)
    colors = ramp((0xC07888, 0xE8A8B8, 0xF6D4DC, 0xFFF0F4), 9)   # E8A8B8 2, F6D4DC 4
    dx, v = p.x - x0 - 1.5, (p.y - 8) / 3
    t = 5 - v * 3 - dx * .8 - np.abs(dx) * .6
    mouth = v > .78 - .06 * np.cos((p.x - x0) * math.pi * 2)
    p.tone(box, colors, np.where(mouth, 1.2 + (v > .92) * .8, t))


# ---------------------------------------------------------------- the sap tap

WOOD = ramp((0x4A321C, 0x5E4022, 0x7A5630, 0x9C7240, 0xBE9054, 0xD6AC70, 0xE8C890, 0xF6E0B4), 15)   # D 2, d 4, c 6, b 8, a 10, l 12
IRON = ramp((0x3E4248, 0x5C6268, 0x8E949A, 0xB8BEC4, 0xE4E8EC), 9)   # H 2, h 4
SAP = ramp((0x8AB2B4, 0xB4D2D2, 0xD2E8E6, 0xF6FCF8, WHITE), 9)   # v 2, w 4, W 6
PLANK = {'D': 2, 'd': 4, 'c': 6, 'b': 8, 'a': 10, 'l': 12}


@drawn('block/sap_tap')
def sap_tap(s, name):
    """The little bucket of staves and iron hoops, its spout and the sap in it, at the places that part_nature's model reads."""
    p = Pic(s)
    old = ['abacbabDdDdDdDDd', 'hhhhhhHDdDdDdDDd', 'abacbabDdDdDdDDd', 'abacbabDdDdDdDDd', 'abacbabDdDdDdDDd', 'hhhhhhHDdDdDdDDd', 'cbdcbcdDdDdDdDDd',
           'lalblal.........', 'lalalbkkwwvww...', 'bcbcbckkwWwwv...', 'cdcdcd..wwwwW...', 'bcbcbc..vwWww...', 'hHhHhHhHwwwvw...']
    base = np.full(p.x.shape, -1.)
    col, row = np.clip(p.x.astype(int), 0, 15), np.clip(p.y.astype(int), 0, 15)
    for y, line in enumerate(old):
        for x, ch in enumerate(line):
            if ch in PLANK:
                base[(col == x) & (row == y)] = PLANK[ch]
    grain = ndimage.gaussian_filter1d(p.grain(90), p.s * .6, axis=0) * 5 + p.seamless((8, 2), 91) * .5
    # staves standing side by side, each with a dark seam on its left; inside the bucket the same, in shadow
    staves = (base >= 0) & (p.y < 7)
    seam = (p.x % 1 < 1 / p.s) & (p.x > 1)
    t = base + grain - seam * 2 + (p.x % 1 > 1 - 1 / p.s) * .6 - smoothstep(6, 7, p.y) * 1.2
    p.tone(staves, WOOD, t)
    # the upper ends of the staves: end grain
    ends = p.box(0, 7, 7, 8)
    rings = np.sin(np.hypot(p.x % 1 - .5, p.y - 8.2) * 18) > .4
    p.tone(ends, WOOD, base + 1 - rings * 1.6 - seam * 3)
    # the spout: planks lying along it, and its top with a groove
    spout = (base >= 0) & (p.y > 8) & (p.y < 12)
    along = ndimage.gaussian_filter1d(p.grain(92), p.s * .8, axis=1) * 5
    groove = p.box(0, 10.35, 6.5, 10.85)
    p.tone(spout, WOOD, base + along - (p.y % 1 > 1 - 1 / p.s) * 1.5 - groove * 2.5)
    p.tone(p.box(6, 8, 8, 10), WOOD, 0 + (np.hypot(p.x - 7, p.y - 9) > .65) * 1.5)
    # iron: hoops on the staves, the bail and the handle
    for y0 in (1, 5):
        hoop = p.box(0, y0, 7, y0 + 1)
        t = 4.2 - (p.y - y0 - .5) * 3 + (p.x > 6) * -1.6 + p.grain(93, .2) * .3
        rivet = (np.hypot(p.x - .6, p.y - y0 - .5) < .22) | (np.hypot(p.x - 5.5, p.y - y0 - .5) < .22)
        p.tone(hoop, IRON, np.where(rivet, 6.5, t))
    bar = p.box(0, 12, 8, 13)
    p.tone(bar, IRON, 4.5 - (p.y - 12.25) * 4 + np.where((p.x % 2) > 1, -1.2, 0))
    handle = p.box(0, 13, 1, 16)
    p.tone(handle, IRON, 4.6 - (p.x - .5) * 3 - (row == 14) * 2)
    # the sap: rings from the drops falling in, and the sky in it
    sap = p.box(8, 8, 13, 13)
    d = np.hypot(p.x - 10.4, p.y - 10.2)
    t = 4 + np.sin(d * 5.2) * .9 * np.exp(-d * .35) - (p.x + p.y - 21) * .35
    t = np.where(np.hypot(p.x - 9.2, p.y - 9) < .45, 6.5, t)
    p.tone(sap, SAP, t + p.seamless(5, 94) * .4)
    return p


# ---------------------------------------------------------------- the star lantern, its star and the star shard

def rounded(name, s, rows=None):
    """The normal picture made larger with round corners, as hd_base does, as a starting point for more detail."""
    from hd_common import scale2x
    a = read(name) if rows is None else rows
    b = scale2x(a)
    return scale2x(b) if s == 4 else b


def roles(big, palette):
    """Which colour of a palette each pixel has: its index, or -1."""
    out = np.full(big.shape[:2], -1)
    for i, c in enumerate(palette):
        out[np.all(big[..., :3] == rgb(c).astype(np.uint8), axis=2) & (big[..., 3] > 0)] = i
    return out


FRAME = ramp((0x1E1A30, 0x2A2440, 0x4A3F6E, 0x6E5F9C, 0x8A7AC0, 0xA493D8, 0xD0C4F4), 13)   # o 2, d 4, g 6, l 8, h 10


@drawn('block/star_lantern')
def star_lantern(s, name):
    """Bevelled metal: lit on its upper left edges, with rivets in the corners, a panel with a star pressed into it, and a round cap."""
    p = Pic(s)
    big = np.repeat(np.repeat(read(name), s, 0), s, 1)
    role = roles(big, (0x2A2440, 0x4A3F6E, 0x6E5F9C, 0x8A7AC0, 0xA493D8))
    shape = role >= 0
    t = np.choose(np.maximum(role, 0), (2, 4, 6, 8, 10)).astype(float)
    lit = p.relief(ndimage.gaussian_filter(shape.astype(float), p.s * .3) * 1.5)
    t = t + lit * 4
    # the side: a frame round an open window
    frame = shape & p.box(0, 0, 8, 8)
    for cx, cy in ((.5, .5), (7.5, .5), (.5, 7.5), (7.5, 7.5)):
        t = np.where(np.hypot(p.x - cx, p.y - cy) < .28, 10.5, t)
        t = np.where((np.hypot(p.x - cx - .1, p.y - cy - .1) < .34) & (np.hypot(p.x - cx, p.y - cy) >= .28), 3, t)
    # top and bottom: a panel with a star
    panel = p.box(1, 10, 7, 14) | p.box(2, 10, 6, 14)
    dx, dy = p.x - 4, p.y - 12
    star = np.hypot(dx, dy) < .55 + .9 * np.cos(np.arctan2(dy, dx) * 5 / 2 + .5) ** 8
    t = np.where(panel & star & (np.hypot(dx, dy) < 1.6), t + 1.6, t)
    t = np.where(p.box(1, 9, 7, 15) & ~p.box(1.25, 9.25, 6.75, 14.75), t - 1, t)
    # the cap from above: rings
    capd = np.hypot(p.x - 11, p.y - 3)
    t = np.where(p.box(8, 0, 14, 6) & shape, t + np.cos(capd * 4.5) * .8 + (np.hypot(p.x - 10.5, p.y - 2.5) < .5) * 2, t)
    p.tone(shape, FRAME, t + p.grain(95, .15) * .3)
    return p


@drawn('block/star_lantern_star')
def star_lantern_star(s, name):
    """Eight pictures of the star behind the glass, which swells and sinks: a shining core, rays along its points and a cool edge."""
    p = Pic(s, 16, 128)
    rows = np.zeros((16, 16, 4), np.uint8)
    for y, line in enumerate(part_world.STAR):
        for x, ch in enumerate(line):
            if ch != '.':
                rows[y, x] = (255, 255, 255, 255)
    shape = rounded(None, s, rows)[..., 3] > 0
    q = Pic(s)
    deep = q.deep(shape)
    cx, cy = 7.95, 7.6
    tips = [(8, .6), (.2, 7.5), (15.8, 7.5), (2, 14.6), (14, 14.6)]
    spine = np.min([Line([(cx, cy), tip], q.x, q.y).far for tip in tips], axis=0)
    core = np.hypot(q.x - cx, q.y - cy)
    glow = np.clip(1.25 - spine * 1.1 - core * .06, 0, 1.3) + np.clip(1 - core / 2.6, 0, 1) * .9 + np.clip(deep * .5, 0, .4)
    bright = ramp((0x7E93E6, 0xA8BCF2, 0xCFE2FF, 0xEAF2FF, WHITE), 9)
    dim = ramp((0x3F4CA8, 0x5A6CC8, 0x7C92E8, 0x9AAEF4, 0xB8C8FF), 9)
    for i in range(8):
        swell = .5 - .5 * math.cos(2 * math.pi * i / 8)
        colors = dim + (bright - dim) * swell
        t = 1 + glow * 4.2 + swell * (core < 1.2) * 1.2
        t = np.where(deep < .55 / s * 2, np.minimum(t, 1.2), t)
        frame = np.zeros(p.x.shape, bool)
        frame[i * 16 * s:(i + 1) * 16 * s] = shape
        index = np.zeros(p.x.shape)
        index[i * 16 * s:(i + 1) * 16 * s] = t
        p.tone(frame, colors, index)
    return p


@drawn('block/star_shard')
def star_shard(s, name):
    """Crystals with sharp facets: a bright edge on the left, a light face, a darker one and the side in shadow, and a glint or two."""
    p = Pic(s)
    big = rounded(name, s)
    palette = (0x5A68C8, 0x8CA2F0, 0xC8DCFF, WHITE)
    role = roles(big, palette)
    shape = role >= 0
    colors = ramp((0x3E4AA0, 0x5A68C8, 0x8CA2F0, 0xC8DCFF, 0xE8F0FF, WHITE), 11)   # a 2, b 4, c 6, w 10
    t = np.choose(np.maximum(role, 0), (2, 4, 6, 10)).astype(float)
    t = t + (1 - p.y / 16) * 1.2 + p.seamless((4, 1), 96) * .5
    t = t - (p.rim(shape) & (p.x > 8.5)) * 1.2
    p.tone(shape, colors, t)
    for gx, gy, size in ((8.2, 4.2, 1.0), (3.4, 6.6, .7), (13.3, 8.6, .6)):
        cross = (np.abs(p.x - gx) < .5 / s * 2) & (np.abs(p.y - gy) < size) | (np.abs(p.y - gy) < .5 / s * 2) & (np.abs(p.x - gx) < size * .7)
        p.put(cross & shape, WHITE)
    return p


# ---------------------------------------------------------------- all of them

def draw_all(wanted=()):
    for name, (draw, soft) in DRAWN.items():
        if not wanted or name in wanted:
            save(name, draw(4, name).done(), draw(2, name).done(), soft=soft)


if __name__ == '__main__':
    asked = [a for a in sys.argv[1:] if not a.startswith('--')]
    draw_all(asked)
    if '--sheet' in sys.argv:
        sheet(asked or list(DRAWN), '/tmp/hd_part_world.png', cell=200, columns=2)
