"""1.13: life that keeps the calendar. The brown bear's coat (on the layout of the game's bear model, painted here), cranes seen
from below, a nest with eggs, midges; their models, loot, damage, sounds, words, settings, advancements and a chapter of the book.
The pictures are 16x; 32x and 64x come from hd_base."""
import json
import math
import random

from PIL import Image

from part_guide import advancement, book, chapter, happened, page, text, tip

LS = 'livingseasons:'
SPRING = ['first_thaw', 'spring', 'blossom']
SUMMER = ['early_summer', 'high_summer', 'late_summer']
AUTUMN = ['indian_summer', 'golden_autumn', 'first_frosts']
WINTER = ['early_winter', 'deep_winter', 'winter_thaw']
ALL_YEAR = SPRING + SUMMER + AUTUMN + WINTER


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
    return tuple(max(0, min(255, round(v * f))) for v in c[:3]) + (255,)


# ---------------------------------------------------------------- textures

def fur(w, h, base, seed, streak=0.18):
    """Fur: a base colour with darker and lighter hairs running down."""
    r = random.Random(seed)
    im = Image.new('RGBA', (w, h), rgb(base))
    px = im.load()
    for x in range(w):
        drift = r.uniform(-0.08, 0.08)
        for y in range(h):
            v = 1.0 + drift + r.uniform(-streak, streak) * (0.6 if y % 2 else 1.0)
            px[x, y] = shade(rgb(base), v)
    return im


def box(px, u, v, w, h, d, color, seed, streak=0.16):
    """Paints the six faces of a box of a model at its place on the texture, in fur of this colour."""
    r = random.Random(seed)
    for (x0, y0, ww, hh) in ((u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h),
                             (u + d + w + d, v + d, w, h)):
        for x in range(x0, x0 + ww):
            for y in range(y0, y0 + hh):
                if 0 <= x < 128 and 0 <= y < 64:
                    px[x, y] = shade(rgb(color), 1.0 + r.uniform(-streak, streak))


def brown_bear():
    """The coat of a brown bear on the layout of the game's bear model, 128 by 64: a head with a pale muzzle, dark eyes and
    nose and round ears, a body darker along the back, and legs that darken to the paws."""
    im = Image.new('RGBA', (128, 64), (0, 0, 0, 0))
    px = im.load()
    coat, dark, pale, paw = 0x6B4A2E, 0x4E341F, 0xA27C55, 0x2E1E12
    box(px, 0, 0, 7, 7, 7, coat, 1)                     # head
    box(px, 0, 44, 5, 3, 3, pale, 2, 0.08)              # muzzle
    box(px, 26, 0, 2, 2, 1, dark, 3)                    # ears
    box(px, 0, 19, 14, 14, 11, coat, 4)                 # body
    box(px, 39, 0, 12, 12, 10, coat, 5)                 # shoulders
    box(px, 50, 22, 4, 10, 8, dark, 6)                  # hind legs
    box(px, 50, 40, 4, 10, 6, dark, 7)                  # front legs
    # The back of the body darker, as on a real bear, and a lighter belly.
    for x in range(11, 25):
        for y in range(19, 30):
            if px[x, y][3]:
                px[x, y] = shade(px[x, y], 0.82)
    for x in range(36, 50):
        for y in range(19, 30):
            if px[x, y][3]:
                px[x, y] = shade(px[x, y], 1.12)
    # Paws: the bottom of each leg and its lowest rows.
    for (u, v, w, h, d) in ((50, 22, 4, 10, 8), (50, 40, 4, 10, 6)):
        for x in range(u + d + w, u + d + w + w):
            for y in range(v, v + d):
                px[x, y] = rgb(paw)
        for x in range(u, u + 2 * (d + w)):
            for y in (v + d + h - 2, v + d + h - 1):
                px[x, y] = shade(rgb(paw), 1.1)
    # The face: eyes high on the front of the head, the nose at the top of the front of the muzzle.
    for x, y in ((8, 9), (12, 9)):
        px[x, y] = rgb(0x120C08)
        px[x, y + 1] = rgb(0x2A1A10)
    for x in (5, 6):
        px[x, 47] = rgb(0x1A1210)
        px[x, 48] = rgb(0x2A2018)
    px[5, 49] = rgb(0x4A3020)
    px[6, 49] = rgb(0x4A3020)
    # The ears paler inside.
    px[27, 1] = rgb(0x8A6A4A)
    px[28, 1] = rgb(0x8A6A4A)
    return im


