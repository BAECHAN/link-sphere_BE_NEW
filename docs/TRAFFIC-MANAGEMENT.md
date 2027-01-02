# Link-Sphere BE — 트래픽 관리 (다층 방어)

> **문서 성격**: 서사형 — 트래픽이 몰리거나 남용될 때 무엇이 어디서 막는지의 동작 스펙과 도입 배경
>
> **대상 독자**: 이 레포 BE를 처음 보거나 오랜만에 돌아온 개발자, 그리고 AWS 콘솔에서 WAF·알람을 손봐야 하는 사람
>
> **읽고 나면**: 요청 한도 값을 바꾸거나 새 엔드포인트에 한도를 걸 수 있고, WAF·알람 콘솔 작업을 이 문서만 보고 할 수 있다
>
> **마지막 검토**: 2027-01-03 (5-5, 6절의 키 표, 7-1 표의 목록 `size` 행, 8-2, 11장만 코드와 맞춤 — 메일이 오지 않는 잡 실패를 더함). 2027-01-02 (8-2의 링크만 고침). 2026-12-31 (8-2만 고침 — 영구 삭제 실패도 메일로 오고, 왔을 때 볼 것을 더함). 같은 날 앞서 (5-7과 이를 가리키는 9-2의 한 줄만 더함 — 부하 테스트를 도입하지 않기로 함). 2026-12-29 (7-1 표의 이미지 업로드 행에 주소 하나로 한 번만 올리는 것만 더함). 같은 날 앞서 (5-4, 5-5, 6절의 키 표, 7-1, 11장만 고침 — 북마크함 검색, 폴더 수, 글 하나의 댓글에 한도를 둠). 같은 날 앞서 (5-5와 7-1 표에 신고 하루 20건을 더하고, 7-1 표의 목록 `size` 행에 알림과 관리자 사이트의 목록을 더함). 같은 날 앞서 (7-1에 한도에 걸린 요청을 로그에서 찾는 곳만 더함). 같은 날 앞서 (6절·7-1 표·8장만 고침 — IPv6은 앞 64비트로 묶어 셈). 2026-12-28 (6절의 키 표와 7-1 표에 관리자 복구 코드의 한도만 더함). 2026-12-27 (6절의 키 표와 7-1 표에 링크 미리보기의 1분 한도만 더함). 2026-12-24 (1장 그림과 7-2 표의 알람 개수만 맞춤). 2026-12-23 (6절의 두 키 표, 7-1 표, 7-1-1, 8장의 코드 위치만 고침 — 관리자 사이트 로그인의 틀린 횟수를 더함). 같은 날 앞서 (`PostController.kt` 줄 번호만 고침). 같은 날 앞서 (8-2에 멈춤 알람 `link-sphere-api-no-invocations`를 더하고 알람 개수만 맞춤). 2026-12-20 (`application.yml` 줄 번호만 고침). 같은 날 앞서 (5-5, 6장 버킷 표, 7-1 표, 11장만 고침 — 댓글 횟수 한도를 더함). 이전 2026-12-19 (8장 코드 위치 표의 함수 이름만 고침 — `requireNotExceeded`). 이전 2026-12-17 (7-1 표에 검색어 단어 수를 더하고 링크 미리보기 행만 고침). 같은 날 앞서 (7-1 표의 `AuthService` 줄 번호와 7-1-2의 하지 않는 것만 고침 — 키보드 모양은 더 막지 않기로 함). 같은 날 앞서 (5-3, 6절, 7-1 표의 로그인·비밀번호·가입 행, 7-1-1, 8장의 코드 위치, 12장 용어만 고침 — 비밀번호를 이어서 5번 틀리면 잠금). 2026-12-16 (5-3, 6절 버킷 표, 7-1 표의 로그인·비밀번호·글 수정 행과 줄 번호, 7-1-1, 8장의 코드 위치만 고침 — 비밀번호 시도를 표준에 맞춰 셈). 2026-12-16 (7-1 조회수 집계의 `PostService.kt` 줄 번호만 고침). 2026-12-16 (7-1 표의 이미지 업로드 한도 설명만 고침). 2026-12-16 (7-1 표의 `AuthService` 줄 번호만 고침). 2026-11-16 (7-1 표의 `AuthService`·`PasswordResetService` 줄 번호와 10장의 메서드 이름만 고침). 2026-11-15 (7-1 조회수 집계의 `PostService.kt` 줄 번호만 고침). 2026-11-12 (7-1의 글 등록·검색 임베딩 줄 번호, 10장의 검색 카운터 서술만 고침). 2026-11-11 (조회수 집계의 버킷 키·한도 행과 5-5, 6절의 행 삭제 조건, 7-1의 글 등록·업로드 줄 번호만 고침). 2026-11-10 (5-6의 서빙 경로 서술과 `LambdaHandler.kt` 줄 번호만 고침). 2026-11-07에는 코드화 범위 서술과 8-2 앱 500 지표 필터만 다시 봄

## 1. 쉬운 설명

놀이공원 입구를 생각하면 된다. **정문 경비(WAF)** 는 한 사람이 5분 안에 너무 자주
드나들면 아예 들여보내지 않는다. 정문을 통과해도 **놀이기구마다 줄 관리(앱 limiter)** 가
있어서, 비싼 놀이기구(글 등록·이미지 업로드)는 한 사람이 시간당 탈 수 있는 횟수가 정해져
있다. 검색처럼 누구나 쓰는 시설은 사람이 몰리면 막는 대신 **간이 버전(키워드 검색)으로
안내**한다. 놀이공원 전체 수용 인원(Lambda 동시 실행 10)은 원래부터 정해져 있고, 그게 다 차면
입장이 잠시 멈춘다. 마지막으로 **CCTV(알람)** 가 이상 징후를 운영자 메일로 알린다.

```mermaid
flowchart TD
  C["클라이언트 (FE)"] --> W
  W["CloudFront + WAF<br/>IP별 5분 요청 수 집계"] -->|"초과: 403 (Free 플랜은 응답 코드 변경 불가)"| C
  W --> L["Lambda link-sphere-api<br/>계정 동시 실행 한도 10"]
  L -->|"10칸이 다 차면: Function URL 429"| C
  L --> A["Spring 앱"]
  A --> P{"어느 요청?"}
  P -->|"POST /post · POST /upload/image"| R["RateLimitService.consume<br/>auth_rate_limits upsert 후 재조회"]
  R -->|"한도 초과: 429 + Retry-After<br/>RATE_LIMIT_EXCEEDED(이미지 업로드는 한도별 code)"| C
  R -->|"한도 안"| S["정상 처리"]
  P -->|"GET /post?search="| T["RateLimitService.tryConsume<br/>IP별 10분 60회"]
  T -->|"한도 안"| G["Gemini 임베딩 + 키워드 검색"]
  T -->|"초과"| K["키워드 검색만 (에러 아님)"]
  P -->|"GET 목록 API의 size"| Z["Paging.coerceSize<br/>size를 최대 50으로 자름"]
  M["CloudWatch 알람 4개: 앱 500·Errors·Throttles·호출 없음<br/>(SNS → 운영자 메일)"] -.감시.-> L
```

## 2. 전제 지식

- **가정한다**: Spring Boot 컨트롤러·서비스 구조, HTTP 상태 코드(403·429)의 뜻
- **가정하지 않는다**:
  - CloudFront·WAF·Lambda Function URL의 연결 구조 → [`DEPLOY.md`](DEPLOY.md) §5와
    FE 레포 `docs/DEPLOY.md`의 "CloudFront WAF (수동 관리)" 절
  - 인증 레이트리밋(`auth_rate_limits` 테이블)이 처음 생긴 배경 →
    [`plans/2026-09-28-auth-hardening.md`](plans/2026-09-28-auth-hardening.md)
  - 실제 요청자 IP를 얻는 방법(`CloudFront-Viewer-Address`) → [`DEPLOY.md`](DEPLOY.md) §5-2

## 3. 사용한 도구·기술

- 기능 자체
  - AWS WAF rate-based rule (CloudFront Free 정액 플랜에 포함)
  - Postgres 고정 윈도 카운터 (`auth_rate_limits`, 기존 테이블 재사용)
  - HTTP 429 + `Retry-After` 헤더
  - CloudWatch 알람, AWS Budgets
- 구현·검증 과정
  - AWS CLI 읽기 전용 조회(`get-account-settings`, `wafv2 get-web-acl`, `cloudwatch describe-alarms`)
  - JUnit + Mockito 단위 테스트

## 4. 왜 만들었나

2026-10-02 점검 결과, 기본 방어만 있고 "트래픽 관리"라고 할 장치는 대부분 비어 있었다.

| 층 | 점검 결과 (2026-10-02) | 확인 방법 |
|---|---|---|
| WAF | 관리형 규칙 3개만 있음(IP 평판·Common·KnownBadInputs), **IP별 요청 수 제한 없음** | `aws wafv2 get-web-acl` |
| Lambda | 계정 `ConcurrentExecutions: 10` — 신규 계정용 축소 한도가 우연히 상한 역할 | `aws lambda get-account-settings` |
| 앱 | 인증 4종에만 limiter. 그나마 확인과 기록이 분리돼 병렬 요청이 한꺼번에 통과할 수 있었음 | 코드 |
| 비싼 엔드포인트 | 비로그인 검색이 매번 Gemini 임베딩 호출, 글 등록·업로드 URL 발급 무제한, 목록 `size` 상한 없음 | 코드 |
| 알람 | CloudWatch 알람 0개 | `aws cloudwatch describe-alarms` |

참고로 FE 레포 `docs/plans/2026-09-25-lighthouse-perf.md`는 "로그인 rate limit 없음"이라고 적고
있지만, 그 뒤 인증 하드닝(2026-09-28)으로 로그인 실패 한도가 생겨 지금은 사실이 아니다. 계획
문서는 append-only라 고치지 않고 여기서 정정해 둔다.

