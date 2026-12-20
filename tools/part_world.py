"""Rare events of the overworld, and the seasons of the Nether and the End."""
import json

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
        "eclipseMonsters": ("Monsters in an Eclipse", "Чудовиська в затемнення", "Monsters come out when the sun goes dark.", "Щойно сонце гасне, вилазять чудовиська."),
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


def build(k):
    settings(k)
    sounds(k)
    eclipse(k)
