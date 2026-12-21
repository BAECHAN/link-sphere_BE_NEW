# 이름 속 두 글자 약어를 모두 대문자로 맞춤

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #316 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 대조 뒤 보완: 테스트 주석의 `handleAiJob`은 지금은 없는 함수라 새 표기로 바꾸지 않고 주석에서 이름을 뺌
- 계획에 없던 변경(보강): 약어 검사가 클래스·함수·프로퍼티에 더해 함수의 매개변수 이름도 봄

<!-- plan-result:end -->

> 클래스·파일·함수·변수 이름에 든 `Ai`·`Og`·`Gc`·`Ip`·`Db`·`Ld`를 `AI`·`OG`·`GC`·`IP`·`DB`·`LD`로 바꾸고, 규칙을
> `docs/BE-ARCHITECTURE.md` §3에 적고 테스트로 막는다. 동작·API·DB·로그 문구는 그대로다. BE PR 하나와, 옛 이름을 가리키는 FE 문서·주석
> 2줄을 고치는 작은 PR 하나다.

## Context

BE 이름 규칙을 하나씩 정하는 중이고, 이 계획은 여덟 항목 중 ⑤ "약어 표기"다(2026-12-21 대화).

- **지금 상황** — 같은 패키지에 `PostAIService`와 `PostAiResultProcessor`가 함께 있다. 정한 규칙이 없어 새 이름을 지을 때 어느 쪽을
  따를지 알 수 없다. 실제로 생긴 버그는 없다.
- **정한 규칙** — Kotlin 공식 규칙이다. _"두 글자 약어는 두 글자 모두 대문자. 예: `IOStream`"_, _"두 글자보다 길면 첫 글자만 대문자. 예:
  `XmlFormatter`, `HttpInputStream`"_ (번역, [Kotlin 코딩 규칙](https://kotlinlang.org/docs/coding-conventions.html)). 클래스만이 아니라
  선언 이름 전체에 적용되는 규칙이다.
- **이름 맨 앞에 오는 소문자 약어는 그대로다** — `ogImage`, `aiStatus`, `postId`는 바뀌지 않는다.

