# Link-Sphere BE — Architecture & Pattern Guide

> **문서 성격**: 레퍼런스 — "지금 무엇으로, 왜 이렇게 구성되어 있는가"
>
> **대상 독자**: 이 레포 BE를 처음 보거나, 새 엔드포인트·도메인·배치 잡·외부 클라이언트를 추가하려는 사람과 Claude
>
> **읽고 나면**: 요청이 어느 코드를 거치는지, 레이어끼리 무엇을 참조하고 어떤 타입을 주고받는지(§3) 따라갈 수 있고, 자동 검사(§2)와 선례 패턴(§7)에 맞춰 새 코드를 쓸 수 있다.
> 지금 코드가 규칙과 어긋나는 곳은 §9에 모아 두었다 — 그쪽을 본떠 쓰지 않는다.
>
> **마지막 검토**: 2027-01-03 (전체를 코드와 대조해 §2·§4·§5·§6·§7·§8·§11과 "남은 것"의 어긋난 곳을 고침. 날짜가 달린 지난 기록과 운영 설정은 대조하지 않음). 2027-01-02 (§8 표에 "앱 DB 계정의 권한"만 더함). 같은 날 앞서 (§1 잡 표의 `account-purge` 행과 패키지 그래프만 고침 — 만든 지 93일 지난 로그인 세션도 지움). 같은 날 앞서 (§8 표의 "남의 것 접근"만 고침 — id 없이 내 것 전체를 바꾸는 일이 남에게 번지지 않는지 보는 곳을 더함). 같은 날 앞서 (§4와 §10 "새 엔드포인트"·"새 예외"만 고침 — 오류 응답과 `ErrorCode`를 스펙에 실음). 같은 날 앞서 (§8 표의 "남의 것 접근"과 §10 "새 엔드포인트"의 한 줄만 고침 — id 없이 내 것을 조회하는 API도 확인함). 같은 날 앞서 (§4 code 표의 정본을 `ErrorCode`로 바꾸고 앱 밖에서 나는 오류를 더함. §2 검사 표와 §10 "새 예외"도 맞춤). 같은 날 앞서 (§8 표의 "남의 것 접근"과 §10 "새 엔드포인트"의 한 줄만 더함). 2026-12-31 (§1 잡 표의 `account-purge` 행과 §7-7만 고침 — 영구 삭제가 실패하면 잡이 예외로 끝남). 같은 날 앞서 (§5의 공개 경로 규칙에 Actuator의 예를 더함). 같은 날 앞서 (§5 "역할·권한"의 로그인 기간만 고침 — 회원 로그인이 갱신할 때마다 늘어나고 30일에 끝남). 같은 날 앞서 (§7-10만 고침 — 알림 요약과 답글 푸시도 볼 수 있는 글일 때만 나감). 같은 날 앞서 (§7-10만 고침 — 작성자만 하는 일도 볼 수 있는 글인지를 먼저 봄). 같은 날 앞서 ("남은 것"의 DNS 재해석 항목만 고침 — 응답을 받은 뒤 주소를 다시 검증함). 2026-12-29 (§1 패키지 그래프, §3의 컨트롤러 레이트리밋, §4 code 표, §7-12만 고침 — 폴더 수와 글 하나의 댓글에 한도를 더함). 같은 날 앞서 (§2 검사 표와 §5 "역할·권한"에 사이트마다 허용 출처를 나눈 것을 더함). 같은 날 앞서 (§1 패키지 그래프, §4 code 표, §5 "역할·권한", §7-9만 고침 — 신고와 숨기기의 결과를 알리고 이의를 받는 기능을 더함). 같은 날 앞서 (§1의 잡 표와 패키지 그래프, §5 "역할·권한", §7-5, §7-9, §9만 고침 — 회원이 글과 댓글을 신고하는 기능을 더하고 정리 잡을 `domain/purge`로 옮김). 같은 날 앞서 (§4에 막힌 요청의 로그를, §5 "역할·권한"에 관리자 로그인이 앱 로그에 남는 것을 더함). 같은 날 앞서 (§1 패키지 그래프, §4 code 표, §5 "역할·권한", §7-10만 고침 — 운영자가 글과 댓글을 숨기는 기능을 더함). 같은 날 앞서 (§1의 `global/ratelimit` 행, §2 검사 표, §7-3의 조회자 구분만 고침 — IPv6은 앞 64비트로 묶어 셈). 2026-12-28 (§4의 쿠키 개수와 §5 "역할·권한"의 관리자 로그인만 고침 — 패스키와 접속 주소 제한을 더함). 2026-12-27 (§7-12에 `LinkPreviewLimits`만 더함). 2026-12-26 (§1의 잡 표와 패키지 그래프만 고침 — 유튜브 정보를 새로 확인하는 잡 `youtube-refresh`를 더함). 2026-12-24 (§1 패키지 그래프, §4 code 표, §5 권한 표만 고침 — 봇이 읽는 출처를 관리하는 API를 더함). 같은 날 앞서 (§5 권한 표에 `ADMIN_POST_VIEW`만 더함). 2026-12-23 (§2 검사 표와 §7-14만 고침 — 201을 주는 POST가 `Idempotency-Key`를 받거나 이유를 적게 하는 검사를 더함). 같은 날 앞서 (§1의 패키지 그래프와 §5 "역할·권한"만 고침 — 관리자 사이트의 로그인을 따로 둠). 같은 날 앞서 (§3 `*Service`의 예에 `PostMemoService`만 더함). 같은 날 앞서 (§1의 잡 표와 패키지 그래프만 고침 — 피드 수집이 AI로 글을 고르고 봇마다 일을 맡김). 같은 날 앞서 (§1의 그림·잡 표·패키지 그래프, §2 검사 표, §5 "역할·권한"만 고침 — 관리자 역할과 다시 분석 잡 `post-reanalysis`를 더함). 같은 날 앞서 (§7의 입력 한도 목록에 `PostMemoLimits`만 더함). 이전 2026-12-22 (§7-8의 다른 패키지 값으로 거르는 두 항목만 고침 — 글 목록에 작성자 필터를 더함). 이전 2026-12-21 (§1 잡 표와 패키지 그래프, §3 `*Port`의 예와 "클래스와 함수가 커졌을 때", §9 알림 발송 행만 고침 — 서버에 저장하는 알림함 `domain/notification`을 더함). 같은 날 앞서 (§9만 고침 — 알림 발송에 시간 제한을 넣고 트랜잭션을 나누는 것은 미룬 것을 적음). 같은 날 앞서 (§9만 고침 — 검색어 임베딩은 그대로 두기로 하고 이유를 적음). 같은 날 앞서 (폴더 이름 다섯 곳만 고침 — 백엔드의 `Folder…` 이름을 `BookmarkFolder…`로 바꾼 것을 맞춤). 같은 날 앞서 (§3 "클래스와 함수가 커졌을 때"만 고침 — `PostService`를 그대로 둔 이유를 더함). 같은 날 앞서 (§3 "클래스와 함수가 커졌을 때"와 §7-6만 고침 — 댓글 이미지 정리를 `CommentImageService`로 뗀 것을 맞춤). 같은 날 앞서 (§3에 "클래스와 함수가 커졌을 때"만 더함 — 나눌지 살펴보는 참고 숫자). 같은 날 앞서 (§1 잡 표, §2 검사 표, §3 "이벤트"·"파일별 역할", §7-5만 고침 — 이벤트의 이름과 위치, 받는 함수의 이름을 정하고 바뀐 이름을 맞춤). 같은 날 앞서 (§2 검사 표, §3 "역할 접미사", §10만 고침 — 외부 서비스를 부르는 클래스를 `*Client`로 쓰는 기준을 더하고 바뀐 이름을 맞춤). 같은 날 앞서 (§2 검사 표, §3 "역할 접미사", §10만 고침 — `@Service`와 `@Component`를 이름으로 가르는 규칙을 더함). 같은 날 앞서 (§2 검사 표, §3 "약어 표기", §10만 고침 — 두 글자 약어를 모두 대문자로 쓰는 규칙을 더하고 바뀐 이름을 맞춤). 같은 날 앞서 ("남은 것"의 "없어질 예정인 기능"만 고침 — Firebase 발송을 FID로 바꿔 남은 것이 없음). 같은 날 앞서 (§3에 "다른 도메인에 일을 시키는 방법"만 더함 — 직접 부르기·`*Port`·이벤트를 고르는 기준). 같은 날 앞서 (§3의 참조 표와 "다른 도메인의 것은 어디까지 쓰나"만 고침 — 다른 도메인의 저장소도 된다고 틀리게 적힌 칸을 바로잡고 기준을 적음). 같은 날 앞서 (§3 "함수 이름"만 고침 — 지우는 낱말 네 개와 `resolve…`의 뜻을 더함). 같은 날 앞서 (§2 검사 표, §3 "함수 이름", §7-8, §10만 고침 — 여러 개짜리 함수의 `List`·`Map` 접미사를 복수형으로 되돌리고 `s` 짝 검사를 뺌). 같은 날 앞서 (§1 잡 표의 `orphan-image-gc` 행만 고침 — `OrphanImageGCService.collect`가 `purgeOrphans`로 바뀜). 같은 날 앞서 (§1 잡 표, §2 검사 표, §3 "함수 이름", §6·§7-5의 함수 이름, §10만 고침 — 함수 이름에 `Job`을 넣지 않는 규칙을 더하고 바뀐 함수 이름을 맞춤). 같은 날 앞서 (Spring Boot 4 이동: §11 지원 버전 행과 "남은 것"의 같은 항목만 고침). 같은 날 앞서 ("남은 것"의 2026-10-31 `integrationTest` 항목에 재검사 건너뛰기만 덧붙임). 2026-12-20 (§2 검사 표, §3 "함수 이름", §7-8, §10만 고침 — 하나짜리와 여러 개짜리 함수의 이름 규칙을 더하고 바뀐 함수 이름을 맞춤). 같은 날 앞서 (§1 패키지 역할 표의 `infra` 행만 고침 — `infra/fcm`이 `domain`을 참조하는 예외를 적음). 같은 날 앞서 (§1 패키지 그래프의 comment → ratelimit과 §3 컨트롤러 레이트리밋 항목만 고침 — 댓글 횟수 한도를 더함). 같은 날 앞서 ("남은 것"의 Spring Boot 4 항목과 §11 표의 지원 버전 행만 고침 — 3.5.16에 걸리는 취약점 권고가 나옴). 이전 2026-12-19 (§3 "조회 함수의 인자를 묶을 때"에 피드의 예와 화면이 보낸 글자의 기준만 더함). 같은 날 앞서 (§3에 "조회 함수의 인자를 묶을 때"만 더함 — 북마크 목록 조회의 인자를 묶음). 같은 날 앞서 (§3의 다른 도메인 금지 항목과 `*Finder` 기준, §7-8의 내 댓글 항목, §11의 Spring Modulith 행, "남은 것"의 linkpreview 항목만 고침 — 목록 조회를 `*Finder`로 떼는 기준을 정하고 Modulith 도입을 보류로 바꿈). 같은 날 앞서 (§2 검사 표, §3의 함수 이름·역할 접미사 표, §10의 새 클래스·함수 항목, §7의 바뀐 함수 이름만 고침 — 이름 규칙을 정하고 테스트로 막음). 이전 2026-12-17 (§1의 `global/common` 목록과 §6의 외부 호출 항목만 고침 — 봇이 먼저 읽은 결과를 인자로 넘김, LIKE 패턴 함수). 같은 날 앞서 (§5 세션 토큰 항목과 §7-2의 세션을 바꾸는 코드 항목만 고침 — 세션을 바꾸기 전에 회원을 잠금). 같은 날 앞서 (§1 잡 표의 `account-purge`와 패키지 그래프의 member → ratelimit, §3 컨트롤러 레이트리밋, §4의 오류 응답과 code 표, §7-12의 예시만 고침 — 비밀번호를 이어서 5번 틀리면 잠금, 쉬운 비밀번호 막기). 이전 2026-12-16 (§7-5의 잠그고 다시 읽기 항목에 댓글과 잠그는 순서만 더함). 이전 2026-12-16 (§1 패키지 그래프의 member → ratelimit, §3 컨트롤러 레이트리밋 항목만 고침 — 비밀번호 시도와 링크를 다시 읽는 글 수정의 한도를 더함). 이전 2026-12-16 (§5 "역할을 추가하려면", §8 표의 DB 구조 규칙 행, §10 "새 도메인" 항목만 고침 — DB 구조를 검사하는 테스트를 더함). 이전 2026-12-16 (§1 잡 표의 `feed-item`, §3 접미사 표의 `*Processor` 행, §6의 선언 위치와 외부 호출 항목, §7-5·§7-14의 저장 클래스와 크롤링 횟수, §9 표의 외부 호출 행만 고침 — 크롤링하는 동안 DB 연결을 놓음). 이전 2026-12-16 (§7-6에 등록하지 않은 이미지를 지우는 API만 더함). 이전 2026-12-16 (§3 접미사 표의 `*Processor` 행, §6의 외부 호출 항목, §7-5의 원본이 바뀌는 잡 항목, §9 표의 외부 호출 행만 고침 — AI 분석이 그 사이의 글 수정을 덮지 않게 함). 이전 2026-12-15 (§1 패키지 역할·그래프의 `global/storage`, §4 code 표의 이미지 업로드 세 행만 고침 — 내용으로 검사하는 이미지 업로드 API를 더함). 이전 2026-11-30 (§1 잡 표의 `comment-postprocess` 맡기는 조건만 고침 — 댓글 수정은 다시 크롤링할 외부 링크가 있을 때만 뒷일을 맡김). 이전 2026-11-25 (§1 그림·잡 표·패키지 역할·그래프, §7-5·§7-7·§7-11만 고침 — og 이미지 사본 잡 두 개와 사본 저장 인터페이스 `global/storage`를 더함). 이전 2026-11-23 (§4 code 표의 `LoginRequiredException` 행, §5 공개 GET 항목, §7-8 id 집합 필터 문장만 고침 — 토큰 없이 보낸 로그인 전용 `filter`를 401로 거절함). 이전 2026-11-19 (§2 반환 규칙 행과 §4 성공 응답의 HTML 예외만 고침 — 메신저 미리보기 봇용 OG HTML 엔드포인트를 더함). 같은 날 앞서 (§7-8·§7-10의 `PostLookupService` 항목만 고침 — 댓글의 우리 글 링크 카드를 글에서 직접 읽게 함). 이전 2026-11-18 (§7-8의 id 집합 필터 항목만 고침 — `filter=isLiked`가 최근 좋아요 10,000개만 넘기게 함). 같은 날 앞서 (§4 실패 표의 `BOOKMARK_LIMIT_EXCEEDED` 행과 §7 상수 항목의 `BookmarkLimits`만 고침 — 회원당 북마크 저장 한도를 더함). 이전 2026-11-17 (§2 검사 표와 §3의 다른 도메인 금지 항목만 고침 — `@Query` 문자열에 적은 다른 패키지의 엔티티·테이블 이름 검사를 더함). 이전 2026-11-16 (§2·§3의 위반 수, §5 역할·권한 흐름, §6 메서드 이름만 고침 — auth가 회원 테이블을 조인하지 않고 역할을 member에 묻게 함). 같은 날 앞서 (§1 그래프, §2·§3의 위반 수, §3 접미사 표, §7-5만 고침 — 탈퇴 로직을 member로 옮기고 다른 패키지의 데이터는 동기 이벤트를 듣는 쪽이 지우게 함). 같은 날 앞서 (§1 패키지 역할·그래프, §2 검사 표, §3 global → domain 예외, §9 순환 간선만 고침 — `ErrorResponse`를 `global/exception`으로 옮기고 `SecurityConfig`가 auth 필터의 구체 타입을 모르게 함). 같은 날 앞서 (§1 잡 표·패키지 역할·그래프, §3 접미사 표, §7-5, §9 순환 간선만 고침 — 뒷일 전달을 `global/job`으로 옮김). 이전 2026-11-15 (§1 패키지 그래프, §8 순수 함수 테스트 예시 경로, "남은 것"의 linkpreview 항목만 고침. 같은 날 §11 도구 선택 표의 Detekt 행도 고침). 이전 2026-11-12 (§4 실패 표의 `page=-1` 예, §7-8 N+1의 `countQuery` 예, §7-9 페이징의 `page` 서술만 고침, 같은 날 `page` 400 코드 제거를 반영). 이전 2026-11-11 (§3 컨트롤러·Service에 두는 한도와 §7-3 조회 기록만 고침). 이전 2026-11-10 (§1 요청 파이프라인의 서빙 경로만 고침), 2026-11-07

