# 시각 기준을 DB·코드·API에서 하나로 통일하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(.claude/CLAUDE.md "계획과 PR 본문"). 아래는 승인된 계획 원문 -->

## 구현 결과

> #261, #263, FE #754 · 2026-12-16 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 각 PR 본문 "계획 대비 구현"

### PR 1. DB 열을 시간대 포함 타입으로 (#261)

- 계획에 없던 변경(보강): 앱이 넣은 시각과 SQL이 넣은 시각이 같은 순간인지 보는 통합 테스트를 더했다. 운영은 DB 세션이 UTC인데 테스트
  세션은 서울이라, 기존 테스트로는 운영 조건을 확인할 수 없었다.
- 계획에 없던 변경(필수): `CommentRepositoryIntegrationTest`가 예시 댓글을 넣는 방법을 앱과 같게 고쳤다. 시간대 없이 넘긴 값이 DB 세션
  시간대로 해석돼, 세션이 UTC인 CI에서만 실패했다. 검사하는 내용은 그대로다.
- 계획에 없던 변경(보강, 문서 동기화): 이 계획이 뒤집은 옛 계획 2개의 결과 블록에 "대체됨"을 적었다.
- 영향 범위에 빠졌던 것: 폴더의 마지막 저장 시각(`lastUsedAt`)이 UTC로 나가다가 PR 1부터 다른 값처럼 서울 시각으로 나간다. 화면은 이 값끼리
  순서만 비교해 달라지지 않는다.
- 운영 실행 결과(2026-12-16 22:08): 15개 열의 값이 사전 계산과 같았다. 다만 표 10개를 한 번에 잠근 2.8초 동안 요청 1건이 교착으로 409를
  받았다. 위험 표에 없던 일이라 `docs/DEPLOY.md` 16장에 규칙을 더했다(PR 2).

### PR 2. 코드와 API 응답을 시점 타입으로 (#263)

- 계획에 없던 변경(보강): 이미 쓰는 표를 여러 개 바꿀 때는 표마다 SQL 파일을 나눈다는 규칙을 `docs/DEPLOY.md`에 더했다(위 교착).
- 계획에 없던 변경(보강, 문서 동기화): 줄 번호가 바뀐 문서 2개와, `LocalDateTime`을 쓰던 페이지네이션 실험 스크립트를 맞췄다.

- 운영 확인 결과(2026-12-16 22:47): `GET /api/post`의 시각이 `Z`로 끝나고 DB와 같은 순간이다. 배포 전에 받아 둔 cursor로 다음 쪽을
  요청해도 200이고 같은 글이 온다. 같은 글이 서울과 뉴욕에서 모두 "1일 전"으로 보인다(배포 전 뉴욕은 "16시간 전").

### PR 3. 문서 (FE, link-sphere_FE_NEW#754)

- 이탈·미구현·계획에 없던 변경 없음

<!-- plan-result:end -->

> 시간대 없이 저장하던 DB 열 15개를 시간대 포함 타입으로 바꾸고, 서버 코드는 `Instant` 하나만 쓴다. API는 `2026-12-16T09:55:16Z`처럼 UTC 표시를 붙여 보낸다. BE PR 2개와 FE 문서 PR 1개로 나눈다. 한국에서 보는 화면은 그대로이고, 한국 밖에서 틀리던 "몇 분 전" 표시가 맞게 된다.

## Context

**왜**: DB에 서울 시각과 UTC(세계 표준시, 서울보다 9시간 느림)가 섞여 있는데, 어느 쪽인지 적혀 있지 않다. 2026-12-16에 운영 DB를 읽기 전용으로 조회하고 코드를 읽어 확인했다.

