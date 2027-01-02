# Link-Sphere BE — RSS 피드 자동 수집 봇 (2026-09-03)

> **문서 성격**: 서사형(설명) — "왜 만들었고 어떻게 동작하는지"를 처음부터 끝까지 기록한다.
> 절차서(런북)가 아니다 — 배포·운영 절차 자체는 [`docs/DEPLOY.md`](./DEPLOY.md) 참고.
>
> **대상 독자**: 이 레포 BE를 처음 보거나, 봇 기능을 오랜만에 다시 만지는 개발자.
>
> **읽고 나면**: 이 문서만 보고 피드 소스를 추가/제거하거나, 수집 주기·건수를 조정하거나,
> 버그를 재현·수정할 수 있다 (§9 참고).
>
> **마지막 검토**: 2027-01-03(8·9·13장의 룰 대상, 본문 폴백, 잡 분기, 재수집 설명만 고침). 2026-12-31(1장과 9장에 봇의 프로필 사진만 더함). 2026-12-27(3장의 접속 설정과 설정값 표에 출처와 원문을 읽는 시간 한도만 더함). 같은 날 앞서(설정값 표에 제목·설명·그림 주소의 길이 상한만 더함). 2026-12-26(12장의 유튜브 30일 규정 항목만 고침 — 새로 확인하는 잡이 생김). 2026-12-24(6장의 칸 설명과 9.1장의 `GET /admin/feed` 설명에 등록한 시각만 더함). 같은 날(관리자 API로 출처와 관심사를 고칠 수 있게 된 것에 맞춰 6·8·9장을 고치고, 실패한 시각을 남기게 돼 6장의 칸 설명을 고침 — [계획](./plans/2026-12-24-bot-management.md)). 2026-12-23(봇 3명, 유튜브 채널, AI로 고르기에 맞춰 1·3·4·5·6·8·9·12·13장을 고침 — [계획](./plans/2026-12-23-interest-bots.md)). 2026-12-21(Stage B 그림의 함수 이름만 고침 — `processFeedItemAll`로 바뀜). 2026-12-17(Stage B 그림과 먼저 읽는 이유만 고침 — 읽은 원문을 캐시 대신 직접 넘김). 2026-12-16(봇이 원문을 먼저 읽는 단계만 더함: 1장, Stage B 그림과 이유, 코드 표). 2026-11-07(운영 파라미터 표의 실행 주기 변경 방법만 고침). 2026-11-06(룰 변경을 infra PR로 한다는 서술만 고침). 2026-11-05(룰 값을 CDK 코드가 기록한다는 서술만 고침). 2026-09-29 (EventBridge 룰이 `account-purge`와 공유되는 사실,
> Stage C의 임베딩 생성 단계, 오래된 절 참조 정정 반영)

## 1. RSS가 뭔가요?

RSS는 새로운 기술이 아니라, 블로그나 뉴스 사이트가 오래전부터 공개해온
**"최신 글 목록" 읽기 전용 API**다. 우리 서비스의 `GET /api/post`를 호출하면
최근 게시글 목록이 JSON으로 오듯, 대부분의 블로그(우아한형제들 기술블로그,
토스 테크 등)는 `/feed`나 `/rss.xml` 같은 주소에 자기 최신 글 목록을
**XML**로 미리 만들어둔다. 형식만 XML일 뿐, 하는 일은 똑같다.

예를 들어 `https://toss.tech/rss.xml`을 열면 이런 게 보인다:

```xml
<item>
  <title>1%가 겪은 버그 고쳐야할까요?</title>
  <link>https://toss.tech/article/qa_hotfix</link>
  <pubDate>...</pubDate>
</item>
<item>
  <title>토스증권 추천과 검색은 어떻게 진화하고 있을까?</title>
  <link>https://toss.tech/article/tech_talk_talk_3</link>
</item>
```

`GET /api/post`가 JSON 배열을 돌려주는 것처럼, 이건 XML로 된 "최근 글 목록"이다.

봇은 셋이고 읽는 곳과 관심사가 다르다(2026-12-23부터, 그 전에는 `링크봇` 하나였다):

| 봇 | 관심사 | 읽는 곳 |
| --- | --- | --- |
| `링크봇` | 개발·IT 전반 | 기술블로그 피드 9곳(1곳 비활성) |
| `프론트봇` | 웹 프론트엔드, 브라우저, UI·UX 디자인 | 피드 4곳, 유튜브 채널 4곳 |
| `일상봇` | 디자인, 여행, 강연, 문화, 음악 | 피드 5곳, 유튜브 채널 6곳 |

프로필 사진은 링크봇의 로봇 얼굴을 빛의 색만 바꿔 만들었다(링크봇 하늘색, 프론트봇 보라색, 일상봇 주황색). 파일은 회원이 올린 사진과
달리 FE 저장소의 `public/bots/`에 있고, 회원의 사진 주소(`members.image`)가 그 파일을 가리킨다(`V41`).

봇이 하는 일은 단순하다:

1. 4일에 한 번 정해진 시각에 스케줄러가 봇들을 깨우면, 출처마다 최신 글 목록을 읽는다. 블로그는 RSS로, 유튜브 채널은 공식 API로 읽는다
2. 최근 14일 안에 올라왔고 아직 등록하지 않은 글의 제목을 AI(Gemini)에게 보여 주고, 봇마다 관심사에 맞는 글을 고르게 한다.
   맞는 글이 없는 봇은 이번에는 쉰다
3. 고른 글마다, **사람이 "링크 등록" 버튼을 눌렀을 때 호출되는 것과
   완전히 동일한 함수**(`PostService.createPost`)를 봇이 대신 호출한다 — 이
   함수는 봇이 바로 앞에서 크롤링해 둔 그 링크의 본문을 쓴다(아래 순서도 Stage B 참고)

앱 입장에서는 "봇이 대신 등록 버튼을 눌러준 것"과 다르지 않다. AI가 글을
지어내지도, 임의의 사이트를 통째로 긁어오지도 않는다 — AI는 우리가 정한 출처의 후보 가운데 번호만 고르고, 목록은 발행자가 이미
공개적으로 뿌리고 있는 것만 읽고, 그 목록에 있는 링크 하나하나는 사람이 등록할
때와 똑같은 경로로 페이지를 가져온다.

발견(1~2단계)과 크롤링(3단계)을 그림으로 보면 이렇다:

