"""The Book of Seasons and the advancements of the mod.

Other parts add their own advancements with one line each, for example
    from part_guide import advancement, happened
    advancement(k, 'meteor', 'first_snow', 'minecraft:raw_iron', ('Fallen Star', 'Find a meteorite'), ('Зірка впала', 'Знайди метеорит'), happened('meteor'))
and call SeasonTriggers.happened(player, "meteor") in Java when it happens.
"""
import os
import random

from PIL import Image

TAB = 'seasons/'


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
    for _ in range(9):
        cx, cy, color, shape = r.randrange(16), r.randrange(16), r.choice(leaves), r.choice(shapes)
        for dx, dy in shape:
            im.putpixel(((cx + dx) % 16, (cy + dy) % 16), k.hx(color))
        # a darker edge, as if the leaf lay a little curled
        im.putpixel(((cx + shape[-1][0]) % 16, (cy + shape[-1][1] + 1) % 16), k.hx(0x3A2A1C))
    path = k.TX + 'gui/advancements/backgrounds/seasons.png'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def build(k):
    advancements(k)