| 시간대 없는 열 | 들어 있는 값 | 근거 |
|---|---|---|
| `comments` 2개, `bookmark_folders` 3개, `feed_sources.last_fetched_at` | 서울 | 앱이 `LocalDateTime.now()`로 넣는다. 댓글 최댓값 18:55가 조회 순간의 UTC 12:21보다 늦다 |
| `bookmark_folder_items`, `post_views`, `feed_items`, `feed_sources.created_at`, `categories` | UTC | SQL `CURRENT_TIMESTAMP`로 들어간다. DB 세션이 UTC다. `feed_items` 139건은 모두 글 작성 시각과 0시간 차이다 |
| `post_reactions`, `comment_reactions`, `fcm_tokens` 2개 | 섞임 | 저장 코드가 JPA에서 SQL로 바뀌었다(#79, #50). 그 전에 앱이 넣은 12행만 서울이다 |

**화면에 보이는 문제**: API가 시간대 없이 보내면 브라우저가 자기 나라 시각으로 읽는다. FE의 dayjs 1.11.23으로 59분 전 글을 계산하니 서울은 59분 전, 뉴욕은 13시간 뒤, 베를린은 7시간 뒤였다. 미래 시각은 "방금 전"으로 표시된다. `Z`를 붙이면 세 곳 모두 59분 전이다. 한국에서 보이는 오류는 찾지 못했다.

```mermaid
flowchart LR
  subgraph now["지금"]
    A1["앱: 서울 시각"] --> D1["DB: 시간대 없는 열<br/>서울과 UTC가 섞임"]
    A2["SQL: UTC"] --> D1
    D1 --> P1["API: 18:55:16"] --> F1["화면: 브라우저 나라 시각으로 읽음"]
  end
  subgraph next["바꾼 뒤"]
    B1["앱: Instant"] --> D2["DB: 시간대 포함 열<br/>시점 하나"]
    B2["SQL: now()"] --> D2
    D2 --> P2["API: 09:55:16Z"] --> F2["화면: 어디서나 같은 시점"]
  end
```

**용어**: `timestamptz`는 시점을 저장하는 Postgres 타입, `Instant`는 시점을 나타내는 Kotlin/Java 타입이다. `LocalDateTime`은 시간대 없는 달력·시계 값이라 [시점을 나타내지 못한다](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/LocalDateTime.html).

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-16)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 범위 | DB·코드·API 전체 | 해외 표시 오류는 API 응답에 있어 DB만 바꾸면 남는다. 시점 저장에는 [timestamptz가 권장되고](https://wiki.postgresql.org/wiki/Don%27t_Do_This), API 설명서의 `date-time`은 [시간대 표시가 필수다](https://www.rfc-editor.org/rfc/rfc3339#section-5.6) |

이 결정은 2026-10-26의 "시간 타입은 통일하지 않는다"(BE `docs/BE-ARCHITECTURE.md` "남은 것")를 뒤집는다. 당시 근거였던 "지금 값은 일관된다"가 실제 값과 달랐다.

### 구현 방식

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| PR 나누기 | DB 먼저, 코드는 다음 PR | DB만 바꾼 PR에서 전체 테스트가 통과하면 지금 코드가 새 구조에서 돈다는 증거가 된다. 합치면 이 확인이 빠진다 |
| 섞인 12행 | 저장 시기로 나눠 옮긴다 | 열 전체를 한쪽으로 보면 일부가 9시간 틀어진다. 경계 날짜 근처에는 행이 없어 애매한 값이 없다 |
| API 값의 모양 | UTC `Z` | `Instant`의 기본 출력이라 변환 코드가 없다. `+09:00`은 서버가 사용자 위치를 정해 버린다 |
| 옛 cursor(목록의 다음 쪽 위치) | 시간대 없는 값은 서울로 읽고, `Z`가 있으면 그대로 읽는다 | 열려 있는 탭이 옛 값을 보낸다. 못 읽으면 400이 되고 다시 눌러도 같은 값이다 |
| "한 번도 안 본 글" 기준값 | 지금과 같은 순간(`1969-12-31T15:00:00Z`) | `Instant.EPOCH`로 바꾸면 옛 cursor와 값이 달라 목록이 일찍 끝난다 |
| JVM 시간대 `Asia/Seoul` | 그대로 둔다 | 코드가 `Instant`만 쓰면 데이터에 영향이 없다. 지우면 운영 로그 시각이 UTC로 바뀐다 |
| 재발 방지 | DB 검사의 예외 목록을 비우고, 코드에서 `LocalDateTime` 사용을 막는 검사를 더한다 | 문서만으로는 새 코드가 옛 방식을 따라 쓰는 것을 막지 못한다 |

### 위험과 대비

| 위험 | 대비 |
|---|---|
| SQL이 먼저 실행되어 옛 코드가 새 구조에서 돈다 | `posts`·`bookmarks`·`members`가 이미 `LocalDateTime` + `timestamptz` 조합으로 맞게 저장되고 있다. PR 1의 통합 테스트로 나머지 표도 확인한다 |
| 열 타입 변경은 [표를 잠근다](https://www.postgresql.org/docs/17/sql-altertable.html) | 가장 큰 표도 댓글 170행, 열람 357행이다. 잠금을 5초 안에 못 얻으면 전부 취소되고 배포가 멈춘다. 다시 실행하면 된다 |
| 값을 잘못 옮긴다 | 승인 전에 같은 변환식을 운영에서 `SELECT`로 먼저 돌려 본다. 실행 직전에 백업한다 |
| SQL 실행 전에 "최근 본 순" 북마크를 열어 둔 탭 | 다음 쪽에서 최대 9시간 구간이 한 번 빠질 수 있다. 새로고침하면 정상이다. 옛 값과 새 값을 구별할 수 없어 받아들인다 |
| PR 2를 되돌리면 옛 코드가 `Z` cursor를 못 읽는다 | 그때 열려 있던 목록만 새로고침이 필요하다 |

## 세부 계획

### PR 1. DB 열을 시간대 포함 타입으로 (BE)

`src/main/resources/db/migration/V3__store_times_with_time_zone.sql`(신규)의 변환 규칙:

| 열 | 변환 |
|---|---|
| 서울 6개 | `AT TIME ZONE 'Asia/Seoul'` |
| UTC 5개 | `AT TIME ZONE 'UTC'` |
| `post_reactions`·`comment_reactions`의 `created_at` | `2026-08-03` 이상 `2026-10-13` 미만이면 서울, 나머지는 UTC |
| `fcm_tokens` 2개 | `2026-09-29` 미만이면 서울, 나머지는 UTC |

```sql
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.post_reactions
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE
        CASE WHEN created_at >= '2026-08-03' AND created_at < '2026-10-13' THEN 'Asia/Seoul' ELSE 'UTC' END,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;
```

| 위치 | 변경 내용 |
|---|---|
| `V3__store_times_with_time_zone.sql` (신규) | 표 10개를 위 형태로 바꾼다. 기본값은 지웠다가 원래 식으로 다시 건다. 시기별 규칙의 이유를 주석에 적는다 |
| `architecture/DbCatalogRulesIntegrationTest.kt` | `COLUMNS_WITHOUT_TIME_ZONE` 예외 목록을 없애고 "시간대 없는 열은 0개"로 검사한다 |
| `docs/BE-ARCHITECTURE.md`, `CHANGELOG.md` | "남은 것"의 시간 타입 항목을 고친다 |
| `docs/plans/2026-12-16-unify-time-zone.md` (신규) | 이 계획 원문 |

### PR 2. 코드와 API 응답을 시점 타입으로 (BE)

| 위치 | 변경 내용 |
|---|---|
| `domain/**`·`infra/fcm`의 `Table*.kt` 엔티티 | `LocalDateTime` 필드를 `Instant`로. 본보기는 `domain/auth/TableMemberSession.kt` |
| `CommentDTO.kt`, `PostDTO.kt`, `BookmarkFolderDTO.kt` | 응답 시각을 `Instant`로 |
| 저장소와 서비스 (`PostRepository`, `CommentRepository`, `BookmarkRepositoryImpl`, `BookmarkedPostFinder`, `CommentService`, `PostWriteProcessor`, `FeedCrawlService`, `MemberService` 등) | 인자·비교·현재 시각을 `Instant`로 |
| `tools/*BackfillRunner.kt` | 같은 변경 |
| `global/common/ApiResponse.kt`, `global/exception/ErrorResponse.kt` | `timestamp`를 `Instant.now().toString()`으로 |
| `global/common/CursorCodec.kt` | `TIME`이 `Z` 있는 값과 없는 값을 모두 `Instant`로 읽는다 |
| `domain/post/PostRepositoryImpl.kt` | `NEVER_VIEWED`를 지금과 같은 순간의 `Instant`로 |
| `LinkSphereBeApplication.kt` | 시간대 고정이 로그에만 쓰인다는 주석 |
| `architecture/AppWideArchitectureRulesTest.kt` | 앱 코드가 `java.time.LocalDateTime`에 의존하면 실패하는 규칙 |
| `CursorCodecTest.kt`와 응답 테스트 | 먼저 실패하는 테스트를 쓴다: 옛 cursor를 서울로 읽기, 옛 "안 본 글" 값이 새 기준값과 같기, 응답이 `Z`로 끝나기 |
| `LocalDateTime`을 쓰는 기존 테스트 12개 안팎 | 값의 타입만 `Instant`로 바꾼다. 검사하는 내용은 그대로 둔다 |
| `.claude/commands/new-domain.md`, `docs/BE-ARCHITECTURE.md`, `docs/PAGINATION.md`, `CHANGELOG.md` | 새 엔티티 예시를 `Instant`로, 시각 규칙과 cursor 형식을 적는다 |

### PR 3. 문서 (FE)

| 위치 | 변경 내용 |
|---|---|
| `docs/BOOKMARK.md` | `pinnedAt`의 "서버 시간대 KST"와 "몇 시간 어긋날 수 있지만" 설명을 고친다 |
| `docs/OPENAPI-CODEGEN.md` | "`LocalDateTime`에 타임존이 없다" 항목을 해결됨으로 고친다 |
| `CHANGELOG.md` | 한국 밖에서 시간 표시가 맞게 된 것을 적는다 |

FE 코드는 고치지 않는다. 시각은 모두 `dayjs(value)`로 읽고 있어 새 형식도 읽는다.

### 순서와 담당

| 순서 | 할 일 | 담당 |
|---|---|---|
| 1 | PR 1을 만들고, 변환식을 운영에서 `SELECT`로 돌린 결과를 보여 준다 | Claude |
| 2 | PR 1 병합을 승인한다 | **사용자** |
| 3 | 백업을 실행하고 성공을 확인한 뒤 병합한다 | Claude |
| 4 | 멈춘 배포에서 V3을 확인하고 `production-db`를 승인한다 | **사용자** |
| 5 | 운영 값과 API를 확인하고 PR 2를 만든다 | Claude |
| 6 | PR 2 병합을 승인한다. DB 승인은 없다 | **사용자** |
| 7 | 운영 응답과 해외 시간대 화면을 확인하고 PR 3을 만든다 | Claude |
| 8 | PR 3 병합을 승인한다. 병합 뒤 Claude가 워크트리를 정리한다 | **사용자** |

## 영향 범위

- **한국 사용자**: 시간 표시는 그대로다. 8~10월에 누른 좋아요 4건의 정렬 위치만 바로잡힌다.
- **한국 밖 사용자**: 글과 댓글의 "몇 분 전"이 맞게 된다.
- **API**: 시각 문자열 끝에 `Z`가 붙고 값이 UTC가 된다. 설명서의 타입(`date-time`)은 그대로다. 이미 열려 있는 옛 화면도 새 형식을 읽는다.
- **배포**: PR 1은 승인할 때까지 멈추고, 그동안 다른 BE 배포도 기다린다.
- **되돌리기**: PR 2만 되돌려도 된다. 옛 코드가 새 DB에서 돌기 때문이다. DB까지 되돌리려면 반대로 바꾸는 SQL을 다음 번호로 실행한다.

## 검증 방법

**완료 조건**: 운영에 시간대 없는 시각 열이 0개이고, 아래를 모두 확인한다. API 설명서의 타입과 한국에서 보는 화면은 바뀌지 않는다.

1. **PR마다**: `./gradlew ktlintCheck test integrationTest shadowJar`와 CI 필수 검사 3개(`check`, `api-compat`, `serving-path`)가 통과한다.
2. **PR 1 로컬 리허설**: 빈 컨테이너에 V2까지 실행하고 서울·UTC·섞인 예시 행을 넣은 뒤 V3을 실행한다. 값이 예상과 같고, `pg_dump` 전후 차이가 열 15개의 타입뿐인지 본다. 잠금을 걸어 두면 5초 뒤 실패하고 아무것도 안 바뀌는지도 본다.
3. **PR 1 운영, 실행 전후**: 읽기 전용 계정으로 확인한다. 미래 시각이 0건이고, 댓글이 글보다 앞서지 않고, 댓글 좋아요가 댓글보다 앞서지 않고, 글을 폴더에 담은 시각이 폴더 생성보다 앞선 행은 1개뿐이다. 계획 중 같은 식을 `SELECT`로 돌린 결과가 이와 같았다. 그 1개는 27초 앞서며, 폴더 여러 개 담기를 만들 때 북마크한 시각을 그대로 옮겨 온 행이라 정상이다.
4. **PR 2 테스트**: 새 테스트가 고치기 전에는 실패한다. `LocalDateTime` 필드를 하나 넣으면 새 검사가 실패한다.
5. **PR 2 API**: 운영과 PR의 OpenAPI 스펙 차이가 0이다. 배포 뒤 `GET /api/post`의 `createdAt`이 `Z`로 끝나고 DB 값과 같은 순간이다. 옛 형식 cursor로 다음 쪽을 요청해도 200이다.
6. **화면**: Playwright에서 브라우저 시간대를 서울과 뉴욕으로 바꿔 같은 글을 PR 2 배포 전후로 찍는다. 배포 뒤에는 두 곳의 표시가 같다.
7. **계획 대조**: PR을 열기 전마다 `plan-verifier`로 확인한다.

## 남은 것

- **1년 넘은 글의 날짜**: 화면은 브라우저 위치와 상관없이 서울 날짜로 보여 준다. 이번에는 바꾸지 않는다.
- **FE 테스트의 예시 값**: 시간대 없는 문자열이 남아 있지만 동작에는 영향이 없어 그대로 둔다.
