"""The Book of Seasons and the advancements of the mod.

The pages of the book are in guide_pages.py. Another part adds a chapter with
    from part_guide import book, chapter, page, text, recipe
    book(k, [chapter('gifts', 18, 'minecraft:honey_bottle', ('Gifts of Nature', 'Дари природи'), [page(...), ...])])
or fills in a page that guide_pages.py already names, by giving it blocks there.

Other parts add their own advancements with one line each, for example
    from part_guide import advancement, happened
    advancement(k, 'meteor', 'first_snow', 'minecraft:raw_iron', ('Fallen Star', 'Find a meteorite'), ('Зірка впала', 'Знайди метеорит'), happened('meteor'))
and call SeasonTriggers.happened(player, "meteor") in Java when it happens.
"""
import os
import random

from PIL import Image

TAB = 'seasons/'
LANGUAGES = ('en_us', 'uk_ua')
# Pictures for the book, cut from the photographs of the mod: name, zoom, middle of the cut as a share of the width and height.
PICTURES = {'winter': (1, .5, .5), 'autumn': (1, .5, .5), 'leaves': (1.2, .5, .5), 'avalanche': (1.2, .5, .55), 'sled': (2, .5, .6),
            'aurora': (1, .5, .5), 'rainbow': (1, .5, .5), 'flood': (1, .5, .5), 'hail': (1.2, .55, .5), 'tornado': (1, .5, .5),
            'sandstorm': (1, .5, .5), 'dressed': (2.2, .5, .6), 'wardrobe': (1.3, .55, .5), 'heat': (1, .5, .5), 'light-clothes': (1, .5, .5),
            'suits': (1, .5, .5), 'lined-armor': (1.2, .5, .5), 'icicles': (1.3, .5, .45), 'fireflies': (1.4, .5, .55), 'butterflies': (1.2, .5, .5),
            'hoarfrost': (1, .5, .5), 'snowdrops': (1.2, .5, .5), 'windows': (1.2, .5, .5), 'drawing': (1.8, .78, .42), 'footprints': (1.3, .5, .55),
            'instruments': (1.3, .35, .4), 'snowy-animals': (1, .5, .5), 'settings': (1, .5, .5),
            'birch-sap': (1, .5, .5), 'mushrooms': (1, .5, .5), 'berries': (1, .5, .5), 'mist': (1, .5, .5), 'hammocks': (1, .5, .5),
            'swim-rings': (1, .5, .5), 'splash': (1, .5, .5), 'nether-seasons': (1, .5, .5), 'ash-storm': (1, .5, .5), 'star-storm': (1, .5, .5),
            'eclipse': (1, .5, .5), 'meteorite': (1, .5, .5), 'ball-lightning': (1, .5, .5), 'light-mode': (1.5, .5, .3)}


def page(id, icon, title, phases, *blocks):
    """One subject of the book. title is (English, Ukrainian); phases are the parts of the year when it is worth reading."""
    return {'id': id, 'icon': icon, 'title': title, 'phases': list(phases), 'blocks': blocks}


def chapter(id, order, icon, title, pages):
    return {'id': id, 'order': order, 'icon': icon, 'title': title, 'pages': pages}


def text(en, uk): return ('text', en, uk)
def tip(en, uk): return ('tip', en, uk)
def heading(en, uk): return ('heading', en, uk)
def items(*ids): return ('items', list(ids))
def recipe(*ids): return ('recipe', list(ids))
def brewing(potion): return ('brewing', potion)
def image(name, en, uk): return ('image', name, en, uk)
def table(*rows):
    """Rows of cells; a cell is the same text in both languages or (English, Ukrainian)."""
    return ('table', rows)


def block(b, n):
    """A block in the language number n."""
    kind = b[0]
    if kind in ('text', 'tip', 'heading'):
        return {kind: b[1 + n]}
    if kind == 'image':
        return {'image': b[1], 'caption': b[2 + n]}
    if kind == 'table':
        return {'table': [[cell if isinstance(cell, str) else cell[n] for cell in row] for row in b[1]]}
    return {kind: b[1]}


