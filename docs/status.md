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
  - 앱은 `WordBook.load`로 단어 파일을 읽고, 열 때 `StudyStore.prepareFor(edition)`을 먼저 불러야 함(3~4단계에서 연결)
- **단어 그림 첫 묶음 30장 완료**(뺀 단어 없음) → `docs/pictures.md`, 모음 `docs/pictures.png`. 도구는 `pictures/` 모듈. 화면에는 아직 연결하지 않음
- **뜻 쓰기 채점·오답 설명**(화면 없음): `MeaningJudge`(판정과 설명), `MeaningTyping`(기회 두 번), Rating에 HARD, 목록에 없던 답 저장. 비슷한말 92개, 다른 형태 62단어 → `docs/plan.md`, `docs/words.md`
- **문제 화면(화면 1/3)**: 카드, 문제 5종, 답 화면, 소리, 밝음/어두움
  - `QuizMaker`(보기와 타일), `ui/study/`(`StudyModel`이 순서와 채점을 화면에 옮김), `sound/AndroidSpeaker`, `AppGraph`(함께 쓰는 것)
  - 화면 시험은 Robolectric으로 하고, 그린 화면을 `app/build/screens`에 남김. 실기기에서는 아직 확인하지 않음
- **하루 흐름과 나머지 화면(화면 2/3)**: 메뉴 3개, 오늘, 오늘 완료, 못 들어요, 자유 연습, 단어장, 기록, 설정, 출처, 업데이트
  - `ui/app/`(`AppModel`이 화면 이동과 값 읽기), `study/PracticeSession`, `data/AppUpdate`(인터넷을 쓰는 유일한 곳)
  - `StudyViewModel`은 `StudyModel`로 바꿈(공부 한 번에 하나). 남긴 듣기는 `postponed_listening`, 고른 방식은 `listening_day`, 메모는 `word_memo` 표
  - DB는 아직 배포 전이라 버전 1 그대로 구조를 바꿈. v0.2.0을 낸 뒤에는 버전을 올리고 옮기는 코드가 필요
  - 실기기에서 확인할 것: 소리와 속도, 한국어 자판, 글꼴, 업데이트 받기와 설치 화면

## 다음 할 일
- 화면 3/3 지시 → v0.2.0

## 미결정
- v0.3.0에 넣을 나머지 단어(전체 약 18,000개)
- 그림 후보 중 아직 안 그린 24개
