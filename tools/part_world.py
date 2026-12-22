"""Rare events of the overworld, and the seasons of the Nether and the End."""
import json
import math
import os
import random

from PIL import Image

SOUNDS = {
    # event: (file, how many, how far, English, Ukrainian)
    "event.eclipse": ("event/eclipse", 1, 16, "The sun goes dark", "Сонце гасне"),
    "event.meteor.fall": ("event/meteor_fall", 1, 16, "Meteorite roars", "Реве метеорит"),
    "event.meteor.impact": ("event/meteor_impact", 1, 16, "Meteorite hits the ground", "Метеорит б'ється об землю"),
    "weather.ash_storm": ("weather/ash_storm", 1, 16, "Ash storm", "Попільна буря"),
    "weather.ash_rumble": ("weather/ash_rumble", 1, 16, "Distant rumble", "Далекий гуркіт"),
    "ambient.draught": ("ambient/draught", 3, 16, "Cold draught", "Холодний протяг"),
    "event.star.fall": ("event/star_fall", 3, 48, "Star falls", "Падає зоря"),
    "event.star.chime": ("event/star_chime", 4, 48, "Star chimes", "Дзвенить зоря"),
    "entity.ball_lightning.hum": ("entity/ball_lightning", 1, 20, "Ball lightning hums", "Гуде кульова блискавка"),
    "entity.ball_lightning.burst": ("entity/ball_burst", 2, 32, "Ball lightning bursts", "Вибухає кульова блискавка"),
}


def settings(k):
    k.both("livingseasons.settings.tab.wonders", "Wonders", "Дива")
    for name, (a, b, c, d) in {
        "rareEvents": ("Rare Events", "Рідкісні події", "How often eclipses, meteorites and the like come. 1 is every few weeks of the game, 0 is never.", "Як часто бувають затемнення, метеорити й таке інше. 1 — раз на кілька ігрових тижнів, 0 — ніколи."),
        "eclipses": ("Solar Eclipses", "Сонячні затемнення", "Now and then the moon covers the sun at noon.", "Часом опівдні місяць закриває сонце."),
        "meteorites": ("Meteorites", "Метеорити", "Rocks fall from the evening sky, far from anything that somebody has built.", "Вечорами з неба падає каміння — далеко від усього, що хтось збудував."),
        "ballLightning": ("Ball Lightning", "Кульова блискавка", "Strong thunderstorms bring one now and then. It breaks nothing.", "Часом з'являється в сильну грозу. Нічого не ламає."),
        "netherSeasons": ("Seasons of the Nether", "Пори року в Незері", "Spores in spring, great heat in summer, ash in autumn and cool days in winter.", "Навесні спори, улітку велика спека, восени попіл, а взимку прохолодні дні."),
        "ashStorms": ("Ash Storms", "Попільні бурі", "Thick ash flies through the Nether, most often in autumn.", "Незером летить густий попіл, найчастіше восени."),
        "endSeasons": ("Seasons of the End", "Пори року в Енді", "Chorus trees bloom in late spring. The rest of the year is quiet.", "Наприкінці весни цвітуть хорусові дерева. Решту року там тихо."),
        "starStorms": ("Star Storms", "Зоряні бурі", "Stars fall in the End and leave glowing shards, most often in autumn and winter.", "В Енді падають зорі й лишають сяйливі уламки, найчастіше восени та взимку."),
        "eclipseMonsters": ("Monsters in an Eclipse", "Чудовиська в затемнення", "Monsters come out when the sun goes dark, more of them than at night.", "Щойно сонце гасне, вилазять чудовиська, і їх більше, ніж уночі."),
    }.items():
        k.both("livingseasons.setting." + name, a, b)
        k.both("livingseasons.setting." + name + ".about", c, d)


def sounds(k):
    path = k.R + k.A + 'sounds.json'
    known = json.load(open(path, encoding='utf-8'))
    for event, (file, count, far, en, uk) in SOUNDS.items():
        known[event] = {"subtitle": "livingseasons.subtitle." + event, "sounds": [
            {"name": "livingseasons:" + file + (f"_{i}" if count > 1 else ""), **({"attenuation_distance": far} if far != 16 else {})} for i in range(count)]}
        k.both("livingseasons.subtitle." + event, en, uk)
    k.w(k.A + 'sounds.json', known)


def eclipse(k):
    k.both("livingseasons.message.eclipse.today", "The sky is clear, and today at noon the moon will cover the sun. Find a good place to watch!", "Небо ясне, а сьогодні опівдні місяць закриє сонце. Знайди гарне місце, щоб подивитися!")
    k.both("livingseasons.message.eclipse.begins", "The moon slides over the sun…", "Місяць насувається на сонце…")
    k.both("livingseasons.message.eclipse.total", "The sun is gone. Listen how quiet it is.", "Сонце згасло. Послухай, як тихо.")
    k.both("livingseasons.command.event.eclipse", "The moon moves towards the sun. Look up!", "Місяць рушив до сонця. Дивись угору!")
    k.both("livingseasons.command.event.no_eclipse", "An eclipse needs the sun. Try /time set noon first.", "Для затемнення потрібне сонце. Спершу напиши /time set noon")
    k.both("livingseasons.command.event.eclipse_clouds", "Nobody would see it behind the clouds. Try /season weather clear first.", "За хмарами його ніхто не побачить. Спершу напиши /season weather clear")
    k.both("livingseasons.command.event.stop", "It is coming to an end.", "Уже минає.")
    k.both("livingseasons.command.event.nothing", "Nothing like that is going on.", "Нічого такого зараз немає.")


