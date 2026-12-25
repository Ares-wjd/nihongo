#!/usr/bin/env python3
"""앱에 넣는 글꼴을 만든다: 쓸 글자만 남기고, 이름이 예약된 글꼴은 이름을 바꾼다.

- 기본 글꼴 Nihongo Sans: Pretendard JP. 한글과 일본어 모두.
- 테마 글꼴: Zen Maru Gothic(일본어), Gowun Batang(한글), Klee One(일본어), Jua(한글). 맡은 글자만 남긴다.

사용법(단어 파일에 새 글자가 생겨 테스트가 실패하면 다시 실행):
    pip install fonttools==4.60.1
    python3 tools/build-font.py

원본은 공식 저장소(orioncactus/pretendard의 고정한 태그, google/fonts의 ofl)에서만 받고 해시를 확인한다.
"Pretendard"는 예약된 이름이라 고친 글꼴에는 쓸 수 없다(SIL OFL 1.1, 전문은 THIRD_PARTY_NOTICES.md).
"""
import hashlib
import json
import pathlib
import urllib.request

from fontTools import subset
from fontTools.ttLib import TTFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = "https://raw.githubusercontent.com/orioncactus/pretendard/v1.3.9/packages/pretendard-jp/dist/public/static/PretendardJP-%s.otf"
FAMILY = "Nihongo Sans"
WEIGHTS = {
    "Regular": ("8e45c1999c941e8237e52c650c64667638cff1e50b9492c7b02ee1d380b7d06d", "nihongo_sans_regular"),
    "SemiBold": ("7cd2b757bd8b8db79b4b87c3b402aa62aca666b55ff50ae0799e14ece1942314", "nihongo_sans_semibold"),
    "ExtraBold": ("0e36574fc94ba635db62bb4277e828a08b146a81e47bcbd923b03183120f8751", "nihongo_sans_extrabold"),
}

THEME_SOURCE = "https://raw.githubusercontent.com/google/fonts/main/ofl/%s"
THEME_FONTS = {  # 원본: (해시, 만들 파일, 맡은 글자)
    "zenmarugothic/ZenMaruGothic-Medium.ttf": ("3cfdb98a13571ede17fcc769f5093a97c38b80a7b9b2ab754a26b4d822092b3b", "zen_maru_gothic_medium", "japanese"),
    "zenmarugothic/ZenMaruGothic-Bold.ttf": ("fe24426b9c8b5523a0146a8235c8674eccf0493af354a53ec895c3596d9eb745", "zen_maru_gothic_bold", "japanese"),
    "kleeone/KleeOne-SemiBold.ttf": ("b031ec426c23ca1143ef1f7d58bee7a79efe119ed654152f121c922202b303fd", "klee_one_semibold", "japanese"),
    "gowunbatang/GowunBatang-Regular.ttf": ("466c593e7147412e748af4856d5ad14709b5a860bdf62b9c2546f2c5874e9849", "gowun_batang_regular", "korean"),
    "gowunbatang/GowunBatang-Bold.ttf": ("dbfcaa646e5831e7478524924f02906f550285a5050699b4e38c9950b3ec4b94", "gowun_batang_bold", "korean"),
    "jua/Jua-Regular.ttf": ("769677aef240bfc3b9965f2b50748075bff885e6c6992fc591a3fb268279f898", "jua_regular", "korean"),
}


def is_japanese(char):
    """일본어 글꼴이 맡는 글자. 앱의 ui/theme/Fonts.kt와 같아야 한다."""
    return 0x3001 <= char <= 0x30FF or 0x31F0 <= char <= 0x31FF or 0x3400 <= char <= 0x9FFF or 0xFF01 <= char <= 0xFF60


def download(url, digest):
    data = urllib.request.urlopen(url).read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise SystemExit(f"{url}: 받은 파일이 정해 둔 것과 다름")
    return data