```mermaid
flowchart TD
  EB["EventBridge cron · 4일마다 07:00 KST"] --> A1

  subgraph SA["Stage A · 발견 = 목록 읽기 + AI로 고르기"]
    A1["feed_sources 순회 · 50초까지<br/>(매번 순서 셔플)"] --> K{"유튜브 채널<br/>주소인가?"}
    K -->|아니요| A2["피드 XML GET · Jsoup 5s"]
    K -->|예| Y["YouTube Data API<br/>3분 이하 영상 제외"]
    A2 --> A3["출처마다 최근 14일 글<br/>최대 5건"]
    Y --> A3
    A3 --> A4{"feed_items에<br/>이미 있는 URL?"}
    A4 -->|없음| G["Gemini 1번 호출<br/>봇마다 관심사에 맞는 후보 번호"]
    G --> P["봇마다 최대 2건 · 출처마다 1건<br/>전체 최대 5건"]
  end

  A4 -->|있음| SKIP["skip · 재수집 안 함"]
  P -->|"봇마다 feed-item 하나"| B1

  subgraph SB["Stage B · 등록 = 웹크롤링"]
    B1["원문 페이지 GET(SSRF 검증 포함)<br/>og:* + 본문 5,000자<br/>결과를 createPost에 넘김"] --> B2["feed_items claim"]
    B2 --> B3["PostService.createPost<br/>사람이 등록할 때와 동일 함수"]
    B3 --> B4["SSRF 검증 · 넘겨받은 원문 사용"]
    B4 --> B5["posts INSERT · ai_status=PENDING"]
  end

  B5 --> C1

  subgraph SC["Stage C · 분석 = AI"]
    C1["Gemini 요약·태그·카테고리"] --> C2["posts UPDATE · ai_status=COMPLETED"]
    C2 --> C3["임베딩 생성·저장<br/>(요약과 독립된 실패 단위)"]
  end
```

## 2. 전제 지식 — 읽기 전에

이 문서는 Kotlin·Spring Boot·JPA에 대한 기본 지식과, Lambda가 "요청이 올 때만 잠깐
떠서 처리하고 사라지는 실행 환경"이라는 정도의 이해는 있다고 가정한다.

아래는 가정하지 않는다 — 필요하면 먼저 읽는다:

- 이 레포가 120초 Lambda 타임아웃을 피하려고 쓰는 **self-invoke 관례**(자기 자신을
  다시 호출해 작업을 이어가는 패턴) → [`docs/AI-ASYNC-PROCESSING.md`](./AI-ASYNC-PROCESSING.md)
  가 원형이다
- 배포 구조·EventBridge 룰 조작법 → [`docs/DEPLOY.md`](./DEPLOY.md)
- 이 문서에서 처음 보는 용어(원장, claim, 정규화 URL 등) → §13 용어 사전
- 설명 말고 코드부터 보고 싶다면 → §9 코드 지도

## 3. 사용한 도구·기술

**기능 자체를 이루는 것**

- **Kotlin + Spring Boot** — 기존 백엔드 그대로, 이 기능만을 위해 새로 도입한
  프레임워크 없음
- **Jsoup** — RSS/Atom(XML) 파싱과 원문 페이지 크롤링 양쪽에 같은 접속 설정
  (Chrome 120 UA, 요청 하나 5초·합쳐서 10초 timeout, 리다이렉트 홉마다 SSRF 재검증)을 그대로 재사용,
  RSS 전용 라이브러리는 새로 추가하지 않았다(4장 참고)
- **YouTube Data API v3** — 유튜브 채널의 새 영상 목록. 채널 하나에 하루 한도 10,000 가운데 3을 쓴다. 채널마다 있는 RSS
  주소(`feeds/videos.xml`)는 2026-12-23에 확인한 채널에서 모두 503이라 쓰지 않았다
- **Gemini** — 후보 제목을 보고 봇의 관심사에 맞는 글을 고른다. 글 분석(Stage C)과 같은 `GeminiClient`를 쓴다
- **AWS Lambda** — 백엔드 코드가 실제로 실행되는 곳(서버를 직접 띄워두지
  않는 서버리스 환경)
- **AWS EventBridge** — 4일마다 정해진 시간에 Lambda를 깨우는 스케줄러
- **PostgreSQL (Supabase)** — 데이터 저장. `feed_sources`/`feed_items`/`feed_bots`
  테이블을 쓴다
- **React + TypeScript + Radix UI**(`@radix-ui/react-switch`) — FE "봇 글
  숨기기" 스위치

**만들고 검증하는 과정에서 쓴 도구**

- **`psql`** — 원격 DB에 직접 붙어 마이그레이션 SQL을 실행 (로컬에 없어서
  `brew install libpq`로 새로 설치)
- **AWS CLI**(`aws lambda invoke`, `aws events put-rule` 등) — 배포된 Lambda를
  수동으로 한 번 실행해 검증, EventBridge 스케줄 룰 생성
- **`gh` CLI** — GitHub PR 생성·머지
- **Playwright** — 실제 브라우저를 headless로 띄워 FE 스위치 동작을 자동으로
  확인(초기 노출 → 토글 → 새로고침·재진입 유지 → 모바일 레이아웃). 이 스위치는
  2026-09-06부터 URL 파라미터가 아니라 기기별 localStorage 설정으로 영속화된다
  (FE `CHANGELOG.md`의 `post` "봇 글 숨기기" 항목 참고)
- **GitHub Actions** — merge 시 자동 빌드·배포. 기존에 있던 파이프라인을
  그대로 탔고 새로 만들지 않았다

## 4. 왜 만들었나

Link-Sphere는 사용자가 링크를 직접 등록해야만 피드가 채워진다. 서비스 초기라
콘텐츠가 비어 있으면 신규 방문자에게 보여줄 게 없고, 기존 사용자도 다시 들어올
이유가 없다.

봇 계정이 큐레이션된 출처를 자동 수집해 공개 게시글로 등록하도록 했다. 처음에는 `링크봇` 하나가 개발 블로그만 읽었고,
2026-12-23에 서로 다른 관심사를 가진 사용자처럼 보이도록 `프론트봇`과 `일상봇`을 더하고 출처를 유튜브와 음악까지 넓혔다. 등록된 글은 사람이 올린 글과 완전히 동일한 경로 — SSRF 검증,
크롤링, AI 요약·태그·카테고리 자동 분류 — 를 그대로 거친다.

> 2026-09-06 정정: 초기엔 매일 수집했으나, 정렬이 `created_at DESC` 단독인
> 메인 피드에서 봇 배치가 사용자 글을 첫 페이지 밖으로 밀어내는 문제가 확인돼
> 4일 1회·배치당 5건으로 낮췄다(§8, §12).