[OWASP API Security Top 10 2023의 API4](https://api-security.owasp.org/editions/2023/en/0xa4-unrestricted-resource-consumption)는
이 상태를 _"악용되면 자원 고갈로 인한 서비스 거부가 생기고, 인프라 운영 비용 증가로도
이어질 수 있다"_ (번역)고 설명한다. 서버리스는 쓴 만큼 과금되므로 같은 공격이 장애가 아니라
요금으로 나타날 수도 있다 — Kelly 외([arXiv:2104.08031](https://arxiv.org/abs/2104.08031))는
이를 "Denial of Wallet"이라 부른다.

## 5. 구조

### 5-1. 왜 여러 겹인가

AWS WAF 문서는 rate-based rule의 한계를 직접 밝힌다.

> AWS WAF의 속도 제한은 (...) 정밀한 요청 속도 제한을 위한 것이 아니다. (...) 보통 이 지연은
> 30초 미만이다. (번역)
>
> — AWS WAF Developer Guide, https://docs.aws.amazon.com/waf/latest/developerguide/waf-rule-statement-type-rate-based-caveats.html

그래서 **굵은 차단은 엣지(WAF)**, **세밀한 한도는 앱**에서 건다. WAF는 IP만 보지만, 글 등록처럼
"이 회원이 시간당 몇 번"은 로그인 정보를 아는 앱만 셀 수 있다.

| 대안 | 채택 | 이유 |
|---|---|---|
| WAF만 | ✗ | 회원 단위 한도를 못 건다. 탐지까지 지연이 있다 |
| 앱 limiter만 | ✗ | 요청이 이미 Lambda를 깨운 뒤라 Lambda 10칸과 DB가 그대로 소모된다 |
| CloudFront Pro 플랜($15/월) | ✗ | 429 응답·헤더 기반 규칙이 가능해지지만, 지금 트래픽 규모에 비해 비용이 크다 |
| **WAF + 앱 + 알람 (다층)** | ✓ | 추가 비용 없이 각 층이 다른 공격 형태를 맡는다 |

### 5-2. 앱 limiter를 새로 들이지 않은 이유

Bucket4j 같은 라이브러리나 인메모리 카운터는 쓰지 않았다. Lambda는 실행 환경을 여러 개 띄우고
수 시간마다 교체하므로([Lambda 실행 환경](https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtime-environment.html))
인메모리 카운터는 환경마다 따로 세져 의미가 없다. 공유 저장소가 필요한데, 인증 limiter가 이미
Postgres 카운터(`RateLimitService`)를 쓰고 있어 그대로 확장했다.

### 5-3. 확인과 기록을 한 번에 (consume)

예전 방식(`checkNotExceeded` → `recordHit`)은 "읽고 → 비교하고 → 기록"이 따로라, 같은 순간에
들어온 요청 10개가 모두 "아직 4회"를 읽고 통과할 수 있었다. `consume`은 **먼저 기록(upsert)하고
같은 트랜잭션에서 다시 읽는다**. Postgres는 upsert한 행을 커밋할 때까지 잠그므로 병렬 요청은
앞 요청이 끝날 때까지 줄을 서고, 각자 정확한 누적값을 본다. 한도를 넘어 예외가 나면 그 트랜잭션의
기록은 롤백된다 — 카운터는 한도에 머물러 계속 막는다.

기록을 바꾸는 메서드(`recordHit`·`consume`·`tryConsume`)는 모두 **별도 트랜잭션(`REQUIRES_NEW`)** 으로
돈다. 호출부가 기록 직후 예외를 던져도(로그인 실패, 가입 중복 등) 카운터는 이미 커밋돼 남는다.
호출부 트랜잭션에 합류하던 시절엔 그 롤백에 기록까지 지워져 로그인 실패 한도가 한 번도 세지지
않았다(10장).

비밀번호 시도는 "실패만 센다"는 규칙인데도 먼저 센다(2026-12-16). 비밀번호를 대조하기 전에 세고, 맞으면 지워 이어서 틀린 횟수만
남긴다(`PasswordAttemptLimiter`, 7-1-1). 그 전에는 로그인도 옛 방식이라 4개를 동시에 보내면 남은 몫보다 많이 대조할 수 있었다(통합
테스트로 확인: 2번 남았을 때 4번 모두 대조). 2026-12-17부터는 시간이 지나도 남아야 해서 이 카운터가 아니라 별도 표
`password_attempts`에 센다. 올리고 읽기를 한 문장(`INSERT … ON CONFLICT … RETURNING`)으로 하는 것과 별도 트랜잭션은 같다.

로그인의 **IP 한도만** 옛 방식을 유지한다. 한 IP를 여러 사람이 함께 쓰므로 한 사람이 성공했다고 지울 수 없고, 먼저 세면 성공한
로그인까지 쌓인다. 남는 병렬 우회 위험은 WAF IP 제한이 IP당 5분 1000회 넘게, 몇 분 이상 이어지는 경우만
받는다 — 그보다 작은 병렬 우회는 남는다(8-1 "막는 범위").

### 5-4. 검색은 막지 않고 강등

검색은 비로그인 사용자도 쓰는 핵심 기능이라 429로 막으면 사이트가 고장 난 것처럼 보인다.
Google SRE 책은 과부하 대응으로 기능을 낮춰 응답하는 방법(graceful degradation)을 든다
([Addressing Cascading Failures](https://sre.google/sre-book/addressing-cascading-failures/)).
한도를 넘은 IP의 검색은 Gemini 임베딩만 건너뛰고 키워드 검색 결과를 그대로 돌려준다 — Gemini
장애 때 이미 쓰던 폴백 경로와 같다. cursor 목록에서는 내려간 뒤 뒤쪽도 키워드로 유지하고, 키워드로 읽는 쪽은
한도를 쓰지 않는다([`PAGINATION.md`](PAGINATION.md) §5.4).

북마크함 검색도 같은 방식으로 내려간다(2026-12-29 사용자 결정, [`plans/2026-12-29-usage-limits.md`](plans/2026-12-29-usage-limits.md)). 로그인해야
쓰는 기능이라 IP가 아니라 회원으로 세고, 피드 검색의 몫과 섞지 않는다. IP로 세면 같은 와이파이를 쓰는 사람들이 한 몫을 나눠 쓴다.

### 5-5. 한도를 컨트롤러에 둔 이유

`PostService.createPost`는 RSS 봇(`FeedItemProcessor`)도 직접 부른다. 서비스에 한도를 걸면 봇이
회원 한도에 걸릴 수 있어, 사용자 요청 경로인 컨트롤러에서만 건다. `consume`은 자기 트랜잭션으로
짧게 끝나므로 크롤링(수십 초) 동안 카운터 행을 잠그지 않는다.

조회수 집계(`PostService.recordView`)는 같은 카운터를 쓰지만 Service에 있다. 요청을 막는 한도가 아니라 조회수를
올릴지 정하는 규칙이라 결과를 쓰는 곳과 한데 두었고, 봇은 이 메서드를 부르지 않는다(2026-11-11,
[`BE-ARCHITECTURE.md`](BE-ARCHITECTURE.md) §7-3).

링크를 다시 읽는 글 수정의 한도(`post-recrawl`)도 Service(`PostService.updatePost`)에 있다. 다시 읽을지는 저장된 링크와 비교해야 안다.

댓글 한도도 Service(`CommentService.requireWithinRateLimit`)에 있다(2026-12-20). 댓글을 쓰는 봇이 없고, 수정이 외부 링크를 다시 읽는지는
저장된 댓글과 비교해야 안다. 등록·답글은 DB 행을 잠그기 전에 세고, 이미 등록된 댓글을 같은 `Idempotency-Key`로 다시 보낸
요청은 컨트롤러가 처음 댓글을 돌려주므로 세지 않는다(두 요청이 동시에 겹치면 한 번 더 셀 수 있다). 글이 없거나 중복이라 거절된 시도는
센다. 한도에 막힌 시도는 그 한도에 더 쌓이지 않는다. 1분 한도는 시각을 1분 칸으로 나눠 세므로 칸이 바뀌는 순간에 몰아 쓰면 잠깐 10개까지
들어온다.

신고 한도(회원당 하루 20건, 2026-12-28)는 이 카운터를 쓰지 않고 `ReportService`가 신고 표에서 오늘 낸 신고를 센다. 카운터의 24시간 창은
UTC 0시, 곧 한국 시각 오전 9시에 바뀌어서 "오늘은 더 신고할 수 없어요"라고 알리면 틀린 말이 된다. 그래서 한국 시각 자정부터 세고
`Retry-After`도 다음 자정까지로 준다. 처리하지 않은 같은 신고를 다시 보낸 것은 저장하지 않으므로 세지 않는다. 서로 다른 글을 한꺼번에
신고하면 20건을 조금 넘을 수 있지만, 넘어도 해가 없어 막지 않았다.

회원당 폴더 수와 글 하나의 댓글 한도(2026-12-29)도 이 카운터를 쓰지 않는다. 얼마나 자주 하는지가 아니라 지금 얼마나 쌓여 있는지를 보는
한도라, Service가 저장하기 직전에 표의 행을 센다. 지우면 자리가 다시 난다. 이미 끝난 일을 다시 보낸 요청은 한도에 막히지 않아야 해서, 폴더는
같은 이름인지를 먼저 보고 댓글은 `Idempotency-Key`를 먼저 본다. 동시에 보내면 조금 넘을 수 있지만 여유가 커서 잠그지 않았다.

### 5-6. 동시 처리 한계는 Spring 설정이 아니라 Lambda 칸 수가 정한다

일반 서버(EC2, 예전 App Runner)라면 Spring Boot의 `server.tomcat.threads.max`(기본 200)가 서버 한
대의 동시 처리 수를 정한다. 이 레포의 Lambda에서는 **Tomcat이 요청을 받지 않는다** — Tomcat을 만들지 않고(리스닝 소켓 없음),
`LambdaHandler`가 받은 이벤트를 serverless-java-container가 서블릿 요청으로 바꿔 같은 스레드에서 `DispatcherServlet`까지 돌린다
([`DEPLOY.md`](DEPLOY.md) "요청 경로를 serverless-java-container로 처리하는 이유"). 그리고 Lambda는 실행 환경(이하 "칸")
하나에 요청을 한 번에 1건만 넣는다.

```
일반 서버                                   이 레포의 Lambda
┌────────── 서버 1대 ──────────┐            ┌ 칸1 ┐ ┌ 칸2 ┐ ... ┌ 칸10 ┐
│ Tomcat 스레드 200개          │            │요청1│ │요청1│     │요청1 │
│ → threads.max로 동시 처리 조절│            └─────┘ └─────┘     └──────┘
└──────────────────────────────┘            동시 처리 수 = 칸 수(AWS 계정 한도 10)
```

그래서 Tomcat 스레드·`@Async` 풀(`AsyncConfig`)·Hikari 풀을 늘려도 칸당 1건은 바뀌지 않는다
(Hikari 풀 5도 실제로는 칸마다 1개 남짓만 쓴다).

```
동시 처리 한계 = 칸 수(AWS 계정 설정)  ÷  요청 1건이 칸을 잡는 시간(코드가 결정)
```

- **칸 수**는 코드로 못 바꾼다 — Service Quotas 상향 요청(무료, 승인은 AWS 판단)이 필요하다.
- **칸을 잡는 시간**이 코드의 몫이다. 조회는 0.3초 안팎이라 문제가 없고, 칸을 오래 잡는 건 사실상
  글 등록(동기 크롤링, 수 초~수십 초) 하나다(9장 실측).
- 코드 쪽 대책 후보: ① 글 등록을 "빠른 저장 + 비동기 크롤링"으로 바꾸기(효과 가장 큼),
  ② 비로그인 공개 조회를 CloudFront에서 캐싱해 Lambda까지 안 오게 하기(로그인 응답엔 본인
  좋아요·북마크 여부가 들어가 캐싱하면 안 됨 — 인증 전달 방식 조사가 먼저), ③ 외부 호출
  타임아웃 줄이기. 콜드 스타트(새 칸에 1.5~5초)를 더 줄이는 건 유료 Provisioned Concurrency
  영역이다.

### 5-7. 넣지 않기로 한 것 — 부하 테스트 (2026-12-31)

> **결론: 도입하지 않는다. 가장 먼저 막히는 곳(Lambda 동시 실행 10)을 이미 알고, 운영에는 부하를 오래 걸 수 없고, 운영과 같은 시험
> 환경도 없다.** (2026-12-31 사용자 결정)

부하 테스트는 가짜 사용자 여러 명이 동시에 요청을 보내게 해서 몇 명부터 느려지거나 실패하는지 보는 시험이다. 2026-12-31에 FE·BE·infra·admin
저장소를 검색해 도구나 설정이 하나도 없는 것을 확인하고, 넣을지 검토했다.

**거절한 이유**

1. **한계를 이미 안다.** 동시 요청 10건은 모두 성공했고 15건은 5건이 429로 거절됐다(9-2). 2026-12-31에 다시 조회한 계정 한도도 10이다.
   조회 한 건을 0.3초로 보면 초당 약 33건이 상한이다(계산값, 10 ÷ 0.3초).
2. **운영에는 부하를 오래 걸 수 없다.** WAF가 IP당 5분 1,000회(초당 약 3.3회)를 넘으면 막아서(8-1), PC 한 대로는 상한의 10분의 1쯤에서
   막힌다. 짧게 몰아치면 WAF는 통과하지만 10칸이 차서 실제 사용자가 429를 받는다.
3. **운영과 같은 시험 환경이 없다.** 부하 테스트 도구 k6의 문서는 운영과 인프라가 많이 다른 QA 환경을 두고
   [_"애플리케이션의 성능과 확장성을 평가하기에 알맞지 않다"_](https://grafana.com/docs/k6/latest/testing-guides/automated-performance-testing/)
   (번역, Grafana k6 문서)고 쓴다. 복제 환경을 만들면 비용과 관리할 것이 늘어나는데 지금은 글이 514개다(2026-12-31 조회).

**검토한 방법**

| 방법 | 알 수 있는 것 | 넣지 않은 이유 |
|---|---|---|
| 운영에 정기 실행 | 이미 아는 한도 10 | 실제 사용자가 429를 받고, 보내는 IP는 WAF에 막힌다 |
| PR마다 CI에서 실행 | 크게 느려진 변경 | CI 기계마다 값이 흔들릴 것으로 보고(재지 않음), PR 검사 시간이 늘어난다 |
| 로컬 Docker에서 한 번 실험 | 글이 많을 때 여러 명이 동시에 검색하면 얼마나 느려지는지 | 내 PC와 운영 DB의 성능이 달라 "운영은 몇 명까지"를 답하지 못한다. 지금 글 수에서는 급하지 않다 |

**아직 모르는 것**: 여러 명이 동시에 검색할 때의 속도다. 글 10만 개에서 검색 한 쪽이 약 1.1초로 추정된다는 기록은 있지만
([`PAGINATION.md`](PAGINATION.md) 9.3), 동시 접속 없이 잰 값이다.

**다시 검토할 때**

- 우리가 낸 시험이 아닌데 `link-sphere-api-throttles` 알람(8-2)이 울릴 때
- 사람이 몰릴 홍보나 행사를 앞뒀을 때
- 글 등록 비동기화(11장)처럼 칸을 오래 잡는 요청의 구조를 바꿔 전후를 비교할 때

다시 하게 되면 로컬 실험부터 본다. 앱과 임시 DB를 Docker로 띄우는
[`scripts/serving-path-experiment/run.sh`](../scripts/serving-path-experiment/run.sh)를 본뜰 수 있다.

## 6. 데이터 모델

시간 창으로 세는 한도는 기존 `auth_rate_limits`(정본 DDL:
[`src/main/resources/sql/create_auth_rate_limits.sql`](../src/main/resources/sql/create_auth_rate_limits.sql))에
버킷 키 접두사만 늘었다.

| 버킷 키 | 단위 | 쓰는 곳 |
|---|---|---|
| `post-create:member:<회원ID>` | 회원 | 글 등록 |
| `post-recrawl:member:<회원ID>` | 회원 | 링크를 다시 읽는 글 수정 |
| `comment-burst:member:<회원ID>` | 회원 | 댓글·답글 등록, 링크를 다시 읽는 댓글 수정(1분) |
| `comment:member:<회원ID>` | 회원 | 위와 같음(1시간) |
| `login-fail:ip:<IP>` | IP | 로그인 실패(15분). 관리자 사이트 로그인도 함께 센다 |
| `signup:ip:<IP>` | IP | 가입 |
| `email-verify:<이메일 해시>` | 이메일 | 인증 메일 보내기 |
| `email-verify:ip:<IP>` | IP | 위와 같음 |
| `password-reset:<이메일 해시>` | 이메일 | 비밀번호 찾기 메일 보내기 |
| `password-reset:ip:<IP>` | IP | 위와 같음 |
| `admin-recovery:<회원ID>` | 회원 | 관리자 로그인의 복구 코드(1시간) |
| `upload:member:<회원ID>` | 회원 | 이미지 업로드 시작 |
| `upload-burst:member:<회원ID>` | 회원 | 이미지 업로드 시작 |
| `link-preview-burst:member:<회원ID>` | 회원 | 링크 미리보기(작성 중, 1분) |
| `link-preview:member:<회원ID>` | 회원 | 링크 미리보기(작성 중, 1시간) |
| `search-embed:ip:<IP>` | IP | 피드 검색 임베딩 |
| `search-embed:member:<회원ID>` | 회원 | 북마크함 검색 임베딩 |
| `email-availability:ip:<IP>` | IP | 이메일 중복 검사 |
| `post-view:<글ID>:member:<회원ID>` | 글 + 회원 | 조회수 집계(로그인) |
| `post-view:<글ID>:ip:<IP>` | 글 + IP | 조회수 집계(비로그인) |

`<IP>`는 IPv4면 주소 전체, IPv6이면 앞 64비트다(`2001:db8:1:2::/64`, 2026-12-29 사용자 결정,
[`plans/2026-12-29-ipv6-rate-limit.md`](plans/2026-12-29-ipv6-rate-limit.md)). IPv6은 집이나 휴대폰 하나가 주소를 한 묶음으로 받고 기기가 뒤
64비트를 스스로 바꾸므로([RFC 8981](https://www.rfc-editor.org/rfc/rfc8981)), 전체로 세면 같은 사람이 새 사람으로 세어진다. 휴대폰망은 연결마다
64비트 묶음을 하나씩 줘서([RFC 6459](https://www.rfc-editor.org/rfc/rfc6459)), 더 넓게 묶으면 모르는 사람끼리 한도를 함께 쓴다. 키는
`IPBucketKey.resolve`로만 만든다(직접 이으면 `IPBucketKeyUsageTest`가 막는다). 이보다 큰 묶음을 받은 곳은 한도를 여러 번 쓸 수 있고, 받아들인
한계다.

윈도가 시작한 지 하루가 넘은 행은 `account-purge` 잡이 지운다(2026-11-05, 키에 이메일 해시·IP 원문, 조회수 집계 키에는 글 id까지
들어가 쌓아 둘 이유가 없다. `docs/DATA-PROTECTION.md` §7). 가장 긴 윈도가 24시간이라 끝난 윈도만 지워지고, 잡 주기가 4일이라 최대 약
5일 남는다.

비밀번호를 이어서 틀린 횟수는 시간이 지나도 남아야 해서 따로 둔다(2026-12-17, `password_attempts`,
[`V4__create_password_attempts.sql`](../src/main/resources/db/migration/V4__create_password_attempts.sql)).

| `attempt_key` | 단위 | 쓰는 곳 |
|---|---|---|
| `login-fail:<이메일 해시>` | 이메일 | 로그인 |
| `admin-login-fail:<이메일 해시>` | 이메일 | 관리자 사이트 로그인 |
| `password-confirm:<회원ID>` | 회원 | 비밀번호 변경·탈퇴의 현재 비밀번호 확인 |

행은 맞히거나, 메일로 비밀번호를 재설정하거나, 그 이메일로 가입하거나, 탈퇴가 끝나면 지워진다. 나머지는 같은 잡이 마지막으로 틀린 지 30일이
지나면 지우되, 지금 있는 회원의 잠금은 남긴다(`PasswordAttemptRepository.deleteStale`).

## 7. 운영 파라미터

### 7-1. 앱 (코드 상수, 바꾸면 재배포 필요)

| 대상 | 한도 | 위치 |
|---|---|---|
| 글 등록 | 회원당 1시간 20회 | `domain/post/PostController.kt:32-33` |
| 링크를 다시 읽는 글 수정 | 회원당 1시간 20회. 링크를 바꾸거나 제목을 비운 수정만 센다(크롤링과 AI 분석이 다시 돈다). 등록과 따로 센다 | `domain/post/PostService.kt:52-53` |
| 댓글·답글 등록, 링크를 다시 읽는 댓글 수정 | 회원당 1분 5개, 1시간 60개(합쳐서 센다). 링크가 든 댓글은 뒷일로 크롤링을 한 번 돌려 동시 실행 자리 10개 중 하나를 쓴다. 링크가 없거나 이미 읽어 둔 댓글의 본문만 고치는 수정은 세지 않는다. 운영에서 가장 몰린 때가 1분 4개, 1시간 15개였다(2026-12-20 조회) | `domain/comment/CommentService.kt` |
| 글 하나의 댓글 | 답글까지 500개, 본문 합계 500,000바이트(UTF-8). 넘으면 409 `COMMENT_LIMIT_EXCEEDED`. 지운 댓글과 숨긴 댓글은 세지 않는다. 합계가 찬 글에서 더 길게 고치는 수정도 막고, 같은 길이거나 짧아지는 수정은 된다. 정할 때 가장 많은 글이 45개, 약 10KB였다(2026-12-29 조회) | `domain/comment/CommentLimits.kt` |
| 북마크 폴더 수 | 회원당 200개. 넘으면 409 `BOOKMARK_FOLDER_LIMIT_EXCEEDED`. FE는 안내 문구에 숫자를 적으므로 함께 고친다. 정할 때 가장 많은 회원이 27개였다(2026-12-29 조회) | `domain/interaction/BookmarkFolderLimits.kt` |
| 신고 | 회원당 하루 20건. 한국 시각 자정부터 센다(5-5). 처리하지 않은 같은 신고를 다시 보낸 것은 세지 않는다 | `domain/moderation/ReportService.kt:19` |
| 피드 검색 임베딩 | IP당 10분 60회 (초과 시 키워드 검색으로 강등) | `domain/post/PostController.kt:37-38` |
| 북마크함 검색 임베딩 | 회원당 10분 60회 (초과 시 키워드 검색으로 강등). 피드 검색과 따로 세고, 다음 쪽을 받는 것도 한 번으로 센다 | `domain/interaction/BookmarkFolderController.kt` |
| 검색어 단어 수 | 같은 단어를 한 번만 세어 앞 10개만 글자로 찾음 (넘는 단어는 거절하지 않고 의미 검색에만 쓴다. 북마크함 검색도 같다) | `domain/post/PostSearchQuery.kt:80` |
| 이미지 업로드 시작 | 회원당 1분 10장(`UPLOAD_LIMIT_PER_MINUTE`), 1시간 30장(`UPLOAD_LIMIT_PER_HOUR`). 1분 한도를 먼저 세어, 막힌 시도는 한 시간 몫을 쓰지 않는다. 주소를 줄 때 세고, 주소 하나로는 한 번만 올릴 수 있다(서명의 `If-None-Match: *`, 다시 올리면 S3가 412로 거절). 올린 뒤 등록하지 않거나 지운 이미지도 센다(`DELETE /upload/image/{uploadId}`는 몫을 돌려주지 않는다). FE는 안내 문구에 두 숫자를 적으므로 함께 고친다 | `domain/upload/ImageUploadController.kt` |
| 링크 미리보기 | 회원당 1분 5회, 1시간 60회 (URL 입력마다 1회 크롤링, 읽은 결과는 10분 캐시, 읽지 못한 결과는 캐시하지 않음). 1분 한도를 먼저 세어, 막힌 시도는 한 시간 몫을 쓰지 않는다. 사이트를 읽는 시간은 넘어간 주소까지 합쳐 10초까지다(`UrlMetadataExtractor.kt` `TOTAL_TIMEOUT_MILLIS`) | `domain/post/LinkPreviewController.kt:29-32` |
| 목록 `size` | 최대 50 (글 목록·북마크 폴더 글·내 댓글·알림, 관리자 사이트의 글 목록과 신고 목록, 이의 목록) | `global/common/Paging.kt:10` |
| 로그인 실패 | 이메일당 연속 5회면 잠금(429 `PASSWORD_LOCKED`, 비밀번호 재설정으로만 풀림), IP당 15분 20회 | `domain/member/PasswordAttemptLimiter.kt:30`, `domain/auth/AuthService.kt:47-48` |
| 관리자 사이트 로그인 실패 | 이메일당 연속 5회면 잠금. 일반 로그인과 따로 센다. IP는 일반 로그인과 합쳐서 15분 20회 | `domain/member/PasswordAttemptLimiter.kt:30`, `domain/auth/AuthService.kt:47-48` |
| 관리자 복구 코드 | 회원당 1시간 10회. 비밀번호를 맞힌 뒤에만 넣을 수 있다. 코드는 무작위 값이라 찍어 맞힐 수 없고, 거듭 시도하는 것만 막는다 | `domain/auth/AdminPasskeyService.kt:167-168` |
| 현재 비밀번호 확인(비밀번호 변경·탈퇴 합산) | 회원당 연속 5회면 잠금. 로그인과 따로 센다 | `domain/member/PasswordAttemptLimiter.kt:30` |
| 가입 | IP당 1시간 5회 | `domain/auth/AuthService.kt:52-53` |
| 인증메일 재발송 | 이메일당 1시간 3회, IP당 1시간 10회 | `domain/auth/AuthService.kt:56-59` |
| 비밀번호 재설정 요청 | 이메일당 1시간 3회, IP당 1시간 10회 | `domain/auth/PasswordResetService.kt:41-44` |
| 이메일 중복 검사 | IP당 1시간 60회 (초과하면 FE는 확인 전 상태로 돌아가고 실제 중복은 가입 때 409) | `domain/auth/AuthController.kt:58-59` |
| 조회수 집계 | 같은 글을 회원(비로그인은 IP)당 24시간 창에 1회 (넘으면 429가 아니라 조회수를 올리지 않음. 창은 UTC 0시에 바뀜) | `domain/post/PostService.kt:47-48` |

(경로는 `src/main/kotlin/com/example/linksphere/` 기준. "IP당"은 IPv6이면 앞 64비트당이다, 6절)

글 등록·업로드·검색의 값은 2026-10-02에 정한 초안이다. 실제 사용 패턴을 본 적이 없어 넉넉하게
잡았다 — 정상 사용자가 걸린다는 신호(429 로그)가 보이면 올린다. 이 로그는 2026-12-29부터 남는다. 429를 내는 한도를 넘으면
앱 로그에 `[Denied] RATE_LIMIT_EXCEEDED`처럼 한 줄이 남는다. 검색 임베딩과 조회수 집계는 넘어도 429를 내지 않아 줄이 없다. 찾는 쿼리는 [`DEPLOY.md`](DEPLOY.md) "운영 로그 읽기"에 있다.

글 하나의 댓글에 한도를 둔 까닭은 응답 크기다. 댓글 목록은 한 글의 것을 한 번에 모두 보내는데 [Lambda 응답은 6MB를 넘을 수
없다](https://docs.aws.amazon.com/lambda/latest/dg/gettingstarted-limits.html). 500개와 500,000바이트를 채운 목록을 응답 봉투까지 만들어 재니 한글 본문이면
0.69MB, 링크 카드까지 최대로 채우면 3.71MB였다(2026-12-29, 테스트 DB). 모든 값을 극단으로 채운 경우까지 보장하는 값은 아니다. 댓글이
실제로 수백 개로 늘면 한도를 올리지 말고 나눠 받기를 따로 계획한다.

글 등록 한도는 `Idempotency-Key` 조회 뒤에 쓴다(2026-11-04) — 응답이 끊겨 같은 키로 다시 보낸 요청은 한도를 깎지 않고, 20번째
글의 재전송이 429로 보이지 않는다. 인증 메일·재설정 요청은 회원 조회보다 한도가 먼저인 기존 순서라 재전송도 1회를 쓴다.

### 7-1-1. 비밀번호를 이어서 5번 틀리면 잠그는 이유 (2026-12-17 사용자 결정)

한 계정의 비밀번호를 **이어서 5번** 틀리면 잠근다. 시간이 지나도 풀리지 않고, 비밀번호 찾기 메일로 새로 정해야 풀린다. 2026-12-16에는
OWASP·NIST만 보고 "15분 5번, 하루 100번"으로 정했는데, 국내 기준과 맞지 않아 하루 만에 바꿨다
([`plans/2026-12-17-password-lockout-domestic.md`](plans/2026-12-17-password-lockout-domestic.md)). 법률 의견이 아니라 개발자가 원문을 읽고 내린 판단이다.

```mermaid
flowchart TD
  A["비밀번호 입력"] --> B{"이미 5번 틀렸나"}
  B -->|"예"| X["429 PASSWORD_LOCKED"]
  B -->|"아니오"| C["횟수를 올리고 대조"]
  C -->|"맞음"| D["횟수를 지우고 진행"]
  C -->|"1~4번째 틀림"| E["401 INVALID_CREDENTIALS<br/>failedAttempts 2, maxAttempts 5"]
  C -->|"5번째 틀림"| X
  X --> F["메일로 비밀번호를 새로 정함"] --> D
```

| 항목 | 국내 기준 | 우리 |
|---|---|---|
| 틀린 횟수로 막기 | [안전성 확보조치 기준](https://www.law.go.kr/LSW/admRulInfoP.do?admRulSeq=2100000281400) 제5조 6항은 일정 횟수 이상 인증에 실패하면 접근을 제한하라고 한다. 횟수는 정하지 않는다 | **연속 5번**(우리가 정한 값). 맞히면 앞서 틀린 횟수를 지운다 |
| 다시 들여보내기 | [그 안내서 2026.11](https://pipc.go.kr/np/cop/bbs/selectBoardArticle.do?bbsId=BS217&mCode=G010030000&nttId=12611)(PDF 73쪽, [사본](https://pieinc.co.kr/guide/download/personal-information-safety-measures-guide)으로 읽음)은 정당한 사람인지 확인한 뒤에 풀라고 한다 | 가입한 메일로 받은 링크에서 비밀번호를 새로 정해야 풀린다. 시간으로는 풀지 않는다 |
| 몇 번 틀렸는지 | 정한 것을 찾지 못했다 | 첫 번째부터 응답에 싣는다(`failedAttempts`, `maxAttempts`) |

국내 기준이 정하지 않은 곳은 해외 기준으로 채웠다.

- **계정으로 센다.** 실패 횟수는 IP가 아니라 계정에 붙인다([OWASP Authentication](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html) "Account Lockout").
  IP 한도(15분 20번)는 여러 계정을 훑는 것을 막는 보조다.
- **5번은 흔한 값이다.** [ASP.NET Core Identity](https://github.com/dotnet/aspnetcore/blob/main/src/Identity/Extensions.Core/src/LockoutOptions.cs)도
  5번부터 막는다(그쪽은 시간이 지나면 풀린다).
- **없는 이메일도 똑같이 세고 똑같이 답한다.** 다르게 답하면 누가 가입했는지 드러난다.

**로그인과 현재 비밀번호 확인(변경·탈퇴)을 따로 세는 이유**: 켜 둔 기기에서 누가 찍어 봐도 주인이 다른 기기에서 로그인할 수 있어야
한다. 메일로 비밀번호를 재설정하면 둘 다 풀린다. 로그인한 채 비밀번호를 바꾸는 것은 메일 확인이 아니라서 로그인 잠금을 풀지 않는다. 로그인이
잠긴 주인이 켜 둔 기기에서 비밀번호를 바꾸면 다른 기기는 로그아웃되고, 그 기기에서는 메일로 재설정해야 들어간다.

**관리자 사이트의 로그인도 따로 센다**(2026-12-23 사용자 결정). 함께 세면 관리자 사이트에서 틀렸을 때 일반 사이트의 로그인까지 잠긴다.
대신 한 이메일을 두 곳에서 5번씩 시도할 수 있다. 관리자가 아닌 회원은 비밀번호가 맞아도 한 번으로 세고, 데모 계정도 관리자 사이트에서는
잠근다. 하나라도 다르게 세면 그 비밀번호가 맞는지, 그 이메일이 어떤 계정인지 드러난다. 메일로 비밀번호를 재설정하면 두 잠금이 함께 풀린다.

**가입하면 그 이메일의 횟수를 지운다.** 없는 이메일도 세므로, 가입한 줄 알고 5번 틀린 뒤 가입하면 새 계정이 처음부터 잠겨 있게 된다.

받아들인 위험과 예외:

- 남이 이메일만 알면 5번 틀려 주인의 로그인을 잠글 수 있다. 이미 로그인한 기기는 그대로 쓰고, 메일로 바로 풀 수 있다.
- 메일을 받을 수 없는 주소로 가입한 회원은 스스로 풀 수 없다. 원래 비밀번호를 찾을 수 없는 계정이라 요청이 오면 운영자가 확인한다.
- 데모 계정은 비밀번호를 공개했으므로 잠그지 않고 IP만 센다(`MemberRole.sharedCredentials`). 횟수도 싣지 않는다. 다만 대조 전에 세었다가
  지우므로, 6명 이상이 같은 순간에 로그인하면 한 번 `PASSWORD_LOCKED`를 받을 수 있다. 다시 누르면 된다.
- 오래 지켜보면 가입한 이메일인지 짐작할 수 있다. 30일이 지나면 없는 이메일의 잠금은 지워지고 회원의 잠금은 남는다. 또 횟수가 저절로
  0으로 돌아가면 주인이 그사이 로그인했다는 뜻이다.
- 대조하다 서버가 죽은 요청도 틀린 것으로 남는다. 다음에 맞히면 지워진다.

기각한 안:

- **시간이 지나면 풀기**(15분, 하루): 안내서의 "본인 확인 뒤에 풀기"와 어긋난다.
- **`auth_rate_limits`에 함께 두기**: 하루 지난 행을 지우는 표라 잠금이 저절로 풀린다.
- **423으로 답하기**: 옛 화면은 423을 몰라 이유 없이 "로그인에 실패했어요."만 보여 준다. 429면 옛 화면도 "요청이 많아요. 잠시 후 다시
  시도해주세요."라고 막혔다는 것은 알린다.
- **남은 시간(`Retry-After`) 싣기**: 기다려도 풀리지 않으므로 뺐다.

### 7-1-2. 쉬운 비밀번호 막기 (2026-12-17 사용자 결정)

횟수를 막아도 비밀번호가 `password1!`이면 다섯 번 안에 맞힐 수 있다. 가입·비밀번호 변경·재설정에서 **새로 정하는** 비밀번호가 추측하기
쉬우면 400 `WEAK_PASSWORD`로 거절한다(`PasswordStrengthPolicy`). 이미 쓰는 비밀번호는 쉬워도 그대로 로그인된다.

| 막는 것(대소문자 구분 없음) | 예 | 국내 안내서가 든 것 |
|---|---|---|
| 같은 글자 3개 이상 연속 | `aaa97x5!` | 반복 문자(KISA) |
| 3글자 이상 덩어리가 바로 반복 | `135135a!` | 반복 문자(KISA) |
| 숫자·알파벳·키보드 줄에서 이어지는 4글자(거꾸로 포함) | `blue1234!`, `Qwer97!!` | 연속 숫자·키보드 연속(KISA, ISMS-P) |
| 이메일 앞부분(4글자 이상)을 포함 | `hong@…`의 `Hong97!!` | 아이디와 비슷한 것(KISA, ISMS-P) |
| 흔한 단어에 숫자·특수문자만 붙임(`@`→a처럼 바꾼 것 포함) | `password1!`, `P@ssw0rd!` | 사전 단어, 앞뒤에만 붙인 숫자, 비슷한 글자로 바꿈(KISA) |

- 근거는 안전성 확보조치 기준 안내서(2026.11, PDF 153쪽, 7-1-1과 같은 사본),
  [KISA 패스워드 선택 및 이용 안내서](https://www.kisa.or.kr/2060305/form?postSeq=2)(2019),
  [ISMS-P 인증기준 안내서](https://isms-p.or.kr/ntcn/rcsrm/selectGnrlRcsrmList.do)(2023.11, 인쇄 쪽 94)다. ISMS-P 인증은 우리 의무가
  아니라 참고다. **3글자·4글자 같은 경계와 단어 60개는 우리가 정한 값이다.**
- 8자 이상, 영문·숫자·특수문자를 섞는 규칙은 그대로다(`PasswordPattern`).
- FE `PasswordUtil.isWeak`가 같은 규칙으로 입력 중에 알린다. 재설정 화면은 이메일을 몰라 이메일이 든 비밀번호만 서버가 거절한 뒤에 알린다. 한쪽을 바꾸면 다른 쪽과 두 테스트의 예시 표를 함께 고친다. 서버가 최종 판단한다.
- 가입은 IP 한도보다, 변경은 현재 비밀번호 횟수보다 먼저 본다. 쉬운 비밀번호라고 거절된 시도가 가입 횟수나 실패 횟수를 깎지 않는다.
  그래서 현재 비밀번호가 틀렸거나 이미 잠겼어도 새 비밀번호가 쉬우면 400이 먼저 나간다.
- 재설정은 거절하면 트랜잭션이 취소돼 메일 링크가 쓰이지 않은 채로 남는다. 같은 링크로 다시 할 수 있다.

기각한 안과 하지 않는 것:

- **화면에서만 막기**: API를 직접 부르면 지나간다. **서버에서만 막기**: 화면의 조건이 모두 초록인데 눌러야 거절된다.
- **15자 이상으로 늘리고 조합 규칙 없애기**: NIST 기준이다. 국내 예시와 맞지 않아 사용자가 하지 않기로 했다.
- **유출된 비밀번호 목록과 대조하기**: 안내서가 예로 들지만 외부 서비스에 물어봐야 해서 이번에는 넣지 않았다.
- **키보드 모양을 더 막기**(지그재그 `1q2w3e4r!`, 숫자 줄을 Shift로 누른 `!@#$`, 두 줄을 이은 `qweasd`): 2026-12-17에 사용자가 더하지
  않기로 했다. 키보드 모양은 한 줄에서 이어지는 4글자만 본다.

### 7-2. 엣지·알람 (레포 밖, AWS 콘솔에서 관리)

| 항목 | 값 | 위치 | 필요도 · 비용 |
|---|---|---|---|
| Lambda 계정 동시 실행 | 10 (신규 계정 한도, 사용량에 따라 AWS가 자동 상향) | AWS 계정, 2026-10-02 실측 | — |
| Hikari 풀 | 인스턴스당 5 → 최대 10×5=50 DB 연결 | `src/main/resources/application.yml:29` | — |
| WAF rate-based rule | IP당 5분 1000회, **Block** (8-1 런북) | WAF Web ACL `CreatedByCloudFront-bcd729fb` (CLI로만 수정 가능, 8-1) | 권장 · 추가 비용 없음(Free 플랜 규칙 5개 안). 막는 범위가 좁다 — 8-1 |
| WAF 요청 로깅 | **꺼짐** (`get-logging-configuration`이 `WAFNonexistentItemException`) | 같은 Web ACL의 로깅 설정 | 선택 · 비용 미확인 — 아래 |
| API 함수 CloudWatch 알람 4개 (앱 500·`Errors`·`Throttles`·호출 없음) | 8-2 런북 참고 | CloudWatch (ap-northeast-1), SNS `link-sphere-alerts` | 권장 · 무료(프리티어 알람 10개 안) |
| AWS Budgets | 8-3 런북 참고 | Billing 콘솔 | 선택(우선순위 낮음) · 무료(알림만) |

필요도는 2026-10-03 실측(9장)으로 판단했다. 적용 상태(2026-10-11): WAF IP 제한은 **적용(Block)** —
2026-10-03 Count로 넣고 1주 관찰 뒤 2026-10-11 Block으로 전환. Budgets는 미적용(선택). CloudWatch 알람은
2026-11-02 런북(8-2)을 한 줄 명령으로 바꿨다 — 실제 생성 여부는 `describe-alarms`로 확인한다(8-2 "확인").

**WAF 요청 로깅은 꺼둔 채로 둔다(2026-10-12 결정).** 로깅은 막는 기능이 아니라 기록하는 기능이라
꺼져 있어도 방어는 그대로다. 잃는 건 차단 급증을 봤을 때 IP·경로를 바로 확인하는 능력뿐이고, 그건
지표와 샘플 요청으로 대신 본다(8장 "차단 급증 원인 보기"). 비용은 확정하지 못했다:
[CloudFront 정액 요금제 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html)의
기능표에서 "WAF request logs"는 Pro부터 체크돼 있고 이 계정의 Free 칸은 비어 있다 — Free에서 아예
못 켜는지, 켜지되 종량제로 과금되는지는 문서만으로 알 수 없고 시도해 보지 않았다. 종량제라면
CloudWatch Logs로 보낼 때 [CloudWatch 요금](https://aws.amazon.com/cloudwatch/pricing/)의 vended logs
수집 단가(첫 구간 GB당 $0.50)가 붙는다. 켜야 할 때(스파이크 원인을 IP로 가려야 하는데 3시간이
지났을 때 등)는 이름이 `aws-waf-logs-`로 시작하는 로그 그룹을 Web ACL과 같은 리전(us-east-1)에 만들고
`aws wafv2 put-logging-configuration`으로 연결한다([WAF 로그를 CloudWatch Logs로 보내기](https://docs.aws.amazon.com/waf/latest/developerguide/logging-cw-logs.html)
— 이름 규칙·리전·필요 권한). 성공하든 Free 플랜에 막히든 결과를 이 절에 적는다.

## 8. 코드 지도와 자주 하는 수정

| 순서도 단계 | 파일 |
|---|---|
| 한도 계산 (`consume`·`tryConsume`·`requireNotExceeded`) | `global/ratelimit/RateLimitService.kt` |
| 비밀번호 잠금 (로그인·관리자 사이트 로그인·현재 비밀번호 확인) | `domain/member/PasswordAttemptLimiter.kt`, 횟수 저장은 `domain/member/PasswordAttemptRepository.kt` |
| 카운터 upsert·재조회 | `global/ratelimit/RateLimitRepository.kt` (`incrementHit`, `findHitCount`) |
| 429 응답 + `Retry-After` | `global/exception/GlobalExceptionHandler.kt` (`handleRateLimitExceededException`) |
| 실제 요청자 IP | `global/web/ClientIPResolver.kt` |
| IP로 셀 때의 키 (IPv6은 앞 64비트) | `global/ratelimit/IPBucketKey.kt` |
| size 상한 | `global/common/Paging.kt` |

| 하고 싶은 것 | 방법 | 재배포 |
|---|---|---|
| 한도 값 바꾸기 | 7-1 표의 상수 수정 | 필요 |
| 새 엔드포인트에 한도 걸기 | 컨트롤러에 `RateLimitService`를 주입하고 `consume("<기능>:member:$userId", LIMIT, WINDOW)` 호출. IP로 셀 때는 키를 `IPBucketKey.resolve("<기능>", ClientIPResolver.resolve(request))`로 만든다. 막지 않고 강등하려면 `tryConsume` | 필요 |
| 긴급 차단 | WAF rate rule 한도를 낮추거나 IP 차단 규칙 추가(규칙 수 5개 한도 주의) | 불필요 |
| 차단 급증 원인 보기 (로깅 없이) | ① `AWS/WAFV2` `BlockedRequests`를 `ManagedRuleGroup`·`ManagedRuleGroupRule` 차원으로 나눠 어느 규칙인지 본다 ② `aws wafv2 get-sampled-requests --scope CLOUDFRONT --region us-east-1 --rule-metric-name <규칙 지표명>`으로 IP·국가·URI·User-Agent를 본다 — [최근 3시간 안만 조회되고 최대 500건](https://docs.aws.amazon.com/waf/latest/APIReference/API_GetSampledRequests.html)이라 급증을 보면 바로 조회한다 ③ Lambda `Invocations`·`Errors`(ap-northeast-1)로 앱까지 왔는지 본다 ④ 같은 시간에 우리 쪽 테스트(curl·Playwright로 운영 호출)가 있었는지 대조한다 — 9-4 | 불필요 |

### 8-1. 런북: WAF rate-based rule

**왜 두는가**: WAF는 이미 하루 800~1,800건을 알려진 악성 IP·공격 패턴으로 차단 중이다(9장).
목록·상세 같은 공개 조회에는 앱 한도가 없어, 처음 보는 IP 하나가 계속 몰아치면 Lambda 10칸이 차서
사이트 전체가 429가 될 수 있다. 이 규칙은 그중 **한 IP가 몇 분 이상 계속 몰아치는 경우만** 앱 앞에서
막는 보험이다. 추가 비용 없음.

**막는 범위** (2026-10-11 정정 — 2026-10-03에는 "이걸 앱 앞에서 막는 장치는 이것뿐"이라고 적었지만,
아래처럼 막는 범위가 좁다). 5-1에 인용한 AWS 문서대로 이 규칙은 감지까지 보통 30초 안팎이 걸리고,
IP별로 센다.

| 상황 | 막나 |
|---|---|
| 9-2 실측처럼 동시 15건이 한꺼번에 | 못 막는다 — 1000회에 한참 못 미친다 |
| 한 IP가 수십 초만 몰아침 | 못 막는다 — 감지 전에 끝난다 |
| 한 IP가 몇 분 이상 계속 몰아침 | **막는다** — 감지 뒤 그 IP의 추가 요청을 403으로 거절 |
| 여러 IP로 나눠 몰아침 | 못 막는다 — IP별로 센다 |

9-2의 "짧은 몰림 → 429"를 실제로 줄이는 건 이 규칙이 아니라 Lambda 동시 실행 한도 상향과 글 등록
비동기화(5-6, 11장)다.

**적용 상태**: `RateLimit-PerIP`(우선순위 3, IP당 5분 1000회, **Block**). 2026-10-03 Count로 넣고,
1주 관찰(9-3) 뒤 2026-10-11 Block으로 바꿨다. 백업은 운영자 로컬(레포 밖)에 있다 —
`~/waf-backup-2026-10-03.json`(이 규칙 추가 전), `~/waf-2026-10-11/webacl-backup.json`(Block 전환 직전,
이 규칙이 Count인 상태).

**콘솔에서는 안 된다.** 이 Web ACL은 CloudFront Free 정액 플랜에 묶여 있어 WAF 콘솔에
"Add my own rules and rule groups"가 보이지 않고, CloudFront 콘솔 Security 탭의 WAF 섹션에도
Edit 버튼이 없었다(2026-10-03 확인). AWS 문서([Set up rate limiting](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/WAF-one-click-rate-limiting.html))는
Security 탭 → Edit → Rate limiting 경로를 안내하지만 이 배포에서는 그 버튼이 없었다. 대신
**`wafv2 update-web-acl` API는 동작한다**(2026-09-06 XSS 오버라이드, 2026-10-03 이 규칙 모두
CLI로 적용). 이 레포의 `link-sphere-user` 자격 증명으로는 하지 않았다 — 운영자 관리자 자격
증명으로 실행했다.

**적용 절차 (관리자 자격 증명, 레포 밖 빈 폴더에서 한 줄씩)** — `update-web-acl`은 규칙 배열 전체를
다시 보내야 하므로 현재 설정을 백업하고 거기에 덧붙인다.

```bash
# 1) 백업 (되돌릴 때 이 파일 사용)
aws wafv2 get-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 > webacl-backup.json

# 2) 적용: 기존 규칙 + RateLimit-PerIP(Count). 중간 파일 없이 백업에서 바로 꺼낸다
aws wafv2 update-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 --lock-token "$(jq -r .LockToken webacl-backup.json)" --default-action "$(jq -c .WebACL.DefaultAction webacl-backup.json)" --visibility-config "$(jq -c .WebACL.VisibilityConfig webacl-backup.json)" --rules "$(jq -c '.WebACL.Rules + [{"Name":"RateLimit-PerIP","Priority":3,"Statement":{"RateBasedStatement":{"Limit":1000,"EvaluationWindowSec":300,"AggregateKeyType":"IP"}},"Action":{"Count":{}},"VisibilityConfig":{"SampledRequestsEnabled":true,"CloudWatchMetricsEnabled":true,"MetricName":"RateLimit-PerIP"}}]' webacl-backup.json)"

# 3) 확인
aws wafv2 get-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 --query "WebACL.Rules[].[Priority,Name,keys(Action || OverrideAction)[0],Statement.RateBasedStatement.Limit]" --output text
```

- 여러 줄짜리 스크립트(heredoc)를 터미널에 붙여넣으면 괄호가 깨져 실패한 적이 있다 — 위처럼 한 줄
  명령만 쓴다. 성공하면 `{"NextLockToken": ...}`가 나온다.
- 결과 파일이 레포 안에 생기지 않게 레포 밖에서 실행한다(2026-10-03 FE 레포 루트에 생겨 수동 정리).
- `WAFOptimisticLockException`이면 그사이 설정이 바뀐 것 — 1)부터 다시.

**Block 전환 (2026-10-11 완료)**: CloudWatch(us-east-1) → WAFV2 → `CountedRequests`
(Rule=`RateLimit-PerIP`)가 1주 동안 0건이라 정상 사용자가 걸린 흔적이 없었다(9-3). 위 1)로 새로 백업한 뒤
이 규칙의 `Action`만 바꿔 다시 보냈다. 다른 규칙은 그대로 둔다.

```bash
aws wafv2 update-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 --lock-token "$(jq -r .LockToken webacl-backup.json)" --default-action "$(jq -c .WebACL.DefaultAction webacl-backup.json)" --visibility-config "$(jq -c .WebACL.VisibilityConfig webacl-backup.json)" --rules "$(jq -c '.WebACL.Rules | map(if .Name=="RateLimit-PerIP" then .Action={"Block":{}} else . end)' webacl-backup.json)"
```

Count로 되돌리려면 같은 명령에서 `{"Block":{}}`를 `{"Count":{}}`로 바꾼다. 한도 값만 바꿀 때도 같은 방식으로
`.Statement.RateBasedStatement.Limit`만 고친다 — AWS 문서는 설정을 바꾸면 그 규칙의 집계가 초기화돼 최대
1분 동안 제한이 멈출 수 있다고 쓴다([Rate-based rule caveats](https://docs.aws.amazon.com/waf/latest/developerguide/waf-rule-statement-type-rate-based-caveats.html)).

**되돌리기**: 백업 파일의 원래 규칙 배열로 다시 보낸다(lock token은 최신 값으로).

```bash
aws wafv2 update-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 --lock-token "$(aws wafv2 get-web-acl --scope CLOUDFRONT --region us-east-1 --name CreatedByCloudFront-bcd729fb --id 16fc99ed-1f67-4dec-9951-04806ce95699 --query LockToken --output text)" --default-action "$(jq -c .WebACL.DefaultAction webacl-backup.json)" --visibility-config "$(jq -c .WebACL.VisibilityConfig webacl-backup.json)" --rules "$(jq -c .WebACL.Rules webacl-backup.json)"
```

Free 플랜 제약([CloudFront flat-rate 플랜 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html)):
WAF 규칙은 관리형·커스텀 합쳐 5개까지이고(2026-10-03 기준 4개 사용), 차단 응답 코드를 바꿀 수 없어
WAF 차단은 429가 아니라 **403**으로 나간다. FE는 이를 `EDGE_BLOCKED`로 구분한다. 내용 검사 룰과 이
규칙 중 어디에 걸렸는지는 구분할 수 없어, FE 안내 문구(`src/shared/config/texts.ts`의 `edgeBlocked`)는
"내용이 너무 길거나 허용되지 않는 문자"와 "짧은 시간에 많은 요청"을 함께 안내한다(2026-10-12, FE #336). 특정 경로만
더 엄격하게 거는 scope-down이 Free 플랜에서 되는지는 확인하지 못했다(미확인).

### 8-2. 런북: CloudWatch 알람

API 함수 알람 4개가 SNS 주제 `link-sphere-alerts`로 운영자 메일을 보낸다(이미지 검사 함수의 `link-sphere-image-processor-errors`도 같은
주제를 쓴다, `link-sphere-infra` README "이미지 업로드 검사"). 2026-11-02 전까지는 알람이 0개였다 —
도메인 정지로 4시간 전체가 멈췄을 때도 자동으로 알아챈 장치가 없었다(FE `docs/DEPLOY.md`의 clientHold 절).

| 알람 | 지표 | 조건 | 잡는 것 |
|---|---|---|---|
| `link-sphere-api-app-5xx` | `LinkSphere/App5xx` (아래 로그 지표), Sum | 5분 동안 ≥ 1 | 컨트롤러까지 온 요청이 500으로 끝났다 |
| `link-sphere-api-errors` | Lambda `Errors` (FunctionName=link-sphere-api), Sum | 5분 동안 ≥ 1 | 함수 자체가 예외로 끝났다 — 백그라운드 잡 밖으로 나온 예외(탈퇴 회원의 영구 삭제 실패 포함), 인증 필터의 DB 예외, 타임아웃 |
| `link-sphere-api-throttles` | Lambda `Throttles` (FunctionName=link-sphere-api), Sum | 5분 동안 ≥ 1 | 동시 실행 10칸이 다 찼다 — 한도 상향 요청을 검토할 신호 |
| `link-sphere-api-no-invocations` | Lambda `Invocations` (FunctionName=link-sphere-api), Sum | 5분 칸 3개 모두 < 1, 기록 없음도 울림 | 함수가 멈췄다 — 스냅샷을 다시 만들다 시작에 실패한 경우 등(아래 "멈춤 알람") |

**왜 두 가지(앱 500 · `Errors`)가 다 필요한가.** `Errors`는 함수 자체가 실패한 경우만 센다 — Spring은
500도 정상 HTTP 응답으로 돌려주므로 세지지 않는다. 실제로 2026-10-03 실측 중 500이 4건 났는데도 30일
내내 `Errors`는 0이었다. 그래서 앱 500은 로그 기반 지표(metric filter)로 따로 센다. 반대로 `Errors`에만
잡히는 실패도 있다:

- 백그라운드 잡(`ai-analysis`·`post-reanalysis`·`comment-postprocess`·`feed-crawl`·`feed-item`·`account-purge`·
  `orphan-image-gc`·`youtube-refresh`·`og-thumbnail`·`og-thumbnail-backfill`) 밖으로 나온 예외는 `LambdaHandler.dispatch`가
  잡지 않아 그대로 함수 밖으로 나간다. 비동기 호출은 두 번 재시도하므로 실패 1건이
  `Errors`를 최대 3번 올리지만, 임계값이 1이라 메일은 같다. 회원마다 오류를 잡아 두는 `account-purge`도 실패가 있었으면 다 돌고 난
  뒤 예외로 끝난다(2026-12-31). 잡이 안에서 잡고 넘어가는 실패는 정상 종료라 **메일이 오지 않고** 로그로 찾는다. AI 분석
  (글의 분석 상태에도 남음), 다시 분석·피드 글·유튜브 새로 확인·사본 소급의 한 건, 피드 출처 하나 읽기(`feed_sources.last_error`에도
  남음), 댓글 알림, 고아 이미지의 파일 지우기가 그렇다.
- 인증 필터(`SessionAuthenticationFilter`)에서 난 예외는 `GlobalExceptionHandler`를 거치지 않아 로그 지표에
  안 잡히고, 함수 실패로 끝난다.
- 타임아웃도 여기에 든다 — Lambda 문서는 `Errors`에 _"런타임이 던지는 예외"_ 가 포함되고 _"런타임은 타임아웃·설정
  오류 같은 문제에 오류를 돌려준다"_ (번역, [Lambda 지표](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html))고
  쓴다.

예전 판단("`Errors` 알람은 만들지 않는다", 2026-10-03)은 "앱 500은 안 잡힌다"는 사실에서 나왔는데, 그 사실은
그대로이고 위 두 경우를 놓쳤던 것이다(2026-11-02 정정).

**멈춤 알람 (2026-12-23).** 위 세 알람은 함수가 멈춘 상태를 못 잡을 가능성이 크다. 멈춘 함수의 호출은 _"요청 거절과 그 밖의 호출
오류는 Invocations에도 Errors에도 세지 않는다"_ (번역, [Lambda 지표](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html))는
쪽에 들고, 앱이 뜨지 못하면 앱 로그도 없다. 그래서 반대로 센다. 깨우기 신호(`docs/DEPLOY.md` 6장)가 5분마다 오므로 15분 동안 실행
기록이 하나도 없으면 멈춘 것으로 본다. 이 알람만 누락 데이터를 "위반"(`breaching`)으로 처리한다 — 기록이 없는 것 자체가 신호라서다.
정본은 `link-sphere-infra`의 `lib/baseline-stack.ts`(`NoInvocationsAlarm`)이고, 돈이 드는 바깥 검사(Route 53 상태 검사,
Synthetics) 대신 고른 것이다(infra 이슈 61, 2026-12-23 사용자 결정).

- **울리면 먼저 볼 것**: 사이트와 `https://linksphere.click/api/actuator/health`를 연다. 열리면 오경보다 — 깨우기 규칙
  `link-sphere-api-warmup`이 꺼졌거나 AWS 지표 전송이 늦은 경우다. 안 열리면 `docs/SECRETS-AND-CONFIG.md` §9-1의
  복구(BE 배포를 `main`에서 다시 실행)로 간다.
- **확인한 것**: 만든 직후 운영은 `OK`(지난 5분 칸 3개에 실행 1번씩), 깨우기 규칙이 꺼진 서울 시험 단계는 `no datapoints were
  received for 3 periods and 3 missing datapoints were treated as [Breaching]`으로 `ALARM`이었다(2026-12-23, `describe-alarms`). 메일 시험(위 "확인" 3번)은
  하지 않았다 — 기존 알람과 같은 주제라 메일 경로는 2026-11-02 시험으로 갈음했다(사용자 결정).
- **확인하지 못한 것**: 실제로 멈춘 함수에서 울리는지는 운영을 일부러 멈출 수 없어 보지 못했다. DB 장애는 못 잡는다 — 앱은 DB가
  죽어도 503을 정상 실행으로 돌려준다. 그 경우는 FE 업타임 검사가 맡는다.

**영구 삭제 실패로 온 메일 (2026-12-31).** `link-sphere-api-errors` 메일이 오전 7시(KST)가 조금 지나 왔으면 4일마다 도는
`account-purge`일 수 있다. 앱 로그에서 `[AccountPurge]`를 찾는다. 재시도는 1분 뒤와 그 2분 뒤에 돌기 때문에 몇 분 기다렸다가 본다.

마지막 실행이 어떻게 끝났는지를 본다.

- **예외 없이 끝났다**: 재시도로 풀렸다. 할 일이 없다.
- **예외로 끝났고 `[AccountPurge] 퍼지 실패` 줄이 있다**: 그 회원의 개인정보가 아직 남아 있다. 그 줄에서 회원 id와 원인을 보고 고친다.
  대상으로 남아 있으므로 고치면 다음 실행에서 지워진다.
- **예외로 끝났고 `[AccountPurge] 완료` 줄이 `failed=0`이다**: 뒤따르는 행 삭제(한도 기록, 알림 등)가 실패했다. 완료 줄은 행 삭제보다
  먼저 찍히므로 이 줄만 보고 괜찮다고 판단하지 않는다.
- **`[AccountPurge] 완료` 줄이 없다**: 대상을 찾는 조회부터 실패했거나 함수가 시간을 넘겨 끊겼다.

**로그 지표 패턴.** 지표 필터 `link-sphere-api-app-5xx`(비공개 저장소 `link-sphere-infra`의 `lib/baseline-stack.ts`)가
아래 패턴에 맞는 로그 한 줄을 `App5xx` 1로 센다. Lambda 로그는 한 줄에 JSON 하나다(Spring Boot logstash 형식,
`LambdaHandler`의 `logging.structured.format.console` — 키는 `@timestamp`·`level`·`logger_name`·`message`·`stack_trace`·`awsRequestId` 등). 앱 500은
`GlobalExceptionHandler`가 ERROR로 남기는 두 줄뿐이라(`Spring MVC error`·`Unhandled exception`) 그 로거로
좁힌다. 모든 ERROR에 걸면 FCM·Gemini·메일의 일상적인 실패(각 서비스가 ERROR로 남기고 계속 진행)로 메일이
쏟아진다. 2026-11-02 Logs Insights로 지난 30일을 세어 보니 ERROR는 1건(`PostAIService`)이었고
`GlobalExceptionHandler`는 0건이었다.

**처음 적용한 기록 (2026-11-02, CloudShell, ap-northeast-1).** 주제·구독·지표 필터·알람은 지금 `link-sphere-infra`
코드가 정본이라 값을 바꾸려면 그 저장소의 PR로 한다. 아래 명령은 어떻게 만들었는지의 기록이고 다시 실행하지 않는다.
당시 한 줄씩 붙여넣었다(여러 줄 스크립트는 깨진 적이 있다 — 8-1). 이메일은 변수로만 쓰고 레포에 남기지 않는다. 첫
줄은 로그 형식 확인이다 — 최근 하루의 로그 한 줄을 받아 `level`·`logger_name` 키가 그대로인지 본다. ERROR는
드물어(위 측정) 금방 끝나는 INFO 줄로 본다. 키 이름이 바뀌었으면 코드의 지표 패턴도 고쳐야 한다.

```bash
aws logs filter-log-events --region ap-northeast-1 --log-group-name /aws/lambda/link-sphere-api --start-time $(( ($(date +%s) - 86400) * 1000 )) --filter-pattern '{ $.level = "INFO" }' --max-items 1 --query 'events[0].message' --output text
ALERT_EMAIL='운영자 메일 주소'
TOPIC_ARN=$(aws sns create-topic --region ap-northeast-1 --name link-sphere-alerts --query TopicArn --output text)
aws sns subscribe --region ap-northeast-1 --topic-arn "$TOPIC_ARN" --protocol email --notification-endpoint "$ALERT_EMAIL"
aws cloudwatch put-metric-alarm --region ap-northeast-1 --alarm-name link-sphere-api-app-5xx --namespace LinkSphere --metric-name App5xx --statistic Sum --period 300 --evaluation-periods 1 --threshold 1 --comparison-operator GreaterThanOrEqualToThreshold --treat-missing-data notBreaching --alarm-actions "$TOPIC_ARN"
aws cloudwatch put-metric-alarm --region ap-northeast-1 --alarm-name link-sphere-api-errors --namespace AWS/Lambda --metric-name Errors --dimensions Name=FunctionName,Value=link-sphere-api --statistic Sum --period 300 --evaluation-periods 1 --threshold 1 --comparison-operator GreaterThanOrEqualToThreshold --treat-missing-data notBreaching --alarm-actions "$TOPIC_ARN"
aws cloudwatch put-metric-alarm --region ap-northeast-1 --alarm-name link-sphere-api-throttles --namespace AWS/Lambda --metric-name Throttles --dimensions Name=FunctionName,Value=link-sphere-api --statistic Sum --period 300 --evaluation-periods 1 --threshold 1 --comparison-operator GreaterThanOrEqualToThreshold --treat-missing-data notBreaching --alarm-actions "$TOPIC_ARN"
```

`subscribe` 직후 받은 메일에서 "Confirm subscription"을 눌러야 알림이 간다. 누락된 데이터는 "양호"로
처리한다(요청 없는 시간대에 경보 상태가 되지 않게). 복구(OK) 메일은 받지 않는다 — 세 지표 모두 실패 횟수라,
OK는 "지난 5분에 실패가 없었다"는 뜻일 뿐 복구 확인이 아니고 사건마다 메일이 2통이 된다.

지표 필터는 이때 CLI로 `app-5xx`라는 이름으로 만들어 스택 밖에 있었다. 필터가 지워지면 500이 나도 알람이 울리지 않을 수
있고 스택만 보는 drift 검사도 못 잡아서, 2026-11-07 같은 값의 `link-sphere-api-app-5xx`를 코드로 만들고 옛 필터를
지웠다. 기존 리소스를 스택에 넣는(`cdk import`) 경로가 없어 새 이름으로 옮겼다.

**확인.**

```bash
aws sns list-subscriptions-by-topic --region ap-northeast-1 --topic-arn "$TOPIC_ARN" --query 'Subscriptions[].SubscriptionArn' --output text
aws logs test-metric-filter --region ap-northeast-1 --filter-pattern '{ ($.level = "ERROR") && ($.logger_name = "com.example.linksphere.global.exception.GlobalExceptionHandler") }' --log-event-messages '{"level":"ERROR","logger_name":"com.example.linksphere.global.exception.GlobalExceptionHandler","message":"Unhandled exception"}' '{"level":"ERROR","logger_name":"com.example.linksphere.domain.post.PostAIService","message":"x"}'
aws cloudwatch set-alarm-state --region ap-northeast-1 --alarm-name link-sphere-api-app-5xx --state-value ALARM --state-reason "manual test"
aws lambda invoke --region ap-northeast-1 --function-name link-sphere-api:prod --cli-binary-format raw-in-base64-out --payload '{"linksphereJob":"comment-postprocess","event":{}}' /tmp/errors-test.json
aws cloudwatch describe-alarms --region ap-northeast-1 --alarm-name-prefix link-sphere-api --query 'MetricAlarms[].[AlarmName,StateValue]' --output text
```

1. 구독 ARN이 `PendingConfirmation`이 아니면 승인된 것이다.
2. `test-metric-filter`는 첫 줄(eventNumber 1)만 맞아야 한다. 지난 30일에 실제 앱 500 로그 줄이 없어(위 측정)
   형식 확인에서 본 키 이름으로 만든 줄로 시험한다.
3. `set-alarm-state`는 실제 지표와 상관없이 상태만 바꿔 메일 경로를 시험한다 — 경보 메일이 오고, 다음 평가(최대
   5분)에 조용히 OK로 돌아온다. 나머지 두 알람도 이름만 바꿔 같은 방법으로 시험한다.
4. `lambda invoke`는 `Errors`를 실제로 한 번 올린다. 빈 `event`는 `CommentPostProcessEvent`의 필수 값
   `commentId`가 없어 역직렬화(`CommentPostProcessJobHandler.handle`)에서 실패하므로 서비스는 호출되지 않는다(부작용 없음).
   동기 호출이라 재시도도 없다. 응답에 `"FunctionError": "Unhandled"`가 찍히고 5분 안에 errors 알람 메일이 온다.

**전체 경로 확인.** 위 2·3번은 패턴과 메일 경로를 따로 볼 뿐이라, 로그 → 필터 → 지표 → 알람이 이어지는지는 실제 500이
나야 알 수 있다. 2026-11-07 기준 지난 30일 실제 앱 500 로그가 0건이어서(`filter-log-events`로 직접 잼) 시험용
스트림에 같은 형식의 줄을 직접 썼다. 알람 메일이 1통 오니 진짜 장애가 아닌 줄 알고 실행하고, 쓴 줄이 ERROR 검색에
나오지 않게 끝나면 스트림을 지운다. 로그를 쓰는 권한이 있어야 해서 CloudShell에서 한 줄씩 실행한다.

```bash
aws logs create-log-stream --region ap-northeast-1 --log-group-name /aws/lambda/link-sphere-api --log-stream-name manual-filter-test
printf '[{"timestamp":%s000,"message":"{\\"level\\":\\"ERROR\\",\\"logger_name\\":\\"com.example.linksphere.global.exception.GlobalExceptionHandler\\",\\"message\\":\\"manual filter test\\"}"}]' "$(date +%s)" > /tmp/filter-test.json
aws logs put-log-events --region ap-northeast-1 --log-group-name /aws/lambda/link-sphere-api --log-stream-name manual-filter-test --log-events file:///tmp/filter-test.json
aws cloudwatch describe-alarms --region ap-northeast-1 --alarm-names link-sphere-api-app-5xx --query 'MetricAlarms[0].[StateValue,StateReason]' --output text
aws logs delete-log-stream --region ap-northeast-1 --log-group-name /aws/lambda/link-sphere-api --log-stream-name manual-filter-test
```

필터가 하나인 지금은 `StateReason`의 값이 `1.0`이어야 한다. 2026-11-07 시험에서는 줄을 쓴 지 약 20초 뒤 `ALARM`이 됐고
값이 `2.0`이었다. 옛 필터와 새 필터가 함께 있어 한 줄이 두 번 세진 것이고, 이것으로 두 필터가 모두 동작하는 걸 확인한 뒤 옛
필터를 지웠다. 알람은 15분 뒤(15:19:07 → 15:34:07 KST) `OK`로 돌아왔다. 지표 `LinkSphere/App5xx`의 2026-11-07 15:18(KST)
값 2는 이 시험 값이고 실제 500이 아니다.

비용: CloudWatch 표준 알람은 지표 10개까지 무료이고 넘으면 개당 월 $0.10이다
([CloudWatch 가격](https://aws.amazon.com/cloudwatch/pricing/)). 같은 페이지의 무료 한도에는 _"지표 10개(사용자
지정 지표와 세부 모니터링 지표)"_ (번역)도 있다 — 로그 지표 `App5xx`가 여기에 세지는지는 페이지에 따로 적혀 있지
않지만(미확인), 세진다 해도 1개라 한도 안이다. SNS 이메일의 무료 한도는 가격 페이지에서 숫자를 확인하지 못했다(미확인) — 알람 메일은 문제 시에만
오므로 실질 비용은 0에 가깝다.

Lambda 문서에 따르면 throttle된 요청은 `Invocations`에도 `Errors`에도 세지 않는다
([Lambda 지표](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html)) — 그래서
`Throttles`를 따로 봐야 한다.

### 8-3. 런북: AWS Budgets

비용: 알림만 쓰면 무료다 — _"예산을 모니터링하고 알림을 받는 것은 무료다"_ (번역,
[AWS Budgets 가격](https://aws.amazon.com/aws-cost-management/aws-budgets/pricing/)). 자동 조치(budget
action)와 리포트는 유료라 쓰지 않는다. 우선순위는 낮다 — 9월 요금이 약 $4.6이고 Lambda는 무료
한도 안($0)이며, WAF IP 제한(Block)이 한 IP가 계속 몰아치는 요금 폭증은 막는다(여러 IP로 나눈 경우는
못 막는다 — 8-1 "막는 범위").

Billing → Budgets → Create budget → Cost budget, 월 $10(예시) → 알림 2개: 실제 비용 80%, 예측 비용
100%, 운영자 이메일.

Budgets는 차단 장치가 아니다. AWS 문서는 _"알림을 받기 전에 임계값을 넘는 비용이 발생할 수
있다"_ (번역,
[AWS Budgets](https://docs.aws.amazon.com/cost-management/latest/userguide/budgets-managing-costs.html))고
밝힌다 — 늦게 오는 경보로만 생각한다.

## 9. 검증 결과

- 단위 테스트: `RateLimitServiceTest`(consume·tryConsume 경계값, Retry-After 범위),
  `PostServiceTest`(강등 시 Gemini 미호출, size 100000 → 50), `AuthServiceTest`·`PasswordResetServiceTest`
  (consume 전환) 통과
- 실제 DB 동작(운영, 2026-10-03, 없는 이메일로 curl — 본문 해시 헤더 `x-amz-content-sha256` 필수)
  - `GET /api/post?size=100000` → 전체 231건 중 50건 응답
  - 비밀번호 재설정 요청 4회 → 200 ×3, 429 ×1 + `Retry-After: 915`
  - (BE #62 배포 후) 로그인 실패 7회 → 401 ×5, 429 ×2 / 인증메일 재발송 4회 → 200 ×3, 429 ×1

### 9-1. 트래픽 실측 (2026-09-03 ~ 10-03, CloudWatch 읽기 전용 조회)

| 지표 | 값 |
|---|---|
| Lambda 호출 | 하루 144~4,276회. 바닥선 약 300회는 5분 워밍 핑(하루 288회) |
| 동시 실행 최대 | 대부분 2~6. 2026-09-08 12:50(KST)에 한 번 10, 그때 Throttles 3건(원인 미확인) |
| Lambda `Errors` | 30일 내내 0 (앱 500은 세지 않는다 — 8-2) |
| Duration | 평균 약 0.12초, 최대 45.6초 |
| WAF 차단 | 2026-09-29부터 하루 800~1,800건. 대부분 IP 평판 규칙, Common 규칙 하루 240~510건 |
| 9월 AWS 요금 | 약 $4.6 (도메인 $3, Route 53 $0.5, Secrets Manager $0.4, S3 $0.3 등). Lambda $0 |

### 9-2. 동시 요청 실측 (운영, 2026-10-03 11:20 KST, `GET /api/post?page=0&size=10`)

직접 측정. 방법: `seq N | xargs -P N -I{} curl -s -o /dev/null -w "%{http_code} %{time_total}\n" <URL>`을
N=5·10·15로 8초 간격 실행(총 30건).

| 동시 요청 | 결과 | 응답 시간 |
|---|---|---|
| 5 | 200 ×5 | 0.56초 / 1.7~1.8초 ×3 / 5.4초 ×1 |
| 10 | 200 ×10 | 0.29~0.44초 ×7 / 1.7~2.0초 ×3 |
| 15 | 200 ×10, **429 ×5** | 429는 0.17초에 즉시 거절, 200은 0.27~1.0초 |

- 한도는 정확히 10이다. 넘친 요청은 앱까지 가지 않고 Lambda 입구에서 즉시 429가 된다.
- 새 칸을 띄우면(콜드 스타트) 1.5~5초가 더 걸린다. 이미 떠 있는 칸은 0.3초 안팎.
- DB는 동시 10건에서 병목이 아니었다(떠 있는 칸 7개가 동시에 0.3~0.4초).
- 이런 시험을 정기적으로 돌리지는 않는다. 이유는 5-7에 있다.

### 9-3. WAF Count 관찰 (2026-10-03 13:00 ~ 10-11 11:35 KST)

직접 측정. 방법: `aws cloudwatch get-metric-statistics --region us-east-1 --namespace AWS/WAFV2`에
`Name=WebACL,Value=CreatedByCloudFront-bcd729fb`와 `Name=Rule,Value=<규칙>`을 주고 5분(`--period 300`)
합계를 받았다(데이터포인트 1,440개 제한 때문에 기간을 둘로 나눠 조회). Lambda 지표는 ap-northeast-1
`AWS/Lambda`, `FunctionName=link-sphere-api`.

| 지표 | 값 |
|---|---|
| `CountedRequests` (Rule=`RateLimit-PerIP`) | **0건** — `list-metrics`에도 이 지표가 없다(한 번도 기록된 적 없음) |
| `AllowedRequests` (Rule=ALL) | 총 13,100건. **사이트 전체 5분 최대 544건**(10-03 18:20) — IP 하나가 1000을 넘을 수 없었다 |
| `BlockedRequests` (Rule=ALL) | 총 8,122건. 10-08 22:50에 5분 2,280건 급증 — 전부 Common 규칙의 `NoUserAgent_Header`(User-Agent 없는 요청) |
| Lambda 동시 실행 최대 / Throttles | 7(10-08) / 0건 |

- 우리 쪽 요청이 걸릴 위험도 확인했다. FE Lighthouse CI는 화면을 localhost 프리뷰로 띄우고 API만
  운영으로 보낸다(4개 URL × 5회, FE `lighthouserc.cjs`). FE e2e는 `page.route()` 모킹이라 운영에 요청을
  보내지 않는다.
- 10-08 급증은 우선순위 1(Common)에서 이미 막혀 이 규칙(우선순위 3)까지 오지 않았다. WAF는 Block
  같은 종료 동작이 나오면 나머지 규칙을 평가하지 않는다([Rule actions](https://docs.aws.amazon.com/waf/latest/developerguide/waf-rule-action.html)).
  초당 약 7.6건이라 전부 API로 갔더라도 조회 0.3초 기준 칸 2~3개 정도였을 것으로 추정한다. 지표에
  경로가 없어 API로 간 요청인지도 알 수 없다.
- 결론: 0건은 "Block으로 바꿔도 정상 사용자가 막히지 않는다"는 근거이지, 이 규칙이 필요하다는 근거는
  아니다. 비용 0·오탐 0·한 줄로 되돌릴 수 있어 보험으로 Block을 택했다(8-1 "막는 범위").

### 9-4. 차단 급증 원인 확인 (2026-10-03, 10-12)

CloudFront 보안 대시보드에서 10-02부터 차단이 늘고 국가가 다양한 걸 보고 확인했다. 직접 측정. 방법:
8장 "차단 급증 원인 보기"의 ①③④, 인증서 발급 시각(`aws acm list-certificates --region us-east-1`).
날짜별 합계는 10-02 행만 KST 기준이고 나머지는 CloudWatch 일 단위(UTC 자정 기준)다.

| 확인한 것 | 결과 |
|---|---|
| 차단이 시작된 날 | 08-04~09-28은 09-06(40건)·09-11(10건)을 빼면 0건. 09-29부터 하루 수백~1,800건 |
| 같은 날 일어난 일 | 09-29 13:49(KST) `linksphere.click` ACM 인증서 발급 — 그 전엔 `*.cloudfront.net` 주소뿐이었다 |
| 10-02 차단 2,384건 (그날 WAF 평가 요청의 53%) | IP 평판 Reconnaissance 목록 1,815건(16시 한 시간에 1,009건), User-Agent 없음 424건, 취약 경로·LFI 129건. 같은 시간 우리 쪽 운영 호출 없음 → 외부 |
| 10-02 22시~10-03 01시 Lambda 호출 급증 (시간당 최대 355회, 평소 12회) | 우리 Claude 세션의 Playwright 운영 테스트(FCM 푸시·CSP 확인). Lambda 로그의 FCM 토큰 등록 시각이 그 세션의 운영 호출 시각과 분 단위로 겹쳤다 |
| 10-03 11시 Throttles 5건 | 9-2의 동시 요청 실측 |
| 10-03~10-12 | 차단 하루 162~3,187건(10-08의 3,098건은 User-Agent 없음, 9-3), Lambda `Errors`·`Throttles` 0건 |

- 차단이 인증서 발급 당일 시작된 건, 공개 인증서가 CT(Certificate Transparency) 로그에 올라가면 곧바로
  스캔이 들어온다는 관찰과 맞는다. Pletinckx 외(UC Santa Barbara 등)의
  [IEEE EuroS&P 2023 논문](https://sites.cs.ucsb.edu/~chris/research/doc/eurosnp23_certvuln.pdf)은 허니팟
  실험에서 _"인증서를 CT 로그에 추가하면 항목을 공개한 지 불과 몇 초 만에 네트워크 탐침이 들어온다"_ (번역)고
  보고했다. 우리 쪽은 로깅이 꺼져 있어 IP로 확인하지 못했고, 시간이 일치한다는 것만으로 본 추정이다.
- 결론: 외부 스캔은 전부 WAF에서 막혔고 앱 에러는 없었다. Lambda 쪽 급증은 우리 테스트였다. 조치 없음 —
  공개 도메인이면 계속 들어오는 배경 트래픽으로 본다.

## 10. 시행착오

아래 두 가지는 배포 후 겪은 버그가 아니라 설계 중에 발견하고 피한 함정이다.

- 처음엔 `INSERT ... RETURNING hit_count` 한 문장으로 원자화하려 했다. 레포에 선례가 없고 DB 통합
  테스트가 없어 검증이 어려워, 기존 `incrementHit` 뒤에 같은 트랜잭션에서 다시 읽는 방식으로 바꿨다.
  다시 읽을 때 엔티티 조회(`findByBucketKeyAndWindowStart`)를 쓰면, 같은 트랜잭션에서 그 행을 먼저
  읽어 둔 적이 있을 때 영속성 컨텍스트가 옛 값을 돌려준다. 그래서 숫자만 읽는 native 쿼리
  `findHitCount`를 따로 만들었다.
- 글 목록 서비스는 `readOnly` 트랜잭션이라 그 안에서 카운터를 쓰면 Postgres가 쓰기를 거부한다.
  그래서 처음에는 검색 카운터를 컨트롤러(트랜잭션 밖)에서 세고 결과만 서비스에 넘겼다. 지금은 임베딩을
  부를 때만 세도록 컨트롤러가 세는 함수를 넘기고 서비스(`getPostsByCursor`)가 안에서 부른다.
  `tryConsume`이 `REQUIRES_NEW`(5-3)라 읽기 전용 트랜잭션 안에서 불러도 따로 커밋된다.

### 배포 후 발견: 로그인 실패 한도가 한 번도 세지지 않았다 (2026-10-03)

이 문서의 변경(BE #61)을 배포한 뒤 실측하다가 발견했다. 원인은 둘 다 "카운터 기록이 호출부
트랜잭션의 롤백에 휩쓸린다"는 같은 계열이다.

1. **로그인 실패 한도 무력화** — `AuthService.login`은 실패를 기록(`recordHit`)한 직후
   `InvalidCredentialsException`을 던진다. `recordHit`가 `login`의 트랜잭션에 합류해 있어서, 그
   예외로 트랜잭션 전체가 롤백될 때 방금 올린 카운터도 함께 사라졌다. 운영에서 없는 이메일로
   로그인을 7번 실패시켜 모두 401(429 없음)인 것으로 확인했다. 인증 하드닝(2026-09-28) 도입
   때부터 이 상태였던 것으로 보인다 — mock 단위 테스트는 트랜잭션 전파를 재현하지 못해 잡지
   못했다.
2. **없는 이메일로 인증메일 재발송 → 500** — `MemberService`는 클래스 전체가
   `@Transactional(readOnly = true)`라, 회원이 없을 때 `findByEmail`이 던진 예외가 그 경계를
   지나며 호출부 트랜잭션을 rollback-only로 표시했다. `AuthService`가 예외를 잡고 정상 종료해도
   커밋 시점에 `UnexpectedRollbackException`이 나 500이 됐다. "가입 여부와 무관하게 항상 같은
   응답"이라는 의도와 달리, 응답 코드(200 vs 500)로 가입 여부가 드러났다.

해법: 기록 메서드를 `REQUIRES_NEW`로 분리했고(레포 선례 `MemberSessionRepository.revokeFamily`와
같은 이유·해법), 회원 조회는 예외 대신 null을 돌려주는 `MemberService.findByEmailOrNull`(지금 이름은 `findCredentialsByEmailOrNull`)로 바꿨다.

## 11. 남은 것

- Budgets는 선택 — 7-2 표
- WAF 요청 로깅은 꺼둠(2026-10-12) — Free 플랜에서 켜지는지·비용은 미확인. 다음에 차단 급증을 IP로
  가려야 할 때 켜 보고 결과를 7-2에 적는다
- Lambda 동시 실행 한도 상향 요청 검토 (Service Quotas, 무료) — 5-6, 9-2
- 글 등록을 "빠른 저장 + 비동기 크롤링"으로 — 칸을 오래 잡는 유일한 요청 제거(5-6). 별도 계획
- 비로그인 공개 조회 CloudFront 캐싱 — 인증 전달 방식 조사부터(5-6)
- 좋아요·북마크 회원별 한도 (WAF IP 제한으로 충분하다고 보고 보류. 댓글은 2026-12-20에 더했다, 5-5)
- Gemini 서킷 브레이커, SQS/DLQ 전환
- WAF·CloudFront 설정의 코드화(IaC) — Lambda·알람·IAM 등은 비공개 저장소 `link-sphere-infra`의 코드로 관리해 PR로 바꾼다(2026-11-06부터, FE `docs/DEPLOY.md` "AWS 설정 코드화(CDK)"). 회원 사이트의 WAF·CloudFront는 아직 그 범위 밖의 다음 후보라(관리자 사이트의 것은 그 저장소 코드에 있다) 레포와 어긋날 수 있다(CloudFront는 FE 매일 검사가 본다)

## 12. 용어 사전

| 용어 | 뜻 |
|---|---|
| rate-based rule | 집계 키(여기선 IP)별로 일정 시간 동안 요청 수를 세다가 한도를 넘으면 정해 둔 동작(Count·Block)을 적용하는 WAF 규칙 |
| Count / Block (WAF 규칙 동작) | 규칙에 걸린 요청을 어떻게 할지. Count는 세기만 하고 통과시켜 다음 규칙으로 넘긴다. Block은 403으로 거절하고 거기서 평가를 끝낸다([Rule actions](https://docs.aws.amazon.com/waf/latest/developerguide/waf-rule-action.html)). 새 규칙을 시험하거나 오탐 규칙을 무력화할 때 Count를 쓴다 |
| Common (`AWSManagedRulesCommonRuleSet`) | AWS가 관리하는 일반 공격 패턴 규칙 묶음(XSS, 경로 조작, User-Agent 없음, 본문 크기 등). 규칙 "동작"이 아니라 "무엇을 검사하나"에 해당하는 이름이다 |
| IP 평판 규칙 (`AWSManagedRulesAmazonIpReputationList`) | Amazon 내부 위협 정보로 만든 IP 목록으로 막는 규칙 묶음. 그중 `AWSManagedReconnaissanceList`는 _"AWS 리소스를 상대로 정찰(reconnaissance)을 하는 IP"_ (번역, [IP reputation rule groups](https://docs.aws.amazon.com/waf/latest/developerguide/aws-managed-rule-groups-ip-rep.html))를 막는다 — 9-4의 10-02 차단 대부분이 이것이다 |
| 샘플 요청 (`get-sampled-requests`) | WAF가 규칙별로 무작위로 남겨 두는 요청 표본. 로깅이 꺼져 있어도 IP·국가·URI·헤더를 볼 수 있지만 최근 3시간치만 조회된다(8장) |
| CT 로그 (Certificate Transparency) | 공개 TLS 인증서 발급 내역을 누구나 볼 수 있게 쌓아 두는 공개 로그. 스캐너가 이것으로 새 도메인을 찾는다(9-4) |
| 고정 윈도 | 시간을 1시간·10분 같은 칸으로 자르고 칸마다 따로 세는 방식. 칸이 바뀌면 0부터 다시 센다 |
| 버킷 키 | 무엇을 단위로 세는지 나타내는 문자열(`<기능>:<단위>:<값>`) |
| 잠금 (lockout) | 비밀번호를 이어서 틀린 계정의 대조를 멈추는 것. 여기서는 시간이 지나도 안 풀리고 메일로 비밀번호를 새로 정해야 풀린다(7-1-1) |
| consume / tryConsume | 기록과 확인을 한 번에 하는 `RateLimitService` 메서드. 초과 시 전자는 429, 후자는 false |
| 강등 (graceful degradation) | 막는 대신 비싼 부분을 빼고 응답하는 것 |
| `Retry-After` | 몇 초 뒤 다시 시도하라는 HTTP 응답 헤더([RFC 9110 §10.2.3](https://www.rfc-editor.org/rfc/rfc9110#field.retry-after)) |
| 칸 (실행 환경) | Lambda가 요청을 처리하려고 띄우는 독립된 실행 단위. 한 번에 요청 1건만 처리하고, 계정 한도(10)만큼만 동시에 뜬다 |
| 콜드 스타트 | 새 칸을 띄울 때 드는 준비 시간. SnapStart로 줄였지만 실측 1.5~5초 |
| Denial of Wallet | 서비스를 멈추는 대신 사용량 과금을 늘려 비용 피해를 주는 공격 |

## 13. 관련 문서

- [`DEPLOY.md`](DEPLOY.md) — CloudFront·Function URL·IP 헤더 구성
- [`AI-ASYNC-PROCESSING.md`](AI-ASYNC-PROCESSING.md) — 글 등록 후 AI 처리 흐름(글 등록 한도의 배경)
- [`plans/2026-10-02-traffic-management.md`](plans/2026-10-02-traffic-management.md) — 이 작업의 계획
- FE 레포 `docs/DEPLOY.md` "CloudFront WAF (수동 관리)" — WAF 규칙 목록의 FE 쪽 기록