def wanted():
    """남길 글자."""
    chars = set()
    for first, last in [
        (0x20, 0x7E), (0xA0, 0xFF),  # 영문, 숫자, 문장 부호
        (0x2010, 0x2027), (0x2030, 0x203B), (0x20A9, 0x20A9), (0x2190, 0x2193), (0x2212, 0x2212),
        (0x3000, 0x303F), (0x3040, 0x30FF), (0x31F0, 0x31FF),  # 일본어 문장 부호, 가나
        (0x1100, 0x11FF), (0x3130, 0x318F), (0xAC00, 0xD7A3),  # 한글 자모, 한글 전체
        (0xFF01, 0xFF60), (0xFFE0, 0xFFE6),  # 전각
    ]:
        chars.update(range(first, last + 1))
    # JIS X 0208의 16~47구가 제1수준 한자다.
    for row in range(16, 48):
        for cell in range(1, 95):
            try:
                chars.add(ord(bytes([row + 0xA0, cell + 0xA0]).decode("euc_jp")))
            except UnicodeDecodeError:
                pass
    # 단어 파일에 나오는 글자는 수준과 상관없이 모두.
    for word in json.loads((ROOT / "words/data/words.json").read_text("utf-8"))["words"]:
        chars.update(map(ord, json.dumps(word, ensure_ascii=False)))
    return chars


def rename(font, style):
    names = font["name"]
    postscript = f"{FAMILY.replace(' ', '')}-{style.replace(' ', '')}"
    version = names.getDebugName(5).split(";")[0]
    values = {1: f"{FAMILY} {style}".replace(" Regular", ""), 2: "Regular", 3: f"{version};{postscript}", 4: f"{FAMILY} {style}", 6: postscript, 16: FAMILY, 17: style}
    for record in list(names.names):
        if record.nameID in values or record.nameID > 17:
            names.removeNames(nameID=record.nameID)
    for name_id, value in values.items():
        names.setName(value, name_id, 3, 1, 0x409)
    names.setName("Subset of an OFL font with its reserved name removed. See tools/build-font.py in the app repository.", 10, 3, 1, 0x409)
    cff = font["CFF "].cff
    cff.fontNames = [postscript]
    top = cff.topDictIndex[0]
    top.FullName, top.FamilyName = f"{FAMILY} {style}", FAMILY


def reduce(data, chars, target, change=lambda font: None, hinting=False):
    """[chars]만 남긴 글꼴을 [target]에 쓴다."""
    original = ROOT / "build/font" / target
    original.parent.mkdir(parents=True, exist_ok=True)
    original.write_bytes(data)
    options = subset.Options()
    # 한자는 늘 일본식 모양으로 쓰므로 언어에 따라 모양을 바꾸는 기능(locl)은 뺀다.
    options.layout_features = ["kern", "mark", "mkmk", "ccmp"]
    options.name_IDs = ["*"]
    options.name_languages = [0x409]
    options.notdef_outline = True
    options.recalc_timestamp = False
    options.hinting = hinting
    font = subset.load_font(str(original), options)
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=chars)
    subsetter.subset(font)
    change(font)
    path = ROOT / "app/src/main/res/font" / target
    path.parent.mkdir(parents=True, exist_ok=True)
    subset.save_font(font, str(path), options)
    print(f"{target}: {path.stat().st_size // 1024}KB, 글자 {len(TTFont(path).getBestCmap())}개")


def main():
    chars = wanted()
    for style, (digest, output) in WEIGHTS.items():
        reduce(download(SOURCE % style, digest), chars, f"{output}.otf", lambda font: rename(font, style), hinting=True)
    parts = {"japanese": {c for c in chars if is_japanese(c)}, "korean": {c for c in chars if not is_japanese(c)}}
    for source, (digest, output, part) in THEME_FONTS.items():
        reduce(download(THEME_SOURCE % source, digest), parts[part], f"{output}.ttf")


if __name__ == "__main__":
    main()
