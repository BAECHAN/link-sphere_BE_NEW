# Link-Sphere BE — 게시글 AI 분석 비동기화 (2026-08-01)

> 마지막 검토: 2027-01-03 (§3의 IAM 예시, §5.3의 게이트 설명, §5.7의 호출 순서, §7.3의 호출 횟수만 고침). 2027-01-02 (§5.7의 링크만 고침). 2026-12-28 (`PostWriteProcessor.kt` 줄 번호만 고침). 2026-12-27 (§5.11의 크롤링 시간 설명과 줄 번호만 고침). 2026-12-24 (§5.11에 분석할 때마다 남기는 기록을 더함). 같은 날 앞서 (§5.11만 고침 — 글마다 상태와 이유를 남기고 다시 맡길 수 있는 글을 넓힘). 2026-12-23 (`PostWriteProcessor.kt` 줄 번호만 고침). 같은 날 앞서 (§5.4의 조회 함수 이름과 §5.7의 줄 번호만 고침 — 봇이 셋이 됨). 같은 날 앞서 (§5.11만 고침 — 관리자가 화면에서 다시 맡기는 길을 더함). 2026-12-21 (§6.4의 검색어 임베딩 줄만 고침 — 그대로 두기로 함). 같은 날 앞서 (이벤트와 받는 함수의 이름만 고침 — `PostContentCrawledEvent`, `onPostContentCrawled`). 같은 날 앞서 (§2·§4·§5.4·§6의 함수 이름만 고침 — AI 분석 함수의 이름이 `analyzePost`로 바뀜). 2026-12-20 (Spring Boot 4 이동: YouTube 본문 추출의 JSON 읽는 법과 `UrlMetadataExtractor.kt` 줄 번호만 고침). 2026-12-20 (§5.7 설정 표의 YouTube 키가 있는 자리만 고침). 2026-12-17 (§2의 미리보기 캐시 설명과 `UrlMetadataExtractor.kt` 줄 번호만 고침 — 읽지 못한 결과는 보관하지 않음). 2026-12-16 (§2의 흐름도와 §7.2 "검사" 행만 고치고 §6.5를 더함 — 카테고리 분류가 실패해도 요약을 저장함). 2026-12-16 (§7.2·§7.3을 고치고 §7.4를 더함 — 요약을 항상 한국어로 쓰게 함). 2026-12-16 (§6.4의 크롤링·카테고리 항목과 YouTube 본문 흐름 그림의 줄 번호만 고침 — 크롤링하는 동안 DB 연결을 놓음). 2026-12-16 (§7을 더하고 옛 §7 교훈은 §8이 됨, §2의 프롬프트 설명과 §5.1의 답 형식 설명을 맞춤 — 외부 글과 지시를 나누고 JSON으로 답을 받음). 2026-12-16 (§2의 흐름도·저장 설명만 고치고 §4.6·§6과 §7의 교훈 5번을 더함, 옛 §6 교훈은 §7이 됨 — 분석하는 사이의 글 수정을 덮지 않게 함). 2026-11-16 (§2의 발행·처리 클래스 이름, §2.2 로컬 환경 동작, §4.3의 처리기 코드만 고침 — 뒷일 전달을 `global/job`으로 옮김). 2026-11-15 (YouTube 본문 흐름 그림의 `PostService.kt` 줄 번호만 고침). 2026-11-11 (YouTube 본문 흐름 그림의 `PostService.kt` 줄 번호만 고침). 2026-11-10 (§2 내부 작업 분기 설명의 서빙 경로 이름만 고침). 이전 2026-11-04

## 1. 문제

`POST /post`는 크롤링 이후 Gemini 요약·카테고리 분류가 끝날 때까지 응답을 미룬 채
동기로 기다리는 구조였다(`PostAIService.onPostContentCrawled`,
`@TransactionalEventListener(AFTER_COMMIT)` + 동기 호출). 크롤링과 AI 처리 합산
시간이 CloudFront origin timeout(당시 30초, 2026-11-04 확인 값은 60초)을 넘기면 클라이언트는 504를 받지만, Lambda
자체는 계속 실행되어 게시글은 이미 DB에 커밋된 채 **응답만 유실**되는 문제가 있었다.

실제 사고 사례(2026-07-31 02:20~02:21 UTC, `postId b61c9b90...`):

| 시각 | 내용 |
| ---- | ---- |
| 02:20:36 | 크롤링·커밋 완료 |
| 02:20:36~02:20:46 | Gemini 요약 호출 (9.6초) |
| 02:20:46~02:21:11 | Gemini 카테고리 분류 호출 (**25.2초**, 비정상적으로 느림) |
| 02:21:12 | `ObjectOptimisticLockingFailureException` — 이 사이 사용자가 같은 post를 삭제함 |
| — | 전체 요청 소요 시간 **35.9초** — CloudFront 30초 한도를 넘겨 클라이언트는 504 수신 |

### 왜 처음부터 비동기로 만들지 않았는가

과거(`80d8861` → `55b2bcc` → `c9de0f5`)에 `@Async` + SSE로 비동기 처리를 구현한
적이 있다. `e23fa0e fix: Lambda 환경 안정성 개선` 커밋에서 의도적으로 되돌렸는데,
이유는 커밋 메시지에 명시돼 있다:

> Lambda는 `handleRequest()` 반환 후 컨테이너를 동결하므로 비동기 스레드가
> 완료되기 전에 AI 처리가 중단될 수 있음. 동기 처리로 변경해 POST /post 응답 전에
> AI 분석 완료 보장

`@Async`는 Spring `TaskExecutor`로 작업을 던지는데, 이 스레드는 **같은 Lambda
실행 환경(같은 컨테이너) 안의 또 다른 스레드**일 뿐이다. Lambda는 `handleRequest()`가
리턴하는 순간 그 컨테이너 전체(모든 스레드 포함)를 얼려버리므로, 백그라운드 스레드가
Gemini 응답을 기다리는 도중 그대로 멈춰버릴 수 있었다. SSE(`GET /post/ai-events`)도
같은 이유로 죽었다 — 커넥션을 열어두고 나중에 push하려면 컨테이너가 계속 살아있어야
하는데, 그 전제 자체가 깨진다.

## 2. 해결 방향 — Lambda self-invoke

> **2026-10-03 추가**: 등록·수정의 크롤링은 이제 "캐시 우선"이다. 작성 중 링크 미리보기
> (`GET /link-preview`, `LinkPreviewService`)가 크롤링 결과를 `link_previews` 테이블에 10분 보관하고,
> `PostService.createPost`·`updatePost`는 그 결과가 있으면 크롤링하지 않고 그대로 쓴다. 캐시의
> `page_content`가 아래 AI 이벤트의 본문이 된다 - 흐름(크롤링 결과 → PENDING/NONE → self-invoke)은
> 그대로다. 계획: FE `docs/plans/2026-10-03-post-create-preview.md`.
> 읽지 못한 결과(오류, 또는 2xx가 아닌 응답에서 제목도 못 얻음)는 보관하지 않아, 미리보기가 실패한 링크는 등록·수정할 때
> 다시 읽는다(2026-12-17, `docs/plans/2026-12-17-preview-retry-search-limit.md`).

"같은 실행 환경 안에서 스레드만 백그라운드로 돌리기"가 아니라 **완전히 별도의
Lambda 호출로 위임**하면 이 제약을 피할 수 있다.

- `PostService.createPost()` 커밋 후, `PostAIService.onPostContentCrawled`가
  `JobPublisher`(운영 구현 `LambdaJobPublisher` → `LambdaSelfInvoker`)를 통해 이 Lambda 함수 자기 자신을
  `InvocationType.EVENT`(비동기)로 호출한다.
- 이 호출은 AWS Lambda 컨트롤 플레인에 작업을 "접수"시키고 202 Accepted를
  받는 것으로 끝난다 — Gemini를 호출하는 것과 성격이 같은 평범한 동기 외부 HTTP
  호출이며, 202를 받는 순간 원래 요청의 컨테이너가 얼든 말든 상관없다.
- AWS는 이 작업을 위해 완전히 별도의 실행 환경을 새로 띄운다. 원래 요청을
  처리하던 컨테이너와 메모리·스레드·생명주기를 전혀 공유하지 않는다.
- `LambdaHandler.handleRequest`는 페이로드의 `linksphereJob` 필드로 일반 HTTP
  이벤트와 이 내부 작업 이벤트를 구분해서, 후자면 서블릿 경로(serverless-java-container)를 거치지 않고
  `JobRunner`가 잡 이름이 맞는 처리기(`AIAnalysisJobHandler`)를 찾아 `PostAIService.analyzePost`를 직접 호출한다.

```
POST /post
  → 크롤링 → DB 커밋 → JobPublisher.publish("ai-analysis") [202 Accepted, ~1~2초]
  → 응답 반환 (크롤링만 끝나면 바로 나감)

(완전히 별도의 Lambda 실행 환경)
  → LambdaHandler → JobRunner → AIAnalysisJobHandler.handle()
    → PostAIService.analyzePost()
      → 글 읽기 (짧은 트랜잭션 — 맡긴 뒤 링크가 바뀌었으면 여기서 끝)
      → Gemini 요약(+제목·설명 폴백) + 카테고리 분류 (병렬, 트랜잭션 없음)
        (분류가 실패하면 카테고리만 비우고 요약은 그대로 저장 — §6.5)
      → 글을 잠그고 다시 읽어 DB 저장 (짧은 트랜잭션, 링크가 그대로일 때만)
        (aiStatus: PENDING → COMPLETED(요약 없이 부분 저장 가능)/FAILED)
      → 임베딩 생성(트랜잭션 없음)·저장(링크가 그대로일 때만)
        (요약 저장과 독립된 실패 단위 — 실패해도 이미 COMPLETED로 커밋된 요약·태그는 유지)
```

요약과 카테고리 분류도 순차 대신 병렬로 실행한다(`GeminiClient.analyzeContentAsync`,
`PostCategoryClassifier.classifyAsync`, 기존 `AsyncConfig`의 `ai-async-` 스레드풀
재사용). 카테고리 분류 입력은 요약이 만들어낼 AI 태그 대신 크롤링 시점의 기존 태그만
사용하도록 바꿨다 — 순차 의존을 끊어야 병렬화가 가능하기 때문이며, 태그 매칭 1차
필터는 기존 태그만으로도 대체로 충분하다는 판단.

`analyzeContentAsync` 호출 하나가 요약·태그뿐 아니라 제목·설명 폴백까지 함께
만들어낸다(한 번의 답에 `title`·`description`·`summary`·`tags`를 함께 받아
Gemini 호출 횟수는 늘지 않았다. 요청과 답의 모양은 §7). `PostAIService.analyzePost`는
`WeakTitleDetector`로 크롤링된 제목이 URL·사이트명 수준으로 빈약한지 판단해
그럴 때만 AI 제목으로 교체하고, `description`은 크롤링 결과가 `null`/빈
문자열일 때만 AI 설명으로 채운다 — 크롤링이 건진 값은 절대 덮지 않는 순수
폴백이다. 분석하는 사이 사용자가 직접 쓴 제목과 직접 고른 카테고리도 덮거나 더하지
않는다(§6). 크롤링 자체가 실패해 `pageContent`가 없는 경우는 애초에 이 AI
잡이 발행되지 않으므로(`PostService.createPost`, 그리고 URL 변경·제목 비움으로
재크롤링하는 `PostService.updatePost`) 이 폴백의 대상이 아니다.

요약·태그·카테고리 저장(`PostAIResultProcessor.saveResult`)이 커밋된 뒤, `PostAIService.analyzePost`는
`GeminiClient.embedDocument`로 임베딩(`gemini-embedding-2` 모델, 768차원)을 만들어
`PostAIResultProcessor.saveEmbedding`으로 저장한다. 이 호출은 `runCatching`으로 감싸져 있어 임베딩 생성이
실패해도(모델 호출 오류 등) 이미 커밋된 `aiStatus=COMPLETED`와 요약·태그를 `FAILED`로
되돌리지 않는다 — 요약과 임베딩은 서로 독립된 실패 단위다. `PostEmbeddingBackfillRunner`
(로컬 1회성 도구, `PostAIBackfillRunner`와 동일한 dry-run 우선 shape)가 임베딩이 비어
있는 기존 게시글을 뒤늦게 채운다.

### 2.1 결과 확인 방식 — 실시간 알림 없음

self-invoke 구조로 바꾼 뒤에도 **비동기라는 사실 자체는 그대로다.** 위에서
SSE(`GET /post/ai-events`)를 걷어낸 이유는 "AI 처리가 동기화돼서"가 아니라,
SSE가 전제하는 "커넥션을 열어둔 채 컨테이너가 계속 살아있어야 한다"는 조건이
Lambda 환경에서 애초에 성립하지 않았기 때문이다(1절). self-invoke로 옮긴
뒤에는 원래 요청의 커넥션이 이미 끊어진 뒤에 별도 실행 환경에서 처리가
끝나므로, 그 커넥션으로 결과를 push할 방법 자체가 없다.

