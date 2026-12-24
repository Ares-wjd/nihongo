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
  - 가상 사용(정답률 90%, 카드 15초·문제 10초 가정, 180일): 하루 평균 9.6분, 최대 11분, 시작한 단어 1,036~1,083개
  - 14일 쉬고 돌아온 날: 복습 199개, 39분. 다음 날부터 9~12분

## 다음 할 일
- 3단계(카드와 문제 5종 화면, 소리, 다크 모드) 또는 1단계(넣을 단어가 정해지면). 사용자 지시 대기
- 3단계에서 연결할 것: `WordCatalog`에 실제 단어 데이터, `StudyEngine`은 백그라운드 스레드에서 호출

## 미결정
- 넣을 단어 목록
