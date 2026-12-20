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
        light = (255, 236, 214, 232)[x % 4]
        for y in range(16):
            shade = light - (14 if (y * 5 + x * 3) % 7 == 0 else 0) + (10 if (y + x * 2) % 6 == 0 else 0)
            im.putpixel((x, y), water(min(255, shade), 225 if y > 2 else 250))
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
    drop = (['........', '...w....', '..wbb...', '..bbb...', '..bbbb..', '..bbbd..', '...dd...', '........'],
            ['........', '........', '...wb...', '..wbbb..', '..bbbd..', '...bd...', '........', '........'],
            ['...w....', '...b....', '..wbb...', '.wbbbb..', '.bbbbd..', '.bbbbd..', '..bdd...', '........'])
    for i, rows in enumerate(drop):
        k.pixels(rows, dict(w=0xFFFFFF, b=0xE6F2FC, d=0xC0DAF0), (8, 8)).save(k.TX + f'particle/water_drop_{i}.png')
    setting(k, 'splashes', 'Splashes', 'Сплески',
            'Jumping into water makes a splash. Sneak while falling for a cannonball that rocks boats and soaks friends.',
            'Стрибок у воду здіймає бризки. Присядь у польоті, і вийде «бомбочка»: хвиля гойдне човни й обіллє друзів.')


def build(k):
    sounds(k, {'entity.splash.small': ('entity/splash_small', 3, 'Splash', 'Хлюпає вода'),
               'entity.splash.big': ('entity/splash_big', 3, 'Big splash', 'Гучний сплеск')})
    splashes(k)
