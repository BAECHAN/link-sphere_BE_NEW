# Spring Boot 4로 옮기기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #297·FE #810 · 2026-12-21 대조 · 이탈 3 · 미구현 2 — PR 3까지 끝. 이탈·미구현은 Phase 2(PR 2) 기준이고, Phase 1(#293, 2026-12-20 대조, 이탈 0)은 아래 "PR 1" 줄, Phase 3(FE #810, 이탈 0 · 미구현 0)은 "PR 3" 줄. 판정 근거(파일:줄)는 각 PR 본문 "계획 대비 구현"

- PR 1, 미구현: `FunctionUrlOriginGuardTest`에 케이스를 더하지 않음 — Lambda 이벤트에서 도메인과 헤더를 읽는 코드는 앱 전체를 띄워야 돌아 단위 테스트로 부를 수 없다. 도메인이 없는 이벤트는 필수 체크 `serving-path`의 배포 관문 요청이 지나간다
- PR 1, 미구현: YouTube oEmbed 응답 읽기의 테스트 — 외부 주소를 직접 부르는 비공개 함수라 끼어들 자리가 없다. PR 2에서 코드로 확인한다
- PR 1, 미구현 → 보완함: 링크 미리보기(본문이 없는 JSON-LD, 글자가 아닌 설명), Gemini 답(JSON 뒤의 글자, 숫자), 이미지 검사 결과(글자가 아닌 거절 이유, JSON 뒤의 글자)
- PR 2에서 더할 것 → PR 2에서 함: JSON 뒤의 글자를 허용하는 읽기를 `GeminiService`와 `S3ImageStorage`에도 둠(대조에서 찾음, 계획 원문에는 `UrlMetadataExtractor`만 있다)
- PR 1, 계획에 없던 변경(보강): 이미지 검사 결과의 정상 통과·거절 읽기와, 소급 작업의 `cursor`가 UUID가 아닌 글자인 경우를 테스트에 더함
- PR 1, 계획에 없던 변경(보강): 문서 동기화 — `.claude/CLAUDE.md`의 `verifyShadowJar` 설명, `docs/DEPLOY.md`의 검사 목록·배포 단계 표·"취약점 알림이 오면" 예시·"마지막 검토" 줄
- PR 2, 이탈(절차): PR 1 운영 확인 뒤 최신 main에서 시작하기로 했으나, PR 1이 CI를 도는 동안 PR 1 브랜치 위에서 시작함 — 기다리는 시간을 줄이려고. 올리기 전에 PR 1 병합·배포·운영 응답 확인을 마치고 최신 main(#295 포함)에 다시 맞췄다
- PR 2, 이탈(절차): 로컬 `bootRun` 기동 대신 serving-path의 Tomcat 대상(같은 메인 클래스, 임시 DB)이 뜨는 것으로 확인함 — 로컬 설정이 운영 DB를 가리켜 `bootRun`을 돌리지 않았다
- PR 2, 이탈: serving-path 옛 버전 비교에서 칸 순서 밖의 차이가 나옴 — 운영 경로(Lambda) 응답은 같았다. 로컬 Tomcat 11은 깨진 쿼리와 이름 빈 쌍이 400(아래 처리기), `/api` 리다이렉트가 상대 주소, 따옴표 쿠키가 401로 바뀌어 허용 목록에 넣었다. 헬스 응답에 새로 붙던 `groups` 칸은 probe를 꺼 옛 응답으로 되돌렸다
- PR 2, 미구현 → 보완함: `docs/DEPLOY.md` Shadow JAR 크기 표에 4.2.1 행(압축 푼 크기 254,954,907바이트, 한도까지 7,189,093바이트)
- PR 2, 미구현 → 보완함: `FunctionUrlQuery.kt` 주석의 Tomcat 설명(이름 빈 쌍을 버린다)을 Tomcat 11 동작으로 고침
- PR 2, 계획에 없던 변경(필수): 잡 입력 `dryRun` 읽기에 기본값을 적음(`OrphanImageGcJobHandler`, 계획의 파일 목록 밖) — Jackson 3에서 기본값 없는 읽기가 글자 아닌 값에 예외를 던진다
- PR 2, 계획에 없던 변경(필수): 헬스 체크의 liveness·readiness 그룹을 끔 — Boot 4가 기본으로 켜 응답에 `groups` 칸이 붙었다
- PR 2, 계획에 없던 변경(승인됨): serving-path 허용 목록에 로컬 Tomcat 11의 차이를 넣고, Tomcat의 깨진 파라미터 예외를 500 대신 예외에 담긴 상태(400·413)로 답하는 처리기를 더함 — 사용자 결정(대화 12-21 08:46)
- PR 2, 계획에 없던 변경(보강): 문서 동기화 — `docs/OG-THUMBNAIL.md`·`docs/TRAFFIC-MANAGEMENT.md`의 줄 번호, `YoutubeVideoClient`·`SecurityConfig` 주석
- PR 3(FE #810), 계획에 없던 변경(보강): 문서 동기화 — FE `docs/SYSTEM-ARCHITECTURE.md` BE 스택 표의 웹 스타터 이름과 SpringDoc 버전, FE `docs/OPENAPI-CODEGEN.md`의 springdoc 버전
- 배포 뒤 확인(2026-12-22): 24시간 운영 로그 비교 통과 — 복원 중앙값 808.75 → 817.71ms(기준 +500ms 이내), Boot 4로 생긴 실패 0건. 수치와 400 경로 분석은 `docs/DEPLOY.md` "요청 경로를 serverless-java-container로 처리하는 이유"(#329·#330)

<!-- plan-result:end -->

> BE를 Spring Boot 3.5.16에서 4.2.1로 올린다. 남은 취약점 알림 3건이 없어지고, 무료 지원을 2027-12-31까지 받는다. PR은 3개(BE 2, FE 1)이고 DB 구조와 화면 동작은 바뀌지 않는다.

## Context

- **지원이 끝났다.** 지금 쓰는 3.5.x의 무료 지원은 2026-06-30에 끝났다([api.spring.io](https://api.spring.io/projects/spring-boot/generations)). 새로 나오는 보안 수정을 받을 수 없다.
- **알림 3건이 남았다.** 2026-12-20 보안 보완(#287)에서 39건 중 36건을 없앴다. 남은 3건([GHSA-549f-4rpc-3rw9](https://github.com/advisories/GHSA-549f-4rpc-3rw9), [GHSA-j9f9-w8pj-32f8](https://github.com/advisories/GHSA-j9f9-w8pj-32f8), [GHSA-pc63-qcmh-9cmg](https://github.com/advisories/GHSA-pc63-qcmh-9cmg))은 Spring Framework 7에서만 고쳐졌다. 우리 코드는 문제가 되는 기능을 쓰지 않아 지금 뚫리는 구멍은 아니다.

```mermaid
flowchart LR
    P1["PR 1 (BE, 3.5.16 그대로)<br/>안 쓰는 Netty 빼기<br/>+ 지킬 동작을 테스트로 고정"] -->|"운영 확인"| P2["PR 2 (BE)<br/>Spring Boot 4.2.1"]
    P2 -->|"운영 배포 뒤"| P3["PR 3 (FE)<br/>API 스펙·문서 맞추기"]
    P2 -.->|"문제가 생기면"| R["prod 별칭을<br/>이전 버전으로"]
```

### 미리 시험한 것

저장소 밖 복제본(기준 커밋 `9f3049c` + `ssm` 의존성)을 4.2.1로 올려 보았다. 실제 저장소는 바꾸지 않았다.

| 확인한 것 | 결과 |
| --- | --- |
| 고친 양 | 파일 74개, +143/−146줄. 대부분 import 이름이다 |
| 테스트 | 단위 932개와 통합 349개가 통과한다. 처음에는 단위 8개가 실패했고 원인은 아래 "JSON 읽기"다 |
| 취약점 | 올린 라이브러리 194개를 OSV와 대조해 권고 0건(Netty 제외) |
| API 스펙 | 경로 43개와 타입 69개가 같다. 요청 2곳의 `required`만 바뀐다 |
| Lambda 크기 | Netty를 빼면 254,934,847바이트로 한도까지 7,209,153바이트 남는다. 빼지 않으면 약 47만 바이트를 넘는다(계산값) |
| DB 마이그레이션 | 임시 DB에서 Flyway 11.7.2 → 12.11.0의 `validate`·`migrate`가 통과하고, 11.7.2로 돌아가도 통과한다 |
| Lambda 요청 처리 | 로컬 Lambda 런타임에서 `/api/auth/account` 401, `/api/v3/api-docs` 200, HSTS 정상. **`serving-path` 전체 비교는 끝내지 못했다.** 비교 대상인 Tomcat 쪽이 아래 "로컬 서버" 문제로 뜨지 않았기 때문이다. 원인을 고친 뒤의 전체 비교는 PR 2에서 한다 |

### 그대로 올리면 깨지는 것

| 무엇 | 왜 | 고치는 법 |
| --- | --- | --- |
| **모든 API가 빈 400** | 새 Spring의 `ForwardedHeaderFilter`가 서버 주소를 읽는데, Lambda 연결 라이브러리(`serverless-java-container` 3.0.6)가 `null`을 준다. 라이브러리 쪽에 [열린 이슈](https://github.com/aws/serverless-java-container/issues/1733)가 있다. 로컬 Lambda 런타임에서 재현했다 | 주소가 없을 때 `0.0.0.0`을 돌려주는 필터로 감싼다. 복제본에서 401·200과 HSTS가 정상으로 돌아왔다 |
| **링크 미리보기와 AI 요약 결과 읽기** | Jackson 3(JSON 라이브러리)은 없는 값을 글자로 읽을 때, 그리고 JSON 뒤에 다른 글자가 붙어 있을 때 예외를 던진다. 예전에는 넘어갔다 | 없을 때의 값을 직접 적고, 크롤링한 JSON은 뒤 글자를 허용하는 읽기로 바꾼다 |
| **로컬 서버(`bootRun`)가 바로 꺼짐** | Lambda 연결 라이브러리가 끌어오는 `ServerlessAutoConfiguration`이 이제 Tomcat보다 먼저 적용돼 빈 웹 서버를 끼운다. 로컬 실행과 필수 체크 `serving-path`가 실패한다 | 자동 설정 제외 목록에 더한다. Lambda는 자기 웹 서버 클래스를 따로 넣어 영향이 없다. 제외하고 띄워 Tomcat이 뜨는 것을 확인했다 |
| **배포 크기 한도** | Spring Boot 4가 약 12.2MB(12,168,803바이트) 크다 | 안 쓰는 Netty를 뺀다 |

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-20 질문 답변)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 목표 버전 | 4.2.1 | 무료 지원이 2027-12-31까지로 가장 길고 실제로 시험한 버전이다. 4.1.4는 지원이 2027-07-31까지이고 우리 코드로 시험하지 않았다. 4.0은 2026-12-31에 지원이 끝난다. 4.2.1은 나온 지 약 3주이고, Lambda 연결 라이브러리는 4.0.8로 빌드돼 PR 2의 전체 비교로 확인한다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 거치는 단계 | 4.0·4.1을 배포하지 않고 바로 간다 | [공식 이동 안내](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)는 최신 3.5.x에서 시작하라고 하고 우리는 이미 3.5.16이다. 중간 버전에서도 같은 코드를 고쳐야 해 배포만 는다. 4.0~4.2의 변경 목록은 모두 확인한다 |
| JSON 라이브러리 | Jackson 3으로 바로 옮긴다 | Jackson 2로 남는 `spring-boot-jackson2`는 없어질 예정이고 안내도 Jackson 3을 권한다. 고칠 파일은 import를 빼면 6개다 |
| Jackson 3의 새 기본값 | 새 기본값을 따른다. 예전 값으로 돌리는 `use-jackson2-defaults`는 쓰지 않는다 | 설치본의 기본값을 비교했다. 우리에게 닿는 것은 JSON 칸 순서가 알파벳순이 되는 것과, 참·거짓 칸에 `null`을 보내면 400이 되는 것이다. FE는 이름으로 읽고 이런 `null`을 보내지 않는다 |
| 400 우회 | 새 파일 `ForwardedHeaderConfig.kt` | Boot가 만드는 필터는 요청을 감쌀 자리가 없다. `server.forward-headers-strategy`를 끄면 HSTS 판단이 달라진다. 라이브러리의 수정판을 기다리면 언제 나올지 모른다 |
| Netty | `firebase-admin`에서 `io.netty`를 뺀다 | Netty는 쓰지 않는 실시간 DB 클라이언트만 부른다. Netty 없이 가짜 전송으로 FCM을 40건 보내 모두 성공했다. Firebase 실시간 DB를 쓰게 되면 되돌린다 |
| PR 나누기 | Netty 제외와 테스트 보강을 3.5.16에서 먼저 배포한다 | 푸시가 깨지면 Boot가 아니라 Netty 때문이라고 바로 안다. 지금 동작을 테스트로 고정한 뒤 올려야 Jackson 3이 바꾼 것을 잡는다 |
| Java 버전 | 17을 유지한다 | Boot 4의 최소가 17이다. 런타임까지 바꾸면 문제가 생겼을 때 원인이 섞인다 |
| 콜드 스타트 판정 | 배포 전후 운영 로그의 중앙값 차이가 500ms 이내 | 2026-11-10 요청 경로를 바꿀 때 사용자가 정한 기준을 다시 쓴다. 넘으면 되돌릴지 묻는다 |

### 위험 관리

| 깨질 수 있는 것 | 대비 |
| --- | --- |
| 새 버전이 운영에서만 실패 | `deploy.yml`이 새 버전을 반복 호출해 통과한 뒤에만 `prod`로 바꾼다. 400 문제가 남아 있으면 여기서 멈춘다 |
| 되돌려야 할 때 | `prod` 별칭을 이전 버전으로 바꾼다. DB 구조가 그대로라 옛 버전이 바로 돈다. 페이지 이동용 커서와 뒷일 메시지도 이름으로 읽어 두 버전이 서로 읽는다(PR 2에서 테스트로 확인) |
| 크롤링처럼 실제 사이트에서만 드러나는 JSON 차이 | PR 1에서 없는 값·`null`·숫자·배열·뒤에 붙은 글자를 테스트로 고정한다. 배포 뒤 24시간 동안 크롤링·AI 실패 로그를 본다 |
| 다른 작업과 충돌 | "운영 비밀값 옮기기"의 남은 BE PR 2개가 `build.gradle.kts`·`deploy.yml`·FCM을, 다른 세션의 `refactor/single-many-naming`이 함수 이름을 고친다. PR마다 최신 main에서 시작하고 올리기 직전에 다시 맞춘다 |

## 세부 계획

### Phase 1. PR 1 (BE): 3.5.16에서 먼저 정리

| 위치 | 변경 내용 |
| --- | --- |
| `build.gradle.kts` `firebase-admin` | `exclude(group = "io.netty")`와 이유 주석. `extra["netty.version"]` 삭제. `verifyShadowJar`가 `io/netty/`가 없는지 확인 |
| `infra/fcm/FcmWithoutNettyTest.kt` (신규) | Netty 클래스가 없는 상태에서 FCM 2건 발송이 성공한다. 가짜 응답은 요청마다 새로 준다 |
| `UrlMetadataExtractorTest`, `GeminiServiceHttpTest`, `S3ImageStorageTest`, `OgThumbnailBackfillJobHandlerTest`, `FunctionUrlOriginGuardTest`, `JobRunner`의 테스트(신규) | JSON을 글자로 읽는 곳마다 빠진 값·`null`·숫자·배열과 JSON 뒤의 글자를 지금 동작으로 고정한다. 이미 있는 케이스는 더하지 않는다 |
| `docs/DEPLOY.md` Shadow JAR 크기 표, `CHANGELOG.md`, `docs/plans/` | 다시 잰 크기, 항목, 이 계획의 사본 |

### Phase 2. PR 2 (BE): Spring Boot 4.2.1

| 위치 | 변경 내용 |
| --- | --- |
| `build.gradle.kts` | Boot `4.2.1`, springdoc `3.3.0`, `aws-serverless-java-container-springboot4:3.0.6`, `starter-webmvc`, `tools.jackson.module:jackson-module-kotlin`. 버전 덮어쓰기(`extra[…]`)를 모두 지우고 `guava`만 남긴다. 테스트 의존성은 `webmvc-test`·`data-jpa-test`·`security-test`·`starter-flyway`·`testcontainers-postgresql` |
| `src/main` 약 25개 파일 | `com.fasterxml.jackson.{databind,core,module}` → `tools.jackson.*`. `annotation`은 그대로 둔다 |
| `LambdaHandler.kt`, `GeminiService.kt`, `S3ImageStorage.kt`, `OgThumbnailBackfillJobHandler.kt`, `JobRunner.kt`, `UrlMetadataExtractor.kt` | `asText()`·`textValue()` → 없을 때의 값을 적은 `asString(…)`·`stringValue(…)`. `UrlMetadataExtractor`는 `FAIL_ON_TRAILING_TOKENS`를 끈 읽기를 쓴다 |
| `AuthService.kt`, `PasswordResetService.kt`, `AccountDeletionService.kt`, `EmailMaskingLogCustomizer.kt` | 비밀번호 암호화 결과와 로그 값이 `null`일 수 있는 타입으로 바뀐 것에 맞춘다 |
| `global/config/ForwardedHeaderConfig.kt` (신규) | 400 우회 필터. 이유, 이슈 링크, "라이브러리가 고쳐지면 지운다"를 주석으로 적는다 |
| `ForwardedHeaderConfigTest.kt` (신규) | 서버 주소가 `null`인 요청도 통과하고 `X-Forwarded-*`가 적용된다. 우회를 빼면 실패하는지 본다 |
| `src/main/resources/application.yml` | 자동 설정 제외 이름 변경과 `ServerlessAutoConfiguration` 추가. 새 필터가 대신하는 `server.forward-headers-strategy`(4.2에서 폐기 예정)와 불필요해진 `hibernate.dialect` 삭제 |
| `src/test` 약 45개 파일 | 테스트 도구의 새 패키지 이름, `null` 가능 타입. 단언의 기대값은 바꾸지 않는다 |
| `scripts/db/flyway.sh` | `redgate/flyway:12.11.0@sha256:3db1e442…9904`. 테스트와 같은 버전을 쓴다는 기존 규칙이다 |
| `.github/dependabot.yml`, `scripts/serving-path-experiment/accepted-differences.json` | 주석과 근거의 버전 |
| 버전을 적은 소스 주석 | `LambdaHandler`, `FunctionUrlQuery`, `OgThumbnailResizer`, `MemberRepository`, `SeekPredicate`. 새 버전 소스에서 같은 동작인지 확인하고 고친다 |
| `README.md`, `docs/DEPLOY.md`, `docs/BE-ARCHITECTURE.md`, `docs/PERFORMANCE.md`, `docs/PAGINATION.md`, `docs/DATA-PROTECTION.md`, `docs/AI-ASYNC-PROCESSING.md`, `CHANGELOG.md` | 버전, 요청 처리 경로, 크기 표, "취약점 알림이 오면"의 버전 속성 목록, "Spring Boot 4 이동" 항목을 끝난 일로 |

`spring-boot-properties-migrator`는 이름이 바뀐 설정을 찾는 데 한 번 쓰고 커밋하지 않는다.

### Phase 3. PR 3 (FE): 스펙과 문서 맞추기

| 위치 | 변경 내용 |
| --- | --- |
| `openapi.json`, `src/shared/api/generated/*` | `pnpm codegen:fetch`와 `pnpm codegen`. 글 등록의 `isPrivate`·`bookmark`와 푸시 등록의 `platform`이 선택 칸이 된다. FE는 지금처럼 값을 모두 보낸다 |
| `docs/SYSTEM-ARCHITECTURE.md` | BE 버전 행 |

## 영향 범위

- **사용자가 느끼는 변화:** 없어야 한다. 화면, 로그인 상태, 응답 값이 그대로다.
- **API:** 응답 JSON의 칸 순서가 바뀐다. 값과 이름은 같다. 참·거짓 칸에 `null`을 직접 보내면 400이 된다.
- **바꾸지 않는 것:** DB 구조, Lambda 설정, Java 17, CloudFront, 로그인 방식.
- **배포 순서:** BE가 먼저다. 요청 칸이 필수에서 선택으로 느슨해질 뿐이라 옛 FE도 그대로 동작한다.

## 검증 방법

| PR | 완료 조건 |
| --- | --- |
| 공통 | `./gradlew ktlintCheck test integrationTest shadowJar`와 CI 필수 체크(`check`, `serving-path`, `api-compat`, `pr-body`) 통과. `plan-verifier` 대조. 병합은 사용자가 승인한다. 병합 뒤 그 커밋의 배포 성공과 `docs/DEPLOY.md`의 운영 확인을 본다 |
| PR 1 | 압축 푼 크기가 약 2억 4,310만 바이트로 줄어든다. 운영에서 실제 푸시 한 번: 사용자가 다른 계정으로 내 글에 댓글을 하나 달고, 로그에서 `[FCM] Sent … success: 1`을 확인한다 |
| PR 2 | 새 JSON 테스트가 import만 바꾼 상태에서 실패하고 고친 뒤 통과한다. 우회 필터를 빼면 새 테스트와 `serving-path`가 실패한다. 커서와 뒷일 메시지를 옛 버전과 서로 읽는다. 로컬 `bootRun`이 뜬다. `serving-path`의 모든 요청을 옛 버전 응답과 비교해 칸 순서 말고는 같다. **사용자가 느낄 차이가 나오면 고치기 전에 멈추고 묻는다.** OSV 권고 0건 |
| PR 2 배포 뒤 | GitHub 알림 3건이 저절로 닫힌다. 홈·상세·검색·로그인이 화면에서 정상이다. 24시간 뒤 운영 로그로 콜드 스타트 중앙값과 크롤링·AI 실패 건수를 전날과 비교한다 |
| PR 3 | `pnpm type-check`·`test`·`lint`·`check:docs`. 스펙 어긋남 검사가 통과한다 |

## 남은 것

- **우회 필터 지우기:** 라이브러리 수정판이 나오면 필터를 지우고 설정 `server.request.header.forwarded.strategy`로 돌아간다. PR 2를 병합할 때 BE 이슈로 남긴다.
- **없어질 예정인 기능 정리:** `RestTemplate`(`SupabaseStorageService`), Hibernate `multiselect`(`KeysetQuery.kt`), Firebase `addAllTokens`. 지금은 경고만 나온다. Spring Framework 8에서 `RestTemplate`이 없어지므로 그 전에 따로 한다.
- **시험하지 못한 것:** `serving-path` 전체 비교는 PR 2에서, 실제 Lambda의 콜드 스타트와 실제 FCM 서버로의 발송은 위 배포 뒤 확인으로 본다.
