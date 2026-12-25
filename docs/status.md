# 현재 상태 (인수인계)
> 메인 채팅이 종료 전에 갱신. 새 메인 채팅은 이 파일부터 읽음.

## 완료
- 큰 틀 계획 확정 → `docs/plan.md`
- 채팅 체계·CLAUDE.md·Skills(chat-start, chat-close, task-spec, task-verify)·Hooks(CLAUDE.md 글자 수, 비밀 파일 커밋 차단) 구성
- 작업 방식 변경: 코딩N·기능N 채팅을 열지 않고 메인 채팅에서 단계별로 직접 작업
- 브랜치 방식 확정: 채팅 종료 시 PR → 채팅이 `main`에 직접 병합
- 0단계 결정(패키지·SDK·버전·CI·서명) → `docs/plan.md` 스택 절
- 코딩1 확인 완료: 빈 Compose 앱, `ci.yml`(main CI 녹색), `release.yml`, `docs/signing.md`. 세부 `docs/tasks/코딩-1.md`
- 서명 키 생성·백업·Secrets 4개 등록 완료(사용자). 첫 릴리스 `v0.1.0` 성공(서명 APK 첨부), 실기기 설치·실행 확인 → **로드맵 0단계 완료**
- 이 세션은 태그 푸시가 막혀 있음 → 릴리스는 Actions Release 수동 실행(`workflow_dispatch`, 버전 입력)으로 진행
- 부가 기능 확정(통계·이번 주 공부한 날·단어 목록·알림·다크 모드) → `docs/plan.md`
- 학습 방식 재결정(하루 규칙, 문제 비율, 정답·오답, 유형별 규칙, 소리, 로드맵) → `docs/plan.md`. 숙련도 단계·무한 모드·스테이지 모드·하루 신규 상한·연속 학습일은 폐기
- 응답 규칙 추가: 작업 끝난 응답은 짧게, 마지막 줄 `완료.`/`미완료: <이유>`
- **로드맵 2단계 완료**: DB·FSRS·하루 규칙·문제 순서(화면 없음)
  - `study/`: `StudyConfig`(숫자 모음), `Fsrs`, `WordScheduler`(날짜·시기), `DayRules`, `QuestionPicker`(유형 비율), `StudySession`(문제 순서), `StudyEngine`(화면이 부르는 입구)
  - `data/StudyDatabase.kt`: Room 저장. DB 구조는 `app/schemas/`에 기록
  - 가상 사용(정답률 90%, 카드 15초·문제 10초 가정, 180일): 하루 평균 9.6분, 최대 11.3분, 시작한 단어 1,050~1,079개
  - 복습 규칙 수정: 하루 몫 복습 상한과 이어서 복습, 간격 상한 365일, 이미 알아요 5~15일 분산, 자동 백업 제외
  - 14일 쉬고 돌아옴: 밀린 복습 196개를 5일에 나눠 끝냄(하루 13.4, 13.1, 13.1, 13.1, 8.8분). 첫 복습과 틀린 단어는 모두 다음 날 나옴
  - 10년(단어 2,000개): 하루 평균 3.7분, 최대 11.3분
  - 10년(단어 20,000개): 평균 11.5분, 최대 15.4분, 시작한 단어 8,464개. 약 5,000개부터 복습이 하루 몫을 넘기 시작해 밀린 복습이 최대 267개
- **로드맵 1단계 완료(시험판)**: 기초 회화 단어 200개, 묶음 67개, 순서 스크립트, 자동 검사 → `docs/words.md`
  - 예문: Tatoeba 197개, 직접 쓴 것 3개(いただきます, 七, こんばんは)
  - 앱은 `AppGraph.store`를 열 때 `prepareFor`(판)와 `applyCorrections`(정정)를 차례로 부름
- **단어 그림 첫 묶음 30장 완료**(뺀 단어 없음) → `docs/pictures.md`, 모음 `docs/pictures.png`. 도구는 `pictures/` 모듈. 화면에는 아직 연결하지 않음
- **뜻 쓰기 채점·오답 설명**(화면 없음): `MeaningJudge`(판정과 설명), `MeaningTyping`(기회 두 번), Rating에 HARD, 목록에 없던 답 저장. 비슷한말 94개, 다른 형태 62단어 → `docs/plan.md`, `docs/words.md`
- **문제 화면(화면 1/3)**: 카드, 문제 5종, 답 화면, 소리, 밝음/어두움
  - `QuizMaker`(보기와 타일), `ui/study/`(`StudyModel`이 순서와 채점을 화면에 옮김), `sound/AndroidSpeaker`, `AppGraph`(함께 쓰는 것)
  - 화면 시험은 Robolectric으로 하고, 그린 화면을 `app/build/screens`에 남김. 실기기에서는 아직 확인하지 않음
