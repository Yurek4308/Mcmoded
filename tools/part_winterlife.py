"""1.10: sleet, frozen waterfalls and ice in caves, rinks, skis, dog sleds, gales that break trees, and villages through the winter.

Textures (16x here, 32x and 64x in hd_part_winterlife), models, block states, loot, tags, the recipe of skis, words, settings,
advancements and a chapter of the book."""
import math
import random

import numpy as np
from PIL import Image

from part_outdoors import more
from part_guide import advancement, book, chapter, happened, has, items, page, recipe, text, tip

LS = 'livingseasons:'


def build(k):
    r = random.Random(1010)
    textures(k, r)
    entities(k, r)
    models(k)
    data(k)
    words(k)
    feats(k)
    pages(k)


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def ramp(tones, v):
    return rgb(tones[max(0, min(len(tones) - 1, int(round(v))))])


# ---------------------------------------------------------------- textures

def textures(k, r):
    tx = k.TX
    # Rink ice: smooth pale blue, the scratches of skates across it in long curves, a little see-through.
    im = Image.new('RGBA', (16, 16))
    tones = (0x9CC8E4, 0xAED4EC, 0xBEDDF2, 0xCCE6F6, 0xDCEEFA)
    for y in range(16):
        for x in range(16):
            v = 2.2 + 0.9 * math.sin((x + y * 0.6) / 16 * 2 * math.pi) + 0.3 * math.sin((x * 3 - y) / 16 * 2 * math.pi)
            im.putpixel((x, y), ramp(tones, v)[:3] + (205,))
    for start, bend in ((2, 0.18), (9, -0.12)):
        for x in range(16):
            y = int(round(start + bend * (x - 8) ** 2 / 4 + 4 * math.sin(x / 16 * 2 * math.pi))) % 16
            im.putpixel((x, y), (238, 248, 255, 225))
    for x, y in ((12, 4), (4, 12)):
        im.putpixel((x, y), (255, 255, 255, 240))
    im.save(tx + 'block/rink_ice.png')
    # A frozen waterfall: streaks of ice running down, whiter where air froze in, with a few bubbles.
    im = Image.new('RGBA', (16, 16))
    tones = (0x7EB4D4, 0x96C4E0, 0xACD2EA, 0xC2E0F2, 0xDAEEFA, 0xF2FAFF)
    lanes = [r.uniform(-0.8, 0.8) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            v = 2.6 + 0.9 * math.sin(x * 1.3 + lanes[x] * 2 + 0.25 * math.sin(y * 0.8 + x)) + 0.4 * lanes[(x + y // 4) % 16]
            alpha = 200 if v < 3.2 else 225
            im.putpixel((x, y), ramp(tones, v)[:3] + (alpha,))
    for x, y in ((3, 4), (11, 9), (7, 13), (13, 2)):
        im.putpixel((x, y), (250, 254, 255, 240))
    im.save(tx + 'block/frozen_fall.png')
    # A broken branch lying on the ground, seen from above: the bough along the middle, twigs off it, a few dry leaves.
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    bark = (0x3A2A1C, 0x4E3824, 0x62472E, 0x7A5A3A)
    for x in range(1, 15):
        for y in (7, 8):
            im.putpixel((x, y), ramp(bark, 2.4 - (y - 7) * 1.4 + (0.6 if x % 4 == 0 else 0)))
    for x0, dy, length in ((4, -1, 4), (8, 1, 4), (11, -1, 3), (6, 1, 3)):
        for i in range(length):
            x, y = x0 + i, 7 + dy * (i + 1) if dy < 0 else 8 + dy * (i + 1)
            if 0 <= y < 16:
                im.putpixel((x, y), ramp(bark, 1.6 + 0.5 * (i % 2)))
    for x, y, c in ((7, 3, 0x8A6A2E), (12, 4, 0x9A7A34), (10, 12, 0x7A5A26), (6, 11, 0xA08038), (3, 5, 0x6E5A24)):
        im.putpixel((x, y), rgb(c))
        im.putpixel((x + 1, y), rgb(c - 0x141008))
    im.save(tx + 'block/fallen_branch.png')
    # Bark for the thick part of the branch, which has a side.
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            furrow = math.sin(y * 1.9 + 1.2 * math.sin(x * 0.7 + y * 0.3))
            im.putpixel((x, y), ramp(bark, 1.7 + 1.4 * furrow + (0.4 if (x * 5 + y) % 11 == 0 else 0)))
    im.save(tx + 'block/fallen_branch_bark.png')
    # Skis: two long boards with their tips bent up, crossed, and the bindings.
    k.pixels([
        "..............oo",
        ".............oTo",
        "..oo........oTo.",
        ".oTo.......oWo..",
        "..oWo.....oWo...",
        "...oWo...oWo....",
        "....oWo.oWo.....",
        ".....oBoBo......",
        "......oBo.......",
        ".....oWoWo......",
        "....oBo.oWo.....",
        "...oWo...oBo....",
        "..oWo.....oWo...",
        ".oWo.......oWo..",
        ".oo.........oo..",
        "................",
    ], dict(o=0x2E1C10, W=0xB07A44, T=0xD8A464, B=0x1E1A18)).save(tx + 'item/skis.png')
    # Sleet: wet grey-white blobs, smeared a little as they fall.
    for i in range(4):
        im = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
        cx, cy = 3.5 + (i % 2) * 0.4, 3.0 + i * 0.25
        for y in range(8):
            for x in range(8):
                d = math.hypot((x - cx) / (1.6 + i * 0.2), (y - cy) / (2.2 + i * 0.3))
                if d < 1.0:
                    a = int(230 * (1.0 - d ** 2))
                    im.putpixel((x, y), (236, 242, 248, max(60, a)))
        im.save(tx + f'particle/sleet_{i}.png')


def entities(k, r):
    tx = k.TX
    # What villagers wear (see VillagerWear): mittens, a sheepskin vest with a fur collar, a hood and a kerchief. Wool and cloth are
    # light here and take their colour when drawn.
    im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    px = im.load()

    def fill(x0, y0, x1, y1, colour):
        for y in range(y0, y1):
            for x in range(x0, x1):
                px[x, y] = colour(x, y) if callable(colour) else colour

    knit = lambda x, y: (236, 236, 236, 255) if (x + (y // 2)) % 2 else (212, 212, 212, 255)
    fill(0, 0, 16, 10, knit)
    for x in range(0, 16):
        px[x, 9] = (180, 180, 180, 255)   # the cuff
    sheepskin = lambda x, y: rgb((0x8A5A32, 0x9A6A3C, 0x7E5230)[(x * 3 + y * 5) % 3])
    fill(0, 12, 28, 29, sheepskin)
    for y in range(18, 29):
        px[10, y] = rgb(0x5A3A20)   # where the two halves meet in front
        px[11, y] = rgb(0xB08050) if y % 2 else rgb(0x5A3A20)
    fur = lambda x, y: rgb((0xF4EEE2, 0xE6DCCA, 0xFFFBF2)[(x * 7 + y * 3) % 3])
    fill(28, 12, 56, 27, fur)
    cloth = lambda x, y: (226, 226, 226, 255) if (x + y) % 5 else (206, 206, 206, 255)
    fill(0, 30, 32, 48, cloth)
    # The hood is open in front and below.
    fill(9, 39, 15, 48, (0, 0, 0, 0))
    fill(16, 30, 24, 38, (0, 0, 0, 0))
    print_ = lambda x, y: (240, 240, 240, 255) if (x % 4, y % 4) in ((1, 1), (3, 3)) else (214, 214, 214, 255)
    fill(32, 30, 64, 44, print_)
    fill(40, 40, 48, 44, (0, 0, 0, 0))   # the face stays free
    fill(48, 30, 56, 38, (0, 0, 0, 0))   # no bottom
    for x in range(32, 40):
        for y in range(38, 44):
            if y - 38 > (x - 32) * 0.7 + 1:
                px[x, y] = (0, 0, 0, 0)
    for x in range(48, 56):
        for y in range(38, 44):
            if y - 38 > (55 - x) * 0.7 + 1:
                px[x, y] = (0, 0, 0, 0)
    for x, y in ((59, 43), (60, 43), (59, 42)):
        px[x, y] = (186, 186, 186, 255)   # the knot at the back
    im.save(tx + 'entity/villager_wear.png')
    # Skis on the feet (see SkiModel): pale wood with a dark edge, black bindings.
    im = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    px = im.load()
    wood = lambda x, y: rgb((0xB8844C, 0xA87440, 0xC8945A)[(x + y * 2) % 3])
    fill(0, 0, 44, 20, wood)
    for y in range(0, 20):
        px[19, y] = rgb(0x5A3A20)
        px[21, y] = rgb(0x5A3A20)
        # The top of the ski (u 22 to 25): darker edges, a light groove, and a red band at each end.
        px[22, y] = rgb(0x7A5430)
        px[23, y] = rgb(0xD8A468) if y % 3 else rgb(0xC8945A)
        px[24, y] = rgb(0x7A5430)
        if y in (2, 3, 16, 17):
            for x in (22, 23, 24):
                px[x, y] = rgb(0xB0302A if x != 23 else 0xD04A3A)
    for x in range(0, 44):
        px[x, 19] = rgb(0x6A4424)   # the edge seen from the side
    fill(0, 20, 19, 27, lambda x, y: rgb(0x1E1A18 if (x + y) % 4 else 0x3A3430))
    fill(20, 20, 32, 24, wood)
    im.save(tx + 'entity/skis.png')


# ---------------------------------------------------------------- models, states, data

def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    w(M + 'block/rink_ice.json', {"parent": "minecraft:block/cube_all", "textures": {"all": B + "rink_ice"}})
    w(A + 'blockstates/rink_ice.json', {"variants": {"": [{"model": B + "rink_ice"}, {"model": B + "rink_ice", "y": 90},
                                                         {"model": B + "rink_ice", "y": 180}, {"model": B + "rink_ice", "y": 270}]}})
    w(M + 'block/frozen_fall.json', {"parent": "minecraft:block/cube_all", "textures": {"all": B + "frozen_fall"}})
    w(M + 'block/frozen_fall_sheet.json', {"parent": "minecraft:block/block", "textures": {"ice": B + "frozen_fall", "particle": B + "frozen_fall"},
                                           "elements": [{"from": [0, 0, 0], "to": [16, 3, 16], "faces": {
                                               "up": {"texture": "#ice"}, "down": {"texture": "#ice", "cullface": "down"},
                                               **{side: {"texture": "#ice", "uv": [0, 13, 16, 16], "cullface": side} for side in ("north", "south", "west", "east")}}}]})
    w(A + 'blockstates/frozen_fall.json', {"variants": {"falling=true": {"model": B + "frozen_fall"}, "falling=false": {"model": B + "frozen_fall_sheet"}}})
    # The branch: a thick bough with bark along the middle, and the flat picture of twigs and leaves around it.
    w(M + 'block/fallen_branch.json', {"parent": "minecraft:block/block", "ambientocclusion": False,
                                       "textures": {"branch": B + "fallen_branch", "bark": B + "fallen_branch_bark", "particle": B + "fallen_branch_bark"},
                                       "elements": [
                                           {"from": [0, 0.2, 0], "to": [16, 0.2, 16], "faces": {"up": {"texture": "#branch"}, "down": {"texture": "#branch"}}},
                                           {"from": [1, 0, 6.5], "to": [15, 2, 9.5], "faces": {
                                               "up": {"texture": "#bark", "uv": [0, 0, 14, 3]}, "north": {"texture": "#bark", "uv": [0, 4, 14, 6]},
                                               "south": {"texture": "#bark", "uv": [0, 8, 14, 10]}, "west": {"texture": "#bark", "uv": [0, 12, 3, 14]},
                                               "east": {"texture": "#bark", "uv": [4, 12, 7, 14]}}}]})
    w(A + 'blockstates/fallen_branch.json', {"variants": {f"facing={f}": {"model": B + "fallen_branch", **({"y": y} if y else {})}
                                                          for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    w(M + 'item/skis.json', {"parent": "minecraft:item/generated", "textures": {"layer0": LS + "item/skis"}})
    w(A + 'particles/sleet.json', {"textures": [LS + f"sleet_{i}" for i in range(4)]})


def data(k):
    D, w = k.D, k.w
    w(D + 'loot_table/blocks/fallen_branch.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:stick",
        "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    w(D + 'loot_table/blocks/rink_ice.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:ice"}],
        "conditions": [{"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch",
                                                                                                                       "levels": {"min": 1}}]}}}]}]})
    more(k, k.T + 'mineable/pickaxe.json', [LS + "rink_ice", LS + "frozen_fall"])
    more(k, k.T + 'mineable/axe.json', [LS + "fallen_branch"])
    more(k, k.T + 'ice.json', [LS + "rink_ice", LS + "frozen_fall"])
    more(k, k.T + 'snow_layer_cannot_survive_on.json', [LS + "rink_ice"])
    k.recipe("skis", ["P P", "P P", "L L"], {"P": "#minecraft:planks", "L": "minecraft:leather"}, "minecraft:leather")


