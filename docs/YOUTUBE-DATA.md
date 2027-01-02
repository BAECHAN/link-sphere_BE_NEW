# Link-Sphere BE — 유튜브에서 받은 정보를 새로 확인하고 지우기 (2026-12-26)

> **문서 성격**: 서사형(설명) — 유튜브 API로 받은 제목과 그림을 어디에 두고, 언제 새로 확인하고, 언제 지우는지를 기록한다. 법률 의견이
> 아니라 개발자가 규정을 읽고 내린 판단이다.
>
> **대상 독자**: 이 레포 BE를 처음 보거나, 유튜브에서 받은 값을 저장하는 코드를 만지는 개발자.
>
> **읽고 나면**: 글 제목이 저절로 바뀌거나 "볼 수 없는 영상이에요"가 된 이유를 찾고, 확인 주기와 안전장치를 바꾸고, 유튜브 값을 새로
> 저장할 때 무엇을 함께 고쳐야 하는지 알 수 있다(§8).
>
> **마지막 검토**: 2027-01-03 (§1 그림, §5-1 표의 미리보기 지우기, §7의 알람 설명만 고침). 2026-12-31 (§5-2에 옛 제목 7건을 맞춘 일, §9에 첫 실행 확인만 더함). 2026-12-28 (§5-1 표에 신고할 때 저장하는 글자만 더함). 2026-12-26

## 1. 쉬운 설명

도서관에서 책 목록을 베껴 왔다고 하자. 책 이름이 바뀌거나 책이 없어져도 베낀 종이는 그대로다. 도서관이 "베낀 목록은 30일마다 다시
맞춰 보거나 버리라"고 정했다면, 주기적으로 도서관에 가서 확인해야 한다.

유튜브 영상을 올린 글이 그렇다. 우리는 유튜브에서 제목과 그림 주소를 받아 저장한다. 그래서 4일마다 유튜브에 다시 묻는다. 영상이 있으면
새 제목으로 맞추고, 없어졌으면 받은 정보를 지운다. 글과 회원이 남긴 것은 지우지 않는다.

```mermaid
flowchart TD
  EB["EventBridge · 4일마다 07:00 KST"] --> J["잡 youtube-refresh<br/>YoutubeRefreshService.refreshVideos"]
  J --> C["DB 읽기: 유튜브 영상이 링크된 글과 댓글<br/>영상 id로 묶음"]
  C --> A["유튜브 API videos.list<br/>50개씩, 제목과 그림 주소만 받음"]
  A -->|"하나라도 실패"| F["아무것도 바꾸지 않고 예외<br/>→ 알람 link-sphere-api-errors"]
  A -->|"모두 성공"| G{"10개 이상 물었는데<br/>절반이 넘게 없다고 하나"}
  G -->|"예"| F
  G -->|"아니요"| V{"이 영상이 결과에 있나"}
  V -->|"있음"| N{"글 제목이 전에 받은<br/>유튜브 제목 그대로인가"}
  N -->|"예"| U["DB 쓰기: 새 제목으로 맞춤"]
  N -->|"아니요, 직접 쓴 제목"| K["DB 쓰기: 받은 제목과 확인 시각만 적음"]
  V -->|"없음"| D["DB 쓰기: 제목은 '볼 수 없는 영상이에요'(직접 쓴 제목은 둠)<br/>그림·설명·AI 요약·태그·임베딩을 비움<br/>링크·메모·댓글·북마크·카테고리는 남김"]
```

## 2. 전제 지식

