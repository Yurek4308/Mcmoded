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
        t = 6 - 2.5 * hole + p.seamless(5, 23) * .5 - .8 * step_in(far, 1.4)
        t = t + np.where(hole, (oy > 0) * .9, 0)
    else:
        count = 10 if kind == 'chanterelle' else 14
        phase = turn * count
        if p.s == 4 or kind == 'chanterelle':   # shorter gills between the long ones, or forks of the ridges
            phase = np.where(far > (2.4 if kind == 'chanterelle' else 2.0), turn * count * 2, phase)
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
