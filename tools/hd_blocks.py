"""Draws the 32x and 64x versions of everything in textures/block and textures/particle. Run it from the root of the project, after
hd_base.py, which would write its plain versions over these.

Every picture is drawn twice, once for each size, from the same shapes measured in pixels of the normal texture. So a thing keeps its place
in all packs, and the smaller picture is not a shrunken one. Leaves, twigs, cracks and pools lie where resources.py puts them."""
import math
import random

import cv2
import numpy as np

from hd_common import read, save

# ---------------------------------------------------------------- tools


def rgb(c):
    return np.array((c >> 16 & 255, c >> 8 & 255, c & 255), np.float32)


def mix(a, b, t):
    return a + (b - a) * t


def ramp(*colors):
    """A row of tones from dark to light."""
    return np.array([rgb(c) if isinstance(c, int) else c for c in colors], np.float32)


def grid(s, w=16, h=16):
    """Where the middle of every pixel is, in pixels of the normal texture."""
    return np.meshgrid((np.arange(w * s) + .5) / s, (np.arange(h * s) + .5) / s)


def blank(s, w=16, h=16):
    return np.zeros((h * s, w * s, 4), np.float32)


def tones(tone, colors):
    """Picks the nearest colour of a ramp for each number."""
    return colors[np.clip(np.round(tone), 0, len(colors) - 1).astype(int)]


def put(im, mask, color, alpha=255):
    """Lays colours over a picture where the mask is true. The colour may be one or a whole picture."""
    color = np.broadcast_to(np.asarray(color, np.float32), im.shape[:2] + (3,))
    im[mask, :3] = color[mask]
    im[mask, 3] = np.broadcast_to(np.asarray(alpha, np.float32), im.shape[:2])[mask]


def done(im):
    return np.clip(np.round(im), 0, 255).astype(np.uint8)


def both(name, draw, *more, **options):
    """Draws a texture in both sizes with the same function."""
    save(name, done(draw(4, *more, **options)), done(draw(2, *more, **options)))


def noise(s, cells, seed, w=16, h=16, push=(0, 0)):
    """Smooth noise from 0 to 1 that repeats at the edges, with so many waves across the picture. A push bends it out of its rows."""
    r = np.random.default_rng(seed)
    cx, cy = (cells, cells) if isinstance(cells, int) else cells
    lattice = r.random((cy, cx))
    x, y = grid(s, w, h)
    x, y = (x + push[0]) / w * cx, (y + push[1]) / h * cy
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    at = lambda i, j: lattice[(y0 + j) % cy, (x0 + i) % cx]
    return mix(mix(at(0, 0), at(1, 0), fx), mix(at(0, 1), at(1, 1), fx), fy)


def rough(s, cells, seed, w=16, h=16, steps=3):
    """Noise over noise, each twice as fine and half as strong. Also from 0 to 1 and seamless."""
    out = sum(noise(s, cells << i, seed + i * 101, w, h) * .5 ** i for i in range(steps))
    return out / sum(.5 ** i for i in range(steps))


def shift(a, dx, dy, wrap=True, empty=0):
    out = np.roll(a, (dy, dx), (0, 1))
    if not wrap:
        if dy > 0: out[:dy] = empty
        if dy < 0: out[dy:] = empty
        if dx > 0: out[:, :dx] = empty
        if dx < 0: out[:, dx:] = empty
    return out


def area(points, s, w=16, h=16, x0=0, y0=0):
    """Which pixels of a w x h field are covered by more than half by a shape."""
    k = 4
    big = np.zeros((h * s * k, w * s * k), np.uint8)
    p = np.round((np.asarray(points, np.float64) - (x0, y0)) * s * k * 16 - 8).astype(np.int32)
    cv2.fillPoly(big, [p], 1, shift=4)
    return big.reshape(h * s, k, w * s, k).mean(axis=(1, 3)) >= .5


def curve(points, closed=False, steps=8):
    """A smooth line through the points."""
    p = np.asarray(points, np.float64)
    p = np.vstack([p[-1], p, p[0], p[1]]) if closed else np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = p[i - 1:i + 3]
        for t in np.arange(steps) / steps:
            out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    if not closed:
        out.append(p[-2])
    return np.array(out)


class Line:
    """For every pixel: how far a line is, on which side, and how far along it the nearest spot lies (0 to 1)."""

    def __init__(self, points, x, y):
        p = np.asarray(points, np.float64)
        lengths = np.hypot(*(p[1:] - p[:-1]).T)
        total, run = max(lengths.sum(), 1e-9), 0
        self.length = total
        self.far = np.full(x.shape, 1e9)
        self.along, self.side = np.zeros(x.shape), np.zeros(x.shape)
        self.nx, self.ny = np.zeros(x.shape), np.zeros(x.shape)
        for a, b, n in zip(p[:-1], p[1:], lengths):
            if n < 1e-9:
                continue
            dx, dy = (b - a) / n
            t = np.clip((x - a[0]) * dx + (y - a[1]) * dy, 0, n)
            ox, oy = x - a[0] - t * dx, y - a[1] - t * dy
            d = np.hypot(ox, oy)
            near = d < self.far
            self.far = np.where(near, d, self.far)
            self.along = np.where(near, (run + t) / total, self.along)
            self.side = np.where(near, ox * -dy + oy * dx, self.side)
            self.nx, self.ny = np.where(near, ox, self.nx), np.where(near, oy, self.ny)
            run += n


def edge_distance(mask, s):
    """How deep inside a shape each pixel lies, in pixels of the normal texture."""
    padded = np.pad(mask.astype(np.uint8), 1)
    return (cv2.distanceTransform(padded, cv2.DIST_L2, 5)[1:-1, 1:-1] - .5) / s


def luma(a):
    return a[..., 0] * .299 + a[..., 1] * .587 + a[..., 2] * .114


# ---------------------------------------------------------------- fallen leaves

# The same tables as in resources.py: dark edge, two middle tones, light tone, and a guest from another tree.
LEAVES = {'orange': (0xA8662C, (0xC98238, 0xD69446), 0xE6B05C, 0xD8BC58), 'yellow': (0xAE8C34, (0xCDAA42, 0xDABB50), 0xEBD170, 0xC9BE5E),
          'red': (0x8E3C2C, (0xB25240, 0xC0634A), 0xD68460, 0xD09A4E), 'brown': (0x6E5034, (0x8C6844, 0x9B7750), 0xB4916A, 0xB08A4C)}
LEAF = (('.XX.', 'XXXX', '.XX.', '..X.'), ('..X.', '.XXX', 'XXX.', '.X..'), ('.X..', 'XXX.', 'XXXX', '..X.'), ('X.X.', 'XXX.', '.XXX', '..X.'), ('.XX', 'XXX', 'XX.'), ('XX.', 'XXX', '.XX'))


def lying(seed, colors, count, base):
    """Where resources.py drops its leaves: the middle, the colour and whether the leaf is a light one."""
    r = random.Random(seed)
    edge, mid, light, guest = colors
    if base:
        for _ in range(256):
            r.choice((edge, mid[0]))
    out = []
    for _ in range(count):
        shape = r.choice(LEAF)
        ox, oy = r.randrange(16), r.randrange(16)
        body = guest if r.random() < .1 else r.choice(mid)
        lit = r.random() < .45
        cells = [(x, y) for y, row in enumerate(shape) for x, c in enumerate(row) if c == 'X']
        for x, y in cells:
            if not (lit and (x, y - 1) not in cells) and (x, y + 1) not in cells:
                r.random()
        out.append((ox + sum(x + .5 for x, _ in cells) / len(cells), oy + sum(y + .5 for _, y in cells) / len(cells), 2 if body == guest else mid.index(body), lit))
    return out


def mirrored(half):
    """A whole outline from its right half. The stem is at 0, 0 and the tip at 0, 1."""
    return np.array(half + [(-x, y) for x, y in reversed(half) if x > 0])


def lobed(lobes, wide):
    """The outline of an oak leaf: round lobes, broadest above the middle."""
    half = []
    for i in range(41):
        v = i / 40
        whole = wide * math.sin(math.pi * v ** 1.25) ** .7
        half.append((whole * (1 - .42 * (.5 + .5 * math.cos(2 * math.pi * (v * lobes + .12)))) + .012, v))
    return mirrored(half)


# outline, veins as lines in the same measure, and how much of its square a leaf fills
SHAPES = {
    'maple': (mirrored([(0, .05), (.15, 0), (.30, .05), (.47, .06), (.42, .18), (.55, .25), (.34, .33), (.47, .42), (.53, .56), (.66, .70), (.47, .68), (.36, .72), (.20, .58), (.23, .76), (.12, .80), (0, 1.04)]),
              [((0, .08), (.45, .12)), ((0, .08), (.60, .67)), ((.22, .30), (.47, .42)), ((0, .62), (.17, .76))]),
    'oak': (lobed(4, .40), [((0, .14), (.20, .28)), ((0, .36), (.28, .52)), ((0, .58), (.28, .75)), ((0, .78), (.14, .90))]),
    'birch': (mirrored([(0, 0), (.10, .01), (.24, .10), (.33, .20), (.31, .25), (.37, .30), (.32, .37), (.34, .43), (.26, .50), (.27, .56), (.18, .64), (.17, .70), (.08, .82), (0, 1.04)]),
              [((0, .12), (.28, .28)), ((0, .30), (.28, .47)), ((0, .48), (.20, .64)), ((0, .66), (.10, .80))]),
    'linden': (mirrored([(0, .03), (.08, -.05), (.24, -.06), (.38, .03), (.46, .18), (.45, .34), (.37, .50), (.25, .66), (.12, .80), (.06, .90), (0, 1.03)]),
               [((0, .06), (.38, .16)), ((0, .10), (.36, .42)), ((0, .34), (.28, .58)), ((0, .56), (.15, .74))]),
    'rowan': (mirrored([(0, 0), (.08, .06), (.17, .24), (.20, .44), (.17, .64), (.09, .84), (0, 1.02)]), [((0, .20), (.14, .36)), ((0, .44), (.15, .60)), ((0, .66), (.09, .80))])}
FILL = {'maple': .62, 'oak': .46, 'birch': .40, 'linden': .60, 'rowan': .26}


def leaf_ramps(colors):
    """Nine tones for each sort of leaf: two of the tree itself, one that has withered, and the guest."""
    edge, (a, b), light, guest = rgb(colors[0]), [rgb(c) for c in colors[1]], rgb(colors[2]), rgb(colors[3])
    own = ramp(edge * .62, edge * .82, edge, mix(edge, a, .5), a, b, mix(b, light, .5), light, mix(light, rgb(0xFFF6DC), .30))
    old = np.array([mix(c, rgb(0x6A4A2E) * (.5 + i * .13), .22) for i, c in enumerate(own)])
    other = ramp(*[mix(guest * f, rgb(0xFFF6DC), w) for f, w in ((.46, 0), (.60, 0), (.72, 0), (.82, 0), (.91, 0), (1, 0), (1.04, .05), (1.06, .14), (1.06, .28))])
    return np.stack([own, own, old, other])


def apart(spots, gap, most=1.2):
    """Pushes leaves that hide each other a little apart, but never far from their place."""
    start = np.array([(x, y) for x, y, _, _ in spots])
    p = start.copy()
    for _ in range(12):
        d = (p[:, None] - p[None] + 8) % 16 - 8
        far = np.hypot(d[..., 0], d[..., 1]) + np.eye(len(p)) * 99
        push = np.clip(gap - far, 0, None) * .3
        p += (d / np.maximum(far, .05)[..., None] * push[..., None]).sum(axis=1)
        p = start + np.clip(p - start, -most, most)
    return [(x, y, c, lit) for (x, y), (_, _, c, lit) in zip(p, spots)]


