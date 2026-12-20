"""Shared by the scripts that draw the 32x and 64x versions of the textures. Run everything from the root of the project."""
import os

import numpy as np
from PIL import Image

BASE = 'src/main/resources/assets/livingseasons/textures/'
PACKS = {2: 'src/main/resources/resourcepacks/hd32/assets/livingseasons/textures/',
         4: 'src/main/resources/resourcepacks/hd64/assets/livingseasons/textures/'}


def read(name):
    """The normal texture as an array of height x width x 4 bytes, for example read('item/flask')."""
    return np.array(Image.open(BASE + name + '.png').convert('RGBA'))


def names(folder):
    return sorted(folder + '/' + f[:-4] for f in os.listdir(BASE + folder) if f.endswith('.png'))


def scale2x(a):
    """Doubles pixel art and rounds its corners without mixing colours."""
    p = np.pad(a, ((1, 1), (1, 1), (0, 0)), mode='edge')
    up, down, left, right, mid = p[:-2, 1:-1], p[2:, 1:-1], p[1:-1, :-2], p[1:-1, 2:], a
    same = lambda x, y: np.all(x == y, axis=2)
    out = np.repeat(np.repeat(a, 2, 0), 2, 1)
    for oy, ox, v, h, v2, h2 in ((0, 0, up, left, down, right), (0, 1, up, right, down, left), (1, 0, down, left, up, right), (1, 1, down, right, up, left)):
        take = same(v, h) & ~same(v, v2) & ~same(h, h2)
        out[oy::2, ox::2] = np.where(take[..., None], v, mid)
    return out


def shrink(big, soft=False):
    """Half the size. Colours are weighted with alpha; without soft the edges stay hard, as cutout textures need them."""
    x = big.astype(np.float32)
    a = x[..., 3:4] / 255.0
    x[..., :3] *= a
    h, w = x.shape[0] // 2, x.shape[1] // 2
    x = x.reshape(h, 2, w, 2, 4).mean(axis=(1, 3))
    alpha = x[..., 3:4] / 255.0
    rgb = np.where(alpha > 0, x[..., :3] / np.maximum(alpha, 1e-6), 0)
    out_a = x[..., 3:4] if soft else np.where(x[..., 3:4] >= 127, 255, 0)
    return np.clip(np.round(np.concatenate([rgb, out_a], axis=2)), 0, 255).astype(np.uint8)


def save(name, big, middle=None, soft=False):
    """Writes the 64x picture, and the 32x one, which is made from it unless it is given."""
    h, w = read(name).shape[:2]
    big = np.asarray(big, dtype=np.uint8)
    assert big.shape == (h * 4, w * 4, 4), f'{name}: expected {(h * 4, w * 4, 4)}, found {big.shape}'
    middle = shrink(big, soft) if middle is None else np.asarray(middle, dtype=np.uint8)
    assert middle.shape == (h * 2, w * 2, 4), f'{name}: expected {(h * 2, w * 2, 4)}, found {middle.shape}'
    for scale, picture in ((4, big), (2, middle)):
        path = PACKS[scale] + name + '.png'
        os.makedirs(os.path.dirname(path), exist_ok=True)
        Image.fromarray(picture, 'RGBA').save(path)


def sheet(wanted, path, cell=192, columns=3, back=(112, 130, 108)):
    """Puts the 16x, 32x and 64x versions side by side, all equally large, to compare them by eye."""
    rows = -(-len(wanted) // columns)
    out = Image.new('RGB', (columns * (cell * 3 + 16), rows * (cell + 8)), back)
    for i, name in enumerate(wanted):
        for k, folder in enumerate((BASE, PACKS[2], PACKS[4])):
            if not os.path.exists(folder + name + '.png'):
                continue
            im = Image.open(folder + name + '.png').convert('RGBA')
            f = cell / max(im.size)
            im = im.resize((max(1, round(im.width * f)), max(1, round(im.height * f))), Image.NEAREST)
            out.paste(im, (i % columns * (cell * 3 + 16) + k * cell, i // columns * (cell + 8)), im)
    out.save(path)