def book(k, chapters):
    for n, language in enumerate(LANGUAGES):
        for c in chapters:
            pages = [{'id': p['id'], 'title': p['title'][n], 'icon': p['icon'], 'phases': p['phases'], 'content': [block(b, n) for b in p['blocks']]}
                     for p in c['pages']]
            k.w(k.A + f'guide/{language}/{c["id"]}.json', {'id': c['id'], 'order': c['order'], 'title': c['title'][n], 'icon': c['icon'], 'pages': pages})


def pictures(k):
    """Small cuts of the photographs, with few colours so that they stay small."""
    folder = k.TX + 'gui/guide/'
    os.makedirs(folder, exist_ok=True)
    for name, (zoom, x, y) in PICTURES.items():
        im = Image.open(f'docs/{name}.jpg').convert('RGB')
        w, h = im.width / zoom, im.height / zoom
        left = min(max(0, im.width * x - w / 2), im.width - w)
        top = min(max(0, im.height * y - h / 2), im.height - h)
        im = im.resize((256, 144), Image.LANCZOS, box=(left, top, left + w, top + h))
        im.quantize(colors=96, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG).save(folder + name + '.png', optimize=True)


def the_book(k):
    import guide_pages
    k.item('guide')
    k.pixels(ICON, PALETTE).save(k.TX + 'item/guide.png')
    k.shapeless('guide', [{'item': 'minecraft:book'}, {'tag': 'minecraft:leaves'}], 'minecraft:book')
    k.both('item.livingseasons.guide', 'Book of Seasons', 'Книга пір року')
    k.both('key.livingseasons.guide', 'Book of Seasons', 'Книга пір року')
    k.both('livingseasons.setting.giveGuide', 'Give the book', 'Давати книгу')
    k.both('livingseasons.setting.giveGuide.about', 'Everybody gets the Book of Seasons once, the first time they come into the world.',
           'Кожен отримує Книгу пір року один раз, коли вперше заходить у світ.')
    for key, en, uk in (('contents', 'Contents', 'Зміст'), ('back', 'Back', 'Назад'), ('search', 'Search…', 'Пошук…'),
                        ('found', 'Found: %s', 'Знайдено: %s'), ('nothing', 'Nothing found', 'Нічого не знайдено'),
                        ('try', 'Try another word, in English or Ukrainian.', 'Спробуй інше слово, українською чи англійською.'),
                        ('now', 'Now: %s', 'Зараз: %s'), ('outside', '%2$s, %1$s °C', '%2$s, %1$s °C'),
                        ('worth', 'Worth doing now:', 'Ось що варто зробити:'), ('next', 'Next page', 'Наступна сторінка'),
                        ('previous', 'Previous page', 'Попередня сторінка'), ('seconds', '%s s', '%s с'),
                        ('how', 'Turn the pages with the mouse wheel or the arrow keys, or just type to search. Key %s opens the book.',
                         'Гортай коліщатком миші чи стрілками, а щоб шукати, просто пиши. Книгу відкриває клавіша %s.')):
        k.both('livingseasons.guide.' + key, en, uk)
    book(k, guide_pages.contents())
    pictures(k)


ICON = ["................", "..ooooooooooooo.", "..oSllllllllllo.", "..oSlcccwwwccco.", "..oSlccwwwOOcco.", "..oSlcGGwOOOOco.",
        "..oSlcGGGOOOOco.", "..oSlcGGGOOOOco.", "..oSlccGGOOOcco.", "..oSlcccctcccco.", "..oSlccctttccco.", "..oSddddddddddo.",
        "..oqpppppppppqo.", "..ooooooorRoooo.", ".........rR.....", ".........R......"]
PALETTE = dict(o=0x2A1A0E, S=0x2C5424, l=0x6AA04A, c=0x4A7A34, d=0x355E26, w=0xF4F8FF, G=0x8ED45A, O=0xE8862E, t=0x6A4A2A,
               p=0xF4EAD2, q=0xCDBB92, r=0xC0383A, R=0x7E1E1C)


