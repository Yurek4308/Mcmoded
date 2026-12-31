"""1.14: the household and one's health. The tiled stove, the bath house stove, the drying rack and what hangs on it, the ice saw,
snow goggles, the birch whisk, hay, food put by for the winter, a cold and the strength after a steam bath, snow on the glass of
the goggles; models, recipes, tags, loot, sounds, words, settings, advancements and a chapter of the book. 16x pictures; 32x
and 64x come from hd_base."""
import json
import math
import random

from PIL import Image, ImageDraw, ImageFilter

from part_guide import advancement, book, chapter, happened, has, page, recipe, text, tip
from part_outdoors import more

LS = 'livingseasons:'
WINTER = ['first_frosts', 'early_winter', 'deep_winter', 'winter_thaw']
ALL_YEAR = ['first_thaw', 'spring', 'blossom', 'early_summer', 'high_summer', 'late_summer', 'indian_summer', 'golden_autumn'] + WINTER
FACINGS = {'north': 0, 'east': 90, 'south': 180, 'west': 270}


def build(k):
    textures(k)
    models(k)
    data(k)
    sounds(k)
    words(k)
    feats(k)
    pages(k)


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3]) + (c[3] if len(c) > 3 else 255,)


# ---------------------------------------------------------------- textures

def tiles(seed, ornament=True):
    """White glazed tiles, four of them, each with a blue flower in the middle, the joints grey."""
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16), rgb(0xEEEAE0))
    px = im.load()
    for y in range(16):
        for x in range(16):
            if x % 8 == 0 or y % 8 == 0:
                px[x, y] = rgb(0x9A968E)
            else:
                px[x, y] = shade(rgb(0xF2EEE4), 1.0 + r.uniform(-0.04, 0.03) - (0.05 if (x % 8 == 7 or y % 8 == 7) else 0.0))
    if ornament:
        for cx, cy in ((4, 4), (12, 4), (4, 12), (12, 12)):
            for dx, dy in ((0, -2), (0, 2), (-2, 0), (2, 0)):
                px[cx + dx, cy + dy] = rgb(0x3A62A8)
            for dx, dy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
                px[cx + dx, cy + dy] = rgb(0x5E84C4)
            px[cx, cy] = rgb(0xC8962E)
    return im


def stove_front(lit):
    im = tiles(3)
    px = im.load()
    # A little iron door low in the middle, with a window that glows when the fire burns.
    for y in range(8, 15):
        for x in range(4, 12):
            px[x, y] = rgb(0x2E2C2A if x in (4, 11) or y in (8, 14) else 0x3E3A36)
    for y in range(10, 13):
        for x in range(6, 10):
            px[x, y] = rgb((0xFFB040, 0xFF8A24, 0xE8601A)[(x + y) % 3]) if lit else rgb(0x1A1816)
    px[10, 11] = rgb(0xB0A898)
    return im


def stones(seed):
    """Round river stones heaped on each other, grey and brown, with dark gaps."""
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16), rgb(0x2A2826))
    d = ImageDraw.Draw(im)
    for _ in range(16):
        x, y = r.randrange(-2, 16), r.randrange(-2, 16)
        s = r.randrange(4, 7)
        c = r.choice((0x8A8680, 0x7A746C, 0x9A928A, 0x6E6A66, 0x8C7E70))
        d.ellipse((x, y, x + s, y + s), fill=rgb(c))
        d.point((x + 1, y + 1), fill=shade(rgb(c), 1.25))
    return im


def iron(seed, door=False, lit=False):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16), rgb(0x3A3836))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = shade(rgb(0x3E3B38), 1.0 + r.uniform(-0.08, 0.08))
            if y in (0, 15) or x in (0, 15):
                px[x, y] = rgb(0x2A2826)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[x, y] = rgb(0x6A6660)
    if door:
        for y in range(6, 13):
            for x in range(4, 12):
                edge = x in (4, 11) or y in (6, 12)
                px[x, y] = rgb(0x26231F if edge else ((0xFF9A30, 0xFF7820, 0xE85818)[(x * 3 + y) % 3] if lit else 0x1C1A18))
    return im


