# 에러 코드를 목록 하나로 모으고 문서 표와 자동으로 대조하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #381 · 2027-01-02 대조 · 이탈 1 · 미구현 1 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(승인됨): `ErrorResponse`는 보조 생성자 대신 `ErrorResponse.from` 함수로 `ErrorCode`를 받음. 생성자가 둘이면 응답 JSON의 필드 순서가 알파벳순으로 바뀌어, 응답을 그대로 둔다는 완료 조건에 어긋남
- 미구현 → 보완함: 이미지 업로드 테스트 2개 파일의 기대값도 `ErrorCode`로 맞춤. 계획은 고칠 테스트를 9개 파일로 셌지만 11개였음
- 계획에 없던 변경(승인됨): CloudFront를 거치지 않은 요청에 `LambdaHandler`가 글자로 적어 보내던 403 `FORBIDDEN`도 `ErrorCode`를 쓰게 하고 표에 더함. 새 검사가 이 모양(`"code" to "…"`)도 잡음
- 계획에 없던 변경(보강): `ErrorCodeDocTest`가 소스를 너무 적게 읽으면 실패하게 하는 하한
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md` §1 패키지 표, 새 절의 제목은 "앱에 닿기 전에 나는 오류" 대신 "앱 밖에서 나는 오류"로 적음(504와 연결 끊김은 앱이 처리하는 중이었을 수 있음)

<!-- plan-result:end -->

> BE에 흩어진 에러 코드 56개를 `ErrorCode` 목록 하나로 모은다. 문서의 code 표와 다르면 테스트가 실패하게 하고, 앱에 닿기 전에 나는 오류 네 가지를 문서에 더한다. BE PR 1개이고, API 응답은 바뀌지 않는다.

## Context

에러 코드와 HTTP 상태를 표로 관리하자는 이야기에서 시작했다. 표는 이미 BE `docs/BE-ARCHITECTURE.md` §4 "code 표"에 있고, 지금 코드 56개가 모두 들어 있다. 다만 사람이 기억해서 맞춘다.

- **어긋난 기록**: 표가 생긴 뒤 표나 예외 코드를 고친 커밋 133개에서, 처리기에 직접 적힌 코드가 표에서 빠진 적은 0번이다. 예외 클래스 안에 적힌 코드의 과거 기록은 보지 못했다.
- **그래도 만드는 이유**: 급한 문제를 고치는 일이 아니다. 여러 명이 일하는 실무에서 쓸 구조를 미리 만들어 배우려는 것이다(사용자 결정).

```mermaid
flowchart LR
  subgraph now[지금]
    H1["처리기 · 예외 클래스 · 보안 · 업로드<br/>코드를 글자로 각자 적음"] --> R1[오류 응답]
    P((사람)) -.->|기억해서 맞춤| D1[문서 표]
  end
  subgraph next[개선 후]
    E["ErrorCode 목록<br/>코드 + HTTP 상태"] --> H2["처리기 · 예외 클래스 · 보안 · 업로드"] --> R2["오류 응답 (그대로)"]
    E --> T{테스트}
    D2[문서 표] --> T
    T -->|다르면| F[CI 실패]
  end
