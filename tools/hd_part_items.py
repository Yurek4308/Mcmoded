"""The 32x and 64x pictures of the things that came with 1.8: mushrooms and berries of the woods, birch sap, kinds of honey, swim rings and swimwear, the hammock and what falls from the sky.

Drawn like hd_items: places in units of the 16x texture, light from the top left. Outlines that are hard to put in numbers are taken from the 16x picture itself and drawn smooth,
and so is the way its light falls, so that all three sizes stay the same thing."""
import math
import random

import numpy as np
from scipy import ndimage

from hd_common import read, sheet
from hd_items import LIGHT, Art, both, cork, keep, mix, ramp, rgb, shine, stamp, vessel, weave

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
    cap, under, stem = (0xD2D8A2, 0xB2BC78, 0x98A45E), ((0xF6F6EA, 0xDCDCCA), (5, 7)), (0xF4F4E4, 0xFFFFFF, 0xDEE0C6, 0xCED0BA, 0xDCDCCA)
    def look(art, part, m, v, u):
        big = art.s == 4
        if part == 'stem':
            u = np.clip((art.x - 7.5) / 2.1, -1, 1); paint(art, m, stem[:4], .62 - .3 * u - .4 * np.clip(np.abs(u) - .6, 0, 1) + .04 * art.noise(.4, 4, 3), 0xAAAC92, 0xFFFFFF)
            skirt = m & (art.y > 7.75) & (art.y < 10.0) & (np.abs(art.x - 7.3) < 4.0)
            pleat = np.sin((art.x - 7.3) * (4.2 if big else 2.6)) * (art.y - 7.8) / 2.2
            art.tone(skirt, ramp((0xB4B69C, 0xD6D8C2, 0xECECDC, 0xFAFAF0, 0xFFFFFF), 7), .66 - .22 * (art.x - 7.3) / 3.5 + .22 * pleat - .25 * np.clip(art.y - 9.3, 0, 1))
            art.put(art.move(skirt, 0, 1) & ~skirt & m, 0xA4A68C); art.put(skirt & ~art.move(skirt, 0, -1) & (art.y < 8.5) & (np.abs(art.x - 7.4) > 2.1), 0x9C9E86) if big else None
            cup = m & (art.y > 11.85); lip = .25 * np.abs(np.sin(art.x * (3.4 if big else 2))) * big
            art.tone(cup, ramp((0x9A9C82, 0xBEC0A6, 0xDCDEC8, 0xF2F2E4), 6), .64 - .32 * (art.x - 7.4) / 3.5 + .08 * art.noise(.45, 8) - .3 * np.clip(art.y - 14.2, 0, 1) + .25 * (art.y < 12.6 + lip))
            art.put(cup & (np.abs(art.y - 12.55 - lip) < (.13 if big else .25)) & (np.abs(art.x - 7.5) > 1.6) & ~art.rim(m, 2), 0x8C8E74)
        elif part == 'under':
            gills(art, m, under[0], v, 7.6, 6.0, 9 if big else 5, 0xCBCBB6)
        else:
            a = np.arctan2(art.y - 7.5, art.x - 7.2); fib = np.sin(a * (34 if big else 18) + 2 * art.noise(.8, 9)) > .6
            v = v - .45 * np.clip(art.y - 5.6, 0, 1) + .25 * np.clip(1 - art.deep(m) / 1.2, 0, 1) * (art.y > 4) * (art.y < 6)
            paint(art, m, cap, v, 0x748040, 0xEEF2CE); art.put(m & fib & (art.y < 5.4) & (art.deep(m) > .5), 0x9AA664) if big else None
    return mushroom(s, 'death_cap', cap, under, stem, look)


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


# ---- everything --------------------------------------------------------------------------------------------------

def draw():
    for thing in (birch_bolete, porcini, russula, death_cap, chanterelle, blackberries, raspberries, blueberries, wild_strawberries):
        both('item/' + thing.__name__, thing)


if __name__ == '__main__':
    draw()