**수집 대상을 고르는 방식**을 임의 사이트 스크래핑이 아니라 RSS/Atom으로 한정했다.
RSS는 발행자가 배포를 명시적으로 허용한 채널이라, 같은 목적을 저작권 문제 없이
달성한다(등록된 개별 링크는 사람이 등록할 때와 동일하게 크롤링한다 — 1장 참고).
유튜브도 화면을 긁지 않고 공식 API로만 읽는다.

## 5. 구조 — 3단계로 나눈 이유

켜진 출처 27곳을 fetch하는 것과 새 글을 하나하나 크롤링하는 것을 한 번의 Lambda 호출
안에서 다 처리하면 120초 타임아웃을 넘긴다(`docs/AI-ASYNC-PROCESSING.md`가 같은
제약으로 self-invoke를 도입한 선례). 그래서 동일한 shape로 쪼갰다(각 단계에서
무엇을 가져오는지는 1장 순서도, 아래는 Lambda 경계·페이로드 관점).

```
EventBridge cron(0 22 */4 * ? *)   # UTC 22:00 = KST 07:00, 4일마다
        │  {"linksphereJob":"feed-crawl"}
[Stage A] FeedCrawlService.collectAndDispatch()
  · feed_sources(enabled=true) 순회(매번 순서 셔플), 소스당 최근 14일 글 최대 5건
  · FeedUrlNormalizer로 정규화 → feed_items에 이미 있는 URL 제외
  · GeminiClient.selectFeedItems 1회 → 봇마다 관심사에 맞는 후보
  · 소스당 1건, 봇당 2건, 전체 5건으로 자르고 봇마다 self-invoke 1회(최대 3회)
        │  {"linksphereJob":"feed-item","event":{"botId":"…","items":[…최대 2건…]}}
[Stage B] FeedCrawlService.processFeedItemAll(event)
  · 항목마다 원문을 먼저 읽는다(FeedItemProcessor.prefetch, 트랜잭션 없음)
  · 항목마다 독립 트랜잭션 — feed_items claim → PostService.createPost(botId, ..., 읽은 원문)
        │
[Stage C] "ai-analysis"  ← 기존 경로, 코드 변경 없음 (요약·태그·카테고리 저장 뒤
                             임베딩 생성·저장까지 포함, docs/AI-ASYNC-PROCESSING.md §2 참고)
```

원문을 먼저 읽는 이유(2026-12-16): claim과 글 저장은 함께 커밋되거나 함께 되돌아가야 해서 한 트랜잭션인데, 그 안에서 외부 사이트를
읽으면 응답을 기다리는 내내 DB 연결을 쥔다. 그래서 봇이 트랜잭션 밖에서 읽고, 그 결과를 `createPost`에 직접 넘긴다(`prefetched`). 이미
claim된 주소는 읽지 않는다. 처음에는 10분 캐시(`link_previews`)로 전했지만, 2026-12-17부터 읽지 못한 결과는 캐시에 남지 않아 트랜잭션
안에서 다시 읽게 되므로 직접 넘긴다. 읽지 못했으면 지금처럼 피드의 제목과 본문으로 등록한다.

### 5.1 한 번에 최대 5건, 봇마다 하나로 넘기는 이유

신규 URL을 하나씩 개별 Lambda 호출로 넘기면(예: 15건 → 15개 동시 실행):

- Supabase 트랜잭션 풀러에 15개 클라이언트가 동시 접속한다(컨테이너마다 Hikari
  풀이 별개라 격리되지 않는다).
- 게시글 15개가 거의 동시에 커밋돼 AI 요약 잡도 15번 거의 동시에 발사된다 —
  Gemini 분당 호출 제한(RPM)을 곧바로 초과해 요약이 실패한다.

그래서 전체를 5건으로 막고 봇마다 하나로 묶어 넘긴다. 동시 실행은 많아야 봇 수(3)이고, 한 봇의 글은 순서대로 커밋돼 AI 잡도
시간축에 퍼진다. 부수 효과: 넘긴 일이 타임아웃돼 Lambda가 자동 재시도해도, 이미 claim된 항목은 즉시 skip되어 남은 항목만 이어서
처리된다. 배포 후 `ai_status = FAILED` 비율이 높으면(Gemini RPM 초과 신호) 전체 발행량을 줄인다(`docs/DEPLOY.md` 8장).

> 2026-12-23 전에는 봇이 하나라 5건씩 잘라(`CHUNK_SIZE`) 넘겼다. 봇마다 최대 2건이 되면서 자를 일이 없어져 지웠다.

### 5.2 AI로 고르는 규칙

봇마다 출처를 나누는 것만으로는 관심사가 맞지 않는다. 예를 들어 우아한테크 채널에는 프론트엔드와 백엔드 영상이 함께 올라온다. 그래서
모든 봇의 후보 제목을 한 번에 Gemini에 보내고 봇마다 맞는 번호를 받는다.

- **나누기**: 봇마다 한 건씩 먼저 담고 남은 두 자리를 둘째 글로 채운다. 봇 순서는 매번 섞어 같은 봇의 둘째 글이 늘 잘리지 않게 한다.
- **실패하면 올리지 않는다**: AI 호출이 실패하거나 답이 깨지면 글을 올리지 않고 예외를 던진다. Lambda가 최대 2번 다시 실행한다. 최신
  글로 대신 올리면 관심사와 무관한 글이 섞인다. 중복은 원장이 막는다.
- **제목은 자료로만 넘긴다**: 제목은 누가 썼는지 모르는 외부 글이라 지시문과 나눠 JSON으로 보내고, 답은 우리가 준 번호만 받는다. 제목에
  숨은 지시에 속아도 우리가 정한 출처의 다른 글이 뽑히는 데 그친다(`docs/AI-ASYNC-PROCESSING.md` §7과 같은 방식).
- **날짜**: 14일이 지난 글은 뺀다. 실행 간격이 4일이라 새 글은 세 번쯤 후보가 된다. 날짜가 없는 피드(요즘IT)는 얼마나 오래됐는지 알 수
  없어 맨 앞 글만 본다.
- **쇼츠**: API가 쇼츠인지 알려 주지 않아 길이가 180초 이하면 뺀다. 3분이 안 되는 일반 영상도 함께 빠진다. 예정된 방송은 길이가 0이라
  빠진다.

## 6. 데이터 모델 — `feed_bots` / `feed_sources` / `feed_items`

