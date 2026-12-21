"""Light mode for slow computers, fewer particles when the game is slow, and /season speed."""


def build(k):
    settings(k)
    light_mode(k)
    command(k)


def settings(k):
    for name, (a, b, c, d) in {
        "particles": ("Particles", "Частинки",
                      "How many snowflakes, leaves, sparks and the like the mod shows. Fewer are easier on a slow computer.",
                      "Скільки сніжинок, листя, іскор тощо показує мод. Що менше, то легше слабкому комп'ютеру."),
        "autoParticles": ("Fewer Particles When Slow", "Менше частинок, коли гальмує",
                          "When the game shows only a few frames per second, the mod slowly shows fewer particles by itself, and more again once everything runs smoothly.",
                          "Коли гра показує мало кадрів за секунду, мод сам поступово зменшує кількість частинок, а коли все знову йде плавно, повертає їх."),
    }.items():
        k.both("livingseasons.setting." + name, a, b)
        k.both("livingseasons.setting." + name + ".about", c, d)


def light_mode(k):
    k.both("livingseasons.light", "Light Mode: %s", "Легкий режим: %s")
    k.both("livingseasons.light.pretty", "Pretty", "Гарно")
    k.both("livingseasons.light.balanced", "Balanced", "Збалансовано")
    k.both("livingseasons.light.light", "Light", "Легко")
    k.both("livingseasons.light.own", "Your Own", "Свої налаштування")
    k.both("livingseasons.light.about",
           "For slower computers. Pretty: everything as you set it. Balanced: somewhat fewer particles. "
           "Light: simpler leaves, footprints and windows, and half the particles. One more press gives back everything as it was.",
           "Для слабших комп'ютерів. Гарно — усе так, як ти налаштував. Збалансовано — трохи менше частинок. "
           "Легко — простіше листя, сліди й вікна та вдвічі менше частинок. Ще одне натискання повертає все, як було.")
    k.both("livingseasons.light.suggest",
           "It looks like this computer is on the slow side. If the game stutters, press %s and try «Light Mode» at the top. You can switch it back at any time.",
           "Схоже, цей комп'ютер не з найшвидших. Якщо гра пригальмовує, натисни %s і спробуй «Легкий режим» угорі. Повернути все можна будь-коли.")


def command(k):
    k.both("livingseasons.command.speed.mod",
           "The seasons take %s ms of each tick, %s%% of the time a tick may take.",
           "Сезони забирають %s мс кожного такту, це %s%% часу, який є на такт.")
    k.both("livingseasons.command.speed.server",
           "The server keeps up: a tick takes it %s ms of 50.",
           "Сервер устигає: такт триває %s мс із 50.")
    k.both("livingseasons.command.speed.behind",
           "The server is behind with %s ms of 50 per tick, so the seasons hold back and catch up later.",
           "Сервер не встигає (%s мс із 50 на такт), тож сезони притримують роботу й надолужать її згодом.")
    k.both("livingseasons.command.speed.fine", "That is fine.", "Це добре.")
    k.both("livingseasons.command.speed.busy",
           "That is noticeable on a small server. If it lags, lower «Speed of Snow and Ice».",
           "На малому сервері це помітно. Якщо гальмує, зменш «Швидкість снігу й льоду».")
    k.both("livingseasons.command.speed.heavy",
           "That is a lot. Lower «Speed of Snow and Ice» in the settings.",
           "Це забагато. Зменш «Швидкість снігу й льоду» в налаштуваннях.")