GREY, DARK, WHITE, CROWN = 0x8E9196, 0x2B2B30, 0xE8E8EA, 0xC23A30


def cranes():
    """A crane seen from below, four pictures of a wingbeat, each 16 along the body by 24 across the wings: long narrow wings
    with dark fingered tips, the long neck and head ahead, the legs trailing behind."""
    frames = 4
    strip = Image.new('RGBA', (16, 24 * frames), (0, 0, 0, 0))
    px = strip.load()
    spans = (11.5, 9.5, 6.0, 9.5)                     # half the span in each picture
    for f in range(frames):
        top = 24 * f
        mid = 11.5
        half = spans[f]
        for y in range(24):
            off = abs(y - mid)
            if off > half or off < 0.6:
                continue
            out = off / half
            # The wing sweeps back a little towards its tip and narrows.
            front = 10.2 - 1.8 * out
            back = front - (5.4 - 2.2 * out)
            for x in range(16):
                if back <= x + 0.5 <= front:
                    tip = out > 0.72
                    finger = tip and (y + x) % 2 == 0 and out > 0.86
                    if finger:
                        continue
                    edge = x + 0.5 - back < 1.0
                    px[x, top + y] = rgb(DARK if tip or edge else GREY)
        # The body, the long neck and the head ahead, the legs trailing behind.
        for x in range(4, 11):
            for y in (11, 12):
                px[x, top + y] = rgb(GREY)
        for x in range(11, 15):
            px[x, top + 11] = rgb(DARK if x < 13 else WHITE)
            if x < 13:
                px[x, top + 12] = rgb(DARK)
        px[15, top + 11] = rgb(CROWN)
        for x in (0, 1, 2, 3):
            px[x, top + 11] = rgb(DARK)
            px[x, top + 12] = rgb(DARK)
    return strip


def nest():
    """Twigs woven into a bowl; the corner of the picture is the pale blue of the eggs, speckled."""
    r = random.Random(41)
    im = Image.new('RGBA', (16, 16), rgb(0x6A5034))
    px = im.load()
    for y in range(16):
        for x in range(16):
            c = (0x8A6A44, 0x6A5034, 0x52402A, 0x9A7C52, 0x5E4A30)[(x * 3 + y * 5 + r.randrange(3)) % 5]
            px[x, y] = rgb(c)
    for y in range(4):
        for x in range(4):
            px[x, y] = rgb(0xB8D8E0 if (x + y * 3) % 5 else 0x7A8A90)
    return im


def textures(k):
    tx = k.TX
    brown_bear().save(tx + 'entity/brown_bear.png')
    import os
    os.makedirs(tx + 'environment', exist_ok=True)
    cranes().save(tx + 'environment/crane.png')
    nest().save(tx + 'block/bird_nest.png')
    # A dark speck, round, with the blur of its wings around it.
    midge = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
    for y in range(8):
        for x in range(8):
            d = ((x - 3.5) ** 2 + (y - 3.5) ** 2) ** 0.5
            a = 255 if d < 1.2 else 150 if d < 2.2 else 50 if d < 3.2 else 0
            if a:
                midge.putpixel((x, y), (255, 255, 255, a))
    midge.save(tx + 'particle/midge.png')


# ---------------------------------------------------------------- models

