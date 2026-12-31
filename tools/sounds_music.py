"""Music of 1.16: one quiet piece for each season, composed here from chords, a few rules for the tune and seeded chance, and played
on instruments built of sine waves. Run by sounds.py, which brings the helpers (RATE, rng, save, band, white, place)."""
from scipy.signal import fftconvolve

A4 = 440.0
NOTE = {'C': -9, 'D': -7, 'E': -5, 'F': -4, 'G': -2, 'A': 0, 'B': 2}


def hz(name):
    """'D4', 'F#3', 'Bb5' to a frequency."""
    letter, rest = name[0], name[1:]
    shift = 0
    while rest and rest[0] in '#b':
        shift += 1 if rest[0] == '#' else -1
        rest = rest[1:]
    return A4 * 2 ** ((NOTE[letter] + shift + 12 * (int(rest) - 4)) / 12)


def midi(f):
    return int(round(69 + 12 * np.log2(f / A4)))


def freq(m):
    return A4 * 2 ** ((m - 69) / 12)


def env(n, attack, half, release=0.05):
    t = np.arange(n) / RATE
    e = np.clip(t / max(attack, 1e-4), 0, 1) * 0.5 ** (np.clip(t - attack, 0, None) / half)
    tail = min(n, int(release * RATE))
    e[-tail:] *= np.linspace(1, 0, tail)
    return e


def put(track, piece, at, gain=1.0):
    place(track, piece, max(0.0, at), gain)


# ---------------------------------------------------------------- instruments

def piano(f, seconds, loud=1.0):
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    x = np.zeros(n)
    for k in range(1, 9):
        partial = f * k * (1 + 0.0004 * k * k)
        if partial > 12000:
            break
        x += np.sin(2 * np.pi * partial * t + rng.uniform(0, 6.28)) / k ** 1.4 * 0.5 ** (t / (1.6 / (1 + 0.45 * k) * (220 / max(f, 110)) ** 0.3))
    hammer = band(white(0.02), 1500, 6000) * np.linspace(1, 0, int(0.02 * RATE)) * 0.05
    x[:len(hammer)] += hammer
    return x * env(n, 0.004, 9.0, 0.15) * loud


def celesta(f, seconds, loud=1.0):
    """A small bell, like a music box: a clear tone with two higher metallic partials that die quickly."""
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    x = np.sin(2 * np.pi * f * t) * 0.5 ** (t / 0.9)
    x += 0.35 * np.sin(2 * np.pi * f * 2.0 * t) * 0.5 ** (t / 0.35)
    x += 0.18 * np.sin(2 * np.pi * f * 5.43 * t) * 0.5 ** (t / 0.08)
    x += 0.08 * np.sin(2 * np.pi * f * 8.9 * t) * 0.5 ** (t / 0.04)
    return x * env(n, 0.002, 20.0, 0.1) * loud


def harp(f, seconds, loud=1.0):
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    x = np.zeros(n)
    for k in range(1, 7):
        x += np.sin(2 * np.pi * f * k * t) * (0.9 if k == 1 else 0.6 / k ** 1.2) * 0.5 ** (t / (1.2 / k ** 0.7))
    return x * env(n, 0.003, 20.0, 0.1) * loud


def marimba(f, seconds, loud=1.0):
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    x = np.sin(2 * np.pi * f * t) * 0.5 ** (t / 0.35)
    x += 0.25 * np.sin(2 * np.pi * f * 3.93 * t) * 0.5 ** (t / 0.06)
    x += 0.08 * np.sin(2 * np.pi * f * 9.2 * t) * 0.5 ** (t / 0.02)
    return x * env(n, 0.002, 20.0, 0.08) * loud


def flute(f, seconds, loud=1.0):
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    vibrato = 1 + 0.004 * np.sin(2 * np.pi * 5.0 * t) * np.clip(t / 0.5, 0, 1)
    phase = 2 * np.pi * np.cumsum(f * vibrato) / RATE
    x = np.sin(phase) + 0.18 * np.sin(2 * phase) + 0.06 * np.sin(3 * phase)
    x += 0.06 * band(white(seconds), f * 0.8, min(f * 3, 12000))
    e = np.clip(t / 0.08, 0, 1) * np.clip((seconds - t) / 0.2, 0, 1) * (0.85 + 0.15 * np.exp(-t / 0.2))
    return x * e * loud


