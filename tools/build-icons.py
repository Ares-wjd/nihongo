#!/usr/bin/env python3
"""하늘, 종이, 젤리 앱 아이콘의 그림을 만든다. 여백은 처음 아이콘(ic_launcher)을 그대로 쓴다.

사용법(그림을 고친 뒤):
    pip install fonttools==4.60.1
    python3 tools/build-icons.py

좌표는 적응형 아이콘의 108x108. 휴대폰은 가운데 72x72 안팎을 잘라 보여 준다.
に는 앱에 넣은 글꼴(app/src/main/res/font)의 윤곽을 정한 높이와 중심에 맞춘 것이다.
"""
import pathlib

from fontTools.misc.transform import Transform
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"


def number(value):
    return f"{value:.2f}".rstrip("0").rstrip(".")


def ni(font, height, x, y):
    """に의 윤곽. 그려진 부분의 높이가 [height], 그 가운데가 ([x], [y])."""
    glyphs = (loaded := TTFont(RES / "font" / f"{font}.ttf")).getGlyphSet()
    glyph = glyphs[loaded.getBestCmap()[ord("に")]]
    bounds = BoundsPen(glyphs)
    glyph.draw(bounds)
    left, bottom, right, top = bounds.bounds
    scale = height / (top - bottom)
    pen = SVGPathPen(glyphs, ntos=number)
    glyph.draw(TransformPen(pen, Transform(scale, 0, 0, -scale, x - scale * (left + right) / 2, y + scale * (top + bottom) / 2)))
    return pen.getCommands()


def circle(x, y, r):
    return f"M{number(x - r)},{number(y)}a{number(r)},{number(r)} 0 1,0 {number(2 * r)},0a{number(r)},{number(r)} 0 1,0 {number(-2 * r)},0Z"


def square(x, y, size, r):
    side = number(size - 2 * r)
    r = number(r)
    return f"M{number(x + float(r))},{number(y)}h{side}a{r},{r} 0 0,1 {r},{r}v{side}a{r},{r} 0 0,1 -{r},{r}h-{side}a{r},{r} 0 0,1 -{r},-{r}v-{side}a{r},{r} 0 0,1 {r},-{r}Z"


FULL = "M0,0H108V108H0Z"


def write(name, *paths):
    """[paths]는 (색, 윤곽[, 같은 색 선의 굵기])를 뒤에서 앞으로."""
    lines = ["<!-- tools/build-icons.py가 만든 파일. 직접 고치지 않는다. -->", '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">']
    for color, data, *stroke in paths:
        line = f' android:strokeColor="#FF{color}" android:strokeWidth="{stroke[0]}" android:strokeLineJoin="round"' if stroke else ""
        lines.append(f'    <path android:pathData="{data}" android:fillColor="#FF{color}"{line} />')
    (RES / "drawable" / f"{name}.xml").write_text("\n".join(lines + ["</vector>", ""]), "utf-8")


def main():
    # 하늘: 해 위에 に, 흰 구름, 맨 앞에 언덕
    clouds = "".join(circle(*c) for c in [(24, 80, 11), (38, 77, 9.5), (51, 81, 8.5), (64, 80, 8), (77, 77, 10), (90, 81, 10)])
    write("ic_launcher_sky_background", ("1F5FBF", FULL))
    write(
        "ic_launcher_sky_foreground", ("FFD35C", circle(54, 51, 26)), ("14284A", ni("zen_maru_gothic_bold", 28, 54, 49)),
        ("FFFFFF", clouds), ("FFFFFF", "M0,82H108V108H0Z"), ("7FBF86", "M0,91C18,83 36,84 54,87C72,90 88,86 108,80V108H0Z"),
    )

    # 종이: 겹친 동심원 물결을 윗줄부터. 한 줄 안의 원은 서로 겹치지 않는다.
    waves = [
        (color, "".join(circle(x + (9 if row % 2 else 0), 85 + 5 * row, r) for x in range(0, 109, 18)))
        for row in range(7) for r, color in [(9, "E7D3AC"), (7, "FAF3E4"), (5, "E7D3AC"), (3, "FAF3E4")]
    ]
    write("ic_launcher_paper_background", ("FAF3E4", FULL), *waves)
    write("ic_launcher_paper_foreground", ("B0341F", circle(54, 54, 29)), ("FAF3E4", ni("klee_one_semibold", 33, 54, 54), 1.6))

    # 젤리: 턱이 있는 둥근 네모
    write(
        "ic_launcher_jelly_background", ("FFD98A", FULL), ("FF7A5C", circle(25.5, 45, 3.5) + circle(41, 85, 2.8)),
        ("4BA3F5", circle(67, 23.5, 3)), ("3CC29A", circle(82.5, 64, 3.5)),
    )
    write("ic_launcher_jelly_foreground", ("4724A3", square(31, 34, 46, 14)), ("6A3FD6", square(31, 29, 46, 14)), ("FFFFFF", ni("zen_maru_gothic_bold", 29, 54, 52)))


if __name__ == "__main__":
    main()
