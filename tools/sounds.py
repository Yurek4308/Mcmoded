"""Makes every sound of the mod out of noise and sine waves. Run it from the root of the project: python3 tools/sounds.py"""
import os
import subprocess
import sys

import numpy as np
from scipy import signal

RATE = 44100
OUT = 'src/main/resources/assets/livingseasons/sounds/'
rng = np.random.default_rng(2026)


def white(seconds):
    return rng.standard_normal(int(seconds * RATE))


def band(x, low, high, order=2):
    if low <= 0:
        return signal.sosfiltfilt(signal.butter(order, high, 'low', fs=RATE, output='sos'), x)
    if high >= RATE / 2:
        return signal.sosfiltfilt(signal.butter(order, low, 'high', fs=RATE, output='sos'), x)
    return signal.sosfiltfilt(signal.butter(order, (low, high), 'band', fs=RATE, output='sos'), x)


def slow(seconds, speed, low=0.0, high=1.0):
    """A value that wanders smoothly between two limits, about `speed` times a second."""
    n = int(seconds * RATE)
    points = max(4, int(seconds * speed) + 3)
    y = np.interp(np.linspace(0, points - 1, n), np.arange(points), rng.random(points))
    y = signal.sosfiltfilt(signal.butter(1, max(0.2, speed), 'low', fs=RATE, output='sos'), y)
    y = (y - y.min()) / max(1e-9, y.max() - y.min())
    return low + (high - low) * y


def sweep(noise, center, width):
    """Filters noise with a band whose centre follows a curve: overlapping blocks, each with its own filter."""
    size = 2048
    hop = size // 2
    window = np.hanning(size)
    out = np.zeros(len(noise) + size)
    freqs = np.fft.rfftfreq(size, 1 / RATE)
    for start in range(0, len(noise) - size, hop):
        c = center[start + hop]
        shape = np.exp(-0.5 * ((freqs - c) / (width * c)) ** 2)
        out[start:start + size] += np.fft.irfft(np.fft.rfft(noise[start:start + size] * window) * shape, size)
    return out[:len(noise)]


def loop(x, fade=1.5):
    """Blends the end into the beginning, so that the sound repeats without a seam."""
    n = int(fade * RATE)
    t = np.linspace(0, np.pi / 2, n)
    head = x[:n] * np.sin(t) + x[-n:] * np.cos(t)
    return np.concatenate([head, x[n:-n]])


def save(name, x, peak=0.85, loudness=None):
    if name.startswith(('weather/avalanche', 'block')):   # ends in silence instead of in a click
        tail = int(0.1 * RATE)
        x[-tail:] *= np.linspace(1, 0, tail)
    else:
        x = x - x.mean()
    if loudness:
        x = x * loudness / np.sqrt(np.mean(x ** 2))
        x = np.tanh(x / peak) * peak
    else:
        x = x * peak / np.abs(x).max()
    path = OUT + name + '.ogg'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = (np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', '-c:a', 'libvorbis', '-q:a', '3', path],
                   input=raw, check=True)
    print(f'{name:22s} {len(x) / RATE:5.1f} s  rms {np.sqrt(np.mean(x ** 2)):.3f}  {os.path.getsize(path) // 1024} kB')


def decay(seconds, half):
    t = np.arange(int(seconds * RATE)) / RATE
    return 0.5 ** (t / half)


def place(target, piece, at, gain=1.0):
    i = int(at * RATE)
    n = min(len(piece), len(target) - i)
    if n > 0:
        target[i:i + n] += piece[:n] * gain


# Loops ------------------------------------------------------------------------------------------

def wind():
    s = 13.5
    x = band(white(s), 60, 420) * slow(s, 0.5, 0.45, 1.0)
    x += 1.5 * sweep(white(s), slow(s, 0.45, 330, 620), 0.16) * slow(s, 0.6, 0.15, 1.0)
    x += 0.7 * sweep(white(s), slow(s, 0.6, 700, 1150), 0.09) * slow(s, 0.8, 0.0, 1.0) ** 2
    return loop(x)


def blizzard():
    s = 13.5
    gust = slow(s, 0.8, 0.4, 1.0)
    x = 1.3 * band(white(s), 50, 380) * gust
    x += 1.5 * sweep(white(s), 380 + 420 * gust, 0.18) * gust
    x += 1.1 * sweep(white(s), slow(s, 0.9, 900, 1700), 0.08) * slow(s, 1.0, 0.0, 1.0) ** 2
    x += 0.35 * band(white(s), 3500, 9000) * gust ** 2
    return loop(x)


