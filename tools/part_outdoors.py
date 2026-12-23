"""1.9, the outdoors: freezing rain, igloos, hot springs, skates, ice fishing, meltwater and floes, apple trees, a thermos, a sleeping bag,
a weather vane, ice cream, the halo, hoarfrost on fences, misty eyes, leaf whirls, shimmering heat and leaping fish."""
import json
import math
import random

from PIL import Image

from part_guide import advancement, book, chapter, consumed, happened, has, image, items, page, recipe, text, tip

LS = 'livingseasons:'


def build(k):
    r = random.Random(19)
    textures(k, r)
    models(k)
    data(k)
    words(k)
    feats(k)
    pages(k)


# ---------------------------------------------------------------- helpers

def more(k, path, values):
    """Adds to a tag that another part of the tools has written."""
    try:
        made = json.load(open(k.R + path, encoding='utf-8'))
    except FileNotFoundError:
        made = k.tag([])
    made['values'] += [v for v in values if v not in made['values']]
    k.w(path, made)


def noise(r, w, h, cells):
    """Soft value noise from 0 to 1."""
    grid = [[r.random() for _ in range(cells + 2)] for _ in range(cells + 2)]
    out = [[0.0] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            fx, fy = x / w * cells, y / h * cells
            ix, iy = int(fx), int(fy)
            tx, ty = fx - ix, fy - iy
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            a = grid[iy][ix] * (1 - tx) + grid[iy][ix + 1] * tx
            b = grid[iy + 1][ix] * (1 - tx) + grid[iy + 1][ix + 1] * tx
            out[y][x] = a * (1 - ty) + b * ty
    return out


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + ((c[3],) if len(c) > 3 else ())


# ---------------------------------------------------------------- pictures

def tiling(r, w, h, cells):
    """Soft value noise from 0 to 1 that runs on across the edges, so that blocks side by side show no seams."""
    grid = [[r.random() for _ in range(cells)] for _ in range(cells)]
    out = [[0.0] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            fx, fy = x / w * cells, y / h * cells
            ix, iy = int(fx), int(fy)
            tx, ty = fx - ix, fy - iy
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            g = lambda i, j: grid[j % cells][i % cells]
            a = g(ix, iy) * (1 - tx) + g(ix + 1, iy) * tx
            b = g(ix, iy + 1) * (1 - tx) + g(ix + 1, iy + 1) * tx
            out[y][x] = a * (1 - ty) + b * ty
    return out


def blend(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def pick(tones, v):
    return rgb(tones[max(0, min(len(tones) - 1, round(v)))])


def textures(k, r):
    tx = k.TX
    # Snow bricks: blocks of packed snow, two to a course, each lit on its top and left edge and shaded on the others, with blue-grey joints.
    im = Image.new('RGBA', (16, 16))
    n = tiling(r, 16, 16, 4)
    snow = (0xBFCEDC, 0xD6E1EB, 0xE6EDF4, 0xF1F5F9, 0xFAFCFE, 0xFFFFFF)
    for y in range(16):
        for x in range(16):
            bx, by = (x + (4 if y // 4 % 2 else 0)) % 8, y % 4
            if by == 3 or bx == 7:
                im.putpixel((x, y), rgb(0xA9BACB if by == 3 and bx == 7 else 0xB4C4D4))
                continue
            v = 2.6 + 1.4 * (n[y][x] - 0.5) + 1.6 * (by == 0) + 0.9 * (bx == 0) - 1.0 * (by == 2) - 0.9 * (bx == 6)
            if r.random() < 0.05:
                v += 1.5   # a grain of ice that catches the light
            im.putpixel((x, y), pick(snow, v))
    im.save(tx + 'block/snow_bricks.png')
    # Hot spring stone: pale sinter in three terraces, each with a scalloped lip and a shaded face below it, stained rust where the water runs and green-blue in a few pools.
    im = Image.new('RGBA', (16, 16))
    n, m = tiling(r, 16, 16, 4), tiling(r, 16, 16, 4)
    cream = (0xA8916C, 0xC2AC86, 0xD6C4A0, 0xE6D8BA, 0xF2E8D2, 0xFCF8EC)
    rust = (0x9A4E24, 0xB86A34, 0xD48A50, 0xE6AE78)
    for y in range(16):
        for x in range(16):
            lip = y - 1.3 * abs(math.sin(math.pi * (x + 2 * (y // 5)) / 5.333)) + 0.5 * (n[y][x] - 0.5)
            ph = lip % (16 / 3) / (16 / 3)
            v = 5.4 if ph < 0.13 else 0.6 if ph > 0.86 else 4.4 - 2.6 * ph + 0.6 * (n[y][x] - 0.5)
            c = pick(cream, v)
            if m[y][x] > 0.84:
                c = pick(rust, v * 0.62)
            elif m[y][x] > 0.76:
                c = blend(c, rgb(rust[2]), 0.42)
            elif m[y][x] < 0.16 and ph > 0.3:
                c = blend(c, rgb(0x8CC4B8), 0.35)
            im.putpixel((x, y), c)
    for _ in range(8):
        im.putpixel((r.randrange(16), r.randrange(16)), rgb(0x8E7858))   # little holes left by gas
    im.save(tx + 'block/hot_spring_stone.png')
    # Glaze: a thin skin of clear ice, in three pictures (see glaze_art).
    from glaze_art import VARIANTS, glaze_picture
    for i in range(VARIANTS):
        Image.fromarray(glaze_picture(16, i), 'RGBA').save(tx + ('block/glaze.png' if i == 0 else f'block/glaze_{i}.png'))
    # The sleeping bag: quilted green in channels, each round and lit on top, the seams stitched.
    im = Image.new('RGBA', (16, 16))
    green = (0x2C4A22, 0x3B5E2C, 0x4C7636, 0x5A8A42, 0x6C9E52, 0x82B466)
    for y in range(16):
        for x in range(16):
            if y % 4 == 0:
                im.putpixel((x, y), rgb(green[1] if x % 2 else green[0]))
            else:
                v = {1: 4.6, 2: 3.4, 3: 2.2}[y % 4] + 0.5 * ((x * 7 + y * 3) % 5 == 0) - 0.4 * ((x + y) % 7 == 0)
                im.putpixel((x, y), pick(green, v))
    im.save(tx + 'block/sleeping_bag.png')
    # Its pillow: soft cream cloth with a stitched edge.
    im = Image.new('RGBA', (16, 16))
    n = tiling(r, 16, 16, 3)
    cloth = (0xB8AA90, 0xCFC2A8, 0xE2D7C0, 0xEFE6D4, 0xF8F2E6)
    for y in range(16):
        for x in range(16):
            e = min(x, y, 15 - x, 15 - y)
            v = 0.6 if e == 0 else 1.4 if e == 1 and (x + y) % 2 == 0 else 3.2 + 0.8 * (n[y][x] - 0.5) - 0.6 * (x > 11 or y > 11) + 0.6 * (x < 4 and y < 4)
            im.putpixel((x, y), pick(cloth, v))
    im.save(tx + 'block/sleeping_bag_pillow.png')
    # Dark iron for the weather vane's post and cross, hammered, with a little rust.
    im = Image.new('RGBA', (16, 16))
    iron = (0x2A2726, 0x353130, 0x3E3A38, 0x4A4644, 0x5A5552)
    for y in range(16):
        for x in range(16):
            c = pick(iron, 2 + 1.4 * (r.random() - 0.5) + 0.8 * (x % 4 == 0) - 0.6 * (x % 4 == 3))
            im.putpixel((x, y), blend(c, rgb(0x8A4A2A), 0.35) if r.random() < 0.06 else c)
    im.save(tx + 'block/weather_vane.png')
    vane(k, r)
    apples(k, r)
    items_art(k, r)
    particles(k, r)
    misc(k, r)


def vane(k, r):
    """The arrow that turns: an iron shaft, a copper head and a copper tail gone green in streaks, and an iron hub. The places follow the boxes of WeatherVaneRenderer."""
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    iron = (0x2A2726, 0x353130, 0x3E3A38, 0x4A4644, 0x5A5552)
    copper = (0x7A3E1E, 0x9A522A, 0xC0703A, 0xD8905A, 0xF0B88A)
    def fill(x0, y0, x1, y1, tones, light):
        for y in range(y0, y1):
            for x in range(x0, x1):
                v = light(x - x0, y - y0, x1 - x0, y1 - y0) + 0.8 * (r.random() - 0.5)
                im.putpixel((x, y), pick(tones, v))
    top = lambda x, y, w, h: 3.2 - 2.0 * y / max(1, h - 1)
    fill(0, 0, 30, 2, iron, top)           # the shaft
    fill(0, 4, 6, 7, copper, top)          # the head
    fill(0, 8, 4, 10, copper, top)         # its point
    fill(0, 12, 8, 18, copper, lambda x, y, w, h: 3.4 - 2.2 * y / (h - 1) - 0.6 * x / (w - 1))   # the tail
    for x, y in ((1, 14), (2, 15), (2, 16), (5, 13), (6, 14), (6, 15), (3, 17)):
        im.putpixel((x, y), rgb(0x6FA090 if (x + y) % 2 else 0x8CC0AC))   # where it has gone green
    fill(10, 4, 18, 8, iron, lambda x, y, w, h: 3.6 - 2.4 * y / (h - 1))   # the hub
    im.save(k.TX + 'entity/weather_vane.png')


def apples(k, r):
    """Apples on the tree, from a small green one to a red one, and on the ground, from fresh to rotten. The hanging ones are round and lit from the top left;
    a fallen one is a little box whose faces all use the middle of its picture, so only that part is drawn with care."""
    light = (-0.5, -0.66, 0.56)
    norm = math.sqrt(sum(v * v for v in light))
    light = tuple(v / norm for v in light)
    green = (0x4E7A1E, 0x649628, 0x7CAE34, 0x94C442, 0xB2DA62)
    yellow = (0x9A8A24, 0xB8A432, 0xD0BC44, 0xE4D262, 0xF2E48C)
    blush = (0x9A3A1A, 0xB8481E, 0xD05A28, 0xE07A3C, 0xF0A060)
    red = (0x7A1414, 0x9C1E1A, 0xC02A22, 0xDC4432, 0xF07A5A)
    for i, (size, tones, outline, cheek) in enumerate(((2.1, green, 0x3A5A14, None), (2.8, green, 0x3A5A14, None), (3.4, yellow, 0x6A4A1A, blush), (3.9, red, 0x5A0E0E, None))):
        im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        cx, top = 8.0, 5.6
        cy = top + size
        inside = {}
        for y in range(16):
            for x in range(16):
                dx, dy = (x + 0.5 - cx) / size, (y + 0.5 - cy) / size
                d = math.hypot(dx / (1 - 0.12 * dy), dy * 1.02)
                if d <= 1 and not (abs(x + 0.5 - cx) < 0.6 and dy < -0.78):   # a dip where the stem goes in
                    h = math.sqrt(max(0.0, 1 - d * d))
                    inside[(x, y)] = dx * light[0] + dy * light[1] + h * light[2]
        for (x, y), lit in inside.items():
            j = max(0, min(4, int((lit * 0.6 + 0.45) * 5)))
            c = cheek[j] if cheek and x + 0.5 - cx > -1 and lit < 0.85 else tones[j]
            if any((x + a, y + b) not in inside for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                c = outline
            im.putpixel((x, y), rgb(c))
        hx, hy = int(cx - size * 0.45), int(cy - size * 0.45)
        if size > 2 and (hx, hy) in inside:
            im.putpixel((hx, hy), rgb(0xFFFFF0))
        if size > 2.6 and (hx + 1, hy) in inside:
            im.putpixel((hx + 1, hy), rgb(tones[-1]))
        for y in range(int(top + 0.8)):
            im.putpixel((8, y), rgb(0x6A4428 if y % 3 else 0x4E3018))
        if size > 2.4:
            im.putpixel((7, int(top + 0.5)), rgb(0x4E3018))
        for x, y, c in ((9, 2, 0x3E7A26), (10, 2, 0x5E9E36), (11, 1, 0x5E9E36), (10, 1, 0x7CBC4A), (12, 1, 0x3E7A26), (11, 2, 0x3E7A26), (9, 3, 0x2E5E1C)):
            im.putpixel((x, y), rgb(c))   # a leaf
        im.save(k.TX + f'block/hanging_apple_{i}.png')
    skins = ((red + (0xF8A080,), 0.04, (0xE8C060,)),
             ((0x6A2A16, 0x8A3A1C, 0xA24A22, 0xB86030, 0xC87A44), 0.22, (0x5A3A1E, 0x7A5A2E)),
             ((0x3A2A1A, 0x4A3820, 0x5A4628, 0x6A5634, 0x7A6440), 0.3, (0xC8C0A0, 0x8A7A5A, 0x2A2014)))
    for i, (skin, share, spots) in enumerate(skins):
        im = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16):
                c = skin[max(0, min(len(skin) - 1, round(3.2 - 1.6 * (x - 5) / 5 - 1.6 * (y - 5) / 5 + 0.6 * (r.random() - 0.5))))]
                if r.random() < share:
                    c = spots[r.randrange(len(spots))]   # freckles on a fresh one, brown and then mould on the older ones
                im.putpixel((x, y), rgb(c))
        im.putpixel((7, 7), rgb(0x4E3018))
        im.save(k.TX + f'block/fallen_apple_{i}.png')


def items_art(k, r):
    from outdoors_pixels import SPRITES, cooked
    for name, (rows, pal) in SPRITES.items():
        k.pixels(rows, pal).save(k.TX + f'item/{name}.png')
        if name in ('perch', 'burbot'):
            k.pixels(*cooked(rows, pal)).save(k.TX + f'item/cooked_{name}.png')


def particles(k, r):
    tx = k.TX
    for i, rows in enumerate((["................", "................", "................", "................", "................", "................",
                               ".....kkkk.......", "...kkwwwwkk..kk.", "..kewwswwwwkkwk.", "...kkwwwwkk..kk.", ".....kkkk.......", "................",
                               "................", "................", "................", "................"],
                              ["................", "................", "................", "................", "................", "................",
                               "................", "....kkkkk....k..", "..kkewwswwkkkwk.", "....kkkkk....k..", "................", "................",
                               "................", "................", "................", "................"])):
        k.pixels(rows, dict(k=0x5A6A72, w=0xB8C6CC, s=0xE8F0F2, e=0x111111)).save(tx + f'particle/leaping_fish_{i}.png')
    for i in range(4):
        im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        for x in range(16):
            for line in range(3):
                y = 4 + line * 4 + round(1.3 * math.sin(x * 0.6 + i * 1.5 + line * 2.0))
                a = int(70 * math.sin(math.pi * (x + 0.5) / 16))
                if 0 <= y < 16:
                    im.putpixel((x, y), (255, 252, 240, a))
        im.save(tx + f'particle/shimmer_{i}.png')
    k.w(k.A + 'particles/whirl_leaf.json', {"textures": [f"livingseasons:autumn_leaf_{i}" for i in range(3)]})
    k.w(k.A + 'particles/leaping_fish.json', {"textures": [f"livingseasons:leaping_fish_{i}" for i in range(2)]})
    k.w(k.A + 'particles/shimmer.json', {"textures": [f"livingseasons:shimmer_{i}" for i in range(4)]})
    # Steam over a hot spring grows from the same soft puffs as breath.
    k.w(k.A + 'particles/steam.json', {"textures": [f"livingseasons:breath_{i}" for i in range(6)]})


def misc(k, r):
    import os
    os.makedirs(k.TX + 'misc', exist_ok=True)
    # Hoarfrost: needles of rime in little clusters, more on the upper side.
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    for _ in range(70):
        cx, cy = r.randrange(32), r.randrange(32)
        for _ in range(r.randint(2, 5)):
            angle = r.uniform(0, math.tau)
            for step in range(r.randint(1, 4)):
                x, y = int(cx + math.cos(angle) * step) % 32, int(cy + math.sin(angle) * step) % 32
                im.putpixel((x, y), (255, 255, 255, r.randint(170, 240)))
    for y in range(32):
        for x in range(32):
            if im.getpixel((x, y))[3] == 0 and r.random() < 0.18:
                im.putpixel((x, y), (240, 248, 255, r.randint(60, 120)))
    im.save(k.TX + 'misc/hoarfrost.png')
    # Misty eyes: a milky veil, thick at the edges, clearer in the middle, with drops of condensation.
    size = 256
    n = noise(r, size // 4, size // 4, 6)
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    px = im.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x - size / 2) / (size / 2), (y - size / 2) / (size / 2)
            edge = min(1.0, math.hypot(dx, dy * 1.1))
            a = 120 + 110 * edge ** 1.5 + 30 * (n[y // 4][x // 4] - 0.5)
            px[x, y] = (238, 242, 246, max(0, min(255, int(a))))
    # Many small drops of condensation, more of them towards the edges: each a little clearer than the mist,
    # with a bright point where the light falls on it and a faint shadow on the other side.
    for _ in range(520):
        cx, cy = r.uniform(0, size), r.uniform(0, size)
        edge = min(1.0, math.hypot((cx - size / 2) / (size / 2), (cy - size / 2) / (size / 2)))
        if r.random() > 0.35 + 0.65 * edge:
            continue
        rad = r.uniform(0.7, 1.4) + 1.2 * r.random() ** 3
        for y in range(int(cy - rad - 1), int(cy + rad + 2)):
            for x in range(int(cx - rad - 1), int(cx + rad + 2)):
                if 0 <= x < size and 0 <= y < size:
                    ddx, ddy = (x + 0.5 - cx) / rad, (y + 0.5 - cy) / rad
                    d = math.hypot(ddx, ddy)
                    if d < 1.0:
                        c = px[x, y]
                        lit = -(ddx + ddy) * 0.7
                        if lit > 0.45 and d > 0.35:
                            px[x, y] = (255, 255, 255, min(255, c[3] + 50))
                        elif lit < -0.4 and d > 0.5:
                            px[x, y] = (200, 206, 214, int(c[3] * 0.9))
                        else:
                            px[x, y] = (246, 248, 252, int(c[3] * 0.78))
    im.save(k.TX + 'misc/lens_fog.png')


# ---------------------------------------------------------------- models and block states

def models(k):
    M, B, w = k.M, k.B, k.w
    A = k.A
    # Glaze: a sheet one dot thick.
    # Three pictures, each turned four ways at random, so that a field of it shows no pattern.
    for i in range(3):
        name = 'glaze' if i == 0 else f'glaze_{i}'
        w(M + f'block/{name}.json', {"parent": "minecraft:block/block", "textures": {"glaze": B + name, "particle": B + "glaze"},
                                     "elements": [{"from": [0, 0, 0], "to": [16, 1, 16], "faces": {
                                         "up": {"texture": "#glaze"}, "down": {"texture": "#glaze", "cullface": "down"},
                                         **{side: {"texture": "#glaze", "uv": [0, 15, 16, 16], "cullface": side} for side in ("north", "south", "west", "east")}}}]})
    w(A + 'blockstates/glaze.json', {"variants": {"": [{"model": B + ('glaze' if i == 0 else f'glaze_{i}'), **({"y": turn} if turn else {})}
                                                        for i in range(3) for turn in (0, 90, 180, 270)]}})
    # Snow bricks, and their stairs and slab.
    w(M + 'block/snow_bricks.json', {"parent": "minecraft:block/cube_all", "textures": {"all": B + "snow_bricks"}})
    w(A + 'blockstates/snow_bricks.json', {"variants": {"": {"model": B + "snow_bricks"}}})
    tex = {"bottom": B + "snow_bricks", "top": B + "snow_bricks", "side": B + "snow_bricks"}
    for kind in ("stairs", "inner_stairs", "outer_stairs"):
        w(M + f'block/snow_brick_{kind}.json', {"parent": f"minecraft:block/{kind}", "textures": tex})
    w(M + 'block/snow_brick_slab.json', {"parent": "minecraft:block/slab", "textures": tex})
    w(M + 'block/snow_brick_slab_top.json', {"parent": "minecraft:block/slab_top", "textures": tex})
    w(A + 'blockstates/snow_brick_slab.json', {"variants": {"type=bottom": {"model": B + "snow_brick_slab"}, "type=top": {"model": B + "snow_brick_slab_top"},
                                                            "type=double": {"model": B + "snow_bricks"}}})
    w(A + 'blockstates/snow_brick_stairs.json', {"variants": stairs(B + "snow_brick_")})
    # Hot spring stone.
    w(M + 'block/hot_spring_stone.json', {"parent": "minecraft:block/cube_all", "textures": {"all": B + "hot_spring_stone"}})
    w(A + 'blockstates/hot_spring_stone.json', {"variants": {"": {"model": B + "hot_spring_stone"}}})
    # Meltwater: a film of running water, its stream facing downhill.
    w(M + 'block/meltwater.json', {"parent": "minecraft:block/block", "textures": {"water": "minecraft:block/water_flow", "particle": "minecraft:block/water_still"},
                                   "elements": [{"from": [0, 0.1, 0], "to": [16, 0.4, 16], "shade": False, "faces": {
                                       "up": {"texture": "#water", "uv": [0, 0, 16, 16], "tintindex": 0}}}]})
    w(A + 'blockstates/meltwater.json', {"variants": {f"facing={f}": dict({"model": B + "meltwater"}, **({"y": y} if y else {}))
                                                      for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270))}})
    # Apples.
    for i in range(4):
        w(M + f'block/hanging_apple_{i}.json', {"parent": "minecraft:block/cross", "textures": {"cross": B + f"hanging_apple_{i}"}})
    w(A + 'blockstates/hanging_apple.json', {"variants": {f"ripe={i}": {"model": B + f"hanging_apple_{i}"} for i in range(4)}})
    for i in range(3):
        faces = {side: {"texture": "#apple", "uv": [5, 5, 11, 10]} for side in ("north", "south", "west", "east")}
        faces["up"] = {"texture": "#apple", "uv": [5, 5, 11, 11]}
        faces["down"] = {"texture": "#apple", "uv": [5, 5, 11, 11], "cullface": "down"}
        w(M + f'block/fallen_apple_{i}.json', {"parent": "minecraft:block/block", "textures": {"apple": B + f"fallen_apple_{i}", "particle": B + f"fallen_apple_{i}"},
                                               "elements": [{"from": [5, 0, 5], "to": [11, 5 - i, 11], "faces": faces},
                                                            {"from": [7.5, 5 - i, 7.5], "to": [8.5, 6.5 - i, 8.5], "faces": {
                                                                s: {"texture": "#apple", "uv": [7, 7, 8, 8]} for s in ("north", "south", "west", "east", "up")}}]})
    w(A + 'blockstates/fallen_apple.json', {"variants": {f"rot={i}": {"model": B + f"fallen_apple_{i}"} for i in range(3)}})
    # The sleeping bag, made for a bag whose head lies to the north.
    bag = lambda x0, y0, z0, x1, y1, z1, t: {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {
        s: {"texture": t, "uv": [0, 0, 16, 16] if s in ("up", "down") else [0, 13, 16, 16]} for s in ("north", "south", "west", "east", "up", "down")}}
    w(M + 'block/sleeping_bag_head.json', {"parent": "minecraft:block/block", "textures": {"bag": B + "sleeping_bag", "pillow": B + "sleeping_bag_pillow",
                                                                                          "particle": B + "sleeping_bag"},
                                           "elements": [bag(1, 0, 1, 15, 3, 16, "#bag"), bag(2, 3, 2, 14, 5, 7, "#pillow")]})
    w(M + 'block/sleeping_bag_foot.json', {"parent": "minecraft:block/block", "textures": {"bag": B + "sleeping_bag", "particle": B + "sleeping_bag"},
                                           "elements": [bag(1, 0, 0, 15, 3, 15, "#bag"), bag(1, 3, 10, 15, 4, 15, "#bag")]})
    w(A + 'blockstates/sleeping_bag.json', {"variants": {f"facing={f},part={p}": dict({"model": B + f"sleeping_bag_{p}"}, **({"y": y} if y else {}))
                                                         for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)) for p in ("head", "foot")}})
    # The weather vane's post and its cross of the four winds; the arrow is drawn turning.
    bar = lambda x0, y0, z0, x1, y1, z1: {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {
        s: {"texture": "#iron"} for s in ("north", "south", "west", "east", "up", "down")}}
    w(M + 'block/weather_vane.json', {"parent": "minecraft:block/block", "textures": {"iron": B + "weather_vane", "particle": B + "weather_vane"},
                                      "elements": [bar(6, 0, 6, 10, 1, 10), bar(7.5, 1, 7.5, 8.5, 15, 8.5), bar(2, 11, 7.75, 14, 11.5, 8.25),
                                                   bar(7.75, 11, 2, 8.25, 11.5, 14), bar(1.5, 10.5, 7.5, 2.5, 12, 8.5), bar(13.5, 10.5, 7.5, 14.5, 12, 8.5),
                                                   bar(7.5, 10.5, 1.5, 8.5, 12, 2.5), bar(7.5, 10.5, 13.5, 8.5, 12, 14.5)]})
    w(A + 'blockstates/weather_vane.json', {"variants": {"": {"model": B + "weather_vane"}}})
    # Items.
    for name in ("snow_bricks", "snow_brick_stairs", "snow_brick_slab", "hot_spring_stone"):
        w(M + f'item/{name}.json', {"parent": B + name})
    for name in ("skates", "thermos", "sleeping_bag", "weather_vane", "ice_cream", "iced_compote", "perch", "cooked_perch", "burbot", "cooked_burbot"):
        k.item(name)


def stairs(prefix):
    """The block states of stairs, as the game writes them for its own."""
    variants = {}
    turn = {"east": 0, "south": 90, "west": 180, "north": 270}
    for facing, y in turn.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                model = prefix + ("stairs" if shape == "straight" else "inner_stairs" if shape.startswith("inner") else "outer_stairs")
                rot = y
                if shape in ("inner_left", "outer_left"):
                    rot = (y + 270) % 360
                if half == "top" and shape != "straight":
                    rot = (rot + 90) % 360
                v = {"model": model}
                if half == "top":
                    v["x"] = 180
                if rot:
                    v["y"] = rot
                if half == "top" or rot:
                    v["uvlock"] = True
                variants[f"facing={facing},half={half},shape={shape}"] = v
    return variants


# ---------------------------------------------------------------- loot, recipes, tags

def data(k):
    D, w, tag = k.D, k.w, k.tag
    for name in ("snow_bricks", "snow_brick_stairs", "hot_spring_stone", "weather_vane"):
        w(D + f'loot_table/blocks/{name}.json', k.one(LS + name))
    w(D + 'loot_table/blocks/snow_brick_slab.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": LS + "snow_brick_slab",
        "functions": [{"function": "minecraft:set_count", "count": 2, "conditions": [{"condition": "minecraft:block_state_property", "block": LS + "snow_brick_slab",
                                                                                      "properties": {"type": "double"}}]}]}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    w(D + 'loot_table/blocks/sleeping_bag.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": LS + "sleeping_bag"}],
        "conditions": [{"condition": "minecraft:block_state_property", "block": LS + "sleeping_bag", "properties": {"part": "head"}},
                       {"condition": "minecraft:survives_explosion"}]}]})
    w(D + 'loot_table/blocks/hanging_apple.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:apple"}],
        "conditions": [{"condition": "minecraft:any_of", "terms": [{"condition": "minecraft:block_state_property", "block": LS + "hanging_apple",
                                                                    "properties": {"ripe": str(i)}} for i in (2, 3)]}]}]})
    w(D + 'loot_table/blocks/fallen_apple.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:apple"}],
        "conditions": [{"condition": "minecraft:any_of", "terms": [{"condition": "minecraft:block_state_property", "block": LS + "fallen_apple",
                                                                    "properties": {"rot": str(i)}} for i in (0, 1)]}]}]})
    more(k, k.T + 'mineable/shovel.json', [LS + n for n in ("snow_bricks", "snow_brick_stairs", "snow_brick_slab")])
    more(k, k.T + 'mineable/pickaxe.json', [LS + "hot_spring_stone", LS + "weather_vane"])
    more(k, k.T + 'stairs.json', [LS + "snow_brick_stairs"])
    more(k, k.T + 'slabs.json', [LS + "snow_brick_slab"])
    more(k, k.T + 'beds.json', [LS + "sleeping_bag"])
    more(k, 'data/minecraft/tags/item/stairs.json', [LS + "snow_brick_stairs"])
    more(k, 'data/minecraft/tags/item/slabs.json', [LS + "snow_brick_slab"])
    more(k, 'data/minecraft/tags/item/fishes.json', [LS + n for n in ("perch", "cooked_perch", "burbot", "cooked_burbot")])
    w(D + 'tags/item/perishable.json', k.loose(["minecraft:" + n for n in ("beef", "porkchop", "chicken", "mutton", "rabbit", "cod", "salmon")]
                                               + [LS + n for n in ("perch", "burbot")], ["#c:foods/raw_meat", "#c:foods/raw_fish"]))
    w(D + 'tags/item/keeps_food_cool.json', tag(["minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:snow_block", "minecraft:snowball",
                                                 LS + "icicle"]))
    w(D + 'tags/block/insulates_ice.json', tag(["#minecraft:ice", "minecraft:snow_block", "minecraft:hay_block", "#minecraft:wool", "#minecraft:dirt", LS + "snow_bricks"]))
    # Igloos left on the snowy plains.
    w(D + 'worldgen/configured_feature/igloo.json', {"type": LS + "igloo", "config": {}})
    w(D + 'worldgen/placed_feature/igloo.json', {"feature": LS + "igloo", "placement": [
        {"type": "minecraft:rarity_filter", "chance": 90}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
    # The hot springs of the mountains.
    w(D + 'worldgen/configured_feature/hot_spring.json', {"type": LS + "hot_spring", "config": {}})
    w(D + 'worldgen/placed_feature/hot_spring.json', {"feature": LS + "hot_spring", "placement": [
        {"type": "minecraft:rarity_filter", "chance": 26}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
    # Recipes.
    shaped = lambda name, pattern, key, count, hint: (w(D + f'recipe/{name}.json', {"type": "minecraft:crafting_shaped", "category": "building" if "snow" in name else "misc",
        "pattern": pattern, "key": {c: ({"tag": v[1:]} if v[0] == '#' else {"item": v}) for c, v in key.items()}, "result": {"id": LS + name, "count": count}}),
        k.unlock(name, hint))
    shaped("snow_bricks", ["SS", "SS"], {"S": "minecraft:snow_block"}, 4, "minecraft:snow_block")
    shaped("snow_brick_stairs", ["B  ", "BB ", "BBB"], {"B": LS + "snow_bricks"}, 4, LS + "snow_bricks")
    shaped("snow_brick_slab", ["BBB"], {"B": LS + "snow_bricks"}, 6, LS + "snow_bricks")
    k.recipe("skates", ["L L", "L L", "I I"], {"L": "minecraft:leather", "I": "minecraft:iron_ingot"}, "minecraft:leather")
    k.recipe("thermos", [" I ", "IBI", " I "], {"I": "minecraft:iron_ingot", "B": "minecraft:glass_bottle"}, "minecraft:iron_ingot")
    k.recipe("sleeping_bag", ["WWW", "LLL"], {"W": "#minecraft:wool", "L": "minecraft:leather"}, "#minecraft:wool")
    k.recipe("weather_vane", [" C ", "CIC", " S "], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "S": "minecraft:stick"}, "minecraft:copper_ingot")
    w(D + 'recipe/ice_cream.json', {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [{"item": "minecraft:milk_bucket"},
        {"item": "minecraft:sugar"}, {"item": "minecraft:ice"}, {"item": "minecraft:wheat"}], "result": {"id": LS + "ice_cream", "count": 3}})
    k.unlock("ice_cream", "minecraft:ice")
    k.shapeless("iced_compote", [{"item": "minecraft:glass_bottle"}, {"item": "minecraft:sweet_berries"}, {"item": "minecraft:apple"}, {"item": "minecraft:sugar"},
                                 {"item": "minecraft:ice"}], "minecraft:ice")
    for fish in ("perch", "burbot"):
        for kind, time, suffix in (("smelting", 200, ""), ("smoking", 100, "_from_smoking"), ("campfire_cooking", 600, "_from_campfire_cooking")):
            w(D + f'recipe/cooked_{fish}{suffix}.json', {"type": "minecraft:" + kind, "category": "food", "ingredient": {"item": LS + fish},
                                                        "result": {"id": LS + "cooked_" + fish}, "experience": 0.35, "cookingtime": time})
        k.unlock("cooked_" + fish, LS + fish)


# ---------------------------------------------------------------- words

def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    for key, en, uk in (
            ("block.livingseasons.glaze", "Glaze", "Ожеледь"), ("block.livingseasons.snow_bricks", "Snow Bricks", "Снігові цеглини"),
            ("block.livingseasons.snow_brick_stairs", "Snow Brick Stairs", "Сходи зі снігових цеглин"),
            ("block.livingseasons.snow_brick_slab", "Snow Brick Slab", "Плита зі снігових цеглин"),
            ("block.livingseasons.hot_spring_stone", "Hot Spring Stone", "Камінь гарячого джерела"),
            ("block.livingseasons.meltwater", "Meltwater Stream", "Струмок талої води"),
            ("block.livingseasons.hanging_apple", "Apple on the Tree", "Яблуко на дереві"), ("block.livingseasons.fallen_apple", "Fallen Apple", "Падалиця"),
            ("block.livingseasons.sleeping_bag", "Sleeping Bag", "Спальник"), ("block.livingseasons.weather_vane", "Weather Vane", "Флюгер"),
            ("item.livingseasons.skates", "Skates", "Ковзани"), ("item.livingseasons.thermos", "Thermos", "Термос"),
            ("item.livingseasons.ice_cream", "Ice Cream", "Морозиво"), ("item.livingseasons.iced_compote", "Iced Compote", "Компот з льодом"),
            ("item.livingseasons.perch", "Perch", "Окунь"), ("item.livingseasons.cooked_perch", "Cooked Perch", "Смажений окунь"),
            ("item.livingseasons.burbot", "Burbot", "Минь"), ("item.livingseasons.cooked_burbot", "Cooked Burbot", "Смажений минь"),
            ("entity.livingseasons.ice_floe", "Ice Floe", "Крижина"),
            ("tag.item.livingseasons.perishable", "Perishable Food", "Їжа, що псується"),
            ("tag.item.livingseasons.keeps_food_cool", "Keeps Food Cool", "Холодить їжу"),
            ("livingseasons.thermos.sips", "%s: %s of %s hot sips", "%s: %s з %s гарячих ковтків"),
            ("livingseasons.thermos.empty", "Empty", "Порожній"),
            ("livingseasons.thermos.fill", "Hold hot tea in the other hand to pour it in. It stays hot all day.",
             "Тримай гарячий чай у другій руці, щоб налити. У термосі він гарячий цілий день."),
            ("livingseasons.thermos.tea_cooled", "A bottle of tea has gone cold in the frost. A thermos would keep it hot.",
             "Пляшка чаю вистигла на морозі. У термосі він лишився б гарячим."),
            ("livingseasons.sleeping_bag.no_spawn", "A sleeping bag keeps you warm, but you will still wake up at home after dying.",
             "Спальник гріє, але після смерті ти й далі прокинешся вдома."),
            ("livingseasons.sleeping_bag.not_here", "This is no place for sleeping.", "Тут не поспиш."),
            ("livingseasons.food_spoiled", "Some food has gone bad in the heat. Ice in the bag keeps it fresh.",
             "Частина їжі зіпсувалася від спеки. Лід у торбі тримає її свіжою."),
            ("livingseasons.look.temperature", "Here: %s °C", "Тут: %s °C"),
            ("livingseasons.look.warms", "Gives warmth: %s", "Гріє: %s"), ("livingseasons.look.cools", "Gives cold: %s", "Холодить: %s"),
            ("livingseasons.look.apple.0", "A small green apple", "Маленьке зелене яблучко"), ("livingseasons.look.apple.1", "Green, growing", "Зелене, ще росте"),
            ("livingseasons.look.apple.2", "Turning red, can be picked", "Червоніє, можна зірвати"), ("livingseasons.look.apple.3", "Ripe", "Стигле"),
            ("livingseasons.look.fallen_apple.0", "Fresh", "Свіже"), ("livingseasons.look.fallen_apple.1", "Going brown", "Буріє"),
            ("livingseasons.look.fallen_apple.2", "Rotten", "Гниле"),
            ("livingseasons.look.glaze", "Slippery!", "Слизько!"), ("livingseasons.look.igloo", "An igloo: warm inside", "Іглу: всередині тепло"),
            ("config.jade.plugin_livingseasons.temperature", "Living Seasons: blocks", "Живі пори року: блоки"),
            ("config.jade.plugin_livingseasons.temperature_around", "Living Seasons: animals", "Живі пори року: тварини"),
    ):
        b(key, en, uk)
    info = {
        "snow_bricks": ("Use a shovel on a block of snow to cut it into snow bricks right where it stands. Build an igloo of them: inside it stays warm even in a blizzard, also with a torch. The walls melt when it thaws outside, or right beside a fire.",
                        "Застосуй лопату до блоку снігу, і він стане сніговими цеглинами просто на місці. Збудуй із них іглу: всередині тепло навіть у хуртовину, і смолоскип можна. Стіни тануть, коли надворі відлига, або просто біля вогню."),
        "skates": ("Wear skates in the clothes window instead of boots. On ice they glide fast and far, but a sharp turn at full speed can put you on the ice. Off the ice you wobble along slowly.",
                   "Ковзани вдягають у вікні одягу замість взуття. Льодом вони мчать швидко й далеко, але різкий поворот на повній швидкості може закінчитися падінням. Поза льодом ідеш повільно, похитуючись."),
        "perch": ("Perch and burbot bite only under the ice. Break a block of river ice with a pickaxe and cast your rod into the hole. They bite best at dawn and at dusk.",
                  "Окунь і минь клюють лише з-під льоду. Розбий кайлом блок річкового льоду й закинь вудку в ополонку. Найкраще клює на світанку й увечері."),
        "burbot": ("Burbot and perch bite only under the ice: fish through a hole in river ice. In the hole, and at dawn and dusk, the fish come twice as fast.",
                   "Минь і окунь клюють лише з-під льоду: лови в ополонці. В ополонці, а також на світанку й увечері, риба підходить удвічі швидше."),
        "hot_spring_stone": ("Hot springs lie high in the mountains: pools of warm water in a rim of this pale stone, steaming in the cold. A bath there warms you through, and the water never freezes. Take the stone home for a hot pool of your own.",
                             "Гарячі джерела бувають високо в горах: озерця теплої води в обідку з цього світлого каменю, що парують на морозі. Купіль там зігріває до кісток, і вода ніколи не замерзає. Забери камінь додому — буде своя гаряча купіль."),
        "thermos": ("Hot tea in a bottle goes cold in the frost. Pour it into a thermos: hold the thermos and hot tea in the other hand, and use it. Two bottles fill it, for four hot sips that stay hot all day.",
                    "Гарячий чай у пляшці на морозі вистигає. Перелий його в термос: тримай термос, а гарячий чай у другій руці, і застосуй. Дві пляшки наповнюють його на чотири ковтки, що лишаються гарячими цілий день."),
        "sleeping_bag": ("Roll it out anywhere and sleep through the night like in a bed, warm in the coldest frost. It does not change where you wake up after dying.",
                         "Розстели будь-де й проспи ніч, як у ліжку, у теплі навіть у найлютіший мороз. Місце, де ти прокидаєшся після смерті, він не змінює."),
        "weather_vane": ("The arrow turns its head into the wind, and trembles when it is strong. Put it on a roof where the wind gets at it.",
                         "Стрілка повертається головою туди, звідки дме вітер, і тремтить, коли він сильний. Постав на дах, де його обдуває."),
        "ice_cream": ("Kept ice makes cold treats in summer: ice cream and iced compote cool you down and help against the heat.",
                      "Збережений лід улітку стає холодними ласощами: морозиво й компот з льодом охолоджують і рятують від спеки."),
        "apple": ("Some oaks are apple trees. They blossom white and pink in late spring, small green apples hang on them in summer and redden towards autumn. Pick them when they are red, or gather them from the ground before they rot.",
                  "Деякі дуби — яблуні. Наприкінці весни вони цвітуть біло-рожевим, улітку на них висять зелені яблучка, що червоніють до осені. Зривай їх червоними або збирай падалицю, поки не згнила."),
        "ice": ("In summer ice melts in the warmth. It keeps in an ice house: in a dark cellar, or packed among other ice, snow, straw, wool or earth. Ice in the bag also keeps food fresh in the heat.",
                "Улітку лід тане в теплі. Він зберігається в льодовні: у темному льоху або впритул до іншого льоду, снігу, соломи, вовни чи землі. Лід у торбі ще й тримає їжу свіжою в спеку."),
    }
    for name, (en, uk) in info.items():
        b('livingseasons.info.' + name, en, uk)
    setting(k, 'appleTrees', 'Apple Trees', 'Яблуні', 'Some oaks blossom in spring, bear apples in summer and drop them in autumn.',
            'Деякі дуби навесні цвітуть, улітку родять яблука, а восени їх скидають.')
    setting(k, 'freezingRain', 'Freezing Rain', 'Ожеледь', 'Before and after the winter rain sometimes freezes as it falls, glazing everything with slippery ice.',
            'Перед зимою й після неї дощ часом замерзає на льоту і вкриває все слизькою кіркою.')
    setting(k, 'thawStreams', 'Thaw Streams and Floes', 'Струмки й льодохід', 'Meltwater runs down sunny slopes in the thaw, and river ice breaks into floes that drift away.',
            'У відлигу зі схилів біжать струмки, а річковий лід ламається на крижини, що пливуть геть.')
    setting(k, 'winterWolves', 'Winter Wolves', 'Зимові вовки', 'On winter nights hungry wolves come in packs to the edge of villages, after the sheep and the hens.',
            'Зимовими ночами голодні вовки зграями підходять до сіл, за вівцями й курми.')
    setting(k, 'foodSpoils', 'Food Spoils in the Heat', 'Їжа псується в спеку', 'Raw meat and fish in the inventory go bad on hot days, unless ice keeps them cool. For a harder game.',
            'Сире м\'ясо й риба в інвентарі псуються в спеку, якщо їх не холодить лід. Для складнішої гри.')


def feats(k):
    a = lambda *args, **kw: advancement(k, *args, **kw)
    a('skates', 'first_snow', LS + 'skates', ('Gliding', 'Make a pair of skates'), ('На ковзанах', 'Зроби ковзани'), has(LS + 'skates'))
    a('fall_on_ice', 'skates', 'minecraft:ice', ('Kissed the Ice', 'Fall on the ice turning too sharply on skates'),
      ('Поцілував лід', 'Впади на льоду, різко повернувши на ковзанах'), happened('fall_on_ice'), hidden=True)
    a('ice_fishing', 'first_snow', LS + 'burbot', ('Through the Ice', 'Catch a fish through a hole in the ice'),
      ('Підлідна риболовля', 'Злови рибу в ополонці'), has(LS + 'perch'), has(LS + 'burbot'))
    a('igloo', 'first_snow', LS + 'snow_bricks', ('Snow House', 'Cut snow bricks with a shovel'), ('Сніговий дім', 'Наріж лопатою снігових цеглин'),
      has(LS + 'snow_bricks'))
    a('hot_spring', 'first_snow', LS + 'hot_spring_stone', ('Warm Bath in the Frost', 'Bathe in a hot spring while it freezes outside'),
      ('Тепла купіль на морозі', 'Скупайся в гарячому джерелі, коли надворі мороз'), happened('hot_spring'), frame='goal')
    a('thermos', 'tea', LS + 'thermos', ('Still Hot', 'Drink hot tea from a thermos'), ('Ще гарячий', 'Випий гарячого чаю з термоса'), happened('thermos'))
    a('ice_cream', 'tea', LS + 'ice_cream', ('Winter in Summer', 'Eat ice cream'), ('Зима влітку', "З'їж морозиво"), consumed(LS + 'ice_cream'))
    a('apple_picked', 'leaf_pile', 'minecraft:apple', ('Orchard', 'Pick a ripe apple from an apple tree'), ('Сад', 'Зірви стигле яблуко з яблуні'),
      happened('apple_picked'))


def pages(k):
    book(k, [chapter('outdoors', 45, LS + 'skates', ('Out in the Open', 'Просто неба'), [
        page('freezing_rain', 'minecraft:ice', ('Freezing rain', 'Ожеледь'), ['first_frosts', 'first_thaw'],
             text('Just before the winter and just after it, rain sometimes falls on frozen ground and freezes as it lands. A glassy **glaze** covers the ground, roofs and treetops: it is as slippery as ice, the trees tinkle in the wind, and now and then a branch snaps under its ice.',
                  'Перед самою зимою й одразу після неї дощ часом падає на мерзлу землю й замерзає. Скляна **ожеледь** вкриває землю, дахи й крони: слизько, як на льоду, дерева дзеленчать на вітрі, а гілки часом ламаються під кригою.'),
             tip('The glaze melts as soon as it thaws.', 'Ожеледь тане, щойно потеплішає.')),
        page('frost_morning', 'minecraft:oak_fence', ('Hoarfrost and the halo', 'Іній і гало'), ['first_frosts', 'early_winter', 'deep_winter'],
             text('After a clear frosty night the grass, the leaves and the fences are white with **hoarfrost**. It melts as the sun rises, later under a grey sky.',
                  'Після ясної морозної ночі трава, листя й паркани білі від **інею**. Він тане, коли сходить сонце, а під сірим небом пізніше.'),
             text('In a hard frost the air is full of ice: a ring stands around the sun or the moon, bright **false suns** beside a low sun, and tiny crystals glitter in the still air.',
                  'У лютий мороз повітря повне криги: довкола сонця чи місяця стоїть кільце, біля низького сонця сяють **несправжні сонця**, а в тихому повітрі блищать крихітні кристалики.'),
             text('Window frost grows through the night and thaws by a stove inside. In a quiet snowfall everything sounds softer. Coming in from the frost, your eyes mist over for a moment.',
                  'Візерунки на вікнах ростуть за ніч і відтають біля грубки. У тихий снігопад усе звучить м\'якше. Коли заходиш із морозу в тепло, очі на мить запотівають.')),
        page('igloo', LS + 'snow_bricks', ('Igloo', 'Іглу'), ['early_winter', 'deep_winter'],
             text('Use a **shovel** on a block of snow, and it becomes **snow bricks** right where it stands. Four snow blocks also make four bricks.',
                  'Застосуй **лопату** до блоку снігу, і він стане **сніговими цеглинами** просто на місці. Із чотирьох блоків снігу теж виходить чотири цеглини.'),
             recipe(LS + 'snow_bricks'),
             text('A room walled with snow bricks keeps your warmth in: an **igloo** is warm even in a blizzard. A torch inside does no harm; the walls melt only when it thaws outside or right beside a fire.',
                  'Кімната зі снігових стін тримає тепло: в **іглу** тепло навіть у хуртовину. Смолоскип усередині не шкодить; стіни тануть лише у відлигу або просто біля вогню.'),
             tip('Snow brick stairs and slabs round off a dome, and a block of ice makes a window. On the snowy plains you may come upon an igloo someone left behind: small, with ice windows, or big with a side room, and a sleeping bag inside.',
                 'Сходинки й плити зі снігових цеглин заокруглюють купол, а брила льоду стає вікном. На сніжних рівнинах часом трапляється покинуте кимось іглу: маленьке, з крижаними вікнами або велике з бічною кімнаткою, а всередині спальник.')),
        page('skates', LS + 'skates', ('Skates and thin ice', 'Ковзани й тонкий лід'), ['early_winter', 'deep_winter'],
             recipe(LS + 'skates'),
             text('Wear skates in the [clothes window](wardrobe) instead of boots. On ice they glide fast and far, but a sharp turn at full speed can put you on the ice.',
                  'Ковзани вдягають у [вікні одягу](wardrobe) замість взуття. Льодом вони мчать швидко й далеко, але різкий поворот на повній швидкості може закінчитися падінням.'),
             tip('New ice in late autumn and old ice in the thaw is **thin**: it creaks and cracks under anyone on it, sooner under heavy armour. Sneak to spread your weight.',
                 'Молодий лід пізньої осені й старий лід у відлигу **тонкий**: він тріщить під будь-ким, а під важкою бронею швидше. Присядь, щоб розподілити вагу.')),
        page('ice_fishing', LS + 'burbot', ('Ice fishing', 'Підлідна риболовля'), ['early_winter', 'deep_winter'],
             text('Break a block of river ice with a pickaxe and cast your rod into the hole. **Perch** and **burbot** bite only under the ice, and in a hole the fish come twice as fast.',
                  'Розбий кайлом блок річкового льоду й закинь вудку в ополонку. **Окунь** і **минь** клюють лише з-під льоду, а в ополонці риба підходить удвічі швидше.'),
             items(LS + 'perch', LS + 'burbot'),
             tip('All year round fish bite best at dawn and at dusk, when they leap out of the still water.',
                 'Цілий рік риба найкраще клює на світанку й увечері, коли вистрибує з тихої води.')),
        page('hot_springs', LS + 'hot_spring_stone', ('Hot springs', 'Гарячі джерела'), ['deep_winter'],
             text('High in the mountains there are **hot springs**: pools of warm water in a rim of pale stone, steaming in the cold. A bath there warms you through, and the water never freezes.',
                  'Високо в горах бувають **гарячі джерела**: озерця теплої води в обідку зі світлого каменю, що парують на морозі. Купіль там зігріває до кісток, а вода ніколи не замерзає.'),
             text('Springs come in many shapes: one round pool, a few small ones side by side, pools stepping down one below the other, or a **geyser**, a mound of stone that every few minutes throws up a roaring column of water and steam.',
                  'Джерела бувають різні: одне кругле озерце, кілька маленьких поруч, озерця, що спускаються сходинками одне під одним, або **гейзер** — горбок каменю, що раз на кілька хвилин із ревом викидає стовп води й пари.'),
             tip('Bring the stone home and lay it under water for a hot pool of your own. Wet clothes freeze fast when you climb out!',
                 'Принеси камінь додому й поклади під воду — буде своя гаряча купіль. Тільки мокрий одяг, коли вийдеш, швидко замерзає!')),
        page('thaw', 'minecraft:water_bucket', ('The thaw', 'Відлига й льодохід'), ['first_thaw'],
             text('On sunny days of the thaw **meltwater** runs down the slopes below the snow, the steepest way, until it reaches flat ground or water.',
                  'Сонячними днями відлиги з-під снігу схилами біжать **струмки талої води**, найкрутішим шляхом, аж до рівнини чи води.'),
             text('When the river ice melts in spring, some of it breaks into **floes** that drift with the wind, grind against each other and melt away. You can jump on one and ride along.',
                  'Коли навесні тане річковий лід, частина його ламається на **крижини**, що пливуть за вітром, труться одна об одну й поволі тануть. На крижину можна застрибнути й попливти.')),
        page('orchard', 'minecraft:apple', ('Apple trees', 'Яблуні'), ['blossom', 'high_summer', 'golden_autumn'],
             text('Some oaks are **apple trees**. In late spring they blossom white and pink, in summer small green apples hang on them, and towards autumn they redden.',
                  'Деякі дуби — **яблуні**. Наприкінці весни вони цвітуть біло-рожевим, улітку на них висять зелені яблучка, а до осені вони червоніють.'),
             text('Pick them by hand once they turn red. In autumn they fall, more in a strong wind, and lie on the ground for a few days before they brown and rot.',
                  'Зривай їх рукою, щойно почервоніють. Восени вони падають, а в сильний вітер — ще частіше, і кілька днів лежать на землі, а потім буріють і гниють.')),
        page('autumn_life', 'minecraft:white_wool', ('Animals through the year', 'Тварини протягом року'), ['golden_autumn', 'deep_winter'],
             text('Hares and foxes put on a white coat for the winter. Sheep grow thick wool, so they give more in autumn. Hens lay much less in winter.',
                  'Зайці й лисиці на зиму вдягають білу шубку. Вівці обростають густою вовною, тож восени дають її більше. Кури взимку несуться значно рідше.'),
             tip('On winter nights hungry **wolves** come in packs to the edge of the villages, after the sheep and the hens. At dawn they go back into the woods.',
                 'Зимовими ночами голодні **вовки** зграями підходять до сіл, за вівцями й курми. На світанку вони повертаються в ліс.')),
        page('gear', LS + 'thermos', ('Thermos, sleeping bag, weather vane', 'Термос, спальник, флюгер'), ANY,
             recipe(LS + 'thermos'),
             text('Hot tea in a bottle goes cold in the frost. Hold a **thermos** with hot tea in the other hand and use it to pour the tea in: it stays hot all day.',
                  'Гарячий чай у пляшці на морозі вистигає. Тримай **термос**, а гарячий чай у другій руці, і застосуй, щоб налити: у термосі чай гарячий цілий день.'),
             recipe(LS + 'sleeping_bag'),
             text('A **sleeping bag** lets you sleep through the night anywhere, warm in any frost. It does not move the place where you wake up after dying.',
                  '**Спальник** дає проспати ніч будь-де, у теплі навіть у мороз. Місця, де прокидаєшся після смерті, він не змінює.'),
             recipe(LS + 'weather_vane'),
             text('A **weather vane** turns its arrow into the wind and trembles in a gale.', '**Флюгер** повертає стрілку проти вітру й тремтить у бурю.')),
        page('ice_house', 'minecraft:ice', ('Ice house', 'Льодовня'), ['high_summer'],
             text('In summer ice melts in the warmth. In an **ice house** it keeps: in a dark cellar, or packed tightly among other ice, snow, straw, wool or earth.',
                  'Улітку лід тане в теплі. У **льодовні** він зберігається: у темному льоху або щільно серед іншого льоду, снігу, соломи, вовни чи землі.'),
             recipe(LS + 'ice_cream'), recipe(LS + 'iced_compote'),
             tip('If food spoiling is on in the settings, ice in the bag keeps raw meat and fish fresh in the heat.',
                 'Якщо в налаштуваннях увімкнено псування їжі, лід у торбі тримає сире м\'ясо й рибу свіжими в спеку.')),
        page('summer_sky', 'minecraft:glowstone_dust', ('Hot days, storm nights', 'Спека й сухі грози'), ['high_summer', 'late_summer'],
             text('At midday in the heat the air trembles over sand and stone. On some hot summer nights a storm flashes far away on the horizon, and long after a soft rumble comes, without a drop of rain.',
                  'Опівдні в спеку над піском і каменем тремтить повітря. Декотрими гарячими літніми ночами на обрії далеко блискає гроза, а довго потім чути тихий гуркіт, і жодної краплі.'),
             text('In autumn a gust now and then whirls the fallen leaves up into a little turning column.', 'Восени порив вітру часом закручує опале листя в маленький вихорець.')),
    ])])


ANY = []
