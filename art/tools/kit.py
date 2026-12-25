"""단어 그림에 쓰는 붓과 부품(사람, 손, 물건). 화풍과 색은 docs/pictures.md."""
import math
import re

BLUE, NAVY, SKY = "#3F86D1", "#2F6DB0", "#6AADD9"
RED, DRED, ORANGE, DORANGE, YELLOW = "#E4553F", "#B93A2A", "#EE7F2D", "#CB5F16", "#E3A21A"
GREEN, DGREEN = "#3FA173", "#2F7D5A"
BROWN, OCHRE, SKIN, HAIR = "#A0673A", "#D19A58", "#DE9E73", "#7D523A"
GRAY, DGRAY = "#8E9CA4", "#5C6A73"
# 안쪽 전용(배경에 닿지 않게)
CREAM, GLASS, WHITE, INK, LEMON = "#F8E7C4", "#D3ECFA", "#FFFFFF", "#2B3338", "#FFD35C"

COUNT = {"M": 2, "L": 2, "Q": 4, "C": 6, "Z": 0}


class Pen:
    """절대 좌표의 M L Q C Z만 받아 지금 자리(at)에 맞춰 옮겨 적는다."""

    def __init__(self):
        self.out = []
        self.m = (1, 0, 0, 1, 0, 0)
        self.saved = []

    def at(self, x=0, y=0, s=1, rot=0, flip=False):
        """with로 쓴다. 안에서는 (x, y)가 원점, s배, rot도 돌림, flip이면 좌우 뒤집음."""
        c, n = math.cos(math.radians(rot)) * s, math.sin(math.radians(rot)) * s
        f = -1 if flip else 1
        a, b, cc, d, e, h = self.m
        p = (c * f, n * f, -n, c, x, y)
        self.saved.append(self.m)
        self.m = (a * p[0] + cc * p[1], b * p[0] + d * p[1], a * p[2] + cc * p[3], b * p[2] + d * p[3],
                  a * p[4] + cc * p[5] + e, b * p[4] + d * p[5] + h)
        return self

    def __enter__(self):
        return self

    def __exit__(self, *_):
        self.m = self.saved.pop()

    def path(self, d, fill=None, stroke=None, w=0):
        a, b, c, e, tx, ty = self.m
        tokens = re.findall(r"[A-Z]|-?\d*\.?\d+(?:e-?\d+)?", d)
        parts, i = [], 0
        cmd = None
        while i < len(tokens):
            if tokens[i].isalpha():
                cmd = tokens[i]
                i += 1
            v = [float(t) for t in tokens[i:i + COUNT[cmd]]]
            i += COUNT[cmd]
            pts = [f"{a * v[k] + c * v[k + 1] + tx:.2f} {b * v[k] + e * v[k + 1] + ty:.2f}" for k in range(0, len(v), 2)]
            parts.append(cmd + " ".join(pts))
            if cmd == "M":
                cmd = "L"
        scale = math.hypot(a, b)
        s = f'<path d="{"".join(parts)}"'
        if fill:
            s += f' fill="{fill}"'
        if stroke:
            s += f' stroke="{stroke}" stroke-width="{w * scale:.2f}"'
        self.out.append(s + "/>")

    def line(self, pts, color, w):
        self.path("M" + "L".join(f"{x} {y}" for x, y in pts), stroke=color, w=w)

    def curve(self, d, color, w):
        self.path(d, stroke=color, w=w)

    def poly(self, pts, fill, edge=0):
        self.path("M" + "L".join(f"{x} {y}" for x, y in pts) + "Z", fill, fill if edge else None, edge)

    def oval(self, x, y, rx, ry=None, fill=None, stroke=None, w=0):
        ry = rx if ry is None else ry
        k, j = rx * .5523, ry * .5523
        self.path(f"M{x - rx} {y}C{x - rx} {y - j} {x - k} {y - ry} {x} {y - ry}C{x + k} {y - ry} {x + rx} {y - j} {x + rx} {y}"
                  f"C{x + rx} {y + j} {x + k} {y + ry} {x} {y + ry}C{x - k} {y + ry} {x - rx} {y + j} {x - rx} {y}Z", fill, stroke, w)

    def rect(self, x, y, w, h, fill, r=0):
        if not r:
            return self.poly([(x, y), (x + w, y), (x + w, y + h), (x, y + h)], fill)
        k = r * .45
        self.path(f"M{x + r} {y}L{x + w - r} {y}C{x + w - k} {y} {x + w} {y + k} {x + w} {y + r}L{x + w} {y + h - r}"
                  f"C{x + w} {y + h - k} {x + w - k} {y + h} {x + w - r} {y + h}L{x + r} {y + h}"
                  f"C{x + k} {y + h} {x} {y + h - k} {x} {y + h - r}L{x} {y + r}C{x} {y + k} {x + k} {y} {x + r} {y}Z", fill)

    def svg(self):
        return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96" fill="none" stroke-linecap="round" stroke-linejoin="round">\n'
                + "\n".join(self.out) + "\n</svg>\n")


