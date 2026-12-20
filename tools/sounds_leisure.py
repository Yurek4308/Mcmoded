"""Makes the sounds of bathing and resting. Run it from the root of the project: python3 tools/sounds_leisure.py"""
import os
import subprocess

import numpy as np
from scipy import signal

RATE = 44100
OUT = 'src/main/resources/assets/livingseasons/sounds/'
rng = np.random.default_rng(51)


def band(x, low, high):
    return signal.sosfiltfilt(signal.butter(2, (low, high), 'band', fs=RATE, output='sos'), x)


def time(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def noise(seconds):
    return rng.standard_normal(int(seconds * RATE))


def place(target, piece, at, gain=1.0):
    i = int(at * RATE)
    n = min(len(piece), len(target) - i)
    if n > 0:
        target[i:i + n] += piece[:n] * gain


def bubble(low, seconds):
    """Air that closes under water: a tone that climbs while it fades."""
    t = time(seconds)
    pitch = low * (1 + 1.4 * (t / seconds) ** 1.5)
    return np.sin(2 * np.pi * np.cumsum(pitch) / RATE) * np.exp(-t * 5 / seconds) * np.clip(t / 0.004, 0, 1)


def save(name, x, peak=0.85):
    tail = int(0.12 * RATE)
    x[-tail:] *= np.linspace(1, 0, tail)
    x = x * peak / np.abs(x).max()
    path = OUT + name + '.ogg'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = (np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', '-c:a', 'libvorbis', '-q:a', '3', path],
                   input=raw, check=True)
    print(f'{name:26s} {len(x) / RATE:4.1f} s  rms {np.sqrt(np.mean(x ** 2)):.3f}  {os.path.getsize(path) // 1024} kB')


def patter(x, start, end, count, gain):
    """Drops that fall back one by one."""
    for _ in range(count):
        at = start + (end - start) * rng.random() ** 1.6
        place(x, bubble(rng.uniform(700, 2100), rng.uniform(0.02, 0.05)), at, gain * rng.uniform(0.2, 1.0) * (1 - 0.6 * at / end))


def splash_small():
    x = np.zeros(int(0.75 * RATE))
    t = time(0.6)
    place(x, band(noise(0.6), 700, 7500) * np.exp(-t * 13) * np.clip(t / 0.006, 0, 1), 0.0, 0.9)
    place(x, band(noise(0.6), 180, 900) * np.exp(-t * 17), 0.005, 1.1)
    place(x, bubble(rng.uniform(260, 420), 0.14), 0.07, 0.9)
    place(x, bubble(rng.uniform(430, 640), 0.09), 0.13, 0.5)
    patter(x, 0.12, 0.6, 16, 0.22)
    return x


def splash_big():
    x = np.zeros(int(1.9 * RATE))
    t = time(1.8)
    # The slap, the thump of the hole, then the water that closes above it.
    place(x, band(noise(1.8), 900, 9500) * np.exp(-t * 15) * np.clip(t / 0.004, 0, 1), 0.0, 1.0)
    place(x, np.sin(2 * np.pi * np.cumsum(105 * np.exp(-t * 4) + 42) / RATE) * np.exp(-t * 11), 0.004, 1.5)
    rush = np.clip((t - 0.02) / 0.16, 0, 1) * np.exp(-np.clip(t - 0.18, 0, None) * 3.9)
    place(x, band(noise(1.8), 260, 2600) * rush, 0.02, 1.15)
    place(x, band(noise(1.8), 2400, 9000) * rush * np.exp(-t * 0.8), 0.06, 0.55)
    for low, at in ((rng.uniform(110, 170), 0.2), (rng.uniform(190, 260), 0.27), (rng.uniform(280, 380), 0.36)):
        place(x, bubble(low, 0.22), at, 1.0)
    patter(x, 0.4, 1.6, 60, 0.3)
    return x


def hammock():
    """Ropes that stick and slip around wood, twice: as the weight comes and as it settles."""
    x = np.zeros(int(1.1 * RATE))
    at = 0.02
    while at < 0.85:
        strength = np.exp(-((at - 0.2) / 0.13) ** 2) + 0.6 * np.exp(-((at - 0.62) / 0.12) ** 2)
        t = time(0.05)
        tone = rng.uniform(0.95, 1.05) * (1 + 0.25 * strength)
        slip = sum(g * np.sin(2 * np.pi * f * tone * t) * np.exp(-t * d) for f, g, d in ((310, 1.0, 90), (720, 0.7, 120), (1450, 0.35, 170)))
        place(x, slip + 0.5 * band(noise(0.05), 500, 3500) * np.exp(-t * 160), at, strength)
        at += rng.uniform(0.018, 0.034)
    t = time(1.0)
    x[:len(t)] += 0.12 * band(noise(1.0), 1200, 6000) * np.exp(-((t - 0.22) / 0.14) ** 2)
    return x


def ring_pop():
    """A bang, and then the air that rushes out through a flapping hole, lower and lower."""
    x = np.zeros(int(1.25 * RATE))
    t = time(0.25)
    place(x, band(noise(0.25), 300, 9000) * np.exp(-t * 70), 0.0, 3.2)
    place(x, np.sin(2 * np.pi * np.cumsum(190 * np.exp(-t * 18) + 60) / RATE) * np.exp(-t * 26), 0.0, 3.0)
    t = time(1.1)
    flutter = 1 + 0.16 * np.sin(2 * np.pi * 9 * t + rng.uniform(0, 6)) + 0.08 * np.sin(2 * np.pi * 23 * t)
    phase = np.cumsum((430 * np.exp(-t * 1.5) + 70) * flutter) / RATE
    buzz = np.tanh(3 * np.sin(2 * np.pi * phase)) * (0.65 + 0.35 * np.sin(2 * np.pi * 31 * t))
    shape = np.clip(t / 0.04, 0, 1) * np.exp(-t * 1.6)
    place(x, band(buzz, 220, 3200) * shape, 0.07, 0.75)
    place(x, band(noise(1.1), 1800, 8000) * shape, 0.07, 0.35)
    return x


def ring_squeak():
    """Wet rubber that sticks and slips: one or two short tones that bend upwards."""
    x = np.zeros(int(0.5 * RATE))
    low = rng.uniform(420, 560)
    for at, length, gain in ((0.01, rng.uniform(0.09, 0.14), 1.0), (rng.uniform(0.16, 0.2), rng.uniform(0.06, 0.1), 0.6)):
        t = time(length)
        pitch = low * (1 + 0.55 * (t / length) ** 0.7) * (1 + 0.02 * np.sin(2 * np.pi * 70 * t))
        tone = np.cumsum(pitch) / RATE
        voice = np.sin(2 * np.pi * tone) + 0.55 * np.sin(4 * np.pi * tone) + 0.3 * np.sin(6 * np.pi * tone)
        place(x, (voice + 0.25 * band(noise(length), 800, 5000)) * np.hanning(len(t)) ** 0.6, at, gain)
    t = time(0.2)
    place(x, np.sin(2 * np.pi * 95 * t) * np.exp(-t * 28), 0.0, 0.5)
    return x


# Every sound has a seed of its own, so that new ones do not change the others.
MADE = {'entity/splash_small': (splash_small, 0.7), 'entity/splash_big': (splash_big, 0.9), 'block/hammock': (hammock, 0.6),
        'entity/ring_pop': (ring_pop, 0.85), 'entity/ring_squeak': (ring_squeak, 0.5)}
for name, (make, loudest) in MADE.items():
    for i in range(3):
        rng = np.random.default_rng([ord(c) for c in name] + [i])
        save(f'{name}_{i}', make(), loudest)