- **가정한다**: Spring Boot·JPA 기본기, 잡을 이름으로 받는 구조(`JobHandler`, [`BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §1).
- **가정하지 않는다**: 유튜브 API로 제목을 받게 된 경위는 [`AI-ASYNC-PROCESSING.md`](./AI-ASYNC-PROCESSING.md) 5.7절, 봇이 유튜브
  채널을 읽는 방법은 [`RSS-FEED-BOT.md`](./RSS-FEED-BOT.md)에 있다.

## 3. 사용한 도구·기술

**기능 자체**

- YouTube Data API v3 `videos.list` — 영상 id를 한 번에 50개까지 받고, 호출마다 하루 한도 10,000 가운데 1을 쓴다
  ([한도 표](https://developers.google.com/youtube/v3/determine_quota_cost)).
- EventBridge 룰 `link-sphere-feed-crawl`(다른 정리 잡과 함께 쓴다).
- Postgres 행 잠금(`SELECT … FOR UPDATE`)과 조건부 UPDATE.

**구현·검증 과정에서 쓴 도구**

- JDK `HttpServer`로 띄운 가짜 유튜브(`YoutubeVideoClientHttpTest`), Testcontainers Postgres 17(`@PostgresIntegrationTest`).

## 4. 왜 만들었나

유튜브 개발자 정책은 API로 받은 데이터를 30일 안에 새로 받거나 지우라고 한다([III.E.4](https://developers.google.com/youtube/terms/developer-policies)).
그때까지 우리는 글을 올릴 때 한 번 받은 제목을 계속 두었다. 2026-12-26에 운영 DB를 읽기 전용 계정으로 세어 보니 유튜브 글 182건 가운데
157건, 댓글의 유튜브 링크 카드 16건 가운데 12건이 30일을 넘겼다. 10분만 쓰는 미리보기 기록(`link_previews`)도 지우는 코드가 없어 쌓여
있었다.

공개 글의 영상 155개를 유튜브의 공개 조회 주소(oEmbed)로 확인하니 6개가 정상으로 나오지 않았다. 5개는 비공개이거나 외부
재생만 막은 영상이고(응답으로는 둘을 가릴 수 없다) 1개는 볼 수 없는 영상이었다. 사라진 영상의 옛 제목과 요약이 우리 화면에 남을 수 있었다.

## 5. 구조

### 5-1. 저장하는 곳과 지우는 방법

| 어디에 | 무엇을 | 30일 규정을 지키는 방법 |
| --- | --- | --- |
| `posts` | 제목, 설명, 그림 주소, 그 영상으로 만든 AI 요약·태그·임베딩 | 4일마다 새로 확인하고, 사라진 영상이면 비운다 |
| `comments`의 링크 카드 | 제목, 설명, 그림 주소 | 위와 같은 잡 |
| `link_previews` | 글을 올리기 전 미리보기 | 하루가 지난 것을 4일마다 도는 `account-purge` 잡이 지운다(유튜브가 아닌 것도) |
| `og-thumbnails/`(S3) | 그림의 축소 사본 | 유튜브 그림은 사본을 만들지 않는다. 전에 만든 것은 이 잡이 지운다 |
| `content_reports`(신고할 때의 글자) | 글의 링크와, 회원이 직접 쓴 제목 | 유튜브에서 받은 제목과 설명은 저장하지 않는다. 글 제목이 `video_title`과 같거나 `video_title`이 비어 있으면 유튜브 제목으로 보고 뺀다([`CONTENT-MODERATION.md`](./CONTENT-MODERATION.md) §5-4) |

그림은 주소만 저장한다. 주소가 유튜브 서버(`i.ytimg.com`)를 가리켜 브라우저가 늘 지금 그림을 받는다. 사본은 원본이 바뀌어도 옛
그림이고, [정책 가이드](https://developers.google.com/youtube/terms/developer-policies-guide)도 그림을 바꾸지 말라고 해서 없앴다.

### 5-2. 직접 쓴 제목을 지키는 방법

글 제목은 유튜브에서 받은 것일 수도, 회원이 직접 쓴 것일 수도 있다. `posts.video_title`에 마지막으로 받은 유튜브 제목을 따로 적어 두고,
글 제목이 이 값과 같을 때만 새 제목으로 바꾼다.

| 글 제목 | `video_title` | 유튜브의 지금 제목 | 결과 |
| --- | --- | --- | --- |
| 스프링 강의 | 스프링 강의 | 스프링 강의 (개정판) | 글 제목이 "스프링 강의 (개정판)"이 된다 |
| 내가 다시 볼 강의 | 스프링 강의 | 스프링 강의 (개정판) | 글 제목은 그대로, `video_title`만 바뀐다 |
| 스프링 강의 | (비어 있음) | 스프링 강의 (개정판) | 직접 쓴 것인지 알 수 없어 글 제목은 그대로 둔다 |

"직접 썼는지"를 표시하는 칸 대신 값을 비교한다. 표시를 두면 글을 고치는 모든 경로가 그 표시를 챙겨야 하지만, 값 비교는 수정 화면과 API가
그대로여도 맞는다. AI가 빈약한 제목을 바꿔 쓸 때는 `video_title`도 같이 맞춘다(`PostAIResultProcessor`). 안 그러면 직접 쓴 제목으로 보인다.

표의 마지막 줄은 첫 확인에서만 생긴다. 그때 그대로 둔 공개 글 10건 가운데 7건은 직접 쓴 제목이 아니라 올린 뒤에 바뀐 유튜브의 옛 제목으로
보였다. 그대로 두면 저절로 바뀌지 않아 30일 규정을 지키지 못하므로 번호 SQL
[`V40__sync_old_video_titles.sql`](../src/main/resources/db/migration/V40__sync_old_video_titles.sql)로 지금 제목에 맞춘다(2026-12-31 사용자
결정). 직접 쓴 것인지는 두 제목을 사람이 비교해 판단했다.

### 5-3. 사라진 영상의 글

글은 남기고 제목을 "볼 수 없는 영상이에요"로 바꾼다(2026-12-26 사용자 결정). 글째 지우면 메모와 댓글까지 사라지고 되돌릴 수 없다.

- **비우는 것**: 유튜브에서 받은 제목·그림·설명, 그것으로 만든 AI 요약·태그·임베딩. 태그에는 사이트 이름만 남는다.
- **남기는 것**: 링크, 직접 쓴 제목, 메모, 댓글, 북마크, 카테고리. 카테고리는 AI가 고른 것과 직접 고른 것을 가릴 수 없어 남긴다
  (2026-12-26 사용자 결정).
- **`video_title`이 비어 있던 글**은 유튜브 제목일 수 있어 제목도 바꾼다(2026-12-26 사용자 결정). 직접 쓴 제목이었다면 덮이고, 회원이 글
  수정에서 다시 써야 한다. 한 번 확인하면 칸이 채워지므로 이 칸이 생기기 전에 올린 글의 첫 확인에서만 생긴다.
- **다시 공개되면** 제목과 그림이 다음 확인 때 저절로 돌아온다. 안내 문구를 `video_title`에도 적어 두어 §5-2의 비교가 그대로 맞기
  때문이다. AI 요약은 저절로 돌아오지 않는다. 관리자 화면의 "다시 분석"을 쓴다.

### 5-4. 잘못 지우지 않게 하는 장치

AI 요약은 지우면 돌아오지 않는다. 그래서 "영상이 없다"는 말을 쉽게 믿지 않는다.

- **요청이 하나라도 실패하면 받은 것까지 버린다**(`YoutubeVideoClient.findSnippets`). 묻지 못한 것과 없는 것을 섞지 않는다.
- **10개 이상 물었는데 절반이 넘게 없다고 하면 멈춘다**. 유튜브나 키에 문제가 생긴 신호로 본다.
- **저장 직전에 다시 본다**. 글은 잠그고 다시 읽어 링크가 그대로일 때만 쓰고(`PostVideoRefreshService`), 댓글은 링크가 그대로일 때만
  맞는 UPDATE를 쓴다(`CommentRepository.updateLinkPreviewIfLinkUrl`).
- **글 하나가 실패해도 나머지는 계속한다**. 실패한 글은 `ERROR` 로그에 남고 다음 실행에서 다시 시도한다.
- **확인한 지 오래된 글부터 돈다**. 90초 마감에 걸려도 늘 같은 글이 밀리지 않는다. 댓글은 글 다음에 돌아, 마감에 걸리면 먼저 밀린다
  (2026-12-26에 글과 댓글을 합쳐 약 200건이다).

### 5-5. AI 요약을 계속 만들기로 한 결정과 위험

유튜브 글의 AI 요약·태그·카테고리는 계속 만든다(2026-12-26 사용자 결정). 다음 조항에 걸릴 수 있음을 알고 정했다.

- [개발자 정책 III.E.4.h](https://developers.google.com/youtube/terms/developer-policies)는 API 데이터로 새 데이터나 지표를 만들지 못하게 한다.
- [정책 가이드](https://developers.google.com/youtube/terms/developer-policies-guide)는 영상의 분류를 추정하지 말고 API가 준 분류만 쓰라고 한다.

AI 요약을 직접 다룬 문장은 찾지 못했다. 유튜브가 문제로 보면 API 키가 막힐 수 있다. 그러면 새 유튜브 글은 대부분 요약 없이 등록되고, 이 잡은
예외로 끝나 알람이 울린다.

## 6. 데이터 모델

`posts`에 칸 두 개를 더했다. DDL과 이미 있는 글을 채우는 SQL은
[`V21__add_post_video_title.sql`](../src/main/resources/db/migration/V21__add_post_video_title.sql)에 있다.

| 칸 | 역할 | 비어 있으면 |
| --- | --- | --- |
| `video_title` | 마지막으로 받은 유튜브 제목. 사라진 영상이면 안내 문구 | 유튜브 영상이 아니거나, 아직 비교할 제목이 없는 옛 글 |
| `video_checked_at` | 마지막으로 유튜브에 확인한 시각 | 유튜브 영상이 아니거나, 아직 확인하지 않은 옛 글 |

두 칸 모두 API 응답에 싣지 않는다. 댓글의 링크 카드는 회원이 고칠 수 없어 이런 칸이 필요 없다.

## 7. 운영 파라미터

| 값 | 현재 | 위치 |
| --- | --- | --- |
| 실행 주기 | 4일마다 07:00 KST | EventBridge 룰(`link-sphere-infra`의 `lib/baseline-stack.ts`, 레포 밖) |
| 한 번에 묻는 영상 수 | 50 | `YoutubeVideoClient`의 `MAX_VIDEOS`(API의 최대값) |
| 멈추는 기준 | 10개 이상 물어 절반 초과 | `YoutubeRefreshService`의 `MIN_VIDEOS_TO_JUDGE`와 그 위의 비교 |
| 마감 | 90초 | `BatchJobLimits` |
| 미리보기 보관 | 1일 | `LinkPreviewService.RETENTION` |

30일 안에 약 7번 돈다. 몇 번 실패해도 규정 안에 있지만, 30일 내내 실패하면 저절로 지우지 않는다. 알람(`link-sphere-api-errors`)은 유튜브에
묻지 못하는 것처럼 잡 전체가 예외로 끝날 때만 울린다. 글·댓글 하나의 저장 실패는 `ERROR` 로그만 남고 잡은 성공으로 끝난다(§5-4).

## 8. 코드 지도와 자주 하는 수정

경로는 `src/main/kotlin/com/example/linksphere/` 기준이다.

| 단계 | 파일 |
| --- | --- |
| 잡 입구 | `domain/linkrefresh/YoutubeRefreshJobHandler.kt` |
| 묻고 판단하고 나눠 맡기기 | `domain/linkrefresh/YoutubeRefreshService.kt` |
| 유튜브에 묻기 | `infra/youtube/YoutubeVideoClient.kt`(`findSnippets`) |
| 주소에서 영상 id 뽑기, 유튜브 그림인지 보기 | `infra/youtube/YoutubeVideoUrl.kt` |
| 글 맞추기·비우기 | `domain/post/PostVideoRefreshService.kt` |
| 댓글 카드 맞추기·비우기 | `domain/comment/CommentVideoRefreshService.kt` |
| 글을 올리거나 고칠 때 받은 제목 적기 | `domain/post/PostWriteProcessor.kt`(`recordVideoTitle`) |
| 미리보기 지우기 | `domain/linkpreview/LinkPreviewService.kt`(`purgeExpired`) |

| 이렇게 고치려면 | 고칠 곳 | 재배포 |
| --- | --- | --- |
| 안내 문구를 바꾼다 | `PostVideoRefreshService.kt`의 `UNAVAILABLE_VIDEO_TITLE`. 이미 비운 글은 다음 확인 때 새 문구로 바뀐다 | 예 |
| 주기를 바꾼다 | infra 저장소의 룰. 피드 수집과 정리 잡도 함께 바뀐다 | infra 배포 |
| 멈춘다 | infra 저장소에서 룰의 `youtube-refresh` 대상을 뺀다 | infra 배포 |
| 유튜브 값을 저장하는 칸을 새로 만든다 | §5-1 표에 한 줄을 더하고, 새로 맞추는 코드와 비우는 코드(`clear`)를 함께 쓴다 | 예 |

실행 결과는 CloudWatch 로그 `[YoutubeRefresh] 완료` 한 줄로 본다. 글·댓글·영상·사라진 영상·실패 건수와, 사라진 영상의 글 id, 직접 쓴
제목이라 둔 글 id가 있다.

## 9. 검증 결과

- 자동 테스트: `YoutubeRefreshServiceTest`(멈추는 조건), `YoutubeVideoClientHttpTest`(50개 묶음, 실패, 키 노출), 실제 Postgres로 보는
  `PostVideoRefreshIntegrationTest`·`CommentVideoRefreshIntegrationTest`·`LinkPreviewPurgeIntegrationTest`·`PostVideoTitleMigrationIntegrationTest`.
- 운영 첫 실행(2026-12-30)의 결과는 [계획](./plans/2026-12-26-youtube-data-refresh.md)의 결과 블록에 있다.

## 10. 시행착오

- 처음에는 영상 id를 뽑는 함수가 `YoutubeVideoClient` 안에 있었다. 글을 저장하는 `PostWriteProcessor`가 이 함수를 쓰려고 클라이언트를
  주입받으면, 그 클래스를 쓰는 통합 테스트 11개의 설정을 모두 바꿔야 했다. 상태가 없는 함수라 `YoutubeVideoUrl`로 뗐다.

## 11. 남은 것

- **아직 지키지 못한 조항**: 유튜브 약관 링크와 출처 표시([III.A, III.F](https://developers.google.com/youtube/terms/developer-policies)),
  개인정보처리방침의 유튜브 API 안내(III.A), API가 막힐 때 유튜브 페이지를 직접 읽는 예비 경로(III.E.6).
- **DB 백업**에는 옛 제목이 최대 약 60일 남는다. 백업에서 일부만 지울 수 없어 두었다.
- 글의 링크를 다른 유튜브 영상으로 바꿨는데 새 제목을 제대로 못 읽으면, 글에는 옛 영상의 제목이 남고 직접 쓴 제목으로 보여 저절로
  바뀌지 않는다. 글 수정에서 제목을 비우면 다시 받는다. 코드로만 확인했고 재현하지 않았다.
- 재생목록·채널·게시물 주소를 올린 글(2026-12-26에 3건)은 `videos.list`로 확인할 수 없어 다루지 않는다.

## 12. 용어 사전

- **oEmbed**: 주소를 주면 제목과 그림을 돌려주는 공개 조회 방식. 유튜브는 키 없이 쓸 수 있다.
- **임베딩**: 글의 뜻을 숫자로 바꾼 값. 의미로 찾는 검색에 쓴다([`AI-ASYNC-PROCESSING.md`](./AI-ASYNC-PROCESSING.md)).
- **링크 카드**: 댓글에 적은 주소 아래에 뜨는 제목·설명·그림.

## 13. 관련 문서

- [`docs/plans/2026-12-26-youtube-data-refresh.md`](./plans/2026-12-26-youtube-data-refresh.md) — 계획과 결과
- [`BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §1 잡 표, [`OG-THUMBNAIL.md`](./OG-THUMBNAIL.md), [`DEPLOY.md`](./DEPLOY.md) 11장(룰의 대상)
