# 이벤트의 이름·파일 위치와 받는 함수의 이름을 한 가지로 맞춤

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #320 · 2026-12-21 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(절차): #319 배포가 도는 동안 새 워크트리를 먼저 만들고, 배포 확인과 옛 워크트리 정리를 뒤에 함. #319는 이미 병합된 뒤라 기준 커밋에는 영향이 없음
- 계획의 설명을 바로잡음: 계획은 본문을 못 읽은 등록에서는 이벤트가 나가지 않는다고 적었지만, 봇 글은 페이지를 못 읽어도 RSS 본문이 있으면 나감. 동작은 원래 그랬고 문서와 주석에 맞게 적음
- 계획에 없던 변경(필수): `dtosMustNotDependOnBeans` 검사가 `*Events.kt`도 보게 넓힘. 이벤트가 `*DTO.kt`에서 옮겨 가며 검사에서 빠졌음
- 계획에 없던 변경(보강): `JobPublisher`의 설명 주석을 이벤트의 새 위치에 맞춤, `docs/OG-THUMBNAIL.md`의 밀린 줄 번호와 두 문서의 "마지막 검토" 줄

<!-- plan-result:end -->

> 이벤트를 받는 함수는 `on` + 이벤트 이름으로, 이벤트 클래스는 기능마다 `<기능>Events.kt` 하나에 모으고, 실제 뜻과 다른
> `PostCreatedEvent`를 `PostContentCrawledEvent`로 바꾼다. 어긋나면 실패하는 검사 둘을 더한다. API·DB·동작은 그대로다. BE PR 하나다.

## Context

BE 이름 규칙을 하나씩 정하는 중이고, 이 계획은 여덟 항목 중 ⑦ "이벤트 이름·파일 위치·리스너 함수 이름"이다(2026-12-21 대화). ⑥은
#317·#319로 끝났다.

- **받는 함수의 이름이 두 갈래다** — 12개 중 9개는 `on…`, 3개는 `handle…`이다. `handle…`은 `GlobalExceptionHandler`에서 예외를 처리하는
  함수의 이름으로도 쓴다.
- **이름이 사실과 다른 이벤트가 하나 있다** — `PostCreatedEvent`는 글을 수정하며 페이지를 다시 읽었을 때도 나가고
  (`PostWriteProcessor.kt:225`), 본문을 못 읽은 등록에서는 나가지 않는다(`:127`). 지금은 듣는 곳이 AI 분석 하나라 버그가 없지만, 듣는 곳이
  늘면 이름만 믿고 틀리게 쓸 수 있다.
- **파일이 나뉘어 있다** — 이벤트가 `*DTO.kt`와 `*LifecycleEvents.kt`에 흩어져 있고 가르는 기준이 문서에 없다.

