"""Bathing and resting: splashes, the hammock, swimwear and the swim ring."""
import json
import math
import random

from PIL import Image


def water(shade, alpha=255):
    """Grey for the colour of the water, a little blue in the shadows."""
    return (shade, min(255, shade + (255 - shade) // 5), min(255, shade + (255 - shade) // 3), alpha)


def sounds(k, added):
    path = k.R + k.A + 'sounds.json'
    known = json.load(open(path, encoding='utf-8'))
    for name, (file, count, english, ukrainian) in added.items():
        known[name] = {'subtitle': 'livingseasons.subtitle.' + name,
                       'sounds': [{'name': f'livingseasons:{file}_{i}'} for i in range(count)]}
        k.both('livingseasons.subtitle.' + name, english, ukrainian)
    k.w(k.A + 'sounds.json', known)


def setting(k, name, english, ukrainian, about, about_ukrainian):
    k.both('livingseasons.setting.' + name, english, ukrainian)
    k.both('livingseasons.setting.' + name + '.about', about, about_ukrainian)


def splashes(k):
    r = random.Random(51)
    # The wall of the crown: dense below, fingers with round tips above, then torn.
    fingers = ((8, 9, 10, 11, 10, 9, 8, 9, 11, 12, 11, 9, 8, 9, 9, 8), (9, 11, 15, 16, 13, 9, 8, 10, 13, 14, 11, 8, 10, 14, 13, 9),
               (6, 10, 15, 16, 12, 4, 3, 8, 13, 14, 7, 3, 9, 14, 12, 4))
    for frame, heights in enumerate(fingers):
        im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        for x, tall in enumerate(heights):
            for up in range(tall):
                edge = up >= tall - 2
                streak = (x * 7 + up // 3) % 5
                shade = 255 if edge else 246 if streak == 0 else 206 if streak == 3 else 228
                alpha = 255 if edge else 150 + 70 * up // 16 + (30 if streak == 0 else 0)
                if frame == 2 and not edge and up > 3 and r.random() < 0.3:
                    continue
                im.putpixel((x, 15 - up), water(shade, min(255, alpha)))
        for x in range(16):
            im.putpixel((x, 15), water(255, 235 if frame else 200))
        im.save(k.TX + f'particle/splash_crown_{frame}.png')
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for x in range(16):
        for y in range(16):
            strand = (x * 5 + (y + x % 3) // 4 * 3) % 8
            shade = 255 if strand in (0, 5) else 205 if strand == 3 else 232
            im.putpixel((x, y), water(shade, 250 if shade == 255 else 165 + 25 * (strand % 3)))
    im.save(k.TX + 'particle/splash_column.png')
    # Foam: the outer edge is at the top and the densest. It breaks up into bubbles.
    for frame, dense in enumerate((0.95, 0.66, 0.36)):
        im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        for y in range(16):
            middle = math.sin(math.pi * (y + 0.5) / 16)
            for x in range(16):
                lace = 0.5 + 0.5 * math.sin(x * math.pi / 4 + frame * 2 + 2.2 * math.sin(y * 0.8)) * math.cos(y * math.pi / 5 + frame)
                if lace * 0.55 + r.random() * 0.45 < dense * (0.35 + 0.65 * middle) * 0.92:
                    im.putpixel((x, y), (255, 255, 255, 235 if r.random() < 0.5 else 190))
        im.save(k.TX + f'particle/splash_foam_{frame}.png')
    drop = (['........', '........', '...ww...', '..wbbb..', '..bbbd..', '...dd...', '........', '........'],
            ['........', '........', '........', '...wb...', '...bd...', '........', '........', '........'],
            ['........', '...w....', '..wbb...', '..bbb...', '..bbd...', '...d....', '........', '........'])
    for i, rows in enumerate(drop):
        k.pixels(rows, dict(w=0xFFFFFF, b=0xE6F2FC, d=0xC0DAF0), (8, 8)).save(k.TX + f'particle/water_drop_{i}.png')
    setting(k, 'splashes', 'Splashes', 'Сплески',
            'Jumping into water makes a splash. Sneak while falling for a cannonball that rocks boats and soaks friends.',
            'Стрибок у воду здіймає бризки. Присядь у польоті, і вийде «бомбочка»: хвиля гойдне човни й обіллє друзів.')


def bathing(k):
    k.both('livingseasons.message.plunge', 'Brrr! Such a bath hardens you.', 'Бррр! Така купіль загартовує.')
    setting(k, 'dripping', 'Dripping after a Bath', 'Краплі після купання',
            'Whoever comes out of the water drips for a while.', 'Хто вийшов із води, з того ще трохи капає.')


def layered(k, name):
    """The icon of something that can be dyed: grey below, and what keeps its colour above."""
    k.w(k.M + f'item/{name}.json', {'parent': 'minecraft:item/generated',
                                    'textures': {'layer0': f'livingseasons:item/{name}', 'layer1': f'livingseasons:item/{name}_trim'}})


def dyeable(k, *names):
    path = 'data/minecraft/tags/item/dyeable.json'
    known = json.load(open(k.R + path, encoding='utf-8'))
    known['values'] += ['livingseasons:' + name for name in names]
    k.w(path, known)


def hammock(k):
    r = random.Random(8)
    grey = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    trim = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    cream, shade = (0xF3, 0xE8, 0xCF), (0xD9, 0xC9, 0xA6)
    for y in range(13):
        row = min(y, 12 - y)
        for x in range(35):
            weave = 238 + (7 if (x + y) % 2 else -9) + r.choice((-4, 0, 3))
            light = weave - (34 if row == 3 else 16 if row == 0 else 0)
            grey.putpixel((x, y), (light, light, light, 255))
            # Two cream stripes along each side and a row of diamonds in the middle.
            diamond = abs((x + 2) % 8 - 4) + abs(y - 6)
            if row == 1 or diamond == 2 or diamond == 0 and row > 3:
                c = cream if (x + y) % 2 else shade
                trim.putpixel((x, y), c + (255,))
    # Fringes: knotted threads that get thinner towards their ends.
    for x in range(35):
        for y in range(4):
            if y == 0 or x % 2 == 0 and (y < 3 or x % 4 == 0):
                trim.putpixel((x, 14 + y), (cream if (x // 2 + y) % 2 else shade) + (255,))
    for x in range(32):
        trim.putpixel((x, 19), ((0xC9, 0xA9, 0x74) if x % 3 else (0x9C, 0x7C, 0x4C)) + (255,))
    for x in range(16):
        for y in range(4):
            c = ((0xA8, 0x7B, 0x4A), (0x8C, 0x62, 0x38), (0x9B, 0x6F, 0x41), (0x7C, 0x55, 0x30))[(x * 3 // 5 + y * 2) % 4 if x % 5 else y % 2]
            trim.putpixel((x, 22 + y), c + (255,))
    for x in range(4):
        for y in range(4):
            trim.putpixel((36 + x, y), ((0xC9, 0xA9, 0x74) if (x + y) % 3 else (0x8F, 0x70, 0x44)) + (255,))
    grey.save(k.TX + 'entity/hammock.png')
    trim.save(k.TX + 'entity/hammock_trim.png')
    icon = ['................', '................', 'r..............r', 'r..............r', 'rr............rr', '.re..........er.', '.reee......eeer.',
            '..eaaeeeeeebbe..', '..esaaabbbbbse..', '...esssssssse...', '...eabbbbbbce...', '....ebbbbcce....', '....ffeeeeff....', '....f.f.f.f.f...',
            '......f.f.f.....', '................']
    k.pixels(icon, dict(a=0xFFFFFF, b=0xE4E4E4, c=0xBEBEBE, e=0x6A6A6A)).save(k.TX + 'item/hammock.png')
    k.pixels(icon, dict(r=0xC9A974, s=0xF3E8CF, f=0xD9C9A6)).save(k.TX + 'item/hammock_trim.png')
    layered(k, 'hammock')
    dyeable(k, 'hammock')
    k.w(k.A + 'blockstates/hammock.json', {'variants': {'': {'model': 'livingseasons:block/hammock'}}})
    k.w(k.M + 'block/hammock.json', {'textures': {'particle': 'minecraft:block/orange_wool'}})
    k.w(k.TB + 'hammock_posts.json', k.tag(['#minecraft:logs', '#minecraft:fences', '#minecraft:walls', 'minecraft:bamboo_block', 'minecraft:stripped_bamboo_block']))
    k.w(k.D + 'loot_table/blocks/hammock.json', {'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'livingseasons:hammock', 'functions': [
            {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:dyed_color']}]}],
        'conditions': [{'condition': 'minecraft:block_state_property', 'block': 'livingseasons:hammock', 'properties': {'part': '0'}},
                       {'condition': 'minecraft:survives_explosion'}]}]})
    k.recipe('hammock', ['S S', 'WWW', 'P P'], {'S': 'minecraft:string', 'W': '#minecraft:wool', 'P': 'minecraft:stick'}, '#minecraft:wool')
    k.both('block.livingseasons.hammock', 'Hammock', 'Гамак')
    k.both('entity.livingseasons.hammock_seat', 'Hammock', 'Гамак')
    for name, english, ukrainian in (
            ('about', 'Hangs between two posts, 2 or 3 blocks apart', 'Висить між двома стовпами, між якими 2 або 3 блоки'),
            ('no_post', 'A hammock needs a second post opposite, such as a log or a fence, with 2 or 3 free blocks between.',
             'Гамаку потрібен другий стовп навпроти: колода, паркан чи стіна, а між ними 2 або 3 вільні блоки.'),
            ('too_near', 'Too little room: leave 2 or 3 free blocks between the posts.', 'Затісно: лиши між стовпами 2 або 3 вільні блоки.'),
            ('too_far', 'The ropes are too short: no more than 3 blocks between the posts.', 'Мотузки закороткі: між стовпами має бути не більше ніж 3 блоки.'),
            ('in_the_way', 'Something is in the way here.', 'Тут щось заважає.'),
            ('taken', 'Somebody is lying here already.', 'Тут уже хтось відпочиває.'),
            ('not_here', 'This is no place to doze off.', 'Тут краще не дрімати.'),
            ('rested', 'What a nap! The heat is gone, and evening is near.', 'Оце подрімав! Спека минула, вже й вечір близько.'),
            ('sunset', 'You have slept until sunset. How cool it is!', 'Сонце сідає, повіяло прохолодою. Добре спалося!')):
        k.both('livingseasons.hammock.' + name, english, ukrainian)
    setting(k, 'hammockNaps', 'Naps in the Hammock', 'Денний сон у гамаку',
            'A nap by day moves time on to the late afternoon and takes away the heat.', 'Подрімаєш удень, і вже надвечір, а спека минула.')


def sides(u, v, wide, high, deep):
    """The top, the bottom and the four sides of a limb in the picture of a player: right, front, left, back."""
    return ((u + deep, v, wide, deep), (u + deep + wide, v, wide, deep), (u, v + deep, deep, high), (u + deep, v + deep, wide, high),
            (u + deep + wide, v + deep, deep, high), (u + 2 * deep + wide, v + deep, wide, high))


BODY = (16, 16, 8, 12, 4)
ARMS = ((40, 16, 4, 12, 4), (32, 48, 4, 12, 4))
LEGS = ((0, 16, 4, 12, 4), (16, 48, 4, 12, 4))


def dots(box):
    """Every dot of a limb: which side, the place on it, and the place in the picture."""
    for side, (x0, y0, wide, high) in enumerate(sides(*box)):
        for y in range(high):
            for x in range(wide):
                yield side, x, y, x0 + x, y0 + y


def swimwear(k):
    r = random.Random(77)
    grey = lambda c: (c, c, c, 255)
    bare = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    for box in (BODY, *ARMS, *LEGS):
        for side, x, y, u, v in dots(box):
            light = 250 - (12 if side in (2, 4) else 6 if side == 5 else 0) + r.choice((-5, 0, 0, 4))
            if box in LEGS and side > 1 and y == 6:   # knees
                light -= 14 if side == 3 and x in (1, 2) else 0
            if box in LEGS and side == 3 and y == 11 and x % 2:   # toes
                light -= 40
            bare.putpixel((u, v), grey(light))
    bare.save(k.TX + 'entity/bare_skin.png')

    cream, shade = (0xF8, 0xF2, 0xE2, 255), (0xDC, 0xD2, 0xBC, 255)
    base, trim = (Image.new('RGBA', (64, 64), (0, 0, 0, 0)) for _ in range(2))
    for side, x, y, u, v in dots(BODY):
        if side == 1 or side > 1 and y > 8:
            base.putpixel((u, v), grey(236 + r.choice((-8, 0, 5))))
            if side > 1 and y == 9:
                trim.putpixel((u, v), cream if x % 2 else shade)
        if side == 3 and (x, y) in ((3, 10), (4, 10), (3, 11)):   # the string
            trim.putpixel((u, v), cream)
    wave = (3, 2, 2, 3, 4, 4)
    for box in LEGS:
        for side, x, y, u, v in dots(box):
            if side == 0 or side > 1 and y < 6:
                around = x + {2: 0, 3: 4, 4: 8, 5: 12}.get(side, 0)
                base.putpixel((u, v), grey(240 - 26 * (y == 4 and side > 1) + r.choice((-8, 0, 5))))
                if side > 1 and (y == 5 or y == wave[around % 6]):
                    trim.putpixel((u, v), cream if y == 5 or around % 3 else shade)
    base.save(k.TX + 'entity/swim_trunks.png')
    trim.save(k.TX + 'entity/swim_trunks_trim.png')

    base, trim = (Image.new('RGBA', (64, 64), (0, 0, 0, 0)) for _ in range(2))
    for side, x, y, u, v in dots(BODY):
        wide = 8 if side in (0, 1, 3, 5) else 4
        strap = x in (1, 6) if wide == 8 else False
        low = 2 if side == 3 else 3 if side == 5 else 2
        if side == 0 and not strap or side > 1 and y < low and not strap:
            continue
        base.putpixel((u, v), grey(238 + r.choice((-8, 0, 5))))
        if side > 1 and y >= low and (y - low) % 4 in (2, 3):
            trim.putpixel((u, v), cream if (y - low) % 4 == 2 else shade)
    for box in LEGS:
        for side, x, y, u, v in dots(box):
            if side == 0 or side > 1 and y < 3:
                base.putpixel((u, v), grey(238 + r.choice((-8, 0, 5))))
                if side > 1 and y == 2:
                    trim.putpixel((u, v), cream if x % 2 else shade)
    base.save(k.TX + 'entity/swimsuit.png')
    trim.save(k.TX + 'entity/swimsuit_trim.png')

    icons = {'swim_trunks': ['................', '................', '..eeeeeeeeeeee..', '..ewWwWssWwWwe..', '..eaaaasbsbbce..', '..eaabbsbbbbce..', '..ebwbbwbbwbce..',
                             '..ewbwwbwwbwwe..', '.eaabbbbbbbbbce.', '.eaabbbeebbbcce.', '.eaabbbeebbbcce.', '.eaabbe..ebbcce.', '.eWwWwe..ewWwWe.', '.eeeeee..eeeeee.',
                             '................', '................'],
             'swimsuit': ['................', '....ee....ee....', '....eae..eae....', '....eaeeeebe....', '....eaabbbce....', '....ewwwwwwe....', '....eaabbbce....',
                          '.....ewwwwe.....', '.....eabbce.....', '....ewwwwwwe....', '....eaabbbce....', '...ewwwwwwwwe...', '...eaabbbbcce...', '...eaabeebcce...',
                          '...eeee..eeee...', '................']}
    for name, rows in icons.items():
        k.pixels(rows, dict(a=0xFFFFFF, b=0xE4E4E4, c=0xBEBEBE, e=0x5E5E5E, s=0xE4E4E4, w=0xE4E4E4, W=0xE4E4E4)).save(k.TX + f'item/{name}.png')
        k.pixels(rows, dict(w=0xF8F2E2, W=0xDCD2BC, s=0xF8F2E2)).save(k.TX + f'item/{name}_trim.png')
        layered(k, name)
    dyeable(k, *icons)
    k.recipe('swim_trunks', ['SWS', 'W W'], {'S': 'minecraft:string', 'W': '#minecraft:wool'}, '#minecraft:wool')
    k.recipe('swimsuit', ['S S', 'WWW', ' W '], {'S': 'minecraft:string', 'W': '#minecraft:wool'}, '#minecraft:wool')
    k.both('item.livingseasons.swim_trunks', 'Swimming Trunks', 'Плавки')
    k.both('item.livingseasons.swimsuit', 'Striped Swimsuit', 'Смугастий купальник')
    k.both('livingseasons.clothes.swim_trunks', 'Swim faster, cool down better, dry in no time.', 'Пливеш швидше, краще остигаєш і миттю сохнеш.')
    k.both('livingseasons.clothes.swimsuit', 'Swim faster, cool down better, dry in no time.', 'Пливеш швидше, краще остигаєш і миттю сохнеш.')


RING = (64, 20)   # once around the ring, and once around the tube from its top outwards


def ring_dot(design, x, over, r):
    """The colour of a ring at a place: x runs around the ring, over around the tube, from 0 at the top to 90 outside, -90 inside and 180 below."""
    inside = -100 < over < 100
    if design == 'swim_ring':
        red = x // 8 % 2
        edge = x % 8 in (0, 7)
        return (0xD8362E if not edge else 0xC22A26) if red else (0xF7F3EA if not edge else 0xE4DED0)
    if design == 'watermelon_swim_ring':
        if -110 < over < 30:
            seed = x % 8 == 2 and 0 <= over < 18 or x % 8 == 6 and -36 < over <= -18
            return 0x3A1A1C if seed else (0xEC4A50, 0xE23C44, 0xF05A5C)[(x * 5 + int(over) // 18 * 3) % 3]
        if 30 <= over < 48:
            return 0xF6B8A4
        if 48 <= over < 66:
            return 0xF0F4D2
        band = (x + (1 if int(over) // 18 % 2 else 0)) % 8
        return 0x2E7A34 if band < 3 else 0x3F9440 if band == 3 else 0x7CC257
    if design == 'doughnut_swim_ring':
        drip = 62 + 22 * math.sin(x * math.pi / 8) + 14 * math.sin(x * math.pi * 3 / 16 + 1)
        if -95 < over < drip:
            sprinkle = (x * 7 + int(over + 180) // 18 * 5) % 23
            if sprinkle in (0, 11) and over < drip - 18:
                return (0xFFE14D, 0x4FC3E8, 0xFFFFFF, 0x8BD450, 0xFF9F43)[(x + int(over + 180)) % 5]
            return 0xD95F98 if over > drip - 19 else (0xF48CBA, 0xF07FB2)[(x + int(over) // 18) % 2]
        return 0xF0CF92 if 98 < over < 118 else (0xD99A52, 0xCC8B44)[(x * 3 + int(over + 180) // 18) % 3 == 0]
    if design == 'orange_swim_ring':
        if -110 < over < 40:
            if x % 8 == 0 or over >= 22:
                return 0xFFE9BE
            return (0xFFAB2E, 0xFF9C1F, 0xFFB84A)[(x * 3 + int(over + 180) // 18) % 3]
        return 0xD9700F if (x * 5 + int(over + 180) // 18 * 7) % 11 == 0 else 0xF08A1C
    # A starfish on every side of a sea with white waves.
    row, column = round(over / 18), x % 16 - 8
    star = {-2: (0,), -1: (0,), 0: (-2, -1, 0, 1, 2), 1: (-1, 0, 1), 2: (-1, 1), 3: (-2, 2)}
    if column in star.get(row, ()):
        return 0xFFB13D if (column, row) != (0, 0) else 0xFF8A2E
    if inside and row == 4 + (1 if x % 8 in (2, 3, 4, 5) else 0) or row == -4:
        return 0xF2FBFF
    return 0x1F9FC4 if row > 4 or row < -4 else (0x35C3D8, 0x2EB7CF)[(x + row) % 2]


def rings(k):
    english = {'swim_ring': ('Striped Swim Ring', 'Смугасте надувне коло', 'minecraft:red_dye'), 'watermelon_swim_ring': ('Watermelon Swim Ring', 'Надувне коло «Кавун»', 'minecraft:melon_slice'),
               'doughnut_swim_ring': ('Doughnut Swim Ring', 'Надувне коло «Пончик»', 'minecraft:pink_dye'), 'orange_swim_ring': ('Orange Swim Ring', 'Надувне коло «Апельсин»', 'minecraft:orange_dye'),
               'starfish_swim_ring': ('Starfish Swim Ring', 'Надувне коло «Морська зірка»', 'minecraft:blue_dye')}
    wide, high = RING
    for design, (name, ukrainian, dye) in english.items():
        r = random.Random(5)
        im = Image.new('RGBA', RING)
        colour = {}
        for y in range(high):
            over = (y + 0.5) * 360 / high
            over = over - 360 if over > 180 else over
            for x in range(wide):
                c = ring_dot(design, x, over, r)
                c = [c >> 16 & 255, c >> 8 & 255, c & 255]
                # Wet rubber shines where the tube looks at the sky, and is darker below.
                shine = 1.0 - 0.22 * max(0.0, (abs(over) - 90) / 90)
                c = [min(255, round(v * shine)) for v in c]
                if 8 < over < 28 and x % 16 in (1, 2, 3, 4, 6):
                    c = [v + (255 - v) // 2 for v in c]
                colour[x, y] = tuple(c)
                im.putpixel((x, y), tuple(c) + (255,))
        im.save(k.TX + f'entity/{design}.png')
        # The icon shows the same ring from above.
        icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                dx, dy = x - 7.5, (y - 7.5) * 1.08
                far = math.hypot(dx, dy)
                if not 2.6 < far < 8.1:
                    continue
                over = (far - 5.35) / 2.8 * 88
                row = int((over % 360) / 360 * high) % high
                c = colour[int((math.atan2(dy, dx) / math.tau % 1) * wide) % wide, row]
                rim = far > 7.1 or far < 3.4
                light = 0.5 if rim else 1.0 + 0.1 * (-dx - dy) / 8
                icon.putpixel((x, y), tuple(min(255, round(v * light)) for v in c) + (255,))
        icon.save(k.TX + f'item/{design}.png')
        k.w(k.M + f'item/{design}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'livingseasons:item/{design}'}})
        k.recipe(design, ['RDR', 'R R', 'RRR'], {'R': 'livingseasons:rubber_patch', 'D': dye}, 'livingseasons:rubber_patch')
        k.both('item.livingseasons.' + design, name, ukrainian)
    k.pixels(['................', '................', '...eeeeeeeeee...', '..eahaaaaaabbe..', '..ehasasasabbe..', '..eaaaaaaaabbe..', '..easbbbbbascce.', '..eaabbbbbaabce.',
              '..easbbbbbascce.', '..eaabbbbbaabce.', '..easbbbbbascce.', '..eaaaaaaaabbce.', '..ebasasasabcde.', '...ebbbbbccdde..', '....eeeeeeeee...', '................'],
             dict(e=0x241C20, a=0x6A5A60, b=0x5A4B52, c=0x4A3D44, d=0x3C3138, h=0x9C8C92, s=0xD8C8A8)).save(k.TX + 'item/rubber_patch.png')
    k.item('rubber_patch')
    k.w(k.D + 'recipe/rubber_patch.json', {'type': 'minecraft:smelting', 'category': 'misc', 'ingredient': {'item': 'minecraft:dried_kelp'},
                                          'result': {'id': 'livingseasons:rubber_patch'}, 'experience': 0.1, 'cookingtime': 200})
    k.unlock('rubber_patch', 'minecraft:dried_kelp')
    k.both('item.livingseasons.rubber_patch', 'Rubber Patch', 'Гумова латка')
    k.both('entity.livingseasons.swim_ring', 'Swim Ring', 'Надувне коло')
    k.both('livingseasons.swim_ring.about', 'Put it on the water and climb in. Keep away from anything sharp!', 'Клади на воду й залазь. Стережися всього гострого!')


def build(k):
    sounds(k, {'entity.splash.small': ('entity/splash_small', 3, 'Splash', 'Хлюпає вода'),
               'entity.splash.big': ('entity/splash_big', 3, 'Big splash', 'Гучний сплеск'),
               'block.hammock.creak': ('block/hammock', 3, 'Hammock creaks', 'Рипить гамак'),
               'entity.swim_ring.pop': ('entity/ring_pop', 3, 'Swim ring bursts', 'Лопається надувне коло'),
               'entity.swim_ring.squeak': ('entity/ring_squeak', 3, 'Swim ring squeaks', 'Рипить надувне коло')})
    splashes(k)
    hammock(k)
    swimwear(k)
    rings(k)
    bathing(k)
