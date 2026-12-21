"""The 32x and 64x pictures of the things that came with 1.8: mushrooms and berries of the woods, birch sap, kinds of honey, swim rings and swimwear, the hammock and what falls from the sky.

Drawn like hd_items: places in units of the 16x texture, light from the top left. Outlines that are hard to put in numbers are taken from the 16x picture itself and drawn smooth,
and so is the way its light falls, so that all three sizes stay the same thing."""
import math
import random

import numpy as np
from scipy import ndimage

from hd_common import read, sheet
from hd_items import GREY, LIGHT, Art, both, bottle, cells, cork, crease, keep, mix, ramp, rgb, shine, stamp, vessel, weave

OUT = 0x3A2A1E   # the outline of everything that grows
WANTED = ('ash', 'birch_bolete', 'birch_kvass', 'birch_sap', 'blackberries', 'blueberries', 'bottled_lightning', 'chanterelle', 'death_cap', 'doughnut_swim_ring', 'ember_stone',
          'forest_soup', 'fried_mushroom_skewer', 'hammock', 'hammock_trim', 'heather_honey', 'linden_honey', 'may_honey', 'meadow_honey', 'meteoric_iron', 'mushroom_skewer',
          'orange_swim_ring', 'porcini', 'raspberries', 'rubber_patch', 'russula', 'sap_tap', 'star_lantern', 'star_shard', 'starfish_swim_ring', 'sunflower_honey', 'swim_ring',
          'swim_trunks', 'swim_trunks_trim', 'swimsuit', 'swimsuit_trim', 'watermelon_swim_ring', 'wild_strawberries')


# ---- the small picture as a guide --------------------------------------------------------------------------------

def hexes(a):
    return a[..., 0].astype(int) << 16 | a[..., 1].astype(int) << 8 | a[..., 2]


def luma(c):
    r, g, b = rgb(c); return .299 * r + .587 * g + .114 * b


def bigger(art, small, sigma):
    return ndimage.gaussian_filter(np.kron(small.astype(float), np.ones((art.s, art.s))), sigma * art.s, mode='nearest')


def split(art, name, sigma=.42, **groups):
    """The 16x picture cut into parts by colour, each with a smooth edge at the size of art. A part is a tuple of colours, or of colours and the rows (from, to) where they count.
    Pixels of other colours, such as the outline, go to the nearest part."""
    a = read('item/' + name); c = hexes(a); seen = a[..., 3] > 0; label = np.full((16, 16), -1); rows = np.arange(16)[:, None]
    for i, part in enumerate(groups.values()):
        cols, (y0, y1) = (part, (0, 16)) if np.isscalar(part[0]) else part
        label[np.isin(c, cols) & seen & (rows >= y0) & (rows < y1)] = i
    near = ndimage.distance_transform_edt(label < 0, return_indices=True)[1]
    label = np.where(seen, label[near[0], near[1]], len(groups))
    field = [bigger(art, label == i, sigma) for i in range(len(groups) + 1)]
    pick = np.argmax(field, 0); return {k: pick == i for i, k in enumerate(groups)}


def level(art, name, cols, sigma=.6):
    """How light the 16x picture is at every place, smoothed: 0 where it uses the darkest of the colours and 1 where it uses the lightest."""
    a = read('item/' + name); c = hexes(a); order = sorted(cols, key=luma); at = {q: i / max(1, len(order) - 1) for i, q in enumerate(order)}
    there = np.isin(c, cols) & (a[..., 3] > 0); value = np.vectorize(lambda q: at.get(q, 0.0))(c) * there
    return bigger(art, value, sigma) / np.maximum(bigger(art, there, sigma), 1e-3)


def paint(art, mask, cols, v, dark=None, light=None, n=None):
    """Tones from the colours of the 16x picture, darkest first; v is 0 at the darkest and 1 at the lightest of them, and may reach a darker and a lighter one beyond."""
    order = sorted(cols, key=luma); k = len(order)
    if dark is None: dark = mix(order[0], 0, .3)
    if light is None: light = mix(order[-1], 0xFFFFFF, .35)
    art.tone(mask, ramp((dark, *order, light), n or 2 * k + 3), (np.asarray(v) * (k - 1) + 1) / (k + 1))


def across(art, mask):
    """Where a pixel lies between the left and the right end of its row of the mask: -1 to 1."""
    lo = np.where(mask, art.px, 10**6).min(1, keepdims=True); hi = np.where(mask, art.px, -1).max(1, keepdims=True)
    return np.clip((art.px - (lo + hi) / 2) / np.maximum((hi - lo + 1) / 2, 1), -1, 1)


def edge(art, mask, color, inner):
    """The outline of a part: in the big picture two dark pixels and a softer one, in the middle one a single pixel."""
    line = art.rim(mask, 3 if art.s == 4 else 1); art.put(line, color)
    if art.s == 4: art.put(line & ~art.rim(mask, 2), inner)
    return line


def pieces(art, mask, centers):
    """The mask cut between round things that overlap: every pixel goes to the circle it is deepest in."""
    d = np.stack([np.hypot(art.x - x, art.y - y) / r for x, y, r in centers]); near = d.argmin(0)
    return [mask & (near == i) for i in range(len(centers))]


def dot(art, x, y, color):
    art.put((art.px == int(x * art.s)) & (art.py == int(y * art.s)), color)


def ball(art, x, y, r):
    """How much light a ball at (x, y) catches: about -1 to 1, and the height of its surface."""
    dx, dy = (art.x - x) / r, (art.y - y) / r; h = np.sqrt(np.clip(1 - dx * dx - dy * dy, 0, 1)); n = np.linalg.norm(LIGHT)
    return (dx * LIGHT[0] + dy * LIGHT[1] + h * LIGHT[2]) / n, h


# ---- mushrooms ---------------------------------------------------------------------------------------------------

def mushroom(s, name, cap, under, stem, look):
    """A mushroom from the side: the stem, the gills or pores under the cap, and the cap, each with its own skin."""
    art = Art(s); p = split(art, name, cap=cap, under=under, stem=stem); cap, under, stem = (q if np.isscalar(q[0]) else q[0] for q in (cap, under, stem))
    m = p['stem']; u = across(art, m); v = .55 * level(art, name, stem) + .35 - .22 * u - .5 * np.clip(np.abs(u) - .62, 0, 1) + .03 * art.noise(.5, 3, 3)
    look(art, 'stem', m, v, u)
    m = p['under']; v = .7 * level(art, name, under) + .2 - .10 * (art.x - 8) / 5
    look(art, 'under', m, v, None)
    m = p['cap']; v = .62 * level(art, name, cap) + .30 + .55 * art.round(m, 2.2) + .035 * art.noise(.7, 5)
    look(art, 'cap', m, v, None)
    whole = p['cap'] | p['under'] | p['stem']; edge(art, whole, OUT, 0x6A5442)
    return art


def gills(art, m, cols, v, cx, top, count, dark):
    """Thin plates under a cap that all point at the stem."""
    turn = np.arctan2(art.x - cx, art.y - top + 3.5) * count; lines = np.abs(((turn / math.pi) % 1) - .5) < (.17 if art.s == 4 else .25)
    paint(art, m, cols, v); art.put(m & lines, dark)


