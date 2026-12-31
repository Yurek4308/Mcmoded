"""1.11: the fishing net, warm rooms, longer weather, snow on distant land and further snowfall.

Textures of the net (16x here; 32x and 64x come from hd_base), its models and block states, loot, recipe, words, settings, an
advancement and a chapter of the book."""
import math
import random

from PIL import Image

from part_guide import advancement, book, chapter, happened, page, recipe, text, tip

LS = 'livingseasons:'
ALL_YEAR = ['first_thaw', 'spring', 'blossom', 'early_summer', 'high_summer', 'late_summer', 'indian_summer', 'golden_autumn',
            'first_frosts', 'early_winter', 'deep_winter', 'winter_thaw']


def build(k):
    textures(k)
    models(k)
    data(k)
    words(k)
    feats(k)
    pages(k)


def rgb(c, a=255):
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


# ---------------------------------------------------------------- textures

TWINE = (0xD8C8A0, 0xBCA97C, 0x9A8660, 0x76664A)


def net(fish=0):
    """A net hanging in the water: a diamond mesh of twine, a rope along the top with cork floats, and the fish caught in it."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = im.load()
    # The mesh: two sets of diagonal strings, a knot where they cross.
    for y in range(2, 16):
        for x in range(16):
            a = (x + y + 1) % 6 == 0
            b = (x - y + 18) % 6 == 0
            if a or b:
                px[x, y] = rgb(TWINE[3] if a and b else TWINE[1] if (x * 7 + y * 3) % 5 else TWINE[0])
    # The head rope, and the floats on it.
    for x in range(16):
        px[x, 1] = rgb(TWINE[3])
        px[x, 2] = rgb(TWINE[2]) if x % 2 else rgb(TWINE[1])
    for x0 in (2, 8, 13):
        for dx in (0, 1):
            px[x0 + dx, 0] = rgb(0xC85A2A)
            px[x0 + dx, 1] = rgb(0xE07A3A)
        px[x0, 0] = rgb(0xF09A5A)
    # The sinkers along the bottom.
    for x0 in (4, 11):
        px[x0, 15] = rgb(0x5A5A60)
        px[x0 + 1, 15] = rgb(0x7A7A80)
    # The catch: small fish tangled in the mesh, each a little different.
    places = [(5, 7, 1, (0x6E8A9A, 0xD8E4EC, 0x3A5464)), (10, 11, -1, (0x6A7E3A, 0xD8D08A, 0x34421A)), (10, 4, 1, (0x9A6A4A, 0xE8D0B8, 0x5A3A24))]
    for i in range(fish):
        cx, cy, way, (body, belly, dark) = places[i]
        for dx in range(-3, 3):
            x = cx + dx * way
            px[x, cy] = rgb(body)
            px[x, cy + 1] = rgb(belly if abs(dx + 0.5) < 2.5 else body)
            if -2 <= dx <= 1:
                px[x, cy - 1] = rgb(body)
        for dy in (-1, 0, 1, 2):                    # the tail
            px[cx - 4 * way, cy + dy] = rgb(dark)
        px[cx + 2 * way, cy] = rgb(0x101010)       # the eye
        px[cx - way, cy - 2] = rgb(dark)           # the fin
        px[cx, cy - 2] = rgb(dark)
    return im


def textures(k):
    tx = k.TX
    for fish in range(4):
        net(fish).save(tx + f'block/fishing_net_{fish}.png')
    # The item: the net itself, with its floats and the mesh.
    net(0).save(tx + 'item/fishing_net.png')


def models(k):
    M, B, A, w = k.M, k.B, k.A, k.w
    for fish in range(4):
        w(M + f'block/fishing_net_{fish}.json', {"parent": "minecraft:block/cross",
                                                  "textures": {"cross": B + f"fishing_net_{fish}"}})
    w(A + 'blockstates/fishing_net.json', {"variants": {f"catch={fish},waterlogged={wet}": {"model": B + f"fishing_net_{fish}"}
                                                       for fish in range(4) for wet in ("true", "false")}})
    w(M + 'item/fishing_net.json', {"parent": "minecraft:item/generated", "textures": {"layer0": LS + "item/fishing_net"}})


def data(k):
    D, w = k.D, k.w
    w(D + 'loot_table/blocks/fishing_net.json', {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item",
        "name": LS + "fishing_net"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    k.recipe("fishing_net", ["/S/", "SSS", "/S/"], {"/": "minecraft:stick", "S": "minecraft:string"}, "minecraft:string")


def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    b = k.both
    b('block.livingseasons.fishing_net', 'Fishing Net', 'Рибальська сітка')
    b('livingseasons.look.net', 'Fish in the net: %s', 'Риби в сітці: %s')
    b('livingseasons.look.net_empty', 'Nothing in the net yet', 'У сітці поки порожньо')
    b('livingseasons.info.fishing_net',
      'Set it in still water, with open water around it. Fish swim into it by themselves, up to three, most at dawn and dusk; use the net to take them out. In a hole in the ice it catches burbot and perch.',
      'Постав у стоячу воду, щоб довкола було вдосталь води. Риба запливає в неї сама, до трьох штук, найбільше на світанку й надвечір; натисни на сітку, щоб забрати улов. В ополонці ловить миня й окуня.')
    setting(k, 'distantSnow', 'Snow on Distant Land', 'Сніг на далекій землі',
            'Newly loaded land, and land too far away for the weather to be worked out, gets as much snow as the land around you, and thaws with it.',
            'Щойно завантажена земля й та, що надто далеко, щоб гра рахувала там погоду, вкривається стільки ж снігом, як земля довкола тебе, і разом з нею тане.')
    setting(k, 'snowfallDistance', 'Snowfall Reach', 'Дальність снігопаду',
            'How many blocks around falling snow and rain are drawn: 10 as in the game itself, up to 64. Further off they are drawn more coarsely; lower it if the game lags in a snowfall.',
            'На скільки блоків довкола видно, як падає сніг і дощ: 10, як у самій грі, і до 64. Далі вони малюються грубше; зменш, якщо в снігопад гра гальмує.')
    setting(k, 'weatherLength', 'Weather Length', 'Тривалість погоди',
            'How long the weather lasts: 1 is as short as before, 2.5 two and a half times as long.',
            'Скільки триває погода: 1 так коротко, як було раніше, 2,5 удвічі з половиною довше.')
    setting(k, 'roomHeat', 'Warm Rooms', 'Тепло в кімнатах',
            'A fire warms the whole closed room it burns in, the more the smaller the room, and does not warm through walls. Open doors and windows let the heat out.',
            'Вогонь гріє всю закриту кімнату, де горить, тим більше, чим менша кімната, і не гріє крізь стіни. Відчинені двері й вікна випускають тепло.')
    setting(k, 'lensFog', 'Misting Eyes', 'Запотілий екран',
            'Coming in to the warmth after a good while in a hard frost, the screen mists over lightly for a few seconds.',
            'Коли заходиш у тепло після довгого часу на лютому морозі, екран ненадовго трохи запотіває.')


def feats(k):
    advancement(k, 'net_catch', 'root', LS + 'fishing_net', ('A Good Haul', 'Take fish out of a fishing net'),
                ('Добрий улов', 'Забери рибу з рибальської сітки'), happened('net_catch'))


def pages(k):
    book(k, [chapter('warm_home', 47, LS + 'fishing_net', ('Home and Water', 'Дім і вода'), [
        page('fishing_net', LS + 'fishing_net', ('A fishing net', 'Рибальська сітка'), ALL_YEAR,
             recipe(LS + 'fishing_net'),
             text('Set a **fishing net** in still water, with plenty of open water around it. Fish swim into it by themselves, up to three, most of all at dawn and at dusk and in rivers. Use the net to take out the catch.',
                  'Постав **рибальську сітку** в стоячу воду, щоб довкола було вдосталь води. Риба запливає в неї сама, до трьох штук, найбільше на світанку, надвечір і в річках. Натисни на сітку, щоб забрати улов.'),
             tip('Set in a hole in the ice, it catches burbot and perch, as a line does.', 'В ополонці сітка ловить миня й окуня, як і вудка.')),
        page('warm_rooms', 'minecraft:campfire', ('A warm room', 'Тепла кімната'), ['first_frosts', 'early_winter', 'deep_winter', 'winter_thaw'],
             text('A fire warms the whole **closed room** it burns in, not only the blocks next to it: a campfire or a fireplace makes a small room warm through, a big hall needs a few. The walls keep the heat in, and nothing burning on the other side of a wall warms the room.',
                  'Вогонь гріє всю **закриту кімнату**, де горить, а не лише блоки поруч: вогнище чи камін прогріває малу кімнату, а великій залі треба кілька. Стіни тримають тепло, а те, що горить по той бік стіни, кімнату не гріє.'),
             tip('An open door or window lets the heat out: close them in the winter.', 'Відчинені двері чи вікно випускають тепло, тож узимку зачиняй їх.')),
    ])])
