#!/usr/bin/env python3
"""장면마다 함수 하나. 쓰는 법: python3 art/tools/draw_pictures.py [그림 이름...] (이름이 없으면 전부)."""
import re
import sys
from pathlib import Path

from kit import *

ART = Path(__file__).resolve().parent.parent
WAITING = {"pic_yoku", "pic_ooi"}  # 아직 words.json에 없는 단어. art/waiting에 둔다.


def pic_nani(p):
    with p.at(24, 50, .82):
        body(p, bottom=52)
        head(p, "dot", "flat", "up", dx=4, dy=1, tilt=12)
        arm(p, [(-17, 34), (-12, 49), (7, 28)], "fist", -60)
        question(p, 4, -42, 1.05)
    p.path("M48 90C49 78 51 62 54 53C56 45 62 46 65 41C68 34 78 34 81 42C83 48 89 48 91 56C93 66 95 80 97 90"
           "C93 94 90 88 86 91C82 94 79 88 74 91C70 94 66 88 62 91C57 94 53 88 48 90Z", GRAY)
    p.curve("M66 50Q61 64 61 80M79 50Q77 66 79 82M87 62Q87 72 90 80", DGRAY, 2.4)


def pic_kyou(p):
    for x in (0, 66):
        page(p, x, 42, 30, 36, gray=True)
        for i in range(2):
            p.line([(x + 8, 59 + 9 * i), (x + 22, 59 + 9 * i)], DGRAY, 3)
    page(p, 28, 32, 40, 50)
    sun(p, 48, 61, 7.4)
    arrow(p, 48, 2, 48, 23, BLUE, 7, 10)


# 압록강 어귀에서 시계 방향으로 (경도, 위도)
KOREA = [(124.4, 39.95), (125.1, 40.5), (126.0, 41.0), (126.6, 41.7), (127.2, 41.6), (128.1, 41.4), (128.2, 42.0), (129.0, 42.1),
         (129.7, 42.45), (130.0, 42.95), (130.6, 42.4), (129.8, 41.8), (129.75, 41.0), (129.2, 40.65), (128.3, 40.05), (127.6, 39.8), (127.4, 39.3),
         (127.9, 38.95), (128.4, 38.5), (128.8, 37.95), (129.3, 37.3), (129.45, 36.7), (129.4, 36.1), (129.5, 35.9), (129.3, 35.4), (128.95, 35.05),
         (128.4, 34.85), (127.8, 34.85), (127.4, 34.55), (126.9, 34.45), (126.5, 34.35), (126.3, 34.8), (126.45, 35.3), (126.6, 35.8), (126.55, 36.3),
         (126.2, 36.75), (126.7, 37.0), (126.7, 37.5), (126.2, 37.8), (125.6, 37.75), (125.3, 37.7), (124.75, 38.05), (125.1, 38.55),
         (125.25, 38.95), (125.3, 39.45), (124.9, 39.65)]


def pic_kankoku(p):
    p.oval(48, 48, 34, 34, SKY)
    p.poly([(round(48 + (x - 127.4) * .79 * 5.5, 1), round(48 - (y - 38.1) * 5.5, 1)) for x, y in KOREA], DGREEN, 1.2)
    p.oval(48 + (126.55 - 127.4) * .79 * 5.5, 48 + 4.72 * 5.5, 2.7, 1.5, DGREEN, DGREEN, .6)


def pic_kore(p):
    with p.at(30, 34, 1):
        body(p)
        head(p, "dot", "smile", dx=5, dy=2)
        arm(p, [(17, 33), (33, 48), (46, 39)], "flat", 0, thumb=-1)
        ball(p, 55, 24.5, 11)
        arm(p, [(-17, 34), (-17, 49), (7, 41)], "point", -22)
    ball(p, 108, 24, 5.5, gray=True)


def pic_ima(p):
    p.line([(4, 74), (92, 74)], GRAY, 5)
    for x in (4, 22, 74, 92):
        p.oval(x, 74, 6, 6, DGRAY)
    p.poly([(41, 50), (55, 50), (48, 60)], BLUE, 3)
    clock(p, 48, 31, 25)
    p.oval(48, 74, 10.5, 10.5, ORANGE)