```

**업계 선례** (조사 에이전트가 원문을 읽은 보고): [Node.js](https://raw.githubusercontent.com/nodejs/node/main/tools/eslint-rules/documented-errors.js)는 문서에 없는 코드를 쓰면 린트가 실패한다. [PostgreSQL](https://raw.githubusercontent.com/postgres/postgres/master/src/backend/utils/errcodes.txt)은 목록 파일 하나에서 코드와 문서 표를 만든다. [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html)은 문서로 남기라고만 하고 자동 검사는 말하지 않는다.

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드, 2027-01-02)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 검사 구조 | `ErrorCode` 목록(enum)으로 모으고 문서 표와 대조 | 검사만 추가: 소스 글자를 뒤져야 해서 새로운 모양으로 적은 코드를 놓친다. 네 줄만 추가: 표를 계속 사람이 맞춘다 |
| 앱 밖 오류 | 네 가지를 BE 문서에 더함 | 지금은 FE 문서 §13·§28에 흩어져 있다 |

### Claude가 정한 것 (보이지 않는 구현)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 새 enum `ErrorCode` | `global/exception/`에 두고 값마다 `HttpStatus`를 함께 가진다 | `enum class`와 `code = "`로 찾았지만 코드를 모은 것이 없었다. 지금 코드마다 상태가 하나뿐이라 함께 둘 수 있다. 값을 함께 가진 enum은 `NotificationType`·`MemberRole`이 선례다 |
| 표를 생성하지 않고 대조 | 테스트가 표를 읽어 비교하고, 다르면 고칠 줄을 알려 준다 | 선례 `PackageGraphDocTest`와 같은 방식이다. 생성하면 표에 적힌 설명을 코드로 옮겨야 한다 |
| 새 테스트 `ErrorCodeDocTest` | 표와 목록을 양방향으로 비교한다 | `ExceptionHandlerCoverageTest`는 처리기가 있는지만 보고 코드와 표는 보지 않는다 |
| 글자로 적는 것 막기 | 같은 테스트 파일에서 `code = "…"`를 소스에서 찾아 막는다 | 목록을 거치지 않은 코드가 다시 생기면 대조가 소용없다. 소스를 읽는 방식은 `HttpStatusLiteralTest`가 선례다 |
| `ErrorResponse.code`의 타입 | `String` 그대로 둔다 | Spring이 정한 상태 이름(`METHOD_NOT_ALLOWED` 등)은 목록에 없이 그대로 나간다. 응답 모양도 지켜진다 |
| 예외의 `code` 타입 | `ErrorCode`로 바꾸고 `InvalidUrlException`·`InvalidFeedException` 안의 상수는 지운다 | 남겨 두면 같은 목록이 두 곳이 된다. 상수에 달린 설명은 `ErrorCode`로 옮긴다 |
| 처리기의 반복 | 비공개 함수 `toResponse(code, message)` 하나로 줄인다 | 상태와 코드를 세 번 적던 것이 한 번이 된다. 필드나 헤더를 더 싣는 처리기(비밀번호, 관리자 주소, 요청 한도)는 그대로 직접 만든다 |
| 필터가 남기는 표시 글자 | `SessionAuthenticationFilter`의 `"TOKEN_EXPIRED"`·`"INVALID_TOKEN"`은 그대로 둔다 | 응답 코드가 아니라 필터와 진입점 사이의 약속이다. 진입점에서 `ErrorCode`로 바꾼다 |

### 깨질 수 있는 것

- **응답이 바뀜**: FE와 관리자 사이트가 코드로 안내를 고른다. 응답 JSON을 보는 기존 단언(`jsonPath("$.code")`)은 한 줄도 바꾸지 않고 통과시킨다.
- **기존 테스트 수정**: 예외의 `code` 타입이 바뀌어 9개 파일 약 30줄을 고친다. `InvalidUrlException.INVALID_URL`을 `ErrorCode.INVALID_URL`로, `"POST_HIDDEN"`을 `ErrorCode.POST_HIDDEN`으로 바꾸는 것뿐이고 기대하는 코드는 같다. PR에 따로 적는다.
- **표를 잘못 읽어 헛통과**: 읽은 코드가 50개보다 적으면 실패하게 한다.

## 세부 계획

`origin/main`에서 새 워크트리를 만들어 작업한다.

| 위치 (`src/main/kotlin/com/example/linksphere/`) | 변경 내용 |
| --- | --- |
| `global/exception/ErrorCode.kt` (신규) | 코드 56개와 각각의 `HttpStatus`. 상태별로 묶어 적는다 |
| `global/exception/ErrorResponse.kt` | `ErrorCode`를 받아 `status`·`code`를 채우는 보조 생성자를 더한다. 필드는 그대로다 |
| `global/exception/GlobalExceptionHandler.kt` | 글자 코드와 상태를 `ErrorCode`로 바꾼다. `logDenied`도 `ErrorCode`를 받는다. 로그 문구는 그대로다 |
| `global/exception/`의 `InvalidUrlException`·`InvalidFeedException`·`InvalidImageException`·`PostHiddenException`·`RateLimitExceededException` | `code`를 `ErrorCode`로 바꾼다 |
| `global/config/security/`의 `CustomAuthenticationEntryPoint`·`CustomAccessDeniedHandler` | 글자 코드를 `ErrorCode`로 바꾼다 |
| `domain/linkpreview/SafeUrlValidator.kt`·`PageContentFailure.kt`, `domain/feed/FeedDetector.kt`, `domain/upload/ImageUploadController.kt` | 쓰는 쪽을 맞춘다 |