```mermaid
flowchart TD
    A["#319 배포 확인 · 워크트리 정리"] --> B[최신 main에서 워크트리 · 계획 사본]
    B --> C[검사 둘을 먼저 더함]
    C --> D[함수 11개와 이벤트 7개를 짚으며 실패하는지 확인]
    D --> E[이름 변경 · 파일 이동 · 문서]
    E --> F[로컬 검사 → 통합 테스트 → 옛 이름 검색]
    F --> G[plan-verifier 대조 → BE PR → CI]
    G --> H[사용자 병합 승인 → 배포 · 운영 확인 · 정리]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 받는 함수의 이름 | `on` + 이벤트 이름(끝의 `Event`는 뺌) | 기각: `on`으로 시작만 맞춤 — 어떤 이벤트인지 줄여 쓰는 정도가 제각각이고 테스트로 끝까지 막지 못한다. 기각: 그대로 | 사용자 |
| `PostCreatedEvent` | `PostContentCrawledEvent` | 기각: 이름은 두고 주석만 — 쓰는 쪽에서는 주석이 보이지 않는다 | 사용자 |
| `CommentPostProcessEvent`·`OGThumbnailJobEvent`·`FeedItemJobEvent` | 이름은 그대로 두고 기준만 문서에 적는다 | 기각: `Requested`·`Payload`로 바꿈 — 오해할 상황을 찾지 못했고, 같은 앞 이름으로 이어진 서비스·잡 처리기와 끊긴다 | 사용자 |
| 파일 위치 | `<기능>Events.kt`. 잡에만 넘기는 `*JobEvent`는 `*DTO.kt`에 둔다 | 기각: 모두 `*DTO.kt` — 요청·응답과 서버 안의 이벤트가 섞인다. 기각: 그대로 | 사용자 |
| 재발 막기 | `NamingRulesTest`에 검사 둘 | 이름과 위치는 기계로 볼 수 있다. "일어난 일"로 지었는지는 기계로 못 보니 문서와 리뷰로 본다 | Claude(질문 본문에 "테스트가 막는다"고 밝힘) |
| 로그 `PostCreatedEvent 발행` 두 줄 | 새 이름으로 바꾼다 | 이 글자로 찾는 경보는 없다(infra 0건). 지난 측정 기록(BE `AI-ASYNC-PROCESSING.md:309`, FE `DECISIONS.md`)은 당시 로그라 고치지 않는다 | Claude |
| CHANGELOG | 쓰지 않는다 | 사용자에게 닿지 않는 `refactor` | Claude |

비슷한 이름 확인: `PostContentCrawledEvent`는 피드 수집의 `FeedCrawlItem`과 "Crawl"이 겹치지만 앞말이 달라 섞이지 않는다. `PostEvents.kt`와
`CommentPostEventListener.kt`는 `Events`(알리는 것)와 `EventListener`(듣는 것)로 갈린다.

## 세부 계획

### 함수 이름

| 위치 | 기존 | 신규 |
|---|---|---|
| `PostAIService` | `handlePostCreatedEvent` | `onPostContentCrawled` |
| `OGThumbnailService` | `handleOGImageChanged` | `onPostOGImageChanged` |
| `CommentPostProcessService` | `handleCommentPostProcess` | `onCommentPostProcess` |
| `*MemberEventListener` 5개(`FcmToken`·`Post`·`Session`·`Comment`·`Interaction`) | `onPurged` | `onMemberPurged` |
| 그중 `FcmToken`·`Session` | `onDeletionRequested` | `onMemberDeletionRequested` |
| `CommentPostEventListener` | `onDeleting` | `onPostDeleting` |

`UploadedImageCleaner.onCommentImagesRemoved`는 이미 맞다.

### 이벤트 파일 (모두 `src/main/kotlin/com/example/linksphere/domain/` 아래, 패키지는 그대로)

| 신규 파일 | 담는 이벤트 | 옮겨 오는 곳 |
|---|---|---|
| `post/PostEvents.kt` | `PostContentCrawledEvent`, `PostOGImageChangedEvent`, `PostDeletingEvent` | `PostLifecycleEvents.kt`(개명), `PostDTO.kt` |
| `comment/CommentEvents.kt` | `CommentPostProcessEvent`, `CommentImagesRemovedEvent` | `CommentDTO.kt` |
| `member/MemberEvents.kt` | `MemberDeletionRequestedEvent`, `MemberPurgedEvent` | `MemberLifecycleEvents.kt`(개명) |

이벤트의 필드와 설명 주석은 그대로 옮긴다. `PostContentCrawledEvent`에는 언제 나가고 언제 안 나가는지 한 줄을 더한다. 옛 파일 이름을 적은 주석과
이 이벤트를 쓰는 잡 처리기, `tools/PostAIBackfillRunner`·`PostLocaleBackfillRunner`, 테스트도 맞춘다.

### 검사와 문서

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` | `이벤트를 받는 함수의 이름은 on과 이벤트 이름이다`(`@EventListener`와 이것을 품은 `@TransactionalEventListener`), `이벤트는 그 기능의 Events 파일에 둔다`(`*JobEvent` 제외). 둘 다 하한선을 둔다. 기존 `classes`와 파일 이름을 보는 방식(`LayerSkeletonRulesTest.kt:165`)을 따른다 |
| `docs/BE-ARCHITECTURE.md` | §2 검사 표 두 줄, §3에 "이벤트 이름과 위치"(알리는 이벤트는 일어난 일로 짓는다, 잡에만 넘기는 값은 `*JobEvent`, 받는 함수, 파일), "파일별 역할" 표에 `*Events.kt`, §7-5의 "이벤트 DTO는 `*DTO.kt`에" 고침, §1 잡 표와 "마지막 검토" |
| `README.md`, `docs/AI-ASYNC-PROCESSING.md`, `docs/OG-THUMBNAIL.md` | 지금의 구조를 설명하는 줄의 이름을 맞춘다 |
| `docs/plans/2026-12-21-event-naming-and-location.md`(신규) | 이 계획의 사본. 대조 뒤 결과 블록을 붙인다 |