def pad(fs, seconds, loud=1.0, bright=1800):
    """A soft held chord: a few detuned voices of each note, smoothed, slowly swelling in and out."""
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    x = np.zeros(n)
    for f in fs:
        for detune in (-0.004, 0.0, 0.005):
            g = f * (1 + detune)
            for k in range(1, 6):
                x += np.sin(2 * np.pi * g * k * t + rng.uniform(0, 6.28)) / k ** 1.6
    x = band(x, 0, bright)
    swell = np.clip(t / (seconds * 0.35), 0, 1) ** 1.5 * np.clip((seconds - t) / (seconds * 0.4), 0, 1) ** 1.2
    return x * swell * loud / (len(fs) * 3)


def reverb(x, seconds=2.6, mix=0.32, low=5000):
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    ir = rng.standard_normal(n) * np.exp(-t * 6.9 / seconds)
    ir = band(ir, 0, low)
    ir[:int(0.012 * RATE)] = 0
    wet = fftconvolve(x, ir)[:len(x)]
    wet *= np.sqrt(np.mean(x ** 2)) / max(1e-9, np.sqrt(np.mean(wet ** 2)))
    return x * (1 - mix) + wet * mix * 1.4


# ---------------------------------------------------------------- the tune

def scale(root, kind):
    steps = {'major': (0, 2, 4, 5, 7, 9, 11), 'minor': (0, 2, 3, 5, 7, 8, 10), 'dorian': (0, 2, 3, 5, 7, 9, 10),
             'lydian': (0, 2, 4, 6, 7, 9, 11), 'pentatonic': (0, 2, 4, 7, 9)}[kind]
    base = midi(hz(root))
    return sorted({base + 12 * o + s for o in range(-3, 4) for s in steps})


def chord_tones(chord):
    return [midi(hz(c)) for c in chord]


def motif(keys, chords, beats_per_bar, bars, rhythm_bank, start, low, high):
    """A short tune: on strong beats a note of the chord, between them steps along the scale, the line turning back at its edges."""
    notes = []
    at = 0.0
    current = start
    for bar in range(bars):
        chord = chord_tones(chords[bar % len(chords)])
        rhythm = rhythm_bank[int(rng.integers(len(rhythm_bank)))]
        for length in rhythm:
            strong = abs(at % beats_per_bar) < 1e-6 or length >= 2
            if strong:
                options = [k for k in keys if low <= k <= high and any((k - c) % 12 == 0 for c in chord)]
                if not options:
                    options = [k for k in keys if low <= k <= high]
                current = min(options, key=lambda k: abs(k - current) + rng.uniform(0, 3))
            else:
                i = min(range(len(keys)), key=lambda j: abs(keys[j] - current))
                step = int(rng.choice((-2, -1, -1, 1, 1, 2)))
                if keys[max(0, min(len(keys) - 1, i + step))] > high or keys[max(0, min(len(keys) - 1, i + step))] < low:
                    step = -step
                current = keys[max(0, min(len(keys) - 1, i + step))]
            notes.append((at, length, current))
            at += length
    return notes


def vary(notes, keys, chance=0.3):
    """The same tune a little changed: a few notes moved a step, so it is heard again but not by rote."""
    out = []
    for at, length, m in notes:
        if rng.random() < chance:
            i = min(range(len(keys)), key=lambda j: abs(keys[j] - m))
            m = keys[max(0, min(len(keys) - 1, i + int(rng.choice((-1, 1)))))]
        out.append((at, length, m))
    return out


def shift(notes, by):
    return [(at + by, length, m) for at, length, m in notes]


def play(track, notes, instrument, beat, loud=1.0, hold=1.0, swing=0.0, human=0.012):
    for at, length, m in notes:
        when = at * beat + rng.uniform(-human, human) + (swing * beat if (at % 1.0) > 0.4 else 0.0)
        seconds = max(0.4, length * beat * hold + 1.2)
        put(track, instrument(freq(m), seconds, loud * rng.uniform(0.85, 1.0)), max(0.0, when))


def finish(track, tail_fade=6.0):
    n = int(tail_fade * RATE)
    track[-n:] *= np.linspace(1, 0, n) ** 1.5
    return track


# ---------------------------------------------------------------- the four pieces