def ring(p):
    """원점이 고리 한가운데."""
    p.oval(0, 0, 13, 13, stroke=YELLOW, w=5)
    p.poly([(-10, -26), (10, -26), (15, -19), (0, -8), (-15, -19)], SKY, 2)
    p.poly([(-7, -18.5), (7, -18.5), (0, -11)], GLASS)
    p.curve("M-14 -19L14 -19M-7 -19L-4 -25M7 -19L4 -25", BLUE, 1.6)


def pic_takai(p):
    with p.at(21, 50, .84):
        body(p, bottom=49)
        head(p, "wide", "gasp", "up", dx=3)
    with p.at(62, 50, 1.02):
        ring(p)
        sparkle(p, -18, -32, 5.6)
        sparkle(p, 17, -35, 7)
        p.curve("M6 12Q8 18 4 22", DGRAY, 1.8)
        with p.at(4, 23, rot=62):
            tag(p, 19, 12, RED)
    coins(p, 94, 91, 12, 11, 6.7)


def butterfly(p):
    for f in (False, True):
        with p.at(flip=f):
            p.path("M0 -3C4 -20 20 -26 26 -19C31 -12 22 1 2 3Z", ORANGE)
            p.path("M1 2C12 1 22 5 20 14C18 22 6 20 1 6Z", YELLOW)
            p.oval(18, -13, 4, 4, LEMON)
            p.oval(12, 11, 2.7, 2.7, DORANGE)
            p.curve("M1 -10Q3 -18 8 -21", HAIR, 1.8)
    p.line([(0, -8), (0, 13)], HAIR, 5)


def pic_naru(p):
    with p.at(-8, 12, 1.25):
        for x, y, r in ((-2, 62, 7), (6, 56, 7.4), (15, 60, 7.6)):
            p.oval(x, y, r, r, GRAY)
            p.line([(x, y + r), (x, y + r + 2)], DGRAY, 3)
        p.curve("M20 42Q18 36 14 35M27 42Q29 36 33 36", DGRAY, 2.2)
        p.oval(24, 50, 10, 10, GRAY)
        p.oval(21, 49, 1.7, 1.9, INK)
        p.oval(28, 49, 1.7, 1.9, INK)
        p.curve("M22 54Q24.5 56 27 54", INK, 1.6)
        p.curve("M2 53Q5 57 3 62M11 54Q14 58 12 64", DGRAY, 2.2)
    arrow(p, 30, 47, 41, 38, BLUE, 6.5, 9)
    with p.at(76, 32, 1.22, rot=12):
        butterfly(p)


def pic_koko(p):
    p.oval(56, 92, 44, 9.5, ORANGE)
    p.oval(56, 92, 35, 6.4, LEMON)
    with p.at(36, 24, .86):
        legs(p, 48, 20)
        body(p, bottom=52)
        head(p, "dot", "smile", dx=5, dy=4)
        arm(p, [(-17, 34), (-28, 44), (-18, 53)], "fist", 0)
        arm(p, [(17, 33), (28, 49)], "point", 100)
    pin(p, 83, 91, 1.02)


def check(p, x, y, s, color=GREEN):
    with p.at(x, y, s):
        p.line([(-11, 0), (-3, 9), (13, -11)], color, 7.5)


def pic_dekiru(p):
    body(p)
    head(p, "dot", "grin", "sure")
    arm(p, [(-18, 33), (-36, 40), (-24, 49)], "fist", 30)
    p.line([(18, 33), (42, 34), (39, 10)], SKIN, 10)
    p.oval(31, 27.5, 7.5, 7, SKIN)
    p.curve("M26 23.5Q31 18.6 36 23.5", BROWN, 2)
    p.line([(17.5, 33), (23, 33.2)], DGREEN, 12)
    p.oval(38, 5, 7.4, 7.4, SKIN)
    p.curve("M34 4L42 4M34.6 7.6L41.4 7.6", BROWN, 1.5)
    check(p, -36, -8, 1.1)


