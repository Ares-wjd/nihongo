# 구글 드라이브 저장
학습 기록을 사용자의 구글 드라이브 안 앱 전용 폴더에 저장. 규칙은 `docs/plan.md` 드라이브 저장 절.

- 로그인: 구글이 권하는 AuthorizationClient(`play-services-auth`). 권한은 `https://www.googleapis.com/auth/drive.appdata` 하나. 앱이 만든 파일만 보이고 다른 파일은 볼 수 없음.
- 앱은 패키지 이름과 서명 키의 SHA-1로만 확인됨. **클라이언트 비밀 값, API 키, json 파일이 필요 없고 저장소나 앱에 넣을 값도 없음.**
- 접근 토큰은 쓸 때마다 구글 플레이 서비스에서 받아 메모리에만 둠.
- 코드: `backup/`(`Backup`이 규칙, `DriveFolder`가 통신, `DriveLogin`이 로그인, `BackupFile`이 파일 형식).

## 등록에 필요한 값
| 항목 | 값 |
|---|---|
| 패키지 이름 | `io.github.ares_wjd.nihongo` |
| 배포용 서명 키의 SHA-1 | `4C:7C:2F:C2:36:8B:AD:B4:9D:BE:D5:54:27:D7:53:8E:90:1C:50:BB` |
| 권한(scope) | `https://www.googleapis.com/auth/drive.appdata` |

SHA-1은 서명 인증서의 지문이라 공개해도 됨. 배포한 APK만 있으면 누구나 확인할 수 있고, 키 파일이나 비밀번호는 필요 없음. 직접 확인하는 방법:
1. [릴리스](https://github.com/Ares-wjd/nihongo/releases)에서 APK를 받음.
2. Android SDK의 `build-tools`에 있는 `apksigner`로 봄. `certificate SHA-1 digest`가 위 값과 같아야 함(콜론과 대소문자는 달라도 됨).
```bash
apksigner verify --print-certs nihongo-0.2.0.apk
```
`keytool -printcert -jarfile`은 이 APK에 쓰인 서명 방식(v2)을 읽지 못함.

## 등록 순서
Google Cloud Console(https://console.cloud.google.com)에서 한 번만. 비용 없음. 메뉴 이름은 바뀔 수 있음.
1. 위쪽 프로젝트 목록에서 **새 프로젝트**. 이름은 `nihongo`.
2. **API 및 서비스 → 라이브러리**에서 `Google Drive API`를 찾아 **사용**.
3. **Google 인증 플랫폼(OAuth 동의 화면) → 시작하기**. 앱 이름 `nihongo`, 지원 이메일은 자기 메일, 대상은 **외부**, 연락처는 자기 메일.
4. **데이터 액세스 → 범위 추가**에서 위 표의 권한 하나만 넣고 저장. 민감하지 않은 권한으로 분류됨.
5. **클라이언트 → 클라이언트 만들기**. 유형은 **Android**, 패키지 이름과 SHA-1은 위 표의 값. 만든 뒤 나오는 값이나 파일은 받지 않아도 됨.
6. 게시하기 전에 **브랜딩**에 아래 셋을 넣고 저장함(2026-12-26 등록 완료). 두 페이지는 `docs/index.html`과 `docs/privacy.html`이므로 지우거나 옮기지 않음.
   - 승인된 도메인: `ares-wjd.github.io`
   - 홈페이지: `https://ares-wjd.github.io/nihongo/`
   - 개인정보처리방침: `https://ares-wjd.github.io/nihongo/privacy.html`

   그다음 **대상**에서 **앱 게시**로 프로덕션으로 바꿈. 테스트 상태로 두면 허락이 7일마다 풀리고, 테스트 사용자에 자기 계정을 따로 넣어야 함.
7. 폰에서 배포한 앱의 설정 → 구글 드라이브 연결. 계정을 고르고 허락하면 됨. 등록이 퍼지는 데 몇 분 걸릴 수 있음.

Actions가 서명한 배포판만 됨. 직접 빌드한 디버그판은 서명이 달라 연결에 실패함.

## 안 될 때
- "연결하지 못했어요": 패키지 이름이나 SHA-1이 다르거나, 5번의 유형이 Android가 아니거나, Drive API를 켜지 않았거나, 허락 화면에서 권한 칸을 끔.
- "로그인이 풀려서": 설정에서 **다시 연결**. 7일마다 반복되면 6번을 확인.

## 연결 끊기와 지우기
- 앱의 **연결 끊기**는 이 휴대폰만 끊음. 드라이브의 기록은 남음.
- 드라이브의 기록까지 지우려면 드라이브 웹 → 설정 → 앱 관리에서 이 앱의 숨겨진 앱 데이터를 삭제.