# ---- 사람. 머리 한가운데가 원점, 머리 반지름 20, 어깨 (±17, 32), 몸 너비 48.

class Look:
    def __init__(self, body, sleeve, skin=SKIN, hair=HAIR, legs=NAVY, shoe=BROWN, lip=DRED):
        self.body, self.sleeve, self.skin, self.hair, self.legs, self.shoe, self.lip = body, sleeve, skin, hair, legs, shoe, lip


ME = Look(GREEN, DGREEN)
YOU = Look(ORANGE, DORANGE)  # 뜻에 함께 드는 두 번째 사람
OTHER = Look(DGRAY, DGRAY, GRAY, DGRAY, DGRAY, DGRAY, INK)  # 뜻이 아닌 사람


def body(p, who=ME, bottom=54):
    p.path(f"M-24 {bottom}L-24 35C-24 28 -17.6 24.3 -7.7 23.4L7.7 23.4C17.6 24.3 24 28 24 35L24 {bottom}Z", who.body)
    p.line([(0, 17), (0, 22.5)], who.skin, 12)


def eyes(p, kind, dx, dy):
    for x in (-7.3 + dx, 7.3 + dx):
        y = 3 + dy
        if kind == "dot":
            p.oval(x, y, 2.5, 2.7, INK)
        elif kind == "happy":
            p.curve(f"M{x - 3} {y + 1.4}Q{x} {y - 3.2} {x + 3} {y + 1.4}", INK, 2.3)
        elif kind == "closed":
            p.curve(f"M{x - 3} {y - .6}Q{x} {y + 3.2} {x + 3} {y - .6}", INK, 2.3)
        elif kind == "wide":
            p.oval(x, y, 5.2, 5.8, WHITE)
            p.oval(x, y, 2.3, 2.5, INK)
        elif kind == "star":
            p.oval(x, y, 4.8, 5.6, INK)
            sparkle(p, x + .4, y - 1, 4, WHITE)


def mouth(p, kind, dx, dy, lip):
    y = 10.5 + dy
    if kind == "smile":
        p.curve(f"M{dx - 4.5} {y}Q{dx} {y + 3.8} {dx + 4.5} {y}", INK, 2.1)
    elif kind == "open":
        p.path(f"M{dx - 5.5} {y - 1.5}L{dx + 5.5} {y - 1.5}Q{dx + 5.5} {y + 6} {dx} {y + 6}Q{dx - 5.5} {y + 6} {dx - 5.5} {y - 1.5}Z", lip)
    elif kind == "grin":
        p.path(f"M{dx - 7} {y - 1.8}L{dx + 7} {y - 1.8}Q{dx + 6} {y + 5.6} {dx} {y + 5.6}Q{dx - 6} {y + 5.6} {dx - 7} {y - 1.8}Z", WHITE, INK, 1.5)
    elif kind == "flat":
        p.line([(dx - 3.2, y + 1), (dx + 3.2, y + 1)], INK, 2.1)
    elif kind == "frown":
        p.curve(f"M{dx - 4.5} {y + 3}Q{dx} {y - 1.6} {dx + 4.5} {y + 3}", INK, 2.1)
    elif kind == "wavy":
        p.curve(f"M{dx - 5.5} {y + 2}Q{dx - 3} {y - 1.6} {dx - .5} {y + 1.4}Q{dx + 2} {y + 4} {dx + 5} {y + .4}", INK, 2.1)
    elif kind == "o":
        p.oval(dx, y + 2, 2.8, 3.4, lip)
    elif kind == "gasp":
        p.oval(dx, y + 2.4, 4, 4.8, lip)