def pic_daijoubu(p):
    for f in (-1, 1):
        p.line([(f * 10, 56), (f * 10, 80)], SKIN, 13)
        p.line([(f * 10, 86), (f * 15, 86)], BROWN, 8)
    p.rect(-22, 46, 44, 17, NAVY, 4)
    body(p, bottom=50)
    with p.at(10, 73, rot=-28):
        p.line([(-6.5, 0), (6.5, 0)], RED, 9)
        p.line([(-6.5, 0), (6.5, 0)], CREAM, 5.6)
        p.line([(-1.4, 0), (1.4, 0)], OCHRE, 3)
    head(p, "happy", "open")
    arm(p, [(-17, 34), (-28, 46), (-18, 55)], "fist", 0)
    arm(p, [(17, 33), (34, 44), (36, 24)], "none")
    with p.at(36, 20, 1.15, rot=-90):
        okay(p, SKIN, -1)


def pic_konnichiwa(p):
    sun(p, 48, 14, 10.5)
    for x, who, f in ((17, ME, False), (79, YOU, True)):
        with p.at(x, 53, .8, flip=f):
            body(p, who, 50)
            head(p, "happy", "open", dx=5, who=who)
            arm(p, [(17, 34), (29, 38), (28, 20)], "palm", -86, who, thumb=-1)


def rice(p, d):
    p.path(d, WHITE, SKY, 5)
    p.path(d, WHITE)


def pic_motto(p):
    p.path("M12 54C11 40 20 38 25 34C31 26 43 26 48 33C57 34 66 40 64 54Z", WHITE, SKY, 5)
    p.path("M12 54C11 40 20 38 25 34C31 26 43 26 48 33C57 34 66 40 64 54Z", WHITE)
    p.path("M4 52L72 52C72 70 62 80 52 84L52 88L24 88L24 84C14 80 4 70 4 52Z", RED)
    p.rect(2, 49, 72, 8, DRED, 4)
    p.curve("M27 44L31 42M39 40L43 41M50 46L54 45", OCHRE, 2)
    with p.at(56, 16, 1.05, rot=-24):
        p.line([(14, 2), (38, 2)], BROWN, 7)
        p.path("M-18 -2C-18 12 12 13 18 2C12 -6 -18 -8 -18 -2Z", BROWN, BROWN, 3)
        p.path("M-15 0C-18 -10 -8 -14 -3 -13C3 -17 13 -11 11 0Z", WHITE, SKY, 5)
        p.path("M-15 0C-18 -10 -8 -14 -3 -13C3 -17 13 -11 11 0Z", WHITE)
        p.line([(50, 2), (44, 2)], DGREEN, 13)
        p.oval(36, 2, 7.5, 7.5, SKIN)
    p.line([(0, 14), (20, 14)], ORANGE, 7.5)
    p.line([(10, 4), (10, 24)], ORANGE, 7.5)


def pic_chotto(p):
    p.line([(88, 80), (98, 90)], BLUE, 32)
    p.path("M58 42C68 34 86 42 91 60L96 78L80 93C70 92 62 86 60 78Z", SKIN, SKIN, 4)
    p.curve("M68 44C62 27 46 22 34 27L27 38", SKIN, 13)
    for y, x in ((53, 52), (62.5, 54), (72, 57)):
        p.line([(74, y), (x, y)], SKIN, 10)
    p.curve("M53 57.8L69 57.8M55 67.2L69 67.2", BROWN, 2)
    p.curve("M78 80C62 90 46 84 38 76L29 62", SKIN, 13)
    p.curve("M75 75.6Q64 80 54 77M33 20.6L36.6 26M34.6 80L39.6 76", BROWN, 2)
    p.oval(27.6, 50, 3.2, 3.2, RED)


def pic_namae(p):
    body(p, bottom=66)
    head(p, "dot", "smile", dy=1)
    p.rect(-13, 30, 34, 27, BLUE, 4)
    p.rect(-10, 36, 28, 18, WHITE, 2)
    p.line([(0, 33), (8, 33)], WHITE, 2)
    p.oval(-3.4, 43, 4.3, 4.3, OCHRE)
    p.path("M-9 53C-9 47.4 2 47.4 2 53Z", OCHRE)
    p.curve("M5 45Q7 41.6 9 45Q11 48.4 13 45Q14 43 15.4 43.6", INK, 2.2)
    arm(p, [(-18, 34), (-38, 52), (-29, 47)], "point", -8)


