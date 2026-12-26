# 관심사가 다른 봇 3명이 블로그·유튜브·음악 링크를 골라 올리기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #338 · 2026-12-23 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". Phase 1(백엔드)만 대조했다. Phase 2(FE 문서)는 FE #867로 끝났다

- 이탈 → 보완함: 피드가 403·503 같은 HTTP 오류로 막히면 `last_error`에 남지 않고 "글 0건"으로 지나갔다. 전부터 있던 문제이고, 막힌 출처를 찾는 확인 단계가 여기에 기대므로 함께 고쳤다
- 미구현 → 보완함: 채널 목록에는 있지만 삭제된 영상을 빼는지 보는 테스트
- 되돌림: AI 지시문에 넣었던 "모든 봇에서 광고·할인 안내·행사 모집·채용 공고 제외". 계획에 없고 승인도 없어 뺐다. 일상봇의 "광고와 연예 속보 제외"는 계획대로 관심사에 있다
- 계획에 없던 변경(필수): SQL 파일 번호가 V8·V9에서 V12·V13으로 바뀜. 먼저 병합된 작업이 V8~V11을 썼고, 내용과 순서는 계획과 같다
- 계획에 없던 변경(필수): 유튜브 API의 기준 주소를 설정으로 뺌. 로컬 서버로 요청을 시험하는 데 필요하고 운영 값은 같다
- 계획에 없던 변경(보강): 탈퇴 때 남기는 표를 확인하는 테스트에 `feed_bots`를 더함
- 계획에 없던 변경(보강): 문서 동기화 — `docs/ACCOUNT-DELETION.md`, `docs/AI-ASYNC-PROCESSING.md`, 코드 주석
- 배포 뒤 확인(2026-12-26): 07:00 첫 실행에서 봇 3명이 글 5건을 올린 것을 DB와 화면에서 봄
- 이어진 일: 유튜브 30일 보관 규정은 `docs/plans/2026-12-26-youtube-data-refresh.md`에서 다룸

<!-- plan-result:end -->

> 링크봇에 프론트봇과 일상봇을 더한다. 봇마다 읽는 곳이 다르고, AI가 후보 제목을 보고 관심사에 맞는 것만 고른다. 올리는 양과 시각은 지금과 같다(4일마다 07:00 KST, 모두 합쳐 최대 5건).

## Context

사용자 요청(2026-12-23): 나 혼자 글을 올리는 것이 아니라 사용자처럼 행동하는 AI들이 있으면 좋겠다. 출처는 블로그만이 아니라 유튜브, 음악까지 다양해야 한다.

지금 상황(코드와 운영 DB 조회로 확인):

- 봇은 링크봇 하나다. `FeedCrawlService.collectAndDispatch`가 `findFirstBotId()`로 첫 봇을 골라 모든 출처의 글을 그 이름으로 올린다. 봇 계정만 더해서는 아무 일도 일어나지 않는다.
- 출처 9곳(활성 8곳)이 모두 개발·IT 블로그다. 출처마다 맨 앞 글 1건만 보고 내용은 따지지 않는다.
- 회원은 유튜브를 가장 많이 올린다(공개 유튜브 글 159건). 많이 나온 채널은 우아한테크 9건, ZeroCho TV 7건, 토스 챌린저스 5건이다.
- 유튜브 채널 피드(`feeds/videos.xml`)는 2026-12-23에 확인한 채널에서 모두 503이었다. 공식 API는 `YoutubeVideoClient`가 영상 제목·설명을 받는 데 이미 쓰고 있고 키도 운영에 있다.
- FE의 "봇 글 숨기기"는 `is_bot` 회원 전체를 거르므로 새 봇에도 그대로 적용된다. FE 코드는 고치지 않는다.

