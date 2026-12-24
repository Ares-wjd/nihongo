# 외부 저작물 고지

## py-fsrs 6.3.4
`study/Fsrs.kt`의 FSRS-6 식과 기본값, `study/WordScheduler.kt`의 간격 범위 식은 py-fsrs를 따라 Kotlin으로 옮김.
https://github.com/open-spaced-repetition/py-fsrs

```
MIT License

Copyright (c) 2022 Open Spaced Repetition

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

```

## Tatoeba
`words/data/words.json`의 예문 중 출처가 `tatoeba`인 일본어 문장은 Tatoeba(https://tatoeba.org)에서 고른 것이며 고치지 않음.
라이선스는 CC BY 2.0 FR(https://creativecommons.org/licenses/by/2.0/fr/). 문장마다 번호와 작성자를 파일에 함께 적음. 한국어 번역은 이 저장소에서 직접 씀.

## ML Kit Digital Ink Recognition 19.0.0
가나 손글씨 인식에 씀. 구글의 ML Kit 이용 약관(https://developers.google.com/ml-kit/terms)을 따름.
- 쓴 획과 인식 결과는 기기 안에서만 처리됨. ML Kit는 기기 정보, 앱 정보, 성능과 사용 통계를 구글에 보냄(https://developers.google.com/ml-kit/android-data-disclosure).
- 앱은 설정에서 인식 자료 받기를 누른 뒤에만 ML Kit를 켬. 인식 자료(약 15MB)는 구글 서버에서 받으며 저장소와 APK에는 없음.
- ML Kit 안에 든 오픈 소스의 고지는 라이브러리(digital-ink-recognition-19.0.0.aar)의 `third_party_licenses.txt`에 있음.

ML Kit와 함께 들어오는 라이브러리:
- Android Software Development Kit License(https://developer.android.com/studio/terms): play-services-base 18.5.0, play-services-basement 18.9.0, play-services-tasks 18.2.0
- Apache License 2.0(https://www.apache.org/licenses/LICENSE-2.0): AndroidX WorkManager 2.7.0, transport-api 2.2.1, transport-backend-cct 2.3.3, transport-runtime 2.2.6, firebase-annotations 16.0.0, firebase-components 16.1.0, firebase-encoders 16.1.0, firebase-encoders-json 17.1.0, listenablefuture 1.0, OkHttp 3.12.1, Okio 2.0.0, javax.inject 1, JSpecify 1.0.0

## Google Play services Auth 22.0.0
구글 드라이브 연결에 씀. play-services-auth 22.0.0과 함께 들어오는 play-services-auth-base 18.0.10, play-services-auth-api-phone 18.0.2, play-services-fido 20.0.1은 Android Software Development Kit License(https://developer.android.com/studio/terms), kotlinx-coroutines-play-services 1.8.0은 Apache License 2.0.