def happened(event):
    """Waits for SeasonTriggers.happened(player, event)."""
    return {'trigger': 'livingseasons:happened', 'conditions': {'event': event}}


def has(*items):
    return {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': list(items)}]}}


def consumed(*items):
    return {'trigger': 'minecraft:consume_item', 'conditions': {'item': {'items': list(items)}}}


def hurt_by(damage_tag):
    return {'trigger': 'minecraft:entity_hurt_player', 'conditions': {'damage': {'type': {'tags': [{'id': damage_tag, 'expected': True}]}}}}


def enchanted(enchantment):
    return {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'predicates': {'minecraft:enchantments': [{'enchantments': enchantment}]}}]}}


def advancement(k, name, parent, icon, en, uk, *criteria, frame='task', hidden=False, every=False):
    """One advancement of the tab. en and uk are (title, description). Several criteria are alternatives unless every is set."""
    named = {f'{i}': c for i, c in enumerate(criteria)} if len(criteria) > 1 else {name: criteria[0]}
    key = f'advancements.livingseasons.{name}'
    display = {'icon': {'id': icon}, 'title': {'translate': key + '.title'}, 'description': {'translate': key + '.description'},
               'frame': frame, 'show_toast': True, 'announce_to_chat': True, 'hidden': hidden}
    made = {'display': display, 'criteria': named, 'requirements': [[n] for n in named] if every else [list(named)]}
    if parent is None:
        display['background'] = 'livingseasons:textures/gui/advancements/backgrounds/seasons.png'
        display['show_toast'] = False
        display['announce_to_chat'] = False
    else:
        made['parent'] = 'livingseasons:' + TAB + parent
    k.w(k.D + f'advancement/{TAB}{name}.json', made)
    k.both(key + '.title', en[0], uk[0])
    k.both(key + '.description', en[1], uk[1])


