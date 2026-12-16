# AI 분석이 그 사이의 사용자 수정을 덮지 않게 한다

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(.claude/CLAUDE.md "계획과 PR 본문"). 아래는 승인된 계획 원문 -->

## 구현 결과

> #243 · 2026-12-16 대조(Phase 1~3) · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 결과: 고치기 전 코드에서 새 통합 테스트 15개 중 14개가 실패했다(통과한 1개는 겹친 변경이 없는 정상 저장). 계획이 재지 않았던 7번(카테고리를 직접 고름)도 AI가 고른 것이 더해지는 것으로 재현됐다. 시작 전 링크 변경과 행 잠금 사례 2개는 구현을 일부러 깨서 실패를 확인했다. 고친 뒤 17개가 모두 통과했다
- 결과: `@DynamicUpdate`·잠금·주소 비교(시작 때, 저장 때)·제목 비교·카테고리 비교를 하나씩 빼면 맞는 테스트가 실패했다. `@DynamicUpdate`를 빼면 반대 방향(재현 4) 사례만 실패한다. 나머지는 다시 읽고 저장하는 쪽이 막는다
- 계획에 없던 발견: 고치기 전에는 요약을 저장한 트랜잭션 안에서 임베딩까지 만들어, 그동안 같은 글의 사용자 저장이 기다렸다. 트랜잭션을 나누면서 함께 없어졌다
- 계획에 없던 변경(필수): 이벤트의 `url`이 null이면 JSON에서 뺀다. 그대로 두면 `url` 없는 이벤트의 JSON 모양이 바뀌어 기존 테스트의 단언이 깨진다
- 계획에 없던 변경(보강): 정상 저장, 직접 쓴 짧은 제목, 링크가 바뀐 뒤 분석 실패, 이벤트 JSON 모양 사례를 더했다. 빈을 직접 나열하는 통합 테스트 하나에 새 빈을 더하고, `AiAnalysisJobHandler`의 주석을 지금 동작에 맞췄다
- 계획에 없던 변경(보강): 문서 동기화(BE-ARCHITECTURE 접미사 표와 검토 날짜, AI-ASYNC-PROCESSING 교훈과 절 번호)
- 대조 뒤 보완함: 로컬 복구 도구 설명의 틀린 도구 이름, 트랜잭션 안에서 외부를 부르는 곳의 빠진 목록(검색어 임베딩, 알림 발송), `processAiJob`의 옛 동작을 가리키던 주석 2곳, 이 PR로 밀린 OG-THUMBNAIL 줄 번호를 고쳤다
- 참고: 되돌렸을 때 옛 코드가 `url`을 무시하는지는 고치기 전 코드와 Spring 설정 매퍼로 한 번 확인했고, 저장소에 테스트로 남기지 않았다
- 운영 확인(2026-12-16, Phase 4): 배포가 성공한 뒤 PostgreSQL 문서 주소로 비공개 시험 글 하나를 등록했다. 맡긴 지 약 7초 만에 분석이 끝났고, 읽기 전용 조회로 `ai_status=COMPLETED`·`is_private=true`·요약·태그 6개·카테고리 2개·임베딩이 저장된 것을 봤다. 화면에도 요약이 나왔고 그 시간대 ERROR 로그는 0건이었다. 시험 글은 지웠다. 분석하는 사이에 글을 고치는 경우는 운영에서 해 보지 않았고 통합 테스트로만 확인했다

<!-- plan-result:end -->

> 글 AI 분석이 끝나 저장할 때, 분석하는 동안 사용자가 바꾼 비공개 설정·제목·카테고리·링크를 옛값으로 되돌리던 버그를 고친다. Gemini를 기다리는 동안에는 DB를 놓고, 저장 직전에 최신 글을 잠그고 다시 읽어 판단한다. BE PR 1개, FE·DB·API 변경 없음.

## Context

### 계기

2026-12-16 백엔드 코드 점수 매기기에서 발견했다. 사용자가 이 버그를 고치는 계획을 요청했고, 고칠 범위로 "다시 읽고 저장"(B안)을 골랐다.