- **하루 흐름과 나머지 화면(화면 2/3)**: 메뉴 3개, 오늘, 오늘 완료, 못 들어요, 자유 연습, 단어장, 기록, 설정, 출처, 업데이트
  - `ui/app/`(`AppModel`이 화면 이동과 값 읽기), `study/PracticeSession`, `data/AppUpdate`(인터넷을 쓰는 유일한 곳)
  - `StudyViewModel`은 `StudyModel`로 바꿈(공부 한 번에 하나). 남긴 듣기는 `postponed_listening`, 고른 방식은 `listening_day`, 메모는 `word_memo` 표
  - 실기기에서 확인할 것: 소리와 속도, 한국어 자판, 글꼴, 업데이트 받기와 설치 화면

- **단어 정정, 큰 단어 파일, 확인(화면 3/3)**
  - `study/Corrections.kt`, `relearn_word` 표, `WordCheck`의 정정 검사
  - 단어 원본을 `words/data`로 옮기고 앱에는 `WordPack`(빌드할 때 만듦)을 넣음
  - 24,000개 측정(개발용 PC, 가짜 단어): 여는 시간 0.8초 → 0.05~0.12초, 메모리 74MB → 14MB, 고르기 문제 하나 22~39ms → 3~12ms, 검색 0.4~22ms. 모두 배운 뒤 오늘 화면 0.16초. 실기기에서는 재지 못함. `LargeWordsTest`가 계속 잼
  - 확인한 것(테스트): 가장 큰 글자(2배)와 작은 화면에서 버튼, 답하기 전 그림, 껐다 켜기, 음성 없음, 인터넷 없음. 화면 사진 `docs/screens.png`
  - 寝る 그림을 옆에서 본 침대와 달로 교체(뜻 맞히기, 화풍 점검 통과)
- **v0.2.0 배포(시험판), 로드맵 3단계와 4단계 완료**: 화면 사진을 다른 Claude가 두 번 점검. 0.1.0과 서명 키가 같고 versionCode 1 → 2라 그대로 위에 설치됨
  - 버전 번호 규칙 → `docs/plan.md` 스택 절
  - **이제부터 DB 구조를 바꾸면 마이그레이션과 테스트가 꼭 필요**(`ReleasedDatabaseTest`)
- **가나 쓰기**(v0.3.1): `ink/`(인식기 인터페이스와 ML Kit), `study/KanaCandidates`(후보 규칙), `ui/study/WriteBody`
  - DB 구조는 바뀌지 않음. 인식은 가짜 인식기로만 시험함
  - APK 7.6MB → 21.4MB(인식 라이브러리. 휴대폰용 arm64, arm32만 넣음). 인식 자료 약 15MB는 따로 받음
  - 실기기에서 볼 것: 인식이 잘 되는지(작은 글자, 점, 가타카나), 0.7초가 알맞은지, 자료 받기와 지우기, 받은 뒤 비행기 모드, 쓰는 동안 화면이 밀리지 않는지

- **드라이브 저장**(v0.3.1): `backup/`, 설정의 구글 드라이브 칸 → `docs/plan.md` 드라이브 저장 절, 등록은 `docs/drive.md`
  - 가짜 드라이브와 가짜 휴대폰 여러 대로 시험(끊김, 반쯤 올라간 파일, 망가진 파일, 두 폰, 빈 폰, 로그인 만료, 옛 형식, 새 형식, 시험판과 정식판). 실제 구글 로그인과 드라이브는 등록 전이라 시험하지 못함
  - DB 구조는 바뀌지 않음(버전 1). APK 21.6MB
  - DB 구조를 바꾸는 판부터는 `StudyDatabase.VERSION`을 올리면 드라이브의 옛 기록도 같은 마이그레이션으로 읽힘

- **고칠 것 1**(v0.3.1): 화면 모드 고르기, 가나로 답할 때의 다른 읽기와 같은 뜻의 단어, 작은 화면의 가나 쓰기, 자유 연습의 가나 쓰기, 못 듣는 날의 소리, 받아 둔 업데이트 이어서 설치
  - 다른 읽기: 家 うち, 七 しち, 四 し, 九 く, 何 なん. 비슷한말: 一 한, 四 네

