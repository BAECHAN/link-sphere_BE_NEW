# AWS Lambda SnapStart 배포 가이드

> 마지막 검토: 2027-01-02 (배포 흐름 그림·배포 단계 표·Secrets 표·16장에 로그인한 사용자의 요청 검증 13-1번만 더함). 같은 날 앞서 (배포 단계 표 14·16번, "수동 개입이 필요한 경우"의 되돌리기 안내, "운영 로그 읽기"의 오류 번호로 찾는 쿼리만 더함). 2026-12-31 (10장의 실패한 건을 다시 시도하는 설명만 고침 — 메일이 오고 Lambda가 바로 다시 시도함). 2026-12-29 (15장에 주소 하나로 한 번만 올리는 것과 배포 순서만 더함). 같은 날 앞서 (4장 표의 `APP_CORS_ALLOWED_ORIGINS`·`APP_ADMIN_URL` 행만 고침 — 관리자 API의 허용 출처를 나눔). 같은 날 앞서 (13장에 백업이 찾지 않는 숨긴 댓글의 사진과, 완전히 지운 사진 때문에 실패했을 때 볼 곳만 더함). 같은 날 앞서 ("운영 로그 읽기"에 로그인과 막힌 요청을 찾는 쿼리만 더함). 같은 날 앞서 (16장 "SQL 파일을 쓸 때"에 새 칸의 통계만 더함). 같은 날 앞서 (5-2의 `CloudFront-Viewer-Address` 값 형식만 고침). 2026-12-28 (4장 표에 `APP_ADMIN_URL`·`APP_ADMIN_NETWORK_RESTRICTION`, Shadow JAR 크기 표에 webauthn4j 행, 17장 "관리자 로그인의 주소와 패스키"만 더함). 2026-12-27 (Shadow JAR 설정 표와 크기 표를 고치고 "jsoup의 버전별 클래스만 루트에 담는 이유"를 더함). 2026-12-26 (아키텍처 개요의 잡 목록과 11장의 룰 대상에 `youtube-refresh`만 더함). 2026-12-24 (8장의 피드 소스 추가 항목만 고침 — SQL 대신 관리자 API로 함). 2026-12-23 (8장의 설명, 소스 추가, 건수 조절 항목만 고침 — 봇이 셋이 되고 AI로 글을 고름). 같은 날 앞서 (8장의 피드 소스 추가 항목에서 관리자 역할이 없다고 적은 말만 고침). 같은 날 앞서 (4-1 "알아채는 길"에 멈춤 알람만 더함). 같은 날 앞서 (4-1의 옛 버전 문장과 백업 비밀번호 절 표의 한 칸에 버전 272 이하를 지운 것만 맞춤). 같은 날 앞서 (4-2에 Google에서 옛 키를 지운 것과 늦은 시각의 알림 확인만 더함). 2026-12-22 (같은 절에 "400이 나는 경로와 지운 뒤의 모습"만 더함). 같은 날 앞서 ("요청 경로를 serverless-java-container로 처리하는 이유"에 다른 방법과의 비교와 다시 볼 조건만 더함). 2026-12-21 (`CommentService`의 줄 번호만 고침). 같은 날 앞서 (배포 단계 표 3번에 캐시를 꺼내기만 한다는 것을 더함). 같은 날 앞서 (4-2를 운영에 켠 것에 맞춰 고치고 Google 등록 명령을 적음. 환경변수 개수를 8개로 맞춤. Secrets 표에서 Firebase 키를 빼고 배포 단계 표 4·5번과 `verifyShadowJar` 확인 목록만 맞춤). 같은 날 앞서 (4장에 4-2 "Firebase에 키 없이 인증하기"를 더함. 그때는 코드만 있고 꺼져 있었다). 2026-12-21 (Spring Boot 4 이동: "요청 경로를 serverless-java-container로 처리하는 이유"에 `ForwardedHeaderFilter` 우회와 로컬 웹 서버 설정을 더하고, 크기 표·의존성 업데이트·"취약점 알림이 오면"의 버전을 맞춤). 같은 날 앞서 ("배포 흐름"에 "배포 전 재검사 건너뛰기"를 더하고 파이프라인 그림과 `test` 행만 맞춤). 같은 날 앞서 ("AWS 초기 설정" 안내, 메모리 변경 순서, 4장 머리말, 4-1 "환경변수에 남은 값"을 환경변수가 `link-sphere-infra` 코드로 옮겨진 것에 맞춤). 2026-12-20 (Shadow JAR 절의 크기 표에 Netty를 뺀 행을 더하고 `verifyShadowJar` 확인 목록·배포 단계 표 5번 칸·"취약점 알림이 오면"의 예시만 맞춤). 2026-12-20 (4장 표에서 비밀값 4개를 빼고 4-1 "비밀값 4개는 Parameter Store에서 읽는다"를 더함. 13-2 복구 6번, 배포 단계 표 11번 칸, "수동 개입" 절, "로컬 개발 환경" 끝 문장, Shadow JAR 크기 표만 맞춤). 2026-12-20 ("취약점 알림이 오면" 절과 "액션 버전 관리" 표의 `dependency-submission.yml` 행만 더함). 2026-12-19 (Shadow JAR 절에 버전별 클래스를 담지 않는 설정과 크기 측정을 더하고 배포 단계 표의 5번 칸만 맞춤). 2026-12-19 (5-1장의 호출 권한 표와 롤백 안내만 고침). 2026-12-17 (13장 백업 범위에 구조만 백업하는 `password_attempts`를 더하고 13-3 행 수 비교에서 뺌). 2026-12-16 (16장 DB 마이그레이션(전과 후 비교 포함)과 구조 비교를 더하고 12장 쓰기 안내, 13장 백업 범위·복구 2~4번·13-4, "배포 흐름", Secrets 표만 맞춤. 11장 `MIN_AGE` 이유와 15장 "지울 때"에 등록하지 않은 이미지를 지우는 API만 더함. `warmUpAwsSdk()` 설명에 이미지 업로드 연습만 더함). 2026-11-25 (14장 og 이미지 사본을 더하고, "Lambda 실행 구조"의 잡 목록과 "SnapStart 동작 흐름"의 데우는 클라이언트만 고침). 2026-11-20 (환경변수 표의 `APP_FRONTEND_URL` 설명만 고침 — 미리보기 봇용 OG HTML의 `og:url`). 2026-11-16 (spring.factories 절에 "`minimize()`를 쓰지 않는 이유"만 더함). 2026-11-12 (13번 검증의 호출 구성만 고침). 2026-11-11 (SES 승인 전 영향 문단의 `PostService`·`CommentService` 줄 번호만 고침). 2026-11-10 (서빙 경로를 serverless-java-container로 옮긴 것에 맞춰 "Lambda 실행 구조", "요청 경로를 serverless-java-container로 처리하는 이유", "SnapStart 동작 흐름", spring.factories 절, 13번 검증, 시행착오 3·5·7의 메모만 고침. 2026-11-07에는 같은 절에 비교 실험 결과와 깨진 주소의 운영 측정만 더함. 2026-11-06에는 AWS 설정 변경 경로와 명령 실행 위치만 다시 봄. 같은 날 "MockMvc 방식을 사용하는 이유", "init 단계에서 워밍업을 실행하는 이유", "메모리 2048MB인 이유"만 다시 봄. 2026-11-05에는 TLS 인자·임시 조회 이메일 제외·덤프 처리·로그 가림·cursor 스모크 테스트·요청 경로·Lambda 실행 역할·백업 보존 설정·CDK 안내만 다시 봄. 전체 검토는 2026-10-30)

## 아키텍처 개요

### 배포 파이프라인
```
GitHub push (main)
  → GitHub Actions
    → 스타일 검사, 단위·통합 테스트 (PR에서 똑같은 코드가 통과했으면 건너뜀)
    → 운영에 실행할 SQL이 있으면 사람의 승인을 기다렸다가 실행 (16장, 실패하거나 거절하면 여기서 중단)
    → shadowJar 빌드 (fat JAR, 모든 의존성 포함)
    → S3 업로드
    → Lambda 코드 업데이트
    → 버전 발행 (SnapStart 스냅샷 생성)
    → 새 버전을 직접 5회 연속 호출하고 cursor로 2쪽 읽고 로그아웃 삭제 쿠키·HSTS를 확인 (하나라도 실패하면 여기서 중단)
    → 데모 계정으로 로그인해 내 정보·북마크·알림·내 댓글을 읽고 로그아웃 (하나라도 실패하면 여기서 중단)
    → 전부 통과하면 prod alias 자동 승격
```

> ℹ️ **2026-08-13부터 자동 승격(검증 게이트 포함)으로 전환했다.** 이전엔 CI가
> 발행까지만 하고 사람이 직접 연속 호출로 검증한 뒤 수동으로 `update-alias`를
> 실행해야 했는데, 이 수동 단계에 알림이 전혀 없어 2026-08-10~08-12 사이 발행된
> 버전 68~71이 **6일간 미승격 상태로 방치**된 사례가 있었다(CloudTrail로 확인,
> 2026-08-13). "사람이 잊지 않고 매번 승격한다"에 의존하는 구조 자체가 근본
> 문제였다고 판단해, 검증과 승격을 CI 안으로 옮겼다.
>
> **수동 승격을 처음 도입한 이유(2026-07-25 502 장애)는 여전히 유효하고, 그대로
> 자동화 안에 반영돼 있다** — 그 장애는 "복원 후 첫 요청은 성공, 이후 실패" 패턴이라
> 배포 직후 헬스체크 1번으로는 못 잡았다(`docs/PERFORMANCE.md` 5장). 그래서 이번
> 게이트도 **1번이 아니라 5번 연속 호출**해서 전부 성공해야만 승격한다 — "검증 없이
> 자동으로 넘어가지 않는다"는 원칙은 그대로고, 그 검증을 사람이 하던 걸 CI가
> 대신하게 됐을 뿐이다.

### Lambda 실행 구조
```
API 요청 (linksphere.click, HTTPS)
  → CloudFront (오리진 요청 정책: /api/* 는 관리형 Managed-AllViewerExceptHostHeader,
    Lambda 오리진에 OAC가 SigV4로 서명)
    → Lambda Function URL (AuthType: AWS_IAM — CloudFront를 거치지 않은 직접
      호출은 IAM 인가 단계에서 403, §5-1 참고)
      → LambdaHandler.handleRequest()
        → linksphereJob 필드로 분기: 없으면 아래 HTTP 요청 경로, 있으면
          ai-analysis/comment-postprocess/feed-crawl/feed-item/account-purge/orphan-image-gc/
          og-thumbnail/og-thumbnail-backfill/post-reanalysis/youtube-refresh
          내부 작업(self-invoke·EventBridge·수동 호출, 목록 정본은 docs/BE-ARCHITECTURE.md §1)을 서블릿 경로 없이 바로 처리
        → (HTTP 요청 경로) FunctionUrlOriginGuard 검사 — 지금은 ORIGIN_VERIFY_SECRET이
          미설정이라 fail-open(항상 통과)이며, OAC가 사실상 이 자리를 대신한다(§5-1
          "Phase 0 관련 정정" 참고)
        → 쿼리 정규화(FunctionUrlQuery) → serverless-java-container(container.proxy)
          → 서블릿 필터 전체 → Spring DispatcherServlet (Tomcat을 만들지 않아 포트를 열지 않음)
            → 응답(Set-Cookie는 cookies 배열로, FunctionUrlResponse)
```

---

## 핵심 동작 원리

> **2026-07-25 — Lambda Web Adapter 레이어를 제거했다.**
> 그전까지 함수에는 `LambdaAdapterLayerArm64:24` 레이어가 붙어 있었고, Tomcat이 8080에 떠서
> 실트래픽을 처리하고 있었다(즉 당시 "MockMvc 방식" 서술과 실제가 달랐다).
> 이 레이어는 `AWS_LAMBDA_EXEC_WRAPPER`가 설정되지 않아 익스텐션으로만 떠 있었고,
> `127.0.0.1:8080` 접속에 실패하면 panic하면서 **호출 전체를 502로 실패시켰다**
> (2026-07-25 장애의 직접 원인 — [PERFORMANCE.md](./PERFORMANCE.md) 5장).
> 제거 후 요청은 `LambdaHandler`(당시 MockMvc, 2026-11-10부터 serverless-java-container)가 처리하며, 응답 본문은 제거 전과 동일함을 확인했다
> (헤더명 케이싱만 `vary`→`Vary`로 바뀌는데 HTTP 헤더명은 대소문자를 구분하지 않아 무해).

### 요청 경로를 serverless-java-container로 처리하는 이유

**지금 동작(2026-11-10부터)**: `LambdaHandler`가 Function URL 이벤트를 serverless-java-container 3.0.6
(`aws-serverless-java-container-springboot4`, 3.x가 Spring Boot 4 라인. 2026-12-20 전에는 2.1.7)에 넘긴다. 라이브러리가 이벤트를 서블릿 요청으로 바꿔
서블릿 필터 전체와 `DispatcherServlet`을 돌린다. Tomcat은 만들지 않는다 — 라이브러리가 자기 웹 서버 팩토리
(`ServerlessServletEmbeddedServerFactory`)를 부트 소스로 넣어 포트를 열지 않는다. 로컬 `bootRun`(`LinkSphereBeApplication`)은
그대로 Tomcat 8080이다. 이 라이브러리가 끌어오는 `spring-cloud-function-serverless-web` 5.x의 `ServerlessAutoConfiguration`은 Tomcat보다
먼저 적용돼 포트를 열지 않는 웹 서버를 끼운다. 그러면 `bootRun`이 뜨자마자 끝나서 `application.yml`의 `spring.autoconfigure.exclude`로 껐다.