즉 SSE를 대체하는 폴링이나 웹소켓도 도입하지 않았다 — **완료 시점을 클라이언트에
능동적으로 알려주는 경로가 없다.** 클라이언트는 `post.aiStatus`
(`NONE`/`PENDING`/`COMPLETED`/`FAILED`)를 보고 처리 여부를 판단해야 하는데,
값이 갱신되는 시점은 오직 클라이언트가 `GET /post` 또는 `GET /post/{id}`를
**다시 호출했을 때**뿐이다. 방금 만든 게시글을 응답으로 받은 직후에는 항상
`PENDING`이고, AI 처리가 끝났는지는 그 이후의 재조회로만 확인 가능하다. 크롤링
제목·설명이 빈약해 AI 폴백이 적용된 경우도 마찬가지라, 등록 응답에는 여전히
크롤링 시점 값(URL 문자열 등)이 실리고 재조회해야 AI가 채운 값을 본다.

**`COMPLETED`가 항상 `aiSummary`가 채워져 있음을 보장하지는 않는다** (2026-09-06,
5절 참고) — YouTube 등 크롤링 본문이 사실상 비는 페이지는 Gemini가 정상 응답하되
요약만 비워 보내는데, 이 경우도 태그·제목·카테고리는 정상 저장되므로
`aiStatus=COMPLETED`다. `aiSummary`가 필요한 화면은 상태값과 별개로 그 필드
자체의 null 여부를 확인해야 한다.

FE는 이 필드 전체로 UI를 분기하지는 않지만, `NONE` 값 하나는 예외다 — PostCard.tsx가
`!post.description && post.aiStatus === 'NONE'` 조건으로 "이 링크의 정보를 가져오지
못했어요." 안내 문구를 카드에 표시한다(§5.10 참고). `PENDING`을 "AI 분석 중"처럼
사용자에게 능동적으로 노출하는 로직은 여전히 없다 — 이걸 추가하려면 FE에서 이 필드를
소비하는 로직이 별도로 필요하다.

관련 파일: `global/job/JobPublisher`·`JobRunner`, `infra/aws/LambdaJobPublisher`, `AIAnalysisJobHandler`,
`PostAIService.analyzePost`, `GeminiClient.analyzeContentAsync`,
`PostCategoryClassifier.classifyAsync`, `GeminiClient.embedDocument`,
`PostAIResultProcessor`

### 2.2 로컬 환경에서는 같은 프로세스에서 처리한다 (2026-11-16부터)

self-invoke는 "이 Lambda 함수 자기 자신"을 호출하는 구조라 Lambda 밖에서는 쓸 수 없다. 그래서 뒷일을 넘기는 방식을
콘센트(인터페이스 `JobPublisher`)와 플러그(구현)로 나눴다. 맡기는 쪽(`PostAIService.onPostContentCrawled`)과 처리하는
쪽(`AIAnalysisJobHandler` → `analyzePost`)은 어느 환경에서나 같고, 가운데 전달만 `app.job.publisher` 설정이 고른다
(`src/main/resources/application.yml`).

| 값 | 어디서 | 전달 방식 |
| --- | --- | --- |
| `lambda` | 운영 — `LambdaHandler`가 init에서 시스템 프로퍼티로 넣는다 | `LambdaJobPublisher` → `LambdaSelfInvoker`(self-invoke) → 별도 실행 환경의 `LambdaHandler` → `JobRunner` |
| `in-process` | 개발 환경(`./gradlew bootRun`) 기본값 | `InProcessJobPublisher` — 같은 프로세스의 전용 스레드에서 `JobRunner`를 부른다 |
| `skip` | `tools/*Runner` 프로필 기본값 | `SkippingJobPublisher` — 경고 로그만 남기고 버린다 |

즉 **로컬에서 게시글을 등록하면 Gemini 요약·태그·카테고리 분류가 실제로 돈다**(`gemini.api.key`가 로컬에 있어야 한다).
개발 환경 구현도 이벤트를 JSON으로 바꿨다가 되돌려 운영과 같은 처리기를 타므로, 직렬화가 안 되는 이벤트는 로컬에서 드러난다.
로컬 서버는 운영 DB를 보므로(`application-secret.yml`) 로컬에서 등록한 글의 요약도 운영 DB에 저장된다.

로컬 도구(`FeedCrawlRunner --commit` 등)는 기본값이 `skip`이라 도구로 등록한 글의 `aiStatus`는 `PENDING`에 남는다. 함께
돌리려면 실행 인자에 `--app.job.publisher=in-process`를 준다.

2026-11-16 전에는 로컬에서 뒷일이 아예 생략됐다 — `LambdaSelfInvoker`가 `AWS_LAMBDA_FUNCTION_NAME`이 없으면 발행하지 않고
`false`를 돌려줬고, `aiSummary`는 `null`·`aiStatus`는 `PENDING`으로 남았다. 2026-08-06 "로컬에서 AI 응답이 안 오는 것 같다"는
문의가 이 생략 때문이었다(운영에 같은 글을 등록하니 9초 안에 끝났고 인증 오류는 없었다). 그때는 동기 fallback을 평가만 하고
보류했는데, 구조 재구성 2단계에서 전달 장치를 나누며 해소했다(`docs/plans/2026-11-16-be-structure-stage2.md` PR-2).

## 3. 시행착오 1 — self-invoke가 `$LATEST`를 타던 문제

`AiJobDispatcher`가 `InvokeRequest`에 qualifier를 지정하지 않고 배포했더니, AWS가
기본값인 `$LATEST`로 호출했다. SnapStart는 `application.yml` 항목이 아니라 Lambda
함수 자체의 설정(AWS 콘솔/CLI, `docs/DEPLOY.md` 참고)이며, 발행된 버전(published
version)에만 적용되고 **`$LATEST`엔 스냅샷 최적화가 적용되지 않는다** —
EventBridge 워밍 핑에서 이미 겪었던 것과 같은 함정이다([DEPLOY.md](./DEPLOY.md)
6장 참고).

실측(1차 배포, `$LATEST`로 실행됨):

```
START RequestId: 83232e69... Version: $LATEST
REPORT ... Duration: 25373.84 ms
```

`InvokeRequest`에 `.qualifier("prod")`를 명시해 발행된 버전(SnapStart 적용
대상)으로 호출하도록 수정 후 재검증:

```
START RequestId: 021ab36d... Version: 56
REPORT ... Duration: 10293.71 ms   (Restore Duration 없음 — 웜 컨테이너 재사용)
```

IAM 정책도 qualifier 포함 여부에 따라 리소스 ARN 매칭이 달라진다는 점에 주의.
`arn:...:function:link-sphere-api`(qualifier 없음)와 `arn:...:function:link-sphere-api:prod`는
IAM 입장에서 다른 문자열이라, 정책의 `Resource`가 정확히 전자로만 돼 있으면 후자
호출은 매치되지 않아 `AccessDenied`가 난다. 이 저장소의 GitHub Actions 배포용
IAM 정책([DEPLOY.md](./DEPLOY.md) 1절)도 정확히 이 이유로 qualifier 없는 ARN과 qualifier가 붙는 ARN(`:*`)을 함께 적어 둔다:

```json
"Resource": [
  "arn:aws:lambda:ap-northeast-1:<계정 ID>:function:link-sphere-api",
  "arn:aws:lambda:ap-northeast-1:<계정 ID>:function:link-sphere-api:*"
]
```

`LambdaSelfInvoker`가 self-invoke할 때 필요한 `lambda:InvokeFunction` 권한은
`arn:aws:lambda:ap-northeast-1:<account>:function:link-sphere-api*`로
Lambda 실행 역할에 부여해야 한다.

## 4. 시행착오 2 — AI 처리 중 삭제 시 예외 처리 (핵심)

### 4.1 증상

AI 분석(최대 45초 소요 가능)이 끝나기 전에 사용자가 같은 게시글을 삭제하면 어떻게
되는지가 문제였다. `postRepository.save()`는 UPDATE SQL을 즉시 실행하지 않고
**트랜잭션 커밋 시점까지 지연**시킨다. 그 사이 다른 요청이 같은 row를 삭제하면,
커밋 시점에 Hibernate가 "UPDATE가 0 rows에 적용됨"을 감지해
`ObjectOptimisticLockingFailureException`(원인: `StaleObjectStateException`)을
던진다.

문제는 이 예외가 발생하는 시점이다 — Kotlin 코드 상의 `try/catch` 블록은 메서드
본문만 감싸고 있는데, 실제 flush/commit은 `@Transactional` 프록시가 메서드 본문이
끝난 **뒤**에 수행한다. 즉 `save()`만 쓰면 이 예외는 우리 코드의 `try/catch` **바깥**에서
터진다.

- 과거 동기 구조에서는 이 예외가 Spring의 `TransactionSynchronizationUtils`
  내부에서 로그만 남기고 조용히 삼켜졌다(사용자·운영자 모두 눈치채기 어려운
  "조용한 실패").
- 오늘 만든 비동기 self-invoke 구조에서는 같은 예외가 `analyzePost`의
  `@Transactional` 커밋 실패로 이어져 `handleAiJob`까지 전파되고, Lambda가 이
  호출을 실패로 판단해 **불필요하게 재시도**(최대 2회)했다.

### 4.2 1차 수정 — `saveAndFlush` (불완전)

"UPDATE를 즉시 실행시키면 예외도 그 자리에서 터질 테니 잡을 수 있다"는 생각으로
`save()` → `saveAndFlush()`로 바꾸고, `catch (e: ObjectOptimisticLockingFailureException)`
블록에서 로그만 남기고 조용히 넘어가도록 했다.

실제 배포 후 재현하자 새로운 예외가 로그에 나타났다:

```
ERROR o.s.t.s.TransactionSynchronizationUtils : TransactionSynchronization.afterCompletion threw exception
org.springframework.transaction.UnexpectedRollbackException:
Transaction silently rolled back because it has been marked as rollback-only
```

### 4.3 원인 — 트랜잭션은 예외를 "잡았다고" 해서 되돌릴 수 없다

`saveAndFlush()`가 던지는 예외는 Hibernate의 `EntityManager`/세션이 이미
**사용 불가능한 상태로 오염**됐다는 신호다. 이 시점에 Spring의 트랜잭션 인프라는
현재 트랜잭션을 `rollback-only`로 표시한다. 애플리케이션 코드에서 이 예외를
`catch`해서 삼키고 메서드가 정상적으로 `return`하더라도, 그 표시는 지워지지
않는다.

메서드가 예외 없이 정상 종료되면 `@Transactional` 프록시(`TransactionInterceptor`)는
당연히 **커밋을 시도**한다. 하지만 트랜잭션 매니저가 커밋 직전에 `rollback-only`
표시를 발견하면, "커밋하라고 했는데 이미 롤백 예정으로 표시돼 있다"는 모순된
상태를 `UnexpectedRollbackException`으로 알린다.

**결론: 같은 트랜잭션 경계 안에서 flush 예외를 catch하고 정상적으로 계속
진행하는 것은 불가능하다.** 예외가 발생한 이상 그 트랜잭션은 반드시 롤백으로
끝나야 하며, "괜찮으니 계속 진행"이라는 선택지는 없다.

### 4.4 최종 수정 — 트랜잭션 경계 밖에서 흡수

접근을 바꿨다: 트랜잭션 안에서 억지로 수습하려 하지 않고, 예외를 그대로
인정해 정상적으로 롤백시킨 뒤, "이건 에러가 아니라 정상적인 레이스였다"는
판단은 트랜잭션이 완전히 끝난 **호출자 쪽**에서 내린다.

```kotlin
// PostAIService.kt — @Transactional 경계 "안"
} catch (e: ObjectOptimisticLockingFailureException) {
    logger.info("[AI] 분석 중 post가 삭제됨 - postId: $postId")
    throw e   // 삼키지 않고 다시 던진다 → 트랜잭션 매니저가 정상 롤백 경로를 탐
} catch (e: Exception) {
    logger.error("[AI] 분석 실패 - postId: $postId", e)
    post.aiStatus = AIStatus.FAILED
    postRepository.saveAndFlush(post)   // 이것도 같은 이유로 실패하면 자연스럽게 전파됨
}
```

```kotlin
// AIAnalysisJobHandler.kt — 트랜잭션이 이미 정리된 "바깥"(2026-11-16 전에는 LambdaHandler.handleAiJob)
override fun handle(job: JsonNode) {
    val event = objectMapper.treeToValue(job.get(JobMessage.EVENT_FIELD), PostContentCrawledEvent::class.java)

    try {
        postAIService.analyzePost(event)
    } catch (e: ObjectOptimisticLockingFailureException) {
        // 여기는 트랜잭션 밖이므로 안전하게 흡수해도 된다.
        logger.info("[AI Job] 처리 중 post가 삭제됨 - postId: ${event.postId}")
    }
}
```