```mermaid
flowchart TD
    A[최신 main에서 워크트리 · 계획 사본] --> B[약어 검사 테스트를 먼저 더함]
    B --> C{옛 이름 때문에 실패하나}
    C -->|실패 출력을 증거로 남김| D[파일 이름 git mv · 이름 바꾸기]
    D --> E[문서 규칙 · 이름 언급 맞춤]
    E --> F[로컬 검사 · 통합 테스트 · 옛 이름 검색]
    F --> G[plan-verifier 대조 → BE PR → CI]
    G --> H[사용자 병합 승인 → 배포 · 운영 확인]
    H --> I[FE PR: 링크 1줄 · 주석 1줄 → CI → 사용자 병합 승인]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 표기 | 두 글자 약어는 다 대문자, 더 긴 약어는 첫 글자만 | Kotlin 공식 규칙. 기각: 모두 첫 글자만 대문자(Android 방식) | 사용자 |
| 범위 | 클래스·파일·함수·변수 모두 | 기각: 클래스만 — `OGThumbnailService` 안에 `clearOgImageThumbnail`이 남아 표기가 다시 섞인다 | 사용자 |
| 저장소 함수 `findAllByAiStatusInAndCreatedAtBefore`, `findAllByUserIdAndAiSummaryIsNull` | 그대로 두고 예외로 적는다 | Spring Data가 함수 이름에서 엔티티 칸을 찾는다. 설치본 `spring-data-commons-4.2.1`의 `SimplePropertyPath`가 `Introspector.decapitalize`를 쓰는 것까지 확인했다(앞 두 글자가 대문자면 소문자로 바꾸지 않아 `aiStatus`를 못 찾을 것으로 본다. 돌려 보지는 않았다) | 사용자(질문 본문에 밝힘) |
| `PostOgController.getPostOgHtml` | 그대로 두고 예외로 적는다 | 함수 이름이 공개 API 스펙의 `operationId`라 FE 생성 코드가 바뀐다 | 사용자(같음) |
| `Id`(`userId` 등) | 그대로 둔다 | API 응답 필드와 이어져 있다. Kotlin 문서에는 언급이 없고 Microsoft 표기표는 `ID`가 아니라 `Id`다([출처](https://learn.microsoft.com/en-us/dotnet/standard/design-guidelines/capitalization-conventions)) | 사용자(같음) |
| `*DTO.kt` 파일 9개 | 그대로 두고 예외로 적는다 | 규칙대로면 `Dto`지만 구조 테스트와 문서 여러 곳이 파일 이름으로 찾는다. 클래스 이름이 아니라 파일 이름에만 쓰인다 | 사용자(같음) |
| 로그 문구 `[OgThumbnail]`·`[OgThumbnailBackfill]`·`[OrphanImageGc]` | 그대로 둔다 | 문서가 CloudWatch에서 이 글자로 찾으라고 안내한다. 바꾸면 지난 로그와 새 로그를 두 번 찾아야 한다 | Claude |
| `jsonLd`·`jsonLdNodes`(→`jsonLD`), `commentDTOs`(→`commentDtos`) | 함께 바꾼다 | 같은 규칙이 적용되는 파일 안의 이름이다 | Claude |
| `durationMs`의 `Ms`, `pinTx`의 `Tx`, `openAPI` | 그대로 둔다 | 앞 둘은 약어(머리글자)가 아니라 줄임말이고, `OpenAPI`는 제품 이름이자 라이브러리 클래스 이름이다 | Claude |
| 재발 막기 | `NamingRulesTest`에 검사 하나를 더한다 | 문서만으로는 다시 섞인다. 새로 만들지 않고 기존 클래스에 더한다 — 함수·클래스를 모으는 코드(`functions`, `classes`, `isChecked`)를 그대로 쓴다. ktlint에는 이 규칙이 없는지 확인하지 않았다 | Claude |
| FE | BE 배포 뒤 작은 PR 하나 | `CACHE-STRATEGY.md`가 BE 파일 주소를 링크해, 파일 이름이 바뀌면 링크가 끊긴다 | Claude |
| CHANGELOG | 쓰지 않는다 | 동작이 바뀌지 않는 `refactor`(선례 #303·#306·#309·#310) | Claude |

비슷한 이름 확인: `OGImageBackfillRunner`(원본 주소를 다시 크롤링하는 도구)와 `OGThumbnailBackfillService`(사본을 소급하는 잡)는 지금도
있는 짝이고 표기만 바뀐다. 새로 겹치는 이름은 없다.

## 세부 계획

### 백엔드 — 이름

| 약어 | 기존 | 신규 |
|---|---|---|
| AI | `AiStatus`, `AiAnalysisResult`, `AiAnalysisJobHandler`, `PostAiResultProcessor`, `PostAiTarget`, `PostAiBackfillRunner` | `AIStatus`, `AIAnalysisResult`, `AIAnalysisJobHandler`, `PostAIResultProcessor`, `PostAITarget`, `PostAIBackfillRunner` |
| OG | `OgThumbnail*` 클래스 9개, `OgImageBackfillRunner`, `PostOgController`, `PostOgService`, `PostOgImageChangedEvent` | `OGThumbnail*`, `OGImageBackfillRunner`, `PostOGController`, `PostOGService`, `PostOGImageChangedEvent` |
| OG(함수·변수) | `clearOgImageThumbnail`, `updateOgImageThumbnailIfOgImage`, `findOgThumbnailCandidatesAfter`, `countOgThumbnailCandidatesAfter`, `handleOgImageChanged`, `linkOgImage`, `previousOgImage`, `newOgImage` | `clearOGImageThumbnail`, `updateOGImageThumbnailIfOGImage`, `findOGThumbnailCandidatesAfter`, `countOGThumbnailCandidatesAfter`, `handleOGImageChanged`, `linkOGImage`, `previousOGImage`, `newOGImage` |
| GC | `GcSummary`, `OrphanImageGcService`, `OrphanImageGcJobHandler` | `GCSummary`, `OrphanImageGCService`, `OrphanImageGCJobHandler` |
| IP | `ClientIpResolver`, 변수 `clientIp` | `ClientIPResolver`, `clientIP` |
| LD · DTO | `jsonLd`, `jsonLdNodes`, `commentDTOs` | `jsonLD`, `jsonLDNodes`, `commentDtos` |

- 위 이름을 담은 변수(`postAiResultProcessor` 등)와 테스트의 같은 이름(`DbCatalogRulesIntegrationTest`, `viewCountInDb`, `handleAiJob`
  등)도 같이 바꾼다. 이름이 바뀌는 파일은 운영 14개, 테스트 15개다.
- 파일은 `git mv`로 옮긴다. Mac은 대소문자만 다른 이름을 같은 파일로 볼 수 있어, 그대로 안 되면 중간 이름을 거친다.
- 조회문 안의 이름(`CommentRepository`의 `c.linkOgImage`)도 바꾼다. DB 열은 `@Column(name = "link_og_image")`로 적혀 있어 그대로다.

### 백엔드 — 검사와 문서

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` | `두 글자 약어는 모두 대문자로 쓴다` 테스트를 더한다. 클래스·함수·프로퍼티 이름에 `Ai`·`Og`·`Gc`·`Ip`·`Db`·`Ld`가 낱말로 들어 있으면 실패한다. `Description`의 `ip`처럼 낱말 일부인 것은 걸리지 않게 한다. 저장소·컨트롤러의 함수는 지금처럼 보지 않되 클래스 이름은 본다. 지역 변수는 리플렉션으로 보이지 않아 못 막는다 |
| `docs/BE-ARCHITECTURE.md` §3 "함수 이름"과 "역할 접미사" 사이(신규 절 "약어 표기") | 규칙, 출처, 예, 예외 표(위 판단 표의 그대로 두는 이름과 이유), 검사가 못 보는 것 |
| 같은 문서 §2 검사 표, §10 "새 클래스·함수", "마지막 검토" 줄 | 새 검사 한 줄, 체크 항목 한 줄, 이번에 고친 곳 |
| `README.md`, `docs/BE-ARCHITECTURE.md`, `docs/AI-ASYNC-PROCESSING.md`, `docs/DEPLOY.md`, `docs/OG-THUMBNAIL.md`, `docs/RSS-FEED-BOT.md`, `docs/TRAFFIC-MANAGEMENT.md` | 바뀐 이름을 맞춘다(로그 문구는 그대로) |
| 주석: `.github/workflows/db-backup.yml:106`, `application.yml:91`·`:107`, `sql/add_posts_og_image_thumbnail.sql:7` | 바뀐 이름을 맞춘다. 이 SQL은 지난 기록 폴더의 파일이라 번호 붙은 이력(`db/migration`)과 무관하다 |
| `docs/plans/2026-12-21-two-letter-acronyms.md`(신규) | 이 계획의 사본. 대조 뒤 결과 블록을 붙인다 |

