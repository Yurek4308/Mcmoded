"""The 32x and 64x pictures of the things that came with 1.9: skates, the thermos, the sleeping bag, the weather vane, ice cream, iced compote, perch and burbot,
snow bricks, hot spring stone, glaze, apples on the tree and on the ground.

Drawn like hd_items: places in units of the 16x texture, light from the top left, s the pixels of one unit (2 or 4). The shapes follow the 16x pictures,
so that the three sizes stay the same thing, and the bigger ones get what does not fit in sixteen dots: laces and stitches, scales, waffle, seeds and frost."""
import math
import random

import numpy as np
from scipy import ndimage

from hd_common import read, save, sheet
from hd_items import LIGHT, Art, both, cube, keep, mix, ramp, rgb, stamp
from hd_part_items import across, ball, dot, edge

WANTED = ('item/skates', 'item/thermos', 'item/sleeping_bag', 'item/weather_vane', 'item/ice_cream', 'item/iced_compote',
          'item/perch', 'item/cooked_perch', 'item/burbot', 'item/cooked_burbot',
          'block/snow_bricks', 'block/hot_spring_stone', 'block/glaze', 'block/sleeping_bag', 'block/sleeping_bag_pillow', 'block/weather_vane',
          *(f'block/hanging_apple_{i}' for i in range(4)), *(f'block/fallen_apple_{i}' for i in range(3)))


def big(art):
    return art.s == 4


def dashes(art, pts, color, every=.5, width=None, shadow=None):
    """Stitches along a line: short dashes with gaps, each with a dark pixel under it in the big picture."""
    m, along, side = art.stroke(pts, width or (1.5 / art.s), smooth=len(pts) > 2)
    total = sum(math.hypot(b[0] - a[0], b[1] - a[1]) for a, b in zip(pts, pts[1:]))
    on = m & ((along * total / every) % 1 < .55)
    if shadow is not None and big(art): art.put(art.move(on, 1, 1) & ~on & art.a, shadow)
    art.put(on, color)
    return on


def rivet(art, x, y, dark, light, r=.28):
    m = art.oval(x, y, r); art.put(m, dark); art.put(m & art.oval(x - r * .3, y - r * .3, r * .55), light)


# ---- skates ------------------------------------------------------------------------------------------------------

def skates(s):
    art = Art(s); line = 1 / s
    leather = ramp((0x3E1E0C, 0x5A2E16, 0x7A4220, 0x955430, 0xB06A3C, 0xC8844E, 0xE0A470), 11)
    steel = ramp((0x4E5862, 0x6E7983, 0x9AA6B2, 0xC4CED6, 0xE6EDF2, 0xFFFFFF), 9)
    # the blade, curling up at the toe, and the two posts that hold it
    blade, along, side = art.stroke([(.7, 14.85), (7.5, 14.95), (13.2, 14.85), (14.9, 14.25), (15.45, 13.2)], 1.25, .8)
    art.tone(blade, steel, .55 - .42 * side + .06 * np.sin(along * 40)); art.put(art.rim(blade, 1) & (side > -.2 if not big(art) else True), 0x3A424A)
    if big(art):
        art.put(blade & (side < -.25) & (side > -.7) & (along > .05) & (along < .8), 0xFFFFFF)
        for x in (3.0, 6.6, 10.4): art.put(blade & art.box(x, 14.75, x + .9, 15.0), 0xF4FAFF)
    for x0 in (3.3, 11.1):
        post = art.poly([(x0, 12.9), (x0 + 2.4, 12.9), (x0 + 1.9, 14.5), (x0 + .5, 14.5)])
        art.tone(post, steel, .5 - .3 * (art.x - x0 - 1.2) / 1.2); art.put(art.rim(post, 1), 0x3A424A)
        if big(art): rivet(art, x0 + 1.2, 13.55, 0x4E5862, 0xE6EDF2, .25)
    # the sole and its heel
    sole = art.box(2.1, 11.95, 15.75, 13.05, .3); art.tone(sole, ramp((0x14100E, 0x241C18, 0x3A2E28, 0x54463E), 5), .55 - .5 * (art.y - 12.5))
    heel = art.box(2.1, 11.95, 6.2, 13.25, .2); art.tone(heel, ramp((0x14100E, 0x241C18, 0x3A2E28, 0x54463E), 5), .5 - .5 * (art.y - 12.5) - .1 * (art.x - 4) / 2)
    # the boot: a tall shaft and a foot
    boot = art.poly([(2.15, 1.3, 0), (9.75, 1.3, 0), (9.9, 7.4), (11.0, 8.8), (13.6, 9.6), (15.3, 10.5), (15.75, 11.4), (15.75, 12.05, 0), (2.15, 12.05, 0)], True)
    u = across(art, boot); d = art.deep(boot)
    v = .52 - .30 * u + .40 * art.round(boot, 1.6) + .05 * art.noise(.35, 3) + (.05 * art.grain(4, .5) if big(art) else 0) - .22 * np.clip(art.y - 10.8, 0, 1)
    art.tone(boot, leather, v)
    # a toe cap and a heel piece, sewn on
    cap = boot & (np.hypot((art.x - 16.2) / 4.6, (art.y - 12.4) / 3.0) < 1)
    art.tone(cap, leather, v + .10)
    seam = dashes(art, [(11.2, 9.2), (12.0, 10.8), (12.3, 12.0)], 0xE8C890, .55, shadow=0x3E1E0C) if big(art) else None
    art.put(boot & art.grow(cap, 1) & ~cap, leather[2])
    back = boot & (art.x < 2.15 + 2.6 * np.clip((art.y - 8.0) / 4, 0, 1)) & (art.y > 8.0)
    art.tone(back, leather, v - .12); art.put(boot & art.grow(back, 1) & ~back & (art.y > 8), leather[2])
    if big(art):
        dashes(art, [(2.6, 8.4), (3.9, 10.2), (4.9, 11.8)], 0xE8C890, .55, shadow=0x3E1E0C)
        dashes(art, [(2.7, 2.8), (2.7, 11.4)], 0xD8B07A, .6)
    # the tongue and the laces, crossed through hooks
    tongue = boot & (art.x > 7.3) & (art.x < 9.75) & (art.y > 2.0) & (art.y < 9.0 - .6 * (art.x - 7.3))
    art.tone(tongue, leather, (.62 if big(art) else .38) - .2 * (art.x - 8.5) + .2 * art.round(tongue, .6))
    for i, y in enumerate(np.arange(2.7, 8.6, 1.0 if big(art) else 1.0)):
        a, b = (7.55, y), (9.55, y + .85)
        for p, q in ((a, b), ((9.55, y), (7.55, y + .85))):
            m = (art.stroke([p, q], .42)[0] if big(art) else art.line([p, q])) & tongue
            art.put(m, 0xF2E8D0 if big(art) else 0xE8DCC0); art.put(m & art.move(m, -1, -1) & ~art.move(m, 1, 1), 0xB8A888) if big(art) else None
        if big(art): rivet(art, 7.35, y + .1, 0x2E2A26, 0xCFD6DC, .2); rivet(art, 9.8, y + .1, 0x2E2A26, 0xCFD6DC, .2)
    # the woollen cuff, fluffy at the top
    top = art.box(2.0, .9, 9.95, 2.45, .3) | (art.x > 2.1) & (art.x < 9.8) & (art.y < 1.25 + .35 * np.abs(np.sin(art.x * 2.3))) & (art.y > .45)
    wool = ramp((0x9C8C74, 0xC4B49A, 0xDED2BC, 0xF2EBDD, 0xFFFDF6), 7)
    art.tone(top, wool, .6 - .35 * (art.y - 1.2) - .15 * (art.x - 6) / 4 + .18 * art.noise(.25, 7) + (.12 * art.grain(8, .4) if big(art) else 0))
    art.border(top | boot, 0x2B1810, None, 0x4A2614)
    art.border(top, 0x5A4A3A, 1)
    return art