def advancements(k):
    a = lambda *args, **kw: advancement(k, *args, **kw)
    ls = 'livingseasons:'
    teas = [ls + t for t in ('herb_tea', 'berry_tea', 'cold_herb_tea', 'cold_berry_tea', 'iced_tea', 'warped_juice')]
    a('root', None, ls + 'season_clock', ('Living Seasons', 'The year turns, and you turn with it'),
      ('Живі пори року', 'Рік обертається, і ти разом із ним'), {'trigger': 'minecraft:tick'})
    a('guide', 'root', ls + 'guide', ('Read the Manual', 'Open the Book of Seasons'), ('Хто читає, той знає', 'Візьми Книгу пір року'), has(ls + 'guide'))
    # spring
    a('snowdrop', 'root', ls + 'snowdrop', ('First Flower', 'Pick a snowdrop where the last snow melted'),
      ('Перша квітка', 'Зірви пролісок там, де розтанув останній сніг'), has(ls + 'snowdrop'))
    a('flood', 'snowdrop', 'minecraft:water_bucket', ('Knee-Deep', 'Wade through a spring flood'),
      ('По коліна', 'Побреди по весняній повені'), happened('flood'))
    a('rainbow', 'snowdrop', 'minecraft:light_blue_dye', ('Seven Colours', 'Stand in the open and look up at a rainbow'),
      ('Сім кольорів', 'Стань просто неба й подивися на веселку'), happened('rainbow'))
    a('aurora', 'rainbow', 'minecraft:lime_stained_glass_pane', ('Dancing Sky', 'Look up at the northern lights on a frosty night'),
      ('Небо танцює', 'Подивися на північне сяйво морозної ночі'), happened('aurora'), frame='goal')
    # summer
    a('firefly', 'root', ls + 'firefly_jar', ('Jar of Light', 'Catch a firefly with a glass bottle'),
      ('Ліхтарик', 'Впіймай світлячка скляною пляшкою'), happened('caught_meadow'), happened('caught_dipper'),
      happened('caught_choir'), happened('caught_canopy'), happened('caught_ghost'), happened('caught_glowworm'))
    a('all_fireflies', 'firefly', ls + 'blue_firefly_jar', ('Every Last Spark', 'Catch all six kinds of fireflies'),
      ('Зловив усіх світлячків', 'Впіймай усі шість видів світлячків'), happened('caught_meadow'), happened('caught_dipper'),
      happened('caught_choir'), happened('caught_canopy'), happened('caught_ghost'), happened('caught_glowworm'), frame='challenge', every=True)
    a('summer_clothes', 'firefly', ls + 'straw_hat', ('Dressed for Summer', 'Wear a straw hat, an embroidered shirt and sandals'),
      ('Літо в моді', 'Вдягни бриль, вишиванку й сандалі'), happened('summer_clothes'))
    a('sandstorm', 'firefly', 'minecraft:sand', ('Sand in Your Teeth', 'Be out in the open in a sandstorm'),
      ('Пісок на зубах', 'Опинися просто неба в піщану бурю'), happened('sandstorm'))
    # autumn
    a('leaf_pile', 'root', ls + 'leaf_pile', ('Rustle', 'Pick up a pile of fallen leaves'),
      ('Шурхіт', 'Збери купу опалого листя'), has(ls + 'leaf_pile'))
    a('mud_ball', 'leaf_pile', ls + 'mud_ball', ('Mud Pie', 'Scoop up mud from a puddle with a bare hand'),
      ('Пасочки з болота', 'Набери болота з калюжі порожньою рукою'), has(ls + 'mud_ball'))
    a('drew_with_mud', 'mud_ball', 'minecraft:brown_dye', ('Cave Painting', 'Draw on a wall with mud'),
      ('Наскельний живопис', 'Намалюй щось болотом на стіні'), happened('drew_with_mud'))
    a('hid_from_hail', 'leaf_pile', ls + 'barometer', ('Any Roof in a Storm', 'Shelter from hail under a roof'),
      ('Під дашком', 'Сховайся від граду під дахом'), happened('hid_from_hail'))
    a('hail_hit', 'hid_from_hail', 'minecraft:snowball', ('Peas From the Sky', 'Get hit by hail'),
      ('Горох із неба', 'Отримай градиною'), hurt_by(ls + 'hail'), hidden=True)
    a('tornado', 'hid_from_hail', 'minecraft:phantom_membrane', ('Saw a Tornado and Lived', 'See a tornado up close and outlive it'),
      ('Бачив смерч і вижив', 'Побач смерч зблизька й переживи його'), happened('lived_through_a_tornado'), frame='goal')
    # winter
    a('first_snow', 'root', 'minecraft:snowball', ('First Snow', 'Stand in the open while snow falls'),
      ('Перший сніг', 'Постій просто неба, коли падає сніг'), happened('first_snow'))
    a('sled', 'first_snow', ls + 'sled', ('Wheee!', 'Get on a sled'), ('З гірки!', 'Сядь на санки'),
      {'trigger': 'minecraft:started_riding', 'conditions': {'player': [{'condition': 'minecraft:entity_properties', 'entity': 'this',
                                                                         'predicate': {'vehicle': {'type': ls + 'sled'}}}]}})
    a('faster_than_a_horse', 'sled', 'minecraft:saddle', ('Faster Than a Horse', 'Ride a sled faster than the swiftest horse'),
      ('Швидше за коня', 'Розженися на санках швидше за найпрудкішого коня'), happened('faster_than_a_horse'), frame='goal')
    a('icicle_eaten', 'first_snow', ls + 'icicle', ('Ice Lolly', 'Eat an icicle'), ('Крижаний льодяник', "З'їж бурульку"),
      consumed(ls + 'icicle'), hidden=True)
    a('icicle_hit', 'icicle_eaten', 'minecraft:iron_helmet', ('Mind Your Head', 'Get hit by a falling icicle'),
      ('Бережи маківку', 'Отримай бурулькою по голові'), hurt_by(ls + 'icicle'), hidden=True)
    a('avalanche', 'first_snow', 'minecraft:snow_block', ('Snowed Under', 'Get caught in an avalanche and come out alive'),
      ('Як сніг на голову', 'Потрап у лавину й вийди живим'), happened('avalanche'), frame='goal', hidden=True)
    a('deep_winter', 'first_snow', 'minecraft:blue_ice', ('Survived the Deep Winter', 'Be there from the first day of the deep winter to the thaw, without dying once'),
      ('Пережив люту зиму', 'Будь у світі від першого дня лютої зими до відлиги й жодного разу не загинь'), happened('deep_winter'), frame='challenge')
    a('whole_year', 'deep_winter', ls + 'calendar', ('A Year Under Your Belt', 'Spend a whole year in the world'),
      ('Рік за плечима', 'Проживи у світі цілий рік'), happened('whole_year'), frame='challenge')
    # the body
    a('tea', 'root', ls + 'herb_tea', ('Tea Time', 'Drink any tea'), ('Чаювання', 'Випий будь-якого чаю'), consumed(*teas))
    a('all_teas', 'tea', ls + 'iced_tea', ('Tea Connoisseur', 'Taste both hot teas, both cold ones, iced tea and warped juice'),
      ('Чайний знавець', 'Скуштуй обидва гарячі чаї, обидва холодні, чай із льодом і викривлений сік'),
      *[consumed(t) for t in teas], frame='goal', every=True)
    a('coolness', 'tea', 'minecraft:potion', ('Bottled Breeze', 'Brew a potion of coolness'), ('Прохолода в пляшці', 'Звари зілля прохолоди'),
      {'trigger': 'minecraft:brewed_potion', 'conditions': {'potion': ls + 'coolness'}},
      {'trigger': 'minecraft:brewed_potion', 'conditions': {'potion': ls + 'long_coolness'}})
    a('cool_head_in_the_nether', 'coolness', ls + 'ice_undersuit', ('Cool Head', 'Spend ten minutes in the Nether without overheating'),
      ('Холодна голова', 'Пробудь у Незері десять хвилин і не перегрійся'), happened('cool_head_in_the_nether'), frame='challenge')
    a('undersuit', 'root', ls + 'wool_undersuit', ('Secret Layer', 'Wear an undersuit below your armour'),
      ('Таємний шар', 'Вдягни піддівку під броню'), happened('undersuit'))
    a('dressed', 'undersuit', ls + 'warm_hat', ('From Head to Toe', 'Fill every place of the wardrobe: hat, scarf, undersuit, mittens and boots'),
      ("З голови до п'ят", 'Заповни всі місця у вікні одягу: шапку, шарф, піддівку, рукавиці й взуття'), happened('dressed_from_head_to_foot'))
    a('enchanted', 'undersuit', 'minecraft:enchanted_book', ('Weatherproof', 'Get something enchanted with Thermoregulation or Dew'),
      ('Чари погоди', 'Здобудь річ із «Терморегуляцією» або «Росою»'), enchanted(ls + 'thermoregulation'), enchanted(ls + 'dew'))
    a('hardened', 'dressed', 'minecraft:flint', ('Hardened', 'Get fully used to the frost or to the heat'),
      ('Загартований', 'Звикни до морозу чи спеки якнайбільше'), happened('hardened'), frame='challenge')
    a('instruments', 'root', ls + 'thermometer', ('Your Own Forecaster', 'Have a season clock, a season calendar, a thermometer and a weather station'),
      ('Сам собі синоптик', 'Май годинник пір року, календар, термометр і метеостанцію'),
      has(ls + 'season_clock'), has(ls + 'calendar'), has(ls + 'thermometer'), has(ls + 'barometer'), frame='goal', every=True)
    # 1.8
    a('birch_sap', 'snowdrop', ls + 'birch_sap', ('Spring in a Bottle', 'Collect birch sap'), ('Весна в пляшці', 'Набери березового соку'), has(ls + 'birch_sap'))
    a('mushrooms', 'leaf_pile', ls + 'porcini', ('Quiet Hunt', 'Pick a mushroom in the wild'), ('Тихе полювання', 'Знайди гриб у лісі'),
      has(ls + 'porcini'), has(ls + 'chanterelle'), has(ls + 'birch_bolete'), has(ls + 'russula'))
    a('death_cap', 'mushrooms', ls + 'death_cap', ('Not That One', 'Eat a death cap'), ('Не той гриб', "З'їж блідий гриб"), consumed(ls + 'death_cap'), hidden=True)
    a('hammock', 'firefly', ls + 'hammock', ('Siesta', 'Lie down in a hammock'), ('Сієста', 'Ляж у гамак'),
      {'trigger': 'minecraft:started_riding', 'conditions': {'player': [{'condition': 'minecraft:entity_properties', 'entity': 'this',
                                                                         'predicate': {'vehicle': {'type': ls + 'hammock_seat'}}}]}})
    a('swim_ring', 'hammock', ls + 'watermelon_swim_ring', ('Afloat', 'Sit in a swim ring on the water'), ('На плаву', 'Сядь у надувне коло на воді'),
      {'trigger': 'minecraft:started_riding', 'conditions': {'player': [{'condition': 'minecraft:entity_properties', 'entity': 'this',
                                                                         'predicate': {'vehicle': {'type': ls + 'swim_ring'}}}]}})
    a('ash', 'cool_head_in_the_nether', ls + 'ash', ('Cinderella', 'Gather ash after an ash storm in the Nether'), ('Попелюшка', 'Збери попіл після попільної бурі в Незері'), has(ls + 'ash'))
    a('meteorite', 'root', ls + 'meteoric_iron', ('Fallen Star', 'Mine meteoric iron from a meteorite'), ('Зірка впала', 'Добудь метеоритне залізо'), has(ls + 'meteoric_iron'), frame='goal')
    a('ember_stone', 'meteorite', ls + 'ember_stone', ('Pocket Stove', 'Make an ember stone'), ('Кишенькова грубка', 'Зроби жаровий камінь'), has(ls + 'ember_stone'))
    a('bottled_lightning', 'meteorite', ls + 'bottled_lightning', ('Lightning in a Bottle', 'Catch ball lightning with a glass bottle'),
      ('Блискавка в пляшці', 'Злови кульову блискавку скляною пляшкою'), has(ls + 'bottled_lightning'), frame='challenge')
    a('star_shard', 'meteorite', ls + 'star_shard', ('Stardust', 'Pick up a star shard after a star storm in the End'), ('Зоряний пил', 'Підбери зоряний уламок після зоряної бурі в Енді'), has(ls + 'star_shard'))
    a('star_lantern', 'star_shard', ls + 'star_lantern', ('A Star of Your Own', 'Make a star lantern'), ('Своя зірка', 'Зроби зоряний ліхтар'), has(ls + 'star_lantern'))
    for damage in ('hail', 'icicle'):
        k.w(k.D + f'tags/damage_type/{damage}.json', k.tag([ls + damage]))
    background(k)


def background(k):
    """Autumn leaves on dark earth, a calm tile that the advancements stand out against."""
    r = random.Random(17)
    earth = (0x4A3626, 0x503A29, 0x45321F, 0x553E2C, 0x4E3828)
    leaves = (0xB8642A, 0xC8862E, 0xA8452A, 0xD0A23A, 0x7A8A3A, 0x9A5228)
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), k.hx(r.choice(earth)))
    shapes = (((0, 0), (1, 0), (0, 1)), ((0, 0), (1, 1)), ((0, 0), (1, 0), (1, 1), (2, 1)), ((0, 0), (0, 1), (1, 1)))
    for _ in range(6):
        cx, cy, color, shape = r.randrange(16), r.randrange(16), r.choice(leaves), r.choice(shapes)
        for dx, dy in shape:
            im.putpixel(((cx + dx) % 16, (cy + dy) % 16), k.hx(color))
        # a darker edge, as if the leaf lay a little curled
        im.putpixel(((cx + shape[-1][0]) % 16, (cy + shape[-1][1] + 1) % 16), k.hx(0x3A2A1C))
    path = k.TX + 'gui/advancements/backgrounds/seasons.png'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def build(k):
    the_book(k)
    advancements(k)
