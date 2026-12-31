"""Sounds of 1.14: a sneeze and a cough. Run by sounds.py, which brings the helpers."""


def _env(n, attack, release):
    t = np.arange(n) / RATE
    up = np.clip(t / attack, 0, 1)
    down = np.exp(-np.clip(t - attack, 0, None) / release)
    return up * down


def sneeze(seed):
    """A breath drawn in, a catch, and the burst of the sneeze."""
    s = 1.1
    x = np.zeros(int(s * RATE))
    inhale = band(white(0.35), 600, 2400) * np.linspace(0.05, 0.35, int(0.35 * RATE)) ** 1.5
    place(x, inhale, 0.05, 0.6)
    burst = band(white(0.4), 900, 5200) * _env(int(0.4 * RATE), 0.01, 0.09)
    t = np.arange(int(0.4 * RATE)) / RATE
    voice = np.sin(2 * np.pi * rng.uniform(260, 340) * t * (1.0 - 0.3 * t)) * _env(int(0.4 * RATE), 0.01, 0.06)
    place(x, burst + 0.35 * voice, 0.48 + rng.uniform(0, 0.05), 1.0)
    return x


def cough(seed):
    """Two or three short, chesty coughs."""
    s = 1.3
    x = np.zeros(int(s * RATE))
    at = 0.05
    for i in range(int(rng.integers(2, 4))):
        n = int(0.22 * RATE)
        t = np.arange(n) / RATE
        hit = band(white(0.22), 250, 2600) * _env(n, 0.006, 0.05)
        tone = np.sin(2 * np.pi * rng.uniform(140, 200) * t) * _env(n, 0.006, 0.04)
        place(x, hit + 0.5 * tone, at, 1.0 - 0.2 * i)
        at += rng.uniform(0.25, 0.38)
    return x


for i in range(3):
    save(f'player/sneeze_{i}', sneeze(i), peak=0.8)
    save(f'player/cough_{i}', cough(i), peak=0.8)