def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    walls = [([3, 0, 3], [13, 3.5, 5]), ([3, 0, 11], [13, 3.5, 13]), ([3, 0, 5], [5, 3.5, 11]), ([11, 0, 5], [13, 3.5, 11])]
    sides = ('north', 'south', 'east', 'west', 'up', 'down')
    for eggs in range(4):
        els = [{"from": fr, "to": to, "faces": {f: {"texture": "#twigs"} for f in sides}} for fr, to in walls]
        els.append({"from": [5, 0, 5], "to": [11, 1, 11], "faces": {f: {"texture": "#twigs"} for f in sides}})
        for x, z in ((6, 6), (8.5, 7), (7, 8.8))[:eggs]:
            els.append({"from": [x, 1, z], "to": [x + 1.8, 3, z + 1.8], "faces": {f: {"texture": "#twigs", "uv": [0, 0, 3, 3]} for f in sides}})
        w(M + f'block/bird_nest_{eggs}.json', {"parent": "minecraft:block/block", "textures": {"particle": B + "bird_nest", "twigs": B + "bird_nest"},
                                              "elements": els})
    w(A + 'blockstates/bird_nest.json', {"variants": {f"eggs={e}": {"model": B + f"bird_nest_{e}"} for e in range(4)}})
    w(M + 'item/brown_bear_spawn_egg.json', {"parent": "minecraft:item/template_spawn_egg"})
    k.w(A + 'particles/midge.json', {"textures": [LS + "midge"]})


