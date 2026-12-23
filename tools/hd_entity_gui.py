"""Draws the 32x and 64x versions of everything that is worn, ridden or shown on the screen: textures/entity and textures/gui.

Every picture is drawn twice by the same code, with k = 4 pixels and k = 2 pixels for one pixel of the normal texture, so the smaller
one is not a blurred copy. Pass names to draw only some of them: python3 tools/hd_entity_gui.py gui/body entity/sled"""
import math
import sys

import cv2
import numpy as np
from scipy import ndimage

from hd_common import read, save

# ---------------------------------------------------------------- tools


def rgb(c):
    return (c >> 16 & 255, c >> 8 & 255, c & 255)


def ramp(*colors):
    return np.array([rgb(c) for c in colors], dtype=np.uint8)


def greys(*levels):
    return np.array([(v, v, v) for v in levels], dtype=np.uint8)


def blank(wide, high):
    return np.zeros((high, wide, 4), dtype=np.uint8)


def opaque(colors):
    """Adds an alpha of 255 to an array of colours."""
    return np.dstack([colors, np.full(colors.shape[:2], 255, np.uint8)]).astype(np.uint8)


def paint(im, mask, color):
    """Fills a mask with one colour, or with an array of colours of the same size."""
    c = np.array(rgb(color), np.uint8) if isinstance(color, int) else color
    im[mask, :3] = c if c.ndim == 1 else c[mask]
    im[mask, 3] = 255


def paste(im, x, y, part):
    """Lays a part over a picture; holes in the part leave the picture as it is."""
    h, w = part.shape[:2]
    here = im[y:y + h, x:x + w]
    seen = part[..., 3] > 0
    here[seen] = part[seen]


def polygon(points, shape, k):
    """A mask of a polygon in the units of the normal texture: exact to a sixteenth of a pixel, with hard edges."""
    f = 8
    big = np.zeros((shape[0] * f, shape[1] * f), np.uint8)
    cv2.fillPoly(big, [np.round(np.asarray(points, float) * k * f * 16 - 8).astype(np.int32)], 1, shift=4)
    return big.reshape(shape[0], f, shape[1], f).mean(axis=(1, 3)) >= .5


def smooth(points, steps=12, closed=True):
    """A soft curve through the points. A point given as (x, y, 1) stays a sharp corner."""
    p = [tuple(q) for q in points]
    n = len(p)
    out = []
    for i in range(n if closed else n - 1):
        a, b = p[i], p[(i + 1) % n]
        before = p[(i - 1) % n] if closed or i > 0 else a
        after = p[(i + 2) % n] if closed or i + 2 < n else b
        before = a if len(a) > 2 else before
        after = b if len(b) > 2 else after
        p0, p1, p2, p3 = (np.array(q[:2], float) for q in (before, a, b, after))
        for s in range(steps):
            t = s / steps
            out.append(.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t ** 3))
    if not closed:
        out.append(np.array(p[-1][:2], float))
    return np.array(out)


def blob(points, shape, k):
    return polygon(smooth(points), shape, k)


def spots(shape, k):
    """The middle of every pixel, in the units of the normal texture."""
    y, x = np.mgrid[0:shape[0], 0:shape[1]]
    return (x + .5) / k, (y + .5) / k


def disc(cx, cy, r, shape, k):
    x, y = spots(shape, k)
    return np.hypot(x - cx, y - cy) <= r


def stroke(points, wide, shape, k, end=None):
    """A line through the points that can get thinner towards its end."""
    x, y = spots(shape, k)
    far = np.full(shape, 1e9)
    n = len(points) - 1
    end = wide if end is None else end
    for i in range(n):
        (ax, ay), (bx, by) = points[i][:2], points[i + 1][:2]
        dx, dy = bx - ax, by - ay
        t = np.clip(((x - ax) * dx + (y - ay) * dy) / max(dx * dx + dy * dy, 1e-9), 0, 1)
        far = np.minimum(far, np.hypot(x - ax - t * dx, y - ay - t * dy) - (wide + (end - wide) * (i + t) / n) / 2)
    return far <= 0


def grow(mask, r=1):
    return ndimage.binary_dilation(mask, iterations=r)


def thin(mask, r=1):
    return ndimage.binary_erosion(mask, iterations=r)


def moved(mask, dx, dy):
    """The mask shifted, with nothing coming in from the other side."""
    out = np.zeros_like(mask)
    h, w = mask.shape[:2]
    out[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)] = mask[max(0, -dy):h + min(0, -dy), max(0, -dx):w + min(0, -dx)]
    return out


def noise(h, w, cell, rng, wrap=True):
    """Soft noise from 0 to 1. With wrap it fits together at every edge."""
    cy, cx = (cell, cell) if np.isscalar(cell) else cell
    ny, nx = max(1, round(h / cy)), max(1, round(w / cx))
    grid = rng.random((ny, nx))
    if not wrap:
        grid = rng.random((ny + 2, nx + 2))
    y, x = (np.arange(h) + .5) * ny / h, (np.arange(w) + .5) * nx / w
    y0, x0 = np.floor(y).astype(int), np.floor(x).astype(int)
    fy, fx = y - y0, x - x0
    fy, fx = (fy * fy * (3 - 2 * fy))[:, None], (fx * fx * (3 - 2 * fx))[None]
    at = lambda a, b: grid[np.ix_(a % grid.shape[0], b % grid.shape[1])]
    return (at(y0, x0) * (1 - fx) + at(y0, x0 + 1) * fx) * (1 - fy) + (at(y0 + 1, x0) * (1 - fx) + at(y0 + 1, x0 + 1) * fx) * fy


# ---------------------------------------------------------------- boxes


def faces(u, v, w, h, d):
    """The six sides of a box in a texture, in pixels of the normal one: top, bottom, right, front, left, back."""
    return ((u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h))


def lid(w, d):
    """For every pixel of the top of a box: the place along its side, and the way in from the edge, so that a pattern goes on over it."""
    y, x = np.mgrid[0:d, 0:w]
    ways = np.stack([x, d - 1 - y, w - 1 - x, y])   # to the right, front, left and back edge
    near = ways.argmin(axis=0)
    along = np.choose(near, [y, d + x, d + w + d - 1 - y, 2 * d + w + w - 1 - x])
    return along, ways.min(axis=0)


def crown(w, d):
    """Like lid, but the pattern gets narrower and runs together in the middle."""
    along, way = lid(w, d)
    y, x = np.mgrid[0:d, 0:w]
    ways = np.stack([x, d - 1 - y, w - 1 - x, y]).argmin(axis=0)
    long = np.choose(ways, [d, w, d, w])
    start = np.choose(ways, [0, d, d + w, 2 * d + w])
    part = (along - start + .5 - long / 2) / np.maximum(long / 2 - way, .5)
    return np.clip(start + long / 2 + part * long / 2, start, start + long - .01).astype(int), way


def wrap(im, box, k, cloth, lids=(True, True), round_top=False):
    """Covers a box with a cloth: an array of colours as wide as the way around it, with k * d // 2 more rows above and below."""
    u, v, w, h, d = (n * k for n in box)
    over = (cloth.shape[0] - h) // 2
    part = cloth if cloth.shape[2] == 4 else opaque(cloth)
    paste(im, u, v + d, part[over:over + h])
    along, way = lid(w, d)
    way = np.minimum(way, over - 1)
    if lids[0]:
        paste(im, u + d, v, part[over - 1 - way, crown(w, d)[0] if round_top else along])
    if lids[1]:
        paste(im, u + d + w, v, part[over + h + way, along])


