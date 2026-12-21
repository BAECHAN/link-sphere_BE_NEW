# BE Kotlin 컴파일 경고 정리와 재발 방지

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #307 · 2026-12-21 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(절차): 계획은 "문서·전체 검사 → 대조" 순서였지만, 머지 게이트(`ktlintCheck test integrationTest shadowJar`)가 도는 동안 결과를 받기 전에 대조했다. 게이트가 코드 변경 없이 통과해서(단위 956·통합 349, 실패 0) 대조 결과는 그대로다
- 계획에 없던 변경(필수): PR을 연 사이 main에 병합된 #304의 `AwsWorkloadIdentityTest`가 `addAllTokens`를 써서 `allWarningsAsErrors`에 막혔다. 리베이스하고 그 지역 변수에 FcmWithoutNettyTest와 같은 이유 주석과 `@Suppress("DEPRECATION")`를 달았다

<!-- plan-result:end -->

> Spring Boot 4.2.1 이동(#297)으로 생긴 Kotlin 컴파일 경고 29건 중 Firebase 3건을 뺀 26건을 고치고, 경고를 오류로 바꿔 다시 쌓이지 않게 한다. BE PR 하나.

## Context

BE CI 로그(실행 50703349133, `check` 잡)에 Kotlin 컴파일 경고(`w:`)가 29건 있다. 모두 Boot 4 이동으로 라이브러리가 올라가며
생겼고, CI가 경고를 막지 않아 그대로 쌓였다. Boot 4 계획(`docs/plans/2026-12-20-spring-boot-4.md:151`)과
`docs/BE-ARCHITECTURE.md:1112`에 "없어질 예정인 기능, Spring Framework 8 전에 바꾼다"로 남아 있던 일이다.

| # | 경고 | 건수 | 위치 | 설치본·공식 문서로 확인한 원인 |
|---|---|---|---|---|
| ① | Jackson `JsonNode.asText()` deprecated | 18 | 테스트 3개 파일 | jackson-databind 3.1.9에서 `@Deprecated`. 바이트코드상 본문이 `asString()` 호출 한 줄 → 동작 같음 |
| ② | `RestTemplate` deprecated | 1 | `global/common/SupabaseStorageService.kt:34` | spring-web 7.1.1 클래스 전체 `@Deprecated(since="7.1", forRemoval=true)`. [Spring 블로그](https://spring.io/blog/2025/09/30/the-state-of-http-clients-in-spring): 8.0에서 삭제 |
| ③ | JPA `CriteriaQuery.multiselect` deprecated | 2 | `global/common/KeysetQuery.kt:38`·`:63` | JPA 3.2 `@Deprecated(since="3.2")`, [javadoc](https://jakarta.ee/specifications/persistence/3.2/apidocs/jakarta.persistence/jakarta/persistence/criteria/CriteriaQuery.html#multiselect(java.util.List))이 `select(cb.tuple(...))` 권장. Hibernate 7.4.18 `SqmSelectStatement.multiselect`는 결과 타입이 `Tuple`이면 `nodeBuilder().tuple(list)`를 부름(javap) → 같은 쿼리 트리 |
| ④ | Firebase `addToken`·`addAllTokens` | 3 | `infra/fcm/FcmService.kt:53`, `FcmWithoutNettyTest.kt:34` | **이번에 고치지 않음**(아래 판단 표) |
| ⑤ | `isPayloadTooLarge` deprecated | 1 | `GlobalExceptionHandlerTest.kt:102` | spring-test 7.1.1 `since="7.0"`, [javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/test/web/servlet/result/StatusResultMatchers.html#isPayloadTooLarge()): `isContentTooLarge()`로. 둘 다 413 |
| ⑥ | 필요 없는 `!!` | 2 | `UrlMetadataExtractorTest.kt:56`, `BookmarkFolderRepositoryIntegrationTest.kt:113` | 앞 줄 `!!`로 이미 null 아님 / `TransactionTemplate.execute` 반환이 null 아닌 타입으로 보임(Spring 7 null 표시로 추정) |
| ⑦ | 확인 없는 형변환 | 1 | `domain/post/PostSearchQuery.kt:196` | `cb.literal(0) as Expression<Number>` |
| ⑧ | Windows에서 문제 될 글자(`%`) | 1 | `FunctionUrlQueryTest.kt:68` | 백틱 테스트 이름의 `%3D`·`%2B` |

## 대화와 달라진 점

- `RestTemplate` 전환(②): 대화에서는 ②를 고치기로 했는데, `docs/BE-ARCHITECTURE.md:964` §9에 "바꾸지 않음 — 호출부 3곳과
  DELETE+본문 동작까지 바뀌어 회귀 범위가 크다"는 결정이 있었다. 지금 호출부는 2곳이고 같은 요청 팩토리를 쓰면 HTTP 층이 같아
  뒤집는다. 답(질문 12-21 "달라진 점"): 바꾼다.
- 경고를 오류로(`allWarningsAsErrors`): 대화에 없던 요청 밖 추가다. 앞으로 deprecated가 새로 생기는 의존성 PR은 CI가 실패한다.
  답(질문 12-21 "재발 방지"): 켠다.

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| Firebase ④ | 이번 PR에서 고치지 않고 이유를 적은 `@Suppress("DEPRECATION")`로 덮는다 | 사용자 결정("Firebase 빼고"). [FCM 이전 안내](https://firebase.google.com/docs/cloud-messaging/migrate/tokens-to-fids)상 `fids`는 기존 등록 토큰을 오류로 거부하고 FE가 `getToken()`으로 등록 토큰을 보내 이름만 바꾸면 푸시가 깨진다. 두 방식은 함께 지원되고 삭제 날짜는 없다 |
| `RestClient` 만드는 법 | `RestClient.builder().requestFactory(<지금과 같은 SimpleClientHttpRequestFactory, 연결 3초·읽기 10초>).build()` | 선례 `infra/youtube/YoutubeVideoClient.kt`(§7-11)는 `JdkClientHttpRequestFactory`지만, 팩토리를 바꾸면 DELETE+본문을 보내는 층(HttpURLConnection → JDK HttpClient)까지 바뀌어 §9가 걱정한 회귀 범위가 생긴다. 같은 팩토리면 바뀌는 것은 호출 API뿐이다 |
| ②의 회귀 확인 | 기존 `SupabaseStorageServiceTest`(로컬 `HttpServer`)에 테스트를 더해 **바꾸기 전 코드에서 먼저 통과**시킨 뒤 전환한다 | 리팩터링이라 실패하는 테스트를 먼저 쓸 대상이 없다. 지금은 읽기 타임아웃 테스트 1개뿐이라 지우기·목록 요청 모양이 테스트되지 않는다 |
| 재발 방지 방식 | `kotlin { compilerOptions { allWarningsAsErrors = true } }` | 사용자 결정. 특정 경고만 오류로 바꾸는 `-Xwarning-level`([compiler-reference](https://kotlinlang.org/docs/compiler-reference.html))은 경고 이름을 하나씩 골라야 하고 Gradle 문서에 예시가 없어 기각. `@Suppress`와 함께 먹히는지는 문서에 없어 구현 때 빌드로 확인한다 |
| 새로 만드는 함수·부품 | 없음(테스트만 더함) | — |
| CHANGELOG | 항목 없음 | 동작이 바뀌지 않는 refactor·test·build 변경이다(`changelog-format` skill) |

## 세부 계획

```mermaid
flowchart LR
  A[워크트리·부트스트랩] --> B[Supabase HTTP 테스트 추가<br/>옛 코드에서 통과]
  B --> C[② RestClient 전환<br/>같은 테스트 통과]
  C --> D[①③⑤⑥⑦⑧ 수정]
  D --> E[④ @Suppress + allWarningsAsErrors<br/>일부러 깨서 실패 확인]
  E --> F[문서 · 전체 검사]
  F --> G[대조 · PR · CI · 병합 승인 · 배포 확인]
```

| 위치 | 변경 내용 |
|---|---|
| `src/test/.../global/common/SupabaseStorageServiceTest.kt` | 테스트 2개 추가: ⓐ `deleteObjectsByPublicUrls`가 `DELETE /storage/v1/object/<버킷>`에 `Authorization`·`apikey`·`Content-Type: application/json`과 `{"prefixes":[…]}` 본문을 보낸다(관리 밖 URL·중복은 빠짐) ⓑ `listAllObjects`가 100개 쪽을 넘겨 다음 `offset`으로 다시 묻고, `created_at`의 `Z`·`+00:00`을 읽는다 |
| `SupabaseStorageService.kt` | `RestTemplate` → `RestClient`(판단 표 "RestClient 만드는 법"). `exchange` 두 곳을 `method(DELETE).uri().headers().body().retrieve().toBodilessEntity()`, `post().….retrieve().body(Array<…>::class.java)`로. 예외를 잡아 로그·`RuntimeException`으로 바꾸는 현재 처리는 그대로. 위 주석의 `RestTemplate()` 언급을 고친다 |
| `KeysetQuery.kt:38`·`:63` | `query.multiselect(list)` → `query.select(cb.tuple(list))`. 하위 쿼리의 `inner.multiselect`(`JpaSubQuery`, deprecated 아님)는 그대로 |
| 테스트 3개 파일(`GeminiServiceHttpTest`·`EmailMaskingLogCustomizerTest`·`InProcessJobPublisherTest`) | `asText()` → `asString()` 18곳 |
| `GlobalExceptionHandlerTest.kt:102` | `isPayloadTooLarge` → `isContentTooLarge` |
| `UrlMetadataExtractorTest.kt:56`, `BookmarkFolderRepositoryIntegrationTest.kt:113` | 필요 없는 `!!` 지움 |
| `PostSearchQuery.kt:196` | `cb.literal(0) as Expression<Number>` → 타입 인자를 준 `cb.literal<Number>(0)`(컴파일이 안 되면 같은 줄 안에서 형변환 없는 다른 모양으로) |
| `FunctionUrlQueryTest.kt:68` | 테스트 이름의 `%3D`·`%2B`를 "인코딩된 등호와 더하기"처럼 글로 바꿈(본문 값은 그대로) |
| `infra/fcm/FcmService.kt:53`, `FcmWithoutNettyTest.kt:34` | 가장 좁은 범위(식·지역 변수)에 `@Suppress("DEPRECATION")` + 이유 주석(FID는 기존 토큰을 거부, FE·BE 함께 이전 필요, 이전 안내 링크) |
| `build.gradle.kts:293` `compilerOptions` | `allWarningsAsErrors = true` + 한 줄 주석(왜 켰는지, 막히면 고치거나 이유를 단 `@Suppress`) |
| `docs/BE-ARCHITECTURE.md` §7-11(850~852줄) | "지금은 팩토리에 타임아웃을 건 `RestTemplate`이다(§9)" → `RestClient`로 바꿨다는 사실로 |
| `docs/BE-ARCHITECTURE.md` §9(964줄) | `RestTemplate` 행 삭제(표 머리 "정리 PR이 병합될 때마다 지운다") |
| `docs/BE-ARCHITECTURE.md` 1112~1113줄 | "없어질 예정인 기능"에 Firebase만 남기고, 컴파일 경고가 오류로 막힌다는 것과 Firebase는 `@Suppress`로 덮었다는 것을 적음 |
| `docs/plans/2026-12-21-kotlin-deprecation-warnings.md` (신규) | 이 계획 사본(`plan-pr-procedure` skill) |

## 영향 범위

- **운영 경로**: ②는 게시글·댓글 삭제에 딸린 Supabase 옛 이미지 지우기와 고아 이미지 정리(`OrphanImageGcService`)만. 새 업로드는
  12-16부터 이 서비스를 쓰지 않는다. ③은 글 목록·검색·북마크함의 cursor 페이지네이션 전부(`PostRepositoryImpl`·`BookmarkRepositoryImpl`)
  — 쿼리 트리가 같아야 한다.
- **API 계약·DB**: 바뀌지 않음. `api-compat`이 확인한다.
- **앞으로의 PR**: deprecated를 새로 들이는 의존성 업데이트(Dependabot 포함)는 `check`가 실패한다. 그 PR에서 고치거나 이유를 단
  `@Suppress`를 붙인다.
- **바꾸면 안 되는 것**: 요청 URL·헤더·본문, 타임아웃 값, Supabase 실패 시 처리(지우기는 로그만, 목록은 예외), 목록 정렬·cursor 결과,
  테스트 기대값(이름 바꾼 ⑧과 API 이름만 바뀐 ①⑤ 말고는 단언을 바꾸지 않는다).

## 검증 방법

1. ②의 새 테스트를 **옛 `RestTemplate` 코드에서** `./gradlew test --tests '*SupabaseStorageServiceTest'`로 통과시키고 출력을 남긴다.
   단언 하나를 일부러 틀려 실패하는지도 한 번 본다(Edit로 되돌림).
2. 전환 뒤 같은 명령이 그대로 통과한다.
3. `allWarningsAsErrors`가 일하는지: Firebase `@Suppress` 하나를 잠깐 빼고 `./gradlew compileKotlin compileTestKotlin`이 실패하는지
   본 뒤 Edit로 되돌리고 `git diff`로 원상 확인. 되돌린 상태로 컴파일이 통과하면 `@Suppress`가 함께 먹힌다는 증거다. 안 먹히면
   멈추고 묻는다.
4. 머지 게이트와 같은 묶음: `./gradlew ktlintCheck test integrationTest shadowJar --no-daemon` 통과. ③은 `CursorPaginationIntegrationTest`·
   `BookmarkedPostsByCursorIntegrationTest`·`QueryCountBaselineIntegrationTest`가 이 안에 있다.
5. 경고 0: `./gradlew compileKotlin compileTestKotlin --rerun-tasks` 출력에 `w:` 줄이 없다.
6. PR CI의 `check`·`api-compat`·`serving-path`·`pr-body` 통과, CI 로그의 `w:` 0건.
7. 병합(사용자 승인) 뒤 "Deploy to AWS Lambda (SnapStart)"가 그 SHA로 success. 다음 정기 `[OrphanImageGc]` 실행 로그
   (ap-northeast-1 `/aws/lambda/link-sphere-api`)에 `Failed to list storage objects`가 없는지 본다. 읽을 수 없으면 그렇게 보고한다.

## 남은 것

- Firebase 토큰 → FID 이전(④): FE `register()`, 저장된 토큰 처리, BE `addAllFids`를 함께 바꾸는 별도 계획. 이번 범위 밖.