이 기능의 테이블 3개. 정본 DDL은 여기 옮겨적지 않는다 — 실제 컬럼·제약은
[`create_feed_sources.sql`](../src/main/resources/sql/create_feed_sources.sql)과
[`V12__create_feed_bots.sql`](../src/main/resources/db/migration/V12__create_feed_bots.sql)·[`V13__assign_feed_sources_to_bots.sql`](../src/main/resources/db/migration/V13__assign_feed_sources_to_bots.sql)을
확인한다. 여기서는 각 컬럼이 **왜 있는지**만 설명한다.

**`feed_bots`** — **"누가 올릴까"**. 봇 하나가 한 행이다. `members.is_bot`이 참이어도 여기 없으면 글을 올리지 않는다.

| 컬럼 | 역할 |
| --- | --- |
| `member_id` | 글을 올릴 봇 회원 |
| `topic` | 관심사. 이 문장을 그대로 AI에 보낸다. 관리자 API로 고치며(1~300자) 다음 실행부터 적용된다 |

**`feed_sources`** — **"어디서 가져올까"** 목록. 소스 하나가 블로그나 유튜브 채널 하나.

| 컬럼 | 역할 |
| --- | --- |
| `name` | 로그·문서에 찍히는 표시명(예: "우아한형제들 기술블로그") |
| `url` | RSS/Atom 주소. 유튜브 채널은 `https://www.youtube.com/channel/<채널 ID>`로 저장한다(수집은 `@이름` 주소를 읽지 못한다. 관리자 API가 채널 ID로 바꿔 저장한다). `uk_feed_sources_url`로 중복 등록 방지 |
| `bot_id` | 이 출처의 글을 올리는 봇. 출처 하나는 봇 하나에만 속한다 |
| `enabled` | `false`면 Stage A 순회에서 제외 — 소스 일시중단에 씀 |
| `created_at` | 등록한 시각. 출처를 고쳐도 그대로다 |
| `last_fetched_at` | 마지막으로 읽는 데 **성공한** 시각. 실패해도 그대로 남아 언제까지 읽혔는지 알 수 있다 |
| `last_error` / `last_error_at` | 마지막 실패 사유와 그 시각. 성공하면 둘 다 비운다. 우아한형제들의 403 차단이 여기 기록된다(§10). 시각 칸은 2026-12-24에 더해서 그 전의 실패는 시각이 비어 있다 |

주소를 바꾸면 위 세 칸을 모두 비운다. 수집은 이 세 칸만 UPDATE로 적고, 그 사이 주소가 바뀌었으면 적지 않는다(`FeedSourceRepository.markFetched`·`markFetchFailed`,
2026-12-24). 그 전처럼 읽어 둔 엔티티를 `save`하면 줄 전체를 쓰므로, 수집하는 몇십 초 사이에 관리자가 끈 출처가 다시 켜지고 지운 출처가
되살아난다(재현은 `FeedCrawlResultIntegrationTest`).

**`feed_items`** — **"이미 가져온 적 있나"를 판정하는 원장(ledger)**. 게시글이
아니다 — 게시글 자체는 `posts` 테이블에 있고, `feed_items`는 봇이 그 URL을 이미
처리했는지만 기억한다.

| 컬럼 | 역할 |
| --- | --- |
| `normalized_url` | 중복 판정 키. `uk_feed_items_normalized_url`로 UNIQUE — Stage B의 claim(§13)이 여기 기댄다 |
| `source_id` | 어느 피드에서 왔는지. 소스가 삭제되면 `NULL`(`ON DELETE SET NULL`). 그래서 출처를 지우면 그 글이 어느 출처에서 왔는지는 알 수 없게 된다 |
| `post_id` | 실제로 만들어진 게시글. **nullable** — claim 시점엔 아직 게시글이 없어 `NULL`로 넣고, `createPost` 성공 후 채운다(attachPost, §11). 게시글이 관리자에 의해 삭제돼도 이 행은 `NULL`로 남아 **재수집을 막는다**(§7) |

`normalized_url`은 **판정 키 전용**이다 — `FeedUrlNormalizer`가 만든 값이고,
실제 `posts.url` 저장과 크롤링 요청에는 항상 원본 URL을 그대로 쓴다
(`FeedUrlNormalizer.kt` 클래스 주석 근거). 그래서 이 정규화는 다소 공격적이어도
안전하다 — 틀려도 "중복 판정을 못 할 뿐"이지 잘못된 URL을 등록하지 않는다.

왜 이 원장이 `posts` 테이블과 분리돼 있는지는 §7에서 다룬다.

## 7. 중복 방지 — `posts.url`을 건드리지 않은 이유

봇이 같은 글을 실행마다 다시 수집하면 안 되지만, 기존 게시글 URL 컬럼(`posts.url`)에는
unique 제약을 걸지 않았다:

1. **실 DB에 이미 중복이 있었다.** 확인 쿼리(`SELECT url, COUNT(*) ... HAVING COUNT(*) > 1`)
   실행 결과 스택오버플로 링크 1건이 7명에게 등록돼 있는 등 5건이 나왔다 —
   제약을 걸면 마이그레이션 자체가 즉시 실패했을 것이다.
2. **서비스 본질을 깬다.** A와 B가 같은 좋은 글을 각자 등록하는 건 정상 동작이고
   `PostService.createPost`가 지금 이를 허용한다.

대신 봇 전용 원장 테이블 `feed_items`를 새로 만들어 **거기에만** unique를 걸었다
(정규화된 URL 기준, §6). 사람 사용자의 동작은 한 줄도 바뀌지 않는다. `post_id`는
nullable + `ON DELETE SET NULL`로 둬서, 봇 글을 관리자가 지워도 원장은 남아
재수집되지 않는다.

## 8. 운영 파라미터

"몇 시에, 몇 번, 몇 개씩 도는지" 한눈에 보는 표. 코드 값은 파일 위치까지 명시한다.

