# 관리자 "봇 관리" 화면 — 봇이 읽는 출처와 관심사를 DB를 열지 않고 관리한다

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #351 · 2026-12-24 대조(Phase 1 서버) · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(필수): 관심사와 켜짐은 엔티티를 저장하는 대신 그 칸만 UPDATE로 고친다. 줄 전체를 덮지 않게 하려는 것이다
- 계획에 없던 변경(필수): 바뀐 것이 없으면 관리자 기록을 남기지 않는다. 같은 요청을 다시 보내도 한 줄만 남는다
- 계획에 없던 변경(필수): 이름은 100자, 주소는 2,000자까지 받는다. 이름 칸이 100자라 넘으면 저장이 DB 오류로 끝난다
- 계획에 없던 변경(필수): 수집이 오류 문구 없이 실패하면 예외 이름을 적는다. 비워 두면 실패가 정상으로 보인다
- 계획에 없던 변경(보강): 멱등 키를 받지 않는 이유를 규칙 테스트의 예외 목록에 적었다
- 계획에 없던 변경(보강): 문서와 주석 동기화 — `docs/DATA-PROTECTION.md`의 관리자 기록 행, `FeedCrawlRunner.kt`의 설명, 관리자 기록 표의 칸 설명
- 대조 뒤 고침: 모바일 유튜브 채널 주소(`m.youtube.com/channel/UC…`)를 거절하던 것
- 계획에 없던 변경(승인됨): 수집이 실패한 시각도 저장한다(`feed_sources.last_error_at`, #353). 화면에서 언제까지 읽혔고 언제 실패했는지 함께 보여 주려는 것이다
- 관리자 화면(Phase 2)은 link-sphere-admin #18, 회원 사이트의 스펙 사본과 문서(Phase 3)는 link-sphere_FE_NEW #890으로 2026-12-24에 배포했다
- 운영 확인: 2026-12-24에 사용자가 출처 하나를 추가하고 끄기·켜기를 두 번 한 뒤 삭제했다. `admin_actions`에 여섯 줄이 남았고 출처는 다시 28곳이다
- 대체됨: `docs/plans/2026-12-24-bot-management-list.md`(#355) — "읽기 실패가 맨 위"인 처음 순서를 등록 최신순으로 바꾸고, 정렬·검색과 시간 표시를 더한다

<!-- plan-result:end -->

> 관리자 사이트에 "봇 관리"를 만든다. 출처(블로그·유튜브 채널)의 상태를 보고, 켜고 끄고, 추가·수정·삭제하고, 봇의 관심사를 고친다. 서버(BE) → 화면(admin) → 스펙 사본(FE) 순서로 PR 3개다.

## Context

관리자 기능 순서에서 글 관리와 분석 기록 다음 차례다(사용자가 부르던 이름은 "RSS 피드 관리").

**지금 상황** (2026-12-24, 코드와 운영 DB 읽기 전용 조회)

- 출처는 28곳이다(링크봇 9, 프론트봇 8, 일상봇 11). 꺼진 곳은 우아한형제들 하나다(403).
- 프론트봇·일상봇의 19곳은 아직 한 번도 읽지 않았다. 첫 실행은 12-26 07:00 KST다. 막힌 곳은 `feed_sources.last_error`를 DB에서 봐야 안다.
- 추가, 끄기, 관심사 변경을 모두 운영 DB에 SQL로 한다(`docs/RSS-FEED-BOT.md` §9).
- 관리자 API가 없던 이유는 `TableFeedSource.kt`에 적혀 있다. 주소 등록은 서버가 임의 주소로 접속하게 하므로 권한과 SSRF 방어를 함께 만들어야 한다. 지금은 관리자 권한이 있고, 피드 읽기(`FeedParser.fetch` → `UrlMetadataExtractor.safeConnect`)는 리다이렉트마다 `SafeUrlValidator`를 거친다. 회원이 링크를 올릴 때와 같은 검사다.

```mermaid
flowchart TD
  A["관리자: 주소 입력"] --> D["FeedDetector (신규)"]
  D --> Y{"유튜브 주소인가"}
  Y -->|"/channel/UC… 또는 /@이름"| YA["유튜브 공식 API로 채널과 최근 영상"]
  Y -->|"아니요"| R["주소 읽기 (safeConnect)"]
  R --> F{"피드인가"}
  F -->|"예"| OK["피드 주소 · 이름 · 최근 글 제목"]
  F -->|"아니요"| L["페이지에 적힌 피드 주소를 찾아 한 번 더 읽기"]
  L -->|"찾음"| OK
  L -->|"못 찾음"| E["이유를 알리고 저장을 막음"]
  YA -->|"3분 넘는 영상 있음"| OK
  YA -->|"없음"| E
  OK --> S["저장할 때 서버가 같은 확인을 다시 한 뒤 feed_sources에 저장"]
  S --> C["다음 수집(4일마다 07:00 KST)부터 읽음"]
```

## 대화와 달라진 점

시안에 없던 동작 다섯 가지를 새로 정했다. 답(질문 12-24 "달라진 점"): 다섯 가지 모두 넣는다.

- 주소를 확인하면 피드나 채널에 적힌 이름을 이름 칸에 미리 채운다. 고칠 수 있다.
- 주소를 바꾸면 상태가 "아직 안 읽음"으로 돌아간다. 이름이나 봇만 바꾸면 주소를 다시 읽지 않고 상태도 그대로다.
- 봇을 바꿔도 이미 올린 글의 작성자는 그대로다.
- 3분 넘는 최근 영상이 없는 유튜브 채널은 저장되지 않는다.
- 관심사는 비울 수 없고 300자까지다.

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-24 질문 카드)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 출처로 할 수 있는 일 | 보기, 켜고 끄기, 추가, 고치기, 삭제 | 삭제를 빼면 안 쓰는 출처가 꺼진 채 쌓인다. 지워도 올린 글은 남고, 같은 글을 다시 올리지 않는다. 다만 그 글이 어느 출처에서 왔는지는 사라진다 |
| 추가할 때 넣는 주소 | 피드 주소와 블로그·유튜브(`/@이름`) 주소 | 피드 주소만 받으면 유튜브 채널 ID를 직접 찾아야 한다. 지금 쓰는 블로그 등 15곳 가운데 첫 화면에 피드 주소가 적힌 곳은 8곳이다(2026-12-24 `curl`로 확인). 나머지는 피드 주소를 넣어 달라고 안내한다 |
| 봇의 관심사 | 이 화면에서 고친다 | 관심사와 안 맞는 글이 올라올 때 고칠 곳이 출처 아니면 이 문장이다 |
| 배치 | 표 하나와 봇 탭. 읽기 실패가 맨 위. 관심사는 봇 탭에서 보인다 | 봇마다 묶으면 아래쪽 봇의 오류가 스크롤해야 보인다 |
| 안 읽히는 주소 | 저장을 막고 이유를 알린다 | 저장해도 다음 수집에서 또 실패한다 |
| 메뉴 이름 | 봇 관리 | 사용자 사이트에서 글 목록도 "피드"라 부르고, 유튜브는 RSS로 읽지 않는다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 주소를 확인하는 부품 | 새 `FeedDetector`. 입력한 주소를 피드 주소, 이름, 최근 글로 바꾼다 | `FeedParser.fetch`(`FeedParser.kt`)는 피드 주소를 이미 알 때 글 목록만 주고, 피드가 아니면 빈 목록이라 이유를 가릴 수 없다. 읽기와 파싱은 그 함수들을 그대로 쓴다. 접미사 `*Detector`는 BE-ARCHITECTURE §3 표에 있다 |
| 저장할 때 | 서버가 같은 확인을 다시 하고, 찾은 피드 주소로 저장한다 | 화면이 보낸 "확인했음"을 믿으면 확인하지 않은 주소도 저장된다. 확인과 저장 사이에 사이트가 멈추면 저장이 실패하고, 다시 누르면 된다 |
| 저장 코드 자리 | 추가·고치기의 DB 쓰기는 새 `FeedSourceWriteProcessor` | 사이트를 읽는 동안 DB 연결을 쥐지 않는다(BE-ARCHITECTURE §6). `PostService`와 `PostWriteProcessor`의 나눔을 따른다 |
| 수집 결과를 적는 법 | `feedSourceRepository.save(source)` 대신 읽은 시각과 오류만 고치는 UPDATE. 그 사이 주소가 바뀌었으면 적지 않는다 | `save`는 줄 전체를 쓴다. 수집 중에 끄거나 고친 값이 되돌아가고, 지운 출처가 다시 생길 수 있다. 관리자 화면이 생기며 처음 닿는 문제라 이번에 고친다 |
| 켜고 끄기 API | 원하는 상태를 보내는 `PUT` | 뒤집기 방식은 두 번 가면 원래대로 돌아간다(§7-1) |
| 추가 API의 재전송 | `Idempotency-Key`를 받지 않는다 | 같은 주소는 유니크 제약(`uk_feed_sources_url`)이 거절한다 |
| 목록 | 쪽을 나누지 않고 한 번에 준다 | 28곳이고 손으로만 늘어난다. PC에서는 글 관리처럼 표 안에서 스크롤한다 |
| 상태 | 화면이 저장된 값으로 정한다: 꺼짐 → 읽기 실패 → 아직 안 읽음 → 정상 | 세 칸(`enabled`, `lastError`, `lastFetchedAt`)만 보면 정해져서 서버 enum을 따로 두지 않는다. 비슷한 이름 확인: 글 관리의 "접속 실패"와 뜻이 달라 "읽기 실패"로 둔다 |
| 권한 | `ADMIN_FEED_VIEW`, `ADMIN_FEED_MANAGE` | 보기와 바꾸기를 나누는 `ADMIN_POST_VIEW`·`ADMIN_AI_ANALYSIS_RETRY`를 따른다 |
| 화면끼리 함께 쓰는 코드 | `format-date.ts`와 탭 줄을 새 폴더 `src/shared`로 옮긴다 | 기능끼리는 서로 가져다 쓰지 못한다(린트). 탭 줄은 `PostFilter.tsx`에 있는 모양을 그대로 뗀다. `@baechan/ui`의 atoms·elements·layouts에는 탭이 없다 |
| 창과 메뉴 | `@baechan/ui`의 `SheetDialogContent`, `AlertDialog`, `KebabMenu`, `Switch`, `Form*` | 새로 만들지 않는다 |

### 위험과 한계

- **SSRF**: 새 주소도 `safeConnect`로만 읽는다. 페이지에 적힌 피드 주소도 같은 검사를 거친다. 국내 기준(KISA 소프트웨어 보안약점 진단가이드의 "서버사이드 요청 위조")은 원문을 아직 확인하지 못했다. Phase 1에서 원문을 읽고 `SafeUrlValidator`와 대조하며, 어긋나면 멈추고 알린다.
- **서버에서 막히는 사이트**: 확인도 운영 서버에서 하므로, 추가할 때 바로 드러난다.
- **수집 마감 50초**: 출처가 늘면 한 번에 다 못 읽고 일부가 다음 실행으로 밀린다. 순서를 매번 섞어 같은 곳만 밀리지는 않는다. 이번에 바꾸지 않는다.
- **관리자 기록**: `admin_actions`는 대상 id만 담는다. 지운 출처의 이름은 기록에서 알 수 없다(사용자에게 알림).
- **첫 수집(12-26 07:00 KST)**: 새 봇의 첫 실행과 겹치지 않게 그 앞뒤 1시간에는 BE PR을 병합하지 않는다.

## 세부 계획

### Phase 1: 서버 (BE PR)

경로는 SQL과 문서를 빼면 `src/main/kotlin/com/example/linksphere/` 기준이다.

| 위치 | 변경 내용 |
|---|---|
| `src/main/resources/db/migration/V19__allow_feed_admin_actions.sql` (신규) | `admin_actions`의 두 CHECK 제약에 새 값을 더한다. 일: `FEED_SOURCE_CREATE`·`FEED_SOURCE_UPDATE`·`FEED_SOURCE_ENABLE`·`FEED_SOURCE_DISABLE`·`FEED_SOURCE_DELETE`·`FEED_BOT_TOPIC_UPDATE`, 대상: `FEED_SOURCE`·`FEED_BOT`. `feed_items(source_id)` 색인을 더한다. 번호는 만들 때 다시 확인한다 |
| `domain/feed/FeedDetector.kt` (신규) | 위 그림의 확인 순서. 실패하면 이유 code가 든 예외를 던진다 |
| `domain/feed/FeedParser.kt` | 피드인지와 피드 제목을 알 수 있게 한다. `fetch`·`parse`의 시그니처와 결과는 그대로 |
| `infra/youtube/YoutubeVideoClient.kt`, `dto/` | `@이름`이나 채널 ID로 채널 ID와 이름을 찾는 함수(`channels.list`의 `forHandle`·`id`, 한도 1) |
| `domain/feed/FeedAdminController.kt`, `FeedAdminService.kt`, `FeedSourceWriteProcessor.kt` (신규), `FeedDTO.kt` | 아래 API |
| `domain/feed/TableFeedSource.kt`, `TableFeedBot.kt`, `FeedSourceRepository.kt`, `FeedItemRepository.kt` | 고칠 수 있는 칸을 `var`로, 수집 결과만 적는 UPDATE, 삭제, 출처별 올린 글 수와 마지막 날. "관리자 API가 없다"는 주석을 고친다 |
| `domain/feed/FeedCrawlService.kt` | 수집 결과를 새 UPDATE로 적는다. 로그 문구와 고르는 규칙은 그대로(`serving-path`가 문구를 본다) |
| `domain/admin/TableAdminAction.kt`, `domain/member/Permission.kt`, `MemberRole.kt` | 새 기록 종류와 권한 2개 |
| `global/exception/` | `InvalidFeedException`(400), `DuplicateFeedSourceException`(409), `FeedSourceNotFoundException`(404)과 처리기 |
| 문서 | `docs/RSS-FEED-BOT.md`(§6·§8·§9, 화면으로 하는 법), `docs/DEPLOY.md` 8장, `docs/BE-ARCHITECTURE.md`(§1 패키지 그림, §4 code 표, §5 권한 표), `README.md`, `CHANGELOG.md`, `docs/plans/2026-12-24-bot-management.md`(이 계획의 사본) |

**API** (모두 관리자 전용)

| 메서드와 경로 | 하는 일 |
|---|---|
| `GET /admin/feed` | 봇(`id`, `nickname`, `topic`)과 출처(`id`, `name`, `url`, `botId`, `enabled`, `lastFetchedAt`, `lastError`, `postCount`, `lastPostedAt`) 전체 |
| `POST /admin/feed/source/check` | 주소를 읽어 `url`(찾은 피드 주소), `name`, `recentTitles`(최대 5개)를 준다. 저장하지 않는다 |
| `POST /admin/feed/source` (201) | `url`, `name`, `botId`로 추가 |
| `PUT /admin/feed/source/{id}` | 이름, 주소, 봇을 고친다. 주소가 같으면 읽지 않는다 |
| `PUT /admin/feed/source/{id}/enabled` | 켜거나 끈다 |
| `DELETE /admin/feed/source/{id}` | 지운다. `feed_items`의 줄은 `source_id`만 비고 남는다 |
| `PUT /admin/feed/bot/{botId}/topic` | 관심사를 고친다(공백 제거 후 1~300자) |

**실패 이유**: `FEED_UNREACHABLE`(접속 실패나 오류 응답), `FEED_NOT_DETECTED`(열리지만 피드를 못 찾음), `FEED_EMPTY`(글이나 3분 넘는 영상이 없음), 기존 `INVALID_URL`·`URL_UNRESOLVABLE`·`URL_NOT_ALLOWED`, `DUPLICATE_FEED_SOURCE`, `FEED_SOURCE_NOT_FOUND`.

**배포**: 병합하면 DB 변경 앞에서 멈추고 사용자가 승인한다. 제약을 넓히고 색인을 더하기만 해서 옛 서버도 그대로 돈다.

### Phase 2: 관리자 화면 (admin PR, 서버 배포 뒤)

| 위치 | 변경 내용 |
|---|---|
| `src/api/openapi.json`, `src/api/openapi.gen.ts` | 배포된 서버에서 다시 받는다 |
| `src/layout/menu.tsx`, `src/routes/_admin/bots.tsx` (신규) | 메뉴 "봇 관리"(아이콘 `Bot`)와 주소 `/bots`. 고른 봇 탭은 주소에 남는다 |
| `src/features/bot-management/` (신규) | 화면, 표, 출처 창(추가·고치기), 삭제 확인 창, 관심사 창, 조회와 요청, 상태 판정과 문구 |
| `src/shared/` (신규) | `format-date.ts`(이동)와 탭 줄. `PostFilter.tsx`·`PostTable.tsx`는 가져오는 곳만 바뀐다 |
| `src/router.tsx` | 표 안 스크롤을 기억하는 이름에 새 표를 더한다 |
| `e2e/server.ts`, `e2e/bots.spec.ts` (신규), 단위 테스트 | 아래 검증 방법 |
| `README.md`, `.claude/CLAUDE.md`(아키텍처의 `src/shared`), `docs/plans/2026-12-24-bot-management.md` | 화면 설명과 이 계획의 사본 |

**화면 동작**

- **표**: 출처(이름, 주소 링크), 상태(이유나 마지막으로 읽은 때), 올린 글(건수, 마지막 날), 켜짐 스위치, ⋮(고치기, 삭제). 전체 탭에서는 봇 이름도 보인다. 1024px 미만은 글 관리처럼 나머지를 이름 아래로 모은다.
- **순서**: 읽기 실패 → 아직 안 읽음 → 정상 → 꺼짐, 같은 상태는 이름순. 켜고 끈 줄은 누르는 동안 자리를 옮기지 않고, 새로고침하거나 탭을 바꿀 때 다시 정렬한다.
- **출처 창**: [확인]을 누르면 찾은 피드 주소와 최근 글 제목을 보여 준다. 주소를 고치면 확인 결과를 지운다. 저장 버튼은 막아 두지 않고, 확인하지 않고 누르면 먼저 확인하라고 알린다. 고치기에서 주소를 안 바꿨으면 확인 없이 저장한다.
- **삭제**: 확인 창에 "올린 글은 남아요"와 출처 이름을 보여 준다.
- **알림**: 레포 규칙대로 성공은 띄우지 않고 표와 `role="status"`로 알린다. 실패는 `toast.error`이고, 창 안에서 고칠 수 있는 실패는 창 안에 보인다. 응답을 못 받으면 목록을 다시 받고 저장됐는지 확인하라고 알린다.
- **실제 화면 확인**: 구현한 화면(PC·폰, 표·출처 창·관심사 창)을 찍어 보여 드리고, 색·간격·문구를 확인받은 뒤 PR을 연다.

### Phase 3: 회원 사이트 (FE PR, 서버 배포 뒤)

| 위치 | 변경 내용 |
|---|---|
| `src/shared/api/`의 생성 스펙 | 배포된 서버에서 다시 받는다. 관리자 경로만 늘고 회원 화면은 그대로 |
| `docs/SYSTEM-ARCHITECTURE.md` feed 행, `docs/ONBOARDING.md`의 봇 행 | "컨트롤러 없음", "화면 없음"을 고친다 |

## 영향 범위

- **회원 사이트**: 화면과 API가 그대로다. 봇이 읽는 곳이 바뀌면 올라오는 글이 달라질 뿐이다.
- **수집**: 일정, 건수(전체 5건), AI로 고르는 규칙은 그대로다. 수집이 읽은 시각과 오류를 적는 방법만 바뀐다.
- **데이터**: 새 표나 새 칸은 없다. 출처를 지우면 `feed_items.source_id`가 비고, 글과 중복 방지 기록은 남는다. 수집 도중 지운 출처의 글은 등록에 실패하고 로그만 남는다.
- **기존 테스트**: `FeedCrawlServiceTest`의 "소스 하나를 읽지 못해도…"는 객체에 적힌 오류를 보는데, 저장 방법이 바뀌어 새 UPDATE 호출을 보도록 고친다. PR에 따로 적는다. `DBCatalogRulesIntegrationTest`의 색인 예외 `feed_items.source_id`는 뺀다.
- **배포 순서**: 서버 → 관리자 화면, FE. 사이에 깨지는 화면은 없다.

## 검증 방법

**완료 조건**: 운영 관리자 사이트에서 출처 28곳의 상태가 DB와 같게 보인다. 출처를 추가·수정·켜고 끄기·삭제하고 관심사를 고치면 DB에 반영되고 `admin_actions`에 한 줄씩 남는다. 읽히지 않는 주소와 내부망 주소는 저장되지 않는다. 바꾸면 안 되는 것은 수집 일정과 건수, 회원 API의 응답, 이미 올린 봇 글이다.

- **먼저 실패시킬 테스트**: 수집 중에 끈 출처가 다시 켜지는 것, 지운 출처가 되살아나는 것을 고치기 전 코드로 재현해 실패 출력을 남긴다.
- **서버 단위 테스트**: 피드 주소, 블로그 주소(상대 주소 포함), `/@이름`, `/channel/UC…`, 피드 없는 페이지, 403, 빈 피드, 3분 이하 영상만 있는 채널. 페이지에 적힌 피드 주소가 내부망이면 거절한다.
- **서버 통합 테스트**: API마다 DB와 기록, 중복 주소 409, 없는 id 404, 없는 봇 400, 주소를 바꾸면 상태가 비는 것, 이름만 바꾸면 읽지 않는 것, 삭제 뒤 글과 원장이 남는 것. 실패하면 기록도 없다. 제약 값이 enum과 같다.
- **권한 테스트**: 회원, 데모, 회원 사이트로 로그인한 관리자는 403이다.
- **화면 테스트**(흉내 낸 서버): 탭, 순서, 상태 네 가지, 추가·고치기·삭제·스위치·관심사, 실패 이유마다 문구, 두 번 눌러도 한 번, 응답 없음, 키보드와 접근성(axe), 폭 320~1280px.
- **일부러 깨기**: 내부망 거절, 저장할 때의 재확인, 수집 결과만 적기, 기록 남기기를 하나씩 깨서 테스트가 잡는지 본다.
- **검사**: BE `./gradlew ktlintCheck test integrationTest`, admin `pnpm check`·`pnpm test`·`pnpm build`·`pnpm test:e2e`, FE는 관련 검사만. 전체는 PR의 CI로 확인한다.
- **대조와 병합**: PR마다 `plan-verifier`로 대조하고, 병합은 사용자가 승인한 뒤 한다. 병합 뒤 배포 성공을 확인한다.
- **운영 확인**: 사용자가 출처 하나를 추가해 껐다 켜고 삭제한 뒤, 읽기 전용 계정으로 기록 네 줄과 출처 28곳이 그대로인지 본다. 어떤 주소로 할지는 그때 적어 드린다.

## 남은 것

- 12-26 07:00 KST 첫 수집의 결과 확인은 봇 계획(BE `docs/plans/2026-12-23-interest-bots.md`)의 일이다. 화면이 먼저 배포되면 그 화면으로 본다.
- 이번에 하지 않는 것: "지금 바로 수집하기" 버튼(누를 때마다 실제 글이 올라간다), 봇 새로 만들기(회원 계정이 필요하다), 수집 일정과 건수 바꾸기, 페이지에 적히지 않은 피드 주소를 추측해 찾기.
- 다음 기능은 신고와 글·댓글 숨기기이고 새로 계획한다.
