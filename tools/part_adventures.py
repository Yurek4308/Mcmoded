"""1.15: the village and adventures. Frost crystals in caves, race flags, the naturalist's journal, the frost spirit and the
will-o'-the-wisp, the loot of snowed-in camps, sunken chests and wisp hoards, and the words, settings, advancements and a
chapter of the book for snowball fights, seasonal prices, storms in the village, the fishing contest and records. 16x pictures;
32x and 64x come from hd_base."""
import math
import random

from PIL import Image, ImageDraw, ImageFilter

from part_guide import advancement, book, chapter, happened, has, page, recipe, text, tip

LS = 'livingseasons:'
WINTER = ['first_frosts', 'early_winter', 'deep_winter', 'winter_thaw']
SUMMER = ['early_summer', 'high_summer', 'late_summer']
AUTUMN = ['indian_summer', 'golden_autumn']
ALL_YEAR = ['first_thaw', 'spring', 'blossom'] + SUMMER + AUTUMN + WINTER


def build(k):
    textures(k)
    models(k)
    data(k)
    words(k)
    feats(k)
    pages(k)


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def icon(rows, pal):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in pal:
                im.putpixel((x, y), rgb(pal[c]))
    return im


# ---------------------------------------------------------------- textures

def crystals():
    """A cluster of frost crystals hanging from the roof: long thin points of pale blue ice, lighter at the edges."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = im.load()
    for x0, length, width in ((3, 11, 1), (6, 15, 2), (9, 9, 1), (11, 13, 2), (14, 7, 1), (1, 6, 1)):
        for y in range(length):
            w = max(0, round(width * (1.0 - y / length)))
            for dx in range(-w, w + 1):
                x = x0 + dx
                if 0 <= x < 16:
                    edge = abs(dx) == w
                    px[x, y] = rgb(0xEAF8FF if edge else (0xA8DCF4 if (x + y) % 3 else 0x7CC4EC), 230 if edge else 200)
        px[x0, length - 1] = rgb(0xFFFFFF)
    return im


def flag_texture():
    """The flag: red and white squares on the top part, and the grey pole below."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y in range(0, 8):
        for x in range(0, 14):
            px[x, y] = rgb(0xD23A2E if (x // 2 + y // 2) % 2 == 0 else 0xF4F0E8)
    for y in range(8, 16):
        for x in range(0, 2):
            px[x, y] = rgb(0x8A8E94 if x == 0 else 0x6A6E74)
    return im


ITEMS = {
    'naturalist_journal': (["................", "..bbbbbbbbbbb...", "..bgggggggggpb..", "..bggglggggpb...", "..bgglllgggpb...", "..bggllllggpb...",
                            "..bgglllgggpb...", "..bggglggggpb...", "..bgggdggggpb...", "..bgggdggggpb...", "..bggggggggpb...", "..bggggggggpb...",
                            "..bbbbbbbbbbpb..", "...ppppppppppb..", "....bbbbbbbbb...", "................"],
                           {'b': 0x3E2A18, 'g': 0x4E6E34, 'l': 0xB8D86A, 'd': 0x2E4420, 'p': 0xEEE4CC}),
    'race_flag': (["................", ".frrwwrrww......", ".frrwwrrww......", ".fwwrrwwrr......", ".fwwrrwwrr......", ".frrwwrrww......",
                   ".frrwwrrww......", ".f..............", ".f..............", ".f..............", ".f..............", ".f..............",
                   ".f..............", ".f..............", "ooo.............", "................"],
                  {'f': 0x7A7E84, 'r': 0xD23A2E, 'w': 0xF4F0E8, 'o': 0x5A3A22}),
}


def glow():
    """A soft round glow, bright in the middle and fading to nothing. The spirit is drawn with it, added to what is behind."""
    size = 32
    im = Image.new('RGBA', (size, size), (0, 0, 0, 255))
    px = im.load()
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - size / 2 + 0.5, y - size / 2 + 0.5) / (size / 2)
            v = max(0.0, 1.0 - d) ** 1.8
            core = max(0.0, 1.0 - d * 3.0)
            c = min(255, round(255 * (v * 0.85 + core * 0.6)))
            px[x, y] = (c, c, c, 255)
    return im


def textures(k):
    tx = k.TX
    crystals().save(tx + 'block/frost_crystal.png')
    flag_texture().save(tx + 'block/race_flag.png')
    for name, (rows, pal) in ITEMS.items():
        icon(rows, pal).save(tx + f'item/{name}.png')
    import os
    os.makedirs(tx + 'entity', exist_ok=True)
    glow().save(tx + 'entity/spirit.png')


# ---------------------------------------------------------------- models

def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    w(M + 'block/frost_crystal.json', {"parent": "minecraft:block/cross", "textures": {"cross": B + "frost_crystal"}})
    w(A + 'blockstates/frost_crystal.json', {"variants": {"": {"model": B + "frost_crystal"}}})
    w(M + 'item/frost_crystal.json', {"parent": "minecraft:item/generated", "textures": {"layer0": B + "frost_crystal"}})
    pole = {"from": [7, 0, 7], "to": [9, 16, 9], "faces": {f: {"texture": "#flag", "uv": [0, 8, 2, 16]} for f in ('north', 'south', 'east', 'west')}}
    pole["faces"]["up"] = {"texture": "#flag", "uv": [0, 8, 2, 10]}
    pole["faces"]["down"] = {"texture": "#flag", "uv": [0, 8, 2, 10]}
    cloth = {"from": [9, 9, 8], "to": [16, 15.5, 8], "shade": False,
             "faces": {"north": {"texture": "#flag", "uv": [0, 0, 14, 8]}, "south": {"texture": "#flag", "uv": [14, 0, 0, 8]}}}
    w(M + 'block/race_flag.json', {"parent": "minecraft:block/block", "textures": {"particle": B + "race_flag", "flag": B + "race_flag"},
                                   "elements": [pole, cloth]})
    w(A + 'blockstates/race_flag.json', {"variants": {"": {"model": B + "race_flag"}}})
    for name in ITEMS:
        k.item(name)


# ---------------------------------------------------------------- data

def chest(rolls, entries):
    return {"type": "minecraft:chest", "pools": [{"rolls": rolls, "entries": entries}]}


def thing(name, weight, low=1, high=1):
    entry = {"type": "minecraft:item", "name": name, "weight": weight}
    if high > 1:
        entry["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]
    return entry


def data(k):
    D, w = k.D, k.w
    w(D + 'loot_table/blocks/frost_crystal.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "name": LS + "frost_crystal", "conditions": [{"condition": "minecraft:match_tool", "predicate": {
                "predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]},
            {"type": "minecraft:item", "name": LS + "frost_crystal", "conditions": [{"condition": "minecraft:random_chance", "chance": 0.5}]}]}]}]})
    w(D + 'loot_table/blocks/race_flag.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": LS + "race_flag"}],
                                                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # What a traveller the winter caught had left.
    w(D + 'loot_table/chests/winter_camp.json', chest({"type": "minecraft:uniform", "min": 4, "max": 7}, [
        thing("minecraft:bread", 10, 1, 3), thing("minecraft:coal", 8, 2, 6), thing("minecraft:torch", 8, 3, 8), thing("minecraft:leather", 6, 1, 3),
        thing("minecraft:compass", 3), thing("minecraft:map", 3), thing("minecraft:iron_ingot", 5, 1, 3), thing("minecraft:emerald", 4, 1, 4),
        thing(LS + "warm_hat", 3), thing(LS + "mittens", 3), thing(LS + "scarf", 3), thing(LS + "felt_boots", 2), thing(LS + "thermos", 2),
        thing(LS + "skis", 2), thing(LS + "smoked_meat", 6, 1, 3), thing(LS + "dried_fish", 5, 1, 3), thing(LS + "herb_tea", 4), thing("minecraft:spyglass", 1)]))
    # Washed out of the bed of a pond in a drought.
    w(D + 'loot_table/chests/sunken.json', chest({"type": "minecraft:uniform", "min": 3, "max": 6}, [
        thing("minecraft:gold_nugget", 10, 2, 8), thing("minecraft:iron_nugget", 10, 3, 9), thing("minecraft:emerald", 6, 1, 5),
        thing("minecraft:gold_ingot", 4, 1, 2), thing("minecraft:nautilus_shell", 2), thing("minecraft:clay_ball", 8, 2, 6),
        thing("minecraft:bottle_o_enchanting", 3, 1, 3), thing("minecraft:name_tag", 2), thing("minecraft:fishing_rod", 4),
        thing("minecraft:diamond", 1), thing(LS + "fishing_net", 2), thing("minecraft:music_disc_13", 1)]))
    # A wisp's hoard: odd things, a little gold.
    w(D + 'loot_table/chests/wisp.json', chest({"type": "minecraft:uniform", "min": 2, "max": 5}, [
        thing("minecraft:gold_nugget", 10, 3, 10), thing("minecraft:glowstone_dust", 8, 2, 6), thing("minecraft:amethyst_shard", 6, 1, 4),
        thing("minecraft:emerald", 5, 1, 3), thing("minecraft:lapis_lazuli", 6, 2, 6), thing("minecraft:experience_bottle", 4, 1, 3),
        thing("minecraft:ender_pearl", 2), thing("minecraft:golden_apple", 1), thing(LS + "star_shard", 2), thing("minecraft:candle", 6, 1, 3)]))
    k.recipe("race_flag", ["RWR", "|  ", "|  "], {"R": "minecraft:red_wool", "W": "minecraft:white_wool", "|": "minecraft:stick"}, "minecraft:red_wool")
    k.shapeless("naturalist_journal", [{"item": "minecraft:book"}, {"item": "minecraft:feather"}, {"item": "minecraft:ink_sac"},
                                       {"tag": "minecraft:leaves"}], "minecraft:book")
    from part_outdoors import more
    more(k, 'data/minecraft/tags/block/mineable/pickaxe.json', [LS + 'frost_crystal'])


# ---------------------------------------------------------------- words

ENTRIES = {
    'first_snow': ('The first snow', 'Перший сніг'), 'snowdrop': ('A snowdrop', 'Пролісок'), 'birch_sap': ('Birch sap', 'Березовий сік'),
    'nest_eggs': ('Eggs from a nest', 'Яйця з гнізда'), 'rainbow': ('A rainbow', 'Веселка'), 'firefly': ('A firefly', 'Світлячок'),
    'hail_hit': ('Caught in hail', 'Під градом'), 'tornado': ('A tornado', 'Смерч'), 'sandstorm': ('A sandstorm', 'Піщана буря'),
    'mushrooms': ('Mushrooms in the woods', 'Гриби в лісі'), 'apple_picked': ('Apples from the tree', 'Яблука з дерева'),
    'flood': ('A spring flood', 'Весняна повінь'), 'aurora': ('The northern lights', 'Північне сяйво'), 'meteorite': ('A fallen star', 'Метеорит'),
    'star_shard': ('A star shard', 'Уламок зорі'), 'ice_fishing': ('Fishing through ice', 'Підлідна риболовля'), 'net_catch': ('A catch in a net', 'Улов у сітку'),
    'rink': ('Skating on a rink', 'Ковзанка'), 'igloo': ('A night in an igloo', 'Ніч в іглу'), 'hot_spring': ('A hot spring', 'Гаряче джерело'),
    'woke_bear': ('A bear woken', 'Розбуджений ведмідь'), 'fallen_tree': ('A tree the storm felled', 'Дерево, яке звалила буря'),
    'deep_winter': ('The depth of winter', 'Глибока зима'), 'sauna': ('A steam bath', 'Лазня'),
}


def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    for key, en, uk in (('block.livingseasons.frost_crystal', 'Frost Crystals', 'Морозні кристали'), ('block.livingseasons.race_flag', 'Race Flag', 'Прапорець для перегонів'),
                        ('item.livingseasons.naturalist_journal', 'Naturalist\'s Journal', 'Щоденник натураліста'),
                        ('entity.livingseasons.spirit', 'Spirit', 'Дух')):
        b(key, en, uk)
    for entry, (en, uk) in ENTRIES.items():
        b('livingseasons.journal.' + entry, en, uk)
    b('livingseasons.journal.count', 'Seen: %s of %s', 'Побачено: %s з %s')
    b('livingseasons.journal.record', '%s: %s', '%s: %s')
    for record, en, uk in (('coldest', 'Coldest felt', 'Найсильніший мороз'), ('ski_run', 'Longest ski run, blocks', 'Найдовший спуск на лижах, блоків'),
                           ('catch', 'Most fish in a day', 'Найбільше риби за день'), ('race', 'Fastest race, seconds', 'Найшвидші перегони, секунд')):
        b('livingseasons.record.' + record, en, uk)
    b('livingseasons.message.record', 'New record! %s: %s', 'Новий рекорд! %s: %s')
    b('livingseasons.command.records_none', 'No records yet: live through a frost, ski down a slope, race between flags or fish all day',
      'Рекордів ще нема: переживи мороз, з\'їдь на лижах, пробіжи між прапорцями чи порибаль цілий день')
    b('livingseasons.command.record_line', '%s: %s', '%s: %s')
    b('livingseasons.message.race_start', 'Go! Run to another flag', 'Старт! Біжи до іншого прапорця')
    b('livingseasons.message.race_time', 'Time: %s s (best %s s)', 'Час: %s с (найкращий %s с)')
    b('livingseasons.message.race_best', 'Best time: %s s!', 'Найкращий час: %s с!')
    b('livingseasons.message.contest_begins', 'The village holds a fishing contest today: catch %s fish by sunset for a prize',
      'Сьогодні в селі змагання рибалок: впіймай %s риб до заходу сонця й отримай нагороду')
    b('livingseasons.message.contest_won', 'You caught %s fish and won the contest: %s emeralds', 'Ти впіймав %s риб і переміг у змаганні: %s смарагдів')
    b('livingseasons.message.contest_over', 'The contest is over: you caught %s fish. Try again another day', 'Змагання скінчилося: ти впіймав %s риб. Спробуй іншого дня')
    b('livingseasons.camp.note_title', 'A Note Left Behind', 'Залишена записка')
    b('livingseasons.camp.note_0', 'Third day of snow. The fire will not catch, the wood is wet through. I am going down to the valley while I still can. Whoever finds this, take what you need.',
      'Третій день сніг. Вогонь не береться, дрова наскрізь мокрі. Спускаюся в долину, поки ще можу. Хто знайде, бери, що треба.')
    b('livingseasons.camp.note_1', 'The blizzard caught us on the ridge. We left the tent and most of the load. If the weather holds we will come back for it in spring.',
      'Хуртовина застала нас на хребті. Лишили намет і більшу частину поклажі. Якщо погода дасть, повернемося по неї навесні.')
    b('livingseasons.camp.note_2', 'Saw a light drifting between the trees at night, cold and blue. In the morning the fire was out and frost on everything. I am not staying another night.',
      'Уночі між деревами пливло світло, холодне й синє. Зранку вогонь згас, а все вкрив іній. Ще на ніч я тут не лишуся.')
    for name, en, uk in (
            ('frost_crystal', 'Grows from the roof of a cave near its mouth in a hard frost, and glitters in the dark. It melts in the thaw: pick it in time.',
             'Виростає зі стелі печери біля входу в сильний мороз і мерехтить у темряві. У відлигу тане: зірви вчасно.'),
            ('race_flag', 'Set two flags at least sixteen blocks apart and run, ride or ski from one to the other: the time is told, and the best kept as a record.',
             'Постав два прапорці щонайменше за шістнадцять блоків один від одного й біжи, їдь чи мчи на лижах від одного до другого: покаже час, а найкращий збереже як рекорд.'),
            ('naturalist_journal', 'Open it to see what of the year you have seen, and your records. Whoever fills it all in has seen a whole year.',
             'Відкрий, щоб побачити, що з року ти вже бачив, і свої рекорди. Хто заповнить усе, той прожив цілий рік.')):
        b('livingseasons.info.' + name, en, uk)
    setting(k, 'seasonalPrices', 'Seasonal Prices', 'Ціни за сезоном',
            'Villagers sell food dearer in winter and cheaper in summer, and the wandering trader brings the wares of the season.',
            'Селяни продають їжу дорожче взимку й дешевше влітку, а мандрівний торговець привозить товари за сезоном.')
    setting(k, 'adventures', 'Adventures', 'Пригоди',
            'Camps snowed in in the winter woods, droughts that bare sunken chests, frost spirits on blizzard nights and will-o\'-the-wisps over autumn marshes.',
            'Занесені снігом табори в зимовому лісі, посуха, що оголює затонулі скрині, морозні духи в ночі хуртовин і блукаючі вогники над осінніми болотами.')


def feats(k):
    advancement(k, 'snowball_fight', 'first_snow', 'minecraft:snowball', ('Snow War', 'Throw a snowball at a village child, and get one back'),
                ('Снігова війна', 'Влуч сніжкою в сільську дитину й отримай у відповідь'), happened('snowball_fight'))
    advancement(k, 'fishing_contest', 'root', 'minecraft:cod', ('Best on the Bank', 'Win the village fishing contest'),
                ('Найкращий рибалка', 'Переможи в сільському змаганні рибалок'), happened('fishing_contest'), frame='goal')
    advancement(k, 'race', 'root', LS + 'race_flag', ('Ready, Steady...', 'Run between two race flags'),
                ('На старт!', 'Пробіжи між двома прапорцями'), happened('race'))
    advancement(k, 'frost_crystal', 'first_snow', LS + 'frost_crystal', ('Ice Flowers', 'Pick frost crystals in a cave'),
                ('Крижані квіти', 'Зірви морозні кристали в печері'), has(LS + 'frost_crystal'))
    advancement(k, 'naturalist', 'root', LS + 'naturalist_journal', ('A Whole Year', 'Fill in all of the naturalist\'s journal'),
                ('Цілий рік', 'Заповни весь щоденник натураліста'), happened('naturalist'), frame='challenge')


def pages(k):
    book(k, [chapter('adventures', 52, LS + 'naturalist_journal', ('Village and Adventures', 'Село й пригоди'), [
        page('journal', LS + 'naturalist_journal', ('The naturalist\'s journal', 'Щоденник натураліста'), ALL_YEAR,
             recipe(LS + 'naturalist_journal'),
             text('A **naturalist\'s journal** keeps what you have seen of the year: the first snow and the first snowdrop, a rainbow, the northern lights, a tornado, a bear woken in its den... Open it to see what is still missing, and your records. Fill in all of it to have seen a whole year.',
                  '**Щоденник натураліста** зберігає, що ти бачив за рік: перший сніг і перший пролісок, веселку, північне сяйво, смерч, розбудженого ведмедя... Відкрий його, щоб побачити, чого ще бракує, і свої рекорди. Заповни все, і ти прожив цілий рік.'),
             tip('/season records lists your records too.', 'Команда /season records теж показує рекорди.')),
        page('village_year', 'minecraft:bell', ('The village through the year', 'Село протягом року'), ALL_YEAR,
             text('In a **storm** villagers hurry home and sit it out. **Food** costs more in winter and less in summer, and villagers pay more for food in winter. The **wandering trader** brings what belongs to the season: seeds in spring, ice he buys in summer, the harvest in autumn, skis and goggles in winter.',
                  'У **негоду** селяни поспішають додому й перечікують. **Їжа** взимку дорожча, а влітку дешевша, і взимку селяни платять за їжу більше. **Мандрівний торговець** привозить те, що до сезону: навесні насіння, влітку купує лід, восени врожай, узимку лижі й окуляри.')),
        page('snowball_fights', 'minecraft:snowball', ('Snowball fights', 'Бійки в сніжки'), WINTER,
             text('In winter the village **children** throw snowballs at each other on the snow and heap up little snow forts by the bell. Hit one with a snowball, and they will throw back at you.',
                  'Узимку сільські **діти** кидаються сніжками на снігу й ліплять біля дзвона маленькі снігові фортеці. Влуч сніжкою в когось, і тобі прилетить у відповідь.')),
        page('fishing_contest', 'minecraft:fishing_rod', ('The fishing contest', 'Змагання рибалок'), SUMMER,
             text('Every third day of summer the village holds a **fishing contest** from the morning till sunset. Be near a village in the morning to join, and catch five fish by evening for a prize of emeralds.',
                  'Кожного третього дня літа село влаштовує **змагання рибалок** від ранку до заходу сонця. Будь уранці біля села, щоб узяти участь, і впіймай до вечора п\'ять риб, щоб отримати смарагди.')),
        page('races', LS + 'race_flag', ('Races and records', 'Перегони й рекорди'), ALL_YEAR,
             recipe(LS + 'race_flag'),
             text('Set two **race flags** at least sixteen blocks apart. Pass one and the clock starts; pass the other and you are told your time. The best is kept as a **record**, with the coldest frost you lived through, your longest run on skis and the most fish in a day.',
                  'Постав два **прапорці** щонайменше за шістнадцять блоків один від одного. Пробіжи повз один, і час пішов; повз другий, і тобі скажуть час. Найкращий зберігається як **рекорд**, разом із найсильнішим морозом, який ти пережив, найдовшим спуском на лижах і найбільшим уловом за день.')),
        page('frost_crystals', LS + 'frost_crystal', ('Frost crystals', 'Морозні кристали'), WINTER,
             text('In a **hard frost** clusters of **frost crystals** grow from the roof of caves near the mouth, where the cold reaches, and glitter in the dark. They melt in the thaw. Picked with silk touch they always come away; otherwise half the time.',
                  'У **сильний мороз** зі стелі печер біля входу, куди доходить холод, ростуть **морозні кристали** й мерехтять у темряві. У відлигу вони тануть. Зі шовковим дотиком їх завжди можна зібрати, інакше лише через раз.')),
        page('camps', 'minecraft:campfire', ('Snowed-in camps', 'Занесені табори'), WINTER,
             text('In the snowy woods in winter you may come upon the **camp** of a traveller the winter caught: a little tent under the snow, a dead fire, a chest with what was left, and a note.',
                  'У засніженому лісі взимку можна натрапити на **табір** мандрівника, якого застала зима: маленький намет під снігом, згасле вогнище, скриня з тим, що лишилося, і записка.')),
        page('drought', 'minecraft:mud', ('Drought', 'Посуха'), SUMMER,
             text('In a **heatwave** in summer the shallow edges of lakes and rivers dry to **mud**. Now and then the drying bed bares an old **sunken chest**. The rain fills the shores again.',
                  'У **спеку** влітку мілкі краї озер і річок пересихають на **болото**. Іноді дно, що висихає, відкриває стару **затонулу скриню**. Дощ знову наповнює береги.')),
        page('spirits', 'minecraft:soul_lantern', ('Spirits', 'Духи'), WINTER + AUTUMN,
             text('On a **blizzard night** a **frost spirit** may come out of the storm, a cold blue light that creeps to fires and puts them out. It shrinks back from a torch held up. On an **autumn night** over a marsh or river a **will-o\'-the-wisp** drifts: follow it, and it leads you on and on, and at the end there may be a hidden chest.',
                  '**Ночі хуртовини** з бурі може вийти **морозний дух**, холодне синє світло, яке підкрадається до вогнищ і гасить їх. Від піднятого смолоскипа він відступає. **Осінньої ночі** над болотом чи річкою пливе **блукаючий вогник**: іди за ним, і він вестиме тебе далі й далі, а наприкінці може бути схована скриня.'),
             tip('A wisp cannot be caught or hurt.', 'Блукаючий вогник неможливо впіймати чи поранити.')),
    ])])