| 파라미터 | 값 | 실제 위치 |
| --- | --- | --- |
| 실행 주기 | 4일마다 UTC 22:00 (KST 오전 7시) | **AWS EventBridge 룰 자체** (`link-sphere-feed-crawl`, `cron(0 22 */4 * ? *)`) — 이 레포 안 어떤 파일에도 이 cron 표현식을 담은 "설정 파일"은 없다. 값은 비공개 저장소 `link-sphere-infra`의 CDK 코드(`FeedCrawlRule`)에 있고, 그 저장소에 PR을 올려 바꾼다(2026-11-06부터, `docs/DEPLOY.md` 8장). **이 룰은 봇 전용이 아니다** — 같은 룰에 `account-purge`(회원탈퇴 14일 유예 정리)·`orphan-image-gc`(고아 이미지 정리)·`youtube-refresh`(유튜브 정보 새로 확인) 타겟도 붙어 있다([`docs/ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md), [`docs/YOUTUBE-DATA.md`](./YOUTUBE-DATA.md) 참고) |
| 소스당 후보 수 | 5 | `FeedCrawlService.kt:33` `MAX_CANDIDATES_PER_SOURCE`. 올리는 것은 소스당 1건이다 |
| 봇당 최대 건수 | 2 | `FeedCrawlService.kt:34` `MAX_ITEMS_PER_BOT` |
| 전체 최대 건수 | 5 | `FeedCrawlService.kt:35` `MAX_ITEMS_TOTAL` |
| 후보로 보는 기간 | 14일 | `FeedCrawlService.kt:38` `MAX_ENTRY_AGE` |
| 출처를 읽는 마감 | 50,000ms | `FeedCrawlService.kt:41` `COLLECT_DEADLINE_MILLIS` — 뒤이은 AI 호출(모델 둘, 각각 최대 25초)까지 Lambda 120초 안에 끝나게 다른 배치의 90초보다 짧다 |
| 출처 하나, 원문 하나를 읽는 시간 | 요청 하나 5초, 넘어간 주소까지 합쳐 10초 | `UrlMetadataExtractor.kt` `REQUEST_TIMEOUT_MILLIS`·`TOTAL_TIMEOUT_MILLIS` |
| AI로 고르기 읽기 제한 시간 | 20초 | `GeminiClient.kt:53` |
| 유튜브에서 빼는 길이 | 180초 이하 | `YoutubeVideoClient.kt:217` `MAX_SHORTS_DURATION` |
| 봇과 관심사(3명) | `feed_bots` 테이블 | DB. 관심사는 관리자 API로 고친다(재배포 불필요) |
| 피드 소스 목록(28개, 1개 비활성) | `feed_sources` 테이블 | DB (`sql/create_feed_sources.sql`과 `V13`이 시딩 기록 — 그 뒤의 추가·수정·삭제는 관리자 API로 한다, 재배포 불필요) |
| 크롤링 본문 최소 길이 | 1,000자 | `UrlMetadataExtractor.kt` `MIN_PAGE_CONTENT_LENGTH` — 이 밑이면 네비·푸터 같은 껍데기로 보고 본문으로 쓰지 않는다. JSON-LD `articleBody`·설명, og:description(40자 이상)에서도 못 얻으면 `null`이 돼 RSS 본문 폴백으로 넘긴다(`docs/AI-ASYNC-PROCESSING.md` §5.5) |
| 메타 설명(og:description 등) 최소 길이 | 40자 | `UrlMetadataExtractor.kt` `MIN_META_DESCRIPTION_LENGTH` |
| 제목 최대 길이 | 300자 | `LinkPreviewLimits.kt` `MAX_TITLE_LENGTH` — 피드에서 읽은 제목(`FeedParser`)과 원문 페이지의 제목(`UrlMetadataExtractor.extract`)에 함께 쓴다. 넘으면 끝에 `…`를 붙여 300자로 줄인다 |
| 설명 최대 길이 | 1,000자 | `LinkPreviewLimits.kt` `MAX_DESCRIPTION_LENGTH` — 넘으면 제목처럼 줄인다 |
| 그림 주소 최대 길이 | 2,048자 | `LinkPreviewLimits.kt` `MAX_IMAGE_URL_LENGTH` — 자르면 열리지 않으므로 넘으면 그림이 없는 글로 저장한다 |
| 크롤링 응답 최대 바이트 | 4MB | `UrlMetadataExtractor.kt` `safeConnect`의 `.maxBodySize(...)` — gzip 해제 후 바이트 기준 |
| 크롤링 요청 언어 | `ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7` | `UrlMetadataExtractor.kt` `safeConnect`의 `Accept-Language` 헤더 — Lambda가 도쿄 IP라 이게 없으면 IP로 지역을 판별하는 사이트가 일본어판을 내려준다(`docs/AI-ASYNC-PROCESSING.md` §5.9) |

코드 값들은 `private const val` 컴패니언 오브젝트 상수로, 이미 있는
`LambdaHandler.kt`의 `WARMUP_PATHS`/`WARMUP_ITERATIONS`와 같은 스타일이다 — 이
레포는 이런 운영 튜닝값을 `application.yml`로 빼지 않고 코드 상수로 두는 게
기존 관례라 이번에도 그대로 따랐다.

**EventBridge 값을 바꾸려면**: 비공개 저장소 `link-sphere-infra`의 `FeedCrawlRule` 일정을 고쳐
PR을 올린다. 병합하면 시험 단계를 거쳐 운영에 적용된다. `aws events put-rule`을 직접 실행하면
코드와 실제가 달라져 다음 인프라 배포가 멈춘다(2026-11-06부터).

> ⚠️ 이 룰의 스케줄(`cron(0 22 */4 * ? *)`)을 바꾸면 **같은 룰의 다른 잡
> 주기도 함께 바뀐다** — `link-sphere-feed-crawl` 룰에는 `feed-crawl`·`account-purge`·
> `orphan-image-gc`·`youtube-refresh` 타겟이 함께 붙어 있다(전용 EventBridge 룰이 아니다,
> [`docs/ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md) 참고). 주기를 늘리면
> 탈퇴 유예가 만료된 계정이 실제 퍼지되기까지의 최대 지연과 고아 이미지 정리가 늦어지고,
> 유튜브 정보를 30일 안에 새로 확인하는 횟수도 줄어든다([`docs/YOUTUBE-DATA.md`](./YOUTUBE-DATA.md) §7).

**`cron(0 22 */4 * ? *)`의 트레이드오프**: day-of-month에 `*/4`를 쓰면 매월
1·5·9·13·17·21·25·29일에 실행되므로 월 경계(예: 1/29 → 2/1)에서 실제 간격이
3~4일로 흔들린다. 대안인 `rate(4 days)`는 정확히 4일 간격이지만 실행 시각이
룰을 만든 시점에 고정돼 KST 07:00을 유지할 수 없다 — 시각 고정을 우선해 cron을
택했다.