| 위치 (테스트·문서) | 변경 내용 |
| --- | --- |
| `src/test/kotlin/com/example/linksphere/architecture/ErrorCodeDocTest.kt` (신규) | 아래 세 가지를 검사한다 |
| 기존 테스트 9개 파일 | 타입만 맞춘다 |
| `docs/BE-ARCHITECTURE.md` §4 | 정본을 `ErrorCode.kt`로 고친다. 표 아래에 "앱에 닿기 전에 나는 오류"를 새 절로 둔다 |
| `docs/BE-ARCHITECTURE.md` §2·§10·머리말 | 검사 표에 두 줄, "새 예외" 체크리스트에 `ErrorCode`, 마지막 검토 날짜 |
| `.claude/CLAUDE.md`, `.claude/commands/new-domain.md`, `README.md` | 새 예외를 만드는 안내와 예시를 `ErrorCode` 방식으로 맞춘다 |
| `docs/plans/2027-01-02-error-code-list.md` (신규) | 이 계획의 사본 |

**`ErrorCodeDocTest`가 보는 것**

1. 목록의 코드가 모두 표에 있고 HTTP 상태가 같다.
2. 표의 코드가 모두 목록에 있다. 상태가 숫자가 아닌 행(Spring이 상태를 정하는 행)은 뺀다.
3. `src/main`에 `code = "…"`로 적은 에러 코드가 없다.

**문서에 더할 "앱에 닿기 전에 나는 오류"**

| 오류 | 누가 내나 | 구분하는 법 |
| --- | --- | --- |
| 403 | CloudFront의 WAF | 본문이 JSON이 아니다. FE가 `EDGE_BLOCKED`라고 부른다 |
| 429 | Lambda(동시 실행 10칸이 참) | `code`와 `Retry-After`가 없다 |
| 504 | CloudFront(기다리다 끊음) | 서버가 처리했는지 알 수 없다 |
| 연결 끊김 | 네트워크 | 응답이 없다. 504와 같이 다룬다 |

화면 안내는 다시 적지 않고 FE `docs/FE-ARCHITECTURE.md` §13·§28을 가리킨다.

## 영향 범위

- **사용자**: 바뀌는 것이 없다. FE·관리자 사이트·DB·infra도 고치지 않는다.
- **배포**: `src/`가 바뀌어 병합하면 BE가 배포된다. 순서를 맞출 다른 배포는 없다.
- **다른 세션과 겹침**: "Instagram 릴스 앱 적용 요소" 세션의 BE 작업은 배포 워크플로라 파일이 겹치지 않는다. 그 세션의 FE "오류 번호"도 에러 코드 목록을 건드리지 않는다.
- **CHANGELOG**: 동작이 바뀌지 않는 `refactor`라 적지 않는다.

## 검증 방법

**완료 조건**: 코드를 더하고 표에 안 적으면 테스트가 실패하고, API 응답은 지금과 같다.

1. **새 검사가 실제로 막는지**: 하나씩 일부러 깨서 실패 출력을 남기고 되돌린다.
   - 표에서 한 줄을 지운다.
   - 표의 상태 숫자를 바꾼다.
   - 목록에 없는 코드를 표에 적는다.
   - 처리기에 `code = "TEST_CODE"`를 적는다.
2. **응답이 그대로인지**: 바꾸기 전 코드에서 처리기가 내는 상태와 코드를 뽑아 두고, 바꾼 뒤와 비교해 차이가 0개인지 본다. 기존 `jsonPath` 단언의 diff가 0줄인지도 본다.
3. **로컬 명령**: `./gradlew ktlintCheck test integrationTest`. CI의 `check`와 같은 검사다.
4. **PR**: `plan-verifier` 대조 → CI `check`·`api-compat`·`serving-path`·`pr-body` 통과 → 병합 승인.
5. **배포 뒤**: 병합한 커밋의 배포가 성공했는지 본다. 운영에서 없는 글 주소를 한 번 조회해 404 `POST_NOT_FOUND`가 오는지 확인한다.

## 남은 것

- **FE까지 잇기**: `ErrorCode`를 API 스펙에 실으면 FE가 없는 코드를 쓸 때 컴파일 오류로 알 수 있다. 저장소 두 곳이 바뀌어 이번에는 하지 않고, 원하면 따로 계획한다.