def pic_itsu(p):
    page(p, 6, 14, 76, 72)
    for i in range(4):
        for j in range(3):
            p.rect(16 + 15.5 * i, 36 + 15 * j, 9.5, 9, SKY, 2)
    question(p, 44, 55, 1.4, ORANGE, WHITE)


def pic_ikura(p):
    with p.at(8, 26, rot=16):
        tag(p, 74, 44, BLUE)
        question(p, 44, -1, 1.02, WHITE)
    p.curve("M8 26C-6 24 -4 6 10 8", DGRAY, 2.6)
    coin(p, 14, 74, 13)
    coin(p, 40, 82, 13)


def pic_ashita(p):
    page(p, 0, 38, 30, 38, gray=True)
    moon(p, 15.4, 60.5, 7.6, DGRAY)
    arrow(p, 36, 58, 49, 58, BLUE, 6, 7.5)
    page(p, 56, 26, 46, 56, inner=GLASS)
    for a in (-160, -125, -90, -55, -20):
        r = math.radians(a)
        p.line([(79 + 16 * math.cos(r), 69 + 16 * math.sin(r)), (79 + 20.5 * math.cos(r), 69 + 20.5 * math.sin(r))], ORANGE, 3)
    p.path("M68 69C68 54 90 54 90 69Z", ORANGE)
    p.rect(58.8, 68, 40.4, 10.6, GREEN, 2)


def pic_onegai(p):
    with p.at(98, 44, .78, flip=True):
        body(p, OTHER, 58)
        head(p, "dot", "flat", dx=5, dy=1, who=OTHER)
    with p.at(28, 42, 1):
        body(p, bottom=47)
        with p.at(0, 34, rot=11), p.at(0, -34):
            head(p, "closed", "open", "worry", dx=5, dy=4)
        arm(p, [(-14, 35), (-6, 46), (24, 42)], "none")
        p.line([(17, 34), (27, 40)], DGREEN, 10.8)
        with p.at(31, 38, .92, rot=14):
            p.path("M0 -18C-4 -16 -6 -8 -7 2C-5 8 5 8 7 2C6 -8 4 -16 0 -18Z", SKIN, SKIN, 3)
            p.line([(0, -15), (0, 5)], BROWN, 1.8)


def gift(p, x, y, s=1):
    with p.at(x, y, s):
        p.curve("M0 -12C-12 -24 -14 -10 0 -12C12 -24 14 -10 0 -12", YELLOW, 3.4)
        p.rect(-13, -7, 26, 20, RED, 2)
        p.rect(-15, -12, 30, 8, DRED, 2)
        p.rect(-2.8, -12, 5.6, 25, YELLOW)


def pic_arigatou(p):
    with p.at(94, 50, .82, flip=True):
        body(p, OTHER, 52)
        head(p, "dot", "smile", dx=5, who=OTHER)
        arm(p, [(17, 34), (30, 40)], "flat", 0, OTHER)
    with p.at(26, 48, .98):
        body(p, bottom=52)
        head(p, "happy", "open")
        gift(p, 0, 39, .95)
        arm(p, [(-18, 34), (-25, 49), (-7, 48)], "fist", 0)
        arm(p, [(18, 34), (25, 47), (9, 40)], "fist", 180)
    heart(p, 58, 20, 10.5)


def oranges(n):
    def draw(p):
        for i, (x, y) in enumerate(((17, 32), (48, 32), (79, 32), (32.5, 62), (63.5, 62))):
            orange(p, x, y, 13.4, gray=i >= n)
    return draw


pic_ichi, pic_ni, pic_san, pic_yon, pic_go = (oranges(n) for n in range(1, 6))