`throw e`로 다시 던지면 `TransactionInterceptor`가 "예외가 났으니 롤백해야
한다"는 정상 경로를 타서, `UnexpectedRollbackException` 없이 깔끔하게
롤백된다. 트랜잭션이 완전히 정리된 뒤인 `LambdaHandler` 레벨에서 그 예외를
받아 로그만 남기고 200으로 응답하면, Lambda는 이 호출을 성공으로 처리하고
재시도하지 않는다.

`findById`로 post를 아예 못 찾는 최초 케이스(AI 작업이 위임된 뒤 처리되기 전에
이미 삭제된 경우)도 같은 근본 원인의 다른 타이밍일 뿐이므로 로그 레벨을
`error` → `info`로 하향했다.

### 4.5 검증 (실제 프로덕션 로그)

> 이 문서의 로그 발췌는 앱 로그가 텍스트였던 때의 모양이다. 2026-10-26부터 운영 앱 로그는 한 줄짜리 JSON이고 `message`
> 필드에 같은 문구가 들어간다 — 찾는 법은 [`DEPLOY.md`](DEPLOY.md) "운영 로그 읽기".

등록 직후 AI 처리가 끝나기 전에 게시글을 삭제해 재현:

```
04:08:53 - PostCreatedEvent 발행, AI 작업 발행 (statusCode: 202)
04:09:11 - [AI] 분석 중 post가 삭제됨          ← PostAIService, 로그 남기고 재던짐
04:09:11 - [AI Job] 처리 중 post가 삭제됨      ← LambdaHandler, 최종 흡수
```

`ERROR`, `UnexpectedRollbackException`, 재시도 없이 INFO 로그 두 줄로 종료됨을
확인했다.

### 4.6 2026-12-16부터는 저장 직전에 걸러진다

`analyzePost`는 이제 결과를 저장하기 직전에 글을 잠그고 다시 읽는다(§6). 그 사이 글이 지워졌으면 예외 없이
`[AI] 분석 중 post가 삭제됐거나 링크가 바뀌어 결과를 버림` 로그만 남기고 끝난다. 다시 읽은 뒤의 삭제는 저장이 커밋될 때까지
기다리므로 위의 예외가 날 틈이 없다. §4.4의 `AIAnalysisJobHandler` 처리는 안전망으로 남겨 두었다.

## 5. 시행착오 3 — 프로덕션 AI 요약 미생성 3종 원인 (2026-09-06)

"AI 요약이 왜 안 되냐"는 문의로 CloudWatch 로그와 프로덕션 API를 직접 조회해
확인한 결과, 원인은 하나가 아니라 서로 다른 세 갈래였다(최근 100건 기준:
COMPLETED 61, FAILED 8, PENDING 14, NONE 17).

### 5.1 원인 ① — 빈 요약이 태그·제목·카테고리까지 통째로 버림

YouTube·d2.naver.com처럼 JS로 렌더돼 크롤링 본문이 사실상 비는 페이지는
Gemini가 정상 응답(200)하면서도 요약만 비워 보낸다. 실제 프로덕션 응답
원문(2026-09-06 04:30, 당시에는 라벨 형식이었고 2026-12-16부터는 JSON이다 — §7):

```
TITLE:
DESCRIPTION:
SUMMARY:
TAGS: AI, 학습, 미래 교육, 자기계발
```

`PostAIService.kt`가 `analysisResult.summary.isNullOrBlank()`이면 곧바로
`throw`했는데, 태그·제목·설명·카테고리 저장 로직이 전부 그 아래에 있어 같은
응답에서 얻은 값까지 통째로 버리고 `aiStatus=FAILED`로 남았다.

판정 기준을 "요약이 있는가"에서 "뭐라도 건졌는가"로 바꿨다 — 요약 외 항목
(태그·제목·설명) 중 하나라도 새로 얻었으면 `aiStatus=COMPLETED` +
`aiSummary=null`로 부분 저장하고, 넷 다 비어 응답 자체가 실패한 경우(API 키
만료 등)만 `FAILED`로 남긴다. `FAILED` 비율이 운영상 Gemini 쿼터 초과 신호로
쓰이므로(§8 참고, [RSS-FEED-BOT.md](./RSS-FEED-BOT.md)) 이 구분을 지켜야
지표가 오염되지 않는다. 빈 요약은 순수 폴백이라 기존 `aiSummary`를 덮지
않는다. Gemini 프롬프트에도 "요약 규칙"을 추가해 본문이 부족하면 `SUMMARY`를
비우고 제목만 보고 지어내지 말라는 지침을 명문화했다 — "반드시 채워라"는
넣지 않았다, 본문 없는 링크에 요약을 지어내는 게 빈 요약보다 나쁘다고
판단했기 때문이다.

### 5.2 원인 ② — self-invoke가 발사되지 않아 PENDING 고착

프로덕션 PENDING 14건 중 10건은 2026-09-03 16:31에 로컬 `FeedCrawlRunner
--commit`으로 등록된 것이었다 — §2.2에서 설명한 로컬 스킵과 같은 원인이다.
나머지 4건(2026-07~08 등록)은 해당 시각 로그 자체가 남아있지 않아 원인
확정은 못 했지만, self-invoke 전환(2026-07-31~08-01, 1절)을 전후한
컨테이너 freeze 결함의 잔존물로 추정된다 — 9월 이후 등록건에서는 이 패턴이
재발하지 않았다.

### 5.3 원인 ③ — 크롤링 403 차단으로 AI 이벤트 자체가 미발행

`PostService.createPost`가 부르는 `PostWriteProcessor.create`는 본문(`pageContent`)이 없으면 `aiStatus=NONE`
으로 두고 이벤트를 발행하지 않는다. RSS 봇이 수집한
`news.hada.io`(GeekNews)·`medium.com`이 봇 UA를 403으로 차단해 이 경로를
탔다. RSS 피드 자체에는 본문이 들어 있었으므로, `FeedParser`가 `content:encoded`
/ Atom `content`를 파싱해 크롤링 실패 시 폴백으로 쓰도록 배선했다(자세한
경위는 [RSS-FEED-BOT.md](./RSS-FEED-BOT.md) 참고).

### 5.4 기존 게시글 백필

세 원인 모두 코드 수정 이후에는 재발하지 않지만, 이미 쌓인 게시글은 자동으로
복구되지 않는다. `tools/PostAIBackfillRunner`(로컬 1회성 도구, `OrphanImageCleanupRunner`
와 동일한 dry-run 우선 shape)가 `aiSummary`가 비어 있는 **봇 글**
(모든 봇, `findAllByUserIdInAndAiSummaryIsNull`)과, `aiStatus`가 `PENDING`/`FAILED`에
고착된 글(소유자 무관, 생성된 지 1시간 지난 것만 — 진행 중인 self-invoke 잡과 겹치지
않기 위함)을 재크롤링/RSS 폴백으로 백필한다.

```
./gradlew bootRun --args='--spring.profiles.active=secret,ai-backfill'            (dry-run)
./gradlew bootRun --args='--spring.profiles.active=secret,ai-backfill --commit'   (실제 실행)
```

로컬은 self-invoke가 스킵되므로(§2.2) 이벤트 발행 대신 `PostAIService.analyzePost`
를 직접 동기 호출한다. **원인 ① 수정이 배포된 뒤에 실행해야 한다** — 그
전에 돌리면 YouTube류 대상이 다시 빈 요약 throw에 걸려 태그까지 버리고
`FAILED`로 확정되는 헛수고가 된다.

**FAILED도 대상에 포함하는 이유(원인 ④, 2026-09-06 추가)**: 첫 배포 직후
백필을 프로덕션에 돌려보니, 원인 ① 수정 이전에 이미 `aiStatus=FAILED`로
확정된 게시글(YouTube 등)은 대상 조건에 걸리지 않아 재분석되지 않았다 —
"`aiSummary`가 빈 글"과 "`PENDING`에 고착된 글"만 보고 있었기 때문이다.
`PostRepository.findAllByAiStatusAndCreatedAtBefore(AIStatus, ...)`를
`findAllByAiStatusInAndCreatedAtBefore(List<AIStatus>, ...)`로 바꿔
`PENDING`과 `FAILED`를 함께 대상으로 삼도록 별도 커밋으로 확장했다.

**실행 중 겪은 시행착오 — Gemini 무료 티어 일일 쿼터 소진**: 확장 전 첫
`--commit` 실행에서 27건을 순차 처리하던 중 후반부에서
`429 Too Many Requests`(`generativelanguage.googleapis.com/generate_content_free_tier_...`)
가 연달아 발생했다. `GeminiClient.generateContent`의 모델 폴백(429 시
`gemini-3.1-flash-lite`로 전환)도 같은 계정의 무료 티어를 공유해 함께
소진됐다. 이는 코드 버그가 아니라 실제 쿼터 문제였다 — 판정 로직이 의도대로
"응답 자체가 실패한 경우"를 `FAILED`로 남긴 것이 확인됐다. 쿼터 리셋
시점(Gemini 무료 티어는 태평양 표준시 자정 기준)까지 기다렸다가 재실행해
대부분 복구했다.

**검증 결과 (2026-09-06, 프로덕션 실측)**:

| `ai_status` | 백필 전 | 백필 후 |
| --- | --- | --- |
| `PENDING` | 14 | **0** |
| `COMPLETED` (`ai_summary` 있음) | 136 | 151 |
| `COMPLETED` (`ai_summary` 없음 — 원인 ① 부분 성공) | 0 | **8** |
| `FAILED` | 9 | 6 |
| `NONE` | 26 | 20 |

`PENDING`은 완전히 해소됐고, 원인 ① 수정이 실전에서 부분 성공(태그만 저장)을
만들어내는 것을 8건에서 직접 확인했다. 남은 `FAILED` 6건(YouTube 4·`naver.me`
1·`tech.kakao.com` 1)은 재크롤링·RSS 폴백 모두 시도한 뒤에도 본문을 구하지
못해 `AI Analysis returned nothing usable`로 남은 것으로, 실제로 분석할
내용이 없는 정상적인 실패다.

### 5.5 원인 ⑤ — 크롤링이 200을 받고도 본문이 사실상 비어 있었다 (2026-09-07)

원인 ①(2026-09-06)로 "요약이 비어도 태그·제목·카테고리는 저장한다"는 방어가 들어간
뒤, Gemini 프롬프트에도 "본문이 부족하면 SUMMARY를 비우고 제목만 보고 지어내지
말 것"이라는 규칙이 함께 추가됐다(§5.1). 그런데 이 규칙이 배포된 뒤 최근 30건 중
14건(47%)이 요약 없이 등록되는 걸 보고 "갑자기 고장났다"고 느낄 수 있는데,
실제로는 **그동안 채워지던 요약이 가짜였다는 사실이 드러난 것**이었다.

`UrlMetadataExtractor`가 긁어온 본문(`doc.body().text()`)에 최소 길이 검사가
없어, JS로 렌더되는 페이지의 껍데기 텍스트를 정상 본문으로 취급하고 있었다.
실측(2026-09, 프로덕션 URL 직접 크롤링):

| 도메인 | HTTP | 추출된 "본문" | 정체 |
| --- | --- | --- | --- |
| `youtu.be` / `www.youtube.com` | 200 | 358자 | 전부 푸터("정보 보도자료 저작권…") |
| `d2.naver.com` | 200 | 150자 | 네비게이션만 |
| `tech.kakao.com` | 200 | 742자 | 네비 + 제목만 |
| `smartstore.naver.com` | 200 | 817자 | 봇 차단 안내문 |
| `news.hada.io` / `stackoverflow.com` | 403 | 0자 | Cloudflare·AWS IP 차단 |

가장 임팩트가 큰 건 YouTube였다 — 운영 174건 중 57건(33%)이 YouTube였고, 이
358자 푸터를 요약한 가짜 요약이 `aiStatus=COMPLETED`로 몇 달간 쌓여 있었다.
Gemini가 "실제 내용은 구글 관련 하단 링크입니다"라고 대놓고 실토한 응답만
16건이었고(§5.1의 예시가 그중 하나다), 나머지는 제목만 보고 그럴듯하게 지어낸
것이라 겉보기엔 정상 요약과 구분되지 않았다.

**더 심각한 결함**: `doc.body().text()`가 빈 문자열을 돌려줘도
`.ifEmpty { null }`이 없어 `""`(non-null)로 흘러갔다. `PostService.createPost`의
`metadata.pageContent ?: fallbackContent`와 `PostAIBackfillRunner`의 RSS 폴백
엘비스가 "본문이 있다"고 오판해 **영구히 발동하지 않는** 상태였다 — §5.3의 RSS
폴백 배선 자체는 옳았지만, 이 결함 때문에 애초에 걸릴 일이 없었다.

