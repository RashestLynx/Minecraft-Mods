"""The buttons of Xbox, PlayStation and Switch controllers as pixel pictures: one row for each kind, 13x13 each, in the order of Pad.A, Pad.B, ..."""
import os
from PIL import Image
N = 13
OUT = os.path.join(os.path.dirname(__file__), '../java/src/controller/resources/assets/living_seasons_controller/textures/gui/buttons.png')
RGB = lambda h: (h >> 16 & 255, h >> 8 & 255, h & 255, 255)
LETTER = {
    'A': ['.###.', '#...#', '#...#', '#####', '#...#', '#...#', '#...#'], 'B': ['####.', '#...#', '#...#', '####.', '#...#', '#...#', '####.'],
    'X': ['#...#', '#...#', '.#.#.', '..#..', '.#.#.', '#...#', '#...#'], 'Y': ['#...#', '#...#', '.#.#.', '..#..', '..#..', '..#..', '..#..'],
    'cross': ['#.....#', '.#...#.', '..#.#..', '...#...', '..#.#..', '.#...#.', '#.....#'], 'circle': ['..###..', '.#...#.', '#.....#', '#.....#', '#.....#', '.#...#.', '..###..'],
    'square': ['#######', '#.....#', '#.....#', '#.....#', '#.....#', '#.....#', '#######'], 'triangle': ['...#...', '...#...', '..#.#..', '..#.#..', '.#...#.', '.#...#.', '#######'],
    'menu': ['#######', '.......', '#######', '.......', '#######'], 'view': ['#####..', '#...#..', '#.#####', '#.#...#', '###...#', '..#...#', '..#####'],
    'create': ['#..#..#', '#..#..#', '.#.#.#.', '.......', '...#...'], 'minus': ['#######'], 'plus': ['...#...', '...#...', '...#...', '#######', '...#...', '...#...', '...#...']}
sheet = Image.new('RGBA', (N * 12, N * 3))


def disc(im, fill, rim, r=6.4):
    for y in range(N):
        for x in range(N):
            d = ((x - 6) ** 2 + (y - 6) ** 2) ** .5
            if d < r: im.putpixel((x, y), RGB(rim if d > r - 1.1 else fill))


def mark(im, name, color):
    p = LETTER[name]; ox, oy = (N - len(p[0])) // 2, (N - len(p)) // 2
    for y, row in enumerate(p):
        for x, c in enumerate(row):
            if c == '#': im.putpixel((ox + x, oy + y), RGB(color))


def put(kind, at, im): sheet.paste(im, (at * N, kind * N))


FACE = [[('A', 0x5DB83A, 0x2F6A1C, 0xFFFFFF), ('B', 0xD8402F, 0x7E1D12, 0xFFFFFF), ('X', 0x2F7FDB, 0x17457E, 0xFFFFFF), ('Y', 0xE8B21E, 0x8A6508, 0xFFFFFF)],
        [('cross', 0x23262E, 0x5A6070, 0x86AEF8), ('circle', 0x23262E, 0x5A6070, 0xF86A6A), ('square', 0x23262E, 0x5A6070, 0xF08CD0), ('triangle', 0x23262E, 0x5A6070, 0x48DCAC)],
        [('A', 0xE4E4E4, 0x6E6E6E, 0x202020), ('B', 0xE4E4E4, 0x6E6E6E, 0x202020), ('Y', 0xE4E4E4, 0x6E6E6E, 0x202020), ('X', 0xE4E4E4, 0x6E6E6E, 0x202020)]]
SMALL = [('view', 'menu'), ('create', 'menu'), ('minus', 'plus')]
for k in range(3):
    for i, (n, fill, rim, ink) in enumerate(FACE[k]):
        im = Image.new('RGBA', (N, N)); disc(im, fill, rim); mark(im, n, ink); put(k, i, im)
    for i, n in enumerate(SMALL[k]):
        im = Image.new('RGBA', (N, N)); disc(im, 0x33373F, 0x7A808C); mark(im, n, 0xFFFFFF); put(k, 4 + i, im)
    # The D-pad, with the way that is meant lit: up, right, down, left.
    for i, (dx, dy) in enumerate(((0, -1), (1, 0), (0, 1), (-1, 0))):
        im = Image.new('RGBA', (N, N))
        for y in range(N):
            for x in range(N):
                a, b = x - 6, y - 6
                if min(abs(a), abs(b)) < 3 and max(abs(a), abs(b)) < 7:
                    edge = max(abs(a), abs(b)) == 6 or min(abs(a), abs(b)) == 2
                    lit = a * dx + b * dy > 2
                    im.putpixel((x, y), RGB(0x101216 if edge else 0xFFFFFF if lit else 0x565C68))
        put(k, 6 + i, im)
sheet.save(OUT)
