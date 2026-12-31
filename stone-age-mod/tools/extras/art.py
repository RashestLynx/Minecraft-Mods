"""Pictures of the hand weapons, launchers, bombs and bags. Every one is drawn after the real thing, pixel by pixel, with the
five shades a Minecraft picture has: outline, dark, middle, light, shine. python art.py sheet.png shows them all."""
import math, sys
from PIL import Image, ImageDraw, ImageFont

PAL = dict(
    steel=((38, 42, 50), (92, 100, 112), (142, 150, 162), (190, 197, 206), (238, 241, 245)),
    iron=((26, 28, 34), (62, 66, 76), (88, 94, 106), (118, 125, 138), (160, 167, 178)),
    black=((12, 12, 16), (32, 33, 39), (48, 50, 58), (70, 73, 83), (106, 110, 122)),
    wood=((48, 29, 14), (88, 55, 28), (120, 77, 40), (148, 99, 55), (178, 127, 76)),
    ash=((74, 50, 24), (138, 101, 58), (172, 131, 80), (199, 160, 105), (222, 188, 134)),
    leather=((40, 23, 12), (78, 46, 25), (108, 65, 36), (137, 87, 50), (168, 113, 70)),
    gold=((74, 48, 12), (142, 98, 28), (190, 142, 44), (226, 184, 76), (250, 224, 138)),
    red=((66, 12, 12), (132, 26, 24), (178, 40, 34), (212, 66, 54), (240, 118, 100)),
    orange=((86, 34, 6), (176, 78, 14), (222, 108, 24), (244, 142, 48), (255, 188, 104)),
    olive=((30, 34, 18), (62, 70, 38), (84, 94, 52), (108, 119, 70), (138, 149, 96)),
    green=((14, 38, 18), (34, 78, 40), (50, 104, 56), (72, 134, 76), (112, 170, 110)),
    blue=((16, 28, 58), (36, 62, 118), (52, 88, 156), (78, 120, 190), (128, 166, 222)),
    tan=((66, 52, 30), (128, 106, 68), (160, 135, 90), (188, 164, 116), (212, 192, 148)),
    white=((92, 96, 104), (168, 172, 180), (204, 208, 214), (230, 233, 236), (252, 252, 252)),
    glass=((26, 62, 34), (58, 118, 64), (86, 154, 86), (126, 190, 116), (196, 232, 178)),
    slime=((34, 78, 26), (74, 142, 56), (104, 182, 76), (142, 212, 108), (196, 240, 164)),
    fire=((150, 44, 6), (226, 92, 14), (250, 150, 30), (255, 206, 72), (255, 244, 176)),
    cord=((60, 58, 56), (110, 106, 100), (150, 145, 136), (192, 187, 176), (226, 222, 212)),
    lamp=((86, 6, 6), (176, 16, 14), (232, 34, 28), (255, 84, 66), (255, 186, 170)),
    yellow=((84, 62, 6), (176, 134, 16), (222, 178, 30), (246, 208, 62), (255, 236, 138)))


