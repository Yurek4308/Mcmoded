"""Sounds of rare events and of the Nether and the End. Run by sounds.py, which brings the helpers."""


def times(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def swell(x, up, down):
    """Fades in and out, so that nothing clicks."""
    n = len(x)
    i, j = int(up * RATE), int(down * RATE)
    x[:i] *= np.sin(np.linspace(0, np.pi / 2, i)) ** 2
    x[n - j:] *= np.cos(np.linspace(0, np.pi / 2, j)) ** 2
    return x


def eclipse_swell():
    s = 9.0
    t = times(s)
    x = np.zeros_like(t)
    # An open chord, very low, that rises out of nothing while the last light goes.
    for note, loud in ((55.0, 1.0), (82.41, 0.8), (110.0, 0.6), (164.81, 0.4), (246.94, 0.25), (369.99, 0.14)):
        for detune in (-0.35, 0.3):
            x += loud * np.sin(2 * np.pi * (note + detune) * t + rng.uniform(0, 6)) * slow(s, 0.6, 0.55, 1.0)
    x += 0.5 * sweep(white(s), np.interp(t, [0, 4, 9], [300, 1500, 350]), 0.12) * np.interp(t, [0, 4, 9], [0, 1, 0])
    return swell(x, 3.2, 4.2)


def meteor_fall():
    s = 7.6
    t = times(s)
    grow = (t / s) ** 2.2
    x = 2.2 * band(white(s), 30, 180) * grow
    x += 1.6 * sweep(white(s), np.interp(t, [0, 5, s], [420, 700, 300]), 0.25) * grow
    crackle = np.zeros(len(t))
    spots = rng.integers(0, len(t), 900)
    crackle[spots] = rng.uniform(-1, 1, len(spots)) * 12
    x += 0.9 * band(crackle, 900, 6000) * grow
    x += 0.35 * band(white(s), 2500, 8000) * grow * slow(s, 9, 0.4, 1.0)
    return swell(x, 0.6, 0.12)


def meteor_impact():
    s = 6.5
    t = times(s)
    x = 3.0 * np.sin(2 * np.pi * (34 * t + 26 * (1 - np.exp(-t * 7)) / 7)) * np.exp(-t * 2.3)
    x += 2.6 * band(white(s), 24, 140) * np.exp(-t * 0.95)
    x += 1.5 * band(white(s), 120, 900) * np.exp(-t * 3.2)
    x += 0.8 * band(white(s), 900, 5000) * np.exp(-t * 11)
    for _ in range(60):   # clods that come down again
        n = int(0.09 * RATE)
        place(x, band(rng.standard_normal(n + 400), 200, 1500)[:n] * decay(0.09, 0.02), rng.uniform(0.5, 3.4), rng.uniform(0.1, 0.5))
    # The echo rolls through the hills.
    x += 0.5 * np.concatenate([np.zeros(int(0.9 * RATE)), band(x, 24, 300)[:-int(0.9 * RATE)]])
    return swell(x, 0.004, 1.6)


def ash_storm():
    s = 14.5
    gust = slow(s, 0.6, 0.4, 1.0)
    x = 2.0 * band(white(s), 40, 260) * gust
    x += 1.1 * sweep(white(s), slow(s, 0.5, 190, 420), 0.22) * gust
    # Ash is soft: a dull rustle instead of the hiss of sand.
    x += 0.35 * band(white(s), 900, 3200) * gust ** 2 * slow(s, 4, 0.5, 1.0)
    t = times(s)
    x += 0.5 * np.sin(2 * np.pi * 61 * t + 3 * slow(s, 0.4)) * slow(s, 0.5, 0.0, 1.0)
    return loop(x)


def ash_rumble():
    s = 6.0
    t = times(s)
    x = 2.2 * band(white(s), 22, 110) * slow(s, 1.4, 0.3, 1.0)
    x += 0.6 * band(white(s), 110, 420) * slow(s, 1.8, 0.1, 1.0)
    x += 0.5 * np.sin(2 * np.pi * 38 * t) * slow(s, 1, 0.2, 1)
    return swell(x, 1.6, 2.6)


def draught(i):
    s = 4.2
    t = times(s)
    top = (720, 900, 620)[i]
    x = sweep(white(s), np.interp(t, [0, 1.6, s], [top * 0.6, top, top * 0.5]), 0.07)
    x += 0.5 * sweep(white(s), np.interp(t, [0, 2, s], [top * 1.6, top * 2.1, top * 1.4]), 0.05)
    x += 0.3 * band(white(s), 200, 900)
    return swell(x, 1.3, 2.2)


def star_fall(i):
    s = 1.9
    t = times(s)
    pitch = np.interp(t, [0, s], [3400, 1500]) * (1 + 0.07 * i)
    x = 0.8 * sweep(white(s), pitch, 0.06) * (t / s) ** 1.2
    glide = np.sin(2 * np.pi * np.cumsum(np.interp(t, [0, s], [1980, 1050]) * (1 + 0.05 * i)) / RATE)
    x += 0.12 * glide * np.sin(np.pi * t / s) ** 2 * (0.7 + 0.3 * np.sin(2 * np.pi * 11 * t))
    return swell(x, 0.5, 0.15)


def star_chime(i):
    s = 3.2
    t = times(s)
    x = np.zeros_like(t)
    chord = ((1174.66, 1567.98, 1760.0, 2349.32), (1046.5, 1396.91, 1760.0, 2093.0), (987.77, 1318.51, 1567.98, 2637.02), (1318.51, 1760.0, 1975.53, 2637.02))[i]
    for k, note in enumerate(chord):
        start = int(k * 0.075 * RATE)
        u = t[:len(t) - start]
        # A glass bell: partials that are not quite in tune.
        tone = sum(a * np.sin(2 * np.pi * note * m * u) * np.exp(-u * d) for m, a, d in ((1, 1.0, 2.0), (2.76, 0.35, 4.5), (5.4, 0.12, 9.0)))
        x[start:] += tone * (1 - 0.13 * k)
    x += 0.5 * band(white(s), 60, 260) * np.exp(-t * 14)
    return swell(x, 0.002, 1.0)


def ball_hum():
    s = 5.5
    t = times(s)
    x = np.zeros_like(t)
    for k in range(1, 9):
        x += np.sin(2 * np.pi * 100 * k * t + 0.8 * np.sin(2 * np.pi * 3 * t) + k) / k ** 0.8 * (0.6 if k % 2 else 1.0)
    x *= 0.35 * slow(s, 6, 0.5, 1.0)
    sparks = np.zeros(len(t))
    for start in rng.uniform(0, s - 0.1, 70):
        n = int(rng.uniform(0.004, 0.03) * RATE)
        place(sparks, rng.standard_normal(n) * np.linspace(1, 0, n), start, rng.uniform(0.6, 2.4))
    x += 0.8 * band(sparks, 1800, 9000)
    return loop(x, 0.6)


def ball_burst(i):
    s = 1.8
    t = times(s)
    x = 2.4 * band(white(s), 60, 700) * np.exp(-t * 9)
    x += 1.8 * band(white(s), 1200, 9000) * np.exp(-t * 22)
    x += 1.2 * np.sin(2 * np.pi * (70 + 12 * i) * t) * np.exp(-t * 8)
    for _ in range(26):
        n = int(rng.uniform(0.003, 0.02) * RATE)
        place(x, rng.standard_normal(n) * np.linspace(1, 0, n), 0.1 + abs(rng.normal(0, 0.35)) % 1.4, rng.uniform(0.1, 0.5))
    return swell(x, 0.001, 0.7)


save('event/eclipse', eclipse_swell(), peak=0.8, loudness=0.14)
save('event/meteor_fall', meteor_fall(), peak=0.95, loudness=0.2)
save('event/meteor_impact', meteor_impact(), peak=0.97, loudness=0.2)
save('weather/ash_storm', ash_storm(), loudness=0.17)
save('weather/ash_rumble', ash_rumble(), loudness=0.16)
for i in range(3):
    save(f'ambient/draught_{i}', draught(i), loudness=0.09)
    save(f'event/star_fall_{i}', star_fall(i), peak=0.6)
for i in range(4):
    save(f'event/star_chime_{i}', star_chime(i), peak=0.7)
save('entity/ball_lightning', ball_hum(), loudness=0.11)
for i in range(2):
    save(f'entity/ball_burst_{i}', ball_burst(i), peak=0.95)