고치지 않는 기록: `CHANGELOG.md`, 기존 `docs/plans/*`, 문서 안의 지난 로그, `scripts/serving-path-experiment/poc/*.patch`(실험 당시 패치).

### 절차

- 커밋은 하나: `refactor(common): 이벤트의 이름과 위치, 받는 함수의 이름을 한 가지로 맞춤`.
- 병합은 사용자 승인 뒤 squash로 한다.
- FE에는 이 이름을 쓰는 곳이 지난 기록밖에 없어 고칠 것이 없다. #319에서 남은 FE 문서 3줄 PR은 이 계획과 따로 진행한다.

## 영향 범위

- **바뀌지 않는 것**: API 스펙, DB, 이벤트가 나가는 조건과 순서, 트랜잭션, 잡 이름, 잡에 넘기는 JSON의 모양.
- **배포 중에 돌던 잡**: 잡 내용에는 클래스 이름이 들어가지 않고 필드만 들어가(`JobMessage`) 옛 버전이 맡긴 잡을 새 버전이 읽는다.
  `JobWiringTest`가 이 JSON 모양을 고정한다.
- **바뀌는 것**: AI 분석을 맡길 때 찍는 로그 두 줄의 이벤트 이름.
- **깨질 수 있는 것**: 빠뜨린 이름은 컴파일 오류로 드러난다. 함수 이름을 글자로 찾아 부르는 곳은 없다.
- **다른 작업과 겹침**: 열린 BE PR #318은 `FcmService`·`CHANGELOG.md`를 고쳐 이 계획과 같은 파일을 건드리지 않는다.

## 검증 방법

완료 조건은 "받는 함수와 이벤트 파일이 규칙과 다르면 테스트가 막고, 옛 이름이 지난 기록 밖에 없으며, 동작·API·DB·잡 JSON은 그대로"다.

1. 이름을 바꾸기 전에 새 검사가 함수 11개와 `*DTO.kt`·`*LifecycleEvents.kt`의 이벤트 7개를 짚으며 실패하고, 바꾼 뒤 통과한다.
2. `./gradlew ktlintCheck test shadowJar` 통과. `JobWiringTest`의 JSON 단언은 고치지 않는다(타입 이름만 바뀜).
3. 이벤트를 실제로 주고받는 통합 테스트 통과: `PostAIJobConcurrencyIntegrationTest`, `CommentLinkPendingIntegrationTest`,
   `PostDeleteCommentImageIntegrationTest`, `AccountPurgeResidueIntegrationTest`, `QueryCountBaselineIntegrationTest`.
4. 추적 파일 전체에서 옛 이름이 위 "고치지 않는 기록" 밖에 0건.
5. CI 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
6. 배포 성공 뒤 운영에서 글 목록 200을 본다. 글 등록 뒤 AI 요약이 붙는지는 쓰기가 필요해, 다음에 글이나 피드 수집이 생길 때 로그
   `PostContentCrawledEvent 발행`과 잡 처리 로그로 확인한다.

## 남은 것

- ⑧ 클래스·함수 크기 기준은 이 PR 뒤에 정한다.
