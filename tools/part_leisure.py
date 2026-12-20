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


def build(k):
    sounds(k, {'entity.splash.small': ('entity/splash_small', 3, 'Splash', 'Хлюпає вода'),
               'entity.splash.big': ('entity/splash_big', 3, 'Big splash', 'Гучний сплеск'),
               'block.hammock.creak': ('block/hammock', 3, 'Hammock creaks', 'Рипить гамак')})
    splashes(k)
    hammock(k)