class Heap:
    """Leaves laid one over another on a field that repeats at the edges."""

    def __init__(self, s):
        self.s = s
        self.tone = np.zeros((16 * s, 16 * s), np.float32)
        self.sort = np.zeros((16 * s, 16 * s), int)
        self.full = np.zeros((16 * s, 16 * s), bool)

    def leaf(self, cx, cy, kind, size, r, tone, sort, shadow=1.3, pose=None):
        """Draws one leaf of about size x size pixels. A pose is its turn, its bend and how wide its halves are."""
        s = self.s
        outline, veins = SHAPES[kind]
        length = size / math.sqrt(FILL[kind])
        turn, bend = r.uniform(0, 2 * math.pi), r.uniform(-.28, .28)
        left, right = [r.uniform(.78, 1)] * 2
        if r.random() < .35:
            left, right = (left * .62, right) if r.random() < .5 else (left, right * .62)   # half folded up
        if pose:
            turn, bend, left, right = pose
        cup, droop, stem = r.choice((-1, 1, 1)), r.uniform(-1, 1), r.uniform(.22, .38)
        freckles = r.random() < .3
        spots = [(r.uniform(-.3, .3), r.uniform(.15, .85)) for _ in range(5)]
        ax, ay = math.sin(turn), -math.cos(turn)   # from the stem to the tip
        bx, by = -ay, ax

        def lay(p):
            p = np.asarray(p, np.float64)
            u = p[:, 0] * np.where(p[:, 0] < 0, left, right) + bend * (p[:, 1] - .5) ** 2 * 2
            v = p[:, 1] - .45
            return np.stack([(bx * u + ax * v) * length, (by * u + ay * v) * length], 1)

        reach = min(8, int(math.ceil(length * .9)) + 1)   # not more than the field, or it would meet itself
        n = reach * 2
        px, py = int(round(cx * s)), int(round(cy * s))
        x, y = grid(s, n, n)
        x, y = x - reach, y - reach
        mask = area(lay(outline), s, n, n, -reach, -reach)
        v = (ax * x + ay * y) / length + .45
        u = (bx * x + by * y) / length - bend * (v - .5) ** 2 * 2
        flat = u / np.where(u < 0, left, right)
        # light comes from above and a little from the left
        toward = bx * -.45 + by * -.89
        along = ax * -.45 + ay * -.89
        t = tone + np.round(np.where(flat > 0, 1, -1) * cup * toward * .8 + droop * along * (v - .45) * 2)
        half = .5 / s / length
        if s == 4:
            for a, b in veins:
                for sign in (-1, 1):
                    if length * s > 11:
                        t = np.where(Line([(a[0] * sign, a[1]), (b[0] * sign, b[1])], flat, v).far < half * 1.1, t - .9, t)
        t = np.where((np.abs(u) < half * 1.15) & (v < .93), t + 1.25, t)
        if freckles:
            for a, b in spots:
                t = np.where(np.hypot(u - a, v - b) < half * r.uniform(1.2, 2.6), t - 1.6, t)
        # the rim: lit above, dark below
        above, below = mask & ~shift(mask, 0, 1), mask & ~shift(mask, 0, -1)
        beside = mask & ~shift(mask, -1, 0)
        t = np.where(above, t + .8, t)
        t = np.where(beside & ~above, t - .6, t)
        t = np.where(below, t - 1.5, t)
        tail = Line(curve(lay([(0, .04), (-bend * .1, -stem * .5), (bend * .5, -stem)]), steps=4), x, y).far < .52 / s
        tail &= ~mask
        whole = mask | tail
        rows, cols = (np.arange(n * s) + py - reach * s) % (16 * s), (np.arange(n * s) + px - reach * s) % (16 * s)
        at = np.ix_(rows, cols)
        if shadow:
            near = shift(whole, 0, 1) | (shift(whole, 1, 1) if s == 4 else whole)
            wide = near | shift(whole, 1, 2) if s == 4 else near
            part = self.tone[at]
            part = np.where(wide & ~whole, part - shadow * .6, part)
            self.tone[at] = np.where(near & ~whole, part - shadow * .6, part)
        self.tone[at] = np.where(mask, t, np.where(tail, tone - 1.2, self.tone[at]))
        self.sort[at] = np.where(whole, sort, self.sort[at])
        self.full[at] |= whole

    def picture(self, ramps, offset=0.):
        step = np.clip(np.round(self.tone + offset), 0, 8).astype(int)
        im = blank(self.s)
        put(im, self.full, ramps[self.sort, step])
        return im