def hanging(kind, dry):
    """What hangs on a rack: slices of mushroom or fish on strings."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = im.load()
    for x in range(1, 15):
        px[x, 1] = rgb(0x8A6A44)
    for i, x0 in enumerate((2, 6, 10)):
        for y in range(2, 5):
            px[x0 + 1, y] = rgb(0xD8C8A0)
        if kind == 'mushrooms':
            cap = 0x6E4A2A if dry else 0x9A6A3E
            stem = 0xB8A07A if dry else 0xE8DCC0
            for dx in range(4):
                px[x0 + dx, 5] = rgb(cap)
                px[x0 + dx, 6] = rgb(shade(rgb(cap), 0.85)[0] << 16 | shade(rgb(cap), 0.85)[1] << 8 | shade(rgb(cap), 0.85)[2])
            for y in range(7, 10):
                px[x0 + 1, y] = rgb(stem)
                px[x0 + 2, y] = rgb(stem)
            for dx in range(4):
                px[x0 + dx, 11 + i % 2] = rgb(cap)
            px[x0 + 1, 13] = rgb(stem)
        else:
            body = 0x8A6A4A if dry else 0x9AA8B0
            belly = 0xB89870 if dry else 0xD8E0E4
            for y in range(5, 14):
                w = 2 if y < 12 else 1
                for dx in range(-w + 1, w + 1):
                    px[x0 + 1 + dx, y] = rgb(belly if dx > 0 else body)
            px[x0, 14] = rgb(body)
            px[x0 + 2, 14] = rgb(body)
            px[x0 + 1, 6] = rgb(0x101010)
    return im


def icon(rows, pal):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in pal:
                im.putpixel((x, y), rgb(pal[c]))
    return im


ITEMS = {
    'birch_whisk': (["................", "........l.l.....", ".......lgl.gl...", "......glglgl....", ".....lglgglgl...", "....glgdglgl....",
                     "...lgldgglg.....", "....ggdgglg.....", ".....dgggl......", ".....ddl........", "....ss..........", "...ss...........",
                     "..ss............", ".ss.............", "ss..............", "s..............."],
                    {'l': 0x7EB84A, 'g': 0x5A9A34, 'd': 0x3E6E24, 's': 0xE8E4D8}),
    'ice_saw': (["................", "................", "................", "..tttttttttttt..", ".tbbbbbbbbbbbbt.", ".tbbbbbbbbbbbbt.", ".tbbbbbbbbbbbbtw",
                 "..zvzvzvzvzvzvhw", "..............hw", "..............hw", ".............hhw", "............hhh.", "................",
                 "................", "................", "................"],
                {'t': 0x6A6E74, 'b': 0xB8BEC6, 'z': 0x8A9098, 'v': 0x5A5E64, 'h': 0x7A5232, 'w': 0x5A3A22}),
    'snow_goggles': (["................", "................", "................", "................", "................", "ss............ss",
                      ".sbbbbbbbbbbbbs.", ".bwwwwwbbwwwwwb.", ".bkkkkkbbkkkkkb.", ".bwwwwwbbwwwwwb.", "..bbbbb..bbbbb..", "................",
                      "................", "................", "................", "................"],
                     {'s': 0x6A4A2A, 'b': 0xD8C8A8, 'w': 0xEEE4CC, 'k': 0x1A1612}),
    'hay': (["................", "......y.........", "....y.yy..y.....", "...yyoyyyoyy....", "..yoyyyoyyyoy...", "..yyoyyyyoyyy...",
             ".yoyyyoyyyoyyy..", ".yyyoyyyoyyoyy..", "..yyyyoyyyyyy...", "...ttttttttt....", "...yyoyyyyoy....", "..yyyoyyoyyyy...",
             "...yoyyyyoyy....", "....yyoyyy......", "......y.........", "................"],
            {'y': 0xD8B850, 'o': 0xB89430, 't': 0x8A6A2A}),
    'jam': (["................", "......cccc......", "......ffff......", ".....gffffg.....", "....grrrrrrg....", "....grjrrrrg....",
             "....grrrrrrg....", "....grrrjrrg....", "....grrrrrrg....", "....grrrrjrg....", "....grrrrrrg....", "....gggggggg....",
             "................", "................", "................", "................"],
            {'c': 0xD84A3A, 'f': 0xF2EEE0, 'g': 0xA8C8CC, 'r': 0x9A1E3A, 'j': 0xC8405A}),
    'pickles': (["................", "......cccc......", "......ffff......", ".....gffffg.....", "....gwwwwwwg....", "....gooddowg....",
                 "....gwpoodwg....", "....godpwowg....", "....gwoodpwg....", "....gpdwoodg....", "....gwwoowwg....", "....gggggggg....",
                 "................", "................", "................", "................"],
                {'c': 0x3A6E3A, 'f': 0xF2EEE0, 'g': 0xA8C8CC, 'w': 0xD8E4C8, 'o': 0xE87A2A, 'd': 0x7A1E3E, 'p': 0x8AAA4A}),
    'dried_mushrooms': (["................", "................", "...ttttttt......", "..tccccccct.....", "..cccccccccc....", "...ssssss.cc....",
                         "....ss......c...", "....ss..ccccc...", ".......ccccccc..", "...tt..ssssss...", "..cccc...ss.....", ".cccccc..ss.....",
                         "..ssss..........", "...ss...........", "................", "................"],
                        {'t': 0x5A3A22, 'c': 0x7A5434, 's': 0xB8A07A}),
    'dried_fish': (["................", "................", "................", "..........ww....", ".........wbbw...", "...bbbbbbbbbbw..",
                    "..bbkbbbbbbbbbbt", ".bbbbbbbbbbbbbtt", "..bbbbbbbbbbbbbt", "...yyyyyyyyyyb..", ".........bbb....", "................",
                    "................", "................", "................", "................"],
                   {'b': 0x8A6A4A, 'w': 0x6A4A32, 'k': 0x101010, 't': 0x5A4030, 'y': 0xB89870}),
    'smoked_meat': (["................", "................", ".......rr.......", ".....rrrrrr.....", "....rmmmmmmr....", "...rmmfmmmmmr...",
                     "...rmmmmmfmmr...", "..rmmmmmmmmmmr..", "..rmfmmmmmmfmr..", "..rmmmmmmmmmmr..", "...rmmmmmmmmr...", "....rrrrrrrr....",
                     "......bb........", ".....bbbb.......", "......bb........", "................"],
                    {'r': 0x5A2A1A, 'm': 0x8A3A26, 'f': 0xE8D0B0, 'b': 0xE8E0CC}),
    'smoked_fish': (["................", "................", "................", "..........gg....", ".........gssg...", "...ssssssssssg..",
                     "..sskssssssssssg", ".ssssssssssssggg", "..sssssssssssssg", "...yyyyyyyyyys..", ".........sss....", "................",
                     "................", "................", "................", "................"],
                    {'s': 0xB87A3A, 'g': 0x8A5428, 'k': 0x101010, 'y': 0xE8B870}),
}


def effect_icon(kind):
    im = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if kind == 'chill':
        d.ellipse((3, 3, 14, 14), fill=rgb(0xC8DCE8))
        for x, y in ((6, 7), (11, 7)):
            d.point((x, y), fill=rgb(0x202830))
        d.line((7, 11, 10, 11), fill=rgb(0x405060))
        for i, (x, y) in enumerate(((14, 4), (15, 7), (13, 2))):
            d.point((x, y), fill=rgb(0x7AB0E0))
        d.ellipse((8, 9, 10, 12), fill=rgb(0xE85A4A))
    else:
        for i in range(5):
            x = 3 + i * 3
            d.line((x, 15, x + 1, 9 - (i % 2) * 2), fill=rgb(0xF0F4F8, 200))
        d.ellipse((5, 3, 12, 10), fill=rgb(0xE8784A))
        d.point((8, 6), fill=rgb(0xFFE0A0))
    return im


def lens_snow():
    """Snow stuck to the glass of goggles: soft white splotches, thicker towards the edges."""
    r = random.Random(77)
    w, h = 256, 144
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for _ in range(260):
        x, y = r.randrange(w), r.randrange(h)
        edge = min(x, w - x, y, h - y) / (h / 2)
        if r.random() < edge * 0.85:
            continue
        s = r.randrange(2, 9)
        d.ellipse((x - s, y - s, x + s, y + s), fill=(255, 255, 255, r.randrange(90, 200)))
    return im.filter(ImageFilter.GaussianBlur(1.2))


def textures(k):
    tx = k.TX
    tiles(1).save(tx + 'block/tile_stove_side.png')
    tiles(2, False).save(tx + 'block/tile_stove_top.png')
    stove_front(False).save(tx + 'block/tile_stove_front.png')
    stove_front(True).save(tx + 'block/tile_stove_front_lit.png')
    stones(5).save(tx + 'block/sauna_stove_top.png')
    iron(6).save(tx + 'block/sauna_stove_side.png')
    iron(7, True, False).save(tx + 'block/sauna_stove_front.png')
    iron(7, True, True).save(tx + 'block/sauna_stove_front_lit.png')
    for kind in ('mushrooms', 'fish'):
        hanging(kind, False).save(tx + f'block/drying_{kind}.png')
        hanging(kind, True).save(tx + f'block/drying_{kind}_dry.png')
    for name, (rows, pal) in ITEMS.items():
        icon(rows, pal).save(tx + f'item/{name}.png')
    import os
    os.makedirs(tx + 'mob_effect', exist_ok=True)
    effect_icon('chill').save(tx + 'mob_effect/chill.png')
    effect_icon('vigor').save(tx + 'mob_effect/vigor.png')
    lens_snow().save(tx + 'misc/lens_snow.png')


# ---------------------------------------------------------------- models

def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    for lit in (False, True):
        suffix = '_lit' if lit else ''
        w(M + f'block/tile_stove{suffix}.json', {"parent": "minecraft:block/orientable", "textures": {
            "top": B + "tile_stove_top", "front": B + "tile_stove_front" + suffix, "side": B + "tile_stove_side"}})
        w(M + f'block/sauna_stove{suffix}.json', {"parent": "minecraft:block/block", "textures": {
            "particle": B + "sauna_stove_side", "top": B + "sauna_stove_top", "front": B + "sauna_stove_front" + suffix, "side": B + "sauna_stove_side"},
            "elements": [
                {"from": [1, 0, 1], "to": [15, 11, 15], "faces": {"north": {"texture": "#front", "cullface": "north"}, "south": {"texture": "#side"},
                                                                 "east": {"texture": "#side"}, "west": {"texture": "#side"}, "down": {"texture": "#side", "cullface": "down"},
                                                                 "up": {"texture": "#side"}}},
                {"from": [2, 11, 2], "to": [14, 15, 14], "faces": {f: {"texture": "#top"} for f in ('north', 'south', 'east', 'west', 'up')}},
                {"from": [4, 15, 4], "to": [12, 16, 12], "faces": {f: {"texture": "#top"} for f in ('north', 'south', 'east', 'west', 'up')}}]})
    for name in ('tile_stove', 'sauna_stove'):
        w(A + f'blockstates/{name}.json', {"variants": {f"facing={f},lit={lit}": {"model": B + name + ('_lit' if lit == 'true' else ''),
                                                                                  **({"y": y} if y else {})}
                                                       for f, y in FACINGS.items() for lit in ('false', 'true')}})
        w(M + f'item/{name}.json', {"parent": B + name})
    # The drying rack: two posts and a bar, and what hangs on it, seen from both sides.
    post = "minecraft:block/stripped_spruce_log"
    frame = [{"from": [1, 0, 7], "to": [3, 16, 9], "faces": {f: {"texture": "#post"} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
             {"from": [13, 0, 7], "to": [15, 16, 9], "faces": {f: {"texture": "#post"} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
             {"from": [3, 14, 7.5], "to": [13, 15.5, 8.5], "faces": {f: {"texture": "#post"} for f in ('north', 'south', 'up', 'down')}}]
    w(M + 'block/drying_rack.json', {"parent": "minecraft:block/block", "textures": {"particle": post, "post": post}, "elements": frame})
    for kind in ('mushrooms', 'fish'):
        for dry in (False, True):
            name = f'drying_{kind}' + ('_dry' if dry else '')
            plane = {"from": [1, 0, 8], "to": [15, 14, 8], "shade": False, "faces": {"north": {"texture": "#hang", "uv": [1, 1, 15, 15]},
                                                                                    "south": {"texture": "#hang", "uv": [15, 1, 1, 15]}}}
            w(M + f'block/drying_rack_{kind}' + ('_dry' if dry else '') + '.json',
              {"parent": "minecraft:block/block", "textures": {"particle": post, "post": post, "hang": B + name}, "elements": frame + [plane]})
    variants = {"hanging=nothing": {"model": B + "drying_rack"}}
    for kind in ('mushrooms', 'fish'):
        for dry in ('false', 'true'):
            variants[f"hanging={kind},dry={dry}"] = {"model": B + f"drying_rack_{kind}" + ('_dry' if dry == 'true' else '')}
    w(A + 'blockstates/drying_rack.json', {"variants": variants})
    w(M + 'item/drying_rack.json', {"parent": "minecraft:item/generated", "textures": {"layer0": B + "drying_fish_dry"}})
    for name in ITEMS:
        k.item(name)


# ---------------------------------------------------------------- data

def itself(name):
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": LS + name}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


def data(k):
    D, w = k.D, k.w
    for name in ('tile_stove', 'sauna_stove', 'drying_rack'):
        w(D + f'loot_table/blocks/{name}.json', itself(name))
    k.recipe("tile_stove", ["TTT", "TFT", "BBB"], {"T": "minecraft:white_terracotta", "F": "minecraft:furnace", "B": "minecraft:bricks"}, "minecraft:white_terracotta")
    k.recipe("sauna_stove", ["SSS", "IFI", "I I"], {"S": "minecraft:cobblestone", "I": "minecraft:iron_ingot", "F": "minecraft:furnace"}, "minecraft:furnace")
    k.recipe("drying_rack", ["/s/", "/ /", "/ /"], {"/": "minecraft:stick", "s": "minecraft:string"}, "minecraft:string")
    k.recipe("ice_saw", ["III", "  /"], {"I": "minecraft:iron_ingot", "/": "minecraft:stick"}, "minecraft:iron_ingot")
    k.recipe("snow_goggles", ["SLS"], {"S": "minecraft:string", "L": "minecraft:leather"}, "minecraft:leather")
    k.shapeless("birch_whisk", [{"item": "minecraft:birch_leaves"}, {"item": "minecraft:birch_leaves"}, {"item": "minecraft:birch_leaves"},
                                {"item": "minecraft:string"}], "minecraft:birch_leaves")
    k.shapeless("jam", [{"item": "minecraft:glass_bottle"}, {"item": "minecraft:sugar"}, {"tag": "livingseasons:jam_berries"}, {"tag": "livingseasons:jam_berries"}],
                "minecraft:sugar")
    k.shapeless("pickles", [{"item": "minecraft:glass_bottle"}, {"item": "minecraft:carrot"}, {"item": "minecraft:beetroot"}], "minecraft:beetroot")
    w(D + 'recipe/hay_block_from_hay.json', {"type": "minecraft:crafting_shaped", "category": "building", "pattern": ["HHH", "HHH", "HHH"],
                                             "key": {"H": {"item": LS + "hay"}}, "result": {"id": "minecraft:hay_block", "count": 1}})
    k.unlock("hay_block_from_hay", LS + "hay")
    for source, result in (("cooked_beef", "smoked_meat"), ("cooked_porkchop", "smoked_meat"), ("cooked_mutton", "smoked_meat"),
                           ("cooked_cod", "smoked_fish"), ("cooked_salmon", "smoked_fish")):
        w(D + f'recipe/{result}_from_{source}.json', {"type": "minecraft:smoking", "category": "food", "ingredient": {"item": "minecraft:" + source},
                                                      "result": {"id": LS + result}, "experience": 0.2, "cookingtime": 400})
    for source in ("cooked_perch", "cooked_burbot"):
        w(D + f'recipe/smoked_fish_from_{source}.json', {"type": "minecraft:smoking", "category": "food", "ingredient": {"item": LS + source},
                                                        "result": {"id": LS + "smoked_fish"}, "experience": 0.2, "cookingtime": 400})
    TI = k.D + 'tags/item/'
    w(TI + 'dries_to_mushrooms.json', k.tag(["minecraft:brown_mushroom", "minecraft:red_mushroom", LS + "porcini", LS + "chanterelle", LS + "russula"]))
    w(TI + 'dries_to_fish.json', k.tag(["minecraft:cod", "minecraft:salmon", LS + "perch", LS + "burbot"]))
    w(TI + 'jam_berries.json', k.tag(["minecraft:sweet_berries", "minecraft:glow_berries", LS + "raspberries", LS + "blackberries", LS + "blueberries",
                                      LS + "wild_strawberries"]))
    T = 'data/minecraft/tags/block/'
    more(k, T + 'mineable/pickaxe.json', [LS + 'tile_stove', LS + 'sauna_stove'])
    more(k, T + 'mineable/axe.json', [LS + 'drying_rack'])


# ---------------------------------------------------------------- sounds

SOUNDS = {
    'entity.player.sneeze': ('player/sneeze', 3, 16, 'Someone sneezes', 'Хтось чхає'),
    'entity.player.cough': ('player/cough', 3, 16, 'Someone coughs', 'Хтось кашляє'),
}


def sounds(k):
    path = k.R + k.A + 'sounds.json'
    known = json.load(open(path, encoding='utf-8'))
    for event, (file, count, far, en, uk) in SOUNDS.items():
        known[event] = {"subtitle": "livingseasons.subtitle." + event, "sounds": [{"name": LS + file + f"_{i}"} for i in range(count)]}
        k.both("livingseasons.subtitle." + event, en, uk)
    k.w(k.A + 'sounds.json', known)


# ---------------------------------------------------------------- words

def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    for key, en, uk in (('block.livingseasons.tile_stove', 'Tiled Stove', 'Кахельна піч'), ('block.livingseasons.sauna_stove', 'Bath House Stove', 'Кам\'янка'),
                        ('block.livingseasons.drying_rack', 'Drying Rack', 'Сушарка'), ('item.livingseasons.birch_whisk', 'Birch Whisk', 'Березовий віник'),
                        ('item.livingseasons.ice_saw', 'Ice Saw', 'Пилка для льоду'), ('item.livingseasons.snow_goggles', 'Snow Goggles', 'Снігові окуляри'),
                        ('item.livingseasons.hay', 'Hay', 'Сіно'), ('item.livingseasons.jam', 'Jam', 'Варення'), ('item.livingseasons.pickles', 'Pickles', 'Соління'),
                        ('item.livingseasons.dried_mushrooms', 'Dried Mushrooms', 'Сушені гриби'), ('item.livingseasons.dried_fish', 'Dried Fish', 'В\'ялена риба'),
                        ('item.livingseasons.smoked_meat', 'Smoked Meat', 'Копчене м\'ясо'), ('item.livingseasons.smoked_fish', 'Smoked Fish', 'Копчена риба'),
                        ('effect.livingseasons.chill', 'Cold', 'Застуда'), ('effect.livingseasons.vigor', 'Vigour', 'Бадьорість'),
                        ('key.livingseasons.wipe', 'Wipe the Goggles', 'Протерти окуляри')):
        b(key, en, uk)
    b('livingseasons.message.caught_cold', 'You have caught a cold: honey, hot tea, a warm bed or a steam bath will help',
      'Ти застудився: допоможуть мед, гарячий чай, тепла постіль або лазня')
    b('livingseasons.message.steamed', 'Steamed through: the cold is gone, and you are full of strength', 'Пропарився: застуди нема, сил повно')
    b('livingseasons.message.needs_hay', 'In winter a cow gives no milk without hay: put a bale of hay near her',
      'Узимку без сіна корова не дає молока: постав поруч тюк сіна')
    b('livingseasons.message.snow_glare', 'The snow is blinding: snow goggles would help', 'Сніг сліпить очі: допоможуть снігові окуляри')
    b('livingseasons.message.wipe_goggles', 'Snow on the goggles: press %s to wipe them', 'Сніг на окулярах: натисни %s, щоб протерти')
    b('livingseasons.look.tiles_warm', 'The tiles still hold %s%% of their heat', 'Кахлі ще тримають %s%% тепла')
    b('livingseasons.look.drying', 'Drying: %s%%', 'Сохне: %s%%')
    b('livingseasons.look.dried', 'Dry: take it down', 'Висохло: можна знімати')
    for name, en, uk in (
            ('tile_stove', 'Fired with wood like a fireplace. It warms a little less while it burns, but its tiles keep giving off heat for hours after the fire is out.',
             'Топиться дровами, як камін. Поки горить, гріє трохи слабше, зате кахлі ще кілька годин віддають тепло після того, як вогонь згас.'),
            ('sauna_stove', 'The stove of a bath house. Fire it with wood, then pour water on the hot stones from a bucket or a bottle and stay in the steam: a cold goes, and you are full of strength. A birch whisk makes it twice as good.',
             'Кам\'янка для лазні. Розпали її дровами, тоді хлюпни на гаряче каміння води з відра чи пляшки й посидь у парі: застуда минає, а сил прибуває. З березовим віником удвічі краще.'),
            ('drying_rack', 'Hang up to four mushrooms or fish on it. In the sun on a dry day, or by a fire, they dry in a few minutes and then keep for ever.',
             'Повісь на неї до чотирьох грибів або риб. На сонці в суху погоду чи біля вогню вони висихають за кілька хвилин і більше не псуються.'),
            ('ice_saw', 'Cuts whole blocks of ice out of a frozen lake or river, instead of shattering them into water. Keep the ice in a cellar: it cools the room into an ice house.',
             'Вирізає з замерзлого озера чи річки цілі брили льоду, а не розбиває їх на воду. Тримай лід у льоху, і він охолодить кімнату, як льодовня.'),
            ('snow_goggles', 'Worn on the head. Through their narrow slits the snow on a sunny day does not blind you. In a snowfall snow sticks to them: wipe it off with a key.',
             'Вдягаються на голову. Крізь вузькі щілини сніг у сонячний день не сліпить. У снігопад на них налипає сніг: протри його клавішею.'),
            ('birch_whisk', 'Hold it in the steam of a bath house for twice the good of it.', 'Тримай у руці в парі лазні, і користі буде вдвічі більше.'),
            ('hay', 'Cut grass with shears in summer and it dries into hay. Nine make a bale. In winter cows give milk and shorn sheep grow wool again only with a bale of hay near them.',
             'Скоси траву ножицями влітку, і вона висохне на сіно. З дев\'яти виходить тюк. Узимку корови дають молоко, а стрижені вівці обростають вовною, лише якщо поруч є тюк сіна.')):
        b('livingseasons.info.' + name, en, uk)
    setting(k, 'cropSeasons', 'Crop Seasons', 'Сезони культур',
            'Each crop grows in its season: wheat from spring to midsummer, roots into autumn, beetroot in the cool, pumpkins and melons set fruit only from late summer.',
            'Кожна культура росте у свій сезон: пшениця від весни до середини літа, коренеплоди аж до осені, буряк у прохолоду, а гарбузи й кавуни зав\'язують плоди лише з кінця літа.')
    setting(k, 'hayForHerds', 'Hay for the Herds', 'Сіно для худоби',
            'In winter cows give no milk and shorn sheep grow no wool without a bale of hay near them. Grass cut with shears in summer gives hay.',
            'Узимку без тюка сіна поруч корови не дають молока, а стрижені вівці не обростають вовною. Трава, скошена ножицями влітку, дає сіно.')
    setting(k, 'colds', 'Colds', 'Застуда',
            'Wet through in the frost for a while, you catch a cold: you sneeze, cough and are a little slower for two days. Honey, hot tea, a warm bed or a steam bath help.',
            'Якщо довго бути мокрим на морозі, застудишся: чхаєш, кашляєш і два дні трохи повільніший. Допомагають мед, гарячий чай, тепла постіль або лазня.')
    setting(k, 'snowGlare', 'Snow Glare', 'Сніжна сліпота',
            'On a sunny day out on the snow the light grows blinding, unless you wear snow goggles.',
            'У сонячний день на снігу світло стає сліпучим, якщо не вдягти снігових окулярів.')


def feats(k):
    advancement(k, 'caught_cold', 'root', 'minecraft:honey_bottle', ('Under the Weather', 'Catch a cold, wet through in the frost'),
                ('Захворів', 'Застудися, змокнувши на морозі'), happened('caught_cold'))
    advancement(k, 'sauna', 'root', LS + 'birch_whisk', ('Light Steam!', 'Steam yourself in a bath house'),
                ('З легкою парою!', 'Пропарся в лазні'), happened('sauna'))
    advancement(k, 'put_by', 'root', LS + 'jam', ('Put By for Winter', 'Make jam, pickles, dried or smoked food'),
                ('Запаси на зиму', 'Зроби варення, соління, сушену чи копчену їжу'),
                has(LS + 'jam'), has(LS + 'pickles'), has(LS + 'dried_mushrooms'), has(LS + 'dried_fish'), has(LS + 'smoked_meat'), has(LS + 'smoked_fish'))


def pages(k):
    book(k, [chapter('homestead', 51, LS + 'tile_stove', ('House and Health', 'Господарство й здоров\'я'), [
        page('colds', 'minecraft:honey_bottle', ('Colds', 'Застуда'), WINTER,
             text('Whoever stays **wet through in the frost** for a couple of minutes catches a **cold**: they sneeze and cough and are a little slower for two days. Honey sees it off, so do a night in a warm bed and a steam bath; hot tea halves it.',
                  'Хто кілька хвилин **мокрий на морозі**, той **застуджується**: чхає, кашляє й два дні трохи повільніший. Застуду проганяє мед, ніч у теплій постелі й лазня, а гарячий чай зменшує її вдвічі.')),
        page('bath_house', LS + 'sauna_stove', ('The bath house', 'Лазня'), ALL_YEAR,
             recipe(LS + 'sauna_stove', LS + 'birch_whisk'),
             text('Build a small closed room with a **bath house stove**, fire it with wood and pour water on the hot stones from a bucket or a bottle. Stay in the steam for twenty seconds: a cold goes, and for three minutes you are full of strength, quicker at work and on foot. With a **birch whisk** in hand it lasts twice as long.',
                  'Збудуй маленьку закриту кімнату з **кам\'янкою**, розпали її дровами й хлюпни на гаряче каміння води з відра чи пляшки. Посидь у парі двадцять секунд: застуда мине, а три хвилини ти бадьорий, швидший у роботі й на ногах. З **березовим віником** у руці це триває вдвічі довше.')),
        page('put_by', LS + 'jam', ('Food put by', 'Запаси на зиму'), ['late_summer', 'indian_summer', 'golden_autumn'],
             recipe(LS + 'jam', LS + 'pickles', LS + 'drying_rack'),
             text('**Jam**, **pickles**, mushrooms and fish dried on a **drying rack**, and meat or fish smoked in a smoker from cooked do not go off in the heat. A rack dries them in the sun on a dry day, or by a fire.',
                  '**Варення**, **соління**, гриби й риба, висушені на **сушарці**, а також м\'ясо чи риба, закопчені в коптильні з готових, не псуються в спеку. Сушарка сушить на сонці в суху погоду або біля вогню.')),
        page('ice_cellar', LS + 'ice_saw', ('Cutting ice', 'Заготівля льоду'), WINTER + ['high_summer'],
             recipe(LS + 'ice_saw'),
             text('In winter cut **blocks of ice** out of a frozen lake with an **ice saw**: they come away whole. Keep them in a closed cellar: the ice cools the whole room, down to just above freezing, and in the dark it keeps through the summer.',
                  'Узимку вирізай **брили льоду** з замерзлого озера **пилкою для льоду**: вони виходять цілими. Склади їх у закритому льоху, і лід охолодить усю кімнату майже до нуля, а в темряві протримається все літо.')),
        page('crop_seasons', 'minecraft:wheat', ('Each crop in its season', 'Кожна культура у свій сезон'), ALL_YEAR,
             text('**Wheat** grows best from spring to midsummer and slowly in autumn: sown in autumn, it waits under the snow and comes up in spring. **Carrots** and **potatoes** go on into autumn, **beetroot** likes the cool of spring and autumn, and **pumpkins** and **melons** need the summer and set their fruit only from late summer.',
                  '**Пшениця** найкраще росте від весни до середини літа, а восени повільно: посіяна восени, вона чекає під снігом і сходить навесні. **Морква** й **картопля** ростуть аж до осені, **буряк** любить прохолоду весни й осені, а **гарбузи** й **кавуни** потребують літа й зав\'язують плоди лише з кінця літа.'),
             tip('In winter a roof keeps the frost off, but under it only roots grow well.', 'Узимку дах захищає від морозу, але під ним добре ростуть лише коренеплоди.')),
        page('hay', LS + 'hay', ('Hay for the herds', 'Сіно для худоби'), ['high_summer', 'late_summer'] + WINTER,
             text('Cut grass with **shears** in summer and it dries into **hay**; nine make a bale. In winter a cow gives milk only with a **bale of hay** near her, and shorn sheep grow wool again only near hay. A bale lasts a dozen meals.',
                  'Коси траву **ножицями** влітку, і вона висохне на **сіно**; з дев\'яти виходить тюк. Узимку корова дає молоко лише тоді, коли поруч **тюк сіна**, і стрижені вівці обростають вовною лише біля сіна. Тюка вистачає на десяток годувань.')),
        page('tile_stove', LS + 'tile_stove', ('A tiled stove', 'Кахельна піч'), WINTER,
             recipe(LS + 'tile_stove'),
             text('A **tiled stove** is fired with wood like a fireplace and warms a little less while it burns, but its tiles take the heat in and give it back for hours after the fire is out: fired in the evening, it keeps the room warm through the night.',
                  '**Кахельна піч** топиться дровами, як камін, і поки горить, гріє трохи слабше, зате кахлі вбирають тепло й віддають його ще кілька годин після того, як вогонь згас: витоплена ввечері, піч гріє кімнату всю ніч.')),
        page('snow_glare', LS + 'snow_goggles', ('Snow glare', 'Сніжна сліпота'), WINTER,
             recipe(LS + 'snow_goggles'),
             text('On a sunny day out on the snow the light slowly grows **blinding**. **Snow goggles** worn on the head let only a narrow band of it through. In a snowfall snow sticks to their glass: wipe it off with the key for it (B, unless you change it).',
                  'У сонячний день на снігу світло потроху стає **сліпучим**. **Снігові окуляри** на голові пропускають лише вузьку смужку світла. У снігопад на скло налипає сніг: протри його клавішею (B, якщо не змінити).'),
             tip('With an empty hand, or one holding snowballs, you can scoop snowballs straight from the snow.', 'Голою рукою або рукою зі сніжками можна набирати сніжки просто зі снігу.')),
    ])])