# ---- thermos -----------------------------------------------------------------------------------------------------

def thermos(s):
    art = Art(s); line = 1 / s
    steel = ramp((0x3E474E, 0x5A646C, 0x8C969E, 0xB4BEC6, 0xD8E0E6, 0xFFFFFF), 10)
    enamel = ramp((0x1E3E24, 0x2C5A34, 0x387244, 0x4E9458, 0x6AAE6C, 0x8CC48A, 0xC0E4B8), 11)
    cream = ramp((0x9C8C66, 0xC8B88E, 0xE6D8B0, 0xF6ECD0, 0xFFF8E8), 7)
    def cylinder(m, tones, lift=0, x0=4.5, x1=11.5):
        u = (art.x - (x0 + x1) / 2) / ((x1 - x0) / 2)
        v = .55 + lift - .38 * u - .45 * np.clip(np.abs(u) - .55, 0, 1) + .30 * np.exp(-((u + .45) / .14)**2)
        art.tone(m, tones, v); return u
    cup = art.box(4.0, .9, 12.0, 4.25, .55); u = cylinder(cup, steel, .05, 4.0, 12.0)
    if big(art):
        for x in np.arange(4.6, 11.6, .55): art.shade(cup & art.box(x, 1.5, x + .14, 3.7), .80)   # a grip of ribs
        art.put(cup & art.box(4.3, 1.05, 11.7, 1.35), 0xE6EDF2)
    art.put(cup & (art.y > 4.25 - line), 0x3E474E)
    neck = art.box(5.0, 4.25, 11.0, 5.45); cylinder(neck, steel, -.25, 5.0, 11.0)
    if big(art):
        for y in (4.55, 5.0): art.shade(neck & art.box(5, y, 11, y + .18), .7)
    band = art.box(4.5, 5.45, 11.5, 6.4); cylinder(band, steel)
    body = art.box(4.5, 6.4, 11.5, 13.85); cylinder(body, enamel, .02 * art.noise(.4, 5))
    if big(art):   # the enamel is hammered and has a chip or two
        art.shade(body & (art.noise(.18, 9) > .55), .93)
        chip = art.oval(10.2, 12.6, .35, .25); art.put(chip, 0x2A2A2A); art.put(art.oval(10.15, 12.55, .2, .14), 0x8C969E)
    label = art.box(4.5, 8.7, 11.5, 11.0); cylinder(label, cream)
    art.put(label & ((np.abs(art.y - 8.85) < line * .6) | (np.abs(art.y - 10.85) < line * .6)), 0x8A3028)
    if big(art):   # a red snowflake on the label
        stamp(art, ["...r...", ".r.r.r.", "..rrr..", "rrrRrrr", "..rrr..", ".r.r.r.", "...r..."], 7.4, 9.85, dict(r=0xB8463A, R=0xE87A6A))
    else:
        stamp(art, [".r.", "rRr", ".r."], 7.5, 9.85, dict(r=0xB8463A, R=0xE87A6A))
    foot = art.box(4.5, 13.85, 11.5, 15.05, .35); cylinder(foot, steel, -.05)
    art.put(foot & (np.abs(art.y - 13.95) < line * .6), 0x3E474E)
    whole = cup | neck | band | body | label | foot
    art.border(whole, 0x161B18, None, 0x2E3833)
    for m in (band, label, foot):
        art.put(art.rim(m, 1) & (art.y < m.nonzero()[0].min() / s + 1.5 * line) & ~art.rim(whole, 2 if big(art) else 1), 0x2E3833)
    return art


# ---- sleeping bag ------------------------------------------------------------------------------------------------