def heap(s, lying_leaves, seed, size, pile):
    """A pile shows its uppermost leaves whole, with dark gaps and older leaves between them. On free ground every leaf has its place."""
    h = Heap(s)
    r = random.Random(seed)
    kinds = ('maple', 'oak', 'birch', 'linden', 'rowan')
    weights = (30, 24, 22, 18, 6)
    chosen = list(enumerate(lying_leaves))
    if pile:
        h.full[:] = True
        h.tone[:] = 0
        for i in range(48):
            h.leaf((i % 8 + r.random()) * 2, (i // 8 + r.random()) * 16 / 6, r.choices(kinds, weights)[0], size * r.uniform(.8, 1.1), r, 1.3 + i / 40, r.choice((0, 1, 2)), 1.2)
        top = []
        for i, one in reversed(chosen):   # the last ones lie on top, and they must not hide each other
            if all(math.hypot((one[0] - x + 8) % 16 - 8, (one[1] - y + 8) % 16 - 8) > 2.75 for _, (x, y, _, _) in top):
                top.append((i, one))
        chosen = top[::-1]
    for n, (i, (x, y, color, lit)) in enumerate(chosen):
        one = random.Random(seed * 1000 + i)
        high = n / max(1, len(chosen) - 1)
        tone = (3.7, 4.7, 4.6)[color] + (1.0 if lit else 0) + one.uniform(-.3, .3) + (high * 1.2 - .7 if len(chosen) > 12 else 0)
        h.leaf(x, y, one.choices(kinds, weights)[0], size * one.uniform(.86, 1.16), one, tone, 3 if color == 2 else one.choice((0, 1, 1, 2)), 2.6)
    return h


def leaves(name, colors, count, seed, pile):
    old = read(name)
    spots, ramps = lying(seed, colors, count, pile), leaf_ramps(colors)
    if not pile:
        spots = apart(spots, 3.2 if count < 20 else 2.6)
    size = 3.35
    if not pile:   # as much ground stays free as in the normal texture
        low, high = 2.2, 3.6
        for _ in range(7):
            size = (low + high) / 2
            low, high = (low, size) if heap(4, spots, seed, size, False).full.mean() > (old[..., 3] > 0).mean() else (size, high)
    for_both = []
    for s in (4, 2):
        h = heap(s, spots, seed, size, pile)
        wanted = luma(old[old[..., 3] > 0].astype(np.float32)).mean()
        low, high = -2., 2.
        for _ in range(9):   # and the picture is as light as it was
            offset = (low + high) / 2
            im = h.picture(ramps, offset)
            low, high = (low, offset) if luma(im[im[..., 3] > 0]).mean() > wanted else (offset, high)
        for_both.append(done(im))
    save(name, *for_both)


def all_leaves():
    for kind, colors in LEAVES.items():
        for k in (0, 1):
            leaves(f'block/leaf_pile_{kind}_{k}', colors, 62, 11 + k + len(kind) * 7, True)
            leaves(f'block/leaf_litter_{kind}_{k}', colors, 10, 31 + k + len(kind) * 7, False)
            leaves(f'block/leaf_litter_{kind}_{k + 2}', colors, 30, 51 + k + len(kind) * 7, False)


# ---------------------------------------------------------------- bare branches

BARK = ramp(0x7C7C7C, 0x949494, 0xA8A8A8, 0xB8B8B8, 0xC8C8C8, 0xD8D8D8, 0xE8E8E8, 0xF6F6F6, 0xFFFFFF)


def limbs(seed):
    """Walks the way resources.py does and returns two limbs, and the twigs with the place where each grows out."""
    r = random.Random(seed)
    out = []
    for start in range(2):
        x, y = r.randrange(2, 14), 15 if start == 0 else r.choice((4, 8, 12))
        dx = r.choice((-1, 1)) if start == 0 else (1 if x < 8 else -1)
        if start:
            x = 0 if dx == 1 else 15
        limb, twigs = [], []
        for i in range(17):
            limb.append((x + .5, y + .5))
            r.choice((0, 1))   # the colour there, so that chance goes on as it does in that script
            if i % 3 == 2:
                tx, ty, td, twig = x, y, r.choice((-1, 1)), [(x + .5, y + .5)]
                for _ in range(r.randrange(2, 6)):
                    tx += td
                    ty -= r.choice((0, 1, 1))
                    r.choice((0, 1))
                    twig.append((tx + .5, ty + .5))
                twigs.append((i, twig))
            if start == 0:
                y -= 1
                if r.random() < .4: x += dx
            else:
                x += dx
                if r.random() < .45: y -= 1
        out.append((limb, twigs))
    return out


def thin_out(points, keep):
    """Leaves out most of the steps of a staircase, so that a line runs on evenly."""
    p = np.asarray(points, np.float64)
    picked = np.unique(np.round(np.linspace(0, len(p) - 1, max(2, len(p) // keep + 1))).astype(int))
    smooth = p.copy()
    smooth[1:-1] = (p[:-2] + p[1:-1] * 2 + p[2:]) / 4
    return smooth[picked]


def wood(seed):
    """All pieces of wood of one picture as lines with a thickness at both ends: the thin ones first."""
    r = random.Random(seed * 13)
    fine, twigs, thick = [], [], []
    for n, (limb, shoots) in enumerate(limbs(seed)):
        line = [(x + r.uniform(-.25, .25), y + r.uniform(-.25, .25)) for x, y in thin_out(limb, 3)]
        first, last = limb[0], limb[-1]
        if n == 0:   # runs out over the edges
            line[0], line[-1] = (first[0], 16.4), (last[0], -1.4)
        else:
            side = -1 if first[0] < 8 else 1
            line[0] = (8 + 8.4 * side, first[1])
            line[-1] = (8 - 9.4 * side, last[1])
        body = curve(line, steps=6)
        thick.append((body, .54 - .09 * n, .38 - .08 * n, 3.9 + n * .4))
        # where a limb leaves the picture, its thin end comes in on the other side
        p, way = body[-1], (body[-1] - body[-9]) / np.hypot(*(body[-1] - body[-9]))
        inside = np.array([p[0] % 16, 16.4]) if n == 0 else np.array([16.4 if p[0] < 8 else -.4, p[1]])
        bend = np.array([-way[1], way[0]]) * r.uniform(-.8, .8)
        tail = curve([inside, inside + way * 1.5 + bend * .3, inside + way * 2.9 + bend])
        twigs.append((tail, .34 - .05 * n, .12, 5))
        for sign in (-1, 1):
            at = tail[r.randrange(9, 14)]
            fine.append((np.array([at, at + way * 1.1 + np.array([-way[1], way[0]]) * sign * r.uniform(.5, .9)]), .13, .10, 5.8))
        for i, shoot in shoots:
            q = np.array(thin_out(shoot, 2))
            q[0] = body[np.hypot(*(body - q[0]).T).argmin()]
            for k in range(1, len(q)):
                q[k] += (r.uniform(-.3, .3), r.uniform(-.3, .3))
            twig = curve(q, steps=6)
            twigs.append((twig, .33, .13, 5.5))
            long = np.hypot(*(twig[-1] - twig[0]))
            for k in range(1 if long < 3 else 2):   # and still finer ones on it
                at = twig[int(len(twig) * r.uniform(.3, .85))]
                way = twig[-1] - twig[0]
                turn = math.atan2(way[1], way[0]) + (1 if k % 2 else -1) * r.uniform(.5, 1.0)
                size = r.uniform(1.1, 2.2)
                end = at + np.array([math.cos(turn), math.sin(turn)]) * size
                fine.append((np.array([at, (at + end) / 2 + (r.uniform(-.15, .15), r.uniform(-.2, .1)), end]), .13, .10, 6))
        for k in range(3):
            at = body[int(len(body) * (k + r.random()) / 3)]
            turn, size = -math.pi / 2 + r.uniform(-1.2, 1.2), r.uniform(1.2, 2.4)
            end = at + np.array([math.cos(turn), math.sin(turn)]) * size
            fine.append((np.array([at, (at + end) / 2 + (r.uniform(-.2, .2), 0), end]), .14, .10, 5.8))
    # and where one comes in, it grows out of the nearest wood on the other side, as a fork
    bodies = [b for b, _, _, _ in thick[:2]]
    for n, body in enumerate(bodies):
        p = body[0]
        inside = np.array([p[0], -.4]) if n == 0 else np.array([16.4 if p[0] < 8 else -.4, p[1]])
        every = np.vstack(bodies)
        every = every[(every[:, 1] > inside[1] + 1.2) & (every[:, 1] < 15) & (every[:, 0] > 1) & (every[:, 0] < 15)]
        root = every[np.hypot(*(every - inside).T).argmin()]
        way = np.array([0, -1]) if n == 0 else np.array([math.copysign(.9, inside[0] - 8), -.3])
        size = np.hypot(*(inside - root))
        arm = curve([root, mix(root, inside, .35) + way * size * -.10 + (0, size * .07), mix(root, inside, .7) + (0, -size * .05), inside])
        thick.insert(0, (arm, .36, .46 - .09 * n, 3.9 + n * .4))
        for k in range(int(size / 2.5)):
            at = arm[int(len(arm) * (k + r.uniform(.4, .9)) / (size // 2.5))]
            end = at + (r.uniform(-.9, .9), r.choice((-1, -1, 1)) * r.uniform(1, 1.9))
            fine.insert(0, (np.array([at, (at + end) / 2 + (r.uniform(-.2, .2), 0), end]), .14, .10, 5.8))
    return fine, twigs, thick


def branches(s, seed):
    im = blank(s)
    x, y = grid(s)
    r = np.random.default_rng(seed)
    fine, twigs, thick = wood(seed)
    if s == 2:
        fine = fine[::4]
    grain = r.random((16 * s, 16 * s))
    for group in (fine, twigs, thick):
        for points, r0, r1, base in group:
            line = Line(points, x, y)
            wide = np.maximum(mix(r0, r1, line.along), .52 / s)
            mask = line.far < wide
            lit = -(line.nx * .55 + line.ny * .83) / wide   # from -1 on the dark side to 1
            tone = np.full(x.shape, float(base))
            if r0 * s > .8:
                tone += np.where(wide * s > .8, lit * 2.9, 0)
            if r0 > .35 and s == 4 and base < 4.8:   # bark: long grooves and short pale bands across
                rows = (line.along * line.length * s).astype(int)
                groove = np.sin(line.side / wide * 4 + np.interp(line.along, np.linspace(0, 1, 9), r.random(9) * 5))
                tone += np.where((groove > .72) & (grain < .7), -1.5, 0)
                bands = r.random(rows.max() + 2)
                tone += np.where((bands[rows] < .16) & (np.abs(line.side) < wide * .7), 1.3, 0)
                tone += np.where((bands[rows] > .93), -1.2, 0)
            elif s == 4 and r0 > .3:   # buds and knots
                rows = (line.along * line.length * 1.6).astype(int)
                part = line.along * line.length * 1.6 % 1
                tone += np.where(part < .22, -1.3, 0)
            put(im, mask, tones(tone, BARK))
            end = points[-1]
            if s == 4 and (r0 < .15 or .3 < r0 <= .36) and base > 4.8:   # a bud at the tip
                put(im, np.hypot(x - end[0], y - end[1]) < (.85 if r0 < .15 else 1.0) / s, BARK[5 if r0 < .15 else 6])
    return im


def all_branches():
    for k in range(3):
        both(f'block/branches_{k}', branches, 40 + k)


# ---------------------------------------------------------------- cracks in river ice

ARMS = [(8, 8, 1, 0), (8, 8, -1, 0), (8, 8, 0, 1), (8, 8, 0, -1), (8, 8, 1, 1), (8, 8, -1, -1), (3, 12, 1, -1), (12, 4, 1, 1), (5, 3, -1, 1), (11, 12, -1, 1)]


def crack_lines():
    """The ways of the ten cracks in resources.py, as points."""
    r = random.Random(5)
    out = []
    for x, y, dx, dy in ARMS:
        way = []
        for _ in range(8):
            way.append((x + .5, y + .5))
            if 0 <= x + 1 < 16 and 0 <= y < 16: r.random()
            x += dx if dx else r.choice((-1, 0, 0, 1))
            y += dy if dy else r.choice((-1, 0, 0, 1))
        out.append(way)
    return out


def cracks(s, level):
    """Dark water shows in the gap, one lip of the ice catches the light, and pale planes run into the depth beside it."""
    count = (0, 3, 6, 10)[level]
    im = blank(s)
    x, y = grid(s)
    r = random.Random(900)
    dark, deep, pale, white = rgb(0x243C66), rgb(0x16284A), rgb(0xD6E6FF), rgb(0xF2F8FF)
    lines, side = [], []
    for i, way in enumerate(crack_lines()):
        p = np.array(way)[[0, 2, 3, 5, 7]]
        p[1:] += [(r.uniform(-.45, .45), r.uniform(-.45, .45)) for _ in range(4)]
        # a straight piece breaks into shorter ones
        q = [p[0]]
        for a, b in zip(p[:-1], p[1:]):
            n = (b - a)[::-1] * (1, -1)
            q += [a + (b - a) * r.uniform(.35, .65) + n * r.uniform(-.16, .16), b]
        lines.append(np.array(q))
        shoots = []
        for k in range(3):
            at = q[r.randrange(1, len(q) - 1)]
            turn = math.atan2(*(q[-1] - q[0])[::-1]) + r.choice((-1, 1)) * r.uniform(.5, 1.1)
            size = r.uniform(1.2, 3.0)
            mid = at + np.array([math.cos(turn), math.sin(turn)]) * size * .5
            turn += r.uniform(-.5, .5)
            shoots.append(np.array([at, mid, mid + np.array([math.cos(turn), math.sin(turn)]) * size * .5]))
        side.append(shoots)
    planes = blank(s)
    for i in range(count):
        line = Line(lines[i], x, y)
        older = level - (1 if i < 3 else 2 if i < 6 else 3)
        # planes beside the crack, broken off in slanting steps
        steps = np.interp(line.along * 6 % 1, (0, 1), (1, .35)) * (.5 + .5 * np.sin(np.floor(line.along * 6) * 2.4 + i * 1.7))
        wide = (1.4 + .7 * older) * steps * (1 - line.along * .55)
        which = 1 if i % 2 else -1
        plane = (line.side * which > 0) & (line.far < wide)
        put(planes, plane & (planes[..., 3] == 0), pale, 70)
        put(planes, plane & (line.far > wide - 1.1 / s), white, 120)
    im = planes
    for i in range(count):
        older = level - (1 if i < 3 else 2 if i < 6 else 3)
        for k, shoot in enumerate(side[i][:1 + older + (s == 4)]):
            line = Line(shoot, x, y)
            put(im, line.far < .5 / s, pale if k % 2 else dark, 200 if k % 2 else 230)
    for lip in (True, False):
        for i in range(count):
            older = level - (1 if i < 3 else 2 if i < 6 else 3)
            line = Line(lines[i], x, y)
            wide = np.maximum((.28 + .14 * older) * (1 - line.along * .8) + .05 * (older > 0), .5 / s)
            if lip:
                beside = Line(lines[i] + (1. / s, .6 / s), x, y)
                wave = np.sin(line.along * 23 + i * 2) + np.sin(line.along * 41 + i)
                put(im, (beside.far < wide) & (wave > -.35), np.where((wave > .9)[..., None], white, pale), 200)
            else:
                put(im, line.far < wide, dark, 230)
                put(im, line.far < wide - 1.0 / s, deep, 230)
    return im


def all_cracks():
    for level in (1, 2, 3):
        both(f'block/cracks_{level}', cracks, level)


# ---------------------------------------------------------------- hail and icicles

def hail_dust(s):
    """Small crushed grains of ice, pressed together. Each has a lit side, a shaded side and a dark seam below."""
    r = random.Random(77)
    colors = ramp(0xB4CCE4, 0xC8DCEE, 0xD6E6F5, 0xE6F1FB, 0xF4FAFF, 0xFFFFFF)
    x, y = grid(s)
    first, second = np.full(x.shape, 99.), np.full(x.shape, 99.)
    tone = np.zeros(x.shape)
    cells = 10
    for i in range(cells * cells):
        cx, cy = ((i % cells + .5 + r.uniform(-.42, .42)) * 16 / cells, (i // cells + .5 + r.uniform(-.42, .42)) * 16 / cells)
        size, turn, flat = r.choice((.8, .95, 1.1, 1.35)), r.uniform(0, math.pi), r.uniform(.72, 1)
        dx, dy = (x - cx + 8) % 16 - 8, (y - cy + 8) % 16 - 8
        u, v = dx * math.cos(turn) + dy * math.sin(turn), (dy * math.cos(turn) - dx * math.sin(turn)) / flat
        d = np.maximum(np.maximum(np.abs(u), np.abs(v)), (np.abs(u) + np.abs(v)) * .74) / size   # an eight-sided grain
        lit = -(dx * .55 + dy * .83) / size
        ridge = u * .5 - v * .3   # one facet is a little darker than the other
        t = r.choice((3.4, 4, 4.4, 4.8)) + np.where(lit > .22, 1, 0) - np.where(lit < -.30, 1, 0) - np.where(ridge > .22, .6, 0)
        near = d < first
        second = np.where(near, first, np.minimum(second, d))
        first, tone = np.where(near, d, first), np.where(near, t, tone)
    seam = second - first
    tone = np.where(seam < (.42 if s == 4 else .16) / s, 1.2, tone)
    tone = np.where((seam < .9 / s) & (shift(seam, 0, 1) < .9 / s) & (noise(s, 9, 5) > (.42 if s == 4 else .62)), tone - 1.4, tone)
    tone = np.where(first > 1.15, np.maximum(tone, 2.6), tone)
    glint = np.random.default_rng(7).random(x.shape) < .012
    im = blank(s)
    put(im, x < 99, tones(np.where(glint, 5, tone - .25 + (s == 2) * .2), colors))
    return im


def ball(im, s, cx, cy, size, seed, knobs=0., core=.42, colors=None):
    """A hailstone: a milky heart, clear and cloudy layers around it, light from the upper left."""
    x, y = grid(s, im.shape[1] // s, im.shape[0] // s)
    r = random.Random(seed)
    dx, dy = (x - cx) / size, (y - cy) / size
    angle = np.arctan2(dy, dx)
    waves = [(k, r.uniform(0, 6.28), r.uniform(.4, 1)) for k in (3, 5, 7)]
    d = np.hypot(dx, dy) * (1 + knobs * sum(a * np.sin(k * angle + p) for k, p, a in waves))
    mask = d < 1
    glow = np.hypot(dx + .34, dy + .40)
    tone = 8.5 - glow * 3.9 - np.clip(glow - 1, 0, 1) * 2.6          # the round shape
    wobble = d + .04 * np.sin(angle * 2 + r.uniform(0, 6)) + .025 * np.sin(angle * 5 + r.uniform(0, 6))
    edge = .55 / s / size
    tone = np.round(tone * 1.25) / 1.25
    for ring in (core, core + .26, core + .46):   # the layers
        tone -= np.where(np.abs(wobble - ring) < edge * 1.1, 1.15 if s == 4 else .8, 0)
    tone += np.where(wobble < core, .9, 0) + np.where((wobble > core + .26) & (wobble < core + .46), .5, 0)
    tone += np.where((d > .76) & (d < .92) & (dx * .62 + dy * .78 > .50), 1.6, 0)   # light that has gone through the ice
    tone -= np.where((d > 1 - 1.1 / s / size) & (dx * .6 + dy * .8 > .1), .9, 0)
    for _ in range(int(4 + 6 * (s == 4))):   # bubbles
        a, b = r.uniform(0, 6.28), r.uniform(.15, .8)
        bx, by = math.cos(a) * b, math.sin(a) * b
        spot = np.hypot(dx - bx, dy - by) < edge * (1.3 if s == 4 else .9)
        tone = np.where(spot, tone + r.choice((1.2, -1.1)), tone)
    shine = (np.abs(dx + .36) < .17) & (np.abs(dy + .44) < .10) | (np.abs(dx + .42) < .10) & (np.abs(dy + .40) < .17)
    tone = np.where(shine, 9, tone)
    put(im, mask, tones(tone, colors))


ICE = ramp(0x86A4C4, 0x96AECA, 0xA8C0DA, 0xBACEE4, 0xCCDDEF, 0xDAE8F6, 0xE8F2FC, 0xF4FAFF, 0xFFFFFF)


def hailstones(s):
    im = blank(s, 32, 32)
    for i, (core, seed) in enumerate(((.34, 3), (.42, 8), (.28, 21))):
        ball(im, s, i * 8 + 4, 4, 4.0, seed, .012, core, ICE)
    return im


def hailstone(s, kind):
    im = blank(s, 8, 8)
    ball(im, s, *((4, 4, 2.8, 31, .02, .40) if kind == 0 else (3.95, 3.95, 2.85, 47, .045, .34)), ICE)
    return im


def icicle(s):
    """Streaks that run down, with ripples across them, strings of air bubbles and thin cracks inside."""
    r, n = random.Random(44), np.random.default_rng(44)
    x, y = grid(s)
    colors = ramp(0x8EC0E4, 0xA8D4F2, 0xBADFF6, 0xCAE8FA, 0xDCF2FD, 0xF0FAFF, 0xFFFFFF)
    sway = (noise(s, (4, 3), 7) - .5) * .9 + (noise(s, (9, 4), 9) - .5) * .35
    u = x + sway * (.35 + y / 24)
    tone = np.full(x.shape, 2.4)
    at = -.3
    while at < 17:   # ribs of ice side by side, each with a dark and a bright edge
        wide = r.choice((.9, 1.2, 1.5, 1.9, 2.4))
        inside = (u >= at) & (u < at + wide)
        t = (u - at) / wide
        base, begin, end = r.choice((1.2, 1.8, 2.4, 3.0)), r.uniform(-12, 5), r.uniform(9, 26)
        shape = base + 1.5 * np.sin(np.clip(t, 0, 1) * math.pi) ** .8
        shape += np.where((t - .28) * wide > 0, 0, np.where((t - .28) * wide > -.30, 2.2, 0)) * ((y > begin) & (y < end))
        shape -= np.where((1 - t) * wide < .27, 1.4, 0)
        tone = np.where(inside, shape, tone)
        at += wide
    ripple = np.sin((y + (noise(s, (6, 4), 15) - .5) * 1.6) * 2 * math.pi / 1.6)
    if s == 4:
        tone += np.where(ripple > .55, .55, np.where(ripple < -.62, -.5, 0))
    tone += (noise(s, (7, 3), 23) - .5) * 1.8
    alpha = 237.5 - 3.2 * y
    for _ in range(13 if s == 4 else 7):   # bubbles, drawn out along the flow
        bx, by, size, long = r.uniform(0, 16), r.uniform(.5, 15.5), r.choice((.20, .25, .32)), r.uniform(1, 2.4)
        for k in range(r.choice((1, 1, 2, 3))):
            dx, dy = (x - bx + 8) % 16 - 8, (y - by) / long
            d = np.hypot(dx, dy)
            ring = d < size + .16
            tone = np.where(ring, 1.0 + (-(dx + dy) > .10) * 1.2, tone)
            tone = np.where(np.hypot(dx + .05, dy + .05) < size * .62, 6, tone)
            by += size * long * 2 + r.uniform(.3, .9)
            bx += r.uniform(-.1, .1)
            size *= .85
    for _ in range(6 if s == 4 else 4):   # cracks inside
        cx, cy, way, size = r.uniform(0, 16), r.uniform(1, 14), r.uniform(-.7, .7), r.uniform(.7, 1.5)
        line = curve([(cx - size * .5, cy - way), (cx, cy + r.uniform(-.2, .2)), (cx + size * .5, cy + way)], steps=4)
        for move in (-16, 0, 16):
            crack = Line(line + (move, 0), x, y)
            tone = np.where(crack.far < .5 / s, 5.6, tone)
            if s == 4:
                tone = np.where((crack.far >= .5 / s) & (crack.far < 1.4 / s) & (crack.side > 0), tone - .9, tone)
    im = blank(s)
    put(im, x < 99, tones(tone, colors), np.floor(alpha))
    return im


def all_ice():
    both('block/hail_dust', hail_dust)
    both('block/hailstones', hailstones)
    both('block/icicle', icicle)
    for k in (0, 1):
        both(f'particle/hailstone_{k}', hailstone, k)


# ---------------------------------------------------------------- jars with fireflies

GLASS = ramp(0x7394A2, 0x8CACB8, 0xA8C4CE, 0xBED6DE, 0xD6ECF2, 0xECF8FB, 0xFFFFFF)
CORK = ramp(0x6E4826, 0x875C34, 0xA07044, 0xB0804F, 0xBF8F5C, 0xCFA26F, 0xDEB888)
GRASS = ramp(0x33601F, 0x41762A, 0x4E8A34, 0x5E9A3C, 0x6FAA4A, 0x7FB858, 0x9ACC70)
METAL = ramp(0x43464C, 0x5A5E64, 0x7A7E84, 0x9A9EA4, 0xBCC0C6)
# deep, bright and middle light, as in resources.py
GLOWS = {'firefly': (0xC8E850, 0xF4FF8A, 0xE0F870), 'amber_firefly': (0xF0962C, 0xFFD890, 0xF8B858), 'blue_firefly': (0x58A8F8, 0xD8F4FF, 0x98D0FF), 'glowworm': (0x3CE08C, 0xD0FFE0, 0x84F4B4)}


def rounded(x, y, x0, y0, x1, y1, r):
    """How far outside a box with round corners a pixel is. Inside it is negative."""
    qx, qy = np.abs(x - (x0 + x1) / 2) - (x1 - x0) / 2 + r, np.abs(y - (y0 + y1) / 2) - (y1 - y0) / 2 + r
    return np.hypot(np.clip(qx, 0, None), np.clip(qy, 0, None)) + np.minimum(np.maximum(qx, qy), 0) - r


def jar(s, kind):
    im = blank(s)
    x, y = grid(s)
    one = 1 / s
    r = random.Random(61)
    # the side of the glass: thick walls, a lip above and a heavy bottom
    box = (x < 6) & (y < 7)
    hole = rounded(x, y, .80, 1.05, 5.20, 6.12, 1.05)
    wall = box & (hole > 0)
    tone = np.full(x.shape, 2.)
    tone = np.where(hole < one, 4.0, tone)                                   # the inner edge shines
    tone = np.where((hole < one) & (y > 5), 3.0, tone)
    tone = np.where((hole < one) & (x > 4.5) & (y > 1.6), 1.0, tone)
    tone = np.where((x < one) | (x > 6 - one), 1.2, tone)
    tone = np.where(y > 7 - one, .4, tone)
    tone = np.where((y > 6.5) & (y < 7 - one) & (x > 1.2) & (x < 3.4), 4.6, tone)
    tone = np.where(y < 1, 4.0, tone)
    tone = np.where(y < one, 5.0, tone)
    tone = np.where((y > 1 - one) & (y < 1), 1.6, tone)
    tone = np.where((y < .75) & (y > one) & ((x > .8) & (x < 2.2) | (x > 4.6) & (x < 5.0)), 6, tone)
    put(im, wall, tones(tone, GLASS))
    streak = np.abs(x - (1.62 - .10 * (y - 3))) < (.40 if s == 4 else .30)
    put(im, box & streak & (y > 1.5) & (y < 3.5), GLASS[6])
    put(im, box & streak & (y > 3.5 + one) & (y < 4.25), GLASS[5])
    thin = np.abs(x - (2.45 - .10 * (y - 3))) < .5 * one
    put(im, box & thin & (y > 1.5) & (y < 2.6), GLASS[5])
    glint = np.abs(x - 4.5 + (y - 5) * .25) < (.25 if s == 4 else .26)
    put(im, box & glint & (y > 4.6) & (y < 5.6), GLASS[6])
    # the top of the glass, with the round mouth that the cork sits in
    u, v = x - 6, y
    box = (u >= 0) & (u < 6) & (v < 6)
    hole = rounded(u, v, 1.0, 1.0, 5.0, 5.0, .9)
    tone = np.where(hole < one, 4.4, 2.2)
    tone = np.where((hole < one) & (u + v > 6.2), 1.0, tone)
    outer = np.minimum(np.minimum(u, 6 - u), np.minimum(v, 6 - v))
    tone = np.where(outer < one, np.where(u + v < 6, 3.2, 1.0), tone)
    tone = np.where((hole > one) & (outer > one) & (np.abs(u - v) < 1.1) & (u < 3), 5.4, tone)
    tone = np.where((hole > one) & (outer > one) & (np.abs(u - v) < .7) & (u > 3), 3.6, tone)
    put(im, box & (hole > 0), tones(tone, GLASS))
    # the cork from the side and from above
    grain = np.random.default_rng(9).random(x.shape)
    cloud = noise(s, 13, 31) * .7 + noise(s, 25, 32) * .3
    side, top = (x < 4) & (y >= 8) & (y < 10), (x >= 4) & (x < 8) & (y >= 8) & (y < 12)
    tone = 3.2 + (cloud - .5) * 2.6 - (x - 1.4) * .18
    tone = np.where(y < 8 + one, tone + 1.3, np.where(y > 10 - one, tone - 1.5, tone))
    put(im, side, tones(tone, CORK))
    u, v = x - 6, y - 10
    far = rounded(x, y, 4, 8, 8, 12, .01)
    tone = 4.0 + (cloud - .5) * 2.2
    tone = np.where(far > -one, np.where(u + v < 0, 5.2, 2.2), tone)
    round_ = np.abs(np.hypot(u, v) - 1.25) < .5 * one
    tone = np.where(round_ & (grain < .75) & (s == 4), tone - 1, tone)
    put(im, top, tones(tone, CORK))
    for _ in range(26 if s == 4 else 6):   # pores
        px, py = r.uniform(.3, 7.7), r.uniform(8.3, 11.7)
        pore = (np.abs(x - px) < r.choice((.5, 1)) * one) & (np.abs(y - py) < .5 * one)
        put(im, pore & (side | top), CORK[r.choice((0, 1, 1)) + (s == 2)])
    # grass in the jar, rooted at the bottom edge
    blades = [(8.2, 8.6, 10.2, .3), (8.9, 8.2, 9.7, .34), (9.3, 9.7, 8.75, .40), (9.9, 10.5, 10.4, .30), (10.3, 9.9, 9.8, .30), (10.9, 10.5, 10.0, .34), (11.4, 11.9, 9.9, .34), (12.0, 12.7, 8.8, .40), (12.5, 12.2, 10.2, .34), (12.75, 12.9, 10.8, .25), (8.5, 8.1, 11., .3)]
    ground = (x >= 8) & (x < 13) & (y >= 7) & (y < 12)
    put(im, ground & (y > 11.35 + noise(s, 11, 3) * .5), GRASS[1])
    for i, (root, tip, high, wide) in enumerate(blades):
        line = Line(curve([(root, 12.2), (root + (tip - root) * .25, (12.2 + high) / 2), (tip, high)], steps=5), x, y)
        mask = ground & (line.far < np.maximum(wide * (1 - line.along * .8), .5 * one))
        tone = (2.2, 3.2, 4.4, 3.6)[i % 4] + line.along * 1.6 + np.where(line.side * s > .4, -1.3, 0)
        put(im, mask, tones(tone, GRASS))
    deep, bright, mid = [rgb(c) for c in GLOWS[kind]]
    for (cx, cy), (inner, outer_) in zip(((10.5, 8.5), (11.5, 8.35), (8.5, 8.5)), ((mix(bright, rgb(0xFFFFFF), .4), mid), (bright, deep), (mix(bright, rgb(0xFFFFFF), .4), mid))):
        d = np.abs(x - cx) + np.abs(y - cy)
        put(im, ground & (d < 2.6 * one if s == 4 else (np.abs(x - cx) < .5) & (np.abs(y - cy) < .5)), outer_)
        put(im, ground & (d < 1.6 * one if s == 4 else (x < cx) & (x > cx - .5) & (np.abs(y - cy + .25) < .25)), inner)
    # two wires twisted into one, spread at the foot
    box = (x >= 13) & (y < 6)
    for sign in (1, -1):
        way = [(14.5 + sign * .30 * math.sin(v * 2.9), v) for v in np.arange(-.2, 4.5, .12)] + [(14.5 + sign * .75, 5.05), (14.5 + sign * 1.05, 5.5), (14.5 + sign * 1.15, 6.2)]
        line = Line(way, x, y)
        front = np.cos(y * 2.9) * sign > 0
        put(im, box & (line.far < (.26 if s == 4 else .25)) & ((im[..., 3] == 0) | front), tones(2.4 + np.where(line.nx < 0, 1.0, -1.0) + front * .6, METAL))
    return im


def all_jars():
    for kind in GLOWS:
        both(f'block/{kind}_jar', jar, kind)


# ---------------------------------------------------------------- mud and burnt ground

def smooth_field(flags, s, spread, wrap=False):
    """A picture of yes and no from the normal texture as a soft slope, to cut a round outline from."""
    big = np.repeat(np.repeat(flags.astype(np.float32), s, 0), s, 1)
    return cv2.GaussianBlur(np.pad(big, 16 * s, mode='wrap' if wrap else 'constant'), (0, 0), spread * s)[16 * s:-16 * s, 16 * s:-16 * s]


MUD = ramp(0x23170D, 0x2E1F13, 0x3B291A, 0x463120, 0x513A27, 0x5C432E, 0x6C5139, 0x84684D, 0xA38C72)
SKY = ramp(0x3C332C, 0x5A534D, 0x6E6A66, 0x7C7B7A, 0x8A8A8C, 0xA2A7AC, 0xC6D0D8)


def mud(s, n, k):
    old = read(f'block/mud_puddle_{n}_{k}').astype(int)
    solid = old[..., 3] > 0
    shine = solid & (old[..., 2] > 80)
    x, y = grid(s)
    seed = n * 50 + k * 7
    full = n == 3
    field = smooth_field(solid, s, .62, wrap=full) + (rough(s, 8, seed) - .5) * .42 + (noise(s, 16, seed + 5) - .5) * .16
    if not full:   # a pool always has a bank
        field = np.maximum(field, smooth_field(shine, s, 1.0) * 2.9)
    mask = field > .47
    # lumps and dents, with wrinkles where wet mud has slid
    push = [(noise(s, 5, seed + 20 + i) - .5) * 5 + (noise(s, 11, seed + 22 + i) - .5) * 1.8 for i in (0, 1)]
    wrinkle = 1 - np.abs(noise(s, 11, seed + 1, push=push) * 2 - 1)
    fine = 1 - np.abs(noise(s, 19, seed + 6, push=push) * 2 - 1)
    high = (noise(s, 6, seed + 2, push=push) + noise(s, 13, seed + 4, push=push) * .5) * .95 + wrinkle * .46 + (fine * .34 if s == 4 else 0) + noise(s, 21, seed + 3) * .20
    wide = cv2.GaussianBlur(np.pad(smooth_field(shine, s, .55), 8 * s), (0, 0), sigmaX=.75 * s, sigmaY=.30 * s)[8 * s:-8 * s, 8 * s:-8 * s]
    pool = wide * 1.95 + (rough(s, 9, seed + 9) - .5) * 1.15 * (wide > .02)
    level = .42
    high = high - np.clip(pool, 0, .6) * .8
    if not full:
        high += np.clip(field - .47, 0, .25) * 1.4
    step = max(1, s // 2)
    slope = (shift(high, step, step) - shift(high, -step, -step)) * -1.0 + (shift(high, 0, step) - shift(high, 0, -step)) * -.8
    tone = 3.0 + np.clip(slope * (4.6 if s == 4 else 3.6), -1.9, 1.9) + (high - high.mean()) * .8
    tone += np.where(slope > .46, .8, 0)   # gloss
    if not full:   # thin and drier towards the edge, dark below
        rim = mask & ~(shift(mask, 0, -1, False) & shift(mask, -1, 0, False))
        tone += np.where(field < .62, .5, 0)
        tone = np.where(rim, 1.4, tone)
    grit = np.random.default_rng(seed).random(x.shape)
    tone = np.where(grit > .985, tone - 1.6, np.where(grit < .02, tone + 1.5, tone))
    if n < 3:   # drops that have been thrown out of the puddle
        r = random.Random(seed)
        for _ in range(40):
            cx, cy, size = r.uniform(.8, 15.2), r.uniform(.8, 15.2), r.choice((.22, .30, .42))
            d = np.hypot(x - cx, y - cy)
            spot = (d < size) & ~mask
            around = field[min(16 * s - 1, int(cy * s)), min(16 * s - 1, int(cx * s))]
            if .06 < around < .34 and spot.any():
                tone = np.where(spot, np.where(y > cy + size * .3, 2, 4.4), tone)
                mask = mask | spot
    im = blank(s)
    put(im, mask, tones(tone, MUD))
    # water in the dents: the bank throws a shadow on its upper edge, the rest is a flat piece of sky with a few streaks
    water = mask & (pool > level) & shift(mask, 0, 1) & shift(mask, 0, -1)
    damp = mask & (pool > level - .13) & ~water
    put(im, damp, tones(np.minimum(tone, 2.4), MUD))
    put(im, shift(water, 0, 1) & mask & ~water, MUD[6])
    deep = np.zeros(x.shape)
    for i in range(1, 16 * s):   # how far below the upper bank
        deep[i] = np.where(water[i], deep[i - 1] + 1 / s, 0)
    wave = np.sin(y * 4.4 + noise(s, (3, 7), seed + 4) * 8)
    look = np.clip(.2 + deep * 1.7, 0, 2.5) + np.where(wave > .2, .7, 0) + np.where((wave > .80) & (deep > .6), 1.0, 0)
    put(im, water, tones(look, SKY))
    shadow = water & (deep < .6)
    for py, px in zip(*np.nonzero(shine & (old[..., 0] > 120))):
        put(im, water & ~shadow & (np.abs(x - px - .6) < .75) & (np.abs(y - py - .75) < .5 / s + .02), SKY[5])
    return im


def scorched(s):
    """Baked ground that has split into plates, with soot in the gaps, flakes of ash and charred stalks."""
    x, y = grid(s)
    r = random.Random(21)
    colors = ramp(0x0E0B09, 0x15100D, 0x1E1712, 0x271D16, 0x2F231A, 0x3A2A1E, 0x483628, 0x57473A)
    ash = ramp(0x3A3633, 0x4A4643, 0x5A5551, 0x726C67, 0x8E8882)
    wx, wy = x + (rough(s, 5, 3) - .5) * 3.4, y + (rough(s, 5, 4) - .5) * 3.4
    first, second, tone = np.full(x.shape, 99.), np.full(x.shape, 99.), np.zeros(x.shape)
    for i in range(30):
        cx, cy = (i % 5 + r.uniform(.1, .9)) * 16 / 5, (i // 5 + r.uniform(.1, .9)) * 16 / 6
        dx, dy = (wx - cx + 8) % 16 - 8, (wy - cy + 8) % 16 - 8
        d = np.hypot(dx, dy)
        near = d < first
        second = np.where(near, first, np.minimum(second, d))
        tone = np.where(near, r.choice((2.6, 3, 3.3, 3.7, 4.2)) - (dx * .55 + dy * .8) * .34, tone)
        first = np.where(near, d, first)
    gap = second - first
    grit = noise(s, 31, 8) * .6 + np.random.default_rng(3).random(x.shape) * .4
    tone += (rough(s, 4, 11) - .5) * 3.6 + (noise(s, 13, 12) - .5) * 1.6 + np.where(grit > .68, .9, np.where(grit < .30, -.9, 0))
    broken = noise(s, 6, 17) * .7 + noise(s, 13, 18) * .3   # the cracks do not run everywhere
    gap = np.where(broken < .47, 1, gap)
    below, above = shift(gap, 0, 1), shift(gap, 0, -1)
    crack = gap < (.22 if s == 4 else .26)
    tone = np.where(~crack & (below < .20), tone + 1.5, tone)   # plates are lit at their upper edge
    tone = np.where(~crack & (above < .20), tone - .9, tone)
    tone = np.where(crack, .3 + (grit > .6), tone)
    im = blank(s)
    put(im, x < 99, tones(tone, colors))
    for i in range(15):   # charred stalks
        cx, cy, turn, size = r.uniform(0, 16), r.uniform(0, 16), r.uniform(0, math.pi), r.uniform(.9, 2.1)
        dx, dy = math.cos(turn) * size / 2, math.sin(turn) * size / 2
        bend = r.uniform(-.25, .25)
        for mx in (-16, 0, 16):
            for my in (-16, 0, 16):
                if not (-3 < cx + mx < 19 and -3 < cy + my < 19):
                    continue
                line = Line([(cx + mx - dx, cy + my - dy), (cx + mx + dy * bend, cy + my - dx * bend), (cx + mx + dx, cy + my + dy)], x, y)
                put(im, (line.far < .34) & (line.ny > 0), colors[0])
                put(im, line.far < (.24 if s == 4 else .26), np.where((line.ny < 0)[..., None], colors[6 if i % 3 else 7], colors[1]))
    old = read('block/scorched_earth').astype(int)
    for py, px in zip(*np.nonzero(old[..., 2] > 60)):   # ash where the grey dots are
        for k in range(6 if s == 4 else 3):
            cx, cy, size = px + .5 + r.uniform(-1, 1) * (k > 0), py + .5 + r.uniform(-1, 1) * (k > 0), .52 if k == 0 else r.choice((.16, .26))
            dx, dy = (x - cx + 8) % 16 - 8, (y - cy + 8) % 16 - 8
            flake = np.abs(dx) * r.uniform(.8, 1.2) + np.abs(dy) * r.uniform(1., 1.5) < size
            put(im, flake, tones(2.2 - (dx * .5 + dy) * 2.4, ash))
            put(im, shift(flake, 0, 1) & ~flake, colors[0])
    return im


def all_ground():
    for n in (1, 2, 3):
        for k in (0, 1):
            both(f'block/mud_puddle_{n}_{k}', mud, n, k)
    both('block/scorched_earth', scorched)


# ---------------------------------------------------------------- the snowdrop

PLANT = ramp(0x33601F, 0x41762A, 0x4E8A34, 0x5E9A3C, 0x6FAA4A, 0x7FB858, 0x97C972, 0xB2DC90)
BELL = ramp(0x9DB4AC, 0xBACBC4, 0xD6E2DC, 0xECF3EE, 0xFFFFFF)


def snowdrop(s):
    im = blank(s)
    x, y = grid(s)
    one = 1 / s

    def strap(points, wide, base, point=.25, rib=True):
        """A long leaf with a pale rib and a blunt tip."""
        line = Line(curve(points), x, y)
        size = wide * np.clip((1 - line.along) / point, 0, 1) ** .6 * (.72 + .28 * np.clip(line.along * 4, 0, 1))
        mask = line.far < np.maximum(size, .5 * one * (line.along < .97))
        lit = -(line.nx * .55 + line.ny * .6)
        tone = base + np.where(lit > 0, .9, -.6) + line.along * 1.3
        if rib and s == 4:
            tone = np.where(np.abs(line.side) < .5 * one, tone + 1.5, tone)
            tone = np.where((line.far > size - one) & (lit < 0), tone - 1.3, tone)
            tone = np.where((np.abs(line.side) > .5 * one) & (np.sin(line.along * line.length * 5 + line.side * 5) > .93), tone - .8, tone)
        put(im, mask, tones(tone, PLANT))

    strap([(8.1, 16.3), (7.2, 13.4), (6.2, 11.4), (5.5, 10.4)], .46, 1.6)
    strap([(9.5, 16.3), (10.4, 13.8), (11.2, 12.1), (11.6, 11.3)], .42, 1.6)
    stems = ([(8.75, 16.4), (8.85, 11), (8.55, 7), (7.9, 4.4), (6.9, 2.75), (6.1, 2.3), (5.55, 2.75), (5.45, 3.7)],
             [(9.35, 16.4), (9.45, 11), (9.85, 7.6), (10.7, 5.4), (11.8, 3.9), (12.7, 3.35), (13.35, 3.8), (13.5, 4.7)])
    for i, way in enumerate(stems):
        line = Line(curve(way), x, y)
        wide = np.maximum(.50 - .28 * line.along, .55 * one)
        lit = -(line.nx * .8 + line.ny * .4)
        tone = 3.0 + i * .3 + np.where(lit > wide * .25, 1.5, 0) - np.where(lit < -wide * .4, 1.2, 0) + line.along * .8
        put(im, line.far < wide, tones(tone, PLANT))
    # the sheath from which each flower hangs
    for points in ([(7.4, 3.55), (6.95, 2.4), (6.3, 1.45), (5.75, 1.15)], [(11.5, 4.3), (12.0, 3.4), (12.6, 2.75), (13.2, 2.5)]):
        strap(points, .34, 3.6, .5, False)
    strap([(7.9, 16.3), (6.0, 14.4), (4.2, 12.2), (2.9, 10.2), (2.3, 8.9)], .74, 3.1)
    strap([(9.7, 16.3), (11.0, 14.5), (12.4, 12.4), (13.3, 10.9), (13.8, 9.8)], .66, 3.1)
    sheath = (np.abs(x - 9) < .85 - (16 - y) * .12) & (y > 13.3 + np.abs(x - 9) * .8)
    put(im, sheath & (im[..., 3] > 0), tones(5.4 - (x - 8.5) * 2 + (y - 14.5) * -.4, PLANT))

    def bell(cx, cy):
        """Three long white petals around a short cup that has a green mark."""
        def petal(points, base, side):
            outline = curve([(cx + a, cy + b) for a, b in points], True)
            mask = area(outline, s)
            depth = edge_distance(mask, s)
            tone = base - np.clip((x - cx) * .55 + (y - cy - 1.6) * .28, -1.2, 1.4)
            tone = np.where((depth < one) & ((x - cx) * side > 0 if side > 0 else y > cy + 2.9), tone - 1.0, tone)
            if s == 4:   # fine folds along the petal
                fold = np.abs((x - cx - side * .85 + (y - cy - 2) * -side * .13)) < .5 * one
                tone = np.where(fold & (y > cy + 1.1) & (y < cy + 3.3), tone - .8, tone)
            put(im, mask, tones(tone, BELL))
        cup = area(curve([(cx - .75, cy + .6), (cx + .75, cy + .6), (cx + .95, cy + 2.2), (cx + .45, cy + 3.15), (cx, cy + 2.8), (cx - .45, cy + 3.15), (cx - .95, cy + 2.2)], True), s)
        put(im, cup, tones(1.3 - (x - cx) * .5 + (y - cy > 2.2) * 1.0, BELL))
        mark = cup & (np.abs(np.abs(x - cx) * 1.0 - (2.55 - (y - cy))) < .30) & (y - cy > 1.7)
        put(im, mark, tones(4.2 - (x - cx), PLANT))
        petal([(-.05, .25), (.75, .45), (1.45, 1.45), (1.78, 2.7), (1.62, 3.75), (1.32, 4.05), (1.02, 3.4), (.80, 2.5), (.42, 1.4)], 3.1, 1)
        petal([(.05, .25), (-.75, .45), (-1.45, 1.45), (-1.78, 2.7), (-1.60, 3.75), (-1.30, 4.05), (-1.0, 3.4), (-.78, 2.5), (-.40, 1.4)], 3.9, -1)
        seed = np.hypot((x - cx) / .50, (y - cy - .12) / .62)
        put(im, seed < 1, tones(3.6 - (x - cx) * 2.6 - (y - cy) * 1.2, PLANT))

    bell(5.45, 3.85)
    bell(13.5, 4.85)
    return im


# ---------------------------------------------------------------- what floats in the air

GREY = ramp(0x8E8E8E, 0xAAAAAA, 0xBEBEBE, 0xCDCDCD, 0xDADADA, 0xE4E4E4, 0xEEEEEE, 0xF7F7F7, 0xFFFFFF)


def autumn_leaf(s, i):
    """Whole leaves in grey, which take their colour from the tree they fall from."""
    h = Heap(s)
    kind, cx, cy, size, pose = (('linden', 3.75, 3.55, 4.25, (-.72, .12, .95, .95)), ('maple', 3.75, 3.5, 4.35, (.10, -.05, .86, .86)), ('oak', 3.95, 3.6, 4.1, (-1.02, -.16, .98, .98)))[i]
    h.leaf(cx + 4, cy + 4, kind, size, random.Random(5 + i), 5.1, 0, 0, pose)
    return h.picture(GREY[None], .25)[4 * s:12 * s, 4 * s:12 * s]


def petal(s, i):
    """Petals of a cherry with a notch at the tip: one from the front, one lying aslant, one folded."""
    colors = ramp(0xE29CB9, 0xEDB0CA, 0xF6C4D8, 0xFBD5E4, 0xFFE4EE, 0xFFF2F7, 0xFFFFFF)
    x, y = grid(s, 8, 8)
    cx, cy, turn, wide, long = ((3.5, 3.55, .08, 1.0, 1.0), (3.1, 3.75, -.62, 1.06, .94), (3.55, 2.95, .35, .74, .96))[i]
    shape = [(0, 2.45), (.55, 1.75), (1.25, .55), (1.62, -.75), (1.35, -1.75), (.72, -2.2), (.30, -2.05), (0, -1.55), (-.30, -2.05), (-.72, -2.2), (-1.35, -1.75), (-1.62, -.75), (-1.25, .55), (-.55, 1.75)]
    c, d = math.cos(turn), math.sin(turn)
    outline = curve([(cx + (u * wide * .93 * c - v * long * .93 * d), cy + (u * wide * .93 * d + v * long * .93 * c)) for u, v in shape], True, 5)
    mask = area(outline, s, 8, 8)
    u, v = (x - cx) * c + (y - cy) * d, (y - cy) * c - (x - cx) * d
    tone = 3.4 - v * .70 - u * .45 + np.clip(.5 - np.abs(u + .35) * .8, 0, 1) * 1.1
    depth = edge_distance(mask, s)
    if s == 4:   # fine veins that spread from the foot
        fan = np.arctan2(u, 2.9 - v)
        tone -= np.where((np.abs(np.sin(fan * 11)) < .24) & (v > -1.5) & (v < 1.7) & (depth > .2), .9, 0)
    rim = depth < 1 / s
    tone += np.where(rim & (u * .5 + v * .6 < -.2), 1.3, 0) - np.where(rim & (u * .5 + v * .6 > .35), 1.3, 0)
    if i == 2:   # the folded half is darker and has a bright crease
        tone += np.where(u > .28, -1.5, np.where(u > .28 - 1 / s, 1.6, 0))
    im = blank(s, 8, 8)
    put(im, mask, tones(tone, colors))
    return im


def fluff(s, i):
    """Cotton with loose hairs, or a little star of hairs that carries a seed."""
    colors = ramp(0xC9D2D4, 0xDCE3E4, 0xE8ECEC, 0xF4F7F7, 0xFFFFFF)
    x, y = grid(s, 8, 8)
    r = random.Random(70 + i)
    im = blank(s, 8, 8)

    def hair(points, tone):
        line = Line(curve(points, steps=6), x, y)
        put(im, line.far < .5 / s, colors[tone])

    if i == 1:
        cx, cy = 3.5, 3.5
        for k in range(11 if s == 4 else 8):
            a = k * 2 * math.pi / (11 if s == 4 else 8) + (r.uniform(-.2, .2) if s == 4 else math.pi / 8)
            long = r.uniform(2.1, 3.0)
            ex, ey = cx + math.cos(a) * long, cy + math.sin(a) * long
            mx, my = cx + math.cos(a + .16) * long * .5, cy + math.sin(a + .16) * long * .5
            hair([(cx, cy), (mx, my), (ex, ey)], 2 + k % 3)
            if s == 4:
                for side in (-1, 1):
                    b = a + side * r.uniform(.5, .9)
                    hair([(mx, my), (mx + math.cos(b) * .45, my + math.sin(b) * .45), (mx + math.cos(b) * .9, my + math.sin(b) * .9)], 2 + (side > 0))
        put(im, np.hypot(x - cx, y - cy) < .62, tones(3.8 - (x - cx + y - cy) * 1.3, colors))
        return im
    cx, cy, size = ((3.75, 3.45, 1.95), (3.6, 3.3, 1.25))[i // 2]
    for k in range(int((26 if s == 4 else 9) * size / 2)):   # hairs all around
        a = r.uniform(0, 6.28)
        b, long = a + r.uniform(-.9, .9), size * r.uniform(1.15, 1.62) * (1 if s == 4 else .86)
        hair([(cx + math.cos(a) * size * .5, cy + math.sin(a) * size * .5), (cx + math.cos((a + b) / 2) * size * 1.0, cy + math.sin((a + b) / 2) * size * 1.0), (cx + math.cos(b) * long, cy + math.sin(b) * long)], r.choice((2, 3, 3, 4)))
    lump = np.hypot(x - cx, (y - cy) * 1.08) + (noise(s, 5, 41 + i, 8, 8) - .5) * .9 + (noise(s, 11, 43 + i, 8, 8) - .5) * .8
    mask = lump < size * .93
    swirl = noise(s, 7, 47 + i, 8, 8) * .6 + noise(s, 13, 48 + i, 8, 8) * .4
    tone = 3.7 - ((x - cx) * .4 + (y - cy) * .6) * .55 + np.where(np.abs(swirl - .5) < .045, -1.3, 0) + (swirl - .5) * 1.4
    put(im, mask, tones(tone, colors))
    return im


def gossamer(s, i):
    """Threads of a spider that twist around each other, with a few specks of light."""
    colors = ramp(0xD2DADC, 0xE8ECEC, 0xFFFFFF)
    ways = ([(1.2, .9), (2.4, 2.4), (4.2, 3.4), (5.8, 4.4), (7.7, 5.8)], [(.1, 5.7), (1.6, 5.2), (3.2, 4.1), (5.0, 3.2), (7.8, 2.2)], [(3.2, .1), (4.5, 1.5), (4.6, 3.0), (3.5, 4.6), (2.6, 6.2), (2.4, 7.9)])[i]
    x, y = grid(s, 8, 8)
    r = random.Random(90 + i)
    im = blank(s, 8, 8)
    middle = curve(ways, steps=10)
    way = np.gradient(middle, axis=0)
    across = np.stack([-way[:, 1], way[:, 0]], 1) / np.hypot(*way.T)[:, None]
    t = np.linspace(0, 1, len(middle))
    for k in range(3 if s == 4 else 2):
        phase, waves, wide = r.uniform(0, 6.28), r.uniform(2.2, 4.4), (.12, .42, .62)[k]
        off = np.sin(t * waves * math.pi + phase) * wide
        end = len(middle) - (0 if k == 0 else r.randrange(4, 14))
        line = Line((middle + across * off[:, None])[(0 if k == 0 else r.randrange(3, 10)):end], x, y)
        glint = np.sin(line.along * 31 + phase * 3)
        put(im, line.far < .55 / s, np.where((glint > -.3)[..., None], colors[2], colors[1]))
    if s == 4:   # one loose end, and dew
        at = middle[len(middle) // 2 + 4]
        put(im, Line(curve([at, at + (.5, .9), at + (1.4, 1.2)]), x, y).far < .5 / s, colors[1])
        for k in (9, 21, 33):
            put(im, np.abs(x - middle[k % len(middle), 0]) + np.abs(y - middle[k % len(middle), 1]) < .42, colors[2])
    return im


def sand(s, i):
    """A few sharp grains, each with a lit and a shaded facet."""
    colors = ramp(0xB4B4B4, 0xC8C8C8, 0xD8D8D8, 0xECECEC, 0xFFFFFF)
    x, y = grid(s, 8, 8)
    r = random.Random(110 + i)
    im = blank(s, 8, 8)
    grains = ([(2.65, 2.75, .82), (3.75, 3.35, .85), (4.5, 5.5, .60)], [(2.5, 1.5, .62), (3.6, 3.45, .70), (4.5, 4.2, .74), (1.5, 5.5, .58)])[i]
    if s == 4:
        grains = grains + [(r.uniform(1, 6), r.uniform(1, 6), .20) for _ in range(3)]
    for cx, cy, size in grains:
        n = r.choice((5, 6, 6, 7))
        a = r.uniform(0, 1)
        outline = [(cx + math.cos(a + k * 6.2832 / n) * size * r.uniform(.8, 1.05), cy + math.sin(a + k * 6.2832 / n) * size * r.uniform(.75, 1.0)) for k in range(n)]
        mask = area(outline, s, 8, 8) if size > .3 else np.hypot(x - cx, y - cy) < .22
        dx, dy = x - cx, y - cy
        facet = np.where(dy * .9 + dx * .5 < -.05 * size, 4, np.where(dx - dy * .4 > .05, 1.4, 2.6))
        facet = np.where((np.hypot(dx + size * .3, dy + size * .35) < .18), 4, facet)
        put(im, mask, tones(facet if size > .3 else np.full(x.shape, 3.), colors))
    return im


def firefly(s):
    """A soft round light with a bright heart."""
    x, y = grid(s)
    d = np.hypot(x - 8, y - 8)
    halo = 120 * np.clip(1 - (d - 2.1) / 5.5, 0, 1) ** 2
    heart = np.clip((2.75 - d) / .85, 0, 1)
    heart = heart * heart * (3 - 2 * heart)
    alpha = np.where(d < 2.1, 120, halo) * (1 - heart) + 255 * heart
    im = blank(s)
    im[..., :3] = mix(rgb(0xFFFFBE), rgb(0xFFFFEB), heart[..., None])
    im[..., :3] = np.where((d < 1.35)[..., None], rgb(0xFFFFF6), im[..., :3])
    im[..., 3] = np.floor(alpha)
    im[im[..., 3] < 1] = 0
    return im


def all_floating():
    both('block/snowdrop', snowdrop)
    for i in (0, 1, 2):
        both(f'particle/autumn_leaf_{i}', autumn_leaf, i)
        both(f'particle/petal_{i}', petal, i)
        both(f'particle/fluff_{i}', fluff, i)
        both(f'particle/gossamer_{i}', gossamer, i)
    for i in (0, 1):
        both(f'particle/sand_{i}', sand, i)
    both('particle/firefly', firefly)


# ---------------------------------------------------------------- butterflies: the right wings, with half of the body at the left edge

FORE = [(.45, 1.45), (2.2, .62), (4.4, .16), (6.5, .14), (7.6, .50), (7.92, 1.15), (7.72, 2.2), (7.2, 3.2), (6.55, 4.05), (5.4, 4.25), (3.6, 4.0), (1.7, 3.5), (.45, 2.9)]
HIND = [(.45, 2.8), (2.2, 3.0), (4.3, 3.5), (6.0, 4.1), (6.75, 5.0), (6.62, 6.1), (5.8, 7.2), (4.4, 7.86), (2.9, 7.86), (1.7, 7.1), (.95, 5.7), (.4, 4.2)]


class Wing:
    """One wing with everything a pattern needs to know: how deep inside a spot lies, how far from the outer margin, between which veins."""

    def __init__(self, s, outline, margin, root, cell, count, steps=6):
        x, y = grid(s, 8, 8)
        self.s, self.x, self.y = s, x, y
        smooth = curve(outline, True, steps)
        self.mask = area(smooth, s, 8, 8)
        self.depth = np.abs(Line(np.vstack([smooth, smooth[:1]]), x, y).far)
        edge = smooth[margin[0] * steps:margin[1] * steps + 1]
        out = Line(edge, x, y)
        self.out, self.run = out.far, out.along     # distance from the outer margin, and the place along it
        self.count = count
        self.part = self.run * count % 1            # 0 and 1 lie on veins, .5 in the middle between two
        self.field = np.floor(self.run * count)
        self.near = np.hypot(x - root[0], y - root[1])
        # veins: the two sides of the long cell, its end, and the rays from it to the margin
        far = np.full(x.shape, 99.)
        length = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(edge, axis=0).T))])
        upper, lower = cell
        for line in ([root, upper], [root, lower], [upper, lower]):
            far = np.minimum(far, Line(line, x, y).far)
        for k in range(1, count):
            at = np.interp(k / count * length[-1], length, np.arange(len(edge)))
            i = min(int(at), len(edge) - 2)
            end = edge[i] + (edge[i + 1] - edge[i]) * (at - i)
            begin = mix(np.array(upper), np.array(lower), min(1, max(0, (k - 1) / max(1, count - 2))))
            far = np.minimum(far, Line([begin, end], x, y).far)
        self.vein = far < .5 / s

    def spot(self, x, y, size, tall=1.):
        if self.s == 2 and size < .75:   # small spots sit squarely on the few pixels there are
            if size < .36:
                x, y, size, tall = math.floor(x * 2) / 2 + .25, math.floor(y * 2) / 2 + .25, .2, 1
            else:
                x, y, size, tall = round(x * 2) / 2, round(y * 2) / 2, .5, 1
        return np.hypot(self.x - x, (self.y - y) / tall) < size


def eye(im, wing, x, y, size, rings):
    """Rings one inside the other, the widest first."""
    if wing.s == 2:
        x, y = round(x * 2) / 2, round(y * 2) / 2
        if len(rings) > 4:
            parts = ((x, y, 1.3, rings[0][1]), (x, y, .85, min(rings[1][1], rings[2][1], key=lambda c: luma(rgb(c)))), (x, y, .5, rings[3][1]), (x - .25, y - .25, .2, rings[4][1]))
        else:
            parts = ((x, y, .5, rings[-2][1]), (x - .25, y - .25, .2, rings[-1][1]))
        for cx, cy, r, color in parts:
            put(im, wing.mask & (np.hypot(wing.x - cx, wing.y - cy) < r), rgb(color))
        return
    for share, color, (dx, dy) in rings:
        put(im, wing.mask & wing.spot(x + dx * size, y + dy * size, max(size * share, .55 / wing.s)), rgb(color))


def insect(s, kind):
    x, y = grid(s, 8, 8)
    im = blank(s, 8, 8)
    r = np.random.default_rng(300 + kind)
    grain = r.random(x.shape)
    fore, hind = [list(FORE), list(HIND)]
    if kind == 0:      # the comma-like corner of a peacock wing
        fore[4:9] = [(7.45, .42), (7.85, 1.0), (7.35, 2.0), (7.15, 3.2), (6.6, 4.05)]
        hind[4:6] = [(6.9, 5.1), (6.45, 6.2)]
    elif kind == 1:    # drawn out to a point
        fore[3:8] = [(6.2, .42), (7.6, .10), (7.80, .75), (7.45, 2.0), (7.1, 3.2)]
        hind[4:7] = [(6.6, 4.9), (6.95, 6.0), (5.8, 7.1)]
    elif kind == 4:    # a tail
        hind[4:10] = [(6.7, 4.9), (6.55, 5.9), (5.9, 6.75), (5.62, 7.98), (4.95, 7.98), (4.75, 7.15)]
        hind[10:] = [(3.6, 7.2), (2.2, 6.9), (1.15, 5.8), (.4, 4.2)]
    elif kind == 6:    # a moth folds them flat, the fore wing is long
        fore[7:11] = [(7.3, 3.1), (6.75, 4.2), (5.4, 4.6), (3.6, 4.5)]
    a = Wing(s, fore, (4, 8), (.5, 2.1), ((4.0, 1.35), (3.8, 2.7)), 7)
    b = Wing(s, hind, (3, 8), (.6, 3.5), ((3.4, 4.5), (2.6, 5.5)), 7)
    one = 1 / s

    def base(w, colors, level, veins=-1.0, dust=.10, lift=.5):
        """The ground colour: darker at the root, with rows of scales, and veins."""
        rays = np.arctan2(w.y - 2.6, w.x + .4)
        scales = np.sin(rays * 46 + w.near * .8) * .22 + np.sin(w.near * 9.5) * .12
        tone = level + lift * np.clip(w.near / 3.4 - 1, -1, .6) + scales + np.where(grain < dust, -.8, np.where(grain > 1 - dust, .7, 0))
        if s == 4:
            tone = np.where(w.vein, tone + veins, tone)
        put(im, w.mask, tones(tone, colors))

    def rim(w, colors):
        """A thin dark line right at the edge, lighter where the light falls on it."""
        edge = w.mask & ~(shift(w.mask, 1, 0, False) & shift(w.mask, -1, 0, False) & shift(w.mask, 0, 1, False) & shift(w.mask, 0, -1, False))
        upper = edge & ~shift(w.mask, 0, 1, False)
        put(im, edge, colors[0])
        put(im, upper, colors[1])

    def under(w):
        """The shadow of the fore wing on the hind wing."""
        near = (shift(w.mask, 0, 1, False) | shift(w.mask, 0, 2 if s == 4 else 1, False)) & ~w.mask & (im[..., 3] > 0)
        im[near, :3] *= .70

    if kind == 0:
        red = ramp(0x7E2618, 0xA23020, 0xC8402A, 0xD8573A, 0xE57450)
        brown = ramp(0x38150E, 0x5A2418, 0x74382A)
        for w in (b, a):
            base(w, red, 2.0)
            band = w.mask & (w.out < .72 + .10 * np.sin(w.run * 40))
            put(im, band, tones(1 + (grain - .5) * 1.4, brown))
            put(im, w.mask & (np.abs(w.out - .42) < .5 * one) & (w.part > .25) & (w.part < .75), rgb(0x8E5240))
            rim(w, brown)
            if w is b:
                put(im, w.mask & (w.near < 2.2) & (grain < .75 - w.near * .25), brown[1])
                eye(im, w, 4.55, 5.75, 1.22, ((1, 0xB49A80, (0, 0)), (.80, 0x1E1418, (0, 0)), (.56, 0x3E62B8, (.04, 0)), (.40, 0x6C9CF0, (-.05, -.08)), (.16, 0xD4E6FF, (-.12, -.16))))
                under(a)
        put(im, a.mask & (a.y < 1.15 + a.x * .02) & (np.abs(a.x - 2.5) < .48), brown[0])
        put(im, a.mask & (a.y < 1.35) & (np.abs(a.x - 3.35) < .34), rgb(0xE8C070))
        put(im, a.mask & (a.y < 1.65 - np.abs(a.x - 4.2) * .5) & (np.abs(a.x - 4.2) < .55), brown[0])
        eye(im, a, 5.75, 1.75, 1.25, ((1, 0xE8C070, (0, 0)), (.84, 0x8E2E22, (.08, .06)), (.62, 0x2E1A26, (.16, .06)), (.46, 0x6C9CF0, (.24, .0)), (.17, 0xE4F0FF, (.12, -.16))))
        for px, py in ((6.15, 3.15), (5.55, 3.45)) if s == 4 else ():
            put(im, a.mask & a.spot(px, py, .16), rgb(0xE4D8F0))
    elif kind == 1:
        lemon = ramp(0xB89A20, 0xD8C030, 0xEAD640, 0xF6E650, 0xFCF28C)
        for w in (b, a):
            base(w, lemon, 2.85, -1.1, .06)
            put(im, w.mask & (w.depth < .38) & (grain < .8), lemon[2])
            rim(w, lemon[[0, 1]])
            put(im, w.mask & (w.out < 1.4 * one) & ((w.part < .12) | (w.part > .88)), rgb(0x9A5A24))
            if w is b:
                under(a)
        eye(im, a, 4.15, 1.95, .50, ((1, 0xD8A030, (0, 0)), (.72, 0xF08A2A, (0, 0)), (.30, 0xFFB868, (-.2, -.25))))
        eye(im, b, 3.75, 5.45, .56, ((1, 0xD8A030, (0, 0)), (.74, 0xF08A2A, (0, 0)), (.30, 0xFFB868, (-.2, -.25))))
    elif kind == 2:
        blue = ramp(0x2E4488, 0x3C60B8, 0x4C7CDC, 0x5C90F4, 0x7CAAFA, 0xA6C8FF)
        navy = ramp(0x1A2650, 0x2E4488, 0x40589C)
        for w in (b, a):
            base(w, blue, 2.9, -1.3, .12)
            put(im, w.mask & (w.out < .62 + .05 * np.sin(w.run * 50)), tones(.9 + (grain - .5), navy))
            put(im, w.mask & (w.depth < .34) & (w.out > .6), navy[1])
            rim(w, navy)
            put(im, w.mask & (w.out < (1.05 if s == 4 else .55) * one) & (w.part > .18), rgb(0xD4E0F4))   # a white fringe
            if w is b:
                put(im, w.mask & (np.abs(w.out - 1.02) < .20) & (np.abs(w.part - .5) < .24), navy[0])
                put(im, w.mask & (np.abs(w.out - 1.36) < .5 * one) & (np.abs(w.part - .5) < .28), blue[5])
                under(a)
        for w, px, py in ((a, 3.85, 1.95), (b, 3.35, 5.15)):
            put(im, w.mask & w.spot(px, py, .62, .85), rgb(0xA6C8FF))
            put(im, w.mask & w.spot(px, py, .40, .8), rgb(0xC4DCFF))
            put(im, w.mask & w.spot(px - .08, py - .10, .20), rgb(0xE8F2FF))
    elif kind == 3:
        white = ramp(0xB4B4AC, 0xCFCFC6, 0xE4E4DC, 0xF8F8F0, 0xFFFFFF)
        dark = ramp(0x2A2A28, 0x3A3A38, 0x50504C, 0x74746E, 0x989890)
        for w in (b, a):
            base(w, white, 3.0, -1.2, .10, .9)
            put(im, w.mask & (w.depth < .34), tones(2.6 + (grain - .5) * 1.6, dark))
            rim(w, dark[[1, 2]])
            put(im, w.mask & (w.near < 2.1) & (grain < 1.0 - w.near * .42), dark[3])
            if w is b:
                put(im, w.mask & (w.out < .60) & ((w.part < .24) | (w.part > .76)), dark[2])
                put(im, w.mask & w.spot(3.5, 5.35, .46), dark[1])
                under(a)
        tip = a.mask & (a.out + np.abs(a.part - .5) * .55 < 2.05 * (1 - a.run) ** .75 + .30)
        put(im, tip, tones(1.0 + (grain - .5) * 1.5 + (a.out > 1.2) * .8, dark))
        if s == 4:
            put(im, tip & a.vein & (a.out > .5), dark[3])
        for px, py, size in ((3.9, 1.70, .48), (4.25, 3.15, .50)):
            put(im, a.mask & a.spot(px, py, size), dark[1])
            put(im, a.mask & a.spot(px - .1, py - .12, size * .4), dark[2])
    elif kind == 4:
        cream = ramp(0xCDB650, 0xE4D06C, 0xF6E88C, 0xFCF4B8)
        black = ramp(0x120E0A, 0x241E16, 0x3A3226, 0x564A34)
        for w in (b, a):
            base(w, cream, 2.0, 0, .08)
            if s == 4:
                put(im, w.mask & w.vein & (w.out < 3.2), black[1])
            broad = 1.22 if w is a else 1.62
            band = w.mask & (w.out < broad - np.abs(w.part - .5) * .35)
            put(im, band, tones(1 + (grain - .5) * 1.7, black))
            put(im, w.mask & (np.abs(w.out - .50) < (.22 if s == 4 else .26)) & (np.abs(w.part - .5) < .30), cream[2])   # a row of moons
            put(im, w.mask & (np.abs(w.out - .40) < .5 * one) & (np.abs(w.part - .5) < .16), cream[3])
            if w is b:
                glow = w.mask & (np.abs(w.out - 1.18) < .27) & (np.abs(w.part - .5) < .34)
                put(im, glow, rgb(0x3C60CC))
                put(im, glow & (grain > .55) & (w.out > 1.1), rgb(0x84A4F4))
                put(im, w.mask & (w.y > 7.05) & (w.x > 4.6), black[1])
            rim(w, black[[0, 2]])
            if w is b:
                eye(im, w, 4.15, 6.45, .62, ((1, 0x120E0A, (0, 0)), (.82, 0x84A4F4, (0, -.35)), (.74, 0xC8402A, (0, .12)), (.34, 0xF07850, (-.15, 0))))
                put(im, w.mask & (w.near < .9) & (grain < .8), black[1])
                under(a)
        soot = a.mask & (a.near < 1.15 + .25 * np.sin(a.y * 5))
        put(im, soot, tones(1.2 + (grain > .72) * 1.6, black))
        for px, wide in ((2.55, .22), (3.65, .25), (4.8, .20)):   # bars from the front edge
            put(im, a.mask & (np.abs(a.x - px - (a.y - 1) * .22) < wide * (1.15 - .30 * a.y / 2)) & (a.y < (2.2, 2.15, 1.75)[(px > 3) + (px > 4)]), black[1])
    elif kind == 5:
        orange = ramp(0xA8480F, 0xCC661C, 0xF0882A, 0xFAA348, 0xFFC274)
        dark = ramp(0x1F130C, 0x3A2418, 0x54382A)
        for w in (b, a):
            base(w, orange, 2.1, -1.2, .10)
            band = w.mask & (w.out < .92 + .14 * np.cos(w.part * 6.2832))
            put(im, band, tones(1 + (grain - .5) * 1.3, dark))
            put(im, w.mask & (np.abs(w.out - .50) < (.19 if s == 4 else .25)) & (np.abs(w.part - .5) < .26), rgb(0xFADA70))
            rim(w, dark[[0, 2]])
            if w is b:
                put(im, w.mask & (w.near < 2.3) & (grain < 1.3 - w.near * .6), dark[1])
                put(im, w.mask & (np.abs(w.out - 1.62) < .21) & (np.abs(w.part - .5) < .24), dark[1])
                under(a)
        put(im, a.mask & (a.near < 1.4) & (grain < .7), dark[1])
        for px, py, wide, tall in ((2.35, 1.35, .34, .72), (3.65, 1.10, .42, .85), (5.05, .95, .40, .85)):
            put(im, a.mask & (np.abs(a.x - px - (a.y - py) * .25) < wide) & (a.y < py + tall * .85), dark[1])
        put(im, a.mask & (np.abs(a.x - 4.35 - (a.y - 1) * .25) < .26) & (a.y < 1.35), rgb(0xFADA70))
        for px, py, size in ((3.35, 3.05, .44), (4.85, 2.55, .30), (4.95, 3.40, .34)):
            put(im, a.mask & a.spot(px, py, size), dark[1])
    else:
        beige = ramp(0x6E604E, 0x8C7C68, 0xAC9C84, 0xCDBFA8, 0xDED2BE, 0xEEE6D6)
        for w in (b, a):
            base(w, beige, 2.9 if w is a else 3.4, -.5, .07, .6)
            lines = ((.95, 0), (2.15, 1), (3.7, 2)) if w is a else ((.95, 0), (2.0, 1))
            if s == 2:
                lines = ((1.3, 0), (3.1, 2)) if w is a else ((1.2, 0),)
            for at, k in lines:   # wavy lines across, each with a pale side
                wave = w.out + .15 * np.sin(w.run * 27 + k * 2) + .07 * np.sin(w.run * 51 + k) - at
                put(im, w.mask & (np.abs(wave) < (.25 if s == 2 else .15 if w is a else .13)), beige[0 if w is a and k != 2 else 1])
                put(im, w.mask & (np.abs(wave + .28) < .5 * one) & (s == 4), beige[5])
            put(im, w.mask & (w.depth < .36), tones(1.2 + (grain - .5) * 1.4, beige))
            rim(w, beige[[0, 1]])
            put(im, w.mask & (w.out < 1.1 * one) & (w.part % .34 < .17), beige[4])   # a chequered fringe
            if w is b:
                put(im, w.mask & w.spot(3.4, 5.4, .30), beige[0])
                under(a)
        eye(im, a, 3.75, 2.05, .62, ((1, 0x6E604E, (0, 0)), (.66, 0xCDBFA8 if s == 4 else 0x6E604E, (.05, 0)), (.30, 0x5A4C3C, (.05, .05))))
    # half of the body, with fur on it
    fluffy = kind == 6
    skin = ramp(0x4A3E30, 0x5A4C3C, 0x7A6A56, 0x9C8C76, 0xC0B29C) if fluffy else ramp(0x17110C, 0x2A2018, 0x42342A, 0x62503F, 0x84705A)
    thick = np.interp(y, (.75, 1.0, 1.35, 1.65, 2.2, 3.1, 3.5, 4.6, 6.0, 6.5), (0, .42, .46, .34, .66, .60, .42, .48, .30, 0)) * (1.75 if fluffy else 1.3)
    body = (x < np.maximum(thick + (grain - .5) * (.30 if fluffy and s == 4 else .10), 0)) & (y > .75) & (y < (6.2 if not fluffy else 6.5))
    tone = 2.2 - x * 2.2 + np.where((y > 3.4) & (np.sin(y * 9) > .55), -1.1, 0) + np.where((y > 1.7) & (y < 3.2) & (grain > .55), .9, 0)
    tone = np.where((x > thick - one) & (thick > 2 * one), tone - .6, tone)
    put(im, body, tones(tone, skin))
    put(im, (np.hypot(x - .34, y - 1.02) < .75 * one), skin[0])
    feeler = curve([(.18, .85), (.65, .45), (1.35, .20), (1.75, .12)] if not fluffy else [(.2, .85), (.8, .55), (1.5, .45)])
    free = im[..., 3] == 0
    put(im, (Line(feeler, x, y).far < .5 * one) & free, skin[1])
    if fluffy and s == 4:   # feathery feelers
        for k in range(3):
            px = .65 + k * .34
            put(im, (Line([(px, .60 - k * .05), (px + .18, .60 - k * .05 - .38)], x, y).far < .5 * one) & free, skin[2])
    elif not fluffy:
        put(im, (np.hypot(x - feeler[-1][0], y - feeler[-1][1] - .04) < (.9 if s == 4 else .6) * one) & free, skin[1])
    return im


def all_butterflies():
    for kind in range(7):
        both('particle/moth' if kind == 6 else f'particle/butterfly_{kind}', insect, kind)


if __name__ == '__main__':
    all_leaves()
    all_branches()
    all_cracks()
    all_ice()
    all_jars()
    all_ground()
    all_floating()
    all_butterflies()