def spring():
    """D major, light and walking: a harp turns over gentle chords, a flute sings a tune that comes back changed, bells now and then."""
    bpm = 84
    beat = 60 / bpm
    chords = [('D3', 'F#3', 'A3'), ('B2', 'D3', 'F#3'), ('G2', 'B2', 'D3'), ('A2', 'C#3', 'E3'),
              ('D3', 'F#3', 'A3'), ('G2', 'B2', 'D3'), ('E3', 'G3', 'B3'), ('A2', 'C#3', 'E3')]
    bars = 32
    track = np.zeros(int((bars * 4 * beat + 8) * RATE))
    keys = scale('D4', 'major')
    for bar in range(bars):
        c = chords[bar % len(chords)]
        tones = [midi(hz(x)) for x in c]
        pattern = [tones[0], tones[1] + 12, tones[2] + 12, tones[1] + 12, tones[0] + 12, tones[2] + 12, tones[1] + 12, tones[2]]
        for i, m in enumerate(pattern):
            put(track, harp(freq(m), 2.5, 0.32 if i else 0.42), (bar * 4 + i * 0.5) * beat + rng.uniform(-0.008, 0.008))
        put(track, piano(freq(tones[0] - 12), 3.5, 0.35), bar * 4 * beat)
    rhythms = [(1, 1, 2), (1.5, 0.5, 1, 1), (2, 1, 1), (1, 0.5, 0.5, 2), (3, 1)]
    a = motif(keys, chords[:4], 4, 4, rhythms, midi(hz('A4')), midi(hz('D4')), midi(hz('B5')))
    b = motif(keys, chords[4:], 4, 4, rhythms, midi(hz('F#5')), midi(hz('D4')), midi(hz('D6')))
    tune = shift(a, 32) + shift(vary(a, keys), 48) + shift(b, 64) + shift(vary(a, keys, 0.2), 80) + shift(vary(b, keys), 96) + shift(a, 112)
    play(track, tune, flute, beat, 0.30, hold=0.95)
    for bar in range(4, bars, 4):
        top = chord_tones(chords[bar % len(chords)])[2] + 24
        put(track, celesta(freq(top), 3.0, 0.16), (bar * 4 + 3.5) * beat)
    return finish(reverb(track, 2.2, 0.28))