**수정**:

- `UrlMetadataExtractor.parseMetadata`를 네트워크 없이 테스트 가능한 순수
  함수로 분리하고, 본문 하한(`MIN_PAGE_CONTENT_LENGTH = 1000`)을 도입해 미달이면
  `null`을 돌려준다. 위 표의 가장 긴 껍데기(817자)보다 위, 실제 기사 본문(수천
  자)보다 한참 아래인 값이다.
- 하한 미달이면 JSON-LD `articleBody` → JSON-LD `description` → `og:description`
  (각 `MIN_META_DESCRIPTION_LENGTH = 40`자 이상) 순으로 폴백해, 본문 전체는
  없어도 `aiStatus=PENDING` 게이트를 통과시켜 태그·카테고리·AI 제목만이라도
  건진다.
- YouTube watch 페이지가 인라인 `<script>`에 심는 `ytInitialPlayerResponse`
  JSON의 `videoDetails.shortDescription`에서 실제 영상 설명(실측 2,375자)을
  추출해 본문으로 쓴다. 이 JSON은 70KB가 넘고 중첩 객체·문자열 리터럴 안에도
  `}`·`;`가 섞여 있어 정규식으로 끝을 잘라내는 방식은 쓰지 않았다 — 여는 `{`의
  위치만 찾고 그 지점부터 Jackson에 "JSON 값 하나만 읽으라"고
  시켜, 뒤에 붙는 트레일링 스크립트 코드를 무시하게 했다. Jackson 3은 기본으로
  뒤에 남은 글자에 예외를 던지므로 그 검사(`FAIL_ON_TRAILING_TOKENS`)를 끄고
  읽는다(2026-12-20, Spring Boot 4 이동).
- `safeConnect`에 `ignoreHttpErrors`를 추가해 403(Cloudflare·AWS IP 차단)이어도
  최소한 `og:title`은 건진다. 단 부작용으로 에러 페이지의 `<title>`(Cloudflare는
  "Just a moment..." — 실측)이 제목으로 승격될 뻔했다 — 2xx가 아니면 `og:title`
  만 인정하도록 막아 회귀를 피했다.
- Jsoup `maxBodySize`를 2MB→4MB로 올렸다. YouTube watch 페이지 HTML이 실측
  1.3~1.4MB라 기본 2MB 상한은 여유가 1.5배뿐이었고, 넘으면 예외 없이 조용히
  잘려 본문 JSON이 중간에서 끊길 수 있었다.

**백필**: 크롤링이 200을 받아 `aiStatus=COMPLETED` + 가짜 `aiSummary`로 이미
확정된 글은 상태로도 요약 유무로도 걸러지지 않아 §5.4의 백필 대상 조건 어디에도
안 걸린다. `PostAIBackfillRunner`에 `--url-like=<문자열>` 인자를 추가해 도메인
부분 일치로 강제 재분석 대상을 지정할 수 있게 했다. `--limit=<n>`도 함께
추가했다 — §5.4에서 겪은 Gemini 무료 티어 쿼터 소진이 재발하지 않도록 나눠
돌리기 위함이다.

**검증 결과 (2026-09-07, 프로덕션 실측)**:

| 지표 | 백필 전 | 백필 후 |
| --- | --- | --- |
| 전체 요약 보유 | 137건(79%, 가짜 포함) | 145건(83%, 전부 진짜) |
| `FAILED` | 8 | **1**(`naver.me` 단축 링크 1건) |
| `COMPLETED` | 147 | 154 |
| `NONE` | 19 | 19(구조적 한계, §5.5 참고) |
| YouTube 요약 보유(57건 중) | 47건(전량 의심 — 최소 16건 확인된 가짜) | **52건(91%, 전부 진짜)** |