def add_tag(k, path, values):
    """Adds to a tag that another part may have written already."""
    known = json.load(open(k.R + path, encoding='utf-8'))["values"] if os.path.exists(k.R + path) else []
    k.w(path, k.tag(known + [v for v in values if v not in known]))


def noise(seed, smooth=1):
    """16 x 16 values from 0 to 1 that fit together at the edges."""
    r = random.Random(seed)
    a = [[r.random() for _ in range(16)] for _ in range(16)]
    for _ in range(smooth):
        a = [[(2 * a[y][x] + a[y][x - 1] + a[y][(x + 1) % 16] + a[y - 1][x] + a[(y + 1) % 16][x]) / 6 for x in range(16)] for y in range(16)]
    low, high = min(map(min, a)), max(map(max, a))
    return [[(v - low) / (high - low) for v in row] for row in a]


def ramp(colors, value):
    return colors[max(0, min(len(colors) - 1, int(value * len(colors))))]


# Fused crust: nearly black with a warm brown in it, as iron that has rusted a little.
ROCK = [0x131111, 0x1B1817, 0x24201E, 0x2E2926, 0x3A332F, 0x48403A]
RUST = [0x2C211B, 0x3A2A20, 0x4A3526]
# Plates of crust that the cracks of a hot meteorite run between: points in a block, which repeats on every side.
PLATE_POINTS = ((3.0, 2.5), (11.5, 3.5), (6.5, 8.0), (14.0, 10.5), (2.0, 12.0), (9.5, 14.5))
# Flecks of iron and nickel: d the side in shadow, a the metal, b the lit side, c the shine; g gold.
FLECKS = ((2, 2, ("cb.", "bad", ".dd")), (10, 1, (".cb", "cad", "ad.")), (5, 7, ("cbb.", ".bad", "..d.")), (12, 8, ("cb", "ad")),
          (1, 11, ("cb", "bad", ".d.")), (8, 12, (".cb", "cbad", ".dd.")), (13, 13, ("c", "a")), (7, 4, ("g",)), (14, 5, ("g",)), (4, 14, ("g",)))
METAL = {'a': 0x80848C, 'b': 0xB8BCC4, 'c': 0xF0F2F4, 'd': 0x4E5158, 'g': 0xE0B44A}


def rock(seed):
    """Dark stone with the thumb marks that melting leaves on a meteorite."""
    a = noise(seed, 2)
    im = [[0.25 + 0.5 * a[y][x] for x in range(16)] for y in range(16)]
    for cx, cy, r in ((3, 3, 2.6), (10, 2, 2.0), (13, 8, 2.7), (6, 9, 3.0), (2, 13, 2.0), (11, 14, 2.4)):
        for y in range(16):
            for x in range(16):
                dx, dy = (x - cx + 8) % 16 - 8, (y - cy + 8) % 16 - 8
                d = math.hypot(dx, dy)
                if d < r:
                    im[y][x] -= 0.32 * (1 - d / r) + (0.10 if dy < 0 else -0.06)
                elif d < r + 1 and dy > 0:
                    im[y][x] += 0.18
    return [[0.45 + 1.5 * (v - 0.42) for v in row] for row in im]


def picture(k, name, at, size=16):
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    for y in range(size):
        for x in range(size):
            c = at(x, y)
            if c is not None:
                im.putpixel((x, y), c if isinstance(c, tuple) else k.hx(c))
    path = k.TX + name + '.png'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)
    return im


WANDER = noise(17, 1)


def seam(x, y):
    """How far a point is from the nearest crack between two plates of crust, as the plates repeat on every side."""
    near = sorted(math.hypot((x - px + 8) % 16 - 8, (y - py + 8) % 16 - 8) for px, py in PLATE_POINTS)
    # The cracks wander a little.
    return (near[1] - near[0]) / 2 + 0.45 * (WANDER[int(y) % 16][int(x) % 16] - 0.5)


def rusty(seed):
    """Where the crust has rusted: a few soft patches."""
    a = noise(seed, 3)
    return [[max(0.0, (a[y][x] - 0.74) / 0.26) for x in range(16)] for y in range(16)]


def crust_color(stone, rust, x, y):
    if rust[y][x] > 0.15:
        return RUST[min(2, int(rust[y][x] * 2.2 + stone[y][x] * 0.8))]
    return ramp(ROCK, stone[y][x])