def birch_bolete(s):
    cap, under, stem = (0xAC9680, 0x8E7A66, 0x766452, 0x5E4E40), (0xC8BEA6, 0xE4DCC8), (0xEAE6DC, 0xCFC9BC)
    def look(art, part, m, v, u):
        big = art.s == 4
        if part == 'stem':
            paint(art, m, stem, v); rng = random.Random(21); inner = m & ~art.rim(m, 3 if big else 1)
            for i in range(34 if big else 12):   # black scales, more of them low on the stem
                x, y = rng.uniform(5, 10.5), 8.4 + 6.4 * rng.random()**.7; l = rng.uniform(.3, .8) if big else .1
                art.put(art.line([(x, y), (x + rng.uniform(-.2, .2), y + l)]) & inner, 0x4A423C if rng.random() < .7 else 0x6E655E)
        elif part == 'under':
            paint(art, m, under, v - .45 * np.clip(1 - np.abs(art.x - 7.6) / 1.6, 0, 1) * (art.y > 7.4)); holes = (art.px % 2 == 0) & ((art.py // 2 * 1 + art.px // 2) % 2 == 0) if big else (art.px % 2 == 0)
            art.put(m & holes & ~art.rim(m, 1), 0xA89C84)
        else:
            v = v - .55 * np.clip(art.y - 6.4, 0, 1) + .05 * art.grain(6, .25)
            paint(art, m, cap, v, 0x4A3C30, 0xC8B49C)
            if big: art.put(m & (art.noise(.22, 7) > .6) & (art.y < 6), 0x9A8470)
    return mushroom(s, 'birch_bolete', cap, under, stem, look)


def porcini(s):
    cap, under, stem = (0xC48A48, 0xA5682E, 0x8A5222, 0x6E3E1A), (0xCDBB80, 0xE6D8A4), (0xEADFC4, 0xD2C09C, 0xB9A27C)
    def look(art, part, m, v, u):
        big = art.s == 4
        if part == 'stem':
            paint(art, m, stem, v - .25 * np.clip((art.y - 13) / 2, 0, 1), 0x8E7A58, 0xF8F2E2)
        elif part == 'under':
            paint(art, m, under, v); art.put(m & ((art.px + art.py) % 2 == 0) & ~art.rim(m, 1) & (art.py % 2 == 0), 0xB8A468) if big else None
        else:
            v = v - .55 * np.clip(art.y - 7.0, 0, 1); paint(art, m, cap, v, 0x50280E, 0xE0AE70)
            shine_ = m & art.oval(4.6, 3.6, 2.0, .9, -.35); art.put(shine_ & (art.deep(m) > .6), 0xDCA868)
            art.put(m & art.oval(4.2, 3.4, 1.0, .4, -.35) & (art.deep(m) > .6), 0xF0CC94)
            rim = m & (art.y > 6.6) & ~art.rim(m, 3 if big else 1); art.put(rim & (art.y < 7.0 + (.25 if big else .5)), 0xB07A40)
    return mushroom(s, 'porcini', cap, under, stem, look)


def russula(s):
    cap, under, stem = (0xB2CC86, 0x8FB060, 0x769848, 0x648238), (0xE2DCC8, 0xFBF8EC), (0xFCFAF2, 0xE8E4D6, 0xD4CEBC)
    def look(art, part, m, v, u):
        big = art.s == 4
        if part == 'stem':
            paint(art, m, stem, v + .1, 0xB8B2A0, 0xFFFFFF); art.put(m & (np.abs(np.sin(art.x * (5.5 if big else 3))) < .12) & (art.y > 8.5) & (u > -.3) & ~art.rim(m, 2), 0xE0DACA) if big else None
        elif part == 'under':
            gills(art, m, under, v, 7.8, 6.2, 9 if big else 6, 0xCFC8B2)
        else:
            dent = np.exp(-(((art.x - 8.6) / 2.6)**2 + ((art.y - 4.0) / 1.0)**2))
            paint(art, m, cap, v - .55 * dent - .4 * np.clip(art.y - 6.2, 0, 1), 0x4E6A2C, 0xD8EAB4)
            if big:   # the margin is finely grooved
                a = np.arctan2(art.y - 3.5, art.x - 8.2); art.put(m & (art.deep(m) < 1.1) & (art.y > 4.2) & (np.sin(a * 46) > .55) & ~art.rim(m, 3), 0x86A456)
    return mushroom(s, 'russula', cap, under, stem, look)


def death_cap(s):
    """The pale cap, white gills, a skirt hanging from the stem and the cup it grew from."""
    art = Art(s); big = s == 4; cap, under = (0xD2D8A2, 0xB2BC78, 0x98A45E), (0xF6F6EA, 0xDCDCCA)
    p = split(art, 'death_cap', cap=cap, under=((0xF6F6EA, 0xDCDCCA), (5, 7)), stem=((0xF4F4E4, 0xFFFFFF, 0xDEE0C6, 0xCED0BA, 0xDCDCCA), (7, 16)))
    white = ramp((0xA8AA90, 0xC8CAB2, 0xE2E4D0, 0xF4F4E8, 0xFFFFFF), 9)
    stem = art.box(5.55, 6.4, 9.45, 14.6, .3); u = np.clip((art.x - 7.5) / 1.95, -1, 1)
    art.tone(stem, white, .66 - .3 * u - .4 * np.clip(np.abs(u) - .6, 0, 1) + .04 * art.noise(.4, 4, 3)); edge(art, stem, OUT, 0x6A5442)
    cup = art.poly([(3.1, 15.0, 0), (3.0, 13.6), (3.7, 12.3), (4.6, 12.0), (5.6, 12.6), (7.5, 12.9), (9.4, 12.6), (10.4, 12.0), (11.3, 12.3), (11.9, 13.6), (11.8, 15.0, 0)], True)
    art.tone(cup, white, .6 - .3 * (art.x - 7.4) / 4 + .07 * art.noise(.45, 8) - .35 * np.clip(art.y - 14.0, 0, 1) + .2 * art.round(cup, 1.2)); edge(art, cup, OUT, 0x6A5442)
    art.put(art.move(cup, 0, -1 if big else 0) & stem & ~cup, 0xB4B69C) if big else None
    skirt = art.poly([(5.4, 7.6), (9.6, 7.6), (10.7, 9.0), (10.9, 10.15, 0), (3.9, 10.15, 0), (4.2, 9.0)], True); pleat = np.sin((art.x - 7.5) * (4.0 if big else 2.4)) * np.clip((art.y - 7.8) / 2.2, 0, 1)
    art.put(art.move(skirt, 0, 1) & stem & ~skirt, 0x9C9E86)
    art.tone(skirt, white, .64 - .25 * (art.x - 7.4) / 3.5 + .22 * pleat + .1 * (art.y < 8.3)); edge(art, skirt, OUT, 0x6A5442)
    m = p['under']; gills(art, m, under, .2 + .7 * level(art, 'death_cap', under), 7.6, 6.0, 9 if big else 5, 0xCBCBB6)
    m = p['cap']; a = np.arctan2(art.y - 7.5, art.x - 7.2); fib = np.sin(a * (34 if big else 18) + 2 * art.noise(.8, 9)) > .6
    v = .3 + .62 * level(art, 'death_cap', cap) + .55 * art.round(m, 2.2) - .45 * np.clip(art.y - 5.6, 0, 1)
    paint(art, m, cap, v, 0x748040, 0xEEF2CE); art.put(m & fib & (art.y < 5.4) & (art.deep(m) > .5), 0x9AA664) if big else None
    edge(art, m | p['under'], OUT, 0x6A5442)
    return art


def chanterelle(s):
    cap, under, stem = ((0xFFCB58, 0xF2B02C, 0xDD9218, 0xC07A10), (0, 6)), ((0xD8951E, 0xF2B02C), (6, 10)), (0xF4C050, 0xE0A02C, 0xC88418)
    def look(art, part, m, v, u):
        big = art.s == 4
        if part == 'stem':
            paint(art, m, stem, v)
        elif part == 'under':   # ridges that fork on their way down
            a = (art.x - 7.6) / np.maximum(1.2 + (10.2 - art.y) * .62, .5); k = (6 if big else 4) + 3 * (art.y < 7.4) * big
            ridge = np.abs(((a * k + .5) % 1) - .5) < (.2 if big else .25)
            paint(art, m, (0xD8951E, 0xF2B02C, 0xC07A10), .55 + .35 * level(art, 'chanterelle', under[0]) - .3 * a); art.put(m & ridge, 0xFFCF66); art.put(m & art.move(ridge, 1, 0) & ~ridge, 0xB87210) if big else None
        else:
            inside = art.oval(7.6, 4.3, 4.4, 1.25) & m
            paint(art, m, cap[0], v + .1 * np.sin(np.arctan2(art.y - 4, art.x - 7.6) * 7) * (~inside), 0x9A5A08, 0xFFE8A0)
            paint(art, inside, cap[0], .15 + .5 * (art.y - 3.4) / 1.8 - .2 * (art.x - 7.6) / 4)
    return mushroom(s, 'chanterelle', cap, under, stem, look)


# ---- berries -----------------------------------------------------------------------------------------------------

def leaves(art, m, cols, v, vein=None):
    paint(art, m, cols, v); edge(art, m, mix(sorted(cols, key=luma)[0], 0, .35), sorted(cols, key=luma)[0])
    if vein is not None and art.s == 4: art.put(vein & m & ~art.rim(m, 2), mix(sorted(cols, key=luma)[-1], 0xFFFFFF, .25))


def drupes(art, m, cx, cy, r, colors, gloss, seed, outline):
    """A berry made of little balls, each with its own glint."""
    s = art.s; step = 1.2 if s == 4 else 1.45; rng = random.Random(seed); pts = []
    for j in range(-6, 7):
        for i in range(-6, 7):
            x, y = cx + (i + .5 * (j % 2)) * step + rng.uniform(-.1, .1), cy + j * step * .87 + rng.uniform(-.1, .1)
            if m[min(art.w - 1, max(0, int(y * s))), min(art.w - 1, max(0, int(x * s)))]: pts.append((x, y))
    p = np.array(pts); d = np.hypot(art.x[..., None] - p[:, 0], art.y[..., None] - p[:, 1]); near = d.argmin(2); d1 = d.min(2)
    nx, ny = (art.x - p[near, 0]) / (step * .55), (art.y - p[near, 1]) / (step * .55)
    whole, _ = ball(art, cx, cy, r * 1.15)
    v = .42 + .38 * whole - .32 * (nx * LIGHT[0] + ny * LIGHT[1]) * -1 - .55 * np.clip(d1 / (step * .55) - .78, 0, 1)
    art.tone(m, ramp(colors, 8), v)
    for x, y in pts:   # the glint of every little ball
        if whole[min(art.w - 1, int(y * s)), min(art.w - 1, int(x * s))] > (-.35 if s == 4 else .25):
            dot(art, x - step * .22, y - step * .22, gloss)
    edge(art, m, outline, colors[1])


def berry_cluster(s, name, berry, leaf, colors, gloss, outline, clusters, veins):
    art = Art(s); p = split(art, name, berry=berry, leaf=leaf); centers = [(x, y, r) for x, y, r in clusters]
    for m, (x, y, r), seed in zip(pieces(art, p['berry'], centers), clusters, (3, 4, 5)): drupes(art, m, x, y, r, colors, gloss, seed, outline)
    lit = .45 + .55 * level(art, name, leaf) + .2 * art.round(p['leaf'], .8)
    leaves(art, p['leaf'], leaf, lit, veins(art))
    return art


def blackberries(s):
    return berry_cluster(s, 'blackberries', (0x4A3A5E, 0x8A78A8, 0x2E2240, 0x201830, 0x140E1C), (0x2E5A2C, 0x5A9050), (0x120C1A, 0x241A34, 0x3A2C50, 0x5A4878, 0x8A78A8, 0xB8AACC),
                         0xE4DCF0, 0x140E1C, ((4.2, 9.2, 3.2), (11.0, 7.6, 3.2)), lambda art: art.line([(3.5, 3.4), (4.5, 5.6)]) | art.line([(10.4, 2.1), (11.1, 4.4)]))


def raspberries(s):
    return berry_cluster(s, 'raspberries', (0xE84C6C, 0xF68CA0, 0xC42C50, 0x9A1E40, 0x6A1430), (0x457830, 0x80B45C), (0x5A1028, 0x8C1C3C, 0xB82A4C, 0xDE4466, 0xF27A94, 0xFFB4C2),
                         0xFFD8E0, 0x6A1430, ((4.0, 8.0, 3.1), (11.5, 10.6, 3.2)), lambda art: art.line([(3.6, 1.3), (4.1, 3.4)]) | art.line([(10.6, 4.3), (11.1, 6.6)]))


def blueberries(s):
    art = Art(s); big = s == 4; p = split(art, 'blueberries', berry=(0x1E2450, 0x7C92D8, 0xB4C2F0, 0x262C5E, 0x4C5CAE, 0x343E84), leaf=(0x396E3A, 0x6CA860))
    berries = ((6.5, 5.4, 3.2, 1), (12.6, 8.6, 3.3, 2), (3.4, 11.6, 3.3, 3), (9.4, 11.6, 3.3, 4))
    tones = ramp((0x161A3E, 0x262C5E, 0x343E84, 0x4C5CAE, 0x6C82CC, 0x8EA2E0, 0xB4C2F0, 0xD8E2FA), 10)
    for m, (x, y, r, seed) in zip(pieces(art, p['berry'], [(x, y, r) for x, y, r, _ in berries]), berries):
        light, h = ball(art, x - .1, y - .2, r * 1.05)
        v = .40 + .42 * light + .05 * art.noise(.45, seed) + .05 * art.grain(seed, .3)   # a dusty bloom: soft light and fine speckles
        art.tone(m, tones, v); art.put(m & art.oval(x - r * .42, y - r * .45, r * .26, r * .17, -.6) & (art.deep(m) > .5), 0xE4ECFC)
        cx, cy = x + .1, y + .15   # the little crown where the flower was
        star = np.arctan2(art.y - cy, art.x - cx); far = np.hypot(art.x - cx, art.y - cy); arms = .55 + .5 * np.cos(star * 5 + .3)
        crown = (far < (1.25 if big else 1.0) * (.62 + .38 * arms)) & m; art.put(crown, 0x262C5E); art.put(crown & (far > .9) & (np.cos(star * 5 + .3) > .6) & (art.y < cy + .3), 0x4C5CAE) if big else None
        art.put((far < (.4 if big else .5)) & m, 0x161A3E); art.put(art.oval(cx - .35, cy - .35, .22) & m, 0x8EA2E0) if big else None
        edge(art, m, 0x161A3E, 0x343E84)
    leaves(art, p['leaf'], (0x396E3A, 0x6CA860, 0x4E8A48), .35 + .6 * level(art, 'blueberries', (0x396E3A, 0x6CA860)), art.line([(8.6, 1.5), (10.9, 4.6)]))
    return art


def wild_strawberries(s):
    art = Art(s); big = s == 4; p = split(art, 'wild_strawberries', berry=(0x5A1418, 0xFF7A68, 0xE83A34, 0xF6D070, 0xC8242A), leaf=(0x3E6E2A, 0x8AB458, 0x5E9A3E))
    tones = ramp((0x6A1418, 0x9A1C22, 0xC8242A, 0xE83A34, 0xF45A4A, 0xFF7A68, 0xFFB0A0), 10)
    for x, top, w, h, seed in ((5.1, 3.9, 6.0, 7.1, 1), (5.9, 10.9, 5.6, 5.1, 3), (11.5, 6.9, 7.0, 8.1, 2)):
        m = art.poly([(x - w * .5, top + h * .3), (x - w * .3, top + h * .02), (x, top + h * .1), (x + w * .3, top + h * .02), (x + w * .5, top + h * .3), (x + w * .22, top + h * .82), (x, top + h, 0), (x - w * .22, top + h * .82)], True)
        cy = top + h * .4; light, _ = ball(art, x - .3, cy - .6, max(w, h) * .62); art.tone(m, tones, .42 + .55 * light + .04 * art.noise(.5, seed))
        step = 1.55 if big else 2.1; rng = random.Random(seed)
        for j in range(-4, 5):   # seeds sit in little pits, in slanted rows
            for i in range(-4, 5):
                sx, sy = x + (i + .5 * (j % 2)) * step + rng.uniform(-.15, .15), cy + j * step * .8 + rng.uniform(-.1, .1)
                if not (0 < sx < 16 and 0 < sy < 16) or art.deep(m)[int(sy * s), int(sx * s)] < (.7 if big else .8): continue
                if big: art.put(art.box(sx, sy, sx + .5, sy + .5), 0x8A1820); art.put(art.box(sx - .25, sy - .25, sx + .25, sy + .25), 0xF6D070); dot(art, sx - .25, sy - .25, 0xFFF4C0)
                else: art.put(art.box(sx, sy, sx + .5, sy + .5), 0xE8B850)
        art.put(m & art.oval(x - w * .2, cy - h * .12, w * .1, h * .07, -.8) & (art.deep(m) > .4), 0xFFC8B8)
        edge(art, m, 0x5A1418, 0xA81C22)
    leaves(art, p['leaf'], (0x3E6E2A, 0x8AB458, 0x5E9A3E), .3 + .65 * level(art, 'wild_strawberries', (0x3E6E2A, 0x8AB458, 0x5E9A3E)))
    return art


# ---- drinks and honey --------------------------------------------------------------------------------------------

FLASK = [(2.45, 2.0, 0), (2.45, 4.7), (3.5, 5.5), (4.6, 6.4), (5.45, 7.5), (5.5, 9.5), (5.45, 12.2), (4.8, 13.6), (3.6, 14.6), (2.6, 14.98, 0)]
SAPS = dict(birch_sap=(0x8EADA4, 0xB6CEC6, 0xDDEADF, 0xF0F6EE, 0xFFFFFF), birch_kvass=(0x6E3A14, 0x965A24, 0xCE8E3E, 0xE8B262, 0xF8E2AC))


def sap(s, name):
    """Birch sap, clear and a little milky, or kvass made from it, in a round flask."""
    art, mid, d, inside, liquid = bottle(s, 'sap', False, SAPS[name], 7.5, FLASK); shine(art, mid, d, inside, y0=8.4, y1=11.4)
    if s == 4: art.put(art.box(6.0, 2.9, 6.3, 4.9) & inside, 0xFFFFFF); art.put(art.box(4.9, 2.45, 10.1, 3.2, .3), 0x6E8C98); art.put(art.box(5.2, 2.7, 9.3, 2.95), 0xB4CED8)
    if name == 'birch_sap':   # a sliver of birch bark floats in it
        m = art.box(8.6, 11.9, 10.4, 12.5 if s == 4 else 12.6, .2) & liquid; art.put(m, 0xF4F2EA); art.put(m & art.box(9.3, 11.9, 9.6, 12.6), 0x3A3430)
    return art


HONEY = dict(may=((0xFFF4BC, 0xF4DE92, 0xD6B868), 0x8A7440, (0xFFD4E4, 0xF08CB4, 0xFFF0A0)), linden=((0xFBE486, 0xEAC850, 0xC09A30), 0x7A5C1C, (0xFFFAD0, 0xFFF29A, 0x7CA83E)),
             meadow=((0xFFCC58, 0xF2A82C, 0xC47C18), 0x6E4410, (0xA8C0FF, 0x5C7CE8, 0xFFF0A0)), sunflower=((0xFFE040, 0xFFC014, 0xDC9208), 0x7E5204, (0xFFF678, 0xFFFFB0, 0x5E3818)),
             heather=((0xCC7836, 0xA04E1E, 0x703214), 0x3E1A0A, (0xE4B4F0, 0xB46CD0, 0xFFE4A0)))
JAR = [(2.0, 1.9, 0), (2.0, 3.9), (2.9, 4.6), (3.9, 5.4), (4.95, 6.3), (5.0, 8), (5.0, 13.3), (4.55, 14.5), (3.7, 14.98, 0)]


def flower(art, kind, x, y, w, p, c, line):
    """The sign of the honey on a round label: the flower the bees took it from."""
    big = art.s == 4; r = 1.85 if big else 1.75; label = art.oval(x, y, r); art.put(label, w); art.put(art.rim(label, 1), line)
    if big: art.put(label & ~art.rim(label, 1) & art.rim(label, 2) & (art.x + art.y > x + y + .6), mix(w, line, .3))
    a = np.arctan2(art.y - y, art.x - x); far = np.hypot(art.x - x, art.y - y)
    if not big:
        stamp(art, [".p.", "pcp", ".p."] if kind != 'sunflower' else ["ppp", "pcp", "ppp"], x, y, dict(p=p, c=c)); return
    if kind == 'heather':   # bells along a bent twig
        art.put(art.line([(x - 1.0, y + 1.1), (x - .2, y - .2), (x + .5, y - 1.2)]), 0x6A4A3A)
        for bx, by in ((x - .9, y + .5), (x + .2, y + .35), (x - .55, y - .45), (x + .65, y - .6), (x - .05, y - 1.2)): m = art.oval(bx, by, .42, .36); art.put(m, p); dot(art, bx - .15, by - .15, mix(p, 0xFFFFFF, .5))
        return
    petals = 12 if kind == 'sunflower' else 5; size = 1.3 if kind != 'sunflower' else 1.35
    shape = far < size * (.55 + .45 * np.abs(np.cos(a * petals / 2 + .3))) if kind != 'linden' else far < size * (.3 + .7 * np.abs(np.cos(a * petals / 2 + .3))**2)
    art.put(shape & label, p); art.put(shape & label & (far > size * .55) & (np.cos(a * petals / 2 + .3)**2 > .85), mix(p, line, .35))
    heart = far < (.62 if kind == 'sunflower' else .4); art.put(heart, c); dot(art, x - .25, y - .25, mix(c, 0xFFFFFF, .45))


def honey(s, kind):
    """A jar full of honey: deep at the sides, glowing in the middle, with a label."""
    art = Art(s); big = s == 4; (a, b, d), e, (w, p, c) = HONEY[kind]; mid = 8.0
    out = vessel(art, JAR, mid); dd = art.deep(out) * s; inside = dd > (3 if big else 1.5)
    art.put(out, e); art.put(out & ~inside & (dd > 2.05), mix(e, d, .45)) if big else None
    glass = inside & (art.y < 6.3); art.tone(glass, ramp((0xB8CCCC, 0xD4E4E4, 0xE4F0F0, 0xF4FAFA, 0xFFFFFF), 6), .55 - .2 * (art.x - mid) / 3 + .3 * (art.x < mid - 1.2))
    jar = inside & ~glass; dx, dy = (art.x - mid) / 4.6, (art.y - 10.6) / 4.2
    v = .58 - .2 * dx - .08 * dy - .4 * np.clip(dx * dx + dy * dy * .5 - .5, 0, 1) + .2 * np.exp(-((dx + .05)**2 / .1 + (dy - .3)**2 / .12)) + .03 * art.noise(1, 3)
    art.tone(jar, ramp((mix(e, d, .5), d, b, a, mix(a, 0xFFFFFF, .5)), 10), v)
    top = jar & ~art.move(jar, 0, 2 if big else 1); art.put(top, mix(a, 0xFFFFFF, .3)); art.put(jar & art.move(top, 0, 1 if big else 0) & ~top, b) if big else None
    for bx, by, r in ((5.4, 12.6, .32), (10.4, 11.4, .26), (6.3, 13.6, .22), (11.0, 13.2, .2)):   # air caught in the honey
        if big: m = art.oval(bx, by, r); art.put(m, mix(a, 0xFFFFFF, .25)); dot(art, bx - .1, by - .1, 0xFFFFFF)
        elif r > .3: dot(art, bx, by, a)
    for x0, y0, x1, y1 in (((4.05, 7.2, 4.55, 10.6), (4.05, 11.2, 4.55, 12.2)) if big else ((4.0, 7.5, 4.5, 10.5),)): art.put(art.box(x0, y0, x1, y1) & jar, 0xFFFFFF)
    if big: art.put(jar & (dd > 3.05) & (dd < 4.05) & (art.x > mid) & (art.y > 7.5) & (art.y < 13.4), mix(d, a, .35)); art.put(art.box(6.1, 3.0, 6.4, 5.0) & glass, 0xFFFFFF)
    flower(art, kind, 7.6, 9.6, w, p, c, mix(p, e, .55))
    cork(art, 5.9, .8, 10.1, 2.9, 17)
    return art


# ---- swim rings --------------------------------------------------------------------------------------------------

def ring_colors(design, art, u, over, far):
    """The pattern of a swim ring: u runs around it (0 to 64 like the texture of the thing in the water), over around the tube from -90 inside to 90 outside."""
    big = art.s == 4; c = np.zeros(u.shape + (3,)); fill = lambda m, q: c.__setitem__(m, rgb(q))
    arc = lambda du: du / 64 * 2 * math.pi * far   # from steps around to units
    if design == 'swim_ring':
        red = (u // 8) % 2 == 1; seam = np.minimum(u % 8, 8 - u % 8) < (.28 if big else .45)
        fill(np.ones(u.shape, bool), 0xF7F3EA); fill(red, 0xD8362E); fill(seam & red, 0xA82420); fill(seam & ~red, 0xD6CEBE)
    elif design == 'watermelon_swim_ring':
        stripe = ((u + 1.1 * np.sin(over / 18 * math.pi)) % 8) < 3
        fill(np.ones(u.shape, bool), 0x7CC257); fill(stripe, 0x2E7A34); fill(stripe & (((u + 1.1 * np.sin(over / 18 * math.pi)) % 8) > 2.4), 0x3F9440)
        fill(over < 66, 0xF0F4D2); fill(over < 48, 0xF6B8A4); flesh = over < 32; fill(flesh, 0xE23C44); fill(flesh & (np.sin(u * 1.7 + over * .2) > .6), 0xEC4A50)
        for cu, co in ((2.5, 9), (6.5, -27)):
            du = (u - cu + 4) % 8 - 4; along, side = arc(du), (over - co) / 90 * 2.75; seed = (along / (.36 if big else .5))**2 + (side / (.62 if big else .75))**2 < 1
            fill(seed & flesh, 0x2A1214); fill(seed & flesh & (along < 0) & (side < -.1), 0x7A4A40) if big else None
    elif design == 'doughnut_swim_ring':
        drip = 62 + 22 * np.sin(u * math.pi / 8) + 14 * np.sin(u * math.pi * 3 / 16 + 1); icing = over < drip
        fill(np.ones(u.shape, bool), 0xD99A52); fill((np.sin(u * 2.3) * np.sin(over * .21) > .55), 0xCC8B44); fill(icing, 0xF48CBA); fill(icing & (over > drip - (10 if big else 16)), 0xD95F98)
        rng = random.Random(4)
        for i in range(44 if big else 26):
            cu, co, turn, q = rng.uniform(0, 64), rng.uniform(-70, 50), rng.uniform(0, math.pi), rng.choice((0xFFE14D, 0x4FC3E8, 0xFFFFFF, 0x8BD450, 0xFF9F43))
            du = (u - cu + 32) % 64 - 32; along, side = arc(du), (over - co) / 90 * 2.75; a_, b_ = along * math.cos(turn) + side * math.sin(turn), side * math.cos(turn) - along * math.sin(turn)
            fill((np.abs(a_) < (.45 if big else .5)) & (np.abs(b_) < (.17 if big else .26)) & icing & (over < drip - 14), q)
    elif design == 'orange_swim_ring':
        fill(np.ones(u.shape, bool), 0xF08A1C); fill((np.sin(u * 5.1) * np.sin(over * .5) > .82), 0xD9700F)
        flesh = over < 38; fill(flesh, 0xFF9C1F); fill(flesh & (np.sin(u * 3.7 + np.sin(over * .3) * 2) * np.sin(over * .33) > .35), 0xFFB84A)
        fill(flesh & (np.sin(u * 2.9 - over * .11) * np.sin(over * .27 + 1) < -.6), 0xFFAB2E)
        fill(flesh & (over >= 21), 0xFFE9BE); fill(flesh & (np.minimum(u % 8, 8 - u % 8) < (.25 if big else .4)), 0xFFE9BE)
    else:   # the sea with white waves and a starfish on every side
        fill(np.ones(u.shape, bool), 0x35C3D8); fill((np.sin(u * 2.4 + over * .1) * np.sin(over * .22) > .5), 0x2EB7CF); fill(np.abs(over) > 82, 0x1F9FC4)
        for at, k in ((-70, 1), (74, -1)):
            fill(np.abs(over - at - 7 * np.sin(u * math.pi / 4)) < (5 if big else 7), 0xF2FBFF)
        for i in range(4):
            du = (u - 16 * i - 8.5 + 32) % 64 - 32; x, y = arc(du), (over - 6) / 90 * 2.75; a = np.arctan2(x, -y); r = np.hypot(x, y)
            star = r < 1.45 * (.42 + .58 * np.clip(np.cos(a * 5 / 2)**2, 0, 1)**1.6); fill(star, 0xFFB13D); fill(star & (r < .45), 0xFF8A2E)
            fill(star & (np.sin(x * 7) * np.sin(y * 7) > .7) & (r > .5), 0xFFD27A) if big else None
    return c


def swim_ring(s, design):
    """A swim ring seen from above, lit like a tube of wet rubber."""
    art = Art(s); big = s == 4; dx, dy = art.x - 8.0, (art.y - 8.0) * 1.08; far = np.hypot(dx, dy); m = (far > 2.6) & (far < 8.1)
    over = np.clip((far - 5.35) / 2.75 * 90, -90, 90); u = np.arctan2(dy, dx) / (2 * math.pi) % 1 * 64; o = np.radians(over); th = np.arctan2(dy, dx)
    n = np.stack([np.cos(th) * np.sin(o), np.sin(th) * np.sin(o), np.cos(o)], -1); light = n @ (LIGHT / np.linalg.norm(LIGHT))
    k = np.round((.72 + .42 * light) * 7) / 7; c = ring_colors(design, art, u, over, far) * k[..., None]
    gloss = (light > .93) & (np.abs(over + 8) < 30); c[gloss] = c[gloss] * .45 + 255 * .55
    art.c[m] = np.clip(c[m], 0, 255); art.a |= m
    ring = art.rim(m, 2 if big else 1); art.c[ring] *= .5
    if big: inner = art.rim(m, 3) & ~ring; art.c[inner] *= .78
    return art


# ---- what one wears and lies in: grey to be dyed, and a trim that keeps its colour -------------------------------

CREAM = ramp((0xA89E86, 0xC8BEA6, 0xDCD2BC, 0xF0E8D6, 0xF8F2E2, 0xFFFCF4), 8)
ROPE = ramp((0x7A6040, 0x9C7E52, 0xB89A66, 0xC9A974, 0xDEC494, 0xEEDCB4), 8)


def layered(name, draw):
    """Both pictures of something dyeable in both sizes: draw gets the grey one and the trim, which lies exactly over it."""
    big, middle = [[Art(s), Art(s)] for s in (4, 2)]
    for grey, trim in (big, middle): draw(grey, trim)
    for k, part in enumerate(('', '_trim')): keep(f'item/{name}{part}', big[k], middle[k])


def cloth(g, m, v, outline):
    g.tone(m, GREY, v); edge(g, m, outline, mix(outline, 0xFFFFFF, .18))


def ribbed(t, m, v, wide):
    """Elastic: cream ribs across a band, lit like the cloth under it."""
    rib = (t.px // max(1, wide)) % 2 == 0; t.tone(m, CREAM, v + np.where(rib, .08, -.08))
    t.put(t.rim(m, 1) & (t.y > t.y[m].mean()), CREAM[1]) if t.s == 4 else None


def hammock(g, t):
    s = g.s; big = s == 4
    top = [(1.7, 5.3), (4.4, 6.75), (8, 7.35), (11.6, 6.75), (14.3, 5.3)]; low = [(14.3, 5.3), (13.5, 8.3), (11.9, 10.7), (9.6, 11.9), (8, 12.1), (6.4, 11.9), (4.1, 10.7), (2.5, 8.3)]
    m = g.poly(top + low[1:], True); fold = 0 * g.x
    for x in (4.4, 6.2, 8.0, 9.8, 11.6):   # the cloth is gathered at both ends, so it falls in long folds
        sag = 7.6 + 3.9 * (1 - ((x - 8) / 6.5)**2); fold += crease(g, [(2.0, 5.6), (x, sag), (14.0, 5.6)], .9 if big else 1.2, .16)
    v = .8 + .45 * g.round(m, 1.8) - .05 * (g.x - 8) / 5 + fold + weave(g, 5) * .8 - .18 * np.clip(g.y - 10.6, 0, 1)
    inside = m & (g.y < 7.4 + .6 * ((g.x - 8) / 6)**2 * 0) & ~g.move(m, 0, -2 if big else 1); v += .1 * inside
    cloth(g, m, v, 0x6A6A6A)
    rim = g.stroke(top, .55 if big else .7)[0] & m; g.put(rim, 0xBEBEBE); g.put(rim & (g.y < 6.8) & (g.x < 8), 0xE4E4E4); g.put(g.rim(rim, 1) & ~g.move(rim, 0, -1), 0x6A6A6A)
    # what keeps its colour: a stripe along the cloth, the ropes and a fringe
    band = t.stroke([(2.2, 7.5), (5.0, 9.4), (8, 10.0), (11.0, 9.4), (13.8, 7.5)], 1.0 if big else 1.2)[0] & g.poly(top + low[1:], True) & ~g.rim(m, 3 if big else 1)
    ribbed(t, band, .62 - .1 * (t.x - 8) / 5 + weave(t, 6), 1); t.put(band & ~t.move(band, 0, 1), 0xD9C9A6); t.put(band & ~t.move(band, 0, -1), 0xFFFCF4) if big else None
    for k in (1, -1):
        at = lambda x: x if k > 0 else 16 - x
        r, along, side = t.stroke([(at(.55), 1.6), (at(.9), 3.6), (at(2.1), 5.9)], .9 if big else 1.0)
        twist = ((along * 18 + side * .9) % 1) < .5; t.tone(r, ROPE, .55 - .2 * side * k + np.where(twist, .12, -.1)); t.put(t.rim(r, 1), 0x7A6040) if big else None
        knot = t.oval(at(2.0), 5.8, .7); t.tone(knot, ROPE, .6 - .3 * (t.x - at(2.0)) - .2 * (t.y - 5.8)); t.put(t.rim(knot, 1), 0x7A6040)
    for i, x in enumerate(np.linspace(4.4, 11.6, 7 if big else 5)):
        y0 = 12.1 - 1.2 * ((x - 8) / 4.2)**2; f, along, side = t.stroke([(x, y0 - .2), (x + .15 * math.sin(i * 2.1), y0 + 1.1 + .3 * (i % 2)), (x + .3 * math.sin(i * 1.3), y0 + 2.0 + .4 * (i % 2))], .55 if big else .6, .4)
        t.put(f, 0xD9C9A6); t.put(f & (side < 0), 0xEEE2C6) if big else None; t.put(t.rim(f, 1) & (side > 0), 0xA8946E) if big else None
        t.put(t.oval(x, y0 + .25, .42 if big else .5) , 0xC4B28C)


def swim_trunks(g, t):
    s = g.s; big = s == 4
    m = g.poly([(2.0, 2.0, 0), (14.0, 2.0, 0), (14.1, 7.5), (14.95, 8.3), (15.0, 13.95, 0), (9.1, 13.95, 0), (8.95, 11.5), (8.0, 10.6), (7.05, 11.5), (6.9, 13.95, 0), (1.0, 13.95, 0), (1.05, 8.3), (1.9, 7.5)])
    v = .84 + .4 * g.round(m, 1.6) - .07 * (g.x - 8) / 4 - .12 * (g.x > 12.6) + .04 * g.noise(1.2, 3)
    for x in (4.2, 6.4, 9.6, 11.8): v += crease(g, [(x, 4.0), (x + .15, 5.2), (x, 6.0)], .7 if big else 1, .14)   # gathered under the elastic
    v += crease(g, [(3.6, 10.2), (5.2, 11.0), (6.1, 12.2)], .8, .18) + crease(g, [(12.4, 10.2), (10.8, 11.0), (9.9, 12.2)], .8, .18)
    cloth(g, m, v, 0x5E5E5E); g.put(g.line([(8.0, 8.4), (8.0, 10.7)]), 0x5E5E5E); g.put(g.line([(8.25, 8.4), (8.25, 10.7)]), 0x9A9A9A) if big else None
    shade = .64 - .08 * (t.x - 8) / 4
    ribbed(t, t.box(2.0 + (.75 if big else .5), 2.0 + (.75 if big else .5), 14.0 - (.75 if big else .5), 4.15), shade + .08, 2 if big else 1)
    for a, b in (((1.8, 12.2), (6.3, 13.3)), ((9.7, 12.2), (14.2, 13.3))): ribbed(t, t.box(a[0], a[1], b[0], b[1]) & m & ~g.rim(m, 3 if big else 1), shade, 2 if big else 1)
    wave = 7.0 + .55 * np.abs(((t.x - 2.6) / 3.0) % 2 - 1) * 2 - .55; zig = t.poly([(1.9, 6.0), (14.1, 6.0), (14.1, 8.2), (1.9, 8.2)]) & (np.abs(t.y - wave) < (.42 if big else .5)) & ~g.rim(m, 3 if big else 1)
    t.tone(zig, CREAM, shade + .1 - .12 * (t.y > wave)); t.put(zig & ~t.move(zig, 0, -1), CREAM[2]) if big else None
    for pts in ([(8.0, 3.5), (7.5, 4.6), (7.35, 6.0)], [(8.1, 3.5), (8.9, 4.4), (9.3, 5.3)]):   # the drawstring and its ends
        c = t.stroke(pts, .5 if big else .55)[0]; t.put(t.grow(c) & ~c, 0x8E8676) if big else None; t.put(c, 0xF8F2E2); t.put(c & t.move(c, -1, 0) & ~t.move(c, 1, 0), 0xDCD2BC) if big else None
        e = t.oval(*pts[-1], .32 if big else .4); t.put(e, 0xBCB29C)
    k = t.oval(8.0, 3.45, .55 if big else .6); t.put(k, 0xFFFCF4); t.put(t.rim(k, 1) & (t.y > 3.45), 0xBCB29C) if big else None


def swimsuit(g, t):
    s = g.s; big = s == 4
    m = g.poly([(4.0, 1.0, 0), (6.9, 1.0, 0), (7.0, 2.7), (8.0, 3.5), (9.0, 2.7), (9.1, 1.0, 0), (12.0, 1.0, 0), (12.05, 4.2), (11.8, 6.3), (11.05, 7.2), (11.0, 8.9), (11.9, 10.4), (13.0, 11.2),
                (13.0, 14.95, 0), (9.05, 14.95, 0), (8.7, 13.5), (8.0, 13.2), (7.3, 13.5), (6.95, 14.95, 0), (3.0, 14.95, 0), (3.0, 11.2), (4.1, 10.4), (5.0, 8.9), (4.95, 7.2), (4.2, 6.3), (3.95, 4.2)], True)
    straps = m & (g.y < 3.4) & ((g.x < 7.05) | (g.x > 8.95))
    v = .84 + .42 * g.round(m, 1.7) - .08 * (g.x - 8) / 3.5 + crease(g, [(5.6, 6.6), (6.6, 7.6), (7.4, 8.0)], .8, .14) + crease(g, [(10.4, 6.6), (9.4, 7.6), (8.6, 8.0)], .8, .14)
    cloth(g, m, v, 0x5E5E5E); g.put(straps & (g.x > 5.5) & (g.x < 6.2) & ~g.rim(m, 3 if big else 1), 0xBEBEBE) if big else None
    g.put(g.line([(8.0, 13.2), (8.0, 14.4)]), 0x5E5E5E)
    inner = m & ~g.rim(m, 3 if big else 1)
    for y in (5.5, 7.5, 9.5, 11.5):   # four stripes that keep their colour, bent a little round the body
        band = inner & (np.abs(t.y - y - .18 * np.cos((t.x - 8) / 4.5 * math.pi / 2) + .1) < (.5 if big else .5))
        t.tone(band, CREAM, .66 - .12 * (t.x - 8) / 3.5 + .5 * g.round(m, 1.7) + (.08 if big else 0) * ((t.py % 2) == 0)); t.put(band & ~t.move(band, 0, -1), CREAM[2]) if big else None


# ---- from the sky and the fire -----------------------------------------------------------------------------------

def ash(s):
    """A soft heap of ash with flakes on it and bits of coal in it."""
    art = Art(s); big = s == 4; cols = (0x928C88, 0xB3ADA8, 0x78726F, 0x5F5A58, 0x3E3A39); m = split(art, 'ash', all=cols)['all']
    v = .25 + .6 * level(art, 'ash', cols, .8) + .45 * art.round(m, 2.6) + .06 * art.noise(.5, 3) + .07 * art.grain(4, .45); paint(art, m, cols, v, 0x2E2A2A, 0xD8D2CC)
    rng = random.Random(5)
    for i in range(26 if big else 10):
        x, y = rng.uniform(3, 13), rng.uniform(5, 13.5)
        if not m[int(y * s), int(x * s)] or art.deep(m)[int(y * s), int(x * s)] < .5: continue
        if i % 3 == 0: dot(art, x, y, 0x2A2626); dot(art, x + 1 / s, y, 0x46403E) if big else None
        else: dot(art, x, y, 0xE4E0DA); dot(art, x + 1 / s, y + 1 / s, 0x8A8480) if big else None
    line = art.rim(m, 2 if big else 1); low = art.y > 9.2; art.put(line & low, 0x3E3A39); art.put(line & ~low, 0x6A6462)
    return art


def meteoric_iron(s):
    """A lump of iron from the sky: pitted where it burned, with the criss-cross grain of star iron on its polished face."""
    art = Art(s); big = s == 4; cols = (0x252A38, 0x9FB0C6, 0xDCE9F5, 0x6E7C92, 0x4A5468); m = split(art, 'meteoric_iron', all=cols)['all']
    n, o, which = cells(art, 18, 9); lump = ndimage.gaussian_filter(np.sqrt(np.clip((o - n) / 1.4, 0, 1)), .3 * s)
    v = .2 + .65 * level(art, 'meteoric_iron', cols, .7) + .4 * art.round(m, 2.4) + .25 * art.relief(lump * 1.2) + .03 * art.grain(3, .3); paint(art, m, cols, v, 0x1A1E2A, 0xF4FAFF)
    face = m & art.oval(6.4, 6.4, 3.0, 2.2, -.6) & (art.deep(m) > .6)
    if big:
        for turn in (0, math.pi / 3, -math.pi / 3):   # the grain of iron that cooled for a million years
            q = (art.x * math.cos(turn) + art.y * math.sin(turn)) * 1.9 + 3 * art.noise(2, 4) * .2; art.put(face & (np.abs(q % 1 - .5) < .09), 0xB8C8DA)
        art.put(face & ~art.move(face, -1, -1), 0xF4FAFF)
    else: art.put(face & ((art.px + art.py) % 3 == 0), 0xB8C8DA)
    for x, y, r in ((10.6, 9.4, .55), (8.6, 11.3, .45), (11.4, 6.6, .4), (6.0, 10.6, .35), (9.4, 8.2, .3)):   # pits
        pit = art.oval(x, y, r, r * .8) & m; art.put(pit, 0x3A4254); art.put(pit & ~art.move(pit, -1, -1), 0x8E9EB4) if big else None
    edge(art, m, 0x252A38, 0x3A4254)
    return art


def ember_stone(s):
    """A dark stone that holds a fire: it glows from the middle and through its cracks."""
    art = Art(s); big = s == 4; shell, core = (0x1A171D, 0x38323C, 0x57505A), (0x7A4A3C, 0xC4401A, 0xF58A28, 0xFFC85A, 0xFFF6C8)
    m = split(art, 'ember_stone', all=shell + core)['all']; heat = level(art, 'ember_stone', core + shell, .9)
    n, o, which = cells(art, 22, 7); rock = .15 * art.relief(ndimage.gaussian_filter(np.sqrt(np.clip((o - n) / 1.2, 0, 1)), .25 * s))
    paint(art, m, shell, .45 + .45 * art.round(m, 2.2) + rock + .05 * art.grain(2, .3), 0x100E12, 0x6E6672)
    glow = m & (heat > .35); r = np.hypot(art.x - 7.9, art.y - 7.9)
    art.tone(glow, ramp((0x5A2A20, 0x7A4A3C, 0xC4401A, 0xF58A28, 0xFFC85A, 0xFFF6C8), 10), np.clip(1.05 - r / 3.4, 0, 1) + .06 * art.noise(.5, 6))
    rng = random.Random(3)
    for i in range(6):   # cracks the fire shows through
        a = i * math.tau / 6 + rng.uniform(-.3, .3); pts = [(7.9 + 2.0 * math.cos(a), 7.9 + 2.0 * math.sin(a))]
        for k in range(3): a += rng.uniform(-.5, .5); pts.append((pts[-1][0] + 1.1 * math.cos(a), pts[-1][1] + 1.1 * math.sin(a)))
        c = art.line(pts) & m & (art.deep(m) > (.8 if big else .9)); art.put(art.move(c, 1, 1) & m & ~c & ~glow, 0x0E0C10); art.put(c, 0xC4401A); art.put(c & (np.hypot(art.x - 7.9, art.y - 7.9) < 3.6), 0xF58A28)
    edge(art, m, 0x1A171D, 0x2A2630)
    return art


def star_shard(s):
    """A splinter of a fallen star: flat facets, bright edges between them and a twinkle on the tip."""
    art = Art(s); big = s == 4; cols = (0x3B3E86, 0x6A78D6, 0x94AAF2, 0xC8DCFF, 0xFFFFFF); m = split(art, 'star_shard', all=cols)['all']
    n, o, which = cells(art, 30, 14, 1.4); lit = level(art, 'star_shard', cols, .6)
    flat = ndimage.mean(lit, which, np.arange(30))[which] + np.random.default_rng(15).uniform(-.18, .18, 30)[which]
    paint(art, m, cols, .1 + .9 * flat + .2 * art.round(m, 1.4)); art.put(m & ((o - n) < (.13 if big else .2)) & (flat > .45), 0xE4EEFF); art.put(m & ((o - n) < (.13 if big else .2)) & (flat <= .45), 0x5C68C4)
    edge(art, m, 0x3B3E86, 0x5560B8)
    if big: stamp(art, ["...w...", "...w...", "..wcw..", "wwcwcww", "..wcw..", "...w...", "...w..."], 10.4, 2.9, dict(w=0xFFFFFF, c=0xC8DCFF))
    else: stamp(art, [".w.", "www", ".w."], 10.4, 2.9, dict(w=0xFFFFFF))
    return art


def star_lantern(s):
    """A lantern of dark metal with a star caught inside; it glows through the open sides."""
    art = Art(s); big = s == 4; metal = ramp((0x2A2440, 0x4A3F6E, 0x6E5F9C, 0x8E7EC0, 0xA493D8, 0xC8BCF0), 8); line = 1 / s
    loop = art.oval(8, 2.35, 1.5) & ~art.oval(8, 2.35, .75); art.tone(loop, metal, .55 - .3 * (art.x - 8) - .2 * (art.y - 2.35)); art.put(art.rim(loop, 1) & (art.y > 2.35), 0x2A2440)
    cap = art.poly([(4.6, 5.1), (5.2, 3.95), (10.8, 3.95), (11.4, 5.1)]); art.tone(cap, metal, .8 - .3 * (art.x - 8) / 3 - .35 * (art.y - 4.0)); edge(art, cap, 0x2A2440, 0x4A3F6E)
    star = art.oval(8, 9.6, 2.9); a = np.arctan2(art.y - 9.6, art.x - 8) + math.pi / 2; r = np.hypot(art.x - 8, art.y - 9.6); arms = r < 2.55 * (.42 + .58 * np.cos(a * 5 / 2)**8)
    arms = r < 2.7 * (.36 + .64 * np.abs(np.cos(a * 5 / 2))**3)
    halo = (r < 3.7) & (r > 1.2) & ~art.grow(arms, 1); art.put(halo & ((art.px + 2 * art.py) % (4 if big else 3) == 0), 0x7E93E6)
    art.put(art.grow(arms, 1) & ~arms, 0x7E93E6); art.put(arms, 0xFFFFFF); art.put(arms & (art.x > 8.1) & (art.y > 9.5), 0xCFE2FF)
    for x0 in (3.0, 12.0):   # posts
        post = art.box(x0, 5.0, x0 + 1.0, 15.0); art.tone(post, metal, .62 - .4 * (art.x - x0 - .5)); art.put(art.rim(post, 1), 0x2A2440)
    for y0, y1 in ((5.0, 6.0), (14.0, 15.0)):
        bar = art.box(3.0, y0, 13.0, y1); art.tone(bar, metal, .55 - .25 * (art.y - y0) - .1 * (art.x - 8) / 5); art.put(art.rim(bar, 1), 0x2A2440)
        for x in (3.5, 12.5): dot(art, x, (y0 + y1) / 2, 0xC8BCF0) if big else None
    art.put(art.box(4.0, 15.0, 12.0, 16.0), 0x2A2440); art.put(art.box(4.0, 15.0, 12.0, 15.0 + line), 0x4A3F6E) if big else None
    for x in (4.3, 11.5):   # the open sides catch a little starlight
        art.put(art.box(x, 6.4, x + line, 13.6) & ~art.a, 0xA493D8) if big else None
    return art


def bottled_lightning(s):
    """A clear round flask with a ball of lightning that throws sparks at the glass."""
    art = Art(s); big = s == 4; cx, cy = 7.95, 9.15
    globe = art.oval(cx, cy, 5.55, 5.35); neck = art.box(6.6, 2.0, 9.4, 4.4); glass = (art.rim(globe, 2 if big else 1) | art.rim(neck, 2 if big else 1)) & ~(neck & globe & (art.y > 4.6))
    glass = (art.rim(globe, 2 if big else 1) & ~neck) | (art.rim(neck, 2 if big else 1) & ~art.oval(cx, cy, 5.55 - 2 / s, 5.35 - 2 / s))
    side = (art.x - cx) * LIGHT[0] + (art.y - cy) * LIGHT[1]
    art.put(glass, 0xC9D6E2); art.put(glass & (side > 2.5), 0xFFFFFF); art.put(glass & (side < -2.5), 0x98A8BC)
    if big: art.put(art.oval(cx, cy, 4.6, 4.4) & ~art.oval(cx + .25, cy + .25, 4.6, 4.4) & (side > 1.5), 0xFFFFFF)
    rng = random.Random(8)
    for i in range(7):   # bolts: a jagged line that forks
        a = i * math.tau / 7 + rng.uniform(-.25, .25); pts = [(cx, cy - .4)]; far = rng.uniform(3.2, 4.6)
        while math.hypot(pts[-1][0] - cx, pts[-1][1] - cy + .4) < far: a += rng.uniform(-.6, .6); pts.append((pts[-1][0] + .75 * math.cos(a), pts[-1][1] + .75 * math.sin(a)))
        bolt = art.line(pts) & art.oval(cx, cy, 5.1, 4.9); art.put(art.grow(bolt) & ~bolt & ~art.a, 0x6C7CF4) if big else None; art.put(bolt, 0xB8C6FF)
        if big and i % 2: k = len(pts) // 2; b = art.line([pts[k], (pts[k][0] + .8 * math.cos(a + .9), pts[k][1] + .8 * math.sin(a + .9))]) & art.oval(cx, cy, 5.1, 4.9); art.put(b, 0x6C7CF4)
    r = np.hypot(art.x - cx, art.y - cy + .4); art.put(r < 1.9, 0x6C7CF4); art.put(r < 1.4, 0xB8C6FF); art.put(r < .85, 0xFFFFFF)
    cork(art, 5.9, .1, 10.1, 2.2, 23)
    return art


# ---- cooked in the woods -----------------------------------------------------------------------------------------

def forest_soup(s):
    """A wooden bowl of soup with mushrooms, carrot, potato and herbs in it."""
    art = Art(s); big = s == 4; broth = (0xC89048, 0xE0B070, 0xB07038)
    p = split(art, 'forest_soup', soup=((0xC89048, 0xE0B070, 0xE88828, 0xB07038, 0xF0DCB0, 0x7E4A22, 0x5E9A3E), (0, 8)), bowl=((0x9C7244, 0x7A5630), (8, 16)))
    wood = ramp((0x4A3018, 0x6A4828, 0x7A5630, 0x9C7244, 0xB48A58, 0xCCA472), 9); m = p['bowl']; grain = np.sin((art.y + .25 * (art.x - 8)**2 / 3) * (5.5 if big else 3.2) + 2 * art.noise(1.2, 3, .3))
    art.tone(m, wood, .62 - .22 * (art.x - 8) / 6 + .35 * art.round(m, 1.8) + .08 * grain - .25 * np.clip(art.y - 13.4, 0, 1)); edge(art, m, 0x3A2818, 0x5A3E24)
    m = p['soup']; art.tone(m, ramp((0x8A5428, 0xB07038, 0xC89048, 0xD8A460, 0xE6BC7C), 7), .55 - .2 * (art.x - 8) / 6 - .1 * (art.y - 5.8) + .08 * art.noise(.7, 5))
    rim = m & ~art.move(m, 0, 2 if big else 1) | art.rim(m, 1); art.put(rim, 0x9C7244); art.put(rim & (art.y > 6.5), 0xB48A58)
    for x, y, turn in ((4.6, 6.2, .3), (11.4, 6.9, -.4), (7.4, 4.6, .1)):   # slices of mushroom
        c = art.oval(x, y, 1.15, .62, turn) & ~art.oval(x, y + .55, 1.05, .45, turn) & m; art.put(c, 0x7E4A22); art.put(c & (art.y < y - .2) & (art.x < x), 0xA06A38)
        st = art.box(x - .35, y - .05, x + .35, y + .7) & m; art.put(st, 0xF0DCB0); art.put(st & (art.x > x + .1), 0xD4BC8C) if big else None
    for x, y in ((9.3, 4.9), (10.4, 5.6), (5.6, 4.8)):   # carrot
        c = art.box(x - .45, y - .4, x + .45, y + .4, .15) & m; art.put(c, 0xE88828); art.put(c & ~art.move(c, 1, 1), 0xF8B060)
    for x, y in ((11.6, 4.9), (9.4, 7.1), (3.6, 4.9)):   # potato
        c = art.box(x - .5, y - .4, x + .5, y + .4, .2) & m; art.put(c, 0xF0DCB0); art.put(c & art.move(c, -1, -1) & ~art.move(c, 1, 1), 0xCDB080)
    for x, y in ((7.0, 6.6), (6.0, 5.4), (12.5, 5.7), (8.6, 6.0), (10.4, 7.4)):   # herbs
        h = art.oval(x, y, .38, .22, .6) & m; art.put(h, 0x5E9A3E); art.put(h & ~art.move(h, 1, 0), 0x8ACC5C) if big else None
    for x, y in ((5.2, 5.4), (8.2, 5.3)): dot(art, x, y, 0xFFF4D8)
    return art


def skewer(s, name, c):
    """Three mushrooms on a stick, fresh or roasted."""
    art = Art(s); big = s == 4; fried = name.startswith('fried')
    stick = art.stroke([(.3, 15.7), (15.7, .3)], .9 if big else 1.0)[0]; side = art.stroke([(.3, 15.7), (15.7, .3)], .9 if big else 1.0)[2]
    art.tone(stick, ramp((0x4A3420, 0x6A4A2E, 0x8A6240, 0xA88058), 5), .55 + .3 * side); art.put(art.rim(stick, 1) & (side < 0), 0x4A3420)
    p = split(art, name, brown=(c['d'], c['e'], c['f']), orange=(c['h'], c['j']), pale=(c['g'], c['i']))
    for part, cols, dark, light in (('brown', (c['d'], c['e'], c['f']), mix(c['f'], 0, .3), mix(c['d'], 0xFFFFFF, .3)), ('orange', (c['h'], c['j']), mix(c['j'], 0, .25), mix(c['h'], 0xFFFFFF, .35)),
                                    ('pale', (c['g'], c['i']), mix(c['i'], 0, .2), mix(c['g'], 0xFFFFFF, .4))):
        m = p[part]; v = .15 + .8 * level(art, name, cols, .5) + .45 * art.round(m, 1.0); paint(art, m, cols, v, dark, light)
        if part == 'pale' and big: art.put(m & (np.sin((art.x + art.y) * 4.4) > .7) & (art.deep(m) > .35), mix(c['i'], 0, .12))
        if fried and part != 'pale':   # marks of the grill and a shine of butter
            art.put(m & (np.abs(((art.x - art.y) / 2.6) % 1 - .5) < (.07 if big else .1)) & (art.deep(m) > .5), mix(c['f'], 0, .2))
            art.put(m & (art.round(m, 1.0) > .3) & (art.deep(m) > .5) & ((art.px + 2 * art.py) % 5 == 0), mix(light, 0xFFFFFF, .4)) if big else None
        elif part != 'pale' and big: art.put(m & (art.round(m, 1.0) > .33) & (art.deep(m) > .45), light)
    whole = p['brown'] | p['orange'] | p['pale']
    labels, count = ndimage.label(whole)
    for k in range(1, count + 1): edge(art, labels == k, c['c'], mix(c['c'], c['e'], .5))
    return art


SKEWERS = dict(mushroom_skewer=dict(c=0x3A2A1E, d=0xC48A48, e=0xA5682E, f=0x8A5222, g=0xE8D8B4, h=0xF2B02C, i=0xC8B088, j=0xDD9218),
               fried_mushroom_skewer=dict(c=0x2E1A10, d=0xB87434, e=0x7E4418, f=0x5E2E10, g=0xD8A860, h=0xD88820, i=0xA87838, j=0xB06A14))


def sap_tap(s):
    """A wooden spout in the bark with a bucket hanging from it on a wire, and a drop of sap on its way down."""
    art = Art(s); big = s == 4; wood = ramp((0x5E4022, 0x7C5A34, 0x9C7240, 0xBE9054, 0xD6AC70, 0xEAC890), 9); line = 1 / s
    for a, b in (((3.3, 7.3), (6.2, 4.7)), ((11.7, 7.3), (9.2, 4.7))):
        w = art.line([a, b], 2 if big else 1); art.put(w, 0x7C8288); art.put(w & art.move(w, 1, 0) & ~art.move(w, -1, 0), 0xB4BAC0) if big else None
    spout = art.poly([(6.0, 2.6), (9.6, 2.05), (10.0, 1.0), (14.0, 1.0), (14.0, 4.0), (11.0, 4.0), (10.3, 5.0), (6.0, 5.0)])
    art.tone(spout, wood, .62 - .45 * (art.y - 2.5) / 2.5 + .1 * np.sin(art.y * (7 if big else 4) + art.x * .4) + .2 * (art.y < 2.0)); edge(art, spout, 0x4A321C, 0x6A4A2A)
    art.put(art.oval(6.75, 3.8, .55, .65) & spout, 0x4A321C) if big else dot(art, 6.5, 3.5, 0x4A321C)
    drop = art.poly([(8.3, 4.9), (8.85, 6.0), (8.75, 6.6), (8.3, 6.9), (7.85, 6.6), (7.75, 6.0)], True); art.put(drop, 0xBFE0EE); art.put(drop & ~art.move(drop, -1, -1), 0x8EB4C6); art.put(drop & art.oval(8.1, 6.1, .22, .3), 0xF6FCF8)
    pail = art.poly([(2.3, 7.0), (13.7, 7.0), (12.9, 15.0), (3.1, 15.0)]); u = (art.x - 8) / (5.7 - .1 * (art.y - 7)); stave = np.floor((u + 1) * (4 if big else 3))
    v = .58 - .32 * u - .4 * np.clip(np.abs(u) - .7, 0, 1) + .1 * np.where(stave % 2 == 0, 1, -1) + .06 * np.sin(art.y * 6 + stave * 2) * big; art.tone(pail, wood, v)
    art.put(pail & (np.abs(((u + 1) * (4 if big else 3)) % 1) < (.09 if big else .15)) & (art.y > 8.2), 0x7A5630)
    mouth = art.oval(8, 7.9, 5.45, .85) & pail; art.tone(mouth, ramp((0x3E2A16, 0x5E4022, 0x7A5630), 3), .2 + .4 * (art.y - 7.4)); art.put(mouth & ~art.move(mouth, 0, -1), 0x9C7240)
    for y in (9.15, 12.15):   # iron hoops with rivets
        hoop = pail & art.box(0, y, 16, y + .85); art.tone(hoop, ramp((0x4A5056, 0x5C6268, 0x8E949A, 0xB4BAC0, 0xD4D8DC), 6), .55 - .35 * u + .25 * (art.y < y + .3))
        for x in (4.4, 8.0, 11.6): dot(art, x, y + .4, 0xD4D8DC) if big else None
    edge(art, pail, 0x4A321C, 0x6A4A2A)
    return art


def rubber_patch(s):
    """A square of dark rubber with a stitched edge and a thicker middle."""
    art = Art(s); big = s == 4; rub = ramp((0x241C20, 0x3C3138, 0x4A3D44, 0x5A4B52, 0x6A5A60, 0x8A7A80, 0x9C8C92), 9)
    m = art.box(2.0, 2.0, 14.0, 15.0, 1.3); art.tone(m, rub, .55 + .45 * art.round(m, 1.0) - .05 * (art.x - 8) / 6 + .03 * art.grain(3, .5) + .03 * art.noise(.4, 4))
    mid = art.box(5.0, 5.6, 10.6, 11.4, .5); art.tone(mid, rub, .38 + .4 * art.round(mid, .7) + .03 * art.grain(5, .5)); art.put(art.rim(mid, 1) & (art.x + art.y < 16.5), 0x8A7A80); art.put(art.rim(mid, 1) & (art.x + art.y >= 16.5), 0x241C20)
    path = art.box(3.4, 3.4, 12.6, 13.6, .6) & ~art.box(3.4 + (2 if big else 1) * line_(s), 3.4 + (2 if big else 1) * line_(s), 12.6 - (2 if big else 1) * line_(s), 13.6 - (2 if big else 1) * line_(s), .4)
    run = np.where(np.abs(art.x - 8) > np.abs(art.y - 8.5) * 9.2 / 10.2, art.y, art.x); stitch = path & ((run * (1.0 if big else 1.0)) % 1.5 < .9)
    art.put(art.move(stitch, 1, 1) & ~stitch & m, 0x241C20) if big else None; art.put(stitch, 0xD8C8A8); art.put(stitch & ~art.move(stitch, -1, 0), 0xF0E4C8) if big else None
    edge(art, m, 0x241C20, 0x3C3138)
    return art


def line_(s):
    return 1 / s


# ---- everything --------------------------------------------------------------------------------------------------

def draw():
    for thing in (birch_bolete, porcini, russula, death_cap, chanterelle, blackberries, raspberries, blueberries, wild_strawberries):
        both('item/' + thing.__name__, thing)
    for name in SAPS: both('item/' + name, sap, name)
    for kind in HONEY: both(f'item/{kind}_honey', honey, kind)
    for thing in (ash, meteoric_iron, ember_stone, star_shard, star_lantern, bottled_lightning, forest_soup, sap_tap, rubber_patch): both('item/' + thing.__name__, thing)
    for name, colors in SKEWERS.items(): both('item/' + name, skewer, name, colors)
    for thing in (hammock, swim_trunks, swimsuit): layered(thing.__name__, thing)
    for design in ('swim_ring', 'watermelon_swim_ring', 'doughnut_swim_ring', 'orange_swim_ring', 'starfish_swim_ring'): both('item/' + design, swim_ring, design)


if __name__ == '__main__':
    draw()