def pic_doko(p):
    p.poly([(4, 48), (33, 40), (33, 82), (4, 90)], GREEN, 3)
    p.poly([(33, 40), (63, 48), (63, 90), (33, 82)], DGREEN, 3)
    p.poly([(63, 48), (92, 40), (92, 82), (63, 90)], GREEN, 3)
    p.curve("M8 78Q20 62 33 66", CREAM, 4)
    p.curve("M33 66Q50 74 63 64", OCHRE, 4)
    p.curve("M63 64Q76 56 88 68", CREAM, 4)
    pin(p, 48, 72, 1.65, RED, None)
    p.oval(48, 29, 16.5, 16.5, WHITE)
    question(p, 48, 27.5, .8, ORANGE)


def pic_un(p):
    with p.at(0, 0, 1.7):
        body(p, bottom=36)
        with p.at(0, 1.5):
            head(p, "happy", "open", dy=4)
    arrow(p, 50, -18, 50, 26, ORANGE, 7.5, 11, both=True)


def pic_sore(p):
    with p.at(8, 46, .84):
        body(p, bottom=52)
        head(p, "dot", "smile", dx=6)
        arm(p, [(16, 34), (33, 35)], "point", 4)
    with p.at(92, 46, .84, flip=True):
        body(p, OTHER, 52)
        head(p, "dot", "flat", dx=5, dy=2, who=OTHER)
        arm(p, [(16, 34), (22, 47), (30, 45)], "flat", 0, OTHER)
    ball(p, 67, 70, 10)


def cup(p, x, y, s=1):
    with p.at(x, y, s):
        steam(p, 0, -13)
        p.path("M-12 -9L12 -9L9.5 10L-9.5 10Z", BLUE, BLUE, 3)
        p.oval(0, -9, 12, 3.4, NAVY)
        p.oval(0, -8.8, 9.4, 2.2, GREEN)
        p.line([(-9.6, 1), (9.6, 1)], CREAM, 3.6)


def pic_douzo(p):
    with p.at(96, 50, .82, flip=True):
        body(p, OTHER, 52)
        head(p, "dot", "smile", dx=5, dy=2, who=OTHER)
    with p.at(22, 48, .92):
        body(p, bottom=50)
        head(p, "happy", "open", dx=5)
        arm(p, [(14, 33), (30, 38)], "none")
        cup(p, 43, 31, .92)
        arm(p, [(-12, 36), (-4, 48), (30, 45)], "flat", -6)
        p.oval(34, 34, 5, 5, SKIN)


def pic_iie(p):
    body(p, bottom=58)
    head(p, "closed", "flat", dx=-6, dy=1)
    for f in (True, False):
        with p.at(flip=f):
            p.line([(17, 35), (26, 55), (-15, 33)], GREEN, 15)
            p.line([(17, 35), (26, 55), (-15, 33)], DGREEN, 10.8)
            with p.at(-17, 32, rot=-150):
                palm(p, SKIN, 1)
            p.line([(-9, 36.6), (-12, 34.8)], DGREEN, 10.8)
    arrow(p, -24, -33, 24, -33, ORANGE, 7, 10, both=True)


def pic_sumimasen(p):
    with p.at(86, 48, .84):
        p.line([(-17, 34), (-29, 44), (-26, 30)], DGRAY, 10.8)
        body(p, OTHER, 54)
        back_head(p)
        p.curve("M-14 28L12 46M14 28L-12 46", GRAY, 4)
        p.line([(-22, 46), (22, 46)], GRAY, 4)
        p.oval(-26, 24, 5.6, 5.6, GRAY)
        p.line([(-42, 18), (-12, 18)], GRAY, 5)
        p.path("M-36 15L-34 4L-26 4L-24 15Z", GRAY)
    with p.at(18, 50, .9):
        body(p, bottom=50)
        head(p, "dot", "open", "up", dx=6)
        arm(p, [(-17, 34), (-31, 34), (-30, 14)], "palm", -92)
    p.curve("M41 47L47 44M42 54L49 54M41 61L47 64", ORANGE, 3.4)


