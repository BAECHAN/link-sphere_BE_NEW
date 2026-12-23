# 관리자만 로그인되는 관리자 사이트 로그인

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #341 · 2026-12-23 대조 · 이탈 3 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". Phase 1(서버)만 대조했고 Phase 2·3은 아직이다

- 이탈(이름, 승인됨): 접속 기록의 종류는 `AdminAccessEvent`가 아니라 `AdminAccessType`이다. 이 저장소는 `…Event`로 끝나는 이름을 기능이 알리는 이벤트에만 쓴다
- 이탈(기존 테스트, 승인됨): 바꾸지 않기로 한 기존 잠금 테스트의 기대값 하나를 바꿨다. 탈퇴 때 관리자 로그인 횟수도 함께 지우기로 해 지우는 키가 하나 늘었다. 회원 로그인의 기대값은 그대로다
- 이탈(절차): 실패하는 테스트를 먼저 쓰기로 했는데, 먼저 쓴 것은 일반 사이트의 토큰으로 관리자 API를 부르는 경우와 탈퇴 신청이 겹친 경우 둘이다. 나머지는 구현한 뒤에 썼고, 코드를 11군데 일부러 깨서 테스트가 잡는지 확인했다
- 계획에 없던 변경(필수): 탈퇴 신청은 회원을 잠근 뒤에 다시 읽는다(`MemberService.isDeletionRequested`). 대조하는 동안 들어온 신청을 놓쳐 로그인이 성공했다
- 계획에 없던 변경(보강): 관리자 API의 기존 권한 테스트가 관리자 사이트의 로그인을 쓰게 하고, 탈퇴 뒤에도 남기는 표 목록에 `admin_access_logs`를 더했다
- 계획에 없던 변경(보강): 문서 동기화 — `ACCOUNT-DELETION.md`와 `PostAIAdminController`의 API 설명
- 위치: 본문의 "관리자 사이트 계획"은 link-sphere-admin [`docs/plans/2026-12-23-admin-site.md`](https://github.com/BAECHAN/link-sphere-admin/blob/main/docs/plans/2026-12-23-admin-site.md)에 있다

<!-- plan-result:end -->

> 관리자가 아니면 관리자 사이트에서 로그인 자체가 실패하게 한다. 관리자 사이트에서 만든 로그인만 관리자 기능을 쓸 수 있고, 30분 동안 쓰지 않거나 8시간이 지나면 끝난다. 로그인 기록도 남긴다.

## Context

`link-sphere-admin` PR 2번(로그인과 첫 배포)은 회원과 같은 로그인 API를 부른다. 그래서 일반 회원도 로그인되고, 화면이 뒤늦게 "관리자만 들어올 수 있어요"를 보여 준다. 2026-12-23에 사용자가 화면을 보고 "관리자가 아니면 애초에 로그인조차 안 되게" 하라고 했다. PR 2번은 병합하지 않고 이 계획대로 고친다.

**이 계획은 [관리자 사이트 계획](2026-12-23-admin-site.md) Phase 3의 "`ADMIN`이 아니면 403 화면과 로그아웃 버튼"과 "로그인 유지 시간은 일반 사이트와 같은 7일"을 대신한다.** 나머지 Phase는 그대로다.

코드에서 확인한 지금 상태:

- `AuthService.login`은 역할을 보지 않고 세션을 만든다.
- 세션(`member_sessions`)에 어느 사이트용인지 표시가 없다. 관리자 계정으로 **일반 사이트**에 로그인해 받은 토큰도 관리자 API에 통한다.
- 세션은 access 1시간, refresh 7일이고 갱신해도 7일은 늘어나지 않는다.
- 운영에 `ADMIN` 회원은 아직 0명이다. 지금 바꾸면 영향받는 사람이 없다.

```mermaid
flowchart TD
  L["관리자 사이트에서 로그인"] --> P{"비밀번호가 맞나"}
  P -->|"아니요"| F["같은 실패 응답<br/>횟수 +1, 기록"]
  P -->|"예"| R{"관리자이고<br/>탈퇴 신청 중이 아닌가"}
  R -->|"아니요"| F
  R -->|"예"| S["관리자용 세션 발급, 기록"]
  S --> A["관리자 API<br/>관리자용 세션 + 역할 확인"]
  M["일반 사이트에서 로그인"] --> MS["회원용 세션"]
  MS -->|"관리자 권한 없음"| X["관리자 API 403"]
  S -->|"30분 안 씀 또는 8시간"| O["자동 로그아웃"]
```

### 참고한 기준과 제품

- [Django 관리자 로그인](https://github.com/django/django/blob/main/django/contrib/admin/forms.py)과 [Filament](https://github.com/filamentphp/filament/blob/4.x/packages/panels/src/Auth/Pages/Login.php): 비밀번호가 맞아도 관리자가 아니면 세션을 만들지 않고, 비밀번호가 틀린 것과 같은 오류를 낸다. 다르게 알리면 "그 비밀번호는 맞다"가 드러난다.
- [개인정보의 안전성 확보조치 기준](https://www.law.go.kr/LSW/admRulLsInfoP.do?admRulSeq=2100000281400): 제5조⑥ 인증 실패 제한, 제6조② 외부 접속의 안전한 인증수단, 제6조④ 자동 접속 차단, 제8조 접속기록 1년 이상 보관.
- 관리자가 아닌 계정의 로그인에 어떻게 답하라는 국내 기준은 찾지 못했다.

## 대화와 달라진 점

- 탈퇴를 신청한 계정: 대화에서 다루지 않았다. 지금은 로그인하면 신청이 안내 없이 취소된다. 답(질문 12-23 "달라진 점 1"): 관리자 사이트에서는 로그인을 실패시킨다.
- 로그인 기록의 항목: 대화에서는 성공, 실패, 로그아웃을 기록한다고만 했다. 답(질문 12-23 "달라진 점 2"): 접속한 IP도 남긴다.

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-23 대화)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 관리자가 아닌 계정 | 로그인 자체가 실패한다 | 로그인시킨 뒤 403 화면을 보여 주는 방식을 버린다 |
| 2단계 인증 | 나중에. 회원 정보를 보여 주는 기능을 만들기 전까지 미룬다 | 지금 인증 앱이나 패스키를 넣는 안은 고르지 않았다 |
| 실패 문구 | "이메일이나 비밀번호가 맞지 않거나, 관리자 계정이 아니에요." 하나로 통일 | 일반 사이트 문구를 그대로 쓰면 평소 계정을 잘못 넣었을 때 이유를 짐작하기 어렵다 |
| 자동 로그아웃 | 30분 동안 안 쓰거나, 로그인하고 8시간 | 15분/8시간, 60분/12시간 |
| 틀린 횟수 | 일반 사이트와 따로 센다 | 함께 세면 관리자 사이트에서 틀렸을 때 일반 사이트 로그인까지 잠긴다. 대신 관리자 계정은 두 곳에서 5번씩 시도할 수 있다 |
| 탈퇴 신청 중인 계정, IP 기록 | 위 "대화와 달라진 점" | |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 로그인 API | `POST /auth/admin/login`, `/refresh`, `/logout`을 새로 만든다 | 공용 API에 "관리자용"이라는 값을 받으면 그 값을 빠뜨렸을 때 회원 규칙으로 발급된다. `/admin/…` 아래에 두면 "모든 `/admin` 주소에 권한 검사가 있다"는 기존 테스트에 예외를 만들어야 한다 |
| 관리자용 표시 | 세션 표에 `site`(`MEMBER`, `ADMIN`) 열을 더한다 | 관리자 테이블을 따로 두면 가입, 재설정, 잠금을 두 벌 유지해야 한다. 토큰이 DB 조회 방식이라 JWT의 `aud` 대신 열로 구분한다 |
| 권한 | 관리자 권한은 `site`가 `ADMIN`인 세션에만 싣는다. 역할은 지금처럼 요청마다 다시 읽는다 | 화면에서만 나누면 API는 그대로 열려 있다 |
| 역할을 뺏었을 때 | 관리자용 세션의 회원이 `ADMIN`이 아니면 없는 토큰으로 다룬다 | 다음 요청에서 바로 로그인 화면으로 간다 |
| 쿠키 이름 | `__Host-adminRefreshToken` | 로컬에서는 두 앱이 같은 `localhost`라 이름이 같으면 섞인다 |
| 30분을 재는 곳 | 서버와 화면 둘 다. 서버는 access 5분, refresh 35분(갱신하면 다시 35분, 로그인 8시간을 넘지 않음). 화면은 마지막 조작부터 30분 | 서버만 두면 화면에 내용이 남고, 화면만 두면 훔친 토큰을 못 막는다. 서버를 5분 길게 둬서 30분이 안 됐는데 끊기는 일을 막는다 |
| 8시간의 기준 | 같은 로그인(`family_id`)에서 가장 먼저 만든 행의 시각 | 열을 하나 더 두지 않아도 된다. `family_id`에는 색인이 있다 |
| 잠금 응답 | 횟수(2/5)와 잠금도 관리자가 아닌 계정, 없는 이메일에 똑같이 적용한다 | 한 경우만 횟수가 안 늘면 비밀번호가 맞는지 드러난다 |
| 잠금 푸는 길 | 지금처럼 메일로 비밀번호를 새로 정하면 두 잠금이 함께 풀린다 | 새 길을 만들지 않는다 |
| IP별 실패 제한 | 일반 로그인과 합쳐서 센다(15분 20회 그대로) | 따로 세면 한 IP의 시도가 두 배가 된다 |
| 기록하는 곳 | 새 표 `admin_access_logs`. `domain/admin`의 `AdminAccessLogService`가 맡는다 | `admin_actions`는 한 사람과 대상 하나가 꼭 있어야 해서 로그인 실패를 담지 못한다. 본뜬 파일은 `AdminActionService.kt` |
| 실패 기록의 저장 | 별도 트랜잭션으로 저장한다 | 로그인 실패는 예외로 끝나서 같은 트랜잭션이면 기록도 취소된다. `PasswordAttemptLimiter`와 같은 이유다 |
| 다시 쓰는 것 | `PasswordAttemptLimiter`, `MemberSessionService`, `RateLimitService`, `ClientIPResolver` | 비밀번호 대조와 세션 회전을 새로 만들지 않고, 로그인에서 겹치는 부분만 함수로 떼어 함께 쓴다 |

새 이름은 `SessionSite`, `AdminAuthController`, `AdminAuthService`, `AdminAccessLogService`, `TableAdminAccessLog`, `AdminAccessEvent`다. 비슷한 이름 확인: `AdminAction`(한 일)과 `AdminAccess`(접속)는 앞 글자가 같지만 뜻이 다르고, 고시의 용어 "접속기록"에 맞췄다.

### 위험 관리

| 위험 | 대응 |
|---|---|
| 회원 로그인 코드를 함께 고친다 | 기존 로그인, 잠금, 갱신 테스트의 기대값을 바꾸지 않고 모두 통과시킨다 |
| SQL이 코드보다 먼저 실행된다 | `site`의 기본값이 `MEMBER`라 옛 코드가 그대로 저장해도 된다. 표마다 파일을 나눈다 |
| 응답 시간으로 구분된다 | 비밀번호를 대조한 뒤에 역할을 보고, 실패 처리를 한 곳으로 모은다 |
| 탭 하나를 안 쓰는 동안 다른 탭이 로그아웃된다 | 마지막 조작 시각을 탭끼리 나눈다(`localStorage`, 시각만 저장) |
| 2단계 인증이 없는 동안 비밀번호만으로 들어온다 | 관리자 계정은 일반 계정과 다른 이메일과 비밀번호를 쓴다. 첫 기능(AI 요약)은 남의 비공개 글을 가린다 |

## 세부 계획

```mermaid
flowchart LR
  B["1 서버 PR<br/>관리자 로그인"] -->|"SQL 승인(사용자)<br/>배포 확인"| A["2 관리자 앱 PR 2번 고치기"]
  A -->|"화면 승인·병합"| D["첫 배포"]
  D --> C["3 관리자 계정(사용자)"]
  C --> N["AI 요약 화면<br/>(관리자 사이트 계획 Phase 5)"]
```

### Phase 1 — 서버 (`link-sphere_BE_NEW`, PR 1개)

경로는 `src/main/kotlin/com/example/linksphere/` 기준이다.

| 위치 | 변경 내용 |
|---|---|
| `db/migration/V15__add_site_to_member_sessions.sql` (신규) | `member_sessions.site varchar(10) NOT NULL DEFAULT 'MEMBER'`와 값 검사 |
| `db/migration/V16__create_admin_access_logs.sql` (신규) | 번호, 종류(`LOGIN`, `LOGIN_FAILED`, `LOGOUT`), 회원 번호(없는 이메일이면 비움), IP, 시각. 접근 제한(RLS)을 켠다 |
| `domain/auth/SessionSite.kt` (신규), `TableMemberSession.kt` | 사이트마다 access, refresh, 전체 시간을 정한다. `MEMBER`는 지금 값 그대로 |
| `domain/auth/MemberSessionService.kt` | `createSession`, `rotate`, `checkAccessToken`이 사이트를 다룬다. 다른 사이트의 refresh는 소비하지 않고 거절한다 |
| `domain/auth/AdminAuthController.kt`, `AdminAuthService.kt` (신규) | 로그인, 갱신, 로그아웃. 응답은 `accessToken`만 준다 |
| `domain/auth/AuthService.kt` | 비밀번호 대조와 실패 처리에서 겹치는 부분을 떼어 함께 쓴다. 회원 로그인의 동작은 그대로다 |
| `domain/member/Permission.kt`, `domain/auth/SessionAuthenticationFilter.kt` | 관리자 사이트에서만 쓰는 권한을 표시하고, 회원용 세션에는 싣지 않는다 |
| `domain/member/PasswordAttemptLimiter.kt`, `PasswordAttemptRepository.kt` | 관리자 로그인 횟수 키를 더한다. 재설정, 가입, 탈퇴 때 함께 지우고, 정리 잡은 지금처럼 회원의 잠금을 남긴다 |
| `domain/admin/AdminAccessLogService.kt`, `AdminAccessLogRepository.kt`, `TableAdminAccessLog.kt` (신규) | 접속기록 저장 |
| `global/config/SecurityConfig.kt` | 새 주소 3개를 로그인 없이 부를 수 있게 하나씩 적는다 |
| `docs/BE-ARCHITECTURE.md`, `docs/TRAFFIC-MANAGEMENT.md`, `docs/DATA-PROTECTION.md`, `README.md`, `CHANGELOG.md` | 역할·권한, 잠금, 새로 저장하는 IP, API 목록, 변경 이력 |

### Phase 2 — 관리자 앱 (`link-sphere-admin`, 열려 있는 PR 2번)

서버가 배포된 뒤 `pnpm codegen:fetch && pnpm codegen`으로 새 타입을 받아 고친다.

| 위치 | 변경 내용 |
|---|---|
| `src/api/session.ts`, `src/features/auth/login.ts`, `LogoutButton.tsx` | 새 API 3개를 부른다. 실패 문구를 정한 것으로 바꾸고, 잠금 문구는 "로그인에 여러 번 실패해 잠겼어요. 비밀번호를 새로 정하면 바로 풀려요."로 바꾼다 |
| `src/features/auth/NotAdminScreen.tsx`, `account.ts`, `src/routes/_admin.tsx` | 403 화면과 역할 확인을 지운다 |
| `src/features/auth/idle-logout.ts` (신규) | 30분 동안 누르거나 입력하지 않으면 로그아웃하고 "30분 동안 쓰지 않아 로그아웃했어요."를 알린다. 조작이 있으면 5분에 한 번까지 세션을 이어 간다 |
| `e2e/`, 단위 테스트 | 관리자가 아닌 계정의 로그인 실패, 자동 로그아웃, 탭 두 개, 8시간 뒤 다시 로그인 |
| `docs/plans/2026-12-23-admin-login.md` (이 계획의 사본), 옛 계획의 결과 블록 | 바뀐 항목에 "대체됨"을 적는다. "승인 대기" 줄은 화면을 승인받은 뒤에 고친다 |
| `README.md`, `.claude/CLAUDE.md`, PR 본문 | 로그인 설명을 맞춘다 |

병합하기 전에 바뀐 화면을 데스크톱과 폰 크기로 녹화해 보여 주고 승인받는다. 병합하면 운영에 처음 배포된다.

### Phase 3 — 관리자 계정 (사용자)

관리자 사이트 계획의 Phase 4와 같다. `linksphere.click`에서 다른 이메일로 가입하고 SQL로 역할을 준다. Phase 2의 배포를 확인한 뒤 명령을 다시 안내한다.

## 영향 범위

- **일반 회원**: 로그인, 7일 유지, 잠금이 그대로다.
- **관리자 계정**: 일반 사이트에도 로그인할 수 있지만, 그 로그인으로는 관리자 API를 쓸 수 없다.
- **개인정보**: 관리자 로그인을 시도한 회원의 번호와 IP가 새로 저장된다. 1년 이상 두고, 지우는 기능은 아직 없다.
- **API**: 새 주소 3개만 더해진다. 기존 응답은 바뀌지 않는다.

## 검증 방법

**완료 조건**: 운영에서 일반 계정은 맞는 비밀번호로도 관리자 사이트에 로그인되지 않고, 비밀번호가 틀렸을 때와 같은 응답을 받는다. 관리자 계정은 로그인되고, 일반 사이트에서 받은 토큰으로 부른 관리자 API는 403이다. 일반 사이트 로그인은 그대로다.

- **서버**: 실패하는 테스트를 먼저 쓴다. 역할이 없는 계정과 틀린 비밀번호의 응답이 같은지(상태, 코드, 문구, 횟수), 회원용 세션의 관리자 API 403, 다른 사이트의 갱신 거절, 35분과 8시간, 역할 회수, 탈퇴 신청 중, 기록 저장을 본다. `./gradlew ktlintCheck test integrationTest`를 돌린다.
- **관리자 앱**: `pnpm check`, `pnpm test`, `pnpm build`, `pnpm test:e2e`를 돌린다.
- **일부러 깨기**: 역할 확인, 사이트 확인, 30분 확인을 하나씩 빼서 테스트가 잡는지 본다.
- **대조**: PR마다 `plan-verifier`로 이 계획과 비교한다.
- **운영**: 서버 배포 뒤 없는 이메일로 관리자 로그인을 한 번 보내 401과 기록 1행을 확인한다. 관리자 계정을 만든 뒤에는 사용자가 평소 계정으로 실패하는지, 관리자 계정으로 들어가지는지 본다. Claude는 읽기 전용 조회로 기록을 확인한다.
- **병합**: 모든 PR은 사용자가 승인한 뒤 병합하고, 운영 DB의 SQL 실행도 사용자가 승인한다.

## 남은 것

- **2단계 인증**은 회원 정보를 보여 주는 기능보다 먼저 만든다. 글·댓글 관리와 신고가 여기에 든다. 고시 안내서가 게시판 관리도 개인정보 처리의 예로 든다. 추천은 인증 앱의 6자리 숫자다.
- **지금 단계의 고시 적용 여부**는 공식 해석을 찾지 못했다. 회원 DB에 연결된 관리자 사이트라 2단계 인증을 미루는 동안은 제6조②를 채우지 못할 수 있다.
- **접속기록을 보는 화면, 점검 주기, 지우는 기능**은 통계나 신고 기능을 계획할 때 함께 정한다.
- **관리자 로그인 알림 메일**과 **접속 IP 제한**은 권고 사항이라 넣지 않았다. 2단계 인증을 계획할 때 다시 본다.
