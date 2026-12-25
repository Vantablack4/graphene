"""Swaps the old plum pixels of the interface's pictures for the stone-and-gold ones. Exact colours only: size,
transparency and every other pixel stay. Safe to repeat.

    python scripts/recolour_textures.py <png> ...             the colours of the table
    python scripts/recolour_textures.py --grey <png> ...      every colour to the grey of the same lightness

Needs Pillow. The new values are those of graphene-ui's theme/vantablack.css.
"""
import sys
from PIL import Image

TABLE = """
120c10 050505  171014 0c0c0c  1a1216 121212  1d1419 101010  22171d 1b1b1b  231920 1b1b1b  24191f 1d1d1d  261a21 161616
2a1d24 222222  2f222a 272727  32232b 282828  33252d 292929  352730 2b2b2b  392a32 2f2e2d  40303a 343434  40323a 343434
45343d 3b3a39  4a3741 383532  4d3b45 414141  58464f 4f4e4c  5b4953 505050  6e5c66 666666  7a6872 7f7f7f  897780 8c8882
8d7a84 8c8882  978a90 98938b  fbf9de f4f0e7  f3eed5 f4f0e7  ebe3cb e8e2d4  dcd1bc d0cbc1  cfc4ae c9c3b7  b8ac9e b0aaa0
aba092 a8a39a  bdb39c bab4a8  978d7c 918c83  be9a6e b3a88f  e1be7b dcad57  ebcd92 f2d488  f9e8b8 fff1c4  fdf2cc fff1c4
f0d9a6 f8dd92  c9a463 b67d2c  c59c58 c8943c  a87f42 a27433  8a6a36 8a5a1f  1e1418 1a1206  ff8a8a f39391  d04a4b c4504e
c93636 a83a38  ad1d1d 8c2624  7b1515 5e1b1a  21161d 1c1c1c  1a1117 141414  120b10 080808  5c4954 4f4e4c  5a4652 3d3936
e9c988 f2d488
""".split()
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
SWAP = {rgb(a): rgb(b) for a, b in zip(TABLE[::2], TABLE[1::2])}


def grey(c):
    return (round(0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]),) * 3


def recolour(path, to_grey=False, also=None):
    picture = Image.open(path)
    pixels = picture.convert('RGBA')
    swap = {**SWAP, **(also or {})}
    raw = pixels.tobytes()
    before = [tuple(raw[i:i + 4]) for i in range(0, len(raw), 4)]
    after = [(grey(p[:3]) if to_grey else swap.get(p[:3], p[:3])) + p[3:] if p[3] else p for p in before]
    if after == before:
        return False
    pixels = Image.frombytes('RGBA', pixels.size, bytes(v for p in after for v in p))
    if picture.mode == 'RGB':
        pixels = pixels.convert('RGB')
    pixels.save(path, optimize=True)
    return True


if __name__ == '__main__':
    files = [f for f in sys.argv[1:] if f != '--grey']
    for file in files:
        print('recoloured' if recolour(file, '--grey' in sys.argv) else 'unchanged ', file)
