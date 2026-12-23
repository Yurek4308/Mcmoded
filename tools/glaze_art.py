"""Glaze: a thin skin of clear ice over whatever is below. The same picture at every size, so that 16x, 32x and 64x look alike.

The block turns each way at random and comes in three pictures, so nothing on it runs over its edge, and nothing gathers in one place
that would show block after block: fine grain, short frozen ridges at every angle, glints and a bubble or two, scattered all over."""
import math
import random

import numpy as np

VARIANTS = 3


def glaze_picture(size, variant):
    """An RGBA picture, size x size, as a numpy array."""
    s = size / 16.0
    rng = random.Random(40 + variant)
    y, x = np.mgrid[0:size, 0:size].astype(float)
    u, v = (x + 0.5) / s, (y + 0.5) / s   # in sixteenths of a block
    colour = np.zeros((size, size, 3))
    colour[:] = (212, 234, 250)
    alpha = np.full((size, size), 40.0)
    # The ice is a little thicker here and there, in fine grain all over, never in one patch that would show block by block.
    grain = np.random.default_rng(variant).random((16, 16))
    alpha += 14 * (np.kron(grain, np.ones((size // 16, size // 16))) - 0.5)
    # Short ridges where the water froze as it ran, at all angles, scattered over the whole block.
    for _ in range(5 + variant):
        cx, cy = rng.uniform(2.5, 13.5), rng.uniform(2.5, 13.5)
        a, half = rng.uniform(0, math.pi), rng.uniform(0.9, 1.9)
        ax, ay, bx, by = cx - half * math.cos(a), cy - half * math.sin(a), cx + half * math.cos(a), cy + half * math.sin(a)
        seg = np.array((bx - ax, by - ay)); length = max(1e-6, float(np.hypot(*seg)))
        t = np.clip(((u - ax) * seg[0] + (v - ay) * seg[1]) / length ** 2, 0, 1)
        d = np.hypot(u - (ax + t * seg[0]), v - (ay + t * seg[1]))
        line = d < max(0.5, 0.8 / s)
        alpha[line] = np.maximum(alpha[line], 78)
        colour[line] = (236, 248, 255)
    # Glints where the light catches it, and here and there a bubble of air.
    for _ in range(2 if s < 2 else 4):
        gx, gy = rng.uniform(1.5, 14.5), rng.uniform(1.5, 14.5)
        spark = np.hypot(u - gx, v - gy) < max(0.36, 0.5 / s)
        colour[spark] = (255, 255, 255); alpha[spark] = 200
    for _ in range(1 + variant):
        bx, by, r = rng.uniform(3, 13), rng.uniform(3, 13), rng.uniform(0.45, 0.8)
        d = np.hypot(u - bx, v - by)
        if s >= 2:
            ring = (d < r) & (d > r - 1.0 / s)
            colour[ring] = (236, 248, 255); alpha[ring] = np.maximum(alpha[ring], 96)
    out = np.zeros((size, size, 4), np.uint8)
    out[..., :3] = np.clip(colour, 0, 255)
    out[..., 3] = np.clip(alpha, 0, 255)
    return out