# ---------------------------------------------------------------- words

def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    for key, en, uk in (
            ("block.livingseasons.rink_ice", "Rink Ice", "Лід ковзанки"),
            ("block.livingseasons.frozen_fall", "Frozen Waterfall", "Замерзлий водоспад"),
            ("block.livingseasons.fallen_branch", "Fallen Branch", "Зламана гілка"),
            ("item.livingseasons.skis", "Skis", "Лижі"),
            ("livingseasons.look.rink", "Rink ice: skates fly over it", "Лід ковзанки: ковзани по ньому летять"),
            ("particle.livingseasons.sleet", "Sleet", "Мокрий сніг")):
        b(key, en, uk)
    info = {
        "skis": ("Wear them instead of boots. Over snow they run fast, downhill faster still, and they carry you over powder snow. On bare ground they are slow.",
                 "Вдягають замість взуття. Снігом вони мчать швидко, з гори ще швидше, і тримають на пухкому снігу. По голій землі ними йти повільно."),
    }
    for name, (en, uk) in info.items():
        b('livingseasons.info.' + name, en, uk)
    setting(k, 'caveIce', 'Ice in Caves', 'Лід у печерах', 'In a frost icicles and ice form in the mouths of caves; in the thaw they melt and the caves drip.',
            'У мороз у входах печер наростають бурульки й лід, а у відлигу тануть, і з печер капає.')
    setting(k, 'frozenFalls', 'Frozen Waterfalls', 'Замерзлі водоспади', 'In a hard frost waterfalls freeze into columns of ice and run again in the thaw.',
            'У лютий мороз водоспади замерзають у крижані колони, а у відлигу знову біжать.')
    setting(k, 'rinks', 'Rinks', 'Ковзанки', 'Still, shallow water on flat ground freezes into smooth rink ice, the fastest for skates.',
            'Стояча мілка вода на рівній землі замерзає в гладкий лід ковзанки, найшвидший для ковзанів.')
    setting(k, 'stormDamage', 'Gales Break Trees', 'Буревій ламає дерева', 'Gales break branches off trees, and now and then fell an old tree that grew by itself.',
            'Буревій ламає гілки, а часом валить старе дерево, що виросло само.')
    setting(k, 'villageChores', 'Village Chores', 'Сільські клопоти', 'Villagers sweep snow off their paths, stack and chop firewood, and their houses smoke in the cold.',
            'Селяни змітають сніг зі стежок, складають і рубають дрова, а з їхніх хат у мороз іде дим.')