**2026-09-06 발행 주기 축소 결정 배경**: 메인 피드 정렬이 `created_at DESC`
단독(`PostRepositoryImpl.kt`)이고 페이지 크기가 10(`POST_PAGE_SIZE`)이라, 하루치
배치가 한꺼번에 올라오면 사용자가 올린 글이 첫 페이지 밖으로 밀려났다. 이 변경의
목적은 **DB 용량 절감이 아니다** — 봇 글은 `og:image`를 외부 URL 문자열로만
저장해 Supabase Storage를 쓰지 않고, 실측 결과 전체 게시글 데이터가 400KB
미만이라 Free 플랜 500MB 한도에 비하면 무시할 수준이다. 순전히 "봇 배치가 사람
글을 밀어내는 빈도와 크기"를 줄이는 게 목적이라, 주기만 늘리고 상한(`MAX_ITEMS_TOTAL`)을
그대로 두면 배치 크기가 오히려 커져 역효과가 난다는 점에 유의한다.

## 9. 코드 지도와 자주 하는 수정

순서도(1장)의 단계와 실제 파일의 대응:

| 단계 | 파일 |
| --- | --- |
| Stage A 진입 · Lambda 잡 분기 | `LambdaHandler.kt` → `global/job/JobRunner.kt` — `JobRunner`가 페이로드의 `linksphereJob` 값으로 분기. 이 표는 RSS 봇이 쓰는 값(`feed-crawl`/`feed-item`/`ai-analysis`)만 다룬다 — 전체 값은 [BE-ARCHITECTURE.md](./BE-ARCHITECTURE.md) §1 잡 표 참고 |
| Stage A 본체 | `domain/feed/FeedCrawlService.kt` |
| RSS/Atom 파싱, 유튜브 주소 구분 | `domain/feed/FeedParser.kt` |
| 유튜브 채널의 새 영상 | `infra/youtube/YoutubeVideoClient.kt` `findRecentVideos` |
| AI로 고르기 | `infra/ai/GeminiClient.kt` `selectFeedItems`, 지시문과 답 형식은 `GeminiPrompts.kt` |
| 관리자 API(출처·관심사 관리) | `domain/feed/FeedAdminController.kt` → `FeedAdminService.kt`, 추가·수정의 저장은 `FeedSourceWriteProcessor.kt` |
| 관리자가 넣은 주소에서 피드·채널 찾기 | `domain/feed/FeedDetector.kt`, 유튜브 채널은 `YoutubeVideoClient.findChannel` |
| 중복 판정 키 생성 | `domain/feed/FeedUrlNormalizer.kt` |
| self-invoke 페이로드 조립 | `global/job/JobPublisher.kt`(`JobMessage`) → `infra/aws/LambdaJobPublisher.kt` → `infra/aws/LambdaSelfInvoker.kt`(AWS Lambda Invoke API 호출). 받는 쪽은 `domain/feed/FeedItemJobHandler.kt` |
| Stage B 본체(원문 미리 읽기 → claim → createPost) | `domain/feed/FeedItemProcessor.kt` |
| 테이블 엔티티·쿼리 | `domain/feed/TableFeedBot.kt`/`TableFeedSource.kt`/`TableFeedItem.kt`, `FeedBotRepository.kt`/`FeedSourceRepository.kt`/`FeedItemRepository.kt` |
| 로컬 E2E 실행 도구 | `tools/FeedCrawlRunner.kt` |
| AI 요약 백필(로컬 1회성) | `tools/PostAIBackfillRunner.kt` — 대상 조건·원인은 [AI-ASYNC-PROCESSING.md](./AI-ASYNC-PROCESSING.md) 5.4절 참고 |
| 테스트 | `src/test/kotlin/.../domain/feed/` — `FeedCrawlServiceTest`·`FeedItemProcessorTest`·`FeedItemTransactionIntegrationTest`·`FeedParserTest`·`FeedUrlNormalizerTest`·`FeedBotMigrationIntegrationTest`·`FeedCrawlResultIntegrationTest`, 관리자 API는 `FeedDetectorTest`·`FeedAdminIntegrationTest`·`FeedAdminSecurityTest`. 고르기와 유튜브 요청은 `GeminiClientHttpTest`·`YoutubeVideoClientHttpTest` |
| 스키마·시딩 | `src/main/resources/sql/create_feed_sources.sql`(최초), `src/main/resources/db/migration/V12`·`V13`(봇 3명과 새 출처), `V19`(관리자 기록의 종류와 `source_id` 색인), `V20`(실패한 시각), `V41`(봇의 프로필 사진) |

전체 파일 트리는 [`README.md`](../README.md)의 `domain/feed/` 절 참고 — 여기서는
중복하지 않는다.

자주 하는 수정:

| 하고 싶은 것 | 방법 |
| --- | --- |
| 피드 소스 추가·수정·일시중단·삭제 | 관리자 API(아래). 관리자 사이트의 "봇 관리" 화면용이다 — **재배포 불필요** |
| 봇의 관심사 변경 | 같은 관리자 API — **재배포 불필요** |
| 봇 새로 만들기 | 회원 계정이 필요해 번호 붙은 SQL로만 한다(`V12` 참고) |
| 봇의 프로필 사진 변경 | FE `public/bots/`에 새 이름으로 파일을 넣어 먼저 배포하고, 번호 붙은 SQL로 주소를 바꾼다(`V41` 참고). 같은 이름으로 덮으면 브라우저에 옛 사진이 남을 수 있다 |
| 실행 시각 변경 | `link-sphere-infra`의 `FeedCrawlRule` 일정을 고쳐 PR |
| 수집 건수 조정 | `FeedCrawlService`의 companion object 상수(§8 표) 수정 — 재배포 필요 |
| 특정 글 재수집 강제 | 옛 글이 남아 있으면 먼저 지운 뒤(봇 등록은 중복 URL 검사를 타지 않아 같은 글이 하나 더 생긴다) `feed_items`에서 해당 `normalized_url` 행을 DELETE. 다음 실행에서 후보(14일 이내, 출처당 5개)에 들고 AI가 골라야 다시 올라온다 |
| 로컬에서 안전하게 돌려보기 | `./gradlew bootRun --args='--spring.profiles.active=secret,feed-crawl'` — dry-run이 기본(후보만 출력), `--commit`을 붙여야 실제로 게시글이 생성된다(`FeedCrawlRunner.kt`) |
| 테스트 실행 | `./gradlew test --tests '*Feed*'`. 지시문을 고쳤으면 진짜 모델로도 본다(`GEMINI_API_KEY`를 넣고 `./gradlew geminiLiveTest`) |
| 프로덕션에서 수동 1회 실행 | §10의 `aws lambda invoke` 커맨드를 CloudShell에서 실행(로컬 키에는 호출 권한이 없다) |