def data(k):
    D, w = k.D, k.w
    w(D + 'loot_table/blocks/bird_nest.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item",
        "name": "minecraft:stick", "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    w(D + 'loot_table/entities/brown_bear.json', {"type": "minecraft:entity", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:leather",
                                  "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 2}}]}]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:salmon",
                                  "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]}]})
    w(D + 'damage_type/mosquito.json', {"message_id": "livingseasons.mosquito", "exhaustion": 0.0, "scaling": "never"})
    T = 'data/minecraft/tags/damage_type/'
    from part_outdoors import more
    more(k, T + 'no_knockback.json', [LS + 'mosquito'])
    more(k, T + 'bypasses_armor.json', [LS + 'mosquito'])


# ---------------------------------------------------------------- sounds

SOUNDS = {
    'ambient.cranes': ('ambient/cranes', 3, 96, 'Cranes call', 'Курличуть журавлі'),
    'ambient.midges': ('ambient/midges', 3, 8, 'Midges whine', 'Дзижчить мошка'),
}


def sounds(k):
    path = k.R + k.A + 'sounds.json'
    known = json.load(open(path, encoding='utf-8'))
    for event, (file, count, far, en, uk) in SOUNDS.items():
        known[event] = {"subtitle": "livingseasons.subtitle." + event, "sounds": [
            {"name": LS + file + f"_{i}", **({"attenuation_distance": far} if far != 16 else {})} for i in range(count)]}
        k.both("livingseasons.subtitle." + event, en, uk)
    k.w(k.A + 'sounds.json', known)


# ---------------------------------------------------------------- words

def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    b('entity.livingseasons.brown_bear', 'Brown Bear', 'Бурий ведмідь')
    b('item.livingseasons.brown_bear_spawn_egg', 'Brown Bear Spawn Egg', 'Яйце виклику бурого ведмедя')
    b('block.livingseasons.bird_nest', "Bird's Nest", 'Пташине гніздо')
    b('livingseasons.look.nest', 'Eggs: %s', 'Яєць: %s')
    b('livingseasons.look.bear_asleep', 'Asleep in its den. Do not wake it', 'Спить у барлозі. Не буди')
    b('livingseasons.message.no_young_in_winter', 'In winter the animals want no young', 'Узимку тварини не хочуть приплоду')
    b('livingseasons.message.mushroom_rain', 'It smells of mushrooms: after the warm rain they are coming up in the woods',
      'Пахне грибами: після теплого дощу в лісі пішли гриби')
    b('death.attack.livingseasons.mosquito', '%1$s was eaten alive by midges', '%1$s заїдає мошка')
    b('death.attack.livingseasons.mosquito.player', '%1$s was eaten alive by midges while fighting %2$s', '%1$s заїдає мошка в бою з %2$s')
    setting(k, 'dayLength', 'Day Length', 'Довжина дня',
            'Short days and long nights in winter, long days and short nights in summer. A day still lasts as long as before.',
            'Узимку короткі дні й довгі ночі, улітку довгі дні й короткі ночі. Уся доба триває стільки ж, як і раніше.')
    setting(k, 'seasonalYoung', 'Young in Spring', 'Приплід навесні',
            'In spring cows, sheep, pigs, goats and hens have their young by themselves; in winter most of them will not breed.',
            'Навесні корови, вівці, свині, кози й кури самі приводять малят, а взимку більшість не хоче розмножуватися.')
    setting(k, 'winterCoats', 'Winter Coats', 'Зимове хутро',
            'Hares and foxes turn white for the winter where it snows, and brown again in spring.',
            'Там, де лежить сніг, зайці й лисиці на зиму білішають, а навесні знову бурішають.')
    setting(k, 'migratingBirds', 'Birds of Passage', 'Перелітні птахи',
            'Cranes fly south in autumn and come back in spring; in spring birds nest on top of the trees.',
            'Восени журавлі летять на південь, навесні повертаються, а навесні на верхівках дерев з\'являються гнізда.')
    setting(k, 'spawningFish', 'Spawning Fish', 'Нерест',
            'In spring fish come into the shallows to spawn and bite well there; in autumn they go deep.',
            'Навесні риба заходить на мілину на нерест і там добре клює, а восени йде на глибину.')
    setting(k, 'mosquitoes', 'Midges', 'Мошка',
            'On summer evenings by marshes and still water midges whine and now and then bite. The smoke of a campfire keeps them off.',
            'Літніми вечорами біля боліт і стоячої води дзижчить мошка й часом кусає. Дим вогнища її відганяє.')
    setting(k, 'bears', 'Bears', 'Ведмеді',
            'Brown bears in the forests, which sleep through the winter in their dens and are very angry when woken.',
            'Бурі ведмеді в лісах. Узимку сплять у барлозі, а розбуджені дуже злі.')


def feats(k):
    advancement(k, 'nest_eggs', 'root', 'minecraft:egg', ('Wild Eggs', 'Take the eggs from a bird\'s nest in spring'),
                ('Дикі яйця', 'Візьми яйця з пташиного гнізда навесні'), happened('nest_eggs'))
    advancement(k, 'woke_bear', 'root', LS + 'brown_bear_spawn_egg', ('Let Sleeping Bears Lie', 'Wake a bear in its winter sleep'),
                ('Не буди ведмедя', 'Розбуди ведмедя посеред зимової сплячки'), happened('woke_bear'), hidden=True)


def pages(k):
    book(k, [chapter('wild_year', 49, 'minecraft:feather', ('The Wild Year', 'Рік у дикій природі'), [
        page('day_length', 'minecraft:clock', ('Short days, long days', 'Короткі й довгі дні'), ALL_YEAR,
             text('In winter the days are short and the nights long: the sun is up for only a third of the day. By midsummer it is the other way round, and the evening light lasts and lasts. A whole day still takes as long as before.',
                  'Узимку дні короткі, а ночі довгі: сонце світить лише третину доби. На середину літа навпаки, і вечір тягнеться й тягнеться. Уся доба триває стільки ж, як і раніше.')),
        page('cranes', 'minecraft:feather', ('Birds of passage', 'Перелітні птахи'), ['spring', 'first_thaw', 'golden_autumn', 'indian_summer'],
             text('In autumn wedges of **cranes** cross the sky to the south, calling; in spring they come back north. In spring birds build **nests** on top of the trees in the woods and lay up to three eggs in them, which can be taken. By summer the young have flown, and in autumn the empty nests fall apart.',
                  'Восени клини **журавлів** із курликанням летять через небо на південь, а навесні повертаються на північ. Навесні птахи мостять **гнізда** на верхівках дерев у лісі й зносять до трьох яєць, які можна забрати. До літа пташенята вилітають, а восени порожні гнізда розвалюються.')),
        page('herds', 'minecraft:wheat', ('Young in spring', 'Приплід навесні'), SPRING,
             text('In spring the herds have their **young** by themselves: lambs, calves, piglets, kids and chicks appear among the grown animals, a few at a time, as long as the herd is not too big. In winter most animals will not breed, however they are fed.',
                  'Навесні стада самі приводять **малят**: серед дорослих потроху з\'являються ягнята, телята, поросята, козенята й курчата, поки стадо не надто велике. Узимку більшість тварин не хоче розмножуватися, хоч як їх годуй.'),
             tip('Sheep keep their thick coat from autumn through the winter: shorn then, they give more wool.',
                 'Вівці мають густу вовну від осені й усю зиму, тож тоді при стрижці дають більше вовни.')),
        page('winter_coats', 'minecraft:rabbit_hide', ('Winter coats', 'Зимове хутро'), WINTER,
             text('Where it snows, **hares** and **foxes** put on a white coat for the winter, one after another, and go brown again in spring.',
                  'Там, де лежить сніг, **зайці** й **лисиці** один за одним вдягають на зиму біле хутро, а навесні знову бурішають.')),
        page('spawning', 'minecraft:salmon', ('Spawning fish', 'Нерест'), SPRING + AUTUMN,
             text('In spring **salmon** come into the shallows of rivers in shoals to spawn, and fish bite twice as fast in shallow water. In autumn they go deep: by the shore one waits longer, and in deep water they bite better.',
                  'Навесні **лосось** косяками заходить на мілину річок на нерест, і на мілководді риба клює вдвічі швидше. Восени вона йде на глибину: біля берега чекати довше, а на глибокій воді клює краще.')),
        page('mushroom_rain', LS + 'porcini', ('Mushroom rain', 'Грибний дощ'), ['late_summer', 'indian_summer', 'golden_autumn'],
             text('After a **warm rain** at the end of summer and in early autumn, mushrooms come up in a flush: sooner than after other rains, and three times as many. One smells it in the woods.',
                  'Після **теплого дощу** наприкінці літа й на початку осені гриби вискакують хвилею: раніше, ніж після інших дощів, і втричі більше. У лісі це чути за запахом.')),
        page('midges', 'minecraft:campfire', ('Midges', 'Мошка'), SUMMER,
             text('On summer evenings, by marshes and still water, **midges** dance about one\'s head and now and then bite. They stay away from the smoke of a campfire or a fireplace, from wind and rain, and out of a closed room.',
                  'Літніми вечорами біля боліт і стоячої води над головою кружляє **мошка** й часом кусає. Вона тримається подалі від диму вогнища чи каміна, від вітру й дощу та не залітає в закриту кімнату.')),
        page('bears', LS + 'brown_bear_spawn_egg', ('Brown bears', 'Бурі ведмеді'), ALL_YEAR,
             text('**Brown bears** roam the forests and leave people alone, unless they are hurt or their cubs are near. In winter a bear lies down in its den and sleeps till spring, breathing out little clouds.',
                  '**Бурі ведмеді** ходять лісами й не чіпають людей, якщо їх не поранити й не підійти до ведмежат. Узимку ведмідь лягає в барліг і спить до весни, видихаючи хмаринки пари.'),
             tip('Do not come closer than three blocks to a sleeping bear, unless you creep. A bear woken in winter is very angry.',
                 'Не підходь до сплячого ведмедя ближче ніж на три блоки, хіба що крадькома. Розбуджений узимку ведмідь дуже злий.')),
    ])])