고치지 않는 기록: `CHANGELOG.md`, 기존 `docs/plans/*`, `scripts/serving-path-experiment/poc/candidate-a.patch`.

### 프론트엔드

| 위치 | 변경 내용 |
|---|---|
| `docs/CACHE-STRATEGY.md:297` | BE 파일 링크를 `OGThumbnailService.kt`로, 줄 번호도 다시 확인 |
| `src/shared/lib/upload/uploadImageAndGetUrl.ts:177` 주석 | `OrphanImageGCService.MIN_AGE` |

`docs/DECISIONS.md`의 옛 이름은 과거 기록이라 고치지 않는다. 코드 지도(`pages-site/floorplan`)는 만들어진 파일이라 다음 갱신에 맡긴다.

### 절차

- BE 워크트리는 최신 `origin/main`에서 만들고 `./scripts/worktree-bootstrap.sh`를 돌린다. 테스트를 먼저 더해 실패를 본 뒤 이름을 바꾼다.
- 커밋은 하나: `refactor(common): 이름 속 두 글자 약어를 모두 대문자로 맞춤`.
- `plan-verifier` 대조 뒤 PR을 연다. 병합은 BE·FE PR마다 사용자 승인 뒤 squash로 한다.

## 영향 범위

- **바뀌지 않는 것**: 동작, API 스펙(`operationId` 포함), DB 열, 잡 이름(`og-thumbnail`, `orphan-image-gc` 등), Lambda로 넘기는 잡 내용의
  필드 이름, 로그 문구, 테스트 단언의 값.