```mermaid
flowchart TD
  EB["EventBridge · 4일마다 07:00 KST (그대로)"] --> A1
  subgraph SA["Stage A · 후보 모으기와 고르기"]
    A1["feed_sources를 섞어서 순회<br/>50초까지"] --> K{"유튜브 채널 주소인가"}
    K -->|"아니요"| R["피드 XML 읽기 (지금 방식)"]
    K -->|"예"| Y["유튜브 공식 API (신규)<br/>3분 이하 영상 제외"]
    R --> C["출처마다 최근 14일 글 최대 5건<br/>이미 올린 주소 제외"]
    Y --> C
    C --> G["Gemini 1번 호출 (신규)<br/>봇마다 관심사에 맞는 후보 번호"]
    G --> P["봇마다 최대 2건 · 출처마다 1건 · 전체 5건"]
  end
  P -->|"봇마다 feed-item 하나"| B["Stage B · 글 등록 (그대로)"]
  B --> S["Stage C · AI 요약 (그대로)"]
```

## 대화와 달라진 점

- 출처: 블로그 8곳에서 유튜브와 음악까지 넓힌다. 음악은 음악봇을 따로 두지 않고 일상봇이 맡는다. 답(질문 12-23 "달라진 점 1"): 일상봇이 함께.
- 고르는 방법: 최신 글을 그대로 올리지 않고 AI가 관심사에 맞는 것만 고른다. 맞는 글이 없으면 그 봇은 쉰다. 답(질문 12-23 "달라진 점 2"): AI가 관심사에 맞게.
- 유튜브 30일 보관 규정: 이번에 유튜브를 넣고, 30일마다 새로 받는 일은 바로 다음 계획으로 세운다. 답(질문 12-23 "달라진 점"): 넣고, 30일 문제는 바로 다음에.

## 판단이 필요했던 항목