def around(box, k):
    """How high and wide the cloth for a box is, and its rows above the edge."""
    u, v, w, h, d = box
    over = max(1, min(w, d) * k // 2)
    return h * k + 2 * over, 2 * (w + d) * k, over


def settle(im, name, boxes, k, alone=()):
    """Makes a box as bright as in the normal texture: its sides together, and the top and the bottom for themselves."""
    old = read(name).astype(float)
    for box in boxes:
        six = faces(*box)
        for group in (six[:1], six[1:2], six[2:]) if box not in alone else (six,):
            a = np.concatenate([old[y:y + h, x:x + w].reshape(-1, 4) for x, y, w, h in group])
            parts = [im[y * k:(y + h) * k, x * k:(x + w) * k] for x, y, w, h in group]
            b = np.concatenate([p.reshape(-1, 4) for p in parts])
            if not (a[:, 3] > 0).any() or not (b[:, 3] > 0).any():
                continue
            change = round(a[a[:, 3] > 0][:, :3].mean() - b[b[:, 3] > 0][:, :3].mean())
            for p in parts:
                seen = p[..., 3] > 0
                p[seen, :3] = np.clip(p[seen, :3].astype(int) + change, 0, 255)


# ---------------------------------------------------------------- materials: arrays of tones from 0 (dark) upwards


def grid(h, w, up=0):
    """Rows and columns; the first row lies above the edge of the box."""
    y, x = np.mgrid[0:h, 0:w]
    return y - up, x


# one stitch of knitting, lit from the upper left: wide and narrow for the 64x pictures, and the same for the 32x ones
STITCH = {(4, 8): ("45411343", "35532442", "24543431", "03443320", "31332212", "44121133"),
          (2, 8): ("4213", "4432", "2431", "0320"),
          (4, 4): ("5214", "4433", "2541", "0320"),
          (2, 4): ("53", "31")}


def tile(rows, y, x):
    """Repeats a small drawing made of digits."""
    t = np.array([[int(q) for q in r] for r in rows], np.int8)
    return t[y % t.shape[0], x % t.shape[1]]


def stitches(y, x, k, wide=8):
    """Knitting: columns of V. Tones 0 to 5."""
    return tile(STITCH[k, wide], y, x)


def rope(y, x, k):
    """One cable, two pixels of the normal texture wide: two strands that turn around each other."""
    wide, high = 2 * k, 2 * k
    c = x % wide
    off = np.abs(c - (wide - 1) / 2) / wide                   # 0 in the middle, almost a half at the edges
    way = ((y + (c - (wide - 1) / 2) * .62 + high / 2) % high - high / 2) / high
    half = .46 - .34 * off * off * 2
    tone = np.where(np.abs(way) > half, 0, np.where(way < -.28, 5, np.where(way < -.02, 4, np.where(way < .24, 3, 2))))
    if k == 4:
        tone = np.where((np.abs(way) < .05) & (off < .3), tone - 1, tone)   # the two threads of a strand
    return np.where(off > .42, np.maximum(tone - 2, 0), tone)


def tufts(h, w, k, rng, long=12, wide=6, spread=.4, lean=.12, gap=.5):
    """Fur: rows of locks, each lying over the one below it, with a soft shade along one side and a deep one under the tip.
    It fits together on all sides. Tones from 0 to 5."""
    long, wide = max(3.0, long * k / 4), max(2.0, wide * k / 4)
    rows, cols = 2 * max(1, round(h / (long * gap) / 2)), max(1, round(w / (wide * .85)))
    step_y, step_x = h / rows, w / cols
    pad = int(long * 1.8) + 2
    out = np.full((h + 2 * pad, w), 2, np.int8)
    jy, jx, bend = (rng.uniform(-1, 1, (rows, cols)) for _ in range(3))
    size, light = rng.uniform(.7, 1.25, (rows, cols)), rng.choice((-.6, 0, 0, .4), (rows, cols))
    sway = noise(rows, cols, (max(1, rows / 4), max(1, cols / 6)), rng) * 2 - 1
    extra = int(pad / step_y) + 2
    for j in range(rows + extra, -extra - 1, -1):
        r = j % rows
        for i in range(cols):
            y0 = (j + .5 + jy[r, i] * .5) * step_y - long * .5 + pad
            x0 = (i + .5 * (j % 2) + jx[r, i] * .35) * step_x
            n = max(2, int(round(long * size[r, i])))
            slope = lean + spread * (.3 * bend[r, i] + .7 * sway[r, i])
            half = wide * .5 * (.65 + .4 * size[r, i])
            for s in range(n + 1):
                t = s / n
                yy = int(y0 + s)
                if not 0 <= yy < out.shape[0]:
                    continue
                mid = x0 + slope * s * (.4 + .9 * t)
                reach = half * math.sqrt(max(0.0, 1 - t ** 2)) + .1
                a, b = int(math.ceil(mid - reach - .5)), int(math.floor(mid + reach - .5))
                if b < a:
                    a = b = int(math.floor(mid))
                if t > .3:   # the shade beside it, deeper towards the tip
                    at = (b + 1) % w if slope < .25 else (a - 1) % w
                    out[yy, at] = min(out[yy, at], 1 if t > .7 and k == 4 else 2 if t > .6 or k == 4 else 3)
                for x in range(a, b + 1):
                    across = (x - a) / (b - a) if b > a else .3
                    tone = 3.1 + 1.9 * math.sin(min(1, t * 1.2) * 2.4) * (1 - .55 * across) + light[r, i] - (.8 if across > .8 and b - a > 2 else 0)
                    out[yy, x % w] = int(np.clip(round(tone), 2, 5))
            yy, tip = int(y0 + n + 1), int(math.floor(x0 + slope * n * 1.3))
            if 0 <= yy < out.shape[0] and light[r, i] > -.5:
                out[yy, tip % w] = 1 if k == 4 and jx[r, i] > -.3 else 0 if k == 4 else 1
    return out[pad:pad + h]


# ---------------------------------------------------------------- warm clothes

FUR = ramp(0xB9AD9B, 0xD3C9BA, 0xE5DDD0, 0xF0EBE2, 0xF8F5EE, 0xFFFEFB)


def fur_box(im, box, k, rng, **how):
    """Covers a box with the white fur, hanging down at the sides and lying outwards on top."""
    h, w, up = around(box, k)
    cloth = opaque(FUR[tufts(h, w, k, rng, **how)])
    wrap(im, box, k, cloth)


def pompom(im, box, k, rng):
    """A ball of wool ends on a cube: threads that point away from the middle, and rounded corners."""
    n = box[2] * k
    y, x = np.mgrid[0:n, 0:n] + .5 - n / 2
    far, turn = np.hypot(x, y) / (n / 2), np.arctan2(y, x)
    for i, (u, v, _, _) in enumerate(faces(*box)):
        threads = noise(1, 720, (1, 720 / (6 * k + 2)), rng)[0][((turn / math.pi + 1) * 359.9).astype(int)]
        rings = noise(n, n, k * .6, rng, wrap=False)
        tone = 3.9 - .7 * (x + y) / (n / 2) * (i > 1) - 1.2 * np.maximum(0, far - .7) + (threads - .5) * 4.6 * np.minimum(1, far * 1.5) + (rings - .5) * 2.6
        part = opaque(FUR[np.clip(np.round(tone), 1 if k == 4 else 2, 5).astype(int)])
        part[far + (threads - .5) * .3 + (rings - .5) * .2 > (1.14 if k == 4 else 1.16), 3] = 0
        im[v * k:v * k + n, u * k:u * k + n] = part


def clothes(k):
    im = blank(64 * k, 64 * k)
    rng = np.random.default_rng(11)
    # the hat: cables between ribs, and a band of white and dark diamonds above the fur
    box = (0, 0, 8, 4, 8)
    h, w, up = around(box, k)
    y, x = grid(h, w, up)
    tone = stitches(y, x, k)
    c = x % (2 * k)
    tone = np.where((c == 0) | (c == 2 * k - 1), np.maximum(tone - 1, 0), tone)
    tone = np.where((y < -k) & (c > 0) & (c < 2 * k - 1), np.maximum(tone, 3), tone)   # calmer where the ribs run together
    cloth = greys(136, 162, 186, 206, 222, 238)[tone]
    band = (y >= 2 * k) & (y < 3 * k)
    rows = ("wdd..ddw", "dwd..dwd", "ddw..wdd", "dwdwwdwd") if k == 4 else ("wddw", "dwwd")
    light = {'w': 252, 'd': 146, '.': 168}
    pattern = np.array([[light[q] for q in r] for r in rows], np.uint8)
    cloth[band] = pattern[(y % k)[band], (x % (2 * k))[band]][:, None]
    wrap(im, box, k, cloth, round_top=True)
    fur_box(im, (0, 12, 8, 2, 8), k, rng)
    pompom(im, (32, 0, 3, 3, 3), k, rng)
    fur_box(im, (44, 0, 1, 4, 4), k, rng)
    # the scarf: knitted lengthwise and wound twice around the neck
    box = (0, 22, 8, 3, 8)
    h, w, up = around(box, k)
    y, x = grid(h, w, up)
    tone = stitches(x, y, k)
    fold = 1.5 * k + .45 * k * np.sin(x / w * 2 * np.pi * 3 + .6)
    shade = np.where(np.abs(y + .5 - fold) < .5, -3, np.where((y + .5 > fold) & (y + .5 < fold + k * .45), -1, 0)) - (y >= h - 2 * up - 1) - (y < 0)
    wrap(im, box, k, greys(120, 146, 170, 192, 210, 226)[np.clip(tone + shade, 0, 5)])
    # its end, with stripes and a fringe
    box = (32, 8, 3, 9, 1)
    h, w, up = around(box, k)
    y, x = grid(h, w, up)
    c = np.where(x < k, -9, np.where(x < 4 * k, x - k - k // 2, np.where(x < 5 * k, -9, x - 5 * k - k // 2)))   # the same at the front and the back
    tone = np.where((c >= 0) & (c < 2 * k), rope(y, np.maximum(c, 0), k), np.where(y % k < k // 2, 2, 3) - ((c == -1) | (c == 2 * k)))
    cloth = opaque(greys(120, 148, 172, 194, 212, 230)[tone])
    stripe = (y >= 4 * k) & (y < 6 * k)
    cloth[stripe, :3] = greys(180, 206, 228, 243, 251, 255)[tone][stripe]
    dark = (y >= 7 * k) & (y < 8 * k)
    cloth[dark, :3] = greys(92, 110, 124, 138, 150, 162)[tone][dark]
    strand = np.array({4: (206, 238, 176, 0), 2: (226, 0)}[k], np.uint8)[(x + k // 4) % k]
    fringe = (y >= 8 * k) & (y < 9 * k)
    cloth[fringe, :3] = np.where(y == 8 * k, 250, strand)[fringe][:, None]
    cloth[fringe & (strand == 0) & (y > 8 * k), 3] = 0
    cloth[fringe & (strand == 0) & (y == 8 * k), :3] = 120
    cloth[y >= 9 * k, :3] = 150
    cloth[fringe & (y == 9 * k - 1) & (x // k % 3 == 1), 3] = 0
    wrap(im, box, k, cloth)
    # mittens, for wide and for slim arms, and the thumb
    for u, wide in ((0, 4), (16, 3)):
        box = (u, 33, wide, 5, 4)
        h, w, up = around(box, k)
        y, x = grid(h, w, up)
        tone = stitches(y, x, k)
        tip = y - (4 * k + k // 2)
        tone = np.clip(tone - (tip >= 0) - (tip >= k), 0, 5)
        cloth = greys(140, 166, 188, 206, 222, 236)[tone]
        star = (y >= 2 * k) & (y < 3 * k) & (x >= 4 * k) & (x < (4 + wide) * k)
        rows = ("w..w", ".ww.", ".ww.", "w..w") if k == 4 else ("wd", "dw")
        light = {'w': 252, '.': 140, 'd': 140}
        pattern = np.array([[light[q] for q in r] for r in rows], np.uint8)
        cloth[star] = pattern[(y % k)[star], (x % k)[star]][:, None]
        wrap(im, box, k, cloth)
        fur_box(im, (u, 42, wide, 1, 4), k, rng)
    box = (40, 8, 1, 2, 2)
    h, w, up = around(box, k)
    y, x = grid(h, w, up)
    wrap(im, box, k, greys(140, 166, 188, 206, 222, 236)[stitches(y, x, k)])
    # felt boots: soft felt with a seam, on a stitched sole
    for box, seams in (((32, 33, 4, 6, 4), True), ((46, 8, 4, 2, 1), False)):
        h, w, up = around(box, k)
        y, x = grid(h, w, up)
        felt = noise(h, w, (k * .9, k * 1.5), rng) * .6 + noise(h, w, (k * .5, k * .5), rng) * .4
        tone = np.digitize(felt, (.3, .42, .58, .7)) + 1
        sole = box[3] * k - k
        if seams:
            for at in (2 * k, 10 * k):   # the seams at both sides
                tone = np.where(x == at, 0, np.where(x == at - 1, 4, np.where((np.abs(x - at) <= k // 2) & (y % k == k // 2), 1, tone)))
            tone = np.where((y == k // 2 + 1) & (x % k < k - k // 4), np.minimum(tone + 1, 5), tone)
        tone = np.where(y == sole - 1, np.maximum(tone - 1, 0), tone)
        cloth = greys(140, 170, 186, 196, 206, 218)[tone]
        below = y >= sole
        rubber = np.where(y == sole, 132, np.where((y == sole + k // 2) & (x % k < k // 2), 156 if k == 4 else 112, np.where(y % k == k - 1, 88, 108)))
        tread = np.where((x + 0 * y) % k < k // 2, 100, 126)
        cloth[below] = np.where(y < box[3] * k, rubber, tread)[below][:, None]
        wrap(im, box, k, cloth)
    fur_box(im, (32, 43, 4, 1, 4), k, rng)
    fur = [(0, 12, 8, 2, 8), (32, 0, 3, 3, 3), (44, 0, 1, 4, 4), (32, 43, 4, 1, 4), (0, 42, 4, 1, 4), (16, 42, 3, 1, 4)]
    settle(im, 'entity/clothes', [(0, 0, 8, 4, 8), (0, 22, 8, 3, 8), (40, 8, 1, 2, 2), (32, 33, 4, 6, 4), (46, 8, 4, 2, 1), (0, 33, 4, 5, 4),
                                  (16, 33, 3, 5, 4)] + fur, k, alone=fur)
    return im


# ---------------------------------------------------------------- light clothes


def folds(h, w, rng, waves=5, deep=1.0, slope=.25):
    """Cloth that hangs in soft folds: the light on it from -1 to 1. It fits together around a box."""
    y, x = np.mgrid[0:h, 0:w] / float(w) * 2 * math.pi
    lie = np.zeros((h, w))
    for i in range(6):
        n = int(rng.integers(max(1, waves - 2), waves + 3))
        lie += np.sin(n * x + slope * n * y * rng.uniform(-1, 1) + rng.uniform(0, 6.28) + .7 * np.sin(x * rng.integers(1, 3) + y * 3 + rng.uniform(0, 6.28))) / 6
    fade = noise(h, w, (h / 3, w / 8), rng)
    light = (np.roll(lie, -1, 1) - np.roll(lie, 1, 1)) * w / (waves * 4)
    return np.clip(light * deep * np.clip(fade * 2.2 - .45, .12, 1.2), -1, 1)


def braid(y, x, k):
    """Flat plaits of straw, one above the other, four pixels of the 64x picture high. Tones 0 to 5."""
    if k == 2:
        return tile(("4253", "2031", "4352", "3120"), y, x)
    return tile(("34523452", "45124512", "51235123", "01210121", "25432543", "15421542", "12531253", "10121012"), y, x)


def shield(w, d, power=6.5):
    """Rounded rings on a square: how far a pixel of it lies from the middle, from 0 to 1 at the edge."""
    y, x = np.mgrid[0:d, 0:w]
    return (np.abs((x + .5) / w * 2 - 1) ** power + np.abs((y + .5) / d * 2 - 1) ** power) ** (1 / power)


STRAW = (150, 178, 202, 222, 238, 250)
THREAD = {'r': 0xC22A2A, 'k': 0x26201F}


def stitched(im, x, y, rows, k, size=1):
    """Embroidery: every letter is one stitch. The threads of the stitches catch the light in turns."""
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c in THREAD:
                q = np.array(rgb(THREAD[c]), float)
                if k == 4:
                    q = q * (1.1, .9)[(i + j) % 2] + ((0 if c == 'r' else 8) if (i + j) % 2 == 0 else 0)
                im[y * k + j * size:y * k + (j + 1) * size, x * k + i * size:x * k + (i + 1) * size] = (*np.clip(q, 0, 255).astype(int), 255)


def mirrored(quarter, down=True):
    """A pattern from its upper left quarter."""
    half = [row + row[::-1] for row in quarter]
    return half + half[::-1] if down else half


# the embroidery of the shirt: a border that goes around, and the rhombs on the breast, for the 64x and for the 32x picture
BORDER = {4: ("rrrrrrrr", "rrkrrrkr", "rkkkrkkk", "kkkkkkkk"), 2: ("rrkr", "rkkk")}
RHOMB = {4: ("......kk", ".r...krr", "rkr.krrk", ".r.krrk.", "..krrk.r", ".krrk.rr", "krrk.rrk", "krk.rrkr"),
         2: ("...k", ".rkr", "rkr.", "kr.r")}


def light_clothes(k):
    im = blank(64 * k, 64 * k)
    rng = np.random.default_rng(23)
    grey = greys(*STRAW)
    # the straw hat: a plait sewn round and round
    for box in ((0, 0, 8, 3, 8), (0, 11, 14, 1, 14)):
        u, v, wide, high, deep = box
        h, w, up = around(box, k)
        y, x = grid(h, w, up)
        patch = noise(h, w, (k, k * 2.5), rng)
        tone = np.clip(braid(y, x, k) + (patch > .78) * 1 - (patch < .2) * 1, 0, 5)
        wrap(im, box, k, grey[tone])
        n = wide * k
        along, way = lid(n, n)
        far = shield(n, n) if high == 1 else shield(n, n, 7.0)
        ring = np.minimum(((1 - far) * n / 2).astype(int), n // 2 - 1)
        for side in (0, 1):
            tone = braid(ring if side == 0 else ring + k, along, k)
            patch = noise(n, n, (k * 1.2, k * 1.2), rng)
            tone = np.clip(tone + (patch > .75) * 1 - (patch < .22) * 1, 0, 5)
            part = opaque(grey[tone])
            if high == 1:   # the rim is frayed and its corners are round
                straws = noise(1, 4 * n, (1, 1.6), np.random.default_rng(5))[0][along]
                bite = np.where(straws > .8, k // 2 + (straws > .9) * (k // 4), np.where(straws > .66, k // 4, 0))
                part[(far > 1) | ((1 - far) * n / 2 < bite), 3] = 0
            x0, y0 = (u + deep) * k + side * n, v * k
            im[y0:y0 + n, x0:x0 + n] = part
        if high == 1:   # no edge where the corner is cut off
            cut = int(np.argmax(shield(n, n)[0] <= 1))
            for i in range(4):
                im[(v + deep) * k:(v + deep + 1) * k, u * k + i * n:u * k + i * n + cut, 3] = 0
                im[(v + deep) * k:(v + deep + 1) * k, u * k + (i + 1) * n - cut:u * k + (i + 1) * n, 3] = 0
    # its ribbon
    y, x = np.mgrid[0:k, 0:32 * k]
    c = x % (4 * k)
    red = ramp(0x8E2420, 0xA62A24, 0xB8322C, 0xCC443A, 0xDC6050)
    if k == 4:
        tone = np.array((3, 3, 2, 1))[y] + ((x + y) % 4 == 0) * (y == 1)
        tone = np.where(c < 4, np.array(((1, 0, 0, 1), (0, 0, 0, 0), (0, 0, 0, 0), (0, 0, 0, 0)))[y, np.minimum(c, 3)], tone)
        tone = np.where((c == 4) | (c == 15), np.maximum(tone - 1, 0), tone)
        tone = np.where((c == 9) & (y == 1) | (c == 8) & (y == 1), 4, tone)
    else:
        tone = np.where(c < 2, 0, np.array((3, 2))[y] - (c == 2))
    cloth = opaque(red[tone])
    im[34 * k:35 * k, 0:32 * k] = cloth
    # the linen shirt and its sleeves: a fine weave in soft folds
    boxes = ((0, 35, 8, 12, 4), (48, 35, 4, 6, 4), (48, 45, 3, 6, 4))
    for box in boxes:
        u, v, wide, high, deep = box
        h, w, up = around(box, k)
        y, x = grid(h, w, up)
        light = folds(h, w, rng, 6 if wide == 8 else 4, 1.9)
        weave = np.where((x + y) % 2 == 0, .5, 0) + (noise(h, 1, 1, rng) > .84) * .9 - (noise(1, w, 1, rng) > .86) * .8 if k == 4 else np.where((x + y) % 2 == 0, .5, 0)
        tone = 3.4 + light * 1.7 + weave - .3
        tone = np.where(y < 0, 3.6 + weave, tone)
        if high > 6:   # a seam under the arms and a hem
            for at in (2 * k, 14 * k):
                tone = np.where(x == at, 1.2, np.where(x == at + 1, tone + .5, tone))
            tone = np.where((y >= 11 * k - k // 4) & (y < 11 * k), 1.6, tone)
        else:
            tone = np.where((y >= 0) & (y < k) & (x % k == k // 2), tone - 1.2, tone)   # gathered at the shoulder
        wrap(im, box, k, greys(206, 222, 234, 243, 249, 255)[np.clip(np.round(tone), 0, 5).astype(int)])
    # the embroidery keeps its own colours
    top, _, right, front, left, back = faces(24, 35, 8, 12, 4)
    border = lambda n, flip=False: [(row * 99)[:n * k] for row in (BORDER[k][::-1] if flip else BORDER[k])]
    stitched(im, front[0], front[1], border(8), k)
    stitched(im, front[0] + 2, front[1] + 1, mirrored(RHOMB[k]) * 2, k)
    stitched(im, right[0], right[1] + 11, border(24, True), k)
    stitched(im, back[0], back[1], border(8), k)
    stitched(im, top[0], top[1], border(8, True), k)
    stitched(im, top[0], top[1] + 3, border(8, True), k)
    for u, wide in ((0, 4), (16, 3)):
        stitched(im, u, 55, border(2 * wide + 8), k)
    # sandals: a leather sole and straps with stitches along their edges
    box = (32, 0, 4, 1, 5)
    h, w, up = around(box, k)
    y, x = grid(h, w, up)
    mottle = noise(h, w, (k * .8, k * 1.2), rng)
    tone = np.digitize(mottle, (.35, .65)) + 2
    tone = np.where((y == -2) & (x % k < k // 2), 5, np.where(y == -1, 4, tone)) if k == 4 else np.where(y == -1, 4, tone)
    tone = np.where(y >= k // 2, tone - 1, tone)
    tone = np.where(y == k - 1, 0, tone)
    tone = np.where((y >= k) & ((y - k) % k < k // 2), 1, tone)
    wrap(im, box, k, greys(112, 132, 148, 160, 172, 190)[tone])
    _, _, right, front, left, back = faces(32, 51, 4, 2, 4)
    shape = (2 * k, 16 * k)
    y, x = np.mgrid[0:shape[0], 0:shape[1]]
    tone = np.where(y == 0, 4, np.where(y == k - 1, 1, 3))
    tone = np.where((y == k // 2) & (x % k < k // 2), 2 if k == 4 else 3, tone) if k == 4 else tone
    strap = opaque(greys(150, 176, 200, 225, 238, 252)[tone])
    strap[y >= k, 3] = 0
    low = np.zeros(shape, bool)
    edge = np.zeros(shape, bool)
    for a, b in (((5, 1), (6.4, 2.2)), ((7, 1), (5.6, 2.2)), ((1.1, 1), (1.9, 2.2)), ((3, 1), (2.2, 2.2)), ((9.1, 1), (9.9, 2.2)), ((11, 1), (10.2, 2.2))):
        band = stroke((a, b), .85, shape, k) & (y >= k)
        low |= band
        edge |= band & ~stroke((a, b), .4, shape, k) & (x + .5 > (a[0] + (b[0] - a[0]) * ((y + .5) / k - 1) / 1.2) * k)
    strap[low] = (205, 205, 205, 255)
    strap[low & (y == k)] = (160, 160, 160, 255)
    strap[edge] = (170, 170, 170, 255)
    if k == 4:   # a buckle on the outer side
        for at in (1 * k + 2, 9 * k + 2):
            strap[0:4, at:at + 4] = (240, 240, 240, 255)
            strap[1:3, at + 1:at + 3] = (120, 120, 120, 255)
            strap[3, at + 1:at + 4] = (186, 186, 186, 255)
    im[right[1] * k:(right[1] + 2) * k, right[0] * k:(right[0] + 16) * k] = strap
    settle(im, 'entity/light_clothes', [(0, 0, 8, 3, 8), (0, 11, 14, 1, 14)] + list(boxes) + [(32, 0, 4, 1, 5)], k)
    return im


# ---------------------------------------------------------------- suits under the armour

LIMBS = ((16, 16, 8, 12, 4), (40, 16, 4, 12, 4), (32, 48, 4, 12, 4), (0, 16, 4, 12, 4), (16, 48, 4, 12, 4))
CUFFS = dict(wool=0xE6DCCA, fur=0xF2E6D0, linen=0xC9BB9C, ice=0x7CC0EA, all_season=0xE8D48A)


def shades(color, *light):
    """A row of tones of one colour. Above 1 it goes towards white."""
    c = np.array(rgb(color), float)
    return np.array([c * f if f <= 1 else c + (255 - c) * (f - 1) for f in light]).round().astype(np.uint8)


def button(im, cx, cy, color, k, holes=True):
    """A round button with a rim, its light at the upper left and a shade below it. The place is in pixels of the normal texture."""
    tone = shades(color, .38, .62, .85, 1, 1.3)
    rows = (".1221.", "134432", "144022", "140332", "122221", ".0000.") if k == 4 and holes else \
           (".2332.", "244432", "344332", "333332", "133331", ".1111.") if k == 4 else ("43", "21")
    x0, y0 = round(cx * k) - len(rows[0]) // 2, round(cy * k) - len(rows) // 2
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c != '.':
                im[y0 + j, x0 + i] = (*tone[int(c)], 255)


def frost_star(im, x, y, size, colors):
    """A glint of ice, or a small snow crystal. It may go around the corner of the strip that it lies on."""
    h, w = im.shape[:2]
    arms = {0: ((0, 0, 0),), 1: ((0, 0, 0), (1, 0, 1), (-1, 0, 1), (0, 1, 1), (0, -1, 1)),
            2: ((0, 0, 0), (1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (2, 0, 1), (-2, 0, 1), (0, 2, 1), (0, -2, 1), (1, 1, 1), (-1, -1, 1), (1, -1, 2), (-1, 1, 2)),
            3: ((0, 0, 0), (1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (2, 0, 0), (-2, 0, 0), (0, 2, 0), (0, -2, 0), (3, 0, 1), (-3, 0, 1), (0, 3, 1), (0, -3, 1),
                (2, 2, 1), (-2, -2, 1), (2, -2, 1), (-2, 2, 1), (1, 1, 2), (-1, -1, 2), (1, -1, 2), (-1, 1, 2))}[size]
    for dx, dy, c in arms:
        if 0 <= y + dy < h:
            im[y + dy, (x + dx) % w] = (*rgb(colors[c]), 255)


def suit(kind, k):
    """Returns the grey picture for the dye and the one with the parts that keep their colour."""
    grey, over = blank(64 * k, 64 * k), blank(64 * k, 64 * k)
    rng = np.random.default_rng(len(kind) * 97)
    cuff = CUFFS[kind]
    for part, box in enumerate(LIMBS):
        u, v, wide, high, deep = box
        h, w, up = around(box, k)
        y, x = grid(h, w, up)
        trim = np.zeros((h, w, 4), np.uint8)
        levels = (172, 194, 214, 231, 243, 252)
        ends, neck = (y >= 10 * k) & (part > 0), (y < k) & (y >= 0) & (part == 0)
        middle = (x >= 4 * k) & (x < 12 * k) & (part == 0)   # the breast
        band = None   # the tones of the cuffs and of the collar
        if kind == 'wool':   # ribbed knitting, with a strip for the buttons
            if k == 4:
                c = x % 8
                tone = np.where(c < 5, tile(("45431", "35542", "24541", "13432"), y, np.minimum(c, 4)), np.where(y % 4 == 3, 0, 1) + (c == 6))
                band = np.where(c < 5, tile(("45431", "35542", "24541", "13432"), y, np.minimum(c, 4)), np.where(y % 4 == 3, 0, 1))
            else:
                c = x % 4
                tone = np.where(c < 3, tile(("453", "342"), y, np.minimum(c, 2)), 1 - y % 2)
                band = tone
            strip = middle & (np.abs(x + .5 - 7.5 * k) < 1.25 * k)
            side = middle & ((x == int(6.25 * k) - 1) | (x == int(8.75 * k)))
            tone = np.where(strip, np.where(y % 2 == 0, 3, 4) if k == 4 else 4, np.where(side & (y >= 0), 0, tone))
        elif kind == 'fur':
            long = dict(long=15, wide=7, gap=.45, spread=.3)
            tone = tufts(h, w, k, rng, **long)
            band = tufts(h, w, k, rng, long=12, wide=6, gap=.45, spread=.4)
            rag = (noise(1, w, (1, k * .55), rng)[0] * k * .9).astype(int)[None]
            ends, neck = (y >= 10 * k - rag + k // 4) & (part > 0), (y < k + rag) & (part == 0)
            edge = ((y == 10 * k - rag + k // 4 - 1) & (part > 0))
            below = (y == k + rag) & (part == 0)
            tone = np.where(edge, np.maximum(tone - 1, 0), np.where(below | (moved(below, 0, 1) & (k == 4)), np.maximum(tone - 2, 0), tone))
            levels = (158, 184, 207, 226, 240, 251)
        elif kind == 'linen':
            light = folds(h, w, rng, 6 if part == 0 else 4, 1.7)
            weave = np.where((x + y) % 2 == 0, .5, 0) + ((noise(h, 1, 1, rng) > .82) * .8 - (noise(1, w, 1, rng) > .84) * .8 if k == 4 else 0)
            tone = np.round(np.where(y < 0, 3.3 + weave, 3.0 + light * 1.6 + weave)).astype(int)
            tone = np.where((y == 10 * k - 1) & (part > 0) | (y == k) & (part == 0), 1, tone)
            if part == 0:
                tone = np.where((x == 2 * k) | (x == 14 * k), 1, tone)
            band = tile(("4343", "1212", "3434", "2121"), y, x) if k == 4 else tile(("43", "12"), y, x)
            band = np.where((y == 12 * k - 1) | (y == 10 * k) | (y == 0), np.where(x % 2 == 0, 5, 4), band)
            levels = (190, 206, 220, 233, 242, 250)
        elif kind == 'ice':   # facets like those of a broken sheet of ice
            count = round(h * w / (k * k * (5.2 if k == 4 else 8)))
            px, py, lit = rng.uniform(0, w, count), rng.uniform(0, h, count), rng.integers(1, 5, count)
            tilt = rng.uniform(0, 6.28, count)
            dx = np.abs(x[..., None] + .5 - px)
            far = np.minimum(dx, w - dx) * .9 + np.abs(y[..., None] + up + .5 - py) * .75
            order = np.argsort(far, axis=2)[..., :2]
            first = order[..., 0]
            gap = np.take_along_axis(far, order, 2)
            crack = gap[..., 1] - gap[..., 0] < .9
            near = ((x + .5 - px[first] + w / 2) % w - w / 2) * np.cos(tilt[first]) + (y + up + .5 - py[first]) * np.sin(tilt[first])
            tone = np.clip(lit[first] + (near > 1.2 * k / 2) - (near < -1.2 * k / 2), 1, 4)
            if k == 4:
                tone = np.where(crack, np.where((x + y) % 12 < 8, 5, 4), tone)
                tone = np.where(moved(crack, 1, 1) & ~crack, np.maximum(tone - 1, 0), tone)
            else:
                tone = np.where(crack & (lit[first] > 2), 5, np.maximum(tone, 2))
            levels = (196, 212, 226, 238, 248, 255)
            spikes = (noise(1, w, (1, k * .5), rng)[0] * k * 1.3).astype(int)[None]
            ends, neck = (y >= 10 * k + k // 2 - spikes) & (part > 0), (y < k - k // 4 + spikes) & (y >= 0) & (part == 0)
            band = np.where((y == 10 * k + k // 2 - spikes) | (y == k - k // 4 + spikes - 1) | (y == 12 * k - 1), 5, np.where((x * 2 + y) % (2 * k) < k // 2, 4, np.where((x - y) % (3 * k) == 0, 2, 3)) if k == 4 else 3)
        else:   # quilted, with a seam every four pixels of the normal texture
            way = y % (4 * k)
            hollow = noise(h, w, (4 * k, k * .8), rng)
            tone = np.take((4, 5, 5, 5, 4, 4, 4, 3, 3, 3, 3, 3, 2, 2, 1, 0) if k == 4 else (5, 5, 4, 4, 3, 3, 2, 0), way)
            pinch = (hollow > .62) & ((way < k) | (way > 2.6 * k))
            tone = np.where(pinch & (way < 4 * k - 1), np.maximum(tone - 1, 1), tone)
            tone = np.where((way == 4 * k - 1) & (x % 4 == 1) & (k == 4), 2, tone)
            c = x % 4
            band = np.where(c < 2, 5 - c, 1 + (c == 2)) if k == 4 else np.where(x % 2 == 0, 4, 2)
            if part == 0:
                slit = middle & (x >= int(6.5 * k)) & (x < int(8.5 * k)) & (y >= 0)
                tone = np.where(slit, np.where((x == int(6.5 * k)) | (x == int(8.5 * k) - 1), 1, 4), tone)
            levels = (178, 198, 216, 232, 243, 252)
        cloth = greys(*levels)[np.clip(tone, 0, 5)]
        wrap(grey, box, k, cloth)
        tones = shades(cuff, .66, .78, .88, .97, 1.2, 1.45) if kind != 'ice' else shades(cuff, .7, .8, .9, 1.05, 1.4, 1.85)
        where = ends | neck
        trim[where, :3] = tones[np.clip(band, 0, 5)][where]
        trim[where, 3] = 255
        body = trim[up:up + high * k]
        if kind == 'ice':
            colors = ((0xFFFFFF, 0xC4E8FC, 0x8CCBF0), (0xFFFFFF, 0x8CCBF0, 0x5AA6DC), (0x5AA6DC, 0x8CCBF0, 0xC4E8FC))
            for i in range(round(w * high / (16.0 if k == 4 else 14.0))):
                at, low = int(rng.integers(0, w)), int(rng.integers(k, (10 if part else 12) * k - 2))
                size = int(rng.choice((0, 1, 2, 3), p=(.45, .3, .17, .08))) if k == 4 else int(rng.choice((0, 1), p=(.7, .3)))
                frost_star(body, at, low, size, colors[int(rng.integers(0, 3)) if size < 2 else 0])
        if kind == 'all_season' and part > 0:   # cords in the colour of the sun on the right, of the sky on the left
            cord = shades(0xF0A03C if part in (1, 3) else 0x58B8E8, .68, .9, 1.04, 1.35)
            for row in (1, 5, 9):
                yy, xx = np.mgrid[0:k, 0:w]
                look = np.where((yy == 0) | (yy == 3), 1, np.where((xx + yy) % 4 < 2, 3, 2)) if k == 4 else np.where(yy == 0, 2 + (xx % 2), 1)
                look = np.where((yy == 3) & ((xx + yy) % 4 == 3), 0, look) if k == 4 else look
                body[row * k:(row + 1) * k, :, :3] = cord[look]
                body[row * k:(row + 1) * k, :, 3] = 255
        if part == 0:
            if kind == 'linen':
                stitched(body, 7, 0, (mirrored(RHOMB[2]) * 3) if k == 4 else mirrored(("rk", "kr")) * 3, k)
            if kind in ('wool', 'all_season'):
                for row in (2, 5, 8):
                    button(body, 7.5, row + .5, 0x7A4A2A if kind == 'wool' else 0xE8D48A, k, kind == 'wool')
        lids = (part == 0 and kind == 'fur', False)
        wrap(over, box, k, trim, lids)
        if part == 0 and kind == 'fur':   # the collar lies on the shoulders, too
            x0, y0 = (u + deep) * k, v * k
            along, way = lid(wide * k, deep * k)
            over[y0:y0 + deep * k, x0:x0 + wide * k] = opaque(tones[band[up - 1 - np.minimum(way, up - 1), along]])
    settle(grey, f'entity/{kind}_undersuit', LIMBS, k)
    return grey, over


# ---------------------------------------------------------------- fur for the collars, and snow


def lining(k):
    """Fleece that fits together in every direction, because every part of the armour takes another piece of it."""
    tone = tufts(64 * k, 64 * k, k, np.random.default_rng(77), long=9, wide=6, gap=.5, spread=.7, lean=0)
    im = opaque(greys(176, 198, 216, 232, 245, 255)[tone])
    change = round(read('entity/lining')[..., 0].mean() - im[..., 0].mean())
    im[..., :3] = np.clip(im[..., :3].astype(int) + change, 0, 255)
    return im


def snow_cover(k):
    """Three sprinklings of powder, each with the flakes of the one before, as in resources.py, and the clumps for upright sides."""
    rng = np.random.default_rng(12)
    n = 64 * k
    drift = noise(n, n, 1.6 * k, rng) * .6 + noise(n, n, .7 * k, rng) * .4
    arrival = drift + rng.random((n, n)) * .55
    heaps = noise(n, n, 2.6 * k, rng) * .55 + noise(n, n, 1.2 * k, rng) * .45
    light = (np.roll(heaps, 1, (0, 1)) - np.roll(heaps, -1, (0, 1))) * -k * 2.2
    tone = np.clip(np.round(3.2 + light * 2.4 + (heaps - .5) * 2.2), 0, 4).astype(int)
    grain = rng.random((n, n))
    tone = np.where(grain > .985, 4, np.where(grain < .02, np.maximum(tone - 1, 0), tone))
    powder = opaque(ramp(0xD8E3F0, 0xE4EDF7, 0xF0F6FC, 0xFBFDFF, 0xFFFFFF)[tone])
    bands = []
    for share in (.2, .4, .6):
        band = powder.copy()
        band[..., 3] = np.where(arrival <= np.quantile(arrival, share), 255, 0)
        bands.append(band)
    # Upright sides only have clumps of flakes, each with a lit rim at the top and a thin edge.
    clumps = noise(n, n, 2.3 * k, rng) * .6 + noise(n, n, 1.0 * k, rng) * .4
    lowest = np.quantile(clumps, .72)
    flakes = opaque(ramp(0xD8E3F0, 0xE8F0F8, 0xF6FAFD, 0xFFFFFF)[np.clip(np.round(1.4 + light * 1.6 + (clumps - lowest) * 16), 0, 3).astype(int)])
    there = clumps > lowest
    flakes[there & ~np.roll(there, 1, 0), :3] = 255
    flakes[..., 3] = np.where(there, np.where(clumps > np.quantile(clumps, .79), 245, 185), 0)
    loose = rng.random((n, n)) > 1 - .012 * 4 / k
    flakes[loose & ~there] = (255, 255, 255, 215)
    return np.concatenate(bands + [flakes])


# ---------------------------------------------------------------- the sled


def planks(h, w, rng, k, knots=1):
    """Wood with its grain from the top to the bottom. Tones 0 to 5."""
    y, x = np.mgrid[0:h, 0:w]
    bend = (noise(h, w, (h / 3, max(3, w / 2)), rng, wrap=False) - .5) * 2.4 * k / 4
    lines = noise(1, 4 * w + 80, (1, 1.15 if k == 4 else 1.0), rng)[0]
    at = x + bend + 8
    for _ in range(knots):
        cy, cx = rng.uniform(h * .2, h * .8), rng.uniform(w * .3, w * .7)
        far = np.hypot((y - cy) / 3.2, x - cx)
        at = at + np.sign(x - cx + .01) * 1.6 * np.exp(-far ** 2 / (1.2 * k / 4 + .6) ** 2)
    tone = np.clip(np.round(3 + (lines[np.clip(np.round(at).astype(int), 0, lines.size - 1)] - .5) * 4.4), 1, 5)
    return tone.astype(int)


def nail(im, x, y, k, light=0xA8A29A):
    """The head of an iron nail, with a shade below it."""
    if k == 4:
        c = shades(light, .4, .62, 1, 1.5)
        for j, row in enumerate(("32", "21")):
            for i, q in enumerate(row):
                im[y + j, x + i, :3] = c[int(q)]
        im[y + 2, x:x + 2, :3] = im[y + 2, x:x + 2, :3] * .72
        im[y:y + 2, x + 2, :3] = im[y:y + 2, x + 2, :3] * .8
    else:
        im[y, x, :3] = shades(light, .8)[0]
        im[y + 1, x, :3] = im[y + 1, x, :3] * .75


def sled(k):
    im = blank(128 * k, 64 * k)
    rng = np.random.default_rng(9)
    boards = ramp(0x8E6A3E, 0xA27C4A, 0xB48B55, 0xC0965E, 0xCBA36A, 0xD8B47C)
    beams = ramp(0x4A3018, 0x5A3C20, 0x674426, 0x704C2C, 0x7D5835, 0x8C6641)
    iron = ramp(0x3E4248, 0x565B62, 0x70767E, 0x8E959D, 0xB4BBC2)

    def cover(x, y, w, h, colors, along=False, knots=0):
        """Wood on one side of a box, with the grain down it or, with along, from left to right."""
        h, w = h * k, w * k
        tone = planks(w, h, rng, k, knots).T if along else planks(h, w, rng, k, knots)
        im[y * k:y * k + h, x * k:x * k + w] = opaque(colors[tone])
        return im[y * k:y * k + h, x * k:x * k + w]

    def edges(part, colors):
        """A lighter edge at the upper left and a darker one at the lower right, worn in places."""
        worn = noise(1, part.shape[0] + part.shape[1], (1, k), rng)[0]
        h, w = part.shape[:2]
        part[:, 0, :3] = np.where(worn[:h, None] > .35, colors[5], part[:, 0, :3])
        part[:, -1, :3] = np.where(worn[:h, None] > .2, colors[1], part[:, -1, :3])
        part[0, :, :3] = np.where(worn[:w, None] > .4, colors[5], part[0, :, :3])
        part[-1, :, :3] = colors[0]

    # everything between the sides first, so that no hole is left where the normal texture has wood
    cover(0, 0, 52, 23, boards)
    cover(0, 24, 52, 27, beams)
    for x in (22, 25):   # a board from below and from above, nailed to the crossbars
        part = cover(x, 0, 3, 22, boards, knots=1)
        edges(part, boards)
        for z in (-8.5, 8.5):
            for at in (.5, 2.5) if k == 4 else (1.5,):
                nail(im, int((x + at) * k) - 1, int((11 - z) * k) - 1, k)
    for x, w in ((0, 22), (25, 22), (22, 3), (47, 3)):
        part = cover(x, 22, w, 1, boards, along=w == 22)
        part[0, :, :3] = boards[1 if k == 4 else 2]
        part[-1, :, :3] = boards[4]
        if w == 3:   # the ends show the rings of the tree
            y, xx = np.mgrid[0:k, 0:3 * k]
            part[..., :3] = boards[np.where((np.hypot(xx - 1.2 * k, (y + k) * 1.4).astype(int)) % 2 == 0, 1, 3)]
    for x in (24, 25):   # the runners from below and from above
        part = cover(x, 24, 1, 24, beams)
        part[:, 0, :3], part[:, -1, :3] = beams[5], beams[1]
        if x == 24:   # an iron band on which they glide, with bright scratches
            y, xx = np.mgrid[0:24 * k, 0:k]
            tone = np.where(xx == 0, 3, np.where(xx == k - 1, 1, 2)) + (noise(24 * k, k, (k * 1.5, 1), rng) > .72)
            part[..., :3] = iron[np.clip(tone, 0, 4)]
            for at in range(2, 24, 5):
                part[at * k, k // 2 - 1:k // 2 + 1, :3] = iron[0]
    for x, w in ((0, 24), (25, 24), (24, 1), (49, 1)):
        part = cover(x, 48, w, 1, beams, along=True)
        part[-1, :, :3] = np.where(noise(1, w * k, (1, k), rng)[0][:, None] > .3, beams[5], beams[4])
        part[0, :, :3] = np.where((np.arange(w * k) // 3 % 4 == 0)[:, None], iron[3], iron[2])
        if k == 4:
            part[1, :, :3] = beams[0]
    cover(52, 0, 76, 8, beams)   # posts and the curls of the runners
    im[2 * k:4 * k, 52 * k:128 * k][:, ::k, :3] = beams[5]
    im[2 * k:4 * k, 53 * k - 1:128 * k][:, ::k, :3] = beams[1]
    # the crossbars: red paint, rubbed off along the edges and where the boards lie
    red = ramp(0x6E1F18, 0x8E2A20, 0xA4342A, 0xB43C2E, 0xC44E3C, 0xD86A54)
    part = cover(52, 8, 76, 6, red, along=True)
    h, w = part.shape[:2]
    y, x = np.mgrid[0:h, 0:w]
    row = y % k
    strokes = noise(h, w, (1, 4 * k), rng, wrap=False)
    tone = np.where(strokes > .72, 4, np.where(strokes < .2, 2, 3))
    if k == 4:
        tone = np.where(row == 0, 4 + (strokes > .6), np.where(row == 3, 2 - (strokes < .4), tone))
    part[..., :3] = red[tone]
    rub = noise(h, w, (k * .4, k * 1.2), rng, wrap=False) + np.where((row == 0) | (row == k - 1), .1, -.12)
    bare = rub > .91
    part[bare, :3] = boards[2]
    part[moved(bare, 0, 1) & ~bare, :3] = red[1]
    for at in (53, 66):   # bolts over the runners, at the top, the bottom and the front
        for x0 in (at, at + 12):
            for y0 in (8, 9):
                c = iron[[3, 1]] if k == 4 else iron[[2, 1]]
                yy, xx = y0 * k + k // 4, x0 * k + k // 4
                im[yy:yy + max(1, k // 2), xx:xx + max(1, k // 2), :3] = c[0]
                if k == 4:
                    im[yy + 1, xx + 1, :3] = c[1]
                    im[yy + 2, xx:xx + 2, :3] = red[0]
    old = read('entity/sled')
    im[~np.repeat(np.repeat(old[..., 3] > 0, k, 0), k, 1)] = 0
    return im


# ---------------------------------------------------------------- the tornado


def tornado(k):
    """The same streaks as in the normal texture, drawn anew with more detail: threads of dust, and things that fly in it."""
    n = 64 * k
    f, rng = streaks(n)
    f = np.clip((f - .5) * 1.7 + .5, 0, 1)
    own = np.random.default_rng(40)
    y, x = np.mgrid[0:n, 0:n]
    wave = np.round(1.1 * k * np.sin(2 * math.pi * (x / n + y * 2 / n)) + .5 * k * np.sin(2 * math.pi * (2 * x / n - y * 3 / n + .3))).astype(int)
    threads = (noise(n, n, (.42 * k, 9 * k), own) - .5) * .6 + (noise(n, n, (.9 * k, 16 * k), own) - .5) * .5
    threads = threads[(y + wave) % n, x]
    g = np.clip(f + threads * (.35 + .5 * f), 0, 1)
    g = np.round(g * 14) / 14
    shade = 130 + g * 125
    alpha = 70 + np.clip(g * 1.5, 0, 1) * 185
    for _ in range(90):   # grains and chaff
        py, px = own.integers(0, n, 2)
        long = int(own.integers(1, k + 1))
        dark = own.random() < .55
        for i in range(long):
            at = (py + (i // 3) * int(own.integers(0, 2))) % n, (px + i) % n
            shade[at] = 112 if dark else 252
            alpha[at] = max(alpha[at], 225)
    s = np.clip(np.round(shade), 0, 255).astype(np.uint8)
    return np.dstack([s, s, s, np.clip(np.round(alpha), 0, 255).astype(np.uint8)])


def streaks(n):
    """The big shapes: the sum of waves that tools/resources.py makes, for any size."""
    rng = np.random.default_rng(4)
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 * np.pi
    f = np.zeros((n, n))
    for _ in range(70):
        a, b = rng.integers(0, 4), rng.integers(1, 15)
        f += np.sin(a * x + b * y * rng.choice((-1, 1)) + rng.uniform(0, 6.28)) / (1 + .12 * b + .5 * a)
    return (f - f.min()) / (f.max() - f.min()), rng


# ---------------------------------------------------------------- icons of the body

def mix(a, b, t):
    """A colour between two."""
    return int(sum(round(p + (q - p) * t) << s for p, q, s in zip(rgb(a), rgb(b), (16, 8, 0))))


def layers(im, k, *shapes):
    """Shapes that lie in each other, each as (points, colour, colour of its rim). The rim is one pixel, and only there at 64x."""
    for points, color, rim in shapes:
        mask = blob(points, im.shape[:2], k)
        paint(im, mask, color)
        if rim is not None and k == 4:
            paint(im, mask & ~thin(mask), rim)


def log_fire(im, k, y, glow):
    """Two charred logs, with embers between them."""
    shape = im.shape[:2]
    wood = stroke([(4.5, y + .5), (11.5, y + .5)], 1, shape, k)
    yy, xx = np.mgrid[0:shape[0], 0:shape[1]]
    row = yy - int(y * k)
    if k == 4:
        tone = np.where(row == 0, 0x7C5232, np.where(row == 3, 0x38220F, 0x5A3A22))
        for value in np.unique(tone):
            paint(im, wood & (tone == value), int(value))
        for x in (5.5, 7.3, 9.6):
            paint(im, wood & (np.abs(xx - int(x * k)) <= 1) & (row == 0), glow)
            paint(im, wood & (xx == int(x * k)) & (row == 1), mix(glow, 0x5A3A22, .4))
        for x in (4, 11.75):
            paint(im, wood & (xx == int(x * k)) & (row > 0) & (row < 3), 0xA87848)
    else:
        paint(im, wood, 0x5A3A22)
        paint(im, wood & (row == 0) & (xx % 5 == 1), glow)
        paint(im, wood & (row == 1), 0x44290F)


def flame(k, kind):
    im = blank(16 * k, 16 * k)
    if kind == 0:
        layers(im, k,
               ([(7.3, .7, 1), (7.9, 3.3), (8.8, 5.5), (10.2, 6.5), (11.6, 5.6), (12.8, 2.8, 1), (13, 5.4), (13.9, 7.7), (14, 10.4), (13, 12.9), (10.9, 14.6), (8, 15),
                 (5.2, 14.7), (3, 13), (2, 10.4), (2.3, 8.2), (3.6, 6.2), (5.3, 4.2), (6.6, 2.5)], 0xE0552A, 0xCE4822),
               ([(6.9, 3.8, 1), (7.8, 6.3), (9.4, 7.9), (11, 8.2), (12.2, 6.8, 1), (12.6, 9.4), (12.2, 11.4), (10.8, 13), (9, 13.8), (6.4, 13.6), (4.7, 12), (4.2, 10.2),
                 (4.9, 8.2), (6.1, 6.2)], 0xF59A2E, 0xEE7C2A),
               ([(7.3, 7.2, 1), (8.5, 9), (9.9, 10.8), (9.9, 12.8), (8.7, 13.8), (6.7, 13.7), (5.7, 12.2), (5.9, 10.2), (6.8, 8.8)], 0xFFD85A, 0xFBB93F),
               ([(7.9, 10, 1), (8.9, 11.9), (8.9, 13.1), (8, 13.7), (7, 13.1), (7, 11.9)], 0xFFF8D8, 0xFFEC9C))
    elif kind == 1:
        layers(im, k,
               ([(7.6, 2.8, 1), (8, 4.9), (8.8, 6.5), (9.5, 6.4), (10.7, 4.7, 1), (11, 6.8), (12.3, 8.6), (12.9, 10.6), (12.2, 12.8), (10.6, 14.1), (5.2, 14.1), (3.6, 12.6),
                 (3, 10.6), (3.6, 8.6), (4.8, 6.8), (6.3, 5)], 0xE0552A, 0xCE4822),
               ([(6.9, 6, 1), (7.8, 7.8), (9.4, 8.3), (10.4, 7.6, 1), (11.3, 10), (11, 11.8), (9.8, 13), (6, 13.1), (4.8, 11.7), (4.9, 9.7), (6, 7.9)], 0xF59A2E, 0xEE7C2A),
               ([(7.5, 8.6, 1), (8.9, 10.6), (8.9, 12.1), (7.5, 12.8), (6, 12.1), (6.2, 10.6)], 0xFFD85A, 0xFBB93F))
        log_fire(im, k, 14, 0xF59A2E)
    else:
        layers(im, k,
               ([(7.3, 2.7, 1), (8.3, 4.6), (9, 6.5), (10, 7), (11.6, 5.5, 1), (12, 7.6), (12.1, 10.4), (11, 12.6), (9.4, 13.1), (6.4, 13.1), (4.8, 12.3), (4, 10.4), (4.2, 8.4),
                 (5.2, 6.6), (6.3, 4.8)], 0x9CB4C8, 0x88A3BA),
               ([(7.1, 5, 1), (8.2, 7), (9.4, 8.1), (10.7, 8, 1), (10.8, 10), (10.2, 11.5), (9, 12.2), (6.4, 12.1), (5.1, 10.8), (5.2, 9), (6.3, 7.3)], 0xD2E0EA, 0xB8CBDA),
               ([(7.4, 8.4, 1), (8.7, 10.3), (8.6, 11.5), (7.6, 12), (6.5, 11.6), (6.1, 10.5)], 0xFFF8D8, 0xF0EEDC))
        log_fire(im, k, 13, 0xD2E0EA)
    return im


def arms(k, shape, wide, cx=8.0, cy=8.0, size=1.0, twig=.75):
    """The lines of a snow crystal: a cross, the arms between it, and their twigs."""
    out = np.zeros(shape, bool)
    for i in range(8):
        a = i * math.pi / 4
        long = 7.3 if i % 2 == 0 else 6.9
        along = np.array((math.cos(a), math.sin(a)))
        at = lambda far, side=0.0: (cx + size * (along[0] * far - along[1] * side), cy + size * (along[1] * far + along[0] * side))
        out |= stroke([at(0), at(long)], wide, shape, k, wide * .7)
        for far, reach in ((4.3, 2.1), (2.5, 1.2)) if i % 2 == 0 else ((4.2, 1.9),):
            for side in (-1, 1):
                out |= stroke([at(far), at(far + reach * .8, side * reach * .8)], wide * twig, shape, k, wide * .6)
    x, y = spots(shape, k)
    out |= (np.abs(x - cx) + np.abs(y - cy) <= 1.7 * size) & (np.maximum(np.abs(x - cx), np.abs(y - cy)) <= 1.2 * size)
    return out


def flake(k, white):
    """Frost that bites a little, and the snowflake with the cold blue rim."""
    im = blank(16 * k, 16 * k)
    shape = im.shape[:2]
    line = arms(k, shape, .95 if k == 4 else .8 if white else .88)
    if white:
        rim = grow(line, 1) if k == 2 else ndimage.distance_transform_edt(~line) <= 2.9
        paint(im, rim, 0x3F7FD0)
        if k == 4:
            paint(im, rim & ~thin(np.pad(rim, 1), 1)[1:-1, 1:-1], 0x2B5FA8)
            paint(im, rim & moved(line, 1, 1) & ~line, 0x6FA6E6)
    bright, body, dark = (0xFFFFFF, 0xFFFFFF, 0xD4E8FA) if white else (0xEAF7FF, 0xC4E4FA, 0x93C3EA)
    paint(im, line, body)
    if k == 4:
        paint(im, line & ~moved(line, -1, -1), dark)
        paint(im, line & ~moved(line, 1, 1) & moved(line, -1, -1), bright)
    x, y = spots(shape, k)
    core = np.abs(x - 8) + np.abs(y - 8)
    paint(im, core < 1.15, bright)
    if k == 4:
        paint(im, core < .5, 0xA8D0F4 if white else 0x93C3EA)
    return im


def droplet(shape, k, points, colors, line, shine=True):
    """A drop of water. Colours: outline, deep, body, light, shine."""
    im = blank(shape[1], shape[0])
    edge, deep, body, light, glint = colors
    outer = blob(points, shape, k)
    inner = ndimage.distance_transform_edt(np.pad(outer, 1))[1:-1, 1:-1] > line
    paint(im, outer, edge)
    paint(im, inner, body)
    x, y = spots(shape, k)
    xs, ys = x[inner], y[inner]
    cx, r = (xs.min() + xs.max()) / 2, (xs.max() - xs.min()) / 2
    cy = ys.max() - r
    paint(im, inner & (np.hypot(x - cx + .3 * r, y - cy + .38 * r) > 1.06 * r) & (y > cy - .1 * r) & (x > cx - .75 * r), deep)
    paint(im, inner & (y < cy + .5 * r) & (x < cx) & (np.hypot(x - cx - .2 * r, y - cy) > .78 * r), light)
    if k == 4:
        inside = thin(inner, 1)
        paint(im, inside & (np.hypot(x - cx, y - cy) > .62 * r) & (np.hypot(x - cx, y - cy) < .82 * r) & (x > cx + .15 * r) & (y > cy + .25 * r), mix(deep, light, .55))
    if shine:
        paint(im, inner & (((x - cx + .44 * r) / .2) ** 2 + ((y - cy + .05 * r) / .42) ** 2 < r * r), glint)
        if k == 4:
            paint(im, inner & (np.hypot(x - cx + .3 * r, y - cy - .56 * r) < .13 * r), glint)
    return im


def ball(im, cx, cy, r, colors, k, light=(-.5, -.6)):
    """A round body in a few tones, dark colours first, lit from the upper left."""
    x, y = spots(im.shape[:2], k)
    dx, dy = (x - cx) / r, (y - cy) / r
    far = np.hypot(dx, dy)
    n = len(colors)
    tone = .5 + .5 * (dx * light[0] + dy * light[1]) / .78 - .35 * np.clip(far - .6, 0, 1)
    level = np.clip((tone * 1.15 * n).astype(int), 0, n - 1)
    for i, c in enumerate(colors):
        paint(im, (far <= 1) & (level == i), c)


def sun_icon(k, heat):
    """Three suns: mild, hot, and blazing with rays like flames."""
    im = blank(16 * k, 16 * k)
    shape = im.shape[:2]
    c = 7.5
    ring = lambda r, cx=c, cy=c: disc(cx, cy, r, shape, k)
    if heat == 0:
        for i in range(8):
            a = i * math.pi / 4
            at = lambda r: (c + r * math.cos(a), c + r * math.sin(a))
            near, far = (4.7, 6.5) if i % 2 == 0 else (5.2, 7.4)
            ray = stroke([at(near), at(far)], 1.05, shape, k, .65)
            paint(im, ray, 0xE8A52C)
            if k == 4:
                paint(im, ray & ~moved(ray, 1, 1) & moved(ray, -1, -1), 0xF6C456)
        paint(im, ring(3.6), 0xF0A828)
        if k == 4:
            paint(im, ring(3.6) & ~ring(3.62, c - .3, c - .3), 0xD88C1C)
        paint(im, ring(2.85), 0xFFD85A)
        paint(im, ring(2.2, c - .25, c - .25), 0xFFE684 if k == 4 else 0xFFD85A)
        paint(im, ring(1.35, c - .55, c - .4), 0xFFF4C0)
        return im
    ray, edge, ringed, gold, core, middle = ((0xF08A24, 0xD86E14, 0xF59A2E, 0xFFD048, 0xFFF8D8, 0xFFE48C) if heat == 1 else
                                             (0xD8301E, 0xB01E14, 0xF0552A, 0xFF9A3A, 0xFFE08A, 0xFFBC5C))
    rays = np.zeros(shape, bool)
    bend = 0 if heat == 1 else .5
    for i in range(8):
        a = i * math.pi / 4
        at = lambda r, side=0.0: (c + r * math.cos(a) - side * math.sin(a), c + r * math.sin(a) + side * math.cos(a))
        if i % 2 == 0:
            rays |= polygon(smooth([(*at(3.8, -2.7), 1), at(5.4, -1.05 + bend), (*at(7.8, bend * .4), 1), at(5.4, 1.05 + bend), (*at(3.8, 2.7), 1)]), shape, k)
        else:
            rays |= polygon(smooth([(*at(4.2, -1.5), 1), at(6.2, -.55 + bend), (*at(8.9, bend * -.2), 1), at(6.2, .55 + bend), (*at(4.2, 1.5), 1)]), shape, k)
    rays |= ring(5.1)
    paint(im, rays, ray)
    if k == 4:
        paint(im, rays & ~moved(rays, -1, -1), edge)
    paint(im, ring(4.5), ringed)
    paint(im, ring(3.5), gold)
    if k == 4:
        paint(im, ring(4.5) & ~ring(4.5, c + .28, c + .28), mix(ringed, gold, .5))
        paint(im, ring(3.5) & ~ring(3.5, c - .28, c - .28), mix(ringed, gold, .5))
    paint(im, ring(2.5, c - .15, c - .15), middle if k == 4 else gold)
    paint(im, ring(1.7, c - .1, c - .1), core)
    return im


def body(k):
    drop = [(9.5, 5.7, 1), (10.9, 8.2), (12.4, 10.4), (12.9, 12.3), (12, 14.2), (10, 15), (8, 14.2), (7.1, 12.3), (7.4, 10.3), (8.5, 8.2)]
    parts = [flame(k, 0), flame(k, 1), flame(k, 2), flake(k, False), flake(k, True),
             droplet((16 * k, 16 * k), k, drop, (0x24508C, 0x3B7CC8, 0x5AA0E4, 0x9CCCF4, 0xF0F8FF), .75 * k), sun_icon(k, 0), sun_icon(k, 1), sun_icon(k, 2)]
    return np.concatenate(parts, axis=1)


def water(k):
    drop = [(4.5, 0 if k == 4 else .7, 1), (5.3, 1.9), (6.7, 3.7), (7.9, 5.3), (7.9, 6.9), (6.6, 8.4), (4.5, 9), (2.4, 8.4), (1.1, 6.9), (1.1, 5.3), (2.3, 3.7), (3.7, 1.9)]
    full = droplet((9 * k, 9 * k), k, drop, (0x12305E, 0x2A6CC0, 0x3F92E8, 0x74B6F6, 0xD8F0FF), .78 * k)
    half = full.copy()
    half[:, :4 * k] = 0
    empty = droplet((9 * k, 9 * k), k, drop, (0x14181E, 0x2A313A, 0x343C46, 0x3E4752, 0x46505C), .78 * k, shine=False)
    return np.concatenate([full, half, empty], axis=1)


def signs(k):
    """The three signs on lined armour: a ball of fleece, a tuft of fur and a block of ice."""
    shape = (7 * k, 7 * k)
    wool, pelt, ice = (blank(7 * k, 7 * k) for _ in range(3))
    x, y = spots(shape, k)
    # wool: round curls in a ring around the middle
    curls = [(3.5 + 2 * math.cos(i * math.pi / 3.5 + .3), 3.5 + 2 * math.sin(i * math.pi / 3.5 + .3), 1.45) for i in range(7)] + [(3.5, 3.5, 1.5)]
    outer = np.zeros(shape, bool)
    for cx, cy, r in curls:
        outer |= disc(cx, cy, r, shape, k)
    outer = ndimage.binary_opening(np.pad(outer, 2), np.ones((3, 3)))[2:-2, 2:-2]
    paint(wool, outer, 0x4A4A52)
    inner = ndimage.distance_transform_edt(np.pad(outer, 1))[1:-1, 1:-1] > (.6 * k if k == 4 else 1)
    for cx, cy, r in curls:
        here = disc(cx, cy, r - .1, shape, k) & inner
        paint(wool, here, 0xD4D4DC)
        paint(wool, here & disc(cx - .25, cy - .25, r - .45, shape, k), 0xFFFFFF)
        if k == 4:
            spiral = here & (np.hypot(x - cx - .1, y - cy - .1) < .75) & (np.hypot(x - cx - .1, y - cy - .1) > .4) & (x + y > cx + cy - .4)
            paint(wool, spiral, 0xC2C2CC)
    # fur: a pelt with tufts that stand up
    edge = smooth([(1.1, 6), (.1, 3.6), (.3, 1.6, 1), (1.4, 2), (2.2, .1, 1), (3.2, 1.4), (4.5, 0, 1), (5, 1.4), (6.5, 1, 1), (6.2, 2.4), (7, 3.6), (6, 5.8), (3.6, 7)])
    outer = polygon(edge, shape, k)
    paint(pelt, outer, 0x4A2E1A)
    inner = ndimage.distance_transform_edt(np.pad(outer, 1))[1:-1, 1:-1] > (.62 * k if k == 4 else 1)
    tone = tufts(7 * k, 7 * k, k, np.random.default_rng(4), long=10, wide=5, gap=.42, spread=.3, lean=.25)
    paint(pelt, inner, ramp(0x8A623C, 0x9E7650, 0xB88E60, 0xD0A878, 0xE4BE90, 0xF4D8B0)[tone])
    # ice: a block with a bright corner and a crack
    outer = polygon(smooth([(1, 0, 1), (6, 0, 1), (7, 1, 1), (7, 6, 1), (6, 7, 1), (1, 7, 1), (0, 6, 1), (0, 1, 1)], 2), shape, k)
    paint(ice, outer, 0x2A5A8C)
    inner = ndimage.distance_transform_edt(np.pad(outer, 1))[1:-1, 1:-1] > (.75 * k if k == 4 else 1)
    paint(ice, inner, 0x8CC4F0)
    paint(ice, inner & (x + y > 8.6), 0x6CAEE4)
    paint(ice, inner & (x + y < 4.6), 0xF2FBFF)
    paint(ice, inner & (x + y < 5.6) & (x + y > 5) if k == 4 else inner & False, 0xC4E6FC)
    paint(ice, inner & (np.abs(x - y - .6) < 1.5) & (x + y > 7.2) & (x + y < 8), 0xF2FBFF)
    if k == 4:
        paint(ice, inner & (np.abs(x - y - .6) < .7) & (x + y > 8.5) & (x + y < 9.1), 0xD4EEFE)
        rim = inner & ~thin(inner)
        paint(ice, rim & (x + y > 7), 0x4E92CC)
    return np.concatenate([wool, pelt, ice], axis=1)


# ---------------------------------------------------------------- icons of the weather

PUFFS = ((5.4, 5.5, 3.2), (9.5, 4.1, 4.0), (12.6, 5.9, 2.7), (7.3, 4.6, 2.9), (3.4, 6.4, 1.8))


def cloud(im, y0, color, dark, k):
    """A heap of round puffs on a flat base, lit from the upper left."""
    shape = im.shape[:2]
    x, y = spots(shape, k)
    high, tone = np.full(shape, -1.0), np.zeros(shape)
    for cx, cy, r in PUFFS:
        dx, dy = (x - cx) / r, (y - y0 - cy) / r
        up = np.sqrt(np.maximum(0, 1 - dx * dx - dy * dy))
        here = (dx * dx + dy * dy <= 1) & (up * r > high)
        high[here] = (up * r)[here]
        tone[here] = (-.45 * dx - .78 * dy + .32 * up)[here]
    base = y0 + 8
    inside = ((high >= 0) | (y > y0 + 5.5) & (x > 3) & (x < 14)) & (y < base) & ~((y > base - .5) & ((x < 2.1) | (x > 14.7))) & ~((y > base - .25) & ((x < 2.6) | (x > 14.2)))
    steps = [(1.2, mix(color, 0xFFFFFF, .5)), (.62, mix(color, 0xFFFFFF, .24)), (.18, color), (-9, mix(color, dark, .5))]
    if k == 2:
        steps = [(.6, mix(color, 0xFFFFFF, .28)), (-9, color)]
    last = np.full(shape, 9.0)
    for least, c in steps:
        paint(im, inside & (tone >= least) & (tone < last), c)
        last = np.full(shape, least)
    low = y0 + 6 + (.3 * np.sin(x * 2.1 + y0 * 2) if k == 4 else 0)
    paint(im, inside & (y >= low), dark)
    if k == 4:
        paint(im, inside & (y >= base - .5), mix(dark, 0x2A3440, .22))
    return inside


def rain(im, x, y0, y1, color, k, slant=0.0, wide=.72):
    """A falling drop: thin above, round and lighter below."""
    ray = stroke([(x, y0), (x - slant, y1)], wide * .45, im.shape[:2], k, wide)
    paint(im, ray, color)
    if k == 4:
        paint(im, ray & ~moved(ray, 1, 0) & moved(ray, -1, 0), mix(color, 0xFFFFFF, .38))
    else:
        xx, yy = spots(im.shape[:2], k)
        paint(im, ray & (yy > y1 - .4), mix(color, 0xFFFFFF, .3))


def small_flake(im, cx, cy, k, color=0x5E9AD0):
    """A little star of snow with a blue rim."""
    shape = im.shape[:2]
    if k == 2:
        x0, y0 = int(cx * 2) - 1, int(cy * 2) - 1
        for j, row in enumerate((".bb.", "bwwb", "bwwb", ".bb.")):
            for i, c in enumerate(row):
                if c != '.' and 0 <= y0 - 1 + j < shape[0] and 0 <= x0 - 1 + i < shape[1]:
                    im[y0 - 1 + j, x0 - 1 + i] = (*rgb(color if c == 'b' else 0xFFFFFF), 255)
        return
    line = np.zeros(shape, bool)
    for i in range(3):
        a = math.pi / 2 + i * math.pi / 3
        line |= stroke([(cx - 1.25 * math.cos(a), cy - 1.25 * math.sin(a)), (cx + 1.25 * math.cos(a), cy + 1.25 * math.sin(a))], .3, shape, k)
    paint(im, grow(line) & disc(cx, cy, 1.7, shape, k), color)
    paint(im, line, 0xFFFFFF)
    paint(im, disc(cx, cy, .5, shape, k), 0xFFFFFF)


def gust(im, points, color, k, wide=1.0):
    """A gust of wind with a curl at its end."""
    line = smooth(points, closed=False)
    mask = stroke(line, wide * .6, im.shape[:2], k, wide * 1.12)
    paint(im, mask, color)
    if k == 4:
        paint(im, mask & ~moved(mask, 0, 1), mix(color, 0xFFFFFF, .3))
        paint(im, mask & ~moved(mask, 0, -1), mix(color, 0x20303C, .25))


def weather(k):
    icons = [blank(16 * k, 16 * k) for _ in range(14)]
    shape = (16 * k, 16 * k)
    x, y = spots(shape, k)
    # clear sky
    im = icons[0]
    for i in range(8):
        a = i * math.pi / 4
        near = 4.7 if k == 4 else 5.3
        ray = stroke([(8 + near * math.cos(a), 8 + near * math.sin(a)), (8 + 6.7 * math.cos(a), 8 + 6.7 * math.sin(a))], 1.15, shape, k, .6)
        paint(im, ray, 0xF0B428)
        if k == 4:
            paint(im, ray & ~moved(ray, -1, -1), 0xD8951A)
    paint(im, disc(8, 8, 3.8, shape, k), 0xF0B428)
    if k == 4:
        paint(im, disc(8, 8, 3.8, shape, k) & ~disc(7.65, 7.65, 3.75, shape, k), 0xD8951A)
    paint(im, disc(7.6, 7.6, 2.6, shape, k), 0xF8CC50)
    if k == 4:
        paint(im, disc(7.2, 7.2, 1.5, shape, k), 0xFFE284)
    # wind
    gust(icons[1], [(2, 7.7), (6, 7.3), (10, 7.8), (13, 7.5), (14.2, 6), (13.2, 4.6), (11.8, 5.3)], 0x6E8494, k)
    gust(icons[1], [(2.8, 4.4), (6, 4.7), (9, 4.4), (10.9, 3.5), (10.6, 1.9), (9.2, 2)], 0x6E8494, k, .9)
    gust(icons[1], [(4.4, 10.4), (7, 10.8), (10, 10.6), (12, 11.6), (11.6, 13.2), (10.2, 12.9)], 0x6E8494, k, .9)
    # fog
    for i, at in enumerate((4, 6, 8, 10, 12)):
        left, right = 2 + i % 2 * 2, 14 - (i + 1) % 2 * 2
        line = [(left + .5 + (right - left - 1) * t / 8, at + .5 + (.28 * math.sin(t * 1.1 + i * 2) if k == 4 else 0)) for t in range(9)]
        color = 0x9AA4AA if i % 2 else 0x7C888E
        mask = stroke(line, .95, shape, k)
        paint(icons[2], mask, color)
        if k == 4:
            paint(icons[2], mask & ~moved(mask, 0, 1), mix(color, 0xFFFFFF, .28))
            gap = (left + right) / 2 + (-2.2, 1.6, -.6, 2.4, .4)[i]
            icons[2][(np.abs(x - gap - (y - at) * .5) < .35) & mask, 3] = 0
    # heat
    im = icons[3]
    for i in range(8):
        a = i * math.pi / 4
        at = lambda far, side=0.0: (8 + far * math.cos(a) - side * math.sin(a), 8 + far * math.sin(a) + side * math.cos(a))
        ray = stroke(smooth([at(5.3), at(6.2, .28), at(7.1, -.2)], closed=False) if k == 4 else [at(5.8), at(7.2)], 1.15, shape, k, .6)
        paint(im, ray, 0xE0521C)
        if k == 4:
            paint(im, ray & ~moved(ray, -1, -1), 0xBE3A10)
    paint(im, disc(8, 8, 4.6, shape, k), 0xE0521C)
    if k == 4:
        paint(im, disc(8, 8, 4.6, shape, k) & ~disc(7.7, 7.7, 4.6, shape, k), 0xBE3A10)
        paint(im, disc(8, 8, 3.5, shape, k), 0xEE7A24)
    paint(im, disc(8, 8, 2.95, shape, k), 0xF6A02C)
    paint(im, disc(7.6, 7.6, 1.7, shape, k), 0xFCC458)
    if k == 4:
        paint(im, disc(7.4, 7.4, .8, shape, k), 0xFFE08C)
    # rain, weak and strong
    cloud(icons[4], 1, 0xB4C0C8, 0x98A6B0, k)
    for at, y0 in ((5.5, 10.6), (9.5, 11.1)) if k == 4 else ((5.75, 10.6), (9.75, 11.1)):
        rain(icons[4], at, y0, y0 + 2, 0x4E8AC4, k, .2, .85)
    cloud(icons[5], 1, 0x98A6B0, 0x7C8A94, k)
    for i, at in enumerate((4.9, 7.9, 10.9, 13.9)):
        rain(icons[5], at, 10 + i % 2 * .5, 12.9 + i % 2 * .5, 0x3E78B8, k, 1.1)
    cloud(icons[6], 0, 0x74828C, 0x5C6A74, k)
    for i, at in enumerate((4.2, 6.2, 8.2, 10.2, 12.2, 14.2)):
        shift = (0, .9, .3)[i % 3]
        rain(icons[6], at - shift * .3, 8.3 + shift * .4, 11.6 + shift, 0x2E66A8, k, 1.1, .66)
        rain(icons[6], at - 1.4, 12.5 + shift * .6, 14.6 + shift * .5, 0x2E66A8, k, .6, .6)
    # thunder
    cloud(icons[7], 0, 0x66727C, 0x4E5A64, k)
    bolt = [(8.4, 7.2), (10, 7.2), (8.9, 9.6), (10.9, 9.6), (6.6, 15), (7.7, 11.2), (6.1, 11.2)]
    mask = polygon(bolt, shape, k)
    if k == 4:
        paint(icons[7], grow(mask) & (y > 8), 0xB87A10)
    paint(icons[7], mask, 0xF0B428)
    paint(icons[7], mask & ~moved(mask, 1 if k == 2 else 2, 0), 0xFFE07C)
    # hail
    cloud(icons[8], 0, 0x8A98A2, 0x707E88, k)
    for cx, cy in ((5, 11), (9, 10), (13, 11), (7, 14), (11, 14)):
        if k == 4:
            paint(icons[8], disc(cx, cy, 1.15, shape, k), 0x7C94AC)
            ball(icons[8], cx, cy, .95, (0x9CB6D0, 0xC4D6E8, 0xE4EEF8, 0xFFFFFF), k)
        else:
            x0, y0 = int(cx * 2) - 2, int(cy * 2) - 2
            for j, row in enumerate((".ww.", "wwws", "wwsd", ".sd.")):
                for i, c in enumerate(row):
                    if c != '.':
                        icons[8][y0 + j, x0 + i] = (*rgb({'w': 0xF4FAFF, 's': 0xA8C0D8, 'd': 0x7C94AC}[c]), 255)
    # snow
    cloud(icons[9], 0, 0xAEBCC6, 0x92A2AE, k)
    for cx, cy in ((4.5, 11.3), (8.5, 10.3), (12.5, 11.3), (6.5, 14.2), (10.5, 14.2)):
        small_flake(icons[9], cx, cy, k)
    gust(icons[10], [(1.4, 3.4), (5, 3.7), (9, 3.2), (12, 3.6)], 0x5E86AC, k, .9)
    gust(icons[10], [(3.4, 7.6), (7, 7.2), (11, 7.8), (14.4, 7.4)], 0x5E86AC, k, .9)
    gust(icons[10], [(.6, 11.6), (4, 11.2), (8, 11.8), (10.6, 11.4)], 0x5E86AC, k, .9)
    for cx, cy in ((3.5, 5.5), (8.5, 5.5), (12.6, 5.5), (5.5, 9.5), (10.5, 9.5), (3.5, 13.6), (8.5, 13.6)):
        small_flake(icons[10], cx, cy, k)
    # a whirlwind: bands that turn around it, narrower towards the ground
    im = icons[11]
    t = np.clip((y - 1) / 14, 0, 1)
    middle = 8 + np.sin(y * .8) * 1.1
    reach = (6.5 * (1 - t) ** 1.3 + .95) * (1 + .06 * np.sin(y * 3.1))
    funnel = (np.abs(x - middle) <= reach) & (y >= 1) & (y < 15)
    side = np.clip((x - middle) / reach, -1, 1)
    turn = y * (1.15 + .5 * t) + np.sqrt(np.maximum(0, 1 - side * side)) * .9 + side * .25
    way = turn % 1.6 / 1.6
    paint(im, funnel, 0x5A5650)
    paint(im, funnel & (way < .38), 0x8A847A)
    if k == 4:
        paint(im, funnel & (way < .38) & (side < -.1) & (side > -.8), 0xA49D90)
        paint(im, funnel & (way > .78), 0x45413C)
        paint(im, funnel & (side > .72) & (way >= .38), 0x45413C)
    for cx, cy, size in ((4.4, 13.4, .4), (11.6, 13, .4), (3.5, 10.8, .3), (12.5, 9.6, .3), (10.8, 14.4, .3)) if k == 4 else ():
        paint(im, disc(cx, cy, size, shape, k), 0x6E6860)
    # a sandstorm
    im = icons[12]
    rng = np.random.default_rng(6)
    for i, (at, x0, x1) in enumerate(((2, 3, 13), (5, 0, 11), (8, 4, 16), (11, 1, 12), (13, 5, 14))):
        line = [(x0 + .4 + (x1 - x0 - .8) * q / 10, at + .5 + .22 * math.sin(q * .9 + i * 1.7) * (k == 4)) for q in range(11)]
        mask = stroke(line, 1.0, shape, k, .7)
        paint(im, mask, 0xC89A52)
        paint(im, mask & ~moved(mask, 0, 1), 0xE2BC78)
        for _ in range(5):   # it frays into grains below
            gx, long = rng.uniform(x0 + .8, x1 - 1.5), rng.uniform(.4, 1.5)
            paint(im, stroke([(gx, at + 1.15), (gx + long, at + 1.3)], .5, shape, k), 0xB2823E)
    for _ in range(16):
        gx, gy = rng.uniform(.5, 15.4), rng.uniform(1, 15)
        size = rng.choice((.28, .4)) if k == 4 else .36
        paint(im, disc(gx, gy, size, shape, k), 0xE8CB90 if rng.random() < .75 else 0xB2823E)
    # sleet: rain and wet flakes together
    cloud(icons[13], 0, 0x8E9AA4, 0x74828C, k)
    for i, at in enumerate((4.6, 9.4, 14.0)):
        rain(icons[13], at, 9.6 + i % 2 * .5, 12.4 + i % 2 * .5, 0x3E78B8, k, 1.1)
    for cx, cy in ((6.8, 12.6), (11.6, 11.8), (8.8, 14.6)):
        paint(icons[13], disc(cx, cy, .95, shape, k), 0xA8B8C8)
        paint(icons[13], disc(cx - .2, cy - .2, .75, shape, k), 0xE8F0F6)
    return np.concatenate(icons, axis=1)


# ---------------------------------------------------------------- the season clock

QUARTERS = ((0x8CC65A, 0x6FAE42), (0xF0CC58, 0xDDB23C), (0xE08A44, 0xC97234), (0xA8CDEE, 0x86B2DC))


def season_dial(k):
    """A dial in a brass rim: spring, summer, autumn and winter, clockwise from the top, each with its sign."""
    n = 48 * k
    im = blank(n, n)
    shape = (n, n)
    x, y = spots(shape, k)
    dx, dy = x - 24, y - 24
    far = np.hypot(dx, dy)
    turn = np.degrees(np.arctan2(dx, -dy)) % 360
    quarter = np.minimum((turn // 90).astype(int), 3)
    up = (dx * .37 - dy * .93) / np.maximum(far, .01)   # 1 where the rim faces the light
    for i, (light, dark) in enumerate(QUARTERS):
        here = (quarter == i) & (far <= 20.4)
        paint(im, here, dark)
        paint(im, here & (far < 12.4), light)
        if k == 4:
            paint(im, here & (far >= 12.4) & (far < 12.65), mix(dark, 0x3A2A1A, .28))
            paint(im, here & (far < 12.4) & (far > 11.9), mix(light, 0xFFFFFF, .3))
            paint(im, here & (far >= 12.65) & (far < 14.2) & ((x * 4 + y * 4).astype(int) % 2 == 0), mix(light, dark, .5))
        paint(im, here & (far > (19.4 if k == 4 else 19.5)), mix(dark, 0x3A2A1A, .4))   # the shade of the rim
        if k == 4:
            paint(im, here & (far > 18.9) & (far <= 19.4) & (up > -.2), mix(dark, 0x3A2A1A, .2))
    ornaments(im, k)
    # marks: one for each part of the year
    for i in range(16):
        a = math.radians(i * 22.5 - 90)
        if i % 4:
            mx, my = 24 + 17.9 * math.cos(a), 24 + 17.9 * math.sin(a)
            if i % 4 == 2:
                paint(im, stroke([(24 + 16.9 * math.cos(a), 24 + 16.9 * math.sin(a)), (24 + 18.9 * math.cos(a), 24 + 18.9 * math.sin(a))], .95, shape, k), 0x3A2A1A)
            else:
                paint(im, disc(mx, my, .62, shape, k), 0x3A2A1A)
    # the spokes
    for across, along in ((dx, dy), (dy, dx)):
        spoke = (np.abs(across) < 1) & (np.abs(along) < 20.2)
        paint(im, spoke, 0x5A4127)
        if k == 4:
            paint(im, spoke & (across < -.75), 0x7C5C38)
            paint(im, spoke & (across > .75), 0x3E2B18)
            paint(im, spoke & (np.abs(across + .125) < .13) & ((along * 4).astype(int) % 11 < 7), 0x664B2E)
        else:
            paint(im, spoke & (across < -.5), 0x6C4E30)
    # the rim: wood outside, brass inside
    brass = (0x7A5418, 0xA87828, 0xC08E32, 0xD8A23E, 0xEBC264, 0xFAE09A) if k == 4 else (0x8E6420, 0xA87828, 0xC08E32, 0xD8A23E, 0xE6B854, 0xF4D07C)
    rim = (far > 20) & (far <= 23.1)
    shine = np.clip(np.floor((up * .5 + .5) * 3.2 + 1.2), 1, 4).astype(int)
    for i in range(1, 5):
        paint(im, rim & (shine == i), brass[min(i, 3)])
    paint(im, rim & (far > (22.55 if k == 4 else 22.4)) & (up > .1), brass[4])
    paint(im, rim & (far > 22.55) & (up <= .1), brass[0])
    paint(im, rim & (far < (20.5 if k == 4 else 20.6)) & (up > .1), brass[0])
    paint(im, rim & (far < (20.5 if k == 4 else 20.6)) & (up <= .1), brass[4])
    if k == 4:
        paint(im, rim & (np.abs(far - 21.5) < .13) & (turn % 5.625 < 3.6), brass[0])   # engraved dashes
        paint(im, rim & (far > 22.55) & (up > .86), brass[5])
    for i in range(4):   # rivets over the spokes
        a = math.radians(i * 90)
        ball(im, 24 + 21.55 * math.cos(a), 24 + 21.55 * math.sin(a), 1.25, (0x5A4127, 0xA87828, 0xEBC264, 0xFFF0BC) if k == 4 else (0x7A5418, 0xEBC264), k, light=(.2, -.9))
    wood = (far > 23.1) & (far <= 24.05)
    paint(im, wood, 0x5A4127)
    if k == 4:
        paint(im, wood & (up > .45) & (far < 23.6), 0x7C5C38)
        paint(im, wood & (up < -.3) & (far > 23.6), 0x3E2B18)
    # the hub
    ball(im, 24, 24, 2.7, (0x5A4127, 0x8E6420, 0xC08E32, 0xEBC264) if k == 4 else (0x5A4127, 0xA87828, 0xD8A23E), k, light=(.2, -.9))
    return im


def ornaments(im, k):
    """Blossom, sun, leaf and snow crystal, in pale and dark shades of their quarters."""
    shape = im.shape[:2]
    near, away = 24 - 8.6, 24 + 8.6
    # spring
    cx, cy = away, near
    for a in (200, 330):
        a = math.radians(a)
        tip = (cx + 6.6 * math.cos(a), cy - 6.6 * math.sin(a))
        side = (-math.sin(a) * -1.5, -math.cos(a) * 1.5)
        mid = (cx + 4.2 * math.cos(a), cy - 4.2 * math.sin(a))
        leaf = blob([(cx, cy, 1), (mid[0] + side[0], mid[1] + side[1]), (*tip, 1), (mid[0] - side[0], mid[1] - side[1])], shape, k)
        paint(im, leaf, 0x4F8E30)
        paint(im, stroke([(cx, cy), tip], .28, shape, k), 0x86C256) if k == 4 else None
    petals = np.zeros(shape, bool)
    parts = []
    for i in range(5):
        a = math.radians(-90 + i * 72)
        out, side = np.array((math.cos(a), math.sin(a))), np.array((-math.sin(a), math.cos(a)))
        at = lambda f, g, out=out, side=side: tuple(np.array((cx, cy)) + out * f + side * g)
        petal = blob([(*at(.3, 0), 1), at(2.2, 1.75), at(4.2, 1.35), (*at(3.9, 0), 1), at(4.2, -1.35), at(2.2, -1.75)], shape, k)
        parts.append((petal, at))
        petals |= petal
    if k == 4:
        paint(im, moved(petals, 1, 2) & ~petals, 0x5C9636)
    for petal, at in parts:
        paint(im, petal, 0xF2F9E2)
        if k == 4:
            paint(im, petal & ~thin(petal), 0xC6E0A0)
            paint(im, stroke([at(1, 0), at(2.9, 0)], .5, shape, k, .2), 0xF0C8D6)
    paint(im, disc(cx, cy, 1.05, shape, k), 0xE8C24A)
    if k == 4:
        paint(im, disc(cx + .3, cy + .3, .6, shape, k), 0xC2922A)
    # summer
    cx, cy = away, away
    rays = np.zeros(shape, bool)
    for i in range(12):
        a = math.radians(i * 30 + 15)
        long = 5.7 if i % 2 == 0 else 4.7
        at = lambda f, g: (cx + f * math.cos(a) - g * math.sin(a), cy + f * math.sin(a) + g * math.cos(a))
        rays |= polygon([at(2.7, -.75), at(long, 0), at(2.7, .75)], shape, k)
    if k == 4:
        paint(im, moved(rays | disc(cx, cy, 3, shape, k), 1, 2), 0xC2922A)
    paint(im, rays, 0xFFF2B4)
    paint(im, disc(cx, cy, 3, shape, k), 0xC99A30)
    ball(im, cx, cy, 2.6, (0xF6D468, 0xFFE99A, 0xFFF6CC) if k == 4 else (0xFFE99A, 0xFFF6CC), k)
    # autumn: a maple leaf that hangs a little aslant
    cx, cy = near, away
    half = [(0, -5.6), (.8, -3.8), (1.7, -4.2), (1.5, -2.1), (3.1, -3.1), (3.4, -2.2), (5.2, -2.3), (4.3, -.9), (4.9, -.2), (2.6, 1.4), (3, 2.3), (.5, 2.1), (.35, 2.3)]
    points = half + [(.3, 5), (-.3, 5)] + [(-q, w) for q, w in half[::-1]][:-1]
    a = math.radians(28)
    turned = lambda q: (cx + q[0] * math.cos(a) - q[1] * math.sin(a), cy + q[0] * math.sin(a) + q[1] * math.cos(a) + .2)
    leaf = polygon([turned(q) for q in points], shape, k)
    if k == 4:
        paint(im, moved(leaf, 1, 2) & ~leaf, 0xA85C28)
    paint(im, leaf, 0xF8C080)
    if k == 4:
        paint(im, leaf & ~moved(leaf, -1, -1), 0xE89C54)
    for tip in ((0, -4.4), (3.9, -1.7), (-3.9, -1.7), (2, 1.5), (-2, 1.5), (0, 4.6)):
        paint(im, stroke([turned((0, 1.6)), turned(tip)], .4 if k == 4 else .5, shape, k, .25 if k == 4 else .4) & leaf, 0xB4622A if k == 4 else 0xD07C3C)
    # winter
    cx, cy = near, near
    line = np.zeros(shape, bool)
    for i in range(6):
        a = math.radians(i * 60 + 30)
        at = lambda f, g=0.0: (cx + f * math.cos(a) - g * math.sin(a), cy + f * math.sin(a) + g * math.cos(a))
        line |= stroke([at(0), at(5.5)], .72, shape, k, .5)
        for f, reach in ((2, 1.1), (3.5, 1.5)) if k == 4 else ((3.1, 1.5),):
            for g in (-1, 1):
                line |= stroke([at(f), at(f + reach * .7, g * reach * .85)], .5, shape, k, .4)
    if k == 4:
        paint(im, moved(line, 1, 2) & ~line, 0x6A96C6)
    paint(im, line, 0xF6FBFF)
    if k == 4:
        paint(im, line & ~moved(line, -1, -1), 0xD6E8F8)
        paint(im, disc(cx, cy, .6, shape, k), 0x9CC4E8)


def heat(k):
    """The hot glow around the view, worked out anew for every size, with a grain against stripes."""
    n = 256 * k
    rng = np.random.default_rng(21)
    y, x = np.abs((np.mgrid[0:n, 0:n] + .5) / n * 2 - 1) * 256 / 255
    t = np.clip((np.sqrt(x ** 4 + y ** 4) - .42) / .75, 0, 1)
    t = t * t * (3 - 2 * t)
    alpha = np.floor(t * 215 + rng.random((n, n)))
    return np.clip(np.dstack([np.full((n, n), 255.0), 150 - 70 * t, 58 - 34 * t, alpha]), 0, 255).astype(np.uint8)


# ---------------------------------------------------------------- the wardrobe

BAYER = (np.array(((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))) + .5) / 16


def dither(shape):
    return np.tile(BAYER, (shape[0] // 4 + 1, shape[1] // 4 + 1))[:shape[0], :shape[1]]


def sky(k, wide, high, top, bottom, steps):
    """A sky in a few even steps that run into each other in a fine pattern."""
    shape = (high * k, wide * k)
    t = (np.mgrid[0:shape[0], 0:shape[1]][0] + .5) / shape[0]
    step = np.clip(np.floor(t * steps + dither(shape) - .5), 0, steps - 1) / (steps - 1)
    a, b = np.array(rgb(top), float), np.array(rgb(bottom), float)
    return opaque(np.round(a + (b - a) * step[..., None]))


def glow(im, cx, cy, rings, color, k):
    """Light around the moon or the sun: rings of (radius, strength) with a soft pattern between them."""
    x, y = spots(im.shape[:2], k)
    far = np.hypot(x - cx, y - cy) + (dither(im.shape[:2]) - .5) * 2.4
    for radius, strength in rings:
        here = far < radius
        im[here, :3] = np.round(im[here, :3] + (np.array(rgb(color)) - im[here, :3].astype(float)) * strength)


def ground(x, level, *waves):
    """The line of a hill."""
    return level + sum(a * np.sin(x / b + c) for a, b, c in waves)


def fir(im, cx, foot, tall, k, rng, colors, snow=None):
    """A fir: layers of hanging branches, darker on the right, with snow on their upper sides. Colours: edge, dark, middle, light."""
    shape = im.shape[:2]
    layers_ = max(3, int(round(tall / 5.5)) + 2)
    paint(im, stroke([(cx, foot - tall * .2), (cx, foot)], max(.8, tall * .05), shape, k), 0x2E2A34)
    x, y = spots(shape, k)
    for i in range(layers_ - 1, -1, -1):
        t0, t1 = i / (layers_ + .6), (i + 1.7) / (layers_ + .6)
        top, low = foot - tall + tall * .92 * t0, foot - tall + tall * .92 * t1
        wide = tall * .3 * (t1 ** .85) + .25
        points = [(cx, top)]
        teeth = max(2, int(wide * 1.6))
        for side in (1, -1):
            edge = [(cx + side * wide, low)]
            for j in range(1, teeth + 1):
                f = 1 - j / (teeth + .5)
                edge.append((cx + side * wide * (f + .28 / teeth), low - tall * .03 - rng.uniform(0, .35)))
                edge.append((cx + side * wide * f, low + rng.uniform(-.1, .35) + (1 - f) * tall * .018))
            points += edge if side == 1 else edge[::-1]
        mask = polygon(points, shape, k)
        paint(im, mask, colors[2])
        paint(im, mask & (x > cx + wide * .12), colors[1])
        paint(im, mask & (x < cx - wide * .3) & (y > low - (low - top) * .55), colors[3])
        paint(im, mask & ~moved(mask, 0, -1), colors[0])
        if snow is not None:
            deep = max(1, int(round(tall * .035 * k / 2)))
            cap = mask & ~moved(mask, 0, deep)
            bits = noise(*shape, (.5 * k, .9 * k), rng) > .3
            paint(im, cap & bits & (x <= cx + wide * .1), snow[0])
            paint(im, cap & bits & (x > cx + wide * .1), snow[1])


def winter(k):
    """A clear evening in the snow, for the mirror."""
    wide, high = 65, 88
    im = sky(k, wide, high, 0x1B2840, 0x56728F, 13)
    shape = im.shape[:2]
    x, y = spots(shape, k)
    rng = np.random.default_rng(5)
    mx, my = 50.5, 15.5
    glow(im, mx, my, ((23, .06), (15.5, .09), (10.5, .13), (7.6, .2)), 0xC4D6EA, k)
    # stars: many faint ones, some bright, a few that sparkle
    for i in range(95):
        sx, sy = int(rng.integers(1, wide * k - 1)), int(rng.integers(1, 64 * k) * rng.uniform(.5, 1))
        if math.hypot(sx / k - mx, sy / k - my) < 8:
            continue
        kind = rng.random()
        c = (0x7F97B4, 0x9DB4CE, 0xCEDCEA, 0xFFFFFF)[min(3, int(kind * 4.2))]
        im[sy, sx, :3] = rgb(c)
        if kind > .9 and 1 < sx < wide * k - 2 and sy > 1:
            for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                im[sy + oy, sx + ox, :3] = rgb(0x8FA9C6)
            if k == 4 and kind > .96:
                for ox, oy in ((2, 0), (-2, 0), (0, 2), (0, -2)):
                    im[max(0, sy + oy), np.clip(sx + ox, 0, wide * k - 1), :3] = rgb(0x5E7896)
    # the moon
    ball(im, mx, my, 5.6, (0xC9C6B8, 0xDDD9C8, 0xEFEAD6, 0xFBF7E6, 0xFFFDF4) if k == 4 else (0xDDD9C8, 0xF4F0DE, 0xFFFDF4), k, light=(-.3, -.5))
    for ox, oy, size in ((1.6, -1.4, 1.1), (-1.9, 1.5, .95), (1.5, 2.2, .75), (-1.2, -2.6, .6), (3.3, .9, .55)):
        paint(im, disc(mx + ox, my + oy, size, shape, k), 0xCFCBBB)
        if k == 4:
            paint(im, disc(mx + ox + .15, my + oy + .2, size * .72, shape, k), 0xDAD6C6)
    # thin clouds in its light
    for cx, cy, long, c in ((55, 22.6, 11, 0x6D86A4), (9, 30, 12, 0x3E5674), (45, 25.4, 6, 0x5C7593)):
        for row, (shift, part) in enumerate(((0, 1), (2.4, .6), (-2, .45))):
            paint(im, stroke([(cx + shift - long * part, cy + row * .6), (cx + shift + long * part, cy + row * .6)], .8, shape, k, .3), c)
    # hills far away, with a dark line of woods
    far = ground(x, 63.5, (2.4, 9, .6), (1.1, 4.1, 2))
    tones = (0x6F8DB0, 0x7F9EC0, 0x93B0CE)
    paint(im, y > far, tones[0])
    paint(im, (y > far) & (y < far + 2.2 + np.sin(x / 2.3)), tones[1])
    paint(im, (y > far) & (y < far + (.5 if k == 4 else .6)), tones[2])
    woods = (0x24364F, 0x2B3F5B, 0x334A68, 0x3D5675)
    for i in range(26):
        at = i * 2.6 + rng.uniform(-.8, .8)
        foot = float(ground(at, 67.5, (1.6, 9, .6), (.6, 5, 2))) + rng.uniform(0, 1.2)
        fir(im, at, foot, rng.uniform(4.5, 8.5) * (1.15 if at < 14 or at > 46 else .8), k, rng, woods)
    middle = ground(x, 69.5, (1.5, 10, 2.2), (.7, 4.6, 0))
    paint(im, y > middle, 0x8FAECF)
    paint(im, (y > middle) & (y < middle + .6), 0xB4CCE4)
    shade = (noise(*shape, (1.1 * k, 7 * k), rng) > .62) & (y > middle + 1.2)
    paint(im, shade, 0x7F9FC2)
    # a hut with a light in its window
    hx, hy = 14.2, 73.2
    paint(im, polygon([(hx, hy - 4), (hx + 8, hy - 4), (hx + 8, hy), (hx, hy)], shape, k), 0x3A3138)
    if k == 4:
        for row in range(4):
            paint(im, polygon([(hx, hy - 4 + row), (hx + 8, hy - 4 + row), (hx + 8, hy - 3.75 + row), (hx, hy - 3.75 + row)], shape, k), 0x4C4148)
    paint(im, polygon([(hx - 1.2, hy - 3.6), (hx + 1.2, hy - 7.4), (hx + 6.8, hy - 7.4), (hx + 9.2, hy - 3.6)], shape, k), 0xC3D6EA)
    paint(im, polygon([(hx - 1.2, hy - 3.6), (hx + .9, hy - 7), (hx + 7.1, hy - 7), (hx + 9.2, hy - 3.6)], shape, k) & (y > hy - 4.4), 0x9BB6D2)
    paint(im, polygon([(hx + 5.4, hy - 9), (hx + 6.7, hy - 9), (hx + 6.7, hy - 6.9), (hx + 5.4, hy - 6.9)], shape, k), 0x4C4148)
    paint(im, polygon([(hx + 5.2, hy - 9.5), (hx + 6.9, hy - 9.5), (hx + 6.9, hy - 8.9), (hx + 5.2, hy - 8.9)], shape, k), 0xDCE8F4)
    paint(im, polygon([(hx + 1.2, hy - 3), (hx + 3.2, hy - 3), (hx + 3.2, hy - 1), (hx + 1.2, hy - 1)], shape, k), 0xFFC860)
    if k == 4:
        paint(im, polygon([(hx + 2.1, hy - 3), (hx + 2.35, hy - 3), (hx + 2.35, hy - 1), (hx + 2.1, hy - 1)], shape, k), 0x9A6430)
        paint(im, polygon([(hx + 1.2, hy - 2.1), (hx + 3.2, hy - 2.1), (hx + 3.2, hy - 1.85), (hx + 1.2, hy - 1.85)], shape, k), 0x9A6430)
    paint(im, polygon([(hx + 4.9, hy - 3), (hx + 6.5, hy - 3), (hx + 6.5, hy), (hx + 4.9, hy)], shape, k), 0x241F28)
    lightfall = polygon([(hx + 1, hy + .2), (hx + 3.4, hy + .2), (hx + 5.2, hy + 2.6), (hx + .2, hy + 2.6)], shape, k) & (dither(shape) < .62)
    paint(im, lightfall, 0xE8C896)
    for i in range(9):   # smoke
        paint(im, disc(hx + 6 + i * .35 + .7 * math.sin(i * .9), hy - 10 - i * 1.5, .55 + i * .12, shape, k) & (dither(shape) < .85 - i * .07), mix(0x8FA4BC, 0x5A7390, i / 9))
    # firs nearby, at both sides of whoever looks into the mirror
    near = (0x16243A, 0x1D2F48, 0x263D59, 0x345070)
    snow = (0xE6EFF8, 0x9FB8D4)
    for at, foot, tall in ((54, 75.5, 24), (3.2, 77.5, 29), (60.5, 79, 36), (48.2, 77, 14), (10.2, 79.5, 15)):
        fir(im, at, foot, tall, k, rng, near, snow)
    # drifts
    third = ground(x, 78.3, (1.5, 8.5, 4.2), (.6, 3.7, 1))
    paint(im, y > third, 0xBACFE6)
    paint(im, (y > third) & (y < third + .55), 0xE6F0F9)
    shade = (noise(*shape, (1.2 * k, 8 * k), rng) > .6) & (y > third + 1)
    paint(im, shade, 0xA4BEDB)
    front = ground(x, 83.2, (1.5, 7, 0), (.5, 2.9, 1.2))
    paint(im, y > front, 0xE4ECF4)
    paint(im, (y > front) & (y < front + .7), 0xFFFFFF)
    shade = (noise(*shape, (1 * k, 6 * k), rng) > .6) & (y > front + 1.2)
    paint(im, shade, 0xCBDBEB)
    if k == 4:
        paint(im, shade & ~moved(shade, 0, 1), 0xD8E4F0)
        for _ in range(26):   # crystals that glitter
            sx, sy = int(rng.integers(0, wide * k)), int(rng.integers(80 * k, high * k))
            if y[sy, sx] > third[sy, sx] + 1:
                im[sy, sx, :3] = 255
    # some flakes are still falling
    for _ in range(34):
        sx, sy = int(rng.integers(0, wide * k - 2)), int(rng.integers(18 * k, 84 * k))
        c = 0xFFFFFF if rng.random() < .4 else 0xCEDCEA
        size = 2 if k == 4 and rng.random() < .55 else 1
        im[sy:sy + size, sx:sx + size, :3] = rgb(c)
    return im


def heap(im, puffs, base, k, colors):
    """A summer cloud: white puffs on a flat and shady base. Colours from the shade to the light."""
    shape = im.shape[:2]
    x, y = spots(shape, k)
    high, tone = np.full(shape, -1.0), np.zeros(shape)
    for cx, cy, r in puffs:
        dx, dy = (x - cx) / r, (y - cy) / r
        up = np.sqrt(np.maximum(0, 1 - dx * dx - dy * dy))
        here = (dx * dx + dy * dy <= 1) & (up * r > high)
        high[here] = (up * r)[here]
        tone[here] = (.5 * dx - .62 * dy + .42 * up)[here]   # the sun stands on the right
    inside = (high >= 0) & (y < base + .35 * np.sin(x * 1.3))
    tone = tone - np.clip((y - base + 3.2) / 3.2, 0, 1) * .75 + (dither(shape) - .5) * .12
    last = 99
    for least, c in zip((.5, .08, -.35, -99), colors[::-1]):
        paint(im, inside & (tone >= least) & (tone < last), c)
        last = least


def ear(im, foot, top, lean, k, rng, big):
    """One ear of wheat on its stalk: two rows of grains that stand off like feathers, and the awns above them."""
    shape = im.shape[:2]
    dark, shade, gold, light, pale = 0x94691F, 0xBA8A34, 0xDDB04C, 0xF2D684, 0xFDF0BC
    stalk = smooth([foot, (foot[0] + lean * .25, (foot[1] + top[1]) / 2), top], 8, closed=False)
    paint(im, stroke(stalk, .5 if big and k == 4 else .28 if k == 4 else .5, shape, k), shade if big else 0xC29238)
    if big and k == 4:
        paint(im, stroke([(px - .13, py) for px, py in stalk], .22, shape, k), gold)
    x0, y0 = int(round(top[0] * k)), int(round(top[1] * k))

    def dot(dx, dy, c):
        if 0 <= y0 + dy < shape[0] and 0 <= x0 + dx < shape[1]:
            im[y0 + dy, x0 + dx, :3] = rgb(c)

    if k == 4 and big:
        n, high = int(rng.integers(5, 8)), 3
        for i in range(n):
            s_ = int(round(i * high * lean * .09))
            for dx, dy, c in ((0, 0, dark), (0, 1, shade), (0, 2, dark), (-1, 1, gold), (-1, 0, light), (-2, 0, light), (-2, -1, pale), (-3, -1, light), (-3, -2, light), (-1, 2, dark),
                              (-2, 1, shade), (-3, 0, shade), (1, 1, shade), (1, 0, gold), (2, 0, gold), (2, -1, light), (3, -1, gold), (3, -2, gold), (1, 2, dark), (2, 1, dark),
                              (3, 0, dark)):
                dot(s_ + dx, dy - i * high, c)
        s_, t_ = int(round(n * high * lean * .09)), -n * high
        for dx, dy, c in ((0, 2, gold), (0, 1, light), (0, 0, pale), (-1, 1, light), (1, 1, gold), (-1, -1, gold), (-1, -2, light), (1, -1, gold), (2, -2, light), (0, -2, light), (0, -3, light),
                          (-2, -3, light), (3, -3, light), (-4, -4, light), (4, -4, gold)):
            dot(s_ + dx, t_ + dy, c)
    elif k == 4:
        for i in range(int(rng.integers(4, 6))):
            for dx, dy, c in ((-1, 0, light), (0, 0, gold), (1, 0, shade), (-1, -1, pale), (0, -1, shade), (1, -1, gold)):
                dot(dx, dy - i * 2, c)
        dot(0, -i * 2 - 2, light)
        dot(0, -i * 2 - 3, light)
    else:
        for i in range(int(rng.integers(4, 6)) if big else 2):
            for dx, c in ((-1, light), (0, gold), (1, dark)) if i % 2 == 0 else ((0, shade), (-1, gold)):
                dot(dx, -i, c)
        if big:
            dot(0, -i - 1, light)


def summer(k):
    """Noon over a field of wheat, for the same mirror in the warm half of the year."""
    wide, high = 65, 88
    im = sky(k, wide, high, 0x6FAEE4, 0xD2E4E8, 13)
    shape = im.shape[:2]
    x, y = spots(shape, k)
    rng = np.random.default_rng(15)
    sx, sy = 49.5, 12.5
    glow(im, sx, sy, ((19, .1), (13.5, .18), (10, .4)), 0xFFF2C0, k)
    paint(im, disc(sx, sy, 6.6, shape, k), 0xFFEFA0)
    paint(im, disc(sx, sy, 5.7, shape, k), 0xFFF6C4)
    paint(im, disc(sx - .2, sy - .2, 4, shape, k), 0xFFFCE6)
    white = (0xB9D3EA, 0xD7E6F3, 0xF0F6FA, 0xFFFFFF)
    heap(im, ((5, 24, 4.4), (11, 20.5, 6), (17.6, 22.6, 5), (22.6, 25.4, 3.2), (1, 26, 3), (13.5, 25, 4)), 27, k, white)
    heap(im, ((47, 37, 3), (52, 34.6, 4.4), (57.8, 35.4, 4.6), (63.4, 37, 3.8)), 39, k, white)
    heap(im, ((8, 48.4, 1.9), (11.6, 47.2, 2.6), (15.6, 48.2, 2.2), (3.6, 49, 1.4)), 49.6, k, (0xC9DDEC, 0xDEEAF4, 0xF0F6FA, 0xFCFDFE))
    heap(im, ((36, 56.4, 1.6), (40, 55.2, 2.4), (44.6, 56, 2), (49, 56.8, 1.4)), 57.4, k, (0xCFE0EA, 0xDFEAF2, 0xEEF4F8, 0xFAFCFD))
    for bx, by, size in ((26, 12, 1.5), (30.5, 9.4, 1.1), (22.4, 8, .9)):   # swallows
        if k == 4:
            wing = smooth([(bx - size, by - .5 * size), (bx - .4 * size, by - .55 * size), (bx, by), (bx + .4 * size, by - .55 * size), (bx + size, by - .4 * size)], 6,
                          closed=False)
            paint(im, stroke(wing, .3, shape, k), 0x3C4C64)
        else:
            px, py = int(bx * 2), int(by * 2)
            for ox, oy in ((0, 0), (-1, -1), (1, -1), (-2, -1), (2, -1)) if size > 1 else ((0, 0), (-1, -1), (1, -1)):
                im[py + oy, px + ox, :3] = rgb(0x4C5E78)
    # hills in the haze, and the edge of a wood
    hills = ground(x, 64.5, (2.2, 11, 1.2), (.8, 4.4, 0))
    paint(im, y > hills, 0xA9C9CC)
    paint(im, (y > hills) & (y < hills + .5), 0xBBD6D6)
    hills = ground(x, 67.6, (1.5, 8, 3.4), (.5, 3.1, 1))
    paint(im, y > hills, 0x8DB58C)
    paint(im, (y > hills) & (noise(*shape, (.7 * k, 3 * k), rng) > .58), 0x9CC296)
    edge = np.full(shape[1], 99.0)
    columns = (np.arange(shape[1]) + .5) / k
    for at in np.arange(-1, 67, 1.7):
        at, size = at + rng.uniform(-.5, .5), rng.uniform(1.3, 2.6) * (1.25 if at < 16 or at > 47 else .75)
        edge = np.minimum(edge, 72.6 - np.sqrt(np.maximum(0, size ** 2 - (columns - at) ** 2)) * 1.2)
    trees = (y > edge[None]) & (y < 76)
    paint(im, trees, 0x55803F)
    leaves = noise(*shape, (.6 * k, .6 * k), rng)
    paint(im, trees & (leaves > .56), 0x6E9A4E)
    paint(im, trees & (leaves < .36), 0x41692F)
    paint(im, trees & ~moved(trees, 0, 1 if k == 2 else 2) & (leaves > .35), 0x8CB560)
    # the field: finer and paler far away, with lines left by the plough
    field = ground(x, 73.4, (1.1, 9, 0), (.3, 3.3, 1))
    deep = np.clip((y - field) / (high - field), 0, 1)
    here = y > field
    paint(im, here, 0xDDBB5C)
    fine = np.zeros(shape)
    for low, size in ((0, .35), (.12, .6), (.4, 1.0)):
        layer = noise(*shape, (size * 1.6 * k if k == 4 else max(1.0, size * k), max(1.0, size * .5 * k)), rng)
        fine = np.where(deep >= low, layer, fine)
    paint(im, here & (fine > .6), 0xEBD07C)
    paint(im, here & (fine < .36), 0xC99E3E)
    paint(im, here & (fine < .2) & (deep > .12), 0xA97E2E)
    paint(im, here & (fine > .82) & (deep < .5), 0xF7E4A0)
    paint(im, here & (deep > .42) & (fine > .42) & (fine < .62), 0xC99E3E)
    paint(im, here & (deep > .62) & (fine > .3) & (fine < .6), 0xB28634)
    paint(im, here & (deep < .035), 0xF0DA90)
    for i in range(9):   # the rows run towards the horizon
        line = stroke([(32.5 + (i - 4) * 1.6, 74), (32.5 + (i - 4) * 15, 92)], .12, shape, k, .9)
        paint(im, line & here & (fine < .62) & (deep > .05), 0xB98E38)
    for big, count, level in ((False, 70, 80.2), (True, 24, 84.6)):
        stalks = []
        for i in range(count):
            at = (i + .5) * 65 / count + rng.uniform(-.35, .35) * 65 / count
            side = abs(at - 32.5) / 32.5
            stalks.append((level - (9.5 if big else 4.5) * side ** 2.4 + rng.uniform(-1.2, 1.6), at))
        for top, at in sorted(stalks):
            lean = rng.uniform(-1.3, 1.6)
            ear(im, (at - lean * .7, 89), (at, top), lean, k, rng, big)
        if not big:
            for i in range(11):   # poppies and cornflowers
                fx, fy = (i + rng.uniform(.2, .8)) * 65 / 11, rng.uniform(77.5, 84)
                red = rng.random() < .6
                size = .6 + (fy - 77) * .07
                paint(im, disc(fx, fy, size, shape, k), 0xC8321E if red else 0x3E62C4)
                paint(im, disc(fx - .2, fy - .25, size * .6, shape, k), 0xE85A3A if red else 0x6C90E8)
    return im


def hint(k, kind):
    """What belongs into a place of the wardrobe: a faint picture a little darker than the place itself."""
    im = blank(16 * k, 16 * k)
    shape = im.shape[:2]
    body_, line, light, deep = 0x787878, 0x696969, 0x838383, 0x707070
    x, y = spots(shape, k)

    def part(mask, color=body_):
        paint(im, mask, color)
        paint(im, mask & ~thin(np.pad(mask, 1))[1:-1, 1:-1], line)

    def fuzzy(points):
        mask = blob(points, shape, k)
        part(mask, light)
        bits = noise(*shape, (.8 * k, .5 * k), np.random.default_rng(3))
        paint(im, thin(mask) & (bits > .62), body_)

    if kind == 0:   # the hat with its pompom and ear flaps
        part(blob([(2, 9.6, 1), (2.4, 6.6), (4.6, 4), (8, 3.1), (11.4, 4), (13.4, 6.6), (13.8, 9.6, 1)], shape, k))
        for at in (4.4, 6.8, 9.2, 11.6):
            paint(im, stroke(smooth([(8 + (at - 8) * .35, 3.9), (8 + (at - 8) * .9, 6.2), (at, 8.2)], closed=False), .3, shape, k) & (y > 4), deep)
        zig = (np.abs((x * 1.0) % 2 - 1) + 7.4 < y) & (np.abs((x * 1.0) % 2 - 1) + 8 > y) & (x > 2.6) & (x < 13.2)
        paint(im, zig, light)
        fuzzy([(7.9, 0), (9.6, .9), (9.8, 2.6), (8, 3.8), (6.2, 2.6), (6.3, .9)])
        fuzzy([(1.2, 12), (1.6, 15), (3, 16), (4.8, 15), (5, 12)])
        fuzzy([(10.6, 12), (11, 15), (12.6, 16), (14.2, 15), (14.8, 12)])
        fuzzy([(.4, 11), (1.2, 9.2), (8, 8.8), (14.8, 9.2), (15.6, 11), (14.8, 12.9), (8, 13.2), (1.2, 12.9)])
    elif kind == 1:   # the scarf: a loop and the end with its fringe
        end = polygon(smooth([(5.4, 6.4, 1), (9.4, 5.8, 1), (11.4, 10), (13.4, 13.4, 1), (7.4, 13.9, 1), (6.8, 10.4)]), shape, k)
        part(end)
        for at in range(5):
            paint(im, stroke([(7.8 + at * 1.25, 13.6), (8 + at * 1.3, 15.4)], .6, shape, k), line)
        for at in (10.6, 12):
            paint(im, thin(end) & (np.abs(y - at + (x - 9) * .08) < .42), light)
        loop = blob([(2, 4.6), (3.2, 1.8), (7, 1), (10.8, 1.8), (12, 4.6), (10.6, 7.6), (7, 8.6), (3.4, 7.6)], shape, k)
        part(loop)
        paint(im, thin(loop) & (np.hypot((x - 7) / 1.3, y - 4.4) > 2.9) & ((np.arctan2(y - 4.4, x - 7) * 5).astype(int) % 2 == 0), deep if k == 4 else body_)
        hole = blob([(4.6, 4.4), (5.4, 3.1), (7, 2.8), (8.8, 3.1), (9.5, 4.4), (8.6, 5.7), (7, 6.1), (5.4, 5.7)], shape, k)
        im[hole] = 0
        paint(im, grow(hole) & ~hole, line)
    elif kind == 2:   # the suit
        part(polygon([(5.2, 1), (10.8, 1), (13, 2.2), (14.8, 7.6), (12, 8.8), (11.4, 6.6), (11.8, 15.8), (8.6, 15.8), (8, 10.4), (7.4, 15.8), (4.2, 15.8), (4.6, 6.6), (4, 8.8),
                      (1.2, 7.6), (3, 2.2)], shape, k))
        for a, b in (((1.5, 6.9), (4.1, 8)), ((14.5, 6.9), (11.9, 8)), ((4.4, 14.7), (7.5, 14.7)), ((8.5, 14.7), (11.6, 14.7))):
            paint(im, stroke([a, b], .5, shape, k), light)
        paint(im, stroke(smooth([(5.6, 1.5), (8, 2.7), (10.4, 1.5)], closed=False), .7, shape, k), light)
        for at in (4, 5.8, 7.6):
            paint(im, disc(8, at, .45, shape, k), line)
    elif kind == 3:   # the mittens
        for ox, oy, f in ((8.2, 3.4, -1), (0, 0, 1)):
            at = lambda q: (ox + (q[0] if f == 1 else 8.2 - q[0]), oy + q[1] * (1 if f == 1 else .97), *q[2:])
            part(polygon(smooth([at(q) for q in ((2.2, 11, 1), (1.9, 8.8), (.5, 6.6), (1, 5), (2.2, 5.6), (3, 6.6), (3.2, 3), (4.8, .9), (7, 1.6), (8, 4.4), (7.6, 11, 1))]), shape, k))
            wristed = blob([at(q) for q in ((1.8, 11), (4.8, 10.4), (8, 11), (8.1, 12.4), (4.8, 13), (1.8, 12.4))], shape, k)
            part(wristed, light)
            for i in range(3):
                cx, cy = at((3.9 + i * 1.25, 8.2))[:2]
                paint(im, np.abs(x - cx) + np.abs(y - cy) < .55, light)
    else:   # the felt boots
        for ox in (7.6, .2):
            part(polygon(smooth([(ox + 1.2, 3, 1), (ox + 5, 3, 1), (ox + 5, 9), (ox + 7.6, 11.2), (ox + 7.9, 13.8, 1), (ox + 1, 13.8, 1), (ox + 1.2, 9)]), shape, k))
            paint(im, polygon([(ox + .8, 13.2), (ox + 8, 13.2), (ox + 8, 14.6), (ox + .8, 14.6)], shape, k), line)
            paint(im, stroke([(ox + 3.1, 5.6), (ox + 3.1, 10.6)], .3, shape, k), deep)
            fuzzy([(ox + .4, 3.2), (ox + .8, 1.4), (ox + 3.1, 1), (ox + 5.6, 1.4), (ox + 5.9, 3.2), (ox + 5.4, 4.8), (ox + 3.1, 5.1), (ox + .8, 4.8)])
    return im


def wardrobe(k):
    old = read('gui/wardrobe')
    im = np.repeat(np.repeat(old, k, 0), k, 1)
    # the corners of the window, rounded, and the edge of light and shade that runs around it
    part = blank(176 * k, 202 * k)
    x, y = spots(part.shape[:2], k)

    def rounded(inset, r):
        dx = np.maximum(np.maximum(inset + r - x, x - (176 - inset - r)), 0)
        dy = np.maximum(np.maximum(inset + r - y, y - (202 - inset - r)), 0)
        return np.hypot(dx, dy) <= r

    whole, edge = rounded(0, 3.1), rounded(1, 2.4)
    lit = np.minimum(x - 1, y - 1) - np.minimum(175 - x, 201 - y)
    corner = ((x < 8) | (x > 168)) & ((y < 8) | (y > 194))
    flat = (x > 3) & (x < 173) & (y > 3) & (y < 199)
    frame = blank(176 * k, 202 * k)
    paint(frame, whole, 0x000000)
    paint(frame, edge, 0xC6C6C6)
    paint(frame, edge & ~flat & (lit < -.01), 0xFFFFFF)
    paint(frame, edge & ~flat & (lit > .01), 0x555555)
    im[:202 * k, :176 * k][corner] = frame[corner]
    # mitred corners where the dark edge of a place meets the light one
    places = [(7, 17, 67, 90), (176, 0, 67, 90)] + [(79, 17 + i * 18, 18, 18) for i in range(5)]
    places += [(7 + c * 18, 119 + r * 18, 18, 18) for r in range(3) for c in range(9)] + [(7 + c * 18, 177, 18, 18) for c in range(9)]
    j, i = np.mgrid[0:k, 0:k]
    for px, py, w, h in places:
        for cx, cy in ((px + w - 1, py), (px, py + h - 1)):
            here = im[cy * k:(cy + 1) * k, cx * k:(cx + 1) * k]
            here[i + j < k - 1, :3] = rgb(0x373737)
            here[i + j == k - 1, :3] = rgb(0x8B8B8B)
            here[i + j > k - 1, :3] = 255
    im[18 * k:106 * k, 8 * k:73 * k] = winter(k)
    im[1 * k:89 * k, 177 * k:242 * k] = summer(k)
    for i in range(5):
        x0, y0 = 80 * k, (18 + i * 18) * k
        im[y0:y0 + 16 * k, x0:x0 + 16 * k] = (*rgb(0x8B8B8B), 255)
        paste(im, x0, y0, hint(k, i))
    return im


PICTURES = {'entity/clothes': clothes, 'entity/light_clothes': light_clothes}
for kind in CUFFS:
    PICTURES[f'entity/{kind}_undersuit'] = lambda k, kind=kind: suit(kind, k)[0]
    PICTURES[f'entity/{kind}_undersuit_trim'] = lambda k, kind=kind: suit(kind, k)[1]
PICTURES.update({'entity/lining': lining, 'entity/snow_cover': snow_cover, 'entity/sled': sled, 'entity/tornado': tornado})
PICTURES.update({'gui/body': body, 'gui/water': water, 'gui/lining': signs, 'gui/weather': weather, 'gui/season_dial': season_dial, 'gui/heat': heat, 'gui/wardrobe': wardrobe})
SOFT = ('gui/heat', 'entity/tornado', 'entity/snow_cover')

if __name__ == '__main__':
    for name, draw in PICTURES.items():
        if len(sys.argv) < 2 or name in sys.argv[1:]:
            save(name, draw(4), draw(2), soft=name in SOFT)