def pic_kudasai(p):
    with p.at(94, 48, .84, flip=True):
        body(p, OTHER, 53)
        head(p, "dot", "smile", dx=5, dy=2, who=OTHER)
        arm(p, [(16, 34), (26, 46), (21, 30)], "fist", -90, OTHER)
    apple(p, 71, 60, 9)
    with p.at(20, 48, .9):
        body(p, bottom=50)
        head(p, "dot", "open", dx=6)
        arm(p, [(16, 33), (31, 35)], "flat", -6, thumb=-1)
        arm(p, [(-14, 36), (-4, 50), (26, 47)], "flat", -6, thumb=-1)


def islands(p, x, y, s):
    """pic_nihon의 열도. 가운데가 (x, y)."""
    source = (ART / "pictures/pic_nihon.svg").read_text()
    with p.at(x, y, s), p.at(-48, -47.5):
        for d in re.findall(r'<path d="([^"]+)"', source)[1:]:
            p.path(d, DGREEN, DGREEN, 1.1)


def pic_nihongo(p):
    p.poly([(36, 48), (54, 48), (32, 64)], BLUE, 4)
    p.rect(34, -2, 66, 60, BLUE, 14)
    p.rect(39, 3, 56, 50, WHITE, 10)
    islands(p, 67, 28, .92)
    with p.at(20, 62, .84):
        body(p, bottom=42)
        head(p, "dot", "open", dx=5, dy=-1)


def pic_hajimemashite(p):
    for x, who, f in ((22, ME, False), (82, YOU, True)):
        with p.at(x, 40, .92, flip=f):
            p.path("M-24 56L-26 38C-27 28 -20 24 -9 23L6 22C17 24 23 27 23 35L24 56Z", who.body)
            with p.at(0, 34, rot=13), p.at(0, -34):
                p.line([(0, 17), (0, 25)], who.skin, 12)
                head(p, "happy", "smile", dx=5, dy=3, who=who)
            arm(p, [(15, 36), (30, 42)], "none", 0, who)
    p.line([(49, 78.5), (54, 78.5)], SKIN, 9)
    p.oval(53.5, 78, 6.2, 6.2, SKIN)
    p.curve("M50 75L56 75.4M50 78.6L56 79M51 82L55.4 82.2", BROWN, 1.5)


def trophy(p, x, y, s=1):
    with p.at(x, y, s):
        p.curve("M-9 -10C-19 -11 -17 1 -7 1M9 -10C19 -11 17 1 7 1", YELLOW, 3.4)
        p.path("M-10 -14L10 -14C10 0 6 6 0 6C-6 6 -10 0 -10 -14Z", YELLOW, YELLOW, 2)
        p.line([(0, 6), (0, 13)], YELLOW, 5)
        p.rect(-9, 12, 18, 6, BROWN, 2)
        star(p, 0, -5.4, 5.4, LEMON)


def pic_sugoi(p):
    with p.at(88, 50, .8, flip=True):
        body(p, OTHER, 52)
        head(p, "dot", "smile", dx=4, who=OTHER)
        arm(p, [(17, 34), (28, 38), (28, 24)], "fist", -90, OTHER)
    trophy(p, 65, 47, 1.02)
    with p.at(22, 46, .98):
        body(p, bottom=48)
        head(p, "star", "open", "up", dx=2)
        sparkle(p, 25, -18, 5)
        sparkle(p, -26, -14, 5)
        arm(p, [(-18, 34), (-25, 46), (-6, 41)], "none")
        arm(p, [(18, 34), (25, 46), (9, 41)], "none")
        for f in (False, True):
            with p.at(8, 43, rot=16, flip=False) if not f else p.at(-8, 43, rot=-16, flip=True):
                p.line([(0, 2), (0, -7)], SKIN, 9)
                p.line([(-2.6, -8), (-2.6, -12)], SKIN, 3.6)
                p.line([(2, -8), (2, -12.4)], SKIN, 3.6)
        p.curve("M0 26L0 21M-13 27L-17 22M13 27L17 22", ORANGE, 3)