- **깨질 수 있는 것**
  - 빠뜨린 코드 이름은 컴파일 오류로 드러난다. 조회문 문자열 안의 이름은 컴파일러가 못 봐 통합 테스트로 확인한다.
  - JSON 로그의 logger 이름(클래스 이름)은 바뀐다. infra 저장소에서 이 클래스 이름을 쓰는 경보·필터는 검색되지 않았다.
  - Mac에서 옛 빌드 결과가 남은 폴더는 `AiStatus.class`와 `AIStatus.class`가 겹쳐 이상한 오류가 날 수 있다. 워크트리는 이름을 바꾼 뒤
    `./gradlew clean`부터 하고, 메인 체크아웃은 병합 뒤 한 번 필요하다고 알린다.
- **다른 작업과 겹침**: 열린 BE PR은 의존성 갱신 3개(#299·#301·#302)뿐이다. 다른 세션의 `fcm-send-by-fid` 워크트리와는 "마지막 검토" 줄에서
  충돌할 수 있다. 그 워크트리는 건드리지 않는다.
- **되돌리기**: PR을 되돌리면 된다. 데이터가 바뀌지 않는다.

## 검증 방법

완료 조건은 "예외로 적은 것 말고는 옛 표기가 없고, 새 옛 표기를 테스트가 막으며, 동작·API·DB는 그대로"다.

1. 이름을 바꾸기 전에 새 테스트가 옛 이름 목록을 내며 실패한다(출력을 남긴다). 바꾼 뒤 통과한다.
2. `./gradlew clean ktlintCheck test shadowJar` 통과.
3. 통합 테스트 통과: 서버가 뜨고 조회문이 도는 것(`PostOGIntegrationTest`, `PostOGThumbnailIntegrationTest`,
   `PostAIJobConcurrencyIntegrationTest`, `DBCatalogRulesIntegrationTest`, `CursorPaginationIntegrationTest`), 댓글 링크 카드(`linkOGImage`)를
   지나는 테스트. 그런 테스트가 없으면 멈추지 않고 PR에 밝히고 CI 전체 실행으로 본다.
4. 두 글자 토막을 모두 뽑는 스크립트를 다시 돌려 남은 것이 예외뿐인지 본다. 추적 파일 전체를 `git grep`으로도 찾는다(확장자를 가리지 않음).
5. CI 필수 체크 `check`·`api-compat`(스펙 차이 없음)·`serving-path`·`pr-body` 통과.
6. 배포 워크플로가 그 커밋에서 success, 운영에서 글 목록·댓글 목록·`/og/post/{id}`가 정상인지 한 번씩 확인.
7. FE PR: `pnpm check:docs`와 CI 통과, 고친 링크가 열리는지 확인.

## 남은 것

- 여덟 항목 중 ⑥ 역할 접미사와 어노테이션, ⑦ 이벤트 이름·위치·리스너 함수 이름, ⑧ 크기 기준은 이 PR 뒤에 하나씩 정한다.