def summer():
    """F Lydian, slow and warm in the heat: a held pad, a marimba ostinato, a lazy tune high above."""
    bpm = 72
    beat = 60 / bpm
    chords = [('F3', 'A3', 'C4', 'E4'), ('G3', 'B3', 'D4'), ('D3', 'F3', 'A3', 'C4'), ('C3', 'E3', 'G3', 'B3')]
    bars = 28
    track = np.zeros(int((bars * 4 * beat + 8) * RATE))
    keys = scale('F4', 'lydian')
    for bar in range(0, bars, 2):
        c = chords[(bar // 2) % len(chords)]
        put(track, pad([hz(x) for x in c], 8 * beat + 1.5, 0.55, 1500), bar * 4 * beat)
        put(track, piano(hz(c[0]) / 2, 6.0, 0.28), bar * 4 * beat)
    for bar in range(2, bars - 1):
        tones = chord_tones(chords[(bar // 2) % len(chords)])
        figure = [tones[0] + 12, tones[1] + 12, tones[2] + 12, tones[1] + 12, tones[0] + 24, tones[2] + 12]
        for i, m in enumerate(figure):
            put(track, marimba(freq(m), 1.2, 0.22), (bar * 4 + i * (4 / 6)) * beat + rng.uniform(-0.006, 0.006))
    rhythms = [(2, 2), (3, 1), (1, 1, 2), (4,), (1.5, 0.5, 2)]
    a = motif(keys, [chords[0], chords[0], chords[1], chords[1]], 4, 4, rhythms, midi(hz('C5')), midi(hz('F4')), midi(hz('G5')))
    b = motif(keys, [chords[2], chords[2], chords[3], chords[3]], 4, 4, rhythms, midi(hz('A5')), midi(hz('F4')), midi(hz('C6')))
    tune = shift(a, 16) + shift(b, 32) + shift(vary(a, keys), 48) + shift(vary(b, keys, 0.25), 64) + shift(a, 80)
    play(track, tune, flute, beat, 0.26, hold=1.0, human=0.02)
    return finish(reverb(track, 2.8, 0.34, 4200), 8.0)


def autumn():
    """A dorian, wistful: a piano alone, a falling tune over slow chords, as leaves come down."""
    bpm = 66
    beat = 60 / bpm
    chords = [('A2', 'E3', 'C4'), ('F2', 'C3', 'A3'), ('C3', 'G3', 'E4'), ('G2', 'D3', 'B3'),
              ('D3', 'A3', 'F4'), ('A2', 'E3', 'C4'), ('F2', 'C3', 'A3'), ('E2', 'B2', 'G#3')]
    bars = 24
    track = np.zeros(int((bars * 4 * beat + 9) * RATE))
    keys = scale('A4', 'dorian')
    for bar in range(bars):
        c = chord_tones(chords[bar % len(chords)])
        put(track, piano(freq(c[0] - 12), 5.0, 0.4), bar * 4 * beat)
        for i, (beat_at, m) in enumerate(((1.0, c[1]), (1.5, c[2]), (2.5, c[1]), (3.0, c[2] + 12 if bar % 2 else c[2]))):
            put(track, piano(freq(m), 3.0, 0.22), (bar * 4 + beat_at) * beat + rng.uniform(-0.01, 0.01))
    rhythms = [(1, 1, 2), (2, 1, 1), (1.5, 0.5, 2), (3, 1), (1, 1, 1, 1)]
    a = motif(keys, chords[:4], 4, 4, rhythms, midi(hz('E5')), midi(hz('A4')), midi(hz('A5')))
    b = motif(keys, chords[4:], 4, 4, rhythms, midi(hz('F5')), midi(hz('E4')), midi(hz('C6')))
    # The tune falls: each phrase a little lower than the last.
    tune = shift(a, 16) + shift(b, 32) + shift([(t, l, m - 2 if i > len(a) / 2 else m) for i, (t, l, m) in enumerate(vary(a, keys))], 48) + shift(vary(b, keys), 64)
    play(track, tune, piano, beat, 0.42, hold=1.0, human=0.02)
    return finish(reverb(track, 2.4, 0.3), 8.0)


def winter():
    """E minor, still and sparse: a music box over a soft pad, with long silences, like snow falling at night."""
    bpm = 58
    beat = 60 / bpm
    chords = [('E3', 'B3', 'G4'), ('C3', 'G3', 'E4'), ('G3', 'D4', 'B4'), ('D3', 'A3', 'F#4'),
              ('A2', 'E3', 'C4'), ('E3', 'B3', 'G4'), ('C3', 'G3', 'E4'), ('B2', 'F#3', 'D#4')]
    bars = 24
    track = np.zeros(int((bars * 4 * beat + 10) * RATE))
    keys = scale('E5', 'minor')
    for bar in range(0, bars, 2):
        c = chords[(bar // 2) % len(chords)]
        put(track, pad([hz(x) for x in c], 8 * beat + 2.0, 0.6, 1200), bar * 4 * beat)
    rhythms = [(2, 2), (1, 1, 2), (3, 1), (4,), (2, 1, 1)]
    a = motif(keys, [chords[0], chords[0], chords[1], chords[1]], 4, 4, rhythms, midi(hz('B5')), midi(hz('E5')), midi(hz('E6')))
    b = motif(keys, [chords[2], chords[2], chords[3], chords[3]], 4, 4, rhythms, midi(hz('D6')), midi(hz('E5')), midi(hz('G6')))
    c = motif(keys, [chords[4], chords[4], chords[5], chords[5]], 4, 4, rhythms, midi(hz('C6')), midi(hz('E5')), midi(hz('E6')))
    tune = shift(a, 8) + shift(b, 24) + shift(vary(a, keys), 40) + shift(c, 56) + shift(vary(a, keys, 0.2), 72)
    play(track, tune, celesta, beat, 0.34, hold=1.0, human=0.015)
    # An answer an octave below, here and there.
    play(track, [(t + 0.5, l, m - 12) for t, l, m in tune if rng.random() < 0.18], celesta, beat, 0.18)
    return finish(reverb(track, 3.4, 0.42, 4500), 9.0)


for name, piece in (('spring', spring), ('summer', summer), ('autumn', autumn), ('winter', winter)):
    save('music/' + name, piece(), peak=0.7)