### 사용자가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 하는 일 | 링크만 올린다 | 한 줄 소개는 DB와 카드 화면을 바꿔야 해 고르지 않음. AI 댓글과 테스트 AI는 이번 계획에서 뺌 |
| 봇 | 링크봇, 프론트봇, 일상봇 | 음악봇을 더해 4명이 되면 한 명이 한 건 정도만 올림 |
| 양과 일정 | 4일마다 최대 5건 | 하루 1건은 고르지 않음. infra 변경 없음 |
| 고르기 | AI가 관심사에 맞게 | 최신 글 그대로 올리면 프론트봇이 백엔드 영상을 올림 |
| 유튜브 30일 규정 | 유튜브를 먼저 넣고 다음 계획에서 해결 | [정책 III.E.4](https://developers.google.com/youtube/terms/developer-policies). 회원이 올린 유튜브 글도 같은 상태라 봇을 미뤄도 문제가 남음 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 봇과 출처 연결 | 새 표 `feed_bots(member_id, topic)`와 `feed_sources.bot_id` | 출처와 관심사를 배포 없이 SQL로 바꾸는 지금 방식을 유지. 코드 상수로 두면 바꿀 때마다 배포해야 함 |
| 5건 나누기 | 봇마다 1건씩 먼저 뽑고 남은 자리를 채움. 봇마다 최대 2건, 봇 순서는 매번 섞음 | 앞서 카드에서 "봇마다 최대 2건"으로 안내함. 링크봇은 최대 5건에서 2건으로 줄어듦 |
| AI 호출이 실패하면 | 그 실행은 글을 올리지 않고 예외를 던짐. Lambda 비동기 호출이 최대 2회 다시 부름 | 최신 글로 대신 올리면 "관심사에 맞는 것만"이라는 결정과 어긋남. 중복은 원장(`feed_items`)이 막음 |
| 오래된 글 | 날짜가 14일보다 오래되면 뺌. 날짜가 없으면 맨 앞 글만 후보 | 날짜를 보지 않으면 가끔 올라오는 블로그에서 몇 년 전 글이 올라옴. 실행 간격이 4일이라 새 글은 기회가 세 번쯤 있음 |
| 쇼츠 거르기 | 180초 이하와 길이 0(예정된 방송)을 뺌 | API가 쇼츠 여부를 알려 주지 않아 길이로 봄. 3분이 안 되는 일반 영상도 함께 빠짐 |
| 유튜브 읽는 자리 | `YoutubeVideoClient.findRecentVideos` 추가, `FeedParser.fetch`가 주소를 보고 나눔 | 기존 `fetchSnippet`(`YoutubeVideoClient.kt`)은 영상 하나의 설명만 받아 채널 목록을 못 만듦. `fetch`를 쓰는 세 곳(수집, 로컬 도구 2개)이 그대로 동작함 |
| AI로 고르는 자리 | `GeminiClient.selectFeedItems` 추가 | `classifyCategories`는 글 하나의 카테고리를 고르는 함수라 여러 봇의 후보를 한 번에 못 받음. 답을 후보 번호로만 제한하는 방식은 `GeminiPrompts.classificationSchema`를 본뜸 |
| 시간 한도 | 수집 50초, AI 호출 읽기 20초 | Lambda 한도 120초 안에 들어야 함. 최악은 수집 50초 + 마지막 출처 약 10초 + 모델 2개 각 25초로 약 110초 |

위험 관리:

- **제목에 숨은 지시문**: 제목은 외부 글이라 JSON 자료로만 넘기고, 답은 우리가 준 번호만 받는다. 속아도 우리가 고른 출처의 다른 글이 뽑히는 데 그친다.
- **SQL 실행과 코드 배포 사이**: 옛 코드가 돌면 새 출처의 글을 링크봇 이름으로 올린다. 실행 시각(4일마다 07:00 KST) 전후에는 병합하지 않고, 배포가 실패하면 다음 실행 전에 고친다.
- **운영 서버에서 막히는 사이트**: Mac에서만 확인했다. 출처 하나가 막혀도 나머지는 계속되고 `feed_sources.last_error`에 남는다.

## 세부 계획

### Phase 1: 백엔드 (PR 1개)

#### DB (사용자가 `production-db`에서 승인)

| 위치 | 변경 내용 |
| --- | --- |
| `src/main/resources/db/migration/V8__create_feed_bots.sql` (신규) | `feed_bots` 표(`member_id` 기본키이자 `members` 외래 키, `topic`)와 RLS, 설명. 프론트봇·일상봇 회원 2명(로그인 불가 비밀번호 `'!'`, `is_bot = true`). 세 봇의 관심사 |
| `src/main/resources/db/migration/V9__assign_feed_sources_to_bots.sql` (신규) | `feed_sources.bot_id`를 더해 기존 9곳을 링크봇으로 채운 뒤 NOT NULL, `feed_bots` 외래 키, 색인. 새 출처 19곳 |

두 파일 모두 `SET LOCAL lock_timeout = '5s'`로 시작한다. 계정과 출처는 링크봇이 있을 때만 넣어 빈 테스트 DB에는 아무 행도 생기지 않게 한다.

봇의 관심사(`topic`):

- **링크봇**: 개발·IT 전반(백엔드, 인프라, 데이터, AI, 개발 문화)
- **프론트봇**: 웹 프론트엔드, 브라우저, UI·UX 디자인
- **일상봇**: 디자인, 여행, 강연, 문화, 음악(라이브와 앨범 소개). 광고와 연예 속보는 제외

새 출처(2026-12-23에 피드와 최신 글이 열리는 것, 유튜브는 최근 3주 안의 새 영상을 확인):

| 봇 | 피드 | 유튜브 채널(`https://www.youtube.com/channel/<ID>`) |
| --- | --- | --- |
| 프론트봇 | `kofearticle.substack.com/feed`, `story.pxd.co.kr/rss`, `web.dev/static/blog/feed.xml`, `developer.chrome.com/static/blog/feed.xml` | 우아한테크 `UC-mOekGSesms0agFntnQang`, 토스 챌린저스 `UCN4ZJl6nQpIBo-eRJZom4xA`, ZeroCho TV `UCp-vBtwvBmDiGqjvLjChaJw`, 코딩애플 `UCSLrpBAzr-ROVGHQ5EmxnUg` |
| 일상봇(생활) | `design.co.kr/feed`, `www.gqkorea.co.kr/feed/`, `www.marieclairekorea.com/feed/` | 세바시 `UCgheNMc3gGHLsT-RISdCzDQ`, TEO 테오 `UC-uIpGINZDL-VIHQQzJW8jw`, JAPAN TRAVEL ODYSSEY `UCUIzeNDxCQv_4w_OmI-EyGw` |
| 일상봇(음악) | `visla.kr/music/feed/`, `daily.bandcamp.com/feed` | 딩고 뮤직 `UCtCiO5t2voB14CmZKTkIzPQ`, NPR Music `UC4eYXhJI4-7wSWc8UNRwD4A`, KEXP `UC3I2GFN_F8WudD_2jUZbojA` |

#### 코드 (`src/main/kotlin/com/example/linksphere/`)

| 위치 | 변경 내용 |
| --- | --- |
| `domain/feed/TableFeedBot.kt`, `FeedBotRepository.kt` (신규) | `feed_bots` 엔티티와 저장소 |
| `domain/feed/TableFeedSource.kt` | `botId` 추가 |
| `domain/feed/FeedParser.kt` | `FeedEntry`에 `publishedAt: Instant?` 추가(RSS `pubDate`, Atom `published`·`updated`, 못 읽으면 null). `fetch`는 유튜브 채널 주소면 `YoutubeVideoClient`를 부름 |
| `infra/youtube/YoutubeVideoClient.kt`, `dto/` | `findRecentVideos(channelId)`: `channels.list` → `playlistItems.list` → `videos.list`(길이). 채널 하나에 한도 3을 씀. 실패하면 예외를 던지고, 키는 헤더로 보내 오류 문구에 남지 않게 함 |
| `infra/ai/GeminiPrompts.kt`, `GeminiClient.kt`, `dto/` | `selectFeedItems`: 봇별 관심사와 후보(번호, 출처, 제목)를 보내고 봇별 번호 목록만 받음. 읽기 20초인 전용 `RestClient` 사용. 키가 없거나 답이 깨지면 예외 |
| `domain/feed/FeedCrawlService.kt` | 출처의 `botId`로 후보를 묶고, 원장에 있는 주소를 뺀 뒤 AI로 고르고, 상한에 맞춰 봇마다 `FeedItemJobEvent` 하나를 발행. `processFeedItemAll`은 그대로 |
| `tools/FeedCrawlRunner.kt` | 출처의 봇 이름으로 등록 |
| `tools/PostAIBackfillRunner.kt`, `domain/post/PostRepository.kt` | 모든 봇의 글을 대상으로 함 |
| `domain/member/MemberService.kt`, `MemberRepository.kt` | 쓰는 곳이 없어지는 `findFirstBotId`·`findFirstByIsBotTrue` 삭제 |

#### 테스트

| 위치 | 변경 내용 |
| --- | --- |
| `domain/feed/FeedCrawlServiceTest.kt` | 봇별 발행, 봇마다 2건·출처마다 1건·전체 5건, 맞는 글이 없는 봇은 쉼, 14일이 지난 글 제외, AI 실패 시 발행 없이 예외. "소스당 1건"과 "5건 상한"은 그대로 지킴 |
| `domain/feed/FeedParserTest.kt` | 날짜 세 형식과 날짜 없음, 유튜브 주소 분기 |
| `infra/youtube/YoutubeVideoClientTest.kt` | 180초 경계, 예정된 방송, 삭제된 영상, 오류에 키가 없음 |
| `infra/ai/GeminiClientHttpTest.kt`, `GeminiLiveTest.kt` | 없는 번호·중복·다른 봇의 번호를 버림, 요청 형식. 실제 모델 사례 하나 |
| `FeedItemTransactionIntegrationTest.kt` 등 | `bot_id`가 필수가 된 INSERT 맞춤. V8·V9가 링크봇이 있는 DB에서 기존 출처를 잇는지 확인하는 통합 테스트 |
| `MemberServiceTest.kt`, `MemberRepositoryIntegrationTest.kt` | 삭제한 함수의 테스트만 함께 삭제(PR에 따로 적음) |

#### 문서

| 위치 | 변경 내용 |
| --- | --- |
| `docs/RSS-FEED-BOT.md` | 봇 3명, 유튜브, AI 고르기, 표와 상한, 출처 추가하는 법(`bot_id` 필요) |
| `docs/DEPLOY.md` 8장, `docs/BE-ARCHITECTURE.md` §1, `README.md` | 동작 설명, 잡 표, 패키지 그림(feed → infra.ai·infra.youtube), 파일 목록 |
| `CHANGELOG.md` | `Added`와 `Migration` |
| `docs/plans/2026-12-23-interest-bots.md` (신규) | 이 계획의 사본과 결과 블록 |

### Phase 2: 프론트엔드 문서 (PR 1개, 백엔드 배포 뒤)

| 위치 | 변경 내용 |
| --- | --- |
| `docs/SYSTEM-ARCHITECTURE.md:326` | feed 행을 봇 3명, 유튜브, AI 고르기로 고침 |

## 영향 범위

- **화면**: 글 목록에 프론트봇과 일상봇의 글이 섞인다. 전체 봇 글의 양은 늘지 않는다. "봇 글 숨기기"와 작성자 이름을 눌러 보는 기능은 그대로 된다.
- **데이터**: `members` 2행, `feed_bots` 3행, `feed_sources` 19행이 는다. 기존 글과 원장은 바뀌지 않는다.
- **API 계약**: 바뀌지 않는다.
- **한도**: 실행 한 번에 Gemini 호출 1번과 유튜브 한도 약 30이 는다([하루 10,000](https://developers.google.com/youtube/v3/determine_quota_cost)).
- **되돌리기**: 새 출처의 `enabled`를 `false`로 바꾸면 배포 없이 멈춘다. 운영 DB 쓰기라 사용자가 실행한다.
- **바꾸면 안 되는 것**: 실행 일정, 전체 5건 상한, 회원이 링크를 올리는 경로, Stage B·C.

## 검증 방법

완료 조건: 운영에서 한 번 실행된 뒤 봇 글이 합계 5건 이하, 봇마다 2건 이하이고, 새 봇의 글이 관심사에 맞게 올라와 있다.

1. 새 테스트가 구현을 일부러 깼을 때 실패하는지 확인하고, PR CI와 같은 검사(`check`, 통합 테스트)를 로컬에서 통과시킨다.
2. `./gradlew geminiLiveTest`로 실제 모델이 백엔드·수익 영상을 프론트봇에서 빼는지 본다. API 키가 필요해 사용자가 실행한다. 명령은 PR을 열 때 드린다.
3. PR 전에 새 컨텍스트의 `plan-verifier`로 계획과 변경을 대조한다.
4. 병합 뒤 사용자가 `production-db`에서 V8·V9를 승인하면, 배포 성공과 함께 `feed_bots` 3행, `bot_id`가 빈 출처 0곳을 읽기 전용 계정으로 확인한다.
5. 다음 실행(12-26 또는 12-30 07:00 KST) 뒤 읽기 전용 계정으로 봇별 글 수, `ai_status`, 새 출처의 `last_error`를 보고, 운영 화면에서 새 봇의 글을 확인한다. 막힌 출처가 있으면 끌지 여쭙는다.

## 남은 것

- (제가) 유튜브 30일 규정 계획 세우기 — 이 작업이 배포된 바로 다음에 한다. 회원 글을 포함한 유튜브 글 전체의 제목·설명을 새로 받거나 지우는 방법과, AI 요약이 "파생 데이터" 금지에 걸리는지를 함께 다룬다.
- (제가) 음악 영상의 AI 요약이 비는 비율 확인 — 최근 90일 회원 유튜브 글은 약 4건 중 1건이 비어 있었다. 음악 채널은 실제로 올라온 뒤에야 알 수 있다.
- 이번에 하지 않는 것: AI 댓글, 테스트 AI, 한 줄 소개, 실행 일정 변경.
