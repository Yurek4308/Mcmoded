"""1.12: the fireplace, lined rooms, the New Year winter (lights on fir trees and over doors, snowmen by the bell) and snowfall
drawn as far as 64 blocks.

The fireplace is built of the game's own stone bricks, logs and campfire flames, used where they are; the lights and the
snowman are painted here (16x; 32x and 64x come from hd_base). Models, block states, loot, recipes, tags, words, settings,
advancements and a chapter of the book."""
import math
import random

from PIL import Image

from part_guide import advancement, book, chapter, happened, has, page, recipe, text, tip
from part_outdoors import more

LS = 'livingseasons:'
COLD = ['first_frosts', 'early_winter', 'deep_winter', 'winter_thaw']
WINTER = ['early_winter', 'deep_winter']
PACKS = ('', 'resourcepacks/hd32/', 'resourcepacks/hd64/')
FACINGS = {'north': 0, 'east': 90, 'south': 180, 'west': 270}


def build(k):
    textures(k)
    models(k)
    data(k)
    words(k)
    feats(k)
    pages(k)


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


# ---------------------------------------------------------------- textures

# Bulbs: bright, dim, and the glint on them.
BULBS = [(0xFF4A3A, 0x8A2A22), (0xFFD24A, 0x8A6A22), (0x5AE06A, 0x2A6A32), (0x5AA8FF, 0x2A4E8A)]
WIRE = 0x23361F
FRAMES = 4


def bulb(px, x, y, color, lit, tall=2, wide=1):
    bright, dim = BULBS[color]
    c = rgb(bright if lit else dim)
    for dx in range(wide):
        for dy in range(tall):
            if 0 <= x + dx < 16:
                px[x + dx, y + dy] = c
    if lit:
        px[x, y] = mix(rgb(bright), rgb(0xFFFFFF), 0.6)
    px[x, y - 1] = rgb(0x3A3A2E)                    # the socket


def string_lights():
    """Two swags of wire along the top of the picture, with a bulb hanging under each low point and between them. The bulbs
    take turns to shine brighter, one colour after another."""
    strip = Image.new('RGBA', (16, 16 * FRAMES), (0, 0, 0, 0))
    px = strip.load()
    for f in range(FRAMES):
        top = 16 * f
        sag = {}
        for x in range(16):
            y = 1 + round(3.2 * math.sin(math.pi * ((x % 8) + 0.5) / 8))
            sag[x] = y
            px[x, top + y] = rgb(WIRE)
        for i, x in enumerate((1, 4, 7, 9, 12, 15)):
            color = i % 4
            lit = (i + f) % 4 != 0
            bulb(px, x, top + sag[x] + 2, color, lit)
    return strip


def garland():
    """A wire wound through needles, and bulbs on it here and there, which twinkle."""
    strip = Image.new('RGBA', (16, 16 * FRAMES), (0, 0, 0, 0))
    px = strip.load()
    r = random.Random(12)
    spots = [(2, 3), (8, 1), (13, 4), (6, 7), (11, 9), (2, 10), (8, 13), (14, 13)]
    colors = [i % 4 for i in range(len(spots))]
    r.shuffle(colors)
    for f in range(FRAMES):
        top = 16 * f
        for x in range(16):
            y = round(7.5 + 6.5 * math.sin(2 * math.pi * (x + 2) / 16 + 0.6))
            if (x * 5 + y) % 4:
                px[x, top + y] = rgb(WIRE)
        for i, (x, y) in enumerate(spots):
            lit = (i + f) % 4 != 0
            bulb(px, x, top + y + 1, colors[i], lit, wide=2)
    return strip


SNOW = (0xF4F8FC, 0xE6EEF6, 0xD4DEEA, 0xC2CEDE)


def snow(seed):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16), rgb(SNOW[0]))
    px = im.load()
    for y in range(16):
        for x in range(16):
            v = r.random()
            px[x, y] = rgb(SNOW[1] if v < 0.3 else SNOW[2] if v < 0.38 else SNOW[3] if v < 0.4 else SNOW[0])
    return im


def snowman_face():
    im = snow(31)
    px = im.load()
    coal = rgb(0x1E1E22)
    for x0 in (4, 10):
        for dx in (0, 1):
            for dy in (0, 1):
                px[x0 + dx, 4 + dy] = coal
        px[x0, 4] = rgb(0x4A4A52)
    for x, y in ((3, 10), (5, 11), (7, 12), (9, 12), (11, 11), (13, 10)):
        px[x, y] = coal
    # cheeks rosy with the frost
    for x, y in ((3, 8), (12, 8)):
        px[x, y] = rgb(0xF2C8CC)
    return im