def hail():
    s = 10.5
    x = 0.10 * band(white(s), 2500, 9000)
    for _ in range(1500):
        ring = rng.uniform(1400, 5200)
        t = np.arange(int(0.05 * RATE)) / RATE
        knock = np.sin(2 * np.pi * ring * t) * np.exp(-t * rng.uniform(120, 320))
        knock[:120] += 0.6 * rng.standard_normal(120) * np.linspace(1, 0, 120)
        place(x, knock, rng.uniform(0, s - 0.06), rng.uniform(0.1, 1.0) ** 2)
    for _ in range(120):   # bigger ones on wood
        t = np.arange(int(0.12 * RATE)) / RATE
        place(x, np.sin(2 * np.pi * rng.uniform(240, 620) * t) * np.exp(-t * 55), rng.uniform(0, s - 0.15), rng.uniform(0.3, 0.9))
    return loop(x, 0.8)


def tornado():
    s = 13.5
    t = np.arange(int(s * RATE)) / RATE
    throb = 0.75 + 0.25 * np.sin(2 * np.pi * 1.6 * t + 2 * slow(s, 0.5))
    x = 2.4 * band(white(s), 28, 150) * throb
    x += 1.5 * band(white(s), 120, 600) * (0.6 + 0.4 * throb)
    x += 0.9 * sweep(white(s), slow(s, 0.5, 500, 900), 0.22) * slow(s, 0.7, 0.3, 1.0)
    x += 0.25 * band(white(s), 1500, 5000) * throb ** 2
    for _ in range(26):   # things breaking inside
        n = int(0.18 * RATE)
        place(x, band(rng.standard_normal(n + 400), 300, 2200)[:n] * decay(0.18, 0.03), rng.uniform(0, s - 0.3), rng.uniform(0.4, 1.4))
    return loop(x)


def cicadas():
    s = 11.5
    t = np.arange(int(s * RATE)) / RATE
    x = np.zeros_like(t)
    for _ in range(7):
        pitch = rng.uniform(4300, 6900)
        rate = rng.uniform(38, 70)
        chirp = np.clip(np.sin(2 * np.pi * rate * t + rng.uniform(0, 6)), 0, 1) ** 2
        tone = np.sin(2 * np.pi * pitch * t + 0.8 * np.sin(2 * np.pi * rate * 2 * t))
        x += tone * chirp * slow(s, rng.uniform(0.3, 0.8), 0.0, 1.0) ** 2 * rng.uniform(0.3, 1.0)
    for _ in range(3):   # crickets in between
        pitch = rng.uniform(3300, 4100)
        at = rng.uniform(0, 1)
        while at < s - 0.5:
            for k in range(3):
                n = int(0.035 * RATE)
                place(x, np.sin(2 * np.pi * pitch * np.arange(n) / RATE) * np.hanning(n), at + k * 0.055, 0.35)
            at += rng.uniform(0.6, 1.6)
    return loop(x, 1.2)


def aurora():
    s = 17.0
    t = np.arange(int(s * RATE)) / RATE
    x = np.zeros_like(t)
    for note in (196.0, 246.94, 293.66, 369.99, 440.0, 587.33, 739.99):
        for detune in (-0.7, 0.6):
            x += np.sin(2 * np.pi * (note + detune) * t + rng.uniform(0, 6)) * slow(s, 0.35, 0.0, 1.0) ** 2 * (200 / note) ** 0.6
    x += 0.5 * sweep(white(s), slow(s, 0.3, 1800, 3600), 0.05) * slow(s, 0.5, 0.0, 1.0)
    return loop(x, 2.5)


def sled_glide():
    s = 6.0
    x = band(white(s), 900, 6500) * slow(s, 5, 0.65, 1.0)
    x += 0.8 * band(white(s), 120, 500) * slow(s, 7, 0.4, 1.0)
    grains = np.zeros(int(s * RATE))
    spots = rng.integers(0, len(grains), 2600)
    grains[spots] = rng.uniform(-1, 1, len(spots)) * 9
    x += 1.2 * band(grains, 1500, 8000)
    return loop(x, 0.8)


# Single sounds ----------------------------------------------------------------------------------

