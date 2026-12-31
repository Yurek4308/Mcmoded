"""Sounds of 1.16: drops of the spring thaw falling from the eaves, and the wind moaning in a chimney. Run by sounds.py, which
brings the helpers."""


def drop(seed):
    """One drop: the little bubble a drop makes in a puddle rings up in pitch, with the tick of the splash before it."""
    s = 0.35
    n = int(s * RATE)
    t = np.arange(n) / RATE
    x = np.zeros(n)
    base = rng.uniform(700, 1500)
    rise = base * (1 + rng.uniform(0.6, 1.4) * (1 - np.exp(-t / 0.025)))
    ring = np.sin(2 * np.pi * np.cumsum(rise) / RATE) * np.exp(-t / rng.uniform(0.03, 0.06))
    place(x, ring, 0.004, 1.0)
    tick = band(white(0.01), 2500, 9000) * np.linspace(1, 0, int(0.01 * RATE))
    place(x, tick, 0.0, 0.25)
    # Now and then a second smaller drop after it.
    if rng.random() < 0.5:
        t2 = np.arange(int(0.12 * RATE)) / RATE
        small = np.sin(2 * np.pi * np.cumsum(base * 1.6 * (1 + 0.8 * (1 - np.exp(-t2 / 0.015)))) / RATE) * np.exp(-t2 / 0.025)
        place(x, small, rng.uniform(0.09, 0.18), 0.4)
    return x


def chimney():
    """Wind across the top of a chimney: a hollow, moaning tone that rises and falls with the gusts, a whistle above it now and then."""
    s = 13.5
    gust = slow(s, 0.35, 0.25, 1.0)
    x = 1.2 * sweep(white(s), 150 + 220 * gust, 0.05) * gust
    x += 0.7 * sweep(white(s), 300 + 380 * gust, 0.035) * gust ** 1.5
    x += 0.35 * sweep(white(s), slow(s, 0.5, 820, 1150), 0.02) * slow(s, 0.7, 0.0, 1.0) ** 3
    x += 0.45 * band(white(s), 40, 140) * gust
    return loop(x, 2.0)


for i in range(4):
    save(f'weather/drip_{i}', drop(i), peak=0.8)
save('weather/chimney', chimney(), peak=0.8)