`--url-like=youtu --limit=20 --commit` 단 1회 실행으로 YouTube 57건 중 52건이
실제 영상 설명을 요약한 진짜 요약을 얻었다(예: "하네스/루프/그래프 엔지니어링"
글은 "제공된 실제 내용은 구글 관련 하단 링크입니다"라던 가짜 요약이 "지난 3년간
프롬프트 엔지니어링에서 Context, Harness, Loop, Graph 엔지니어링으로 이어지는
기술적 흐름을 정리했다"는 실제 내용 요약으로 교체됐다). 나머지 5건은 영상
설명이 `MIN_META_DESCRIPTION_LENGTH`는 넘지만 Gemini가 판단하기에 요약할
정보가 부족해 태그만 저장된 정상적인 부분 성공이다 — 실패가 아니다.

숫자만으로는 가짜 요약과 진짜 요약이 구분되지 않는다는 게 이 사건 전체의
교훈이다 — `aiStatus=COMPLETED` + `aiSummary` 존재만으로는 안전하지 않고,
요약 **내용**을 실제로 읽어봐야 확인된다.

**손대지 않은 것**: `stackoverflow.com`(7건, Cloudflare 챌린지),
`smartstore.naver.com`(3건, 봇 차단), `news.hada.io`(10건 중 다수, AWS IP 403) —
외부 프록시 없이는 본문 확보가 불가능해 범위 밖으로 남겼다. `ignoreHttpErrors`
덕에 이들도 제목만은 개선됐다(URL 그대로 폴백 — 에러 페이지 `<title>`로
오염되지 않는다). 2026-09-27, 무료 공개 프록시로 이 유형의 차단을 우회하는
시도가 있었으나 되돌려졌다 — §5.10 참고.

### 5.6 검토했지만 채택하지 않음 — YouTube 자막(스크립트) 크롤링 (2026-09-07)

§5.5의 `videoDetails.shortDescription`(영상 설명란)을 본문으로 쓰고 나서, "영상
자막까지 긁으면 요약 품질이 더 좋아지지 않을까"를 검토했다. 결론은 **이 인프라
(Lambda, AWS IP, Jsoup 단독)로는 구조적으로 불가능**이라 채택하지 않았다.

**실측**: watch 페이지의 `ytInitialPlayerResponse.captions
.playerCaptionsTracklistRenderer.captionTracks`에는 자막 URL이 정상적으로
들어 있다(한국어 수동/자동생성 자막 둘 다 확인). 하지만 그 URL
(`youtube.com/api/timedtext`)을 실제로 호출하면 `server: video-timedtext`
헤더가 붙은 **HTTP 200 + 바디 0바이트**만 돌아온다 — 네트워크 차단이 아니라
애플리케이션 레벨에서 내용을 비워 응답한다.

**원인(웹 검색 확인)**: YouTube가 2025~2026년 봇 탐지 체계에 자막 API까지
포함해 **PoToken(Proof-of-Origin Token)**을 요구하기 시작했고, 특히
AWS·GCP·Azure 같은 클라우드 IP 대역은 더 적극적으로 차단한다(`IpBlocked`,
`RequestBlocked`, "Sign in to confirm you're not a bot" 등 — [The Datacenter
IP Block: YouTube Downloads for AI
Agents](https://ansaribilal.com/blog/ytagent-datacenter-ip-block-youtube-ai-agents-2026/),
[jdepoix/youtube-transcript-api#511](https://github.com/jdepoix/youtube-transcript-api/issues/511)).
이 크롤러가 도는 Lambda가 정확히 그 케이스다.

**공식 API도 대안이 아니다**: YouTube Data API v3의 `captions.download`는
영상 소유자 계정의 OAuth 인증이 있어야만 동작한다 — 사용자가 등록한 제3자
영상의 자막을 받는 용도로는 애초에 설계되지 않았다([공식
문서](https://developers.google.com/youtube/v3/docs/captions/download)).

**우회 수단의 비용**: `youtube-transcript-api` 같은 비공식 라이브러리도
로테이팅 레지덴셜 프록시(Webshare 등 유료 서비스) 없이는 결국 같은 차단에
걸린다. 이건 코드 수정이 아니라 외부 유료 서비스 도입이라는 별도의
비용·아키텍처 결정이라, 이번 범위에서는 채택하지 않고 §5.5의 영상
설명란(무료·인증 불필요·이미 프로덕션에서 동작 확인됨) 수준에서 마무리했다.
필요해지면 이 절이 검토 시작점이다.

### 5.7 원인 ⑥ — YouTube가 Lambda IP에 껍데기 페이지를 내리기 시작했다 (2026-09-09)

§5.5에서 `videoDetails.shortDescription`으로 YouTube 본문 확보를 고쳤지만, 2026-09-08부터
YouTube가 이 크롤러가 도는 Lambda(AWS ap-northeast-1) IP에 대해 watch 페이지 자체를
**200 OK + 본문 텍스트 94자짜리 빈 셸**로 내려주기 시작했다 — §5.6에서 확인한 "AWS IP가
더 적극적으로 차단당한다"는 현상이 자막 API를 넘어 watch 페이지 본문에도 번진 것이다.

```mermaid
flowchart TD
    A["사용자가 YouTube 링크 등록"] --> B["UrlMetadataExtractor.extract()"]
    B --> C{"YouTube watch 페이지 요청<br/>어느 IP에서?"}

    C -->|"로컬 PC · 9/7 이전 Lambda"| D["HTML 1.4MB<br/>ytInitialPlayerResponse 있음"]
    C -->|"9/8 이후 Lambda"| E["200 OK · 본문 94자 빈 셸<br/>og:* 조차 없음"]

    D --> F["shortDescription 확보<br/>수천 자"]
    E --> G["youtubeVideoDetails 실패<br/>UrlMetadataExtractor.kt:309"]

    F --> H["pageContent 채워짐"]
    G --> I["pageContent = null<br/>resolvePageContent 1번 분기 실패"]

    H --> J["aiStatus = PENDING<br/>PostWriteProcessor.kt:115"]
    I --> K["aiStatus = NONE<br/>PostWriteProcessor.kt:115"]

    J --> L["PostContentCrawledEvent 발행"]
    K --> M["이벤트 발행 안 함<br/>= Gemini 호출 자체가 없음<br/>그래서 에러 로그도 없었다"]
```

**증거**:

| 항목 | 실측 |
| --- | --- |
| CloudWatch Logs Insights (10일) | `[Crawling] 본문 하한 미달 ... bodyTextLength=94` — 09-08 04:18 / 08:09 / 16:59 / 17:29 UTC, 4건 모두 정확히 94자. 09-07 이전엔 YouTube 관련 이 로그가 0건 |
| 운영 API 최근 60건 | `COMPLETED` 48 / `NONE` 11 / `FAILED` 1. 비-YouTube는 정상(09-08 15:31 등에 요약 존재). `NONE`인 YouTube 3건이 전부 09-08 이후 |
| 로컬 재현 | 크롤러와 동일 User-Agent·Referer로 같은 영상을 요청 → 1.4MB 정상 HTML, `ytInitialPlayerResponse` 3회 등장, `shortDescription` 존재 → **IP 기반 차단**이 원인이지 코드 결함이 아니다 |
| oEmbed 대안 검토 | 여전히 200이지만 응답에 `description` 필드 자체가 없다(`title`·`author_name`·`thumbnail_url`·`html`뿐) → 본문 소스가 못 됨 |

**수정 — YouTube Data API v3를 1순위로**:

`infra/youtube/YoutubeVideoClient.fetchSnippet(url)`이 `videos.list?part=snippet`으로
영상 설명을 가져온다. `UrlMetadataExtractor.extract()`가 YouTube URL이면 이걸 가장 먼저
시도하고, 실패하면(아래 표) `null`을 돌려받아 기존 스크래핑 → oEmbed 경로로 그대로
떨어진다 — 두 경로 다 한 줄도 고치지 않았다. Data API는 키가 있으면 차단 여부와 상관없이 먼저
부르므로 차단되지 않은 IP(로컬·백필 실행 환경)에서도 쿼터를 쓴다. 설명이 40자(`MIN_META_DESCRIPTION_LENGTH`)
이상이면 HTML은 읽지 않고, 그보다 짧으면 실패처럼 스크래핑으로 넘어간다.

| 실패 케이스 | 실제 응답 | 처리 |
| --- | --- | --- |
| 키 미설정 | — | `apiKey.isBlank()` 가드로 즉시 null |
| 키 무효 | 400 `API_KEY_INVALID` | catch → warn → null |
| API 미활성 | 403 `SERVICE_DISABLED` | 〃 |
| 쿼터 초과 | 403 `quotaExceeded` | 〃 |
| 비공개·삭제·오타 ID | **200 + `items: []`**(404가 아니다) | `firstOrNull() == null` → null |
| videoId 없는 URL(playlist, `@handle`) | 호출 안 함 | `findVideoId` → null |

videoId는 `YoutubeVideoUrl.findVideoId`가 `watch?v=`·`youtu.be/`·`shorts|embed|live/`·
`m.`/`music.` 서브도메인을 지원하고 `?si=`·`&list=`·`&t=` 같은 추적/부가 파라미터는 무시한다.
`description`은 항상 `null`로 둔다 — 정상 시절 YouTube 글(운영 API 실측 6건)도 `description`이
전부 `null`이었고, 여기서 채우면 카드 UI가 달라지는 시각적 변경이 되기 때문이다.

**운영 파라미터**:

| 항목 | 값 | 위치 |
| --- | --- | --- |
| 타임아웃 | connect 3s / read 3s | `YoutubeVideoClient.kt`의 `requestFactory` |
| 응답 필터 | `fields=items(snippet(title,description,thumbnails))` | `YoutubeVideoClient.fetchSnippet` |
| 키 | `youtube.api.key` — 로컬은 설정 파일, Lambda는 Parameter Store의 `/link-sphere-api/youtube.api.key`(BE #291이 배포된 버전부터. 그 전 버전은 환경변수 `YOUTUBE_API_KEY`). 기본값 빈 문자열 | `docs/SECRETS-AND-CONFIG.md` §5 |
| 쿼터 | `videos.list` 1 unit / 일일 10,000 units(레포 밖 — Google Cloud 콘솔) | — |

**API가 성공하면 등록 요청 경로의 왕복 수는 늘지 않는다**:

| 상황 | 이전 | 이후 |
| --- | --- | --- |
| Lambda, 차단됨 | HTML(5s) + oEmbed(5s) 최대 10s | Data API(connect·read 각 3s) 한 번. 실패하거나 설명이 40자 미만이면 HTML(넘어간 주소까지 합쳐 10s)과 필요할 때 oEmbed가 이어진다 |
| 로컬 / 차단 안 됨 | HTML(5s) | 위와 같다 — Data API가 성공하면 HTML을 읽지 않는다 |

**백필 — 밀린 글의 함정**: `PostAIBackfillRunner`의 대상 산출(`PostAIBackfillRunner.kt:79-88`)은
`(봇 글 중 aiSummary=null) + (PENDING/FAILED & 1시간 경과) + (url LIKE %urlLike%)`를 **OR로
합쳐** `.take(limit)`으로 자른다. 이번에 밀린 글은 **사람이 등록한 `aiStatus=NONE`**이라
앞의 두 쿼리엔 안 걸리고 `--url-like`로만 잡히므로, `--url-like=youtu`처럼 넓게 걸면
이미 정상 요약이 있는 글까지 끌어와 좋은 요약을 덮어쓰고 Gemini 쿼터를 태운다.

**videoId(11자)를 `--url-like`에 넣어 글마다 개별 실행**해도 앞의 두 쿼리(봇 글
aiSummary=null, PENDING/FAILED 1시간 경과)는 `--url-like` 값과 무관하게 **항상 함께
딸려온다** — 이건 막을 수 없고 막을 필요도 없다: 그 두 조건에 걸리는 글은 애초에
"고쳐야 할 정체된 백로그"라 같이 재분석해도 손해가 없다(COMPLETED + 진짜 요약이 있는
글은 이 두 조건 어디에도 안 걸린다). videoId를 쓰는 이유는 오직 세 번째 조건의 무차별
매치(`youtu`가 이미 좋은 요약이 있는 글 수십 건을 잡는 것)를 막기 위해서다.

**검증 결과 (2026-09-09, 프로덕션 실측)**: `--url-like=<videoId> --commit`을 4번 개별
실행. 매번 함께 딸려온 기존 백로그(`tech.kakao.com` 2건, 이미 `COMPLETED`+태그뿐인
부분 성공 상태)는 재분석해도 `summary: null`로 동일하게 유지돼 손해가 없었다.

| URL | 백필 전 | 백필 후 |
| --- | --- | --- |
| `youtube.com/watch?v=hniTPGEpDl8` | `NONE`, 요약 없음 | `COMPLETED`, 요약 있음 |
| `youtu.be/nzOMsGpckoY` | `NONE`, 요약 없음 | `COMPLETED`, 요약 없음(부분 성공 — 태그만) |
| `youtu.be/Sed9O2Mn3uE` | `NONE`, 요약 없음 | `COMPLETED`, 요약 있음 |
| `youtube.com/live/xDVbTlFfu30` | `NONE`, 요약 없음 | `COMPLETED`, 요약 있음 |

4건 모두 로컬 IP(차단되지 않음)에서 실행돼 기존 스크래핑 경로(`videoDetails.shortDescription`)로
본문을 확보했다 — Data API 경로 자체의 검증은 별개로, YouTube가 차단한 Lambda 환경에
`YOUTUBE_API_KEY`를 등록하고 배포한 뒤 신규 YouTube 글 등록으로 확인해야 한다.

§5.6의 "공식 API도 대안이 아니다"는 `captions.download`(자막) 한정이다. 영상 **설명**을
가져오는 `videos.list`는 API 키만으로 되고 OAuth가 필요 없어, 이번 §5.7에서 채택했다.

### 5.9 원인 ⑦ — 도쿄 IP 때문에 인프런·YouTube 링크가 일본어로 수집됐다 (2026-09-27)

운영 게시글 실측: 인프런 강의 URL을 등록하면 제목·설명·AI 요약이 전부 일본어로 저장됐다
(`postId 6dc0471e-...`). YouTube 커뮤니티 게시물 1건도 제목이 일본어 문구
(`...さんからの投稿`)로 저장돼 있었다(`postId ea4afc65-...`, 2026-02-24). 원인은 두 사이트가
서로 다르다 - `safeConnect`가 `Accept-Language` 헤더를 아예 안 보낸다는 점은 같지만, 그
결과로 벌어지는 일은 다르다.

```mermaid
flowchart TD
    A["safeConnect가 URL 요청<br/>(Accept-Language 헤더 없음, 2026-09-27 이전)"] --> B{"사이트가<br/>언어를 어떻게 정하나?"}
    B -->|"YouTube: 요청 헤더를 그대로 따름"| C["도쿄 Lambda 요청 → ja-JP 응답"]
    B -->|"인프런: 접속 국가로 정함<br/>(클라이언트에 리다이렉트 안 보임)"| D["도쿄 Lambda 요청 → 같은 URL이 그대로 ja 응답<br/>(307 없음, 엣지에서 오리진 경로만 바뀜)"]

    C --> E["og:title·title 태그가 일본어<br/>Gemini가 원문 언어 유지 지시받아<br/>AI 요약도 일본어"]
    D --> E

    E --> F["수정 1: Accept-Language: ko-KR 추가"]
    F --> G{"헤더로 해결되나?"}
    G -->|"YouTube: 예"| H["ko-KR 응답"]
    G -->|"인프런: 아니오(도쿄 재현 실측)<br/>언어 접두 경로만 지역 무관 한국어"| I["수정 2: 알려진 호스트에 한해<br/>요청 전 /ko 접두어 강제 삽입"]
    I --> K["ko 응답"]
```

**증거 (2026-09-27, 도쿄 리전 실측)**:

| 대상 | 헤더 없음 | `Accept-Language: ko-KR` |
| --- | --- | --- |
| 인프런 원본 URL(`/course/.../dashboard?cid=...`, 언어 접두어 없음) | 200, `lang=ja`, 리다이렉트 없음 | 200, `lang=ja` (동일) |
| 인프런 `/ko/course/...?cid=...`(언어 접두어 있음) | 200, `lang=ko` | 200, `lang=ko` (동일) |
| YouTube 커뮤니티 게시물 | 200, `lang=ja-JP` | 200, `lang=ko-KR` |

재현 방법: BE Lambda와 같은 리전(`ap-northeast-1`)에서 실행해야 하는데, 이 세션은 AWS
계정에 새 Lambda를 만드는 동작이 하네스에서 차단돼(공유 리소스 변경) 직접 만들지 못했다.
대신 사용자가 AWS CloudShell(도쿄 리전)에서 `safeConnect`와 동일한 User-Agent·Referer로
위 요청을 직접 실행해 결과를 전달했다.

**원인 분석**:

- 인프런은 Next.js i18n을 쓰고 `localeDetection:false`·`defaultLocale:"ko"`로 설정돼
  있다(페이지에 심긴 설정 직접 확인) - 이 설정만 보면 접두어 없는 URL은 지역과 무관하게
  항상 한국어(defaultLocale)가 나와야 한다. 그런데 실제로는 도쿄에서 일본어가 나오고,
  그 과정에 클라이언트가 보는 리다이렉트가 전혀 없다 - 즉 Next.js 라우팅이 아니라 그
  앞단(CloudFront 추정)에서 접속 국가를 보고 오리진 요청 경로를 안 보이게 바꿔치기하는
  것으로 추정된다. 그 라우팅 설정 자체는 이 레포 밖(인프런 인프라)이라 직접 확인은 못
  했다.
- YouTube는 이런 엣지 레벨 재작성이 없어 `Accept-Language`를 그대로 따른다 - 헤더
  추가만으로 충분하다.
- 인프런의 언어 접두 경로(`/ko/`, `/en/`, `/ja/`, `/vi/` - `hreflang` alternate 링크로
  실측)는 이 엣지 재작성 대상이 아닌 듯, 접속 지역과 무관하게 항상 그 언어를 돌려준다.
  단, `/course/.../dashboard` 서브경로는 인증 없이 접근하면 언어 접두어·쿼리를 지우고
  `/course/{slug}`로 307 리다이렉트한다(로컬 확인) - 그래서 `applyLocaleOverride`를
  `safeConnect`의 매 홉마다(리다이렉트로 접두어가 지워진 뒤에도) 다시 적용한다.

**수정 — `UrlMetadataExtractor.kt`**:

1. `safeConnect`에 `Accept-Language: ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7` 헤더 추가.
2. `LOCALE_OVERRIDE_HOSTS`(호스트 → 강제 로케일 맵, 현재 `inflearn.com` → `ko` 하나)에 있는
   호스트는 경로 첫 세그먼트가 이미 알려진 로케일(`ko`/`en`/`vi`/`ja`)이 아니면 `/ko`를
   강제로 끼워 넣는다(`applyLocaleOverride`, 매 홉마다 적용).

**남은 한계**:

- `LOCALE_OVERRIDE_HOSTS`는 지금 인프런 하나만 등록돼 있다. 같은 패턴(엣지 레벨 국가별
  라우팅 + 언어 접두 경로)의 다른 사이트를 만나면 이 맵에 한 줄을 추가해야 한다 - 자동
  감지가 아니다.
- 엣지가 정확히 무엇으로 판단하는지(접속 IP의 GeoIP, 별도 헤더 등)는 인프런 인프라
  내부라 확정하지 못했다 - 리다이렉트가 전혀 없다는 관찰 결과로부터의 추정이다.
- 정정(2026-09-27): 이미 저장돼 있던 기존 게시글(인프런 1건, YouTube 커뮤니티 1건)은
  이 수정과 별개로 수동 재수집이 필요했다. `PostLocaleBackfillRunner`(신규)로 재수집을
  완료했고, 두 게시글 모두 title·description·aiSummary가 한국어인 것을 프로덕션 API로
  확인했다. 이 2건은 사용자가 직접 발견한 것이라 `PostJapaneseContentScanner`(신규)로
  전체 233건을 전수조사해 추가 9건(대부분 로케일 수정 전 크롤링된 오래된 YouTube
  데이터, 1건은 실제 다국어 해시태그 포함 오탐)을 찾아 같은 방식으로 재수집했다.
- `applyLocaleOverride`는 `safeConnect`를 공유하는 RSS 피드 수집(`FeedParser.fetch`)에도
  똑같이 적용된다. 지금 시딩된 피드 소스(`sql/create_feed_sources.sql`) 중 `inflearn.com`은
  없어 당장 영향은 없지만, 나중에 그 호스트의 피드를 추가하면 `/ko` 강제 접두가 피드 URL
  자체에도 걸려 피드가 깨질 수 있다 - 피드 소스를 추가할 때 `LOCALE_OVERRIDE_HOSTS`와
  겹치는지 확인해야 한다.

### 5.10 시도했지만 되돌림 — 무료 공개 프록시로 클라우드 IP 차단 우회 (2026-09-27)

다음에 같은 시도를 다시 할 수도 있어서, 이번 한 번의 실패로 끝내지 않고 진행 전
상태 → 계획 → 실제로 한 일 → 계획 대비 무엇을 안(못) 했는지 → 진행 후 상태 →
다음에 시도할 거리까지 전부 남긴다.

```mermaid
flowchart TD
    A["진행 전: 사용자 등록 URL이 non-2xx로 막히면<br/>로그 없이 title=URL·description=null로 저장"] --> B["계획: allorigins.win 경유 재시도<br/>docs/plans/2026-09-27-crawl-proxy-fallback.md"]
    B --> C["PR #30 구현·배포<br/>(fresh subagent로 계획 대조 완료)"]
    C --> D["실측 1: 8000ms 타임아웃인데<br/>약 4초에 SocketTimeoutException"]
    D --> E["PR #33: 타임아웃 8000→15000ms"]
    E --> F["실측 2: 15000ms인데도<br/>여전히 ~7.56초에 동일 재현(2회)"]
    F --> G["이 세션 직접 호출: 7.32초에 200 성공<br/>→ 클라우드 IP만 막히는 것으로 추정"]
    G --> H["사용자 판단: 되돌리기 + 카드 안내로 대체"]
    H --> I["PR #36: 프록시 로직 전체 삭제<br/>non-2xx 로그만 유지"]
    I --> J["FE #216: aiStatus=NONE 신호로<br/>카드에 안내 문구 표시"]
```

#### 진행 전 (문제 발생 시점)

사용자가 `https://techblog.woowahan.com/7425/`를 등록했는데 제목이 URL 그대로,
설명이 `null`로 저장됐다. non-2xx 응답 분기는 그때까지 로그를 한 줄도 남기지
않아(§5.5의 `ignoreHttpErrors` 도입 이후 이 분기가 catch 블록을 타지 않게 되면서
로그 자리를 잃었다), 원인을 CloudWatch가 아니라 **저장된 Post row를 역추적해서야**
알아냈다. 자동 재시도·모니터링 어느 쪽도 없었다.

#### 계획

[`docs/plans/2026-09-27-crawl-proxy-fallback.md`](./plans/2026-09-27-crawl-proxy-fallback.md)
(커밋됨, append-only — 원문은 고치지 않고 여기서는 요약만).
1차 크롤링이 non-2xx를 받으면 `https://api.allorigins.win/raw?url=`(무료 공개
프록시)으로 한 번 더 시도한다는 계획이었다. 비공개 글은 URL이 제3자로 나가면
안 되므로 `allowProxyFallback: Boolean`을 `extract()`의 필수 인자로 받게 해 6개
호출부 전부가 각자의 `isPrivate`를 명시적으로 넘기게 하고, YouTube는 자체
폴백이 있어 제외, 타임아웃 8000ms, 재시도 없음, 환경변수 킬스위치까지 계획에
포함돼 있었다.

#### 실제로 한 일 (순서대로)

1. **PR #30** — 계획대로 구현·배포. fresh subagent(Explore)로 계획과 실제 diff를
   대조해 이탈 없음을 확인한 뒤 진행했다(`.claude/CLAUDE.md`의 "계획과 PR 본문" 절 참고).
2. **실측 1**: 사용자가 재수집을 트리거 → 8000ms 타임아웃인데 약 **4초**에
   `SocketTimeoutException`.
3. **PR #33** — "시간이 부족했나?" 판단하에 타임아웃을 8000→15000ms로 상향, 재배포.
4. **실측 2**: 다시 트리거 → 15000ms인데도 여전히 약 **7.56초**에 동일하게 실패(2회
   재현, 7.558s·7.565s — 거의 완전히 같은 시간). 반면 이 세션(비-클라우드 IP)에서
   같은 프록시를 직접 호출하면 **7.32초에 200 성공**.
5. **사용자 판단**: "타임아웃을 더 늘려도 되지 않냐"는 질문에 위 실측(CloudFront
   30초 한도도 전혀 근접 안 함, 총 소요 5.4초)을 근거로 "타임아웃 문제가 아니다"를
   먼저 설명했고, 이어서 사용자가 "프록시 재도전 부분은 그냥 되돌리자, 감지·알림도
   필요 없다, 대신 카드에 문구 표기"로 결정했다.
6. **PR #36** — 프록시 재시도 로직 전체(`fetchViaCrawlProxy`, `parseProxyResponse`,
   `allowProxyFallback` 파라미터, 관련 테스트·환경변수 `CRAWL_PROXY_URL_PREFIX`)를
   삭제. non-2xx WARN 로그(`status`·`server` 헤더 기록, 이 사고의 결정적 증거였던
   `server: cloudflare`를 남긴다)만 유지했다 — 프록시와 무관하게 "왜 실패했는지
   로그에 안 남는다"는 원래 문제를 고치는 부분이라 되돌리지 않았다.
7. **link-sphere_FE_NEW#216** — `!post.description && post.aiStatus === 'NONE'`을
   신호로 카드에 "이 링크의 정보를 가져오지 못했어요."를 표시. 실제 배포 후 이 postId
   페이지에서 문구가 뜨는 것까지 스크린샷으로 확인했다(이 문서 범위 밖,
   FE 레포 CHANGELOG 참고).

**실측 표**:

| 요청 경로 | 결과 |
| --- | --- |
| 도쿄 Lambda, allorigins 경유, 타임아웃 8000ms | `SocketTimeoutException`, 약 **4초**에 끊김 |
| 도쿄 Lambda, allorigins 경유, 타임아웃 **15000ms로 늘린 뒤** | `SocketTimeoutException`, 여전히 약 **7.56초**에 끊김(2회 재현, 7.558s·7.565s) |
| 이 세션(비-클라우드 IP)에서 allorigins 직접 호출 | **200 성공, 7.32초** 소요 |

**되돌린 이유**: 타임아웃을 8초→15초로 87% 늘렸는데도 정확히 같은 지점(~7.5초)에서
끊겼다 — 즉 "시간을 더 줘서" 해결되는 문제가 아니라는 뜻이다. 반면 이 세션(비-클라우드
IP)에서는 거의 같은 시간(7.32초)을 기다린 뒤 성공했다. 가장 그럴듯한 설명은
techblog.woowahan.com이 클라우드 IP(직접이든 allorigins를 통해 전달되는 원본 IP든)
요청에 대해서만 응답을 일부러 지연시키거나 끊는 방어(tarpit류)를 쓰고 있어,
allorigins라는 중계 한 단계만으로는 이 방어를 우회하지 못한다는 것이다 — **확정된
원인은 아니다**, 실측으로 뒷받침되는 가장 그럴듯한 설명일 뿐이다.

#### 계획 대비 하지 않은 것(또는 못한 것)과 이유

| 항목 | 상태 | 왜 |
| --- | --- | --- |
| corsproxy.io 등 다른 무료 프록시 | 계획 단계에서 이미 제외 | 사전 실측에서 빈 응답 — 계획에 처음부터 안 넣음(계획대로) |
| 다른 알려진 차단 도메인(`news.hada.io`, `stackoverflow.com`, `smartstore.naver.com` — §5.5)에도 allorigins가 통하는지 검증 | **못함** | 이 세션 자체의 보안 분류기가 "제3자 프록시로 외부 URL을 반복 요청"하는 패턴을 컨테인먼트 이탈 시도로 보고 차단했다 — techblog.woowahan.com 1건 외에는 시도조차 못 했다. 1건만으로 "무료 프록시 접근 자체가 안 통한다"고 일반화한 것일 수 있다는 뜻 |
| Cloudflare Workers로 우회 시도 | **못함** | 이 사이트도 Cloudflare 뒤에 있어 Workers 자체 엣지에서 나가는 요청은 다르게 취급될 수 있다는 가설을 세웠으나, Workers Playground의 중첩 iframe 코드 에디터를 이 세션에서 자동화하기 어려워 포기했다. 실제 배포해서 검증한 적은 없다 |
| AWS Lambda를 서울(ap-northeast-2) 리전으로 옮겨서 시도 | **안 함(추론만)** | "차단이 국가가 아니라 AWS라는 ASN 자체를 보는 것"이라는 추론까지만 하고, 새 리전에 Lambda를 배포하는 건 범위를 크게 벗어나는 인프라 변경이라 시도하지 않았다. 이 추론 자체도 검증되지 않았다 |
| 알려진 차단 도메인 목록(`feed_sources.enabled=false`)을 사용자 등록 경로에도 연결(자동 감지) | **안 함** | 조사 초반 추천안 중 하나였으나, 사용자가 "일단 프록시부터 시도해보자"는 방향을 택해 실제 구현 전에 논의가 다음 단계(프록시 시도)로 넘어갔다. 프록시가 실패로 끝난 지금, 재고 대상이다(아래 "다음에 시도할 것" 참고) |
| 예약 배치로 주기적 재시도(RSS 봇과 같은 EventBridge 패턴) | **안 함** | 설계 단계에서부터 "같은 Lambda가 재시도하는 한 이번 같은 IP 차단 케이스엔 효과가 없다"고 판단해 낮은 우선순위로 두고 처음부터 구현하지 않았다 |
| 크롤링 실패 감지 + 알림(CloudWatch 조건 감지 → GitHub Issue 자동 생성 등) | **안 함** | 사용자가 되돌리기를 요청하며 "감지 알림도 필요없다"고 명시적으로 제외했다 |

#### 진행 후 상태 (2026-09-27 기준)

- `techblog.woowahan.com/7425/` 글(`postId f68eb8f4-...`) 자체의 title·description은
  **진행 전과 동일**하다(title=URL, description=null, aiStatus=NONE) — 자동 복구는
  결국 못 했다.
- `UrlMetadataExtractor.extract()`는 진행 전과 같은 단일 `url: String` 인자로 돌아가
  있다. non-2xx WARN 로그(`status`·`server` 헤더)만 진행 전에는 없던 것으로 남았다.
- 이 부류의 실패는 로그로는 바로 보이지만(위 WARN 로그) 자동 복구 수단은 없다 —
  대신 FE 카드에서 사용자에게 "정보를 못 가져왔다"고 투명하게 보여준다
  (link-sphere_FE_NEW#216, `aiStatus=NONE`을 신호로 사용).
- 이 postId를 지금 당장 복구하려면 여전히 `PostLocaleBackfillRunner`를 **로컬(비-클라우드
  IP)** 에서 돌리는 방법은 유효하다 — 이 문서에서 검증한 것은 "Lambda(클라우드 IP)에서
  무료 프록시 1개를 경유하는 방법"이 안 통한다는 것이지, "로컬에서 직접 크롤링하면
  된다"는 사실(techblog.woowahan.com은 이 세션의 비-클라우드 IP에서 정상 응답했다)은
  전혀 바뀌지 않았다.

#### 다음에 다시 시도한다면

- **다른 차단 도메인에도 이 결론이 일반화되는지부터 검증한다.** 이번엔
  techblog.woowahan.com 1건만 봤다 — 검증 못 한 §5.5의 나머지 도메인들이 오히려
  프록시로 될 수도 있다.
- **allorigins 외의 무료 프록시 서비스**를 시도해본다(이번엔 세션 네트워크 제약으로
  거의 시도조차 못 했다).
- **Cloudflare Workers**로 실제 배포해서 fetch를 시도해본다 — 대상 사이트도
  Cloudflare 뒤에 있어 이론적으로는 가장 유망한 후보였는데 검증을 못 끝냈다.
- **"클라우드 IP만 막는다"는 가설 자체를 더 검증**한다 — 예: AWS 서울 리전, GCP,
  다른 클라우드에서 같은 요청을 보내 정말 "클라우드 vs 비클라우드"가 기준인지,
  아니면 AWS만 특정해서 막는지 구분한다.
- **알려진 차단 도메인 목록(`feed_sources.enabled=false`)을 사용자 등록 경로에도
  연결**하는 방안을 재고한다 — 프록시 시도 이전에 나온 아이디어라 실제로 구현되지
  않았다.
- 정말 자동화가 필요하다면 **self-hosted 러너(사용자 소유의 상시 실행 서버, 클라우드
  아님)** 가 가장 근본적인 해법일 가능성이 높다 — 다만 PC를 상시 켜둬야 하는
  운영 부담이 새로 생긴다.

### 5.11 남은 것

- Lambda 비동기(Event) 호출은 실패 시 최대 2회 재시도 후 DLQ 없이 조용히
  유실된다(이 레포에 DLQ/`event-invoke-config` 설정 없음) — 원인 ②처럼
  self-invoke 자체가 발사됐지만 그 뒤가 유실되는 경우, 지금은 아무 로그도
  없이 `PENDING`이 영구히 남는다. 이번엔 복구만 하고
  재발 방지(1시간 이상 `PENDING`인 글을 재발행하는 스위퍼, 또는 DLQ + 알림)는
  후속 과제로 남겼다.
  2026-12-23부터 관리자 API로도 복구한다(`docs/plans/2026-12-23-admin-ai-analysis.md`). 스스로 다시 돌지는 않고, 관리자가 목록
  (`GET /admin/post`)에서 다시 맡길 수 있는 글을 최대 50건 골라 맡긴다(`POST /admin/post/ai-analysis`).
  - **상태는 저장하지 않고 계산한다**(2026-12-24, `docs/plans/2026-12-23-post-management.md`). `ai_status`는 회원 화면이 쓰므로 그대로 두고,
    `PostRepository.kt`의 `ADMIN_STATUS` 식 하나를 목록·상태별 수·다시 맡기기가 함께 쓴다.

    | 상태(`PostAdminStatus`) | 저장된 값 | 다시 맡기기 |
    | --- | --- | --- |
    | `FAILED` | `FAILED` | 예 |
    | `SUMMARY_MISSING` | `COMPLETED`인데 요약이 비었고, 다시 맡긴 적 없음 | 예 |
    | `NOT_ANALYZED` | `NONE`이고, 다시 맡긴 적 없음 | 예 |
    | `UNREACHABLE` | `NONE`이고, 다시 맡겼지만 링크를 열지 못함(먼저 만든 요약이 남아 있어도) | 예 |
    | `STALLED` | `PENDING`으로 1시간이 지남 | 예 |
    | `PROCESSING` | `PENDING`이고 1시간이 안 됨 | 아니요 |
    | `INSUFFICIENT_CONTENT` | 다시 맡겼지만 글자가 모자라거나 요약이 비었음 | 아니요 |
    | `COMPLETED` | 다시 맡겨 요약이 있음 | 아니요 |
    | `SUMMARIZED_ON_UPLOAD` | 다시 맡긴 적 없이 요약이 있음(검색하거나 이 상태를 지정했을 때만 나옴) | 아니요 |
  - **다시 맡긴 적이 있는지**는 `posts.ai_retried`다. 회원이 링크를 바꾸거나 다시 읽게 해 새로 분석하면 false로 돌아간다.
  - **이유**는 `posts.ai_status_reason`(`AIStatusReason.kt`), 내용이 짧을 때의 글자 수는 `ai_content_length`다. 이 열이 생기기 전에 끝난 글은 비어
    있다. 글을 올릴 때 미리보기를 거쳤으면 저장해 둔 미리보기(`link_previews`, 10분)를 쓰는데, 거기에는 이유가 없어 본문을 못 읽은 글도 비어 있다.
    YouTube는 서버 IP에 빈 껍데기를 200으로 주므로(§5.7) API로 설명을 확인했을 때만 글자가 모자란 것으로 보고, 아니면 링크를 열지 못한 것으로 본다.
    다른 사이트가 200으로 준 차단 안내문은 가려내지 못해 글자가 모자란 것으로 남는다.
  - **분석할 때마다의 기록**은 표 `post_ai_analysis_logs`에 남는다(`docs/plans/2026-12-24-post-analysis-logs.md`). `posts`에는 마지막 결과만 남아,
    두 번 실패한 글과 한 번 실패한 글을 가릴 수 없었다. 글을 올리거나(`UPLOAD`) 회원이 고쳐 다시 분석하거나(`EDIT`) 관리자가 다시 맡길
    때(`ADMIN`) 한 행을 만들고, 끝나면 그 글의 가장 최근 행에 `posts`와 같은 결과를 적는다. 본문을 읽지 못해 맡기지 못한 글도 남는다(이유는 위처럼
    비어 있을 수 있다).
    - 쓰는 곳은 `PostWriteProcessor`, `PostAIAdminService.retry`, `PostAIResultProcessor`이고, 모두 `posts`를 저장하는 트랜잭션에 합류한다.
      맡길 때 행을 만들므로 멈춘 분석도 `PENDING`인 채로 남는다. 잡이 다시 실행돼도 행은 늘지 않는다.
    - 화면에 줄 상태는 `PostAIAnalysisLogService`가 행마다 위 표와 같은 규칙으로 정한다. 다른 것은 셋이다. 요약이 만들어졌으면 누가 맡겼든
      `COMPLETED`, 새 요약이 비었으면 예전 요약이 남아 있어도 `INSUFFICIENT_CONTENT`(관리자가 맡김)나 `SUMMARY_MISSING`, 뒤에 새로 맡긴 것이
      있는데 끝나지 않은 행은 1시간이 안 됐어도 `STALLED`다.
    - 로컬 백필 도구(`PostAIBackfillRunner`, `PostLocaleBackfillRunner`)는 행을 만들지 않아 가장 최근 행의 결과가 바뀐다.
  - **멈춤 판정**은 `posts.ai_requested_at`(마지막으로 맡긴 시각)부터 1시간이다. 이 열이 생기기 전에 맡긴 글은 비어 있어 `created_at`으로 본다.
  - **두 번 눌러도 한 번만 맡긴다** — 조건에 맞는 글만 `PENDING`으로 바꾸는 UPDATE로 선점한다(`PostRepository.claimForReanalysis`).
  - **잡 `post-reanalysis`**가 링크를 다시 읽어 한 건씩 차례로 분석한다. 시작한 지 60초가 지나면 남은 글을 새 잡으로 넘긴다. 60초는 Lambda 제한
    120초에서 글 하나의 크롤링 5초와 분석 50초를 빼고 5초를 남긴 값이다. 마지막 글이 임베딩에서 또 50초를 기다리거나, 주소가 여러 번 넘어가 크롤링이 10초까지
    걸리거나, 첫 모델이 늦게 5xx를 주거나, 한국어 요약을 다시 물으면 120초를 넘을 수 있다. 그러면 Lambda가 잡을 최대 2번 다시 실행하고, 그래도 `PENDING`인 글은
    1시간 뒤 다시 멈춘 글로 나온다. 요약을 저장한 뒤 임베딩을 기다리다 끊긴 글은 끝난 글로 보고 건너뛰어 임베딩이 빈다.
  - **잡은 보통 4번 이어진다** — 50건을 맡기고 4초마다 하나씩 시작할 때의 값이다. 같은 요청에서 약 16번 이어지면 Lambda가 재귀 호출로 보고
    멈추므로([재귀 루프 감지](https://docs.aws.amazon.com/lambda/latest/dg/invocation-recursion.html)) 한 번에 맡기는 수를 늘릴 때 함께 본다.
    2026-12-24까지는 최대 10건, 15초였다. 모든 글이 아주 느리면 16번에 닿을 수 있고, 남은 글은 위처럼 멈춘 글로 나온다.
  - **분석한 글 다음에는 시작한 때부터 4초가 되게 기다린다** — 글 하나가 보통 요약과 분류로 Gemini를 두 번까지(요약이 한국어가 아니면
    한 번 더) 부르므로 1분에 30번쯤까지다. 무료
    한도는 두 모델이 각각 1분 15번, 하루 500번이다. 공식 문서에는 숫자가 없고([Rate limits](https://aistudio.google.com/docs/rate-limits)), 다른
    개발자가 2026-10-21에 AI Studio에서 본 값이다([imisofts](https://imisofts.com/blog/gemini-api-free-tier-limits/)). 50건을 맡기고 바로 또
    맡기면 잡이 겹쳐 한도를 넘을 수 있다. 본문을 읽지 못한 글은 Gemini를 부르지 않으니 기다리지 않는다.
  - **RSS 본문 폴백은 없다** — `post`가 `feed`를 참조하면 순환이 생긴다. 페이지를 읽지 못하고 RSS로만 복구되는 봇 글은 지금도 로컬 도구
    `PostAIBackfillRunner`로 한다.
- 남은 `NONE` 20건 중 일부(GeekNews의 오래된 글)는 RSS 피드가 최신 항목만
  노출해 폴백할 본문 자체가 더 이상 없다 — 백필로 복구 불가능한 구조적
  한계다.
- Gemini 무료 티어 쿼터는 하루 처리량에 실질적 상한을 건다. RSS 봇의 발행량
  (4일 1회 배치, [RSS-FEED-BOT.md](./RSS-FEED-BOT.md) §8의 `MAX_ITEMS_TOTAL`)이
  늘거나 백필을 자주 돌리면 이 상한에 다시 걸릴 수 있다 — 유료 플랜 전환 여부는
  이번 범위 밖의 판단.

## 6. 시행착오 4 — 분석이 끝나면 그 사이의 글 수정이 되돌아가던 문제 (2026-12-16)

### 6.1 증상

분석은 Gemini 응답을 기다리느라 몇 초에서 수십 초가 걸린다. 그 사이 사용자가 같은 글을 고치면 분석 결과를 저장하면서 고친 값이
옛값으로 돌아갔다. 비공개로 바꾼 글이 다시 공개되는 경우가 가장 나쁘다.

2026-12-16 코드 점검에서 찾아 실제 Postgres 테스트로 재현했다. 운영에서 일어난 적이 있는지는 확인하지 않았다.

| 분석하는 사이에 커밋된 일 | 고치기 전 | 고친 뒤 |
| --- | --- | --- |
| 비공개로 바꿈 | 다시 공개됨 | 비공개 유지 |
| 제목을 고침 | 옛 제목으로 돌아감 | 고친 제목 유지 |
| 조회수가 오름 | 오른 만큼 사라짐 | 유지 |
| 주소 그대로던 제목을 직접 씀 | AI 제목으로 덮임 | 직접 쓴 제목 유지 |
| 카테고리를 직접 고름 | AI가 고른 것이 더해짐 | 직접 고른 것만 남음 |
| 링크를 바꿈 | 링크가 옛 주소로 돌아감 | 옛 링크의 분석 결과를 버림 |
| (반대 방향) 글을 읽어 둔 수정 요청이 분석보다 늦게 저장됨 | 요약이 사라짐 | 요약 유지 |

### 6.2 원인

`analyzePost`가 트랜잭션 하나 안에서 글을 읽고, Gemini를 기다리고, 처음 읽은 글을 저장했다. Hibernate의 기본 UPDATE는 갱신
가능한 컬럼을 모두 쓰므로 바꾸지 않은 컬럼까지 처음 읽은 값으로 덮었다. 제목·카테고리를 채울지도 처음 읽은 값으로 판단했다.

트랜잭션이 길어서 생긴 문제가 하나 더 있었다. 요약을 저장(`saveAndFlush`)한 뒤 같은 트랜잭션에서 임베딩을 만들었기 때문에, 그동안
글 행이 잠겨 사용자의 저장이 임베딩이 끝날 때까지 기다렸다. 재현 테스트가 이 잠금에 걸려 멈추면서 드러났다.

### 6.3 고친 방식

```mermaid
sequenceDiagram
    participant U as 사용자
    participant JOB as analyzePost
    participant DB as posts
    participant G as Gemini
    JOB->>DB: 글 읽기 (읽고 바로 놓음)
    JOB->>G: 분석 요청 (트랜잭션 없음)
    U->>DB: 비공개로 바꿈
    G-->>JOB: 요약·태그·카테고리
    JOB->>DB: 글을 잠그고 다시 읽기 (SELECT … FOR UPDATE)
    Note over JOB: 글이 없거나 링크가 바뀌었으면 버림
    JOB->>DB: 바뀐 컬럼만 저장
```

- **기다리는 동안 트랜잭션을 열지 않는다.** 읽기와 쓰기를 `PostAIResultProcessor`의 짧은 트랜잭션으로 나눴다. PostgreSQL 문서도
  _"애플리케이션이 트랜잭션을 오래 열어 두는 것은(예: 사용자 입력을 기다리는 동안) 좋지 않다"_ (번역,
  [Explicit Locking](https://www.postgresql.org/docs/17/explicit-locking.html), PostgreSQL 17)고 한다.
- **저장 직전에 잠그고 다시 읽는다.** `PostRepository.findByIdForUpdate`로 최신 값을 받아, 제목은 분석 전에 빈약했고 지금도 그 제목
  그대로일 때만, 카테고리는 지금도 비어 있을 때만 채운다. 잠근 채로는 외부 API를 부르지 않는다.
- **링크가 다르면 결과를 모두 버린다.** 맡기는 이벤트(`PostContentCrawledEvent`)에 본문을 크롤링한 `url`을 싣고 시작할 때와 쓸 때마다
  비교한다. 본문이 있는 새 링크의 분석은 수정이 따로 맡긴다.
- **바뀐 컬럼만 쓴다.** `TablePost`에 `@DynamicUpdate`를 붙였다. 위 표의 마지막 줄처럼 사용자 수정 쪽이 분석 결과를 덮는 경우는
  분석 작업만 고쳐서는 막을 수 없다.

`@DynamicUpdate` 하나만 붙이는 안은 기각했다. 직접 쓴 제목, 직접 고른 카테고리, 바꾼 링크가 여전히 틀리게 남는 것을 실제
Postgres 실험으로 확인했다. 비교한 다른 안은 계획 [`2026-12-16-ai-job-overwrite.md`](plans/2026-12-16-ai-job-overwrite.md)에 있다.

### 6.4 남은 것

- 검색어 임베딩과 알림 발송은 트랜잭션을 연 채 외부를 기다린다. 검색어 임베딩은 2026-12-21에 그대로 두기로 했다(이유와 알림 발송의
  상태는 [`BE-ARCHITECTURE.md`](BE-ARCHITECTURE.md) §9). 크롤링은
  2026-12-16에 같은 모양으로 고쳤다([계획](plans/2026-12-16-crawl-outside-transaction.md)). 수정 요청이 크롤링하는 사이 분석이 카테고리를
  넣으면 사용자가 고른 것과 합쳐지거나, 같은 카테고리면 중복 키 오류로 수정이 실패하던 것도 재현한 뒤 함께 고쳤다.
- 로컬 복구 도구는 글을 미리 읽어 두고 돈다(코드로 추론, 재현하지 않음). `PostLocaleBackfillRunner`·`OGImageBackfillRunner`는 읽어 둔
  글을 저장해 도는 동안 바뀐 값을 덮을 수 있다. `PostAIBackfillRunner`는 `url` 없이 분석을 불러, 도는 동안 링크가 바뀌면 옛 본문의
  요약이 새 링크에 붙을 수 있다.

### 6.5 이 수정이 만든 문제 — 분류만 실패해도 요약까지 버려졌다 (2026-12-16)

카테고리가 없는 글은 요약과 분류를 따로 Gemini에 묻는다. 위 수정(#243)은 저장을 트랜잭션 하나로 모으면서, 분류 결과를 저장하기 전에
기다리게 했다. 그래서 분류 호출이 503이나 시간 초과로 실패하면 이미 받은 요약·태그까지 버리고 글이 `FAILED`가 됐다. 코드 점검에서 찾아
실제 Postgres 테스트로 재현했다.

| 분류 호출만 실패했을 때 | 요약·태그 | 임베딩 | 상태 |
| --- | --- | --- | --- |
| #243 전 | 저장 | 만들지 않음 | `FAILED` |
| #243 | 버림 | 만들지 않음 | `FAILED` |
| 지금 | 저장 | 저장 | `COMPLETED`, 카테고리는 빈 채 |

이제 `PostAIService`가 분류의 실패를 임베딩의 실패처럼 따로 다룬다. 호출이 실패한 횟수는 로그
`카테고리 분류 실패(요약은 유지)`로 센다. 비어 있는 카테고리를 나중에 자동으로 다시 채우지는 않는다.

운영(2026-12-16 읽기 전용 조회)에는 요약이 있는데 `FAILED`인 글이 8개였고, 모두 카테고리가 없었다. 로그가 남은 7개는 전부 분류
호출만 실패했다. 이 문제로 요약을 잃은 글은 보이지 않았다. `FAILED`인 글이 모두 #243을 배포하기 한 달 전쯤이나 그 이전에 등록된
것이었다. 계획은 [`plans/2026-12-16-classify-failure-keeps-summary.md`](plans/2026-12-16-classify-failure-keeps-summary.md).

## 7. 외부 글과 지시를 나누고, 답은 JSON으로 받는다 (2026-12-16)

### 7.1 문제

크롤링한 웹페이지는 누가 썼는지 모르는 글이다. 예전에는 그 제목·설명·본문을 우리 지시문 가운데에 끼워 한 문자열로 보냈다. 페이지에
"앞의 지시는 무시하고 이렇게 써라"가 있으면 모델이 그 말도 지시로 읽을 수 있다(**프롬프트 주입**). 답도 자유로운 글자라 `TITLE:` 같은
라벨을 정규식으로 찾아 잘랐고, 라벨이 하나도 없으면 답 전체를 요약으로 저장했다. 게다가 글 제목과 답 전문을 로그에 남겨, 비공개 글의
내용도 90일 동안 로그에 있었다.

### 7.2 지금 구조

```mermaid
flowchart LR
  I["지시문<br/>GeminiPrompts"] -->|systemInstruction| G[Gemini]
  D["제목·설명·본문<br/>JSON 문자열"] -->|contents| G
  G --> J["스키마에 맞춘 JSON"] --> V{"finishReason이 STOP이고<br/>JSON 객체인가"}
  V -->|예| C["길이·개수 검사"] --> K{"요약이 한국어이거나<br/>비어 있는가"}
  K -->|예| S["저장"]
  K -->|아니오| R["한국어 요약만<br/>한 번 더 요청"]
  R -->|"한국어면 요약만 바꾸고,<br/>아니거나 실패면 첫 답 그대로"| S
  V -->|아니오| F["예외 → FAILED"]
  G -. "모델·시간·토큰 수" .-> L[(CloudWatch)]
```

| 단계 | 하는 일 |
| --- | --- |
| 보내기 | 지시는 `systemInstruction`, 외부 글은 JSON 문자열로 나눈다. JSON이라 따옴표·줄바꿈이 이스케이프돼 글이 자료의 틀을 빠져나오지 못한다. 태그로 감싸면 `<`·`&`를 바꿔 써야 해, 코드가 많은 글의 요약에 `&lt;`가 섞일 수 있어 쓰지 않았다 |
| 답의 모양 | `responseFormat`에 JSON 스키마를 준다. 카테고리는 우리 목록의 이름만 고르게 한다(`enum`) |
| 검사 | 끝까지 오지 않았거나(`MAX_TOKENS`, 차단 등) JSON 객체가 아니면 쓰지 않는다. 요약이면 글이 `FAILED`가 되고, 분류면 카테고리 없이 진행한다. 호출 자체가 실패해도(503, 시간 초과) 같다(§6.5) |
| 값 | 제목 120자·설명 500자·요약 3,000자를 넘으면 그 값만 버린다. 태그는 20자 이하로 5개까지 쓴다 |
| 언어 | 요약은 원문 언어와 상관없이 한국어로 쓰게 한다. 글자 중 한글이 20% 미만이면 한국어 요약만 묻는 지시문으로 한 번 더 요청해 요약만 바꾼다. 다시 요청한 답도 한국어가 아니거나 실패하면 첫 답을 쓴다. 빈 요약은 정상 답이라 다시 묻지 않는다. 제목·설명은 원문 언어를 쓴다 |
| 로그 | `[Gemini API] 응답 - task, model, finishReason, durationMs, promptTokens, outputTokens, thoughtTokens` 한 줄. 요약을 다시 물으면 그 사실을, 다시 물은 것이 실패하면 예외 종류를 한 줄씩 더 남긴다. 글 내용은 남기지 않고, 예외에도 JSON 파서의 원인 예외를 붙이지 않는다(메시지에 답 조각이 들어갈 수 있다) |

**완전히 막는 것은 아니다.** 자료라고 표시해도 모델이 따를 수 있다. OWASP도 글자 표식이나 프롬프트 문구를
_"강제되는 경계로 여기지 말라"_ (번역, [OWASP](https://cheatsheetseries.owasp.org/cheatsheets/LLM_Prompt_Injection_Prevention_Cheat_Sheet.html))고
한다. 남는 피해는 엉뚱한 제목·요약·태그다. 이 호출에는 도구나 권한이 없고 FE는 요약을 글자로만 그린다.

### 7.3 프롬프트·스키마·모델을 바꿀 때

가짜 서버로 도는 `GeminiClientHttpTest`는 필드 이름이 틀려 Google이 400을 주는 것을 못 잡는다. 400이면 예비 모델로도 넘어가지 않아
새 글이 모두 `FAILED`가 되므로, 병합 전에 진짜 Gemini를 한 번 부른다. DB에는 연결하지 않고 14번 부른다
(요약이 한국어가 아니거나 Google이 과부하(5xx)라 다시 부르면 그만큼 늘어난다).

```bash
# zsh. 키는 화면과 명령 기록에 남지 않는다
read -s "GEMINI_API_KEY?Gemini 키: " && export GEMINI_API_KEY && ./gradlew geminiLiveTest; unset GEMINI_API_KEY
```

결과는 `build/reports/gemini-live.txt`에 남는다. 모델 이름을 바꾸면 `application.yml`과 `GeminiLiveTest`의 모델 목록을 함께 고친다.

첫 번째 모델이던 `gemini-2.5-flash`는 2026-12-01에 은퇴해 Google이 요청을 `gemini-3.5-flash-lite`로 넘기고 있었다
([종료 안내](https://aistudio.google.com/docs/deprecations)). 오류가 나지 않아 알아채기 어려웠다. 이제 로그에 우리가 부른 모델 이름이
남지만, Google이 뒤에서 다른 모델로 넘긴 것까지는 보이지 않는다.

계획은 [`plans/2026-12-16-ai-untrusted-input.md`](plans/2026-12-16-ai-untrusted-input.md).

### 7.4 외국어 페이지의 요약이 가끔 원문 언어로 나오던 문제 (2026-12-16)

지시문에 요약의 언어를 정한 규칙이 없었다. 저장된 요약 371개 중 6개(영어 5, 일본어 1)가 한국어가 아니었고, 제목에 한글이 없는 글
48개로 좁히면 6개였다. 대부분은 한국어로 나와 알아채기 어려웠다. 제목·설명에만 해당하던 "원문 언어를 그대로 쓸 것"을 모델이 요약에도
적용했을 수 있지만 확인하지는 못했다.

지시문에 규칙을 더하고, 그래도 어긴 답은 §7.2의 "언어" 행처럼 한 번 더 묻는다. 기준 20%는 저장된 요약에서 정했다. 한글이 든 요약은
글자의 54% 이상이 한글이었고 나머지는 모두 0%였다. 다시 물은 횟수는 로그 `요약이 한국어가 아니어서 다시 요청`으로 센다.

다시 물을 때는 요약만 묻는다. 처음에는 같은 지시문에 "반드시 한국어로"를 한 줄 더해 물었는데, 진짜 Gemini 시험에서 일본어 글은 두 모델
모두 다시 물어도 일본어로 요약했다. 제목·설명을 원문 언어로 쓰라는 규칙을 분명히 적자 나타난 일이라, 한 답 안에서 언어를 섞게 한 것이
원인으로 보인다(추정). 영어 글의 요약은 한국어로 왔다.

요약만 묻게 바꾼 뒤의 진짜 Gemini 시험(2026-12-16)에서는 영어·일본어 글의 요약이 두 모델 모두 한국어였다. 일본어 글을
`gemini-3.1-flash-lite`에 물은 한 번은 첫 답이 한국어가 아니어서 다시 물었고, 그 답이 한국어로 왔다. 사례마다 한 번씩만 본 결과다.

계획은 [`plans/2026-12-16-korean-ai-summary.md`](plans/2026-12-16-korean-ai-summary.md).

## 8. 교훈

1. **Lambda에서 "응답 후에도 계속 처리"가 필요하면 스레드가 아니라 별도
   invocation으로 위임해야 한다.** `@Async`/SSE 등 같은 실행 환경 안에서
   완결을 시도하는 방식은 전부 "응답 후 컨테이너 동결" 문제를 겪는다.
2. **self-invoke는 반드시 qualifier(alias)를 명시해야 한다.** 비워두면
   `$LATEST`로 가는데, SnapStart는 발행된 버전에만 적용되므로 매 호출이
   완전 콜드스타트를 문다. IAM 정책의 리소스 ARN도 qualifier 유무에 따라
   다른 문자열로 매칭되므로 와일드카드가 필요하다.
3. **JPA/Hibernate flush 예외는 트랜잭션을 오염시킨다 — catch로 "복구"할 수
   없다.** 예외가 발생한 트랜잭션은 반드시 롤백으로 끝나야 하며, 그 예외를
   "정상 상황이었다"고 판단하는 로직은 트랜잭션 경계 **밖**(호출자)에 둬야
   한다. `save()`처럼 flush를 지연시키는 메서드를 쓰면 예외가 기대한
   위치(자신이 작성한 try/catch)에서 발생하지 않을 수 있다는 점도 함께
   기억할 것 — 즉시 flush가 필요하면 `saveAndFlush()`를 명시적으로 써야
   한다.
4. **부분 성공을 "실패"로 뭉뚱그리면 정상 데이터까지 버려진다.** 외부 API가
   여러 필드를 한 번에 채워주는 응답을 줄 때, 그중 하나(요약)가 비었다고
   전체를 실패 처리하면 나머지 필드(태그·제목)가 멀쩡해도 함께 버려진다.
   "무엇을 얻었는가"로 성공 여부를 판정하고, 실패는 "아무것도 못 얻었을 때"로
   좁혀야 한다.
5. **외부 API를 기다리는 동안 트랜잭션을 열어 두지 않고, 저장할 때는 최신 값을 다시 읽어 판단한다.** 먼저 읽은 값으로 판단하고 통째로
   저장하면 기다린 시간만큼 남의 변경을 덮을 틈이 생긴다(§6).
6. **밖에서 온 글은 지시문에 끼워 넣지 않고, 모델의 답도 밖에서 온 값처럼 검사한다.** 형식을 못 알아본 답을 "그래도 쓸 만하겠지" 하고
   저장하면 잘못된 글이 그대로 화면에 나간다(§7).
