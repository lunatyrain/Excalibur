import math, os, random
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "resourcepack", "assets", "excalibur", "textures", "item") + os.sep

GOLD = (255, 200, 50, 255)
PALE = (255, 236, 160, 255)
HOT = (255, 250, 225, 255)
DEEP = (214, 140, 20, 255)

# ------------------------------------------------------------------ line-art helpers
class Art:
    def __init__(self, n=256):
        self.n = n
        self.c = n / 2.0
        self.im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def pt(self, r, a):
        return (self.c + r * math.cos(a), self.c + r * math.sin(a))

    def circle(self, r, col=GOLD, w=1, cx=None, cy=None):
        cx = self.c if cx is None else cx
        cy = self.c if cy is None else cy
        self.d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=col, width=w)

    def line(self, p, q, col=GOLD, w=1):
        self.d.line([p, q], fill=col, width=w)

    def poly(self, pts, col=GOLD, w=1):
        self.d.line(pts + [pts[0]], fill=col, width=w)

    def ngon(self, n, r, rot=0.0, col=GOLD, w=1):
        pts = [self.pt(r, rot + 2 * math.pi * i / n) for i in range(n)]
        self.poly(pts, col, w)
        return pts

    def star(self, n, k, r, rot=0.0, col=GOLD, w=1):
        pts = [self.pt(r, rot + 2 * math.pi * i / n) for i in range(n)]
        g = math.gcd(n, k)
        for s in range(g):
            seq = [pts[(s + i * k) % n] for i in range(n // g)]
            self.poly(seq, col, w)
        return pts

    def arc(self, r, a0, a1, col=GOLD, w=1):
        self.d.arc([self.c - r, self.c - r, self.c + r, self.c + r],
                   math.degrees(a0), math.degrees(a1), fill=col, width=w)

    def node(self, p, r=5, col=GOLD, dot=True):
        self.circle(r, col, 1, p[0], p[1])
        if dot:
            self.d.point(p, fill=PALE)
            self.d.point((p[0] + 1, p[1]), fill=PALE)

    def ticks(self, r0, r1, count, col=GOLD, rot=0.0, every=1):
        for i in range(count):
            if i % every:
                continue
            a = rot + 2 * math.pi * i / count
            self.line(self.pt(r0, a), self.pt(r1, a), col)

    def dots(self, r, count, col=PALE, rot=0.0):
        for i in range(count):
            a = rot + 2 * math.pi * i / count
            x, y = self.pt(r, a)
            self.d.point((round(x), round(y)), fill=col)

    def glyph(self, p, ang, size, seed, col=GOLD):
        """tiny rune-like stroke cluster, rotated to `ang`"""
        rnd = random.Random(seed)
        ca, sa = math.cos(ang), math.sin(ang)

        def tf(x, y):
            return (p[0] + x * ca - y * sa, p[1] + x * sa + y * ca)
        pts = [(-1, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (1, 1), (0, -1), (0, 1), (0, 0)]
        for _ in range(rnd.randint(2, 4)):
            a, b = rnd.sample(pts, 2)
            self.line(tf(a[0] * size, a[1] * size * 1.3), tf(b[0] * size, b[1] * size * 1.3), col)

    def rune_band(self, r_mid, size, count, gap_every=0, seed=1, col=GOLD):
        for i in range(count):
            if gap_every and i % gap_every == gap_every - 1:
                continue
            a = 2 * math.pi * i / count
            self.glyph(self.pt(r_mid, a), a + math.pi / 2, size, seed * 100 + i, col)

    def sun(self, p, r=7, col=GOLD):
        for i in range(8):
            a = i * math.pi / 4
            self.line((p[0] + r * 0.45 * math.cos(a), p[1] + r * 0.45 * math.sin(a)),
                      (p[0] + r * math.cos(a), p[1] + r * math.sin(a)), col)
        self.circle(r * 0.4, PALE, 1, p[0], p[1])

    def crescent(self, p, r=8, col=GOLD):
        self.circle(r, col, 1, p[0], p[1])
        self.circle(r * 0.8, col, 1, p[0] + r * 0.45, p[1] - r * 0.1)

    def save(self, name):
        self.im.save(OUT + name)
        return self.im


def circle1():
    a = Art(); c = a.c
    a.circle(124, GOLD, 2); a.circle(119, PALE); a.circle(98, GOLD)
    a.rune_band(108.5, 3.2, 28, gap_every=7, seed=1)
    for k in range(4):                     # broken-ring gaps like the reference
        a.arc(104, k * math.pi / 2 + .2, k * math.pi / 2 + .7, GOLD)
    pts = a.star(5, 2, 94, -math.pi / 2, GOLD, 1)
    a.ngon(5, 94, -math.pi / 2, PALE)
    for p in pts:
        a.node(p, 7)
    a.circle(52, GOLD, 2); a.circle(46, PALE)
    inner = [a.pt(30, -math.pi / 2 + i * 2 * math.pi / 3) for i in range(3)]
    a.poly(inner, GOLD)
    for i in range(3):
        a.line(inner[i], a.pt(52, -math.pi / 2 + i * 2 * math.pi / 3 + math.pi / 3), PALE)
    a.circle(13, GOLD); a.sun((c, c), 9)
    return a.save("magic_circle_1.png")


def circle2():
    a = Art(); c = a.c
    a.circle(124, HOT, 3); a.circle(120, GOLD)
    sq1 = a.ngon(4, 98, math.radians(18), GOLD, 2)
    sq2 = a.ngon(4, 98, math.radians(18 + 45), GOLD, 1)
    a.ngon(4, 62, math.radians(-12), PALE, 1)
    a.star(8, 3, 98, math.radians(18), DEEP, 1)
    for p in sq1 + sq2:
        a.node(p, 8)
    for ang in (-60, 20, 140):             # perimeter nodes with ring-in-ring
        p = a.pt(124, math.radians(ang))
        a.circle(10, GOLD, 1, p[0], p[1]); a.circle(5, PALE, 1, p[0], p[1])
    for p in [a.pt(56, math.radians(45 + i * 90)) for i in range(4)]:
        a.node(p, 4)
    a.circle(30, GOLD, 1); a.circle(22, PALE, 2); a.circle(14, GOLD); a.crescent((c, c), 8, HOT)
    a.dots(112, 72, PALE)
    return a.save("magic_circle_2.png")


def circle3():
    a = Art(); c = a.c
    a.circle(122, GOLD, 2); a.circle(114, PALE); a.circle(70, GOLD)
    a.star(7, 3, 114, -math.pi / 2, GOLD, 1)
    a.star(7, 2, 70, -math.pi / 2, PALE, 1)
    a.ngon(7, 114, -math.pi / 2, DEEP)
    for ang in (-30, 90, 210):
        p = a.pt(122, math.radians(ang))
        a.circle(11, GOLD, 1, p[0], p[1]); a.circle(6, PALE, 1, p[0], p[1])
    for i in range(7):
        a.node(a.pt(70, -math.pi / 2 + i * 2 * math.pi / 7), 4)
    a.rune_band(92, 2.6, 36, seed=3, col=DEEP)
    a.circle(30, GOLD, 2); a.circle(24, PALE)
    a.ngon(3, 24, math.pi / 2, HOT); a.ngon(3, 24, -math.pi / 2, HOT)
    return a.save("magic_circle_3.png")


def circle4():
    a = Art(); c = a.c
    for r, col, w in ((125, HOT, 2), (120, GOLD, 1), (113, GOLD, 1), (107, PALE, 1), (99, GOLD, 1)):
        a.circle(r, col, w)
    a.ticks(113, 120, 120, GOLD)
    a.ticks(99, 106, 60, PALE, every=2)
    a.rune_band(103, 2.2, 54, seed=4, col=GOLD)
    a.ngon(3, 99, -math.pi / 2, GOLD, 2); a.ngon(3, 99, math.pi / 2, GOLD, 2)
    a.ngon(6, 58, 0, PALE)
    for i in range(6):
        p = a.pt(99, -math.pi / 2 + i * math.pi / 3)
        a.circle(9, GOLD, 1, p[0], p[1]); a.circle(4, PALE, 1, p[0], p[1])
    for r, col, w in ((52, GOLD, 2), (44, PALE, 1), (36, GOLD, 1)):
        a.circle(r, col, w)
    a.ticks(36, 44, 36, GOLD, every=1)
    for i in range(3):
        a.arc(78, i * 2.1, i * 2.1 + 1.2, DEEP, 2)
    a.circle(14, GOLD); a.circle(8, PALE)
    return a.save("magic_circle_4.png")


def circle5():
    a = Art(); c = a.c
    a.circle(125, GOLD, 1); a.circle(118, GOLD, 1); a.circle(110, PALE, 1)
    a.dots(122, 120, PALE); a.dots(114, 90, GOLD)
    for i in range(36):
        p = a.pt(104, i * math.pi / 18)
        a.d.rectangle([p[0] - 1, p[1] - 1, p[0] + 1, p[1] + 1], outline=GOLD)
    a.circle(98, GOLD, 2)
    a.star(8, 3, 98, math.pi / 8, GOLD, 1)
    a.ngon(8, 98, math.pi / 8, DEEP)
    a.star(8, 2, 98, math.pi / 8, PALE, 1)
    for i in range(8):
        ang = i * math.pi / 4 + math.pi / 8
        p = a.pt(98, ang)
        a.node(p, 6)
        g = a.pt(72, ang + math.pi / 8)
        k = i % 4
        if k == 0: a.sun(g, 9, HOT)
        elif k == 1: a.crescent(g, 9, HOT)
        elif k == 2:
            a.circle(7, HOT, 1, g[0], g[1]); a.line((g[0] - 7, g[1]), (g[0] + 7, g[1]), HOT); a.line((g[0], g[1] - 7), (g[0], g[1] + 7), HOT)
        else:
            a.circle(8, HOT, 1, g[0], g[1]); a.circle(3, HOT, 1, g[0], g[1])
    a.circle(44, GOLD, 3); a.circle(37, PALE, 1)
    a.ticks(37, 44, 48, GOLD)
    a.circle(16, GOLD, 1); a.sun((c, c), 11, PALE)
    return a.save("magic_circle_5.png")


def halo():
    """thin rune ring that rises off the circle"""
    a = Art(); c = a.c
    a.circle(124, HOT, 2); a.circle(120, GOLD); a.circle(94, GOLD, 2); a.circle(90, PALE)
    a.rune_band(107, 3.4, 40, gap_every=9, seed=9)
    a.ticks(120, 124, 120, PALE, every=2)
    for ang in range(0, 360, 90):
        p = a.pt(107, math.radians(ang))
        a.circle(6, HOT, 1, p[0], p[1])
    return a.save("halo.png")


if __name__ == "__main__":
    ims = [circle1(), circle2(), circle3(), circle4(), circle5(), halo()]
    # previews
    sheet = Image.new("RGBA", (256 * 3, 256 * 2), (18, 18, 36, 255))
    for i, im in enumerate(ims):
        sheet.alpha_composite(im, ((i % 3) * 256, (i // 3) * 256))
    sheet.save("circles_preview.png")
