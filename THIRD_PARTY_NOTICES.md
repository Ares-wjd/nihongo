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

## 단어 자료
`words/data`의 단어 자료(고유 번호, 표기, 가나, 뜻, 순서)는 여러 자료를 합치고 고쳐서 만들었으며 CC BY-SA 4.0(https://creativecommons.org/licenses/by-sa/4.0/)으로 제공함. 자료마다의 출처와 라이선스는 `words/data/sources.txt`에 있고 앱의 출처 화면에도 그대로 나옴. 예문은 아래 Tatoeba 절.

## TUBELEX
단어의 빈도를 볼 때 씀(https://github.com/naist-nlp/tubelex). 원래 자료는 저장소와 앱에 없음.

```
BSD 3-Clause License

Copyright (c) 2022-4, Adam Nohejl
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

3. Neither the name of the copyright holder nor the names of its
   contributors may be used to endorse or promote products derived from
   this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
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

## 테마 글꼴
google/fonts(https://github.com/google/fonts 의 `ofl`)에서 받아 쓸 글자만 남긴 글꼴(`tools/build-font.py`). 예약된 이름이 없어 이름은 그대로. 모두 SIL Open Font License 1.1을 따르며(전문은 아래 Nihongo Sans 절에 있음), 글꼴만 따로 팔 수 없음.

- Zen Maru Gothic: Copyright 2021 The Zen Maru Gothic Project Authors (https://github.com/googlefonts/zen-marugothic)
- Klee One: Copyright 2020 The Klee Project Authors (https://github.com/fontworks-fonts/Klee)
- Gowun Batang: Copyright 2021 The Gowun Batang Project Authors (https://github.com/yangheeryu/Gowun-Batang)
- Jua: Copyright 2018 The Jua Project Authors

## 글꼴 Nihongo Sans
Pretendard JP 1.309(공식 저장소 https://github.com/orioncactus/pretendard 의 v1.3.9)에서 쓸 글자만 남기고, 예약된 이름을 Nihongo Sans로 바꾼 글꼴(`tools/build-font.py`). 원래 글꼴과 같은 SIL Open Font License 1.1을 따르며, 글꼴만 따로 팔 수 없음.

```
Copyright (c) 2021, Kil Hyung-jin (https://github.com/orioncactus/pretendard),
with Reserved Font Name 'Pretendard'.

Copyright 2014-2021 Adobe (http://www.adobe.com/),
with Reserved Font Name 'Source'.
Source is a trademark of Adobe in the United States and/or other countries.

Copyright (c) 2016 The Inter Project Authors (https://github.com/rsms/inter),
with Reserved Font Name 'Inter'.

Copyright 2021 The M+ FONTS Project Authors (https://github.com/coz-m/MPLUS_FONTS),
with Reserved Font Name 'M PLUS 1'.

This Font Software is licensed under the SIL Open Font License, Version 1.1.
This license is copied below, and is also available with a FAQ at:
https://scripts.sil.org/OFL


-----------------------------------------------------------
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007
-----------------------------------------------------------

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide
development of collaborative font projects, to support the font creation
efforts of academic and linguistic communities, and to provide a free and
open framework in which fonts may be shared and improved in partnership
with others.

The OFL allows the licensed fonts to be used, studied, modified and
redistributed freely as long as they are not sold by themselves. The
fonts, including any derivative works, can be bundled, embedded, 
redistributed and/or sold with any software provided that any reserved
names are not used by derivative works. The fonts and derivatives,
however, cannot be released under any other type of license. The
requirement for fonts to remain under this license does not apply
to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright
Holder(s) under this license and clearly marked as such. This may
include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the
copyright statement(s).

"Original Version" refers to the collection of Font Software components as
distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,
or substituting -- in part or in whole -- any of the components of the
Original Version, by changing formats or by porting the Font Software to a
new environment.

"Author" refers to any designer, engineer, programmer, technical
writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining
a copy of the Font Software, to use, study, copy, merge, embed, modify,
redistribute, and sell modified and unmodified copies of the Font
Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components,
in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,
redistributed and/or sold with any software, provided that each copy
contains the above copyright notice and this license. These can be
included either as stand-alone text files, human-readable headers or
in the appropriate machine-readable metadata fields within text or
binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font
Name(s) unless explicit written permission is granted by the corresponding
Copyright Holder. This restriction only applies to the primary font name as
presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font
Software shall not be used to promote, endorse or advertise any
Modified Version, except to acknowledge the contribution(s) of the
Copyright Holder(s) and the Author(s) or with their explicit written
permission.

5) The Font Software, modified or unmodified, in part or in whole,
must be distributed entirely under this license, and must not be
distributed under any other license. The requirement for fonts to
remain under this license does not apply to any document created
using the Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are
not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT
OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE
COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL
DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM
OTHER DEALINGS IN THE FONT SOFTWARE.
```

## 포니테일
`.claude/rules/ponytail.md`는 포니테일의 `AGENTS.md`(커밋 c018488)를 옮긴 것. 개발할 때만 쓰는 지시문이며 앱에는 들어가지 않음.
https://github.com/DietrichGebert/ponytail

바꾼 내용:
- 맨 위에 적용할 파일(`paths`)과 "CLAUDE.md, docs/plan.md와 부딪히면 그쪽을 따른다."를 더함
- 답을 끝내는 방법을 적은 문장(End your reply with ...)을 이 저장소의 응답 규칙에 맞게 바꿈
- 맨 끝의 괄호 문장(Yes, this file also applies ...)을 뺌

```
MIT License

Copyright (c) 2026 DietrichGebert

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