def pic_jikan(p):
    clock(p, 38, 38, 36, BLUE)
    with p.at(74, 66):
        d = "M-12 -24L12 -24C12 -8 3 -6 3 0C3 6 12 8 12 24L-12 24C-12 8 -3 6 -3 0C-3 -6 -12 -8 -12 -24Z"
        p.path(d, GLASS, BROWN, 4)
        p.path("M-9.6 -13L9.6 -13C7 -6 2 -5 0 0C-2 -5 -7 -6 -9.6 -13Z", ORANGE)
        p.path("M-10.5 23C-9 14 -3 12 0 10C3 12 9 14 10.5 23Z", ORANGE)
        p.line([(0, 0), (0, 12)], ORANGE, 1.6)
        p.line([(-15, -26), (15, -26)], BROWN, 7)
        p.line([(-15, 26), (15, 26)], BROWN, 7)


def hammer(p):
    """원점이 쥔 자리, 위(-y)가 머리."""
    p.line([(0, 8), (0, -24)], OCHRE, 5)
    p.rect(-12, -33, 22, 11, DGRAY, 3)
    p.rect(8, -31, 6, 7, GRAY, 2)


def pic_tsukuru(p):
    with p.at(30, 34, 1):
        body(p, bottom=56)
        head(p, "dot", "smile", dx=5, dy=3)
    p.rect(-4, 88, 114, 8, BROWN, 3)
    p.rect(60, 56, 38, 33, OCHRE, 2)
    p.poly([(54, 57), (79, 34), (104, 57)], DORANGE, 5)
    p.oval(79, 69, 6.4, 6.4, HAIR)
    p.line([(79, 81), (79, 82)], BROWN, 4)
    with p.at(30, 34, 1):
        arm(p, [(-16, 35), (-10, 50), (17, 46)], "fist", 0)
    with p.at(64, 24, 1, rot=38):
        hammer(p)
    with p.at(30, 34, 1):
        arm(p, [(16, 34), (33, 30), (34, -6)], "none")
        p.oval(34, -10, 6.4, 6.4, SKIN)


def pic_yasui(p):
    with p.at(56, 44):
        p.path("M-9 -26L-20 -22L-34 -6L-24 4L-18 -2L-18 34L18 34L18 -2L24 4L34 -6L20 -22L9 -26C6 -19 -6 -19 -9 -26Z", BLUE, BLUE, 3)
        p.curve("M-9 -26C-6 -18 6 -18 9 -26", NAVY, 3.4)
        p.curve("M9 -26Q14 -20 9 -9", DGRAY, 1.8)
        with p.at(8, -8, rot=82):
            tag(p, 38, 25, RED, WHITE)
            arrow(p, 15, 0, 30, 0, GREEN, 5, 7)
    with p.at(14, 58, .78):
        body(p, bottom=46)
        head(p, "happy", "open", dx=4)
    coin(p, 90, 82, 11)


def chair(p, gray=False):
    """원점이 앉는 자리 한가운데. 너비 40."""
    c, d = (GRAY, DGRAY) if gray else (RED, DRED)
    p.line([(-15, 6), (-17, 32)], d, 6)
    p.line([(15, 6), (17, 32)], d, 6)
    p.rect(-18, -38, 36, 38, c, 7)
    if gray:
        p.line([(-9, -28), (-9, -8)], d, 4)
        p.line([(0, -28), (0, -8)], d, 4)
        p.line([(9, -28), (9, -8)], d, 4)
    p.rect(-21, -3, 42, 12, d, 5)


def pic_iru(p):
    with p.at(14, 60, .92):
        chair(p, True)
    for i in range(10):  # 빈자리: 사람이 있어야 할 자리의 점선
        a = math.radians(36 * i)
        p.line([(14 + 15 * math.cos(a), 6 + 15 * math.sin(a)), (14 + 15 * math.cos(a + .24), 6 + 15 * math.sin(a + .24))], GRAY, 3)
    with p.at(70, 60, 1.16):
        chair(p)
    with p.at(70, 18, .92):
        for f in (-1, 1):
            p.line([(f * 9, 48), (f * 11, 56), (f * 11, 74)], NAVY, 13)
            p.line([(f * 11, 81), (f * 15, 81)], BROWN, 8)
        body(p, bottom=50)
        head(p, "happy", "open")
        arm(p, [(-18, 34), (-23, 46), (-13, 51)], "fist", 60)
        arm(p, [(18, 34), (32, 36), (33, 14)], "palm", -86, thumb=-1)