def avalanche(seed):
    s = 9.0
    t = np.arange(int(s * RATE)) / RATE
    shape = np.clip(t / 1.2, 0, 1) * np.clip((s - t) / 4.5, 0, 1)
    x = np.zeros_like(t)
    crack = band(white(0.5), 90, 2500) * decay(0.5, 0.045)
    place(x, crack, 0.02, 5.0)
    place(x, band(white(0.9), 30, 200) * decay(0.9, 0.16), 0.03, 7.0)
    x += 3.0 * band(white(s), 25, 130) * shape * slow(s, 4, 0.5, 1.0)
    x += 1.1 * band(white(s), 130, 900) * shape * slow(s, 6, 0.4, 1.0)
    x += 0.35 * band(white(s), 1500, 7000) * shape ** 2
    for _ in range(34):
        n = 0.25
        place(x, band(white(n), 40, 300) * decay(n, 0.05), rng.uniform(0.4, 6.0), rng.uniform(1.0, 3.5))
    return x


def roof_slide(seed):
    s = 2.2
    t = np.arange(int(s * RATE)) / RATE
    rush = np.clip(t / 0.5, 0, 1) * np.clip((1.25 - t) / 0.25, 0, 1)
    x = band(white(s), 500, 5200) * rush
    x += 0.9 * band(white(s), 120, 500) * rush
    for at, gain in ((1.15, 3.6), (1.27 + 0.05 * seed, 2.2), (1.42, 1.3)):
        place(x, band(white(0.5), 35, 260) * decay(0.5, 0.07), at, gain)
        place(x, band(white(0.35), 600, 4000) * decay(0.35, 0.05), at, gain * 0.2)
    return x


def ice_crack(seed):
    s = 1.3
    x = np.zeros(int(s * RATE))
    # The sound runs ahead through the ice, high tones first: the pitch falls quickly.
    for at, gain in ((0.02, 1.0), (0.10 + 0.05 * seed, 0.6), (0.31 + 0.04 * seed, 0.45)):
        n = int(0.55 * RATE)
        t = np.arange(n) / RATE
        low = rng.uniform(170, 330)
        pitch = low + rng.uniform(2200, 4200) * np.exp(-t * rng.uniform(32, 50))
        ping = np.sin(2 * np.pi * np.cumsum(pitch) / RATE) * np.exp(-t * rng.uniform(9, 15))
        place(x, ping, at, gain)
        place(x, band(white(0.1), 1200, 9000) * decay(0.1, 0.006), at, gain * 1.4)
    return x


def ice_break(seed):
    s = 1.5
    x = np.zeros(int(s * RATE))
    for _ in range(26):
        at = abs(rng.normal(0, 0.14)) + 0.01
        n = int(0.22 * RATE)
        t = np.arange(n) / RATE
        shard = np.sin(2 * np.pi * rng.uniform(1300, 5800) * t) * np.exp(-t * rng.uniform(25, 60))
        place(x, shard, at, rng.uniform(0.1, 0.5))
        place(x, band(white(0.08), 900, 10000) * decay(0.08, 0.008), at, rng.uniform(0.3, 1.0))
    place(x, band(white(0.6), 50, 400) * decay(0.6, 0.06), 0.01, 3.0)
    splash = band(white(1.1), 350, 3800)
    t = np.arange(len(splash)) / RATE
    place(x, splash * np.clip(t / 0.06, 0, 1) * np.exp(-t * 5.0), 0.16, 0.9)
    return x


def leaves(seed):
    s = 1.1
    x = np.zeros(int(s * RATE))
    for _ in range(230):
        at = min(s - 0.05, abs(rng.normal(0.12, 0.2)))
        n = rng.uniform(0.004, 0.02)
        place(x, band(white(n + 0.02), 1800, 9500)[:int(n * RATE)] * np.hanning(int(n * RATE)), at, rng.uniform(0.2, 1.0))
    t = np.arange(len(x)) / RATE
    x += 0.25 * band(white(s), 900, 5000) * np.exp(-t * 7) * np.clip(t / 0.03, 0, 1)
    return x


save('weather/wind', wind(), loudness=0.16)
save('weather/blizzard', blizzard(), loudness=0.2)
save('weather/hail', hail(), loudness=0.12)
save('weather/tornado', tornado(), loudness=0.24)
save('ambient/cicadas', cicadas(), loudness=0.07)
save('ambient/aurora', aurora(), loudness=0.09)
save('entity/sled_glide', sled_glide(), loudness=0.13)
for i in range(2):
    save(f'weather/avalanche_{i}', avalanche(i), peak=0.95, loudness=0.22)
    save(f'block/roof_slide_{i}', roof_slide(i))
    save(f'block/ice_break_{i}', ice_break(i))
for i in range(3):
    save(f'block/ice_crack_{i}', ice_crack(i))
    save(f'block/leaves_{i}', leaves(i), peak=0.7)
