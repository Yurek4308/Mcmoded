"""The 32x and 64x pictures of the things that came with 1.10: rink ice, frozen waterfalls, fallen branches and skis.

Drawn like hd_part_outdoors: places in units of the 16x texture, light from the top left, s the pixels of one unit (2 or 4)."""
import math
import random

import numpy as np

from hd_common import save, sheet
from hd_items import Art, both, keep, ramp
from hd_part_outdoors import Tile, big

WANTED = ('block/rink_ice', 'block/frozen_fall', 'block/fallen_branch', 'block/fallen_branch_bark', 'item/skis')


def see_through(art, alpha):
    """Ice lets light through: the finished picture with how much of it is covered, from 0 to 1, in place of full cover."""
    out = art.done()
    alpha = np.broadcast_to(alpha, art.a.shape)
    if alpha.shape[0] != out.shape[0]:   # a Tile keeps only its middle third
        w = out.shape[0]; alpha = alpha[w:2 * w, w:2 * w]
    out[..., 3] = np.where(out[..., 3] > 0, np.clip(np.round(alpha * 255), 0, 255), 0).astype(np.uint8)
    return out


def rink_ice(s):
    art = Tile(s); line = 1 / s
    ice = ramp((0x86B6D6, 0x9CC6E2, 0xB0D4EC, 0xC2DEF2, 0xD4EAF8, 0xE6F4FC, 0xFFFFFF), 13)
    m = (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    deep = .5 * art.noise(5.0, 3) + .25 * art.noise(2.0, 4)
    v = .42 + .18 * deep + .04 * art.noise(.6, 5)
    art.tone(m, ice, v)
    cover = np.full(m.shape, .78) - .06 * deep
    # long curving cuts of skates, each a fine bright line with a softer one beside it
    rng = random.Random(10)
    for i in range(9 if big(art) else 6):
        y0 = rng.uniform(0, 16); bend = rng.uniform(-3, 3); tilt = rng.uniform(-.25, .25)
        pts = [(x, y0 + tilt * (x - 8) + bend * math.sin((x + i) / 16 * math.pi)) for x in np.linspace(-4, 20, 9)]
        cut, along, side = art.stroke(pts, (.9 if big(art) else 1.0) * line * 1.6)
        art.put(cut & m, 0xF2FAFF, .75); cover = np.where(cut, .9, cover)
        if big(art):
            soft = art.stroke([(x, y + .35) for x, y in pts], line * 2.2)[0] & ~cut
            art.put(soft & m, 0xD8ECF8, .35)
    # a few frozen bubbles, and the shine of the light from the top left
    if big(art):
        for i in range(14):
            rng = random.Random(100 + i); x, y, r = rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(.12, .32)
            b = art.oval(x, y, r); art.put(b, 0xEEF8FF, .8); art.put(art.oval(x - r * .35, y - r * .35, r * .4), 0xFFFFFF)
            cover = np.where(b, .92, cover)
    shine = (art.noise(3.0, 7) > .45) & m
    art.tint(shine, 0xFFFFFF, .18)
    return see_through(art, cover)


def frozen_fall(s):
    art = Tile(s); line = 1 / s
    ice = ramp((0x5E98BE, 0x78AED0, 0x92C2DE, 0xAAD2EA, 0xC2E0F2, 0xDAEEFA, 0xF4FBFF), 13)
    m = (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    flow = art.noise(1.6, 3, 8) + .5 * art.noise(.7, 4, 6)          # long streaks, as the water ran
    ridge = np.sin((art.x + 1.2 * art.noise(3.0, 5, 3)) * 2.1)
    v = .48 + .22 * flow + .14 * ridge + .04 * art.noise(.4, 6)
    art.tone(m, ice, v)
    cover = .72 + .12 * np.clip(flow, 0, 1) + .06 * (ridge > .6)
    white = m & (flow > .55)                                          # air that froze in
    art.tint(white, 0xFFFFFF, .4); cover = np.where(white, .9, cover)
    if big(art):
        art.put(m & (np.abs(ridge - .92) < .05), 0xFFFFFF, .55)
        for i in range(18):
            rng = random.Random(200 + i); x, y, r = rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(.1, .26)
            b = art.oval(x, y, r, r * 1.6); art.put(b, 0xF2FAFF, .85); cover = np.where(b, .94, cover)
    return see_through(art, cover)


BARK = ramp((0x24180E, 0x33241A, 0x463222, 0x5A422C, 0x6E5436, 0x866844, 0x9E7E54), 11)


def fallen_branch(s):
    """A bough with twigs and a few dry leaves, seen from above; the thick part has its own box in the model, so here it is the shadow it casts."""
    art = Art(s); line = 1 / s
    shadow = art.stroke([(1.2, 8.7), (8, 8.9), (14.8, 8.6)], 2.6)[0]
    art.put(shadow, 0x1A140E); cover = np.where(shadow, .35, 0.0)
    bough, along, side = art.stroke([(1, 7.9), (5, 8.1), (10, 7.85), (15, 8.0)], 2.2)
    art.tone(bough, BARK, .5 - .35 * side + .08 * np.sin(along * 60) + .05 * art.noise(.5, 3))
    cover = np.where(bough, 1.0, cover)
    for x0, y0, x1, y1, w in ((4.2, 7.4, 7.8, 3.2, .9), (8.2, 8.6, 12.6, 13.2, .9), (11.0, 7.3, 13.8, 4.0, .75), (6.0, 8.6, 8.4, 11.8, .7),
                              (7.0, 4.6, 6.0, 2.6, .5), (11.6, 11.4, 13.6, 11.8, .5), (12.8, 5.0, 14.8, 4.6, .45)):
        twig, a, sd = art.stroke([(x0, y0), ((x0 + x1) / 2 + .3, (y0 + y1) / 2), (x1, y1)], w)
        art.tone(twig, BARK, .45 - .3 * sd + .1 * (1 - a))
        cover = np.where(twig, 1.0, cover)
    leaves = ramp((0x5A3A12, 0x7A5218, 0x9A6C22, 0xB8862E, 0xCCA040), 7)
    for i, (x, y, turn) in enumerate(((7.6, 2.7, .6), (13.4, 3.6, -.4), (12.8, 12.4, .9), (6.6, 12.0, -.7), (3.0, 5.0, .3), (9.6, 13.6, .1))):
        leaf = art.oval(x, y, 1.1, .55, turn)
        art.tone(leaf, leaves, .4 + .3 * random.Random(i).random() - .25 * (art.y - y))
        if big(art): art.put(leaf & art.stroke([(x - math.cos(turn) * .9, y - math.sin(turn) * .9), (x + math.cos(turn) * .9, y + math.sin(turn) * .9)], line * 1.2)[0], 0x5A3A12)
        cover = np.where(leaf, 1.0, cover)
    return see_through(art, cover)


def fallen_branch_bark(s):
    art = Tile(s); line = 1 / s
    m = (art.x > -2) & (art.x < 18) & (art.y > -2) & (art.y < 18)
    furrow = np.sin(art.y * 1.9 + 1.4 * art.noise(2.5, 3) + .4 * art.noise(.8, 4))
    v = .52 + .28 * furrow + .08 * art.noise(.5, 5)
    art.tone(m, BARK, v)
    art.put(m & (furrow < -.8), 0x1E140C)
    if big(art):
        art.put(m & (np.abs(furrow - .85) < .06), 0xA88660, .6)
        for i in range(6):
            rng = random.Random(300 + i); x, y = rng.uniform(0, 16), rng.uniform(0, 16)
            art.put(art.oval(x, y, .6, .25), 0x2A1E14); art.put(art.oval(x - .1, y - .12, .35, .12), 0x6E5436)
    return art


def skis(s):
    art = Art(s); line = 1 / s
    wood = ramp((0x4A2C14, 0x6A4220, 0x8A5A30, 0xA8723E, 0xC48C50, 0xDCA868, 0xF0C88C), 12)
    for pts, seed in (([(1.4, 14.2), (8, 7.6), (13.4, 2.4), (14.6, 1.6), (15.2, 1.4)], 3), ([(14.4, 14.2), (8, 7.6), (2.6, 2.4), (1.4, 1.6), (.8, 1.4)], 4)):
        board, along, side = art.stroke(pts, 1.6)
        art.tone(board, wood, .74 - .3 * side + .06 * np.sin(along * 50 + seed) + .05 * art.noise(.6, seed))
        art.border(board, 0x4A2C14)
        if big(art): art.put(board & (np.abs(side) < .12) & (along > .1) & (along < .85), 0x6A4220)
        tip = board & (along > .86)
        art.tint(tip, 0xFFE0A8, .25)
    # the bindings where the two cross, black leather with a buckle
    bind = art.box(6.2, 6.4, 9.8, 9.0, .5)
    art.tone(bind, ramp((0x0E0C0A, 0x1E1A18, 0x302A26, 0x4A423C), 6), .45 - .3 * (art.y - 7.7))
    art.border(bind, 0x0A0806)
    if big(art): art.put(art.box(7.6, 7.3, 8.4, 8.1, .15), 0xC8C0B0); art.put(art.box(7.75, 7.45, 8.25, 7.95), 0x302A26)
    return art


def draw():
    save('block/rink_ice', rink_ice(4), rink_ice(2))
    save('block/frozen_fall', frozen_fall(4), frozen_fall(2))
    save('block/fallen_branch', fallen_branch(4), fallen_branch(2))
    both('block/fallen_branch_bark', fallen_branch_bark)
    both('item/skis', skis)


if __name__ == '__main__':
    import sys
    draw()
    if len(sys.argv) > 1: sheet(WANTED, sys.argv[1], 160, 4)
