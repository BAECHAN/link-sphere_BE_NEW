# 유튜브에서 받은 제목과 썸네일을 4일마다 새로 확인하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #356 · 2026-12-26 대조 · 이탈 2 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". 대조한 것은 Phase 1(백엔드)이고, Phase 2(infra #74)와 Phase 3(FE #893)은 2026-12-26에 운영 적용과 병합을 확인함

- 이탈(사용자 승인): 영상 id를 뽑는 함수를 `YoutubeVideoClient`에서 공개하는 대신 새 `YoutubeVideoUrl`로 옮기고 이름을 `findVideoId`로 바꿈. 클라이언트를 주입하면 통합 테스트 11개의 설정을 바꿔야 했다
- 이탈(사용자 승인): 댓글 카드를 맞추고 비우는 코드를 `CommentService` 대신 새 `CommentVideoRefreshService`에 둠
- 계획에 없던 변경(승인됨): 받은 제목 기록이 없는 글(72건)의 영상이 사라지면 제목도 안내 문구로 바꿈. 직접 쓴 제목일 수도 있음을 알고 정했다
- 계획에 없던 변경(필수): 확인한 지 오래된 글부터 처리함. 90초 마감에 걸려도 늘 같은 글이 밀리지 않게 한다
- 계획에 없던 변경(필수): 글 하나의 저장이 실패해도 나머지를 계속하고 로그에 남김
- 계획에 없던 변경(보강): 정리 잡과 AI 제목 테스트를 더하고, 주소 테스트를 새 파일로 옮김
- 계획에 없던 변경(보강): 문서 동기화 — `docs/AI-ASYNC-PROCESSING.md`, `docs/DATA-PROTECTION.md`, `docs/PAGINATION.md`, 코드 주석
- 배포 뒤 확인(2026-12-26): V21이 유튜브 영상 글 107건의 `video_title`을 채웠고 그중 3건은 글 제목과 달랐다. 운영 룰의 대상은 4개다
- 첫 실행(2026-12-30 07:00 KST, 다음 날 확인): 영상 글 180건의 `video_checked_at`이 모두 채워짐, 저장 실패 0건, 오류 로그 0건. 실행 시점에 하루
  지난 `link_previews`와 유튜브 그림의 사본은 0건. 사라진 영상의 글 2건은 제목이 안내 문구로 바뀌고 카테고리와 북마크는 남음. 화면의 카드도 확인함
- 제목이 달라 그대로 둔 글은 11건(공개 10, 비공개 1)이다. 직접 쓴 제목 3건도 여기에 들어 있는지는 건수로만 맞춰 봤다(배포 전에 글 id를 적어 두지
  않았다)