def pic_mou(p):
    p.line([(-20, 28), (-20, 96)], DGRAY, 5)
    p.oval(-20, 20, 12, 12, GRAY)
    p.rect(-27, 14, 14, 10, DGRAY, 3)
    with p.at(82, 28, .8):
        p.rect(-22, 26, 9, 14, DGRAY, 3)
        p.rect(13, 26, 9, 14, DGRAY, 3)
        p.rect(-27, -34, 54, 66, YELLOW, 8)
        p.rect(-20, -27, 40, 24, NAVY, 5)
        p.rect(-17.5, -24.5, 35, 19, GLASS, 3)
        p.rect(-27, 3, 54, 6, RED)
        p.rect(-23, 13, 9, 9, DRED, 3)
        p.rect(14, 13, 9, 9, DRED, 3)
        p.rect(-9, 14, 18, 8, CREAM, 2)
        p.rect(-29, 25, 58, 7, DGRAY, 3)
    for x, y, r in ((77, 71, 6), (66, 77, 5), (57, 83, 4)):
        p.oval(x, y, r, r, GRAY)
    with p.at(16, 43, .84):
        legs(p, 46, 12)
        body(p, bottom=48)
        head(p, "dot", "wavy", "worry", dx=6)
        arm(p, [(-17, 34), (-25, 46), (-22, 52)], "fist", 90)
        arm(p, [(16, 33), (32, 28)], "palm", -14, thumb=1)


def pic_dou(p):
    with p.at(0, 0, 1):
        body(p, bottom=60)
        head(p, "dot", "wavy", "up", dx=5, dy=-1, tilt=9)
        for f in (False, True):
            with p.at(flip=f):
                p.line([(18, 34), (31, 50), (20, 47)], DGREEN, 10.8)
        p.oval(0, 45, 17, 14, RED)
        p.curve("M-14 40Q0 28 13 41M-15 47Q-2 36 14 50M-10 55Q-6 38 6 33M-2 58Q0 44 12 38M-14 43Q-4 56 10 54", DRED, 2)
        p.curve("M-10 56C-20 66 -28 56 -33 63C-36 68 -27 71 -28 65", RED, 2.6)
        p.oval(18, 46, 6, 6, SKIN)
        p.oval(-18, 46, 6, 6, SKIN)
    question(p, 46, -4, 1.35)
    arrow(p, 41, 46, 54, 46, ORANGE, 6, 8)
    p.oval(74, 46, 13, 13, GRAY)  # 바라는 모양: 가지런히 감긴 실
    p.curve("M64 40Q74 47 84 40M62.4 46Q74 54 85.6 46M65 53Q74 60 83 53", DGRAY, 2.2)


def pic_yoku(p):
    body(p, bottom=62)
    head(p, "happy", "open", tilt=-4)
    for f in (False, True):
        with p.at(flip=f):
            p.line([(18, 34), (34, 46), (25, 50)], DGREEN, 10.8)
    p.rect(-24, 22, 48, 46, SKY, 3)
    p.rect(-21.5, 24.5, 43, 41, WHITE, 2)
    p.oval(0, 39, 10.5, 10.5, stroke=RED, w=4)
    for x in (-13, 0, 13):
        star(p, x, 58, 6.4, YELLOW)
    p.oval(24, 48, 5.6, 5.6, SKIN)
    p.oval(-24, 48, 5.6, 5.6, SKIN)


def pic_ooi(p):
    apple(p, 8, 78, 10, gray=True)
    for n, y in ((1, 20), (2, 39), (3, 58), (4, 77)):
        for i in range(n):
            apple(p, 68 + (i - (n - 1) / 2) * 21, y, 10.4)


def main():
    names = [n for n in globals() if n.startswith("pic_")]
    for name in sys.argv[1:] or names:
        p = Pen()
        globals()[name](p)
        folder = ART / ("waiting" if name in WAITING else "pictures")
        folder.mkdir(exist_ok=True)
        (folder / f"{name}.svg").write_text(p.svg())


if __name__ == "__main__":
    main()