### 용어

- **트랜잭션**: DB 작업 여러 개를 하나로 묶는 단위. 열려 있는 동안 DB 연결을 하나 차지한다.
- **행 잠금(`SELECT … FOR UPDATE`)**: 글 한 줄을 읽으면서 내 트랜잭션이 끝날 때까지 남이 고치거나 지우지 못하게 하는 것. 읽기는 막지 않는다.
- **`@DynamicUpdate`**: 저장할 때 바뀐 칸만 쓰게 하는 Hibernate 설정. 없으면 모든 칸을 쓴다.

### 재현 결과

BE `origin/main` `9cb49d8`(#241)의 임시 사본에서, 실제 Postgres 컨테이너로 쟀다. "한 줄 수정"은 `TablePost`에 `@DynamicUpdate`만 붙인 상태다.

| # | 분석 중에 커밋된 일 | 지금 | 한 줄 수정 |
| --- | --- | --- | --- |
| 1 | 비공개로 바꿈 | 다시 공개됨 | 막힘 |
| 2 | 정상 제목을 고침 | 옛 제목으로 돌아감 | 막힘 |
| 3 | 조회수가 오름 | 사라짐 | 막힘 |
| 4 | (반대 방향) 글을 읽어 둔 수정 요청이, 그 뒤 끝난 AI 결과를 덮음 | 요약이 사라짐 | 막힘 |
| 5 | 빈약한 제목(주소 그대로 등)을 직접 고침 | AI 제목으로 덮임 | 덮임 |
| 6 | 링크를 본문 없는 새 주소로 바꿈 | 링크가 옛 주소로 돌아감 | 새 링크에 옛 링크의 요약이 붙음 |
| 7 | 카테고리를 직접 고름 | 재지 않음 | AI가 고른 것이 더해짐 |

운영에서 실제로 일어났는지는 확인하지 않았다.

### 근본 원인

`PostAIService.processAiJob`(`domain/post/PostAIService.kt:35-139`)이 트랜잭션 하나 안에서 글을 읽고, Gemini 응답을 기다리고, 처음 읽은 글을 통째로 저장한다. `TablePost`에는 바뀐 칸만 쓰는 설정이 없다. 제목·카테고리를 채울지도 분석 전에 읽은 값으로 정한다.

### 지금과 고친 뒤

```mermaid
sequenceDiagram
    participant U as 사용자
    participant JOB as AI 작업
    participant DB as posts
    participant G as Gemini
    Note over U,G: 지금 (트랜잭션 하나)
    JOB->>DB: 글 읽기 (공개)
    JOB->>G: 분석 요청
    U->>DB: 비공개로 바꿈
    G-->>JOB: 요약
    JOB->>DB: 옛 사본 전체 저장 (다시 공개됨)
    Note over U,G: 고친 뒤 (짧은 트랜잭션 여러 개)
    JOB->>DB: 글 읽기, 바로 놓음
    JOB->>G: 분석 요청 (DB 연결 없음)
    U->>DB: 비공개로 바꿈
    G-->>JOB: 요약
    JOB->>DB: 최신 글을 잠그고 다시 읽기
    Note over JOB: 링크가 바뀌었거나 글이 없으면 버림
    JOB->>DB: 바뀐 칸만 저장
```

### 사전 조사

- PostgreSQL은 트랜잭션을 오래 열어 두지 말라고 한다. _"애플리케이션이 트랜잭션을 오래 열어 두는 것은(예: 사용자 입력을 기다리는 동안) 좋지 않다"_ (번역, [Explicit Locking](https://www.postgresql.org/docs/17/explicit-locking.html), PostgreSQL 17).
- 잠그고 읽으면 최신 값을 받는다. _"`SELECT FOR UPDATE`(...)의 경우, 잠기고 클라이언트에 돌려주는 것은 그 행의 갱신된 버전이다"_ (번역, [Transaction Isolation](https://www.postgresql.org/docs/17/transaction-iso.html), PostgreSQL 17).
- `@DynamicUpdate`는 _"실제로 갱신되는 컬럼만 포함"_ 하는 UPDATE를 만든다(번역, [DynamicUpdate](https://docs.jboss.org/hibernate/orm/6.6/javadocs/org/hibernate/annotations/DynamicUpdate.html), Hibernate 6.6).
- 저장소 선례:
  - `TableBookmarkFolder`·`TableMember`가 `@DynamicUpdate`를 쓴다.
  - 댓글 후처리는 링크가 그대로일 때만 쓰는 조건부 UPDATE로 고쳤다(#233, `docs/plans/2026-11-29-comment-link-preview-pending.md`).
  - 항목별 짧은 트랜잭션을 별도 빈으로 빼는 방식은 `FeedItemProcessor`다.
  - JPA 행 잠금(`@Lock`)은 이 저장소에 선례가 없다. 이번에 처음 들인다.

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 고칠 범위 | 최신 글을 다시 읽고 저장한다(사용자 결정 2026-12-16) | 기각 A(한 줄 수정): 재현 5~7이 남는다 |
| `@DynamicUpdate`도 함께 | 붙인다(위 결정에 포함) | 재현 4는 사용자 수정 쪽이 전체를 저장해 생긴다. AI 작업만 고쳐서는 안 막힌다 |
| 저장 방식 | **제 판단**: 행을 잠그고 다시 읽어 엔티티로 저장 | 기각: 댓글처럼 조건부 UPDATE 한 문장. 제목·설명·카테고리를 채우는 조건이 제각각이라 SQL 여러 개로 갈라지고, 카테고리는 다른 테이블이다. 기각: `@Version`. 컬럼과 운영 SQL이 필요하고, 조회수 증가 같은 저장과도 충돌 처리를 새로 정해야 한다 |
| 링크가 바뀐 경우 | **제 판단**: 옛 링크의 결과(요약·태그·제목·설명·카테고리·상태·임베딩)를 모두 버린다 | 링크를 바꾸는 수정이 상태를 새로 정하고, 본문이 있으면 새 분석을 맡긴다(`PostService.kt:329-386`) |
| 어느 링크를 분석했는지 | **제 판단**: 맡기는 이벤트에 `url`을 싣고, 시작할 때와 저장할 때 모두 비교한다 | 시작할 때 DB에서만 읽으면, 맡긴 뒤 시작 전에 링크가 바뀐 경우 옛 본문의 요약이 새 링크에 붙는다 |
| 제목 | **제 판단**: 분석 전 제목이 빈약했고, 지금도 그 제목 그대로일 때만 AI 제목을 쓴다 | 사용자가 새로 쓴 짧은 제목도 빈약하다고 판정될 수 있다(`WeakTitleDetector`는 3자 미만을 빈약하게 본다) |
| 카테고리 | **제 판단**: 저장할 때도 비어 있을 때만 AI 것을 넣는다 | 지금 규칙("비어 있으면 채운다")을 최신 값으로 다시 확인하는 것이다 |
| 실패 기록 | **제 판단**: `FAILED`도 새 트랜잭션에서, 링크가 같을 때만 쓴다 | 지금은 저장 오류로 망가진 트랜잭션 안에서 다시 저장하려 한다 |
| 운영 확인 | 시험 글 1개를 등록해 보고 지운다(사용자 결정 2026-12-16) | 기각: 다음 새 글 기다리기 |

### 깨질 수 있는 것

| 위험 | 대응 |
| --- | --- |
| 배포 중 옛 이벤트에는 `url`이 없다 | 기본값 `null`을 두고, 없으면 시작할 때 읽은 주소를 쓴다. 되돌릴 때 옛 코드가 새 칸을 무시하는지는 구현 중 실제 매퍼로 확인한다 |
| 잠금 때문에 사용자 저장이 기다린다 | 잠근 트랜잭션 안에서는 Gemini를 부르지 않는다. 기다림은 저장 한 번 길이다 |
| 분석 중 글이 지워진다 | 다시 읽을 때 없으면 기록만 남기고 끝낸다. 예외 없이 끝나 Lambda 재시도도 없다 |
| 트랜잭션 밖에서 지연 로딩이 실패한다 | 엔티티를 밖으로 내보내지 않는다. 필요한 값(주소·제목·설명·카테고리 유무)과 임베딩용 글만 돌려준다 |
| 로컬 복구 도구 2개가 같은 함수를 부른다 | `processAiJob`의 이름·인자를 그대로 둔다. 도구는 `url` 없이 불러 지금처럼 동작한다 |

## 세부 계획

BE `fix(post)` PR 1개. 경로는 BE `src/main/kotlin/com/example/linksphere/` 기준이다.

### Phase 1. 실패하는 테스트

| 위치 | 변경 내용 |
| --- | --- |
| `src/test/…/domain/post/PostAiJobConcurrencyIntegrationTest.kt` (신규) | 구성은 `CommentPostProcessConcurrencyIntegrationTest`를 본뜬다. 재현 1~7, 링크가 본문 있는 새 주소로 바뀐 경우, 맡긴 뒤 시작 전에 링크가 바뀐 경우, 분석 중 삭제, 임베딩 중 링크 변경, 분석 실패 때 비공개 설정이 남는지를 넣는다. Gemini를 부르는 순간 트랜잭션이 닫혀 있는지와, 잠금 읽기가 실제로 행을 잠그는지(`FOR UPDATE NOWAIT` 실패)도 본다 |

고치기 전에 돌려 실패 출력을 남긴다. 새로 만드는 함수에 기대는 사례는 구현을 일부러 깨서 실패를 확인한다.

### Phase 2. 구현

| 위치 | 변경 내용 |
| --- | --- |
| `domain/post/TablePost.kt:16-18` | `@DynamicUpdate`와 이유 주석. `embedding`·`ogImageThumbnail`의 `updatable=false`는 그대로 두고, "전체를 save하는 경로" 설명만 지금 동작에 맞춘다 |
| `domain/post/PostRepository.kt` | `findByIdForUpdate(id): TablePost?` 추가(`@Lock(PESSIMISTIC_WRITE)` + `@Query`) |
| `domain/post/PostDTO.kt:94-101` | `PostCreatedEvent`에 `url: String? = null` 추가 |
| `domain/post/PostService.kt:153-163`, `:374-384` | 이벤트에 저장된 글 주소를 싣는다 |
| `domain/post/PostAiResultProcessor.kt` (신규) | 짧은 트랜잭션 네 개: 분석 전 값 읽기(읽기 전용), 결과 저장, 실패 기록, 임베딩 저장. 쓰는 셋은 `findByIdForUpdate`로 읽고 주소가 다르면 아무것도 쓰지 않는다. 결과 저장은 임베딩용 글(`PostEmbeddingText.document`)을 돌려준다 |
| `domain/post/PostAIService.kt:35-139` | `processAiJob`에서 `@Transactional`을 떼고 "읽기 → Gemini → 저장 → 임베딩" 순서만 맡긴다. 안 쓰게 된 삭제 예외 처리와 사실과 다른 "이미 커밋된" 주석을 정리한다. 제목·설명·요약·태그를 채우는 규칙과 로그 문구는 유지한다. `saveEmbedding`은 로컬 도구가 쓰므로 그대로 둔다 |
| `src/test/…/domain/post/PostAIServiceTest.kt` | 새 빈을 목 저장소로 만들어 끼우고 준비 코드만 고친다. 기존 단언은 바꾸지 않는다 |
| `src/test/…/domain/post/PostServiceTest.kt` | 등록·재수집 이벤트에 주소가 실리는지 확인하는 단언 추가 |

`AiAnalysisJobHandler`의 삭제 예외 처리와 그 테스트는 안전망으로 남긴다.

### Phase 3. 문서

| 위치 | 변경 내용 |
| --- | --- |
| `docs/AI-ASYNC-PROCESSING.md` §2·§4 | §2의 흐름도·저장 설명을 새 순서로 고친다. §4에는 "2026-12-16부터 삭제도 다시 읽기에서 걸러진다"는 절을 덧붙인다 |
| `docs/AI-ASYNC-PROCESSING.md` (새 시행착오 절) | 증상, 원인, 재현 표, 고친 방식 |
| `docs/BE-ARCHITECTURE.md` §6·§7 | "외부 호출을 기다리는 동안 트랜잭션을 열어 두지 않는다"와 정석 파일. 아직 어긋나는 글 등록·수정·미리보기·댓글 후처리의 크롤링은 §9에 적는다 |
| `README.md:92` 부근 | 새 파일 한 줄 |
| `CHANGELOG.md` `[Unreleased]` `Fixed` | `post` 항목 1개 |
| `docs/plans/2026-12-16-ai-job-overwrite.md` (신규) | 이 계획 원문과 구현 결과 블록 |

### Phase 4. PR·배포·운영 확인

1. `origin/main`에서 BE 워크트리를 만들고 `./scripts/worktree-bootstrap.sh`를 돌린다.
2. 구현 뒤 plan-verifier로 대조하고 PR을 연다. 병합은 사용자가 승인한다.
3. 배포 워크플로가 그 커밋에서 success인지 확인한다.
4. 사용자 Chrome에서 본문이 있는 공개 문서 주소로 **비공개** 시험 글을 하나 등록한다. 화면에서 요약이 붙는지, 읽기 전용 계정으로 `ai_status=COMPLETED`·`is_private=true`·임베딩 있음을, 로그에서 오류 없음을 확인한다.
5. 시험 글을 화면에서 지운다. 워크트리와 로컬 브랜치를 정리한다.

## 영향 범위

- **사용자가 느끼는 변화**: 분석 중에 바꾼 값이 남는다. 링크를 바꾸면 옛 링크의 요약이 붙지 않는다.
- **바꾸지 않는 것**: API 응답·경로, DB 구조, Gemini 프롬프트와 호출 횟수(링크가 이미 바뀐 작업은 호출을 건너뛴다), FE 코드.
- **배포 순서**: BE 하나뿐이고 운영 SQL이 없다. 되돌릴 때는 이전 버전으로 돌리면 된다.
- `TablePost`를 저장하는 다른 경로(글 수정, 공개 설정, 로컬 도구)도 바뀐 칸만 쓰게 된다.

## 검증 방법

**완료 조건**: 새 통합 테스트가 고치기 전에는 실패하고 고친 뒤 모두 통과한다. 기존 테스트의 단언은 그대로다. 운영 시험 글에 요약이 붙고 비공개가 유지된다.

- `./gradlew integrationTest --tests '*PostAiJobConcurrencyIntegrationTest'`: 고치기 전 실패, 고친 뒤 통과
- `./gradlew ktlintCheck test integrationTest shadowJar`: PR CI와 같은 묶음
- 일부러 깨 보기: `@DynamicUpdate`, 잠금, 주소 비교, 제목 비교, 카테고리 비교를 하나씩 빼서 맞는 테스트가 실패하는지 확인
- PR의 `check`·`api-compat` 통과, 배포 성공, Phase 4의 운영 확인

## 남은 것

이번에 고치지 않는다.

- 글 등록·수정·미리보기와 댓글 후처리는 여전히 크롤링하는 동안 DB 연결을 잡고 있다.
- 수정 요청이 크롤링하는 사이 AI 작업이 카테고리를 넣으면, 사용자가 고른 것과 합쳐질 수 있다. 둘이 같은 카테고리면 수정이 409로 실패할 수 있다(코드로 추론, 재현 안 함).
- 로컬 복구 도구는 글을 트랜잭션 밖에서 읽어 두었다가 저장하므로, 도는 동안 바뀐 값을 덮을 수 있다(코드로 추론, 재현 안 함).
- 글 수정 API에서 `isPrivate`를 빼고 보내면 공개로 바뀐다. 지금 화면은 값을 채워 보낸다.