def simple_block(k, name, model=True):
    if model:
        k.w(k.M + f'block/{name}.json', {"parent": "minecraft:block/cube_all", "textures": {"all": k.B + name}})
        k.w(k.A + f'blockstates/{name}.json', {"variants": {"": {"model": k.B + name}}})
        k.w(k.M + f'item/{name}.json', {"parent": k.B + name})


def meteorite(k):
    stone = rock(41)
    rust = rusty(43)
    # Cooled, the cracks between the plates are only a little darker.
    picture(k, 'block/meteorite', lambda x, y: ramp(ROCK, stone[y][x] - 0.22) if seam(x + 0.5, y + 0.5) < 0.45 else crust_color(stone, rust, x, y))
    # Hot, the cracks glow: thin and dark red as it cools, wide and nearly yellow when it has just come down.
    glow = {1: (0.42, (0x4A1A12, 0x6E2416, 0x8E3016)), 2: (0.55, (0x7A2814, 0xC4481A, 0xF08024)), 3: (0.75, (0xB83E14, 0xF58A28, 0xFFD870))}
    for heat in (1, 2, 3):
        width, colors = glow[heat]
        def hot(x, y, width=width, colors=colors, heat=heat):
            e = seam(x + 0.5, y + 0.5)
            if e < width:
                return colors[2 if e < width * 0.4 else 1 if e < width * 0.75 else 0]
            base = k.hx(crust_color(stone, rust, x, y))
            # The edges of the plates warm up near the cracks.
            warm = max(0.0, 1.0 - (e - width) / 0.8) * max(0, heat - 2) * 0.3
            return (min(255, round(base[0] + 120 * warm)), min(255, round(base[1] + 28 * warm)), base[2], 255)
        picture(k, f'block/hot_meteorite_{heat}', hot)
        k.w(k.M + f'block/hot_meteorite_{heat}.json', {"parent": "minecraft:block/cube_all", "textures": {"all": k.B + f'hot_meteorite_{heat}'}})
    k.w(k.A + 'blockstates/hot_meteorite.json', {"variants": {f"heat={h}": [{"model": k.B + f'hot_meteorite_{h}', **({"y": y} if y else {})} for y in (0, 90, 180, 270)] for h in (1, 2, 3)}})
    spots = {}
    for ox, oy, rows in FLECKS:
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != '.':
                    spots[(ox + x) % 16, (oy + y) % 16] = METAL[c]
    picture(k, 'block/meteoric_ore', lambda x, y: spots.get((x, y), crust_color(stone, rust, x, y)))
    simple_block(k, 'meteorite')
    simple_block(k, 'meteoric_ore')
    k.pixels(["................", "................", "......oooo......", "....oobccboo....", "...obcccbbaao...", "...obccbbaaddo..", "..obccbbaadbado.", "..obcbbaddbbaao.",
              "..oabbaadbcbado.", "..oaaaddabbaado.", "...oadabaaaddo..", "...ooddaaadddo..", ".....ooddddoo...", ".......oooo.....", "................", "................"],
             {'o': 0x252A38, 'a': 0x6E7C92, 'b': 0x9FB0C6, 'c': 0xDCE9F5, 'd': 0x4A5468}).save(k.TX + 'item/meteoric_iron.png')
    k.pixels(["................", "................", ".....oooooo.....", "....oaabbbao....", "...oabccrbbao...", "..oabcryyrcbao..", "..oabryhhyrbao..", "..obcryhwhyrbo..",
              "..obbryhhyrcbo..", "..oabcryyrcbao..", "..oaabcrrcbbao..", "...oaabbbbaao...", "....oaaaaaao....", ".....oooooo.....", "................", "................"],
             {'o': 0x1A171D, 'a': 0x38323C, 'b': 0x57505A, 'c': 0x7A4A3C, 'r': 0xC4401A, 'y': 0xF58A28, 'h': 0xFFC85A, 'w': 0xFFF6C8}).save(k.TX + 'item/ember_stone.png')
    k.item('meteoric_iron')
    k.item('ember_stone')
    k.w(k.D + 'loot_table/blocks/meteorite.json', k.one("livingseasons:meteorite"))
    k.w(k.D + 'loot_table/blocks/hot_meteorite.json', k.one("livingseasons:meteorite"))
    silk = {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}
    def drop(item, low, high, chance=1.0, fortune=False):
        functions = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]
        if fortune:
            functions.append({"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:uniform_bonus_count", "parameters": {"bonusMultiplier": 1}})
        return {"rolls": 1, "entries": [{"type": "minecraft:item", "name": item, "functions": functions}],
                "conditions": [{"condition": "minecraft:inverted", "term": silk}] + ([{"condition": "minecraft:random_chance", "chance": chance}] if chance < 1 else [])}
    k.w(k.D + 'loot_table/blocks/meteoric_ore.json', {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "livingseasons:meteoric_ore"}], "conditions": [silk]},
        drop("livingseasons:meteoric_iron", 1, 1), drop("minecraft:raw_iron", 2, 4, fortune=True), drop("minecraft:raw_gold", 1, 2, 0.4), drop("minecraft:diamond", 1, 1, 0.08)]})
    k.recipe("ember_stone", [" M ", "MBM"], {"M": "livingseasons:meteoric_iron", "B": "minecraft:blaze_powder"}, "livingseasons:meteoric_iron")
    ours = ["livingseasons:meteorite", "livingseasons:hot_meteorite", "livingseasons:meteoric_ore"]
    add_tag(k, k.T + 'mineable/pickaxe.json', ours)
    add_tag(k, k.T + 'needs_iron_tool.json', ["livingseasons:meteoric_ore"])
    add_tag(k, k.T + 'needs_stone_tool.json', ours[:2])
    add_tag(k, k.TB + 'heat/medium.json', ["livingseasons:hot_meteorite"])
    add_tag(k, 'data/c/tags/block/ores.json', ["livingseasons:meteoric_ore"])
    k.w(k.TB + 'wild/ground.json', k.loose(["#minecraft:dirt", "#minecraft:sand", "#minecraft:base_stone_overworld", "#minecraft:badlands_terracotta", "#minecraft:coal_ores", "#minecraft:iron_ores", "#minecraft:copper_ores",
        "minecraft:gravel", "minecraft:clay", "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:calcite", "minecraft:snow_block", "minecraft:powder_snow", "minecraft:dripstone_block", "livingseasons:scorched_earth"], ["#c:ores"]))
    k.w(k.TB + 'wild/growth.json', k.tag(["#minecraft:flowers", "#minecraft:saplings", "#minecraft:replaceable_by_trees", "#minecraft:snow", "minecraft:sweet_berry_bush", "minecraft:cactus", "minecraft:sugar_cane", "minecraft:bamboo", "minecraft:moss_carpet",
        "minecraft:brown_mushroom_block", "minecraft:red_mushroom_block", "minecraft:mushroom_stem", "minecraft:bee_nest", "minecraft:vine", "minecraft:glow_lichen", "minecraft:hanging_roots", "minecraft:lily_pad", "minecraft:seagrass",
        "minecraft:tall_seagrass", "minecraft:kelp", "minecraft:kelp_plant", "livingseasons:leaf_pile", "livingseasons:hailstones", "livingseasons:mud_puddle", "livingseasons:low_snow"]))
    k.both("block.livingseasons.meteorite", "Meteorite", "Метеорит")
    k.both("block.livingseasons.hot_meteorite", "Glowing Meteorite", "Розпечений метеорит")
    k.both("block.livingseasons.meteoric_ore", "Meteoric Ore", "Метеоритна руда")
    k.both("item.livingseasons.meteoric_iron", "Meteoric Iron", "Метеоритне залізо")
    k.both("item.livingseasons.ember_stone", "Ember Stone", "Жар-камінь")
    k.both("item.livingseasons.ember_stone.about", "Never cools down. Keeps you warm from inside your bag.", "Ніколи не холоне. Гріє тебе просто з торби.")
    k.both("livingseasons.message.meteor.falls", "A fireball crosses the sky!", "Небом летить вогняна куля!")
    k.both("livingseasons.message.meteor.landed", "A meteorite has come down in the %s. Follow the smoke!", "Метеорит упав, шукай його в напрямку на %s. Іди на дим!")
    k.both("livingseasons.command.event.meteor", "It is on its way. Watch the sky!", "Уже летить. Дивись у небо!")
    k.both("livingseasons.command.event.meteor_burns", "There is no wild place for it nearby, so it burns up in the air.", "Дикої місцини поруч немає, тож він згорить у небі.")
    k.both("livingseasons.command.event.overworld", "This only happens in the overworld.", "Таке буває лише у звичайному світі.")