def snowman_front():
    im = snow(32)
    px = im.load()
    for y0 in (3, 7, 11):
        for dx in (0, 1):
            for dy in (0, 1):
                px[7 + dx, y0 + dy] = rgb(0x1E1E22)
        px[7, y0] = rgb(0x4A4A52)
    return im


def snowman_bits():
    """Four little pictures in the corners: the carrot, the scarf, coal and the stick."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y in range(8):
        for x in range(8):
            px[x, y] = rgb(0xE8782A if (x + y) % 3 else 0xC85A1A)                       # carrot
            px[8 + x, y] = rgb(0xC8282E if (y // 2) % 2 else 0xF0EAE0) if x % 7 else rgb(0x9A1E22)   # striped scarf
            px[x, 8 + y] = rgb(0x26262A if (x * 3 + y) % 5 else 0x3E3E46)               # coal
            px[8 + x, 8 + y] = rgb(0x6A4A2A if (x + 2 * y) % 4 else 0x4E3420)           # stick
    return im


def textures(k):
    tx = k.TX
    string_lights().save(tx + 'block/string_lights.png')
    garland().save(tx + 'block/garland_lights.png')
    for pack in PACKS:
        for name, time in (('string_lights', 14), ('garland_lights', 11)):
            k.w(pack + k.A + f'textures/block/{name}.png.mcmeta', {"animation": {"frametime": time}})
    snow(30).save(tx + 'block/snowman.png')
    snowman_face().save(tx + 'block/snowman_face.png')
    snowman_front().save(tx + 'block/snowman_front.png')
    snowman_bits().save(tx + 'block/snowman_bits.png')
    # The item: a coil of the wire with its bulbs.
    item = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = item.load()
    for t in range(0, 360, 6):
        a = math.radians(t)
        for ring, size in ((0, 6.2), (1, 4.2)):
            x, y = round(7.5 + size * math.cos(a)), round(7.5 + size * 0.8 * math.sin(a))
            px[x, y] = rgb(WIRE)
    for i, t in enumerate(range(15, 360, 45)):
        a = math.radians(t)
        size = 6.2 if i % 2 else 4.2
        x, y = round(7.5 + size * math.cos(a)), round(7.5 + size * 0.8 * math.sin(a))
        bright, _ = BULBS[i % 4]
        px[x, y] = rgb(bright)
        if 0 <= y + 1 < 16:
            px[x, y + 1] = rgb(bright)
    item.save(tx + 'item/string_lights.png')


# ---------------------------------------------------------------- models

def cube(fr, to, tex, faces=('north', 'south', 'east', 'west', 'up', 'down'), cull=None, **extra):
    """One element of a block model with the same texture on its faces, unless a face is named in extra."""
    made = {}
    for f in faces:
        made[f] = {"texture": extra.get(f, tex)}
        if cull and f in cull:
            made[f]["cullface"] = f
    return {"from": fr, "to": to, "faces": made}


def fireplace(logs, fire):
    """A hearth of stone bricks open at the north: a floor, two pillars, the back with soot on it, and the mantel over it."""
    outer = ('north', 'south', 'east', 'west', 'up', 'down')
    els = [
        cube([0, 0, 0], [16, 2, 16], '#bricks', cull=('down', 'north', 'south', 'east', 'west')),
        cube([0, 2, 0], [3, 12, 16], '#bricks', faces=('north', 'south', 'east', 'west'), cull=('south', 'west')),
        cube([13, 2, 0], [16, 12, 16], '#bricks', faces=('north', 'south', 'east', 'west'), cull=('south', 'east')),
        cube([3, 2, 12], [13, 12, 16], '#bricks', faces=('north', 'south'), cull=('south',), north='#soot'),
        cube([0, 12, 0], [16, 16, 16], '#bricks', cull=('up', 'north', 'south', 'east', 'west')),
        # The ledge of the mantel.
        cube([-1, 12, -1], [17, 13.5, 2], '#mantel', faces=('north', 'east', 'west', 'up', 'down')),
    ]
    if logs:
        for z in (4.5, 7.5):
            els.append(cube([4, 2, z], [12, 4, z + 2.5], '#log', east='#log_top', west='#log_top'))
    if fire:
        for angle in (45, -45):
            els.append({"from": [8, 2.5, 1.5], "to": [8, 11.5, 11.5], "shade": False,
                        "rotation": {"origin": [8, 7, 6.5], "axis": "y", "angle": angle},
                        "faces": {"east": {"texture": "#fire", "uv": [0, 0, 16, 16]}, "west": {"texture": "#fire", "uv": [16, 0, 0, 16]}}})
    return {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"particle": "minecraft:block/stone_bricks", "bricks": "minecraft:block/stone_bricks", "soot": "minecraft:block/polished_blackstone",
                         "mantel": "minecraft:block/spruce_planks", "log": "minecraft:block/oak_log", "log_top": "minecraft:block/oak_log_top",
                         "fire": "minecraft:block/campfire_fire"},
            "elements": els}


def snowman():
    fr = {"north": "#face"}
    els = [
        cube([2, 0, 2], [14, 10, 14], '#snow', cull=('down',)),
        cube([3.5, 10, 3.5], [12.5, 17, 12.5], '#snow', faces=('north', 'south', 'east', 'west', 'up'), north='#front'),
        cube([5, 17, 5], [11, 23, 11], '#snow', faces=('north', 'south', 'east', 'west', 'up', 'down'), north='#face'),
        # The scarf at the neck.
        {"from": [4.6, 16, 4.6], "to": [11.4, 17.6, 11.4], "faces": {f: {"texture": "#bits", "uv": [8, 0, 16, 3]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
        {"from": [9.5, 13.5, 4.2], "to": [11, 16.2, 4.8], "faces": {f: {"texture": "#bits", "uv": [8, 3, 10, 7]} for f in ('north', 'south', 'east', 'west')}},
        # The nose.
        {"from": [7.5, 19, 3], "to": [8.5, 20, 5], "faces": {f: {"texture": "#bits", "uv": [0, 0, 4, 4]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
        # The arms.
        {"from": [12.5, 13, 7.5], "to": [17.5, 14, 8.5], "rotation": {"origin": [12.5, 13.5, 8], "axis": "z", "angle": 22.5},
         "faces": {f: {"texture": "#bits", "uv": [8, 8, 16, 10]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
        {"from": [-1.5, 13, 7.5], "to": [3.5, 14, 8.5], "rotation": {"origin": [3.5, 13.5, 8], "axis": "z", "angle": -22.5},
         "faces": {f: {"texture": "#bits", "uv": [8, 8, 16, 10]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
    ]
    return {"parent": "minecraft:block/block",
            "textures": {"particle": "livingseasons:block/snowman", "snow": "livingseasons:block/snowman", "face": "livingseasons:block/snowman_face",
                         "front": "livingseasons:block/snowman_front", "bits": "livingseasons:block/snowman_bits"},
            "elements": els,
            "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -1.5, 0], "scale": [0.5, 0.5, 0.5]}}}


def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    for name, logs, fire in (('fireplace', False, False), ('fireplace_logs', True, False), ('fireplace_lit', True, True)):
        w(M + f'block/{name}.json', fireplace(logs, fire))
    variants = {}
    for facing, y in FACINGS.items():
        for lit in ('false', 'true'):
            for fuel in range(16):
                model = 'fireplace_lit' if lit == 'true' else 'fireplace_logs' if fuel > 0 else 'fireplace'
                variants[f'facing={facing},fuel={fuel},lit={lit}'] = {"model": B + model, **({"y": y} if y else {})}
    w(A + 'blockstates/fireplace.json', {"variants": variants})
    w(M + 'item/fireplace.json', {"parent": B + "fireplace_logs"})

    # Needles with lights: the spruce leaves of the game, and the lights a little outside them.
    lights = {f: {"texture": "#lights", "cullface": f} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    needles = {f: {"texture": "#all", "cullface": f, "tintindex": 0} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    w(M + 'block/garland_spruce_leaves.json', {"parent": "minecraft:block/block",
        "textures": {"particle": "minecraft:block/spruce_leaves", "all": "minecraft:block/spruce_leaves", "lights": B + "garland_lights"},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": needles},
                     {"from": [-0.05, -0.05, -0.05], "to": [16.05, 16.05, 16.05], "shade": False, "faces": lights}]})
    w(A + 'blockstates/garland_spruce_leaves.json', {"variants": {"": {"model": B + "garland_spruce_leaves"}}})

    # A string of lights hangs in front of the wall south of it, when it faces north.
    w(M + 'block/string_lights.json', {"parent": "minecraft:block/block", "ambientocclusion": False,
        "textures": {"particle": B + "string_lights", "lights": B + "string_lights"},
        "elements": [{"from": [0, 8, 15.3], "to": [16, 16, 15.3], "shade": False,
                      "faces": {"north": {"texture": "#lights", "uv": [0, 0, 16, 8]}, "south": {"texture": "#lights", "uv": [16, 0, 0, 8]}}}]})
    w(A + 'blockstates/string_lights.json', {"variants": {f'facing={facing},festive={festive}': {"model": B + "string_lights", **({"y": y} if y else {})}
                                                           for facing, y in FACINGS.items() for festive in ('false', 'true')}})
    k.item('string_lights')

    w(M + 'block/snowman.json', snowman())
    w(A + 'blockstates/snowman.json', {"variants": {f'facing={facing}': {"model": B + "snowman", **({"y": y} if y else {})} for facing, y in FACINGS.items()}})
    w(M + 'item/snowman.json', {"parent": B + "snowman"})


# ---------------------------------------------------------------- data

def itself(name):
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": LS + name}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


def data(k):
    D, w = k.D, k.w
    for name in ('fireplace', 'string_lights', 'snowman'):
        w(D + f'loot_table/blocks/{name}.json', itself(name))
    # Needles with lights fall as spruce leaves do.
    w(D + 'loot_table/blocks/garland_spruce_leaves.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:loot_table", "value": "minecraft:blocks/spruce_leaves"}]}]})
    k.recipe("fireplace", ["BBB", "B B", "BCB"], {"B": "minecraft:stone_bricks", "C": "minecraft:campfire"}, "minecraft:campfire")
    k.recipe("snowman", ["C", "S", "S"], {"C": "minecraft:carrot", "S": "minecraft:snow_block"}, "minecraft:snow_block")
    w(D + 'recipe/string_lights.json', {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["SGS"],
                                       "key": {"S": {"item": "minecraft:string"}, "G": {"item": "minecraft:glowstone_dust"}},
                                       "result": {"id": LS + "string_lights", "count": 4}})
    k.unlock("string_lights", "minecraft:glowstone_dust")
    T = 'data/minecraft/tags/block/'
    more(k, T + 'mineable/pickaxe.json', [LS + 'fireplace'])
    more(k, T + 'mineable/hoe.json', [LS + 'garland_spruce_leaves'])
    more(k, T + 'mineable/shovel.json', [LS + 'snowman'])
    more(k, T + 'leaves.json', [LS + 'garland_spruce_leaves'])
    more(k, k.TB + 'evergreen_leaves.json', [LS + 'garland_spruce_leaves'])


# ---------------------------------------------------------------- words

def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    b('block.livingseasons.fireplace', 'Fireplace', 'Камін')
    b('block.livingseasons.garland_spruce_leaves', 'Spruce Leaves with Lights', 'Ялинкове гілля з вогниками')
    b('block.livingseasons.string_lights', 'String Lights', 'Гірлянда')
    b('block.livingseasons.snowman', 'Snowman', 'Сніговик')
    b('livingseasons.look.fireplace', 'Firewood for %s min', 'Дров на %s хв')
    b('livingseasons.look.fireplace_empty', 'No firewood in it', 'Дров немає')
    b('livingseasons.message.fireplace_full', 'The fireplace is full of wood', 'Камін повний дров')
    b('livingseasons.message.fireplace_empty', 'Put some wood in first', 'Спершу підклади дров')
    b('livingseasons.info.fireplace',
      'Warms a room more than a campfire, but only while there is wood in it: use logs, planks or coal on it, then light it with flint and steel. A log burns for four minutes, a full fireplace a whole day. Put it out with a shovel. Smoke rises from the roof above it.',
      'Гріє кімнату сильніше за вогнище, але лише поки в ньому є дрова: підкладай колоди, дошки чи вугілля, тоді розпали кресалом. Колода горить чотири хвилини, повний камін цілий день. Гасять його лопатою. З даху над ним іде дим.')
    b('livingseasons.info.string_lights',
      'Hang them on a wall. In the New Year winter villagers hang them over their doors and wind lights through their fir trees; theirs come down after the holidays.',
      'Вішається на стіну. Новорічної зими селяни чіпляють гірлянди над дверима й обвивають вогниками ялинки; їхні після свят знімаються самі.')
    b('livingseasons.info.snowman',
      'Stands where it is set and looks at whoever set it. It melts in the warmth: by a fire, or when the thaw comes. Villagers build them by the bell in the New Year winter.',
      'Стоїть, де поставиш, і дивиться на тебе. Тане в теплі: біля вогню або коли прийде відлига. Новорічної зими селяни ліплять їх біля дзвона.')
    setting(k, 'festive', 'New Year Winter', 'Новорічна зима',
            'In the depth of winter, and all winter long when New Year is near outside the game too, villagers hang lights on their fir trees and over their doors and build snowmen by the bell.',
            'У розпал зими, а коли й насправді наближається Новий рік, то й цілу зиму, селяни прикрашають вогниками ялинки й двері та ліплять сніговиків біля дзвона.')


def feats(k):
    advancement(k, 'fireplace_lit', 'root', LS + 'fireplace', ('Home Fires', 'Light a fireplace with wood in it'),
                ('Домашнє вогнище', 'Розпали камін із дровами'), happened('fireplace_lit'))
    advancement(k, 'snowman', 'root', LS + 'snowman', ('Do You Want to Build One?', 'Make a snowman'),
                ('Зліпи сніговика', 'Зроби сніговика'), has(LS + 'snowman'))


def pages(k):
    book(k, [chapter('cozy_home', 48, LS + 'fireplace', ('A Cosy Winter', 'Затишна зима'), [
        page('fireplace', LS + 'fireplace', ('A fireplace', 'Камін'), COLD,
             recipe(LS + 'fireplace'),
             text('A **fireplace** warms a room more than a campfire, but it burns only the wood put into it. Use logs, planks or coal on it, then light it with flint and steel or a fire charge. A log burns for about four minutes, coal twice as long; a full fireplace lasts a whole day. Put it out with a shovel; what wood is left stays in.',
                  '**Камін** гріє кімнату сильніше за вогнище, але горить лише на тих дровах, що в нього підклали. Підкладай колоди, дошки чи вугілля, тоді розпали кресалом або вогняним зарядом. Колода горить близько чотирьох хвилин, вугілля вдвічі довше; повного каміна вистачає на цілий день. Гасять його лопатою, а недогорілі дрова лишаються.'),
             tip('Smoke rises from the roof over a burning fireplace, or from the top of the chimney built over it.',
                 'Над палаючим каміном із даху або з верху комина йде дим.')),
        page('lined_rooms', 'minecraft:white_wool', ('A lined room', 'Утеплена кімната'), COLD,
             text('What a room is lined with matters. **Wool**, carpets and hay on the walls, floor and ceiling keep the heat in best, snow nearly as well, wood a little, stone and glass not at all. A lined room keeps out more of the frost and gets more out of its fire, so even a torch or a candle makes it snug.',
                  'Важить, чим оздоблена кімната. **Вовна**, килими й солома на стінах, підлозі та стелі тримають тепло найкраще, сніг майже так само, дерево трохи, а камінь і скло зовсім ні. Утеплена кімната краще тримає мороз надворі й більше бере від вогню, тож у ній затишно навіть від смолоскипа чи свічки.'),
             tip('A very hot room loses its heat faster through the walls, so it does not grow unbearable.',
                 'Дуже гаряча кімната швидше віддає тепло крізь стіни, тож не стає нестерпною.')),
        page('new_year', LS + 'string_lights', ('The New Year winter', 'Новорічна зима'), WINTER,
             recipe(LS + 'string_lights', LS + 'snowman'),
             text('In the depth of winter villagers get ready for the holidays: they wind **lights** through the fir trees of the village, hang them over their doors and build **snowmen** by the bell. When New Year is near in the real world too, they start as soon as winter comes.',
                  'У розпал зими селяни готуються до свят: обвивають **вогниками** ялинки в селі, чіпляють гірлянди над дверима й ліплять **сніговиків** біля дзвона. Коли й насправді наближається Новий рік, вони беруться до цього, щойно прийде зима.'),
             tip('After the holidays the lights come down by themselves; the snowmen stay until the thaw melts them.',
                 'Після свят вогники знімаються самі, а сніговики стоять, доки їх не розтопить відлига.')),
    ])])
