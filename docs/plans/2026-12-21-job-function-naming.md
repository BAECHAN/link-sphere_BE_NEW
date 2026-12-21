# 잡이 부르는 함수 이름을 하는 일로 바꾸고 테스트로 막음

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #303 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 이름 바로 뒤 조사를 새 이름의 끝소리에 맞춤(`processAiJob은` → `analyzePost는` 등) — 테스트 이름·주석·문서에서. 테스트의 단언과 mock 설정은 그대로다
- 계획에 없던 변경(보강): 새 검사가 대소문자를 가리지 않고 `job`을 찾아 `job…`으로 시작하는 함수 이름도 잡는다 — 계획 문장은 "이름에 `Job`이 든 함수"였다. 검사만 넣었을 때 잡힌 함수는 계획이 예상한 세 개뿐이었다
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`·`docs/AI-ASYNC-PROCESSING.md`·`docs/RSS-FEED-BOT.md`의 "마지막 검토" 줄
- 참고: 판단 표의 "재발 방지 — 사용자"에서 `global/job` 제외는 Claude가 제안해 질문 카드의 선택지 설명에 적었고, 사용자가 그 선택지를 골랐다
- 참고: "영향 범위"의 "다른 작업과 겹침"은 구현 전에 그 두 브랜치의 PR이 먼저 병합돼 풀렸다. 워크트리는 그 뒤의 `origin/main`에서 만들었다

<!-- plan-result:end -->

> BE 함수 3개의 이름에서 `Job`을 빼고 하는 일로 바꾼다(동작은 그대로). 규칙을 `docs/BE-ARCHITECTURE.md` §3에 적고, 같은 이름이
> 다시 생기지 않게 `NamingRulesTest`에 검사 하나를 더한다. 저장소는 BE(`link-sphere_BE_NEW`) 하나, PR 하나다.

## Context

BE 이름 규칙을 하나씩 정하는 중이다(여덟 항목 중 ④ "쓰기·변환·잡 진입 함수의 동사"의 넷째 세부, 2026-12-21 대화).

- **지금 상황** — 잡 처리기(`*JobHandler`) 8개 가운데 5개는 하는 일 이름의 함수를 부르고(`createThumbnail`, `purgeExpired`,
  `collectAndDispatch`, `collect`, `run`), 3개만 `process…Job`을 부른다. 함수 이름에 `Job`이 든 곳은 `src/main` 전체에서 이 3개뿐이다
  (`grep`으로 확인).
- **실제로 걸리는 점** — `processAiJob`은 잡이 아닌 백필 도구 2곳(`tools/PostAiBackfillRunner.kt:132`,
  `tools/PostLocaleBackfillRunner.kt:98`)에서도 직접 부른다. "누가 부르는가"로 지은 이름이 다른 호출처에서는 맞지 않는다.
- **사전 조사**(조회 에이전트가 읽은 것, 재인용) — 이름 규칙을 정한 공식 문서는 없고 예제와 실제 코드가 한쪽으로 모인다.
  - AWS Lambda Java 문서: _"Lambda 핸들러를 핵심 로직과 분리한다."_ (번역,
    [AWS Lambda 문서](https://docs.aws.amazon.com/lambda/latest/dg/java-handler.html)). 예제는 `handleRequest` → `uploadReceiptToS3(...)`.
  - GitLab 개발 문서: _"worker는 잡이 어떻게 도는지를, service는 잡이 무엇을 하는지를 맡는다."_ (번역,
    [GitLab Sidekiq 개발 문서](https://docs.gitlab.com/development/sidekiq/))
  - 공개 코드 7곳(GitLab, Mastodon, Discourse, Apache Fineract, FTGO, JobRunr 예제, Rails Active Job 예제)에서 잡이 부르는 함수
    이름에 `Job`이 든 곳은 없었다. 예: Fineract `ApplyAnnualFeeForSavingsTasklet.execute` → `applyAnnualFee(...)`.

```mermaid
flowchart TD
    A[워크트리 생성 · 계획 사본] --> B[검사만 먼저 추가]
    B --> C{NamingRulesTest 실패 메시지}
    C -- "세 함수만 나옴" --> D[함수 3개 이름 변경 · 주석 · 테스트 이름]
    C -- "다른 함수도 나옴" --> X[멈추고 사용자에게 보고]
    D --> E[문서 반영]
    E --> F[ktlintCheck · test · shadowJar · 옛 이름 0건]
    F --> G[plan-verifier 대조 → PR → CI]
    G --> H[사용자 병합 승인 → 배포 확인 → 워크트리 정리]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 잡이 부르는 함수의 이름 | 하는 일로 짓고 `Job`을 넣지 않는다 | Context의 조사와 백필 도구 호출. 기각: 그대로 두기 — 8개 중 3개만 다른 모양으로 남는다 | 사용자 |
