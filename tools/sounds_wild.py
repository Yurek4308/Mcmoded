"""Sounds of 1.13: cranes calling high overhead, and the whine of midges. Run by sounds.py, which brings the helpers."""


def _times(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def _swell(x, up, down):
    n = len(x)
    i, j = int(up * RATE), int(down * RATE)
    x[:i] *= np.sin(np.linspace(0, np.pi / 2, i)) ** 2
    x[n - j:] *= np.cos(np.linspace(0, np.pi / 2, j)) ** 2
    return x


def crane_call(pitch, length):
    """One bugling call: a rolling, trumpet-like note that rises a little and falls away."""
    t = _times(length)
    f = pitch * (1.0 + 0.06 * np.sin(np.pi * t / length) - 0.04 * t / length)
    phase = 2 * np.pi * np.cumsum(f) / RATE
    roll = 0.55 + 0.45 * np.sin(2 * np.pi * rng.uniform(22, 30) * t) ** 2
    x = np.zeros_like(t)
    for n, loud in ((1, 1.0), (2, 0.7), (3, 0.45), (4, 0.25), (5, 0.12)):
        x += loud * np.sin(n * phase + rng.uniform(0, 6))
    x *= roll * np.sin(np.pi * np.clip(t / length, 0, 1)) ** 0.6
    return x


def cranes(seed):
    """A flock far up: calls one after another and over each other, softened by the distance."""
    s = 4.5
    x = np.zeros(int(s * RATE))
    at = 0.1
    while at < s - 0.8:
        call = crane_call(rng.uniform(640, 880), rng.uniform(0.35, 0.65))
        place(x, call, at, rng.uniform(0.5, 1.0))
        if rng.random() < 0.6:
            place(x, crane_call(rng.uniform(640, 880), rng.uniform(0.3, 0.55)), at + rng.uniform(0.08, 0.25), rng.uniform(0.3, 0.7))
        at += rng.uniform(0.35, 0.9)
    x = band(x, 300, 3200)
    # A soft echo from far off.
    echo = np.zeros_like(x)
    lag = int(0.11 * RATE)
    echo[lag:] = x[:-lag] * 0.3
    return _swell(x + echo, 0.3, 0.8)


def midges(seed):
    """The thin whine of midges passing close by one ear and away again."""
    s = 2.0
    t = _times(s)
    x = np.zeros_like(t)
    for _ in range(3):
        base = rng.uniform(520, 680)
        f = base * (1.0 + 0.05 * np.sin(2 * np.pi * rng.uniform(0.6, 1.4) * t + rng.uniform(0, 6))) * (1.0 + 0.01 * rng.standard_normal(len(t)).cumsum() / np.sqrt(len(t)))
        phase = 2 * np.pi * np.cumsum(f) / RATE
        tone = np.sin(phase) + 0.5 * np.sin(2 * phase) + 0.3 * np.sin(3 * phase) + 0.15 * np.sin(4 * phase)
        near = np.exp(-((t - rng.uniform(0.5, 1.5)) / rng.uniform(0.35, 0.6)) ** 2)
        x += tone * near * rng.uniform(0.5, 1.0)
    return _swell(band(x, 400, 6000), 0.15, 0.3)


for i in range(3):
    save(f'ambient/cranes_{i}', cranes(i), peak=0.7)
    save(f'ambient/midges_{i}', midges(i), peak=0.5)
