# 크롤링하는 동안 DB 연결을 놓는다

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(.claude/CLAUDE.md "계획과 PR 본문"). 아래는 승인된 계획 원문 -->

## 구현 결과

> #248 · 2026-12-16 대조(Phase 1~4) · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 결과: 고치기 전 코드에서 관련 통합 테스트 17개 중 9개가 실패했다. 추론이던 카테고리 문제는 두 모양으로 재현됐다. AI가 다른 카테고리를 넣으면 사용자가 고른 것에 섞이고, 같은 카테고리를 넣으면 중복 키 오류로 수정이 실패했다
- 결과: 구현을 하나씩 깨면 매번 맞는 테스트가 실패했다. 처음에는 수정의 행 잠금을 빼도 실제 Postgres 테스트가 통과해, AI 저장과 수정 저장이 겹치는 사례를 더했다
- 대조 뒤 보완함: 목록 조회(`getPostsByCursor`)를 트랜잭션 없이 부르는 확인, 줄 번호 6곳, 옮겨 간 로직을 `PostService`로 가리키던 주석, 고친 문서의 검토 날짜
- 계획에 없던 변경(필수): 크롤링 전의 중복 확인도 회원·주소 잠금부터 잡는다. 기존 단위 테스트가 크롤링 전 잠금을 단언하고, 승인받은 2개 말고는 기대값을 바꾸지 않기로 했다. 잠금은 확인이 끝나면 풀려 크롤링하는 동안에는 쥐지 않는다
- 계획에 없던 변경(필수): 같은 날 먼저 병합된 #247이 `PostService`의 로그에서 글 제목을 뺐다. 그 로그가 새 클래스로 옮겨 가 있어, 옮긴 자리에 같은 수정을 적용했다
- 계획에 없던 변경(보강): AI 저장과 글 수정 저장이 겹치는 사례, 댓글 잡과 저장 클래스가 바뀐 것에 맞춘 주석, 문서 동기화
- 계획에 없던 발견: 봇이 미리 읽은 결과는 실패한 것도 10분 동안 캐시에 남아, 그사이 같은 주소를 등록하는 사람에게도 쓰인다. 사람의 미리보기는 전부터 그랬다
- 참고: 계획의 `findUpdateTarget`은 `findUrlForUpdate`라는 이름으로 만들었다. 하는 일은 같다
- 참고: `SUPPORTS`·`NOT_SUPPORTED`가 연결을 공유한다는 계획의 서술은 spring-tx 6.2.19 소스로 확인했다
- 운영 확인(2026-12-16, Phase 5): 배포가 성공한 뒤 PostgreSQL 문서 주소로 미리보기를 보고 비공개 시험 글 하나를 등록했다. 요약이 붙은 뒤 링크를 다른 문서로 바꾸면서 카테고리를 AI가 고른 "백엔드" 대신 "데이터"로 직접 골랐다. 읽기 전용 조회에서 새 주소와 제목, 카테고리 "데이터" 하나, 비공개, `ai_status=COMPLETED`, 임베딩을 봤다. 그 시간대 로그에 ERROR는 0건이었고 시험 글은 지웠다. 크롤링하는 사이에 저장이 겹치는 경우와 DB 연결을 놓았는지는 운영에서 재지 않았고 통합 테스트로만 확인했다

<!-- plan-result:end -->

> 글 등록·수정·미리보기, 댓글 링크 카드, 봇 글 등록이 외부 사이트를 읽는 동안 DB 트랜잭션을 열어 두지 않게 한다. "짧게 읽기 → 크롤링 → 다시 확인하고 짧게 쓰기"로 나눈다. BE PR 1개, FE·DB 구조·API 응답 형식 변경 없음.

## Context

### 계기

