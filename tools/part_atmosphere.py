"""1.16: the atmosphere. Light pillars, the winter stars and the Milky Way, the music of the seasons, the thaw dripping from the
eaves and the wind in a chimney: their sounds, words, settings and a chapter of the book. The sounds themselves are made by
sounds_atmosphere.py and sounds_music.py."""
import json

from part_guide import book, chapter, page, text, tip

LS = 'livingseasons:'
WINTER = ['first_frosts', 'early_winter', 'deep_winter', 'winter_thaw']
ALL_YEAR = ['first_thaw', 'spring', 'blossom', 'early_summer', 'high_summer', 'late_summer', 'indian_summer', 'golden_autumn'] + WINTER


def build(k):
    sounds(k)
    words(k)
    pages(k)


def sounds(k):
    path = k.R + k.A + 'sounds.json'
    known = json.load(open(path, encoding='utf-8'))
    known['weather.drip'] = {"subtitle": "livingseasons.subtitle.weather.drip", "sounds": [{"name": LS + f"weather/drip_{i}"} for i in range(4)]}
    known['weather.chimney'] = {"subtitle": "livingseasons.subtitle.weather.chimney", "sounds": [{"name": LS + "weather/chimney"}]}
    for season in ('spring', 'summer', 'autumn', 'winter'):
        known['music.' + season] = {"sounds": [{"name": LS + "music/" + season, "stream": True}]}
    k.both('livingseasons.subtitle.weather.drip', 'Thaw drips', 'Капає капель')
    k.both('livingseasons.subtitle.weather.chimney', 'Wind moans in the chimney', 'Вітер гуде в димарі')
    k.w(k.A + 'sounds.json', known)


def setting(k, name, en, uk, about, about_uk):
    k.both('livingseasons.setting.' + name, en, uk)
    k.both('livingseasons.setting.' + name + '.about', about, about_uk)


def words(k):
    setting(k, 'lightPillars', 'Light Pillars', 'Світлові стовпи',
            'On still nights of hard frost a tall faint column of light stands above each far lamp and fire.',
            'Тихими ночами сильного морозу над кожним далеким ліхтарем і вогнем стоїть високий блідий стовп світла.')
    setting(k, 'winterStars', 'Winter Stars', 'Зимові зорі',
            'On clear frosty nights many more stars come out and twinkle, and the Milky Way crosses the sky. Not with a shader pack, which draws its own sky.',
            'Ясними морозними ночами з\'являється значно більше зір, вони мерехтять, а небо перетинає Чумацький Шлях. Не з шейдерами, які малюють своє небо.')
    setting(k, 'seasonalMusic', 'Music of the Seasons', 'Музика пір року',
            'Now and then a quiet piece of the season plays instead of the usual music: one for spring, summer, autumn and winter.',
            'Час від часу замість звичайної музики грає тиха мелодія пори року: своя для весни, літа, осені й зими.')


def pages(k):
    book(k, [chapter('atmosphere', 52, 'minecraft:note_block', ('Atmosphere', 'Атмосфера'), [
        page('light_pillars', 'minecraft:lantern', ('Light pillars', 'Світлові стовпи'), WINTER,
             text('On a **still night of hard frost**, below eight degrees, flat ice crystals hang in the air and catch the light: above each lamp and fire in the distance stands a tall, faint **column of light** of its colour. A lit village looks like a row of candles. Wind, cloud or snow and they are gone.',
                  '**Тихої ночі сильного морозу**, нижче восьми градусів, у повітрі висять пласкі крижинки й ловлять світло: над кожним далеким ліхтарем і вогнем стоїть високий блідий **стовп світла** його кольору. Освітлене село схоже на ряд свічок. Вітер, хмари чи сніг, і вони зникають.')),
        page('winter_stars', 'minecraft:glowstone_dust', ('Winter stars', 'Зимові зорі'), WINTER,
             text('The dry cold air of a **clear frosty night** lets through stars too faint to see on other nights. They **twinkle**, more so low over the horizon, and the pale band of the **Milky Way** crosses the sky, turning with the stars.',
                  'Сухе холодне повітря **ясної морозної ночі** пропускає зорі, яких іншими ночами не видно. Вони **мерехтять**, найбільше низько над обрієм, а небо перетинає блідий **Чумацький Шлях**, що обертається разом із зорями.')),
        page('seasonal_music', 'minecraft:jukebox', ('Music of the seasons', 'Музика пір року'), ALL_YEAR,
             text('Each season has its own quiet piece: a harp and a flute in **spring**, a warm marimba in **summer**, a lonely piano in **autumn**, a music box over soft chords in **winter**. Now and then one plays instead of the usual music.',
                  'Кожна пора року має свою тиху мелодію: арфа й флейта **навесні**, тепла маримба **влітку**, самотнє фортепіано **восени**, музична скринька на тлі м\'яких акордів **узимку**. Час від часу вона грає замість звичайної музики.')),
        page('sounds_of_weather', 'minecraft:campfire', ('Thaw and chimney', 'Капель і димар'), ['first_thaw', 'spring'] + WINTER,
             text('In the **thaw** water drips from snowy eaves and branches, each drop with its own note. In a **strong wind** or a blizzard, the wind **moans in the chimney** of a house with a fireplace, stove or hearth.',
                  'У **відлигу** зі засніжених стріх і гілок капає вода, і кожна крапля дзвенить по-своєму. У **сильний вітер** чи хуртовину **вітер гуде в димарі** хати з каміном, піччю чи вогнищем.'),
             tip('Leaves rustle in the wind and patter in the rain already: under a tree the rain sounds different.',
                 'Листя вже шелестить на вітрі й шумить під дощем: під деревом дощ звучить інакше.')),
    ])])
