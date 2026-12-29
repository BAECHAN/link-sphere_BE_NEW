# IPv6 사용자의 요청 횟수를 주소 앞 64비트로 묶어 셈 (BE)

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #361 · 2026-12-29 대조 · 이탈 0 · 미구현 1 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 미구현: 이름 조회(DNS)가 일어나지 않는 것을 저장소 테스트로 확인하지 못함. JDK 17에서 한 번 실행하고 JDK 소스를 읽어 확인했다. 읽을 수 없는 값 테스트는 이름을 조회한 뒤 실패해도 통과한다
- 계획에 없던 변경(필수): 주소를 대괄호로 감싸 읽음. 계획은 `:`이 든 값만 넘기면 이름 조회가 없다고 봤지만, JDK는 첫 글자에 따라 도메인으로 보고 조회한다
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md` §7-3의 조회자 구분, `README.md` 파일 목록, `ClientIPResolver`·`RateLimitService`의 주석, `docs/ACCOUNT-DELETION.md`·`docs/OG-THUMBNAIL.md`·`docs/PAGINATION.md` 등의 줄 번호

<!-- plan-result:end -->

> 인터넷 주소로 횟수를 세는 일곱 곳에서, IPv6 주소는 앞 64비트가 같으면 한 사람으로 센다. IPv4 사용자의 동작과 접속 기록은 그대로다. BE PR 1개이고 DB 변경은 없다.

## Context

OWASP 점검(2026-12-27)의 넷째 항목이다.

IPv6은 집이나 휴대폰 하나가 주소를 한 묶음으로 받고, 기기는 그 안에서 뒤 64비트를 스스로 바꾼다([RFC 8981](https://www.rfc-editor.org/rfc/rfc8981)). 지금은 주소 전체로 횟수를 세어, 같은 사람도 주소가 바뀌면 새 사람으로 센다.

- 해당하는 곳(코드로 확인): 로그인 실패, 가입, 인증 메일, 비밀번호 재설정, 이메일 중복 검사, 검색 임베딩, 비로그인 조회수.
- 비밀번호는 계정마다 5번 틀리면 잠겨서 이 문제와 상관없이 막힌다.
- 운영의 횟수 기록 17건은 모두 IPv4다(2026-12-29 조회). IPv6 요청이 들어올 수 있는 것은 설정으로 확인했고, 실제 요청으로 확인하지는 못했다.

```mermaid
flowchart LR
  A["요청자 주소<br/>ClientIPResolver (그대로)"] --> B{"IPv6인가"}
  B -- 아니오 --> C["주소 전체로 셈 (그대로)"]
  B -- 예 --> D["앞 64비트로 셈 (신규)"]
  A --> E["관리자 접속 기록·알림 메일<br/>주소 전체 (그대로)"]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-29)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 묶는 단위 | 앞 64비트 | 휴대폰망은 연결마다 64비트 묶음을 하나씩 준다([RFC 6459](https://www.rfc-editor.org/rfc/rfc6459)). 관리자 접속 주소 제한도 64비트다. 기각: 56비트. 가정에 주는 묶음 크기이고([RIPE-690](https://www.ripe.net/publications/docs/ripe-690/)) [express-rate-limit](https://express-rate-limit.mintlify.app/reference/configuration)의 기본값이지만, 모르는 휴대폰 최대 256대가 한도를 함께 쓸 수 있다. 이 단위를 정한 국내 기준은 찾지 못했다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 묶는 자리 | 횟수를 세는 키를 만들 때만 | `ClientIPResolver`에서 묶으면 관리자 접속 기록과 알림 메일의 주소까지 잘린다 |
| 새 함수 | `global/ratelimit/IPBucketKey.kt`의 `IPBucketKey.resolve(prefix, clientIP)`. 주소를 모르면 지금처럼 null | 일곱 곳이 `"<이름>:ip:$ip"`를 각자 만든다. 찾아본 기존 것: `AdminAllowedNetworkRepository.toNetwork`는 같은 단위로 묶지만 DB 조회라 요청마다 쓰기에 맞지 않고 관리자 전용이다. 이름의 `resolve`는 `BE-ARCHITECTURE.md` "함수 이름" 표의 뜻을 따랐다. 비슷한 이름 확인: `ClientIPResolver`는 주소를 읽고, 이것은 키를 만든다 |
| 주소를 읽는 도구 | JDK의 `InetAddress`. 의존성을 더하지 않는다 | IPv6 모양으로 적힌 IPv4(`::ffff:203.0.113.1`)는 IPv4로 바뀌어 같은 사람으로 세어진다. `:`이 든 값만 넘겨 이름 조회가 일어나지 않게 하고, 테스트로 확인한다 |
| 읽을 수 없는 값 | 지금처럼 받은 글자 그대로 센다 | 헤더 하나 때문에 로그인이나 가입이 막히지 않게 하는 기존 원칙과 같다 |
| 빠뜨림 막기 | 소스에서 `:ip:$`로 키를 직접 만든 곳을 찾는 테스트 | 새 한도를 더할 때 빠뜨려도 겉으로 드러나지 않는다. 본뜬 파일은 `architecture/HttpStatusLiteralTest.kt` |

### 위험

- **같은 네트워크의 사람들이 한도를 함께 쓴다.** 지금 IPv4도 같다.
- **더 큰 묶음을 받은 곳은 한도를 여러 번 쓸 수 있다.** 64비트를 고르며 받아들인 한계이고, 실제로 악용이 보이면 단위를 바꾼다.
- **되돌리기**: PR을 되돌려 배포하면 된다. 남은 기록은 하루가 지나면 정리 대상이 된다.

## 세부 계획

| 위치 | 변경 내용 |
| --- | --- |
| `global/ratelimit/IPBucketKey.kt` (신규) | IPv4는 `<이름>:ip:203.0.113.1`(그대로), IPv6은 `<이름>:ip:2001:db8:1:2::/64` |
| `domain/auth/AuthService.kt`(3곳), `PasswordResetService.kt`, `AuthController.kt`, `domain/post/PostController.kt`, `PostService.kt` | 키를 `IPBucketKey.resolve`로 만듦. 한도 숫자와 시간은 그대로 |
| `domain/auth/AdminAuthController.kt` | 복구 코드 API 설명에 "열려 있던 관리자 로그인도 모두 끊긴다"를 더함(3번에서 빠진 문장, 함께 넣기로 함) |
| `global/ratelimit/IPBucketKeyTest.kt`, `architecture/IPBucketKeyUsageTest.kt` (신규), `ClientIPResolverTest.kt`, 조회수 통합 테스트 | 아래 검증 방법의 1~4 |
| `docs/TRAFFIC-MANAGEMENT.md` | 6절 키 표, 7-1 한도 표의 "IP당" 뜻, 8절 코드 지도와 "새 엔드포인트에 한도 걸기" |
| `docs/DATA-PROTECTION.md` | 5절·6절의 "IP 원문"에 IPv6은 앞 64비트라고 적음 |
| `docs/BE-ARCHITECTURE.md` | 1절 패키지 역할, 2절 검사 표 |
| `docs/DEPLOY.md` 5-2 | 헤더의 IPv6 표기는 AWS 문서에 예가 없고, 대괄호가 있든 없든 읽는다고 고침 |
| `TableRateLimit.kt`, `sql/create_auth_rate_limits.sql`의 주석, `CHANGELOG.md`(Fixed) | 같은 내용 |
| `docs/plans/2026-12-29-ipv6-rate-limit.md` (신규) | 이 계획의 사본과 결과 블록 |

## 영향 범위

- **바뀌는 것**: IPv6 요청의 횟수 집계 일곱 곳.
- **바뀌지 않는 것**: IPv4 요청, 한도 숫자, 안내 문구, API 응답의 모양, 계정별 5회 잠금, 관리자 접속 기록·알림 메일·접속 주소 제한, 방화벽, infra, DB 구조.
- **FE·admin**: 고칠 코드가 없다. API 설명 한 문장은 다음에 스펙 사본을 맞출 때 함께 들어간다.

## 검증 방법

실패하는 테스트를 먼저 쓰고, 구현을 일부러 깨서 다시 실패하는지 본다.

1. **묶기**: 뒤 64비트만 다른 두 주소는 같은 키, 앞 64비트가 다르면 다른 키다. 줄여 쓴 표기와 풀어 쓴 표기도 같은 키다.
2. **그대로인 것**: IPv4 키는 글자까지 지금과 같다. 주소를 모르면 null이고, 읽을 수 없는 값은 받은 그대로 센다. 기존 테스트의 기대값은 고치지 않는다.
3. **헤더**: 대괄호가 없는 IPv6 헤더에서도 포트만 떼어 낸다.
4. **실제 DB**: 뒤 64비트만 다른 두 주소로 같은 글을 열면 조회수가 한 번만 오른다(시험용 Postgres).
5. **빠뜨림 검사**: 한 곳을 옛 방식으로 되돌리면 테스트가 실패한다.
6. `./gradlew ktlintFormat check integrationTest shadowJar`, `GATE=1 ./scripts/serving-path-experiment/run.sh`가 통과한다.
7. **배포 뒤**: 워크플로 성공과 목록 API 200, 새로 생긴 횟수 기록에서 IPv4 키의 모양이 그대로인지 읽기 전용 계정으로 본다. 이 Mac에는 IPv6가 없어 운영에서 IPv6 요청을 보내 보지는 못한다. 그 부분은 1~4가 증거다.

**완료 조건**: 1~7이 증거와 함께 끝난다.

**순서**: BE 워크트리에서 구현 → 새 검토자(`plan-verifier`)의 대조 → PR → CI → **병합 승인** → 배포 확인 → 워크트리 정리.

## 남은 것

- 앞단 방화벽의 IP별 한도(5분 1,000회)가 IPv6를 어떤 단위로 세는지 AWS 문서 다섯 쪽에서 찾지 못했다. 방화벽은 바꾸지 않고 기록만 한다.
- 5번(로그인·권한 거부 기록)과 심각도 "하" 항목은 이 뒤에 하나씩 계획한다.