def feats(k):
    a = lambda *args, **kw: advancement(k, *args, **kw)
    a('skiing', 'first_snow', LS + 'skis', ('Downhill', 'Race over the snow on skis'), ('З гори', 'Промчи снігом на лижах'), happened('skiing'))
    a('rink', 'skates', 'minecraft:ice', ('Smooth as Glass', 'Skate fast on a rink you froze yourself'),
      ('Гладенько, як скло', 'Швидко прокотися на ковзанці, що сам залив'), happened('rink'))
    a('dog_sled', 'first_snow', 'minecraft:lead', ('Mush!', 'Harness your wolves to a sled'), ('Но, вовчики!', 'Запряжи своїх вовків у санки'),
      happened('dog_sled'), frame='goal')
    a('fallen_tree', 'root', 'minecraft:stick', ('Timber!', 'See a gale fell an old tree'), ('Обережно, дерево!', 'Побач, як буревій валить старе дерево'),
      happened('fallen_tree'), hidden=True)


def pages(k):
    book(k, [chapter('winter_life', 46, LS + 'skis', ('Hard Winter', 'Сувора зима'), [
        page('sleet', 'minecraft:snowball', ('Sleet', 'Мокрий сніг'), ['first_frosts', 'winter_thaw', 'first_thaw'],
             text('At the edges of winter, when it is neither cold enough for snow nor warm enough for rain, **sleet** falls: rain and wet flakes together. It soaks through clothes faster than any rain, and wet clothes in the cold freeze.',
                  'На межі зими, коли ні мороз для снігу, ні тепло для дощу, падає **мокрий сніг**: дощ разом із мокрими пластівцями. Він промочує одяг швидше за будь-який дощ, а мокрий одяг на холоді замерзає.')),
        page('frozen_falls', 'minecraft:packed_ice', ('Frozen waterfalls and caves', 'Замерзлі водоспади й печери'), ['early_winter', 'deep_winter'],
             text('In a hard frost a **waterfall** freezes into a column of ice, and where it ran over the ground into a glassy sheet. In the thaw it melts and runs again.',
                  'У лютий мороз **водоспад** замерзає в крижану колону, а там, де вода текла по землі, у скляну кірку. У відлигу він тане й знову біжить.'),
             text('The cold also goes into **caves** as far as the daylight does: icicles grow from the roof near the mouth, and pools there freeze. In the thaw the icicles come down and the cave drips.',
                  'Холод заходить і в **печери**, наскільки сягає денне світло: біля входу зі стелі ростуть бурульки, а калюжі замерзають. У відлигу бурульки падають, а з печери капає.'),
             tip('Keep clear of a cave mouth in the thaw: melting icicles fall.', 'У відлигу бережися входу в печеру: бурульки, що тануть, падають.')),
        page('rink', 'minecraft:ice', ('A rink', 'Ковзанка'), ['early_winter', 'deep_winter'],
             text('Fill flat ground with still water one block deep, a bucket in every place. In a frost it freezes into a **rink**: ice smoother than any other, where skates go almost twice as fast.',
                  'Залий рівну землю стоячою водою на один блок углиб, відро в кожну клітинку. У мороз вона замерзне на **ковзанку**: лід, гладкіший за будь-який, по якому ковзани мчать майже вдвічі швидше.'),
             tip('A rink melts back into water in the thaw.', 'У відлигу ковзанка знову стає водою.')),
        page('skis', LS + 'skis', ('Skis', 'Лижі'), ['early_winter', 'deep_winter'],
             recipe(LS + 'skis'),
             text('Wear **skis** in the [clothes window](wardrobe) instead of boots. Over snow they run fast, downhill faster still, and they carry you over powder snow without sinking. On bare ground they are slow.',
                  '**Лижі** вдягають у [вікні одягу](wardrobe) замість взуття. Снігом вони мчать швидко, з гори ще швидше, і тримають на пухкому снігу. По голій землі ними йти повільно.')),
        page('dog_sled', LS + 'sled', ('A dog sled', 'Собача упряжка'), ['early_winter', 'deep_winter'],
             text('Lead your tame wolves on leads to a **sled** and use the sled: they go into the harness, up to four, and the leads come back to you. Sit on the sled and go forward, and the team pulls it, even on the flat and uphill.',
                  'Підведи своїх приручених вовків на повідках до **санок** і натисни на санки: вони стануть в упряжку, до чотирьох, а повідки повернуться тобі. Сядь у санки й рушай уперед, і упряжка тягне їх навіть по рівному й під гору.'),
             tip('To let the wolves go, use the sled crouching with an empty hand.', 'Щоб розпрягти вовків, натисни на санки присівши й з порожньою рукою.')),
        page('gales', 'minecraft:stick', ('Gales', 'Буревій'), ['golden_autumn', 'first_frosts', 'deep_winter'],
             text('In a gale branches break off the trees and lie about under them: break them for sticks. Now and then the wind fells a whole **old tree**: it comes down with a crack the way the wind blows, and its trunk lies along the ground.',
                  'У буревій з дерев ламаються гілки й лежать під ними: з них виходять палиці. А часом вітер валить ціле **старе дерево**: воно з тріском падає туди, куди дме вітер, і стовбур лягає вздовж землі.'),
             tip('Only trees that grew by themselves fall, and only where there is room for them.', 'Падають лише дерева, що виросли самі, і лише там, де є місце.')),
        page('village_winter', 'minecraft:spruce_log', ('Villages in winter', 'Село взимку'), ['golden_autumn', 'early_winter', 'deep_winter'],
             text('In autumn villagers stack **firewood** against their houses and through the winter chop it there. When snow lies on the paths they sweep them clear, and in the cold every house with a bed smokes from its roof.',
                  'Восени селяни складають **дрова** під стінами хат і всю зиму там їх рубають. Коли на стежках лежить сніг, вони його змітають, а в холод із даху кожної хати з ліжком іде дим.'),
             text('They dress for the weather too: hats and scarves in winter, mittens, and sheepskin vests in a hard frost, hoods in the rain, straw hats and kerchiefs in summer.',
                  'І вдягаються за погодою: взимку шапки й шарфи, рукавиці, а в лютий мороз кожушки, у дощ каптури, влітку солом\'яні капелюхи й хустки.')),
    ])])