class Pic:
    """What is drawn later covers what was there. `edge` closes it with a dark line in the colour of what it goes around."""

    def __init__(self, n):
        self.n, self.p = n, {}

    def dot(self, pal, tone, x, y):
        x, y = int(x), int(y)
        if 0 <= x < self.n and 0 <= y < self.n:
            self.p[x, y] = (pal, max(0, min(4, tone)))

    def rect(self, pal, tone, x, y, w, h):
        for i in range(w):
            for j in range(h):
                self.dot(pal, tone, x + i, y + j)

    def poly(self, pal, tone, *a):
        t = Image.new('1', (self.n, self.n))
        ImageDraw.Draw(t).polygon([(a[i], a[i + 1]) for i in range(0, len(a), 2)], fill=1, outline=1)
        q = t.load()
        for x in range(self.n):
            for y in range(self.n):
                if q[x, y]:
                    self.dot(pal, tone, x, y)

    def lit(self, pal, *a):
        """The same, lit from above."""
        t = Image.new('1', (self.n, self.n))
        ImageDraw.Draw(t).polygon([(a[i], a[i + 1]) for i in range(0, len(a), 2)], fill=1, outline=1)
        q = t.load()
        for x in range(self.n):
            on = [y for y in range(self.n) if q[x, y]]
            for y in on:
                self.dot(pal, 3 if y == on[0] else 1 if y == on[-1] and len(on) > 2 else 2, x, y)

    def tube(self, pal, x, y, w, h):
        """A round thing that lies: brightest a little below its top."""
        for j in range(h):
            f = (j + .5) / h
            t = 3 if f < .2 else 4 if f < .36 else 3 if f < .5 else 2 if f < .78 else 1
            self.rect(pal, t if h > 2 else 3 - j, x, y + j, w, 1)

    def can(self, pal, x, y, w, h):
        """A round thing that stands."""
        for i in range(w):
            f = (i + .5) / w
            t = 2 if f < .14 else 3 if f < .26 else 4 if f < .38 else 3 if f < .55 else 2 if f < .8 else 1
            self.rect(pal, t, x + i, y, 1, h)

    def ball(self, pal, cx, cy, rx, ry):
        for x in range(self.n):
            for y in range(self.n):
                u, v = (x + .5 - cx) / rx, (y + .5 - cy) / ry
                d = u * u + v * v
                if d <= 1:
                    s = math.hypot(u + .38, v + .42)
                    self.dot(pal, 4 if s < .28 else 3 if s < .68 else 2 if s < 1.08 else 1, x, y)

    def slant(self, f):
        """f(s, k) says what is there: s runs from the bottom left to the top right, k across, below the middle is more."""
        for x in range(self.n):
            for y in range(self.n):
                q = f(x + self.n - 1 - y, x - (self.n - 1 - y))
                if q:
                    self.dot(*q, x, y)

    def edge(self):
        for (x, y), (pal, _) in list(self.p.items()):
            for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                q = (x + a, y + b)
                if q not in self.p and 0 <= q[0] < self.n and 0 <= q[1] < self.n:
                    self.p[q] = (pal, 0)
        return self

    def image(self):
        im = Image.new('RGBA', (self.n, self.n))
        for q, (pal, t) in self.p.items():
            im.putpixel(q, PAL[pal][t] + (255,))
        return im


def slant(f, n=32):
    p = Pic(n)
    p.slant(f)
    return p.edge()


def round_(k, w):
    """The shade of a round handle, lit from the upper left."""
    return 3 if k <= -w * .45 else 2 if k <= w * .4 else 1


# ------------------------------------------------------------------ held diagonally, like a sword

