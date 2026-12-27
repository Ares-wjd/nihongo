#!/usr/bin/env python3
"""효과음(맞음, 틀림, 오늘 완료)을 만든다. 외부 소리 파일을 쓰지 않는다.

사용법(음을 고친 뒤):
    python3 tools/build-sounds.py

결과는 app/src/main/res/raw의 wav(44.1kHz, 16비트, 모노).
길이가 바뀌면 sound/Effects.kt의 Effect도 고친다(EffectTest가 비교한다).
"""
import array
import math
import pathlib
import sys
import wave

RAW = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/raw"
RATE = 44_100
PEAK = 0.4  # 전체에서 가장 큰 값
ATTACK = 0.005  # 커지는 시간(초)
END = 0.001  # 음이 끝날 때의 크기
PARTIALS = ((1, 1.0), (2, 0.25), (3, 0.08))  # (배음, 크기)

# (Hz, 시작 초, 길이 초)
SOUNDS = {
    "right": [(1047, 0, 0.16), (1568, 0.07, 0.24)],
    "wrong": [(440, 0, 0.16), (349, 0.1, 0.26)],
    "done": [(1047, 0, 0.3), (1319, 0.13, 0.3), (1568, 0.26, 0.35), (2093, 0.4, 0.7)],
}


def tone(hz, length, t):
    """음 하나의 [t]초 때 값. 5ms 동안 커지고 끝까지 지수로 줄어든다."""
    size = min(t / ATTACK, 1) * END ** (t / length)
    return size * sum(part * math.sin(2 * math.pi * hz * n * t) for n, part in PARTIALS)


def render(notes):
    samples = [0.0] * round(max(start + length for _, start, length in notes) * RATE)
    for hz, start, length in notes:
        first = round(start * RATE)
        for i in range(min(round(length * RATE), len(samples) - first)):
            samples[first + i] += tone(hz, length, i / RATE)
    scale = PEAK / max(map(abs, samples)) * 32_767
    return array.array("h", (round(s * scale) for s in samples))


RAW.mkdir(exist_ok=True)
for name, notes in SOUNDS.items():
    data = render(notes)
    if sys.byteorder == "big":
        data.byteswap()
    with wave.open(str(RAW / f"{name}.wav"), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        out.writeframes(data.tobytes())
    print(f"{name}: {len(data) / RATE:.3f}초")
