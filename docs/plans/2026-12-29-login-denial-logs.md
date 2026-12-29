# 로그인과 권한 거부를 앱 로그에 남김 (BE)

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #363 · 2026-12-29 대조 · 이탈 2 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(패키지 순환): 막힌 요청의 회원 id를 `getUserId()` 대신 `request.remoteUser`로 읽음. 예외 처리기가 `global/common`을 쓰면 두 패키지가 서로 참조한다. 기각한 대안은 `getUserId()`를 `global/web`으로 옮기기(이 함수를 쓰는 운영 코드 15개 파일이 함께 바뀐다)
- 이탈(테스트 자리): `GlobalExceptionHandlerTest`는 고치지 않고 다섯 가지 거부를 `AccountPermissionSecurityTest`와 `AdminAuthSecurityTest`에서 확인함
- 계획에 없던 변경(승인됨): 다른 코드가 `remoteUser`를 쓰지 못하게 구조 검사 `onlyGlobalExceptionHandlerReadsRemoteUser`를 더함
- 계획에 없던 변경(승인됨): 같은 순환 때문에 `ClientIPResolver`를 `global/common`에서 새 패키지 `global/web`으로 옮김
- 계획에 없던 변경(보강): 문서 동기화 — `docs/ACCOUNT-DELETION.md`의 줄 번호, `.claude/CLAUDE.md`의 회원 id 규칙
- 계획의 근거와 다름: 검색 임베딩과 조회수 한도는 넘어도 429를 내지 않아 로그에 남지 않음. 처리기에 닿기 전에 막히는 403 두 가지(CloudFront를 거치지 않은 요청, 허용하지 않은 출처의 CORS 요청)도 남지 않음

<!-- plan-result:end -->

> 일반 로그인의 성공·실패·로그아웃과, 막힌 요청(403·잠금·횟수 초과)을 누가·어디서·무엇을 했는지와 함께 앱 로그에 한 줄씩 남긴다. 화면과 API 응답은 그대로다. BE PR 1개이고 DB 변경은 없다.

## Context

OWASP 점검(2026-12-27)의 다섯째 항목이다. 누가 내 계정으로 들어왔거나 비밀번호를 계속 찍어 봐도 지금은 확인할 기록이 없다.

- **일반 사이트**: 로그인 성공·로그아웃은 IP가 남지 않고, 실패는 횟수만 셌다가 맞히면 지운다.
- **권한 거부**: 403을 만드는 처리기에 로그가 없다.
- **관리자 사이트**: 성공·실패·로그아웃은 DB(`admin_access_logs`)에 남는다. 허용하지 않은 주소의 시도, 잠긴 뒤의 시도, 비밀번호만 맞고 패스키를 끝내지 않은 시도는 남지 않는다.

기준:

- [개인정보의 안전성 확보조치 기준](https://www.law.go.kr/LSW/admRulInfoP.do?admRulSeq=2100000281400) 제6조 제1항 제2호: _"접속한 인터넷 프로토콜(IP) 주소 등을 분석하여 개인정보 유출 시도 탐지 및 대응"_. 제8조의 1년 보관은 _"정보주체는 제외한다"_ 라서 일반 회원의 로그인에는 해당하지 않는다고 읽었다(법무 확인 없음).
- [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html): 로그인 성공·실패와 권한 거부를 항상 남기라고 한다.

```mermaid
flowchart LR
  A["일반 로그인·로그아웃"] --> L["앱 로그 90일 (신규)"]
  B["막힌 요청<br/>403 · 잠금 · 횟수 초과"] --> L
  C["관리자 비밀번호 통과<br/>(패스키 전)"] --> L
  D["관리자 로그인 성공·실패·로그아웃"] --> T["DB admin_access_logs<br/>(그대로)"]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-29)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 남길 곳 | 앱 로그 90일 | 기각: DB 표. 더 오래 둘 수 있지만 공격이 몰리면 행이 계속 늘고 지우는 작업이 필요하다 |
| IP | 성공·실패·거부에 모두 남김 | 기각: 실패·거부에만(남이 비밀번호를 맞혀 들어온 것을 구분할 수 없음), 남기지 않음 |
| 알림 | 먼저 기록만 | 평소 건수를 몰라 기준 숫자를 정할 수 없다. 기각: 지금 알람 추가(11번째라 월 약 $0.10) |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 로그인 기록의 자리 | `AuthService`의 로그인·로그아웃 안 | 어느 회원인지 아는 곳이 여기뿐이다. 예외 처리기에서는 시도한 계정을 모른다 |
| 거부 기록의 자리 | `GlobalExceptionHandler`의 처리기 다섯 개 | 지금 403을 만드는 곳이 모두 여기를 지난다. 기각: 응답 상태를 보는 새 필터(응답 코드 이름을 알 수 없고 보안 설정과 테스트가 함께 바뀜) |
| 남기는 거부 | `FORBIDDEN`, `ACCESS_DENIED`, `ADMIN_NETWORK_NOT_ALLOWED`, `PASSWORD_LOCKED`, 횟수 초과(429) 전부 | 횟수 초과는 로그인만 골라내지 않는다. 미리보기나 검색에서 걸린 것도 함께 남아, 한도가 너무 낮은지 볼 수 있다 |
| 남기지 않는 것 | 비로그인·만료·무효 토큰의 401, 이메일 미인증 403, 비공개 글의 404 | 평소 사용에서도 늘 생긴다. 비밀번호 변경·탈퇴에서 현재 비밀번호를 틀린 것은 5번째에 잠길 때부터 남는다 |
| 적지 않는 값 | 비밀번호, 토큰, 입력한 이메일, 주소의 `?` 뒤 | 이메일은 회원 id로 대신하고, 없는 이메일이면 비운다. `?` 뒤에는 검색어가 들 수 있다 |
| 로그 단계 | 성공·로그아웃은 INFO, 실패·거부는 WARN | 앱 500 알람은 `GlobalExceptionHandler`의 ERROR만 세므로 울리지 않는다 |
| 패스키를 끝내지 않은 시도 | 비밀번호가 맞은 순간을 남기고, `admin_access_logs`에 이어지는 로그인이 없으면 끝내지 않은 것으로 본다. 메일은 보내지 않는다 | 그 순간에는 끝낼지 알 수 없다. 메일을 보내면 정상 로그인마다 두 통이 간다 |
| 새 부품 | 만들지 않는다. 처리기 안의 비공개 함수 하나만 더한다 | 찾아본 기존 것: `AdminAccessLogService`는 DB 표 전용이다. IP는 `ClientIPResolver`, 회원 id는 `getUserId()`를 쓴다 |

### 위험

- **공격이 몰리면 로그가 는다.** 방화벽이 IP마다 5분 1,000회로 막고 있고, 지금 쌓인 로그는 약 46MB다. CloudWatch의 무료 한도는 [5GB](https://aws.amazon.com/cloudwatch/pricing/)다.
- **본인 IP도 쌓인다.** 이 Mac의 AWS 키로 로그를 읽을 수 있다. `DATA-PROTECTION.md`에 적는다.
- **아무도 보지 않으면 모른다.** 알림이 없으니 찾는 쿼리를 문서에 둔다.
- **되돌리기**: PR을 되돌려 배포하면 된다. 이미 쌓인 줄은 90일 뒤 지워진다.

## 세부 계획

로그의 모양:

```
[Login] 성공 - memberId: 3f2a…, ip: 203.0.113.7
[Login] 실패 - memberId: null, ip: 203.0.113.7, attempt: 2
[Login] 로그아웃 - memberId: 3f2a…, ip: 203.0.113.7
[AdminLogin] 비밀번호 통과, 패스키 대기 - memberId: 3f2a…, ip: 203.0.113.7
[Denied] FORBIDDEN - PATCH /api/post/{실제 글 id}, memberId: 3f2a…, ip: 203.0.113.7
```

| 위치 | 변경 내용 |
| --- | --- |
| `domain/auth/AuthService.kt` | `login`의 성공과 실패 두 곳, `logout`·`logoutAll`에 로그. 두 로그아웃 함수에 `clientIP`를 더함 |
| `domain/auth/AuthController.kt` | 두 로그아웃에서 `ClientIPResolver.resolve`로 IP를 넘김 |
| `domain/auth/AdminAuthService.kt` | `login`에서 비밀번호가 맞은 뒤 로그 |
| `global/exception/GlobalExceptionHandler.kt` | 처리기 다섯 개가 요청을 함께 받아 비공개 함수로 한 줄 남김. 응답은 그대로 |
| `AuthServiceTest`, `AuthControllerTest`, `AccountPermissionSecurityTest`, `AdminAuthSecurityTest`, `AdminAuthIntegrationTest`, `GlobalExceptionHandlerTest`, `SessionRevocationConcurrencyIntegrationTest` | 아래 검증 방법의 테스트. 로그아웃을 부르거나 확인하는 기존 줄에는 IP 인자만 더함 |
| `docs/BE-ARCHITECTURE.md` | §4에 어떤 거부가 로그에 남는지, §5의 "이미 잠긴 뒤의 시도는 남기지 않는다"를 고침 |
| `docs/DEPLOY.md` "운영 로그 읽기" | 찾는 쿼리 세 개: 한 회원의 로그인, IP별 실패 수, 거부 목록 |
| `docs/DATA-PROTECTION.md` | §5-2 앱 로그 행과 §5-3에 회원 id·IP가 남는 것과 읽을 수 있는 사람 |
| `docs/TRAFFIC-MANAGEMENT.md` | §7-1의 "429 로그"가 이제 실제로 있다는 것과 찾는 곳 |
| `CHANGELOG.md`(Added), `docs/plans/2026-12-29-login-denial-logs.md` (신규) | 변경 기록, 이 계획의 사본과 결과 블록 |

## 영향 범위

- **바뀌는 것**: 앱 로그에 줄이 늘어난다.
- **바뀌지 않는 것**: 화면, API 응답과 코드, 잠금·횟수 규칙, 관리자 접속 기록(DB)과 알림 메일, 알람, infra, DB 구조.
- **FE·admin**: 고칠 코드가 없다.

## 검증 방법

실패하는 테스트를 먼저 쓰고, 구현을 일부러 깨서 다시 실패하는지 본다.

1. **로그인**: 성공·틀린 비밀번호·없는 이메일·로그아웃마다 회원 id와 IP가 든 줄이 하나 남는다.
2. **거부**: 실제 보안 설정을 태운 테스트에서 다섯 가지 거부가 각각 한 줄 남고, 응답은 지금과 같다. 로그인하지 않은 요청이면 회원 id가 비고 다른 경고가 생기지 않는다.
3. **남기지 않는 것**: 위 로그에 비밀번호, 토큰, 이메일, `?` 뒤의 글자가 없다. 토큰이 없거나 만료된 401은 줄이 없다.
4. **관리자**: 비밀번호가 맞으면 한 줄이 남고, `admin_access_logs`의 행은 지금과 같다.
5. `./gradlew ktlintFormat check integrationTest shadowJar`, `GATE=1 ./scripts/serving-path-experiment/run.sh`가 통과한다.
6. **배포 뒤**: 사용자에게 로그아웃 → 틀린 비밀번호 한 번 → 로그인을 부탁하고, 운영 로그에서 줄이 남았는지 IP를 가린 채 확인한다. 이때 생기는 IP별 실패 기록으로 4번(IPv6 PR #361)의 운영 키 모양도 함께 확인한다.

**완료 조건**: 1~6이 증거와 함께 끝난다.

**순서**: BE 워크트리에서 구현 → 새 검토자(`plan-verifier`)의 대조 → PR → CI → **병합 승인** → 배포 확인 → 워크트리 정리.

## 남은 것

- **알람**: 기록이 2~4주 쌓이면 평소 건수를 세어 기준과 함께 다시 묻는다.
- **비밀번호 변경·재설정에 성공한 기록**은 이번 범위에 넣지 않았다. 필요하면 따로 정한다.
- 심각도 "하" 항목은 이 뒤에 하나씩 계획한다.