def brows(p, kind, dx, dy, hair):
    y = -4.4 + dy
    inner, outer = {"up": (-1.2, 0), "worry": (-2, 1.4), "sure": (-1.6, -2.4)}[kind]
    for f in (-1, 1):
        p.line([(dx + f * 4.4, y + inner), (dx + f * 10.4, y + outer)], hair, 2)


def head(p, eye="dot", lips="smile", brow=None, dx=0, dy=0, tilt=0, who=ME):
    """dx, dy는 얼굴이 향하는 쪽, tilt는 갸웃한 각도."""
    with p.at(0, 14, rot=tilt), p.at(0, -14):
        p.oval(0, 0, 19.8, 19.8, who.skin)
        p.path("M-20.3 1C-22.7 -29.2 22.6 -29.2 20.3 1C15.1 -1.8 11.3 -5.6 9.4 -11.3C1.8 -5.6 -9.5 -5.6 -13.3 -8.4C-14.2 -4.7 -16.1 -1.8 -20.3 1Z", who.hair)
        if brow:
            brows(p, brow, dx, dy, who.hair)
        eyes(p, eye, dx, dy)
        mouth(p, lips, dx, dy, who.lip)


def back_head(p, who=OTHER):
    p.oval(0, 0, 19.8, 19.8, who.skin)
    p.path("M-20.4 2C-22.7 -29.2 22.7 -29.2 20.4 2C19 12 12 16.5 0 16.5C-12 16.5 -19 12 -20.4 2Z", who.hair)


def arm(p, pts, hand="fist", angle=0, who=ME, w=10.8, sleeve=None, thumb=1):
    """어깨에서 손까지의 점들. angle은 손이 향하는 쪽(오른쪽 0, 아래 90)."""
    p.line(pts, sleeve or who.sleeve, w)
    x, y = pts[-1]
    with p.at(x, y, rot=angle):
        HANDS[hand](p, who.skin, thumb)


def fist(p, skin, thumb=1):
    p.oval(2, 0, 5.8, 5.8, skin)


def point(p, skin, thumb=1):
    p.line([(3, -1.2 * thumb), (14.5, -1.2 * thumb)], skin, 4.4)
    p.oval(2.6, 0, 5.8, 5.8, skin)


def palm(p, skin, thumb=1):
    """활짝 편 손."""
    p.oval(4.4, 0, 6, 6, skin)
    for a, n in ((-27, 14.6), (-9, 16.4), (9, 16), (27, 14)):
        r = math.radians(a)
        p.line([(5, 6 * math.sin(r)), (3 + n * math.cos(r), n * math.sin(r))], skin, 3.6)
    p.line([(3, 3 * thumb), (6.5, 11 * thumb)], skin, 3.6)


def flat_hand(p, skin, thumb=1):
    """손바닥을 위로 해서 받치는 손."""
    p.curve("M1 0Q8 3.4 15 -1.6", skin, 7)
    if thumb > 0:
        p.line([(5, 0), (9, -5)], skin, 3.6)


def okay(p, skin, thumb=1):
    """엄지와 검지로 동그라미. 손가락이 앞(+x)을 향한다."""
    p.oval(2, 2, 5.4, 5.4, skin)
    p.oval(11, 5.6 * thumb, 5, 5, stroke=skin, w=3.8)
    for y0, x1, y1 in ((0, 19, -3), (-2, 17, -8), (-3, 12.5, -11.6)):
        p.line([(4, y0 * thumb), (x1, y1 * thumb)], skin, 3.8)


HANDS = {"fist": fist, "point": point, "palm": palm, "flat": flat_hand, "ok": okay, "none": lambda p, skin, thumb: None}


def legs(p, top=50, length=22, who=ME, gap=9):
    for f in (-1, 1):
        p.line([(f * gap, top), (f * gap, top + length)], who.legs, 13)
        p.line([(f * gap, top + length + 5), (f * (gap + 4), top + length + 5)], who.shoe, 8)


# ---- 물건