- 첫 실행 뒤 보완(사용자 승인, #367): 그 가운데 유튜브의 옛 제목으로 보이는 공개 글 7건을 `V40`으로 지금 제목에 맞춤

<!-- plan-result:end -->

> 유튜브 글과 댓글의 제목·썸네일을 예약 작업이 4일마다 유튜브 API로 다시 확인한다. 영상이 살아 있으면 새 제목으로 맞추고, 사라졌으면 받은 정보를 지우고 글은 남긴다. 직접 쓴 제목은 건드리지 않는다.

## Context

유튜브 API로 받은 데이터는 30일 안에 새로 받거나 지워야 한다([개발자 정책 III.E.4](https://developers.google.com/youtube/terms/developer-policies)). 지금 코드는 둘 다 하지 않는다. 봇 3명 계획(`docs/plans/2026-12-23-interest-bots.md`)에서 바로 다음 일로 남겨 둔 것이다.

운영 DB 조회(2026-12-26, 읽기 전용 계정):

| 남아 있는 곳 | 건수 | 30일 지난 것 |
| --- | --- | --- |
| `posts`의 유튜브 글 | 182건(영상 179건, 영상이 아닌 주소 3건) | 157건 |
| `comments`의 유튜브 링크 카드 | 16건 | 12건 |
| `link_previews`의 유튜브 미리보기 | 113건(전체 185건) | 있음(가장 오래된 것 10-03) |
| 유튜브 썸네일의 축소 사본 | 14건 이상 | 해당 |

- 공개 글의 영상 155개를 유튜브 공개 조회 주소로 확인했다. 149개는 정상, 1개는 403, 5개는 401이었다. 401은 비공개이거나 외부 재생만 막은 영상이라 사라졌는지 구분되지 않는다. 비공개 글의 영상은 확인하지 않았다.
- 글 제목이 유튜브 제목인지 직접 쓴 것인지 기록이 없다. 미리보기 기록과 비교할 수 있는 108건 중 3건이 달랐다.
- `link_previews`는 10분만 쓰는 값인데(`LinkPreviewService.FRESH_FOR`) 지우는 코드가 없다.

```mermaid
flowchart TD
  EB["EventBridge · 4일마다 07:00 KST"] --> J["youtube-refresh 잡 (신규)"]
  J --> C["유튜브 글·댓글의 영상 id 모으기"]
  C --> A["videos.list · 50개씩 약 4회"]
  A -->|"요청 실패"| F["아무것도 바꾸지 않고 예외<br/>기존 Lambda 오류 알람"]
  A -->|"응답 받음"| G{"절반 넘게 빠졌나"}
  G -->|"예"| F
  G -->|"아니요"| V{"영상이 응답에 있나"}
  V -->|"있음"| N{"제목이 유튜브 제목 그대로인가"}
  N -->|"예"| U["새 제목으로 맞춤"]
  N -->|"아니요, 직접 씀"| K["글 제목은 그대로<br/>확인 시각만 기록"]
  V -->|"없음"| D["제목은 '볼 수 없는 영상이에요'<br/>썸네일·요약·태그·설명·임베딩 삭제<br/>링크·메모·댓글·북마크·카테고리는 유지"]
```

## 대화와 달라진 점

- 사라진 영상의 카테고리: 앞에서는 AI 요약도 함께 지운다고만 했다. AI가 쓴 태그와 설명도 지우고, 카테고리는 직접 고른 것과 구분되지 않아 남긴다. 답(질문 12-26 "달라진 점"): 카테고리는 남기기.

## 판단이 필요했던 항목

### 사용자가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 사라진 영상의 글 | 글은 남기고 제목·썸네일을 지움 | 글째 지우면 메모와 댓글까지 사라지고 되돌릴 수 없음 |
| 유튜브 글의 AI 요약·태그·카테고리 | 계속 만듦. 영상이 사라지면 요약도 지움 | [정책 III.E.4.h](https://developers.google.com/youtube/terms/developer-policies)의 "파생 데이터 금지"와 [가이드](https://developers.google.com/youtube/terms/developer-policies-guide)의 "분류 추정 금지"에 걸릴 수 있음. AI 요약을 직접 다룬 문장은 찾지 못함. 문제가 되면 API 키가 막힐 수 있음을 알고 정함 |
| 사라진 영상의 카테고리 | 남김 | 지우면 직접 고른 것까지 사라질 수 있음 |
| "새로운 기능" 화면 | 올리지 않음 | 새로 쓸 수 있는 기능이 아님 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 직접 쓴 제목 구분 | `posts.video_title`(마지막으로 받은 유튜브 제목)을 두고, 글 제목이 이 값과 같을 때만 바꿈 | "직접 썼는지" 표시를 두면 글을 고치는 모든 경로가 표시를 챙겨야 함. 값 비교는 수정 화면과 API가 그대로여도 맞음 |
| 이미 있는 글 | 마이그레이션이 미리보기 기록의 제목으로 `video_title`을 채움. 기록이 없는 글은 첫 실행 때 지금 유튜브 제목과 다르면 직접 쓴 것으로 봄 | 모두 유튜브 제목으로 보면 직접 쓴 제목을 덮음 |
| 사라졌다고 보는 기준 | 요청이 성공했는데 그 영상이 응답에 없을 때만. 10개 이상을 물어 절반 넘게 빠지면 아무것도 바꾸지 않고 예외 | 요약 삭제는 되돌릴 수 없음. `OrphanImageGCService.purgeOrphans`의 "참조 0건이면 지우지 않음"을 본뜸 |
| 다시 공개된 영상 | 안내 문구를 `video_title`에도 넣어, 영상이 돌아오면 제목과 썸네일이 저절로 돌아옴 | 요약은 저절로 만들지 않음. 관리자 화면의 "다시 분석"을 씀 |
| 살아 있는 영상의 요약과 썸네일 주소 | 그대로 둠. 썸네일 주소는 비어 있을 때만 채움 | 주소가 유튜브 서버를 가리켜 그림은 늘 최신임. 주소를 바꾸면 큰 그림이 작은 그림으로 바뀌는 글이 생김 |
| 썸네일 축소 사본 | 유튜브 그림은 사본을 만들지 않고 있던 것도 지움 | 가이드가 썸네일을 바꾸지 말라고 하고, 사본은 원본이 바뀌어도 옛 그림임. 카드는 원본을 그림(지금도 유튜브 글 대부분이 원본) |
| 여러 영상을 받는 함수 | `YoutubeVideoClient.findSnippets(ids)` 추가 | 기존 `fetchSnippet`은 한 개씩만 받고, 실패와 "없는 영상"이 모두 null이라 구분되지 않음. 같은 파일의 `get`과 `parseSnippet`을 다시 씀 |
| 예약 작업의 자리 | 새 잡 `youtube-refresh`와 새 패키지 `domain/linkrefresh` | 글과 댓글을 함께 다뤄 어느 한쪽에 두기 어려움. 기존 잡에 붙이면 한쪽 실패가 다른 쪽을 막음 |
| 미리보기 임시 저장 | 하루 지난 행을 `account-purge` 잡이 지움. 유튜브만이 아니라 모두 | 이미 만료 행을 지우는 잡이고(`AccountPurgeJobHandler`), 10분이 지난 값은 아무도 읽지 않음 |

위험 관리:

- **되돌릴 수 없는 삭제**: 사라진 영상의 요약과 설명은 지우면 돌아오지 않는다. 병합 전에 대상이 될 만한 공개 글 6건의 제목을 보여 드려 직접 쓴 것이 있는지 확인받는다.
- **API가 오래 막히는 경우**: 30일이면 약 7번 다시 시도한다. 그동안 계속 실패하면 자동으로 지우지 않고 기존 `link-sphere-api-errors` 알람으로 알린다.
- **겹친 수정**: 글마다 잠그고 다시 읽어(`findByIdForUpdate`) 링크가 그대로일 때만 쓴다. 댓글은 링크 칸만, 링크가 그대로일 때만 쓴다(`updateLinkPreviewIfLinkUrl`).

## 세부 계획

### Phase 1: 백엔드 (PR 1개)

#### DB (사용자가 `production-db`에서 승인)

| 위치 | 변경 내용 |
| --- | --- |
| `src/main/resources/db/migration/V21__add_post_video_title.sql` (신규) | `posts`에 `video_title text`, `video_checked_at timestamptz`(둘 다 null 허용)와 설명. 유튜브 글 중 `link_previews`에 같은 주소가 있으면 그 제목으로 `video_title`을 채움. `SET LOCAL lock_timeout = '5s'` |

#### 코드 (`src/main/kotlin/com/example/linksphere/`)

| 위치 | 변경 내용 |
| --- | --- |
| `infra/youtube/YoutubeVideoClient.kt` | `findSnippets(videoIds)`: 50개씩 `videos.list`를 불러 id별 제목·썸네일을 돌려줌. 키는 헤더로 보내고, 실패하면 예외. `extractVideoId`를 다른 패키지에서 쓸 수 있게 함 |
| `domain/linkrefresh/YoutubeRefreshJobHandler.kt`, `YoutubeRefreshService.kt` (신규) | 글과 댓글의 영상 id를 모아 한 번에 묻고, 절반 넘게 빠졌으면 멈춤. 결과를 글과 댓글에 넘기고 건수와 "제목이 달라 그대로 둔 글"의 id를 로그로 남김. 90초 마감(`BatchJobLimits`) |
| `domain/post/PostVideoRefreshService.kt` (신규) | 유튜브 글 목록과, 글 하나를 새로 맞추거나 비우는 트랜잭션. 비울 때 `ai_status`는 `NONE`, 이유는 `PAGE_NOT_FOUND`, 태그는 사이트 이름만 남김 |
| `domain/post/TablePost.kt`, `PostRepository.kt` | `videoTitle`, `videoCheckedAt`과 조회 |
| `domain/post/PostWriteProcessor.kt` | 등록과 링크 수정 때 유튜브면 받은 제목을 `videoTitle`에 저장하고, 다른 사이트면 비움. 제목만 다시 가져온 수정도 저장 |
| `domain/post/PostAIResultProcessor.kt` | 빈약한 제목을 AI 제목으로 바꾼 유튜브 글은 `videoTitle`도 맞춤. 직접 쓴 제목으로 오인하지 않게 함 |
| `domain/post/OGThumbnailService.kt` | 유튜브 그림은 사본을 만들지 않음. 이미 있는 사본을 지우는 함수 추가 |
| `domain/comment/CommentRepository.kt`, `CommentService.kt` | 유튜브 링크 댓글 조회. 살아 있으면 제목을 맞추고, 사라졌으면 카드 제목을 안내 문구로 바꾸고 설명과 그림을 비움 |
| `domain/linkpreview/LinkPreviewService.kt`, `LinkPreviewRepository.kt`, `domain/auth/AccountPurgeJobHandler.kt` | `purgeExpired`: 하루 지난 미리보기 삭제 |

영상이 아닌 유튜브 주소 3건(재생목록, 채널, 게시물)은 `videos.list`로 확인할 수 없어 다루지 않는다.

#### 테스트

| 위치 | 변경 내용 |
| --- | --- |
| `YoutubeVideoClientHttpTest.kt` | 50개 경계, 응답에 없는 영상, 실패하면 예외, 오류에 키가 없음 |
| `YoutubeRefreshServiceTest.kt` (신규) | 요청 실패와 절반 초과 때 아무것도 바꾸지 않음 |
| `PostVideoRefreshIntegrationTest.kt` (신규) | 새 제목 반영, 직접 쓴 제목 유지, 사라진 영상(메모·댓글·북마크·카테고리 유지), 다시 공개, 그 사이 링크가 바뀐 글은 건너뜀 |
| `PostServiceTest.kt`, `OGThumbnailServiceTest.kt`, `LinkPreviewServiceTest.kt`, 댓글 테스트 | 등록·수정 때 `videoTitle`, 유튜브 사본 안 만듦, 하루 경계 삭제, 댓글 카드 |
| 마이그레이션 통합 테스트(신규), `JobWiringTest.kt` | V21이 미리보기 제목을 채우는지, 잡 이름 추가 |

#### 문서

| 위치 | 변경 내용 |
| --- | --- |
| `docs/YOUTUBE-DATA.md` (신규) | 규정, 저장하는 곳, 새로 확인하는 방법, AI 요약을 계속 만들기로 한 결정과 위험, 아직 지키지 못한 조항 |
| `docs/BE-ARCHITECTURE.md` §1, `docs/OG-THUMBNAIL.md`, `docs/RSS-FEED-BOT.md`, `docs/DEPLOY.md`, `README.md` | 잡 표, 유튜브 사본 제외, 30일 문장, 예약 대상 목록, 파일 목록 |
| `CHANGELOG.md` | `Added`, `Changed`, `Migration` |
| `docs/plans/2026-12-26-youtube-data-refresh.md` (신규) | 이 계획의 사본과 결과 블록 |
| `docs/plans/2026-12-23-interest-bots.md` | 결과 블록에만 배포와 첫 실행 확인 결과를 더함 |

### Phase 2: 인프라 (PR 1개, 백엔드 배포 뒤)

| 위치 | 변경 내용 |
| --- | --- |
| `lib/baseline-stack.ts:146` | 4일마다 도는 `FeedCrawlRule`의 대상에 `youtube-refresh` 추가(3개 → 4개) |

순서가 바뀌면 서버가 모르는 잡 이름을 받아 오류가 난다.

### Phase 3: 프론트엔드 문서 (PR 1개, 인프라 배포 뒤)

| 위치 | 변경 내용 |
| --- | --- |
| `docs/SYSTEM-ARCHITECTURE.md` | 도메인 표에 유튜브 정보를 4일마다 확인하는 작업을 더함 |

## 영향 범위

- **화면**: 유튜브에서 제목이 바뀌면 글 제목도 최대 4일 안에 바뀐다. 사라진 영상의 카드는 제목이 "볼 수 없는 영상이에요"이고 그림과 요약이 없다. 설명 자리에는 이미 있는 문구 "이 링크의 정보를 가져오지 못했어요."가 보인다. FE 코드는 고치지 않는다.
- **검색**: 사라진 영상의 글은 옛 제목이나 내용으로 찾을 수 없다.
- **API 계약**: 바뀌지 않는다. 새 열은 응답에 싣지 않는다.
- **한도**: 실행 한 번에 유튜브 한도 약 4를 쓴다([하루 10,000](https://developers.google.com/youtube/v3/determine_quota_cost)).
- **되돌리기**: 인프라의 예약 대상을 빼면 멈춘다. 이미 지운 요약과 설명은 돌아오지 않는다.
- **바꾸면 안 되는 것**: 직접 쓴 제목, 메모, 댓글, 북마크, 카테고리, 유튜브가 아닌 글, 봇의 실행 일정.

## 검증 방법

완료 조건: 운영에서 한 번 실행된 뒤 유튜브 영상 글의 `video_checked_at`이 모두 채워져 있고, 하루 지난 `link_previews`가 0건이며, 직접 쓴 제목으로 확인된 3건이 그대로다.

1. 새 테스트가 구현을 일부러 깼을 때 실패하는지 확인하고, 백엔드의 병합 검사와 같은 묶음을 로컬에서 통과시킨다.
2. PR 전에 새 컨텍스트의 `plan-verifier`로 계획과 변경을 대조한다.
3. 병합 전에 사라졌을 수 있는 공개 글 6건의 제목을 보여 드린다. 직접 쓴 제목이 있으면 지우지 않을 방법을 먼저 여쭙는다.
4. 배포 뒤 읽기 전용 계정으로 새 열과 채워진 `video_title` 수를 확인한다. 인프라는 서울 시험 단계를 거친 뒤 운영의 예약 대상 4개를 확인한다.
5. 첫 실행(12-30 07:00 KST, 그 전에 인프라까지 배포되지 않으면 01-02 07:00) 뒤 로그의 건수와 DB를 맞춰 보고, 운영 화면에서 사라진 영상의 카드와 정상 카드를 확인한다. 제목이 달라 그대로 둔 글은 목록으로 보고한다.

## 남은 것

- 아직 지키지 못한 조항: 유튜브 약관 링크와 출처 표시(III.A, III.F), 개인정보처리방침의 유튜브 API 안내, 유튜브 페이지를 직접 읽는 예비 경로(III.E.6). 이번에는 `docs/YOUTUBE-DATA.md`에 적어 두기만 한다.
- DB 백업에는 옛 제목이 최대 약 60일 남는다. 백업에서 일부만 지울 수 없어 이번에는 바꾸지 않고 같은 문서에 적는다.
- (제가) 음악 영상의 AI 요약이 비는 비율 확인 — 글이 더 쌓여야 알 수 있다. 첫 실행의 1건은 채워졌다.
