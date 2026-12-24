# nihongo
1인용 일본어 단어 학습 Android 앱. 공개 저장소(포트폴리오).

## 채팅 체계
- 첫 메시지 "이 채팅은 메인 채팅이야" → `chat-start` 스킬 실행.
- 메인 채팅에서 계획·결정·코딩을 단계별로 직접 진행. 코딩N·기능N 채팅은 따로 열지 않음(`task-spec`, `task-verify` 스킬 사용 안 함).
- 큰 틀이 끝나면 `chat-close`. 새 메인 채팅 안내는 첫 프롬프트를 코드블록으로 제시.

## 문서
- `docs/plan.md` 확정 결정·로드맵
- `docs/status.md` 현재 상태·다음 할 일(인수인계)
- `docs/chats.md` 채팅 목록
- `docs/words.md` 단어 파일 형식·번호·고치는 법
- `docs/pictures.md` 단어 그림 방식·확인 순서
- `docs/tasks/` 이전 작업 채팅 기록

## 응답 규칙
- 미사여구·인사·칭찬·중복 요약 금지. 내용은 줄이지 말고 표현만 압축.
- 한국어로 답변.
- 작업 끝난 응답: 결론 먼저, 작업 내역은 핵심 3줄 이내(세부는 docs에). 마지막 줄에 `완료.` 또는 `미완료: <이유>`, 사용자가 할 일이 있으면 그 줄에 함께.
- 사용자가 직접 할 작업(키·Secrets·설치 등): 한 번에 한 단계만 자세히 안내, 사용자가 했다고 하면 다음 단계.

## 규칙
- 이 파일 2000자 이하 유지(훅이 검사). 상세 내용은 docs로.
- 서명 키·인증 정보(*.jks, *.keystore, key.properties, 서비스 계정 json) 커밋 금지.
- 스택: Kotlin + Jetpack Compose, Room, FSRS, GitHub Actions/Releases.