**왜 옮겼나**: 2026-07-25부터 11-10까지는 테스트 도구인 MockMvc로 `DispatcherServlet`을 직접 불렀다. 보안 필터만 돌았고, 쿼리·헤더를
Tomcat과 다르게 읽은 일이 세 번 있었다(공백 `+` 검색 #177, `Vary` 첫 값 #121, HSTS #40). 아래 비교 실험과 콜드 스타트 측정에서
serverless-java-container가 정상 동작 차이 없이 콜드 스타트도 같은 수준이라 옮겼다. 계획은
[`docs/plans/2026-11-10-serving-path-switch.md`](./plans/2026-11-10-serving-path-switch.md)다.

**라이브러리 기본값과 달라 직접 맞춘 것**(`LambdaHandler` init, core 3.0.6 `ContainerConfig.defaultConfig` 기준):

| 무엇 | 어떻게 | 안 하면 |
| --- | --- | --- |
| `/api` | `setServiceBasePath("/api")`·`setStripBasePath(true)` | 보안 필터의 `requestMatchers("/auth/login")`가 맞지 않는다 |
| 쿼리 | `FunctionUrlQuery.normalize` | 라이브러리가 쌍을 `split("=")`로 나눠 `search=a=b`는 검색어가 사라지고, `?=`는 `ArrayIndexOutOfBoundsException`으로 함수 실패다(운영에서는 이름 빈 쌍을 Function URL이 먼저 400·403으로 막는다, 2026-11-10 측정) |
| 쿼리 키 대소문자 | `setQueryStringCaseSensitive(true)` | `?SIZE=1`이 `size`로 읽힌다(기본값은 가리지 않음) |
| 문자셋 | `setDefaultContentCharset("UTF-8")` | charset 없는 본문을 ISO-8859-1로 읽는다 |
| 필터 예외 | `setDisableExceptionMapper(true)` | 인증 필터의 DB 예외가 502 응답이 되어 Errors 알람이 울리지 않는다 |
| 접속 로그 | `setLogFormatter(null)` | 요청마다 클라이언트 IP를 INFO로 남긴다 |
| 실행 인자 | 로그 형식·이메일 가림·TLS 강제를 `System.setProperty`로 | 라이브러리가 `SpringApplicationBuilder.run()`을 인자 없이 불러 `--` 인자를 넣을 자리가 없다 |
| `Set-Cookie` | `FunctionUrlResponse`가 `cookies` 배열로 옮긴다 | 라이브러리 응답에 `cookies` 필드가 없어 로그인이 유지되지 않는다 |

HSTS는 따로 맞추지 않는다. CloudFront는 `X-Forwarded-Proto`를 지우고 `X-Forwarded-For`를 붙여 넘긴다(AWS CloudFront 문서
[Request and response behavior for custom origins](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/RequestAndResponseBehaviorCustomOrigin.html)의
요청 헤더 표). 이 헤더로 `ForwardedHeaderFilter`(`ForwardedHeaderConfig`)가 돌고, 라이브러리 scheme 기본값이 `https`라
보안 연결로 읽힌다(spring-web 7.1.1 `ForwardedHeaderFilter`, core 3.0.6 `AwsHttpServletRequest.getSchemeFromHeader`). MockMvc 때의
`secure(true)` 보정이 필요 없다.

**`ForwardedHeaderFilter`를 직접 등록한 이유(임시 우회, 2026-12-20)**: Spring Framework 7.1의 이 필터는 서버 주소(`getLocalAddr`)도 읽는데,
serverless-java-container 3.0.6은 이 값을 `null`로 준다. Boot의 설정(`server.request.header.forwarded.strategy: framework`)으로 켜면 Lambda에서
**모든 API가 본문 없는 400**이 된다(로컬 RIE에서 재현, 라이브러리의 [열린 이슈 #1733](https://github.com/aws/serverless-java-container/issues/1733)).
Boot가 만드는 필터에는 요청을 감쌀 자리가 없어, 주소가 없을 때 `0.0.0.0`을 돌려주는 요청으로 감싼 필터를
[`ForwardedHeaderConfig.kt`](../src/main/kotlin/com/example/linksphere/global/config/ForwardedHeaderConfig.kt)가 등록한다. 설정을 끄기만 하면
HSTS 판단이 달라져 쓰지 않았다. 라이브러리가 고쳐지면 이 파일을 지우고 위 설정으로 돌아간다. 배포는 새 버전을 먼저 호출해 보므로 이
우회가 빠지면 `prod`로 바뀌기 전에 멈춘다.

**400이 나는 경로와 지운 뒤의 모습(2026-12-22, 쓰는 버전의 소스 jar를 Maven Central에서 받아 확인)**:

- 라이브러리는 Boot 3 때(core 2.1.7)도 지금(3.0.6)도 `getLocalAddr()`가 `null`이다(core `AwsHttpServletRequest.java:239-240`, 두 버전이 같다).
  바뀐 것은 Spring이다. spring-web 6.2.19의 필터는 `X-Forwarded-*`로만 주소를 다시 만들어 서버 주소를 읽지 않았다. 7.1.1은
  `request.getLocalAddress()`를 부르고(spring-web 7.1.1 `ForwardedHeaderFilter.java:322-324`), 그 안의
  `new InetSocketAddress(getLocalAddr(), port)`(`ServletServerHttpRequest.java:166-168`)가 `null` 호스트에 `IllegalArgumentException`을 던진다.
  필터가 이 예외를 잡아 본문 없는 400을 보낸다(`ForwardedHeaderFilter.java:201-206`). 예외 문구 `hostname can't be null`은 로컬 JDK 21로 확인했다.
- 이 우회는 주소가 `null`일 때만 `0.0.0.0`을 넣는다. 주소가 오면 요청을 그대로 넘겨서, 라이브러리만 먼저 올라가도 깨지지 않는다.
- Boot 4.2.1이 위 설정으로 만드는 필터는 이 우회와 설정이 같다. `ForwardedHeaderFilter(naming == RFC_7239)`이고 기본 naming이 `X_FORWARDED`라 `false`,
  `usePrefix` 기본 `false`, 순서 `HIGHEST_PRECEDENCE`, REQUEST·ASYNC·ERROR다(spring-boot-web-server 4.2.1
  `ServletWebServerConfiguration.java:64-77`, `ServerProperties.java:384·389`). 그래서 지운 뒤에도 읽는 헤더는 같다. Boot가 주는
  `ForwardedHeaderFilterCustomizer`는 필터 설정만 바꿀 수 있어 요청을 감쌀 수 없다.
- Boot 3 때(spring-web 6.2.19)는 표준 `Forwarded`와 `X-Forwarded-Prefix`도 읽었다(`ForwardedHeaderFilter.java:84-94`). 지금과 지운 뒤에는
  읽지 않는다(Boot 4.2 기본값).
- 라이브러리 쪽 수정: [PR #1742](https://github.com/aws/serverless-java-container/pull/1742)가 `getLocalAddr()`를 `127.0.0.1`로 바꾼다.
  2026-12-07에 저장소와 관계없는 바깥 기여자가 올렸고, 12-22 기준 열림·리뷰 0건이라 병합·릴리스 일정은 없다. Spring 쪽이 `null`을 받아 주게
  고쳐지는 경우도 같은 결과지만, 그쪽 움직임은 찾아보지 않았다.

**이 라이브러리에 계속 기대는 이유(다른 방법과 비교, 2026-12-22)**: Lambda는 요청을 HTTP가 아니라 JSON 이벤트로 넘긴다. 그래서 Spring을
Lambda에서 돌리는 한, 이벤트를 서블릿 요청으로 바꾸는 층이 어떤 형태로든 하나는 있어야 한다. 위 우회가 생긴 뒤 그 층을 바꿀지 다시
따졌고, 지금 방식을 유지한다.

| 방법 | 관리 | 위 우회가 필요한가 | 대가 |
| --- | --- | --- | --- |
| 지금: serverless-java-container | AWS([aws/serverless-java-container](https://github.com/aws/serverless-java-container)) | 필요하다 | 수정판이 나올 때까지 필터 파일 하나와 테스트 하나를 둔다. Boot 4.2.1 배포 뒤 24시간 운영 로그에서 복원 중앙값이 808.75ms → 817.71ms, Boot 4로 생긴 실패는 0건이었다(2026-12-22 측정, 구간 12-21 09:33 ~ 12-22 09:33 KST) |
| Web Adapter + Tomcat | AWS([aws/aws-lambda-web-adapter](https://github.com/aws/aws-lambda-web-adapter)) | 진짜 Tomcat이 서버 주소를 채우므로 필요 없을 것으로 본다(확인하지 않음) | 2026-11-07 비교에서 확인한 것: 내부 작업 실패가 500 응답으로 끝나 Errors 알람·비동기 재시도가 사라진다, SnapStart 복원에 HTTP 훅 2개가 든다, 8080 소켓이 다시 열린다, 준비 확인을 DB 헬스로 하면 복원이 실패한다([계획](./plans/2026-11-07-serving-path-comparison.md)). 2026-07-25에는 init 워밍업과 충돌해 뗐다([PERFORMANCE.md](./PERFORMANCE.md) 5장) |
| 직접 만든 층(11-10 전 MockMvc) | 우리 | 필요 없다 | 표준 동작을 모두 우리가 맞춰야 한다. MockMvc 시기에 Tomcat과 다르게 읽은 일이 세 번 있었다(위 "왜 옮겼나") |
| Lambda를 떠나 컨테이너로(App Runner·ECS 등) | 층이 없다 | 필요 없다 | 늘 켜진 서버 비용이 든다(이 문서에서 재지 않음). Lambda 실제 청구액은 2026-07-01~25에 $0.0000004였다([PERFORMANCE.md](./PERFORMANCE.md) 8장 "비용"). 배포·SnapStart·워밍 구조를 다시 짜야 한다. 예전 App Runner 배포는 [DEPLOY-WHEN-APP-RUNNER.md](./DEPLOY-WHEN-APP-RUNNER.md) |

어느 방법도 의존을 없애지 못한다. 층을 AWS의 다른 프로젝트에 맡기거나(Web Adapter), 우리가 떠안거나(직접 만든 층), 서버 비용으로 바꿀 뿐이다.
지금 문제는 필터 하나에 갇혀 있고, 바꾸는 쪽은 11월에 확인한 위험을 다시 감수해야 한다.

다시 볼 조건:

- 라이브러리가 다음 Spring Boot 버전을 오래 따라오지 못하면 Web Adapter를 다시 잰다. 실험 대상(`scripts/serving-path-experiment/images/candidate-a`)과
  [`run.sh`](../scripts/serving-path-experiment/run.sh)가 남아 있다.
- 트래픽이 늘어 늘 켜진 서버가 Lambda보다 싸지면 컨테이너 이동을 검토한다.
- 우회 필터는 라이브러리 수정판이 나오면 [BE 이슈 #300](https://github.com/BAECHAN/link-sphere_BE_NEW/issues/300)대로 지운다. 신호는 Dependabot의
  Gradle PR이다(월 1회, 아래 "Gradle 의존성 업데이트").

**Tomcat과 다른 채로 둔 것**: 끝 슬래시(`/api/post/`)는 라이브러리가 지워 200이다(2026-11-10 사용자 결정, FE는 보내지 않는다). 그 밖의
차이와 이유는 [`scripts/serving-path-experiment/accepted-differences.json`](../scripts/serving-path-experiment/accepted-differences.json)에
있다. 모든 PR에서 필수 검사 `serving-path`가 같은 HEAD를 Tomcat과 비교해 목록과 다른 차이를 막는다([CI-CHECK-GATE.md](./CI-CHECK-GATE.md) §4.3).

**경위**: SnapStart는 Lambda init phase를 스냅샷으로 저장해 cold start를 단축한다. 2026-03에 이 경로를 만들 때는 Spring Boot + Tomcat 방식에서 두 가지 문제를 겪었다(아래 시행착오 2·3).

1. **CRaC 체크포인트 실패**: Tomcat이 8080 소켓을 열고 있는 상태에서 SnapStart 체크포인트를 시도하면 열린 소켓이 있어서 `State:Failed`가 됐다. `org.crac` 의존성을 넣어 풀었다.
2. **restore 후 rebind 실패**: 복원 후 Tomcat이 8080 포트에 재바인딩하지 못한다고 보고 MockMvc 경로를 만들었다. 원인은 추정이었고, 이후 기록과 맞지 않는다 — 2026-07-25까지 Tomcat이 복원 뒤에도 실제 트래픽을 처리했고, 2026-10-26까지 8080에 바인딩했다(아래). Lambda에서 Tomcat을 못 쓰는 것은 아니다.

MockMvc가 실제 서빙 경로가 된 것은 2026-07-25다. init에서 MockMvc를 돌리는 워밍업이 Lambda Web Adapter와 충돌해, 어댑터를 없애고 이 경로로 서빙을 옮겼다([PERFORMANCE.md](./PERFORMANCE.md) 5장).
MockMvc 시기에는 서블릿 웹 컨텍스트를 만들며 내장 Tomcat 컨텍스트도 생겼다. 2026-10-26 전에는 실제로 8080에 바인딩했고(운영 로그
`Tomcat started on port 8080` 14일간 1,703회), 그 뒤로는 `--server.port=-1`로 막았다. 직접 맞춘 것은 `/api` 제거, `Cookie` 헤더를
Cookie 객체로 변환, `secure(true)`, 쿼리의 `+`를 공백으로 변환(2026-11-06 추가), 응답 변환이었다.

**표준 Tomcat과 비교한 결과(2026-11-07, 직접 측정, 로컬 RIE)**: 같은 요청 82개(Tomcat은 Lambda 전용을 뺀 67개)를 Tomcat·MockMvc·Web Adapter + Tomcat·serverless-java-container에 보냈다. FE가 실제로 보내는 형태의 정상 동작에서 MockMvc가 다른 곳은 없었다. 쿼리·경로의 깨진 문자(`%ZZ`, `|`, `{`)는 Lambda에 바로 넣으면 `LambdaHandler`의 `URI.create`에서 예외가 나 함수 실패로 끝난다. 다만 운영에서는 CloudFront가 400으로 먼저 막아 Lambda까지 오지 않고(2026-11-07 운영에 읽기 요청으로 측정, 최근 90일 로그 0건과 일치), `/api//`도 서명 불일치 403으로 Lambda 앞에서 끝난다. 그래서 코드로 따로 처리하지 않는다(#181로 400 처리를 넣었다가 같은 날 되돌렸다). 항목별 표와 후보별 위험은 [`scripts/serving-path-experiment/results/2026-11-07.md`](../scripts/serving-path-experiment/results/2026-11-07.md), 계획은 [`docs/plans/2026-11-07-serving-path-comparison.md`](./plans/2026-11-07-serving-path-comparison.md)다.

**실제 SnapStart에서 잰 콜드 스타트(2026-11-10, 직접 측정)**: 같은 조건의 실험 함수 두 개(도쿄, 운영과 같은 메모리·런타임)에 MockMvc와 serverless-java-container를 올리고 20분마다 같은 GET을 보냈다. 함수마다 콜드 205건에서 p50은 MockMvc 1,746ms, serverless-java-container 1,713ms로 차이가 수십 ms였고(허용치 +500ms), 복원 실패·함수 오류·앱 500은 둘 다 0건, 복원 뒤 연속 호출도 둘 다 정상이었다. 콜드 스타트는 구조를 바꾸는 이유도 막는 이유도 되지 않는다. 구조는 2026-11-10에 serverless-java-container로 옮겼다(위 "지금 동작"). 결과와 원본 행은 [`scripts/serving-path-experiment/results/2026-11-10-cold-start.md`](../scripts/serving-path-experiment/results/2026-11-10-cold-start.md), 계획은 [`docs/plans/2026-11-07-serving-path-cold-start.md`](./plans/2026-11-07-serving-path-cold-start.md)다.

### SnapStart 동작 흐름

```
1. Init phase:
   - LambdaHandler.companion.init { } 실행
   - Spring Boot 시작 (serverless-java-container가 서블릿 컨텍스트와 필터를 등록)
   - warmUp() 실행 — 읽기 전용 엔드포인트로 실제 요청을 흘려보냄
   - warmUpAwsSdk() 실행 — LambdaClient·SesClient·S3Client를 SdkWarmUp으로 데우고 이미지 업로드의 S3 동작을 가짜 응답으로 연습함(운영 함수·메일·버킷은 부르지 않음)
   - SnapStart가 이 상태를 스냅샷으로 저장

2. 요청 수신 (cold start):
   - 스냅샷에서 JVM 복원 (Spring 재시작 없음)
   - handleRequest() 호출
   - serverless-java-container → 필터 체인 → DispatcherServlet → 응답

3. 요청 수신 (warm start):
   - 동일 컨테이너 재사용, 즉시 handleRequest() 호출
```

### init 단계에서 워밍업을 실행하는 이유

`companion object init`은 체크포인트 **이전**에 실행되므로, 여기서 실제 요청을 흘려보내면 처음 쓸 때 하는 준비가 스냅샷에 포함된다. 워밍업이 없으면 그 준비가 복원 이후 첫 요청으로 밀린다.

- 워밍업이 담는 것: 처음 쓰는 클래스 로딩, Spring Security 필터 체인 첫 통과, Hibernate 쿼리 처리. 지나간 경로만 담긴다
- 워밍업과 무관한 것: `DispatcherServlet` 초기화와 Hibernate 메타모델(워밍업이 없어도 스냅샷에 들어간다), DB 커넥션(들어가지 않고 복원 뒤 다시 맺는다)

항목별 근거와 호출 횟수의 근거, 측정값은 [PERFORMANCE.md](./PERFORMANCE.md) 3장·4.1·6장을 본다.

주의사항:
- 워밍업은 **읽기 전용·`permitAll` 엔드포인트만** 사용한다 (부작용 방지)
- 실패해도 부팅은 계속한다 — 배포 시점에 DB가 닿지 않아도 Lambda는 기동되어야 한다
- HikariCP 풀은 Spring Boot의 `HikariCheckpointRestoreLifecycle`이 체크포인트 직전에 멈추고 커넥션을 닫으므로(복원 때 다시 연다) init 단계의 DB 워밍업과 충돌하지 않는다. **순서를 바꾸지 말 것** — 워밍업은 체크포인트 전에 끝나야 한다
- `warmUpAwsSdk()`는 서비스 호출을 로컬의 준비된 응답으로 돌리고 HTTP 클라이언트만 STS 주소로 GET을 1번 보낸다. 자격 증명·IAM 권한이 필요 없고, 실패해도 부팅은 계속한다. AWS SDK 클라이언트를 새로 쓰면 인자에 더한다([PERFORMANCE.md](./PERFORMANCE.md) §4.6). 이미지 업로드의 S3 동작은 이어서 `S3ImageStorage.rehearse()`가 네트워크 없이 연습한다(§4.7)

### Shadow JAR에서 spring.factories를 append하는 이유

Shadow JAR 플러그인의 `mergeServiceFiles()`는 `META-INF/services/**` 파일만 병합한다. Spring Boot의 `ApplicationContextFactory` 구현체들은 `META-INF/spring.factories`에 등록되어 있는데, 이 파일은 `mergeServiceFiles()` 대상이 아니다.

이 파일이 누락되면:
- `DefaultApplicationContextFactory.getFromSpringFactories()` → 구현체 없음
- 폴백: `AnnotationConfigApplicationContext` 생성 (웹 컨텍스트가 아님)
- serverless-java-container가 컨텍스트를 `ConfigurableWebApplicationContext`로 바꿀 때 **ClassCastException**(init 실패)

따라서 `append("META-INF/spring.factories")`를 명시적으로 추가해야 한다. 2026-11-10 전환 전에는 `LambdaHandler`가 `createApplicationContext()`를 오버라이드해 spring.factories 조회 자체를 우회하는 이중 방어도 있었다. 지금은 라이브러리가 컨텍스트를 만들어 이 우회가 없고 `append`가 유일한 방어다 — 빠지면 init이 실패해 13번 검증에서 승격 전에 멈춘다.

**Shadow 9(`com.gradleup.shadow`)에서 더 필요한 설정** (2026-10-30, Gradle 9로 올리며 옛 `com.github.johnrengelman.shadow`
8.1.1에서 옮김 — 8.1.1은 Gradle 9에서 JAR를 만들지 못한다):

| 설정 (`build.gradle.kts` ShadowJar 블록) | 없으면 |
| --- | --- |
| 병합 대상(`META-INF/services/**`와 `append` 목록)만 `duplicatesStrategy = INCLUDE` | Shadow 9 기본값 `EXCLUDE`가 같은 경로의 첫 파일만 남겨 병합이 안 된다. 직접 빌드해 보니 자동 설정 목록이 295줄 → 2줄, `spring.factories`가 188줄 → 13줄이었다. 전부 `INCLUDE`로 하면 commons-logging 클래스 등 20종이 JAR 안에 중복된다 |
| `addMultiReleaseAttribute = false` | `Multi-Release: true`가 붙어 Java 17 Lambda가 `META-INF/versions/`의 버전별 클래스(Byte Buddy 등 약 3,000개)를 쓰기 시작한다 |
| `exclude("META-INF/versions/**")` (2026-12-19) | 위 속성을 꺼서 쓰지 않는 `META-INF/versions/` 아래 파일 3,019개가 JAR에 남는다. 압축을 풀면 11,070,485바이트다(아래 "버전별 클래스를 담지 않는 이유") |
| `from(extractJsoupVersionedClasses)` (2026-12-27) | 위 `exclude` 때문에 jsoup이 옛 연결 코드로 돌아, 천천히 답하는 사이트를 정한 시간보다 훨씬 오래 기다린다(아래 "jsoup의 버전별 클래스만 루트에 담는 이유") |

Shadow 공식 변경 내역은 9.0.1에서 _"대부분의 ResourceTransformer 사용자는 전략을 `INCLUDE`로 덮어써야 동작한다"_ (번역,
[Shadow changes](https://gradleup.com/shadow/changes/))고 적는다. 옮길 때 두 JAR(Gradle 8 + Shadow 8.1.1, Gradle 9 + Shadow 9.6.1)를
비교해 MANIFEST가 같고, 항목 약 59,760개의 CRC가 같은 것을 확인했다. 다른 것은 아래뿐이었다(직접 측정).
- 주석만 다른 서비스 파일
- `Properties`로 읽은 값과 순서가 같은 Spring 병합 파일 6개
- 내장 Tomcat이 읽지 않는 `web-fragment.xml`
- 빠진 `module-info.class` 2개

이 설정들은 빠져도 빌드가 성공한다. 그래서 `verifyShadowJar` 태스크(`build.gradle.kts`, `shadowJar` 뒤에 자동으로 돎)가 만든 JAR를 열어
일곱 가지를 확인하고, 어긋나면 빌드를 실패시킨다(2026-10-30 추가, 넷째는 2026-12-19, 다섯째는 2026-12-20, 여섯째는 2026-12-21, 일곱째는 2026-12-27).
- 같은 경로 항목이 두 번 들어가지 않았다
- `META-INF/services/**`와 append 목록 파일이 의존성 JAR들의 같은 파일 줄(주석·빈 줄 제외)을 모두 담았다
- `Multi-Release` 속성이 없다
- `META-INF/versions/` 아래에 파일이 없다
- `io/netty/` 아래에 파일이 없다
- Firebase 서비스 계정 키 파일이 없다(로컬에 파일이 있어도 `exclude`로 뺀다. 빼기 전 로컬 빌드에서 이 검사로 실패하는 것을 확인했다)
- jsoup의 버전별 클래스가 JAR 루트에 같은 내용으로 있다(담기 전 빌드에서 "4개가 루트에 없거나 다르다"로 실패하는 것을 확인했다)

직접 측정: 병합 대상 `INCLUDE`를 지우고 `Multi-Release`를 켜면 자동 설정 목록 293줄 누락 등 15건으로 실패했다. 전체를 `INCLUDE`로
바꾸면 중복 항목 20건으로 실패했다. 원래 설정에서는 병합 파일 37개를 확인하고 통과했고, 약 7초가 걸렸다.

**`minimize()`를 쓰지 않는 이유** (2026-11-16 직접 측정, 기준 커밋 `2ab12bc`): JAR 크기를 줄이려고 Shadow의 `minimize()`를 켜 봤다.
이 옵션은 프로젝트가 쓰지 않는 의존성 클래스를 지우는데, Shadow 문서는 지우지 않을 의존성을 따로 적는 옵션을 _"클래스가
`Class.forName(String)`으로 동적으로 로드될 때"_ (번역, [Shadow Minimizing](https://gradleup.com/shadow/configuration/minimizing/)) 쓰라고
안내한다. Spring은 클래스를 그렇게 이름으로 찾는다.

| 설정 | JAR 크기 | 로컬 기동(`scripts/serving-path-experiment/run.sh`의 `GATE=1`, Lambda RIE) |
| --- | --- | --- |
| 지금 설정 | 93,823,451바이트 | 정상 |
| `minimize()` | 56,668,207바이트(−39.6%) | 실패. `spring.factories`에 이름으로 적힌 `ConfigurationWarningsApplicationContextInitializer`가 없어 `LambdaHandler` 초기화에서 `ClassNotFoundException` |
| `minimize { exclude(dependency(...)) }`로 Spring·Hibernate·Jackson·AWS SDK 등 29개 그룹을 남김 | 85,065,742바이트(−9.3%) | 실패. `org.apache.commons.logging.LogFactory`가 없어 `NoClassDefFoundError` |

두 JAR 모두 `verifyShadowJar`는 통과했다(지워진 클래스는 이 검사 대상이 아니다). 남길 목록을 넓힐수록 줄어드는 양이 작아지고, 목록은
의존성을 올릴 때마다 다시 맞춰야 한다. SnapStart가 초기화된 상태에서 복원하므로 JAR이 작아져 콜드 스타트가 줄어드는지도 확인되지
않았다(뜨는 JAR이 없어 재지 못했다). 그래서 쓰지 않는다. 같은 측정에서 `exclude("META-INF/versions/**")`만 더하면 89,109,112바이트
(−5.0%)였고 `verifyShadowJar`를 통과했다. 테스트는 돌리지 않았고 반영하지 않았다. 2026-12-19에 반영했다(아래).

**버전별 클래스를 담지 않는 이유** (2026-12-19 직접 측정, 기준 커밋 `75be22a`): Lambda 배포 패키지는 압축을 푼 크기에 한도가 있다.
AWS 문서는 이 한도를 _"250 MB, 레이어와 사용자 지정 런타임을 포함한 배포 패키지 내용물의 최대 크기(압축 해제 기준)"_ (번역,
[Lambda 할당량](https://docs.aws.amazon.com/lambda/latest/dg/gettingstarted-limits.html))라고 적는다. 바이트 값 262,144,000은
`aws lambda get-account-settings`의 `AccountLimit.CodeSizeUnzipped`로 확인했다. 한도를 넘겼을 때 어떻게 되는지는 그 문서에 없고
넘겨 보지도 않았다. 라이브러리를 더할 여유를 만들려고 뺐다.

`META-INF/versions/`는 다중 릴리스 JAR의 버전별 파일을 두는 자리다. JAR 명세는 주 매니페스트의 `Multi-Release` 값이 `true`이면
_"Java 런타임과 도구가 그 JAR 파일을 다중 릴리스 JAR 파일로 처리한다"_ (번역,
[JAR File Specification](https://docs.oracle.com/en/java/javase/17/docs/specs/jar/jar.html))고 적는다. 이 속성이 없을 때 그 폴더를
읽지 않는다는 문장은 명세에서 찾지 못했다. 그래서 뺀 JAR을 Lambda 런타임 이미지로 직접 띄워 확인했다
(`GATE=1 ./scripts/serving-path-experiment/run.sh`: 기대값 실패 0건, Tomcat과의 차이가 허용 목록 15개와 같음).

| 설정 | JAR 크기 | 파일 수 | 압축 푼 크기 | 한도까지 남은 여유 |
| --- | --- | --- | --- | --- |
| 빼기 전 | 98,927,541바이트 | 59,529개 | 241,636,373바이트 | 20,507,627바이트(약 19.6MB) |
| `exclude("META-INF/versions/**")` | 94,213,202바이트(−4.8%) | 56,510개 | 230,565,888바이트 | 31,578,112바이트(약 30.1MB) |
| Parameter Store 클라이언트(`ssm`)를 더한 뒤(2026-12-20, 기준 커밋 `2e9cc0c`에 더함) | 100,611,032바이트 | 60,023개 | 250,446,980바이트 | 11,697,020바이트(약 11.2MB) |
| Netty를 뺀 뒤(2026-12-20, 기준 커밋 `e28173a`) | 97,297,299바이트 | 57,857개 | 243,421,698바이트 | 18,722,302바이트(약 17.9MB) |
| Spring Boot 4.2.1로 올린 뒤(2026-12-21, 이 행을 더한 PR의 빌드) | 101,668,040바이트 | 59,862개 | 254,954,907바이트 | 7,189,093바이트(약 6.9MB) |
| jsoup의 버전별 클래스를 더하기 전(2026-12-27, 기준 커밋 `1ccd76d`) | 102,605,087바이트 | 60,301개 | 257,323,336바이트 | 4,820,664바이트(약 4.6MB) |
| 더한 뒤(이 행을 더한 PR의 빌드) | 102,614,302바이트 | 60,305개 | 257,342,472바이트 | 4,801,528바이트(약 4.6MB) |
| 패스키 라이브러리(`webauthn4j-core`)를 더한 뒤(2026-12-28, 이 행을 더한 PR의 빌드) | 103,439,709바이트 | 60,857개 | 259,052,090바이트 | 3,091,910바이트(약 2.9MB) |

MB는 한도 250MB와 같은 단위(1MB = 1,048,576바이트)로 적었다. 빠진 것은 `META-INF/versions/` 아래 3,019개(압축 푼 크기
11,070,485바이트)뿐이다. 측정은 로컬에서 `./gradlew shadowJar`로 만든 JAR의 항목 크기를 더한 값이다. 로컬 JAR에는 로컬 설정 파일이
함께 들어가 운영 JAR과 크기가 조금 다를 수 있다(운영 JAR과 견주지는 않았다). 다시 들어오면 `verifyShadowJar`가 개수를 적고 빌드를
실패시킨다(빼기 전 빌드에서 "3019개 있다"로 실패하는 것을 확인했다).

셋째 행은 운영 비밀값을 Parameter Store에서 읽으려고 `software.amazon.awssdk:ssm` 2.59.11을 더한 뒤다(4장 4-1). 이 라이브러리의
`software/amazon/awssdk/services/ssm/` 아래 파일 3,379개가 압축을 풀면 19,175,314바이트다. 둘째 행과의 차이 중 나머지 약 0.7MB는 기준
커밋이 달라 생겼다(이 패키지를 뺀 합계 231,271,666바이트로 계산. 그 사이 main에 들어온 #286~#289 중 어느 변경이 얼마를 더했는지는
나눠 재지 않았다).

넷째 행은 `firebase-admin`이 끌어오는 Netty를 뺀 뒤다. Netty는 우리가 쓰지 않는 실시간 DB 클라이언트(`com.google.firebase.database`)만
부른다. Netty 없이 푸시가 나가는지는 `FcmWithoutNettyTest`가 가짜 전송으로 보고, 빠뜨리면 `verifyShadowJar`가 빌드를 실패시킨다(빼기
전 빌드에서 "2154개 있다"로 실패하는 것을 확인했다). Firebase 실시간 DB를 쓰게 되면 되돌린다. Spring Boot 4.2.1은 약 12.2MB(1MB =
1,000,000바이트) 더 커서 그 전에 자리를 만든 것이다(`docs/plans/2026-12-20-spring-boot-4.md`). **라이브러리를 더하거나 올릴 때는 이 표를
다시 잰다.**

다섯째 행은 Spring Boot 4.2.1로 올린 뒤다. 넷째 행보다 압축 푼 크기가 11,533,209바이트 늘었다. `io/netty/` 아래 파일은 0개다.
여섯째 행은 그 뒤 main에 들어온 변경까지 합친 값이고(무엇이 얼마를 더했는지는 나눠 재지 않았다), 일곱째 행은 jsoup의 버전별 클래스 4개를
더한 뒤다(아래). 여덟째 행은 관리자 로그인의 패스키를 검사하는 `com.webauthn4j:webauthn4j-core` 0.31.11을 더한 뒤이고(2026-12-28),
이 라이브러리와 함께 들어온 Jackson CBOR의 파일 520개가 압축을 풀면 1,582,966바이트다. 0.32부터는 압축 푼 크기가 약 14MB인 암호 라이브러리
`bcprov`가 딸려 와 한도를 넘으므로, 자리를 만들기 전에는 올리지 않는다. 남은 여유가 약 2.9MB라 라이브러리를 더하기 전에는 이 표부터 다시 잰다.

**jsoup의 버전별 클래스만 루트에 담는 이유** (2026-12-27 직접 측정, 기준 커밋 `1ccd76d`): jsoup 1.24.1은 연결 코드가 두 벌이다. 기본 자리의
`UrlConnectionExecutor`는 시간 제한을 읽을 때마다 다시 세고, `META-INF/versions/11/`의 `HttpClientExecutor`(`java.net.http`)는 요청 하나의
전체 시간을 센다. jsoup은 `HttpClientExecutor`를 이름으로 찾아 있으면 쓴다(`RequestDispatch`의 바이트코드로 확인). 위 `exclude`로 이 폴더를
빼면 오류 없이 옛 코드로 돌고, 로컬과 CI의 테스트는 원래 JAR을 쓰므로 새 코드로 돌아 차이를 알아채지 못한다.

운영과 같은 구성의 JAR로 로컬 시험 서버를 읽어 잰 값이다(`UrlMetadataExtractor.safeConnect`, 요청 하나 5초).

| 시험 서버 | 담기 전 | 담고 합친 한도 10초를 둔 뒤 |
| --- | --- | --- |
| 응답을 아주 천천히 보냄 | 25.2초 | 5.0초 |
| 2초씩 끌며 다른 주소로 다섯 번 보냄 | 12.0초 | 10.0초 |

그래서 `extractJsoupVersionedClasses` 태스크가 그 폴더의 `org/` 아래 클래스 4개(압축 푼 크기 약 17KB)만 JAR 루트에 옮겨 담는다. 다른
라이브러리의 버전별 클래스는 계속 뺀다. 문제가 생기면 이 `from` 줄과 검사를 되돌리면 옛 코드로 돌아간다.

---

## AWS 초기 설정 (최초 1회)

> **스택 안 리소스를 만드는 아래 명령은 처음 만들 때의 기록이다. 다시 실행하지 않는다.** 2026-11-06부터 Lambda 설정·URL·호출 권한, EventBridge 룰, 알람, IAM 역할, 배포·백업 버킷은 비공개 저장소
> `link-sphere-infra`의 PR로 바꾼다(FE [`docs/DEPLOY.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/DEPLOY.md) "AWS 설정 코드화(CDK)"). 아래 `put-rule`·`put-targets`·`add-permission`·`put-role-policy`·`put-bucket-*`를
> 그대로 실행하면 코드와 실제가 달라져 다음 인프라 배포가 멈춘다. Lambda 메모리·타임아웃과 환경변수(비밀이 아닌 설정)도 2026-12-21부터 그 저장소의 PR로 바꾼다(README "Lambda 설정 바꾸기", 아래 4장).
> Lambda 코드·별칭·버전은 대상이 아니라 일반 배포에는 해당 없다.
>
> **쓰기와 Lambda 호출은 CloudShell에서 실행한다.** 로컬 키 `link-sphere-user`는 2026-11-06부터 조회 전용이다(사용자 결정).

### 1. GitHub Actions용 IAM 역할 (OIDC)

`deploy.yml`·`prod-alias-drift-check.yml`·`db-backup.yml`은 IAM 사용자의 영구 키가 아니라, GitHub OIDC로 맡는 역할
`link-sphere-be-deploy`로 AWS에 접근한다(2026-10-13 전환 — 그 전엔 `AWS_ACCESS_KEY_ID`/`SECRET` 시크릿).
job마다 임시 자격증명을 받아 기본 1시간 뒤 만료되므로 교체할 키가 없다.

- **신뢰 조건**: 제공자 `token.actions.githubusercontent.com`, `aud`=`sts.amazonaws.com`,
  `sub`=`repo:BAECHAN/link-sphere_BE_NEW:ref:refs/heads/main` — 이 레포 main 브랜치의 job만(push·수동 실행·예약 실행
  모두 해당). 다른 브랜치를 골라 수동 실행하면 역할을 못 맡아 실패한다.
- **역할 ARN**: 레포 Secret `AWS_ROLE_ARN`.
- **만든 방법**: 콘솔 CloudShell 스크립트로 OIDC 제공자와 FE·BE 역할을 함께 만들었다(스크립트 원문:
  [`docs/plans/2026-10-13-github-oidc-aws.md`](./plans/2026-10-13-github-oidc-aws.md) 부록 A — 여러 번 실행해도
  안전했지만, 지금은 이 역할이 `link-sphere-infra` 스택 안에 있어 권한을 그 저장소 PR로 바꾼다). 스크립트를 다시 돌리면 코드와 실제가 달라진다.
- **전제 — 도쿄 리전 STS 활성화**: IAM → Account settings → Security Token Service (STS) → Endpoints에서
  Asia Pacific (Tokyo)가 Active여야 한다. 꺼져 있으면 역할 맡기가 _"이 리전에서 STS가 활성화돼 있지 않다"_ (번역)
  에러로 실패한다 — 2026-10-13 FE 첫 전환 때 실제로 이걸로 실패해 켰다. AWS 문서는 _"기본으로 켜진 리전은 임시
  자격증명이 만들어지는 계정에서 그 리전의 STS 창구를 활성화해야 한다"_ (번역,
  [Manage AWS STS in an AWS Region](https://docs.aws.amazon.com/IAM/latest/UserGuide/id_credentials_temp_enable-regions.html))고
  쓴다. IAM 사용자의 신원 조회(`aws sts get-caller-identity`)는 임시 자격증명을 만들지 않아 이 설정과 무관하게 된다.

권한 정책(인라인 `deploy`):
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": ["s3:PutObject", "s3:GetObject"],
      "Resource": "arn:aws:s3:::link-sphere-lambda-deploy/*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "lambda:UpdateFunctionCode",
        "lambda:PublishVersion",
        "lambda:CreateAlias",
        "lambda:UpdateAlias",
        "lambda:GetAlias",
        "lambda:GetFunction",
        "lambda:GetFunctionConfiguration",
        "lambda:InvokeFunction",
        "lambda:GetFunctionUrlConfig",
        "lambda:ListVersionsByFunction"
      ],
      "Resource": [
        "arn:aws:lambda:ap-northeast-1:<계정 ID>:function:link-sphere-api",
        "arn:aws:lambda:ap-northeast-1:<계정 ID>:function:link-sphere-api:*"
      ]
    }
  ]
}
```

> ⚠️ **`lambda:InvokeFunction`은 2026-08-13 자동 승격 게이트 도입 시 추가됐다.**
> 그 이전엔 CI가 발행만 하고 사람이 로컬 자격증명으로 직접 호출했기 때문에 이
> 권한이 필요 없었다. `lambda:GetFunctionUrlConfig`(deploy.yml 마지막 "Function URL 출력"
> 스텝)와 `lambda:ListVersionsByFunction`(prod-alias-drift-check.yml)은 옛 IAM 사용자 정책
> 문서에서 빠져 있던 것을 OIDC 역할로 옮기면서 채웠다.

이 역할에는 백업용 인라인 정책 `db-backup`(백업 버킷 쓰기·`storage/` 목록 조회만, 13장)도 붙어 있다. `put-role-policy`는
같은 이름의 정책을 통째로 바꾸므로 정책을 고칠 때 이름을 헷갈리지 않는다.

### 2. S3 버킷 생성

```bash
aws s3 mb s3://link-sphere-lambda-deploy --region ap-northeast-1
```
- 퍼블릭 액세스: 모두 차단
- 버전 관리: 활성화 권장

### 3. Lambda 함수 생성

```bash
aws lambda create-function \
  --function-name link-sphere-api \
  --runtime java17 \
  --handler com.example.linksphere.LambdaHandler \
  --role arn:aws:iam::ACCOUNT_ID:role/service-role/link-sphere-api-role-qd2sz01l \
  --code S3Bucket=link-sphere-lambda-deploy,S3Key=initial.jar \
  --memory-size 2048 \
  --timeout 120 \
  --architectures arm64 \
  --snap-start ApplyOn=PublishedVersions
```

Lambda 실행 역할(`link-sphere-api-role-qd2sz01l`, 경로 `/service-role/`) 필요 권한:

- 로그 쓰기: 관리형 정책 `AWSLambdaBasicExecutionRole-...`(함수를 콘솔에서 만들 때 생긴 고객 관리형 정책)
- 메일 발송: 인라인 정책 `link-sphere-ses-send`(`ses:SendEmail`·`ses:SendRawEmail`, 9장)
- 자기 호출: 인라인 정책 `link-sphere-api-self-invoke`(`lambda:InvokeFunction`, 이 함수만)

> **메모리 2048MB인 이유**: Lambda는 메모리에 비례해 vCPU를 준다(1024MB ≈ 0.58 vCPU → 2048MB ≈ 1.15 vCPU). 콜드스타트 첫 요청은 클래스 로딩 위주의 CPU 바운드라 빨라질 것으로 기대해 올렸지만, 두 차례 측정이 서로 모순돼 **효과는 판단하지 못했다**([PERFORMANCE.md](./PERFORMANCE.md) 6장). 실사용 메모리는 460MB 수준이므로 메모리 자체가 목적이 아니다. 장애와 무관함이 확인됐고 Lambda 비용도 사실상 0이라 유지한다(같은 문서 8장, 청구액은 2026년 7월 1~25일의 1024MB 시절 값).

기존 함수의 메모리를 바꿀 때는 `link-sphere-infra`의 PR로 바꾸고 BE 배포를 한 번 실행한다(그 저장소 README "Lambda 설정 바꾸기"). 새 버전을 발행해야 스냅샷에 반영되므로 마지막 BE 배포가 필요하다.
2026-12-21 전에는 환경변수가 코드에 없어, 코드만 바꿔 배포하면 CloudFormation이 `$LATEST`의 환경변수를 모두 지웠다(2026-11-06 서울 시험 함수로 측정). 지금은 환경변수가 코드에 있어 예전 순서(CloudShell 변경 → 코드 맞춤 → `revert_drift`)를 쓰지 않는다. 운영에서 메모리를 PR로 바꿔 본 적은 아직 없다.

### 4. Lambda 환경변수 설정

환경변수는 콘솔에서 넣지 않고 비공개 저장소 `link-sphere-infra`의 코드(`lib/config.ts`의 `apiEnvironment`)에 적어 PR로 바꾼다(2026-12-21부터, 그 저장소 README "Lambda 설정 바꾸기"). 콘솔이나 CloudShell로 넣은 값은 다음 인프라 배포가 함수를 갱신할 때 지워진다(2026-12-21, 서울 시험 함수에 넣어 둔 가짜 환경변수가 지워지는 것을 확인). 바꾼 값이 `prod`에 닿으려면 BE 배포를 한 번 실행한다. DB 비밀번호와 외부 서비스 키 3개는 여기 두지 않고 Parameter Store에서 읽는다(아래 4-1).

지금 코드에 적힌 것은 아래 표의 `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`·`SUPABASE_BUCKET`·`SUPABASE_URL`·`APP_MAIL_FROM` 5개와 4-2의 `FIREBASE_*` 3개, 모두 8개다. 표의 나머지 3개는 설정돼 있지 않다. 더하려면 그 저장소의 코드와 가드 테스트의 이름 목록을 함께 고친다. `ORIGIN_VERIFY_SECRET`은 비밀값이라 코드에 적지 않는다. 켜려면 읽는 자리를 먼저 정해야 한다(정해진 것 없음).

| 키 | 설명 |
|----|------|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://...supabase.com:6543/postgres?prepareThreshold=0` |
| `SPRING_DATASOURCE_USERNAME` | Supabase DB 사용자명 |
| `SUPABASE_BUCKET` | Supabase 스토리지 버킷명 |
| `SUPABASE_URL` | `https://<project>.supabase.co` |
| `ORIGIN_VERIFY_SECRET` | CloudFront가 오리진 커스텀 헤더로 붙이는 값(§5-1 참고). 미설정 시 그 검사는 건너뛴다(fail-open) |
| `APP_MAIL_FROM` | SES에서 검증된 발신 주소(§9-1 참고). 현재 `noreply@linksphere.click`로 설정돼 있다(2026-09-29, 도메인 검증 완료 후) - 비어있으면 메일 발송을 건너뛴다(fail-open) |
| `APP_FRONTEND_URL` | 비밀번호 재설정·이메일 인증 링크에 쓸 프론트엔드 도메인. 댓글에 붙은 주소가 우리 글인지 가릴 때도 이 값의 호스트와 비교한다(`PostLinkParser`). 미리보기 봇용 OG HTML의 `og:url`(`<이 값>/post/<id>`)도 이 값으로 만든다(`PostOGService`). 커스텀 도메인(`linksphere.click`)이 `application.yml` 기본값에 이미 반영돼 있어(2026-09-29) 지금은 미설정이 정상이다 - 도메인이 다시 바뀌면 이 환경변수로 덮어쓴다 |
| `APP_CORS_ALLOWED_ORIGINS` | 회원 API의 CORS 허용 오리진 목록(쉼표 구분, 예: `https://a.com,https://b.com`). `application.yml`의 `app.cors.allowed-origins` 기본값에 사용자 사이트의 주소가 이미 반영돼 있어 지금은 미설정이 정상이다. 이 변수를 넣으면 목록 전체가 바뀌니 `www`가 붙은 주소까지 모두 적는다. 관리자 사이트는 적지 않는다 - 관리자 API(`/admin/**`, `/auth/admin/**`)는 아래 `APP_ADMIN_URL` 하나만 받는다(2026-12-29). `CorsOriginTest`가 기본값을 확인한다. **새 도메인을 붙일 때 이 목록에 추가하는 걸 빠뜨리면 브라우저가 로그인 요청 자체를 403 `Invalid CORS request`로 막는다** - 2026-09-29 `linksphere.click` 연결 때 실제로 겪은 장애, 원인 파악까지 시간이 걸렸다(에러가 CORS 문제라고 바로 드러나긴 했으나 어디에 도메인을 등록해야 하는지 소스를 찾아야 했음) |
| `APP_ADMIN_URL` | 관리자 사이트의 주소. 관리자 API는 이 주소의 화면에서 온 요청만 받고, 패스키도 이 주소에 묶인다. `application.yml` 기본값이 `https://admin.linksphere.click`이라 운영에서는 넣지 않는다. 바꾸면 등록한 패스키를 쓸 수 없다. 로컬에서 관리자 사이트를 붙일 때만 `http://localhost:31120`처럼 넣는다. 넣지 않으면 로컬 관리자 화면의 로그인이 403 `Invalid CORS request`로 막힌다 |
| `APP_ADMIN_NETWORK_RESTRICTION` | 허용한 주소에서만 관리자 로그인을 받을지. 기본값이 `true`라 운영에서는 넣지 않는다. CloudFront를 거치지 않는 로컬은 주소를 알 수 없어 모두 막히므로 `false`를 넣는다 |

> Spring Boot는 `SPRING_DATASOURCE_URL` → `spring.datasource.url` 형식으로 환경변수를 자동 바인딩한다.
> `APP_MAIL_FROM`/`APP_FRONTEND_URL`도 같은 규칙으로 각각 `app.mail.from`/`app.frontend.url`에 매핑된다.
> `APP_CORS_ALLOWED_ORIGINS`처럼 `List<String>` 타입 속성(`app.cors.allowed-origins`)은 Spring Boot의
> relaxed binding이 쉼표로 구분된 값 하나를 리스트로 변환해준다 - 배열 인덱스 문법(`_0`, `_1`) 없이도 된다.
>
> DB 연결의 TLS는 URL이 아니라 `LambdaHandler`의 기동 인자(`--spring.datasource.hikari.data-source-properties.sslmode=require`)가
> 강제한다. 로컬·테스트에는 걸리지 않는다. 배포 직후 `/actuator/health`가 `UP`인지 보는 이유 중 하나다(`docs/DATA-PROTECTION.md` §5-3).

#### 4-1. 비밀값 4개는 Parameter Store에서 읽는다 (2026-12-20)

DB 비밀번호와 외부 서비스 키 3개는 환경변수가 아니라 AWS Systems Manager Parameter Store에 암호화 값(SecureString)으로 둔다. Parameter
Store는 설정값에 이름표를 붙여 맡겨 두는 AWS의 보관함이다. Lambda가 시작할 때 `LambdaParameters`가 네 개를 한 번에 읽어 Spring 속성으로
넣는다. 옮긴 이유와 견준 대안은 `docs/plans/2026-12-19-secrets-config-placement.md`에 있다.

**AWS가 비밀에 권하는 자리는 Secrets Manager이고, 여기서는 비용 때문에 Parameter Store를 쓴다(2026-12-19 사용자 결정).** Lambda 문서는
_"보안을 높이려면 데이터베이스 자격증명과 API 키·인증 토큰 같은 민감한 정보는 환경변수 대신 AWS Secrets Manager에 두기를 권한다"_ (번역,
[AWS Lambda 환경변수 문서](https://docs.aws.amazon.com/lambda/latest/dg/configuration-envvars.html))고 적는다. Parameter Store 문서도
_"데이터베이스 자격증명, API 키, 토큰 같은 비밀에는 자동 교체와 리전 간 복제 같은 전용 보안 기능을 갖춘 AWS Secrets Manager를 권한다"_
(번역, [AWS Systems Manager Parameter Store 문서](https://docs.aws.amazon.com/systems-manager/latest/userguide/systems-manager-parameter-store.html))고
적는다.

| | Secrets Manager (AWS 권장) | Parameter Store 암호화 값 (지금) |
| --- | --- | --- |
| 요금 | 비밀 하나에 월 $0.40([요금표](https://aws.amazon.com/secrets-manager/pricing/)의 계산 예시). 값 넷을 한 비밀에 묶으면 월 $0.40, 따로 두면 월 $1.60(계산값) | 표준 파라미터는 추가 요금 없음([요금표](https://aws.amazon.com/systems-manager/pricing/)) |
| 자동 교체·리전 간 복제 | 있음(위 인용) | 없음. 값은 손으로 바꾼다(아래 "값을 바꿀 때") |
| 저장할 때 암호화, 읽기 권한을 역할로 제한 | 됨 | 됨(SecureString, 아래 "읽을 수 있는 주체") |
| 앱에 더하는 SDK 크기(압축 푼 크기) | 2,535,514바이트(`software.amazon.awssdk:secretsmanager` 2.59.11을 받아 같은 방법으로 잼, 2026-12-20. 앱에 넣어 보지는 않음) | 19,175,314바이트(위 "Shadow JAR에서 spring.factories를 append하는 이유" 절의 크기 표 아래 설명) |

이 프로젝트는 비용을 가장 적게 쓰는 쪽을 기본으로 두어 무료인 Parameter Store를 골랐다. 환경변수에 두던 때보다 나아진 점(암호화해 저장,
함수 설정 조회로는 값이 보이지 않음)은 두 보관함이 같고, 포기한 것은 자동 교체와 리전 간 복제, 그리고 더 작은 SDK다. 자동 교체가 필요해지거나
앱 크기 여유(같은 크기 표, 지금 약 11.2MB)가 모자라면 Secrets Manager로 옮기는 것을 다시 본다.

```mermaid
flowchart LR
  ps["Parameter Store<br/>/link-sphere-api/… 4개 (암호화)"] -->|"시작할 때 한 번<br/>GetParameters"| lp["LambdaParameters"]
  lp -->|"System.setProperty"| spring["Spring 속성"]
  spring --> snap["SnapStart 스냅샷<br/>(값이 함께 담긴다)"]
  lp -.->|"값이 없거나 읽지 못함"| fail["시작 실패<br/>배포가 멈추고 prod는 이전 버전"]
```

| Parameter Store 이름 | Spring 속성 | 값 |
| --- | --- | --- |
| `/link-sphere-api/spring.datasource.password` | `spring.datasource.password` | Supabase DB 비밀번호 |
| `/link-sphere-api/gemini.api.key` | `gemini.api.key` | Gemini API 키 |
| `/link-sphere-api/youtube.api.key` | `youtube.api.key` | YouTube Data API v3 키(영상 설명 추출용, `docs/AI-ASYNC-PROCESSING.md` §5.7) |
| `/link-sphere-api/supabase.key` | `supabase.key` | Supabase service role key |

- **이름**: `/<함수 이름>/<Spring 속성 이름>`이다. 함수 이름은 Lambda가 주는 환경변수 `AWS_LAMBDA_FUNCTION_NAME`에서 읽는다.
- **읽는 때**: `LambdaHandler`의 init에서 Spring을 띄우기 전에 한 번 읽는다. 요청을 처리할 때는 읽지 않는다. 한 번의 시도는 3초에 끊고,
  다시 시도해도 3번·10초를 넘기지 않는다(`LambdaParameters.client`).
- **값이 없거나 읽지 못하면**: 빠진 이름만 적은 예외로 시작이 실패한다. 환경변수나 다른 값으로 대신하지 않는다. 예외와 로그에 값은
  적지 않고, 읽으면 `Loaded 4 parameters from Parameter Store` 한 줄을 남긴다.
- **읽을 수 있는 주체**: infra 코드가 `/link-sphere-api/*` 읽기를 준 것은 앱 실행 역할 하나다(`ssm:GetParameters`, 비공개 저장소
  `link-sphere-infra`의 `lib/baseline-stack.ts`). 그 밖에 AWS 콘솔에 로그인한 관리자 계정이 읽고 쓴다(값을 처음 넣을 때와 아래 "값을 바꿀
  때"가 CloudShell에서 이 권한을 쓴다). 로컬 키 `link-sphere-user`로는 값도 이름 목록도 거부된다(2026-12-20 `AccessDeniedException` 확인).
- **환경변수에는 비밀값이 없다(2026-12-21부터)**: 환경변수를 `link-sphere-infra` 코드에 적은 배포가 `$LATEST`에 남아 있던 같은 값 4개
  (`SPRING_DATASOURCE_PASSWORD`·`GEMINI_API_KEY`·`YOUTUBE_API_KEY`·`SUPABASE_KEY`)를 지웠고, 그 뒤 첫 배포의 버전 273부터 환경변수는 비밀이 아닌
  설정뿐이다(5개, 282부터 4-2의 3개를 더해 8개). 그 앞에 발행한 버전(272 이하)의 설정에는 값이 남아 있었지만 2026-12-23에 모두 지웠다(위 계획 Phase 4, 앞당겨 실행).
  옮기는 동안(버전 270~272)에는 환경변수에도 같은 값이 있었지만 앱은 쓰지 않았다. Spring Boot는 속성을 읽는 순서에서 OS 환경변수 다음에 Java 시스템 프로퍼티를 두고
  _"뒤에 오는 속성 소스가 앞에서 정한 값을 덮어쓸 수 있다"_ (번역,
  [Spring Boot 3.5 Externalized Configuration](https://docs.spring.io/spring-boot/3.5/reference/features/external-config.html))고 적는다.
  로컬에서 환경변수에 틀린 DB 비밀번호를 준 채 Lambda 대상을 띄워도 Parameter Store의 값으로 DB에 붙었고, 거꾸로 Parameter Store에 틀린
  값을 넣으면 `password authentication failed`로 뜨지 못했다(2026-12-20, `serving-path` 하네스를 잠깐 고쳐 직접 실행).
- **로컬과 테스트**: `LambdaHandler`를 거치지 않아 Parameter Store를 부르지 않는다. 지금처럼 로컬 비밀 설정 파일(아래 "로컬 개발 환경")과
  테스트 설정을 쓴다. PR 검사 `serving-path`의 Lambda 대상만 가짜 Parameter Store에서 읽는다(`docs/CI-CHECK-GATE.md` §4.3).

**값을 바꿀 때.** Parameter Store만 고쳐서는 운영에 적용되지 않는다. 값이 스냅샷에 담겨 있어 새 버전을 만들어야 한다.

1. CloudShell에서 값을 바꾼다. 첫 줄을 실행한 뒤 값을 붙여 넣고 Enter를 누른다. 화면에는 아무것도 보이지 않고 명령 기록에도 값이
   남지 않는다(값은 셸 변수로 넘어가, 둘째 줄이 도는 동안에만 그 CloudShell 안의 프로세스 인자에 있다). `--name`은 위 표에서 고른다.

   ```bash
   read -rs VALUE
   aws ssm put-parameter --region ap-northeast-1 --name /link-sphere-api/gemini.api.key --type SecureString --overwrite --value "$VALUE" --query Version --output text
   unset VALUE
   ```

   숫자(그 값의 새 버전 번호)가 나오면 바뀐 것이다. 이 명령으로 값을 바꿔 보지는 않았다. 처음 넣을 때는 `link-sphere-infra`의
   `scripts/copy-secrets-to-parameters.py`를 썼다.
2. BE 배포를 실행한다("GitHub Actions 수동 재실행"). 배포 로그의 `Published version`이 이전보다 큰지 본다. AWS 문서는 _"함수의 설정과
   코드가 마지막 버전 뒤로 바뀌지 않았으면 버전을 발행하지 않는다"_ (번역,
   [PublishVersion](https://docs.aws.amazon.com/lambda/latest/api/API_PublishVersion.html))고 적는다. 배포 워크플로는 매번 JAR을 새 이름으로
   올려 `update-function-code`를 부르고, 2026-12-19에 내용이 같은 JAR을 세 번 배포했을 때도 버전 264·265·266이 따로 만들어졌다(코드 해시가
   같은 것을 `list-versions-by-function`으로 직접 조회). 값만 바꾼 배포로 확인한 것은 아니라서 번호를 본다.
3. 새 버전이 `prod`로 승격되면 CloudWatch 로그에서 `Loaded 4 parameters from Parameter Store`를 확인한다.

DB 비밀번호처럼 상대 서비스의 값도 함께 바뀌는 경우, 새 버전이 승격될 때까지 지금 버전은 옛 값으로 연결한다(환경변수에 둘 때도 값이
버전에 묶여 같았다. 겪어 보지는 않았다).

**시작에 실패하면.**

| 때 | 무슨 일이 생기나 | 복구 |
| --- | --- | --- |
| 새 버전을 배포할 때 | 스냅샷을 만들려고 init이 돌다 실패한다. 배포가 12번(스냅샷 대기)이나 13번(연속 호출 검증)에서 멈추고 `prod`는 이전 버전을 그대로 가리킨다 | CloudWatch 로그의 예외 문구(빠진 이름, 권한 거부, 시간 초과)로 원인을 고치고 BE 배포를 다시 실행한다 |
| 이미 도는 버전 | 값이 스냅샷에 있어 Parameter Store가 잠시 응답하지 않아도 요청은 처리한다. AWS가 스냅샷을 다시 만들 때는 init이 다시 돌아 Parameter Store를 읽는다 | 원인을 고치고 BE 배포를 다시 실행해 새 버전을 올린다 |

AWS 문서는 스냅샷을 다시 만드는 경우를 이렇게 적는다.

> `Inactive` 상태는 Lambda가 소프트웨어 업데이트를 적용하려고 함수 스냅샷을 주기적으로 다시 만들 때 생길 수 있다. 이때 함수가 초기화에
> 실패하면 함수는 `Inactive` 상태가 될 수 있다. (번역)
>
> — AWS Lambda, "Activating and managing Lambda SnapStart", https://docs.aws.amazon.com/lambda/latest/dg/snapstart-activate.html

그래서 파라미터나 앱 역할의 읽기 권한을 지우면 당장은 멀쩡하다가 스냅샷이 다시 만들어질 때 멈출 수 있다. 지우기 전에 이 절부터 고친다.
그 상태에서 저절로 복구되는지는 같은 문서에 없고, 표의 두 실패 모두 운영에서 일으켜 보지 않았다. 로컬에서는 가짜 Parameter Store에서 값
하나를 빼거나 주소를 주지 않으면 Lambda 대상이 뜨지 못하는 것을 확인했다(2026-12-20, `GATE=1 ./scripts/serving-path-experiment/run.sh`).

**알아채는 길.** 배포 중 실패는 배포 워크플로가 실패로 끝난다. 도는 버전이 멈추면 알람 `link-sphere-api-no-invocations`가 약 15분 안에
메일을 보낸다(2026-12-23, infra 이슈 61). 깨우기 신호(6장)가 5분마다 오는데도 15분 동안 실행 기록이 없으면 울린다. 기존 `Errors` 알람
(`link-sphere-api-errors`)으로는 못 잡을 가능성이 크다 — _"요청 거절과 그 밖의 호출 오류는 Invocations에도 Errors에도 세지 않는다"_ (번역,
[지표 정의](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html)). 실제로 멈춘 함수에서 울리는지는 운영을 일부러 멈출 수 없어
보지 못했고, 깨우기 규칙이 꺼진 서울 시험 단계에서 "기록 없음 → 울림"까지만 확인했다. 알람 설명과 울렸을 때 먼저 볼 것은
`docs/TRAFFIC-MANAGEMENT.md` 8-2 "멈춤 알람". FE 저장소의 업타임 검사(`uptime-check.yml`, `/api/actuator/health`가 응답하지 않으면 `uptime` 라벨 이슈)도
그대로 돈다.

#### 4-2. Firebase에 키 없이 인증한다 (2026-12-21)

푸시 알림(FCM)을 보내려면 서버가 Google에 "나는 이 Firebase 프로젝트의 서버다"라고 증명해야 한다. 전에는 그 증명에 서비스 계정 키
파일을 썼고, 배포할 때 GitHub Secret에서 꺼내 JAR에 담았다. 지금 운영은 Lambda가 이미 가진 AWS 역할의 신분으로 증명한다. 이 방식을
Workload Identity Federation(다른 클라우드의 신분을 Google이 받아 주는 방식)이라 부른다. 옮긴 이유는
`docs/plans/2026-12-19-secrets-config-placement.md`의 Context에 있다.

**2026-12-21에 운영에서 켰고, JAR에는 키 파일을 담지 않는다.** 키 파일은 로컬 개발에서만 쓴다. 옛 키는 2026-12-23에 Google에서 지웠고
같은 날 GitHub Secret `FIREBASE_SERVICE_ACCOUNT_JSON`도 지웠다. 로컬에서 알림까지 시험하려면 새 키를 발급한다(`README.md` "시작하기"). 로컬에서 만든 JAR에도 들어가지 않게
`shadowJar`가 빼고 `verifyShadowJar`가 확인한다.

```mermaid
sequenceDiagram
  participant L as "Lambda(앱)"
  participant G as "Google 토큰 교환<br/>sts.googleapis.com"
  participant I as "Google 서비스 계정 가장<br/>iamcredentials.googleapis.com"
  participant F as "FCM"
  L->>L: "① AWS 임시 자격증명으로<br/>'나는 이 역할이다' 요청에 서명"
  L->>G: "② 서명한 요청을 내고 토큰 교환"
  G-->>L: "짧은 토큰"
  L->>I: "③ 그 토큰으로 Firebase 서비스 계정을<br/>빌려 쓴 토큰 요청"
  I-->>L: "서비스 계정 토큰"
  L->>F: "알림 발송"
```

| 환경변수 | Spring 속성 | 값 |
| --- | --- | --- |
| `FIREBASE_WORKLOAD_IDENTITY_AUDIENCE` | `firebase.workload-identity.audience` | 연결 대상. Google에 등록한 창구(워크로드 아이덴티티 풀의 AWS 공급자)를 가리키는 문자열이다. **이 값이 있으면 켜진다** |
| `FIREBASE_WORKLOAD_IDENTITY_SERVICE_ACCOUNT_EMAIL` | `firebase.workload-identity.service-account-email` | 빌려 쓸 Firebase 서비스 계정의 이메일 |
| `FIREBASE_PROJECT_ID` | `firebase.project-id` | Firebase 프로젝트 ID. 키 파일이 있으면 Firebase 라이브러리가 거기서 읽지만, 키가 없으니 직접 준다 |

세 값은 비밀이 아닌 식별자라 다른 설정처럼 `link-sphere-infra`의 `apiEnvironment`에 적는다. 이 저장소는 공개라 실제 값은 여기 적지 않는다.

- **고르는 규칙**: 연결 대상이 있으면 키 없이 인증하고, 키 파일이 있어도 읽지 않는다(운영). 연결 대상이 없으면 키 파일을 읽고, 파일도
  없으면 알림을 끈다(로컬)(`FcmConfig.firebaseOptions`). 어느 쪽을 썼는지는 시작 로그에 남는다. 키 없이 인증하면
  `[FCM] Using workload identity federation (no service account key)`, 키 파일이면 `[FCM] Loaded credentials from file: …`이다.
- **연결 대상만 있고 나머지가 비면**: 빠진 속성 이름을 적은 예외로 시작이 실패한다. 배포가 승격 전에 멈추고 `prod`는 이전 버전을 유지한다
  (4-1 "시작에 실패하면"의 첫 행과 같다). 테스트가 본 것은 예외를 던지는 데까지다(`FcmConfigTest`). 배포가 멈추는 것은 4-1의 표처럼
  일으켜 보지 않았다.
- **인증이 실패하면 키로 돌아가지 않는다**: 알림만 가지 않고 댓글 뒤처리의 나머지 작업은 계속한다(`FcmService.sendToUser`). 조용히 키로
  돌아가면 운영이 무엇으로 인증하는지 알 수 없어서 넣지 않았다(계획 "키 없는 인증을 시험하는 동안"). 이때 발송은 예외가 아니라 실패
  건수로 돌아온다. 로그에는 `[FCM] Sent to userId: … — success: 0, fail: N`에 이어 경고
  `[FCM] Send failed for a reason other than an invalid token — userId: …, count: N`이 한 번 남고, 그 줄에 붙은 예외의 `Caused by`에
  Google이 거절한 이유가 있다(가짜 응답으로 거절시켰을 때는 `OAuthException: Error code invalid_target: …`). 실패한 기기가 여럿이어도
  첫 건의 예외만 붙인다. 기기 토큰이 무효라는 오류(`UNREGISTERED`·`INVALID_ARGUMENT`)로 분류되지 않아 저장된 기기 토큰은 지워지지
  않는다(2026-12-21, 토큰 교환을 가짜 응답으로 거절시켜 확인. `AwsWorkloadIdentityTest`와 `FcmServiceTest`가 고정한다). 잰 것은 토큰
  교환이 400으로 거절된 경우 하나다. AWS 자격증명을 읽지 못한 경우, 서비스 계정을 빌리는 단계에서 거절된 경우, 시간 초과는 재지 않았다.
  이 경고는 키 없는 인증에만 딸린 것이 아니다. 응답 안에 담겨 돌아온 실패 가운데 기기 토큰 무효가 아닌 것이 있으면 남는다. 예외로
  던져진 실패는 지금처럼 `[FCM] Failed to send notification to userId: …` ERROR 줄로 남는다.
- **AWS 자격증명을 읽는 때**: 시작할 때가 아니라 Google 토큰을 받을 때마다 AWS SDK에 기본 순서로 다시 묻는다(`AwsWorkloadIdentity`). Lambda의
  자격증명은 임시라 SnapStart 스냅샷에 담아 두면 복원 뒤에는 만료된 값이 된다(운영에서 본 범위는 아래 "확인한 것과 못 한 것").
  Google 인증 라이브러리의 기본 경로는 환경변수와 EC2 메타데이터에서만 AWS 자격증명을 찾아서(google-auth-library-oauth2-http 1.57.0
  `InternalAwsSecurityCredentialsSupplier`), SDK가 읽은 값을 직접 넘긴다.
- **되돌릴 때**: 환경변수에서 연결 대상만 지우면 읽을 키 파일이 없어 알림이 꺼진다. 키 파일로 인증하는 버전은 281까지다. 그 버전은 JAR에
  키가 들어 있고 환경변수에 연결 대상이 없다. 급하면 `prod`를 281로 옮긴다(아래 "수동 개입"의 명령). 키를 2026-12-23에 Google에서 지워서 이
  버전으로는 알림이 가지 않는다. 키 없는 방식이 고장 나면 아래 등록을 고치거나 새 키를 발급해야 한다. 이 되돌리기는 해 보지 않았다.

**Google 쪽에 등록한 것(2026-12-21, 사용자가 Cloud Shell에서 실행).** 새 프로젝트로 옮기거나 등록을 잃었을 때 다시 쓴다. 값은 자리표시자다.

```bash
PROJECT_ID="<Firebase 프로젝트 ID>"
AWS_ACCOUNT_ID="<AWS 계정 ID 12자리>"
SA_EMAIL="<firebase-adminsdk-로 시작하는 서비스 계정 이메일>"
POOL_ID="aws-lambda"
PROVIDER_ID="link-sphere-api"
ROLE_NAME="<Lambda 실행 역할 이름. 경로 /service-role/은 빼고 적는다>"
gcloud config set project "$PROJECT_ID"

# 1. 필요한 API를 켠다
gcloud services enable iam.googleapis.com cloudresourcemanager.googleapis.com \
  iamcredentials.googleapis.com sts.googleapis.com

# 2. 연결 풀(외부 신분을 받아 주는 창구 묶음)과 우리 AWS 계정의 신분만 받는 공급자를 만든다
gcloud iam workload-identity-pools create "$POOL_ID" --location="global" --display-name="AWS Lambda"
gcloud iam workload-identity-pools providers create-aws "$PROVIDER_ID" --location="global" \
  --workload-identity-pool="$POOL_ID" --account-id="$AWS_ACCOUNT_ID"

# 3. 그 역할 하나에만 Firebase 서비스 계정을 빌려 쓰게 한다
PROJECT_NUMBER=$(gcloud projects describe "$PROJECT_ID" --format="value(projectNumber)")
gcloud iam service-accounts add-iam-policy-binding "$SA_EMAIL" --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$POOL_ID/attribute.aws_role/arn:aws:sts::$AWS_ACCOUNT_ID:assumed-role/$ROLE_NAME"

# 4. FIREBASE_WORKLOAD_IDENTITY_AUDIENCE에 넣을 값
echo "//iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$POOL_ID/providers/$PROVIDER_ID"
```

- **역할 값의 꼴**: 공급자에 속성 매핑을 적지 않으면 `attribute.aws_role`은 `arn:aws:sts::<계정>:assumed-role/<역할 이름>`이 된다(gcloud
  `providers create-aws` 설명서를 조회 도구가 옮겨 준 원문, 재인용). 우리 역할은 경로가 `/service-role/`인데, 이 명령대로
  경로 없이 안내했고 운영 발송이 성공해 값에 경로가 끼지 않는 것으로 본다(Google이 받은 값을 직접 보지는 않았다).
- **서비스 계정을 빌려 쓰는 이유**: [Google Cloud IAM 문서](https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-other-clouds)는
  자원에 직접 권한을 주는 쪽을 권하고, API에 제약이 있으면 빌려 쓰기를 쓰라고 적는다(재인용. 문서 앞쪽 약 60%만 읽었다). FCM은 직접 권한을
  줄 수 있는 [서비스 목록](https://docs.cloud.google.com/iam/docs/federated-identity-supported-services)에서 찾지 못해 빌려 쓰기를 골랐다(목록의
  앞쪽 절반은 원문으로, 나머지는 요약으로만 확인했다).

**확인한 것과 못 한 것.** 자동 테스트는 서명한 요청에 세션 토큰과 연결 대상이 담기는지, 토큰 교환과 서비스 계정 가장 두 주소로 차례로
나가는지(가짜 응답), 토큰 교환이 거절될 때 발송이 어떻게 실패하고 로그에 무엇이 남는지, 위의 고르는 규칙을 본다(`AwsWorkloadIdentityTest`,
`FcmServiceTest`, `FcmConfigTest`). Google과 실제로 토큰을 바꾸는 것은 자동 테스트로 볼 수 없어 운영에서 확인했다. 2026-12-21에 버전 282의
실행 환경이 SnapStart 스냅샷에서 복원된 뒤(`RESTORE_START`) 시험 댓글 알림을 `success: 1`로 보냈다. 스냅샷을 만든 지 약 3분 뒤라, 스냅샷을
만들 때의 AWS 자격증명이 만료된 뒤에도 되는지는 이 시험으로 알 수 없어 두 번 더 봤다. 2026-12-22에 버전 297은 스냅샷을 만든 지 약 19시간 54분 뒤,
2026-12-23에 버전 302(AWS SDK 2.61.4)는 약 17시간 44분 뒤 복원돼 알림을 보냈다(둘 다 `success: 2, fail: 0`). Lambda 자격증명이 몇 시간짜리인지는
AWS 문서에서 찾지 못했다.

### 5. Function URL 생성

> **지금 프로덕션은 이미 `AuthType: AWS_IAM` + CloudFront OAC 상태다** (2026-09-29
> 적용 완료 — `aws lambda get-function-url-config`로 실측, `docs/plans/2026-09-28-auth-hardening.md`
> Phase 7). 아래 5·5-1은 **신규 환경을 처음부터 구축할 때 따라갈 절차**로 정리해둔
> 것이다 — 지금 새로 환경을 만드는 상황이 아니라면 참고만 하고, 실제 상태는 이
> 문서 서술을 믿지 말고 반드시
> `aws lambda get-function-url-config --function-name link-sphere-api --qualifier prod`로
> 직접 확인한다(이 문서가 과거 한 번 실제 상태와 다른 "적용 완료" 표기를 갖고
> 있었던 사고 사례가 있다, 아래 5-1 "Phase 0 관련 정정" 참고).

```bash
# prod alias에 Function URL 생성 (AWS_IAM — 직접 호출엔 IAM 인가가 필요하다)
aws lambda create-function-url-config \
  --function-name link-sphere-api \
  --qualifier prod \
  --auth-type AWS_IAM
```

이 상태만으로는 아직 아무도(CloudFront조차) 이 Function URL을 호출할 수 없다 —
5-1에서 CloudFront 서비스 프린시펄에 호출 권한을 주고 OAC를 연결해야 실제로
트래픽을 받는다.

#### 5-1. Function URL 직접 호출 완전 차단 (CloudFront OAC) — 적용 완료 (2026-09-29)

Function URL이 `AWS_IAM`이고 CloudFront 오리진에 Origin Access Control(OAC,
`link-sphere-api-lambda-oac`)이 연결돼 있어, CloudFront를 거치지 않고 직접
두드리면 Lambda의 IAM 인가 단계에서 즉시 403을 받는다(WAF 경유 없이도 차단 —
WAF보다 앞단에서 막히므로 §2 WAF와는 독립적인 방어선이다).

**전환 전 체크리스트였음 — 이미 반영 완료, 재구축 시에도 그대로 확인**:

- [x] FE가 `Authorization` 대신 `X-Access-Token` 헤더로 토큰을 보내는지 확인
  (OAC `SigningBehavior: Always`가 `Authorization`을 CloudFront 자신의 SigV4
  서명으로 덮어쓴다)
- [x] FE의 모든 POST/PUT/PATCH/DELETE(로그인·글쓰기·댓글·multipart 업로드 포함)가
  본문의 SHA256을 계산해 `x-amz-content-sha256` 헤더로 보내는지 확인 — [AWS 공식
  문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-lambda.html)에
  따르면 CloudFront는 바디를 오리진으로 스트리밍만 할 뿐 이 해시를 대신 계산해주지
  않는다 — Lambda는 서명되지 않은 페이로드(unsigned payload)를 지원하지 않으므로
  헤더가 없는 요청은 이 단계에서 거절된다
- [x] 본문 있는 DELETE를 만들지 않는다 — 2026-11-02 운영에서 직접 확인했다. 본문 있는 DELETE는 올바른
  `x-amz-content-sha256`을 넣어도 `403 The request signature we calculated does not match`로 막혀 Lambda에 닿지 못했다.
  본문 없는 DELETE와 본문 있는 POST·PATCH는 통과했다. 위 AWS 문서도 본문 해시를 PUT·POST 요청으로만 설명한다. 그래서
  회원 탈퇴(비밀번호 본문)와 FCM 토큰 해제를 `POST /auth/account/deletion`·`POST /fcm/token/deletion`으로
  옮겼다. `ControllerSignatureRulesTest`가 `@DeleteMapping`의 `@RequestBody`를 막는다

신규 구축 절차(이미 적용된 지금 환경을 다시 만들 때만 필요):

```bash
# 1. CloudFront에 Function URL 호출 권한 부여 (공식 문서: 두 액션 모두 필요 -
#    https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-lambda.html)
aws lambda add-permission --function-name link-sphere-api --qualifier prod \
  --statement-id AllowCloudFrontServicePrincipal \
  --action lambda:InvokeFunctionUrl --principal cloudfront.amazonaws.com \
  --source-arn arn:aws:cloudfront::<account-id>:distribution/<distribution-id>

aws lambda add-permission --function-name link-sphere-api --qualifier prod \
  --statement-id AllowCloudFrontServicePrincipalInvokeFunction \
  --action lambda:InvokeFunction --principal cloudfront.amazonaws.com \
  --source-arn arn:aws:cloudfront::<account-id>:distribution/<distribution-id>

# 2. OAC 생성 (SigningBehavior=always 권장값)
aws cloudfront create-origin-access-control --origin-access-control-config \
  Name=link-sphere-api-lambda-oac,SigningProtocol=sigv4,SigningBehavior=always,OriginAccessControlOriginType=lambda

# 3. CloudFront 콘솔(또는 get-distribution-config → OriginAccessControlId 채워서
#    update-distribution) → 이 오리진(Function URL)의 Origin access control에 위에서
#    만든 OAC 연결

# 4. Function URL은 5장에서 이미 AWS_IAM으로 생성했으므로 별도 전환이 필요 없다.
#    (NONE으로 만들어진 기존 환경을 전환하는 경우에만:
#    aws lambda update-function-url-config --function-name link-sphere-api \
#      --qualifier prod --auth-type AWS_IAM)
```

**현재 Lambda 리소스 정책에 남아있는 statement**(`aws lambda get-policy
--function-name link-sphere-api --qualifier prod` 실측, 2026-12-19):

| Sid | Action | Principal | 비고 |
|-----|--------|-----------|------|
| `AllowCloudFrontServicePrincipal` / `AllowCloudFrontServicePrincipalInvokeFunction` | `lambda:InvokeFunctionUrl` / `lambda:InvokeFunction` | `cloudfront.amazonaws.com` | `source-arn`이 배포된 distribution(`E1ZZPXFS3GSVZ6`)으로 제한 |
| `EventBridgeWarmup` / `EventBridgeFeedCrawl` | `lambda:InvokeFunction` | `events.amazonaws.com` | 6장·8장 EventBridge 룰 전용 |

누구나 호출할 수 있던 권한 2개(`FunctionURLAllowInvokeAction`, `FunctionURLAllowPublicAccess2`)는
2026-12-19에 지웠다(link-sphere-infra #58).

**롤백**: `AuthType`만 `NONE`으로 바꾸면 안 된다. 공개 호출 권한이 없어 CloudFront를 거친 요청까지 막힌다.
권한 2개를 먼저 더하고 `AuthType`을 바꾼다. 명령과 순서는 `docs/LAMBDA-CONFIG-ROLLBACK.md`
"Function URL AuthType / CloudFront OAC 롤백"에 있다.

**Phase 0(오리진 시크릿 헤더, `FunctionUrlOriginGuard.kt`) 관련 정정**: 이 문서는
한때 Phase 0가 "적용 완료"라고 적어뒀으나, Phase 7 작업 중 직접 조회해보니
`ORIGIN_VERIFY_SECRET` 환경변수가 실제로는 설정된 적이 없었다(fail-open 상태로
계속 공개돼 있었음, `AuthType: NONE`·CloudFront에 `CustomHeaders` 없음을 CLI로
확인) — 표기 오류였다. 위 5-1의 OAC 전환이 2026-09-29 완료되면서 이 임시 잠금은
실질적으로 대체됐다 — `ORIGIN_VERIFY_SECRET`은 지금도 미설정 상태로 남아
`FunctionUrlOriginGuard`는 계속 fail-open(항상 통과)이지만, CloudFront 없이
Function URL을 직접 두드리는 시도는 그보다 앞단인 Lambda IAM 인가 단계에서
이미 403으로 막힌다. `FunctionUrlOriginGuard.kt` 코드 자체는 유지하되(제거는
별도 판단), 새로 `ORIGIN_VERIFY_SECRET`을 설정할 필요는 없다.

#### 5-2. 실제 요청자 IP 전달 (CloudFront-Viewer-Address) — 적용 완료, 별도 설정 불필요

로그인 실패·가입 레이트리밋(`RateLimitService`, `ClientIPResolver.kt`)이 IP별 버킷을
나누려면 오리진(Lambda)이 실제 요청자 IP를 알아야 한다.

> **정정(2026-09-29)**: 이 절은 한때 `CloudFront-Viewer-Address`를 오리진 요청
> 정책의 헤더 목록에 명시적으로 추가해야 한다고 적어뒀으나 틀렸다. 실제 `/api/*`
> 오리진 요청 정책은 **관리형** `Managed-AllViewerExceptHostHeader`
> (ID `b689b0a8-53d0-40ab-baf2-68738e2966ac`, `aws cloudfront get-distribution-config`로
> 확인)이고, AWS 공식 문서(docs.aws.amazon.com)를 재확인한 결과 이 관리형 정책
> 자체가 device type·viewer location 헤더 전체를 이미 포함하며
> `CloudFront-Viewer-Address`도 거기 포함된다. 관리형 정책은 헤더 목록을 편집할
> 수도 없다 — 즉 **이 정책을 쓰는 이상 아무 설정도 하지 않아도 자동으로 전달된다.**

- 값 형식은 `ip:port`다. [AWS 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html)에는 IPv4 예만
  있고 IPv6 표기는 적혀 있지 않다(2026-12-29 확인). `ClientIPResolver`는 IPv6을 대괄호로 감쌌든(`[2001:db8::1]:port`) 아니든
  (`2001:db8::1:port`) 포트만 잘라낸다.
- 헤더가 없으면(합성 이벤트 등 CloudFront를 거치지 않은 호출) `ClientIPResolver`가
  `null`을 반환하고 `RateLimitService`는 그 축의 레이트리밋만 건너뛴다(fail-open
  원칙) — 헤더 누락으로 로그인·가입 자체가 막히지 않는다.

### 6. 워밍 핑 (EventBridge 스케줄 룰) — 적용 완료 (2026-07-25)

콜드스타트 발생 비율을 낮추기 위해 5분마다 `prod` alias를 호출해 컨테이너 1개를 살려둔다.

> **타겟은 반드시 `prod` alias여야 한다.** `$LATEST`를 호출하면 SnapStart 스냅샷이 없는
> 별개 컨테이너가 데워질 뿐, 실제 사용자 트래픽이 가는 `prod` 컨테이너는 여전히 콜드다.
> EventBridge 콘솔의 Lambda 타겟 선택 UI는 alias 지정이 노출되지 않을 수 있으므로
> 아래처럼 CLI로 ARN에 `:prod`를 명시해 연결한다.

> **룰 값은 `link-sphere-infra` 코드(`WarmupRule`)가 정한다.** 일정을 바꾸려면 그 저장소에 PR을 올린다. 아래 명령은 처음 만들 때의 기록이다(`link-sphere-user`에 임시 권한을 줘 실행했고, 지금 그 권한은 없다).

```bash
# 5분마다 실행되는 규칙 생성
aws events put-rule \
  --name link-sphere-api-warmup \
  --schedule-expression "rate(5 minutes)" \
  --region ap-northeast-1

# Lambda가 EventBridge 호출을 허용하도록 권한 부여
aws lambda add-permission \
  --function-name link-sphere-api \
  --qualifier prod \
  --statement-id EventBridgeWarmup \
  --action lambda:InvokeFunction \
  --principal events.amazonaws.com \
  --source-arn arn:aws:events:ap-northeast-1:ACCOUNT_ID:rule/link-sphere-api-warmup \
  --region ap-northeast-1

# 대상 지정 — LambdaHandler가 rawPath/requestContext.http.method를 읽으므로
# 합성 이벤트를 constant input으로 넘겨야 정상 라우팅된다 (빈 이벤트면 GET / 로 404)
aws events put-targets \
  --rule link-sphere-api-warmup \
  --region ap-northeast-1 \
  --targets '[{
    "Id": "warmup",
    "Arn": "arn:aws:lambda:ap-northeast-1:ACCOUNT_ID:function:link-sphere-api:prod",
    "Input": "{\"rawPath\":\"/api/actuator/health\",\"requestContext\":{\"http\":{\"method\":\"GET\"}}}"
  }]'
```

- `/actuator/health`는 `management.health.db.enabled: true`라 커넥션을 하나 빌려 `SELECT 1`로 확인한다
  (2026-10-16부터, 그전에는 DB를 건드리지 않았다). 핑을 받는 컨테이너의 DB 연결을 데워 두는 역할을
  겸하며, HikariCP `minimum-idle: 0`과 짝이다 — 이유는 시행착오 9 참고. DB 장애 때는 핑이
  `connection-timeout`(30초)까지 기다렸다가 503을 받지만, EventBridge는 응답 코드를 보지 않으므로 핑은 계속 돈다
- **한계**: 컨테이너 1개만 유지한다. 동시 요청이 늘면 초과분은 여전히 콜드다
- classic 스케줄 룰은 호출 과금 대상이 아니다

### 7. S3 배포 버킷 수명 주기 — 적용 완료 (2026-07-25)

배포마다 85MB jar가 `deployments/`에 쌓이는데 정리 규칙이 없으면 계속 증가한다(실측: 39개 / 3.31GB). Lambda 컴퓨트보다 큰 비용 항목이 되므로 30일 만료 규칙을 건다.

```bash
aws s3api put-bucket-lifecycle-configuration \
  --bucket link-sphere-lambda-deploy \
  --lifecycle-configuration '{
    "Rules": [{
      "ID": "expire-old-deployments",
      "Status": "Enabled",
      "Filter": { "Prefix": "deployments/" },
      "Expiration": { "Days": 30 }
    }]
  }'
```

- Lambda는 코드를 자체 복사해 보관하므로 S3에서 과거 jar가 지워져도 기존 버전·스냅샷은 정상 동작한다
- 최근 한 달치가 남아 롤백 능력은 유지된다
- 버킷 버전 관리가 켜져 있으면 `NoncurrentVersionExpiration`도 함께 걸어야 실제로 줄어든다

### 8. RSS 피드 자동 수집 (EventBridge 스케줄 룰) — 적용 완료 (2026-09-03, 2026-09-06 주기 축소)

`domain/feed/`가 4일에 1회 RSS/Atom 피드와 유튜브 채널을 읽고, 봇(`feed_bots`)마다 관심사에 맞는 글을 AI로 골라 그 봇
명의로 게시글을 등록한다(동작은 [`docs/RSS-FEED-BOT.md`](./RSS-FEED-BOT.md)).
6장 워밍 핑과 동일한 형식의 규칙을 하나 더 만들었다. 적용 순서
(`CHANGELOG.md` `[0.9.0] > Migration` 참고):

1. `sql/create_feed_sources.sql`을 코드 배포 **전에** 먼저 실행 (`members.is_bot` 컬럼 +
   봇 계정 + `feed_sources`/`feed_items` 테이블 + 피드 시딩)
2. 코드가 `prod`로 배포되고 5회 연속 invoke 게이트를 통과한 뒤,
3. 아래 EventBridge 룰을 만들기 **전에** Stage A를 수동으로 한 번 트리거해 검증한다:
   ```bash
   echo '{"linksphereJob":"feed-crawl"}' > /tmp/feed-event.json
   aws lambda invoke --function-name link-sphere-api:prod --log-type Tail \
     --payload fileb:///tmp/feed-event.json /tmp/out.json \
     --query 'LogResult' --output text | base64 -d
   ```
   `feed_items`/`posts` 카운트가 늘었는지, 같은 명령을 한 번 더 실행해도 늘지 않는지
   (멱등성)까지 확인한 뒤에만 다음 단계로 진행한다.

> **타겟은 반드시 `prod` alias여야 한다** — 이유는 6장 워밍 핑과 동일(`$LATEST`엔
> SnapStart 스냅샷이 적용되지 않음).

**일정·타겟을 바꾸려면 `link-sphere-infra`의 `FeedCrawlRule`을 고쳐 PR을 올린다.** 아래 명령은 처음 만들 때의 기록이다.

```bash
# 4일마다 UTC 22:00(KST 07:00) 실행되는 규칙 생성
# day-of-month에 */4를 써서 월 경계(예: 1/29 → 2/1)에서 실제 간격이 3~4일로
# 흔들릴 수 있다 - rate(4 days)는 정확히 4일 간격이지만 실행 시각을 07:00으로
# 고정할 수 없어 이쪽을 택했다 (docs/RSS-FEED-BOT.md §8)
aws events put-rule \
  --name link-sphere-feed-crawl \
  --schedule-expression "cron(0 22 */4 * ? *)" \
  --region ap-northeast-1

# Lambda가 EventBridge 호출을 허용하도록 권한 부여
aws lambda add-permission \
  --function-name link-sphere-api \
  --qualifier prod \
  --statement-id EventBridgeFeedCrawl \
  --action lambda:InvokeFunction \
  --principal events.amazonaws.com \
  --source-arn arn:aws:events:ap-northeast-1:ACCOUNT_ID:rule/link-sphere-feed-crawl \
  --region ap-northeast-1

# 대상 지정 — LambdaHandler가 linksphereJob 필드로 일반 HTTP 이벤트와 구분한다
aws events put-targets \
  --rule link-sphere-feed-crawl \
  --region ap-northeast-1 \
  --targets '[{
    "Id": "feed-crawl",
    "Arn": "arn:aws:lambda:ap-northeast-1:ACCOUNT_ID:function:link-sphere-api:prod",
    "Input": "{\"linksphereJob\":\"feed-crawl\"}"
  }]'
```

- 피드 소스 추가·수정·삭제와 봇의 관심사 변경은 재배포 없이 관리자 API로 한다(`docs/RSS-FEED-BOT.md` §9.1). 다음 실행부터 적용된다
- 결과 확인: `SELECT p.title, p.ai_status FROM posts p JOIN members m ON m.id = p.user_id
  WHERE m.is_bot ORDER BY p.created_at DESC LIMIT 20;`
- `ai_status = FAILED`가 절반 이상이면 Gemini RPM 초과 — `FeedCrawlService`의 `MAX_ITEMS_TOTAL`(전체 최대 건수, 기본 5)이나
  `MAX_ITEMS_PER_BOT`(봇당 최대 건수, 기본 2)를 줄여 전체 발행량 자체를 낮춘다
- `MAX_ITEMS_TOTAL`을 봇 수(3) 미만으로 낮추면 실행마다 글을 못 올리는 봇이 생긴다. 봇 순서를 매번 섞으므로 특정 봇이
  영구히 배제되지는 않는다
- 새 글이 하나도 없으면 로그를 본다. "관심사에 맞는 글이 없음"이면 정상이고, `feed-crawl` 잡의 예외면 AI 호출이 실패한 것이다.
  이때는 글을 올리지 않고 Lambda가 최대 2번 다시 실행한다. 그래도 실패하면 다음 실행(4일 뒤)까지 새 글이 없다

### 9. SES 설정 (비밀번호 찾기·이메일 인증 메일 발송) — 적용 완료, 프로덕션 액세스 승인 완료 (GRANTED, 2026-09-30 확인)

`MailClient`가 AWS SES로 비밀번호 재설정·이메일 인증 메일을 보낸다. 처음엔
도메인이 미확정이라 개별 이메일 주소 검증(샌드박스 모드)으로 시작했는데, 도메인
(`linksphere.click`)이 정해진 뒤 **도메인 전체를 Easy DKIM으로 검증**하는 쪽으로
바꿨다 - 개별 주소 검증과 달리 그 도메인의 어떤 발신 주소든(`noreply@`,
`support@` 등) 추가 작업 없이 바로 쓸 수 있다.

**프로덕션 액세스(샌드박스 해제) 신청은 2026-09-29에 제출했으나 첫 심사에서는
거절(DENIED)됐다**(당시 도메인 DKIM 검증이 막 끝난 직후 신청해, 심사 시점에
도메인이 아직 제대로 검증되지 않은 것으로 보였을 가능성이 있다 - 확정된 사유는
AWS가 안 알려줘서 추정이다). **같은 케이스(CaseId `179066564000784`)가 이후
승인(GRANTED)으로 바뀌었다**(`aws sesv2 get-account`로 실측,
`Details.ReviewDetails`: `{"Status":"GRANTED","CaseId":"179066564000784"}`,
`ProductionAccessEnabled: true`). 발송 한도도 샌드박스(`Max24HourSend: 200`·
`MaxSendRate: 1`)에서 프로덕션 기본값(`Max24HourSend: 50000`·`MaxSendRate: 14`)으로
올라갔고, 이제 수신자 주소를 미리 검증하지 않아도 실제 메일함으로 도착한다.

**영향(해소됨)**: 승인 전에는 검증되지 않은 수신자에게 비밀번호 재설정·이메일
인증 메일이 실제로 전달되지 않아(API 호출 자체는 200으로 끝나므로 겉으로는
성공처럼 보였다 - 9-1 마지막 문단 참고), `PostService`(76번째 줄 부근)·
`CommentService`(168·235번째 줄 부근)가 `member.emailVerified`를 확인해
막는 글쓰기·댓글쓰기가 신규 가입자에게 사실상 영구히 막혀 있는 상태였다.
지금은 인증 메일이 정상 도착하므로 이 문제는 해소됐다.

#### 9-1. 발신 도메인 검증 (Easy DKIM)

```bash
# 도메인 통째로 검증 - Easy DKIM이 CNAME 3개(토큰)를 발급한다
aws sesv2 create-email-identity --email-identity linksphere.click --region ap-northeast-1
# 응답의 DkimAttributes.Tokens 3개 각각을:
#   <token>._domainkey.linksphere.click → CNAME → <token>.dkim.amazonses.com
# 로 FE가 관리하는 Route 53 호스팅 존에 추가한다(FE `docs/DEPLOY.md`의 "커스텀
# 도메인" 절 - 도메인 자체가 FE 배포 도메인과 같으므로 같은 호스팅 존을 쓴다).
# 검증 완료까지 보통 1~2분:
aws sesv2 get-email-identity --email-identity linksphere.click --region ap-northeast-1 \
  --query 'VerifiedForSendingStatus'
```

**프로덕션 액세스 신청**(샌드박스 해제) - `sesv2:PutAccountDetails`로 콘솔 없이도
제출 가능하다:

```bash
aws sesv2 put-account-details --mail-type TRANSACTIONAL \
  --website-url https://linksphere.click --contact-language EN \
  --use-case-description "<용도 설명 - 트랜잭션 메일만, 예상 발송량 등>" \
  --production-access-enabled --region ap-northeast-1
# 상태 확인
aws sesv2 get-account --region ap-northeast-1 --query 'Details.ReviewDetails'
# PENDING(심사 중) → REVIEWING → 최종적으로 GRANTED 또는 DENIED로 정착한다.
# 2026-09-29 첫 신청은 DENIED였다가, 이후 같은 케이스(CaseId 179066564000784)가
# GRANTED로 바뀌었다(2026-09-30 확인) - 별도 재신청 없이 같은 케이스가 재심사된
# 것으로 보인다. **주의**: 승인돼도 Details.ReviewDetails 필드 자체는 사라지지
# 않고 Status만 GRANTED로 남는다 - "ReviewDetails가 없어지면 승인"이라고
# 예상했던 이전 서술은 실측과 달라 정정한다. 최상위 ProductionAccessEnabled가
# true인지로 판단하는 편이 더 정확하다.
```

#### 9-2. Lambda 실행 역할에 SES 발송 권한 부여

§1의 GitHub Actions IAM 정책과 달리, 이건 **Lambda 함수 자신의 실행 역할**
(§3에서 만든 `AWSLambdaBasicExecutionRole` 기반 역할)에 인라인 정책으로 추가한다:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": ["ses:SendEmail", "ses:SendRawEmail"],
      "Resource": "*"
    }
  ]
}
```

```bash
aws iam put-role-policy \
  --role-name <Lambda 실행 역할 이름> \
  --policy-name link-sphere-ses-send \
  --policy-document file://ses-send-policy.json
```

#### 9-3. Lambda 환경변수

§4 표의 `APP_MAIL_FROM`에 9-1에서 검증한 도메인 위의 발신 주소를 설정한다
(현재 `noreply@linksphere.click`). 미설정이면 `MailClient`가 발송을 건너뛴다
(fail-open) - 로그인·가입 등 나머지 인증 흐름은 이 값과 무관하게 정상 동작한다.

### 10. 탈퇴 유예 만료 계정 정리 (기존 EventBridge 룰에 타겟 추가) — 적용 완료 (2026-09-29)

`AccountPurgeService`가 회원탈퇴 신청 후 14일이 지난 계정을 익명화한다
(`docs/plans/2026-09-29-account-deletion-grace-period.md`). `link-sphere-feed-crawl`
룰(4일마다 실행, 8장)에 `account-purge` 타겟이 실제로 등록돼 있다
(`aws events list-targets-by-rule --rule link-sphere-feed-crawl` 실측, 2026-09-29 -
`feed-crawl`·`account-purge` 두 타겟이 함께 조회됨). 아래는 그때 실행한 절차
그대로이며, 같은 방식을 다른 배치에도 적용할 때 참고할 수 있다. 실제 발생 빈도가
낮을 것으로 예상돼(탈퇴 자체가 드문 액션 + 14일 유예 중 로그인 복구까지
거치고 남는 경우만 대상) 전용 규칙을 새로 만드는 대신 **8장 RSS 피드 수집
규칙(`link-sphere-feed-crawl`, 4일마다 실행)에 타겟을 하나 추가**하는 방식을
택했다 - 새 `put-rule`·`add-permission` 없이 `put-targets` 한 번으로 끝난다.

**왜 권한을 새로 부여하지 않아도 되는가**: Lambda의 EventBridge 호출 허용
권한(`add-permission`)은 타겟이 아니라 **규칙(rule ARN) 단위**로 부여된다 -
"이 규칙에서 오는 호출은 허용"이라는 조건이지 "이 타겟에서 오는 호출"이
아니다. 이미 `EventBridgeFeedCrawl` 권한 문(`source-arn`이 `link-sphere-feed-crawl`
룰 ARN)이 있으므로, 같은 룰에 타겟을 추가하면 그 권한을 그대로 쓴다.
`LambdaHandler`는 어느 룰이 호출했는지는 보지 않고 페이로드의 `linksphereJob`
값으로만 분기하므로(`"feed-crawl"` vs `"account-purge"`) 코드 쪽 영향도 없다.

적용 순서(`CHANGELOG.md` `[Unreleased] > Migration` 참고):

1. `sql/add_member_deletion_requested_at.sql`을 코드 배포 **전에** 먼저 실행
   (`members.deletion_requested_at` 컬럼 + 만료 조회용 부분 인덱스)
2. 코드가 `prod`로 배포되고 5회 연속 invoke 게이트를 통과한 뒤,
3. 아래 타겟을 추가하기 **전에** 수동으로 한 번 트리거해 검증한다:
   ```bash
   echo '{"linksphereJob":"account-purge"}' > /tmp/account-purge-event.json
   aws lambda invoke --function-name link-sphere-api:prod --log-type Tail \
     --payload fileb:///tmp/account-purge-event.json /tmp/out.json \
     --query 'LogResult' --output text | base64 -d
   ```
   로그의 `[AccountPurge] 완료 - purged=N, skipped=N, failed=N` 요약을 확인하고,
   같은 명령을 한 번 더 실행해도 `purged`가 늘지 않는지(멱등성)까지 확인한
   뒤에만 다음 단계로 진행한다. 배포 직후에는 유예 만료 대상이 없어 보통
   `purged=0`이다 - 그 자체로는 실패가 아니다.

타겟은 지금 `link-sphere-infra`의 `FeedCrawlRule`에 있다. 아래 명령은 처음 추가할 때의 기록이다.

```bash
# link-sphere-feed-crawl 룰(8장, 4일마다 UTC 22:00)에 두 번째 타겟을 추가한다.
# put-targets는 Id로 추가·갱신만 하고 기존 타겟(feed-crawl)은 건드리지 않으므로
# 기존 타겟을 다시 나열할 필요가 없다.
aws events put-targets \
  --rule link-sphere-feed-crawl \
  --region ap-northeast-1 \
  --targets '[{
    "Id": "account-purge",
    "Arn": "arn:aws:lambda:ap-northeast-1:ACCOUNT_ID:function:link-sphere-api:prod",
    "Input": "{\"linksphereJob\":\"account-purge\"}"
  }]'
```

- `aws events list-targets-by-rule --rule link-sphere-feed-crawl --region
  ap-northeast-1`로 타겟이 `feed-crawl`·`account-purge` 둘 다 남아있는지 2026-09-29
  확인했다(권한 재사용 여부는 AWS 문서 근거로 판단한 뒤 타겟 등록 자체로 간접
  확인한 것이고, 다음 정기 실행 시각에 CloudWatch Logs에서 `[AccountPurge]` 로그가
  실제로 찍히는지는 아직 별도로 확인하지 않았다 - 완전한 end-to-end 검증은 그때까지
  남은 단계다).
- **4일마다 실행되므로 최악의 경우 유예가 끝나고 최대 4일이 더 지나야 실제
  익명화된다**(14일 유예 + 최대 4일 = 최대 18일). 늦어져도 유예가 끝난 계정은
  이미 "탈퇴한 사용자"로 숨겨져 있어 데이터 손상은 없다 - 실제 익명화·개인
  데이터 삭제만 미뤄진다.
- 회원별로 별도 트랜잭션이라(`AccountPurgeService.purgeExpired`) 한 명이 실패해도
  나머지는 그대로 처리된다. 실패가 있었으면 잡이 예외로 끝나 운영자에게 메일이
  오고 Lambda가 1분 뒤와 그 2분 뒤에 다시 시도한다. 그래도 남은 건은 다음 실행에
  다시 시도된다(claim 조건이 다시 통과하므로 별도 재처리 코드가 필요 없다).
  메일을 받으면 볼 것은 [`TRAFFIC-MANAGEMENT.md`](./TRAFFIC-MANAGEMENT.md) 8-2에 있다.
- 결과 확인: `SELECT count(*) FROM members WHERE deletion_requested_at IS NOT NULL
  AND deleted_at IS NULL AND deletion_requested_at < now() - interval '18 days';`가
  0에 가깝게 유지되는지 주기적으로 확인한다(0이 아니면 타겟이 안 돌고 있거나
  실패가 누적되는 신호).

### 11. 고아 이미지 정리 (기존 EventBridge 룰에 타겟 추가) — 적용 완료 (2026-10-05)

적용 결과(2026-10-05, BE #67 배포 후 아래 절차 그대로):

- 운영 dry-run: `전체=76, 참조=31, 후보=45` - 로컬 dry-run과 같았다.
- 실삭제: `삭제요청=45`, CloudWatch에 `Failed to delete storage objects` 0건.
- 재 dry-run: `전체=31, 참조=31, 후보=0`.
- `put-targets` 후 `list-targets-by-rule`에 `account-purge`·`feed-crawl`·`orphan-image-gc` 세 타겟이
  조회됨. 다음 정기 실행에서 `[OrphanImageGc]` 로그가 찍히는지는 아직 확인하지 않았다.

`OrphanImageGCService`가 아무도 쓰지 않는 업로드 이미지(버킷 객체 중 댓글 본문·회원 아바타
어디에도 없는 것)를 업로드 24시간 뒤부터 지운다. 버킷 객체는 2026-12-16 전에
올린 이미지다. 커밋 후 스토리지 삭제가 실패하거나 아바타를 바꿔 남은 파일은 이 정리가 최종적으로 회수한다. 검사를 거친 새 이미지(15장)는 버킷 대신 `uploaded_images` 기록에서 찾아, 24시간이 지났는데 아무 데도 없으면 공개 사본과
기록을 함께 지운다. 올리다 만 기록과 거절된 기록도 이때 지운다. 요약 로그의 `전체`는 버킷 객체와 24시간이 지난 기록을 더한 수다. Supabase Storage에는 현재 객체를 자동 만료하는 규칙이 없어 직접 정리한다(근거·대안
비교는 `docs/plans/2026-10-05-image-upload-lifecycle.md`). 10장과 같은 이유로 새 룰 없이
`link-sphere-feed-crawl` 룰(4일마다)에 타겟만 추가한다 - 권한도 그대로 재사용된다.

안전장치(코드 상수, `OrphanImageGCService.kt` companion):

| 파라미터 | 값 | 이유 |
| --- | --- | --- |
| `MIN_AGE` | 24시간 | 올린 뒤 글을 다 쓰고 등록하기까지 걸리는 시간을 넉넉히 덮는다 - 쓰던 글의 이미지를 건드리지 않는다 |
| `MAX_DELETE_PER_RUN` | 500 | 판정 버그가 있어도 한 번에 지우는 양을 제한한다 |
| 마감 | 90초 | `AccountPurgeService`와 같다. 남은 후보는 다음 실행으로 미룬다 |
| 안전 중단 | 참조 0건인데 후보가 있으면 삭제 안 함. 예전 이미지와 새 이미지를 따로 본다 | DB 조회 이상이 대량 삭제로 번지는 것을 막는다 |

적용 순서:

1. 코드가 `prod`로 배포되고 5회 연속 invoke 게이트를 통과한 뒤,
2. **dry-run**으로 한 번 실행해 후보를 확인한다(삭제하지 않고 로그에 요약과 후보 20개만 남긴다):
   ```bash
   echo '{"linksphereJob":"orphan-image-gc","dryRun":true}' > /tmp/orphan-gc-event.json
   aws lambda invoke --function-name link-sphere-api:prod --log-type Tail \
     --payload fileb:///tmp/orphan-gc-event.json /tmp/out.json \
     --query 'LogResult' --output text | base64 -d
   ```
   로그의 `[OrphanImageGc] 완료 - dryRun=true, 전체=N, 참조=N, 후보=N` 요약과 후보 URL 몇 개를
   DB(`comments.content`·`members.image`·`posts`)에서 찾아 정말 안 쓰이는지 대조한다. 2026-10-05
   로컬 dry-run 실측은 전체 76, 참조 31, 후보 45였고, 후보 45개 모두 댓글·회원·게시글 어디에서도
   참조되지 않음을 읽기 전용 SQL로 확인했다. 정정(2026-10-20): 그 확인은 앱 계정으로 6543에 붙어 세션 수준
   `SET default_transaction_read_only = on`을 건 스크립트로 했고, 그 설정이 앱과 같은 풀에 남아 약 1분간 Lambda
   쓰기 요청 6건이 500이 났다. 이 대조는 이제 [12장](#12-운영-db-임시-조회-전용-읽기-계정-supabase--적용-완료-2026-10-20)
   계정으로 한다.
3. 확인되면 같은 명령에서 `"dryRun":true`를 빼고 한 번 실행한 뒤, 다시 dry-run해 후보가 0인지 본다.
4. 타겟을 추가한다(적용 완료. 지금은 `link-sphere-infra`의 `FeedCrawlRule`에 있고, 아래는 처음 추가할 때의 기록이다):
   ```bash
   aws events put-targets \
     --rule link-sphere-feed-crawl \
     --region ap-northeast-1 \
     --targets '[{
       "Id": "orphan-image-gc",
       "Arn": "arn:aws:lambda:ap-northeast-1:ACCOUNT_ID:function:link-sphere-api:prod",
       "Input": "{\"linksphereJob\":\"orphan-image-gc\"}"
     }]'
   ```
   `aws events list-targets-by-rule --rule link-sphere-feed-crawl --region ap-northeast-1`로
   `feed-crawl`·`account-purge`·`orphan-image-gc` 세 타겟이 다 남아있는지 확인한다.
   유튜브 정보를 새로 확인하는 네 번째 대상 `youtube-refresh`([YOUTUBE-DATA.md](./YOUTUBE-DATA.md))는 `link-sphere-infra`의
   `FeedCrawlRule`에 더한다. 이름을 아는 백엔드가 먼저 배포돼 있어야 한다.

- 스토리지 삭제 실패는 `SupabaseStorageClient.deleteObjectsByPublicUrls`와 `UploadedImageCleaner.delete`가 로그만 남기므로,
  다음 실행에서 같은 파일이 다시 후보로 잡혀 재시도된다(별도 재처리 코드 없음).
- 로컬에서 예전 이미지(Supabase)의 판정을 미리 보려면 `tools/OrphanImageCleanupRunner.kt` 머리말의 명령을 쓴다. 로컬은 새 이미지 저장소가
  꺼져 있어 `uploaded_images`는 보지 않는다. 새 이미지의 후보는 위 2번의 운영 dry-run으로 본다.

### 12. 운영 DB 임시 조회 전용 읽기 계정 (Supabase) — 적용 완료 (2026-10-20)

사람이나 Claude 세션이 운영 DB를 **임시로 조회**할 때는 SELECT만 되는 `adhoc_readonly` 계정을 쓴다. 앱 계정
(`application-secret.yml`의 `postgres.<ref>`)이나 트랜잭션 풀러 6543으로 임시 조회하지 않는다. `tools/*Runner`의 `--commit`·`--delete` 같은
쓰기는 사용자가 기존 계정으로 직접 한다(`docs/ACCOUNT-DELETION.md` §10-3). DB 구조 변경은 사용자의 승인을 받아 GitHub Actions가 실행한다(16장).

```bash
/opt/homebrew/opt/libpq/bin/psql "service=linksphere-ro" -c "select count(*) from posts"
```

접속 정보는 저장소 밖 두 파일에 있다 — 워크트리마다 복사할 필요가 없고 커밋될 일도 없다.

| 파일 | 내용 |
| --- | --- |
| `~/.pg_service.conf` | `[linksphere-ro]` 서비스: 풀러 호스트, **세션 모드 5432**, `dbname=postgres`, `user=adhoc_readonly.<ref>`, `sslmode=require` |
| `~/.pgpass` (권한 600) | 같은 호스트·포트·DB·사용자의 비밀번호 한 줄. [PostgreSQL 문서](https://www.postgresql.org/docs/current/libpq-pgpass.html)는 그룹·기타 사용자 접근을 막아야 한다며 _"권한이 이보다 느슨하면 파일을 무시한다"_ (번역)고 쓴다 |

**`password authentication failed`가 나면** 비밀번호를 바꾸기 전에 그 터미널에 `PGPASSWORD`가 있는지부터 본다(`env | grep -o '^PG[A-Z]*='`, 값은 찍히지 않는다). [같은 문서](https://www.postgresql.org/docs/current/libpq-pgpass.html)는 `.pgpass`의 비밀번호를 _"연결에 비밀번호가 필요하고 다른 방법으로 지정되지 않았을 때"_ (번역) 쓴다고 해, 환경변수가 있으면 이 파일을 보지 않는다 — 2026-10-31 예전에 export해 둔 값 때문에 난 이 오류를 `.pgpass` 불일치로 오진해 비밀번호를 두 번 바꿨고, `unset PGPASSWORD` 뒤 바로 접속됐다.

**왜 따로 두나 — 2026-10-05 사건.** 11장의 고아 이미지 대조를 하던 세션이 앱 계정으로 6543에 붙어
`SET default_transaction_read_only = on`을 건 뒤 조회했다(04:58 UTC). Supavisor 트랜잭션 모드는 서버 커넥션을
여러 클라이언트가 돌려 쓰고 세션 상태를 초기화하지 않아, 이 설정이 앱과 같은 풀의 커넥션에 남았다. 1분 뒤부터
Lambda 두 인스턴스가 그 커넥션을 받아 게시글 상세(조회수 증가) 5건과 토큰 갱신 1건이 `cannot execute UPDATE in a
read-only transaction`으로 500이 났다. "읽기 전용으로 하려던" 장치가 오히려 앱 쓰기를 막았다.

[Supabase 트러블슈팅 문서](https://supabase.com/docs/guides/troubleshooting/resolving-cannot-execute-update-in-a-read-only-transaction-on-transaction-pooler-connections-ef582c)가
이 증상을 그대로 설명한다:

> 트랜잭션 풀링 모드에서는 성능을 위해 초기화 동작을 의도적으로 제한하므로, 명시적으로 되돌리지 않으면 세션
> 상태가 남을 수 있다. (...) 스크립트에 특정 세션 상태가 필요하면(오래 걸리는 읽기 전용 내보내기 등) 트랜잭션
> 풀러(6543) 대신 데이터베이스에 직접(5432) 연결하라. (번역)
>
> — Supabase Docs, "Resolving 'cannot execute UPDATE in a read-only transaction' on transaction pooler connections"

전용 계정은 이 문제를 권한으로 끊는다. Supavisor는 계정이 다르면 풀을 따로 만든다 — [Supavisor FAQ](https://supabase.com/docs/guides/troubleshooting/supavisor-faq-YyP5tI)는
_"서로 다른 조합(사용자+데이터베이스+모드)이 연결하면 새 커넥션 풀이 만들어진다"_ (번역)고 쓴다. 그래서 이 계정으로
무엇을 `SET`해도 앱 커넥션에 닿지 않고, 실수로 쓰기를 해도 권한에서 막힌다.

| 설정 | 값 | 이유 |
| --- | --- | --- |
| 권한 | `public` 전 테이블 SELECT, 단 `members.password`·`members.email`·`fcm_tokens.token` 제외(두 테이블은 컬럼 단위) | 조회 결과가 세션 기록에 남는다 — 비밀번호 해시·이메일·기기 토큰 원문은 임시 조회에 필요 없다. 이메일로 회원을 찾아야 하면 Supabase 콘솔을 쓴다(2026-11-05, `docs/DATA-PROTECTION.md`) |
| `BYPASSRLS` | 켬 | 공개 테이블 전부 RLS가 켜져 있고 정책이 0개라(`src/main/resources/db/migration/V1__baseline.sql`) 없으면 0행이다. Supabase [Prisma 가이드](https://supabase.com/docs/guides/database/prisma)의 전용 계정도 `bypassrls` |
| `default_transaction_read_only` | `on`(계정 기본값) | 보조 장치 — `SET`으로 끌 수 있어 실제 차단은 권한이 한다 |
| `statement_timeout` | `30s`(계정 기본값) | 무거운 임시 조회가 운영 DB를 오래 잡지 않게 |
| 접속 모드 | 풀러 세션 모드 5432 | 위 문서는 직접 연결(5432)을 권하지만 직접 연결(`db.<ref>`)은 IPv4 애드온 없이 IPv6 전용이다(시행착오 9장). [Supavisor 용어 설명](https://supabase.com/docs/guides/troubleshooting/supavisor-and-connection-terminology-explained-9pr_ZO)은 세션 모드가 _"풀러가 실제 커넥션 하나를 클라이언트 연결 하나에만 내주도록 강제한다"_ (번역)고 쓴다 — 계정 분리와 함께 세션 설정이 남의 요청에 섞이지 않는다 |

생성 SQL(Supabase SQL Editor에서 `postgres`로 실행, 비밀번호는 `openssl rand -hex 24`처럼 따옴표·콜론이 없는 값):

```sql
create role adhoc_readonly with login password '<비밀번호>' bypassrls;
alter role adhoc_readonly set default_transaction_read_only = on;
alter role adhoc_readonly set statement_timeout = '30s';
grant usage on schema public to adhoc_readonly;
grant select on all tables in schema public to adhoc_readonly;
alter default privileges for role postgres in schema public grant select on tables to adhoc_readonly;
revoke select on public.members, public.fcm_tokens from adhoc_readonly;
grant select (id, nickname, image, created_at, updated_at, role, is_bot, deleted_at, email_verified, deletion_requested_at)
  on public.members to adhoc_readonly;
grant select (id, user_id, platform, created_at, updated_at, session_family_id) on public.fcm_tokens to adhoc_readonly;
```

- **이미 만든 계정**에서 이메일을 빼는 SQL: `revoke select (email) on public.members from adhoc_readonly;`
  확인은 이 계정으로 `select has_column_privilege('members', 'email', 'SELECT');` → `f`.
- **새 테이블**은 `alter default privileges` 덕분에 `postgres`로 만들면 SELECT가 자동으로 붙는다.
- **`members`·`fcm_tokens`에 컬럼을 추가하는 마이그레이션**에는 `grant select (<새 컬럼>) on public.<테이블> to
  adhoc_readonly;`를 같이 넣는다. 빠뜨리면 이 계정에서 그 컬럼만 안 보인다(쓰기·앱에는 영향 없음).
- **되돌리기:** `alter default privileges for role postgres in schema public revoke select on tables from adhoc_readonly;
  drop owned by adhoc_readonly; drop role adhoc_readonly;` 후 로컬 두 파일에서 해당 줄을 지운다.
- **백업은 이 계정으로 하지 않는다** — `members`·`fcm_tokens`가 컬럼 단위 권한이라 pg_dump가 막힌다. 백업은 전용 계정
  `backup_reader`(13장)가 한다.

### 13. DB·Storage 백업과 복구 — 적용 완료 (2026-11-02)

[`db-backup.yml`](../.github/workflows/db-backup.yml)이 매일 03:23 KST에 운영 DB(public 스키마와 16장의 실행 기록 `flyway` 스키마)와 Storage 이미지를 비공개
S3 버킷 `link-sphere-db-backup`에 백업한다. 받은 덤프는 그 자리에서 빈 컨테이너에 복원해 쓸 수 있는지까지 확인한다. 그 전에는
레포 어디에도 백업이 없었고, 고아 이미지 GC(11장)는 Storage 객체를 되돌릴 수 없게 지운다.

Supabase가 대신 해 주지 않는 이유는 [Supabase 백업 문서](https://supabase.com/docs/guides/platform/backups)에 있다:

> Pro·Team·Enterprise 플랜 프로젝트는 매일 자동으로 백업한다. (...) Free 플랜 프로젝트는 Supabase CLI의 `db dump`
> 명령으로 데이터를 정기적으로 내보내고 다른 곳에 백업을 보관하기를 권한다. (...) 데이터베이스 백업에는 Storage API로
> 저장한 객체가 들어가지 않는다 — 데이터베이스에는 그 객체의 메타데이터만 있기 때문이다. (번역)
>
> — Supabase Docs, [Database Backups](https://supabase.com/docs/guides/platform/backups)

이 프로젝트는 Free 플랜이다(2026-11-02 사용자 확인).

```mermaid
flowchart TD
  T["매일 18:23 UTC (03:23 KST)<br/>또는 수동 실행"] --> D["pg_dump (backup_reader, 세션 풀러 5432)<br/>public·flyway 스키마, 세션·토큰·rate limit 데이터 제외"]
  D --> R["빈 pgvector 컨테이너에 pg_restore<br/>테이블 수 = 덤프 목차, 핵심 4테이블 행 있음"]
  R -->|실패| F["job 실패 → 이슈(라벨 db-backup)"]
  R -->|통과| U["S3 db/UTC날짜.dump 업로드"]
  U --> S["복원한 DB에서 참조 이미지 URL 추출<br/>storage/에 없는 것만 받아 올림"]
  S -->|실패| F
  S -->|통과| M["마이그레이션 실행 기록이 들어 있는지 확인"]
  M -->|없음| F
  M -->|있음| OK["열린 db-backup 이슈 닫기"]
```

| 대상 | 위치 | 보관 |
| --- | --- | --- |
| DB public 스키마 전체와 마이그레이션 실행 기록 `flyway` 스키마(구조 + 데이터). 단 `member_sessions`·`member_action_tokens`·`auth_rate_limits`·`password_attempts`는 구조만(복구하면 비밀번호 잠금도 풀린다) | `s3://link-sphere-db-backup/db/<UTC 날짜>.dump`(pg_dump custom 형식) | 30일. 버전 관리라 지운 뒤에도 이전 버전으로 30일 더 남는다 |
| Storage `comments` 버킷 중 댓글 본문(운영자가 숨긴 댓글은 뺀다)·회원 아바타가 참조하는 이미지 | `s3://link-sphere-db-backup/storage/comments/<파일>` | 무기한 — GC가 원본을 지워도 남는다 |
| 검사를 거친 새 이미지(FE 버킷 `uploads/`, 15장) 중 참조하는 것의 원본. 크기별 사본(`_800`·`_160`)은 뺀다 | `s3://link-sphere-db-backup/storage/uploads/<id>.webp` | 위와 같다 |

- **보존 설정이 빠져 있었다(2026-11-05 발견·적용)**: 아래 ③의 네 줄 중 버전 관리와 수명 주기 두 줄이 실제로는 적용돼 있지 않았다. CloudTrail에는 11-02의
  `CreateBucket`·`PutBucketPublicAccessBlock`만 남아 있어 앞 두 줄만 실행된 것으로 보인다(추정). CDK 편입 때 문서와 대조하다 찾았고 그날 적용했다. 이제 이 설정이 사라지면 매일 검사가 잡는다.
- **빼는 것**: 세 테이블의 데이터는 계속 바뀌고 토큰 해시를 백업에 남기지 않으려고 뺀다. 그래서 복원하면 모두 다시
  로그인한다. 역할(`adhoc_readonly`·`backup_reader`)은 DB 전체 수준이라 public 덤프에 들어가지 않는다. 참조되지 않는
  이미지(GC가 지울 고아)도 뺀다.
- **숨긴 댓글의 사진은 찾지 않는다**: 개인정보가 찍힌 사진은 운영자가 댓글을 숨긴 뒤 파일까지 지운다. 그 뒤에도 찾으면 매일 실패하고,
  지운 날에는 전송망(CloudFront)에 남은 사본이 백업에 다시 들어갈 수 있다. 숨기기 전에 받아 둔 사본은 백업에 남으므로 직접 지운다
  ([`CONTENT-MODERATION.md`](./CONTENT-MODERATION.md) §7-2).
- **공개 레포라 덤프를 artifact로 올리지 않는다** — 덤프에는 bcrypt 해시와 이메일이 들어 있다. 로그에도 행 수·데이터를
  남기지 않고 통과/실패만 찍는다. 복원 실패 메시지는 행 데이터(COPY 줄)가 섞일 수 있어 로그에서 뺀다.
- **크기**: public 스키마 전체가 약 4MB다(2026-11-02 `pg_total_relation_size` 합, 직접 측정). custom 덤프는 압축이라 그보다 작다.
- **복구 시점 목표(RPO)**: 하루 한 번이라 최대 24시간 치를 잃을 수 있다.
- **멈출 수 있는 경우**: GitHub 문서는 _"공개 레포에서 60일 동안 활동이 없으면 예약 워크플로가 자동으로 꺼진다"_ (번역,
  [GitHub Docs](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule))고
  쓴다. 오래 쉬었다면 Actions 탭에서 다시 켠다.

#### 13-1. 준비 (최초 1회, 사용자)

① **백업 계정** — Supabase SQL Editor에서 `postgres`로 실행한다. 비밀번호는 `openssl rand -hex 24`처럼 따옴표·콜론이 없는
값으로 한다(접속 문자열에 그대로 넣는다).

```sql
create role backup_reader with login password '<비밀번호>' bypassrls;
alter role backup_reader set default_transaction_read_only = on;
grant usage on schema public to backup_reader;
grant select on all tables in schema public to backup_reader;
grant select on all sequences in schema public to backup_reader;
alter default privileges for role postgres in schema public grant select on tables to backup_reader;
alter default privileges for role postgres in schema public grant select on sequences to backup_reader;
```

- `bypassrls`: public 테이블 전부 RLS가 켜져 있고 정책이 0개라 없으면 0행이 덤프된다(12장 표와 같은 이유).
- `default_transaction_read_only`: 쓰기를 못 하게 하는 보조 장치. 실제로는 권한(SELECT만)이 막는다.
- 시퀀스 SELECT: 덤프가 시퀀스의 현재 값을 읽는다.

② **GitHub 시크릿·Variable** — 로컬 터미널(`gh` 로그인 상태)에서. 채울 값은 아래에서 찾는다.

| 자리 | 찾는 곳 |
| --- | --- |
| `<ref>` | `~/.pg_service.conf` `[linksphere-ro]`의 `user=adhoc_readonly.` 뒷부분. 대시보드 Project Settings → General → Project ID와 같다 |
| `<풀러 호스트>` | 같은 파일의 `host=` 줄. 대시보드 상단 Connect → Session pooler에도 있다 |
| `<비밀번호>` | ①에서 정한 값. DB에는 해시만 남아 다시 읽을 수 없다 — 잃었으면 SQL Editor에서 `alter role backup_reader with password '<새 값>';`으로 새로 정한다(권한은 그대로다) |
| `<버킷 이름>`, `SUPABASE_URL` 값 | Lambda 환경변수 `SUPABASE_BUCKET`·`SUPABASE_URL`(4장). 아래처럼 두 키만 읽는다. 지금 남은 버전(273부터)의 환경변수에는 비밀값이 없다(272 이하는 2026-12-23에 지웠다) |

```bash
aws lambda get-function-configuration --region ap-northeast-1 --function-name link-sphere-api:prod --query 'Environment.Variables.[SUPABASE_URL,SUPABASE_BUCKET]' --output text
```

1. **(선택) 비밀번호 확인** — 실행하면 `Password:`가 뜬다. 비밀번호를 넣어 `backup_reader | on`이 나오면 맞고,
   `password authentication failed`면 틀린 것이다. 앞의 `env -u PGPASSWORD`는 터미널에 `PGPASSWORD`가 있을 때 그 값이
   프롬프트 대신 쓰이는 걸 막는다.

   ```bash
   env -u PGPASSWORD /opt/homebrew/opt/libpq/bin/psql "host=<풀러 호스트> port=5432 dbname=postgres user=backup_reader.<ref> sslmode=require" -W -c "select current_user, current_setting('default_transaction_read_only')"
   ```

2. **시크릿** — 실행하면 `Paste your secret`이 뜬다. 거기에 아래 접속 주소를 붙여넣는데, `<…>` 자리는 **꺾쇠까지 지우고**
   실제 값을 넣는다. `✓ Set Actions secret BACKUP_DATABASE_URL …`이 나오면 끝이다. 값을 `--body`로 넘기지 않는다(셸 기록에
   남는다).

   ```bash
   gh secret set BACKUP_DATABASE_URL --repo BAECHAN/link-sphere_BE_NEW
   ```

   붙여넣을 값: `postgresql://backup_reader.<ref>:<비밀번호>@<풀러 호스트>:5432/postgres?sslmode=require`

   포트는 세션 모드 5432다 — 덤프는 세션 설정을 쓰므로 트랜잭션 모드 6543에 붙지 않는다(12장 "왜 따로 두나").

3. **Variable 2개** — 이미지 백업이 "우리 버킷 URL"을 GC와 같은 접두사(`SUPABASE_URL` + `/storage/v1/object/public/` +
   `SUPABASE_BUCKET` + `/`)로 가리는 데 쓴다. 둘 다 이미지 공개 URL에 그대로 보이는 값이라 시크릿이 아니라 Variable(평문)이다.
   `SUPABASE_URL` 끝에는 `/`를 붙이지 않는다.

   ```bash
   gh variable set SUPABASE_URL --repo BAECHAN/link-sphere_BE_NEW --body 'https://<ref>.supabase.co'
   gh variable set SUPABASE_BUCKET --repo BAECHAN/link-sphere_BE_NEW --body '<버킷 이름>'
   ```

③ **버킷** — CloudShell(ap-northeast-1)에서 한 줄씩. 첫 줄은 `"Location"`이 나오면 성공이고, 나머지 세 줄은 아무것도 나오지
않으면 성공이다.

```bash
aws s3api create-bucket --bucket link-sphere-db-backup --region ap-northeast-1 --create-bucket-configuration LocationConstraint=ap-northeast-1
aws s3api put-public-access-block --bucket link-sphere-db-backup --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
aws s3api put-bucket-versioning --bucket link-sphere-db-backup --versioning-configuration Status=Enabled
aws s3api put-bucket-lifecycle-configuration --bucket link-sphere-db-backup --lifecycle-configuration '{"Rules":[{"ID":"db-30d","Filter":{"Prefix":"db/"},"Status":"Enabled","Expiration":{"Days":30},"NoncurrentVersionExpiration":{"NoncurrentDays":30}}]}'
```

④ **역할 권한** — 배포 역할 `link-sphere-be-deploy`(1장)에 인라인 정책 `db-backup`을 붙인다. 쓰기(PutObject)와 `storage/`
목록 조회만 주고 읽기·삭제는 주지 않는다 — 역할이 새도 백업을 읽거나 지울 수 없다(덮어쓰기는 버전 관리가 막는다).
**정책 이름을 `deploy`로 쓰면 기존 배포 정책을 통째로 덮어쓴다.** CloudShell에서 실행하고, 아무것도 나오지 않으면 성공이다.

```bash
aws iam put-role-policy --role-name link-sphere-be-deploy --policy-name db-backup --policy-document '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"s3:PutObject","Resource":["arn:aws:s3:::link-sphere-db-backup/db/*","arn:aws:s3:::link-sphere-db-backup/storage/*"]},{"Effect":"Allow","Action":"s3:ListBucket","Resource":"arn:aws:s3:::link-sphere-db-backup","Condition":{"StringLike":{"s3:prefix":"storage/*"}}}]}'
```

⑤ **확인** — 권한 확인은 CloudShell에서 한다(로컬 `link-sphere-user`에는 IAM 권한이 없다, 1장).

```bash
aws iam simulate-principal-policy --policy-source-arn "arn:aws:iam::$(aws sts get-caller-identity --query Account --output text):role/link-sphere-be-deploy" --action-names s3:PutObject s3:GetObject s3:DeleteObject --resource-arns arn:aws:s3:::link-sphere-db-backup/db/test.dump --query 'EvaluationResults[].[EvalActionName,EvalDecision]' --output text
```

아래처럼 나와야 한다. 올리기만 되고 읽기·지우기는 막혀 있다는 뜻이다.

```
s3:PutObject     allowed
s3:GetObject     implicitDeny
s3:DeleteObject  implicitDeny
```

`db-backup.yml`이 main에 병합된 뒤 로컬 터미널에서 한 번 수동으로 돌린다. 성공하면 `db/`에 덤프 1개, `storage/comments/`에
참조 이미지들이 생긴다.

```bash
gh workflow run "DB Backup" --repo BAECHAN/link-sphere_BE_NEW --ref main
aws s3 ls s3://link-sphere-db-backup/ --recursive
```

**적용 기록** — 2026-11-02에 ①~⑤를 마쳤다.

- 첫 수동 실행([run 41391701937](https://github.com/BAECHAN/link-sphere_BE_NEW/actions/runs/41391701937))이 약 2분 20초에
  성공했다. `db/2026-11-02.dump` 1.5MB, `storage/comments/` 이미지 33개가 생겼고 실패 이슈는 없었다. 로그에는 통과 문구만 있다.
- 같은 날 그 덤프로 13-3 리허설을 했다. 세 테이블을 뺀 15개 테이블의 행 수가 운영과 모두 같았고, 세션 테이블은 0행이었다.
- 상세: [#149 검증 댓글](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/149#issuecomment-6569535571)

#### 13-2. 복구 (DB나 Storage를 잃었을 때)

1. **덤프 받기** — 버킷을 읽을 수 있는 자격증명(콘솔 CloudShell 등)으로: `aws s3 ls s3://link-sphere-db-backup/db/` →
   `aws s3 cp s3://link-sphere-db-backup/db/<날짜>.dump .` 덤프에는 이메일과 비밀번호 해시가 그대로 들어 있다. CloudShell이나
   컨테이너 안에서 처리하고, 로컬에 받았으면 복구가 끝난 뒤 지운다(`docs/DATA-PROTECTION.md`).
2. **대상 DB 준비** — 새 Supabase 프로젝트(또는 같은 프로젝트의 비운 public)의 SQL Editor에서
   `create extension if not exists vector with schema extensions;`. `posts.embedding`이 `extensions.vector`다.
   `bookmarks.user_id`의 기본값 `auth.uid()`는 Supabase 프로젝트에 원래 있다(운영 스키마가 이미 이 함수를 쓴다). 같은 프로젝트면
   `drop schema if exists flyway cascade;`도 실행한다. 덤프가 이 스키마를 만들기 때문에, 남아 있으면 복원 전체가 취소된다.
3. **복원** — Supabase에는 public 스키마가 이미 있어 덤프 목차에서 스키마 항목만 빼고 복원한다(2026-11-02 public이 있는
   DB로 로컬 리허설해 18개 테이블 복원 확인). 접속은 새 프로젝트의 세션 풀러 5432, `postgres` 사용자다.

   ```bash
   docker run --rm -v "$PWD:/backup" pgvector/pgvector:pg17 sh -c "pg_restore --list /backup/<날짜>.dump | grep -vE 'SCHEMA - public|COMMENT - SCHEMA public' > /backup/toc.list"
   docker run --rm -e DATABASE_URL='<새 DB 접속 문자열>' -v "$PWD:/backup:ro" pgvector/pgvector:pg17 sh -c 'pg_restore --dbname="$DATABASE_URL" --use-list=/backup/toc.list --no-owner --no-privileges --exit-on-error --single-transaction /backup/<날짜>.dump'
   ```

4. **권한·RLS 확인** — 역할은 덤프에 없으니 12장 `adhoc_readonly`와 13-1의 `backup_reader`, 16-1 ①의 SQL을 다시 실행한다.
   이미 복원된 실행 기록에는 `grant select on flyway.flyway_schema_history to backup_reader, adhoc_readonly;`도 준다.
   실행 기록이 없는 옛 덤프(2026-12-16 이전)였으면 이 줄 대신 16-1 ④와 ⑤를 한다. 프로젝트가 바뀌었으면 16-1 ③의 시크릿도 바꾼다.
   RLS 켜짐은 덤프에 들어 있어 복원된다. 아래 조회가 0행이어야 한다(RLS가 꺼진 테이블은 anon 키로 읽힌다):
   `select relname from pg_class where relnamespace = 'public'::regnamespace and relkind = 'r' and not relrowsecurity;`
5. **Storage** — DB만 잃었으면 원본 객체는 그대로다. 프로젝트가 바뀌었으면 공개 버킷 `comments`를 만들고
   `aws s3 sync s3://link-sphere-db-backup/storage/comments ./comments`(13-3의 lookup 역할 자격증명으로)로 받은 파일을 같은 이름으로 올린다(대시보드
   Storage). 그다음 DB 안 URL의 프로젝트 주소를 바꾼다:
   `update comments set content = replace(content, 'https://<옛 ref>.supabase.co', 'https://<새 ref>.supabase.co');`,
   `update members set image = replace(image, 'https://<옛 ref>.supabase.co', 'https://<새 ref>.supabase.co');`
   검사를 거친 새 이미지를 잃었으면 `storage/uploads/`의 파일을 FE 버킷 `uploads/`에 `image/webp`로 되돌린다. 주소는 바꾸지 않는다. 사본은
   백업에 없으므로 같은 원본을 `<id>_800.webp`·`<id>_160.webp` 이름으로도 올린다(크기만 크고 화면은 나온다).
6. **앱 전환** — 값을 있는 자리에서 바꾼다. DB 비밀번호(프로젝트가 바뀌었으면 Supabase 키도)는 Parameter Store에서 바꾼다(4장 4-1
   "값을 바꿀 때" 1번). `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`(프로젝트가 바뀌었으면 `SUPABASE_URL`도, 4장 표)은 Lambda 콘솔 →
   Configuration → Environment variables에서 바꾼다. 값은 버전에 묶이므로 새 버전을 발행해 `prod`를 옮긴다
   (`docs/LAMBDA-CONFIG-ROLLBACK.md` "롤백 커맨드" 2번 주석과 같은 이유). 환경변수를 하나도 바꾸지 않았으면 아래 `publish-version`이 새
   버전을 만들지 않을 수 있으니(4-1 "값을 바꿀 때" 2번) 아래 명령 대신 BE 배포를 실행한다. 환경변수를 바꿨으면 Parameter Store를 먼저 고친 뒤
   CloudShell에서 아래를 실행한다:

   ```bash
   aws lambda wait function-updated --function-name link-sphere-api
   V=$(aws lambda publish-version --function-name link-sphere-api --query Version --output text)
   aws lambda update-alias --function-name link-sphere-api --name prod --function-version "$V"
   ```

7. **결과** — 세션이 비어 모두 다시 로그인한다. 마지막 백업 뒤의 변경(최대 24시간)은 잃는다.

#### 13-3. 로컬 복원 리허설

덤프가 실제로 쓸 수 있는지 사람이 한 번씩 확인하는 절차다(워크플로도 매번 같은 복원을 하지만 행 수는 남기지 않는다).
덤프에는 이메일·bcrypt 해시가 들어 있어 **디스크에 받지 않고 컨테이너 안으로 바로 받는다** — 컨테이너를 지우면 같이 사라진다.
버킷을 읽을 수 있는 자격증명이 필요하다. 로컬 `link-sphere-user`는 2026-11-06부터 직접 읽지 못해 CDK lookup 역할을 맡는다(목록 조회로 확인. 배포 역할은 읽지 못한다).
로컬 터미널에서 한 줄씩. `<날짜>`는 둘째 줄 출력에서 고른다:

```bash
read -r K S T <<< "$(aws sts assume-role --role-arn "arn:aws:iam::$(aws sts get-caller-identity --query Account --output text):role/cdk-hnb659fds-lookup-role-$(aws sts get-caller-identity --query Account --output text)-ap-northeast-1" --role-session-name rehearsal --query 'Credentials.[AccessKeyId,SecretAccessKey,SessionToken]' --output text)"
AWS_ACCESS_KEY_ID=$K AWS_SECRET_ACCESS_KEY=$S AWS_SESSION_TOKEN=$T aws s3 ls s3://link-sphere-db-backup/db/
docker run -d --name bk-rehearsal -e POSTGRES_PASSWORD=postgres pgvector/pgvector:pg17
AWS_ACCESS_KEY_ID=$K AWS_SECRET_ACCESS_KEY=$S AWS_SESSION_TOKEN=$T aws s3 cp --only-show-errors s3://link-sphere-db-backup/db/<날짜>.dump - | docker exec -i bk-rehearsal sh -c 'cat > /tmp/db.dump'
until docker exec bk-rehearsal pg_isready -q -h 127.0.0.1 -U postgres; do sleep 2; done
docker exec bk-rehearsal psql -q -U postgres -v ON_ERROR_STOP=1 -c "CREATE SCHEMA extensions; CREATE EXTENSION vector WITH SCHEMA extensions; CREATE SCHEMA auth; CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS 'SELECT NULL::uuid'; DROP SCHEMA public CASCADE;"
docker exec bk-rehearsal pg_restore -U postgres -d postgres --exit-on-error --single-transaction --no-owner --no-privileges /tmp/db.dump
Q="select tablename || ' ' || (xpath('/row/c/text()', query_to_xml(format('select count(*) as c from %I.%I', schemaname, tablename), false, true, '')))[1]::text from pg_tables where schemaname = 'public' and tablename not in ('member_sessions', 'member_action_tokens', 'auth_rate_limits', 'password_attempts') and has_any_column_privilege(format('%I.%I', schemaname, tablename), 'SELECT') order by 1"
diff <(docker exec bk-rehearsal psql -U postgres -At -c "$Q") <(/opt/homebrew/opt/libpq/bin/psql "service=linksphere-ro" -At -c "$Q") && echo "행 수 모두 같음"
docker rm -f bk-rehearsal
```

- `until` 줄은 진짜 서버가 TCP를 열 때까지 기다린다(초기화 중에 뜨는 임시 서버는 소켓만 연다).
- `pg_restore`는 성공하면 아무것도 출력하지 않는다.
- 마지막 비교는 데이터를 덤프하지 않는 네 테이블을 뺀 테이블마다 행 수를 세어 운영과 나란히 본다. 운영은 12장 읽기 전용
  계정으로만 읽는다. 백업 뒤에 바뀐 테이블만 다르게 나와야 한다. 행 수는 화면에서만 보고 이슈·PR에 옮기지 않는다(공개 레포).

#### 13-4. 실패했을 때와 바꿀 때

실패하면 라벨 `db-backup` 이슈가 열리고(이미 열려 있으면 생략) 다음 성공 때 닫힌다. 실패한 스텝으로 원인을 좁힌다:

| 실패한 스텝 | 먼저 볼 것 |
| --- | --- |
| 덤프 | 시크릿 값(비밀번호·`backup_reader.<ref>`·5432), Supabase 상태. `permission denied`면 그 테이블을 `postgres`가 아닌 역할이 만들어 기본 권한이 안 붙은 것 — `grant select on <테이블> to backup_reader;` |
| 복원 검증 | 운영에 새 의존(다른 확장·스키마)이 생겼다 — 13-3 리허설로 재현하고 워크플로의 사전 준비 SQL에 더한다 |
| 덤프 업로드 | 버킷·정책 이름 — 13-1 ⑤의 `simulate-principal-policy` |
| Storage 이미지 백업 | 레포 Variable `SUPABASE_URL`·`SUPABASE_BUCKET`이 없거나 틀렸다(13-1 ②). 아니면 DB가 참조하는 이미지가 Storage나 FE 버킷 `uploads/`에 없다(깨진 이미지) — 실패 개수만 로그에 있다. 운영자가 완전히 지운 사진을 다른 댓글이나 프로필이 아직 쓸 때도 이렇게 된다([`CONTENT-MODERATION.md`](./CONTENT-MODERATION.md) §7-2의 3번) |
| 마이그레이션 실행 기록 확인 | 그날의 DB·이미지 백업은 이미 올라갔다. 16-1 ①(스키마와 권한)과 ④(기준점 기록)를 했는지 본다 |

- **덤프 이미지 바꾸기**: 워크플로의 `PG_IMAGE`는 다이제스트로 고정돼 있다(DB 접속 문자열을 받는 컨테이너라 태그가 바뀌어도
  모르게 다른 이미지가 돌지 않게). 올릴 때는 `docker buildx imagetools inspect pgvector/pgvector:pg17`의 `Digest` 값으로
  바꾼다. pg_dump는 서버보다 메이저 버전이 같거나 높아야 하므로, Supabase가 Postgres 18로 올라가면 태그도 `pg18`로 바꾼다.
  구조 비교(16장)의 `schema-drift-check.yml`과 `deploy.yml`도 같은 값을 쓰므로 함께 바꾼다.
- **새 테이블**: `postgres`로 만들면 기본 권한으로 자동으로 백업된다. 세션처럼 계속 바뀌는 데이터면 워크플로의
  `--exclude-table-data`에 더한다.

### 14. og 이미지 사본 (컬럼 추가 + 기존 글 소급) — 적용 완료 (컬럼·소급 2026-11-25)

글을 등록하거나 링크를 바꾸면 BE가 og 이미지를 받아 줄인 사본을 FE 버킷(서울, `link-sphere-fe-bucket`)의 `og-thumbnails/`에
올리고 `posts.og_image_thumbnail`에 `https://linksphere.click/og-thumbnails/<이름>`을 적는다. 동작과 값은
[`OG-THUMBNAIL.md`](./OG-THUMBNAIL.md), 계획은 FE `docs/plans/2026-11-25-og-thumbnail.md`다. 이 장은 운영에 들이는 순서만 적는다.

- **권한·배포 제외는 다른 저장소에서 끝났다**: API Lambda 역할의 `og-thumbnails/*` 쓰기·지우기 정책(infra #47), FE 배포
  `s3 sync --delete`의 `og-thumbnails/*` 제외(FE #689).
- **Lambda 환경변수는 바꾸지 않는다**: `LambdaHandler`가 init에서 `app.og-thumbnail.storage=s3`를 넣고, 버킷·리전·접두어·공개 주소는
  `application.yml`의 `app.og-thumbnail`에 있다. 로컬·테스트 기본값은 `skip`이라 사본을 만들지 않는다.

적용 순서(`CHANGELOG.md` `[Unreleased] > Migration` 참고):

1. `sql/add_posts_og_image_thumbnail.sql`을 코드 배포 **전에** 세션 풀러(5432)로 실행한다(2026-11-25 사용자가 Supabase SQL Editor로 실행함). 컬럼 없이 새 코드가
   나가면 `posts`를 읽는 모든 요청이 500이다.
2. 코드가 `prod`로 배포되고 5회 연속 invoke 게이트를 통과한 뒤, 다음 새 글에 사본이 생기는지 본다(CloudWatch의
   `[OgThumbnail] 사본 저장` 또는 `사본 없음 - … reason: …`, 12장 계정으로 `og_image_thumbnail`).
3. 기존 글을 소급한다. 첫 호출은 1건만 처리한다:
   ```bash
   echo '{"linksphereJob":"og-thumbnail-backfill","limit":1}' > /tmp/og-backfill-event.json
   aws lambda invoke --function-name link-sphere-api:prod --region ap-northeast-1 \
     --cli-read-timeout 150 --log-type Tail \
     --payload fileb:///tmp/og-backfill-event.json /tmp/out.json \
     --query 'LogResult' --output text | base64 -d
   ```
   로그 끝의 요약 한 줄을 본다:
   `[OgThumbnailBackfill] 완료 - processed=1, stored=1, failed=0, failures={}, remaining=N, nextCursor=<글 id>, deadlineReached=false`.
   `stored=1`이면 요약 바로 위 `[OgThumbnail] 사본 저장 - postId: …, url: …`의 주소를 열어 사본을 눈으로 확인한다.
4. 확인되면 요약의 `nextCursor`를 넣어 남은 글을 이어 처리한다. `remaining=0`이 될 때까지 매번 새 `nextCursor`로 반복한다:
   ```bash
   echo '{"linksphereJob":"og-thumbnail-backfill","limit":50,"cursor":"<nextCursor>"}' > /tmp/og-backfill-event.json
   ```
   (같은 `aws lambda invoke` 명령). 한 호출은 90초 마감(`BatchJobLimits`)에서 멈추고 `deadlineReached=true`를 남긴다 — 그때도
   `nextCursor`로 이어 가면 된다.

- **`--cli-read-timeout 150`을 빼지 않는다**: AWS CLI의 읽기 한도 기본값은 60초이고, 읽기 시간 초과는 재시도 대상이라 같은
  호출이 최대 세 번 나간다. 소급 한 번은 90초 + 마지막 한 건까지 걸릴 수 있어, 기본값이면 첫 호출이 도는 중에 같은 소급이 또 돈다
  (사본 이름이 같아 결과는 같지만 일이 겹친다). 근거는 로컬 설치본 awscli 2.34.14의 `awscli/data/cli.json`(`cli-read-timeout`
  설명 "The default value is 60 seconds")과 `awscli/botocore/retries/standard.py`(`ReadTimeoutError`의 상위 `HTTPClientError`가 일시
  오류, 기본 3회)다. CloudShell의 CLI 버전은 확인하지 않았다. 150초는 Lambda 타임아웃(120초)보다 길게 잡은 값이다.
- **못 만든 글은 표시하지 않는다**: WebP·404 같은 글은 컬럼이 null로 남고 FE가 원본을 그린다. cursor가 지나간 글은 다시 읽지
  않으므로 영구 실패가 있어도 소급은 끝난다. 요약의 `failures`는 `이유@사이트` → 건수다(이유 목록은 `OG-THUMBNAIL.md` §7).
  cursor 없이 다시 부르면 실패한 글을 처음부터 다시 시도한다.
- **일부 글만 다시 판단받게 할 때**(예: 규칙이 바뀌어 사본이 원본보다 큰 글, `OG-THUMBNAIL.md` §8): 사용자가 그 글의 사본 주소만
  비운다 — `UPDATE posts SET og_image_thumbnail = NULL WHERE og_image_thumbnail IS NOT NULL AND id IN ('<글 id>', …);`. 실행 전후로
  12장 계정으로 행 수를 맞춰 보고, 바로 위 3번 명령(cursor 없이 `limit 1`)부터 다시 돌려 4번처럼 `nextCursor`로 이어 간다. 소급은 사본이 없는 글만 고르므로
  비운 글과 전부터 실패하던 글만 다시 본다.
- **진행 확인**(12장 계정): `SELECT count(*) FILTER (WHERE og_image_thumbnail IS NOT NULL), count(*) FROM posts WHERE og_image IS
  NOT NULL AND og_image <> '';`
- **되돌릴 때**: 옛 코드는 컬럼과 사본을 읽지 않아 코드만 되돌려도 API는 돈다. 다만 옛 코드는 링크를 바꿔도 사본 주소를 비우지
  않는다. FE가 `ogImageThumbnail`을 그리는 동안(FE 계획 PR 4 뒤) 되돌렸으면, 그 사이 링크를 바꾼 글의 카드에 옛 그림이 남는다.
  이때는 사용자가 `UPDATE posts SET og_image_thumbnail = NULL;`을 실행해 모든 카드를 원본으로 돌린다. 남은 사본은 아무 글도 가리키지
  않는 파일일 뿐이다.

### 15. 이미지 업로드 검사 (표 추가 + 격리 버킷)

사용자가 올린 파일을 비공개 격리 버킷에 받고, 검사 함수가 파일 내용으로 판정해 새로 그린 것만 FE 버킷의 `uploads/`로 옮긴다.
계획은 FE `docs/plans/2026-12-15-image-upload-main.md`다. 이 장은 운영에 들이는 순서만 적는다.

```mermaid
flowchart LR
  F["브라우저"] -->|"1. POST /upload/image"| B["BE"]
  F -->|"2. PUT(주소마다 한 번)"| Q[("격리 버킷")]
  Q -->|"3. S3 알림"| P["검사 함수"]
  P -->|"4. 사본 3개와 result.json"| Q
  F -->|"5. POST …/complete 반복"| B
  B -->|"6. 통과하면 복사"| S[("FE 버킷 uploads/")]
```

- **권한·버킷·검사 함수는 infra 저장소에 있다**(`lib/image-upload.ts`). 이 코드보다 먼저 배포한다.
- **Lambda 환경변수는 바꾸지 않는다**: `LambdaHandler`가 init에서 `app.image-upload.storage=s3`를 넣고, 나머지는 `application.yml`의
  `app.image-upload`에 있다. 로컬·테스트 기본값은 `off`라 업로드 시작이 500으로 끝난다. 로컬에서 운영 버킷에 올리지 않게 한 것이다.
  이때도 연결된 DB에는 `PENDING` 행이 하나 남는다.
- **주소 하나로 한 번만 올린다**(2026-12-29): 서명에 `If-None-Match: *`(같은 이름이 없을 때만 저장)를 넣는다(`S3ImageStorage.createUploadUrl`).
  올리는 쪽이 이 헤더를 빠뜨리면 403, 이미 올린 주소면 412다. 그래서 infra(버킷 CORS가 헤더를 받음) → FE(헤더를 보냄) → BE 순서로
  배포하고, 되돌릴 때는 BE부터 한다. 순서가 어긋나면 이미지 올리기가 모두 실패한다. 글과 댓글 쓰기는 그대로다.

적용 순서(`CHANGELOG.md` `[Unreleased] > Migration` 참고):

1. infra PR이 운영에 적용됐는지 확인한다.
2. `sql/create_uploaded_images.sql`을 코드 배포 **전에** 실행한다. 표 없이 나가면 `/upload/image`가 500이고
   11장의 고아 이미지 정리 전체가 실패한다. 다른 API는 그대로다.
3. 배포 뒤 로그인한 채 작은 이미지를 하나 올려 `uploaded_images`에 `READY` 행이 생기는지 12장 계정으로 본다.

**지울 때:** 댓글을 지우거나 고치면 커밋 뒤에 사본 3개와 기록을 함께 지운다(`UploadedImageCleaner`). 올렸지만 등록하지 않은
이미지는 `DELETE /upload/image/{uploadId}`로 지운다. 실패하거나 프로필 사진을 바꿔 남은 것은 11장의 정리가 지운다. 지운 이미지도 CloudFront에는 최대 하루 남는다. 매일 백업(13장)은 원본만 챙긴다.

**되돌릴 때:** 옛 업로드 API는 2026-12-16에 지웠다. 옛 방식으로 돌아가려면 그 제거를 먼저 되돌려 배포하고, 그다음 FE, 마지막으로 새 API를
되돌린다. FE만 되돌리면 이미지를 올릴 수 없다. 표는 두어도 된다. 지우면(`DROP TABLE uploaded_images;`) 이미 공개된
파일의 목록이 사라져 정리 잡이 그 파일을 찾지 못하므로, BE를 되돌린 뒤 남은 이미지가 없을 때만 지운다.

### 16. DB 마이그레이션 (Flyway)

**마이그레이션**은 DB 구조를 바꾸는 SQL 파일이고, **Flyway**는 그 파일을 번호 순서대로 한 번씩 실행하고 DB 안의 표에 기록하는 도구다.
계획과 고른 이유는 `docs/plans/2026-12-16-schema-migrations.md`에 있다.

**왜 만들었나 (전과 후)** — "SQL을 먼저 실행하고 코드를 배포한다"는 순서를 전에는 사람이 기억해서 지켰고, 2026-12-16(#258)부터는 배포가
지킨다.

폴더 고정 기능(#127)을 예로 들면, 새 코드는 `bookmark_folders` 표의 `pinned_at` 열을 읽는데 운영 DB에는 아직 그 열이 없었다. 그래서
사용자가 [`add_bookmark_folders_pinned_at.sql`](../src/main/resources/sql/add_bookmark_folders_pinned_at.sql)을 운영에 직접 실행한 뒤
코드를 배포해야 했다. 전에는 `deploy` 작업 하나가 검사부터 배포까지 했고, 운영에 SQL을 실행했는지 보는 단계가 없었다.

```mermaid
flowchart LR
  S["사용자가 운영 DB에<br/>SQL을 직접 실행"] --> M["병합"] --> D["deploy: 검사, 빌드, 배포"] --> O["새 코드가 정상 동작"]
  F["SQL 실행을 잊음"] --> M2["병합"] --> D2["deploy: 그대로 진행"] --> X["새 코드가 없는 열을 읽음<br/>폴더를 읽는 API가 모두 실패"]
```

배포 중의 연속 호출 검증("배포 흐름" 13번)도 이것을 다 잡지는 못했다. 로그인하지 않은 글 목록과 로그아웃만 부르기 때문이다.
글 목록이 읽는 `posts`·`members`의 열이 없으면 검증이 실패해 운영은 옛 버전으로 남지만, 폴더처럼 검증이 읽지 않는 표는 그대로 통과했다.
2027-01-02부터는 배포 단계 13-1번이 데모 계정으로 로그인해 폴더·북마크·알림·내 댓글도 읽으므로 이 예는 승격 전에 막힌다. 글쓰기처럼 저장할 때만 쓰는
열은 지금도 잡지 못한다.
나머지는 SQL 파일의 주석과 `CHANGELOG.md`에 적은 "배포 전에 실행"이라는 글을 사람이 읽고 챙겼다. 잊어서 장애가 났다는 기록은 찾지 못했고,
사고가 나기 전에 막은 것이다.

| | 전 | 후 |
| --- | --- | --- |
| SQL을 실행하는 것 | 사용자가 직접 | 사용자가 승인하면 `migrate`가 실행 |
| SQL을 잊으면 | 코드가 먼저 나갈 수 있음 | 배포가 멈추고 승인을 기다림 |
| 운영에 실행했는지 확인 | 변경 이력과 주석을 찾아 읽음 | DB에 번호별로 기록됨 |

**작업이 셋인 이유** — `migrate`가 가운데에 들어가면서 `deploy` 하나가 앞뒤로 나뉘었다. 검사는 DB를 바꾸기 전에, 코드 배포는 바꾼 뒤에
해야 하기 때문이다. `test`의 검사는 전에도 `deploy` 안에서 하던 것이고, 실행할 SQL을 찾는 일만 새로 생겼다. 작업을 나눈 덕분에 구조를
바꾸는 계정의 비밀번호는 승인받은 작업만 읽는다. Actions 화면에서 `migrate`가 "skipped"이고 `deploy`가 성공했으면 실행할 SQL이 없는
배포라는 뜻이고, 정상이다.

지금의 구성은 다음과 같다.

| 무엇 | 어디 |
| --- | --- |
| 번호 붙은 SQL | `src/main/resources/db/migration/V<번호>__<영문 설명>.sql`. `V1__baseline.sql`은 2026-12-16의 운영 구조다 |
| 실행 기록 | 운영 DB의 `flyway.flyway_schema_history`. 12장 계정으로 읽을 수 있다 |
| 실행하는 것 | `scripts/db/flyway.sh`. 운영에는 `deploy.yml`의 `migrate` 작업이 `production-db` 환경의 승인을 받은 뒤에만 실행한다 |
| 테스트 | 통합 테스트가 같은 파일을 1번부터 실행해 DB를 만든다 |
| 번호를 붙이기 전의 SQL | `src/main/resources/sql/`. 지난 기록이라 다시 실행하지 않는다 |

앱은 기동할 때 마이그레이션을 실행하지 않는다. Flyway는 테스트 의존성이라 운영 JAR에 들어가지 않는다.

```mermaid
flowchart TD
  M["병합"] --> T["test: 검사와 테스트<br/>운영의 실행 기록과 파일을 비교"]
  T -->|"기록을 읽지 못함"| X["배포 안 함<br/>옛 코드가 계속 돈다"]
  T -->|"실행할 SQL 없음"| D["deploy: 코드 배포"]
  T -->|"실행할 SQL 있음"| W["멈춤: 사용자 승인 대기<br/>실행 요약에 SQL을 보여 줌"]
  W -->|"승인"| G["migrate: validate, migrate"]
  W -->|"거절"| X
  G -->|"성공"| D
  G -->|"실패"| X
```

**SQL 파일을 쓸 때**

- **지금 운영에서 도는 코드가 새 구조에서도 동작해야 한다.** SQL이 먼저 실행되고 새 코드는 몇 분 뒤에 나가며, 배포가 실패하면 옛 코드가
  계속 돈다. 열을 더할 때는 비워 둘 수 있게 하거나 기본값을 준다. 열이나 표를 지우거나 이름을 바꿀 때는, 그것을 쓰지 않는 코드를 먼저 배포하고
  다음 PR에서 지운다. 기계가 막지 못하므로 PR에서 직접 본다.
- 번호는 `main`의 마지막 번호보다 큰 다음 번호다. 병합된 파일은 고치거나 지우지 않는다(CI `check`의 `scripts/check-migrations.sh`가 막는다).
  운영에 실행된 적이 없는 파일만 예외다(아래 "실패한 파일 고치기").
- 표 이름은 `public.posts`처럼 스키마까지 적는다. 이름만 적어 새 표를 만들면 실행 기록용 `flyway` 스키마에 생긴다
  (`DBCatalogRulesIntegrationTest`가 막는다).
- 파일 하나가 트랜잭션 하나로 실행된다. 중간에 실패하면 그 파일은 전부 되돌려지고 기록도 남지 않는다.
- **이미 쓰고 있는 표를 여러 개 바꿀 때는 표마다 파일을 나눈다.** 트랜잭션이 끝날 때까지 바꾼 표를 모두 잠그고 있어, 같은 표들을 다른 순서로
  읽는 요청과 서로 기다리다(교착) 요청이 실패할 수 있다. V3이 표 10개를 한 파일에서 바꾸는 동안 요청 1건이 이렇게 409로 끝났다
  (2026-12-16 22:08). 로컬에서 0.03초 걸린 SQL이 운영에서는 2.8초 걸렸으니 로컬 시간으로 안심하지 않는다.
- **이미 쓰고 있는 표에 칸을 더하고 그 칸이 비었는지로 목록을 거를 때는, 같은 파일 끝에 `ANALYZE public.<표>;`를 넣는다.** 새 칸은 통계가 없어
  Postgres가 조건에 맞는 행을 아주 적게 어림한다. 그러면 색인을 따라 읽던 목록이 표 전체를 읽고 정렬하는 쪽으로 바뀔 수 있다. 통합
  테스트는 색인의 순서대로 읽을 수 있는 모양인지만 보므로(`CursorPaginationIntegrationTest`) 통계를 빠뜨린 것은 잡지 못한다. 처음 겪은 일은
  [`CONTENT-MODERATION.md`](./CONTENT-MODERATION.md) §10에 있다.
- 되돌리는 기능은 없다. 되돌릴 때도 다음 번호의 SQL을 새로 쓴다.

**승인하는 법** — 승인은 사용자만 한다. Actions 탭에서 멈춘 배포를 열어 아래쪽 실행 요약의 SQL을 읽고, Review deployments →
`production-db` → Approve and deploy를 누른다. 운영에 실행하지 않으려면 Reject를 누른다.

- 승인을 기다리는 동안 뒤에 병합한 배포도 기다린다. 여러 개가 밀리면 중간 것은 취소되고 가장 나중에 들어온 것만 남는다.
- 거절해도 파일은 저장소에 남아 다음 배포가 다시 승인을 묻는다. 실행하지 않기로 했으면 아래 "실패한 파일 고치기"대로 지운다.

**멈췄을 때**

| 멈춘 곳 | 할 일 |
| --- | --- |
| `test`의 "운영에 실행할 SQL 확인" | 실행 기록을 읽지 못한 것이다. 13-4의 "덤프" 행처럼 `BACKUP_DATABASE_URL`과 Supabase 상태를 보고 다시 실행한다 |
| `migrate`의 `password authentication failed` | `FLYWAY_PASSWORD`가 틀렸다. 16-1 ③대로 다시 넣고 Re-run failed jobs를 누른다 |
| `migrate`의 `Validate failed` | 이미 실행한 파일이 바뀌었다. 파일을 원래대로 되돌리는 PR을 낸다(이때도 `migration-not-applied` 라벨이 있어야 CI를 통과한다). 공백이나 주석만 바뀐 것을 그대로 둘 때만 "DB Admin"의 `repair`로 기록을 맞춘다 |
| `migrate`의 SQL 오류 | 그 파일은 전부 되돌려졌고 앞 번호까지만 실행됐다. 코드는 배포되지 않았다. 아래 "실패한 파일 고치기"를 따른다 |
| `deploy` | SQL은 이미 실행됐고 옛 코드가 새 구조에서 돈다. 일시적인 오류면 Re-run failed jobs를 누르고, 코드가 원인이면 고친 PR을 병합한다. 어느 쪽이든 SQL은 다시 실행하지 않는다 |

**다시 실행하기 전에 뒤의 배포가 있는지 본다.** Re-run은 그때의 커밋을 다시 배포한다. 그 뒤에 병합한 배포가 이미 끝났으면 새 코드 위에 옛
코드가 올라간다. 뒤의 배포가 있으면 Re-run 대신 `gh workflow run deploy.yml --repo BAECHAN/link-sphere_BE_NEW --ref main`으로 지금 `main`을
배포한다.

**실패한 파일 고치기** — 운영에서 실패했거나 승인을 거절한 파일이 남아 있으면 그 뒤의 배포가 모두 막힌다. 병합된 파일이지만 운영에 실행된 적이
없으니 고치거나 지워도 된다.

1. 실행된 적이 없는지 12장 계정으로 확인한다. 그 번호가 나오지 않아야 한다.

   ```bash
   /opt/homebrew/opt/libpq/bin/psql "service=linksphere-ro" -c "select version, description, installed_on from flyway.flyway_schema_history order by installed_rank"
   ```

2. 파일을 고치거나 지우는 PR을 열고 `migration-not-applied` 라벨을 붙인다. 사용자가 그러기로 정한 뒤에만 붙인다. 라벨은 CI `check`의 수정·삭제 금지만 풀고 번호 검사는 그대로 한다.
   라벨을 나중에 붙였으면 `check`만 다시 실행한다.
3. 병합하면 새 배포가 고친 SQL로 승인을 다시 묻는다. 이미 실행된 파일을 잘못 고쳤으면 다음 번호의 SQL을 실행할 때
   `validate`가 막는다. 그 전의 배포는 막지 못하므로 1번 확인을 빠뜨리지 않는다.

#### 16-1. 준비 (최초 1회, 사용자)

①~③은 이 구성을 병합하기 전에, ④·⑤는 병합한 뒤 다음 03:23 KST(매일 백업) 전에 한다. ④가 늦으면 백업과 구조 비교가 실패로 끝나 이슈가
열린다. 그래도 DB와 이미지 백업은 올라가고, 앱은 영향을 받지 않는다.

① **실행 기록을 둘 스키마** — Supabase SQL Editor에서 `postgres`로 실행한다. 읽기 전용 계정 둘이 기록을 읽어야 구조 비교와 백업이 된다.

```sql
create schema if not exists flyway;
grant usage on schema flyway to backup_reader, adhoc_readonly;
alter default privileges for role postgres in schema flyway grant select on tables to backup_reader, adhoc_readonly;
```

② **`production-db` 환경** — GitHub 저장소 Settings → Environments. 2026-12-16에 만들었다. 다시 만들 때는 승인자(Required reviewers)를
사용자로, 배포 브랜치를 `main`으로 제한하고, 관리자 우회를 끈다. "Prevent self-review"는 켜지 않는다(시작한 사람과 승인하는 사람이 같다).
없는 환경을 가리키는 워크플로를 실행하면 GitHub가 [승인 없는 환경을 새로 만들므로](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments),
지웠으면 ④ 전에 반드시 다시 만든다.

③ **환경 시크릿 3개** — 로컬 터미널에서 한 줄씩 실행하면 `Paste your secret`이 뜬다. 값을 `--body`로 넘기지 않는다(셸 기록에 남는다).
클립보드에서 바로 넣는 명령(`pbpaste | …`)을 쓸 때는 명령을 먼저 붙여 넣고 비밀번호를 복사한 뒤 Enter를 누른다. 순서가 바뀌면 비밀번호 대신
명령이 저장된다(2026-12-16에 `baseline`이 두 번 실패한 원인).

| 시크릿 | 값 |
| --- | --- |
| `FLYWAY_URL` | `jdbc:postgresql://<풀러 호스트>:5432/postgres?sslmode=require`. 호스트를 찾는 곳은 13-1 ②의 표와 같다 |
| `FLYWAY_USER` | `postgres.<ref>`. 표의 주인이라야 구조를 바꿀 수 있다 |
| `FLYWAY_PASSWORD` | 그 계정의 비밀번호(앱이 쓰는 것과 같다). 비밀번호를 바꾸면 여기도 바꾼다 |

```bash
gh secret set FLYWAY_URL --env production-db --repo BAECHAN/link-sphere_BE_NEW
gh secret set FLYWAY_USER --env production-db --repo BAECHAN/link-sphere_BE_NEW
gh secret set FLYWAY_PASSWORD --env production-db --repo BAECHAN/link-sphere_BE_NEW
```

④ **기준점 기록** — Actions 탭 → "DB Admin" → Run workflow에서 `baseline`을 고르고 승인한다. SQL은 실행하지 않고 "1번까지
적용됨"이라는 행만 남긴다. 로그에 `Successfully baselined schema with version: 1`이 나오면 된다.

⑤ **확인** — "Schema Drift Check"와 "DB Backup"을 한 번씩 수동으로 실행해 둘 다 성공하는지 본다.

```bash
gh workflow run "Schema Drift Check" --repo BAECHAN/link-sphere_BE_NEW --ref main
gh workflow run "DB Backup" --repo BAECHAN/link-sphere_BE_NEW --ref main
```

#### 16-2. 운영과 저장소의 구조 비교

[`schema-drift-check.yml`](../.github/workflows/schema-drift-check.yml)이 매일 03:47 KST에 운영 DB의 구조가 번호 붙은 SQL로 만든
구조와 같은지 본다. Supabase 화면 등에서 운영만 직접 고친 것을 잡는다.

```mermaid
flowchart LR
  P[("운영 DB")] -->|"적용된 번호"| N["그 번호까지"]
  F["번호 붙은 SQL"] --> N
  N -->|"빈 컨테이너에 실행"| C[("빈 DB")]
  C -->|"pg_dump, 구조만"| D["줄 단위 비교"]
  P -->|"같은 pg_dump<br/>(backup_reader)"| D
  D -->|"같음"| OK["열린 이슈를 닫음"]
  D -->|"다름"| I["이슈를 엶<br/>(라벨 schema-drift)"]
```

- **비교하는 것**: `public` 스키마의 표·열·열 순서·기본값·제약·인덱스·RLS·설명. 앱 데이터는 읽지 않는다.
- **비교하지 않는 것**: 계정별 권한(GRANT), 표의 주인, `public` 밖의 스키마, 데이터만 바꾸는 SQL의 결과.
- 병합됐지만 운영에 아직 실행하지 않은 번호는 차이로 치지 않는다.
- 계정과 시크릿은 백업과 같은 것을 쓴다(13-1).

지금 바로 비교하려면 로컬 터미널에서 실행한다:

```bash
gh workflow run "Schema Drift Check" --repo BAECHAN/link-sphere_BE_NEW --ref main
```

**이슈가 열렸을 때** — 실행 로그의 diff에서 `-`로 시작하는 줄은 저장소에만, `+`로 시작하는 줄은 운영에만 있다.

| 상황 | 할 일 |
| --- | --- |
| 구조가 다르다 | 운영을 직접 고친 것이다. 남길 변경이면 같은 내용을 다음 번호의 SQL로 옮긴다. 운영에 이미 있어도 실패하지 않게 `IF NOT EXISTS` 등을 붙인다. 남기지 않을 변경이면 운영에서 되돌린다 |
| 값은 같은데 식의 모양만 다르다 | 덤프가 낸 식을 SQL에 그대로 옮긴 경우다. 원래 쓴 모양(`role IN (...)`)으로 적는다 |
| `비교 실패`로 끝난다 | 구조가 다르다는 뜻이 아니다. 운영 덤프가 실패했으면 13-4의 "덤프" 행을 보고, 실행 기록을 읽지 못했으면 16-1 ①·④를 했는지 본다. 그 밖에는 로그의 바로 위 오류를 본다 |

다음 비교에서 같아지면 이슈는 자동으로 닫힌다.

### 17. 관리자 로그인의 주소와 패스키 (2026-12-28)

관리자 사이트는 허용한 인터넷 주소에서만 로그인을 받고, 비밀번호 다음에 패스키를 확인한다(`docs/BE-ARCHITECTURE.md` §5 "역할·권한").
주소 목록과 패스키를 고치는 화면은 없어, 막히면 아래 SQL을 사용자가 직접 실행한다.

실행할 곳: [Supabase 대시보드](https://supabase.com/dashboard) → 프로젝트 → 왼쪽 메뉴 **SQL Editor** → 새 쿼리에 붙여 넣고 **Run**.

**새 곳에서 로그인하려 할 때** — 로그인 화면이 "지금 주소는 …예요."라고 알려 준 값을 그대로 넣는다. 배포나 재시작 없이 바로 적용된다.

```sql
-- 예: 화면이 203.0.113.7/32라고 했을 때. 메모에는 어디인지 적는다
insert into public.admin_allowed_networks (network, note) values ('203.0.113.7/32', '집');
```

성공하면 `Success. No rows returned`가 뜬다. 지금 목록은 `select * from public.admin_allowed_networks;`로 보고, 더는 쓰지 않는 주소는
`delete from public.admin_allowed_networks where network = '203.0.113.7/32';`로 지운다. 지우면 그 주소에서 쓰던 로그인도 늦어도 5분 안에
끊긴다. 실제 주소는 공개 저장소에 적지 않는다.

**패스키와 복구 코드를 모두 잃었을 때** — 등록을 지우면 다음 로그인에서 새로 등록한다. 닉네임을 자기 것으로 바꿔 실행한다.

```sql
delete from public.admin_recovery_codes where member_id = (select id from public.members where nickname = '내닉네임' and role = 'ADMIN');
delete from public.admin_passkeys where member_id = (select id from public.members where nickname = '내닉네임' and role = 'ADMIN');
```

이 사이에는 비밀번호만으로 패스키를 새로 등록할 수 있으므로, 실행한 뒤 바로 로그인해 등록한다.

**코드를 되돌릴 때** — 관리자 사이트와 서버를 함께 되돌린다. 로그인 API의 응답 모양이 달라 한쪽만 되돌리면 새로 로그인할 수 없다. 새 표는 그대로
두어도 된다.

---

## GitHub 설정

### Secrets (암호화 저장)

| Secret 이름 | 설명 |
|-------------|------|
| `AWS_ROLE_ARN` | OIDC로 맡을 IAM 역할 ARN (위 "AWS 초기 설정" 1번) |
| `BACKUP_DATABASE_URL` | `db-backup.yml`의 덤프와 `schema-drift-check.yml`의 구조 비교, `deploy.yml`의 실행 기록 조회에 쓰는 접속 문자열 — 읽기 전용 `backup_reader`, 세션 풀러 5432 (위 13-1) |
| `DEMO_PASSWORD` | 배포 단계 13-1번(로그인한 사용자의 요청 검증)이 데모 계정으로 로그인할 때 쓰는 비밀번호. FE `README.md` "데모 계정"에 공개한 값과 같다. 데모 비밀번호를 바꾸면 여기도 함께 바꾼다 — 다르면 배포가 승격 전에 멈춘다. `gh secret set DEMO_PASSWORD --repo BAECHAN/link-sphere_BE_NEW`를 실행하고 프롬프트에 붙여 넣는다 |
| `FLYWAY_URL`·`FLYWAY_USER`·`FLYWAY_PASSWORD` | 운영 DB 구조를 바꾸는 계정. 저장소가 아니라 `production-db` **환경** 시크릿이라 승인받은 작업만 읽는다 (위 16-1) |
| `HISTORY_DISPATCH_TOKEN` | `history-dispatch.yml`이 FE 레포에 `repository_dispatch`(`be-history-update`)를 보낼 때 쓰는 개인 액세스 토큰 — 기본 `GITHUB_TOKEN`은 다른 레포에 쓸 수 없어서 따로 둔다. classic 토큰이면 `repo` 범위가 필요하다([GitHub REST 문서](https://docs.github.com/en/rest/repos/repos#create-a-repository-dispatch-event)) |

### Variables (평문 저장)

| Variable 이름 | 예시 값 |
|---------------|---------|
| `AWS_REGION` | `ap-northeast-1` |
| `AWS_S3_BUCKET` | `link-sphere-lambda-deploy` |
| `LAMBDA_FUNCTION_NAME` | `link-sphere-api` |
| `SUPABASE_URL` | `https://<ref>.supabase.co` — `db-backup.yml`이 이미지 URL을 가릴 때 쓴다(Lambda 같은 이름 환경변수와 같은 값, 13-1 ②) |
| `SUPABASE_BUCKET` | Storage 버킷 이름 — 위와 같은 용도 |

### 액션 버전 관리 (SHA 고정 + Dependabot)

모든 워크플로의 `uses:`는 태그(`@v4`)가 아니라 커밋 SHA로 고정하고 버전은 같은 줄 주석으로 단다
(2026-10-13 도입, 예: `actions/checkout@3d3c42e… # v7.0.1`). 고정한 SHA는 저절로 안 올라가므로
[`.github/dependabot.yml`](../.github/dependabot.yml)이 한 달에 한 번 액션 업데이트를 PR 하나로 묶어 올린다.
근거(태그 바꿔치기 사고, GitHub 보안 가이드)와 SHA를 손으로 바꿀 때의 확인법은 FE 레포와 같아 FE
[`docs/DEPLOY.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/DEPLOY.md) "액션 버전 관리"에 한 번만 적었다.

**Dependabot PR이 오면** — `ci.yml`은 시크릿을 쓰지 않아 Dependabot PR에서도 그대로 돈다. 통과를 보고
squash 병합한 뒤 워크플로별로 확인한다:

| 워크플로 | 새 액션이 처음 도는 때 |
|---|---|
| `ci.yml` | 그 PR의 CI |
| `deploy.yml` | 병합 직후 자동(자기 파일이 경로 필터에 있음) — 같은 코드로 새 버전 발행·검증·prod 승격까지 한 번 돈다 |
| `prod-alias-drift-check.yml` | 6시간 예약 실행, 또는 `gh workflow run prod-alias-drift-check.yml --ref main` |
| `history-dispatch.yml`·`release.yml` | 수동 실행이 없어 다음 실제 이벤트(소스 변경 push·`CHANGELOG.md` 갱신) 때 |
| `api-compat.yml` | 그 PR의 API Compat |
| `serving-path.yml` | 그 PR의 서빙 경로 비교 |
| `pr-body.yml` | Dependabot PR에서는 건너뛰므로, 병합 뒤 처음 열리는 일반 PR |
| `api-docs-pages.yml` | 병합 직후 자동(자기 파일이 경로 필터에 있음), 또는 `gh workflow run api-docs-pages.yml --ref main` |
| `dependency-submission.yml` | 병합 직후 자동(자기 파일이 경로 필터에 있음), 또는 `gh workflow run dependency-submission.yml --ref main` |

**oasdiff 이미지는 Dependabot이 올리지 않는다** — `api-compat.yml`은 액션이 아니라 `docker run`으로 oasdiff를 부르고,
이미지를 태그가 아니라 멀티 아키텍처 인덱스 digest로 고정한다(`OASDIFF_IMAGE`, 이유는 `docs/CI-CHECK-GATE.md` §4.1).
올릴 때는 [릴리스 목록](https://github.com/oasdiff/oasdiff/releases)에서 버전을 고르고
`docker buildx imagetools inspect tufin/oasdiff:<버전>`의 맨 위 `Digest:` 값을 `<버전>@sha256:…`으로 바꾼 뒤, §4.1의 로컬 재현
명령으로 운영 스펙과 같은 스펙을 비교해 `No changes detected`가 나오는지 확인한다.

### Gradle 의존성 업데이트 (Dependabot)

[`.github/dependabot.yml`](../.github/dependabot.yml)의 `gradle` 항목이 한 달에 한 번 minor·patch 업데이트를 PR 하나로 묶어
올린다. Spring Boot·springdoc 메이저는 무시해 따로 계획하고, 그 밖의 메이저는 그룹 밖 개별 PR로 온다. 2026-10-26에 추가했다: Spring Boot 3.5.8·springdoc
2.7.0이 Spring Security CVE-2026-22732(critical)·springdoc GHSA-rhhx-6j8h-8cvw(high)·Boot CVE-2026-40973(high)에 걸린 채
지나간 것을 그때 처음 알았다.

`build.gradle.kts`는 `deploy.yml` 경로 필터에 있어 **병합이 곧 운영 배포·prod 승격**이다. 그래서 PR이 오면:

1. CI(`check` — 단위·통합 테스트, 배포할 Shadow JAR 빌드)가 녹색인지 본다.
2. Spring Boot 패치가 들었으면 그 릴리스 노트의 "Attention Required"·회귀 항목을 읽는다(예: 3.5.12의 설정 덮어쓰기 회귀
   #49724는 3.5.13에서 고쳐졌다).
3. springdoc이 올랐으면 병합 전에 그 PR의 API Compat 실행 요약(Job Summary)에서 스펙 차이를 본다. 병합·배포 뒤 FE에서
   `pnpm codegen:fetch`로 같은 차이를 확인한다 — 바뀌었으면 FE 스냅샷 동기화 PR.
   공개 API 문서의 Swagger UI도 springdoc이 끌어오는 webjar라 함께 올라간다 — 병합 뒤 "API Docs Deploy (GitHub Pages)" 성공과
   화면을 확인한다("공개 API 문서 (GitHub Pages)" 절).
4. 배포 뒤 운영 스모크: `GET /api/post` 200, `POST /api/auth/logout`(+ `x-amz-content-sha256`)의 `set-cookie`,
   `GET /api/v3/api-docs` 200.

`hibernate-vector`는 버전 숫자 대신 BOM의 `hibernate.version`을 읽어서(`build.gradle.kts`) Boot를 올리면 hibernate-core와
함께 따라간다.

Kotlin 플러그인을 올려도 ktlint가 쓰는 Kotlin 컴파일러는 따라 오르지 않는다 — dependency-management가 `kotlin.version`을 ktlint
configuration에도 강제해 ktlint 1.5.0이 Kotlin 2.4 컴파일러로 깨지던 것(#118)을 `build.gradle.kts` 끝의 블록이 ktlint가 요청한
버전으로 되돌린다. 그래서 Kotlin 2.4에서 정식이 된 context parameters 문법을 쓰기 시작하면 ktlint 1.5.0이 그 코드를 파싱하지
못한다 — 그때 ktlint를 올리면(1.8.0이면 컴파일러 2.2.21) 컴파일러도 저절로 따라간다.

### 취약점 알림이 오면 (Dependabot alerts)

[`dependency-submission.yml`](../.github/workflows/dependency-submission.yml)이 운영 JAR에 들어가는 라이브러리 목록을
main에서 빌드 설정(`build.gradle.kts`·`settings.gradle.kts`·`gradle/`)이 바뀔 때마다 GitHub에 보낸다. 쓰는 라이브러리에 취약점 권고가 나오면
[Dependabot alerts](https://github.com/BAECHAN/link-sphere_BE_NEW/security/dependabot)에 뜬다. 알림만 오고 PR
병합은 막지 않는다(2026-12-20 사용자 결정). 2026-12-20 점검에서 181개 중 15개 라이브러리가 권고 39건에 걸려 있었는데, GitHub가
이 저장소의 Java 라이브러리를 0개로 알고 있어 알림이 올 수 없었다(`docs/plans/2026-12-20-security-hardening.md`).

알림이 오면:

1. 알림의 "Patched version"과 우리가 쓰는 버전을 본다. 실제 버전은
   `./gradlew dependencyInsight --configuration productionRuntimeClasspath --dependency <이름>`으로 확인한다.
2. 어디를 고칠지 고른다.

   | 라이브러리 | 고치는 곳 |
   |---|---|
   | `build.gradle.kts`에 버전을 직접 적은 것(jsoup, firebase-admin, AWS SDK 등) | 그 줄의 버전 |
   | Spring Boot가 버전을 정하는 것(tomcat, jackson, postgresql 등) | 먼저 Boot 패치를 올린다. 아직 패치가 없으면 `extra["<속성>"]`로 덮어쓰고, 그 버전을 담은 Boot 패치가 나오면 지운다. 속성 이름은 [Boot 4.2 속성 목록](https://docs.spring.io/spring-boot/4.2/appendix/dependency-versions/properties.html)에서 찾는다 |
   | 둘 다 아닌 것(다른 라이브러리가 끌어온 guava 등) | `dependencyManagement` 블록 |
   | 고친 버전이 다음 메이저에만 있는 것(지원이 끝난 Boot의 Spring Framework 등) | 여기서 못 고친다. 우리 코드가 문제의 기능을 쓰는지 확인하고 메이저 이동을 따로 계획한다(2026-12-20 Spring Boot 4 이동이 그 예다) |

3. `./gradlew ktlintCheck test integrationTest shadowJar`를 돌린다. Boot가 시험한 조합이 아니라서 실제 DB로 도는 통합 테스트까지 본다.
   압축 푼 JAR 크기가 Lambda 한도(250MB)에 가까워지지 않는지도 본다.
4. 병합이 곧 운영 배포이므로 위 "Gradle 의존성 업데이트"의 4번 운영 확인을 한다. 제출 워크플로가 끝나면 그 알림이 고쳐진
   것으로 바뀌었는지 본다.

다음 메이저로만 고칠 수 있는 알림은 닫지(dismiss) 않고 둔다. 닫으면 열린 목록에서 빠져 남은 일로 보이지 않는다.

---

## 배포 흐름 (deploy.yml 단계별)

작업(job) 세 개로 나뉜다. 한 번에 배포 하나만 돌고, 도는 배포는 뒤의 배포가 끊지 않는다. 전에는 `deploy` 하나였고, 나눈 이유는 16장
"왜 만들었나"에 있다.

| 작업 | 하는 일 |
|------|------|
| `test` | `./gradlew ktlintCheck test integrationTest shadowJar`로 스타일 검사, 단위·통합 테스트(Testcontainers Postgres, 러너의 Docker 사용), JAR 빌드를 확인한다. PR에서 똑같은 코드가 통과했으면 이 검사를 건너뛴다(아래 "배포 전 재검사 건너뛰기"). 이어서 운영에 실행할 SQL이 있는지 본다. 이 확인은 늘 돈다 |
| `migrate` | 실행할 SQL이 있을 때만 돈다. 사용자가 승인하면 운영 DB에 실행한다(16장) |
| `deploy` | 아래 단계로 JAR을 만들어 배포한다. 앞의 두 작업이 성공했거나 `migrate`가 필요 없었을 때만 돈다 |

`deploy` 작업의 단계:

| 단계 | 설명 |
|------|------|
| 1. Checkout | 소스 체크아웃 |
| 2. JDK 17 | Amazon Corretto 설치 (Lambda 런타임과 동일 계열) |
| 3. Gradle 캐시 | 의존성 캐시로 빌드 시간 단축. 꺼내 쓰기만 하고 저장은 `test` 작업과 PR CI가 한다(`docs/CI-CHECK-GATE.md` "Gradle 캐시 키") |
| 4. (없음) | 2026-12-21까지 Firebase 키 파일을 만들던 단계다. 다른 절이 뒤 번호를 가리켜 번호는 당기지 않았다 |
| 5. shadowJar 빌드 | `./gradlew shadowJar` → 모든 의존성 포함된 fat JAR, 이어서 `verifyShadowJar`가 중복 항목·병합 파일·`Multi-Release`·버전별 클래스(`META-INF/versions/`)·jsoup 새 연결 클래스·Netty·Firebase 키 파일을 확인 |
| 6. JAR 검증 | 파일 존재 및 `LambdaHandler` 클래스 포함 여부 확인 |
| 7. AWS 자격증명 | GitHub Secrets로 AWS 인증 |
| 8. S3 업로드 | `deployments/YYYYMMDD-HHMMSS.jar` 키로 업로드 |
| 9. 코드 업데이트 | Lambda가 새 JAR를 참조하도록 변경 |
| 10. 업데이트 대기 | `function-updated` waiter로 완료 확인 |
| 11. 버전 발행 | `publish-version` → SnapStart 스냅샷 생성 트리거. 스냅샷을 만들 때 init이 돌며 비밀값 4개를 Parameter Store에서 읽는다(4장 4-1) |
| 12. SnapStart 대기 | `published-version-active` waiter (1~5분, 스냅샷 완성까지) |
| 13. 연속 호출 검증 | 방금 발행한 **버전 번호를 직접 지정**해 `GET /post?size=5`(cursor 첫 쪽)를 5회 연속 호출하고, 5회차 응답의 `nextCursor`로 다음 쪽까지 읽는다. 끝으로 쿠키 없는 `POST /auth/logout`을 CloudFront가 넘기는 헤더 모양(`X-Forwarded-For`만)으로 보내 `cookies`에 `__Host-refreshToken=`·`Max-Age=0`이 있고 HSTS 헤더가 있는지 본다(DB에 쓰지 않는다). 하나라도 `statusCode != 200`이거나 첫 쪽에 `nextCursor`가 없거나 로그아웃 확인이 실패하면 워크플로우 실패, 아래 승격 스텝은 실행 안 됨(`prod`는 이전 버전 유지) |
| 13-1. 로그인한 사용자의 요청 검증 | 새 버전에 데모 계정으로 로그인해 `GET /auth/account`·`/bookmark/folders`·`/bookmark/folders/all/posts`·`/notifications`·`/notifications/summary`·`/comment/my`를 읽고 로그아웃한다(`scripts/verify-signed-in.mjs`). 내 정보가 데모 계정의 것인지, 로그아웃한 뒤 같은 토큰이 401인지도 본다. 하나라도 어긋나면 로그아웃까지 보낸 뒤 워크플로우 실패. 글이나 북마크는 바꾸지 않고, 배포마다 `member_sessions`에 로그인 기록이 1줄 남는다. 로그인이 401이면 데모 비밀번호와 Secret `DEMO_PASSWORD`가 같은지 본다 |
| 14. prod alias 승격 | 13번과 13-1번을 전부 통과했을 때만 `update-alias`로 `prod`를 이 버전으로 이동. 옮기기 전에 그때까지의 버전을 읽어 16번에 넘긴다 |
| 15. Function URL 출력 | 승격된(=현재 서빙 중인) `prod` URL을 로그에 표시 |
| 16. 되돌리기 명령 출력 | 직전 버전, 먼저 볼 것, CloudShell에 붙여 넣을 명령을 실행 화면 Summary에 남긴다(`scripts/rollback-summary.mjs`). 실패해도 배포는 성공이다 |

### 배포 전 재검사 건너뛰기

2026-12-21부터 PR CI가 통과시킨 코드와 배포할 코드가 똑같으면 `test` 작업이 JDK 설치·Gradle 캐시·검사 스텝을 건너뛴다. 재검사는
PR 검사 뒤에 main이 바뀐 채 병합된 경우를 막으려고 둔다(`docs/CI-CHECK-GATE.md` "배포 게이트 커맨드"). 그런데 최근 병합 60건 중
50건은 그 사이 코드가 바뀌지 않았다.

```mermaid
flowchart LR
  PR["PR CI check 작업<br/>모든 검사 통과"] -->|"verified-&lt;지문&gt; 기록"| Store["Actions 아티팩트<br/>7일 보관"]
  Push["main에 병합"] --> Look{"test 작업<br/>같은 지문의<br/>기록이 있나"}
  Store -.->|"이름으로 조회"| Look
  Look -->|"있음"| Sql["운영에 실행할 SQL 확인"]
  Look -->|"없음 · 조회 실패 · 수동 실행"| Full["ktlintCheck · test ·<br/>integrationTest · shadowJar"] --> Sql
```

- **지문**: 커밋된 모든 파일의 경로·내용·실행 권한(`git ls-tree -r HEAD`)을 줄인 값이다. FE는 히스토리 봇이 고치는 파일 하나를
  빼지만 BE에는 그런 파일이 없어 모두 비교한다(`scripts/lib/verified-code.mjs`의 `fingerprintOf`).
- **믿는 기록**: 이 저장소의 브랜치에서 돈 실행이 올렸고 만료되지 않은 것만 본다. fork의 PR은 `ci.yml`을 고쳐 검사 없이 기록만
  올릴 수 있기 때문이다.
- **건너뛰어도 늘 도는 것**: "운영에 실행할 SQL 확인"과 `migrate`·`deploy` 작업은 그대로다. 배포할 JAR은 지금처럼 `deploy` 작업이
  만들고, 13번과 13-1번 검증을 통과해야 승격된다.
- **건너뛰었는지 보기**: push로 돈 배포 run의 Summary에 이유가 한 줄 나온다(수동 실행은 확인하지 않고 바로 전부 검사해서 줄이 없다).
  건너뛰었으면 근거가 된 PR CI run의 링크도 있다.
- **전부 다시 검사하게 하기**: 아래 "GitHub Actions 수동 재실행"의 `workflow_dispatch`로 실행한다. 같은 run의 "Re-run"은 push로 돈
  것이라 기록을 다시 조회한다.
- **끄기**: `deploy.yml`의 "이미 검사한 코드인지 확인" 스텝을 지우면 늘 전부 검사한다(`scripts/lib/verified-code.test.mjs`의
  "배포 전 재검사 건너뛰기"도 함께 고친다).
- **검사를 더할 때**: PR CI의 새 검사는 "검사한 코드 기록" 스텝보다 위에 둔다. `test` 작업에서 건너뛰는 검사 명령은 `ci.yml`의
  `check` 작업에도 조건 없이 있어야 한다. 어기면 위 테스트가 실패한다.

근거와 기각한 방법은 [계획](./plans/2026-12-20-deploy-time-reduction.md)에 있다(FE와 BE를 한 계획으로 세웠고, FE에도 같은 사본이 있다).

**CI가 발행부터 승격까지 전부 자동으로 처리한다** — 사람이 매번 기억해서 승격할
필요가 없다. 사람이 나서는 것은 DB 구조를 바꾸는 배포의 승인뿐이다(16장). 13번 검증 게이트가 2026-07-25 502 장애의 교훈("복원 후 첫 요청은
성공, 이후 실패" 패턴은 단발 확인으로 못 잡는다)을 그대로 반영한다 — 1번이 아니라
5번 연속 성공해야 승격되므로, 검증 없이 자동으로 넘어가는 게 아니라 **검증을 CI가
대신 수행**하는 것이다.

### 수동 개입이 필요한 경우 (예외 상황)

정상 배포는 위 파이프라인이 전부 처리하므로 아래 명령은 **롤백이나 CI 우회가
필요한 예외 상황에만** 쓴다. 로컬 키에는 Lambda 호출·쓰기 권한이 없어(2026-11-06 회수) **CloudShell에서 실행한다.**
방금 나간 배포를 되돌리는 것이면 그 배포 실행 화면의 "되돌리기"에 버전이 채워진 명령이 있다(16번).

```bash
# 특정 버전으로 직접 호출 검증 (단발 확인 금지 — docs/LAMBDA-CONFIG-ROLLBACK.md 참고)
aws lambda invoke --function-name link-sphere-api:<VERSION> --payload fileb://event.json /tmp/out.json
# 응답이 안정적으로 나올 때까지 3~5회 반복

# 검증 통과 후 승격 (예: 문제 있는 최신 버전에서 이전 정상 버전으로 되돌릴 때)
aws lambda update-alias --function-name link-sphere-api --name prod --function-version <VERSION>

# 승격 후에도 CloudFront 경유로 다시 연속 호출해 확인
```

> **글 수정 API를 바꾼 #260보다 앞 버전으로 되돌릴 때는 FE를 먼저 되돌린다.** #260 뒤에 나가는 화면은 글 수정에서 바꾼 칸만 보낸다. 앞
> 버전은 안 보낸 공개 여부를 공개로, 안 보낸 관심 분야를 빈 목록으로 저장하고, 안 보낸 제목은 링크에서 다시 가져온다. 그래서 BE만
> 되돌리면 비공개 글의 제목만 고쳐도 글이 공개된다. 이미 열려 있던 새 화면은 새로고침해야 옛 화면이 된다. 계획은 FE
> `docs/plans/2026-12-16-post-edit-changed-fields.md`.

`.github/workflows/prod-alias-drift-check.yml`이 6시간마다 `prod`와 최신 발행
버전을 비교해 2시간 이상 벌어지면 GitHub Issue(`deploy-drift` 라벨)를 연다.
**자동 승격 체제에서 이 Issue가 뜬다는 건 정상 배포 흐름이 아니라, 대부분 13번이나 13-1번
검증 게이트가 실패해서 승격이 안 된 상황이라는 뜻이다** — 먼저 해당 배포의 Actions
로그에서 어느 호출이 실패했는지 확인하고, 원인을 고친 뒤 재배포(또는 위 수동
명령으로 개입)한다. 새 버전이 init에서 실패해 멈춘 경우(Parameter Store 값 누락·권한 등)는 4장 4-1 "시작에 실패하면"을 본다.

---

## 배포 트리거 조건

`main` 브랜치 push 시, 아래 경로에 변경이 있을 때만 실행:
- `src/**`
- `build.gradle.kts`
- `settings.gradle.kts`
- `gradle/**`
- `.github/workflows/deploy.yml`

### GitHub Actions 수동 재실행

push 트리거 외 `workflow_dispatch`도 열려 있다 — GitHub Actions push 이벤트
전달 장애(2026-08-06, 실제로 fbd32eb 커밋의 배포를 놓친 사례 있음) 등으로
자동 트리거가 안 될 때 Actions 탭 또는 아래 명령으로 재실행한다.

```bash
gh workflow run deploy.yml --repo BAECHAN/link-sphere_BE_NEW --ref main
```

---

## 배포 후 검증

```bash
# health check — Function URL을 직접 호출하면 403이 정상이다(AuthType: AWS_IAM +
# CloudFront OAC, §5-1 참고). 아래는 직접 호출 시 기대 결과를 보여주는 예시다:
curl https://<function-url>/actuator/health
# 응답: 403 (IAM 서명 없는 요청은 CloudFront를 거치지 않았다는 뜻이므로 거절)

# 실제 헬스체크는 반드시 CloudFront 경유로 한다:
curl https://linksphere.click/api/actuator/health
# 응답: {"status":"UP"}

# SnapStart 동작 확인 (CloudWatch Logs)
# RESTORE_START / RESTORE_END 로그가 보이면 SnapStart 정상 동작

# CloudFront를 거쳐도 403/404가 그대로 오는지 확인 (존재하지 않는 ID로)
# 아래처럼 200 + server: AmazonS3 가 나오면 CloudFront가 에러를 index.html로 가리고 있는 것 —
# CustomErrorResponses에 403/404가 다시 들어갔는지 확인할 것 (FE docs/SYSTEM-ARCHITECTURE.md 참고)
curl -sD - -o /dev/null https://<cloudfront-domain>/api/post/00000000-0000-0000-0000-000000000000
# 기대: HTTP/2 404, body에 POST_NOT_FOUND, server: AmazonS3 헤더 없음
```

403 응답 body가 JSON(`{"code":"..."}`)이 아니라 HTML(`Request blocked.` 등)이면 CloudFront WAF가
Lambda에 닿기도 전에 차단한 것이다 — 앱 예외 처리와 무관하다. 원인·현재 룰 구성·재적용 절차는
FE `docs/DEPLOY.md`의 "CloudFront WAF (수동 관리)" 절 참고.

### 운영 로그 읽기 (요청 ID · JSON)

2026-10-26부터 Lambda의 앱 로그는 한 줄짜리 JSON(Spring Boot structured logging, `logstash` 형식)이다 — `LambdaHandler`가
기동 인자 `--logging.structured.format.console=logstash`를 넘긴다(로컬 `bootRun` 로그는 그대로 텍스트). 키는 평평하다:
`@timestamp`·`level`·`logger_name`·`thread_name`·`message`, 예외면 `stack_trace` 한 필드(예전에는 스택 한 건이 CloudWatch 이벤트
약 110개로 쪼개졌다), 그리고 MDC의 `awsRequestId`. `awsRequestId`는 플랫폼 `START`·`REPORT` 줄의 `RequestId`와 같은 값이라,
요청 하나의 로그를 이렇게 모은다. 이메일 형태는 모든 값에서 `<email>`로 가려지고(`EmailMaskingLogCustomizer`, 로컬 텍스트 로그는
제외), 로그 그룹 보존 기간은 90일이다(2026-11-05, `docs/DATA-PROTECTION.md`). AWS 문서는 _"CloudWatch Logs Insights는 Lambda 로그의 필드를 자동으로 찾지만, 각 로그
이벤트의 첫 번째 JSON 조각만 본다"_ 고 쓴다(번역,
[Supported logs and discovered fields](https://docs.aws.amazon.com/AmazonCloudWatch/latest/logs/CWL_AnalyzeLogData-discoverable-fields.html))
— 이 레포의 앱 로그는 이벤트 하나가 JSON 한 줄이라 `awsRequestId`·`level`을 바로 필터에 쓴다:

```
fields @timestamp, level, logger_name, message, stack_trace
| filter awsRequestId = "<START 줄의 RequestId>"
| sort @timestamp asc
```

화면의 `오류 번호: 163ba7af`는 이 값의 앞 8자리다. 번호만 알 때는 이렇게 찾는다. `awsRequestId`가 아니라 `@message`로 찾으면 앱
로그를 남기지 않은 요청도 `START`·`REPORT` 줄로 나온다(2027-01-02 운영 요청으로 확인):

```
fields @timestamp, level, logger_name, message, stack_trace, @message
| filter @message like /<오류 번호 8자리>/
| sort @timestamp asc
```

```
fields @timestamp, awsRequestId, logger_name, message
| filter level = "ERROR"
| sort @timestamp desc
| limit 50
```

Lambda 자체의 로그 형식(`LoggingConfig.LogFormat`)은 `Text` 그대로다 — JSON으로 바꾸면 플랫폼 `START`·`REPORT` 줄까지 JSON이
돼 [`PERFORMANCE.md`](PERFORMANCE.md)의 `REPORT` 파싱 스크립트가 깨진다. `@Async` 작업(AI 분석의 Gemini 호출·카테고리
분류)도 `AsyncConfig`의 TaskDecorator가 `awsRequestId`를 넘겨받는다. 메시지 부분 문자열로 찾는 기존 쿼리(예:
`filter @message like /EAUTHTIMEOUT/`)는 그대로 동작한다.

**로그인과 막힌 요청 찾기 (2026-12-29부터 남는다).** 알림은 없으니 의심되면 직접 찾는다. 줄에는 IP가 들어 있어, 결과를 공개된 곳에 옮길
때는 IP를 지운다.

- `[Login]`은 일반 사이트의 로그인과 로그아웃이다. 토큰 갱신, 비밀번호 변경·재설정으로 끊긴 로그인, 이미 끝난 로그인의 로그아웃은 남지 않는다.
- `[AdminLogin]`은 관리자 사이트에서 비밀번호가 맞은 순간이다. 관리자 로그인의 성공·실패·로그아웃은 DB `admin_access_logs`에 있다.
- `[Denied]`는 막힌 요청이다. 무엇이 남고 안 남는지는 [`BE-ARCHITECTURE.md`](BE-ARCHITECTURE.md) §4에 있다. 잠긴 계정에 이어진 로그인 시도는
  `[Denied] PASSWORD_LOCKED`로만, 회원 id 없이 남는다.

한 회원이 언제 어디서 로그인했나(`성공`·`실패`·`로그아웃`·`모든 기기 로그아웃`). 모르는 IP의 `성공`이 있으면 비밀번호를 바꾼다:

```
fields @timestamp, message
| filter message like "[Login]" and message like "<회원 id>"
| sort @timestamp desc
```

어느 IP가 어느 회원을 많이 틀렸나. 한 IP에서 여러 회원이 나오거나 `null`(없는 이메일)이 많으면 여러 계정을 찍어 보는 것이다:

```
filter message like "[Login] 실패"
| parse message "memberId: *, ip: *, attempt: *" as memberId, ip, attempt
| stats count() as failures by ip, memberId
| sort failures desc
```

무엇이 막혔나:

```
filter message like "[Denied]"
| parse message "[Denied] * - * *, memberId: *, ip: *" as code, method, path, memberId, ip
| stats count() as denied by code, method, path
| sort denied desc
```

---

## 공개 API 문서 (GitHub Pages)

`main` 코드의 OpenAPI 스펙을 읽기 전용 Swagger UI로 이 저장소의 GitHub Pages에 올린다(2026-10-30 도입).

- 주소: <https://baechan.github.io/link-sphere_BE_NEW/api-docs/> (스펙 파일은 같은 폴더의 `openapi.json`)
- 워크플로: [`.github/workflows/api-docs-pages.yml`](../.github/workflows/api-docs-pages.yml)(`API Docs Deploy (GitHub Pages)`)
- 트리거: `main` push 중 `src/main/**`·`build.gradle.kts`·`settings.gradle.kts`·`gradle/**`·`api-docs-site/**`·`pages-site/**`·
  자기 파일이 바뀐 때, 또는 `gh workflow run api-docs-pages.yml --repo BAECHAN/link-sphere_BE_NEW --ref main`. 소스가 바뀌면 Lambda
  배포(`deploy.yml`)와 함께 돈다 — 둘은 서로 기다리지 않는다

**운영 도메인이 아니라 github.io에 두는 이유** — `linksphere.click`과 같은 출처에서 도는 스크립트는 `POST /api/auth/refresh`를
불러 refresh 쿠키(`__Host-refreshToken`, `Path=/`)가 붙은 응답에서 access token을 읽을 수 있다. 그래서 그 출처에는 앱 말고 다른
코드(Swagger UI와 그 의존성)를 두지 않는다. `github.io`는 Public Suffix List에 있어 `baechan.github.io`는 다른 사이트이고, BE CORS
허용 목록에도 없다. FE Storybook도 같은 이유로 FE 저장소 Pages로 옮겼다(FE `docs/DECISIONS.md` 2026-10-30, 계획
[`docs/plans/2026-10-30-docs-to-github-pages.md`](plans/2026-10-30-docs-to-github-pages.md)).

**무엇으로 만드나**

| 조각 | 출처 |
| --- | --- |
| Swagger UI 정적 파일 | `./gradlew swaggerUiSite` — springdoc이 끌어오는 swagger-ui webjar(`developmentOnly` → `runtimeClasspath`)에서 꺼내 `build/api-docs-site/`에 모은다. springdoc을 올리면 함께 올라간다. 운영 jar(`productionRuntimeClasspath`)는 그대로다 |
| 화면 설정 | [`api-docs-site/swagger-initializer.js`](../api-docs-site/swagger-initializer.js) — "Try it out" 끔(`supportedSubmitMethods: []`), 외부 검증기 호출 끔(`validatorUrl: null`), 상단 URL 입력창 없음, 쿼리 문자열 설정·인가 정보 저장 끔. 이 파일만 바꾸면 Lambda는 다시 배포되지 않는다 |
| 스펙 | `./gradlew openApiSpec`(Docker 필요, `api-compat.yml`과 같은 태스크) 결과에서 `servers`만 `https://linksphere.click/api`로 바꿔 넣는다 |
| 사이트 첫 화면 | [`pages-site/index.html`](../pages-site/index.html) — 워크플로의 "사이트 조립" 단계가 이 폴더를 사이트 루트에, 위 결과를 `api-docs/`에 넣는다 |

**주소 구조** — 저장소 하나에 Pages 사이트는 하나뿐이라 문서마다 하위 경로(`api-docs/`)를 쓰고, 루트 첫 화면은 FE·BE 저장소 Pages의
문서(FE Storybook, FE 코드 지도, 이 API 문서)를 카드로 함께 보여 준다. FE 저장소 첫 화면(`pages-site/index.html`)도 같은 목록이라 문서를 더하거나
옮기면 두 저장소의 파일을 같이 고친다 — 저장소를 넘는 링크는 자동 검사가 없다. 2026-10-31 전까지는 첫 화면이 `api-docs/`로 바로
넘겼다. 그때 루트에 Swagger UI가 있던 첫 배포(2026-10-30) 때의 링크(`#/태그/operation`)는 이제 넘기지 않고 첫 화면을 보여 준다
(2026-10-31 사용자 결정, FE PR [#465](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/465)에서 시안 비교).
Pages 배포는 사이트 전체를 바꾼다 — deploy-pages 기여자는 _"모든 콘텐츠를 배포 시점에 줘야 한다. 나중 배포가 모든 것을
대체한다"_ 고 답했다(번역, [actions/deploy-pages#50 댓글](https://github.com/actions/deploy-pages/issues/50#issuecomment-1252593074)).
그래서 문서를 더할 때는 다른 워크플로로 따로 올리지 않고 이 워크플로의 "사이트 조립" 단계에서 함께 만들어 `build/pages-site/<경로>/`에
넣는다. FE 저장소 Pages도 같은 구조다(Storybook은 `/link-sphere_FE_NEW/storybook/`).

**저장소 설정 (최초 1회, 2026-10-30 적용)** — Pages 소스는 "GitHub Actions"다. `configure-pages`의 자동 활성화는 `GITHUB_TOKEN`이 아닌
토큰을 요구해서 워크플로 밖에서 켰다:

```bash
gh api -X POST repos/BAECHAN/link-sphere_BE_NEW/pages -f build_type=workflow
# github-pages 환경이 main만 배포하는지 확인
gh api repos/BAECHAN/link-sphere_BE_NEW/environments/github-pages/deployment-branch-policies
```

**배포 뒤 확인**

```bash
curl -sI https://baechan.github.io/link-sphere_BE_NEW/api-docs/ | head -1                       # 200
curl -s https://baechan.github.io/link-sphere_BE_NEW/api-docs/openapi.json | jq -c '.servers'   # [{"url":"https://linksphere.click/api"}]
```

**잡 구조와 게시 실패 복구 (2026-11-24)** — 워크플로는 산출물(워크플로 실행이 GitHub에 올려 두는 파일 묶음)을 올리는 `build` 잡과 그
산출물을 게시하는 `deploy` 잡으로 나뉜다. 게시 권한(`pages: write`·`id-token: write`)과 `github-pages` 환경은 `deploy` 잡에만 있고,
Gradle 의존성 코드가 도는 `build` 잡은 `contents: read`만 갖는다. 이 워크플로는 2026-10-30 도입 뒤 `main`에서 51회 모두
성공했고 게시 단계가 `Found 0 artifact(s)`로 실패한 적은 없다(2026-11-24 `gh run list` 기준). 같은 액션을 한 잡에서 쓰던 FE
Storybook 배포가 2026-11-24에 올린 직후의 산출물 목록 조회가 비어 실행 3개가 연달아 실패했고, FE를 먼저 나눈 뒤(FE PR
[#677](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/677)) 여기도 같은 구조로 맞췄다. 경위와 잰 값은 FE
[`docs/DEPLOY.md` "Storybook 공개 배포"](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/DEPLOY.md#storybook-공개-배포)의
"잡 구조와 실패 복구"에 있다.

게시가 `Found 0 artifact(s)`로 실패하면 실패한 `deploy` 잡만 다시 돌린다(아래 명령). `build` 잡이 다시 돌지 않으면 산출물은
하나로 남는다. 한 잡 구조에서는 재실행이 산출물을 하나 더 올려 `Multiple artifacts`로 다시 실패했다(FE에서 겪음). 아래
`--failed` 명령은 두 잡 구조에서 실행해 본 적이 없다(실패한 실행이 없었다). 실패한 잡만 다시 돈다는 근거는 위 FE 문서가 인용한
GitHub 문서다. 실제로 해 본 것은 성공한 실행의 `deploy` 잡을 `gh run rerun --job <잡 번호>`로 다시 돌린 것이다(FE #677, 이
저장소의 결과는 #228 본문 "검증"). 산출물 보존 기간(1일)이 지났으면 위 "트리거"의 수동 실행 명령으로 새 실행을 돌린다.

```bash
gh run rerun <실행 번호> --failed --repo BAECHAN/link-sphere_BE_NEW
```

**되돌리기·끄기** — Pages는 마지막으로 성공한 배포를 계속 보여 준다. 이전 상태로 되돌리려면 원인 커밋을 `main`에서 revert해 다시
돌게 한다(`workflow_dispatch`는 `main`의 최신 커밋을 올리므로 그 자체로는 되돌리지 못한다). 사이트를 내리려면
`gh api -X DELETE repos/BAECHAN/link-sphere_BE_NEW/pages`(다시 켤 때는 위 POST).

---

## 로컬 개발 환경

로컬에서는 `src/main/resources/application-secret.yml` 파일로 설정값을 관리한다 (gitignore).

```yaml
# application-secret.yml 예시 구조 (README.md "환경 설정"과 동일하게 맞춤 - jwt 설정은
# 코드에서 사라져 application.yml에 jwt 키 자체가 없다)
spring:
  datasource:
    url: jdbc:postgresql://<HOST>:<PORT>/<DATABASE>
    username: <USERNAME>
    password: <PASSWORD>

gemini:
  api:
    key: <YOUR_GEMINI_API_KEY>

youtube:
  api:
    key: <YOUR_YOUTUBE_DATA_API_V3_KEY>

supabase:
  url: https://<PROJECT>.supabase.co
  key: <SUPABASE_SERVICE_ROLE_KEY>
  bucket: <BUCKET_NAME>
```

Lambda에서는 이 파일 없이 비밀값 4개(DB 비밀번호와 키 3개)는 Parameter Store에서 읽고(4장 4-1) 나머지는 환경변수로 받는다. Spring Boot가 `SPRING_DATASOURCE_URL` 형식의 환경변수를 자동으로 `spring.datasource.url`에 바인딩한다.

---

## 시행착오 기록

### 1. Docker 방식 시도 → 폐기

초기에는 `Dockerfile` + ECR + Lambda 컨테이너 이미지 방식을 시도했다. 문제 없이 동작하지만 이미지 빌드 시간이 길고, SnapStart는 zip 배포 방식에서만 지원된다. Shadow JAR 직접 배포 방식으로 전환.

### 2. Tomcat 소켓 문제 (SnapStart State:Failed)

일반 Spring Boot 내장 Tomcat은 8080 포트 소켓을 유지한다. SnapStart의 CRaC 체크포인트는 열린 소켓이 있으면 `State:Failed`를 반환한다. HikariCP도 DB 연결 소켓을 유지하므로 동일한 문제가 발생한다.

**해결**: `org.crac:crac` 의존성 추가. Spring Boot 3.x가 CRaC를 인식해 체크포인트 전 Tomcat/HikariCP 소켓을 자동으로 닫고, 복원 후 재연결한다.

### 3. Tomcat restore 후 rebind 실패

crac로 체크포인트는 통과했지만, 복원 후 Tomcat이 8080 포트에 다시 바인딩하지 못하는 문제가 발생했다. Lambda 환경의 네트워크 제약으로 인한 것으로 추정.

**해결**: 요청을 Tomcat 소켓 대신 MockMvc로 `DispatcherServlet`에 직접 넣는 방식으로 전환. (정정 2026-10-26: 그 뒤로도 내장
Tomcat 커넥터는 8080에 계속 바인딩하고 있었다 — 그 뒤 `--server.port=-1`로 막았다. 2026-11-10부터는 serverless-java-container로
처리해 Tomcat을 만들지 않는다 — 위 "요청 경로를 serverless-java-container로 처리하는 이유".)

### 4. WebApplicationType.NONE 감지 문제

Lambda 런타임의 thread context classloader(시스템 클래스로더)에는 shadow JAR 내부의 `jakarta.servlet.Servlet`이 없다. `WebApplicationType.deduceFromClasspath()`가 `null` classloader로 클래스를 탐색하면 Servlet을 찾지 못해 `NONE`으로 판단, 서블릿 컨텍스트 없이 Spring이 시작되었다.

**해결**:
```kotlin
Thread.currentThread().contextClassLoader = LambdaHandler::class.java.classLoader
```
shadow JAR의 classloader로 교체해 Servlet 클래스를 찾을 수 있게 함.

### 5. spring.factories 미병합 → ClassCastException (핵심 문제)

Shadow JAR 빌드 후 Lambda 배포 시 다음 에러 반복:
```
ClassCastException: AnnotationConfigApplicationContext cannot be cast to WebApplicationContext
```

**원인**: Shadow JAR의 `mergeServiceFiles()`는 `META-INF/services/**`만 병합. Spring Boot의 `ApplicationContextFactory` 구현체 목록이 담긴 `META-INF/spring.factories`는 병합되지 않아 누락. 결과적으로 Spring이 `AnnotationConfigApplicationContext`(비웹)로 폴백.

**해결 1 — 빌드 레벨**:
```kotlin
// build.gradle.kts
append("META-INF/spring.factories")
```

**해결 2 — 코드 레벨 (이중 방어, 2026-11-10 전환으로 없어졌다 — 위 spring.factories 절)**:
```kotlin
// LambdaHandler.kt - spring.factories 조회 자체를 우회
val app = object : SpringApplication(LinkSphereBeApplication::class.java) {
    override fun createApplicationContext(): ConfigurableApplicationContext =
        AnnotationConfigServletWebServerApplicationContext()
}
```

### 6. SpringApplication.applicationContextFactory setter 접근 불가

Spring Boot 3.5.x에서 `applicationContextFactory` 필드가 `private`으로 변경되어 다음 코드가 컴파일 에러 발생:
```kotlin
app.applicationContextFactory = ApplicationContextFactory.ofContextClass(...)
// Error: Cannot access 'applicationContextFactory': it is private in 'SpringApplication'
```

**해결**: `createApplicationContext()`를 익명 서브클래스로 오버라이드.

### 7. MockMvc에 Spring Security 필터 미적용 → 500 + CORS 에러

> 2026-11-10 serverless-java-container로 옮겨 MockMvc가 없어졌다. 지금은 라이브러리가 서블릿 필터 전체를 돈다.

`MockMvcBuilders.webAppContextSetup(ctx).build()`만으로는 `FilterChainProxy`(Spring Security 전체 필터 체인)가 MockMvc에 자동 포함되지 않는다.

**증상**:
- `GET /auth/account` → `NullPointerException: Parameter specified as non-null is null: method AuthController.getAccount, parameter principal` → 500
- 배포 환경(CloudFront → Lambda URL)에서 CORS 헤더 미설정 → 브라우저 CORS 에러

**원인 분석**: CloudWatch 로그에서 MockMvc 요청(메인 스레드)에 `JwtAuthenticationFilter` 로그가 없음을 확인. `FilterChainProxy`가 없으니 `CorsFilter`, `JwtAuthenticationFilter`, `SecurityContextHolderAwareRequestFilter` 모두 미실행 → `request.getUserPrincipal()` = null → Kotlin non-null 파라미터 NPE.

**해결**:
```kotlin
val securityFilter = ctx.getBean("springSecurityFilterChain") as jakarta.servlet.Filter
val builder = MockMvcBuilders.webAppContextSetup(ctx as WebApplicationContext)
builder.addFilters<DefaultMockMvcBuilder>(securityFilter)
mockMvc = builder.build()
```

> `spring-security-test`의 `springSecurity()` configurer를 쓰면 더 간결하지만, 해당 라이브러리가 `testImplementation`이므로 `springSecurityFilterChain` 빈을 직접 가져와 `addFilters`로 등록하는 방식 사용.

### 8. SnapStart 복원 후 HikariCP 연결 문제

**증상**: SnapStart 복원 직후 DB 쿼리 실패. CloudWatch 로그에서 두 가지 경고 확인:
```
HikariPool-1 - Failed to validate connection (This connection has been closed.)
HikariDataSource is not configured to allow pool suspension.
HikariPool-1 - Thread starvation or clock leap detected (housekeeper delta=1m11s...)
```

**원인**: 스냅샷 저장 시점의 DB 연결이 복원 후 죽어 있음(PgBouncer가 유휴 연결 종료). `keepalive-time`만으로는 이미 죽은 연결을 복원 직후 즉시 감지하지 못함.

**해결**:
```yaml
hikari:
  keepalive-time: 30000       # 유휴 중 연결 끊김 사전 예방
  connection-test-query: SELECT 1  # pool에서 꺼낼 때 즉시 검증 → 죽은 연결 교체
  allow-pool-suspension: true # 체크포인트 전 pool 중단 허용 (경고 제거)
```

**후속 (2026-10-16)**: 같은 시기(`cb45a3c`, 2026-03-14)에 넣은 자체 CRaC 훅 `DataSourceCracHook`(체크포인트 전
`suspendPool()`, 복원 후 `resumePool()`)을 삭제했다. Spring Boot 3.2+는 `org.crac`가 클래스패스에 있으면
[`HikariCheckpointRestoreLifecycle`](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/jdbc/HikariCheckpointRestoreLifecycle.html)을
자동 등록해(3.5.8 `DataSourceCheckpointRestoreConfiguration`) 체크포인트 직전에 풀을 멈추고 커넥션을 닫고, 복원 때
다시 연다. 공식 Javadoc의 설명은 _"정지되면 풀을 중단해 대여 시도를 막고, 열린 커넥션과 유휴 커넥션을 제거한다"_ (번역)이다.
자체 훅은 이와 겹쳤을 뿐이고, 주석은 "suspend해 커넥션을 닫는다"고 했지만 HikariCP의 `suspendPool()`은 대여만 막는다.
운영 로그로 겹침을 확인했다(2026-09-16~10-16): 체크포인트의 `Suspending Hikari pool`(내장 기능) 769건, 복원 1,123건
중 내장 기능의 `Resuming Hikari pool` 0건. 자체 훅이 먼저 풀을 다시 열어 내장 기능은 할 일이 없었다는 뜻이다. 삭제 뒤에는
복원 때마다 `Resuming Hikari pool`이 찍혀야 한다. `allow-pool-suspension: true`와 `org.crac` 의존성은 내장 기능이 쓰므로 남긴다.

### 9. 워밍 핑 사이 HikariCP 백그라운드 보충이 얼어붙어 `EAUTHTIMEOUT` 반복 (2026-10-16)

**증상**: 2026-07-25부터 아래 로그가 하루 15~47건(10-15까지 82일간 2,425건) 찍혔다. 시각은 거의 모두
매시 x2분·x7분 49초, 즉 워밍 핑(§6) 시각이다.
```
WARN [onnection-adder] com.zaxxer.hikari.pool.PoolBase : HikariPool-1 - Pool is empty, failed to create/setup connection (...)
org.postgresql.util.PSQLException: FATAL: (EAUTHTIMEOUT) timeout while waiting for message
```
사용자 요청 실패는 없었다 — 로그 전체 기간(2026-03~)에 대여 타임아웃(`Connection is not available`)과 DB 연결
계열 예외가 0건이고, 2026-10-14~15 48시간 동안 `Url5xxCount`·`Errors`도 0이었다(URL 요청 5,240건). 다만 조용한
시간 뒤 첫 DB 요청이 0.3초가량 늦었다(실측 339ms·395ms, 같은 시기 일반 요청 60~80ms).

**원인**:
- `EAUTHTIMEOUT`은 Supabase 풀러(Supavisor)가 클라이언트의 인증 메시지를 기다리다 시간이 넘으면 보내는 에러다
  ([정의](https://github.com/supabase/supavisor/blob/5df5caf10694bb68ddd3eca14ac005832de40427/lib/supavisor/errors/auth_timeout_error.ex)).
  대기 시간은 15초다([`client_handler.ex:347`](https://github.com/supabase/supavisor/blob/a7a1903616c7badce754b4f00195a17240f97103/lib/supavisor/client_handler.ex#L347),
  main 브랜치 기준 — 우리가 붙는 배포 버전의 값은 확인하지 않았다). 즉 커넥션을 **새로 맺는 도중에만** 난다.
- Lambda는 호출이 끝나면 실행 환경을 얼린다. AWS 문서는 _"함수가 끝날 때 완료되지 않은 백그라운드 프로세스나
  콜백은 Lambda가 실행 환경을 재사용할 때 재개된다"_ (번역, [실행 환경 수명 주기](https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtime-environment.html))고 쓴다.
- `minimum-idle: 1`일 때는 풀이 비면 Hikari의 `connection-adder` 스레드가 요청과 무관하게 혼자 커넥션을 만든다.
  워밍 핑은 DB를 건드리지 않아 수 ms 만에 끝나므로 이 보충이 인증 도중에 얼어붙었고, 15초 뒤 풀러가 끊었다.
  다음 핑에 깨어나 FATAL을 읽고 재시도하지만 또 얼어붙어, 핑만 받는 컨테이너는 풀이 몇 시간씩 빈 채로 남았다.
- 풀이 비는 계기는 SnapStart다. 스냅샷 직전에 Spring Boot의
  [`HikariCheckpointRestoreLifecycle`](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/jdbc/HikariCheckpointRestoreLifecycle.html)이
  커넥션을 닫으므로(로그 `Suspending Hikari pool`), 복원된 컨테이너는 늘 빈 풀로 시작하고 복원 순간 시작된 보충이
  곧바로 얼어붙는다. Lambda는 몇 시간마다 컨테이너를 새로 복원한다(실측 약 2시간).
- 2026-10-14~15 48시간의 51건은 복원 뒤 첫 호출 8건, 핑만 받은 컨테이너 40건, 사용자 요청 중 3건이었다(마지막
  3건은 재시도로 흡수). 핑 도입(2026-07-25 11:13 KST, CloudTrail `PutTargets`) 전 4.5개월은 2건뿐이었다.
- `Pool is empty` WARN은 풀이 비어 있고 실패가 1분 넘게 이어질 때만 찍힌다([`PoolBase.java:387-389`](https://github.com/brettwooldridge/HikariCP/blob/HikariCP-6.3.3/src/main/java/com/zaxxer/hikari/pool/PoolBase.java#L387-L389)) —
  그래서 핑마다가 아니라 10~30분 간격으로 보였고, 실제 실패 시도는 로그보다 많다.

```mermaid
sequenceDiagram
  participant EB as EventBridge 워밍 핑
  participant L as Lambda 컨테이너
  participant H as Hikari connection-adder
  participant S as Supavisor
  EB->>L: /actuator/health (수 ms, DB 미사용)
  L->>H: 풀이 비어 있음 → 보충 시작
  H->>S: 접속 후 인증 시작
  Note over L: 핑 끝 → 환경 얼림 (인증 도중 멈춤)
  S-->>H: 15초 무응답 → FATAL EAUTHTIMEOUT, 연결 종료
  EB->>L: 5분 뒤 다음 핑으로 깨어남
  H->>H: FATAL 읽음 → WARN 로그, 재시도 → 또 얼어붙음
```

**해결** (`src/main/resources/application.yml`):
```yaml
spring.datasource.hikari:
  minimum-idle: 0             # 풀이 혼자 커넥션을 미리 만들지 않음
management.health.db:
  enabled: true               # 워밍 핑이 커넥션을 빌려 SELECT 1 → 연결을 데워 둠
```
- `minimum-idle: 0`: HikariCP 6.3.3은 보충(`fillPool`)을 유휴 수가 `minimum-idle`보다 적을 때만 하고, 수명 만료
  교체와 `resumePool` 뒤에는 커넥션을 기다리는 스레드가 있을 때만 새로 만든다([`HikariPool.java`](https://github.com/brettwooldridge/HikariCP/blob/HikariCP-6.3.3/src/main/java/com/zaxxer/hikari/pool/HikariPool.java)).
  그래서 커넥션 생성이 요청이 기다리는 동안, 즉 환경이 깨어 있는 동안에만 일어난다.
- 핑이 DB를 확인하므로 핑이 연결 완료까지 기다려 주고, 핑을 받는 컨테이너는 연결이 데워진 채 유지된다.
- 트레이드오프: 핑을 받지 않는 컨테이너는 `idle-timeout`(10분) 넘게 쉰 뒤 첫 DB 요청에서 연결을 새로 맺는다.
  DB 장애 때는 핑이 `connection-timeout`(30초)까지 기다렸다가 503을 받는다(§6).

**채택하지 않은 대안**:
- pgjdbc `connectTimeout`·`socketTimeout` 추가 — 얼어 있는 동안은 클라이언트 코드가 돌지 않아 효과가 없다
- 세션 모드(5432)나 직접 연결 — Postgres도 인증 대기 제한 `authentication_timeout`(기본 1분,
  [PostgreSQL 문서](https://www.postgresql.org/docs/current/runtime-config-connection.html))이 있어 5분 간격 핑이면
  똑같이 끊긴다. 직접 연결은 IPv4 애드온이 없으면 IPv6 전용이다([Supabase 문서](https://supabase.com/docs/guides/database/connecting-to-postgres))
- `PoolBase` 로그 레벨 올리기 — 실제 DB 장애도 가린다

**확인 방법**: CloudWatch Logs Insights(`/aws/lambda/link-sphere-api`)에서
`filter @message like /EAUTHTIMEOUT/ | stats count() by bin(1d)` — 배포 다음 날부터 0건이어야 한다.