def sleeping_bag(s):
    art = Art(s); line = 1 / s
    green = ramp((0x1E3216, 0x2C4A22, 0x3B5E2C, 0x4C7636, 0x5E9444, 0x72AA54, 0x8CC06A, 0xB0DA8C), 12)
    roll = art.box(3.6, 3.3, 15.7, 13.7, 1.6)
    t = (art.y - 8.5) / 5.2; seam = (art.x - 3.6) % 1.8 / 1.8
    v = .62 - .45 * t - .32 * np.clip(np.abs(t) - .6, 0, 1) + .12 * np.sin(seam * math.pi) - .08 + .03 * art.noise(.4, 3)
    art.tone(roll, green, v)
    seams = roll & (np.abs(seam - .02) < .6 / (1.8 * s)) & (art.x > 6.5)
    art.put(seams, green[2]); art.put(art.move(seams, 1, 0) & roll & ~seams, green[4]) if big(art) else None
    if big(art):
        art.put(roll & (art.noise(.12, 4) > .7) & (t < 0), green[8])
        art.shade(roll & ((art.px + art.py) % 3 == 0) & (art.noise(.3, 6) > .2), .96)
    # two leather straps with buckles
    for x0 in (7.4, 12.1):
        strap = roll & (art.x > x0) & (art.x < x0 + 1.25)
        art.tone(strap, ramp((0x4A2E16, 0x6A4424, 0x8C5E34, 0xB08050, 0xD4A878), 7), .58 - .5 * t - .25 * (art.x - x0 - .6))
        art.put(roll & (np.abs(art.x - x0) < line * .7), 0x2E1C0E); art.put(roll & (np.abs(art.x - x0 - 1.25) < line * .7), 0x2E1C0E)
        if big(art):
            dashes(art, [(x0 + .3, 4.0), (x0 + .3, 13.0)], 0xE0C090, .5); dashes(art, [(x0 + .95, 4.0), (x0 + .95, 13.0)], 0xC0A070, .5)
        buckle = art.box(x0 - .25, 10.9, x0 + 1.5, 12.4, .15); hole = art.box(x0 + .15, 11.3, x0 + 1.1, 12.0)
        art.put(buckle & ~hole, 0xC8B070); art.put(buckle & ~hole & (art.y > 12.0), 0x8A7440); art.put(hole & buckle, 0x6A4424); art.put(art.box(x0 + .5, 11.3, x0 + .75, 12.0), 0xE8D8A0)
    art.border(roll, 0x15210F, None, 0x24381A)
    # the end of the roll: the green outside and the red flannel inside wound into a spiral
    cx, cy, rx, ry = 3.55, 8.5, 3.1, 5.0
    end = art.oval(cx, cy, rx, ry); dx, dy = (art.x - cx) / rx, (art.y - cy) / ry; r = np.hypot(dx, dy); a = (np.arctan2(dy, dx) / (2 * math.pi)) % 1
    turn = (r * 3.4 - a) % 1; flannel = turn > .52
    art.tone(end, green, .52 - .25 * dy - .2 * dx + .15 * (1 - r))
    red = end & flannel
    art.tone(red, ramp((0x6A1410, 0x8C2420, 0xB8342C, 0xD85448, 0xF08A78), 7), .55 - .25 * dy - .2 * dx)
    if big(art):   # checks on the flannel
        art.put(red & ((art.px // 3 + art.py // 3) % 2 == 0) & ((art.px % 3 == 0) | (art.py % 3 == 0)), 0x7A1A16)
        art.put(red & (((art.px % 6) == 0) | ((art.py % 6) == 0)), 0xE8D8C0)
    lines_ = end & (np.abs(turn - .52) * rx * s < 1.0) | end & (np.abs(turn - .02) * rx * s < .6)
    art.put(lines_, 0x15210F)
    art.put(end & (r < .16), 0xEEDFC2)
    art.border(end, 0x15210F, None, 0x24381A)
    return art


# ---- weather vane ------------------------------------------------------------------------------------------------

def weather_vane(s):
    art = Art(s); line = 1 / s
    iron = ramp((0x161412, 0x24201E, 0x34302D, 0x4A4542, 0x66605C, 0x8A847E), 8)
    copper = ramp((0x5A2A12, 0x7A3E1E, 0x9A522A, 0xC0703A, 0xD8905A, 0xF0B88A), 9)
    green = ramp((0x3E7060, 0x5A9080, 0x7FB0A0, 0xA8D4C4), 5)
    def bar(m, dirn):
        u = across(art, m) if dirn == 'v' else None
        art.tone(m, iron, .5 - .35 * (u if u is not None else (art.y - m.nonzero()[0].mean() / s) / .4))
    base = art.poly([(4.1, 15.4), (11.9, 15.4), (10.4, 13.8), (9.2, 13.4), (6.8, 13.4), (5.6, 13.8)])
    art.tone(base, iron, .55 - .35 * (art.x - 8) / 4 - .25 * (art.y - 14.4)); art.border(base, 0x100E0C, 1)
    if big(art):
        for x in (5.4, 10.6): rivet(art, x, 14.85, 0x161412, 0x8A847E, .25)
    pole = art.box(7.45, 3.0, 8.55, 13.6); bar(pole, 'v'); art.border(pole, 0x100E0C, 1)
    arms = art.box(2.0, 8.7, 14.0, 9.45); bar(arms, 'h'); art.border(arms, 0x100E0C, 1)
    for x in (2.2, 13.8):
        b = art.oval(x, 9.07, .62); lit, h = ball(art, x, 9.07, .62)
        art.tone(b, ramp((0x6A4A14, 0x9C7424, 0xD8A24E, 0xF2CC78, 0xFFF0C0), 7), .5 + .5 * lit); art.border(b, 0x2A1E0A, 1)
    if big(art):   # the letters of west and east
        stamp(art, ["c...c", "c...c", "c.c.c", "ccccc", ".c.c."], 2.25, 10.75, dict(c=0xC0703A))
        stamp(art, ["cccc", "c...", "ccc.", "c...", "cccc"], 13.75, 10.75, dict(c=0xC0703A))
    # the arrow: a copper head, an iron shaft and a copper tail gone green in places
    shaft = art.box(2.6, 4.0, 12.0, 4.6); bar(shaft, 'h'); art.border(shaft, 0x100E0C, 1)
    head = art.poly([(.25, 4.3), (3.6, 1.9), (2.75, 4.3), (3.6, 6.7)])
    art.tone(head, copper, .62 - .25 * (art.x - 2) / 2 + .35 * (art.y < 4.3) - .1); art.put(head & (np.abs(art.y - 4.3) < line * .6) & (art.x < 2.9), copper[1])
    art.border(head, 0x2A1408, 1)
    tail = art.poly([(10.9, 4.3), (12.0, 1.0), (15.65, .6), (14.6, 4.3), (15.65, 8.0), (12.0, 7.6)])
    tv = .58 - .3 * (art.x - 13) / 2.5 + .32 * (art.y < 4.3) - .12 + .05 * art.noise(.4, 3)
    art.tone(tail, copper, tv)
    patina = tail & (art.noise(.55, 11) > .25) & ~art.rim(tail, 2)
    art.tone(patina, green, tv + .1)
    if big(art):
        art.put(tail & (np.abs(art.y - 4.3) < line * .6) & (art.x < 14.4), copper[2])
        for x, y in ((12.0, 2.2), (12.0, 6.4), (14.3, 1.5), (14.3, 7.1)): rivet(art, x, y, 0x4A2410, 0xF0B88A, .22)
        art.put(head & art.box(1.7, 3.1, 2.6, 3.4), 0xFFD8B0)
    art.border(tail, 0x2A1408, 1)
    hub = art.oval(8.0, 4.3, .8); lit, h = ball(art, 8.0, 4.3, .8)
    art.tone(hub, ramp((0x6A4A14, 0x9C7424, 0xD8A24E, 0xF2CC78, 0xFFF0C0), 7), .5 + .5 * lit); art.border(hub, 0x2A1E0A, 1)
    tip = art.oval(8.0, 2.75, .42); art.put(tip, 0xD8A24E); art.put(art.oval(7.88, 2.65, .2), 0xFFF0C0); art.border(tip, 0x2A1E0A, 1)
    return art


# ---- ice cream ---------------------------------------------------------------------------------------------------

def ice_cream(s):
    art = Art(s); line = 1 / s
    waffle = ramp((0x7A4A1C, 0x9C6428, 0xB87E3A, 0xD29C52, 0xE6B66C, 0xF4D08E), 9)
    cone = art.poly([(2.9, 9.8), (13.1, 9.8), (8.7, 15.6), (7.3, 15.6)])
    u = (art.x - 8) / 5
    a, b = (art.x + art.y) / 1.25, (art.x - art.y) / 1.25
    fa, fb = a % 1, b % 1
    groove = (np.minimum(fa, 1 - fa) < .7 / (1.25 * s) + .03) | (np.minimum(fb, 1 - fb) < .7 / (1.25 * s) + .03)
    cell = .12 * (fa < .45) + .10 * (fb > .55) - .1 * (fa > .75)
    art.tone(cone, waffle, .58 - .32 * u - .12 * (art.y - 10) / 5 + (cell if big(art) else 0) + .04 * art.noise(.3, 4))
    art.tone(cone & groove, waffle, .25 - .25 * u)
    art.border(cone, 0x3E2410, None, 0x5A3418)
    # vanilla, its edge running down over the cone
    cream = ramp((0xA89470, 0xC8B48E, 0xE0D0AE, 0xF0E6CC, 0xF8F2E2, 0xFFFFFF), 10)
    scoop = art.oval(8.0, 8.1, 5.9, 2.7) | art.oval(4.0, 8.6, 2.2, 1.9) | art.oval(12.0, 8.7, 2.0, 1.8)
    for x, y, w in ((4.6, 11.4, .65), (9.9, 10.9, .55), (12.2, 10.2, .45)):
        drip = art.stroke([(x, 9.6), (x + .05, y)], w * 2, w * 1.7)[0] | art.oval(x + .02, y, w * .95, w * 1.05); scoop |= drip
    sv = .52 + .55 * art.round(scoop, 1.8) - .12 * (art.x - 8) / 6 + .03 * art.noise(.4, 6)
    art.tone(scoop, cream, sv)
    if big(art):   # seeds of vanilla
        rng = random.Random(3)
        for _ in range(26):
            x, y = rng.uniform(3, 13), rng.uniform(6.6, 10)
            if scoop[min(63, int(y * 4)), min(63, int(x * 4))] and art.deep(scoop)[int(y * 4), int(x * 4)] > .4: dot(art, x, y, 0x3A2A1E)
    art.border(scoop, 0x5A4630, None, 0x8A7658)
    # strawberry on top, with bits of berry in it
    pink = ramp((0x8A2A3E, 0xB43C56, 0xD8687E, 0xF08CA0, 0xF8B4C2, 0xFFE4EA), 10)
    top = art.oval(8.0, 4.2, 3.7, 3.2) | art.oval(5.0, 5.6, 1.6, 1.3) | art.oval(11.0, 5.7, 1.6, 1.2)
    art.tone(top, pink, .5 + .6 * art.round(top, 1.6) - .1 * (art.x - 8) / 4 + .04 * art.noise(.3, 8))
    art.put(art.move(top, 0, 1 if big(art) else 0) & scoop & ~top, cream[3]) if big(art) else None
    rng = random.Random(9)
    for _ in range(7 if big(art) else 3):
        x, y = rng.uniform(5.3, 10.7), rng.uniform(2.6, 5.6)
        m = art.oval(x, y, .45 if big(art) else .5, .32 if big(art) else .5, rng.uniform(0, 3)) & top & ~art.rim(top, 2)
        art.put(m, 0xA81E34); art.put(m & art.move(m, 1, 1) & ~art.move(m, -1, -1), 0xE04858) if big(art) else None
        if big(art): dot(art, x + .1, y, 0xF8E4A0)
    art.border(top, 0x5A1E2A, None, 0x8A3448)
    if big(art): art.put(art.oval(6.4, 2.6, .55, .3, -.4) & top, 0xFFFFFF); art.put(art.oval(5.0, 7.3, .5, .25, -.3) & scoop, 0xFFFFFF)
    else: dot(art, 6.4, 2.6, 0xFFFFFF)
    return art


# ---- iced compote -------------------------------------------------------------------------------------------------

def iced_compote(s):
    art = Art(s); line = 1 / s
    lid = art.box(4.0, .9, 12.0, 3.0, .35)
    u = (art.x - 8) / 4
    art.tone(lid, ramp((0x3E474E, 0x5A646C, 0x8C969E, 0xB4BEC6, 0xD8E0E6, 0xFFFFFF), 9), .58 - .4 * u + .3 * np.exp(-((u + .5) / .15)**2))
    if big(art):
        for x in np.arange(4.4, 11.8, .5): art.shade(lid & art.box(x, 1.6, x + .13, 2.8), .78)
    art.border(lid, 0x24202A, 1)
    glass = art.box(2.45, 3.0, 13.55, 15.3, 1.1) | art.box(3.3, 2.7, 12.7, 4.0, .3)
    inside = glass & ~art.rim(glass, 3 if big(art) else 2)
    art.put(glass, 0xA8C4D0); art.put(glass & ~inside & (art.x < 8), 0xD8ECF4)
    liquid = inside & (art.y > 5.0 + .12 * np.sin(art.x * 2))
    gx, gy = (art.x - 8) / 5, (art.y - 10) / 5
    art.tone(liquid, ramp((0x6A1838, 0x8C2848, 0xB43C5E, 0xD45A7E, 0xF08AA6, 0xF8B8CA), 10), .62 - .3 * gx - .22 * gy - .2 * np.clip(np.abs(gx) - .6, 0, 1) + .03 * art.noise(.6, 2))
    art.put(inside & ~liquid, 0xCFE6F0)
    art.put(liquid & ~art.move(liquid, 0, 1 if big(art) else 1) & (art.y < 5.8), 0xF8C8D8)
    for x, y, r in ((9.8, 7.6, 1.05), (5.0, 9.6, 1.0), (10.6, 11.6, .95), (6.7, 13.0, .9), (8.2, 10.4, .8)):   # cherries, each with its stalk
        m = art.oval(x, y, r) & inside; lit, h = ball(art, x, y, r)
        art.tone(m, ramp((0x3A0610, 0x5A0C18, 0x7A1020, 0xA81A2C, 0xD03040, 0xF07070), 8), .45 + .5 * lit)
        if big(art): art.put(art.oval(x - .35 * r, y - .4 * r, .22 * r, .14 * r, -.5) & m, 0xFFD8D8)
        else: dot(art, x - .4 * r, y - .4 * r, 0xFF9C9C)
        if big(art) and x < 10.5:
            st = art.stroke([(x + .05, y - r * .85), (x + .35, y - r * 1.35), (x + .8, y - r * 1.55)], .26)[0] & liquid & ~m
            art.put(st, 0x5A3A20)
    for x, y, r, turn in ((5.9, 6.0, 1.15, .3), (10.9, 5.6, .95, -.35), (8.6, 13.4, .8, .6)):
        cube(art, x, y, r, turn)
    if big(art):
        art.put(inside & (art.x > 3.2) & (art.x < 3.7) & (art.y > 5.5) & (art.y < 12.5), 0xFFFFFF, .7)
        art.put(inside & (art.x > 3.2) & (art.x < 3.6) & (art.y > 13.0) & (art.y < 13.8), 0xFFFFFF, .7)
        art.put(inside & (art.x > 12.4) & (art.x < 12.6) & (art.y > 6) & (art.y < 14), 0xF8D0DC, .6)
        for x, y in ((7.3, 7.6), (11.6, 9.0), (4.6, 12.2), (9.4, 14.3), (12.0, 13.4)): art.put(art.oval(x, y, .18), 0xFFE0EA)   # bubbles
    else:
        art.put(inside & (art.x > 3.0) & (art.x < 3.6) & (art.y > 6) & (art.y < 12), 0xFFFFFF, .6)
    art.border(glass, 0x3A2230, None, 0x6A5A66)
    return art


# ---- fish --------------------------------------------------------------------------------------------------------

def cook(c, k=1.0):
    r, g, b = rgb(c)
    return np.array((min(255, r * .72 + 52), min(255, g * .6 + 26), b * .4 + 6)) * k


def scales(art, m, seed, size=.62):
    """Rows of scales: a darker arc at the back of each."""
    row = np.floor(art.y / (size * .8)); x = art.x / size + .5 * (row % 2); fx, fy = x % 1, (art.y / (size * .8)) % 1
    arc = np.abs(np.hypot((fx - .5) * 1.1, fy - .05) - .55) < (.55 / (art.s * size))
    return m & arc


def perch(s, cooked=False):
    art = Art(s); line = 1 / s; C = (lambda c: cook(c)) if cooked else rgb
    body = art.poly([(.55, 8.55), (1.4, 6.9), (3.4, 5.55), (6.5, 5.0), (10.0, 5.25), (12.6, 6.6), (13.6, 8.0), (12.6, 9.6), (10.0, 10.55), (6.5, 10.9), (3.4, 10.65), (1.4, 9.95)], True)
    tail = art.poly([(12.6, 8.0), (15.65, 5.2), (15.0, 8.05), (15.65, 10.9)], True)
    fin_tones = ramp(tuple(C(c) for c in (0x7A2810, 0xA83C1C, 0xD0582A, 0xE8742E, 0xF8A060)), 8)
    # fins behind the body: the spiny one on the back, the soft one after it, and the red ones below
    spiny = art.poly([(5.0, 5.4), (5.6, 3.2), (6.6, 3.5), (7.4, 3.0), (8.3, 3.4), (9.2, 3.1), (10.0, 4.2), (10.2, 5.4)])
    soft = art.poly([(10.0, 5.5), (10.9, 4.3), (12.2, 4.9), (12.6, 6.6)], True)
    low = art.poly([(4.0, 10.5), (4.8, 12.6), (6.0, 12.4), (6.4, 10.8)], True) | art.poly([(9.0, 10.6), (9.8, 12.4), (11.2, 12.0), (11.4, 10.0)], True)
    art.tone(spiny | soft, fin_tones, .5 - .3 * (art.y - 4.2) / 1.2 + .1 * np.sin(art.x * 6))
    art.tone(low | tail, fin_tones, .62 - .25 * (art.y - 10) / 2 + .1 * np.sin((art.x + art.y) * 5))
    if big(art):
        for x in (5.6, 6.6, 7.4, 8.3, 9.2): art.put(art.stroke([(x, 3.3), (x - .2 + .2 * (x > 8), 5.4)], .22)[0] & spiny, C(0x5A1E0C))
        art.put(spiny & art.oval(9.6, 4.6, .55, .45), C(0x1E1A10))
        for k in range(5): art.put(art.stroke([(13.0, 8.0), (15.4, 5.6 + k * 1.3)], .18)[0] & tail, C(0x8A3016))
    for m in (spiny, soft, low, tail): art.border(m, C(0x3A1A0A), 1)
    # the body: olive above, gold on the sides, cream below, with six dark bands
    olive = ramp(tuple(C(c) for c in (0x2E441A, 0x485E22, 0x6E8A2C, 0x8EAA3C, 0xB8CC5C, 0xDCE890)), 10)
    t = (art.y - 5.0) / 5.9
    v = .70 - .25 * t + .35 * art.round(body, 1.5) + .03 * art.noise(.4, 3)
    art.tone(body, olive, v)
    belly = body & (art.y > 8.9 + .25 * np.sin(art.x * .6))
    art.tone(belly, ramp(tuple(C(c) for c in (0xA89C70, 0xCCC49E, 0xEEE8C6, 0xFFFBE8)), 7), .6 + .3 * art.round(body, 1.2) - .3 * (art.y - 10))
    bands = body & ~belly & (np.abs(((art.x - 3.6) / 1.7) % 1 - .5) < .17 + .04 * np.sin(art.y * 3)) & (art.x > 4.5) & (art.x < 12.6)
    art.tone(bands, olive, v - .42)
    if big(art):
        art.shade(scales(art, body & ~art.rim(body, 3), 5) & (art.x > 4), .86)
        art.put(art.stroke([(4.2, 7.0), (8, 6.7), (12.4, 7.6)], .14)[0] & body, C(0xDCE890))   # the line along the side
    gill = art.stroke([(3.6, 5.8), (3.3, 7.6), (3.9, 9.6)], .3 if big(art) else .5)[0] & body
    art.put(gill, C(0x3A5020)); art.put(art.move(gill, 1, 0) & body & ~gill, C(0xC8D870)) if big(art) else None
    fin = art.poly([(4.4, 8.2), (6.0, 7.4), (6.6, 8.6), (5.0, 9.2)], True)
    art.tone(fin, fin_tones, .7); art.put(art.rim(fin, 1), C(0xA83C1C))
    art.border(body, C(0x22301A), None, C(0x3A4C24))
    art.put(art.stroke([(.7, 8.7), (1.9, 8.9)], .25 if big(art) else .5)[0], C(0x2A1A10))
    # the eye: gold round a black pupil, with a spark of light
    eye = art.oval(2.35, 7.35, .78 if big(art) else .8); art.put(eye, C(0xE0B030)); art.put(art.oval(2.4, 7.4, .45), 0x101010 if not cooked else 0xE8E0C8)
    if big(art) and not cooked: art.put(art.oval(2.2, 7.15, .16), 0xFFFFFF)
    art.border(eye, C(0x22301A), 1)
    if cooked: grill(art, body | tail)
    return art


def grill(art, m):
    """Burnt stripes across a cooked fish, and the sheen of its fat."""
    stripe = m & (np.abs(((art.x + art.y * .8) / 2.6) % 1 - .5) < .1) & ~art.rim(m, 2)
    art.put(stripe, 0x4A2410); art.put(art.grow(stripe, 1) & m & ~stripe, 0x7A3E18) if big(art) else None
    if big(art): art.tint(m & (art.noise(.25, 13) > .6) & ~stripe, 0xFFE0A0, .35)


def burbot(s, cooked=False):
    art = Art(s); line = 1 / s; C = (lambda c: cook(c)) if cooked else rgb
    body = art.poly([(.4, 9.0), (1.0, 7.5), (2.6, 6.55), (5.0, 6.6), (8.5, 7.2), (12.0, 7.85), (14.6, 8.4), (15.6, 9.0), (14.6, 9.6), (12.0, 10.0), (8.5, 10.4), (5.0, 10.75), (2.6, 10.7), (1.0, 10.2)], True)
    fins = art.poly([(7.0, 7.1), (9.0, 6.45), (12.5, 7.0), (15.0, 7.85), (15.9, 9.0), (15.0, 10.15), (12.5, 10.95), (9.0, 11.3), (7.6, 10.5)], True)
    first = art.poly([(4.6, 6.7), (5.2, 5.6), (6.4, 5.7), (6.8, 6.8)], True)
    fin_tones = ramp(tuple(C(c) for c in (0x3A2E18, 0x5A4C2C, 0x7A6A40, 0x9A8A5A, 0xB8AA7A)), 8)
    art.tone(fins | first, fin_tones, .68 - .15 * np.abs(art.y - 9) / 2 + .12 * np.sin(art.x * 7 + art.y))
    if big(art): art.shade(fins & (np.sin(art.x * 9) > .6) & ~body, .82)
    art.border(fins | first, C(0x241C12), 1)
    tones = ramp(tuple(C(c) for c in (0x2E2614, 0x4A3E22, 0x6A5A34, 0x8C7C46, 0xAE9E62, 0xD0C48A)), 10)
    t = (art.y - 7.0) / 3.7
    v = .66 - .2 * t + .38 * art.round(body, 1.2) + .04 * art.noise(.4, 3)
    art.tone(body, tones, v)
    spots = body & (art.noise(.55, 21) + .4 * art.noise(.22, 22) > .35) & (art.y < 9.9)
    art.tone(spots, tones, v - .38)
    belly = body & (art.y > 9.8 - .35 * np.clip(3 - art.x, 0, 3) / 3)
    art.tone(belly, ramp(tuple(C(c) for c in (0x8A7C56, 0xB0A47A, 0xD8CCA0, 0xF0E6C4)), 7), .6 - .4 * (art.y - 10.2))
    if big(art):
        art.shade(scales(art, body & ~art.rim(body, 3) & ~belly, 7, .45), .9)
        art.put(art.stroke([(3.6, 8.2), (9, 8.6), (14.8, 9.0)], .14)[0] & body, C(0xC8B880))
    gill = art.stroke([(3.3, 6.9), (3.0, 8.5), (3.5, 10.2)], .3 if big(art) else .5)[0] & body; art.put(gill, C(0x4A3E22))
    art.border(body, C(0x241C12), None, C(0x3A3020))
    art.put(art.stroke([(.5, 9.3), (1.8, 9.6)], .25 if big(art) else .5)[0], C(0x1E160C))
    whisker = art.stroke([(1.6, 10.3), (1.75, 11.6), (2.2, 12.6)], .3 if big(art) else .5, .2 if big(art) else .5)[0] & ~body
    art.put(whisker, C(0x5A4A30))
    eye = art.oval(2.0, 7.9, .62 if big(art) else .7); art.put(eye, C(0xB89A50)); art.put(art.oval(2.05, 7.95, .36), 0x101010 if not cooked else 0xE8E0C8)
    if big(art) and not cooked: art.put(art.oval(1.9, 7.75, .13), 0xFFFFFF)
    art.border(eye, C(0x241C12), 1)
    if cooked: grill(art, body)
    return art


# ---- blocks: they run on at every edge, so the tools work on a picture three times as wide and keep the middle --------

class Tile(Art):
    """A picture that repeats: drawn three times as wide, and its noise runs on across the edges, so the middle third shows no seam."""
    def __init__(self, s):
        super().__init__(s, 48); self.x -= 16; self.y -= 16

    def noise(self, size, seed, stretch=1):
        rng = np.random.default_rng(seed); gx, gy = max(1, round(16 / size)), max(1, round(16 / size / stretch)); g = rng.uniform(-1, 1, (gy, gx))
        return ndimage.map_coordinates(g, [(self.y / 16 * gy) % gy, (self.x / 16 * gx) % gx], order=1, mode='grid-wrap')

    def done(self):
        w = 16 * self.s
        return super().done()[w:2 * w, w:2 * w]


def snow_bricks(s):
    art = Tile(s); line = 1 / s
    snow = ramp((0x9EB2C6, 0xBFCEDC, 0xD6E1EB, 0xE6EDF4, 0xF1F5F9, 0xFAFCFE, 0xFFFFFF), 12)
    joint = (art.y % 4 > 3.0) | (((art.x + 4 * (np.floor(art.y / 4) % 2)) % 8) > 7.0)
    brick = ~joint & (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    bx = (art.x + 4 * (np.floor(art.y / 4) % 2)) % 8; by = art.y % 4
    h = np.minimum(np.minimum(bx, 7 - bx), np.minimum(by, 3 - by)); h = np.sqrt(np.clip(h / .7, 0, 1)) + .08 * art.noise(.5, 4) + .04 * art.noise(.2, 5)
    v = .55 + .85 * art.relief(h) + .05 * art.noise(.9, 6)
    art.tone(brick, snow, v)
    if big(art):
        art.put(brick & (art.grain(7, .03) > .3), 0xFFFFFF)
        art.shade(brick & (art.noise(.15, 8) > .62), .965)
        for i in range(10):   # little cracks in the packed snow
            rng = random.Random(i); x, y = rng.uniform(0, 16), rng.uniform(0, 16)
            m = art.stroke([(x, y), (x + rng.uniform(-.8, .8), y + rng.uniform(.2, .7))], .14)[0] & brick
            art.put(m, 0xC8D6E4)
    art.tone(joint & (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18), ramp((0x8C9EB2, 0xA0B2C4, 0xB4C4D4, 0xC2D0DE), 6), .5 + .3 * art.noise(.3, 9) - .3 * (by > 3.5))
    return art


def hot_spring_stone(s):
    art = Tile(s); line = 1 / s
    cream = ramp((0x8E7856, 0xA8916C, 0xC2AC86, 0xD6C4A0, 0xE6D8BA, 0xF2E8D2, 0xFCF8EC), 12)
    rust = ramp((0x7A3A18, 0x9A4E24, 0xB86A34, 0xD48A50, 0xE6AE78), 8)
    n = art.noise(1.1, 3)
    lip = art.y - 1.3 * np.abs(np.sin(math.pi * (art.x + 2 * np.floor(art.y / 5.333)) / 5.333)) + .5 * n
    ph = (lip % (16 / 3)) / (16 / 3)
    face = .78 - .55 * ph + .12 * art.noise(.35, 4) + .06 * art.noise(.15, 5)
    v = np.where(ph < .1, .95, np.where(ph > .88, .12, face))
    m = (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    art.tone(m, cream, v)
    flow = art.noise(2.0, 11, 1.6) + .25 * art.noise(.6, 12)
    art.tint(m & (flow > .35), 0xC0703A, .38); art.tint(m & (flow > .55), 0xA0522A, .3)
    art.tint(m & (flow < -.5) & (ph > .25), 0x7CBCAC, .3)
    if big(art):
        art.put(m & (np.abs(ph - .1) * 16 / 3 < line * .8), 0xFFFFFF, .5)
        art.put(m & (art.grain(12, .025) > .2) & (ph > .2), 0x7A6648)   # holes
        art.shade(m & (np.sin(art.y * 11 + 2 * n) > .85) & (ph > .2), .93)   # thin layers
    return art


def glaze(s):
    """Clear ice: see-through, so it is drawn straight into the colours and how much light passes."""
    art = Tile(s); w = 16 * s
    rip = np.sin(2 * math.pi * (art.x + 2 * art.y) / 16 + art.noise(1.0, 3) * 4) + .25 * np.sin(art.x * 5 + art.y * 3)
    c = np.zeros((art.w, art.w, 3)); a = np.zeros((art.w, art.w))
    c[:] = (200, 230, 248); a[:] = 88 + 30 * rip
    hi = rip > .85; c[hi] = (232, 246, 255); a[hi] = 150
    crack = art.stroke([(0, 9), (3, 8), (5, 6), (8, 7), (10, 5), (13, 6), (16, 9)], .9 / s, smooth=False)[0] | art.stroke([(16, 9), (19, 8), (21, 6)], .9 / s, smooth=False)[0] \
        | art.stroke([(-16, 9), (-13, 8), (-11, 6), (-8, 7), (-6, 5), (-3, 6), (0, 9)], .9 / s, smooth=False)[0] | art.stroke([(5, 6), (5.4, 7.6), (6.4, 9.6)], .7 / s)[0] | art.stroke([(10, 5), (10.8, 3.6), (11.2, 2.4)], .7 / s)[0]
    c[crack] = (248, 252, 255); a[crack] = 200
    for x, y, r in ((12.3, 12.4, .45), (13.4, 13.5, .3), (3.4, 11.5, .4), (9.5, 13.4, .3), (7.4, 2.4, .35), (14.6, 2.3, .4), (5.8, 14.2, .25), (1.2, 4.0, .3)):
        for ox in (-16, 0, 16):
            for oy in (-16, 0, 16):
                b = art.oval(x + ox, y + oy, r); c[b] = (214, 238, 252); a[b] = 170
                if s == 4: k = art.oval(x + ox - r * .3, y + oy - r * .3, r * .4); c[k] = (255, 255, 255); a[k] = 235
    out = np.zeros((w, w, 4), np.uint8)
    out[..., :3] = c[w:2 * w, w:2 * w]; out[..., 3] = np.clip(a[w:2 * w, w:2 * w], 0, 255)
    return out


def quilt(s):
    art = Tile(s); line = 1 / s
    green = ramp((0x1E3216, 0x2C4A22, 0x3B5E2C, 0x4C7636, 0x5A8A42, 0x6C9E52, 0x82B466, 0xA0CC84), 12)
    m = (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    f = art.y % 4 / 4; h = np.sin(f * math.pi) ** .6 + .05 * art.noise(.6, 3)
    art.tone(m, green, .5 + 1.0 * art.relief(h) + .04 * art.noise(.3, 4))
    seam = m & ((art.y % 4) < .5 / s * 2 + .01)
    art.put(seam, green[2])
    stitch = m & (np.abs((art.y % 4) - .02) < .6 / s) & ((art.x * 2) % 1 < .55)
    art.put(stitch, 0xB8D8A0 if big(art) else green[5])
    if big(art): art.shade(m & ((art.px + art.py) % 2 == 0), .97); art.shade(m & (art.px % 4 == 0) & (art.noise(.5, 9) > 0), .96)
    return art


def pillow(s):
    art = Art(s); line = 1 / s
    cloth = ramp((0xA89A80, 0xB8AA90, 0xCFC2A8, 0xE2D7C0, 0xEFE6D4, 0xF8F2E6, 0xFFFCF4), 11)
    m = art.box(0, 0, 16, 16)
    art.tone(m, cloth, .55 + .8 * art.round(m, 3.5) + .04 * art.noise(.4, 3) + (.03 * ((art.px + art.py) % 2) if big(art) else 0))
    edge_ = art.rim(m, 2 if big(art) else 1); art.put(edge_, cloth[2])
    d = art.deep(m)
    st = m & (np.abs(d - .85) < .5 / s) & (((art.x + art.y) * 2) % 1 < .55)
    art.put(st, cloth[1])
    return art


def iron(s):
    art = Art(s)
    tones = ramp((0x1E1C1A, 0x2A2726, 0x353130, 0x3E3A38, 0x4A4644, 0x5A5552, 0x6E6864), 10)
    m = art.box(0, 0, 16, 16)
    art.tone(m, tones, .45 + .12 * art.noise(.5, 3) + .1 * art.noise(.2, 4) + .08 * (art.x % 4 < .5) - .06 * (art.x % 4 > 3.5) + (.06 * art.grain(5, .5) if big(art) else 0))
    art.tint(m & (art.noise(.4, 8) > .65), 0x8A4A2A, .35)
    return art


def hanging_apple(s, i):
    art = Art(s); line = 1 / s
    size = (2.1, 2.8, 3.4, 3.9)[i]; top = 5.6; cx, cy = 8.0, top + size
    stem = art.stroke([(8.05, 0), (8.0, 3.0), (7.95, top + .4)], .55 if big(art) else .6, .45 if big(art) else .5)[0]
    art.tone(stem, ramp((0x3E2410, 0x5A3A1E, 0x7A5030, 0x9A6A40), 5), .5 - .5 * (art.x - 8))
    if big(art): art.put(stem & (np.abs(art.y - 2.0) < .2), 0x3E2410)
    leaf = art.poly([(8.2, 2.6), (9.6, 1.2), (11.6, .7), (13.0, 1.2), (11.4, 2.6), (9.6, 3.2)], True)
    lv = .55 - .2 * (art.y - 2) - .1 * (art.x - 10.5) / 2
    art.tone(leaf, ramp((0x24501A, 0x2E5E1C, 0x3E7A26, 0x5E9E36, 0x7CBC4A, 0xA0D870), 8), lv)
    vein = art.stroke([(8.4, 2.6), (10.5, 1.6), (12.6, 1.2)], .15 if big(art) else .4)[0] & leaf; art.put(vein, 0x9CCC6A if big(art) else 0x5E9E36)
    if big(art):
        for x in (9.6, 10.6, 11.6): art.put(art.stroke([(x, 1.9 - .15 * (x - 9.6)), (x + .5, 2.5 - .2 * (x - 9.6))], .12)[0] & leaf, 0x7CBC4A)
    art.border(leaf, 0x1E3A10, 1)
    dx, dy = (art.x - cx) / size, (art.y - cy) / size
    d = np.hypot(dx / (1 - .12 * dy), dy * 1.02)
    apple = (d <= 1) & ~((np.abs(art.x - cx) < .35 + .15 * size / 4) & (dy < -.8))
    lit, h = ball(art, cx, cy, size)
    tones = [ramp((0x3A5A14, 0x4E7A1E, 0x649628, 0x7CAE34, 0x94C442, 0xB2DA62, 0xD8F09A), 10)] * 2 + \
            [ramp((0x7A6A1A, 0x9A8A24, 0xB8A432, 0xD0BC44, 0xE4D262, 0xF2E48C), 10), ramp((0x4A0A0A, 0x7A1414, 0x9C1E1A, 0xC02A22, 0xDC4432, 0xF07A5A, 0xFFB098), 10)]
    art.tone(apple, tones[i], .45 + .48 * lit + .03 * art.noise(.3, 3 + i))
    if i == 2:   # it starts to blush on the side the sun is on
        cheek = apple & (art.noise(.5, 6, 1.6) + .8 * (art.x - cx) / size > -.1)
        art.tone(cheek, ramp((0x7A2A12, 0x9A3A1A, 0xB8481E, 0xD05A28, 0xE07A3C, 0xF0A060), 9), .45 + .48 * lit)
    if i == 3 and big(art):   # streaks of red
        art.shade(apple & (np.sin((art.x - cx) * 4 + 1.5 * art.noise(.6, 8)) > .7) & (lit < .6), .88)
    if big(art):
        rng = random.Random(i)
        for _ in range(int(size * 6)):   # the little pale dots on an apple's skin
            a, r = rng.uniform(0, 2 * math.pi), size * math.sqrt(rng.random()) * .85
            x, y = cx + r * math.cos(a), cy + r * math.sin(a)
            if apple[int(y * 4) % 64, int(x * 4) % 64]: dot(art, x, y, mix(tones[i][7], 0xFFFFFF, .3))
    art.put(apple & art.oval(cx - size * .42, cy - size * .45, size * .22, size * .12, -.6), 0xFFFFF0)
    art.border(apple, (0x2E4A10, 0x2E4A10, 0x5A3A14, 0x4A0A0A)[i], None, (0x3E5E18, 0x3E5E18, 0x7A5A1E, 0x6A1010)[i])
    art.put(stem & (art.y > top - .2) & (art.y < top + .5), 0x3E2410)
    return art


def fallen_apple(s, i):
    art = Art(s); line = 1 / s
    skins = (ramp((0x5A0E0E, 0x7A1414, 0x9C1E1A, 0xC02A22, 0xDC4432, 0xF07A5A, 0xF8A080), 11),
             ramp((0x4A1E0E, 0x6A2A16, 0x8A3A1C, 0xA24A22, 0xB86030, 0xC87A44), 11),
             ramp((0x2A1E12, 0x3A2A1A, 0x4A3820, 0x5A4628, 0x6A5634, 0x7A6440), 11))
    m = art.box(0, 0, 16, 16)
    v = .62 - .32 * (art.x - 5) / 6 - .32 * (art.y - 5) / 6 + .06 * art.noise(.5, 3 + i) + (.05 * art.grain(4 + i, .4) if big(art) else 0)
    art.tone(m, skins[i], v)
    rng = random.Random(10 + i)
    if i == 0:
        for _ in range(40 if big(art) else 14):
            dot(art, rng.uniform(0, 16), rng.uniform(0, 16), 0xE8C060)
    else:
        bruise = m & (art.noise(.7, 20 + i) > (.25 if i == 1 else -.1))
        art.tone(bruise, skins[2], v - .15)
        if i == 2:   # rings of mould
            for _ in range(5):
                x, y, r = rng.uniform(5, 11), rng.uniform(5, 11), rng.uniform(.5, 1.1)
                ring = art.oval(x, y, r) & ~art.oval(x, y, r * .55); art.put(ring, 0xC8C0A0); art.put(art.oval(x, y, r * .3), 0x8A7A5A)
                if big(art): art.put(art.oval(x, y, r * .78) & ~art.oval(x, y, r * .62), 0xE8E4D0)
    art.put(art.box(7, 7, 8, 8), 0x4E3018); art.put(art.box(7, 7, 7.5, 7.5) if big(art) else art.none(), 0x6A4428)
    return art


def draw():
    for thing in (skates, thermos, sleeping_bag, weather_vane, ice_cream, iced_compote, perch, burbot):
        both('item/' + thing.__name__, thing)
    both('item/cooked_perch', perch, True); both('item/cooked_burbot', burbot, True)
    both('block/snow_bricks', snow_bricks); both('block/hot_spring_stone', hot_spring_stone)
    save('block/glaze', glaze(4), glaze(2))
    both('block/sleeping_bag', quilt); both('block/sleeping_bag_pillow', pillow); both('block/weather_vane', iron)
    for i in range(4): both(f'block/hanging_apple_{i}', hanging_apple, i)
    for i in range(3): both(f'block/fallen_apple_{i}', fallen_apple, i)


if __name__ == '__main__':
    import sys
    draw()
    if len(sys.argv) > 1: sheet(WANTED, sys.argv[1], 160, 4)