- **전체 디자인과 앱 아이콘**(v0.3.1): 색, 글꼴, 부품을 새로 만들고 모든 화면에 적용 → `docs/plan.md` 디자인 절
  - 문구와 동작, DB는 그대로. `ui/common/Common.kt`에 직접 그린 부품이 모두 있음
  - APK 21.6MB → 26.1MB(글꼴 3개. 압축 전 약 5.9MB, `app/src/main/res/font`). 단어를 더해 글자가 빠지면 `tools/build-font.py`를 다시 실행

- **복습 규칙 화면**(v0.3.1): 설정 → 복습 규칙. `study/ReviewRules`, `ui/app/RulesScreen`. 규칙을 바꾸면 숫자는 저절로 바뀌고, 문장은 `RulesScreen`에서 고침

- **v0.3.1 배포(시험판)**: 가나 쓰기, 드라이브 저장, 고칠 것 1, 전체 디자인과 아이콘, 복습 규칙 화면
  - 바뀐 화면은 다른 Claude가 점검(막을 문제 없음), 테스트 263개와 `main` CI 통과 뒤 Release 실행 #3
  - 배포한 APK를 0.2.0과 비교: 서명 키 같음, versionCode 2 → 3, DB 구조 번호 같음(버전 1). 0.2.0 구조로 만든 기록이 그대로 열리는 테스트 통과. 실기기에 설치해 보지는 못함
  - 26.2MB, arm64와 arm32만. 드라이브 저장은 Google Cloud 등록 전이라 아직 연결되지 않음

- **예문 소리, 가나, 눌러서 뜻 보기**(배포 전, `main`에만): `ui/study/ExampleText`, 자료는 `words.json`의 `example.chunks` → `docs/words.md` 예문의 덩어리, `docs/plan.md` 화면 절
  - 200개를 모두 채우고 다른 Claude가 두 번 검사. 코드 검사는 `WordCheck`

- **매일 알림**(배포 전, `main`에만): `remind/Reminder`(알람과 알림), `ui/app/ReminderSection` → `docs/plan.md` 부가 기능
  - 실기기에서 볼 것: 앱을 닫아 둔 채 정한 시각에 오는지, 재부팅 뒤에도 오는지, 배터리 절약이 강한 휴대폰에서 얼마나 늦는지

- **짝 맞추기**(배포 전, `main`에만): 자유 연습에서 고름. `study/MatchGame`(규칙), `ui/app/MatchScreen` → `docs/plan.md` 자유 연습

- **비율 자동 조정**(배포 전, `main`에만): `study/Ratios`(규칙), 저장은 `data/Settings` → `docs/plan.md` 비율 자동 조정. DB 구조는 그대로(버전 1)

- **단어만 따로 업데이트**(배포 전, `main`에만): `words/dist`(받을 단어와 안내표), `data/WordStore`(고르기와 넣기), `data/WordUpdate`(받기) → `docs/words.md`, `docs/plan.md` 설치·업데이트
  - `dataVersion` 2. 매달 저절로 만드는 작업은 1.0.0 때

- **테마 네 개**(배포 전, `main`에만): 여백, 하늘(기본), 종이, 젤리 → `docs/plan.md` 디자인 절, 사진 `docs/themes.png`
  - 값은 `ui/theme/Look.kt`, 글꼴은 `ui/theme/Fonts.kt`, 배경 그림은 `ui/common/Scenery.kt`. 화면을 고치면 네 테마에 함께 적용됨
  - 테마 글꼴 6개가 APK를 약 6.5MB 늘림. 0.3.1의 26.2MB에서 네 기능과 테마를 더해 32.8MB
  - 실기기에서 볼 것: 테마를 바꿀 때와 스크롤할 때 끊기지 않는지, 글꼴이 고르게 보이는지

## 다음 할 일
- 사용자: v0.3.1 실기기 확인(기록이 이어지는지, 가나 쓰기 인식, 소리, 아이콘과 글꼴, 자판이 열린 화면), Google Cloud 등록(`docs/drive.md`)
- 테마 네 개, 모두 병합되면 0.4.2 배포

## 미결정
- v1.0.0에 넣을 나머지 단어(전체 22,995개)
- 그림 후보 중 아직 안 그린 24개