def combat_knife(s, k):
    """A Marine's fighting knife: rings of leather for a handle, black fittings, a clipped point and a groove."""
    if 5 <= s <= 8 and abs(k) <= 4: return 'black', round_(k, 4)
    if 9 <= s <= 23 and abs(k) <= 3: return 'leather', max(0, round_(k, 3) - (1 if (s // 2) % 2 else 0) + (1 if k == -3 else 0))
    if 24 <= s <= 26 and -7 <= k <= 7: return 'black', 4 if s == 26 else 2
    if 27 <= s <= 57:
        up, low = -4 + max(0, s - 43) * .42, 4 - max(0, s - 49) ** 2 * .055
        if not up <= k <= low: return None
        if k > low - 1.6: return 'steel', 4
        if k < up + 1.2: return 'steel', 1 if s < 43 else 3
        if s < 44 and k in (-2, -1): return 'steel', 1
        return 'steel', 2 if k < 0 else 3


def machete(s, k):
    """Wide towards the end, where the weight is."""
    s -= 1 if s < 30 else 0
    if 2 <= s <= 18:
        low = 4 if s < 5 else 3
        if -3 <= k <= low: return ('steel', 4) if k == 0 and s in (6, 14) else ('wood', round_(k, 3) + (s % 7 == 0))
    if 19 <= s <= 57:
        up = -3 - (s - 19) * .035 + max(0, s - 51) * .6
        low = 3 + 4.2 * (max(0, s - 21) / 27) ** 1.5 if s <= 48 else 7.2 - ((s - 48) / 9.5) ** 2.2 * 7
        if up <= k <= low:
            if k > low - 1.7: return 'steel', 4
            if k < up + 1.3: return 'steel', 1
            return 'steel', 2 if (s * 2 + k * 5) % 23 < 4 or k > low - 3 else 3


def katana(s, k):
    """Curved, with the wavy line of the hardened edge, a round guard and a handle wrapped in silk."""
    c = 2.2 - 4.6 * ((s - 34) / 30) ** 2 if s > 20 else 1.2 - (20 - s) * .12
    q = k - c
    if 0 <= s <= 18 and abs(q) <= 2.6:
        if s <= 1: return 'gold', 2
        if s % 5 in (0, 1) and abs(q) <= 1.6: return 'cord', 4 if q < 0 else 3
        return 'blue', 3 if q < -1 else 1 if q < 1 else 0
    if 19 <= s <= 20 and abs(q) <= 6.5: return 'gold', 3 if q < 0 else 1
    if 21 <= s <= 22 and abs(q) <= 2.4: return 'gold', 4 if q < 0 else 2
    if 23 <= s <= 62:
        up = -1.9 + max(0, s - 57) * .75
        if up <= q <= 2.1:
            wave = .5 + .55 * math.sin(s * 1.05)
            return 'steel', 4 if q > wave else 1 if q < up + 1 else 2


def battle_axe(s, k):
    """Two half moons on a long shaft with a spike, leather where the hands go."""
    a = abs(k)
    if a >= 3 and 38 - 13 <= s <= 38 + 13:
        d = s - 37
        rim = 15.4 - (d / 12) ** 2 * 4.6
        high = 3.2 + 9 * (max(0, a - 3) / 12) ** 1.55
        if a <= rim and abs(d) <= high:
            if a > rim - 1.8: return 'steel', 4
            if a > rim - 3.4: return 'steel', 3
            return 'iron', 3 if k < 0 and d > 0 else 2 if d > -3 else 1
    if 32 <= s <= 42 and a <= 3: return 'iron', 4 if k <= -2 else 2 if k < 2 else 1
    if 43 <= s <= 52 and a <= (52 - s) * .33: return 'steel', 3 if k <= 0 else 1
    if 1 <= s <= 31 and a <= 2:
        if s <= 2: return 'iron', 2
        if s <= 17: return 'leather', max(1, round_(k, 2) + (1 if (s + k) % 6 < 2 else 0))
        return 'wood', round_(k, 2)


def war_hammer(s, k):
    """What a knight carried: a square hammer on one side, a beak on the other, and a spike on top."""
    c = 40
    if 3 <= k <= 14:
        h = 4 if k >= 10 else 2.6
        if abs(s - c) <= h: return 'steel', 4 if k >= 13 else 1 if k == 10 or s < c - h + 1.2 else 3 if s > c else 2
    if -16 <= k <= -3:
        t = (-k - 3) / 13
        mid = c + .5 - t * t * 5
        if abs(s - mid) <= 3.4 * (1 - t) + .9: return 'steel', 3 if s > mid else 1
    if abs(s - c) <= 5 and abs(k) <= 3: return 'iron', 4 if k <= -2 else 3 if k < 1 else 1
    if 46 <= s <= 58 and abs(k) <= (58 - s) * .27: return 'steel', 4 if k < 0 else 2
    if 1 <= s <= 34:
        if abs(k) <= 2:
            if s <= 2: return 'iron', 3
            if s >= 25: return 'iron', 3 if k in (-2,) else 2 if s % 4 else 4
            if s <= 14: return 'leather', max(1, round_(k, 2) + (1 if (s - k) % 6 < 2 else 0))
            return 'wood', round_(k, 2)
        if abs(k) <= 5 and s in (15, 16): return 'iron', 2


NAILS = [(35, 1), (32, -1), (41, 1), (39, -1), (47, 1), (46, -1)]


def spiked_bat(s, k):
    """A baseball bat with a knob and tape, and long nails through its thick end."""
    s += 0 if s > 20 else -1
    w = 3.2 if s <= 2 else 1.7 if s < 20 else 1.7 + 4.3 * min(1, (s - 20) / 22) ** 1.1
    if s > 48: w = 6 * math.sqrt(max(0, 1 - ((s - 48) / 7) ** 2))
    if 0 <= s <= 55 and abs(k) <= w:
        for a, side in NAILS:
            if abs(s - a) <= 1 and (0 < k * side <= 2): return 'iron', 1
        if 3 <= s <= 15: return 'black', 3 if (s + k) % 4 == 0 else round_(k, 2)
        t = 4 if -w * .75 < k < -w * .35 else round_(k, w)
        return 'ash', max(1, t - (1 if (k * 3 + s // 7) % 11 == 0 and t < 4 else 0))
    for a, side in NAILS:
        d = k * side - w
        if 0 < d <= 5 and abs(s - a) <= (1 if d < 2 else .9 if d < 5 else .4): return 'steel', 4 if d > 2 else 3


def throwing_knife(s, k):
    """One piece of steel, sharp on both sides, with holes to make it fly straight."""
    if 8 <= s <= 28 and abs(k) <= 2.6 + (1 if s < 11 else 0):
        if s in (12, 13, 18, 19, 24, 25) and abs(k) <= 1: return 'black', 0
        return 'iron', round_(k, 3) + (1 if k < 0 else 0)
    if 29 <= s <= 30 and abs(k) <= 5: return 'iron', 4 if k < 0 else 2
    if 31 <= s <= 56:
        w = 3.2 + 1.5 * math.sin(min(1, (s - 31) / 15) * math.pi / 2) if s < 43 else 4.7 * max(0, 1 - ((s - 43) / 13.5) ** 1.5)
        if abs(k) <= w: return 'steel', 4 if k > w - 1.6 else 4 if k == 0 else 3 if k < 0 else 2


def bow(pull=0):
    """A compound bow: a stiff grip, short limbs, and wheels at both ends that the cables run over."""
    p = Pic(32)
    tip = [(4, 28 + 0), (27, 3)]
    limb = {0: 0, 1: 1, 2: 2, 3: 3}[pull]
    a, b = (3 + limb, 27), (4, 28 - 0)
    lo, hi = (4 + limb, 27), (27, 4 + limb)
    # limbs, then the grip in the middle
    def line(pal, tone, x0, y0, x1, y1, wide=0):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)
            p.dot(pal, tone, x, y)
            for w in range(1, wide + 1):
                p.dot(pal, max(1, tone - w), x + (1 if abs(y1 - y0) >= abs(x1 - x0) else 0) * w, y + (1 if abs(x1 - x0) > abs(y1 - y0) else 0) * w)
    back = {0: None, 1: (19, 19), 2: (21, 21), 3: (24, 24)}[pull]
    if back:
        line('cord', 3, *lo, *back); line('cord', 3, *back, *hi)
        line('cord', 1, lo[0] + 1, lo[1] - 3, hi[0] - 3, hi[1] + 1)
    else:
        line('cord', 3, *lo, *hi)
        line('cord', 1, lo[0] - 0, lo[1] - 3, hi[0] - 3, hi[1])
    line('black', 3, 5, 17, 2 + limb, 25, 2); line('black', 3, 17, 5, 25, 2 + limb, 2)
    line('red', 3, 5, 17, 4 + limb // 2, 20, 2); line('red', 3, 17, 5, 20, 4 + limb // 2, 2)
    line('iron', 4, 5, 16, 8, 10, 2); line('iron', 4, 10, 8, 16, 5, 2)
    p.poly('black', 2, 8, 10, 10, 8, 13, 11, 11, 13); p.poly('black', 3, 8, 10, 10, 8, 11, 9, 9, 11)
    p.dot('lamp', 3, 13, 7); p.dot('lamp', 3, 12, 6)
    for x, y in (lo, hi):
        p.ball('iron', x + .5, y + .5, 2.5, 2.5); p.dot('black', 0, x, y)
    if back:
        line('ash', 3, 3, 3, back[0] - 1, back[1] - 1); line('white', 2, back[0] - 3, back[1] - 2, back[0] - 1, back[1]); line('red', 3, back[0] - 2, back[1] - 3, back[0], back[1] - 1)
        p.poly('steel', 4, 1, 1, 3, 1, 1, 3); p.dot('steel', 2, 3, 3)
    return p.edge()


# ------------------------------------------------------------------ held level, like a gun: 64 wide, the barrel to the right

def rocket_launcher(loaded=True):
    """The one with the wooden sleeve, the flared end and the pointed rocket in front."""
    p = Pic(64)
    p.lit('iron', 1, 23, 7, 26, 7, 32, 1, 35)
    p.tube('iron', 7, 26, 39, 7)
    p.tube('iron', 7, 25, 2, 9); p.tube('wood', 14, 25, 15, 9)
    for x in range(16, 28, 3): p.rect('wood', 1, x, 26, 1, 7)
    p.tube('black', 29, 25, 2, 9); p.tube('black', 13, 25, 1, 9); p.tube('iron', 44, 25, 3, 9)
    if loaded:
        p.tube('olive', 47, 28, 2, 3)
        p.poly('olive', 2, 49, 27, 52, 23, 54, 23, 62, 28, 62, 30, 54, 35, 52, 35, 49, 32)
        for x in range(50, 63):
            on = [y for y in range(64) if p.p.get((x, y), ('',))[0] == 'olive']
            for y in on:
                f = (y - on[0] + .5) / len(on)
                p.dot('olive', 3 if f < .2 else 4 if f < .4 else 3 if f < .5 else 2 if f < .78 else 1, x, y)
        p.rect('yellow', 3, 53, 24, 1, 6); p.rect('yellow', 1, 53, 30, 1, 5); p.tube('iron', 60, 28, 3, 3)
    # the grip with the trigger, the second one, and the sight
    p.lit('wood', 30, 34, 35, 34, 33, 43, 28, 43); p.poly('iron', 2, 29, 33, 38, 33, 38, 35, 29, 35)
    p.rect('black', 2, 37, 35, 1, 4); p.rect('black', 2, 34, 39, 4, 1); p.dot('black', 4, 36, 36)
    p.lit('wood', 20, 35, 24, 35, 23, 42, 19, 42)
    p.rect('black', 2, 34, 23, 6, 2); p.rect('black', 3, 33, 18, 7, 5); p.rect('black', 4, 33, 18, 7, 1); p.rect('blue', 4, 39, 19, 1, 3)
    p.rect('iron', 3, 42, 21, 1, 4)
    return p.edge()


def grenade_launcher():
    """Breaks open like a shotgun: a fat short barrel, a sight that folds up, and a wooden stock."""
    p = Pic(64)
    p.lit('wood', 2, 27, 14, 25, 22, 25, 22, 30, 16, 32, 4, 39, 2, 38)
    p.rect('black', 2, 1, 28, 2, 11)
    p.lit('wood', 17, 31, 23, 31, 21, 40, 16, 40)
    p.tube('iron', 21, 24, 9, 8); p.rect('iron', 1, 25, 29, 2, 2); p.dot('steel', 4, 25, 26)
    p.rect('iron', 1, 23, 32, 9, 1); p.rect('black', 2, 31, 32, 1, 5); p.rect('black', 2, 24, 36, 7, 1); p.rect('black', 4, 27, 33, 1, 2)
    p.tube('iron', 30, 22, 27, 9); p.tube('black', 55, 21, 3, 11)
    p.lit('wood', 31, 29, 46, 29, 45, 34, 32, 34)
    for x in range(34, 45, 3): p.rect('wood', 1, x, 30, 1, 3)
    p.rect('black', 3, 38, 15, 2, 7); p.rect('black', 4, 38, 15, 1, 7); p.rect('black', 2, 36, 21, 8, 1); p.rect('black', 3, 54, 18, 1, 3)
    p.rect('yellow', 3, 50, 23, 1, 4); p.rect('yellow', 1, 50, 27, 1, 3)
    return p.edge()


def flamethrower():
    """The wand of the big ones that are carried on the back, with its tank hung below it, a hose, and a pilot flame."""
    p = Pic(64)
    p.can('red', 5, 27, 12, 18); p.can('red', 6, 25, 10, 2); p.can('iron', 9, 21, 4, 4); p.rect('red', 1, 5, 44, 12, 1)
    p.can('yellow', 5, 33, 12, 4)
    for x, y in ((10, 33), (11, 34), (10, 35), (11, 36), (12, 35), (9, 36)): p.dot('red', 0, x, y)
    for x, y in ((12, 20), (13, 19), (14, 18), (15, 18), (16, 18), (17, 19), (18, 20), (19, 21), (20, 22)): p.rect('black', 3, x, y, 2, 2)
    p.tube('iron', 19, 23, 12, 7); p.rect('iron', 1, 22, 28, 6, 1); p.dot('lamp', 3, 28, 25)
    p.lit('black', 21, 30, 26, 30, 24, 39, 19, 39); p.rect('black', 2, 29, 30, 1, 4); p.rect('black', 2, 25, 34, 5, 1); p.dot('black', 4, 27, 31)
    p.tube('iron', 31, 24, 22, 4); p.tube('steel', 34, 29, 18, 2)
    p.lit('black', 39, 28, 44, 28, 43, 37, 40, 37)
    for x in range(46, 52, 2): p.rect('black', 1, x, 24, 1, 4)
    p.tube('black', 52, 22, 5, 8)
    p.poly('fire', 1, 57, 24, 60, 22, 60, 25, 63, 26, 60, 28, 57, 28); p.poly('fire', 3, 57, 25, 60, 25, 60, 27, 57, 27)
    return p.edge()


def chainsaw():
    """A motor with a pull cord, a handle over it, a hand guard, and a long bar with teeth all around."""
    p = Pic(64)
    # bar and chain
    p.tube('steel', 27, 28, 32, 6); p.ball('steel', 58.5, 31, 3.6, 3.1)
    p.rect('steel', 2, 30, 31, 26, 1); p.rect('steel', 1, 31, 30, 3, 1); p.rect('steel', 1, 53, 30, 1, 2)
    for x in range(26, 60):
        for y, d in ((27, -1), (34, 1)):
            p.dot('black', 3 if d < 0 else 2, x, y)
            if (x * -d) % 4 == 0: p.dot('iron', 4, x, y + d)
    for x, y in ((60, 28), (61, 29), (62, 30), (62, 31), (61, 32), (60, 33)): p.dot('black', 2, x, y)
    # rear handle
    p.lit('black', 2, 26, 11, 23, 11, 26, 5, 28, 5, 35, 11, 37, 11, 40, 2, 38)
    # motor
    p.lit('orange', 9, 22, 13, 20, 25, 20, 27, 23, 27, 39, 9, 39)
    p.rect('white', 2, 10, 33, 17, 5); p.rect('white', 3, 10, 33, 17, 1); p.rect('white', 1, 10, 38, 17, 1)
    for y in range(23, 30, 2): p.rect('orange', 0, 12, y, 6, 1)
    p.ball('black', 22.5, 28, 3.6, 3.6); p.dot('steel', 4, 22, 27)
    p.rect('black', 2, 12, 35, 7, 1); p.rect('iron', 3, 25, 25, 3, 12); p.rect('iron', 1, 27, 25, 1, 12); p.dot('steel', 4, 26, 28); p.dot('steel', 4, 26, 33)
    # handle over it, and the guard in front of the hand
    p.poly('black', 3, 13, 20, 15, 14, 24, 14, 25, 20, 23, 20, 22, 16, 16, 16, 15, 20)
    p.poly('black', 2, 27, 23, 27, 14, 30, 12, 31, 13, 29, 16, 29, 23)
    return p.edge()


# ------------------------------------------------------------------ bombs

def dynamite():
    p = Pic(32)
    for x in (6, 18): p.can('red', x, 10, 7, 18)
    p.can('red', 12, 11, 7, 18)
    for x, y in ((6, 9), (18, 9), (12, 10)): p.rect('tan', 3, x + 1, y, 5, 1)
    for y in (14, 23): p.rect('tan', 3, 6, y, 19, 2); p.rect('tan', 1, 6, y + 1, 19, 1)
    for x, y in ((15, 9), (15, 8), (16, 7), (17, 6), (18, 5), (19, 5), (20, 4)): p.dot('cord', 3, x, y)
    p.edge()
    for x, y, t in ((21, 3, 3), (22, 2, 4), (21, 2, 4), (22, 4, 2), (23, 3, 2), (20, 2, 2), (22, 1, 1), (24, 1, 2)): p.dot('fire', t, x, y)
    return p


def lever(p, pal='steel', top=5, x=17, down=12):
    """The spoon that flies off, and the ring to pull."""
    p.rect(pal, 3, x - 3, top, 7, 2); p.rect(pal, 4, x - 3, top, 7, 1)
    for i in range(down): p.rect(pal, 3 if i % 2 else 2, x + 4 + min(3, i // 2), top + 1 + i, 2, 1)
    for a, b in ((7, 4), (6, 5), (5, 6), (5, 7), (5, 8), (6, 9), (7, 10), (8, 10), (9, 9), (10, 8), (10, 7), (10, 6), (9, 5), (8, 4)): p.dot('gold', 3 if b < 7 else 2, a, b + top - 4)
    p.rect('steel', 2, 10, top + 2, 4, 1)


def hand_grenade():
    """The pineapple."""
    p = Pic(32)
    p.ball('olive', 15.5, 20, 7.6, 9)
    for (x, y), (pal, t) in list(p.p.items()):
        if (y - 11) % 4 == 3 or x in (11, 15, 19): p.dot(pal, max(0, t - 2), x, y)
    p.can('iron', 13, 7, 6, 5)
    lever(p)
    return p.edge()


def smoke_grenade():
    p = Pic(32)
    p.can('olive', 9, 12, 13, 17); p.can('white', 9, 17, 13, 4); p.can('iron', 13, 8, 5, 4); p.can('olive', 10, 11, 11, 1)
    for x in (11, 14, 17, 20): p.dot('black', 0, x, 13)
    p.rect('olive', 1, 9, 28, 13, 1)
    lever(p, down=11)
    return p.edge()


def flashbang():
    """A steel body full of holes around a white tube."""
    p = Pic(32)
    p.can('iron', 10, 10, 11, 3); p.can('white', 11, 13, 9, 13); p.can('iron', 10, 26, 11, 3); p.can('iron', 13, 7, 5, 3)
    for x in (10, 15, 20): p.rect('iron', 3 if x == 10 else 2, x, 13, 1, 13)
    for y in (17, 21): p.rect('iron', 2, 10, y, 11, 1)
    p.can('blue', 11, 18, 4, 3); p.can('blue', 16, 18, 4, 3)
    lever(p, down=11)
    return p.edge()


def fire_bottle():
    """A bottle with a burning rag in it."""
    p = Pic(32)
    p.can('glass', 13, 10, 6, 5); p.can('glass', 12, 15, 8, 1); p.can('glass', 11, 16, 10, 1); p.can('glass', 10, 17, 12, 12)
    p.can('orange', 10, 20, 12, 9); p.rect('orange', 4, 10, 20, 12, 1); p.rect('glass', 4, 12, 18, 1, 8); p.rect('glass', 1, 10, 28, 12, 1)
    p.can('glass', 12, 9, 8, 1); p.poly('white', 3, 13, 8, 18, 8, 20, 12, 18, 13, 17, 9); p.rect('white', 2, 14, 6, 4, 2); p.rect('white', 1, 19, 12, 2, 3)
    p.edge()
    for t, a in ((1, (12, 6, 13, 2, 15, 3, 16, 0, 18, 3, 20, 2, 19, 6)), (2, (13, 6, 14, 3, 16, 2, 18, 4, 18, 6)), (4, (15, 6, 15, 4, 16, 4, 17, 6))): p.poly('fire', t, *a)
    return p


def sticky_bomb():
    p = Pic(32)
    p.ball('slime', 15.5, 17, 11.6, 11)
    for x, w, h in ((6, 2, 3), (13, 3, 4), (22, 2, 3)): p.rect('slime', 2, x, 25, w, h)
    p.ball('iron', 15.5, 17, 6.6, 6.6); p.ball('black', 15.5, 17, 3.2, 3.2); p.rect('lamp', 3, 14, 16, 3, 2); p.dot('lamp', 4, 14, 16)
    for x, y in ((9, 10), (10, 9), (8, 12), (22, 24)): p.dot('slime', 4, x, y)
    return p.edge()


def nuclear_missile(s, k):
    """Held like a spear, so it is drawn slanted: nose to the top right."""
    a = abs(k)
    if 50 <= s <= 61 and a <= (61.5 - s) * .5: return 'red', 4 if k < -1 else 3 if k < 1 else 1
    if 14 <= s <= 49 and a <= 5.6:
        t = 3 if k <= -4 else 4 if k <= -2 else 3 if k <= 0 else 2 if k <= 3 else 1
        if 42 <= s <= 44: return 'yellow', t
        if 38 <= s <= 39 or 20 <= s <= 21: return 'black', t
        return 'white', t
    if 9 <= s <= 24 and 6 <= a <= min(12, 6 + (25 - s) * .75): return 'red', 3 if k < 0 else 1
    if 10 <= s <= 13 and a <= 4: return 'iron', 2 if k < 0 else 1
    if 1 <= s <= 9 and a <= s * .42: return 'fire', 4 if a < 1.2 and s > 4 else 2 if s > 5 else 1


def rocket(s, k):
    """What the rocket launcher shoots."""
    a = abs(k)
    if 40 <= s <= 57:
        w = (s - 39) * 1.2 if s < 45 else (58 - s) * .52
        if a <= w: return ('yellow', 3 if k < 0 else 1) if 45 <= s <= 46 else ('iron', 3) if s > 54 else ('olive', 4 if -w * .7 < k < -w * .2 else 3 if k < 0 else 2 if k < w * .6 else 1)
    if 12 <= s <= 39 and a <= 2: return 'iron', round_(k, 2)
    if 6 <= s <= 18 and 3 <= a <= 3 + (18 - s) * .5 and a <= 7: return 'black', 3 if k < 0 else 2


def detonator():
    p = Pic(32)
    p.can('black', 9, 11, 13, 18); p.rect('iron', 3, 19, 2, 2, 9); p.rect('steel', 4, 19, 2, 2, 1); p.rect('black', 4, 9, 11, 13, 1)
    p.rect('iron', 2, 11, 13, 9, 7); p.ball('lamp', 15.5, 16.5, 2.8, 2.8); p.rect('slime', 3, 11, 22, 3, 1); p.rect('iron', 1, 11, 25, 9, 1); p.rect('iron', 1, 11, 27, 9, 1)
    return p.edge()


# ------------------------------------------------------------------ bags

def bag(main, trim, w, h, roll=None, side=False, frame=False):
    p = Pic(32)
    x, y = 16 - w // 2, 30 - h
    if frame: p.rect('steel', 3, x - 1, y - 2, 1, h + 1); p.rect('steel', 1, x + w, y - 2, 1, h + 1)
    if side:
        for a in (x - 4, x + w): p.lit(main, a, y + 10, a + 3, y + 10, a + 3, y + h - 3, a, y + h - 3); p.rect(trim, 3, a, y + 10, 4, 3); p.rect('gold', 3, a + 1 + (a > 16), y + 13, 1, 1)
    if roll:
        p.tube(roll, x - 1, y - 5, w + 2, 5); p.rect(roll, 1, x - 1, y - 4, 1, 3)
        for a in (x + 3, x + w - 5): p.rect('leather', 2, a, y - 5, 2, 6)
    else: p.rect(trim, 2, 13, y - 3, 1, 3); p.rect(trim, 1, 18, y - 3, 1, 3); p.rect(trim, 3, 13, y - 3, 6, 1)
    for i in range(w):
        f = (i + .5) / w
        t = 3 if f < .12 else 2 if f < .82 else 1
        top = 2 if i in (0, w - 1) else 1 if i in (1, w - 2) else 0
        p.rect(main, t, x + i, y + top, 1, h - top - (1 if i in (0, w - 1) else 0))
    p.rect(main, 4, x + 2, y, w - 4, 1)
    f = h * 2 // 5
    p.rect(trim, 2, x + 1, y + 2, w - 2, f - 2); p.rect(trim, 3, x + 1, y + 2, w - 2, 1); p.rect(trim, 0, x + 1, y + f, w - 2, 1)
    # pocket with a zipper, and two buckles
    q = y + f + 4
    p.rect(main, 1, x + 2, q - 1, w - 4, 1); p.rect(trim, 2, x + 3, q, w - 6, 30 - q - 2); p.rect(trim, 4, x + 3, q, w - 6, 1); p.rect(trim, 1, x + 3, 27, w - 6, 1)
    p.rect('steel', 4, 14, q + 1, 3, 1)
    for a in (x + 4, x + w - 6): p.rect('leather', 3, a, y + f - 3, 2, 6); p.rect('gold', 4, a, y + f, 2, 2); p.dot('gold', 1, a + 1, y + f + 1)
    return p.edge()


WEAPONS = dict(combat_knife=slant(combat_knife), machete=slant(machete), katana=slant(katana), battle_axe=slant(battle_axe), war_hammer=slant(war_hammer), spiked_bat=slant(spiked_bat),
    throwing_knife=slant(throwing_knife), compound_bow=bow(), rocket_launcher=rocket_launcher(), grenade_launcher=grenade_launcher(), flamethrower=flamethrower(), chainsaw=chainsaw())
MORE = dict(compound_bow_pulling_0=bow(1), compound_bow_pulling_1=bow(2), compound_bow_pulling_2=bow(3), rocket_launcher_empty=rocket_launcher(False))
BOMBS = dict(dynamite=dynamite(), hand_grenade=hand_grenade(), smoke_grenade=smoke_grenade(), flashbang=flashbang(), fire_bottle=fire_bottle(), sticky_bomb=sticky_bomb(), nuclear_missile=slant(nuclear_missile), launcher_rocket=slant(rocket), detonator=detonator())
BAGS = dict(book_bag=bag('leather', 'leather', 16, 20), big_book_bag=bag('blue', 'black', 18, 23), hiking_backpack=bag('red', 'black', 18, 22, 'tan', frame=True), army_backpack=bag('olive', 'green', 18, 23, 'tan', side=True))


def sheet(out, groups, cols=6, big=224):
    font = lambda s: ImageFont.truetype('C:/Windows/Fonts/ARLRDBD.TTF', s)
    rows = []
    for title, g in groups:
        n = list(g.items())
        rows += [(title if i == 0 else None, n[i:i + cols]) for i in range(0, len(n), cols)]
    cw, ch = big + 26, big + 56
    im = Image.new('RGB', (cols * cw + 40, 20 + sum(ch + (56 if t else 0) for t, _ in rows) + 10), (43, 46, 54))
    d, y = ImageDraw.Draw(im), 14
    for t, items in rows:
        if t:
            d.text((26, y + 6), t, font=font(32), fill=(255, 221, 40))
            y += 56
        for i, (n, p) in enumerate(items):
            x = 20 + i * cw
            d.rounded_rectangle((x + 4, y, x + cw - 6, y + ch - 10), 12, fill=(98, 104, 116))
            q = p.image()
            q = q.resize((big // p.n * p.n, big // p.n * p.n), 0)
            im.paste(q, (x + (cw - q.width) // 2, y + 4), q)
            d.text((x + 16, y + big + 10), n.replace('_', ' ').title(), font=font(20), fill=(255, 255, 255))
        y += ch
    im.save(out)


if __name__ == '__main__':
    sheet(sys.argv[1], [('Weapons', WEAPONS), ('Bombs', BOMBS), ('Bags', BAGS), ('Moving', MORE)])