### 9.1 관리자 API

관리자 사이트로 로그인한 관리자만 부른다(권한은 [`docs/BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §5 "역할·권한"). 바꾼 일은 `admin_actions`에
한 행씩 남는다.

| 메서드와 경로 | 하는 일 |
| --- | --- |
| `GET /admin/feed` | 봇과 출처 전체. 출처마다 등록한 시각, 상태, 올린 글 수(지워진 글은 뺌)를 함께 준다 |
| `POST /admin/feed/source/check` | 주소를 읽어 저장될 주소, 이름, 최근 글 제목을 준다. 저장하지 않는다 |
| `POST /admin/feed/source` | 출처 추가 |
| `PUT /admin/feed/source/{id}` | 이름, 주소, 봇 수정. 주소가 그대로면 사이트를 읽지 않는다 |
| `PUT /admin/feed/source/{id}/enabled` | 켜기, 끄기 |
| `DELETE /admin/feed/source/{id}` | 삭제. 올린 글과 원장은 남아 같은 글을 다시 올리지 않는다 |
| `PUT /admin/feed/bot/{botId}/topic` | 관심사 수정 |

넣은 주소는 `FeedDetector`가 수집이 읽을 수 있는 주소로 바꾼다. 추가할 때와 주소를 고칠 때 서버가 매번 다시 확인하므로, 확인하지 않은
주소는 저장되지 않는다.

```mermaid
flowchart TD
  A["넣은 주소"] --> Y{"유튜브 주소인가"}
  Y -->|"/channel/UC… 또는 /@이름"| YA["유튜브 API로 채널과 최근 영상"]
  Y -->|"유튜브의 다른 주소"| N["FEED_NOT_DETECTED"]
  Y -->|"아니요"| R["주소 읽기 · safeConnect"]
  R -->|"접속 실패 · 400 이상"| U["FEED_UNREACHABLE"]
  R --> F{"피드인가"}
  F -->|"아니요"| L["페이지에 적힌 첫 피드 주소를 한 번만 더 읽기"]
  L -->|"없거나 피드가 아님"| N
  F -->|"예"| E{"글이 있나"}
  L -->|"피드"| E
  YA -->|"API 실패"| U
  YA -->|"그런 채널이 없음"| N
  YA --> E
  E -->|"없음 · 3분 넘는 영상 없음"| M["FEED_EMPTY"]
  E -->|"있음"| OK["저장할 주소 · 이름 · 최근 글 제목"]
```

- **내부망 주소**: 넣은 주소, 페이지에 적힌 주소, 옮겨 간 주소를 모두 `SafeUrlValidator`가 검사한다. 회원이 링크를 올릴 때와 같은 검사다.
  관리자가 정하는 임의의 주소라 허용 목록을 둘 수 없어 내부 주소를 막는 쪽을 쓴다(KISA
  [소프트웨어 보안약점 진단가이드](https://www.kisa.or.kr/2060204/form?postSeq=9) 2021.11, "서버사이드 요청 위조").
- **페이지에 피드 주소가 없으면** 추측해 찾지 않는다(`/feed`, `/rss` 등). 피드 주소를 직접 넣는다.

## 10. 검증 (실제 프로덕션)

> 아래는 2026-09-03, 봇이 하나였을 때의 기록이다.

배포 후 EventBridge 룰을 만들기 전, prod Lambda에 Stage A를 직접 트리거했다:

```bash
aws lambda invoke --function-name link-sphere-api:prod --log-type Tail \
  --payload fileb://feed-event.json out.json --query 'LogResult' --output text | base64 -d
```

```
2026-09-03T08:48:55.129Z WARN  [FeedCrawl] 피드 fetch 실패 - 우아한형제들 기술블로그: HTTP 403
2026-09-03T08:48:58.037Z INFO  [FeedCrawl] 후보가 모두 이미 수집된 URL - 종료
REPORT Duration: 4136.29 ms  Billed Duration: 4137 ms  Memory Size: 2048 MB
```

- 4.1초 만에 완료 (90초 deadline guard, 120초 Lambda 타임아웃에 여유)
- 우아한형제들만 크롤러 UA를 차단(403) — 소스별 `runCatching` 격리 덕에 나머지
  8개 소스는 영향 없음
- 로컬 검증 때 만든 15건이 실제 운영 환경에서도 전부 정상적으로 중복 제외됨
  (`feed_items`/봇 게시글 카운트 그대로 15/15 유지)

## 11. 시행착오 — `attachPost`가 flush 없이 실행되던 문제

### 11.1 증상

로컬 E2E 검증(`FeedCrawlRunner --commit`) 첫 실행에서 후보 14건이 **전부** 실패했다:

```
ERROR: insert or update on table "feed_items" violates foreign key constraint "fk_feed_items_post"
  Detail: Key (post_id)=(6b4dd5f2-...) is not present in table "posts".
```

`feed_items`/`posts` 카운트를 다시 확인해보니 둘 다 0 — claim한 원장 행까지
포함해 트랜잭션 전체가 롤백돼 있었다.

### 11.2 원인

`FeedItemProcessor.processFeedItem`은 한 트랜잭션 안에서 (1) `PostService.createPost`로
새 `TablePost`를 만들고, (2) `FeedItemRepository.attachPost`(`@Modifying` JPQL
`UPDATE`)로 방금 만든 postId를 `feed_items`에 채워 넣는다.

문제는 `@Modifying` 쿼리가 JDBC로 **직접** 나간다는 것이다 — Hibernate의
영속성 컨텍스트(dirty-checking 기반 flush 큐)를 거치지 않는다. `createPost`가
만든 `TablePost`의 실제 `INSERT` 문은 (1)의 `save()` 호출 시점이 아니라 다음
flush 시점까지 지연돼 있었는데, (2)의 `attachPost`가 그 flush보다 먼저 DB에
도달해 존재하지 않는 `post_id`를 참조하는 `UPDATE`를 실행한 것이다.

### 11.3 수정

```kotlin
@Modifying(flushAutomatically = true)
@Query("UPDATE TableFeedItem f SET f.postId = :postId WHERE f.id = :id")
fun attachPost(@Param("id") id: UUID, @Param("postId") postId: UUID)
```

`flushAutomatically = true`가 이 `UPDATE`를 실행하기 직전에 영속성 컨텍스트를
강제로 flush시켜, 대기 중이던 `Post` INSERT가 먼저 DB에 반영되게 한다.

### 11.4 재검증

수정 후 재실행 — 14건 전부 성공. 곧바로 같은 잡을 한 번 더 실행해 멱등성도
확인했다: 기존 URL은 정상적으로 skip되고, 그사이 GeekNews에 새로 올라온 글
1건만 추가로 처리됐다(`totalElements` 14 → 15).

이 버그는 로컬에서만 재현된 게 아니다. 만약 발견 못 하고 그대로 배포했다면,
실제 Lambda 환경에서도 동일한 순서로 같은 예외가 나 **봇 글이 하나도 등록되지
않았을 것**이다 — Lambda self-invoke의 트랜잭션 경계와 `@Modifying` 쿼리의
flush 미보장이 겹치는, 로컬/운영 환경 차이가 아니라 순수하게 코드 로직의 문제였다.

## 12. 남은 것

- ~~네이버 D2 피드의 실제 접근 가능 여부 미확인~~ → 2026-09-06 재확인 결과 정상,
  `sql/update_feed_sources_availability.sql`로 활성화함
- ~~우아한형제들 기술블로그 403~~ → 2026-09-06 확인 결과 Lambda(AWS IP 대역)에서
  피드 fetch 자체가 403이라 비활성화함(User-Agent 문제가 아니라 IP 차단으로
  보임, 재시도할 필요 없음). 정정(2026-09-27): 이 차단은 RSS 경로만 막았을 뿐,
  같은 도메인을 **사용자가 직접 등록**하는 경로(`POST /post`)는 이 지식이
  적용되지 않아 그대로 재발했다. 무료 공개 프록시로 우회하는 시도가 있었으나
  되돌려졌다 — [AI-ASYNC-PROCESSING.md 5.10절](./AI-ASYNC-PROCESSING.md) 참고.
  이 피드 소스 자체는 여전히 비활성 상태로 둔다.
- GeekNews 항목 링크가 원문이 아니라 토론 페이지(`news.hada.io/topic?id=...`)인
  점 — 그대로 둘지는 실제 등록 결과를 더 보고 판단
- Lambda 비동기(Event) 호출이 DLQ 없이 실패해 `ai_status=PENDING`이 영구히
  남는 문제는 RSS 봇에 국한되지 않는 AI 파이프라인 공통 이슈다 — 원인은
  [AI-ASYNC-PROCESSING.md](./AI-ASYNC-PROCESSING.md) 5.2절, 백필 절차는 5.4절,
  재발 방지 과제는 5.11절 참고
- 유튜브 API로 받은 데이터를 30일 안에 새로 받거나 지우는 일은 잡 `youtube-refresh`가 맡는다(2026-12-26 추가). 봇과 회원의 글을 함께
  다룬다([YOUTUBE-DATA.md](./YOUTUBE-DATA.md))
- 음악 영상은 말이 적어 AI 요약이 비는 글이 많을 수 있다. 실제로 올라온 뒤에 비율을 본다
- 발행량을 4일 1회·소스당 1건으로 줄인 것(2026-09-06)의 부작용: GeekNews처럼 하루 10건 넘게 발행하는 소스는 4일치 중 많아야
  1건만 올라온다. 후보도 앞의 5건뿐이라 그 창을 벗어난 글은 영영 누락된다. 발행량을 줄이기로 한 결정의 의도된 결과다

## 13. 용어 사전

- **원장(ledger)** — `feed_items` 테이블을 가리키는 표현. 게시글 자체가 아니라
  "이 URL을 이미 처리했다"는 사실만 기록하는 장부(§6)
- **claim** — `INSERT ... ON CONFLICT DO NOTHING`으로 원장 행을 먼저 선점하는 것.
  반환값이 0이면 이미 다른 실행이 처리했다는 뜻이라 그 자리에서 skip한다(멱등성의
  핵심 장치)
- **정규화 URL(normalized URL)** — `FeedUrlNormalizer`가 만드는, 중복 판정에만
  쓰는 URL 형태(호스트 소문자화, `www.` 제거, 추적 파라미터 제거 등). 실제 저장·
  크롤링에는 쓰지 않는다(§6)
- **self-invoke** — Lambda가 처리 도중 자기 자신을 다시 호출해 나머지 작업을
  넘기는 패턴. 120초 타임아웃을 우회하는 이 레포의 관례(`docs/AI-ASYNC-PROCESSING.md`)
- **`linksphereJob`** — self-invoke 페이로드에 담기는 마커 필드. `JobRunner`가
  이 값으로 어느 Stage를 실행할지 분기한다. RSS 봇이 쓰는 값은
  `feed-crawl`/`feed-item`/`ai-analysis`이고, 이 레포 전체에는 그 외의 값도 있다
  ([BE-ARCHITECTURE.md](./BE-ARCHITECTURE.md) §1, 이 문서 범위 밖)
- **Stage A / B / C** — 이 문서에서 편의상 붙인 이름. 코드에는 "Stage"라는 이름의
  클래스나 상수가 없다 — 발견(RSS·유튜브, AI로 고르기)/등록(크롤링)/분석(AI)의 3단계를 가리킨다
- **`ai_status`** — `posts` 테이블의 AI 분석 진행 상태(`NONE`/`PENDING`/`COMPLETED`/`FAILED`).
  봇 글도 사람 글과 동일한 값을 쓴다. `COMPLETED`라고 해서 `ai_summary`가 항상
  채워져 있는 건 아니다([AI-ASYNC-PROCESSING.md](./AI-ASYNC-PROCESSING.md) 5.1절)
- **deadline guard** — Stage A가 출처를 50초(§8)까지만 읽고 남은 출처를 다음 실행으로 미루는 안전장치.
  뒤이은 AI 호출까지 Lambda의 120초 타임아웃 안에 들어오게 잡은 값
- **`prod` alias** — 배포된 Lambda 함수의 프로덕션 버전을 가리키는 별칭. §10의
  수동 검증이 이 alias를 대상으로 실행됐다
- **RPM** — Requests Per Minute. Gemini API의 분당 호출 제한(§5.1)

## 관련 문서

- [`docs/DEPLOY.md`](./DEPLOY.md) 8장 — EventBridge 룰 설정 절차
- [`docs/AI-ASYNC-PROCESSING.md`](./AI-ASYNC-PROCESSING.md) — 이번에 재사용한
  self-invoke 패턴의 원형
- [`CHANGELOG.md`](../CHANGELOG.md) — 버전별 변경 요약