def star(p, x, y, r, fill):
    pts = []
    for i in range(10):
        a = math.radians(-90 + 36 * i)
        k = r if i % 2 == 0 else r * .45
        pts.append((round(x + k * math.cos(a), 2), round(y + k * math.sin(a), 2)))
    p.poly(pts, fill)


def sparkle(p, x, y, r, fill=YELLOW):
    q = r * .22
    p.path(f"M{x} {y - r}Q{x + q} {y - q} {x + r} {y}Q{x + q} {y + q} {x} {y + r}Q{x - q} {y + q} {x - r} {y}Q{x - q} {y - q} {x} {y - r}Z", fill)


def heart(p, x, y, r, fill=RED):
    with p.at(x, y, r / 10):
        p.path("M0 9C-14 0 -10 -10 -4.6 -9C-2 -8.6 -.6 -7 0 -5C.6 -7 2 -8.6 4.6 -9C10 -10 14 0 0 9Z", fill)


def question(p, x, y, s=1, color=ORANGE, halo=None):
    """높이 약 30인 물음표. (x, y)가 한가운데."""
    with p.at(x, y, s):
        for c, w, r in ([(halo, 11.5, 6.6)] if halo else []) + [(color, 6.2, 3.7)]:
            p.curve("M-8 -6.5C-8 -17 8.4 -17 8.4 -6.5C8.4 .6 0 -.6 0 6.4", c, w)
            p.oval(0, 14.6, r, r, c)


def arrow(p, x0, y0, x1, y1, color=ORANGE, w=6, tip=9, both=False):
    p.line([(x0, y0), (x1, y1)], color, w)
    a = math.atan2(y1 - y0, x1 - x0)
    for x, y, t in [(x1, y1, a)] + ([(x0, y0, a + math.pi)] if both else []):
        p.line([(x - tip * math.cos(t - .75), y - tip * math.sin(t - .75)), (x, y), (x - tip * math.cos(t + .75), y - tip * math.sin(t + .75))], color, w)


def ball(p, x, y, r, gray=False):
    c, d = (GRAY, DGRAY) if gray else (ORANGE, DORANGE)
    with p.at(x, y, r / 10):
        p.oval(0, 0, 10, 10, c)
        p.curve("M-9 0L9 0M0 -9L0 9M-6 -7Q-1.4 0 -6 7M6 -7Q1.4 0 6 7", d, 1.6)


def coin(p, x, y, r):
    p.oval(x, y, r, r, YELLOW)
    p.oval(x, y, r * .72, r * .72, LEMON)
    p.oval(x, y, r * .26, r * .26, YELLOW)


def coins(p, x, bottom, n, rx=10, gap=6.6):
    """옆에서 본 동전 탑."""
    for i in range(n):
        y = bottom - i * gap
        dx = (0, .9, -.8)[i % 3]
        p.rect(x - rx + dx, y - gap + .5, 2 * rx, gap - .5, DORANGE if i % 2 else YELLOW, 2)
        p.rect(x - rx + dx, y - gap - .3, 2 * rx, gap - 1.6, YELLOW, 2)
    p.oval(x, bottom - n * gap + .6, rx, 3, YELLOW)
    p.oval(x, bottom - n * gap + .5, rx * .7, 1.8, LEMON)


def tag(p, w, h, color, inner=None):
    """끈 구멍이 왼쪽 끝(원점)에 있는 가격표. 넓은 곳의 한가운데는 (w*.6, 0)."""
    k = h / 2
    p.path(f"M-4 {-k * .45}L{k * .55} {-k}L{w} {-k}L{w} {k}L{k * .55} {k}L-4 {k * .45}Z", color, color, 3)
    if inner:
        p.path(f"M{k * .9} {-k * .72}L{w - k * .24} {-k * .72}L{w - k * .24} {k * .72}L{k * .9} {k * .72}Z", inner, inner, 1.5)
    p.oval(1.4, 0, 2.2, 2.2, WHITE)


def page(p, x, y, w, h, gray=False, inner=None):
    """달력 낱장. (x, y)는 왼쪽 위. 안쪽 빈 곳은 y + h*.24부터."""
    edge = DGRAY if gray else RED
    top = h * .22
    p.rect(x, y, w, h, edge, w * .1)
    p.rect(x + w * .06, y + top, w * .88, h - top - w * .06, inner or (GRAY if gray else WHITE), w * .05)
    for f in (.28, .72):
        p.line([(x + w * f, y - h * .045), (x + w * f, y + h * .09)], GRAY if gray else DRED, w * .08)