시스템 전체(CloudFront·S3·Lambda·배포 파이프라인)는 FE 레포
[`docs/SYSTEM-ARCHITECTURE.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/SYSTEM-ARCHITECTURE.md)가,
파일 트리와 API 목록은 루트 [`README.md`](../README.md#프로젝트-구조)가 정본이다 — 여기에 옮겨 적지 않는다. 이 문서의
근거가 된 전체 점검 기록은 [`docs/plans/2026-10-25-be-architecture-audit.md`](plans/2026-10-25-be-architecture-audit.md).

---

## 1. 요청 파이프라인

Lambda 한 함수가 두 종류의 입력을 받는다. **HTTP 요청**은 serverless-java-container가 서블릿 요청으로 바꿔 서블릿 필터와
Spring MVC를 그대로 태우고(Tomcat 소켓 없음), **내부 잡**(`linksphereJob` 필드가 있는 이벤트)은 서블릿 경로를 건너뛰고 잡 이름이 맞는
처리기(`JobHandler`)가 Service 빈을 직접 부른다. 경위는 [DEPLOY.md](./DEPLOY.md) "요청 경로를 serverless-java-container로 처리하는 이유".

```mermaid
flowchart TD
  CF["CloudFront /api/* (OAC 서명)"] --> URL["Lambda Function URL<br/>prod alias"]
  EB["EventBridge 룰 (4일마다)"] --> H
  CS["CloudShell aws lambda invoke<br/>(og-thumbnail-backfill, 사람이 부름)"] --> H
  URL --> H{"LambdaHandler.handleRequest<br/>linksphereJob 있나?"}
  H -->|"있음"| JOB["JobRunner → 이름이 맞는 JobHandler<br/>Service 직접 호출, 서블릿 필터·DispatcherServlet 미경유"]
  H -->|"없음"| G["FunctionUrlOriginGuard<br/>→ 쿼리 정규화 → serverless-java-container<br/>(/api 제거, 서블릿 필터 전체)"]
  G --> F["SessionAuthenticationFilter<br/>토큰 해시로 매 요청 DB 조회"]
  F --> C["@RestController<br/>인증 추출 · 레이트리밋 · 위임"]
  C --> S["Service (@Transactional)<br/>검증 · 권한 · 예외"]
  S --> R["Repository (JPA)"] --> DB[("PostgreSQL")]
  S -.->|"예외"| EH["GlobalExceptionHandler<br/>ErrorResponse(status, code, message)"]
  S -.->|"커밋 뒤 이벤트"| AC["@TransactionalEventListener(AFTER_COMMIT)"]
  AC --> D["JobPublisher.publish<br/>운영: LambdaJobPublisher → LambdaSelfInvoker<br/>EVENT(비동기) 호출, prod alias"]
  D -->|"ai-analysis · post-reanalysis · comment-postprocess · feed-item · og-thumbnail"| H
  JOB --> S
```

| 잡(`linksphereJob`) | 누가 보내나 | 처리기(`JobHandler`) → 받는 Service |
|---|---|---|
| `ai-analysis` | 글 등록·수정 커밋 뒤 `PostAIService.onPostContentCrawled` → `JobPublisher` | `AIAnalysisJobHandler` → `PostAIService.analyzePost` |
| `post-reanalysis` | 관리자가 글을 골라 다시 맡긴 커밋 뒤(`PostAIAdminService.retry`) `PostReanalysisService.onPostReanalysisRequested` → `JobPublisher`. 시작한 지 60초가 지나면 남은 글을 같은 잡으로 다시 맡긴다 | `PostReanalysisJobHandler` → `PostReanalysisService.reanalyze` → 글마다 `PostAIService.analyzePost` |
| `comment-postprocess` | 댓글 등록·답글 커밋 뒤, 수정은 다시 크롤링할 외부 링크가 있을 때만(링크가 바뀌었거나 크롤링으로 얻은 저장값이 없을 때) 그 커밋 뒤 `CommentPostProcessService.onCommentPostProcess` → `JobPublisher` | `CommentPostProcessJobHandler` → `CommentPostProcessService.notifyAndUpdateLinkMetadata`(FCM 알림·링크 프리뷰) |
| `feed-crawl` | EventBridge `link-sphere-feed-crawl` 룰 | `FeedCrawlJobHandler` → `FeedCrawlService.collectAndDispatch`(후보 모으기 → `GeminiClient.selectFeedItems`로 고르기) → `JobPublisher` |
| `feed-item` | `FeedCrawlService`(봇마다 하나) | `FeedItemJobHandler` → `FeedCrawlService.processFeedItemAll` → 항목마다 `FeedItemProcessor.prefetch`(원문 미리 읽기)·`processFeedItem` → `PostService.createPost` → 다시 `ai-analysis` |
| `account-purge` | 같은 EventBridge 룰 | `AccountPurgeJobHandler` → `AccountPurgeService.purgeExpired`, `RateLimitService.purgeExpired`, `PasswordAttemptLimiter.purgeExpired`, `NotificationService.purgeExpired`, `LinkPreviewService.purgeExpired`, `ReportService.purgeExpired`, `ContentHideService.purgeExpired`, `AdminAccessLogService.purgeExpired`, `MemberSessionService.purgeExpired`. 회원 한 명이라도 영구 삭제에 실패하면 나머지를 다 부른 뒤 예외로 끝난다(§7-7). 여러 기능을 부르기만 하므로 아무도 참조하지 않는 `domain/purge`에 둔다 |
| `orphan-image-gc` | 같은 EventBridge 룰(`dryRun` 지원) | `OrphanImageGCJobHandler` → `OrphanImageGCService.purgeOrphans` |
| `youtube-refresh` | 같은 EventBridge 룰 | `YoutubeRefreshJobHandler` → `YoutubeRefreshService.refreshVideos` → 글마다 `PostVideoRefreshService`, 댓글마다 `CommentVideoRefreshService`([YOUTUBE-DATA.md](./YOUTUBE-DATA.md)) |
| `og-thumbnail` | 글 등록·og 이미지 주소 변경 커밋 뒤 `OGThumbnailService.onPostOGImageChanged` → `JobPublisher` | `OGThumbnailJobHandler` → `OGThumbnailService.createThumbnail` |
| `og-thumbnail-backfill` | 사람이 CloudShell에서 직접(`limit`·`cursor`, [DEPLOY.md](./DEPLOY.md) 14장) | `OGThumbnailBackfillJobHandler` → `OGThumbnailBackfillService.run` → 글마다 `createThumbnail` |

- 잡 이름 열 개는 떠 있는 호출, EventBridge 룰의 입력, DEPLOY.md의 수동 호출 명령이 쓰는 값이라 바꾸지 않는다(`JobWiringTest`가 고정한다).
- **뒷일을 어떻게 넘길지는 `app.job.publisher` 설정이 고른다**(`application.yml`). 운영은 `lambda`(`LambdaHandler`가 init에서
  넣는다), 개발 환경(`bootRun`)은 `in-process` — 같은 프로세스의 전용 스레드에서 같은 처리기를 탄다. 그래서 **로컬에서 글이나
  댓글을 등록하면 Gemini 호출·크롤링·알림 발송이 실제로 돈다**(2026-11-16 전에는 생략됐다). `tools/*Runner` 프로필은 `skip`이
  기본값이고, 돌리려면 실행 인자에 `--app.job.publisher=in-process`를 준다.

- self-invoke를 쓰는 이유(같은 실행 환경에서 이어 처리하면 응답 반환 뒤 컨테이너가 얼어붙는다)와 PENDING 고착 복구는
  [`AI-ASYNC-PROCESSING.md`](AI-ASYNC-PROCESSING.md), 룰 조작은 [`DEPLOY.md`](DEPLOY.md), 콜드스타트·SnapStart는
  [`PERFORMANCE.md`](PERFORMANCE.md).
- `tools/*Runner.kt`는 `@Profile("<이름>")` `CommandLineRunner`로, 로컬에서
  `./gradlew bootRun --args='--spring.profiles.active=secret,<이름>'`로만 도는 1회성 도구다. Lambda의 `app.run()`도
  `CommandLineRunner`를 실행하므로 **`@Profile` 가드를 빼면 운영에서 돈다.**

### 패키지 역할

| 패키지 | 담는 것 | 의존해도 되는 곳 |
|---|---|---|
| 루트 | `LambdaHandler`(진입점, 잡이면 `JobRunner`로 넘김), `FunctionUrlOriginGuard`, `FunctionUrlResponse`(응답 직렬화) | 전부 |
| `domain/<도메인>/` | 도메인별 평면 구조 — Controller·Service·Repository·`Table*` 엔티티·`*DTO.kt`와 그 도메인 전용 헬퍼 | 다른 도메인(§3), `global`, `infra` |
| `global/common/` | 응답 래퍼, `SecurityUtils`, `SecureToken`, `Paging`, `CursorCodec`, `SeekPredicate`, `LikePattern`, `KeysetQuery`, `SupabaseStorageClient`, `TransactionCallbacks`, `BatchJobLimits` | `domain` 금지(§3) |
| `global/web/` | 요청에서 값을 꺼내는 것. 요청자 IP를 읽는 `ClientIPResolver` 하나다. `global/exception`도 쓰므로 `global/exception`에 의존하지 않는다(의존하면 순환한다) | 위와 같음 |
| `global/ratelimit/` | 범용 고정 윈도 레이트리밋 `RateLimitService`, IP로 셀 때의 키 `IPBucketKey`, 저장소 `RateLimitRepository`·`TableRateLimit`(테이블 이름은 옛 이름 `auth_rate_limits` 그대로) | 위와 같음 |
| `global/config/` | Security·Swagger·Async 설정. `security/RequestAuthenticationFilter`는 `SecurityConfig`가 받는 요청 인증 필터 타입이고 구현은 auth에 있다(§3) | 위와 같음 |
| `global/job/` | 뒷일 전달의 인터페이스 `JobPublisher`(맡긴다)·`JobHandler`(처리한다), 이름으로 처리기를 찾는 `JobRunner`, 개발 환경용 `InProcessJobPublisher`, 도구용 `SkippingJobPublisher` | 위와 같음 |
| `global/storage/` | og 이미지 사본 저장의 인터페이스 `ThumbnailStorage`, 로컬·테스트용 `SkippingThumbnailStorage`(`app.og-thumbnail.storage=skip`). 사용자가 올린 이미지 저장의 인터페이스 `ImageStorage`, 로컬·테스트용 `DisabledImageStorage`(`app.image-upload.storage=off`), 그 공개 주소와 id를 바꾸는 `UploadedImageUrls` | 위와 같음 |
| `global/exception/` | 커스텀 예외 전부 + `GlobalExceptionHandler` + 오류 code와 HTTP 상태의 목록 `ErrorCode` + 오류 응답 봉투 `ErrorResponse` | — |
| `infra/<기술>/` | 외부 연동(Gemini·YouTube·SES·FCM·Lambda self-invoke·S3 사본 저장·S3 이미지 업로드) | `global`. `domain`은 참조하지 않는다 — 예외는 `infra/fcm` 하나다(§3 "패키지 위치 예외"). 알림 토큰을 스스로 저장해, 살아 있는 세션 계열을 `domain.auth`에 묻고(`MemberSessionService.findLiveFamilyIds`) `domain.member`의 탈퇴 이벤트를 듣는다 |
| `tools/` | 로컬 1회성 CLI | 전부 |

도메인 안에는 서브패키지를 만들지 않는다(`infra/<기술>/dto/`만 예외). 도메인·`global` 하위는 단수 소문자
(`post/`, `common/`), `infra` 하위는 기술·서비스명 그대로(`ai/`, `fcm/`, `youtube/`)다.

### 실제 패키지 의존 그래프

아래 그림은 손으로 그린 것이 아니다. `PackageGraphDocTest`가 바이트코드에서 패키지(`domain.post`처럼 두 단계) 사이
간선을 계산해 이 블록과 비교하고, 다르면 실패하면서 붙여 넣을 새 블록을 출력한다 — 새 의존을 만들면 이 그림이 같은 PR에서
바뀌어 리뷰에 드러난다. 점선은 순환을 만들지만 허용한 간선이다(지금은 없다, §9). 모든 패키지가 예외를 던지느라 의존하는 `global.exception`은 그림에서만
뺐고 순환 검사에는 들어간다. 루트(`LambdaHandler` 등)와 `tools/`는 두 단계 패키지가 아니라 그림·순환 검사 모두에서 빠진다 —
다른 패키지가 이들을 참조하는 곳이 없어(2026-10-26 확인) 순환에 낄 수 없다.

<!-- package-graph:start -->
```mermaid
flowchart LR
  subgraph domain
    domain_admin["admin"]
    domain_auth["auth"]
    domain_category["category"]
    domain_comment["comment"]
    domain_feed["feed"]
    domain_interaction["interaction"]
    domain_linkpreview["linkpreview"]
    domain_linkrefresh["linkrefresh"]
    domain_member["member"]
    domain_moderation["moderation"]
    domain_notification["notification"]
    domain_post["post"]
    domain_purge["purge"]
    domain_upload["upload"]
  end
  subgraph global
    global_common["common"]
    global_config["config"]
    global_job["job"]
    global_ratelimit["ratelimit"]
    global_storage["storage"]
    global_web["web"]
  end
  subgraph infra
    infra_ai["ai"]
    infra_aws["aws"]
    infra_fcm["fcm"]
    infra_mail["mail"]
    infra_youtube["youtube"]
  end
  domain_auth --> domain_admin
  domain_auth --> domain_member
  domain_auth --> global_common
  domain_auth --> global_config
  domain_auth --> global_ratelimit
  domain_auth --> global_web
  domain_auth --> infra_mail
  domain_category --> global_common
  domain_comment --> domain_linkpreview
  domain_comment --> domain_member
  domain_comment --> domain_notification
  domain_comment --> domain_post
  domain_comment --> global_common
  domain_comment --> global_job
  domain_comment --> global_ratelimit
  domain_comment --> global_storage
  domain_comment --> infra_fcm
  domain_comment --> infra_youtube
  domain_feed --> domain_admin
  domain_feed --> domain_linkpreview
  domain_feed --> domain_member
  domain_feed --> domain_post
  domain_feed --> global_common
  domain_feed --> global_job
  domain_feed --> infra_ai
  domain_feed --> infra_youtube
  domain_interaction --> domain_member
  domain_interaction --> domain_post
  domain_interaction --> global_common
  domain_interaction --> global_ratelimit
  domain_linkpreview --> global_common
  domain_linkpreview --> infra_youtube
  domain_linkrefresh --> domain_comment
  domain_linkrefresh --> domain_post
  domain_linkrefresh --> global_job
  domain_linkrefresh --> infra_youtube
  domain_member --> global_common
  domain_moderation --> domain_admin
  domain_moderation --> domain_comment
  domain_moderation --> domain_member
  domain_moderation --> domain_notification
  domain_moderation --> domain_post
  domain_moderation --> global_common
  domain_moderation --> global_web
  domain_notification --> domain_member
  domain_notification --> domain_post
  domain_notification --> global_common
  domain_post --> domain_admin
  domain_post --> domain_category
  domain_post --> domain_linkpreview
  domain_post --> domain_member
  domain_post --> global_common
  domain_post --> global_job
  domain_post --> global_ratelimit
  domain_post --> global_storage
  domain_post --> global_web
  domain_post --> infra_ai
  domain_post --> infra_youtube
  domain_purge --> domain_admin
  domain_purge --> domain_auth
  domain_purge --> domain_linkpreview
  domain_purge --> domain_member
  domain_purge --> domain_moderation
  domain_purge --> domain_notification
  domain_purge --> global_job
  domain_purge --> global_ratelimit
  domain_upload --> domain_comment
  domain_upload --> domain_member
  domain_upload --> global_common
  domain_upload --> global_job
  domain_upload --> global_ratelimit
  domain_upload --> global_storage
  infra_aws --> global_job
  infra_aws --> global_storage
  infra_fcm --> domain_auth
  infra_fcm --> domain_member
  infra_fcm --> global_common
```
<!-- package-graph:end -->

---

## 2. 자동 검사가 강제하는 규칙

글로만 있는 규칙은 낡는다 — 이 레포의 아키텍처 규칙은 아래 테스트로 강제한다. `./gradlew test`(PR CI·배포 모두)가
깨지면 규칙을 어긴 것이다. 규칙을 바꾸려면 테스트와 이 표를 함께 고친다.

| 규칙 (테스트) | 막는 것 | 파일 |
|---|---|---|
| `controllersMustNotDependOnRepositories` | `@RestController`가 Repository·`*RepositoryImpl`을 직접 참조(앱 전체) | `architecture/AppWideArchitectureRulesTest.kt` |
| `repositoriesMustNotConstructExceptions` | Repository·`*RepositoryImpl`이 예외를 생성 | 위와 같음 |
| `globalMustNotDependOnDomain` | `global` → `domain` 의존(예외 없음) | 위와 같음 |
| `appCodeMustNotConstructIllegalArgumentException` | 앱 코드의 `IllegalArgumentException` 생성(`require()` 같은 inline 함수 포함) | 위와 같음 |
| `appCodeMustNotUseLocalDateTime` | 앱 코드의 `LocalDateTime` 사용 — 시점은 `Instant`로 다룬다(§7-13) | 위와 같음 |
| `controllerMustNotDependOnRepository` | 위 첫 규칙의 domain 한정판(먼저 있던 것) | `architecture/ArchitectureRulesTest.kt` |
| `servicesMustNotHaveCrossDomainCycles` | 도메인 Service 사이 순환 의존(빈 생성 실패로만 드러남) | 위와 같음 |
| `repositoryDeleteMethodsMustBeBulk` | derived delete(`deleteBy…`) — `@Modifying @Query` 일괄 DELETE만 | `architecture/RepositoryDeleteRulesTest.kt` |
| `global exception 패키지의 모든 예외에 @ExceptionHandler가 있다` | 등록 안 된 예외가 500으로 떨어짐 | `global/exception/ExceptionHandlerCoverageTest.kt` |
| `Spring MVC 표준 예외는 500 안전망으로 떨어지지 않는다` | 405·415·400 같은 Spring 예외가 `Exception` 안전망(500)으로 감 — 대상은 설치된 Spring의 `ResponseEntityExceptionHandler` 목록에서 읽는다 | `global/exception/SpringMvcExceptionCoverageTest.kt` |
| `문서의 code 표가 ErrorCode 목록과 같다` | §4 "code 표"와 `ErrorCode`의 code·HTTP 상태가 어긋남 — 표에 없는 code, 목록에 없는 code, 다른 상태를 모두 본다 | `architecture/ErrorCodeDocTest.kt` |
| `오류 code를 글자로 적지 않는다` | `code = "POST_NOT_FOUND"`나 `"code" to "POST_NOT_FOUND"`처럼 `ErrorCode`를 거치지 않은 code — 위 대조가 모르는 code가 생긴다. 소스 텍스트를 스캔하며 이 두 모양만 본다 | 위와 같음 |
| `응답 상태코드에 숫자 리터럴을 쓰지 않는다` | `ApiResponse(200, …)`·`ResponseEntity.status(401)` — 상수 인자는 바이트코드로 구별되지 않아 소스 텍스트를 스캔 | `architecture/HttpStatusLiteralTest.kt` |
| `인터넷 주소로 세는 키를 직접 잇지 않는다` | `"signup:ip:$ip"`처럼 이은 키 — IPv6이 앞 64비트로 묶이지 않는다. `IPBucketKey.resolve`로 만든다 | `architecture/IPBucketKeyUsageTest.kt` |
| `모든 컨트롤러에 @Tag 가, 모든 엔드포인트에 @Operation summary 가 있다` | Swagger 문서 누락 | `global/config/SwaggerDocsCoverageTest.kt` |
| `onlySecurityUtilsReadsPrincipalName` | `Principal`·`Authentication`의 `name`을 `SecurityUtils` 밖에서 읽어 직접 파싱 | `architecture/AppWideArchitectureRulesTest.kt` |
| `onlyGlobalExceptionHandlerReadsRemoteUser` | 요청의 `remoteUser`(같은 회원 id 문자열)를 `GlobalExceptionHandler` 밖에서 읽음(§5) | 위와 같음 |
| `엔드포인트는 Principal이나 @AuthenticationPrincipal로 사용자를 받지 않는다` | 사용자를 `Authentication` + `getUserId()` 밖의 방식으로 받음 | `architecture/ControllerSignatureRulesTest.kt` |
| `Authentication 파라미터의 nullable은 @SecurityRequirements가 붙은 공개 엔드포인트에만 쓴다` | 인증 필수 엔드포인트의 `Authentication?` — Kotlin nullability를 봐야 해 리플렉션으로 검사 | 위와 같음 |
| `엔드포인트는 ApiResponse 또는 ResponseEntity로 감싼 ApiResponse를 반환한다` | 응답 래퍼를 안 쓰는 엔드포인트(제네릭 반환형 검사) — 예외는 HTML을 주는 `htmlEndpoints` 하나(§4) | 위와 같음 |
| `admin으로 시작하는 엔드포인트에는 @PreAuthorize가 있다` | 권한 검사를 빠뜨린 `/admin` 엔드포인트 — `SecurityConfig`는 로그인했는지만 봐서 모든 회원이 부를 수 있게 된다(§5) | 위와 같음 |
| `ADMIN_ 권한을 요구하는 엔드포인트는 admin으로 시작한다` | `/admin` 밖에 둔 관리자 엔드포인트 — `SecurityConfig`가 허용 출처를 경로로 나눠서, 다른 경로에 두면 회원 사이트의 출처가 허용된다(§5) | 위와 같음 |
| `응답 데이터에 이름 없는 Map을 쓰지 않는다` | `ApiResponse<Map<…>>` | 위와 같음 |
| `본문 status가 201인 엔드포인트는 HTTP 상태도 201이다` | 본문 `HttpStatus.CREATED`와 `@ResponseStatus(CREATED)` 중 하나만 있음(바이트코드의 상수 읽기를 본다) | 위와 같음 |
| `201을 주는 POST는 Idempotency-Key를 받거나 받지 않는 이유가 적혀 있다` | 다시 보내면 같은 것이 둘 만들어지는 등록 API — 키가 없어도 되는 곳은 `createsWithoutIdempotencyKey`에 이유를 적는다(§7-14). 200을 주는 POST(메일 요청 등)는 보지 않는다 | 위와 같음 |
| `ResponseEntity는 응답 헤더를 붙이는 엔드포인트만 반환한다` | 헤더 빌더(`header`·`headers`·`cacheControl`)를 부르지 않는데 `ResponseEntity` 반환 — 같은 클래스의 private 함수 한 단계까지 따라간다 | 위와 같음 |
| `DELETE 엔드포인트는 요청 본문을 받지 않는다` | 본문을 받는 `DELETE` — CloudFront OAC 서명 단계에서 403으로 막혀 Lambda에 닿지 못한다(`docs/DEPLOY.md` 5-1) | 위와 같음 |
| `controllersMustNotDependOnEntities` | `@RestController`가 `@Entity`(`Table*`)를 참조 | `architecture/LayerSkeletonRulesTest.kt` |
| `nothingDependsOnControllers` | 컨트롤러 밖의 코드가 `@RestController`를 참조 | 위와 같음 |
| `domainCodeMustNotDependOnWebTypes` | 컨트롤러·서블릿 필터 밖의 domain·infra 코드가 서블릿·`ResponseEntity`·`ApiResponse`·`ErrorResponse`·`web.bind.annotation`을 참조 | 위와 같음 |
| `persistenceMustNotDependOnUpperLayers` | Repository·엔티티가 Service·`@Component`·Controller·DTO를 참조 | 위와 같음 |
| `dtosMustNotDependOnBeans` | `*DTO.kt`·`*Events.kt`의 클래스가 Service·`@Component`·Repository·Controller를 참조 | 위와 같음 |
| `apiDtosLiveInDtoFiles` | domain의 `*Request`·`*Response`를 `*DTO.kt` 밖에 정의 | 위와 같음 |
| `packagesMustBeFreeOfCyclesExceptDocumented` | 패키지 사이 새 순환 — 허용 간선은 `PackageGraphDocTest.kt`의 `DOCUMENTED_CYCLE_EDGES`(지금은 비어 있다), 경위는 §9 | 위와 같음 |
| `문서의 패키지 의존 그래프가 코드와 같다` | §1 "실제 패키지 의존 그래프"가 코드와 어긋남 | `architecture/PackageGraphDocTest.kt` |
| `순환 허용 간선 목록의 간선은 모두 실제로 있다` | 끊은 간선이 `DOCUMENTED_CYCLE_EDGES`에 남아 다시 생겨도 조용히 통과 | 위와 같음 |
| `다른 패키지의 저장소·엔티티를 새로 쓰지 않는다` | 다른 패키지의 Repository·`@Entity`를 직접 쓰는 곳이 새로 생김 — 지금은 0곳이고 `KNOWN_BOUNDARY_VIOLATIONS`는 빈 목록이다(2단계 PR-9c에서 비었다) | `architecture/ModuleBoundaryRulesTest.kt` |
| `알려진 위반 목록의 항목은 모두 실제로 있다` | 없앤 위반이 `KNOWN_BOUNDARY_VIOLATIONS`에 남아 다시 생겨도 조용히 통과 | 위와 같음 |
| `@Query 문자열에 다른 패키지의 엔티티·테이블 이름을 적지 않는다` | `@Query` 문자열에 글자로 적은 다른 패키지의 엔티티 이름(JPQL)·테이블 이름(네이티브 SQL, `post_categories` 같은 연결 테이블 포함) — 타입 참조가 아니라서 위 검사가 못 본다 | 위와 같음 |
| `afterCommitGoesThroughTransactionCallbacks` | `TransactionSynchronizationManager.registerSynchronization` 직접 호출(§7-6) | `architecture/LayerSkeletonRulesTest.kt` |
| `emailVerificationGoesThroughGate` | `EmailVerificationGate` 밖에서 `EmailNotVerifiedException` 생성 | 위와 같음 |
| `generatedIdsOnlyOnLegacyEntities` | `TableMember`·`TablePost`·`TableCategory` 밖의 `@GeneratedValue`(§7-13) | 위와 같음 |
| `제약 어노테이션이 있는 요청 본문은 @Valid로 받는다` | DTO에 `@NotBlank` 등을 달고 `@Valid`를 빼 제약이 무시됨 | `architecture/ControllerSignatureRulesTest.kt` |
| `find는 없을 수 있는 값을 돌려준다` · `get은 반드시 있는 값을 돌려준다` · `get이 목록을 돌려주면 화면에 보낼 응답이다` | `find…`·`get…`의 이름과 반환형이 어긋남(§3 "함수 이름") | `architecture/NamingRulesTest.kt` |
| `is와 has는 Boolean을 돌려준다` · `check는 확인한 결과를 돌려준다` · `assert로 시작하는 함수를 만들지 않는다` | Boolean이 아닌 `is…`, 예외만 던지는 `check…`, `assert…`(§3 "함수 이름") | 위와 같음 |
| `함수 이름에 Job을 넣지 않는다` | 이름에 `Job`이 든 함수 — 누가 부르는지로 지은 이름이다. `global/job` 패키지는 보지 않는다(§3 "함수 이름") | 위와 같음 |
| `두 글자 약어는 모두 대문자로 쓴다` | `OgThumbnail`처럼 두 글자 약어의 둘째 글자를 소문자로 쓴 클래스·필드·함수·매개변수(§3 "약어 표기") | 위와 같음 |
| `빈의 이름은 문서의 역할 접미사 표에 있는 접미사로 끝난다` | §3 "역할 접미사" 표에 없는 접미사를 쓴 `@Component`·`@Service` — 표를 직접 읽어 비교한다 | 위와 같음 |
| `이름이 Service로 끝나는 빈에만 @Service를 붙인다` | `*Service`에 붙인 `@Component`, 다른 접미사에 붙인 `@Service`(§3 "역할 접미사") | 위와 같음 |
| `이름이 Service로 끝나는 클래스는 외부 호출 도구를 직접 쓰지 않는다` | `RestClient`·AWS SDK·`java.net.http`를 직접 쓰는 `*Service` — 외부 호출은 `*Client`다(§3 "역할 접미사") | 위와 같음 |
| `이벤트를 받는 함수의 이름은 on과 이벤트 이름이다` | `@EventListener`·`@TransactionalEventListener` 함수의 이름이 `on` + 이벤트 이름과 다름(§3 "이벤트") | 위와 같음 |
| `이벤트는 그 기능의 Events 파일에 둔다` | 알리는 이벤트를 `<기능>Events.kt` 밖에 정의(§3 "이벤트") | 위와 같음 |
| `예외 목록의 항목은 모두 실제로 쓰인다` | 없어진 예외가 `NamingRulesTest`의 목록에 남아 다시 생겨도 조용히 통과 | 위와 같음 |

ArchUnit 규칙은 대상 클래스가 0개면 실패한다(`archRule.failOnEmptyShould` 기본값, 2026-10-25 빈 대상 규칙을 일부러
넣어 확인) — 패키지가 바뀌어도 조용히 통과하지 않는다. 클래스패스 스캔 테스트는 최소 개수 하한선을 둔다.

2026-10-25 점검에서 찾은 위반은 위 검사를 켜며 모두 고쳤다. 2026-10-26 골격 점검에서 더한 `LayerSkeletonRulesTest`
7개는 켤 때 위반 0건이었고, 규칙마다 위반을 일부러 넣어 실패하는 것을 확인했다. 같은 날 남은 것 정리에서 중복을 헬퍼로 모은
뒤 더한 5개(커밋 뒤 처리·이메일 인증 게이트·`@GeneratedValue`·`@Valid`·순환 허용 목록)도 같은 방식으로 확인했다. 검사로 막을 수
없어 그대로 둔 곳은 §9에 있다.

---

## 3. 레이어 규칙과 허용 예외

### 레이어 골격 — 누가 누구를 알고, 무엇을 주고받나

요청 하나에서 타입은 아래 순서로 바뀐다. 엔티티(`Table*`)는 Service·Assembler 안에서만 응답 DTO로 바뀌고 컨트롤러로
올라가지 않는다. 실패는 반환값이 아니라 예외로 흐른다.

```mermaid
sequenceDiagram
  participant FE as FE (JSON)
  participant C as Controller
  participant S as Service · Assembler
  participant R as Repository
  participant H as GlobalExceptionHandler
  FE->>C: JSON → *Request (@RequestBody)
  C->>C: Authentication → UUID (getUserId)
  C->>S: UUID, *Request (또는 그 필드)
  S->>R: 조회 · 저장
  R-->>S: Table* 엔티티
  S->>S: Table* → *Response (직접 · Assembler · DTO의 from())
  S-->>C: *Response (또는 스칼라)
  C-->>FE: ApiResponse로 감싼 *Response → JSON
  S--)H: 실패 — 예외 throw (§4 예외 선택 규칙)
  H-->>FE: ErrorResponse(status, code, message)
```

허용하는 의존 방향과, 반대 방향을 막는 검사(§2)는 이렇다. 실선은 써도 되는 방향, 점선은 검사가 막는 방향이다.

```mermaid
flowchart TD
  C["Controller<br/>@RestController"] -->|"위임"| S["Service · Assembler · 헬퍼<br/>@Service · @Component"]
  S --> R["Repository<br/>JPA 인터페이스 · *RepositoryImpl"]
  R --> E["Table* 엔티티<br/>@Entity"]
  S --> E
  C --> D["*DTO.kt<br/>*Request · *Response"]
  S --> D
  D -->|"from()"| E
  C --> W["웹 입출력<br/>ApiResponse · ResponseEntity · 서블릿"]
  C -.-x|"controllersMustNotDependOnEntities"| E
  C -.-x|"controllersMustNotDependOnRepositories"| R
  S -.-x|"domainCodeMustNotDependOnWebTypes"| W
  S -.-x|"nothingDependsOnControllers"| C
  R -.-x|"persistenceMustNotDependOnUpperLayers"| S
  D -.-x|"dtosMustNotDependOnBeans"| S
```

같은 내용을 표로 보면:

| 행이 열을 참조해도 되나 | Controller | Service류 | Repository | 엔티티 | DTO | 웹 입출력 타입 |
|---|---|---|---|---|---|---|
| **Controller** | — | ✅ | ❌ `controllersMustNotDependOnRepositories` | ❌ `controllersMustNotDependOnEntities` | ✅ | ✅ |
| **Service류**(`@Service`·`@Component`·`*Assembler`·헬퍼) | ❌ `nothingDependsOnControllers` | ✅ 다른 도메인 것도. 순환만 금지(`servicesMustNotHaveCrossDomainCycles`, 패키지 순환 규칙) | ✅ 자기 도메인 것만(표 아래) | ✅ 자기 도메인 것만(표 아래) | ✅ | ❌ `domainCodeMustNotDependOnWebTypes` |
| **Repository**·`*RepositoryImpl` | ❌ `nothingDependsOnControllers` | ❌ `persistenceMustNotDependOnUpperLayers` | ✅ | ✅ | ❌ 같은 규칙 | ❌ `domainCodeMustNotDependOnWebTypes` |
| **엔티티**(`Table*`) | ❌ `nothingDependsOnControllers` | ❌ `persistenceMustNotDependOnUpperLayers` | ❌ 같은 규칙 | ✅ 연관관계 | ❌ 같은 규칙 | ❌ 위와 같음 |
| **DTO**(`*DTO.kt`) | ❌ `dtosMustNotDependOnBeans` | ❌ 같은 규칙 | ❌ 같은 규칙 | ✅ `companion from()` | ✅ | ❌ `domainCodeMustNotDependOnWebTypes` |

`tools/*Runner.kt`는 1회성 CLI라 Repository를 직접 써도 된다(§1). 서블릿 `Filter`(`SessionAuthenticationFilter`)는 웹 입출력
계층이라 웹 타입 규칙에서 빠진다.

**다른 도메인의 것은 어디까지 쓰나** — 저장소와 엔티티만 막고 나머지는 허용한다(2026-12-21 사용자 결정). 순환은 어느 것이든 안 된다.

| 다른 도메인의 | 써도 되나 | 예 |
|---|---|---|
| `*Service` | ✅ 먼저 찾아볼 창구 | `PostLookupService`, `MemberService` |
| 도메인 전용 부품(`@Component`·`object`) | ✅ 같은 규칙을 여러 도메인이 함께 쓸 때 | `PasswordStrengthPolicy`, `UrlMetadataExtractor` |
| 이벤트·`*Port`·DTO·값 묶음 | ✅ | `MemberPurgedEvent`, `PostCommentPort`, `CategoryInfo` |
| 저장소·엔티티 | ❌ `ModuleBoundaryRulesTest` — 테이블 구조가 밖으로 새면 바꿀 때 영향받는 곳을 그 도메인 안에서 다 찾을 수 없다 | — |

- **부품까지 막지 않은 이유** — 부품을 직접 써서 생긴 버그를 찾지 못했고, 막으면 전달만 하는 함수가 Service마다 는다.
- **다시 볼 때** — 밖에서 쓰라고 만들지 않은 부품을 다른 도메인이 실수로 쓰는 일이 실제로 생길 때, 또는 Spring Modulith를 다시 검토할
  때(§11). 그 전에는 공개 범위를 따로 표시하지 않는다.

**다른 도메인에 일을 시키는 방법** — 기본은 직접 부르기다. 상대가 이미 나를 참조하고 있어 직접 부르면 순환이 생길 때만 `*Port`나 이벤트를
쓴다(2026-12-21 사용자 결정). 다른 도메인을 거쳐 돌아오는 참조도 "참조한다"로 본다 — 방향은 §1 패키지 그래프로 확인한다.

| 상대가 나를 참조하나 | 답이 필요한가 | 방법 | 예 |
|---|---|---|---|
| 아니오 | 상관없음 | 상대의 Service를 직접 부른다 | post → member: `MemberService.findProfiles` |
| 예 | 예 | `*Port`를 내가 정하고 상대가 구현한다(§7-8) | post → comment: `PostCommentPort.countByPostIds`, notification → comment: `NotificationCommentPort.findByIds` |
| 예 | 아니오 | 이벤트로 알린다(§7-5, 커밋 뒤에 할 일이면 §7-6) | post → comment: `PostDeletingEvent` |

- **순환이 없으면 이벤트를 쓰지 않는다** — 누가 그 일을 하는지 코드를 따라가기 어려워지고, 듣는 쪽을 빠뜨려도 오류가 나지 않는다.
- **막는 검사** — 직접 불러서 생긴 순환은 테스트가 막는다(§2). 직접 불러도 되는 곳에 `*Port`나 이벤트를 쓴 것은 리뷰로 본다.

### 파일별 역할

| 파일 | 역할 | 하지 않는 것 |
|---|---|---|
| `*Controller.kt` | 인증 추출 → (필요하면) 레이트리밋 → Service 위임 → `ApiResponse` 반환. Service가 돌려준 스칼라를 응답 DTO로 감싸는 것은 된다(아래 "허용하는 것") | Repository·엔티티 참조, 비즈니스 분기, 숫자 상태코드 |
| `*Service.kt` | 검증 · 권한 · 예외 throw · 엔티티 → 응답 DTO 변환(직접, `*Assembler`, DTO의 `companion from()`) · 트랜잭션 경계 | HTTP 개념(쿠키·헤더·서블릿·`ApiResponse`) |
| `*Repository.kt` | 쿼리 메서드(파생·JPQL·네이티브) | 예외 throw, 비즈니스 판단 |
| `*RepositoryCustom` + `*RepositoryImpl` | Criteria API가 필요한 동적 조회(`PostRepositoryImpl`, `BookmarkRepositoryImpl`) | 위와 같음 |
| `Table*.kt` | JPA 엔티티 | 비즈니스 규칙(§9에 예외 있음) |
| `*DTO.kt` | 도메인별 Request/Response `data class` 모음 — 요청은 `*Request`, 응답은 `*Response` 접미사, nullable은 명시, 목록 기본값은 `= emptyList()`. 잡에만 넘기는 `*JobEvent`도 여기 둔다 | 컨트롤러·서비스 파일 안에 DTO 정의 |
| `*Events.kt` | 그 기능이 알리는 이벤트 모음(아래 "이벤트") | 요청·응답이나 잡에만 넘기는 값 정의 |

**의도적으로 허용하는 것** (2026-10-25·26 점검에서 규칙을 코드에 맞춰 정정):

- **컨트롤러가 Service의 스칼라 결과를 응답 DTO로 감싸기** — `AuthController`는 `AuthResult`를 쿠키(refresh 토큰)와
  본문(`TokenResponse`)으로 가르고, `InteractionController`는 처리 건수를 `BatchResultResponse`로 감싼다. 엔티티를 만지지
  않으므로 허용한다(2026-10-26 정정 — 그 전에는 "DTO 변환은 Service"라고만 적었다). 컨트롤러가 엔티티를 모른다는 경계는
  `controllersMustNotDependOnEntities`가 막는다.

- **컨트롤러 레이트리밋** — 한도는 사용자 요청 경로에만 걸어야 한다. 봇(`FeedItemProcessor`)은 `PostService`를 직접
  부르므로, 한도를 Service에 두면 봇까지 막힌다(`PostController` companion 주석). 그래서 글 등록·링크 미리보기·이미지 업로드 시작·
  이메일 중복 검사는 컨트롤러가 `rateLimitService.consume(...)`을 먼저 부른다. 검색 임베딩 한도는 컨트롤러(`PostController`,
  `BookmarkFolderController`)가 `tryConsume`으로 만들어 넘기고 임베딩이 필요한 요청에서만 쓴다(넘어도 막지 않고 키워드 검색으로 강등한다). 로그인·가입·비밀번호 재설정처럼 Service
  안에서 판정이 갈리는 한도는 지금처럼 Service에서 건다. 링크를 다시 읽는 글 수정(`PostService.updatePost`)도 저장된 링크와 비교해야
  알 수 있어 Service에서 센다. 댓글(`CommentService.requireWithinRateLimit`)도 같은 이유로 Service에서 센다 — 외부 링크를 다시 읽는 수정만
  등록·답글과 합쳐 세고, 댓글을 쓰는 봇은 없다. 비밀번호를 맞혀 보는 시도는 로그인·비밀번호 변경·탈퇴가 모두 `PasswordAttemptLimiter`(member)로 센다(시간 창이 아니라 이어서 틀린 횟수라 별도 표를 쓴다). 조회 기록의 조회자 판단(`PostService.recordView`)도 Service에 둔다 —
  요청을 막는 한도가 아니라 조회수를 올릴지 정하는 규칙이고, 봇은 이 메서드를 부르지 않는다(§7-3).
- **다른 도메인 Repository·엔티티 직접 사용 금지** — 예전에는 interaction의 `BookmarkRepositoryImpl`이 post의 `TablePost`를 조인했다.
  2단계(`docs/plans/2026-11-16-be-structure-stage2.md`)에서 그 패키지의 Service에 묻는 방식으로 바꿔 0곳이 됐고(2026-11-17, 처음 57곳),
  새로 쓰는 것은 `ModuleBoundaryRulesTest`가 막는다. 같은 테스트가 `@Query` 문자열에 글자로 적은 다른 패키지의 엔티티·테이블 이름도
  막는다(`@Query`가 아닌 곳에 적은 SQL 문자열, 이름으로 부르는 쿼리, `@JoinTable`·`@SecondaryTable`의 테이블 이름은 보지 못한다 — 지금 코드에는 없다). `tools/*Runner`는 이 규칙들의 대상이 아니다(§1). Service끼리의
  순환은 지금처럼 `servicesMustNotHaveCrossDomainCycles`가 막고, 순환이 생기면 `PostResponseAssembler`처럼 자기를 부르는
  Service를 참조하지 않는 조립기로 뺀다(§7-8). 조립기가 `CategoryService`·`MemberService`처럼 post를 모르는 Service에 묻는 것은 순환이 아니다.
  2026-12-19에 목록 조회에만 JOIN을 허용할지 다시 검토했고, 지금처럼 JOIN 없이 묻는 방식을 유지하기로 했다(사용자 결정,
  `docs/plans/2026-12-19-finder-criteria.md`). 한 기능의 테이블을 다른 기능이 직접 읽으면 그 기능의 규칙(비공개 글 숨기기 등)이 두 곳에
  적힌다. 대신 쪽을 채우려고 다시 읽는 코드가 생기고, 그 코드는 `*Finder`에 둔다(아래 "역할 접미사").
- **global → domain 0쌍** — 예외가 없고 `globalMustNotDependOnDomain`이 막는다. 마지막 1쌍이던 `SecurityConfig` →
  `SessionAuthenticationFilter`(필터 체인 구성)는 `SecurityConfig`가 global의 `RequestAuthenticationFilter` 타입으로 받고 auth의
  필터가 그것을 구현하게 바꿔 없앴다(2026-11-16, `docs/plans/2026-11-16-be-structure-stage2.md` PR-3). 범용 레이트리밋이 auth의 카운터 테이블을 쓰던 2쌍은 저장소를
  `global/ratelimit`으로 옮겨 없앴다(2026-11-15, `docs/plans/2026-11-15-be-structure-stage1.md`).
- **패키지 위치 예외** — 외부 연동인 `SupabaseStorageClient`가 `global/common`에, FCM의 Controller·Entity·Repository가
  `infra/fcm`에 있다. 옮기지 않는다(새 외부 연동은 `infra/<기술>/`에 둔다).

### 함수 이름

첫 동사가 "없을 수 있나, 예외를 던지나"를 알려 준다. 부르는 쪽이 함수 안을 열지 않아도 null과 예외를 어떻게 다룰지 알게 하려는
것이다(2026-12-19 사용자 결정, `docs/plans/2026-12-19-be-naming-rules.md`). 지우는 함수는 첫 동사가 무엇이 없어지고 무엇이 남는지도 알려
준다. 지우는 낱말 네 개와 `resolve…`의 뜻은 2026-12-21에 더했다(사용자 결정, `docs/plans/2026-12-21-verb-dictionary.md`).

| 이름 | 약속 | 예 |
|---|---|---|
| `find…` | 없을 수 있다 — null이나 빈 목록을 돌려준다. 다른 코드가 쓸 목록도 여기에 든다 | `MemberService.findRole`, `CategoryService.findCategoryInfosByIds` |
| `get…` | 반드시 있다 — 없으면 예외를 던진다. 목록은 화면에 보낼 응답(`*Response`)일 때만 쓴다 | `PostService.getPostById`, `CommentService.getComments` |
| `is…` · `has…` | Boolean만 돌려준다 | `MemberService.isEmailAvailable` |
| `check…` | 확인한 결과를 값으로 돌려준다 | `MemberService.checkNicknameAvailability` |
| `require…` | 권한·상태·한도가 맞지 않으면 예외를 던진다 | `PostLookupService.requireVisible`, `RateLimitService.requireNotExceeded` |
| `validate…` | 입력값이 틀리면 예외를 던진다 | `SafeUrlValidator.validate`, `PasswordStrengthPolicy.validate` |
| `assert…` | 쓰지 않는다 — `require…`나 `validate…`를 쓴다 | — |
| `to…` · `from` | 다른 타입으로 바꾼다. 결과 타입의 companion에 두면 `from`이다 | `PostResponseAssembler.toResponse`, `AccountResponse.from` |
| `delete…` | 그것 자체를 없앤다 | `PostService.deletePost` |
| `remove…` | 묶음에서 뺀다 — 뺀 것은 남는다 | `InteractionService.removeBookmarkFolder`(마지막 폴더에서 뺄 때 북마크도 지우는 것은 `removeBookmarkIfEmpty`를 켠 때뿐이다) |
| `clear…` | 딸린 것을 한 번에 비운다 | `InteractionService.clearBookmarkFolders`, `PasswordAttemptLimiter.clearLogin` |
| `purge…` | 정해진 때 도는 잡이 기한이 지났거나 안 쓰는 것을 치운다 | `RateLimitService.purgeExpired`, `OrphanImageGCService.purgeOrphans` |
| `resolve…` | 받은 값을 풀어 실제로 쓸 값을 정한다. DB에서 찾기만 하면 `find…`·`get…`이다 | `ClientIPResolver.resolve`, `BookmarkFolderService.resolveFolderKey` |

여러 개짜리 함수는 복수형으로 쓴다. 목록을 돌려주든 id로 찾는 표를 돌려주든 같고, 하나짜리와 `s` 한 글자만 달라도 된다
(2026-12-21 사용자 결정으로 12-20의 `List`·`Map` 접미사를 되돌렸다, `docs/plans/2026-12-21-plural-naming.md`).

| 돌려주는 것 | 이름 | 예 (하나짜리 / 여러 개짜리) |
|---|---|---|
| 목록, id로 찾는 표 | 복수형 | `PostResponseAssembler.toResponse` / `toResponses`, `MemberService.getProfile` / `findProfiles`, `PostCommentPort.countByPostId` / `countByPostIds` |
| 없다 — 여러 개에 같은 일을 한다 | `…All` | `PostLookupService.requireVisible` / `requireAllVisible` |

- **하는 일로 짓는다** — 함수 이름에 `Job`을 넣지 않는다. 잡 처리기(`*JobHandler`)가 부르는 함수도 누가 부르는지가 아니라 하는 일로
  이름 짓는다(`PostAIService.analyzePost`, `OGThumbnailService.createThumbnail`). 같은 함수를 잡 밖(백필 도구)에서도 부르기 때문이다.
  `Job`이라는 말은 클래스 이름(`*JobHandler`·`*JobPublisher` 등)과 `global/job`에만 쓴다(2026-12-21 사용자 결정,
  `docs/plans/2026-12-21-job-function-naming.md`).
- **막는 검사** — `NamingRulesTest`가 이름과 반환형이 어긋난 함수와, 이름에 `Job`이 든 함수(`global/job` 제외)를 막는다.
  `require…`·`validate…`가 정말 예외를 던지는지와 `get…`이 없을 때 예외를 던지는지는 반환형에 드러나지 않아 리뷰로 본다.
  `delete…`·`remove…`·`clear…`·`purge…`·`resolve…`를 표의 뜻대로 썼는지도 같은 이유로 리뷰로 본다.
- **보지 않는 곳** — 컨트롤러(함수 이름이 공개 스펙에 실릴 수 있다), 저장소(Spring Data가 이름을 문법으로 읽는다), `tools/`,
  `global/config`, 루트 패키지.
- **예외** — `Authentication?.getUserId()`·`getSessionFamilyId()`는 null을 돌려주지만 이름을 유지한다. 컨트롤러 전체가 쓰는 이름이고,
  null 처리를 빠뜨리면 컴파일러가 잡는다. 목록을 다른 값과 함께 담은 `KeysetSlice`·`LikedPostIds`는 안의 목록이 빌 수 있어 `find…`가
  돌려줘도 된다. 예외를 더하려면 `NamingRulesTest`의 목록에 이유와 함께 적는다.

### 약어 표기

두 글자 약어는 두 글자 모두 대문자로, 더 긴 약어는 첫 글자만 대문자로 쓴다. 클래스·파일·함수·변수에 모두 적용한다(2026-12-21 사용자
결정, `docs/plans/2026-12-21-two-letter-acronyms.md`). Kotlin 공식 규칙이다: _"두 글자 약어는 두 글자 모두 대문자. 예: `IOStream`"_,
_"두 글자보다 길면 첫 글자만 대문자. 예: `XmlFormatter`, `HttpInputStream`"_ (번역,
[Kotlin 코딩 규칙](https://kotlinlang.org/docs/coding-conventions.html)).

| 약어 | 예 |
|---|---|
| 두 글자(AI, OG, GC, IP, DB, LD) | `AIStatus`, `OGThumbnailService`, `OrphanImageGCService`, `ClientIPResolver`, `linkOGImage` |
| 세 글자 이상(URL, FCM, RSS) | `UrlMetadata`, `FcmService` |
| 변수·함수 이름의 맨 앞 | 모두 소문자 — `aiStatus`, `ogImage` |

그대로 두는 이름:

| 이름 | 이유 |
|---|---|
| `userId`의 `Id` | API 필드 이름과 이어져 있다. Kotlin 문서에는 언급이 없고, Microsoft 표기표도 `ID`가 아니라 `Id`를 쓴다([.NET 대소문자 규칙](https://learn.microsoft.com/en-us/dotnet/standard/design-guidelines/capitalization-conventions)) |
| 저장소의 `findAllByAiStatusInAndCreatedAtBefore`, `findAllByUserIdInAndAiSummaryIsNull` | Spring Data가 함수 이름에서 엔티티 필드 `aiStatus`·`aiSummary`를 찾는다. 이름으로 조회문을 만드는 함수는 모두 같다 |
| `PostOGController.getPostOgHtml` | 함수 이름이 공개 스펙의 `operationId`라 FE 생성 코드가 바뀐다 |
| `*DTO.kt` 파일 이름 | 구조 테스트와 문서가 이 이름으로 파일을 찾는다. 클래스 이름에는 `DTO`를 붙이지 않는다 |
| 로그 앞머리 `[OgThumbnail]`·`[OgThumbnailBackfill]`·`[OrphanImageGc]` | 지난 로그와 같은 글자로 찾으려고 둔다 |

`durationMs`의 `Ms`처럼 낱말을 줄인 것은 약어로 보지 않는다. `NamingRulesTest`가 위 표의 두 글자 약어를 클래스·필드·함수·매개변수
이름에서 검사한다. 새 두 글자 약어를 쓰기 시작하면 테스트의 목록에도 더한다. 지역 변수, 테스트
코드, 값을 저장하지 않는 프로퍼티(인터페이스의 `val` 등)는 보지 않는다. 함수와 매개변수는 저장소·컨트롤러·`tools/`·`global/config`·루트
패키지에서도 보지 않는다. 이런 곳은 리뷰로 본다.

### 이벤트

한 기능이 "이런 일이 있었다"고 알리면(`publishEvent`) 다른 코드가 듣고 자기 할 일을 한다. 언제 이벤트를 쓰는지는 위 "다른 도메인에 일을
시키는 방법"과 §7-5·§7-6에 있고, 여기서는 이름과 위치만 정한다(2026-12-21 사용자 결정, `docs/plans/2026-12-21-event-naming-and-location.md`).

| 대상 | 규칙 | 예 |
|---|---|---|
| 알리는 이벤트의 이름 | 일어난 일로 짓고 `Event`로 끝낸다. 내는 조건과 뜻이 같아야 한다 | `MemberPurgedEvent`, `PostContentCrawledEvent` |
| 알리는 이벤트의 위치 | 그 기능의 `<기능>Events.kt` 하나에 모은다 | `post/PostEvents.kt` |
| 받는 함수의 이름 | `on` + 이벤트 이름(끝의 `Event`는 뺌) | `onMemberPurged(event: MemberPurgedEvent)` |
| 잡에만 넘기는 값 | 알리는 것이 아니라 `*JobEvent`로 짓고 `*DTO.kt`에 둔다 | `OGThumbnailJobEvent` |

- **내는 조건과 뜻이 같아야 하는 이유** — `PostContentCrawledEvent`의 옛 이름은 `PostCreatedEvent`였다. 글을 수정하며 페이지를 다시 읽었을
  때도 내고 본문이 없는 등록에서는 내지 않아(봇 글은 RSS 본문이 있으면 낸다), 이름만 믿고 "새 글 알림"을 붙이면 틀린 동작이 된다.
- **`handle…`을 쓰지 않는 이유** — `GlobalExceptionHandler`에서 예외를 처리하는 함수와 잡 처리기(`JobHandler.handle`)의 이름이다.
- **일어난 일이 아닌 이름 둘** — `PostDeletingEvent`는 지우기 직전에 내야 해서 "지우는 중"으로 짓는다(§7-5). `CommentPostProcessEvent`는
  시킬 일의 이름이지만 그대로 둔다. `CommentPostProcessService`·`CommentPostProcessJobHandler`와 앞 이름이 같아 함께 찾을 수 있고, 잘못
  읽힐 상황을 찾지 못했다.
- **검사** — `NamingRulesTest`가 받는 함수의 이름과, 이름이 `Event`로 끝나는 클래스의 위치를 막는다. `Event`로 끝나지 않는 이벤트, `*JobEvent`의
  위치, `tools/`·`global/config`·루트 패키지·컨트롤러·저장소, 이름이 내는 조건과 맞는지는 리뷰로 본다.

### 역할 접미사

`@Component`·`@Service`를 붙인 클래스의 이름은 이 표의 접미사로 끝난다(`NamingRulesTest`가 이 표를 읽어 비교한다). 새 역할이면
코드보다 먼저 이 표에 뜻과 함께 더한다. `object`와 `data class`는 검사하지 않는다.

이름이 `*Service`면 `@Service`, 나머지 접미사면 `@Component`를 붙인다(2026-12-21 사용자 결정, `NamingRulesTest`가 막는다). 지금 Spring에서는 둘의
동작이 같아 읽는 사람에게 주는 뜻만 다르다. Spring은 서비스 계층에 `@Service`를 권할 뿐 어디까지가 서비스인지는 팀에 맡긴다 —
_"개별 팀이 뜻을 좁혀서 알맞게 쓸 수 있다"_ (번역,
[`@Service` 문서](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/stereotype/Service.html)). 하는 일로 가르면
경계가 사람마다 달라 테스트로 막을 수 없어서 이름으로 가른다.

| 접미사 | 뜻 | 예 |
|---|---|---|
| `*Service` | 한 도메인의 업무 처리나 다른 패키지가 묻는 창구(위 "파일별 역할") | `PostService`, `PostLookupService`, `PostMemoService`(글쓴이가 아니어도 할 수 있는 메모 쓰기) |
| `*Finder` | 다른 기능에 물어 가며 한 쪽을 채우는 목록 조회 하나를 맡아, 어떤 항목이 어떤 순서로 나오고 다음 쪽이 있는지 정함. 응답은 만들지 않는다(떼는 기준은 표 아래) | `BookmarkedPostFinder`, `MyCommentFinder` |
| `*Flow` | 여러 Service가 함께 쓰는 처리 순서 하나. 순서 안의 조회는 부르는 쪽이 넘긴다 | `PostSearchFlow` |
| `*Assembler` | 여러 Repository를 모아 응답 DTO를 조립(트랜잭션은 호출부 것을 씀) | `PostResponseAssembler` |
| `*Processor` | 잡이나 외부 호출이 낀 흐름의 DB 작업을 독립된 짧은 트랜잭션으로 처리(같은 클래스 self-invocation을 피하려는 별도 빈) | `FeedItemProcessor`, `PostAIResultProcessor`, `PostWriteProcessor` |
| `*JobHandler` | 맡겨진 뒷일 한 종류를 받아 Service를 부름(`JobHandler` 구현) | `AIAnalysisJobHandler` |
| `*JobPublisher` | 뒷일을 넘기는 방식 하나(`JobPublisher` 구현) | `LambdaJobPublisher` |
| `*EventListener` | 다른 패키지가 낸 이벤트를 듣고 자기 데이터만 정리(같은 트랜잭션, §7-5) | `InteractionMemberEventListener` |
| `*Port` | 다른 패키지에 묻고 싶은 것을 묻는 쪽이 정한 인터페이스(§7-8). 구현은 그 데이터를 가진 패키지가 한다 | `PostCommentPort` |
| `*Adapter` | 다른 패키지의 `*Port`를 자기 저장소로 구현 | `CommentCountAdapter` |
| `*Client` | 외부 서비스 하나를 부름(HTTP API든 AWS SDK든, 기준은 표 아래) | `GeminiClient`, `MailClient`, `YoutubeVideoClient` |
| `*Storage` | 파일 저장소의 인터페이스와 그 구현 | `S3ImageStorage` |
| `*Urls` | 저장한 파일의 공개 주소와 id를 서로 바꿈 | `UploadedImageUrls` |
| `*Invoker` | 다른 실행 환경(Lambda)을 부름 | `LambdaSelfInvoker` |
| `*Runner` | 맡은 일을 이름으로 찾아 실행 | `JobRunner` |
| `*Limiter` | 횟수를 세어 한도를 넘으면 막음 | `PasswordAttemptLimiter` |
| `*Lock` | 같은 키의 요청을 한 줄로 세움 | `AdvisoryLock` |
| `*Cleaner` | 쓰지 않게 된 데이터를 지움 | `UploadedImageCleaner` |
| `*Filter` | 컨트롤러 앞에서 요청을 거르는 서블릿 필터 | `SessionAuthenticationFilter` |
| `*Validator` · `*Parser` · `*Extractor` · `*Normalizer` · `*Classifier` · `*Detector` | 한 가지 판단·변환 | `SafeUrlValidator`, `FeedParser` |

상태도 의존성도 없으면 `object`(예: `WeakTitleDetector`, `SecureToken`, `ClientIPResolver`), 다른 빈이나 I/O가 필요하거나
테스트에서 mock해야 하면 `@Component`(예: `FeedParser`, `UrlMetadataExtractor`)로 둔다. I/O 없는 순수한 부분은 별도
함수로 떼어 네트워크 없이 테스트한다(`FeedParser.parse(xml)`, `YoutubeVideoClient`의 `internal fun parseSnippet`).

**외부 서비스를 부르면 `*Client`** — 외부 서비스를 부르기만 하는 클래스는 `*Client`다(2026-12-21 사용자 결정,
`docs/plans/2026-12-21-external-client-naming.md`). 외부 호출은 느리고 실패할 수 있어 트랜잭션 안에서 기다리면 안 되는데(§6), `*Service`면
부르는 쪽에서 우리 안의 업무 처리와 구분되지 않는다. 부르면서 자기 DB도 함께 다루면 업무 처리라 `*Service`다 — `FcmService`는 알림을 보내면서
죽은 토큰을 지운다. 표의 더 좁은 접미사가 맞으면 그것을 쓴다 — `ImageStorage`·`ThumbnailStorage`를 구현하면 `*Storage`, Lambda를 부르면
`*Invoker`다. `SupabaseStorageClient`는 이 인터페이스를 구현하지 않고 옛 이미지의 목록 조회와 삭제만 해서 `*Client`다. `NamingRulesTest`가
`RestClient`·AWS SDK·`java.net.http`를 직접 쓰는 `*Service`를 막는다. Firebase SDK는 `FcmService` 때문에, Jsoup은 HTML 정리에도 쓰여 보지
않는다.

**`*Finder`로 떼는 기준** — 한 쪽을 채우려고 다른 기능에 묻고, 그 답에 맞춰 다시 읽거나 순서를 맞추는 목록이면 `*Finder`로
뗀다(2026-12-19 사용자 결정, `docs/plans/2026-12-19-finder-criteria.md`). Spring의 규칙이 아니라 이 레포의 규칙이다.

| 목록 | Finder로 떼나 | 이유 |
|---|---|---|
| 북마크(`BookmarkedPostFinder`), 내 댓글(`MyCommentFinder`) | 뗀다 | 볼 수 있는 글인지 post에 묻고, 빠진 만큼 다시 읽거나(내 댓글, 북마크 최신순·오래된순) post가 준 순서에 맞춘다(북마크의 나머지 정렬·검색) |
| 피드(`PostService.getPostsByCursor`) | 떼지 않는다 | 글 조회 한 번으로 내용과 순서가 정해진다 |
| 댓글 목록(`CommentService.getComments`) | 떼지 않는다 | 다 읽은 뒤 작성자 이름·좋아요·링크 카드를 붙일 뿐이다. 항목과 순서는 바뀌지 않는다 |

Service에는 권한 확인, cursor 문자열을 풀고 만들기, 응답 만들기, 트랜잭션이 남는다. 이 기준은 코드 모양으로 가려내기 어려워
테스트로 막지 않고 리뷰로 본다.

### 조회 함수의 인자를 묶을 때

인자가 많아 부르는 줄만 보고 뜻을 알 수 없으면 이렇게 나눈다(2026-12-19 사용자 결정,
`docs/plans/2026-12-19-bookmark-finder-params.md`). 몇 개부터 묶을지는 정하지 않았다. 예는 `BookmarkedPostFinder.findAfter`와
`PostRepository.findPostsAfter`다.

| 값 | 두는 곳 | 예 |
|---|---|---|
| 무엇을 찾나 — 쪽을 넘겨도 바뀌지 않는 값 | `data class` 하나(`*Query`) | `BookmarkListQuery`(회원, 폴더, 검색어, 검색어 임베딩), `PostListQuery`(회원, 카테고리, 작성자, 검색어 등) |
| 어떤 순서로 어느 쪽을 읽나 | 함수 인자 그대로 | 정렬, cursor(`after`), 개수, 건수를 셀지 |
| 함께 쓸 수 없는 값 | `sealed interface` 하나 | `BookmarkFolderFilter`(전체, 미분류, 폴더 하나) |

- **화면이 보낸 글자는 Service가 값으로 바꿔 넘긴다** — 저장소가 `"isMyPosts"` 같은 글자를 직접 풀면 모르는 글자가 조용히 무시된다.
  함께 켤 수 있는 조건은 `PostListQuery.onlyMine`·`onlyPrivate`처럼 조건마다 이름 붙은 칸을 둔다(2026-12-19 사용자 결정,
  `docs/plans/2026-12-19-post-list-query.md`).
- **정렬을 조건에 넣지 않는 이유** — 정렬을 바꿔도 찾는 항목은 같고, 정렬은 cursor에 담기는 값의 모양과 짝이다. Spring Data의
  [`findAll(spec, sort)`](https://docs.spring.io/spring-data/jpa/reference/4.2/api/java/org/springframework/data/jpa/repository/JpaSpecificationExecutor.html)도
  조건과 정렬을 따로 받는다. 인자를 이렇게 묶으라고 적은 공식 규칙은 찾지 못했고, 나누는 기준은 이 레포의 것이다.
- **Boolean 인자** — 부르는 줄만 보고 뜻이 분명하지 않으면 이름을 적는다(`withTotal = true`).
  [Kotlin 코딩 규칙](https://kotlinlang.org/docs/coding-conventions.html#named-arguments)을 따른 것이다.

### 클래스와 함수가 커졌을 때

아래 숫자를 넘으면 **나눌 덩어리가 있는지 한 번 본다.** 꼭 나누라는 뜻이 아니고 테스트로 막지도 않는다(2026-12-21 사용자 결정).
줄 수는 빈 줄과 주석을 빼고 센다.

| 대상 | 참고 숫자 | 숫자의 출처 |
|---|---|---|
| 함수 하나 | 60줄 | Kotlin 검사 도구 detekt의 [기본 설정](https://github.com/detekt/detekt/blob/main/detekt-core/src/main/resources/default-detekt-config.yml) `LongMethod` |
| 클래스 하나 | 600줄 | 같은 설정의 `LargeClass` |
| 생성자로 받는 부품 | 10개 | 이 레포가 정한 값. detekt 기본값은 6개인데, 지금 코드에는 그보다 많이 받는 서비스가 여럿 있어 그대로 쓰지 않았다 |

- **나눈다** — 따로 이름을 붙일 수 있는 일이 섞여 있을 때. 예: 부품이 11개이던 `CommentService`에서 댓글에 든 이미지 파일을 지우는 일을
  `CommentImageService`로 뗐다(2026-12-21 사용자 결정, `docs/plans/2026-12-21-comment-image-service.md`). 같은 날 알림함 저장을 더해 다시
  11개가 됐지만, 새 부품 `NotificationService`가 그 일을 모두 맡고 있어 더 뗄 덩어리가 없다.
- **숫자보다 작아도 뗀다** — 하는 일이 다를 때. 예: 북마크 목록을 여러 번 나눠 읽어 채우는 일은 `BookmarkFolderService`가 아니라
  `BookmarkedPostFinder`에 있다(위 "역할 접미사"의 `*Finder` 기준).
- **그대로 둔다** — 한 가지 일이 그냥 길 때. 예: 자판 변환 `HangulKeyboardConverter.en2ko`는 68줄이지만 처음부터 끝까지 변환 하나다.
- **`PostService`도 그대로 둔다** — 부품이 13개라 숫자를 넘지만 2026-12-21에 살펴보고 두기로 했다(사용자 결정). 하는 일이 모두 글 자체의
  일이고, 저장·검색 순서·응답 만들기는 이미 `PostWriteProcessor`·`PostSearchFlow`·`PostResponseAssembler`에 있어 198줄로 짧다. 섞여 있어서
  생긴 버그가 나오거나 줄 수가 숫자에 가까워지면 다시 본다. 그때 먼저 볼 덩어리는 목록 읽기(`getPostsByCursor`와 필터)다.
- **테스트로 막지 않는 이유** — 2026-12-21에 재 보니 함수 574개의 가운데 값이 7줄이고 60줄을 넘는 것은 3개뿐이라 막을 문제가 거의
  없었다. 막아 두면 숫자를 맞추려고 뜻 없이 쪼갠 함수가 생길 수 있다.

---

## 4. 응답·에러 계약

### 성공 — `ApiResponse<T>`

```kotlin
return ApiResponse(HttpStatus.OK.value(), "Link preview", postService.previewLink(userId, url))
```

- status는 반드시 `HttpStatus.X.value()` — 숫자 리터럴을 쓰지 않는다(`HttpStatusLiteralTest`가 막는다).
- **HTTP 상태는 본문 status와 같다.** 자원을 만드는 POST는 `@ResponseStatus(HttpStatus.CREATED)` + 본문 `HttpStatus.CREATED`,
  그 밖은 200이다(`본문 status가 201인 엔드포인트는 HTTP 상태도 201이다`). 2026-10-26 전에는 생성 5곳이 본문만 201이었다.
- 응답 헤더(쿠키·캐시)를 붙이는 곳만 `ResponseEntity<ApiResponse<T>>`를 쓴다 — `AuthController`의 쿠키 6곳(로그인·갱신·로그아웃·전체 로그아웃·비밀번호 변경·탈퇴), `AdminAuthController`의 쿠키 4곳(패스키 확인·패스키 등록·갱신·로그아웃),
  `CategoryController`의 목록(`ResponseEntity는 응답 헤더를 붙이는 엔드포인트만 반환한다`). 상태만 바꿀 때는 `@ResponseStatus`다.
- **HTML을 주는 엔드포인트 하나만 `ApiResponse`로 감싸지 않는다** — `PostOGController.getPostOgHtml`(`GET /og/post/{id}`,
  `ResponseEntity<String>`, `text/html;charset=UTF-8`)이다. 메신저 미리보기 봇은 JSON을 읽지 않고 HTML의 `<meta property="og:*">`만
  읽는다(2026-11-19, FE `docs/plans/2026-11-19-post-link-in-app-and-og.md` Phase 2-1). 반환 규칙 검사의 예외 목록(`htmlEndpoints`)에
  이 하나만 있다. `@Controller`로 바꿔 검사를 피하면 `@RestController` 기준의 레이어 규칙(§2)에서 빠지므로 그렇게 하지 않는다.
- `data`는 `*DTO.kt`의 이름 있는 타입이다 — `Map`은 OpenAPI 스키마 이름이 생기지 않아 FE 생성 타입이 익명이 된다
  (`응답 데이터에 이름 없는 Map을 쓰지 않는다`).
- `message`는 FE가 화면에 쓰지 않는다(FE는 `TEXTS`로 문구를 정한다) — 언어가 섞여 있어도 계약 문제는 아니다.
- 응답 스키마는 PR마다 `api-compat`가 운영 스펙과 비교한다 — FE를 깨는 변경(필드 삭제·타입 변경·필수 요청 필드 추가, 정해진 값을
  더하거나 뺌)이면 실패하고, 의도한 변경이면 PR에 `breaking-api` 라벨을 붙인다(`docs/CI-CHECK-GATE.md` §4.1).

### 실패 — 예외를 던지고 핸들러가 `ErrorResponse(status, code, message)`로 바꾼다

`code`는 대문자 SNAKE_CASE(`FOLDER_NOT_FOUND`)로, FE가 분기에 쓰는 계약이다. `message`는 로그·디버깅용이다. 비밀번호를 틀린
응답에는 몇 번째인지(`failedAttempts`)와 몇 번이면 잠기는지(`maxAttempts`)가 더 붙는다. 값이 없으면 칸 자체를 싣지 않는다.

예외 선택 기준:

| 상황 | 던질 것 |
|---|---|
| 클라이언트 입력이 틀림(빈 값·길이 초과·형식) | `InvalidInputException` → 400 `INVALID_INPUT` |
| 대상이 없음(또는 볼 권한이 없어 없는 것처럼 보여야 함) | `PostNotFoundException` 등 `*NotFoundException` → 404 전용 code |
| 권한 없음(존재를 숨길 필요가 없을 때) | `ForbiddenException` → 403 |
| 동시 요청·중복 | 전용 예외(`DuplicateNicknameException` 등) 또는 전역 409 안전망 |
| **있어서는 안 되는 내부 불변조건 위반**(인증된 principal이 UUID가 아님 등) | `IllegalStateException` → 전용 핸들러 없이 500 |
| ~~`IllegalArgumentException`~~ | **쓰지 않는다**(`appCodeMustNotConstructIllegalArgumentException`) — 핸들러는 라이브러리가 잘못된 인자로 던진 IAE만 받는 400 안전망이다. 예전에 404 `NOT_FOUND`로 매핑해 입력 오류가 "없음"으로 나갔다 |

새 예외 클래스는 `global/exception/`에 만들고 `GlobalExceptionHandler`에 `@ExceptionHandler`를 추가한다 —
`ExceptionHandlerCoverageTest`가 빠뜨림을 잡는다. 새 code는 `ErrorCode`에 HTTP 상태와 함께 더하고 아래 표에도 적는다 —
어긋나면 `ErrorCodeDocTest`가 실패한다. Spring MVC 표준 예외(설치된 `ResponseEntityExceptionHandler`의 목록)가
500 안전망으로 떨어지지 않는지는 `SpringMvcExceptionCoverageTest`가 본다. FE가 code로 분기해야 하면 FE `shared/config/error-code.ts`에도 추가한다.

오류 응답은 스펙에도 실린다(2027-01-02). `GlobalExceptionHandler.handleException`에 적은 `default` 응답을 springdoc이 모든 API에 붙이고,
`ErrorCode`는 이름 있는 목록으로 나간다(`OpenApiSpecExportTest`가 확인한다). FE와 관리자 사이트가 자기가 쓰는 code를
컴파일할 때 검사하게 하려고 실었다. code를 더하거나 빼는 PR은 `api-compat`가 실패하고 `breaking-api` 라벨이 필요하다. 붙이기 전에 볼 것은
`docs/CI-CHECK-GATE.md` §4.1에 있다. 405·415처럼 Spring이 상태를 정하는 오류는 목록에 없는 상태 이름이 나가서, 스펙의 `code`는
`ErrorCode`와 문자열을 함께 받는다.

막힌 요청 다섯 가지(`FORBIDDEN`, `ACCESS_DENIED`, `ADMIN_NETWORK_NOT_ALLOWED`, `PASSWORD_LOCKED`, `RateLimitExceededException`의 code)는
처리기가 `[Denied]`로 시작하는 WARN 한 줄을 남긴다. code·메서드·경로·회원 id·IP가 들고 `?` 뒤는 뺀다. 권한이나 한도 때문에 막는 예외를 새로 더하면
그 처리기에서도 `logDenied`를 부른다(빠뜨려도 검사가 잡지 못한다). 401과 `EMAIL_NOT_VERIFIED`는 평소에도 늘 생겨 남기지 않는다.
`CustomAccessDeniedHandler`도 남기지 않는다. 지금 URL 규칙에서는 로그인한 회원이 거기서 막히는 경우가 없고, URL 규칙에 역할을 쓰게 되면
더해야 한다. 처리기에 닿기 전에 막히는 403 두 가지(CloudFront를 거치지 않은 요청, 허용하지 않은 출처의 CORS 요청)도 남지 않는다. 찾는 법은 [`DEPLOY.md`](DEPLOY.md) "운영 로그 읽기"에 있다(2026-12-29).

### code 표

code와 HTTP 상태의 정본은 `global/exception/ErrorCode.kt`다. 이 표는 어느 예외가 그 code를 내는지와 뜻을 더한 것이고, 둘이 다르면
`ErrorCodeDocTest`가 실패한다(2027-01-02). 예외와 code는 `GlobalExceptionHandler.kt`와 `global/config/security/`, `LambdaHandler.kt`가 잇고, 표에 `e.code`라고 적힌
예외는 던지는 쪽이 고른다. 첫째 열은 사람이 적으며 검사하지 않는다.

| 예외 | HTTP | code |
|---|---|---|
| `PostNotFoundException` | 404 | `POST_NOT_FOUND` |
| `PostHiddenException` | 404 | `POST_HIDDEN` / `POST_HIDDEN_FOR_RIGHTS` (`e.code`, 운영자가 숨긴 글. 뒤의 것은 권리를 침해했다는 요청으로 숨긴 글, §7-10) |
| `CategoryNotFoundException` | 404 | `CATEGORY_NOT_FOUND` |
| `CommentNotFoundException` | 404 | `COMMENT_NOT_FOUND` |
| `BookmarkFolderNotFoundException` | 404 | `FOLDER_NOT_FOUND` |
| `FeedSourceNotFoundException` | 404 | `FEED_SOURCE_NOT_FOUND` |
| `CommentDeletedException` | 409 | `COMMENT_DELETED` |
| `ContentNotHiddenException` | 409 | `CONTENT_NOT_HIDDEN`(숨겨져 있지 않거나 내가 쓰지 않은 것을 다시 봐 달라고 함) |
| `AppealNotPendingException` | 409 | `APPEAL_NOT_PENDING`(이미 답했거나 되돌린 이의에 관리자가 답함) |
| `DuplicateMemberException` | 409 | `DUPLICATE_MEMBER`(이메일 중복) |
| `DuplicateNicknameException` | 409 | `DUPLICATE_NICKNAME`(가입·수정 모두) |
| `DuplicateBookmarkFolderNameException` | 409 | `DUPLICATE_FOLDER_NAME` |
| `BookmarkLimitExceededException` | 409 | `BOOKMARK_LIMIT_EXCEEDED`(회원당 북마크 10,000개 한도) |
| `BookmarkFolderLimitExceededException` | 409 | `BOOKMARK_FOLDER_LIMIT_EXCEEDED`(회원당 폴더 200개 한도) |
| `CommentLimitExceededException` | 409 | `COMMENT_LIMIT_EXCEEDED`(글 하나의 댓글 500개·본문 합계 500,000바이트 한도) |
| `DuplicatePostException` | 409 | `DUPLICATE_POST`(다른 키로 1시간 안에 같은 URL) |
| `DuplicateCommentException` | 409 | `DUPLICATE_COMMENT`(다른 키로 1분 안에 같은 대상·본문) |
| `DuplicateFeedSourceException` | 409 | `DUPLICATE_FEED_SOURCE`(이미 있는 출처 주소) |
| `SessionMismatchException` | 409 | `SESSION_MISMATCH` |
| `ForbiddenException` | 403 | `FORBIDDEN` |
| `EmailNotVerifiedException` | 403 | `EMAIL_NOT_VERIFIED` |
| `AdminNetworkNotAllowedException` | 403 | `ADMIN_NETWORK_NOT_ALLOWED`(허용하지 않은 인터넷 주소. 허용 목록에 넣을 주소를 함께) |
| `InvalidCredentialsException` | 401 | `INVALID_CREDENTIALS`(몇 번째 틀림인지 함께. 일반 사이트의 데모 계정은 뺀다) |
| `PasswordLockedException` | 429 | `PASSWORD_LOCKED`(이어서 5번 틀려 잠김. 기다려도 안 풀려 `Retry-After`가 없다) |
| `InvalidTokenException` | 401 | `INVALID_REFRESH_TOKEN` |
| `WeakPasswordException` | 400 | `WEAK_PASSWORD`(새로 정한 비밀번호가 추측하기 쉬움, TRAFFIC-MANAGEMENT.md 7-1-2) |
| `InvalidActionTokenException` | 401 | `INVALID_ACTION_TOKEN` |
| `InvalidPasskeyException` | 401 | `INVALID_PASSKEY`(관리자 로그인의 패스키 응답이 맞지 않음) |
| `InvalidRecoveryCodeException` | 401 | `INVALID_RECOVERY_CODE`(관리자 로그인의 복구 코드가 틀림) |
| `LoginRequiredException` | 401 | `NOT_LOGGED_IN`(공개 엔드포인트가 로그인이 필요한 요청을 비로그인으로 받음 — 보안 진입점의 "토큰 없음"과 같은 code·메시지, §5) |
| `RateLimitExceededException` | 429 | `RATE_LIMIT_EXCEEDED`, 이미지 업로드는 `UPLOAD_LIMIT_PER_MINUTE` / `UPLOAD_LIMIT_PER_HOUR` (`e.code`, 모두 + `Retry-After`) |
| `InvalidInputException` | 400 | `INVALID_INPUT` |
| `InvalidUrlException` | 400 | `INVALID_URL` / `URL_UNRESOLVABLE` / `URL_NOT_ALLOWED` (`e.code`) |
| `InvalidFeedException` | 400 | `FEED_UNREACHABLE` / `FEED_NOT_DETECTED` / `FEED_EMPTY` (`e.code`, 관리자가 넣은 출처 주소를 쓸 수 없는 이유) |
| `InvalidImageException` | 400 | `INVALID_IMAGE` / `IMAGE_TOO_LARGE` / `IMAGE_TOO_COMPLEX` / `IMAGE_TOO_MANY_FRAMES` (`e.code`, 거절 이유로 정한다. 이유는 업로드를 시작할 때 BE가, 올린 뒤에는 검사 함수가 낸다) |
| `UploadedImageNotFoundException` | 404 | `UPLOADED_IMAGE_NOT_FOUND`(남의 업로드도 같다) |
| `IllegalArgumentException`(라이브러리발만) | 400 | `INVALID_INPUT` |
| Spring `MissingRequestCookieException` | 401 | `MISSING_REFRESH_TOKEN` |
| Jakarta `ConstraintViolationException` · Spring `MethodArgumentNotValidException` | 400 | `INVALID_INPUT` |
| Spring `MethodArgumentTypeMismatchException` | 400 | `INVALID_PATH_VARIABLE` |
| Spring `HttpMessageNotReadableException` | 400 | `INVALID_REQUEST_BODY` |
| Spring `DataIntegrityViolationException` | 409 | `DUPLICATE_RESOURCE` |
| Spring `ConcurrencyFailureException` | 409 | `CONCURRENT_UPDATE` |
| Spring `NoResourceFoundException` | 404 | `NOT_FOUND` |
| Tomcat `InvalidParameterException`(로컬 Tomcat에서만 난다) | 예외가 정한 상태(기본 400, 한도 초과 413) | 400이면 `INVALID_INPUT`, 그 밖은 상태 이름 |
| Spring `HttpMediaTypeNotAcceptableException` | 406 | (본문 없음) |
| 그 밖의 Spring MVC 표준 예외(`ErrorResponse` 구현 — 405 메서드·415 Content-Type·400 필수 파라미터 누락 등) | 예외가 정한 상태(405는 `Allow` 헤더 포함) | 400이면 `INVALID_INPUT`, 그 밖은 상태 이름(`METHOD_NOT_ALLOWED`, `UNSUPPORTED_MEDIA_TYPE` …) |
| Spring Security `AccessDeniedException`(메서드 보안 `@PreAuthorize` 거부, §5 "역할·권한") | 403 | `ACCESS_DENIED` |
| 그 밖의 `Exception` | 500 | `INTERNAL_SERVER_ERROR` |
| 보안 진입점(`CustomAuthenticationEntryPoint`) | 401 | `TOKEN_EXPIRED` / `INVALID_TOKEN` / `NOT_LOGGED_IN` |
| 보안 거부(`CustomAccessDeniedHandler`, URL 단계) | 403 | `ACCESS_DENIED` |
| CloudFront를 거치지 않은 요청(`LambdaHandler`) | 403 | `FORBIDDEN` |

### 앱 밖에서 나는 오류

아래 네 가지는 우리 코드가 만들지 않아 `ErrorCode`에 없다. 위 표의 응답과 상태가 같아도 뜻이 다르다. 403과 429는 요청이 앱까지 오지 않아
앱 로그에도 없다. 504와 연결 끊김은 앱이 요청을 받아 처리하는 중이었을 수 있다.

| 오류 | 누가 내나 | 구분하는 법 |
|---|---|---|
| 403 | CloudFront의 WAF([TRAFFIC-MANAGEMENT.md](TRAFFIC-MANAGEMENT.md) 8장) | 본문이 JSON이 아니다. FE가 `EDGE_BLOCKED`라고 부른다(FE에만 있는 이름). 허용하지 않은 출처의 CORS 403도 JSON이 아니지만 그것은 앱의 Spring이 낸다 |
| 429 | Lambda — 동시 실행 10칸이 다 참([TRAFFIC-MANAGEMENT.md](TRAFFIC-MANAGEMENT.md) 9-2) | `code`와 `Retry-After`가 없다 |
| 504 | CloudFront — 앱의 답을 기다리다 끊음 | 서버가 처리했는지 알 수 없다 |
| 연결 끊김 | 네트워크 | 응답이 없다. FE는 504와 같이 다룬다 |

화면에 무엇을 보여 주는지는 FE
[`docs/FE-ARCHITECTURE.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/FE-ARCHITECTURE.md) §13(안내 문구)과
§28(응답을 못 받은 쓰기 요청)에 있다.

---

## 5. 인증

```kotlin
// 인증 필수 — Security가 보장하므로 non-null. getUserId()가 null이면 "인증 안 됨"이 아니라
// 이미 검증된 principal이 UUID로 안 읽히는 내부 불변조건 위반이라 IllegalStateException(500)이다.
fun previewLink(@RequestParam url: String, authentication: Authentication): ApiResponse<LinkPreviewResponse> {
    val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
    ...
}

// 공개(비로그인 허용) — nullable + Swagger에 공개임을 표시
@SecurityRequirements
@GetMapping("/post")
fun getPosts(authentication: Authentication?, ...): ApiResponse<PostPageResponse> {
    val currentUserId = authentication.getUserId()  // null이면 비로그인
    ...
}
```

- 사용자 id는 항상 `global/common/SecurityUtils.kt`의 `Authentication?.getUserId()`로 꺼낸다. `Authentication.name`·
  `Principal.name`을 직접 파싱하지 않는다. 세션 계열 id가 필요하면 `getSessionFamilyId()`.
- **예외 하나** — 막힌 요청을 로그에 남기는 `GlobalExceptionHandler`의 `logDenied`는 `request.remoteUser`로 읽는다. `getUserId()`를 쓰면
  `global/common`과 `global/exception`이 서로 참조한다. 로그에 적기만 하고 권한 판단에는 쓰지 않는다. 다른 곳에서 쓰면
  `onlyGlobalExceptionHandlerReadsRemoteUser`가 실패한다. 예외가 더 필요해지면 허용 목록을 늘리기 전에 `getUserId()`를
  `global/web`으로 옮길지 먼저 정한다(2026-12-29, 사용자 결정).
- 정석 컨트롤러는 `domain/post/LinkPreviewController.kt` — non-null 인증, `IllegalStateException`, `HttpStatus`,
  컨트롤러 레이트리밋, 근거 주석이 달린 companion 상수가 다 있다.
- **공개 경로는 `SecurityConfig`에 하나씩 나열한다** — `/auth/**` 같은 와일드카드는 `/auth/logout-all`처럼 인증이 필요한
  경로까지 연다. 서버 상태를 보는 Actuator도 `/actuator/health`만 연다(2026-12-31). `application.yml`에서 기능을 더 켜면 누가 볼 수 있는지도
  여기서 함께 정한다. 정하지 않으면 로그인한 회원 모두에게 열린다. 로그인 여부에 따라 응답이 달라지는 공개 GET(`/post`, `/post/*`, `/post/*/comment`)과 조회 기록(`POST /post/*/view`)은 `permitAll()`이
  아니라 `.access { … getAttribute("exception") == null }`을 쓴다 — 토큰 없이 오면 허용하고, 만료·무효 토큰이면 401을
  돌려 FE가 갱신하게 한다(#104, [`plans/2026-10-20-public-get-expired-token-401.md`](plans/2026-10-20-public-get-expired-token-401.md)).
- **공개 GET이어도 로그인한 사람 기준으로만 뜻이 있는 요청은 서비스가 `LoginRequiredException`으로 거절한다** — `GET /post`에
  `filter=isMyPosts`·`isPrivate`·`isBookmarked`·`isLiked`를 토큰 없이 보내면 401 `NOT_LOGGED_IN`이다(`PostService.getPostsByCursor`).
  조건을 버리고 전체 공개 글을 200으로 주면 물어본 것과 다른 답이 된다. 값 목록이 domain에 있어 `SecurityConfig`가 아니라
  서비스에서 막는다(global → domain 금지, §2). `filter=excludeBots`와 모르는 값은 로그인과 상관없어 그대로 통과한다
  ([`plans/2026-11-23-login-only-filter-chips.md`](plans/2026-11-23-login-only-filter-chips.md)).
- 세션 토큰·액션 토큰은 `SecureToken`으로 만들고 **DB에는 sha256 해시만** 저장한다. 세션 회전·재사용 탐지는
  `MemberSessionService.rotate`(§7-2). 세션을 만들거나 갱신하거나 끊는 코드를 더할 때는 회원을 먼저 잠근다(§7-2).

### 역할·권한

회원마다 역할(`members.role`)이 하나 있고, 역할이 가진 권한만 그 엔드포인트를 부를 수 있다. 지금 권한으로 막는 곳은
계정 설정 4개([`plans/2026-11-02-safety-net-top3.md`](plans/2026-11-02-safety-net-top3.md) Phase D), 신고하기, 관리자 기능 20개
([`plans/2026-12-23-admin-ai-analysis.md`](plans/2026-12-23-admin-ai-analysis.md),
[`plans/2026-12-23-post-management.md`](plans/2026-12-23-post-management.md),
[`plans/2026-12-24-bot-management.md`](plans/2026-12-24-bot-management.md),
[`plans/2026-12-26-report-and-hide.md`](plans/2026-12-26-report-and-hide.md))다 — 글·댓글·북마크와 처리 전인 내 신고를 보는
API(`GET /report/pending`)는 막을 역할이 없어 권한 표에 넣지 않았다.

```
요청 + X-Access-Token
  → SessionAuthenticationFilter: 세션을 읽고(auth), 그 회원의 role을 member에 묻는다(MemberService.findRole, 조회 2번)
  → role.permissions를 authorities로 싣는다. 관리자 권한은 관리자 사이트의 로그인(member_sessions.site = ADMIN)일 때만 싣는다
  → 컨트롤러 @PreAuthorize("hasAuthority('<권한>')")
       ├ 있음 → 서비스(기존 그대로)
       └ 없음 → AccessDeniedException → GlobalExceptionHandler 403 ACCESS_DENIED
```

| 역할 | 회원 권한 | 관리자 권한 | 공유 계정(`sharedCredentials`) | 누구 |
|---|---|---|---|---|
| `USER` | 계정 4종과 신고 | 없음 | false | 데모와 관리자를 뺀 모든 회원(기본값) |
| `DEMO` | 없음 | 없음 | true | README에 비밀번호를 공개하는 포트폴리오 데모 계정 |
| `ADMIN` | 계정 4종과 신고 | 6종 전부 | false | 관리자 페이지를 쓰는 회원 |

| 권한 | 엔드포인트 |
|---|---|
| `ACCOUNT_PROFILE_UPDATE` | `PATCH /auth/account` |
| `ACCOUNT_PASSWORD_CHANGE` | `PATCH /auth/account/password` |
| `ACCOUNT_DELETE` | `POST /auth/account/deletion` |
| `SESSION_LOGOUT_ALL` | `POST /auth/logout-all` |
| `REPORT_CREATE` | `POST /report` |
| `ADMIN_POST_VIEW` | `GET /admin/post` |
| `ADMIN_AI_ANALYSIS_RETRY` | `POST /admin/post/ai-analysis` |
| `ADMIN_FEED_VIEW` | `GET /admin/feed` |
| `ADMIN_FEED_MANAGE` | `/admin/feed/**`의 나머지 6개(출처 확인·추가·수정·켜고 끄기·삭제, 관심사 수정) |
| `ADMIN_REPORT_VIEW` | `GET /admin/report`, `GET /admin/report/count`, `GET /admin/appeal` |
| `ADMIN_REPORT_MANAGE` | `/admin/post/{postId}/hide`, `/admin/comment/{commentId}/hide`의 `PUT`(숨기기)·`DELETE`(되돌리기) 4개, `DELETE /admin/post/{postId}`·`DELETE /admin/comment/{commentId}`(완전히 지우기), `POST /admin/report/dismissal`(문제없음으로 닫기), `POST /admin/appeal/{hideId}/rejection`(그대로 두기) |

- **로그인은 사이트마다 따로다.** 회원과 비밀번호는 하나지만 일반 사이트(`/auth/login`)와 관리자 사이트(`/auth/admin/login`)가 만드는
  로그인이 다르다(`domain/auth/SessionSite.kt`). 다른 사이트의 쿠키로는 갱신도 로그아웃도 안 된다. 전체 로그아웃(`/auth/logout-all`)과 비밀번호 변경·
  재설정·탈퇴 신청은 두 사이트의 로그인을 모두 끊는다.

  | | 일반 사이트 `MEMBER` | 관리자 사이트 `ADMIN` |
  |---|---|---|
  | 누가 | 모든 회원 | 역할이 `ADMIN`이고 탈퇴를 신청하지 않은 회원 |
  | 확인하는 것 | 비밀번호 | 허용한 인터넷 주소 → 비밀번호 → 패스키 |
  | access / refresh | 1시간 / 7일(갱신하면 다시 7일, 로그인한 때부터 30일까지) | 5분 / 35분(갱신하면 다시 35분, 로그인한 때부터 8시간까지) |
  | 쿠키 | `__Host-refreshToken` | `__Host-adminRefreshToken` |
  | 관리자 권한 | 없음(관리자가 로그인해도 403) | 있음 |
  | API가 받는 출처(`Origin`) | `app.cors.allowed-origins`(회원 사이트, 로컬) | `/admin/**`·`/auth/admin/**`은 `app.admin.url` 하나 |
  | 접속 기록 | 앱 로그 90일(2026-12-29부터, 알림 없음) | `admin_access_logs` |

  출처는 `SecurityConfig.corsConfigurationSource()`가 경로로 나눈다(2026-12-29, [`plans/2026-12-29-admin-cors-csp.md`](plans/2026-12-29-admin-cors-csp.md)).
  서버가 받는 Host는 Lambda 주소라 자기 사이트에서 온 POST도 목록에 있어야 한다. 출처는 어느 화면에서 부를 수 있는지만 정하고, 누가 부를 수
  있는지는 로그인 검사와 위 권한이 정한다. 관리자 사이트는 회원 API 중 `GET /auth/account`를 쓴다. 브라우저가 같은 주소로 보내는 GET에는 `Origin`을 싣지 않아
  막히지 않는다. 관리자 사이트에서 회원 API에 쓰기 요청을 보내야 하면 `/admin` 아래에 새로 만든다.

  관리자가 아닌 회원은 비밀번호가 맞아도 틀린 것과 똑같은 401을 받고 틀린 횟수도 는다. 다르게 답하면 그 비밀번호가 맞다는 것이
  드러난다. 관리자 역할을 거두면 다음 요청부터 401 `INVALID_TOKEN`이다([`plans/2026-12-23-admin-login.md`](plans/2026-12-23-admin-login.md)).

  관리자 로그인은 두 요청으로 나뉜다(2026-12-28, [`plans/2026-12-28-admin-passkey-login.md`](plans/2026-12-28-admin-passkey-login.md)).

  ```mermaid
  flowchart TD
    A["POST /auth/admin/login<br/>이메일 + 비밀번호"] --> N{"허용한 주소인가<br/>AdminNetworkValidator"}
    N -->|"아니오"| X["403 ADMIN_NETWORK_NOT_ALLOWED"]
    N -->|"예"| P{"비밀번호가 맞는 관리자인가"}
    P -->|"아니오"| F["401 INVALID_CREDENTIALS"]
    P -->|"패스키 있음"| V["VERIFY + 5분짜리 token<br/>로그인은 아직 아님"]
    P -->|"패스키 없음"| R["REGISTER + 5분짜리 token"]
    V --> K["POST /login/passkey"] --> S["쿠키 + access token, 알림 메일"]
    V -->|"기기를 잃어버림"| C["POST /login/recovery<br/>예전 패스키와 코드를 지움, 알림 메일"] --> R
    R --> G["POST /login/passkey/registration<br/>복구 코드를 한 번만 줌"] --> S
  ```

  - `token`은 `member_action_tokens`의 한 행이고(용도 `ADMIN_VERIFY`·`ADMIN_REGISTER`), 그 글자가 곧 패스키가 서명할 일회용 값이다.
    한 번 쓰거나, 5분이 지나거나, 그 회원의 세션을 모두 끊으면(비밀번호 재설정 등) 못 쓴다. 틀린 패스키를 보낸 요청은 취소돼 다시 할 수 있다.
  - 패스키는 `app.admin.url`의 호스트에 묶인다(`PasskeyValidator`). 주소, 일회용 값, 본인 확인(지문·얼굴·기기 잠금 해제) 여부, 서명을
    webauthn4j로 검사한다. 관리자 한 명에 하나만 둔다.
  - 주소는 토큰 갱신에서도 본다. 허용하지 않은 곳으로 옮기면 늦어도 5분 안에 로그아웃된다. 주소를 더하는 법과 막혔을 때 푸는 법은
    [`DEPLOY.md`](DEPLOY.md) 17장에 있다.
- 정본은 `domain/member/MemberRole.kt`(역할 → 권한)와 `domain/member/Permission.kt`다 — 위 두 표는 그 파생본이다.
- `TableMember.role`은 읽기 전용 매핑이다(`insertable = false, updatable = false`). 가입하면 DB 기본값 `USER`가
  들어가고, 역할은 운영 DB에서 SQL로만 바꾼다. 세션을 매 요청 DB로 확인하므로 바꾸면 다음 요청부터 반영된다.
- 관리자 기능은 그 데이터를 가진 도메인에 두고(예: `domain/post/PostAIAdminController`), 한 일의 기록만 `domain/admin`의
  `AdminActionService.record`에 같은 트랜잭션으로 맡긴다. `domain/admin`은 다른 도메인을 참조하지 않는다. 기록은 표 `admin_actions`에
  대상마다 한 행으로 남고, 보는 화면과 지우는 작업은 아직 없다. 관리자 사이트의 로그인·로그인 실패·로그아웃, 패스키 등록·복구 코드 사용과
  신고 목록이나 이의 목록을 연 일은 같은 패키지의 `AdminAccessLogService`가 표 `admin_access_logs`에 남긴다. 이 표에서 366일이 지난 행은
  `account-purge` 잡이 지운다. 이미 잠긴 뒤의 시도와 허용하지 않은 주소의 시도는 비밀번호를 보지 않고 막으므로 이 표에 없고 앱 로그에
  `[Denied]`로 남는다(§4). 비밀번호가 맞으면 패스키를 끝내기 전에 앱 로그에 `[AdminLogin]` 한 줄이 남는다 — 이 줄 뒤에 표의 `LOGIN`이
  없으면 패스키를 끝내지 않은 시도다. 전체 로그아웃이나 비밀번호 변경으로 끊긴 관리자 로그인도 로그아웃으로 남지 않는다.
- 조회하면서 기록을 남길 때는 컨트롤러가 조회보다 먼저 기록하는 서비스를 따로 부른다(`ReportAdminController.getReports`, `AppealAdminController.getPendingAppeals`). 조회 함수는 읽기
  전용 트랜잭션이라 그 안에서 부르면 저장이 오류 없이 빠진다.
- 글과 댓글에 걸친 신고·숨기기·이의·완전히 지우기는 `domain/moderation`이 맡는다. 글과 댓글을 읽고 바꾸는 일은
  `PostModerationService`·`CommentModerationService`에, 결과를 알리는 일은 `NotificationService.recordModeration`에 맡기고, 신고와 숨긴 기록은 자기 표 `content_reports`·`content_hides`에
  남긴다([`CONTENT-MODERATION.md`](CONTENT-MODERATION.md)).
- 로그인·비밀번호 재설정은 인증 *전* 요청이라 권한 목록이 없다 — 여기서는 권한이 아니라 역할 속성
  `sharedCredentials`로 나눈다. 공유 계정은 비밀번호 오답이 이메일 버킷 잠금에 쌓이지 않고(IP 버킷만,
  `AuthService.login`), 재설정 메일을 보내지 않는다(응답은 없는 이메일과 같은 200, `PasswordResetService.requestReset`).
- 권한 거부를 `GlobalExceptionHandler`가 403으로 바꾸지 않으면 `Exception` 전체 처리기가 500 + ERROR 로그로 내보내
  App5xx 알람이 울린다. `AccountPermissionSecurityTest`가 실제 보안 체인으로 403을 단정한다.

**권한·역할을 추가하려면**

- **엔드포인트를 권한으로 막으려면**: `Permission`에 값을 추가 → 가질 역할의 `permissions`에 넣기 → 컨트롤러 메서드에
  `@PreAuthorize("hasAuthority('<권한>')")` → `@Operation` 설명에 `403 ACCESS_DENIED` → `AccountPermissionSecurityTest`
  형태로 역할별 통과·403 테스트. 관리자 기능이면 권한에 `adminSiteOnly = true`를 단다(빠뜨리면 `AdminAuthSecurityTest`가 실패한다). `@PreAuthorize`는 `@EnableMethodSecurity`(`SecurityConfig`)가 켜 둔 상태다.
- **역할을 추가하려면**: ① 새 번호의 SQL(`src/main/resources/db/migration/`)로 CHECK 제약 `members_role_check`를 새 값까지
  넓히고 ② `MemberRole`에 값을 추가해 배포한다. 제약을 넓히지 않으면 회원에게 새 역할을 주는 SQL이 실패한다. 반대로 enum에 없는
  값이 DB에 들어가면 그 회원을 읽을 때 enum 변환이 실패하므로, 새 역할을 DB에 쓰는 것은 배포 뒤에 한다. 제약과 `MemberRole`이
  다르면 `DBCatalogRulesIntegrationTest`가 실패한다.

---

## 6. 트랜잭션

- **새 코드는 클래스에 `@Transactional(readOnly = true)`, 쓰기 메서드에만 `@Transactional`** (`MemberService` 형태).
  외부 호출을 기다리는 메서드가 있는 서비스는 예외다 — 클래스에 붙이면 그 메서드도 트랜잭션이 되므로 메서드마다 붙인다(`PostService`).
  메서드마다 따로 붙이는 기존 서비스(`CommentService`, `InteractionService` 등)는 그대로 둔다 — 두 스타일이 공존한다.
- 같은 클래스 안에서 `@Transactional` 메서드를 부르면 프록시를 안 거쳐 설정이 적용되지 않는다. 항목마다 독립 트랜잭션이
  필요하면 별도 빈으로 뺀다(`FeedCrawlService` → `FeedItemProcessor`, `AccountPurgeService` → `AccountDeletionService.purge`).
- **외부 호출을 기다리는 동안 트랜잭션을 열어 두지 않는다** — DB 연결과 행 잠금을 그 시간만큼 쥐고, 먼저 읽은 값으로 저장해 그 사이의
  변경을 덮기 쉽다. 짧게 읽기 → 외부 호출(트랜잭션 없음) → 짧게 쓰기로 나누고, 쓸 때는 다시 읽어 판단한다. 정석은
  `PostAIService.analyzePost`(순서만 맡음)과 `PostAIResultProcessor`(짧은 트랜잭션들), 크롤링은 `PostService.createPost`·`updatePost`와
  `PostWriteProcessor`다. 쓰기가 문장 하나면 저장소 메서드에 `@Transactional`을 붙인다(`CommentRepository.updateLinkPreviewIfLinkUrl`).
  외부 결과와 다른 쓰기를 한 트랜잭션으로 묶어야 하면 먼저 받아 인자로 넘긴다(`FeedItemProcessor.prefetch`). 클래스 선언을
  `SUPPORTS`·`NOT_SUPPORTED`로 덮지 않는다 — 트랜잭션이 없어도 그 범위 전체가 DB 연결을 나눠 쓸 수 있다(spring-tx 7.1.1
  `AbstractPlatformTransactionManager`의 `getTransaction`·`handleExistingTransaction`, 기본값 `SYNCHRONIZATION_ALWAYS`). 아직 어긋나는 곳은 §9.
- **rollback-only 함정** — `@Transactional` 메서드에서 예외가 경계를 넘으면, 호출부가 잡고 정상 종료해도 커밋 때
  `UnexpectedRollbackException`(500)이 난다. "없음"을 정상 흐름으로 다뤄야 하면 예외 대신 null을 돌려준다
  (`MemberService.findCredentialsByEmailOrNull` 주석, [`TRAFFIC-MANAGEMENT.md`](TRAFFIC-MANAGEMENT.md) 시행착오).
  **같은 트랜잭션 안에서 난 DB 오류는 try로 삼켜도 커밋을 막는다** — Hibernate가 `PersistenceException`(NoResult 등 4종
  제외)에서 트랜잭션을 롤백 전용으로 표시하고, Spring은 커밋 때 그 표시를 보고 롤백한 뒤 `UnexpectedRollbackException`을
  던진다(hibernate-core 7.4.18 `ExceptionConverterImpl.rollbackIfNecessary`, spring-tx 7.1.1 `AbstractPlatformTransactionManager.commit`, 2027-01-03 설치본 바이트코드로 확인). 실패해도 바깥 작업이 살아야 하는 부수 작업(알림 등)은
  REQUIRES_NEW로 떼어 낸다(`FcmService.sendToUser`, `FcmServiceIntegrationTest`).
- **제약 위반을 그 자리에서 잡으려면 `saveAndFlush`(이름 변경 등 dirty checking이면 `flush()`)** — `save()`는 INSERT를
  커밋 때까지 미뤄 try 블록 밖에서 예외가 난다 — `save()`는 `persist`/`merge`만 하고(spring-data-jpa 4.2.1
  `SimpleJpaRepository.save`), Hibernate는 id를 미리 만든 엔티티의 INSERT를 `ActionQueue`에 넣어 flush 때 실행한다
  (hibernate-core 7.4.18 `AbstractSaveEventListener.addInsertAction`). `@GeneratedValue` UUID(`MemberServiceIntegrationTest`)든 앱이 만든
  UUID(`BookmarkFolderRepositoryIntegrationTest`)든 같다 — 선례는 `MemberService.signup`, `BookmarkFolderService.createBookmarkFolder`. 같은 이유로 방금 `save()`한 행을 FK로 가리키는
  네이티브 쿼리 앞에서는 `flush()`를 부른다(`PostWriteProcessor.create`가 `PostInteractionPort.bookmarkNewPost`를 부르기 전). 2026-11-16에
  이 `flush()`를 빼고 실제 Postgres 테스트를 돌렸을 때는 통과했다(`PostInteractionPortIntegrationTest`) — 원인은 추적하지 않았고
  명시적 `flush()`는 그대로 둔다. 호출 순서는 `PostServiceTest`가 본다.
- **REQUIRES_NEW** — 호출부가 바로 예외를 던져 롤백돼도 남아야 하는 기록(로그인 실패 카운트, 재사용 탐지 시 계열 폐기)만
  쓴다(`RateLimitService` KDoc). 커밋 뒤의 이벤트에서 DB를 고칠 때도 쓴다(`UploadedImageRepository.deleteByIds`) — 끝난 트랜잭션에는
  합류할 수 없다. 같은 행에 쓰기 락을 쥔 채 부르면 교착하니 그 경로는 읽기만 한다.
- **AFTER_COMMIT 리스너의 예외는 삼켜진다** — spring-tx 7.1.1 `TransactionSynchronizationUtils.invokeAfterCompletion`이
  `catch (Throwable)` 후 error 로그만 남긴다(2027-01-03 설치본 바이트코드로 확인). 그래서 self-invoke 발사가 실패하면
  요청은 성공하고 잡만 사라진다 — 복구 경로는 [`AI-ASYNC-PROCESSING.md`](AI-ASYNC-PROCESSING.md) §5.2.

---

## 7. 패턴 카탈로그

새 코드를 쓰기 전에 같은 문제를 푼 항목을 찾아 그 형태를 따른다. "정석"은 그대로 본뜰 파일이다.

### 7-1. 멱등 insert + 상태 지정(set-state) API

- **언제**: 좋아요·북마크·폴더 소속처럼 "있다/없다"를 바꾸는 쓰기. 연타·여러 탭·재시도에도 결과가 같아야 할 때.
- **정석**: `InteractionService.setPostLike` + `PostReactionRepository.insertIgnoreConflict`
- **모양**: 요청이 원하는 상태(`liked: Boolean`)를 보낸다 → true면 `ON CONFLICT DO NOTHING` insert, false면 일괄 DELETE →
  같은 트랜잭션에서 다시 세어 응답한다.

```kotlin
@Modifying
@Query(
    value = "INSERT INTO post_reactions (user_id, post_id, created_at) " +
        "VALUES (:userId, :postId, CURRENT_TIMESTAMP) ON CONFLICT DO NOTHING",
    nativeQuery = true,
)
fun insertIgnoreConflict(@Param("userId") userId: UUID, @Param("postId") postId: UUID): Int

// Service
if (liked) postReactionRepository.insertIgnoreConflict(userId, postId)
else postReactionRepository.deleteByUserIdAndPostId(userId, postId)
val likeCount = postReactionRepository.countByPostId(postId).toInt() // 같은 트랜잭션 COUNT
```

- **안티패턴**: 토글(현재 상태를 읽고 뒤집기), `exists` 확인 후 분기 저장 — 동시 요청에서 둘 다 통과한다. #92에서 토글을
  모두 없앴다.

### 7-2. 조건부 UPDATE로 선점(claim)

- **언제**: 토큰 소비·탈퇴 퍼지 대상 확보처럼 "먼저 온 한 요청만 이겨야" 할 때.
- **정석**: `MemberSessionRepository.consumeRefreshIfActive`(주석에 READ COMMITTED 전제까지 있음),
  `MemberActionTokenRepository.consumeIfActive`, `MemberRepository.claimForPurge`
- **모양**: `UPDATE … SET consumed_at = :now WHERE id = :id AND consumed_at IS NULL …` → 영향 행 수가 0이면 진 쪽.

```kotlin
if (memberActionTokenRepository.consumeIfActive(token.id, Instant.now()) == 0) {
    throw InvalidActionTokenException("...")
}
```

- **안티패턴**: 읽고 → 조건 확인 → `save()`. 격리 수준을 올리면 이 패턴이 직렬화 오류(500)로 바뀐다.
- **여러 행을 한꺼번에 바꾸는 UPDATE는 선점만으로 부족하다**. 시작할 때 커밋돼 있던 행만 봐서, 그사이 다른 요청이 넣은 새 행이
  빠져나간다. 세션이 그렇다 — "모두 끊기"와 다른 기기의 갱신이 겹치면 갱신이 만든 새 세션이 남았다. 그래서 **세션을 바꾸는 코드는 세션
  행보다 회원 행을 먼저 잠근다**(순서가 섞이면 서로 기다린다).
  - 갱신하거나 끊을 때는 `MemberService.holdSessions`를 부른다(`MemberSessionService.rotate`·`revokeByRefreshToken`·`revokeAllForMember`).
  - 비밀번호를 대조한 뒤 세션이나 회원을 바꿀 때는 `holdSessionsIfPasswordUnchanged`로 대조에 쓴 값이 그대로인지도 본다(로그인, 비밀번호
    변경). 탈퇴 신청은 같은 쿼리(`MemberRepository.lockAndFindPassword`)를 직접 쓴다. 대조는 느려서 잠그기 전에 끝낸다.
  - 잠금은 `FOR NO KEY UPDATE`다. 글·댓글을 INSERT할 때 외래 키 검사가 회원 행에 거는 잠금과 부딪치지 않는다.
  - 예외는 재사용 탐지다. `MemberSessionRepository.revokeFamily`는 별도 트랜잭션이라, 앞선 트랜잭션이 잠근 회원을 잠그면 자기 자신을
    기다린다. 그래서 잠그지 않는다.
  - 겹치는 경우는 `SessionRevocationConcurrencyIntegrationTest`가 실제 Postgres로 확인한다.

### 7-3. Upsert (`ON CONFLICT DO UPDATE`)

- **언제**: 같은 키로 여러 번 들어오는 기록(FCM 토큰, 조회 기록, 링크 프리뷰 캐시, 레이트리밋 카운터).
- **정석**: `FcmTokenRepository.upsertToken`(조회 후 분기 저장이 왜 StaleObjectState를 내는지 주석),
  `PostViewRepository.upsertView`, `RateLimitRepository.incrementHit`
- **원자적 카운터**는 `UPDATE … SET view_count = COALESCE(view_count, 0) + 1`(`PostRepository.incrementViewCount`).
  좋아요·북마크·댓글 수는 저장하지 않고 매번 센다.
- **조회 기록은 읽기와 나눈다**. `GET /post/{id}`는 쓰지 않고, 상세 화면이 뜰 때 FE가 부르는 `POST /post/{id}/view`
  (`PostService.recordView`)만 조회수와 `post_views`를 바꾼다. 같은 GET을 hover 미리 받기·탭 복귀 재조회·수정 화면도
  보내 조회로 세졌기 때문이다(`docs/plans/2026-11-05-post-view-record.md`).
- **조회수는 같은 조회자를 UTC 하루에 한 번만 올린다**. 조회자는 로그인하면 회원, 아니면 IP(IPv6은 앞 64비트)다. `RateLimitService.tryConsume`
  (`post-view:<글 id>:member|ip:<값>`, 24시간 창에 1회)이 처음이라고 답할 때만 `incrementViewCount`를 부르고, IP도 모르면
  매번 센다. 로그인 조회면 `post_views`는 셌는지와 상관없이 매번 갱신한다. 세는 규칙을 FE가 따라 하지 않도록 응답
  (`PostViewRecordResponse`)에 판단 뒤 조회수를 싣는다 — 벌크 UPDATE는 읽어 둔 엔티티에 반영되지 않아
  `PostRepository.findViewCountById`로 다시 읽는다(`docs/plans/2026-11-11-post-view-dedupe.md`).

### 7-4. 삭제는 일괄 DELETE

- **언제**: Repository에 삭제 메서드를 만들 때 항상.
- **정석**: 모든 `deleteBy*`가 `@Modifying @Query("DELETE FROM …")` — 지울 게 없으면 예외 없이 0을 돌려준다.
- **강제**: `repositoryDeleteMethodsMustBeBulk`. derived delete는 엔티티를 읽어 하나씩 지우다 동시 삭제와 부딪혀
  `StaleObjectStateException`을 낸다(2026-10-13 좋아요 연타 500).
- **안티패턴**: derived `deleteBy…`(검사가 막는다), 상속받은 `delete(entity)`·`deleteAll(entities)` — 규칙이 못 잡으니
  리뷰에서 본다(남은 곳은 §9). 새 코드는 일괄 DELETE 메서드를 만든다.

### 7-5. 커밋 뒤 비동기 잡 (뒷일 전달)

- **언제**: 오래 걸리는 후처리(AI 분석, 알림·링크 프리뷰, og 이미지 사본)를 요청 응답과 분리할 때.
- **정석**: `PostWriteProcessor.create`(이벤트 발행) → `PostAIService.onPostContentCrawled`(AFTER_COMMIT, 맡기기만) →
  `JobPublisher.publish("ai-analysis", event, …)` → (전달) → `JobRunner` → `AIAnalysisJobHandler` → `PostAIService.analyzePost`
- **콘센트와 플러그**: 맡기는 쪽과 처리하는 쪽은 `global/job`의 인터페이스(`JobPublisher`·`JobHandler`)만 안다. 전달 방식은
  구현이 정한다 — 운영은 `infra/aws/LambdaJobPublisher`(self-invoke, 받는 쪽은 `LambdaHandler`), 개발 환경은
  `InProcessJobPublisher`(전용 스레드), 도구는 `SkippingJobPublisher`(§1). 그래서 `infra.aws`가 도메인의 이벤트를 모른다.
- **모양**: 이벤트는 그 도메인 `*Events.kt`에(`PostContentCrawledEvent`), 잡에만 넘기는 값은 `*DTO.kt`에 둔다(`OGThumbnailJobEvent`, §3 "이벤트"). payload는 `{linksphereJob, event}`(`JobMessage`).
  리스너는 맡기기만 하고 즉시 리턴한다. 처리부는 대상이 이미 지워졌을 수 있다고 보고 `?: return`. 처리기는 `event` 필드를
  DTO로 되돌려 Service를 부르고, "정상적인 경합"으로 볼 예외만 삼킨다(`AIAnalysisJobHandler`).
- 잡이 도는 사이 원본이 바뀔 수 있으면 결과를 저장할 때 잡을 맡긴 때의 값과 같은지 조건부 UPDATE로 확인한다 — 0행이면 늦게 온
  옛 잡이라 결과를 버린다(`PostRepository.updateOGImageThumbnailIfOGImage`, [OG-THUMBNAIL.md](OG-THUMBNAIL.md) §5).
  채우는 조건이 컬럼마다 달라 UPDATE 한 문장으로 쓰기 어려우면 행을 잠그고 다시 읽어 판단한다(`PostRepository.findByIdForUpdate` →
  `PostAIResultProcessor.saveResult`, [AI-ASYNC-PROCESSING.md](AI-ASYNC-PROCESSING.md) §6). 잠근 채로 외부 API를 부르지 않는다.
  사용자 요청끼리 겹칠 때도 같다(댓글 수정·삭제·답글, `CommentRepository.findByIdForUpdate`). 글과 댓글을 함께 잠글 때는 글부터
  잠근다 — 글 삭제가 그 순서라 반대로 잠그면 서로 기다리다 글 삭제가 실패한다(`PostLookupService.holdAgainstDeletion`).
- 새 잡을 추가할 때: 그 도메인에 `<이름>JobHandler`(`@Component`, `JOB_NAME` 상수) + 맡기는 쪽의 `jobPublisher.publish` +
  이 문서 §1 표 + `JobWiringTest`의 이름 목록. `LambdaHandler`는 고치지 않는다.
- 개발 환경 구현은 `AsyncConfig`의 풀을 쓰지 않는다 — AI 잡이 그 풀에 하위 작업을 맡기고 기다려, 잡이 같은 풀을 차지하면
  서로 기다린다(`InProcessJobPublisher` KDoc).
- **안티패턴**: 리스너에서 직접 무거운 처리, `@Async`로 요청 스레드 밖에 던지기(Lambda가 응답 뒤 얼어붙는다). `@Async`는
  잡 내부의 병렬화(`GeminiClient.analyzeContentAsync`)에만 쓴다.
- **같은 트랜잭션의 동기 이벤트는 다른 장치다** — '일어났으니 각자 자기 데이터를 정리해라'에 쓴다. 정석은 회원 탈퇴:
  `AccountDeletionService`가 `MemberDeletionRequestedEvent`·`MemberPurgedEvent`(`member/MemberEvents.kt`)를 내고,
  세션·알림 토큰·북마크·좋아요·조회 기록을 가진 패키지의 `*MemberEventListener`가 듣고 지운다. 듣는 쪽은 `@EventListener` +
  `@Transactional(propagation = MANDATORY)`라 발행한 트랜잭션 안에서 바로 실행되고, 발행하는 쪽은 예외를 잡지 않는다 — 하나가
  실패하면 전체가 되돌려진다. 지우는 순서가 중요한 것은 리스너 하나 안에 둔다(폴더 아이템 → 폴더 → 북마크). 듣는 쪽을
  빠뜨려도 예외가 없으므로 `AccountPurgeResidueIntegrationTest`가 남은 행으로 잡는다 — 새 리스너는 그 테스트의 `@Import`에 더한다.
  글 삭제도 같은 장치를 쓴다: `PostDeleteFlow.delete`가 글 행을 지우기 **전에** `PostDeletingEvent`(`post/PostEvents.kt`)를
  내고 `CommentPostEventListener`가 댓글 본문의 스토리지 이미지를 정리한다. 댓글 행·좋아요·북마크는 DB의 ON DELETE CASCADE가
  지우므로 듣는 쪽을 만들지 않는다 — DB가 지워 주지 않는 것만 이벤트로 알린다.

### 7-6. 커밋 뒤 동기 정리 (`afterCommit`)

- **언제**: 롤백되면 하면 안 되는 외부 부수효과(스토리지 파일 삭제, 토큰 링크가 담긴 메일)를 같은 요청 안에서 할 때.
- **정석**: `TransactionCallbacks.afterCommit { … }`(`global/common`) — `CommentImageService.deleteUnusedImages`의 이미지 삭제,
  `AuthService.sendVerificationEmail`·`PasswordResetService.requestReset`·`AdminAuthService.sendAlert`의 메일. 트랜잭션 밖에서 부르면 예외다.
- 삭제 실패는 로그만 남긴다 — 남은 파일은 고아 이미지 GC(§7-7)가 회수한다.
- 파일을 가진 패키지가 부르는 쪽을 이미 참조하고 있으면 이벤트로 넘긴다 — 댓글은 `CommentImagesRemovedEvent`만 내고,
  `upload`의 `UploadedImageCleaner`가 AFTER_COMMIT에 듣고 사본과 기록을 지운다(파일 먼저, 기록 나중). 올렸지만 등록하지 않은 이미지를 지우는 API
  (`ImageUploadService.delete`)도 같은 것을 부르되, 댓글이나 아바타가 쓰는지 먼저 본다.
- **안티패턴**: 트랜잭션 안에서 바로 외부 삭제(롤백돼도 파일은 이미 없다), `TransactionSynchronizationManager.registerSynchronization`
  직접 호출(`afterCommitGoesThroughTransactionCallbacks`가 막는다 — 2026-10-26 전에는 같은 블록이 5곳에 복사돼 있었다).

### 7-7. 배치 잡 형태

- **언제**: EventBridge가 주기적으로 부르는 정리·수집 잡.
- **정석**: `AccountPurgeService.purgeExpired`(`FeedCrawlService`, `OrphanImageGCService`, 사람이 부르는 `OGThumbnailBackfillService`도 같은 형태)
- **모양**: 대상 id를 한 번에 조회 → 90초 데드라인(Lambda 120초 안) → 항목마다 별도 빈의 `@Transactional` 메서드를
  `runCatching`으로 호출해 한 건 실패가 나머지를 막지 않게 → 남은 건 다음 실행으로 → 요약 로그(`purged=…, failed=…`).
  `FeedCrawlService`는 둘이 다르다 — 뒤이어 AI로 고를 시간을 남기려고 출처 읽기를 50초에 끊고, 항목 처리는 `feed-item` 잡으로 넘긴다.

```kotlin
for (id in ids) {
    if (System.currentTimeMillis() > deadline) { logger.warn("... 다음 실행으로 미룸"); break }
    runCatching { accountDeletionService.purge(id, cutoff) }
        .onSuccess { claimed -> if (claimed) purged++ else skipped++ }
        .onFailure { e -> failed++; logger.error("[AccountPurge] 퍼지 실패 - memberId: $id", e) }
}
```

- **실패를 꼭 알아야 하는 잡**: `runCatching`이 오류를 잡으므로 이대로면 잡이 성공으로 끝나고 실패는 로그에만 남는다. 개인정보 삭제처럼
  놓치면 안 되는 일은 다 돌고 난 맨 끝에서 예외로 끝낸다(`AccountPurgeJobHandler.handle`의 `check`). 그러면 `link-sphere-api-errors`
  알람이 메일을 보내고 Lambda가 두 번 더 시도한다. 다시 돌아도 결과가 같은 잡이어야 한다.
- **안티패턴**: 전체를 한 트랜잭션으로 처리(한 건 실패가 전부를 롤백), 마감 없이 끝까지 처리(Lambda 120초 초과로 잘림).

### 7-8. N+1 없는 목록 조립

- **언제**: 목록 응답에 작성자·좋아요·북마크·댓글 수처럼 다른 테이블 정보를 붙일 때.
- **정석**: `PostResponseAssembler.toResponses`
- **모양**: id를 모은다 → `findAllBy…In(ids)` 한 번씩 → `associate`/`groupingBy`로 Map → 한 번에 조립. 개수는 GROUP BY
  projection(`CommentRepository`의 `PostCommentCount`)이 가장 싸다.
- 그 밖: `default_batch_fetch_size: 100`.
- 다른 패키지의 정보는 조인하지 않는다 — id를 모아 그 패키지의 Service에 한 번에 묻는다(작성자는 `MemberService.findProfiles`,
  카테고리 이름은 `CategoryService.findCategoryInfosByIds`). 다른 패키지의 값으로 거를 때도 같다 — 그 패키지에서 id 집합을 받아
  `IN`으로 건다(글 목록의 닉네임·작성자·봇 필터, `PostService.getPostsByCursor`). 집합이 비면 `IN ()`을 만들지 않고 "결과 없음"이나
  "조건 없음"으로 따로 처리한다.
- 글은 `PostLookupService`에 id로 묻는다(볼 수 있는 글인지, 작성자 id, 볼 수 있는 글의 제목, 볼 수 있는 글의 링크 카드 정보) — 댓글·좋아요·북마크는 `TablePost`와
  `PostRepository`를 모른다. 다른 패키지의 값으로 걸러 쪽이 덜 차면 쪽이 차거나 끝날 때까지 이어서 다시 읽는다
  (`MyCommentFinder` — 원글이 비공개로 바뀐 댓글이 빠진다. 덜 찬 쪽을 그대로 내면 응답이 달라진다).
  다시 읽을 때는 쪽 크기와 상관없이 한 번에 넉넉히(51행 이상) 읽어 왕복 수를 줄인다.
- 반대 방향으로 물어야 하면(post가 댓글 수를 알아야 한다) 묻는 쪽이 인터페이스를 정하고 가진 쪽이 구현한다 — `PostCommentPort`를
  post가 정하고 comment의 `CommentCountAdapter`가 구현한다. 의존은 comment → post 한 방향으로 남는다. 글 응답의 좋아요·북마크
  (수, 내 상태, 내 폴더)와 글 등록 때의 북마크 저장도 같다 — `PostInteractionPort`를 post가 정하고 interaction의
  `PostInteractionAdapter`가 구현한다. 구현은 저장소만 참조하는 클래스로 둔다 — 그 패키지의 Service가 구현하면 빈이 서로 물린다.
- 다른 패키지의 데이터로 목록을 거를 때는 그 테이블을 서브쿼리로 읽지 않고 id 집합을 물어 `IN`으로 건다 — `filter=isBookmarked`·
  `isLiked`는 `PostService`가 포트에서 내가 한 글 id를 받아 저장소에 넘긴다(닉네임·작성자·봇 필터와 같은 방식). 빈 집합이면 DB에 묻지 않고
  빈 결과를 내고, null이면 거르지 않는다(이 필터가 없을 때 — 비로그인이 이 필터를 보내면 그 전에 401로 거절한다, §5). 집합이 커지면 `IN` 목록이 드라이버의 바인드 한계(65,535)에
  닿으므로 넘기는 쪽이 크기를 묶는다 — 북마크는 저장 한도(회원당 10,000개)가, 좋아요는 포트가 최근 10,000개만 넘기는 것이 맡는다
  (`findRecentLikedPostIds`, 잘랐으면 목록 응답의 `likedFilterLimit`으로 알린다). 그래도 집합이 10,000개를 넘으면 경고 로그를 남긴다.
- 다른 패키지가 가진 id 가운데로 글 목록을 읽을 때는 그 패키지가 글 테이블을 조인하지 않는다 — 북마크함은 자기 테이블에서 글 id를
  읽어 `PostCandidateService`에 넘기고, 공개 여부·검색·글 쪽 정렬 키(제목·열람 시각·검색 점수)와 응답 조립은 post가 한다
  (`BookmarkedPostFinder`). 순서가 두 패키지의 값에 걸치면(제목이 같은 글은 북마크 시각순) 첫 키는 post가 DB에서 정렬하고 같은 키
  안의 순서만 묻는 쪽이 맞춘다(docs/PAGINATION.md §5.2). 검색어 임베딩·자판 보정·검색 로그는 피드와 북마크함이 `PostSearchFlow` 하나를 쓴다.
- 조립기를 Service 밖 클래스로 두면 Service 순환도 피한다(KDoc 참고).
- **안티패턴**: 목록을 돌며 항목마다 `findById`·`countBy…` 호출. 단건 상세(`toResponse`)는 여러 번 조회해도 된다.

### 7-9. 페이징

- **언제**: 쪽 번호 없이 이어 붙이는 목록 API. 네 목록(피드·북마크·내 댓글·알림)이 `cursor`·`size`를 받고 `nextCursor`를 돌려준다.
- **정석**: `Paging.coerceSize(size)`로 1~50으로 묶고(무제한 size 요청 방어) size+1개를 읽어 다음 쪽 유무를 정한다. 조회는 `KeysetQuery`로 한다 — 조건을 WHERE에 바로 쓰는 `directRows`, 파생 테이블에서 계산하는 `derivedRows` 중 첫 키에 맞는 것을 고른다. cursor는 `CursorCodec`으로 만들고 읽으며, 못 읽으면 `InvalidInputException`이다. 왜 형태가 둘인지와 키 표는 [`PAGINATION.md`](PAGINATION.md) §5.
- 마지막 정렬 키는 동점을 끊는 고유 값이고 NULL이면 안 된다. 비교에서 빠져 그 행을 다시는 읽지 못한다.
- 회원이 보는 목록은 `page`를 받지 않는다. cursor 전환 전 번들이 보내는 값이지만 다른 모르는 쿼리 파라미터처럼 무시한다(400으로 끝내던 코드를 지운 이유와 대가는 [`PAGINATION.md`](PAGINATION.md) §5.1).
- **예외**: 원하는 쪽으로 바로 가야 하는 관리자 사이트의 글 목록(`PostAdminService.getPosts`), 신고 목록(`ReportAdminService.getReports`), 이의 목록(`AppealService.getPendingAppeals`)만 `page`로 읽는다. 쪽 번호는 `Paging.coercePage`로 묶는다(같은 문서 §5.1).
- **안티패턴**: 회원 목록에 `page`(offset)를 다시 들이기, size를 `coerceSize` 없이 쓰기(상한 없음), 정렬 키 하나만 써 페이지 경계에서 중복·누락, 비싼 계산식 첫 키를 WHERE에 바로 써 행마다 다시 계산.

### 7-10. 비공개 글과 숨긴 글의 404 게이트

- **언제**: 글이나 그 글에 딸린 것(댓글·좋아요·북마크)을 읽거나 쓰는 모든 경로.
- **정석**: `PostVisibility.requireVisible(post, viewerId, postId)`(`domain/post`) — 비공개 글을 작성자가 아닌 사람이 보면
  **403이 아니라 `PostNotFoundException`(404)** 을 던져 존재 자체를 숨긴다. 상세 조회·댓글·좋아요·북마크가 모두 이 함수를
  쓴다(2026-10-26 전에는 6곳에 인라인으로 복사돼 있었다).
- **숨긴 글**: 운영자가 숨긴 글을 작성자가 아닌 사람이 보면 같은 함수가 `PostHiddenException`(404 `POST_HIDDEN`)을 던져 숨겼다고
  밝힌다. 비공개를 먼저 본다 — 비공개이면서 숨긴 글을 숨겼다고 답하면 비공개 글이 있다는 것이 드러난다.
- **목록 쿼리**: 회원이 보는 목록은 같은 조건을 손으로 적지 않고 `PostVisibility`의 `VISIBLE_CONDITION`·`PUBLIC_CONDITION`(JPQL)이나
  `visiblePredicate`(Criteria)를 쓴다. 관리자의 글 목록(`PostRepository.kt`의 `ADMIN_SEARCH`)에는 걸지 않는다.
- **작성자도 못 보는 글**: 비밀번호를 공개한 데모 계정이 쓴 글을 숨기면 작성자에게도 같은 404다(`TablePost.hiddenFromAuthor`).
  그래서 작성자만 하는 일(수정·공개 범위·삭제)도 `requireVisible`을 부른다. 수정과 공개 범위, 같은 등록 키로 다시
  보낸 글 등록(§7-14)은 글 전체를 응답하므로 빠뜨리면 그 길로 읽힌다.
- **작성자만 하는 일의 순서**: 수정·공개 범위·삭제는 `requireVisible`을 부른 **다음** 소유자를 확인한다(2026-12-31). 소유자를 먼저 보면
  남의 비공개 글만 403이라 없는 글(404)과 구분된다. 403은 누구나 볼 수 있는 남의 글에만 나간다.
  댓글과 북마크 폴더의 응답은 이 순서의 범위 밖이다. 남의 것을 고치거나 지우려 하면 403이다.
- post 밖(댓글·좋아요·북마크)에서는 `TablePost`를 읽지 않고 `PostLookupService.requireVisible(postId, viewerId)`를 부른다 — 없는 글과
  남의 비공개 글은 똑같은 404, 숨긴 글은 `PostHiddenException`이고, 볼 수 있으면 작성자 id를 돌려준다. 여러 글은 `requireAllVisible`, 볼 수 있는 글의 제목은
  `findVisibleTitles`다. 댓글에 붙은 우리 글 주소의 링크 카드(제목·설명·썸네일)는 `findVisiblePreviews`다 — 어느 주소가 우리 글인지는
  `PostLinkParser`가 읽고, 볼 수 없는 글은 결과에서 빠져 카드가 실리지 않는다(비로그인은 공개 글만).
- **알림**: 받는 사람이 볼 수 없게 된 글의 알림은 목록(`NotificationFinder`), 숫자와 안 읽은 목록(`NotificationService.getSummary`)에서 빼고, 답글
  푸시도 보내지 않는다(`CommentPostProcessService`가 보내기 직전에 `filterViewerIds`로 본다, 2026-12-31). 저장한 알림은 지우지 않아 다시 볼 수 있게 되면
  알림함에 나타난다.
- 숨긴 댓글은 `CommentService`가 응답을 만들 때 가린다. 규칙 전체는 [`CONTENT-MODERATION.md`](CONTENT-MODERATION.md) §5다.
- **안티패턴**: `ForbiddenException`(403)으로 막기 — "그 글이 있다"는 사실이 새어 나간다. 새 목록 조회에 `isPrivate = false`만
  적기 — 숨긴 글이 그대로 보인다.

### 7-11. 외부 클라이언트

- **정석**: `infra/youtube/YoutubeVideoClient.kt`
- **모양**: `RestClient` + `JdkClientHttpRequestFactory`로 **connect·read 타임아웃을 명시**한다 → 실패는 warn 로그 후
  null 반환 → 호출부가 폴백한다. 키 설정은 `@Value("\${키:}")` 기본값으로 비어 있어도 부팅되게 한다. AWS SDK 클라이언트는
  SnapStart 때문에 `by lazy`(`MailClient`)이고, SDK 초기화는 `LambdaHandler.warmUpAwsSdk`가 스냅샷 전에 한다(새 클라이언트는 그 인자에 더한다). 요청 안에서 부르는 AWS SDK 호출은 `apiCallTimeout`으로 한 번의 호출(재시도 포함)을 끊는다(`S3ThumbnailStorage`). 응답 파싱은 `internal` 순수 함수로 떼어 테스트한다.
- **안티패턴**: 기본 생성자 `RestTemplate()` — 타임아웃이 없다(spring-web 7.1.1 `SimpleClientHttpRequestFactory`는
  timeout이 -1이면 설정하지 않음, 2027-01-03 설치본 바이트코드로 확인). `SupabaseStorageClient`가 이것을 써서 옛 업로드 서명
  요청이 끝없이 멈췄다 — 지금은 타임아웃을 건 같은 팩토리를 `RestClient`에 넘긴다(`RestTemplate`은 Spring Framework 7.1에서
  deprecated, 8.0에서 삭제 예정이라 2026-12-21에 옮겼다).

### 7-12. 상수와 설정

- **언제**: 한도·기간·크기처럼 바꿀 수 있는 숫자를 코드에 둘 때.
- **정석**: 서비스 `companion object`의 `private const val` + **왜 그 값인지 주석**
  (`RateLimitService.RETENTION` — 지우는 기준을 하루로 둔 이유).
- 외부 키·URL만 `@Value`로 주입한다. `@ConfigurationProperties`는 쓰지 않는다.
- 다른 클래스가 참조해야 하는 값만 공개 상수로 둔다(`AccountDeletionService.GRACE_PERIOD`).
- 여러 클래스가 같은 제약을 공유하면 그 제약을 이름으로 가진 `object`에 둔다 — 배치 잡 90초 마감은
  `BatchJobLimits.DEADLINE_MILLIS`(Lambda 120초 타임아웃 근거), 이메일 정규화는 `EmailNormalizer.normalize`,
  댓글 한도는 `CommentLimits`(댓글 하나는 WAF 8KB 벽, 글 하나의 합계는 Lambda 응답 6MB 벽 근거), 폴더 이름 길이와 회원당 폴더 수는 `BookmarkFolderLimits`, 나만 보는 메모 길이는 `PostMemoLimits`, 링크에서 읽은 제목·설명·그림 주소 길이는 `LinkPreviewLimits`, 회원당 북마크 수는 `BookmarkLimits`(드라이버의 바인드 값 65,535개 벽 근거 — 북마크가
  새로 생기는 네 경로가 `BookmarkQuota.kt`의 `requireCanAdd`·`requireCanAddAll`(일괄 담기)로 검사), 비밀번호 형식은 `PasswordPattern`,
  쉬운 비밀번호는 `PasswordStrengthPolicy`.
- **요청 입력 한도는 OpenAPI 스펙에도 싣는다** — FE는 폼 검증 상수를 손으로 두고, 스펙 값과 계약 테스트로
  대조한다(FE `docs/OPENAPI-CODEGEN.md` §5-6). BE 값이 바뀌면 FE가 스펙을 갱신(codegen:fetch)할 때 그 테스트가 실패해 고칠 자리를 알린다.
  Bean Validation(`@Size`·`@Pattern`)으로 검사하는 필드는 springdoc이 알아서 싣는다. 서비스에서 검사하는 한도는 DTO 필드에
  문서 전용 `@field:Schema(maxLength = …)`·`@field:ArraySchema(maxItems = …)`를 달고 서비스와 같은 `…Limits` 상수를 참조한다
  (`CreateBookmarkFolderRequest`, `CreateCommentRequest`). JSON Schema에 없는 규칙(바이트 수)은 `x-` 확장으로 값만 싣는다
  (`x-max-bytes`). `@Schema`·`@ArraySchema`는 `@Constraint`가 아니라 `@Valid`를 요구하지 않고 검사 순서도 바꾸지 않는다.
  `@Size`로 옮기지 않는 이유: UTF-16 길이로 세고(폴더 이름은 trim 뒤 코드포인트), `@Valid`가 붙어 소유 확인(403/404)보다 400이 먼저 나간다(아래 "남은 것"의 `@Valid` 확대 항목, 2026-10-26).
- 같은 필드에 `@Pattern`을 두 개 달지 않는다 — Kotlin이 `@Pattern.List`로 컴파일해 swagger-core 2.2.55가 스펙에서 규칙을 통째로
  빠뜨린다. 정규식 하나로 합친다(`PasswordPattern`, 2026-11-02).
- **안티패턴**: 근거 주석 없는 매직 넘버, 같은 값을 여러 파일에 따로 선언(2026-10-26 전에는 90초 마감 3곳·이메일 정규화 4곳).

### 7-13. 엔티티 PK와 시간

- **언제**: 새 `Table*` 엔티티를 만들 때.
- **새 엔티티는 앱에서 만든 UUID**: `val id: UUID = UUID.randomUUID()`(`TableBookmarkFolder`). `@GeneratedValue`와 섞지
  않는다 — `TableMember`·`TablePost`는 `@GeneratedValue` + nullable id라 곳곳에 `id!!`가 있다(바꾸지 않음).
- 복합 키는 `@IdClass`(`TableBookmark`).
- 연관관계는 `LAZY`, 대부분 FK는 원시 UUID 컬럼으로 둔다.
- **시각은 한 가지로만 다룬다.** DB 열은 `timestamptz`, 코드와 DTO는 `Instant`다. 응답에는 `2026-12-16T09:55:16Z`처럼 UTC로 나가고, 화면이
  사용자 시간대로 바꿔 보여 준다. 현재 시각은 앱에서 `Instant.now()`, SQL에서 `CURRENT_TIMESTAMP`로 넣는다. 둘 다 시점이라
  시간대 때문에 어긋나지 않는다(앱과 DB의 시계 차이는 남는다).
  - `LocalDateTime`은 시간대가 없어 넣은 쪽과 읽는 쪽의 기준이 다르면 9시간 어긋난다. 실제로 앱은 서울, SQL은 UTC로 넣고 있었다(2026-12-16에
    통일, `docs/plans/2026-12-16-unify-time-zone.md`). `appCodeMustNotUseLocalDateTime`과 `DBCatalogRulesIntegrationTest`가 막는다.
  - 테스트에서 `JdbcTemplate`으로 시각을 넣을 때는 `Timestamp.from(instant)`을 넘긴다.
- **안티패턴**: `@GeneratedValue`와 `= UUID.randomUUID()` 기본값을 함께 쓰기(옛 `/new-domain` 템플릿이 그랬다).

### 7-14. 재전송이 중복을 만드는 등록 (`Idempotency-Key`)

- **언제**: 글·댓글처럼 다시 보내면 행·이벤트가 또 생기는 등록, 유효한 링크를 담은 메일 요청. 응답이 끊겨 사용자가 다시
  누른 요청을 첫 요청과 같게 처리해야 할 때. 7-1(상태 지정)로 풀리면 그쪽을 쓴다.
- **빠뜨리면**: 201을 주는 새 POST가 키를 받지 않으면 `ControllerSignatureRulesTest`가 실패한다. 유니크 제약이 이미 막는 것처럼 키가 없어도
  되면 그 테스트의 `createsWithoutIdempotencyKey`에 이유를 적는다. 메일 요청처럼 200을 주는 POST는 검사하지 않으니 직접 챙긴다.
- **정석**: 등록은 `PostController.createPost` + `IdempotentCreate.run` + `PostService.createPost`, 메일은
  `AuthController` + `IdempotentCreate.ignoringLoss` + `PasswordResetService.requestReset`.
- **모양**: FE가 만든 UUID를 필수 헤더로 받아 행과 한 커밋에 저장하고, `(회원, 키)` 유니크 인덱스로 막는다. 서비스 호출은
  컨트롤러에서 `IdempotentCreate`로 감싼다. 위반한 트랜잭션은 Postgres가 중단시키므로 재조회를 트랜잭션 밖에서 해야 하고, 커밋
  시점의 위반도 그 경계 밖에서만 잡힌다. 지는 쪽은 커밋하지 못해 AFTER_COMMIT 이벤트와 메일이 나가지 않는다.

```kotlin
// Controller - @Transactional 밖. 글 한도는 조회 뒤에 써서 재전송이 한도를 깎지 않는다
val post = IdempotentCreate.run(
    index = IDEMPOTENCY_INDEX,
    find = { postService.findByIdempotencyKey(userId, idempotencyKey) },
    create = {
        rateLimitService.consume("post-create:member:$userId", CREATE_MEMBER_LIMIT, CREATE_MEMBER_WINDOW)
        postService.createPost(userId, request, idempotencyKey = idempotencyKey)
    },
)
```

- **응답**: 같은 키의 재전송은 처음 결과를 201로 돌려준다. 키가 없으면 400 `INVALID_INPUT`, UUID가 아니면 400
  `INVALID_PATH_VARIABLE`(`@RequestHeader` 타입 변환). 메일 요청은 항상 200이다 - 같은 키의 토큰이 유효하면 토큰도 메일도
  만들지 않고, 만료·사용됐으면 키 없는 새 토큰으로 메일을 보낸다(키는 옛 토큰이 쓰고 있다).
- **봇·내부 경로**: HTTP를 타지 않으므로 서비스의 키는 null이다. null이면 잠금·시간 창을 건너뛰고, Postgres 유니크 인덱스는
  NULL끼리 충돌하지 않는다.
- **시간 창(유니크 인덱스로 표현할 수 없는 조건)**: 키가 다른데 내용이 같으면 409(`DuplicatePostException`,
  `DuplicateCommentException`). 글은 회원·URL 1시간, 댓글은 회원·대상·본문 1분이고 이미지 댓글은 URL이 매번 달라 적용하지 않는다.
  확인과 저장 사이가 겹치지 않도록 `AdvisoryLock.lockForTransaction`으로 회원·내용 단위로 줄 세운다. 잠금을 기다리는 동안 첫 요청이
  커밋됐을 수 있으므로 **잠금 뒤에 키를 먼저 재조회**한다 - 빠뜨리면 같은 키의 재전송이 시간 창에 걸려 409가 된다. 글은 크롤링
  전에 한 번, 저장하는 트랜잭션에서 한 번 확인한다(`PostWriteProcessor.findExisting`). 크롤링하는 동안에는 잠금을 쥐지 않으므로, 첫 등록이
  끝나기 전에 같은 URL이 또 오면 둘 다 크롤링하고 먼저 저장한 하나만 남는다(2026-12-16 사용자 결정,
  `docs/plans/2026-12-16-crawl-outside-transaction.md`).
- **안티패턴**: 위반을 `@Transactional` 안에서 잡기(트랜잭션이 이미 중단됐다). `pg_advisory_lock`(세션 수준 - 운영은 Supavisor
  트랜잭션 모드라 다른 요청에 남는다). 인덱스 이름을 보지 않고 위반을 전부 재전송으로 처리하기(FK 위반이 묻힌다).
- **근거·대안 비교**: `docs/plans/2026-11-04-idempotent-create.md`. 키 생성·보관은 FE `docs/FE-ARCHITECTURE.md` §27.

---

## 8. 테스트 패턴

FE와 BE가 같은 테스트 원칙을 쓰면서 층 구성과 도구를 다르게 가져가는 이유와 업계 모델(피라미드·트로피)과의 비교는 FE
[`docs/TESTING.md` "FE와 BE의 테스트 구성"](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/TESTING.md#fe와-be의-테스트-구성-업계-기준과-비교)에
있다. 이 절은 BE 테스트의 형태만 다룬다.

| 종류 | 형태 | 정석 |
|---|---|---|
| Service 단위 | `@ExtendWith(MockitoExtension::class)` + `@Mock` + `@InjectMocks` (MockK·AssertJ는 쓰지 않음) | `domain/interaction/InteractionServiceTest.kt` |
| Controller | `@WebMvcTest(excludeFilters = [SecurityFilterChain…])` + `@MockitoBean` + `@WithMockUser(username = <UUID 문자열>)` + `csrf()` | `domain/interaction/InteractionControllerTest.kt` |
| 보안 규칙·사용자 추출 | `@WebMvcTest` + `@Import(SecurityConfig, CustomAuthenticationEntryPoint, CustomAccessDeniedHandler)` + `MemberSessionService` mock으로 `X-Access-Token` 판정 | `domain/comment/CommentControllerTest.kt`, `domain/post/PostSecurityTest.kt` |
| 실제 Postgres | `@PostgresIntegrationTest`(`@DataJpaTest` + Testcontainers `pgvector:pg17` + Flyway가 실행하는 번호 붙은 SQL `db/migration/` + `@Tag("integration")`) | `support/PostgresIntegrationTest.kt` |
| 커밋 동작·동시성 | 위 + `@Import(Service)` + `@Transactional(propagation = NOT_SUPPORTED)` | `domain/auth/MemberSessionServiceIntegrationTest.kt` |
| 앱 DB 계정의 권한 | `@PostgresIntegrationTest`는 Flyway만 표의 주인으로, 나머지는 앱 계정 `link_sphere_app`으로 접속한다. 구조를 바꾸는 SQL이 거부되고 새 표에 권한이 붙는지 본다(`docs/DEPLOY.md` 16-3). 주인이 필요한 테스트는 `emptyDatabase`로 DB를 따로 만든다 | `architecture/AppDBRoleIntegrationTest.kt` |
| DB 구조 규칙 | `@PostgresIntegrationTest`에서 Postgres 카탈로그를 읽어 검사(RLS·외래 키 인덱스·시각 열 타입·역할 제약). 일부러 어긴 것은 이유와 함께 예외 목록에 둔다 | `architecture/DBCatalogRulesIntegrationTest.kt` |
| 남의 것 접근 | `@PostgresIntegrationTest`에서 id를 받는 회원 API마다 컨트롤러 함수를 남의 id로 불러, 거절되거나 모든 표가 그대로인지 본 뒤 주인으로 불러 성공하는지 본다. id 없이 내 것을 조회하는 API는 남이 데이터를 더한 뒤에도 내 응답이 그대로인지 본다. 표에 없는 API가 있으면 실패한다. id 없이 내 것 전체를 바꾸는 일(이 기기 로그아웃·탈퇴 신청과 취소·영구 삭제)은 두 회원에게 같은 데이터를 넣고 남의 것이 그대로인지 따로 보며, 이쪽은 새로 만든 API를 빠뜨려도 알려 주지 않는다 | `architecture/OtherMemberAccessIntegrationTest.kt`, `domain/member/AccountPurgeResidueIntegrationTest.kt` |
| 순수 함수 | 일반 클래스에서 직접 호출 | `domain/linkpreview/WeakTitleDetectorTest.kt` |
| 조회 한 번의 SQL 문 수 | `@PostgresIntegrationTest`에서 조회마다 Hibernate가 준비한 문장 수를 고정한다. 의도해서 바뀌었으면 숫자를 고치고 PR 본문에 전후를 적는다 | `architecture/QueryCountBaselineIntegrationTest.kt` |
| 아키텍처 | ArchUnit `@AnalyzeClasses` + `@ArchTest` | `architecture/AppWideArchitectureRulesTest.kt` |

- 테스트 이름은 백틱 한국어 문장이다.
- `./gradlew test`는 `integration` 태그를 빼고 돈다. `./gradlew integrationTest`(Docker 필요)는 PR CI(`ci.yml`)와 배포(`deploy.yml`)에서 돈다.
- 쿼리·제약·트랜잭션 경계가 걸린 버그는 Mockito로 재현되지 않는다 — 실제 Postgres 테스트로 재현한다.
- 커버리지는 JaCoCo로 단위·통합 실행 데이터를 합쳐 잰다(`./gradlew test integrationTest coverageReport`). PR CI는 바뀐
  파일 중 테스트가 실행하지 않는 줄을 정보용으로 보인다(머지를 막지 않음, `docs/CI-CHECK-GATE.md` §4.2). Service 단위
  테스트는 저장소를 목으로 바꾸므로 저장소 구현(`*RepositoryImpl`)은 통합 테스트로만 실행된다.

---

## 9. 알려진 예외 — 지금 코드가 규칙과 어긋나는 곳

아래는 본뜨지 않는다. 정리 PR이 병합될 때마다 이 표에서 지운다(2026-10-25 점검 기준).

| 항목 | 어디 | 정리 계획 |
|---|---|---|
| 엔티티 안의 표시 규칙 | `TableMember.isWithdrawn`·`publicNickname`·`publicImage`, `TableLinkPreview.toMetadata` | 바꾸지 않음(기록만) |
| 상속받은 `delete(entity)` 3곳 | `PostDeleteFlow.delete`, `CommentDeleteFlow.delete`, `BookmarkFolderService.deleteBookmarkFolder` | 바꾸지 않음 — 409 `CONCURRENT_UPDATE` 안전망에 기댄다 |
| 외부 호출을 기다리는 동안 트랜잭션을 열어 둠(§6) — 검색어 임베딩 | `PostSearchFlow.run`을 부르는 `PostService.getPostsByCursor`와 `BookmarkFolderService.getBookmarkedPostsByCursor`(읽기 전용) | 바꾸지 않음(2026-12-21) — 이유는 아래 |
| 외부 호출을 기다리는 동안 트랜잭션을 열어 둠(§6) — 알림 발송 | `FcmService.sendToUser` | 연결 부족 로그가 생기면 다시 본다(2026-12-21) — 최근 30일 발송 21건에 연결 부족 로그가 0건이라 지금 나눠서 얻는 것이 거의 없다. 서버에 저장하는 알림함(`domain/notification`)은 이 함수를 거치지 않아 달라진 것이 없다. 대신 Google을 연결 3초·답 10초까지만 기다린다(`FcmConfig`) |
| 패키지 순환을 만드는 간선 | 없음(2026-11-17) — 경위는 아래 | 새 순환은 `packagesMustBeFreeOfCyclesExceptDocumented`가 막는다 |

**검색어 임베딩을 그대로 둔 이유** — 트랜잭션은 열려 있지만 실제 DB 연결을 쥐고 기다리는 것은 북마크함의 특정 폴더 안 검색뿐이다(코드와
문서로 추적했고 운영에서 재지 않았다).

- 피드 검색과 북마크함의 전체·미분류 검색은 임베딩을 받기 전에 그 트랜잭션에서 쿼리를 보내지 않는다. 드라이버는 첫 쿼리 앞에서야
  `BEGIN`을 보내고(pgjdbc 42.7.15 `QueryExecutorImpl.sendQueryPreamble`), 트랜잭션 풀러는 _"쿼리를 실행하는 동안에만 DB 연결을 쓰게 한다"_
  (번역, [Supabase 문서](https://supabase.com/docs/guides/troubleshooting/supavisor-and-connection-terminology-explained-9pr_ZO)). 앱 안의
  풀에서는 자리 하나를 잡지만, 실행 환경 하나가 요청을 한 번에 하나만 처리하고 자리는 5개다.
- 특정 폴더 안 검색은 폴더 주인을 먼저 확인하므로 그 뒤 최대 2.5초쯤(연결 1초, 답 1.5초) 연결을 쥔다. 최근 30일의 북마크함 검색은 1건,
  연결 부족 로그는 0건이었다.
- 나누면 검색 함수가 둘로 갈려 읽을 것이 는다. 연결 부족 로그가 나오거나, 임베딩보다 먼저 쿼리를 보내는 검색이 늘면 다시 본다.

**순환을 허용한 간선은 없다** — `PackageGraphDocTest.kt`의 `DOCUMENTED_CYCLE_EDGES`가 정본이고 2026-11-17부터 비어 있다. 패키지 그래프에
순환이 없다(검사가 매번 계산한다). 없앤 경위는 다음과 같다. `infra.aws → domain.post`·`comment`·`feed` 3개는 뒷일 전달을 `global/job`의 인터페이스로 바꿔
없앴고(2026-11-16, `docs/plans/2026-11-16-be-structure-stage2.md` PR-2), `global.exception → global.common`은 `ErrorResponse`를
`global/exception`으로 옮겨 없앴다(같은 계획 PR-3 — `CursorCodec`이 `InvalidInputException`을 던지는 반대 방향만 남는다).
`domain.interaction → domain.comment`는 댓글 좋아요를 comment로 옮겨 없앴다(같은 계획 PR-5 — 반대 방향 `comment → interaction`도 함께 사라졌다).
`domain.post → domain.comment`는 댓글 수를 `PostCommentPort`로, 글 삭제 때의 댓글 이미지 정리를 `PostDeletingEvent`로 바꿔 없앴다
(같은 계획 PR-8 — `comment → post`만 남는다).
`domain.post → domain.interaction`은 목록 응답의 좋아요·북마크와 글 등록 때의 북마크 저장을 `PostInteractionPort`로 옮기고(PR-9a),
`filter=isLiked`·`isBookmarked`의 서브쿼리를 포트에서 받은 글 id 집합의 `IN`으로 바꿔 없앴다(PR-9b — `interaction → post`만 남는다).

2026-10-25 점검에서 의심만 하던 6건(가입 제약 위반 catch가 `save()` 지연으로 헛돎, 폴더 이름 동시 중복이
`DUPLICATE_RESOURCE`로 나감, 인증·재설정 메일이 토큰 커밋 전에 나감, `FcmService`가 바깥 트랜잭션을 깨뜨림, 상세 조회
응답의 조회수가 증가 전 값, 댓글 `updatedAt` 미갱신)은 재현 테스트로 확인한 뒤 모두 고쳤다(CHANGELOG `Fixed`).

---

## 10. 체크리스트

### 새 엔드포인트

- [ ] 컨트롤러는 인증 추출(§5) → 필요하면 레이트리밋 → Service 위임 → `ApiResponse(HttpStatus.X.value(), …)`
- [ ] 자원을 만드는 POST면 `@ResponseStatus(HttpStatus.CREATED)` + 본문 `HttpStatus.CREATED`(§4), `data`는 이름 있는 `*Response`
- [ ] 인증 필수면 `Authentication`(non-null), 공개면 `Authentication?` + `@SecurityRequirements` + `SecurityConfig` 경로 추가
- [ ] `@Operation(summary, description = "실패: 401 X · 429 Y")` (`SwaggerDocsCoverageTest`)
- [ ] `@WebMvcTest` 컨트롤러 테스트, Service 단위 테스트
- [ ] id를 받거나 내 것을 조회하는 회원 API면 `OtherMemberAccessIntegrationTest`의 표에 더한다
- [ ] README `## API 엔드포인트`, FE 코드 생성(`pnpm codegen:fetch && pnpm codegen`)
- [ ] 기존 응답 필드를 지우거나 바꿨거나 정해진 값을 더하거나 뺐으면 PR의 `api-compat`가 실패한다 — 의도했으면 `breaking-api` 라벨을 붙이고 FE 동기화 PR을 함께 준비한다(§4)

### 새 도메인

- [ ] `domain/<단수 소문자>/`에 평면 구조: `Table*` · `*Repository` · `*DTO` · `*Service` · `*Controller` (`/new-domain`)
- [ ] 엔티티 PK는 앱에서 만든 UUID(§7-13), 새 테이블 SQL은 `src/main/resources/db/migration/`에 다음 번호로(`docs/DEPLOY.md` 16장). 표 이름은 `public.<표>`로 적는다
- [ ] 새 테이블 SQL에는 `ENABLE ROW LEVEL SECURITY`, 외래 키 열의 인덱스, `TIMESTAMPTZ` 시각 열을 넣는다(`DBCatalogRulesIntegrationTest`)
- [ ] 회원 번호가 든 테이블이면 탈퇴 때 지울지 정한다 — 지우면 `*MemberEventListener`, 남기면 이유(`AccountPurgeResidueIntegrationTest`)
- [ ] 다른 도메인 Service를 참조해 순환이 생기면 조립기로 뺀다(§3)
- [ ] 다른 패키지를 새로 참조하면 §1 그래프가 바뀐다 — `PackageGraphDocTest` 실패 메시지의 블록으로 갱신한다. 순환이 생기면
  `packagesMustBeFreeOfCyclesExceptDocumented`가 실패한다 — 간선을 허용 목록에 넣지 말고 먼저 의존 방향을 바꿀 수 있는지 본다

### 새 클래스·함수

- [ ] 함수의 첫 동사는 §3 "함수 이름" 표대로 고른다(`NamingRulesTest`)
- [ ] 여러 개짜리 함수는 복수형으로 쓴다. 이름 끝에 `List`·`Map`을 붙이지 않는다(§3 "함수 이름")
- [ ] 함수 이름에 `Job`을 넣지 않고 하는 일로 짓는다. 잡 처리기가 부르는 함수도 같다(§3 "함수 이름")
- [ ] 두 글자 약어는 `OGThumbnail`처럼 모두 대문자로, 더 긴 약어는 `UrlMetadata`처럼 첫 글자만 대문자로 쓴다(§3 "약어 표기")
- [ ] 빈(`@Component`·`@Service`)의 이름은 §3 "역할 접미사" 표의 접미사로 끝낸다. 새 역할이면 표에 먼저 더한다. 이름이 `*Service`면 `@Service`, 아니면 `@Component`다

### 새 예외

- [ ] `global/exception/<이름>Exception.kt` + `GlobalExceptionHandler`에 `@ExceptionHandler`(`ExceptionHandlerCoverageTest`)
- [ ] 새 code면 `ErrorCode.kt`와 §4 code 표(`ErrorCodeDocTest`), PR에 `breaking-api` 라벨(§4), FE가 분기하면 배포 뒤 FE 스펙을 갱신하고 `error-code.ts`

### 새 배치 잡

- [ ] §7-7 형태(데드라인 + 항목별 `runCatching` + 요약 로그), 항목 처리는 별도 빈의 `@Transactional`
- [ ] 그 도메인에 `<이름>JobHandler` + §1 표 + `JobWiringTest`의 이름 목록, EventBridge 대상 추가는 [`DEPLOY.md`](DEPLOY.md)

### 새 외부 클라이언트

- [ ] `infra/<기술>/`에 `*Client`(§3 "역할 접미사"). HTTP API면 `RestClient` + 명시 타임아웃 + 실패 시 null(§7-11), AWS SDK면 `MailClient`처럼 `by lazy`로 만든다
- [ ] 키는 `@Value("\${…:}")` 기본값, 파싱은 `internal` 순수 함수 + 단위 테스트

---

## 11. 업계 표준 대비

2026-10-26 점검에서 표준 문서·공식 문서가 권하는 방식과 이 레포를 나란히 놓았다. 따르지 않는 것은 이유를 적는다.

| 항목 | 표준·공식 문서 | 이 레포 | 결정 |
|---|---|---|---|
| 에러 응답 형식 | [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details. Spring은 `ProblemDetail`과 `ResponseEntityExceptionHandler`를 준다 | 자체 봉투 `ErrorResponse(status, code, message)` | 유지 — FE가 최상위 `code`로 분기한다. 전환하면 모든 에러 응답 모양이 바뀐다. Spring MVC 표준 예외는 상태·헤더를 그대로 쓰는 핸들러 하나(`handleSpringMvcException`)로 맞췄다 |
| 생성 응답 | [RFC 9110 §9.3.3](https://www.rfc-editor.org/rfc/rfc9110#section-9.3.3) | HTTP 201(`@ResponseStatus`, 2026-10-26 전에는 본문만 201) | 따른다. `Location`은 "남은 것" |
| 405 응답 | [RFC 9110 §10.2.1](https://www.rfc-editor.org/rfc/rfc9110#section-10.2.1) | 405 + `Allow`(`handleSpringMvcException`, 2026-10-26 전에는 500) | 따른다 |
| 경계 입력 검증 | Bean Validation(`@Valid`) | 제약을 단 요청 DTO는 `@Valid`, 나머지는 Service에서 검증 | 방식 혼재로 둔다 — `PostCreateRequest`는 봇 경로(`FeedItemProcessor`)도 쓰므로 Service 검증이 어차피 필요하다 |
| 모듈 순환 | [Spring Modulith 검증](https://docs.spring.io/spring-modulith/reference/verification.html), ArchUnit `slices().beFreeOfCycles()` | 순환 없음, 허용 간선 0개(§9) | 새 순환을 막는다 |
| 관측성 | 구조화 로그·요청 상관 ID | 앱 로그는 logstash JSON 한 줄 + MDC `awsRequestId`(2026-10-26, `LambdaHandler`·`AsyncConfig`). Lambda LogFormat은 Text 유지 | 따른다 — 찾는 법은 `DEPLOY.md` "운영 로그 읽기" |
| 멱등 등록 | [IETF 초안](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/)(RFC 아님) `Idempotency-Key`. 처리 중인 같은 키는 409를 권한다 | 필수 헤더 + 행에 저장(§7-14). 처리 중이면 기다렸다가 같은 결과 | 이름·필수 시 400은 따른다. 처리 중 409는 따르지 않는다 - 키를 행에 두면 커밋 전까지 "처리 중"을 알 수 없고, 기다리면 사용자가 바로 성공을 받는다 |
| 지원 버전 | [Spring Boot 지원 일정](https://api.spring.io/projects/spring-boot/generations) — 4.2.x OSS 지원 2027-12-31 종료 | 4.2.1(2026-12-20, 그 전 3.5.16은 2026-06-30에 OSS 지원이 끝났다). Dependabot이 Gradle minor·patch를 월간으로 올린다 | 따른다 |

표에 링크한 문서가 하는 말(모두 번역):

- RFC 9110 §9.3.3은 _"POST 요청을 처리한 결과로 원 서버에 자원이 하나 이상 만들어졌다면, 원 서버는 만들어진 주 자원을
  가리키는 Location 헤더와 함께 201 (Created) 응답을 보내야 한다(SHOULD)"_ 고 쓴다.
- RFC 9110 §10.2.1은 _"원 서버는 405 (Method Not Allowed) 응답에 Allow 헤더를 반드시(MUST) 만들어야 한다"_ 고 쓴다.
- Spring Framework 7.1 문서는 `ResponseEntityExceptionHandler`를 _"모든 Spring MVC 예외와 ErrorResponseException을 처리하고
  본문 있는 오류 응답을 그리는 @ControllerAdvice용 편의 기반 클래스"_ 로 소개한다
  ([Error Responses](https://docs.spring.io/spring-framework/reference/7.1/web/webmvc/mvc-ann-rest-exceptions.html)). 이 레포는
  상속하지 않는다 — 우리 핸들러 4개(`MethodArgumentNotValidException` 등)와 같은 예외가 겹쳐 기동이 실패한다
  (spring-web 7.1.1 `ExceptionHandlerMethodResolver.addExceptionMapping`).
- Spring Modulith 검증 문서는 _"애플리케이션 모듈 수준에 순환이 없다 — 모듈 사이 의존은 방향 있는 비순환 그래프여야 한다"_ 를
  검증 항목으로 둔다.

### 도구 선택

| 도구 | 쓰는가 | 이유 |
|---|---|---|
| ArchUnit 1.5.1 | ✅ 이미 사용 | 바이트코드를 보므로 Kotlin도 그대로 검사한다. 필요한 API(`slices().ignoreDependency`, `Source.getFileName`)가 설치본에 있다 |
| JUnit 리플렉션·소스 스캔 | ✅ 이미 사용 | Kotlin nullability(`ControllerSignatureRulesTest`)·상수 인자(`HttpStatusLiteralTest`)·문서 대조(`PackageGraphDocTest`)처럼 ArchUnit 규칙 문법으로 안 되는 것 |
| Spring Modulith | ⏸ 보류(2026-12-19 사용자 결정, `docs/plans/2026-12-19-finder-criteria.md`) — 안 씀 | 2026-11-15에는 학습을 위해 3단계로 도입하기로 했다가 보류로 바꿨다. 그때 본 문제(순환, 다른 기능의 테이블 직접 사용)는 §2의 테스트가 막고 있다. 다시 검토할 때: 개발자가 늘 때, 기능을 따로 배포해야 할 때, 지금 테스트로 못 막는 얽힘이 생길 때. 도구는 쓰지 않아도 방향은 따른다 — 다른 기능의 데이터는 id로만 가리키고 JPA 연관관계를 두지 않는다([Spring Modulith 개발자의 답변](https://github.com/spring-projects/spring-modulith/discussions/1270#discussioncomment-14556868)). 다른 점은 기능 사이의 외래 키(FK)다. [같은 저장소의 답변](https://github.com/spring-projects/spring-modulith/discussions/930)은 피하는 쪽을 권하지만, 글이 지워졌는데 북마크만 남는 일을 DB가 막아 주고 DB를 나눌 계획이 없어 유지한다. 도입할 때 알아 둘 것: [Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html)에 따르면 _"기본적으로 메인 패키지의 직계 하위 패키지 하나하나를 애플리케이션 모듈 패키지로 본다"_ (번역) — 이 레포에서는 `domain`·`global`·`infra`·`tools` 4덩어리가 돼 도메인을 구분하지 못한다. 도메인을 모듈로 나누려면 감지 방식을 따로 설정하고, 순환(§9)부터 풀어야 한다 |
| Detekt | ❌ | 아키텍처 규칙(2026-10-26)에 이어 버그·냄새 패턴 검사 용도로도 검토했다(2026-11-15). 안정판 1.23.8은 Kotlin 2.0.21 기준이고, 2.0은 Kotlin 2.4.10 기준 alpha만 있다([호환 표](https://detekt.dev/docs/introduction/compatibility/), [릴리스](https://github.com/detekt/detekt/releases), 검토할 때 이 레포는 2.4.21). 스타일 검사는 ktlint와 겹친다. [Allegro 기술 블로그](https://blog.allegro.tech/2026/03/static-code-analysis-kotlin.html)(2026-03)도 비교 끝에 _"ktlint를 유지하라"_ (번역)고 권하고, detekt는 반복되는 특정 문제를 막을 때 쓰라고 한다. 재검토 조건: detekt 정식판이 이 레포의 Kotlin 버전을 지원하고, 이 레포에 같은 종류의 버그가 반복될 때 |
| Konsist | ❌ | 이번에 강제한 규칙은 모두 바이트코드·리플렉션으로 된다 |

---

## 남은 것

이번 점검에서 찾았지만 통일·수정하지 않기로 한 것(되돌릴 근거가 생기면 다시 본다):

- **통일하지 않기로 한 6건**(2026-10-26 사용자 결정 — 계약·FE·DB가 바뀌는데 사용자가 얻는 것이 없다):
  - 응답 `message` 언어(영어 24곳·한국어 26곳) — FE는 성공 응답 `message`를 읽지 않는다.
  - Request 이름 어순(`PostCreateRequest` vs `CreateBookmarkFolderRequest`) — 바꾸면 OpenAPI 스키마 이름이 바뀐다.
  - Page 응답 DTO 2벌(`PostPageResponse`·`MyCommentPageResponse`) — 제네릭으로 합치면 스키마 이름이 바뀐다.
  - 시간 타입(`LocalDateTime` 18필드·`Instant` 11필드) — **2026-12-16에 뒤집어 통일한다**
    (`docs/plans/2026-12-16-unify-time-zone.md`). "지금 값은 일관된다"고 봤지만 실제로는 DB에 서울 시각과 UTC가 섞여 있었다.
    지금 규칙은 §7-13이다.
  - `@Valid` 확대(23곳 중 10곳) — `PostCreateRequest`는 봇 경로(`FeedItemProcessor`)도 써서 Service 검증이 어차피 필요하고,
    폴더 이름 변경은 검사 순서가 바뀐다(소유 확인 403/404 → 입력 400). 대신 **제약을 단 DTO는 반드시 `@Valid`로 받는다**
    (`제약 어노테이션이 있는 요청 본문은 @Valid로 받는다`).
  - 201 `Location` 헤더 — 201은 `@ResponseStatus`로만 내고 `Location`을 만드는 코드가 없다. FE는 쓰지 않는다.
- **그대로 둔 방식 혼재**(각자 쓰임이 달라 하나로 합치지 않았다):
  - 엔티티 ID 생성 4종 — §7-13이 이미 "바꾸지 않음"으로 정했다. 새 엔티티의 `@GeneratedValue`만 검사로 막는다
    (`generatedIdsOnlyOnLegacyEntities`).
  - 커밋 뒤 처리 3종 — 비동기 잡 발행은 AFTER_COMMIT 리스너(`CommentPostProcessService`·`PostAIService`), 메일·스토리지 삭제는
    `TransactionCallbacks.afterCommit`, 트랜잭션이 없는 피드 크롤링은 바로 맡긴다(`FeedCrawlService`). 2026-10-26에
    합친 것은 인라인 `registerSynchronization` 복사본 5곳뿐이다.
- **2026-10-26에 정리한 중복**: 커밋 뒤 처리 복사본(`TransactionCallbacks`), 비공개 글·이메일 인증 게이트(`PostVisibility`·
  `EmailVerificationGate`), `CommentService` 검증 3벌·응답 변환 2벌, 90초 마감(`BatchJobLimits`)·이메일 정규화
  (`EmailNormalizer`), 로거 변형 2곳, 메모리에서 세던 개수 3곳(GROUP BY로).
- **SSRF 검증과 실제 연결 사이의 DNS 재해석**: `UrlMetadataExtractor`는 검증한 뒤 URL 문자열로 연결해서, 그사이 DNS가 바뀌면
  검증하지 않은 주소에 닿을 수 있다. 2026-12-31부터 응답을 받은 뒤 다시 검증해 내부 주소였으면 버린다. JVM이 연결에 쓴 답을 30초
  기억하고 링크 하나를 읽는 시간은 합쳐서 10초까지라, 다시 검증할 때 연결에 쓴 주소를 본다(계획
  `docs/plans/2026-12-31-preview-address-recheck.md`). **남은 것**: 요청이 나가는 것 자체는 막지 않는다. 막으려면 연결할 때
  검증해야 하는데 JDK 17에는 리졸버 SPI가 없다(JEP 418은 18). Java를 올릴 때 다시 본다.
- **2026-10-26에 확인하고 고친 것**: 응답 헤더가 이름당 첫 값만 남던 것(`FunctionUrlResponse`), Lambda 안 Tomcat의 8080 바인딩
  (`--server.port=-1`), 봇 회원 조회의 단건 실패, SSRF 차단 대역 누락(IPv6 ULA·CGNAT), 100자 넘는 폴더 이름의 409.
- **2026-10-31에 고친 것**: "`deploy.yml`은 `integrationTest`를 돌리지 않음". 2026-10-26에는 main 룰셋("Main Branch
  Protect")이 `ci.yml`의 `check` 잡(`integrationTest` 포함)을 필수 체크로 요구해서 위험 후보에서 뺐다. 그런데
  `strict_required_status_checks_policy`가 `false`라 뒤처진 브랜치의 통과 결과로도 병합되고, 최근 병합 30개 중 2개(#117,
  #119)가 실제로 그랬다. 그래서 배포도 PR CI와 같은 명령으로 `integrationTest`를 돌린다(`docs/CI-CHECK-GATE.md` "배포 게이트
  커맨드").
  - 2026-12-21: PR CI가 병합된 main과 똑같은 코드를 검사해 통과했으면 배포의 재검사를 건너뛴다. 위 경우(뒤처진 브랜치의 통과
    결과로 병합)는 코드가 달라 지금처럼 전부 다시 검사한다(`docs/DEPLOY.md` "배포 전 재검사 건너뛰기").
- **2026-12-21에 끝낸 것**: "Spring Boot 4 이동". 3.5.16의 무료 지원이 끝난 뒤 나온 권고 3건이 Spring Framework 7에서만 고쳐져, 4.2.1로
  옮겼다(springdoc 3·Hibernate 7·Jackson 3 동반, `docs/plans/2026-12-20-spring-boot-4.md`). 남은 것:
  - **`ForwardedHeaderConfig.kt` 지우기**: Lambda 연결 라이브러리의 문제를 피하는 임시 우회다. 라이브러리가 고쳐지면 지운다
    (`docs/DEPLOY.md` "요청 경로를 serverless-java-container로 처리하는 이유").
  - **없어질 예정인 기능**: 없음. `RestTemplate`(`SupabaseStorageClient`)과 Hibernate `multiselect`(`KeysetQuery.kt`)를 바꾸고,
    마지막이던 Firebase `addAllTokens`도 FE가 FID를 올리게 된 뒤 `addAllFids`로 바꿨다(`FcmService.kt`,
    `docs/plans/2026-12-21-fcm-token-to-fid.md`). 2026-12-21부터 Kotlin 컴파일 경고는 빌드 오류라 새로 생기면 CI가 막는다
    (`build.gradle.kts`의 `allWarningsAsErrors`, `docs/plans/2026-12-21-kotlin-deprecation-warnings.md`).
- **순환 해소 후보**(§9의 간선 중 도메인 사이 2개, 2026-10-26 사용자 결정으로 미룸):
  - `interaction → comment`는 2026-11-16에 댓글 좋아요(`TableCommentReaction`·`CommentReactionRepository`·엔드포인트 2개)를
    comment로 옮겨 끊었다. `comment → interaction`도 함께 사라졌고, 같은 태그 이름·메서드 이름이라 스펙은 그대로다.
  - `post → comment`는 2026-11-16에 댓글 수를 포트(`PostCommentPort`)로, 글 삭제 때의 이미지 정리를 이벤트(`PostDeletingEvent`)로
    바꿔 끊었다.
  - `post → interaction`: "목록 조립을 별도 조회 패키지로" 빼는 것만으로는 끊기지 않는다 — `PostService`·
    `BookmarkFolderService`가 조립기를 쓰고, `PostRepositoryImpl`은 Repository 인터페이스 패키지 밖으로 못 나간다. post에 포트
    (묶음 통계·필터 서브쿼리·북마크 쓰기)를 두고 interaction이 구현하는 의존 역전이 필요하다(같은 계획 PR-9). 2026-11-16에
    묶음 통계와 북마크 쓰기를 `PostInteractionPort`로 옮겼고(PR-9a), 2026-11-17에 필터 서브쿼리를 포트에서 받은 글 id 집합의
    `IN`으로 바꿔 끊었다(PR-9b).
  - `member → auth`는 2026-10-26에 요청 DTO 2개를 `member/MemberDTO.kt`로 옮겨 끊었다.
- **이름 불일치**: `global/ratelimit`의 `TableRateLimit`·`RateLimitRepository`가 쓰는 테이블 이름은 auth 전용이던 시절의
  `auth_rate_limits` 그대로다(2026-11-15). 테이블 이름을 바꾸려면 DB 마이그레이션·SQL·백업 설정을 함께 고쳐야 해서 클래스
  이름만 바꿨다.
- **linkpreview 경계**(2026-11-15, `docs/plans/2026-11-15-be-structure-stage1.md` PR-C): URL 검증·메타데이터 추출·미리보기 캐시만
  `domain/linkpreview`로 옮겼다. API(`LinkPreviewController`)와 이메일 인증 확인(`PostService.previewLink`)은 "글 등록과 같은
  게이트"라는 post의 정책이라 post에 남겼다(사용자 결정). `PostService.crawl`이 `findFresh(url) ?: extract(url)`로 캐시와 추출기를
  따로 부르는 것과, `UrlMetadataExtractor`가 `infra.youtube.dto.YoutubeSnippet`을 직접 쓰는 것은 그대로 남아 있다. 3단계에서
  정리하려 했으나 3단계를 보류했고(§11) 따로 정한 일정은 없다.
- **정리 후보**: Lambda 환경변수 `JWT_SECRET` — 코드·tracked 설정 어디서도 읽지 않는다(2026-10-26, 변수 이름만 조회).
  환경변수를 API로 고치려면 다른 비밀값까지 다시 넘겨야 해서, 값이 노출되지 않게 콘솔에서 지운다. (쓰지 않던
  `spring-boot-starter-oauth2-client` 의존성, 호출 0건인 Repository 메서드 5개, HTTP로 도달할 수 없던 `createComment`의
  `parentId` 분기, 파일명 `PostAiService.kt` 불일치는 2026-10-26에 정리했다. oauth2-client가 빠지자 켜진 Boot 기본 사용자
  `UserDetailsServiceAutoConfiguration`은 `application.yml`의 `spring.autoconfigure.exclude`로 다시 껐다.)