def nether(k):
    soft = noise(77, 1)
    ash = [0x6B6664, 0x757070, 0x7F7A78, 0x888381, 0x938E8B]
    picture(k, 'block/ash', lambda x, y: 0x55504E if soft[y][x] < 0.06 else 0xA7A19D if soft[y][x] > 0.95 else ramp(ash, soft[y][x]))
    top = {"parent": "minecraft:block/thin_block", "textures": {"ash": k.B + "ash", "particle": k.B + "ash"}}
    for n in range(1, 5):
        h = n * 2
        side = {"texture": "#ash", "uv": [0, 16 - h, 16, 16]}
        k.w(k.M + f'block/ash_{n}.json', {**top, "elements": [{"from": [0, 0, 0], "to": [16, h, 16], "faces": {
            "down": {"texture": "#ash", "cullface": "down"}, "up": {"texture": "#ash"}, **{d: {**side, "cullface": d} for d in ("north", "south", "west", "east")}}}]})
    k.w(k.A + 'blockstates/ash.json', {"variants": {f"blown={b},layers={n}": [{"model": k.B + f"ash_{n}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)] for b in ("false", "true") for n in range(1, 5)}})
    k.pixels(["................", "................", "................", "................", "........c.......", "......cdcc......", ".....bccdcb.....", "....bcdccbcb....",
              "....bbccdcbba...", "...abcbccbdcba..", "...abbcdcbbcba..", "..oaabbcbbabbao.", "..oaaabbaabaaao.", "...ooaaoaaaooo..", "......oo.oo.....", "................"],
             {'o': 0x3E3A39, 'a': 0x5F5A58, 'b': 0x78726F, 'c': 0x928C88, 'd': 0xB3ADA8}).save(k.TX + 'item/ash.png')
    k.item('ash')
    k.w(k.D + 'loot_table/blocks/ash.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": "livingseasons:ash",
        "functions": [{"function": "minecraft:set_count", "count": n, "conditions": [{"condition": "minecraft:block_state_property", "block": "livingseasons:ash", "properties": {"layers": str(n)}}]} for n in (2, 3, 4)]}]}]})
    k.w(k.D + 'recipe/gray_dye_from_ash.json', {"type": "minecraft:crafting_shapeless", "category": "misc", "group": "gray_dye", "ingredients": [{"item": "livingseasons:ash"}] * 3, "result": {"id": "minecraft:gray_dye", "count": 1}})
    k.unlock("gray_dye_from_ash", "livingseasons:ash")
    add_tag(k, k.T + 'mineable/shovel.json', ["livingseasons:ash"])
    k.w(k.TB + 'ash_settles.json', k.loose(["#minecraft:nylium", "#minecraft:base_stone_nether", "#minecraft:soul_fire_base_blocks", "#minecraft:wart_blocks", "minecraft:gravel", "minecraft:bone_block"], ["#c:netherracks"]))
    for name, count, rows in (
            ("ash_flake", 3, (("........", "..ww....", ".wwww...", ".wwwww..", "..wwww..", "...ww...", "........", "........"),
                              ("........", "........", "..www...", ".wwwww..", "..wwwww.", "....ww..", "........", "........"),
                              ("........", "........", "...w....", "..www...", "..wwww..", "...w....", "........", "........"))),
            ("ember", 2, (("........", "........", "...oo...", "..owwo..", "..owwo..", "...oo...", "........", "........"),
                          ("........", "........", "...o....", "..owo...", "..oww...", "...o....", "........", "........"))),
            ("spore", 2, (("........", "..1221..", ".123321.", ".23ww32.", ".23ww32.", ".123321.", "..1221..", "........"),
                          ("........", "........", "..1221..", "..2ww2..", "..2ww2..", "..1221..", "........", "........"))),
            ("frost", 2, (("........", "...w....", ".w.w.w..", "..www...", ".wwwww..", "..www...", ".w.w.w..", "...w...."),
                          ("........", "........", "...w....", "..www...", "...w....", "........", "........", "........"))),
            ("glitter", 2, (("...2....", "...3....", "...w....", "23www32.", "...w....", "...3....", "...2....", "........"),
                            ("........", "........", "...3....", "..3w3...", "...3....", "........", "........", "........")))):
        for i, sprite in enumerate(sprites for sprites in rows):
            im = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
            for y, row in enumerate(sprite):
                for x, c in enumerate(row):
                    if c != '.':
                        im.putpixel((x, y), {'w': (255, 255, 255, 255), 'o': (255, 235, 220, 150), '1': (255, 255, 255, 34), '2': (255, 255, 255, 80), '3': (255, 255, 255, 170)}[c])
            im.save(k.TX + f'particle/{name}_{i}.png')
        k.w(k.A + f'particles/{name}.json', {"textures": [f"livingseasons:{name}_{i}" for i in range(count)]})
    k.both("block.livingseasons.ash", "Ash", "Попіл")
    k.both("item.livingseasons.ash.about", "Feeds plants, though not every handful helps.", "Підживлює рослини, хоч і не кожна жменя.")
    for name, en, uk, hello_en, hello_uk in (
            ("spores", "Time of spores", "Пора спор", "The Nether is in its time of spores. The fungi grow and glow.", "У Незері пора спор. Гриби ростуть і світяться."),
            ("heat", "Great heat", "Велика спека", "The great heat lies over the Nether. Take something cold along.", "У Незері велика спека. Візьми із собою щось холодне."),
            ("ash", "Time of ash", "Пора попелу", "The time of ash has come to the Nether. Listen for storms.", "У Незері пора попелу. Прислухайся, чи не йде буря."),
            ("cool", "Cool days", "Прохолодні дні", "The Nether has cooled down. Good days for long ways.", "Незер охолов. Саме час для далеких мандрівок.")):
        k.both("livingseasons.nether." + name, en, uk)
        k.both("livingseasons.message.nether." + name, hello_en, hello_uk)
    k.both("livingseasons.message.ash_storm.begins", "The air turns grey, and something rumbles far away. An ash storm is coming!", "Повітря сіріє, десь далеко гуркоче. Іде попільна буря!")
    k.both("livingseasons.command.event.ash_storm", "The first flakes are falling in the Nether.", "У Незері падає перший попіл.")
    k.both("livingseasons.command.event.nether_off", "The seasons of the Nether are switched off.", "Пори року в Незері вимкнено.")
    for stage, en, uk in (("quiet", "No storm in sight", "Бурі не видно"), ("comes", "Ash storm is coming!", "Іде попільна буря!"), ("rages", "Ash storm", "Попільна буря"), ("ends", "The storm is passing", "Буря минає")):
        k.both("livingseasons.instrument.ash_storm." + stage, en, uk)