AI 분석 덮어쓰기 수정(#243)에서 같은 모양의 문제가 크롤링 쪽에 남아 있다고 기록했다(BE `docs/BE-ARCHITECTURE.md` §9). 사용자가 고치는 계획을 요청했다(2026-12-16).

### 용어

- **크롤링**: 사용자가 넣은 주소의 페이지를 서버가 읽어 제목·설명·본문을 뽑는 일.
- **트랜잭션**: DB 작업 여러 개를 하나로 묶는 단위. 열려 있는 동안 DB 연결을 하나 차지한다.
- **advisory 잠금**: 이름을 정해 거는 DB 잠금. 같은 회원이 같은 주소를 동시에 등록하면 줄을 세우는 데 쓴다. 트랜잭션이 끝나면 풀린다.
- **claim**: 봇이 "이 주소는 내가 처리한다"고 `feed_items`에 먼저 적는 것.

### 지금 얼마나 문제인가

장애를 내고 있지는 않다. 저장이 꼬일 틈과 불필요한 대기를 없애는 것이 목적이다.

| 확인한 것 | 값 | 방법 |
| --- | --- | --- |
| DB 연결 부족 오류 | 60일 동안 0건 | CloudWatch Logs Insights, 오류 문구 5종 |
| 글 등록·재수집 | 60일 동안 181건 | 같은 로그의 이벤트 발행 줄 |
| 그 실행 시간 | 중앙값 1.8초, p90 3.4초, 최대 7.3초 | 같은 로그 스트림에서 5초 안에 이어진 Lambda REPORT. 크롤링만이 아니라 실행 전체다. 1초 미만이거나 짝을 못 찾은 32건은 0초로 넣었다 |
| 동시 실행 상한 | 10 | `aws lambda get-account-settings` |
| 풀러 연결 풀 | 기본값 15 | [Supabase 문서](https://supabase.com/docs/guides/platform/compute-and-disk)를 검색 결과로 확인. 우리 설정값은 보지 못했다 |

글 등록의 최악은 약 41초로 계산돼 있다(BE `docs/plans/2026-11-04-idempotent-create.md`).

### 근본 원인

경로는 BE `src/main/kotlin/com/example/linksphere/` 기준이다. 모두 코드에서 확인했다.

| 경로 | 위치 | 크롤링하는 동안 |
| --- | --- | --- |
| 글 등록 | `domain/post/PostService.kt:110` | 연결과 advisory 잠금을 쥔다 |
| 글 수정 | `domain/post/PostService.kt:320` | 먼저 읽은 글로 나중에 저장한다. 그사이 AI가 넣은 카테고리와 사용자가 고른 것이 합쳐질 수 있다(추론, Phase 1에서 재현) |
| 링크 미리보기 | `domain/linkpreview/LinkPreviewService.kt:37` | 연결을 쥔다. 바깥 `PostService.previewLink`도 트랜잭션이다 |
| 댓글 링크 카드 | `domain/comment/CommentPostProcessService.kt:93` | 연결을 쥔다 |
| 봇 글 등록 | `domain/feed/FeedItemProcessor.kt:42` | claim부터 글 저장까지 한 트랜잭션이라 안에서 크롤링한다 |

### 지금과 고친 뒤

```mermaid
sequenceDiagram
    participant R as 요청
    participant DB as DB
    participant W as 외부 사이트
    Note over R,W: 지금 (트랜잭션 하나)
    R->>DB: 시작, 잠금, 중복 확인
    R->>W: 크롤링 (연결과 잠금을 쥔 채 대기)
    W-->>R: 제목·본문
    R->>DB: 저장, 커밋
    Note over R,W: 고친 뒤 (짧은 트랜잭션 두 개)
    R->>DB: 중복 확인, 바로 놓음
    R->>W: 크롤링 (DB 연결 없음)
    W-->>R: 제목·본문
    R->>DB: 잠금, 다시 확인, 저장, 커밋
```

### 선례

- #243: `PostAIService.processAiJob`(순서만 맡음)과 `PostAiResultProcessor`(짧은 트랜잭션들, 별도 빈). 이번에도 이 모양을 따른다.
- PostgreSQL 문서: _"애플리케이션이 트랜잭션을 오래 열어 두는 것은(예: 사용자 입력을 기다리는 동안) 좋지 않다"_ (번역, [Explicit Locking](https://www.postgresql.org/docs/17/explicit-locking.html), PostgreSQL 17).
- 저장소 메서드에 직접 `@Transactional`을 붙인 선례: `PostRepository.updateOgImageThumbnailIfOgImage`.

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 고칠 범위 | 다섯 곳 모두(사용자 결정 2026-12-16) | 기각: 글 등록만 빼기. 잠금까지 쥐는 가장 무거운 경로가 남는다. 기각: 글 수정만 |
| 같은 주소 등록이 겹칠 때 | 크롤링이 2번 돌 수 있다(사용자 결정 2026-12-16) | 글 1개·AI 분석 1번은 그대로다. 같은 키의 재전송은 같은 글을, 다른 키는 409를 받는다. #158의 "진 쪽은 크롤링도 하지 않는다"를 뒤집는다 |
| 운영 확인 | 시험 글로 확인한다(사용자 결정 2026-12-16) | 기각: 테스트와 로그만 |
| 짧은 트랜잭션을 둘 곳 | **제 판단**: 새 빈 `PostWriteProcessor` | 같은 클래스 안에서 부르면 `@Transactional`이 적용되지 않는다. 기각: `TransactionTemplate`. 운영 코드에 선례가 없다 |
| `PostService`의 클래스 수준 선언 | **제 판단**: 떼고 조회 메서드 3개에 하나씩 붙인다 | 클래스에 붙어 있으면 크롤링하는 메서드도 트랜잭션이 된다. 기각: `SUPPORTS`·`NOT_SUPPORTED`로 덮기. 트랜잭션이 없어도 연결을 공유하는 범위가 생겨 나중에 다시 붙잡을 수 있다(Spring 동작, 설치본 소스 확인은 구현 때) |
| 글 수정의 충돌 | **제 판단**: 글을 잠그고 다시 읽어 적용한다(`findByIdForUpdate` 재사용) | AI 작업도 같은 잠금을 쓰므로 둘이 차례로 저장한다 |
| 수정 중 다른 탭이 링크를 바꿈 | **제 판단**: 주소를 바꿀지는 처음 읽은 글로 정한다. 제목만 비운 수정은 크롤링한 주소와 지금 주소가 다르면 크롤링 결과를 버린다 | 옛 링크의 제목·설명이 새 링크에 붙지 않게 한다 |
| 봇 경로 | **제 판단**: claim 전에 `LinkPreviewService.get`으로 미리 읽어 두고, 기존 트랜잭션은 10분 캐시를 쓴다 | "실패하면 claim도 되돌린다"와 `createPost` 호출 모양이 그대로다. 기각: claim을 먼저 커밋하기. 실패한 주소가 다시 수집되지 않는다 |

### 깨질 수 있는 것

| 위험 | 대응 |
| --- | --- |
| 크롤링 사이에 같은 글이 먼저 저장된다 | 저장 트랜잭션에서 잠금 뒤 키와 1시간 창을 다시 확인한다 |
| 유니크 위반을 컨트롤러가 못 잡는다 | 저장 트랜잭션이 `IdempotentCreate.run` 안에서 끝나므로 잡는 자리는 같다. 기존 테스트로 확인한다 |
| 크롤링 사이에 글이 지워진다 | 다시 읽을 때 없으면 404로 끝낸다 |
| 트랜잭션 밖에서 지연 로딩이 실패한다 | 엔티티 대신 필요한 값(주소)만 돌려준다 |
| 조회 메서드에 선언을 빠뜨린다 | 3개를 표에 적고 통합 테스트로 확인한다 |
| 봇이 이미 처리한 주소를 또 읽는다 | 미리 읽기 전에 `feed_items`를 조회해 건너뛴다 |

## 세부 계획

BE `fix(post)` PR 1개.

### Phase 1. 실패하는 테스트

| 위치 | 변경 내용 |
| --- | --- |
| `src/test/…/domain/post/PostCrawlTransactionIntegrationTest.kt` (신규) | `PostAiJobConcurrencyIntegrationTest`의 구성을 본뜬다. 크롤링하는 순간 트랜잭션이 닫혀 있고 빌려 간 DB 연결이 0개인지를 등록·수정·미리보기에서 본다. 수정 중 AI가 다른 카테고리를 넣은 경우, 같은 카테고리를 넣은 경우, 글이 지워진 경우, 다른 탭이 링크를 바꾼 경우도 넣는다 |
| `src/test/…/domain/feed/FeedItemTransactionIntegrationTest.kt` (신규) | 봇이 크롤링할 때 연결이 0개인지, 저장이 실패하면 claim도 없어지는지, 이미 처리한 주소는 읽지 않는지 |
| `src/test/…/domain/comment/CommentPostProcessConcurrencyIntegrationTest.kt` | 크롤링할 때 연결이 0개인지 보는 사례 추가 |

고치기 전에 돌려 실패 출력을 남긴다. 카테고리 문제가 재현되지 않으면 그대로 보고하고 문서의 추론 문장을 고친다.

### Phase 2. 구현

| 위치 | 변경 내용 |
| --- | --- |
| `domain/post/PostWriteProcessor.kt` (신규) | 짧은 트랜잭션 네 개. `findExisting`(같은 키의 글 반환, 1시간 창이면 409), `create`(잠금 → 재확인 → 저장·북마크·이벤트·응답), `findUpdateTarget`(소유자 확인, 주소 반환), `update`(잠그고 다시 읽어 지금 규칙대로 적용) |
| `domain/post/PostService.kt:27` | 클래스 수준 선언을 떼고 `findByIdempotencyKey`·`getPostsByCursor`·`getPostById`에 `@Transactional(readOnly = true)`를 붙인다 |
| `domain/post/PostService.kt:80-167`, `:294-393`, `:433-441` | `createPost`·`updatePost`·`previewLink`는 순서만 맡는다. 이름·인자·예외 종류·확인 순서는 유지한다. 저장 규칙과 주석은 새 빈으로 옮긴다 |
| `domain/linkpreview/LinkPreviewService.kt:33` | `get`에서 `@Transactional`을 뗀다 |
| `domain/linkpreview/LinkPreviewRepository.kt` | `upsert`에 `@Transactional` |
| `domain/comment/CommentPostProcessService.kt:43` | `processCommentJob`에서 `@Transactional`을 뗀다 |
| `domain/comment/CommentRepository.kt` | `updateLinkPreviewIfLinkUrl`에 `@Transactional` |
| `domain/feed/FeedItemProcessor.kt` | `prefetch(item)` 추가. 트랜잭션 없이 원장을 확인하고 `LinkPreviewService.get`을 부른다. `processFeedItem`은 그대로 둔다 |
| `domain/feed/FeedCrawlService.kt:99-103`, `tools/FeedCrawlRunner.kt:72` | 항목마다 같은 `runCatching` 안에서 `prefetch` 뒤 `processFeedItem`을 부른다 |

### Phase 3. 기존 테스트

| 위치 | 변경 내용 |
| --- | --- |
| `PostIdempotencyIntegrationTest.kt:111`, `:152` | 기대값을 바꾸는 것은 이 2개뿐이다(사용자 승인). 크롤링 1번을 2번으로 고치고 이름도 맞춘다. 첫 요청이 먼저 저장되도록 순서를 신호로 고정한다 |
| 같은 파일 | 두 크롤링이 동시에 끝나도 글이 1개이고 진 쪽이 409인 사례 추가 |
| `PostServiceTest.kt`, `FeedItemProcessorTest.kt` | 새 빈과 목을 끼우는 준비 코드만 고친다. 단언은 그대로다 |
| `PostService::class`를 `@Import`하는 통합 테스트 7개 | 새 빈을 목록에 더한다 |

### Phase 4. 문서

| 위치 | 변경 내용 |
| --- | --- |
| `docs/BE-ARCHITECTURE.md` §6·§7-14·§9·`*Processor` 표 | §6에 "외부 호출이 있는 서비스는 메서드마다 선언"을 더하고 `PostService` 예시를 바꾼다. §7-14의 "뒤 요청은 크롤링하지 않는다"를 고친다. §9에서 크롤링을 지우고 검색어 임베딩·알림 발송만 남긴다 |
| `docs/AI-ASYNC-PROCESSING.md` §6.4 | 풀린 두 항목(크롤링, 카테고리 합쳐짐)을 정리한다 |
| `docs/RSS-FEED-BOT.md` Stage B 순서도와 설명 | 미리 읽기 단계 추가 |
| `docs/plans/2026-11-04-idempotent-create.md` 구현 결과 블록 | `대체됨` 한 줄(겹친 등록의 크롤링 횟수만) |
| `README.md`, `CHANGELOG.md` `[Unreleased]` `Fixed` | 새 파일 한 줄, 항목 1개 |
| `docs/plans/2026-12-16-crawl-outside-transaction.md` (신규) | 이 계획 원문과 구현 결과 블록 |

옮긴 코드 때문에 틀어지는 `파일.kt:줄` 참조도 함께 맞춘다.

### Phase 5. PR·배포·운영 확인

1. 최신 `origin/main`에서 BE 워크트리를 만든다. 다른 세션이 쓰는 워크트리 2개는 건드리지 않는다.
2. 구현 뒤 plan-verifier로 대조하고 PR을 연다. 병합은 사용자가 승인한다.
3. 배포 워크플로가 그 커밋에서 success인지 확인한다.
4. 사용자 Chrome에서 공개 문서 주소로 미리보기를 확인하고 **비공개** 시험 글을 등록한다. 요약이 붙으면 카테고리를 직접 골라 링크를 다른 공개 문서로 바꾼다.
5. 읽기 전용 계정으로 새 주소·고른 카테고리·비공개·`COMPLETED`를, 로그에서 오류 없음을 확인한다.
6. 시험 글을 화면에서 지우고 워크트리와 로컬 브랜치를 정리한다.

운영에서 연결을 놓았는지는 직접 잴 수 없다. 그 증거는 통합 테스트다.

## 영향 범위

- **사용자가 느끼는 변화**: 평소 등록·수정 화면과 속도는 같다. 수정 중 AI가 넣은 카테고리가 내 선택에 섞이지 않는다. 겹친 등록 둘은 먼저 저장한 쪽이 이기므로, 나중에 누른 쪽이 성공하고 먼저 누른 쪽이 409를 받을 수 있다.
- **바꾸지 않는 것**: API 경로·응답 형식, DB 구조, 등록 한도, 1시간 중복 창, 크롤링 시간 제한, Gemini 호출 횟수, FE 코드.
- **배포 순서**: BE 하나뿐이고 운영 SQL이 없다. 되돌릴 때는 이전 버전으로 돌린다.

## 검증 방법

**완료 조건**: 다섯 경로 모두 크롤링하는 순간 빌려 간 DB 연결이 0개다. 새 테스트는 고치기 전 실패하고 고친 뒤 통과한다. 기존 단언은 승인받은 2개 말고 그대로다. 운영 시험 글이 등록·수정·삭제된다.

- `./gradlew integrationTest --tests '*PostCrawlTransactionIntegrationTest' --tests '*FeedItemTransactionIntegrationTest'`: 고치기 전과 뒤
- `./gradlew ktlintCheck test integrationTest shadowJar`: PR CI와 같은 묶음
- 일부러 깨 보기: 저장 때의 키 재확인, 1시간 창 재확인, advisory 잠금, 수정의 행 잠금, 주소 비교, 봇 미리 읽기를 하나씩 빼서 맞는 테스트가 실패하는지 확인
- PR의 `check`·`api-compat`·`serving-path` 통과, 배포 성공, Phase 5의 운영 확인

## 남은 것

이번에 고치지 않는다.

- 검색어 임베딩(Gemini)과 알림 발송(FCM)은 여전히 DB 연결을 쥔 채 기다린다. 댓글 알림은 바깥 트랜잭션이 없어져 쥐는 연결이 2개에서 1개로 준다.
- 글 등록 응답은 지금처럼 크롤링이 끝나야 나간다. 등록을 먼저 끝내고 크롤링을 뒤로 미루는 것은 화면이 바뀌는 별도 작업이다.
- `link_previews`의 오래된 행을 지우는 작업은 없다. 봇이 한 번 돌 때마다 최대 5행이 더해진다(주기 4일).