| `PostAIService.processAiJob` | `analyzePost` | 문서의 "AI 분석", 처리기 `AiAnalysisJobHandler`와 같은 말. 기각: `analyzeAndEmbed`(같은 클래스의 `analyzeAndSave`와 끝 낱말만 다름), `runAiAnalysis`(아직 안 정한 약어 표기 `AI`/`Ai`에 걸림) | 사용자 |
| `CommentPostProcessService.processCommentJob` | `notifyAndUpdateLinkMetadata` | 안쪽 두 함수(`sendNotification`, `updateLinkMetadata`)를 이은 이름. `And`로 잇는 선례 `collectAndDispatch`. 기각: `postProcessComment`·`runPostProcess`(무엇을 하는지 이름에 안 보임) | 사용자 |
| `FeedCrawlService.processFeedItemJob` | `processFeedItemAll` | §3 규칙 그대로 — 하나짜리(`FeedItemProcessor.processFeedItem`)와 짝이고 돌려주는 것이 없으면 끝에 `All`. 기각: `createPostsFromFeedItems`(하나짜리와 짝인 것이 이름에 안 보임) | 사용자 |
| 재발 방지 | `NamingRulesTest`로도 막는다. 잡 자체를 다루는 `global/job` 패키지는 검사에서 뺀다 | 기각: 문서에만 적기 — 다시 생기면 리뷰로만 잡힌다 | 사용자 |
| 새로 만드는 것: 테스트 함수 1개 | `함수 이름에 Job을 넣지 않는다` — 이름에 `Job`이 든 함수가 있으면 실패 | 기존 테스트 9개(`NamingRulesTest.kt`)는 첫 동사·반환형·`s` 짝·접미사·예외 목록만 본다. 같은 파일의 `functions` 목록과 `NamedFunction.owner`(패키지 거르기)를 그대로 쓴다 | Claude |
| 문서의 지난 일 서술에 나온 옛 이름 | 새 이름으로 바꾼다(`docs/plans`·`CHANGELOG.md` 제외) | 선례 #292. 지금 이름으로 검색하면 그 함수의 경위가 나온다 | Claude |
| 실험 기록 `scripts/serving-path-experiment/poc/candidate-a.patch`(9줄) | 그대로 둔다 | 2026-11-07 실험의 기록이고 그때 코드 기준의 patch다. 적용하는 스크립트·CI가 없다(`grep` 확인) | Claude |
| 범위 밖 | private `analyzeAndSave`, 하나짜리 `processFeedItem`, 클래스·이벤트·잡 이름(`FeedItemJobEvent`, `"feed-item"` 등) | 요청은 잡이 부르는 함수 3개다. 잡 이름(문자열)은 운영 EventBridge 설정과 묶여 있다 | Claude |
| CHANGELOG | 항목을 쓰지 않는다 | 동작이 바뀌지 않는 `refactor`(선례 #292·#294·#295) | Claude |

비슷한 이름 확인: 새 이름 3개는 `src` 전체에 아직 없다(검색 0건). `analyzePost`는 같은 클래스 private `analyzeAndSave`(안쪽 한 단계)와
같은 낱말로 시작하고, `processFeedItemAll`은 하나짜리 `processFeedItem`과 `All`만 다르다(일부러 맞춘 짝). 둘 다 사용자에게 알리고 골랐다.

## 세부 계획

### 이름 변경

호출·주석·테스트 이름(백틱)에 든 이름만 바꾸고 단언(기대값)은 바꾸지 않는다.

| 위치 | 기존 | 신규 |
|---|---|---|
| 선언 `domain/post/PostAIService.kt:36`, 호출 `AiAnalysisJobHandler.kt:26`·`tools/PostAiBackfillRunner.kt:132`·`tools/PostLocaleBackfillRunner.kt:98` | `processAiJob` | `analyzePost` |
| 선언 `domain/comment/CommentPostProcessService.kt:43`, 호출 `CommentPostProcessJobHandler.kt:21` | `processCommentJob` | `notifyAndUpdateLinkMetadata` |
| 선언 `domain/feed/FeedCrawlService.kt:99`, 호출 `FeedItemJobHandler.kt:21` | `processFeedItemJob` | `processFeedItemAll` |
| 주석 속 이름 12줄: 위 파일들과 `PostAiResultProcessor.kt:19`, `PostDTO.kt:106`, `PostEmbeddingBackfillRunner.kt:24`, `global/job/InProcessJobPublisher.kt:14` | 위 세 이름 | 위 새 이름 |
| 테스트 10개 파일 56줄: `PostAIServiceTest.kt`(31), `PostAiBackfillRunnerTest.kt`(8), `CommentPostProcessServiceTest.kt`(8), `AiAnalysisJobHandlerTest.kt`(3), 통합 테스트 5개와 `FeedCrawlServiceTest.kt`(각 1) | 위 세 이름 | 위 새 이름 |

### 검사

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` | 테스트 `함수 이름에 Job을 넣지 않는다` 1개를 더한다. `functions`에서 `global.job` 패키지를 빼고 이름에 `Job`이 든 함수를 모아, 있으면 "누가 부르는지가 아니라 하는 일로 이름을 짓는다(§3)"는 메시지와 함께 실패한다. 클래스 KDoc에 한 문장을 더한다 |

### 문서

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 "함수 이름" | 규칙 한 항목을 더한다: 함수 이름에 `Job`을 넣지 않고 하는 일로 짓는다. 잡 처리기가 부르는 함수도 같다(잡 밖에서도 부를 수 있다). `Job`이라는 말은 클래스 이름(`*JobHandler`·`*JobPublisher` 등)과 `global/job`에만 쓴다(2026-12-21 사용자 결정). "막는 검사" 줄에 새 테스트를 적는다 |
| `docs/BE-ARCHITECTURE.md` §2 자동 검사 표 | 새 테스트 행 1개 |
| `docs/BE-ARCHITECTURE.md` §10 "새 클래스·함수" | 체크 항목 1줄 |
| `docs/BE-ARCHITECTURE.md`(5줄: §1 잡 표 `:46`·`:47`·`:49`, `:616`, `:728`), `docs/AI-ASYNC-PROCESSING.md`(12줄), `docs/RSS-FEED-BOT.md:159` | 옛 이름을 새 이름으로 |
| `docs/plans/2026-12-21-job-function-naming.md`(신규) | 이 계획의 사본. 구현·대조 뒤 결과 블록을 붙인다 |

### 절차

- 워크트리는 `worktree-procedure` skill대로 `origin/main` 기준으로 만들고 `./scripts/worktree-bootstrap.sh`를 돌린다.
- 커밋은 BE `.gitmessage` 형식(한글)으로 하나: `refactor(common): 잡이 부르는 함수 이름을 하는 일로 바꾸고 테스트로 막음`.
- PR은 `plan-pr-procedure` skill대로 `plan-verifier` 대조 뒤 열고, 본문을 `node scripts/check-pr-body.mjs`로 확인한다. 병합은 사용자
  승인 뒤 squash로 한다.

## 영향 범위

- **바뀌지 않는 것**: 동작, API 스펙, DB, 잡 이름(`"ai-analysis"` 등)과 EventBridge 설정. 처리기는 잡 이름 문자열로 찾고
  (`JobRunner`), 함수는 Kotlin 코드에서 직접 부른다 — 함수 이름을 글자로 찾는 곳이 없다.
- **깨질 수 있는 것**
  - 빠뜨린 호출처와 테스트의 mock 설정 → 컴파일 오류로 바로 드러난다.
  - 문서·주석에 남은 옛 이름 → 아래 `grep`으로 0건을 확인한다.
  - 새 검사가 뜻밖의 함수를 잡음(예: 컴파일러가 만든 함수) → 검증 1번에서 드러나면 멈춰 보고한다.
- **그대로 남는 옛 이름**: `docs/plans` 11줄, `CHANGELOG.md` 6줄, 실험 patch 9줄(이력).
- **다른 작업과 겹침**: 다른 세션의 브랜치 `build/spring-boot-4`가 처리기 3개·`InProcessJobPublisher.kt`·테스트 2개·문서 2개를,
  `ci/skip-reverify`가 `docs/BE-ARCHITECTURE.md`를 함께 고치고 있다(`git diff --name-only`로 확인). 이 PR은 그 파일에서 이름이 든 줄만
  바꾼다. 먼저 병합되는 쪽에 따라 나중 쪽이 rebase해야 한다. 그 브랜치들은 건드리지 않는다.
- **배포**: 병합하면 평소대로 배포 워크플로가 돈다. DB 구조 변경이 없다.

## 검증 방법

완료 조건은 "함수 3개가 새 이름이고, 새 검사가 통과하며, 동작·API 스펙·DB·테스트 단언은 그대로"다.

1. **검사가 실제로 잡는지 먼저 확인** — 검사만 넣은 상태에서 `./gradlew test --tests '*NamingRulesTest*'`가 실패하고 메시지에
   `PostAIService.processAiJob`·`CommentPostProcessService.processCommentJob`·`FeedCrawlService.processFeedItemJob`만 나오는지 본다.
   실패 출력을 PR에 남긴다. 다른 함수가 나오면 혼자 정하지 않고 멈춰 보고한다.
2. **이름 변경 뒤** — `./gradlew ktlintCheck test shadowJar` 통과. 통합 테스트 5개의 호출도 바뀌므로 Docker가 있으면
   `./gradlew integrationTest`도 로컬에서 돌리고, 없으면 CI `check` 결과로 본다.
3. **옛 이름 0건** — `src`·`docs`·`README.md`·`.claude`에서 세 옛 이름을 `grep`해 `docs/plans/` 밖에 0줄인지 본다(지금은 `src/main` 20줄,
   `src/test` 56줄, `docs` 18줄).
4. **CI** — 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
5. **배포 뒤** — 배포 워크플로가 그 커밋에서 success인지 보고, 인증 없이 되는 조회(`GET /api/post`)가 200인지 한 번 확인한다. 세
   함수는 글·댓글 등록과 피드 수집 때만 불려 조회로는 지나가지 않는다 — 운영에서 일부러 태우지 않고(쓰기는 사용자 몫이다) 컴파일과
   단위·통합 테스트로 확인했다고 보고한다.

## 남은 것

- 클래스 이름에 `Job`을 쓰는 범위(`FeedItemJobEvent` 같은 이벤트 이름)는 여덟 항목의 ⑦ "이벤트 이름"에서 정한다.
- 이름 점검 ④의 나머지(두 뜻 낱말 `publish`·`collect`, 동사 사전)와 다른 결정(②·③·⑤~⑧)은 이 PR 뒤에 하나씩 정한다.