STAR = ["................", ".......ww.......", ".......ww.......", "......wccw......", "......wccw......", ".....bcwwcb.....", ".bbbbccwwccbbbb.", "bccccwwwwwwccccb",
        ".bbcccwwwwcccbb.", "...bbccwwccbb...", "....bcwwwwcb....", "....bcwccwcb....", "...bccbbbbccb...", "...bcb....bcb...", "..bbb......bbb..", "................"]


# A piece of the night sky: deep blue crystal with golden stars in it, lighter at the edges that catch the light.
NIGHT = {'a': 0x1C2366, 'b': 0x2F3F9A, 'c': 0x5B74D0, 'w': 0xBFD0FF}
STAR_GOLD = 0xFFE282
SPARKS = ((8, 6), (5, 10), (11, 9), (9, 12), (13, 11))


def starry(im, places):
    """Golden stars inside the crystal, where it is not empty."""
    for x, y in places:
        if im.getpixel((x, y))[3]:
            im.putpixel((x, y), ((STAR_GOLD >> 16) & 255, (STAR_GOLD >> 8) & 255, STAR_GOLD & 255, 255))
    return im


def end(k):
    cool = {'w': 0xFFFFFF, 'c': 0xCFE2FF, 'b': 0x7E93E6}
    starry(k.pixels(["................", ".........oo.....", "........owwo....", "........owco....", "..oo...owwcbo...", ".owco..owccbo...", ".owcbo.owcbbo...", "..owcboowcbao...",
              "..oowcbwwcbao...", "...oocwwccbaooo.", "....owwwcbbaacco", "....owcwcbbawcbo", "...owccccbaacbo.", "...ocbbbbbaabo..", "....oooaaaooo...", ".......ooo......"],
             {'o': 0x10143E, **NIGHT}), ((9, 5), (5, 8), (10, 10), (12, 12))).save(k.TX + 'item/star_shard.png')
    k.item('star_shard')
    starry(k.pixels(["................", "................", "........w.......", ".......wc.......", ".......wcb......", "...w...wcb......", "...wc..wcba.....", "...wcb.wcba..w..",
              "....cbawccba.wc.", "....wcbwcbbawcb.", ".w...cbwcbbacba.", ".wc..cbwccbacba.", "..cb.cbwcbbaba..", "..bcbabwcbbaba..", "...bbababbaaa...", "....aaaaaaaa...."],
             NIGHT), SPARKS).save(k.TX + 'block/star_shard.png')
    k.w(k.M + 'block/star_shard.json', {"parent": "minecraft:block/cross", "textures": {"cross": k.B + "star_shard"}})
    k.w(k.A + 'blockstates/star_shard.json', {"variants": {"": [{"model": k.B + "star_shard", **({"y": y} if y else {})} for y in (0, 90)]}})
    # The star behind the glass swells and sinks over eight pictures.
    frames = 8
    strip = Image.new('RGBA', (16, 16 * frames), (0, 0, 0, 0))
    for i in range(frames):
        swell = 0.5 - 0.5 * math.cos(2 * math.pi * i / frames)
        for y, row in enumerate(STAR):
            for x, c in enumerate(row):
                if c == '.':
                    continue
                base, dim = k.hx(cool[c]), k.hx({'w': 0xB8C8FF, 'c': 0x7C92E8, 'b': 0x3F4CA8}[c])
                strip.putpixel((x, 16 * i + y), tuple(round(dim[j] + (base[j] - dim[j]) * swell) for j in range(3)) + (255,))
    strip.save(k.TX + 'block/star_lantern_star.png')
    for pack in ('', 'resourcepacks/hd32/', 'resourcepacks/hd64/'):
        k.w(pack + k.A + 'textures/block/star_lantern_star.png.mcmeta', {"animation": {"frametime": 7, "interpolate": True}})
    # 0,0 to 8,8 a side, below it top and bottom, on the right the cap and the ring.
    k.pixels(["gddddddgooggoo..", "dl....ldogddgo..", "d......dgdhhdg..", "d......dgdhhdg..", "d......dogddgo..", "d......dooggoo..", "dl....ldhggggh..", "gddddddg........",
              "ogggggoo.g......", "gddddddgg.g.....", "gdllllggg.g.....", "gdllllgg.g......", "gdllllgg.g......", "gdllllggg.g.....", "gddddddgg.g.....", "oggggggo.g......"],
             {'o': 0x2A2440, 'd': 0x4A3F6E, 'g': 0x6E5F9C, 'h': 0xA493D8, 'l': 0x8A7AC0}).save(k.TX + 'block/star_lantern.png')
    f = k.face
    for name, up in (("star_lantern", 0), ("hanging_star_lantern", 2)):
        box = {"from": [4, up, 4], "to": [12, up + 8, 12], "faces": {**{d: f("#frame", uv=[0, 0, 8, 8]) for d in ("north", "south", "east", "west")}, "up": f("#frame", uv=[0, 8, 8, 16]), "down": f("#frame", uv=[0, 8, 8, 16])}}
        cap = {"from": [5, up + 8, 5], "to": [11, up + 9, 11], "faces": {**{d: f("#frame", uv=[8, 6, 14, 7]) for d in ("north", "south", "east", "west")}, "up": f("#frame", uv=[8, 0, 14, 6])}}
        ring = [{"from": [6.5, up + 9, 8], "to": [9.5, up + 14, 8], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": a}, "shade": False, "faces": {d: f("#frame", uv=[8, 8, 11, 13]) for d in ("north", "south")}} for a in ((45, -45) if up else (45,))]
        if not up:
            ring[0]["to"][1] = up + 11
            ring[0]["faces"] = {d: f("#frame", uv=[8, 8, 11, 10]) for d in ("north", "south")}
        stars = [{"from": [4.4, up + 0.5, 8], "to": [11.6, up + 7.7, 8], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": a}, "shade": False, "faces": {d: f("#star", uv=[0, 0, 16, 16]) for d in ("north", "south")}} for a in (45, -45)]
        k.w(k.M + f'block/{name}.json', {"ambientocclusion": False, "textures": {"frame": k.B + "star_lantern", "star": k.B + "star_lantern_star", "particle": k.B + "star_lantern"}, "elements": [box, cap, *ring, *stars]})
    k.w(k.A + 'blockstates/star_lantern.json', {"variants": {"hanging=false": {"model": k.B + "star_lantern"}, "hanging=true": {"model": k.B + "hanging_star_lantern"}}})
    k.pixels([".......gg.......", "......g..g......", "......g..g......", ".......gg.......", ".....hhhhhh.....", "...gddddddddg...", "...d...ww...d...", "...d...ww...d...",
              "...dbbcwwcbbd...", "...dccwwwwccd...", "...d.bcwwcb.d...", "...d.cwwwwc.d...", "...dbcb..bcbd...", "...db......bd...", "...gddddddddg...", "....oooooooo...."],
             {'o': 0x2A2440, 'd': 0x4A3F6E, 'g': 0x6E5F9C, 'h': 0xA493D8, **cool}).save(k.TX + 'item/star_lantern.png')
    k.item('star_lantern')
    k.w(k.D + 'loot_table/blocks/star_shard.json', k.one("livingseasons:star_shard"))
    k.w(k.D + 'loot_table/blocks/star_lantern.json', k.one("livingseasons:star_lantern"))
    k.recipe("star_lantern", ["NSN", "SGS", "NSN"], {"N": "minecraft:iron_nugget", "S": "livingseasons:star_shard", "G": "minecraft:glass"}, "livingseasons:star_shard")
    add_tag(k, k.T + 'mineable/pickaxe.json', ["livingseasons:star_lantern"])
    k.w(k.TB + 'stars_rest.json', k.loose(["minecraft:end_stone"], ["#c:end_stones"]))
    for i, rows in enumerate((("........", "...pp...", "..pppl..", "..pplll.", ".dppll..", ".ddpp...", "..d.....", "........"), ("........", "........", "..ppl...", ".dpppl..", "..dppl..", "...dd...", "........", "........"))):
        k.pixels(rows, {'p': 0xF4E4FF, 'l': 0xFFFFFF, 'd': 0xB79AD0}, (8, 8)).save(k.TX + f'particle/chorus_petal_{i}.png')
    k.w(k.A + 'particles/chorus_petal.json', {"textures": ["livingseasons:chorus_petal_0", "livingseasons:chorus_petal_1"]})
    k.both("block.livingseasons.star_shard", "Star Shard", "Уламок зорі")
    k.both("item.livingseasons.star_shard", "Star Shard", "Уламок зорі")
    k.both("item.livingseasons.star_shard.about", "Crush it in your hand, and you fall as softly as a feather.", "Розчави в руці — і падатимеш легко, як пір'їна.")
    k.both("block.livingseasons.star_lantern", "Star Lantern", "Зоряний ліхтар")
    k.both("entity.livingseasons.falling_star", "Falling Star", "Падуча зоря")
    for name, en, uk, hello_en, hello_uk in (
            ("quiet", "Quiet time", "Тиха пора", "The End lies quiet.", "В Енді тихо."),
            ("bloom", "Chorus bloom", "Цвіте хорус", "The chorus trees of the End are in bloom.", "В Енді цвітуть хорусові дерева.")):
        k.both("livingseasons.end." + name, en, uk)
        k.both("livingseasons.message.end." + name, hello_en, hello_uk)
    k.both("livingseasons.message.star_storm.begins", "The sky shimmers, and the stars begin to fall. Even the endermen look up.", "Небо мерехтить, і зорі починають падати. Навіть ендермени дивляться вгору.")
    k.both("livingseasons.command.event.star_storm", "The stars in the End begin to fall.", "В Енді починають падати зорі.")
    k.both("livingseasons.command.event.end_off", "The seasons of the End are switched off.", "Пори року в Енді вимкнено.")
    for stage, en, uk in (("quiet", "The stars stand still", "Зорі стоять на місці"), ("comes", "A star storm is coming", "Іде зоряна буря"), ("rages", "Star storm", "Зоряна буря"), ("ends", "The last stars are falling", "Падають останні зорі")):
        k.both("livingseasons.instrument.star_storm." + stage, en, uk)


def ball(k):
    k.pixels(["......kkkk......", "......kjjk......", ".......gg.......", "......gwwg......", ".....g....g.....", "....g..b...g....", "...g..bcb...g...", "..gw.bcwcbb..g..",
              "..g.bcwwwcb..g..", "..g..bcwwwcb.g..", "..g.b.bcwcb..g..", "..g..b.bcb.b.g..", "...g....b.b.g...", "....g......g....", ".....gggggg.....", "................"],
             {'k': 0x6B4A2E, 'j': 0xA47848, 'g': 0xC9D6E2, 'w': 0xFFFFFF, 'b': 0x6C7CF4, 'c': 0xB8C6FF}).save(k.TX + 'item/bottled_lightning.png')
    k.item('bottled_lightning')
    k.both("item.livingseasons.bottled_lightning", "Bottled Lightning", "Блискавка в пляшці")
    k.both("item.livingseasons.bottled_lightning.about", "Throw it, and a bolt strikes. Only monsters need to fear it.", "Кинь — і вдарить блискавка. Боятися її слід лише чудовиськам.")
    k.both("entity.livingseasons.ball_lightning", "Ball Lightning", "Кульова блискавка")
    k.both("entity.livingseasons.bottled_lightning", "Bottled Lightning", "Блискавка в пляшці")
    k.both("livingseasons.message.ball_lightning.near", "Something crackles nearby. Ball lightning! Keep still, or fetch a glass bottle.", "Десь поруч тріщить. Кульова блискавка! Не ворушись або неси скляну пляшку.")
    k.both("livingseasons.message.ball_lightning.wild", "Ouch! Wait until it calms down.", "Ай! Зачекай, поки вона притихне.")
    k.both("livingseasons.command.event.ball_lightning", "It crackles somewhere close by.", "Тріщить десь зовсім поруч.")
    for name, en, uk in (("eclipse", "Eclipse", "Затемнення"), ("meteor", "Meteorite", "Метеорит"), ("ball_lightning", "Ball Lightning", "Куля-блискавка"), ("ash_storm", "Ash Storm", "Попільна буря"), ("star_storm", "Star Storm", "Зоряна буря")):
        k.both("livingseasons.settings.wonder." + name, en, uk)


def glow(k):
    """A soft round light, white and premultiplied, so that adding it to the picture never shows its square."""
    size = 64
    rings, power = (0.0, 0.14, 0.4, 1.0), (1.0, 0.52, 0.17, 0.0)
    im = Image.new('RGBA', (size, size))
    for y in range(size):
        for x in range(size):
            r = math.hypot(x + 0.5 - size / 2, y + 0.5 - size / 2) / (size / 2)
            # The middle is solid white: lines and rings that are drawn with it take their colour from their corners alone.
            a = 1.0 if r < 0.08 else 0.0
            for i in range(3 if r >= 0.08 else 0):
                if rings[i] <= r < rings[i + 1]:
                    t = (r - rings[i]) / (rings[i + 1] - rings[i])
                    a = power[i] + (power[i + 1] - power[i]) * t
            v = round(255 * a)
            im.putpixel((x, y), (v, v, v, v))
    os.makedirs(k.TX + 'misc', exist_ok=True)
    im.save(k.TX + 'misc/glow.png')


def sheet(k, names, path):
    """All of the textures side by side, to look at them."""
    out = Image.new('RGB', (8 * 136, (len(names) + 7) // 8 * 136), (112, 130, 108))
    for i, name in enumerate(names):
        im = Image.open(k.TX + name + '.png').convert('RGBA')
        im = im.crop((0, 0, im.width, im.width)).resize((128, 128), Image.NEAREST)
        out.paste(im, (i % 8 * 136 + 4, i // 8 * 136 + 4), im)
    out.save(path)


def build(k):
    settings(k)
    sounds(k)
    eclipse(k)
    meteorite(k)
    nether(k)
    end(k)
    ball(k)
    glow(k)
    sheet(k, ['block/meteorite', 'block/hot_meteorite_1', 'block/hot_meteorite_2', 'block/hot_meteorite_3', 'block/meteoric_ore', 'item/meteoric_iron', 'item/ember_stone', 'block/ash', 'item/ash', 'particle/ash_flake_0', 'particle/ember_0', 'particle/spore_0', 'particle/frost_0', 'particle/glitter_0', 'item/star_shard', 'block/star_shard', 'block/star_lantern', 'block/star_lantern_star', 'item/star_lantern', 'particle/chorus_petal_0', 'item/bottled_lightning'], '/tmp/world.png')