def sun(p, x, y, r, color=YELLOW, core=LEMON, rays=8, w=None):
    w = w or r * .32
    for i in range(rays):
        a = 2 * math.pi * i / rays
        p.line([(round(x + 1.45 * r * math.cos(a), 2), round(y + 1.45 * r * math.sin(a), 2)),
                (round(x + 1.85 * r * math.cos(a), 2), round(y + 1.85 * r * math.sin(a), 2))], color, w)
    p.oval(x, y, r, r, color)
    if core:
        p.oval(x, y, r * .72, r * .72, core)


def moon(p, x, y, r, color):
    with p.at(x, y, r / 10):
        p.path("M3 -10C-8 -11 -13 0 -8 6C-3 12 7 10 9.6 3C3 6 -3 2 -2.6 -3C-2.4 -6.6 0 -9 3 -10Z", color)


def clock(p, x, y, r, rim=BLUE, hour=-60, minute=-90):
    p.oval(x, y, r, r, rim)
    p.oval(x, y, r * .78, r * .78, WHITE)
    for i in range(12):
        a = math.radians(30 * i)
        k0 = .58 if i % 3 == 0 else .64
        p.line([(round(x + r * k0 * math.cos(a), 2), round(y + r * k0 * math.sin(a), 2)), (round(x + r * .66 * math.cos(a), 2), round(y + r * .66 * math.sin(a), 2))], GRAY, r * .06)
    for a, n in ((hour, .36), (minute, .5)):
        a = math.radians(a)
        p.line([(x, y), (round(x + r * n * math.cos(a), 2), round(y + r * n * math.sin(a), 2))], INK, r * .1)
    p.oval(x, y, r * .08, r * .08, INK)


def pin(p, x, y, s=1, color=RED, inner=WHITE):
    """끝이 (x, y)를 찌르는 위치 핀. 높이 약 40, 둥근 곳은 (0, -26)."""
    with p.at(x, y, s):
        p.path("M0 0C-4 -10 -14 -16 -14 -26C-14 -35 -8 -40 0 -40C8 -40 14 -35 14 -26C14 -16 4 -10 0 0Z", color)
        if inner:
            p.oval(0, -26, 6, 6, inner)


def apple(p, x, y, r, gray=False):
    c, stem, leaf, shine = (GRAY, DGRAY, DGRAY, None) if gray else (RED, BROWN, GREEN, CREAM)
    with p.at(x, y, r / 10):
        p.curve("M0 -7Q0 -11 2 -13.5", stem, 2)
        p.path("M1.6 -9.6C3 -14 7 -15 10.4 -14C9.6 -10 5.6 -8.4 1.6 -9.6Z", leaf)
        p.path("M0 -7C-4 -10 -11 -8.4 -11 0C-11 6.4 -7 11 -3.4 11C-2 11 -1 10.3 0 10.3C1 10.3 2 11 3.4 11C7 11 11 6.4 11 0C11 -8.4 4 -10 0 -7Z", c)
        if shine:
            p.curve("M-7.4 -.6Q-7.2 -3.6 -4.8 -4.6", shine, 1.8)


def orange(p, x, y, r, gray=False):
    c, d, leaf = (GRAY, DGRAY, DGRAY) if gray else (ORANGE, DORANGE, DGREEN)
    with p.at(x, y, r / 10):
        p.oval(0, 0, 10.4, 9.4, c)
        p.path("M0 -7.6C1.4 -13 6 -13.6 9.6 -12.4C8.4 -8.4 4.4 -6.4 0 -7.6Z", leaf)
        p.oval(0, -7, 1.5, 1.3, d)
        p.curve("M-4 3.4L-4 3.4M1 5.2L1 5.2M4.8 1.6L4.8 1.6M-6 -1.6L-6 -1.6", d, 1.5)


def steam(p, x, y, color=GRAY):
    for d in (-4.5, 4.5):
        p.curve(f"M{x + d} {y}Q{x + d - 4} {y - 4} {x + d} {y - 8}Q{x + d + 4} {y - 12} {x + d} {y - 16}", color, 3)
