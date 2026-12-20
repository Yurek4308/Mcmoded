"""A 32x and 64x version of every texture, with round corners instead of steps. The other hd_ scripts draw better ones over these."""
from hd_common import names, read, save, scale2x

FOLDERS = ('item', 'block', 'entity', 'particle', 'gui', 'mob_effect')
if __name__ == '__main__':
    for folder in FOLDERS:
        for name in names(folder):
            middle = scale2x(read(name))
            save(name, scale2x(middle), middle)
