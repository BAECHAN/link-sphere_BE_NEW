# Changelog

이 프로젝트(Link-Sphere BE)의 주요 변경 사항을 기록합니다.

형식은 [Keep a Changelog](https://keepachangelog.com/ko/1.1.0/)를 따르며,
버전 표기는 [유의적 버전(SemVer)](https://semver.org/lang/ko/)을 사용합니다.

각 항목은 `스코프` + 한 줄 요약이며, 배경·구현은 접힌 `배경·구현` 블록에 있습니다.

## [Unreleased]

## [0.13.0] - 2027-01-03

### Added

- `auth` 만든 지 93일 지난 로그인 기록을 4일마다 지움
  <details><summary>배경·구현</summary>

  로그인하거나 갱신할 때마다 `member_sessions`에 한 줄씩 쌓이는데 지우는 코드가 없었다. 이제 `account-purge` 잡이 만든 지 93일 지난 줄을 지운다.
  93일은 통신비밀보호법 시행령의 로그 보관 기간 3개월에 하루를 더한 값이다. 로그인은 길어도 30일이라 쓰는 중인 로그인은 지워지지 않고, 이 관계가
  깨지면 테스트가 막는다. 이미 만료된 줄이라 토큰 재사용 탐지와 로그아웃의 동작은 같다. 93일 넘게 요청 없이 열어
  둔 탭만 `TOKEN_EXPIRED` 대신 `INVALID_TOKEN`을 받아 자동 갱신 없이 로그인 만료로 안내된다. 이 표는 백업에 없어 지운 줄은 되살릴 수 없다. 계획은
  `docs/plans/2027-01-02-member-session-retention.md`. (`MemberSessionService.purgeExpired`, `MemberSessionRepository`,
  `AccountPurgeJobHandler`, [PR #387](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/387))

  </details>

- `infra` 앱이 DB에 접속할 때 쓸, 내용만 읽고 쓰는 계정의 권한을 만듦
  <details><summary>배경·구현</summary>

  앱이 표의 주인 `postgres`로 접속하고 있어, 앱이 뚫리면 데이터를 읽고 쓰는 것을 넘어 표를 지우거나 계정을 만드는 것까지 된다. 그래서 행을 읽고, 넣고,
  고치고, 지우는 것만 되는 `link_sphere_app`을 둔다. 이번에는 권한만 만들고 앱은 아직 `postgres`로 접속한다. 앞으로 만드는 표에도 같은 권한이 저절로
  붙는다. 통합 테스트와 서빙 경로 비교는 이제 이 계정으로 접속해, 권한이 빠지면 병합 전에 실패한다. 계획은 `docs/plans/2027-01-02-app-db-role.md`, 계정을
  만드는 법은 `docs/DEPLOY.md` 16-3. (`V42__grant_app_role.sql`(신규), `PostgresIntegrationTest.kt`, `AppDBRoleIntegrationTest.kt`(신규), `prelude.sql`,
  `scripts/serving-path-experiment/run.sh`, [PR #389](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/389))

  </details>

- `infra` 새 버전을 공개하기 전에 로그인한 사용자의 조회도 확인함
  <details><summary>배경·구현</summary>

  배포는 새 버전을 직접 불러 본 뒤 통과해야 공개하지만 로그인하지 않은 요청만 보냈다. 그래서 북마크 폴더처럼 로그인해야 읽는 표가 깨진 버전도
  통과했다. 이제 데모 계정으로 로그인해 내 정보, 북마크 폴더와 글, 알림, 내 댓글을 읽고 로그아웃한다. 하나라도 실패하면 공개하지 않고 `prod`는 이전
  버전을 그대로 가리킨다. 글이나 북마크는 바꾸지 않는다. 저장소 비밀값 `DEMO_PASSWORD`가 있어야 배포가 끝난다. 계획은
  `docs/plans/2027-01-02-signed-in-release-check.md`. (`deploy.yml`, `scripts/verify-signed-in.mjs`(신규),
  `scripts/lib/verify-signed-in.mjs`(신규), [PR #384](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/384))

  </details>

- `infra` 배포가 끝나면 실행 화면에 직전 버전과 되돌리기 명령을 남김
  <details><summary>배경·구현</summary>

  배포는 `prod`를 새 버전으로 옮기지만 그 전 버전을 남기지 않아, 급히 되돌릴 때 버전부터 찾아야 했다. 이제 옮기기 바로 전에 버전을 읽어 두고, 끝나면
  Actions 실행 화면에 직전 버전, 되돌리면 안 되는 경우, CloudShell에 붙여 넣을 명령을 적는다. 되돌리기는 지금처럼 사람이 한다. 읽지 못하거나 안내가
  실패해도 배포는 그대로 끝난다. 계획은 `docs/plans/2027-01-02-error-reference-and-rollback-summary.md`. (`deploy.yml`,
  `scripts/rollback-summary.mjs`(신규), `scripts/lib/rollback-summary.mjs`(신규), [PR #380](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/380))

  </details>

- `notification` 신고와 숨기기의 결과를 알리고 다시 봐 달라는 요청을 받는 API 추가
  <details><summary>배경·구현</summary>

  신고한 회원과 글쓴이가 결과를 알 길이 없었고, 숨겨진 쪽이 잘못됐다고 말할 방법도 없었다. 숨김, 되돌림, 완전히 지움, 신고 결과를 알림함에 넣는다.
  새 종류는 아홉 가지이고 휴대폰 알림은 보내지 않는다. 볼 수 없는 글의 알림은 글과 댓글의 id를 비워 결과만 보인다. 숨긴 이유는 쓴 회원에게만 간다. 댓글을
  숨기면 그 댓글이 달렸다고 알린 알림을 지운다. 숨겨진 글과 댓글을 쓴 회원은 `POST /appeal`로 숨겨져 있는 동안 한 번 다시 봐 달라고 하고,
  `GET /appeal`로 상태를 본다. 관리자는 `GET /admin/appeal`에서 요청을 보고, 되돌리거나 `POST /admin/appeal/{hideId}/rejection`으로 까닭을 적어 그대로
  둔다. `GET /admin/report/count`에 `appealCount`가 늘었다.

  `GET /notifications`의 `author`·`content`·`postId`·`postTitle`·`commentId`가 비어 있을 수 있게 됐고 `targetType`·`hideReason`이 늘었다. 비어 있는 알림은
  운영자가 숨기거나 신고를 닫아야 생기는데 그 화면이 아직 없어, 회원 사이트가 새 알림을 보일 수 있게 된 뒤에 처음 생긴다. 구조와 운영자가 지킬 것은
  `docs/CONTENT-MODERATION.md`, 계획은 `docs/plans/2026-12-26-report-and-hide.md`. (`AppealService.kt`(신규), `AppealController.kt`(신규),
  `AppealAdminController.kt`(신규), `ContentHideService.kt`, `ReportAdminService.kt`, `NotificationService.kt`, `NotificationFinder.kt`,
  `TableNotification.kt`, [PR #364](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/364))

  </details>

- `post` 회원이 글과 댓글을 신고하고 운영자가 보고 처리하는 API 추가
  <details><summary>배경·구현</summary>

  회원이 문제 있는 글이나 댓글을 보아도 알릴 길이 없었다. `POST /report`가 이유 아홉 가지와 설명을 받아, 신고할 때의 글자와 함께 저장한다.
  이메일을 인증한 회원이 남의 글과 댓글을 하루 20건까지 신고하고, 같은 글은 처리될 때까지 한 번이다. 데모 계정은 신고할 수 없다.
  `GET /report/pending`은 처리하지 않은 내 신고를 준다. 관리자는 `GET /admin/report`에서 같은 글의 신고를 카드 하나로 본다. 숨기면 그 글의 신고도
  함께 닫히고, 그대로 두려면 `POST /admin/report/dismissal`로 신고만 닫는다. 불법촬영물이면 `DELETE /admin/post/{postId}`와
  `DELETE /admin/comment/{commentId}`로 사진 파일까지 지우며 되돌릴 수 없다. 신고 목록을 열 때마다 관리자 접속 기록에 남긴다.

  신고는 1년, 신고할 때의 글자는 90일이 지나면 지운다. 기한 없이 두던 숨긴 기록과 관리자 접속 기록도 1년쯤 지나면 지운다. 4일마다 도는 잡
  `account-purge`가 함께 지우고, 잡의 이름과 AWS 설정은 그대로다. 매일 도는 백업은 숨긴 댓글의 사진을 더는 찾지 않는다. 화면은 관리자 사이트와 회원
  사이트에서 따로 배포하므로 이 변경만으로 회원에게 달라지는 것은 없다. 구조와 운영자가 지킬 것은
  `docs/CONTENT-MODERATION.md`, 계획은 `docs/plans/2026-12-26-report-and-hide.md`. (`ReportService.kt`(신규), `ReportAdminService.kt`(신규),
  `ModerationTargetAssembler.kt`(신규), `ContentHideService.kt`, `PostDeleteFlow.kt`(신규), `CommentDeleteFlow.kt`(신규),
  `CommentImageService.kt`, `AdminAccessLogService.kt`, `domain/purge/AccountPurgeJobHandler.kt`(`domain/auth`에서 옮김), `db-backup.yml`,
  [PR #362](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/362))

  </details>

- `auth` 로그인·로그아웃과 막힌 요청을 앱 로그에 남김
  <details><summary>배경·구현</summary>

  누가 내 계정으로 들어왔거나 비밀번호를 계속 찍어 봐도 확인할 기록이 없었다. 이제 일반 사이트의 로그인 성공·실패·로그아웃을 회원 id와 IP와 함께
  `[Login]`으로, 권한·잠금·횟수 초과·허용하지 않은 관리자 주소로 막힌 요청을 `[Denied]`로 남긴다. 관리자 로그인은 비밀번호가 맞은 순간도
  `[AdminLogin]`으로 남겨 패스키를 끝내지 않은 시도를 찾을 수 있다. 비밀번호, 토큰, 입력한 이메일, 주소의 `?` 뒤는 적지 않는다. 기록은 90일 뒤
  지워지고 알림은 없다. API 응답과 DB는 그대로다. 찾는 법은 `docs/DEPLOY.md` "운영 로그 읽기", 남는 개인정보는 `docs/DATA-PROTECTION.md` §5,
  계획은 `docs/plans/2026-12-29-login-denial-logs.md`. 예외 처리기도 IP를 읽게 되면서 패키지가 순환해 `ClientIPResolver`를 `global/common`에서
  `global/web`으로 옮겼다. 같은 이유로 막힌 요청의 회원 id는 `getUserId()` 대신 `request.remoteUser`로 읽고, 다른 곳에서 쓰면
  `onlyGlobalExceptionHandlerReadsRemoteUser`가 실패한다. (`AuthService.kt`, `AdminAuthService.kt`, `GlobalExceptionHandler.logDenied`,
  `global/web/ClientIPResolver.kt`,
  [PR #363](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/363))

  </details>

- `post` 운영자가 글과 댓글을 숨기고 되돌리는 관리자 API 추가
  <details><summary>배경·구현</summary>

  문제 있는 글이나 댓글을 내릴 방법이 SQL뿐이었다. `PUT`·`DELETE /admin/post/{postId}/hide`와 `/admin/comment/{commentId}/hide`를 더한다. 숨긴 글은
  쓴 사람에게만 이유와 함께 보이고, 다른 사람에게는 목록·검색·북마크·알림함에서 빠지며 주소로 열면 404 `POST_HIDDEN`(권리 침해면
  `POST_HIDDEN_FOR_RIGHTS`)이다. 숨긴 댓글은 다른 사람에게 자리만 남아, 본문은 안내 문구로 바뀌고 이름·사진·링크 카드·좋아요는 비어
  나간다. 고쳐도 저절로 풀리지 않는다. 비밀번호가 공개된 데모
  계정이 쓴 글과 댓글은 숨기면 그 계정에도 보이지 않는다. 회원 응답에는 글의 `hiddenReason`과 댓글의 `isHidden`·`hiddenReason`이 늘고, 이미
  있던 칸은 그대로다. 숨기는 화면은 관리자 사이트에서 따로 배포하므로 이 변경만으로 회원에게 달라지는 것은 없다. 구조와 운영자가 지킬 것은
  `docs/CONTENT-MODERATION.md`, 계획은 `docs/plans/2026-12-26-report-and-hide.md`. (`domain/moderation/`(신규), `PostVisibility.kt`,
  `PostRepository.kt`, `PostRepositoryImpl.kt`, `PostModerationService.kt`(신규), `CommentModerationService.kt`(신규), `CommentService.kt`,
  `PostHiddenException.kt`(신규), [PR #359](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/359))

  </details>

- `auth` 관리자 로그인에 패스키 확인과 접속 주소 제한을 더함
  <details><summary>배경·구현</summary>

  관리자 사이트는 비밀번호만 확인했고, 비밀번호는 메일로 새로 정할 수 있어 메일과 무관한 확인이 하나 더 필요했다. 이제 비밀번호 다음에 패스키를
  확인해야 로그인된다. 패스키가 없으면 첫 로그인에서 등록하고 한 번만 쓰는 복구 코드를 받는다. 복구 코드를 쓰면 예전 패스키가 지워지고 열려 있던 관리자 로그인도 끊긴다. 허용한
  인터넷 주소가 아니면 로그인의 모든 단계와 토큰 갱신을 403으로 막는다. 로그인에 성공하거나 복구 코드를 쓰면 메일로 알린다.
  `POST /auth/admin/login`은 토큰 대신 다음 단계를 주고, `/auth/admin/login/passkey`·`/passkey/registration`·`/recovery`가 늘었다. 일반 사이트의
  로그인은 그대로다. 비밀번호를 새로 정하는 등 세션을 모두 끊으면 하다 만 관리자 로그인도 끊는다. 구조는 `docs/BE-ARCHITECTURE.md` §5, 막혔을 때
  푸는 법은 `docs/DEPLOY.md` 17장, 계획은 `docs/plans/2026-12-28-admin-passkey-login.md`. (`AdminAuthService.kt`, `AdminPasskeyService.kt`(신규),
  `PasskeyValidator.kt`(신규), `AdminNetworkValidator.kt`(신규), [PR #360](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/360))

  </details>

- `post` 유튜브에서 받은 제목을 4일마다 새로 확인하고 사라진 영상의 정보를 지움
  <details><summary>배경·구현</summary>

  유튜브 규정은 API로 받은 데이터를 30일 안에 새로 받거나 지우라고 하는데, 글을 올릴 때 받은 제목을 계속 두고 있었다. 새 잡
  `youtube-refresh`가 글과 댓글의 유튜브 영상을 한꺼번에 다시 확인한다. 제목이 바뀌었으면 맞추고, 직접 쓴 제목은 그대로 둔다. 삭제되거나
  비공개가 된 영상이면 글은 남기고 제목을 "볼 수 없는 영상이에요"로 바꾸며, 그림·설명·AI 요약·태그를 지운다. 메모·댓글·북마크·카테고리는 남는다.
  유튜브에 묻지 못했거나 절반이 넘게 없다고 하면 아무것도 바꾸지 않는다. API 응답의 모양은 그대로다. 잡은 `link-sphere-infra`의 룰에 대상을
  더해야 돌기 시작한다. 구조는 `docs/YOUTUBE-DATA.md`, 계획은 `docs/plans/2026-12-26-youtube-data-refresh.md`.
  (`YoutubeRefreshService.kt`(신규), `PostVideoRefreshService.kt`(신규), `CommentVideoRefreshService.kt`(신규), `YoutubeVideoUrl.kt`(신규),
  `YoutubeVideoClient.findSnippets`, `PostWriteProcessor.kt`, [PR #356](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/356))

  </details>

- `post` 관리자의 출처 목록에 등록한 시각을 더함
  <details><summary>배경·구현</summary>

  관리자 화면이 출처를 상태와 이름으로만 줄 세워, 방금 추가한 출처가 목록 아래쪽에 묻혔다. `GET /admin/feed`의 출처에 `createdAt`이 늘어나
  화면이 등록한 순서로 보여 줄 수 있다. 출처를 고쳐도 이 값은 바뀌지 않는다. DB는 그대로이고 회원이 쓰는 API의 응답도 그대로다. 화면은 관리자
  사이트에서 따로 배포한다. 계획은 `docs/plans/2026-12-24-bot-management-list.md`. (`FeedAdminService.kt`, `TableFeedSource.kt`,
  [PR #355](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/355))

  </details>

- `post` 봇이 읽는 출처마다 마지막 수집이 언제 실패했는지 남김
  <details><summary>배경·구현</summary>

  수집은 읽는 데 성공했을 때만 시각을 적고 실패하면 이유만 적어, 지금 보이는 실패가 이번 수집의 일인지 지난번 일인지 알 수 없었다.
  `feed_sources.last_error_at`을 더해 실패한 시각을 이유와 함께 적고, 성공하거나 주소를 바꾸면 함께 비운다. `GET /admin/feed`의 출처에
  `lastErrorAt`이 늘어난다. `lastFetchedAt`은 지금처럼 마지막으로 성공한 시각이라 실패해도 남는다. 회원이 쓰는 API의 응답은 그대로다. 화면은
  관리자 사이트에서 따로 배포한다. 계획은 `docs/plans/2026-12-24-bot-management.md`. (`FeedSourceRepository.markFetchFailed`,
  `FeedSourceWriteProcessor.kt`, `TableFeedSource.kt`, [PR #353](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/353))

  </details>

- `post` 관리자의 글 목록을 올린 날이나 마지막 분석 순서로 줄 세움
  <details><summary>배경·구현</summary>

  목록이 올린 날 최신순으로 고정돼, 방금 분석이 끝난 옛 글이 뒤쪽 쪽에 묻혔다. `GET /admin/post`가 `sort`(`LATEST`·`OLDEST`·`ANALYSIS_LATEST`·
  `ANALYSIS_OLDEST`)를 받는다. 보내지 않으면 지금처럼 올린 날 최신순이다. 분석한 시각이 없는 글은 분석순에서 늘 맨 뒤다. 분석순으로 보다가 글을 다시
  맡기면 그 글의 자리가 바뀌어 다음 쪽에서 글을 건너뛸 수 있어, 목록을 연 뒤에 맡긴 글은 맨 앞에 둔다. 화면은 관리자 사이트에서 따로 배포한다. 계획은
  `docs/plans/2026-12-24-post-management-sort.md`. (`PostRepository.findAdminRows`, `PostRepository.searchAdminRows`, `PostAdminService.getPosts`,
  [PR #350](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/350))

  </details>

- `post` 봇이 읽는 출처와 봇의 관심사를 관리하는 관리자 API 추가
  <details><summary>배경·구현</summary>

  출처를 더하거나 끄고 관심사를 바꾸려면 운영 DB에 SQL을 실행해야 했고, 어느 출처가 막혔는지도 DB를 열어야 보였다. `GET /admin/feed`로 상태를
  보고, 출처를 추가·수정·켜고 끄기·삭제하고, 관심사를 고친다. 피드 주소뿐 아니라 블로그 주소와 유튜브 채널 주소(`/@이름`)를 넣어도 읽을 주소를
  찾는다. 서버가 임의 주소로 접속하는 일이라 회원이 링크를 올릴 때와 같은 내부망 검사를 거치고, 읽히지 않는 주소는 이유(`FEED_UNREACHABLE`·
  `FEED_NOT_DETECTED`·`FEED_EMPTY`)를 알리고 저장하지 않는다. 바꾼 일은 `admin_actions`에 남는다. 회원이 쓰는 API의 응답은 그대로다. 화면은 관리자
  사이트에서 따로 배포한다. 계획은 `docs/plans/2026-12-24-bot-management.md`. (`FeedAdminController.kt`(신규), `FeedAdminService.kt`(신규),
  `FeedDetector.kt`(신규), `FeedSourceWriteProcessor.kt`(신규), `YoutubeVideoClient.kt`,
  [PR #351](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/351))

  </details>

- `post` 글을 분석할 때마다 기록을 남기고 관리자의 글 목록에 함께 줌
  <details><summary>배경·구현</summary>

  `posts`에는 마지막 분석의 결과만 남아, 여러 번 실패한 글과 한 번 실패한 글을 가릴 수 없고 처음에 왜 실패했는지도 사라졌다. 글을 올리거나
  회원이 고쳐 다시 분석하거나 관리자가 다시 맡길 때마다 새 표 `post_ai_analysis_logs`에 한 행을 만들고, 끝나면 그 행에 결과와 이유를 적는다.
  맡길 때 만들므로 멈춘 분석도 남는다. `GET /admin/post`가 글마다 `analysisLogs`로 최신부터 준다. 기록에는 제목·링크·회원 id를 담지 않고, 글을
  지우면 함께 지워진다. 배포한 뒤의 분석부터 쌓인다. 회원이 쓰는 API의 응답은 그대로다. 화면은 관리자 사이트에서 따로 배포한다. 계획은
  `docs/plans/2026-12-24-post-analysis-logs.md`. (`PostAIAnalysisLogService.kt`(신규), `TablePostAIAnalysisLog.kt`(신규), `PostWriteProcessor.kt`,
  `PostAIAdminService.kt`, `PostAIResultProcessor.kt`, `PostAdminService.kt`, [PR #348](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/348))

  </details>

- `post` 관리자가 글마다 AI 분석 상태와 이유를 보고 글을 찾는 API 추가
  <details><summary>배경·구현</summary>

  관리자 화면에서 다시 분석을 맡겨도 끝난 글이 목록에서 사라져 처리됐는지 알 수 없었다. "본문 없음"은 아직 안 돌린 글과 돌렸는데 읽을 글이
  없던 글을 함께 뜻했고, 요약만 빈 글 62건은 나오지 않았다. `GET /admin/post`를 더한다. 저장된 값으로 상태 9개를 계산하고, 왜 그 상태인지
  (사이트가 막음, 글자가 모자람, AI 사용량 한도 등)를 함께 준다. 쪽 번호로 읽고, 글 주소·제목·원문 링크·닉네임으로 찾는다. 다른 회원의 비공개
  글은 글 주소로만 찾아지고 제목·링크·닉네임을 싣지 않는다. 다시 맡길 수 있는 글은 요약이 빈 글까지 넓어지고, 돌려 봤지만 내용이 모자란 글은
  빠진다. 이유는 글을 올리거나 고칠 때도 남긴다. 회원이 쓰는 API의 응답은 그대로다. 화면은 관리자 사이트에서 따로 배포한다. 옛
  `GET /admin/post/ai-status`는 그 뒤에 지운다. 계획은 `docs/plans/2026-12-23-post-management.md`. (`PostAdminService.kt`(신규),
  `PostRepository.kt`, `AIStatusReason.kt`(신규), `PageContentFailure.kt`(신규), `GeminiFailure.kt`(신규),
  [PR #343](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/343))

  </details>

- `auth` 관리자만 로그인되는 관리자 사이트 로그인 API 추가
  <details><summary>배경·구현</summary>

  관리자 사이트가 회원과 같은 로그인 API를 불러, 일반 회원도 로그인된 뒤에야 막혔다. `POST /auth/admin/login`·`/refresh`·`/logout`을 따로
  둔다. 관리자가 아니거나 탈퇴를 신청한 회원은 비밀번호가 맞아도 틀린 것과 똑같은 401을 받고 횟수와 잠금도 같다. 다르게 답하면 그 비밀번호가
  맞다는 것이 드러난다. 관리자 사이트의 로그인은 35분 동안 갱신하지 않거나 8시간이 지나면 끝난다. 틀린 횟수는 일반 로그인과 따로 세고,
  메일로 비밀번호를 재설정하면 함께 풀린다. 로그인·실패·로그아웃을 회원 번호와 IP와 함께 새 표 `admin_access_logs`에 남긴다. 일반 사이트의
  로그인은 그대로다. 계획은 `docs/plans/2026-12-23-admin-login.md`. (`AdminAuthController.kt`(신규), `AdminAuthService.kt`(신규),
  `SessionSite.kt`(신규), `AdminAccessLogService.kt`(신규), `MemberSessionService.kt`,
  [PR #341](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/341))

  </details>

- `auth` 관리자 사이트 주소(`admin.linksphere.click`)에서 오는 요청을 허용
  <details><summary>배경·구현</summary>

  관리자 화면을 별도 사이트로 만든다. 화면과 API의 주소가 같아도 서버가 받는 Host는 Lambda 주소라, 허용 목록에 없는 주소의 로그인
  요청은 403 `Invalid CORS request`로 막힌다(2026-09-29에 겪음). `app.cors.allowed-origins`에 새 주소를 더하고, 허용하는 주소와
  막는 주소를 `CorsOriginTest`로 확인한다. 계획은 link-sphere-admin의 `docs/plans/2026-12-23-admin-site.md`.
  (`application.yml`, `CorsOriginTest.kt`(신규), [PR #340](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/340))

  </details>

- `post` 남의 글에도 나만 보는 메모를 적는 API 추가
  <details><summary>배경·구현</summary>

  메모가 글 등록·수정 요청에 묶여 있어 글쓴이만 적을 수 있었다. 남의 글을 북마크하면서도 이유를 남길 수 있게 `PUT /post/{id}/memo`를 더한다.
  볼 수 있는 글이면 누구나 적고, 적은 사람의 응답과 검색에만 쓰인다. 글쓴이도 자기 글에 남이 메모를 적은 것을 알 수 없다. 빈 글자를 보내면
  지운다. 없는 글과 남의 비공개 글에는 똑같이 404를 준다. 지울 때는 공개 여부를 확인하지 않아, 비공개로 바뀐 글에 적어 둔 메모도 지울 수
  있다. 길이 확인과 저장을 `PostMemoService`로 모아 등록·수정과 같은 규칙을 쓴다. 기존 요청·응답은 그대로다. 화면은 FE에서 따로 배포한다.
  계획은 `docs/plans/2026-12-23-post-memo-any-post.md`. (`PostMemoService.kt`(신규), `PostController.kt`, `PostWriteProcessor.kt`,
  [PR #339](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/339))

  </details>

- `post` 관심사가 다른 봇 3명이 블로그·유튜브·음악 링크를 골라 올림
  <details><summary>배경·구현</summary>

  글을 올리는 봇이 하나였고 개발 블로그만 읽었다. 출처마다 맨 앞 글을 내용과 상관없이 올렸다. `프론트봇`과 `일상봇`을 더하고, 출처 19곳(피드
  9곳, 유튜브 채널 10곳)을 새로 넣었다. 출처마다 올릴 봇을 정하고(`feed_sources.bot_id`), 봇의 관심사는 새 표 `feed_bots`에 적는다. 출처마다 최근
  14일 글을 최대 5건 모아 제목을 Gemini에 한 번 보내고, 봇마다 관심사에 맞는 글만 고른다. 맞는 글이 없는 봇은 쉬고, AI 호출이 실패하면 아무것도
  올리지 않고 Lambda가 다시 실행한다. 봇마다 최대 2건, 출처마다 1건이고 일정(4일마다)과 전체 5건 상한은 그대로다. 유튜브 채널은 공식 API로
  읽고 3분 이하 영상은 뺀다. 로컬 도구 `ai-backfill`은 첫 봇이 아니라 모든 봇의 글을 본다. FE 의존 없음. 계획은
  `docs/plans/2026-12-23-interest-bots.md`. (`FeedCrawlService.kt`, `FeedParser.kt`, `TableFeedBot.kt`(신규), `YoutubeVideoClient.kt`, `GeminiClient.kt`,
  `GeminiPrompts.kt`, [PR #338](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/338))

  </details>

- `post` 내 글에 나만 보는 메모를 적고 그 메모로 검색
  <details><summary>배경·구현</summary>

  식당 글을 저장해 두고 `생신`으로 찾았는데 나오지 않았다. 글에 저장된 글자가 식당 이름뿐이었고, 저장한 이유를 적을 칸이 없었다. 글을
  등록·수정할 때 한 줄 메모(`memo`, 200자)를 받아 새 표 `post_memos`에 둔다. 피드와 북마크함 검색은 보는 사람의 메모도 함께 찾고, 걸린 단어마다
  제목과 같은 점수를 준다. 메모는 쓴 사람의 응답에만 실리고, 메모로 걸린 글은 `isMemoMatch`로 알린다. 남과 비로그인에게는 메모도, 메모로 찾은
  글도 나가지 않는다. AI 분석·임베딩·로그에는 넣지 않아 의미 검색으로는 찾지 못한다. 수정에서 `memo`를 안 보내면 그대로 두고 빈 글자를 보내면
  지운다. 링크를 바꿔도 메모는 남는다. 로그인한 사람의 목록·상세는 조회문이 1개, 검색은 2개 는다. 화면은 FE에서 따로 배포한다. 계획은
  `docs/plans/2026-12-23-post-memo.md`. (`PostWriteProcessor.kt`, `PostSearchQuery.kt`, `PostResponseAssembler.kt`, `PostMemoRepository.kt`(신규),
  [PR #336](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/336))

  </details>

- `post` 관리자가 AI 요약이 없는 글을 보고 다시 분석하게 하는 API 추가
  <details><summary>배경·구현</summary>

  AI 분석이 실패하거나 도중에 유실된 글은 요약이 빈 채로 남고, 되살리는 길이 로컬 도구뿐이었다. 관리자 역할 `ADMIN`을 만들고, 관리자만 부를
  수 있는 API 두 개를 더했다. `GET /admin/post/ai-status`는 실패했거나, 본문이 없었거나, 1시간 넘게 끝나지 않았거나, 처리 중인 글을 상태별
  수와 함께 준다. 다른 회원의 비공개 글은 제목과 링크를 싣지 않는다. `POST /admin/post/ai-analysis`는 고른 글(최대 10개)을 다시 맡긴다. 겹쳐
  눌러도 글마다 한 번만 맡기고, 누가 언제 어느 글을 다시 맡겼는지 새 표 `admin_actions`에 남긴다. 맡긴 글은 새 잡 `post-reanalysis`가 링크를
  다시 읽어 차례로 분석하고, 15초가 지나면 남은 글을 새 잡으로 넘긴다. 기존 요약은 실패해도 지워지지 않는다. 멈춘 글을 가려내려고 분석을
  맡긴 시각을 `posts.ai_requested_at`에 남긴다. 화면은 FE에서 따로 배포한다. 계획은 `docs/plans/2026-12-23-admin-ai-analysis.md`.
  (`domain/admin/`(신규), `PostAIAdminController.kt`(신규), `PostAIAdminService.kt`(신규), `PostReanalysisService.kt`(신규), `MemberRole.kt`,
  `Permission.kt`, `PostWriteProcessor.kt`, [PR #337](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/337))

  </details>

- `post` 글 목록에 닉네임이 정확히 같은 작성자의 글만 거르는 author 파라미터 추가
  <details><summary>배경·구현</summary>

  화면에서 글 카드의 작성자 이름을 누르면 그 사람의 글만 보여 주려 한다. 지금 있는 `nickname`은 닉네임에 그 글자가 든 회원을 모두 찾는
  부분 일치라 `kim`을 누르면 `kimchi`의 글도 섞인다. 그래서 `GET /post?author=<닉네임>`을 따로 두고, 닉네임과 대소문자만 빼고 똑같은 회원의
  글만 돌려준다. 쉼표로 여러 명을 주면 그중 누구의 글이든 나오고, `nickname`과 함께 주면 두 조건에 모두 맞는 회원만 남는다. 탈퇴 신청 중인
  회원은 빠진다(`nickname`과 같은 기준). 찾는 쿼리는 이미 있는 `lower(nickname)` 고유 색인을 쓰므로 DB 구조는 바뀌지 않는다. 넣지 않아도
  되는 새 파라미터라 지금 화면은 그대로 동작하고, 화면은 FE에서 따로 배포한다. 계획은 `docs/plans/2026-12-22-post-author-filter.md`.
  (`PostController.kt`, `PostService.kt`, `MemberService.kt`, `MemberRepository.kt`, [PR #331](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/331))

  </details>

- `comment` 내 글의 댓글과 내 댓글의 답글 알림을 서버에 90일 동안 저장
  <details><summary>배경·구현</summary>

  알림이 푸시로만 나가서, 놓치면 무엇이 왔는지 다시 볼 곳이 없고 푸시를 받지 못하는 브라우저에서는 처음부터 알 수 없었다. 댓글·답글을
  등록하는 트랜잭션에서 받는 사람마다 한 행을 넣고, 화면이 쓸 API 네 개(`GET /notifications`, `GET /notifications/summary`,
  `POST /notifications/seen`, `POST /notifications/read`)를 더했다. 이름·본문·글 제목은 저장하지 않고 볼 때 읽어 수정·삭제·비공개·탈퇴가 바로
  반영된다. 댓글을 지우면 그 알림도 사라지고, 볼 수 없게 된 글의 알림은 목록과 숫자에서 빠진다. 확인(알림함을 열었나)과 읽음(그 댓글을
  봤나)을 따로 기록한다. 90일이 지난 행은 4일마다 도는 `account-purge` 잡이 지운다. 알림 저장이 실패하면 댓글 등록도 실패한다. 푸시는
  그대로다. 화면은 FE에서 따로 배포한다. 계획은 `docs/plans/2026-12-21-notification-inbox.md`.
  (`domain/notification/`(신규), `NotificationCommentAdapter.kt`(신규), `CommentService.kt`, `MemberService.kt`, `AccountPurgeJobHandler.kt`,
  [PR #328](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/328))

  </details>

- `fcm` 운영 알림이 서비스 계정 키 없이 AWS 역할로 Firebase에 인증
  <details><summary>배경·구현</summary>

  푸시 알림을 보낼 때 쓰는 Firebase 서비스 계정 키가 배포 파일(JAR) 안에 들어 있었다. 키를 없애려고, Lambda가 이미 가진 AWS 역할의 신분으로
  Google에 인증하는 길(Workload Identity Federation)을 넣고 2026-12-21에 운영에서 켰다. 환경변수 `FIREBASE_WORKLOAD_IDENTITY_AUDIENCE`가 있을
  때만 쓰인다. 켜면 키 파일이 있어도 읽지 않고, 인증이 실패해도 키로 돌아가지 않는다. 함께 있어야 하는 설정(`FIREBASE_PROJECT_ID`,
  `FIREBASE_WORKLOAD_IDENTITY_SERVICE_ACCOUNT_EMAIL`)이 비면 빠진 이름을 적은 예외로 시작이 실패한다(배포가 멈추는 것까지는 일으켜 보지
  않았다). 새 라이브러리는 더하지 않았다. 운영에서 시험 댓글의 알림이 `success: 1`로 나간 것을 확인했다. 로컬은 지금처럼 키 파일이 있으면
  쓴다. 계획은 `docs/plans/2026-12-19-secrets-config-placement.md` Phase 3, 설명과 Google 등록 명령은 `docs/DEPLOY.md` 4-2.
  (`AwsWorkloadIdentity.kt`(신규), `FcmConfig.kt`, `AwsWorkloadIdentityTest.kt`(신규), `FcmConfigTest.kt`(신규),
  [PR #304](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/304))

  </details>

- `fcm` 알림 발송이 기기 토큰과 상관없는 이유로 실패하면 그 이유를 경고 로그로 남김
  <details><summary>배경·구현</summary>

  알림 발송의 실패는 예외로 던져지지 않고 응답 안에 기기마다 담겨 돌아오기도 한다(잰 것은 Google의 인증 거절과 무효가 된 기기 토큰
  두 경우). 지금까지는 그 가운데 무효가 된 기기 토큰만 골라 지우고 나머지는 버려서, Google이 인증을 거절해도 로그에는
  `success: 0, fail: N` 한 줄만 남았다. 이제 무효 토큰이 아닌 실패가 응답에 있으면
  `[FCM] Send failed for a reason other than an invalid token — userId: …, count: N` 경고를 한 번 남기고 첫 건의 예외를 붙인다(기기마다
  이유가 다를 수 있지만 로그가 길어지지 않게 한 건만 붙이고 건수를 적는다). 키 없는 인증을 켠 뒤 실패했을 때 원인을 로그로 찾으려고
  넣었고, 키 파일로 인증할 때도 같은 경고가 남는다. 로그로 울리는 알람은 `GlobalExceptionHandler`의 ERROR만 봐서 이 경고로는
  울리지 않는다. 무효 토큰을 지우는 동작은 그대로다.
  (`FcmService.kt`, `FcmServiceTest.kt`(신규),
  [PR #304](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/304))

  </details>

### Changed

- `auth` 회원 로그인이 쓰는 동안 이어지고 로그인한 때부터 최대 30일로 바뀜
  <details><summary>배경·구현</summary>

  매일 써도 로그인한 지 7일이면 로그인이 풀려, 글을 쓰던 중에도 다시 로그인해야 했고 푸시 알림도 함께 끊겼다. 이제 갱신할 때마다 그때부터 다시 7일을
  가고, 계속 써도 로그인한 때부터 30일이면 끝난다. 7일 동안 쓰지 않으면 끝나는 것은 같다. 이미 로그인한 기기는 다음 갱신부터 늘어나고 로그아웃되지
  않는다. 남은 로그인을 다른 사람이 계속 쓸 수 있는 기간도 7일에서 30일로 늘어, 회원 사이트에 `POST /auth/logout-all`을 부르는 버튼을 이어서
  넣는다. 관리자 사이트의 로그인(35분, 최대 8시간), access 1시간, 재사용 탐지, API 응답 형태와 DB 구조는 그대로다. 계획은
  `docs/plans/2026-12-31-login-extension-and-logout-all.md`. (`SessionSite.kt`, `MemberSessionService.nextRefreshExpiresAt`,
  [PR #375](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/375))

  </details>

- `feed` 글 올리는 봇 세 명의 프로필 사진을 한 벌로 맞춤
  <details><summary>배경·구현</summary>

  프론트봇과 일상봇은 사진이 없어 닉네임 첫 글자만 보였다. 링크봇 사진을 색만 바꿔 만든 두 장을 넣고, 링크봇도 얼굴을 크게 자른 사진으로
  바꾼다. 파일은 FE의 `public/bots/`에 있다([PR #908](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/908)).
  (`V41__set_bot_images.sql`(신규), `docs/RSS-FEED-BOT.md`, [PR #369](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/369))

  </details>

- `post` 유튜브 그림의 축소 사본을 만들지 않고 목록에서도 원본을 그림
  <details><summary>배경·구현</summary>

  유튜브 규정이 그림을 바꾸지 말라고 하고, 사본은 영상의 그림이 바뀌어도 옛 그림이다. 2026-12-26에 유튜브 글 182건 가운데 사본이 있는 것은
  14건이었다. 있던 사본은 `youtube-refresh` 잡이 지운다. (`OGThumbnailService.kt`, [PR #356](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/356))

  </details>

- `post` 하루가 지난 링크 미리보기를 지움
  <details><summary>배경·구현</summary>

  미리보기는 10분만 쓰는데 지우는 코드가 없어 `link_previews`에 쌓였다. 4일마다 도는 `account-purge` 잡이 하루 지난 행을 지운다.
  (`LinkPreviewService.purgeExpired`, `AccountPurgeJobHandler.kt`, [PR #356](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/356))

  </details>

- `post` 관리자가 글을 한 번에 50건까지 다시 분석하게 함
  <details><summary>배경·구현</summary>

  한 번에 10건까지라 다시 돌릴 글 83건을 9번에 나눠 맡겨야 했다. 쉬지 않고 50건을 돌리면 Gemini 무료 등급의 1분 한도를 넘을 수 있어, 분석한
  글 다음에는 시작한 때부터 4초가 되게 기다린다. 잡이 15초마다 남은 글을 새 잡으로 넘기던 것도 60초로 늘렸다. 15초면 50건에 13번 이어지고, 글이
  조금만 느려도 Lambda가 재귀 호출로 보고 멈추는 약 16번에 닿는다. 50건은 약 3분 20초가 걸리고 잡은 4번쯤 이어진다(계산값).
  10건은 약 25초에서 40초로 늘어난다. 화면은 관리자 사이트에서 따로 배포한다. 계획은 `docs/plans/2026-12-24-post-page-size-and-bulk-retry.md`.
  (`PostReanalysisService.reanalyze`, `PostAIAdminService.MAX_RETRY`, [PR #352](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/352))

  </details>

- `auth` 관리자 API는 관리자 사이트에서 로그인했을 때만 허용
  <details><summary>배경·구현</summary>

  관리자 역할이 있으면 일반 사이트에서 받은 토큰으로도 관리자 API를 부를 수 있었다. 일반 사이트의 로그인은 7일을 가고 접속 기록에도 남지
  않는다. 로그인마다 어느 사이트에서 만들었는지 남기고(`member_sessions.site`), 관리자 권한은 관리자 사이트의 로그인에만 싣는다. 관리자 역할을
  거두면 하던 로그인도 다음 요청에서 끝난다. 지금 운영에 관리자 회원이 없어 영향받는 사람은 없다. (`SessionAuthenticationFilter.kt`,
  `Permission.kt`, [PR #341](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/341))

  </details>

- `fcm` 푸시 알림을 Firebase 등록 토큰 대신 FID로 보냄
  <details><summary>배경·구현</summary>

  Firebase가 등록 토큰으로 보내는 `addAllTokens`를 deprecated로 표시해, 대신 쓰라는 FID(Firebase Installation ID, 앱이 설치된 브라우저마다
  붙는 고유 번호)로 바꿨다. FE가 2026-12-21부터 `POST /fcm/token`의 `token`에 FID를 넣는다. 바꾸기 전에 운영에서 로그인이 살아 있는 행 중
  그 FE 배포 뒤로 갱신되지 않은 행이 0개인 것을 확인했다. API 스펙과 DB 구조, 실패한 행을 정리하는 코드(`UNREGISTERED`·`INVALID_ARGUMENT`일
  때 지움)는 그대로다. 이 API 때문에 달아 둔 `@Suppress("DEPRECATION")` 3곳도 없앴다. 계획은 `docs/plans/2026-12-21-fcm-token-to-fid.md`.
  (`FcmService.kt`, `TableFcmToken.kt`, `FcmTokenDTO.kt`, `FcmServiceTest.kt`, `FcmWithoutNettyTest.kt`, `AwsWorkloadIdentityTest.kt`,
  [PR #315](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/315))

  </details>

- `infra` Spring Boot를 3.5.16에서 4.2.1로 올림
  <details><summary>배경·구현</summary>

  3.5.x의 무료 지원이 2026-06-30에 끝나 새 보안 수정을 받을 수 없었고, 남은 취약점 권고 3건은 Spring Framework 7에서만 고쳐졌다. 4.2.x는
  2027-12-31까지 지원된다. springdoc 3.3.0, Hibernate 7.4.18, Jackson 3.1.9, Tomcat 11, serverless-java-container 3.0.6이 함께 올라가고,
  취약점 때문에 덮어쓰던 라이브러리 버전 7개는 지웠다.
  화면과 DB 구조는 그대로다. API는 응답 JSON의 칸 순서가 바뀔 수 있고(이름과 값은 같다), 참·거짓이나 숫자 칸에 `null`을 직접 보내면 400이
  된다. FE는 그런 값을 보내지 않는다.
  그대로 올리면 깨지던 세 가지를 함께 고쳤다. ① Lambda에서 모든 API가 본문 없는 400이 되던 것은 라이브러리의 문제라
  `ForwardedHeaderConfig.kt`로 임시로 피했다. ② Jackson 3이 없는 값이나 JSON 뒤의 글자에 예외를 던져 링크 미리보기와 AI 요약이 실패하던 것은
  읽는 법을 고쳤다. ③ 로컬 `bootRun`이 바로 꺼지던 것은 자동 설정 하나를 껐다. 로컬 Tomcat 11이 깨진 쿼리(`?=x`, `%ZZ`)에 던지는 예외는
  500 대신 예외에 담긴 400으로 답한다(운영 Lambda는 해당 없음). 계획은 `docs/plans/2026-12-20-spring-boot-4.md`.
  (`build.gradle.kts`, `ForwardedHeaderConfig.kt`(신규), `UrlMetadataExtractor.kt`, `GeminiService.kt`, `S3ImageStorage.kt`, `application.yml`,
  `GlobalExceptionHandler.kt`, `scripts/db/flyway.sh`,
  [PR #297](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/297))

  </details>

- `fcm` 푸시 라이브러리에서 쓰지 않는 Netty를 빼 배포 파일을 줄임
  <details><summary>배경·구현</summary>

  Lambda는 배포 파일의 압축 푼 크기를 250MB까지만 받는데 여유가 약 11.2MB였다. 다음에 올릴 Spring Boot 4는 그보다 커서 그대로는
  배포할 수 없다. Netty는 우리가 쓰지 않는 Firebase 실시간 DB 클라이언트만 부르므로 빼서 여유를 약 17.9MB로 늘렸다. 푸시 발송은 그대로이고,
  Netty 없이 발송되는지 보는 테스트와 다시 들어오면 실패하는 빌드 검사를 더했다. 계획은 `docs/plans/2026-12-20-spring-boot-4.md`.
  (`build.gradle.kts`, `FcmWithoutNettyTest.kt`(신규),
  [PR #293](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/293))

  </details>

### Fixed

- `post` 유튜브의 옛 제목이 남아 있던 글 7건을 지금 제목으로 맞춤
  <details><summary>배경·구현</summary>

  받은 제목의 기록이 없던 글은 첫 확인(2026-12-30) 때 지금 유튜브 제목과 다르면 직접 쓴 제목으로 보고 두었다. 그 가운데 7건은 올린 뒤에 유튜브에서
  바뀐 제목으로 보였고, 그대로 두면 앞으로도 저절로 바뀌지 않는다. 고른 글만 번호 SQL로 맞춰, 다음 확인부터 새 제목을 따라가게 한다.
  (`V40__sync_old_video_titles.sql`, `docs/YOUTUBE-DATA.md` §5-2, #356 보완,
  [PR #367](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/367))

  </details>

- `auth` 인터넷 주소로 횟수를 셀 때 IPv6은 앞 64비트로 묶음
  <details><summary>배경·구현</summary>

  IPv6은 집이나 휴대폰 하나가 주소를 한 묶음으로 받고 기기가 뒤 64비트를 스스로 바꾼다. 주소 전체로 세면 같은 사람도 주소가 바뀔 때마다 새
  사람으로 세어졌다. 로그인 실패, 가입, 인증 메일, 비밀번호 재설정, 이메일 중복 검사, 검색 임베딩, 비로그인 조회수에 적용한다. IPv4는 그대로이고
  한도 숫자, API 응답, 관리자 접속 기록도 그대로다. 키를 직접 이으면 테스트가 막는다. 관리자 복구 코드 API의 설명에 빠졌던 "열려 있던 관리자
  로그인도 끊는다"도 적었다. 계획은 `docs/plans/2026-12-29-ipv6-rate-limit.md`. (`IPBucketKey.kt`(신규), `AuthService.kt`,
  `PasswordResetService.kt`, `AuthController.kt`, `AdminAuthController.kt`, `PostController.kt`, `PostService.kt`,
  [PR #361](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/361))

  </details>

- `post` 느리게 답하는 사이트를 합쳐서 10초까지만 기다리고 링크 미리보기에 1분 한도를 둠
  <details><summary>배경·구현</summary>

  링크를 읽을 때 요청마다 5초 제한을 뒀지만, 운영 JAR에 jsoup의 새 연결 코드가 빠져 있어 천천히 답하는 사이트를 그보다 오래 기다렸다. 주소가
  넘어갈 때마다 5초를 새로 주기도 했다. 새 연결 코드 4개를 JAR 루트에 담아 요청 하나를 5초에 끊고, 넘어간 주소까지 합쳐 10초를 넘으면
  그만둔다. 글 등록·수정, 댓글 링크, RSS 수집, 썸네일 원본 받기에 모두 적용된다. 읽지 못한 링크도 지금처럼 등록된다. 미리보기는 1시간 60번에
  더해 회원당 1분 5번까지만 받고, 넘으면 429 `RATE_LIMIT_EXCEEDED`를 준다. API 응답의 모양과 DB는 그대로다. 계획은
  `docs/plans/2026-12-27-link-fetch-deadline.md`. (`UrlMetadataExtractor.kt`, `LinkPreviewController.kt`, `OGThumbnailService.kt`,
  `build.gradle.kts`, [PR #358](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/358))

  </details>

- `post` 링크에서 가져온 제목·설명·그림 주소에 길이 상한을 둠
  <details><summary>배경·구현</summary>

  외부 페이지에서 읽은 본문은 5,000자에서 잘랐지만 제목·설명·그림 주소는 길이를 보지 않고 저장했다. 비정상적으로 긴 값이 저장되면 그 글이
  든 목록의 응답까지 커진다. 이제 제목은 300자, 설명은 1,000자까지 두고 넘으면 끝에 `…`를 붙인다. 그림 주소는 자르면 열리지 않아
  2,048자를 넘으면 그림이 없는 글로 저장한다. 글 등록·수정, 작성 중 미리보기, 댓글의 링크 카드, 봇이 피드에서 읽은 제목이 대상이고 직접 쓴
  제목은 그대로다. 지금 저장된 글에는 상한을 넘는 것이 없어 고치지 않는다. API 응답의 모양과 DB는 그대로다. 계획은
  `docs/plans/2026-12-27-link-metadata-length-limit.md`. (`LinkPreviewLimits.kt`(신규), `UrlMetadataExtractor.extract`, `FeedParser.kt`,
  [PR #357](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/357))

  </details>

- `post` 봇이 출처를 읽는 동안 끄거나 고친 값이 되돌아가지 않게 함
  <details><summary>배경·구현</summary>

  수집은 출처를 모두 읽어 둔 뒤 하나씩 `save`로 결과를 적었다. `save`는 줄 전체를 쓰므로, 그 사이 끈 출처가 다시 켜지고 지운 출처가 되살아난다.
  지금까지는 출처를 SQL로만 바꿔 겪은 적이 없지만 관리자 API가 생기며 닿는 문제다. 읽은 시각과 오류 두 칸만, 주소가 읽은 그대로일 때만 적는다.
  (`FeedCrawlService.kt`, `FeedSourceRepository.kt`, [PR #351](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/351))

  </details>

- `post` 닉네임을 여러 개 넣어 검색하면 결과가 0건이던 문제 수정
  <details><summary>배경·구현</summary>

  검색창에 `#철수 #영희`를 치면 화면은 `nickname=철수,영희`로 보내는데, 이 값을 나누지 않고 닉네임에 "철수,영희"가 든 회원을 찾아 늘 0건이었다.
  이제 쉼표로 나눠 어느 하나라도 든 회원의 글을 모두 돌려준다. 회원 조회가 닉네임마다 한 번이라 앞 10개까지만 찾는다. 닉네임이 정확히 같은 회원을
  찾는 `author`와 함께 보내면 전에는 둘 다 맞는 회원만 남겼는데, 이제 두 결과를 합친다. 쉼표만 오면 `category`·`author`처럼 거르지 않는다.
  요청·응답 모양은 그대로라 화면 배포를 기다리지 않는다. 계획은 `docs/plans/2026-12-24-multi-nickname-search.md`.
  (`PostService.resolveAuthorFilter`, [PR #347](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/347))

  </details>

- `post` 관리자가 글을 다시 맡기고 다음 쪽으로 가면 글을 건너뛰던 문제 수정
  <details><summary>배경·구현</summary>

  다시 맡긴 글은 "처리 중"이 되어 걸러 보던 목록에서 빠진다. 쪽은 남은 글에서 앞의 수만큼 건너뛰어 세므로, 한 쪽 10건을 맡기고 다음 쪽으로
  가면 10건을 보지 못했다. `GET /admin/post`의 응답에 목록을 연 시각 `openedAt`을 싣고, 다른 쪽을 읽을 때 그대로 받으면 그 뒤에 맡긴 글을 목록에
  남긴다. 보내지 않으면 지금처럼 빠진다. 검색과 상태별 수는 그대로다. 화면은 관리자 사이트에서 따로 배포한다. 계획은
  `docs/plans/2026-12-24-post-management-paging.md`. (`PostRepository.findAdminRows`, `PostAdminService.getPosts`,
  [PR #346](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/346))

  </details>

- `post` 막힌 피드가 오류로 남지 않고 글 0건으로 지나가던 문제 수정
  <details><summary>배경·구현</summary>

  링크 미리보기를 위해 `safeConnect`가 오류 상태(403·503 등)에도 예외를 던지지 않게 바뀐 뒤로(2026-09-07, 35c46631), 피드 사이트가 막아도 봇은 빈 피드로 읽었다. 그러면
  `feed_sources.last_error`가 비어 어느 출처가 막혔는지 알 수 없었다. 피드를 읽을 때 상태가 400 이상이면 예외를 던져 출처마다 이유를 남긴다. 링크
  미리보기는 그대로다. (`FeedParser.fetch`, [PR #338](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/338))

  </details>

- `fcm` 알림을 보낼 때 Google이 답하지 않으면 최대 120초까지 멈출 수 있던 문제
  <details><summary>배경·구현</summary>

  Firebase 라이브러리의 기다리는 시간을 정하지 않아 기본값 0(무한정)이 쓰였다. Google이 답하지 않으면 Lambda 제한인 120초까지 멈출 수 있고,
  그러면 알림 다음에 하는 댓글 링크 미리보기도 채우지 못한다. 이제 연결은 3초, 답은 10초까지만 기다린다. 시간이 넘은 알림은 가지 않을 수 있고 실패
  로그가 남는다. 라이브러리가 다시 보내지 않아 알림이 두 번 가지는 않는다. 답하지 않는 서버를 띄워 재니 10.06초에 끊겼고 연결은 한 번뿐이었다.
  운영에서 실제로 멈춘 기록은 없었다(최근 30일 발송 21건). 댓글 등록은 원래 알림을 기다리지 않는다.
  (`FcmConfig.kt`, `FcmConfigTest.kt`, [PR #325](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/325))

  </details>

- `fcm` 앱을 보고 있지 않을 때 댓글 하나에 시스템 알림이 두 개 뜨던 문제를 고침
  <details><summary>배경·구현</summary>

  메시지에 제목·내용을 담은 `notification`이 있으면 Firebase SDK가 알림을 하나 띄우고, FE 서비스 워커(탭이 닫혀 있어도 도는 스크립트)도 하나를 더
  띄웠다. SDK가 띄운 쪽은 눌러도 닫히기만 했다. 제목·내용을 `data`의 `title`·`body`로 옮기고 `notification`을 빼서, 누르면 그 댓글로 가는 FE의
  알림만 남긴다. 알림 문구와 API, DB는 그대로다. 계획은 `docs/plans/2026-12-21-duplicate-system-notification.md`.
  (`FcmService.kt`, `FcmServiceTest.kt`, [PR #318](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/318))

  </details>

- `post` 미리보기가 실패한 링크를 등록하면 제목이 주소로 남던 문제
  <details><summary>배경·구현</summary>

  미리보기가 링크를 읽지 못한 결과도 성공처럼 10분 동안 캐시했다. 그 안에 등록하거나 수정하면 다시 읽지 않아, 사이트가 잠깐 느렸을 뿐인데도
  제목이 주소로 남고 AI 요약도 생기지 않았다. 이제 읽지 못한 결과(오류, 또는 2xx가 아닌 응답에서 제목도 못 얻음)는 캐시하지 않아 등록·수정할 때
  한 번 더 읽는다. 사이트가 계속 응답하지 않으면 그만큼 저장이 늦어진다. 봇은 글을 저장하는 트랜잭션 안에서 다시 읽게 되지 않도록, 먼저
  읽은 결과를 캐시 대신 직접 넘긴다. 이미 제목이 주소로 저장된 글은 바뀌지 않는다. 계획은
  `docs/plans/2026-12-17-preview-retry-search-limit.md`.
  (`UrlMetadataExtractor.kt`, `LinkPreviewService.kt`, `PostService.createPost`, `FeedItemProcessor.kt`, `FeedCrawlService.kt`, `FeedCrawlRunner.kt`,
  [PR #273](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/273))

  </details>

- `post` 단어가 많은 검색어가 몇 초씩 걸리거나 서버 오류가 나던 문제
  <details><summary>배경·구현</summary>

  검색어의 단어마다 조건과 점수 식이 늘어, 로컬 글 480개에서 20단어는 0.83초, 100단어는 3.95초가 걸렸고 1,000단어는 `StackOverflowError`로
  500이 났다. 이제 앞 10단어만 글자로 찾고(같은 조건에서 약 0.4초), 넘는 단어는 거절하지 않고 의미 검색에만 쓴다. 10은 이 측정으로 정한
  값이다. 긴 제목을 그대로 붙여 넣어도 그 글이 먼저 나온다. 북마크함 검색도 같은 코드를 쓴다. 계획은 위와 같다. 처음에는 같은 단어도 한 자리씩 차지해 "AI 개발 AI 도구 …"처럼 되풀이하면 뒤 단어가 잘리고 되풀이한 단어의 점수가 여러 번 더해졌다(2026-12-19 채점 때 발견). 이제 같은 단어(대소문자 무시)는 한 번만 세고 10단어를 센다(`docs/plans/2026-12-19-search-token-dedupe.md`).
  (`PostSearchQuery.tokenize`,
  [PR #273](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/273), [PR #274](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/274))

  </details>

- `post` 검색에서 `%`와 `_`가 모든 글을 찾던 문제
  <details><summary>배경·구현</summary>

  DB의 LIKE가 두 글자를 "아무 글자"로 읽어, `%`를 검색하면 모든 글이 나왔다. 이제 그 글자가 든 글만 찾는다. `@닉네임` 검색도 같다. 댓글 이미지
  참조 확인이 쓰던 이스케이프를 `global/common/LikePattern.kt`로 옮겨 세 곳이 함께 쓴다. 계획은 위와 같다.
  (`LikePattern.kt`, `PostSearchQuery.kt`, `MemberService.kt`, `MemberRepository.kt`, `CommentService.kt`,
  [PR #273](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/273))

  </details>

- `comment` 지운 댓글이 되살아나거나 지운 댓글에 답글이 달리던 문제
  <details><summary>배경·구현</summary>

  한 기기에서 댓글을 지우는 순간 다른 기기에서 수정을 저장하면 지운 댓글이 다시 보였다. 수정이 지우기 전에 읽어 둔 값으로 행을 덮었기
  때문이다. 또 화면을 열어 둔 사이 지워진 댓글에 답글을 쓰면 그대로 등록됐고, 답글을 다는 순간 부모가 지워지면 답글이 일반 댓글로
  올라오거나 서버 오류가 났다. 이제 수정과 삭제는 그 댓글을, 답글은 부모 댓글을 잠그고 최신 값을 읽는다. 지운 댓글에 다는 답글은 404
  `COMMENT_NOT_FOUND`로 거절하고, 화면은 이미 "답글을 달 댓글이 삭제됐어요."로 안내한다. 이미 등록된 답글을 응답만 못 받아 다시 보낸
  요청에는 처음 답글을 돌려준다. 글 삭제와 서로 기다리지 않도록 답글은 글을 먼저 붙잡고 부모를 잠근다. 계획은
  `docs/plans/2026-12-16-password-attempt-limits.md` Phase 3.
  (`CommentService.kt`, `CommentRepository.kt`, `PostLookupService.holdAgainstDeletion`, `PostRepository.kt`, `CommentController.kt`)

  </details>

### Removed

- `post` 새 목록으로 바뀌어 쓰지 않는 관리자 AI 상태 조회 API 삭제
  <details><summary>배경·구현</summary>

  관리자 사이트가 `GET /admin/post`를 쓰는 새 화면으로 바뀌어([link-sphere-admin #7](https://github.com/BAECHAN/link-sphere-admin/pull/7)) 옛
  화면만 쓰던 `GET /admin/post/ai-status`와 권한 `ADMIN_AI_ANALYSIS_VIEW`를 지운다. 배포 전부터 열어 둔 옛 관리자 탭은 목록을 못 불러오고
  새로고침하면 된다. 다시 맡기는 `POST /admin/post/ai-analysis`와 회원이 쓰는 API는 그대로다. 옛 API를 더한 것은 #337이다.
  (`PostAIAdminController.kt`, `PostAIAdminService.kt`, `PostRepository.kt`, `Permission.kt`,
  [PR #345](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/345))

  </details>

### Security

- `infra` 서버가 DB에 접속하는 계정을 내용만 읽고 쓰는 계정으로 바꿈
  <details><summary>배경·구현</summary>

  서버가 표의 주인 `postgres`로 접속해, 서버가 뚫리면 표를 지우거나 계정을 만드는 것까지 됐다. 이제 [PR #389](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/389)에서
  권한을 만든 `link_sphere_app`으로 접속한다. DB 구조 변경은 지금처럼 승인받은 배포만 `postgres`로 한다. 비밀번호는 Parameter Store의 새 이름에서
  읽는다. 이전 버전이 읽던 값은 전환을 확인한 뒤 2027-01-03에 지웠다. 화면과 API는 그대로다. 계획은 `docs/plans/2027-01-02-app-db-role.md`.
  (`LambdaParameters.kt`, `LambdaParametersTest.kt`, `scripts/serving-path-experiment/run.sh`, `docs/SECRETS-AND-CONFIG.md` §5,
  [PR #392](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/392))

  </details>

- `member` 탈퇴 회원의 영구 삭제가 실패하면 운영자에게 메일이 감
  <details><summary>배경·구현</summary>

  4일마다 도는 `account-purge` 잡은 회원마다 오류를 잡아 두고 나머지를 계속 처리하느라 늘 성공으로 끝났다. 실패는 로그에만 남아, 같은 회원이 계속
  실패하면 개인정보가 남아 있어도 알 수 없었다. 이제 나머지를 다 처리한 뒤 실패가 있었으면 예외로 끝난다. 이미 있는 `link-sphere-api-errors` 알람이
  메일을 보내고 Lambda가 두 번 더 시도한다. 새 알람과 AWS 설정은 없다. 로그를 확인한 2026-10-29부터는 운영에서 실패한 적이 없다. 메일을 받으면 볼 것은
  `docs/TRAFFIC-MANAGEMENT.md` 8-2, 계획은 `docs/plans/2026-12-31-account-purge-failure-alarm.md`. (`AccountPurgeJobHandler.kt`,
  [PR #377](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/377))

  </details>

- `config` 서버 상태를 보는 주소는 헬스 체크만 로그인 없이 열림
  <details><summary>배경·구현</summary>

  Actuator는 헬스 체크만 쓰는데, 쓰지 않는 안내 목록(`/actuator`)이 기본값으로 켜져 응답에 서버 쪽 주소가 실렸고 접근 규칙은 `/actuator/**` 전체를
  열어 두었다. 안내 목록을 끄고 접근 규칙을 `/actuator/health`로 좁혔다. 나중에 다른 기능을 켜도 로그인 없이 열리지 않는다. 헬스 체크의 주소와 응답,
  업타임 검사와 워밍 핑은 그대로다. 계획은 `docs/plans/2026-12-31-actuator-health-only.md`. (`application.yml`, `SecurityConfig.kt`,
  `ActuatorExposureTest.kt`(신규), `scripts/serving-path-experiment/requests.json`, `docs/BE-ARCHITECTURE.md` §5,
  [PR #376](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/376))

  </details>

- `notification` 볼 수 없게 된 글의 알림을 요약과 푸시에서도 뺌
  <details><summary>배경·구현</summary>

  댓글을 단 글이 나중에 비공개로 바뀌거나 숨겨지면 그 글의 알림은 알림 목록과 종의 숫자에서 빠진다. 알림 요약의 안 읽은 목록(`unread`)과 답글 푸시는
  받는 사람이 그 글을 볼 수 있는지 보지 않아, 글쓴이가 답글을 달면 눌러도 열리지 않는 푸시가 갔다. 둘 다 볼 수 있는 글일 때만 내보낸다. 저장한 알림은
  남아 글을 다시 공개하면 알림함에 나타나고, 그때 푸시를 뒤늦게 보내지는 않는다. 볼 수 있는 글의 알림과 응답 형태는 그대로다. 계획은
  `docs/plans/2026-12-31-hidden-post-notifications.md`. (`NotificationService.getSummary`, `CommentPostProcessService.kt`,
  `NotificationController.kt`의 API 설명, `NotificationIntegrationTest.kt`, `HiddenPostVisibilityIntegrationTest.kt`, `CommentPostProcessServiceTest.kt`,
  `docs/BE-ARCHITECTURE.md` §7-10, [PR #374](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/374))

  </details>

- `post` 남의 비공개 글은 수정과 삭제에서도 없는 글로 답함
  <details><summary>배경·구현</summary>

  남의 비공개 글은 없는 글처럼 답해 글이 있다는 사실도 숨기는 것이 규칙인데, 수정, 공개 범위 변경, 삭제는 글쓴이인지를 먼저 봐서 403으로 답했다.
  볼 수 있는 글인지를 먼저 보게 순서를 바꿔, 조회와 같은 404 `POST_NOT_FOUND`로 답한다. 운영자가 숨긴 남의 글도 조회와 같은 404 `POST_HIDDEN`이
  된다. 남의 공개 글은 지금처럼 403이고 내 글은 그대로다. 404로 답한 시도는 `[Denied]` 로그에 남지 않는다. 계획은
  `docs/plans/2026-12-31-private-post-not-found.md`. (`PostService.kt`, `PostWriteProcessor.requireOwnedBy`, `PostController.kt`의 API 설명,
  `PostServiceTest.kt`, `HiddenPostVisibilityIntegrationTest.kt`, `docs/BE-ARCHITECTURE.md` §7-10,
  [PR #373](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/373))

  </details>

- `post` 대표 그림의 사본을 만들 때 그림을 푸는 양에 상한을 둠
  <details><summary>배경·구현</summary>

  글의 대표 그림으로 피드용 사본을 만들 때 파일 크기, 픽셀 수, 받는 시간에는 한도가 있었지만 그림을 푸는 시간은 파일 구성에 따라 늘 수 있었다.
  JPEG·PNG·GIF만 받고, 글자 정보(메타데이터)는 건너뛰고, 점점 또렷해지는 JPEG는 앞 20겹까지만 푼다. 표준 도구는 10겹 안팎으로 만들어 보통 그림의
  사본은 그대로다. TIFF와 BMP는 이제 사본 없이 원본 주소를 그린다. API 응답과 다른 한도는 그대로이고 이미 만든 사본은 다시 만들지 않는다. 계획은
  `docs/plans/2026-12-31-og-image-decode-limit.md`. (`OGThumbnailResizer.kt`, `OGThumbnailResizerTest.kt`, `docs/OG-THUMBNAIL.md`,
  [PR #371](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/371))

  </details>

- `linkpreview` 링크를 읽은 뒤 주소를 한 번 더 검사해 내부 주소였으면 버림
  <details><summary>배경·구현</summary>

  서버가 남의 사이트를 대신 읽기 전에 이름을 IP로 바꿔 내부 주소인지 검사하는데, 접속할 때 이름을 다시 IP로 바꿔 그사이 DNS가 바뀌면 다른 곳에
  접속할 수 있었다. 응답을 받은 직후 같은 검사를 한 번 더 하고, 내부 주소였으면 읽은 내용을 버리고 지금처럼 `URL_NOT_ALLOWED`로 실패한다. 링크
  미리보기, 피드 읽기와 찾기, 그림 사본이 모두 이 코드를 지난다. API 응답과 시간 한도는 그대로다. 요청이 나가는 것 자체는 막지 않으며, 남은 것은
  `docs/BE-ARCHITECTURE.md` "남은 것"에 있다. 계획은 `docs/plans/2026-12-31-preview-address-recheck.md`.
  (`UrlMetadataExtractor.followValidatedRedirects`, `SafeConnectTest.kt`, `docs/OG-THUMBNAIL.md`,
  [PR #370](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/370))

  </details>

- `upload` 이미지를 올릴 주소 하나로 한 번만 올릴 수 있음
  <details><summary>배경·구현</summary>

  업로드 한도(회원당 1분 10장, 한 시간 30장)는 주소를 줄 때 세는데, 주소는 10분 동안 여러 번 쓸 수 있어 한도와 실제로 올린 횟수가 달라질 수
  있었다. 주소의 서명에 "같은 이름이 없을 때만 저장"(`If-None-Match: *`)을 넣어, 두 번째부터는 S3가 412로 거절한다. 거절되면 검사 함수도 돌지
  않는다. 올리는 쪽은 이 헤더를 함께 보내야 하고 빠뜨리면 403이다. API 응답, 한도, 주소의 10분 만료는 그대로다. 계획은
  `docs/plans/2026-12-29-single-use-upload-url.md`. (`S3ImageStorage.createUploadUrl`, `ImageUploadController.kt`, `ImageUploadIntegrationTest.kt`,
  `docs/DEPLOY.md` 15장, [PR #368](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/368))

  </details>

- `comment` 글 하나의 댓글, 회원당 폴더 수, 북마크함 검색에 한도를 둠
  <details><summary>배경·구현</summary>

  한 사람이 끝없이 쓸 수 있는 곳이 셋 남아 있었다. 글 하나에는 답글까지 댓글 500개, 본문 합계 500,000바이트까지 달리고 넘으면 409
  `COMMENT_LIMIT_EXCEEDED`다. 합계가 찬 글에서 댓글을 더 길게 고치는 것도 막는다. 지운 댓글과 숨긴 댓글은 세지 않는다. 폴더는 회원당 200개까지이고
  넘으면 409 `BOOKMARK_FOLDER_LIMIT_EXCEEDED`다. 북마크함 검색은 회원당 10분에 60번까지 의미 검색을 하고, 넘으면 오류 없이 글자로만 찾는다. 피드
  검색의 몫과는 따로 센다. 정할 때 운영에서 가장 많은 것이 댓글 45개, 폴더 27개라 평소 쓰는 양에는 닿지 않는다. 값과 이유는
  `docs/TRAFFIC-MANAGEMENT.md` 5-4·5-5·7-1, 계획은 `docs/plans/2026-12-29-usage-limits.md`. (`CommentLimits.kt`, `CommentService.kt`,
  `CommentRepository.findUsageByPostId`, `BookmarkFolderLimits.kt`, `BookmarkFolderService.kt`, `BookmarkFolderController.kt`,
  [PR #366](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/366))

  </details>

- `auth` 관리자 API와 회원 API가 각자 자기 사이트에서 온 요청만 받음
  <details><summary>배경·구현</summary>

  허용하는 사이트 목록(CORS)이 하나라, 필요하지 않은데도 두 사이트가 서로의 API를 부를 수 있게 열려 있었다. 이제 관리자 API(`/admin/**`,
  `/auth/admin/**`)는 `app.admin.url` 하나만, 나머지는 `app.cors.allowed-origins`만 받고 다른 출처의 요청은 403이다. 목록에서 관리자 사이트를 뺐다.
  관리자 권한 검사와 API 응답은 그대로다. 로컬에서 관리자 화면을 쓰려면 전처럼 `APP_ADMIN_URL`을 넣는다. `ADMIN_` 권한을 요구하는 API를
  `/admin` 밖에 만들면 `ControllerSignatureRulesTest`가 실패한다. 계획은 `docs/plans/2026-12-29-admin-cors-csp.md`. (`SecurityConfig.kt`, `application.yml`,
  `CorsOriginTest.kt`, [PR #365](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/365))

  </details>

- `infra` 배포 파일(JAR)과 배포 워크플로에서 Firebase 서비스 계정 키를 뺌
  <details><summary>배경·구현</summary>

  배포할 때마다 GitHub Secret에서 키를 꺼내 JAR에 담았다. JAR을 받을 수 있으면 키도 얻는 구조였다. 운영이 키 없이 인증하게 돼(#304) 키를 쓰는
  단계를 `deploy.yml`에서 지웠다. 로컬에 키 파일이 있어도 `shadowJar`가 담지 않고, 담기면 `verifyShadowJar`가 빌드를 실패시킨다. 키 파일은
  로컬 개발의 알림에만 쓴다. 이 배포부터는 운영 환경변수에서 연결 대상을 지우는 것만으로 키 방식으로 돌아갈 수 없다(`docs/DEPLOY.md` 4-2 "되돌릴 때").
  (`deploy.yml`, `build.gradle.kts`, [PR #311](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/311))

  </details>

- `infra` 운영 비밀값 4개를 Lambda 환경변수 대신 Parameter Store에서 읽음
  <details><summary>배경·구현</summary>

  DB 비밀번호와 Gemini·YouTube·Supabase 키는 Lambda 환경변수에 있어, 함수 설정을 조회할 수 있으면 값이 함께 보였다. 이제 AWS Parameter
  Store에 암호화해 두고 Lambda가 시작할 때 한 번 읽는다. 읽기 권한은 앱 실행 역할에만 주었고(계정 관리자는 콘솔에서 읽고 쓴다) 로컬
  조회용 키로는 거부된다. 값이 하나라도 없거나 읽지 못하면 다른 값으로 대신하지 않고 시작을 실패시킨다. 그러면 배포가 승격 전 단계에서
  멈춰 운영은 이전 버전을 유지한다(배포 워크플로의 단계 순서 기준이고 운영에서 일으켜 보지는 않았다). 화면과 API는 그대로다.

  AWS 문서가 비밀에 권하는 자리는 Secrets Manager다. 비밀 하나에 월 $0.40이 들어, 추가 요금이 없는 Parameter Store를 골랐다. 대신 자동 교체와
  리전 간 복제는 없다(비교 표와 출처는 `docs/DEPLOY.md` 4장 4-1).

  값은 SnapStart 스냅샷에 담기므로 바꾸려면 Parameter Store를 고친 뒤 새로 배포한다(`docs/DEPLOY.md` 4장 4-1 "값을 바꿀 때"). 환경변수에는
  옮기는 동안 같은 값이 남아 있고 뒤 단계에서 없앤다. SDK 라이브러리(`ssm`)를 더해 압축 푼 JAR이 250,446,980바이트가 됐다. Lambda 한도까지
  약 11.2MB 남는다. PR 검사 `serving-path`의 Lambda 대상은 비밀 환경변수 없이 가짜 Parameter Store에서 읽어 뜬다. 계획은
  `docs/plans/2026-12-19-secrets-config-placement.md`.
  (`LambdaParameters.kt`(신규), `LambdaHandler.kt`, `build.gradle.kts`, `scripts/serving-path-experiment/run.sh`,
  `scripts/serving-path-experiment/FakeParameterStore.java`(신규),
  [PR #291](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/291))

  </details>

- `infra` 취약점 권고에 걸린 라이브러리를 고친 버전으로 올리고 알림을 받음
  <details><summary>배경·구현</summary>

  운영 JAR에 들어가는 라이브러리 181개를 취약점 DB(OSV)와 대조하니 15개에 권고 39건이 있었다. Spring Boot 3.5.x의 무료 지원이
  2026-06-30에 끝나 Boot를 올려서는 고쳐지지 않으므로, Boot가 정한 버전을 속성으로 덮어썼다(tomcat, jackson, netty, postgresql,
  httpclient5, httpcore5, commons-lang3, log4j2. guava는 직접 지정). 권고는 3건 남았고 Spring Boot 4로 옮겨야 고칠 수 있다. 화면과 API는
  그대로다. GitHub가 이 저장소의 Java 라이브러리를 0개로 알아 알림이 올 수 없던 것도 고쳐, main의 빌드 설정이 바뀔 때마다 목록을
  보낸다. 알림이 왔을 때 할 일은 `docs/DEPLOY.md` "취약점 알림이 오면", 계획은 `docs/plans/2026-12-20-security-hardening.md`.
  (`build.gradle.kts`, `dependency-submission.yml`(신규),
  [PR #287](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/287))

  </details>

- `comment` 댓글 쓰기를 회원당 1분 5개, 1시간 60개로 제한함
  <details><summary>배경·구현</summary>

  댓글에는 횟수 한도가 없었다. 링크가 든 댓글 하나가 뒷일로 크롤링을 돌려 Lambda 동시 실행 자리 10개 중 하나를 쓰고 상대에게 푸시도 가서, 한
  사람이 몰아 쓰면 다른 요청이 밀릴 수 있었다. 이제 댓글, 답글, 외부 링크를 다시 읽는 수정을 합쳐 세고, 넘으면 429 `RATE_LIMIT_EXCEEDED`와
  남은 시간(`Retry-After`)으로 답한다. 링크를 이미 읽어 둔 댓글의 본문만
  고치는 수정과, 등록된 댓글을 같은 키로 다시 보낸 요청은 세지 않는다. 값은 지금까지 가장 몰린 때(1분 4개,
  1시간 15개)보다 높게 잡았다. 근거는 `docs/TRAFFIC-MANAGEMENT.md` 5-5·7-1, 계획은 `docs/plans/2026-12-20-security-hardening.md`.
  (`CommentService.kt`, `CommentController.kt`, `CommentRateLimitIntegrationTest.kt`(신규),
  [PR #289](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/289))

  </details>

- `auth` 비밀번호를 새로 정하는 순간 겹친 로그인이 끊기지 않고 남던 문제
  <details><summary>배경·구현</summary>

  비밀번호를 재설정하거나 바꾸면 모든 기기가 로그아웃돼야 하는데, 같은 순간에 처리된 요청이 만든 로그인은 빠져나가 최대 7일 남았다. 옛 비밀번호로
  하던 로그인, 다른 기기의 로그인 갱신이 그랬다. 옛 비밀번호로 하던 비밀번호 변경은 재설정한 비밀번호를 덮을 수도 있었다. 이제 같은
  회원의 로그인, 갱신, 로그아웃, 비밀번호 변경·재설정, 탈퇴 신청은 회원 행을 잠그고 한 번에 하나씩 처리한다. 비밀번호를 확인하는 사이 그
  비밀번호가 바뀌었으면 틀린 비밀번호로 답한다. 탈퇴 신청과 다른 기기의 로그인이 겹쳐 로그인이 남던 것도 함께 막았다. 응답 형태와 DB 구조는
  그대로다. 규칙은 `docs/BE-ARCHITECTURE.md` §7-2, 계획은 `docs/plans/2026-12-17-session-revocation-race.md`.
  (`MemberRepository.kt`, `MemberService.kt`, `MemberSessionService.kt`, `AuthService.kt`, `AccountDeletionService.kt`,
  [PR #272](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/272))

  </details>

- `auth` 비밀번호를 이어서 5번 틀리면 잠그고 메일로만 풀리게 함
  <details><summary>배경·구현</summary>

  로그인은 15분에 5번까지만 막아 기다리면 다시 시도할 수 있었고, 로그인한 기기에서는 현재 비밀번호를 끝없이 찍어 볼 수 있었다. 개인정보의
  안전성 확보조치 기준 안내서는 다시 들여보낼 때 정당한 사람인지 확인하라고 한다. 이제 로그인, 그리고 비밀번호 변경과 탈퇴를 합친 것을
  따로 세어 이어서 5번 틀리면 잠근다. 시간이 지나도 풀리지 않고 비밀번호 찾기 메일로 새로 정하면 바로 풀린다. 맞히면 앞서 틀린 횟수를
  지우고, 동시에 보낸 요청도 5번을 넘겨 대조하지 못한다. 틀린 응답(401 `INVALID_CREDENTIALS`)에는 몇 번째인지 `failedAttempts`와
  `maxAttempts`를 싣고, 5번째부터는 429 `PASSWORD_LOCKED`다. 가입하지 않은 이메일도 똑같이 세고 똑같이 답하며, 그 이메일로 가입하면 횟수를 지운다. 데모 계정은 잠그지 않는다.
  횟수는 새 표 `password_attempts`에 두고, 30일 지난 기록은 정리 잡이 지우되 회원의 잠금은 남긴다. 처음에는 OWASP·NIST에 맞춰 15분 5번과
  하루 100번으로 배포했다가([PR #267](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/267)) 국내 기준으로 바꿨다. 근거와 기각한 안은
  `docs/TRAFFIC-MANAGEMENT.md` 7-1-1, 계획은 `docs/plans/2026-12-17-password-lockout-domestic.md`.
  (`PasswordAttemptLimiter.kt`, `PasswordAttemptRepository.kt`(신규), `TablePasswordAttempt.kt`(신규), `PasswordLockedException.kt`(신규),
  `V4__create_password_attempts.sql`(신규), `AuthService.kt`, `AccountDeletionService.kt`,
  `AccountPurgeJobHandler.kt`, `ErrorResponse.kt`, `GlobalExceptionHandler.kt`, `db-backup.yml`,
  [PR #270](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/270))

  </details>

- `auth` 새로 정하는 비밀번호가 추측하기 쉬우면 거절함
  <details><summary>배경·구현</summary>

  `password1!`처럼 글자 조합만 맞춘 비밀번호로 가입할 수 있었다. 5번 틀리면 잠그더라도 이런 비밀번호는 그 안에 맞힐 수 있다. 이제 가입·
  비밀번호 변경·재설정에서 같은 글자 반복, 이어지는 숫자나 키보드 줄, 이메일 앞부분, 흔한 단어에 숫자·특수문자만 붙인 비밀번호를 400 `WEAK_PASSWORD`로
  거절한다. 거절된 시도는 가입 횟수와 현재 비밀번호 실패 횟수를 깎지 않고, 재설정은 같은 메일 링크로 다시 할 수 있다. 이미 쓰는 비밀번호는
  쉬워도 그대로 로그인된다. 국내 안내서가 피하라고 든 것을 따랐고 글자 수 경계와 단어 목록은 직접 정했다. 화면(FE
  [#760](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/760))도 같은 규칙으로 입력 중에 알린다(이메일을 모르는 재설정 화면은 이메일 기준만 거절 뒤에). 근거는 `docs/TRAFFIC-MANAGEMENT.md`
  7-1-2, 계획은 `docs/plans/2026-12-17-password-lockout-domestic.md` Phase 3.
  (`PasswordStrengthPolicy.kt`(신규), `WeakPasswordException.kt`(신규), `AuthService.kt`, `PasswordResetService.kt`,
  `GlobalExceptionHandler.kt`, `AuthController.kt`,
  [PR #271](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/271))

  </details>

- `post` 링크를 다시 읽는 글 수정을 회원당 1시간 20번으로 제한함
  <details><summary>배경·구현</summary>

  링크를 바꾸거나 제목을 비운 수정은 크롤링과 AI 분석을 다시 돌려 등록만큼 비싼데, 등록과 달리 한도가 없었다. 넘으면 429
  `RATE_LIMIT_EXCEEDED`다. 제목·관심 분야·공개 여부만 고치는 수정은 세지 않고, 등록 한도와도 따로 센다.
  (`PostService.kt`, `PostController.kt`)

  </details>

### Migration

- 배포 순서: infra(비공개 저장소, `SPRING_DATASOURCE_USERNAME`을 `link_sphere_app`으로) → 바로 BE([PR #392](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/392)).
  사용자 이름과 비밀번호가 짝이라 둘 사이에 나간 BE 배포는 DB에 붙지 못해 공개되지 않고, 운영은 이전 버전을 유지한다. 되돌릴 때는 `prod`를 직전 버전으로
  옮긴 뒤 둘을 함께 되돌린다. 로컬 서버는 비밀 설정 파일의 DB 사용자 이름과 비밀번호 두 줄을 바꾼다. DB 변경 없음, FE 의존 없음.
- DB: `db/migration/V42__grant_app_role.sql`. **병합하기 전에** Supabase SQL Editor에서 계정 `link_sphere_app`을 만든다(`docs/DEPLOY.md` 16-3). 없으면 이
  파일이 실패하고 배포가 멈춘다. 병합하면 배포가 승인을 기다린다. 권한만 주고 표와 행은 그대로이며, 로컬에서 표를 잠그지 않는 것을 확인했다.
  앱은 아직 이 계정을 쓰지 않아 옛 코드도 그대로 동작한다. FE 의존 없음.
- FE 먼저, DB: `db/migration/V41__set_bot_images.sql`. 사진 파일이 있는 FE([PR #908](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/908))가 배포된 뒤에
  병합한다. 병합하면 배포가 승인을 기다린다. 봇 회원 세 명의 사진 주소만 바꾸고 표 구조와 코드는 그대로다. 링크봇의 예전 사진은 아무도
  가리키지 않게 돼 `orphan-image-gc` 잡이 저장소에서 지운다. FE를 되돌려 파일이 없어지면 봇 사진이 닉네임 첫 글자로 보인다.
- DB: `db/migration/V40__sync_old_video_titles.sql`. 병합하면 배포가 승인을 기다린다. 공개 글 7건의 제목을 마지막으로 받은 유튜브 제목으로 바꾼다.
  표 구조와 코드는 그대로라 FE 의존이 없고 옛 코드도 그대로 동작한다. 바꾸기 전 제목은 백업에만 남는다.
- 배포 순서: infra(업로드 버킷 CORS가 `if-none-match`를 받음) → FE([PR #907](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/907)) → BE([PR #368](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/368)).
  BE를 먼저 병합하면 이미지 올리기가 모두 403으로 실패한다. FE #907 전의 화면을 열어 둔 탭은 새로고침해야 이미지가 올라간다. 되돌릴 때는 BE 먼저. DB 변경 없음.
- DB: `db/migration/V37__extend_notifications.sql`, `V38__add_appeal_to_content_hides.sql`, `V39__allow_appeal_actions.sql`. 병합하면 배포가 승인을
  기다린다. `notifications`에 열 두 개를 더하고 글과 댓글의 id를 비울 수 있게 하고, `content_hides`에 이의와 답을 적을 열 네 개를 더하고,
  `admin_actions`가 받는 값을 넓힌다. 표를 하나씩 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 실패한 파일은 통째로 취소되고 앞 파일은 남으니 다시
  실행하면 이어서 돈다. 옛 코드가 넣는 알림은 새 열이 비어 있어 그대로 저장된다. 운영자가 처리한 알림이 하나라도 생긴 뒤에는 이 코드보다 앞으로
  되돌리지 않는다. 새 종류를 못 읽어 그 회원의 알림함이 오류로 열리지 않는다. 회원 사이트도 새 알림을 보이는 버전보다 앞으로 되돌리지 않는다.
- DB: `db/migration/V34__create_content_reports.sql`, `V35__allow_report_actions.sql`, `V36__allow_report_view_access.sql`. 병합하면 배포가 승인을
  기다린다. 신고를 저장할 표 하나를 만들고, `admin_actions`와 `admin_access_logs`가 받는 값을 넓힌다. 외래 키를 붙이는 동안 `members`를, 제약을 바꾸는
  동안 관리자 표 둘을 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 실패한 파일은 통째로 취소되고 앞 파일은 남으니 다시 실행하면 이어서 돈다.
  옛 코드는 새 표와 새 값을 쓰지 않아 그대로 동작하고, 코드만 되돌려도 된다. 되돌려 둔 동안에는 보관 기간이 지난 신고가 지워지지 않는다.
- DB: `db/migration/V30__add_post_hidden_columns.sql`, `V31__add_comment_hidden_columns.sql`, `V32__create_content_hides.sql`,
  `V33__allow_content_hide_actions.sql`. 병합하면 배포가 승인을 기다린다. `posts`와 `comments`에 숨긴 이유와 쓴 사람에게도 가릴지를 적는 열을 두 개씩
  더하고, 숨긴 기록을 남길 표 하나를 만들고, `admin_actions`가 받는 값을 넓힌다. 표를 하나씩 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다.
  실패한 파일은 통째로 취소되고 앞 파일은 남으니 다시 실행하면 이어서 돈다. `V30`은 끝에 `posts`의 통계를 다시 낸다. 새 열에 통계가 없으면
  피드 첫 쪽이 색인을 쓰지 않는다. 옛 코드는 새 열을 쓰지 않아 그대로 동작한다. 글이나 댓글을 하나라도 숨긴 뒤에는 이 코드보다 앞으로 되돌리지 않는다.
  숨긴 것이 다시 보인다.
- DB: `db/migration/V26__create_admin_passkeys.sql`, `V27__create_admin_recovery_codes.sql`, `V28__create_admin_allowed_networks.sql`,
  `V29__allow_passkey_access_logs.sql`. 병합하면 배포가 승인을 기다린다. 새 표 세 개를 만들고, 허용 주소에는 지금까지 관리자 로그인에 성공한 주소를
  넣고, `admin_access_logs`의 제약을 새 값까지 넓힌다. `members`와 `admin_access_logs`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새
  표를 쓰지 않아 그대로 동작한다.
- BE 먼저: 관리자 사이트의 새 로그인 화면은 이 버전이 배포된 뒤에 나간다. 그 사이 몇 분은 관리자 사이트에 새로 로그인할 수 없고, 이미 로그인한 화면은
  계속 쓸 수 있다. 되돌릴 때는 관리자 사이트와 함께 되돌린다. 사용자 사이트(FE)는 의존하지 않는다.
- DB: `db/migration/V21__add_post_video_title.sql`. 병합하면 배포가 승인을 기다린다. `posts`에 비워 둘 수 있는 열 두 개를 더하고, 미리보기 기록이
  남아 있는 유튜브 글에 받은 제목을 채운다. `posts`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새 열을 쓰지 않아 그대로
  동작하고, 코드만 되돌려도 된다.
- DB: `db/migration/V20__add_feed_source_last_error_at.sql`. 병합하면 배포가 승인을 기다린다. `feed_sources`에 비워 둘 수 있는 열 하나를 더한다. 표를
  잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새 열을 쓰지 않아 그대로 동작하고, 코드만 되돌려도 된다.
- DB: `db/migration/V19__allow_feed_admin_actions.sql`. 병합하면 배포가 승인을 기다린다. `admin_actions`의 제약 두 개를 새 값까지 넓히고
  `feed_items`에 색인 하나를 더한다. 두 표를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새 값을 쓰지 않아 그대로 동작하고, 코드만
  되돌려도 된다. 관리자 사이트의 봇 관리 화면은 이 버전이 배포된 뒤에만 나간다.
- DB: `db/migration/V18__create_post_ai_analysis_logs.sql`. 병합하면 배포가 승인을 기다린다. 새 표 `post_ai_analysis_logs` 하나만 만든다. 외래
  키를 붙이는 동안 `posts`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새 표를 쓰지 않아 그대로 동작하고, 코드만 되돌려도 된다.
  관리자 사이트의 기록 화면은 이 버전이 배포된 뒤에만 나간다.
- DB: `db/migration/V17__add_post_ai_retry_result.sql`. 병합하면 배포가 승인을 기다린다. `posts`에 열 세 개와 제약 하나를 더하고, 관리자가 다시 맡긴
  적이 있는 글(2026-12-23 기준 3건)에 표시를 채운다. `posts`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드는 새 열을 쓰지 않아 그대로
  동작하고, 코드만 되돌려도 된다. 관리자 사이트의 새 화면은 이 버전이 배포된 뒤에만 나간다.
- DB: `db/migration/V15__add_site_to_member_sessions.sql`, `V16__create_admin_access_logs.sql`. 병합하면 배포가 승인을 기다린다. `member_sessions`에
  기본값이 `MEMBER`인 열 하나를 더하고 새 표 하나를 만든다. `member_sessions`와 `members`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드가
  넣는 행은 기본값을 받아 그대로 동작하고, 코드만 되돌려도 된다. 관리자 앱의 새 로그인 화면은 이 버전이 배포된 뒤에만 나간다.
- DB: `db/migration/V14__comment_post_memos_user.sql`. 병합하면 배포가 승인을 기다린다. `post_memos.user_id` 열의 설명 글만 바꾼다. 데이터와 구조는
  그대로라 옛 코드에 영향이 없고 되돌릴 것도 없다. 화면(FE)은 이 버전이 배포된 뒤에만 나간다. 거꾸로면 메모 저장이 404로 실패한다.
- DB: `db/migration/V12__create_feed_bots.sql`, `V13__assign_feed_sources_to_bots.sql`. 병합하면 배포가 승인을 기다린다. 봇 회원 2명과 새 표 `feed_bots`를
  만들고, `feed_sources`에 `bot_id`를 더해 기존 출처를 `링크봇`에 이은 뒤 새 출처 19곳을 넣는다. `members`와 `feed_sources`를 잠깐 잠그고, 5초
  안에 못 잠그면 실패로 끝난다. 닉네임 `프론트봇`이나 `일상봇`을 쓰는 회원이 이미 있으면 V12가 실패한다. SQL을 실행하고 새 코드가 나가기 전에
  피드 수집(4일마다 07:00 KST)이 돌면 옛 코드가 새 출처의 글을 `링크봇` 이름으로 올리므로 그 시각 앞뒤에는 병합하지 않는다. 코드만 되돌릴 때도
  같으니 새 출처를 먼저 끈다(`feed_sources.enabled = false`).
- DB: `db/migration/V8__create_post_memos.sql`. 병합하면 배포가 승인을 기다린다. 새 표 `post_memos` 하나만 만든다. 외래 키를 붙이는 동안 `members`와
  `posts`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 지금 도는 코드는 이 표를 쓰지 않아 영향이 없다. 코드만 되돌려도 되고, 그때 표는
  쓰이지 않고 남는다. 화면(FE)은 이 버전이 배포된 뒤에만 나간다. 거꾸로면 적은 메모가 저장되지 않고 사라진다. 되돌릴 때는 FE를 먼저 되돌린다.
- DB: `db/migration/V9__allow_admin_role.sql`, `V10__add_post_ai_requested_at.sql`, `V11__create_admin_actions.sql`. 병합하면 배포가 승인을
  기다린다. `members`의 역할 제약에 `ADMIN`을 더하고, `posts`에 빈 열 하나를 더하고, 새 표 하나를 만든다. 세 파일이 `members`나 `posts`를 잠깐
  잠그고, 5초 안에 못 잠그면 실패로 끝난다. 옛 코드도 새 구조에서 그대로 동작하고, 코드만 되돌려도 된다. 다만 회원에게 `ADMIN`을 준 뒤에
  되돌리려면 먼저 그 회원을 `USER`로 바꾼다. 옛 코드는 `ADMIN`을 몰라 그 회원을 읽지 못한다.
- 역할은 이 버전이 **배포된 뒤에** 운영 DB에서 SQL로 준다. 먼저 주면 그 회원의 요청이 모두 실패한다. FE 의존 없음.
- DB: `db/migration/V5__create_notifications.sql`, `V6__link_notifications_to_comments.sql`, `V7__fill_recent_notifications.sql`. 병합하면 배포가
  승인을 기다린다. 새 표 `notifications`를 만들고 최근 90일의 댓글(2026-12-21 기준 20건)을 읽은 상태로 채운다. 외래 키를 붙이는 동안
  `members`와 `comments`를 잠깐 잠그고, 5초 안에 못 잠그면 실패로 끝난다. 지금 도는 코드는 이 표를 쓰지 않아 영향이 없다. SQL을 실행하고 새
  코드가 나가기까지 몇 분 동안 달린 댓글은 알림함에 들어가지 않는다. 코드만 되돌려도 되고, 그때 표는 쓰이지 않고 남는다.
- FE 의존: 알림의 제목·내용을 `data`에서 읽는 FE [PR #825](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/825)가 먼저 배포돼 있어야 한다. 거꾸로 나가면 제목이
  "새로운 알림"이고 내용이 빈 알림이 뜬다. FE가 배포돼도 옛 서비스 워커는 열린 탭이 모두 닫혀야 바뀌므로, 알림을 받는 기기에서 탭과 홈 화면 앱을
  모두 닫았다 연 뒤에 배포한다. 되돌릴 때는 BE를 먼저 되돌린다.
- FE 의존: 푸시 알림 주소를 FID로 올리는 FE [PR #819](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/819)가 먼저 배포돼 있어야 한다(2026-12-21
  배포됨). 되돌릴 때는 BE를 먼저 되돌린다. 거꾸로 하면 FE가 다시 올리는 옛 등록 토큰을 이 버전이 거부해 알림이 가지 않는다.
- DB: `db/migration/V4__create_password_attempts.sql`. 병합하면 배포가 승인을 기다린다. 새 표 하나만 만들어 옛 코드와 다른 표에는 영향이
  없다. 실행하는 동안 잠그는 표도 없다. 코드만 되돌려도 되고, 그때 새 표는 쓰이지 않고 남는다.
- FE 의존: 몇 번째 틀렸는지와 잠금 안내를 보여 주는 FE를 먼저 배포한다. 거꾸로 나가도 로그인은 되지만, 잠긴 사람에게 "잠시 후 다시
  시도"라고 안내해 기다려도 풀리지 않는 이유를 알 수 없다.

## [0.12.0] - 2026-12-16

### Added

- `infra` DB 구조를 바꾸는 SQL을 배포할 때 승인받아 실행하고, 성공해야 코드를 배포함
  <details><summary>배경·구현</summary>

  SQL을 먼저 실행하고 코드를 배포하는 순서를 사람이 지켜야 했다. 잊으면 배포 중의 연속 호출 검증이 읽지 않는 표(북마크 폴더 등)의 API는
  운영에서 실패할 수 있었다. 배포를 `test`, `migrate`, `deploy` 세 작업으로 나눴다. `test`가 운영의 실행 기록을 읽어
  실행할 SQL을 요약에 보여 주고, 사용자가 승인하면 `migrate`가 실행한다. 실패하거나 거절하면 코드도 배포하지 않는다. SQL이 없는 배포는 지금처럼 승인 없이 끝난다. 배포는 한 번에 하나만 돈다. 운영에서 실패한
  파일은 `migration-not-applied` 라벨을 붙인 PR로 고칠 수 있다. 첫 실행으로 `members.role` 열에 설명을 단다(데이터와 동작은 그대로다).
  쓰는 법과 멈췄을 때 할 일은 `docs/DEPLOY.md` 16장, 계획은 `docs/plans/2026-12-16-schema-migrations.md`.
  (`deploy.yml`, `ci.yml`, `scripts/db/pending-migrations.sh`(신규), `scripts/db/flyway.sh`, `scripts/check-migrations.sh`,
  `V2__comment_members_role.sql`(신규))

  </details>

- `infra` DB 구조를 바꾸는 SQL에 번호를 붙이고 실행 기록을 Flyway로 남기도록 함
  <details><summary>배경·구현</summary>

  SQL 파일에 순서가 없고 운영에 실행했는지도 글로만 남아 있었다. 2026-12-16의 운영 구조를 `V1__baseline.sql`로 두고, 앞으로는 다음
  번호의 파일을 더한다. 통합 테스트도 손으로 맞추던 `schema.sql` 대신 같은 파일을 1번부터 실행해 DB를 만든다. 실행 기록은 공개 API에
  드러나지 않는 `flyway` 스키마에 두고 매일 백업에 넣는다. 병합된 파일의 수정, 겹친 번호, 옛 `sql/` 폴더의 새 파일은 CI `check`가 막는다.
  Flyway는 테스트 의존성이라 운영 JAR과 앱 동작은 그대로다. 준비와 사용법은 `docs/DEPLOY.md` 16장, 계획은
  `docs/plans/2026-12-16-schema-migrations.md`.
  (`V1__baseline.sql`(신규), `prelude.sql`(신규), `scripts/db/flyway.sh`(신규), `scripts/check-migrations.sh`(신규),
  `.github/workflows/db-admin.yml`(신규), `PostgresIntegrationTest.kt`, `DbCatalogRulesIntegrationTest.kt`, `compare-schema.sh`,
  `db-backup.yml`, `ci.yml`)

  </details>

- `infra` 운영 DB의 구조가 저장소와 같은지 매일 비교하고, 다르면 이슈를 여는 검사 추가
  <details><summary>배경·구현</summary>

  표를 바꾸는 SQL은 사람이 운영에 직접 실행하고, 테스트용 `schema.sql`은 손으로 맞춰 왔다. 그래서 실행을 빠뜨리거나 운영만 고쳐도 알 수
  없었다. 이제 저장소의 SQL로 빈 DB에 만든 구조와 운영의 구조를 같은 `pg_dump`로 떠서 비교한다. 백업과 같은 읽기 전용 계정을 쓰고,
  행 데이터는 읽지 않는다. 계정별 권한, 표의 주인, `public` 밖의 스키마는 비교하지 않는다. 사용법은 `docs/DEPLOY.md` 16-2, 계획은
  `docs/plans/2026-12-16-schema-migrations.md`.
  (`scripts/db/compare-schema.sh`(신규), `.github/workflows/schema-drift-check.yml`(신규))

  </details>

- `upload` 올렸지만 등록하지 않은 이미지를 지우는 API `DELETE /upload/image/{uploadId}` 추가
  <details><summary>배경·구현</summary>

  화면이 사진을 고르는 순간 올리도록 바꾸면, 고른 뒤 뺀 사진이 공개 주소로 남는다. 지금은 하루 지난 것을 4일마다 도는 정리 잡이
  지우므로, 화면이 바로 지울 수 있게 했다. 본인이 올렸고 검사를 통과했고 댓글 본문이나 회원 아바타가 쓰지 않는 이미지만 사본 3개와
  기록을 지운다(크기별 사본의 주소로 쓰는 것도 쓰이는 것으로 본다). 저장이 아직 진행 중인 글은 볼 수 없으므로, 화면은 저장 결과를
  모르는 이미지에는 부르지 않고 정리 잡에 맡긴다. 검사 중이거나 거절된 기록은 그대로 두고 200으로 답한다. 검사 중에 기록을 지우면
  나중에 옮긴 사본이 기록 없이 남기 때문이다. 남의 이미지는 404 `UPLOADED_IMAGE_NOT_FOUND`다. 지워도 업로드 한도의 몫은 돌아오지
  않는다. 새 API를 더하기만 해서 지금 화면은 그대로 동작한다. 계획은 FE `docs/plans/2026-12-16-image-upload-on-select.md`
  Phase 1(화면 PR에서 커밋).
  (`ImageUploadController.kt`, `ImageUploadService.kt`, `CommentService.kt`, `CommentRepository.kt`, `OrphanImageGcService.kt`)

  </details>

- `upload` 올린 파일을 내용으로 검사한 뒤 공개하는 이미지 업로드 API 추가
  <details><summary>배경·구현</summary>

  지금 업로드는 파일 이름의 확장자만 봐서, 이름만 `.png`로 바꾼 HTML도 그대로 공개된다. 새 API는 파일을 비공개 격리 버킷에 받고,
  infra 저장소의 검사 함수가 내용을 보고 webp로 새로 그린 것만 FE 버킷 `uploads/`로 옮긴다. `POST /upload/image`가 10분짜리
  업로드 주소를 주고, 브라우저가 올린 뒤 `POST /upload/image/{uploadId}/complete`를 `READY`가 될 때까지 부른다. 올린 사람과 결과는
  `uploaded_images`에 남는다. 거절은 이유마다 다른 code(`INVALID_IMAGE`·`IMAGE_TOO_LARGE`·`IMAGE_TOO_COMPLEX`·
  `IMAGE_TOO_MANY_FRAMES`)의 400이다. 한도는 회원당 1분 10장(`UPLOAD_LIMIT_PER_MINUTE`)과 한 시간 30장
  (`UPLOAD_LIMIT_PER_HOUR`)이고 둘 다 `Retry-After`를 싣는다. 한 시간 한도는 옛 API와 같은 버킷을 쓴다. 지운 이미지가 주소로 열리는
  기간을 하루로 묶으려고 CloudFront 보관만 하루(`s-maxage=86400`)로 한다. 옛 API `/upload/signed-url`은 FE가 옮겨 갈 때까지 그대로
  둔다. 계획은 FE `docs/plans/2026-12-15-image-upload-main.md` PR 3.
  (`ImageUploadController.kt`(신규), `ImageUploadService.kt`(신규), `TableUploadedImage.kt`(신규), `UploadedImageRepository.kt`(신규),
  `ImageStorage.kt`(신규), `DisabledImageStorage.kt`(신규), `S3ImageStorage.kt`(신규), `InvalidImageException.kt`(신규),
  `UploadedImageNotFoundException.kt`(신규), `RateLimitExceededException.kt`, `GlobalExceptionHandler.kt`, `LambdaHandler.kt`,
  `create_uploaded_images.sql`(신규))

  </details>

- `upload` 검사를 거친 새 이미지도 댓글과 함께 지우고, 쓰지 않는 것은 정리하고, 매일 백업함
  <details><summary>배경·구현</summary>

  새 이미지(`https://linksphere.click/uploads/<id>.webp`)는 Supabase 주소가 아니라서, 그대로면 댓글을 지워도 파일이 남고 이미지
  주소가 링크 카드로 크롤링된다. `CommentService`가 새 주소도 우리 이미지로 보고, 지우거나 고칠 때 아무도 안 쓰게 된 이미지를
  `CommentImagesRemovedEvent`로 넘긴다. `upload`의 `UploadedImageCleaner`가 커밋 뒤에 사본 3개와 `uploaded_images` 기록을 지운다.
  파일을 먼저 지워, 실패하면 남은 기록으로 4일마다 도는 `orphan-image-gc`가 다시 지운다. 이 잡은 하루 지난 기록 중 댓글·아바타가 쓰지
  않는 것(올리다 만 것, 거절된 것 포함)도 지우고, 한 번에 500개 한도는 예전 이미지와 합쳐 센다. 참조가 0건일 때 멈추는 안전장치는 두
  저장소를 따로 본다. 다른 댓글이나 아바타가 크기별 사본(`_800`)의 주소로 쓰는 이미지도 쓰이는 것으로 본다. 매일 백업은 새 이미지의 원본만
  `storage/uploads/`에 담는다. 계획은 FE `docs/plans/2026-12-15-image-upload-main.md` PR 4.
  (`UploadedImageCleaner.kt`(신규), `UploadedImageUrls.kt`(신규), `CommentService.kt`, `CommentDTO.kt`, `OrphanImageGcService.kt`,
  `MemberRepository.kt`, `MemberService.kt`, `UploadedImageRepository.kt`, `ImageUploadService.kt`, `ImageStorage.kt`, `DisabledImageStorage.kt`, `S3ImageStorage.kt`,
  `.github/workflows/db-backup.yml`)

  </details>

- `comment` 댓글 링크 카드 응답에 크롤링 중 표시 `isPending`을 실음
  <details><summary>배경·구현</summary>

  외부 링크가 든 댓글은 등록 응답이 크롤링 전 값(제목 자리에 주소, 썸네일 없음)으로 나가고, 크롤링은 커밋 뒤 뒷일이 한다. 화면은 그 결과가 언제 들어오는지 알 길이 없어 새로고침해야 썸네일이 보였다(2026-11-29 사용자 보고). `CommentResponse.linkMetadata.isPending`(boolean, 필수)을 더해, 화면이 이 값이 true인 동안만 댓글 목록을 다시 받을 수 있게 했다. 외부 링크이고 저장된 제목이 없으며 마지막으로 쓴 지 1분 안이면 true다. 뒷일이 끝나면 크롤링이 실패해도 제목 칸이 채워져 false가 되고, 뒷일이 유실돼도 1분이 지나면 false가 된다. 우리 글 링크는 크롤링하지 않으므로 늘 false다. DB 컬럼은 더하지 않고 이미 읽은 행으로 계산한다. 옛 FE는 이 필드를 읽지 않아 그대로 동작한다. (`CommentDTO.LinkMetadata`, `CommentService.toLinkMetadata`·`isLinkPreviewPending`, `CommentLinkPendingIntegrationTest.kt`(신규), 계획 `docs/plans/2026-11-29-comment-link-preview-pending.md`, [PR #234](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/234))

  </details>

- `post` 피드 카드용 og 이미지 사본을 글을 쓸 때 만들어 응답 `ogImageThumbnail`로 냄
  <details><summary>배경·구현</summary>

  피드 카드는 원본 사이트의 og 이미지를 그대로 받아 그렸다(내려받아 본 큰 원본 23개 가운데 최대 4,934,060바이트). 이제 글 등록과
  og 이미지 주소 변경(빈 og:image 채움 포함)이 커밋된 뒤 잡 `og-thumbnail`이 원본을 한 번 받아 줄인 사본을 FE 버킷
  `og-thumbnails/<글 id>-<원본 주소 SHA-256 앞 12자>.<jpg|png>`에 `Cache-Control: public, max-age=31536000, immutable`로 올리고, 그
  주소(`https://linksphere.click/og-thumbnails/…`)를 `posts.og_image_thumbnail`에 적어 글 응답의 `ogImageThumbnail`(null 허용)로 낸다.
  받기는 링크 미리보기의 안전 연결을 써서 리다이렉트마다 주소를 다시 검증하고 8MB·10초에서 끊는다. 줄이기는 960×540을 덮는 최소
  크기(키우지 않음), 투명 픽셀이 있으면 PNG·아니면 JPEG 품질 0.8이고, 픽셀 수 5천만 상한은 풀기 전에 머리로 확인한다. 못 만들면
  (WebP·404·상한 초과 등) null로 남고 FE가 원본을 그린다. 줄인 결과가 받은 원본보다 작지 않아도(이미 작게 압축된 YouTube 480×360
  썸네일은 다시 저장하면 약 45% 커졌다) 올리지 않고 null로 둔다. 저장 직전에 글의 `og_image`가 잡을 맡길 때와 같은지 조건부 UPDATE로
  확인해, 주소가 바뀐 뒤 늦게 끝난 잡은 막 올린 사본을 지우고 버린다. 주소가 바뀌거나 글을 지우면 같은 트랜잭션에서 컬럼을 비우고
  커밋 뒤 옛 사본을 지운다(실패는 로그만). 저장 구현은 `app.og-thumbnail.storage`로 고르며 로컬·테스트는 `skip`, 운영은
  `LambdaHandler`가 `s3`를 넣는다. 기존 글은 사람이 CloudShell에서 부르는 잡 `og-thumbnail-backfill`(`limit`·`cursor`, 90초 마감,
  요약 로그 한 줄)로 채운다. `og_image` 값과 그것을 쓰는 곳(공유 미리보기·댓글 카드·링크 미리보기)은 그대로다. 위 원본 23개
  (합계 34,093,757바이트)를 새 코드로 줄이면 합계 1,498,879바이트였다. 구조는 `docs/OG-THUMBNAIL.md`, 계획은 FE
  `docs/plans/2026-11-25-og-thumbnail.md` PR 3, 크기 비교 규칙은 이 저장소 `docs/plans/2026-11-26-og-thumbnail-not-smaller.md`.
  (`OgThumbnailService.kt`(신규), `OgThumbnailResizer.kt`(신규), `OgThumbnailJobHandler.kt`(신규),
  `OgThumbnailBackfillService.kt`(신규), `OgThumbnailBackfillJobHandler.kt`(신규), `ThumbnailStorage.kt`(신규),
  `SkippingThumbnailStorage.kt`(신규), `S3ThumbnailStorage.kt`(신규), `add_posts_og_image_thumbnail.sql`(신규), `PostService.kt`,
  `PostRepository.kt`, `TablePost.kt`, `PostDTO.kt`, `PostResponseAssembler.kt`, `UrlMetadataExtractor.kt`, `BatchJobLimits.kt`,
  `LambdaHandler.kt`, `application.yml`, `build.gradle.kts`, `README.md`, `docs/OG-THUMBNAIL.md`(신규), `docs/BE-ARCHITECTURE.md`,
  `docs/DEPLOY.md`, `docs/PERFORMANCE.md`, [PR #230](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/230),
  [PR #231](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/231))

  </details>

- `post` 메신저 미리보기 봇에 줄 글의 OG 태그 HTML 엔드포인트 `GET /og/post/{id}`
  <details><summary>배경·구현</summary>

  글 주소(`/post/<id>`)는 어떤 글이든 같은 SPA 껍데기 HTML이라, 카카오톡·Slack에 글 주소를 붙이면 어느 글이든 사이트 기본
  미리보기만 나왔다. 이 엔드포인트는 그 글의 제목·설명·썸네일을 `og:*`·`twitter:card` 태그에 담은 HTML을 준다. 봇은 토큰을 보내지
  않으므로 항상 비로그인 기준으로 묻는다(`PostLookupService.findVisiblePreviews(ids, null)`). 그래서 공개 글만 글의 값이 실리고, 글쓴이
  본인의 비공개 글·지운 글·없는 글·UUID가 아닌 id는 모두 사이트 이름·소개만 실린다(이미지 없음, 사용자 결정). 설명·썸네일이 없는 글은
  그 태그를 싣지 않는다. 글의 값은 `HtmlUtils.htmlEscape`로 이스케이프한다. 응답은 `text/html;charset=UTF-8`에
  `Cache-Control: max-age=300, public`이다. 봇마다 보내는 `Accept`를 다 알 수 없어 `produces`를 걸지 않고, `Accept`에 HTML이 없어도
  406 대신 HTML을 준다(serving-path 비교 도구의 `Accept: application/json` 요청에서 406이 나 찾았다). JSON을 읽지 않는 봇용이라 `ApiResponse`로 감싸지 않는 유일한 엔드포인트이고, 반환 규칙
  검사에 이 하나만 예외로 둔다. 경로는 토큰과 상관없는 응답이라 `permitAll`이다. 봇 요청을 이리로 보내는 CloudFront Function은 FE
  PR에서 바꾼다. 그 전까지는 이 경로를 직접 부를 때만 쓰인다. 계획은 FE `docs/plans/2026-11-19-post-link-in-app-and-og.md` Phase 2-1.
  (`PostOgController.kt`(신규), `PostOgService.kt`(신규), `SecurityConfig.kt`, `ControllerSignatureRulesTest.kt`, `application.yml`,
  `README.md`, `docs/BE-ARCHITECTURE.md`, `docs/DEPLOY.md`)

  </details>

- `interaction` 한 회원의 북마크를 10,000개까지만 저장, 넘으면 409 `BOOKMARK_LIMIT_EXCEEDED`
  <details><summary>배경·구현</summary>

  글 목록의 `filter=isBookmarked`와 북마크함의 제목순·열람순·검색은 그 회원의 북마크 글 id 전부를 `IN` 목록으로 넘긴다. 드라이버
  (pgjdbc)는 한 문장의 바인드 값이 65,535개를 넘으면 예외를 던져, 북마크가 그만큼 쌓인 회원은 그 화면이 500이 된다. 그 전에 저장을
  막는다. 북마크가 새로 생기는 네 경로(북마크 저장, 폴더에 담기, 여러 글 일괄 담기, 북마크와 함께 글 등록)가 insert 전에 수를 세고,
  한도에 닿았으면 409로 거절한다. 일괄 담기는 묶음 전체를, 글 등록은 등록 자체를 거절한다. 이미 북마크한 글의 저장·폴더 담기와 해제는
  한도와 상관없이 된다. 세고 나서 넣기 때문에 동시 요청으로 몇 개 넘을 수 있다. 북마크 10,000개에서 잰 응답 시간(로컬 테스트 컨테이너,
  7회 중앙값)은 북마크함 제목순 161ms·검색 75ms, 피드 필터 37ms다. 운영 최대는 95개라(2026-11-17 조회) 지금 걸리는 회원은 없다.
  근거는 `docs/plans/2026-11-17-bookmark-limit-liked-filter.md`.
  (`BookmarkLimits.kt`(신규), `BookmarkQuota.kt`(신규), `BookmarkLimitExceededException.kt`(신규), `InteractionService.kt`,
  `BookmarkFolderService.kt`, `PostInteractionAdapter.kt`, `BookmarkRepository.kt`, `GlobalExceptionHandler.kt`,
  `InteractionController.kt`, `PostController.kt`)

  </details>

- `auth`·`infra` 이메일 컬럼은 평문으로 두기로 정하고 로그·DB 연결·레이트리밋 행·중복 검사의 유출 지점을 막음
  <details><summary>배경·구현</summary>

  "이메일을 암호화해야 하나"를 조사한 결과, 제7조 제2항 저장 암호화 대상이 아니고 컬럼 암호화는 키 분실 시 전 회원 로그인이 막히면서
  덤프와 키를 함께 읽는 AWS 키 유출은 막지 못해 컬럼은 평문으로 두기로 했다. 대신 실제로 새던 곳을 막았다. Lambda JSON 로그의 모든
  값에서 이메일 형태를 `<email>`로 가리고(`EmailMaskingLogCustomizer`), DB 연결에 `sslmode=require`를 기동 인자로 걸고, `account-purge`
  잡이 하루 지난 `auth_rate_limits` 행을 지우고, `GET /auth/email-availability`에 IP당 1시간 60회 한도를 둔다. 초과하면 429이고 FE는
  확인 전 상태로 돌아간다. 데이터 계약은 그대로다. 정책과 받아들인 위험, 재검토 조건은 `docs/DATA-PROTECTION.md`, 근거는
  `docs/plans/2026-11-05-email-data-protection.md`. 개인정보처리방침은 범위에서 뺐다.
  (`EmailMaskingLogCustomizer.kt`(신규), `LambdaHandler.kt`, `RateLimitService.kt`, `AuthRateLimitRepository.kt`, `AuthController.kt`,
  [PR #161](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/161))

  </details>

- `post`·`interaction`·`comment` 세 목록에 cursor 조회 추가, `page`를 보내는 옛 번들은 그대로 동작
  <details><summary>배경·구현</summary>

  쪽 사이에 글이 등록·삭제되면 offset은 같은 글을 또 보여 주거나 건너뛴다. 합성 데이터 측정에서 cursor는 안 바뀐 글을 놓치지
  않았고, 인덱스 위 최신순은 깊은 위치에서도 시간이 늘지 않았다(`docs/PAGINATION.md` §9). 학습용 프로젝트라 지금 규모의 체감이
  아니라 큰 규모의 판단 근거를 보려고 전환한다. `page` 없이 요청하면 `{content, nextCursor, correctedSearch}`를 돌려주고,
  `nextCursor`가 `null`이면 끝이다. 잘못된 cursor와 정렬이 달라진 cursor는 400 `INVALID_INPUT`이다. 최신순·오래된순·최근 열람순은
  상한을 붙인 조건식을 WHERE에 바로 쓰고, 검색 점수·제목 앞 200자는 파생 테이블에서 한 번만 계산해 비교한다. 파생 테이블은
  엔티티를 돌려주지 못해 키를 먼저 읽고 엔티티를 id로 불러온다. 첫 쪽의 의미 검색·자판 보정 여부를 cursor에 담아 뒤쪽도 같은
  기준으로 읽고, 키워드로 읽는 쪽은 Gemini와 IP당 호출 한도를 쓰지 않는다. 건수는 검색 첫 쪽에서만 세어 뒤쪽 로그는 `total=-1`이다.
  옛 응답 필드(`page`·`size`·`totalElements`·`totalPages`·`last`)는 nullable·deprecated가 됐고 `page` 요청에는 그대로 채운다.
  구조는 `docs/PAGINATION.md` §5, 계획은 `docs/plans/2026-11-05-cursor-pagination.md`.
  ([PR #164](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/164))

  </details>

- `post`·`comment`·`auth` 글·댓글·답글·메일 요청에 `Idempotency-Key` 필수화, 같은 키의 재전송은 처음 결과를 돌려줌
  <details><summary>배경·구현</summary>

  같은 요청이 두 번 오면 글·댓글 행이 2개 생기고 AI 분석·푸시도 2번 나갔으며, 재설정·인증 요청은 유효한 메일이 2통 갔다. FE는
  더블클릭을 막지만 서버가 저장한 뒤 응답이 끊겨 다시 누르는 경우는 막지 못한다. 브라우저가 만든 UUID를 필수 헤더로 받아 행과 한
  커밋에 저장하고 `(회원, 키)` 유니크 인덱스로 막는다. 같은 키의 재전송은 201 + 처음 결과이고(메일은 200, 토큰이 유효하면 메일
  없음), 겹치면 뒤 요청은 유니크 위반 뒤 재조회해 같은 결과를 받는다. 키가 다른데 내용이 같으면 409다 — 글은 회원·URL 1시간
  `DUPLICATE_POST`, 댓글은 회원·대상·본문 1분 `DUPLICATE_COMMENT`(이미지 댓글 제외), 확인과 저장 사이는
  `pg_advisory_xact_lock`으로 줄 세운다. 글 한도는 키 조회 뒤에 써서 재전송이 깎지 않는다. 봇은 키가 null이라 그대로다. 구조는
  `docs/BE-ARCHITECTURE.md` §7-14, 근거는 `docs/plans/2026-11-04-idempotent-create.md`.
  (`IdempotentCreate.kt`·`AdvisoryLock.kt`·`DuplicatePostException.kt`·`DuplicateCommentException.kt`(신규), `PostController.kt`,
  `PostService.kt`, `CommentController.kt`, `CommentService.kt`, `AuthController.kt`, `AuthService.kt`, `PasswordResetService.kt`,
  `GlobalExceptionHandler.kt`, [PR #158](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/158))

  </details>

- `auth` 역할·권한 체계, `DEMO` 역할은 계정 설정 4개 API가 403 `ACCESS_DENIED`
  <details><summary>배경·구현</summary>

  README에 공개한 테스트 계정은 비밀번호가 공개돼 누구나 비밀번호를 바꾸거나 탈퇴시켜 계정을 뺏을 수 있었다. 포트폴리오
  데모 계정을 따로 두고 계정 설정만 막으려고, 기존 `members.role` 열(전부 `USER`)을 `MemberRole` enum으로 읽기 전용
  매핑하고 역할 → 권한(`Permission`) 표를 만들었다. 세션 조회가 `members`와 조인해 역할까지 한 번에 읽고(요청당 쿼리
  추가 없음), 인증 필터가 역할의 권한을 authorities로 싣는다. `@EnableMethodSecurity`를 켜고 `logout-all`·계정 수정·
  비밀번호 변경·탈퇴에 `@PreAuthorize("hasAuthority(...)")`를 달았다 — `USER`는 4종 전부, `DEMO`는 없음. 메서드 보안의
  거부는 `GlobalExceptionHandler`가 403 `ACCESS_DENIED`로 바꾼다(처리기를 잠시 빼고 보안 테스트를 돌리면 500으로
  나가는 것을 확인했다 — 500이면 App5xx 알람이 울린다). 인증 전 요청인 로그인·비밀번호 재설정은 역할 속성
  `sharedCredentials`(`DEMO`만 true)로 나눠, 공유 계정의 비밀번호 오답은 이메일 잠금에 쌓지 않고(IP 버킷만) 재설정 메일은 보내지 않는다(응답은 그대로 200). `GET
  /auth/account`의 `role`은 고정값 `"USER"` 대신 실제 역할을 준다. 글·댓글·북마크는 그대로다. 역할은 운영 DB에서 SQL로만
  바꾼다. 계획 `docs/plans/2026-11-02-safety-net-top3.md` Phase D, 구조는 `docs/BE-ARCHITECTURE.md` §5 "역할·권한".
  (`MemberRole.kt`·`Permission.kt`(신규), `TableMember.kt`, `MemberSessionRepository.kt`, `MemberSessionService.kt`,
  `SessionAuthenticationFilter.kt`, `SecurityConfig.kt`, `AuthController.kt`, `GlobalExceptionHandler.kt`, `AuthService.kt`,
  `PasswordResetService.kt`, [PR #151](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/151))

  </details>

### Changed

- `api` 시각을 시간대 표시가 붙은 UTC로 보내, 한국 밖에서 틀리던 "몇 분 전"을 바로잡음
  <details><summary>배경·구현</summary>

  응답의 시각에 시간대가 없어 브라우저가 자기 나라 시각으로 읽었다. 같은 글이 서울에서는 "1일 전", 뉴욕에서는 "16시간 전"으로 보였다. 서버
  코드가 시간대 없는 `LocalDateTime` 대신 `Instant`를 쓰고, 응답은 `2026-12-16T09:55:16Z`처럼 나간다. 한국에서 보는 화면과 설명서의 타입
  (`date-time`)은 그대로다. 배포 때 열려 있던 목록이 이어 읽히도록 시간대 없는 옛 cursor는 서울 시각으로 읽는다. 앱 코드가
  `LocalDateTime`을 다시 쓰면 테스트가 실패한다. 계획은 `docs/plans/2026-12-16-unify-time-zone.md`.
  (엔티티·DTO·저장소의 시각 필드, `ApiResponse.kt`, `ErrorResponse.kt`, `CursorCodec.kt`, `PostRepositoryImpl.kt`,
  `AppWideArchitectureRulesTest.kt`)

  </details>

- `infra` 시각을 저장하는 DB 열 15개를 시간대를 포함하는 타입으로 바꾸고, 섞여 있던 기준을 바로잡음
  <details><summary>배경·구현</summary>

  시간대 없는 열에 앱은 서울 시각을, SQL `CURRENT_TIMESTAMP`는 UTC를 넣고 있었다. 저장 코드가 중간에 바뀐 `post_reactions`,
  `comment_reactions`, `fcm_tokens`는 한 열 안에도 둘이 섞여 있었다(서울 12행). 운영 값을 행 단위로 확인한 뒤 열마다, 섞인 열은 저장
  시기마다 맞는 시간대로 읽어 `timestamptz`로 옮긴다. 코드를 바꾸지 않고도 그대로 동작한다. 다만 폴더의 마지막 저장
  시각(`lastUsedAt`)은 UTC로 나가다가 다른 값처럼 서울 시각으로 나간다. 시간대 없는 열이 다시 생기면 테스트가 실패한다. 응답 형식은 위
  `api` 항목에서 바꿨다. 계획은 `docs/plans/2026-12-16-unify-time-zone.md`.
  (`V3__store_times_with_time_zone.sql`(신규), `DbCatalogRulesIntegrationTest.kt`, `BookmarkFolderRepositoryIntegrationTest.kt`,
  `CommentRepositoryIntegrationTest.kt`)

  </details>

- `upload` 쉬다 깬 뒤 첫 이미지의 S3 동작을 미리 연습하고 사본 3개를 동시에 복사함
  <details><summary>배경·구현</summary>

  쉬다 깬 뒤 처음 올린 이미지는 4.9초와 5.3초 걸려(2026-12-16 운영 2장, 업로드 기록 기준) 목표 5초를 넘기도 했다. 업로드 주소
  만들기·검사 결과 읽기·복사를 스냅샷 전에 가짜 응답으로 한 번씩 연습하고(`S3ImageStorage.rehearse`), 하나씩 하던 사본
  3개의 복사를 동시에 한다. 셋이 모두 끝난 뒤 답하고, 하나가 실패하면 전처럼 `PENDING`으로 남아 다음 확인 때 다시 복사한다. 연습이
  실패하면 경고만 남기고 부팅을 계속한다. 인스턴스마다 첫 주소 만들기와 첫 복사의 구간 시간을 로그로 남긴다. API·DB·권한은 그대로다.
  배포 뒤 두 시간 넘게 쉬고 올린 두 장은 4.72초와 4.69초였다. 측정값과 기준은 `docs/PERFORMANCE.md` 4.7, 계획은
  `docs/plans/2026-12-16-image-upload-speed.md`.
  (`S3ImageStorage.kt`, `LambdaHandler.kt`, `S3ImageStorageTest.kt`(신규))

  </details>

- `post` 글 목록의 로그인 전용 `filter`를 토큰 없이 보내면 401 `NOT_LOGGED_IN`으로 거절
  <details><summary>배경·구현</summary>

  `GET /post`의 `filter` 값 가운데 `isMyPosts`·`isPrivate`·`isBookmarked`·`isLiked`는 로그인한 사람 기준으로만 뜻이 있다. 지금까지는
  토큰 없이 보내도 200이었다 — `isMyPosts`·`isBookmarked`·`isLiked`는 조건을 버리고 전체 공개 글을, `isPrivate`는 빈 목록을 줬다
  (2026-11-23 운영에 토큰 없이 요청해 확인). 남의 비공개 글이 새지는 않았지만 물어본 것과 다른 답이라, FE에서 로그아웃 상태로 범위
  칩을 누르면 왜 그런 목록이 나왔는지 알 수 없었다. 이제 `PostService.getPostsByCursor`가 저장소·interaction에 묻기 전에
  `LoginRequiredException`을 던지고, `GlobalExceptionHandler`가 보안 진입점의 "토큰 없음"과 같은 본문(401 `NOT_LOGGED_IN`,
  `Authentication required`)으로 바꾼다. FE가 이미 아는 code라 FE 분기는 늘지 않는다. 값 목록이 domain에 있어 `SecurityConfig`가
  아니라 서비스에서 막는다(global → domain 금지). 로그인한 요청, 필터 없는 요청, `filter=excludeBots`, 모르는 값은 그대로다. 만료·무효
  토큰은 전처럼 필터와 상관없이 401 `TOKEN_EXPIRED`·`INVALID_TOKEN`이다. 저장소의 비로그인 분기(`PostRepositoryImpl`)는 HTTP로는
  닿지 않게 됐지만 그대로 뒀다. 성공 응답 스키마는 그대로이고 `@Operation` 설명에 실패 사유를 더했다. 계획은
  `docs/plans/2026-11-23-login-only-filter-chips.md` Phase 2.
  (`LoginRequiredException.kt`(신규), `GlobalExceptionHandler.kt`, `PostService.kt`, `PostController.kt`, `docs/BE-ARCHITECTURE.md`)

  </details>

- `comment` 댓글에 붙은 우리 글 주소의 링크 카드가 그 글의 제목·설명·썸네일을 실음
  <details><summary>배경·구현</summary>

  댓글에 LinkSphere 글 주소(`https://linksphere.click/post/<id>`)를 붙이면 링크 카드에 "Link Sphere"와 주소만 나왔다. 댓글
  후처리가 주소를 크롤링해 제목·썸네일을 저장하는데, 우리 글 주소는 어떤 글이든 같은 SPA 껍데기 HTML을 돌려줘 제목이 전부
  "Link Sphere"이고 썸네일 태그가 없다. 이제 댓글 응답을 만들 때 `link_url`이 우리 글 상세 주소면(`PostLinkParser` — 호스트가
  `app.frontend.url`의 호스트이고 경로가 `/post/<UUID>`, `www.`·끝 `/`·쿼리·`#` 허용) 저장값 대신 글 테이블에서 제목·설명·썸네일을
  읽어 `linkMetadata`에 싣는다. 글 id를 모아 한 번에 묻고(`PostLookupService.findVisiblePreviews`), 우리 글 링크가 없는 응답에는
  쿼리가 늘지 않는다. 보는 사람이 볼 수 없는 글(남의 비공개 글, 없는 글)은 `linkMetadata`가 `null`이라 카드가 실리지 않고, 비로그인은
  공개 글만 본다. 볼 때마다 읽으므로 글을 고치거나 비공개로 바꾸면 다음 조회부터 반영된다. 댓글 목록과 등록·답글·수정 응답이
  대상이고, 응답 모양(`LinkMetadata` 4칸)은 그대로라 FE 코드는 바뀌지 않는다. 후처리는 우리 글 주소면 크롤링을 건너뛴다.
  외부 링크 카드는 지금처럼 저장된 크롤링 값을 쓴다. 이미 저장된 옛 값은 읽지 않으므로 고치지 않았고 DB 스키마도 그대로다.
  계획은 `docs/plans/2026-11-19-comment-post-link-preview.md`.
  (`PostLinkParser`(신규), `PostLinkPreview`(신규), `PostRepository.kt`, `PostLookupService.kt`, `CommentService.kt`,
  `CommentPostProcessService.kt`)

  </details>

- `post`·`interaction` 글 목록의 `filter=isLiked`가 최근 좋아요 10,000개 안에서 거르고, 잘랐으면 응답에 `likedFilterLimit`을 실음
  <details><summary>배경·구현</summary>

  `filter=isLiked`는 그 회원이 좋아요한 글 id 전부를 `IN` 목록으로 넘겼다. 드라이버(pgjdbc)는 한 문장의 바인드 값이 65,535개를
  넘으면 예외를 던져, 좋아요가 그만큼 쌓인 회원은 이 필터가 500이 된다. 북마크는 저장 한도로 막았지만(위 Added) 좋아요는 누르는 수를
  제한하지 않기로 해, 필터가 보는 범위를 줄인다. interaction이 최근에 좋아요한 순서(`created_at DESC, post_id DESC`)로 10,001개를
  읽어 10,000개만 post에 넘기고, 하나가 더 있었으면 잘랐다고 알린다. 그때만 목록 응답의 `likedFilterLimit`이 `10000`이고, 좋아요가
  10,000개 이하이거나 이 필터를 안 걸었으면 `null`이라 지금과 결과가 같다. `isBookmarked`와 함께 걸면 최근 좋아요 10,000개와
  북마크의 교집합이다. 좋아요 누르기·취소와 좋아요 수는 바뀌지 않는다. 인덱스는 더하지 않았다 — PK가 `(user_id, post_id)`라 그
  회원의 행만 읽어 정렬한다. 운영 최대는 9개라(2026-11-17 조회) 지금 잘리는 회원은 없다. 화면 안내는 FE가 이어서 붙인다.
  근거는 `docs/plans/2026-11-17-bookmark-limit-liked-filter.md`.
  (`PostReactionRepository.kt`, `PostInteractionPort.kt`, `PostInteractionAdapter.kt`, `PostService.kt`, `PostDTO.kt`, `PostController.kt`)

  </details>

- `auth` 로그인한 요청의 인증 확인이 DB를 한 번 더 읽음(세션 1번 + 회원 역할 1번)
  <details><summary>배경·구현</summary>

  지금까지 인증 필터는 세션 조회 한 문장에서 `members`를 조인해 역할까지 읽었다. auth가 member의 테이블을 직접 읽는 구조라
  회원 테이블을 바꾸면 auth의 쿼리도 함께 고쳐야 했다. 조인을 없애고 세션은 auth가, 역할은 member가 읽는다
  (`MemberService.findRole`, 역할 컬럼 하나만 조회). 살아 있는 세션일 때만 묻고, 만료·폐기된 토큰은 지금처럼 조회 1번이다.
  함께 `AuthService`·`PasswordResetService`가 `TableMember`·`MemberRepository` 대신 전용 객체(`MemberCredentials`)와
  `MemberService`만 쓰게 했다. 그래서 비밀번호 재설정도 `MemberService.changePassword`를 거쳐 `members.updated_at`이 함께
  갱신된다(전에는 비밀번호만 바꿨고, 이 컬럼을 읽는 코드는 없다). 로그인 분기 순서와 URL·응답·DB 스키마는 그대로다. 운영에서 전후 응답 시간을 잰 값은 PR 본문에
  있다. 계획은 `docs/plans/2026-11-16-be-structure-stage2.md` PR-7a.
  (`MemberSessionService`, `MemberSessionRepository`, `MemberService`, `MemberRepository`, `MemberCredentials`(신규), `AuthService`,
  `PasswordResetService`)

  </details>
- `infra` 개발 환경(bootRun)에서도 글·댓글의 뒷일(AI 요약, 댓글 알림·링크 프리뷰)이 실제로 실행됨
  <details><summary>배경·구현</summary>

  지금까지 로컬에서는 뒷일이 생략돼 글을 등록해도 `aiStatus`가 `PENDING`에 남았다. self-invoke가 Lambda 안에서만 되기 때문이다.
  뒷일을 넘기는 방식을 인터페이스(`global/job/JobPublisher`)와 구현으로 나눠, 운영은 지금처럼 Lambda self-invoke
  (`LambdaJobPublisher`), 개발 환경은 같은 프로세스의 전용 스레드(`InProcessJobPublisher`)로 같은 처리기를 탄다. 어느 쪽을 쓸지는
  `app.job.publisher` 설정이 정한다 — 운영은 `LambdaHandler`가 `lambda`로 넣고, 로컬 도구(`tools/*Runner`) 프로필은 `skip`이
  기본값이다. 운영의 잡 이름 6개와 `{linksphereJob, event}` 모양, URL·응답·DB 스키마는 그대로다. `LambdaHandler`의 잡 분기는
  각 도메인의 `*JobHandler`로 옮겼고 `infra.aws`가 도메인의 이벤트 DTO를 참조하던 순환 간선 3개가 없어졌다. 로컬 서버는 운영 DB를
  보므로 로컬에서 등록한 글에도 Gemini 호출과 크롤링이 돈다. 계획은 `docs/plans/2026-11-16-be-structure-stage2.md` PR-2.
  (`JobPublisher`, `JobHandler`, `JobRunner`, `InProcessJobPublisher`, `SkippingJobPublisher`, `LambdaJobPublisher`, `LambdaHandler`)

  </details>
- `infra` 운영 Lambda의 요청 처리를 MockMvc에서 serverless-java-container로 옮김
  <details><summary>배경·구현</summary>

  테스트 도구인 MockMvc로 `DispatcherServlet`을 직접 불러 서블릿 필터 중 보안 필터만 돌았고, 쿼리·헤더를 Tomcat과 다르게 읽은 일이 세 번 있었다(#177 공백 `+` 검색, #121 `Vary`, #40 HSTS). 비교 실험(#180·#189)에서 serverless-java-container 2.1.7은 정상 동작 차이가 없고 콜드 스타트도 같은 수준이라(실제 SnapStart 콜드 p50 MockMvc 1,746ms, 이 라이브러리 1,713ms, 직접 측정) 옮긴다. 라이브러리가 Function URL 이벤트를 서블릿 요청으로 바꿔 필터 전체와 `DispatcherServlet`을 돌리고, Tomcat은 만들지 않는다. 기본값이 Tomcat과 다른 곳은 init에서 맞췄다 — `/api` 제거, 쿼리 키 대소문자 구분, UTF-8 기본 문자셋, 필터 예외는 지금처럼 함수 실패, 요청마다 IP를 남기는 접속 로그 끔, 기동 인자는 시스템 프로퍼티로. 라이브러리가 쿼리 쌍을 `split("=")`로 나눠 `search=a=b`는 검색어가 사라지고 `?=`는 함수 실패가 되므로(운영에서는 Function URL이 먼저 막는다) `FunctionUrlQuery.normalize`가 넘기기 전에 고친다. `Set-Cookie`는 `FunctionUrlResponse`가 `cookies` 배열로 옮긴다. 달라지는 응답은 끝 슬래시 주소(`/api/post/`)가 404 대신 200인 것(2026-11-10 사용자 결정, FE는 보내지 않는다)과 OpenAPI 문서의 `servers` 주소가 Tomcat처럼 `https`·`/api`가 되는 것이다. 운영 JAR에서 `spring-test`가 빠진다. 승격 전 점검에 쿠키 없는 로그아웃 1회(삭제 쿠키·HSTS)를 더했고, Tomcat 비교 검사 `serving-path`를 모든 PR의 필수 체크로 바꿨다. 구조는 `docs/DEPLOY.md` "요청 경로를 serverless-java-container로 처리하는 이유", 계획은 `docs/plans/2026-11-10-serving-path-switch.md`. (`build.gradle.kts`, `LambdaHandler.kt`, `FunctionUrlQuery.kt`, `FunctionUrlResponse.kt`, `deploy.yml`, `serving-path.yml`, `accepted-differences.json`, [PR #192](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/192))

  </details>

- `infra` 복원 뒤 첫 작업 발행이 어느 구간에서 시간을 쓰는지 로그로 남김
  <details><summary>배경·구현</summary>

  첫 발행 약 1.7초가 무엇으로 이루어졌는지 재지 않은 채 AWS SDK 워밍을 넣어, 원인이 추정으로 남아 있었다. `LambdaSelfInvoker`가 인스턴스의 첫 발행에서 JSON 직렬화·요청 조립·클라이언트 생성과 SDK 지표(`CoreMetric`: 자격 증명·서명·서비스 호출 등) 시간을 한 줄 남긴다. `MetricPublisher.publish`에서 던진 예외는 `invoke` 밖으로 그대로 나가서(SDK 2.57.4 직접 확인) publisher는 값만 담고, 로그는 `invoke`가 끝난 뒤에 만든다. 발행 동작과 응답은 같고 로그만 인스턴스당 1줄 는다. 값의 의미와 쿼리는 `docs/PERFORMANCE.md` §4.6·§7. (`LambdaSelfInvoker.kt`, `LambdaSelfInvokerTimingTest.kt`, [PR #168](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/168))

  </details>

- `infra` 복원 뒤 첫 작업 발행·메일 발송이 덜 늦도록 AWS SDK를 스냅샷 전에 데움
  <details><summary>배경·구현</summary>

  복원된 인스턴스의 첫 self-invoke가 약 1.7초 걸려(직접 측정, 2026-11-05 최근 30일, n=80, p50 1,713ms, 이후 호출 p50 42ms) 커밋 뒤 동기로 기다리는 댓글·글 등록 응답을 늦췄다. `LambdaHandler.warmUpAwsSdk()`가 init에서 AWS 문서가 SnapStart용으로 권하는 `SdkWarmUp.warmUp(LambdaClient, SesClient)`을 호출한다. 실제 클라이언트는 그대로 `by lazy`다. 복원 뒤 자격 증명 읽기와 새 TLS 연결은 데우지 못해 효과는 배포 뒤 첫 발행 수치로 판정한다. 근거·측정 방법은 `docs/PERFORMANCE.md` §4.6·§7. (`LambdaHandler.kt`, `MailService.kt`, `LambdaSelfInvoker.kt`, `docs/DEPLOY.md`, `docs/BE-ARCHITECTURE.md`, `docs/plans/2026-11-05-sdk-warmup.md`, [PR #166](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/166))

  </details>

- `post` 조회수·열람 기록을 `GET /post/{id}`에서 `POST /post/{id}/view`로 옮김
  <details><summary>배경·구현</summary>

  상세 GET이 글을 돌려주면서 조회수를 올리고 `post_views`를 갱신해, 같은 GET을 보내는 카드 hover 미리 받기·탭 복귀 재조회·
  수정 화면·CI Lighthouse까지 조회로 세졌다. GET은 읽기만 하게 하고(`readOnly` 트랜잭션), 상세 화면이 뜰 때 FE가 부르는
  `POST /post/{id}/view`(`PostService.recordView`)만 기록한다. 비로그인 조회도 세려고 공개 조회와 같은 보안 규칙을 걸었고,
  응답에 숫자는 싣지 않는다. 쓰이지 않게 된 `findViewCountById`는 지웠다. 계획 `docs/plans/2026-11-05-post-view-record.md`.
  응답의 숫자와 `findViewCountById`는 같은 미릴리즈 구간의 아래 #194 항목에서 다시 바뀐다(응답에 조회수를 싣고 쿼리를 되살림).
  (`PostService.kt`, `PostController.kt`, `PostRepository.kt`, `SecurityConfig.kt`,
  [PR #159](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/159))

  </details>

- `post` 같은 회원·IP의 조회는 글마다 하루 한 번만 조회수를 올리고 조회 기록 응답에 조회수를 실음
  <details><summary>배경·구현</summary>

  상세를 새로고침하거나 다시 들어올 때마다 조회수가 올랐다. `POST /post/{id}/view`가 글과 조회자(로그인하면 회원, 아니면
  CloudFront가 넘긴 IP)로 키를 만들어 `RateLimitService.tryConsume`(24시간 창에 1회)에 묻고, 처음일 때만 조회수를 올린다.
  창은 시계 기준이라 UTC 0시(한국 시각 오전 9시)에 바뀌고, IP를 모르는 요청은 지금처럼 매번 센다. 최근 열람 시각은 셌는지와
  상관없이 매번 갱신한다. 새 테이블 없이 `auth_rate_limits`를 쓰며, 비로그인 조회는 IP와 글 id가 든 행이 정리 잡이 돌 때까지
  (최대 약 5일) 남는다(`docs/DATA-PROTECTION.md` §6). 응답 `data`가 빈 객체에서 `{ viewCount }`로 바뀐다 — 세는 규칙을 FE가
  따라 하지 않고 이 숫자를 그대로 보여 주게 하려는 것이라 BE를 먼저 배포한다. 다른 제품 사례와 기각한 대안은
  `docs/plans/2026-11-11-post-view-dedupe.md`.
  (`PostService.kt`, `PostController.kt`, `PostDTO.kt`, `PostRepository.kt`, `RateLimitService.kt`,
  [PR #194](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/194))

  </details>

- `config` OpenAPI 스펙에 요청 입력 한도를 싣고 비밀번호 형식 규칙을 정규식 하나로 합침
  <details><summary>배경·구현</summary>

  FE가 BE 검증 값(폴더 이름 15자, 댓글 이미지 5장, 댓글 6,000바이트)을 손으로 복제하고 "BE와 같은 값" 주석으로만
  맞추고 있었다. FE가 스펙에서 상수를 생성해 쓰도록(orval zod) 서비스에서 검사하던 한도를 스펙에도 싣는다 — DTO에 문서
  전용 `@Schema(maxLength)`·`@ArraySchema(maxItems)`, 바이트 상한은 `x-max-bytes` 확장. 검사는 서비스가 그대로 해서 셈법
  (폴더 이름은 trim 뒤 코드포인트)과 에러 순서가 바뀌지 않는다. 한도는 서비스와 DTO가 같이 참조하도록
  `CommentLimits`·`BookmarkFolderLimits` object로 옮겼다. 비밀번호의 `@Pattern` 두 개는 Kotlin이 `@Pattern.List`로
  컴파일해 swagger-core가 스펙에서 통째로 빠뜨려서 `PasswordPattern` 정규식 하나로 합쳤다 — 허용 범위는 같고, 형식 위반
  응답 메시지만 두 문구에서 한 문구로 바뀐다(FE는 서버 메시지를 화면에 쓰지 않는다). HTTP 보안 스킴의 `name`(apiKey
  전용 필드)은 OpenAPI 3.1 스키마 검증에서 거부돼 지웠다. 계획 `docs/plans/2026-11-02-orval-zod-constraints.md`.
  (`CommentLimits.kt`·`BookmarkFolderLimits.kt`·`PasswordPattern.kt`(신규), `CommentDTO.kt`, `CommentService.kt`,
  `BookmarkFolderDTO.kt`, `BookmarkFolderService.kt`, `MemberDTO.kt`, `AuthDTO.kt`, `SwaggerConfig.kt`)

  </details>

### Fixed

- `post` 글 수정에서 보내지 않은 칸이 공개·빈 목록으로 바뀌던 문제
  <details><summary>배경·구현</summary>

  `PATCH /post/{id}`는 안 보낸 공개 여부를 공개로, 안 보낸 관심 분야를 빈 목록으로 저장하고, 안 보낸 제목은 링크에서 다시 가져왔다.
  그래서 화면은 네 칸을 늘 모두 보내야 했고, 수정 화면을 열어 둔 사이 다른 기기나 AI 분석이 바꾼 값을 옛값으로 덮었다. 이제 회원 정보
  수정(`PATCH /auth/account`)처럼 보낸 칸만 바꾸고, 없거나 `null`인 칸은 그대로 둔다. 제목은 빈 글자를 보내거나 링크를
  바꾸며 안 보냈을 때만 링크에서 가져오고, 관심 분야는 빈 목록을 보내면 모두 지운다. 바꾼 칸만 보내는 것은 FE
  [PR #750](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/750)이다. 그 전 화면은 빈 제목을 빈 글자가 아니라 `null`로 보내서, 이 변경을 배포한
  뒤 #750을 배포하기까지(2026-12-16) 링크는 두고 제목만 비운 수정은 제목을 다시 가져오지 않았다. 계획은 FE
  `docs/plans/2026-12-16-post-edit-changed-fields.md`.
  (`PostDTO.kt`, `PostService.updatePost`, `PostWriteProcessor.update`, `PostController.kt`, `PostCrawlTransactionIntegrationTest.kt`,
  `PostCategoryIntegrationTest.kt`, `PostServiceTest.kt`, [PR #260](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/260))

  </details>

- `post` 카테고리 분류가 실패하면 AI 요약까지 버려지던 문제
  <details><summary>배경·구현</summary>

  카테고리가 없는 글은 요약과 분류를 따로 Gemini에 묻는다. [PR #243](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/243)부터는 분류
  호출이 503이나 시간 초과로 실패하면 이미 받은 요약·태그까지 버리고 글이 `FAILED`가 됐다. 2026-12-16 실제 Postgres 테스트로 재현했고,
  운영에서 이 문제로 요약을 잃은 글은 보이지 않았다. 이제 분류가 실패하면 카테고리만 비우고 요약·태그·임베딩을 저장하며, 경고 로그를
  남긴다. 요약이 실패하면 지금처럼 `FAILED`다. API 계약과 DB 구조는 그대로다. 상세는 `docs/AI-ASYNC-PROCESSING.md` §6.5, 계획은
  `docs/plans/2026-12-16-classify-failure-keeps-summary.md`.
  (`PostAIService.kt`, `PostAIServiceTest.kt`, `PostAiJobConcurrencyIntegrationTest.kt`)

  </details>

- `post` 외국어 페이지의 AI 요약이 가끔 영어·일본어로 나오던 문제
  <details><summary>배경·구현</summary>

  Gemini에 보내는 지시문에 요약의 언어를 정한 규칙이 없었다. 2026-12-16 운영 조회에서 저장된 요약 371개 중 6개(영어 5, 일본어 1)가 한국어가 아니었다. 이제 지시문과 출력 스키마에 요약은 항상 한국어로 쓰라고 적고, 그래도 한국어가 아닌 요약(글자 중 한글이 20% 미만)이 오면 한국어 요약만 묻는 요청을 한 번 더 보내 요약만 바꾼다. 다시 요청한 답도 한국어가 아니거나 실패하면 첫 답을 쓴다. 빈 요약은 내용이 부족하다는 정상 답이라 다시 묻지 않는다. 제목과 설명은 원문 언어를 쓰라는 규칙을 더 분명히 적었다. 다시 요청한 사실만 로그에 남기고 글 내용은 남기지 않는다. API 계약과 DB 구조는 그대로다. 상세는 `docs/AI-ASYNC-PROCESSING.md` §7.4. (`GeminiPrompts.kt`, `GeminiService.analyzeContent`, `GeminiServiceHttpTest.kt`, `GeminiLiveTest.kt`, `build.gradle.kts`, 계획 `docs/plans/2026-12-16-korean-ai-summary.md`, [PR #252](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/252))

  </details>

- `post`·`comment`·`feed` 외부 사이트를 읽는 동안 DB 연결을 쥐던 문제, 수정 중 AI 카테고리가 섞이던 문제
  <details><summary>배경·구현</summary>

  글 등록·수정·링크 미리보기, 댓글 링크 카드, 봇 글 등록은 트랜잭션을 연 채 외부 사이트를 읽어, 응답을 기다리는 내내 DB 연결(등록은 중복 방지 잠금도)을 쥐었다. 최근 60일 운영 로그에서 연결 부족 오류는 0건이라 장애는 아니었다. 다만 글 수정은 크롤링 전에 읽은 글로 저장해서, 그 사이 AI 분석이 넣은 카테고리가 사용자가 고른 것에 섞였고, 같은 카테고리면 중복 키 오류로 수정이 실패했다(2026-12-16 실제 Postgres 테스트로 재현, 운영에서 일어난 적이 있는지는 확인하지 않았다). 이제 짧게 확인하고, 트랜잭션 없이 크롤링하고, 다시 확인하며 짧게 저장한다. 수정은 글을 잠그고 다시 읽는다. 제목을 비운 수정 중에 링크가 바뀌었으면 옛 링크에서 읽은 제목·설명을 쓰지 않고, 글이 지워졌으면 404로 끝난다. 봇은 원문을 먼저 읽어 10분 캐시에 두고, 원장 기록과 글 저장을 묶은 트랜잭션은 그 캐시를 쓴다. 바뀐 점: 첫 등록이 끝나기 전에 같은 주소의 등록이 겹치면 둘 다 크롤링한다. 글은 그대로 1개만 남고 AI 분석도 1번이지만, 먼저 보낸 쪽이 아니라 먼저 저장한 쪽이 이긴다. API 계약과 DB 구조는 그대로다. (`PostWriteProcessor.kt`(신규), `PostService.kt`, `LinkPreviewService.kt`, `LinkPreviewRepository.kt`, `CommentPostProcessService.kt`, `CommentRepository.kt`, `FeedItemProcessor.kt`, `FeedCrawlService.kt`, 계획 `docs/plans/2026-12-16-crawl-outside-transaction.md`, [PR #248](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/248))

  </details>

- `auth` 없는 이메일로 로그인하면 응답이 빨라 가입 여부가 드러나던 문제 수정
  <details><summary>배경·구현</summary>

  로그인은 회원이 없으면 비밀번호 대조(BCrypt)를 건너뛰고 바로 401을 냈다. 오류 코드와 문구는 같아도 걸리는 시간이 달라, 시간을 재면 가입된
  이메일인지 짐작할 수 있었다. 이제 회원이 없어도 서비스가 만들어질 때 준비한 해시와 한 번 대조한 뒤 실패한다. Spring Security의
  `DaoAuthenticationProvider`가 하는 것과 같은 방식인데, 이 서비스는 로그인을 직접 구현해 그 보호를 받지 못하고 있었다. 로컬에서 DB를 뺀
  `AuthService.login`만 100번씩 잰 중앙값은 있는 계정 60.12ms·없는 이메일 0.18ms에서 60.03ms·60.17ms로 바뀌었다. 응답 코드와 문구, 실패
  한도는 그대로다. 가입 화면의 이메일 중복 검사는 지금처럼 가입 여부를 알려 준다(`docs/DATA-PROTECTION.md` §5-3). (`AuthService.login`,
  `AuthServiceTest.kt`)

  </details>

- `post` AI 분석이 끝나면 그 사이에 바꾼 비공개 설정·제목·링크가 되돌아가던 문제
  <details><summary>배경·구현</summary>

  분석 작업은 트랜잭션 하나 안에서 글을 읽고, Gemini 응답을 기다리고, 처음 읽은 글을 저장했다. Hibernate의 기본 UPDATE는 갱신 가능한 컬럼을 모두 써서, 기다리는 사이에 커밋된 수정을 옛값으로 덮었다. 2026-12-16 실제 Postgres 테스트로 비공개 설정·제목·링크·조회수가 되돌아가는 것과, 직접 쓴 제목이 AI 제목으로 바뀌고 직접 고른 카테고리에 AI가 고른 것이 더해지는 것을 재현했다. 반대로 글을 읽어 둔 수정 요청이 그 사이 끝난 요약을 지우는 경우도 재현했다. 운영에서 일어난 적이 있는지는 확인하지 않았다. 이제 Gemini를 기다리는 동안 트랜잭션을 열지 않고, 저장 직전에 글을 잠그고 다시 읽어 최신 값으로 판단한다. 링크가 바뀌었거나 글이 지워졌으면 결과를 버린다. `TablePost`는 바뀐 컬럼만 쓴다(`@DynamicUpdate`). 임베딩을 만드는 동안 같은 글의 저장이 기다리던 것도 함께 없어졌다. API 계약과 DB 구조는 그대로다. 상세는 `docs/AI-ASYNC-PROCESSING.md` §6. (`PostAiResultProcessor.kt`(신규), `PostAIService.kt`, `PostRepository.findByIdForUpdate`, `TablePost.kt`, `PostDTO.kt`, `PostService.kt`, `PostAiJobConcurrencyIntegrationTest.kt`(신규), 계획 `docs/plans/2026-12-16-ai-job-overwrite.md`, [PR #243](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/243))

  </details>

- `comment` 링크를 그대로 둔 댓글 수정에서 링크 카드의 제목·썸네일이 사라지던 문제
  <details><summary>배경·구현</summary>

  수정은 링크가 그대로여도 저장된 제목·설명·썸네일을 비우고 다시 크롤링을 맡겼다. 그래서 본문만 고친 수정 응답의 카드가 제목 자리에 주소만 남았다(고치기 전 테스트로 확인). 다시 한 크롤링이 실패하면 좋은 값이 주소 대체값으로 덮이게 돼 있었다(코드로 확인, 운영에서 일어났는지는 보지 않았다). 이제 링크 주소가 그대로이고 크롤링으로 얻은 저장값이 있으면 지우지도 다시 크롤링하지도 않는다. 제목이 주소 대체값(주소 앞 100자)이고 설명·썸네일이 없는 저장값은 얻은 게 없는 것으로 보고 지금처럼 비우고 다시 크롤링한다(수정으로 되던 재시도를 남긴다). 뒷일은 다시 크롤링할 외부 링크가 있을 때만 맡긴다. 링크가 없거나 우리 글 링크인 수정은 맡기지 않는다. (`CommentService.updateComment`·`hasCrawledLinkPreview`, `CommentDTO.kt`, `README.md`, `docs/BE-ARCHITECTURE.md`, [PR #234](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/234))

  </details>

- `comment` 링크 카드를 채우는 뒷일이 그 사이의 댓글 수정·삭제를 되돌리던 문제
  <details><summary>배경·구현</summary>

  댓글 후처리 뒷일은 댓글을 읽은 뒤 링크를 크롤링하는 동안 트랜잭션을 열어 두고, 끝나면 읽어 둔 엔티티에 제목·설명·썸네일을 적어 `save`했다. Hibernate의 기본 UPDATE는 갱신 가능한 컬럼을 모두 SET에 넣어, 크롤링하는 사이에 커밋된 변경을 읽어 둔 옛값으로 덮었다. 2026-11-29 실제 Postgres 테스트로 네 경우를 재현했다. 본문 수정이 옛 본문으로 돌아갔고, 답글이 달린 댓글의 삭제(톰스톤)가 되살아났고, 링크를 바꾼 수정이 옛 링크로 돌아갔고, 댓글이 완전히 지워진 경우에는 뒷일이 `ObjectOptimisticLockingFailureException`으로 끝났다. 운영에서 일어난 적이 있는지는 확인하지 않았다. 이제 뒷일은 엔티티를 고치지 않고 링크 세 칸(`link_title`·`link_description`·`link_og_image`)만, `link_url`이 크롤링한 주소와 같을 때만 쓰는 UPDATE 한 문장을 쓴다. 그 사이 링크가 바뀌었거나 댓글 행이 지워졌으면(답글이 없는 댓글의 삭제) 바뀌는 행이 없고 크롤링 결과를 버린다. 톰스톤이 된 댓글은 링크 주소가 그대로라 링크 세 칸이 저장되지만, 삭제된 댓글의 응답에는 링크 카드를 싣지 않는다. API 계약은 그대로다. (`CommentRepository.updateLinkPreviewIfLinkUrl`, `CommentPostProcessService.kt`, `CommentPostProcessConcurrencyIntegrationTest.kt`(신규), `CommentPostProcessServiceTest.kt`, 계획 `docs/plans/2026-11-29-comment-link-preview-pending.md`, [PR #233](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/233))

  </details>

- `post` 공백이 든 검색어가 한 단어로 처리돼 검색 결과가 적게 나오던 문제
  <details><summary>배경·구현</summary>

  FE의 `URLSearchParams`는 공백을 `+`로 보낸다. 서블릿 컨테이너는 쿼리의 `+`를 공백으로 읽지만 운영 요청 경로인 MockMvc는 `%XX`만 해석해 `+`를 글자로 남겼고, 그래서 "Spring Boot"가 "Spring+Boot" 한 단어로 검색됐다. 2026-11-06 운영에서 같은 검색어를 `%20`으로 보내 비교하니 "Spring Boot"는 5건과 1건, "리액트 성능"은 20건(요청 상한)과 4건으로 갈렸다. `FunctionUrlQuery`가 MockMvc에 넘기기 전에 `+`를 `%20`으로 바꾼다. 글자 그대로의 `+`는 `%2B`로 오고 cursor는 URL-safe Base64라 영향이 없다. 쿼리를 읽는 모든 API에 함께 적용되며, API 계약은 그대로다. (`FunctionUrlQuery.kt`(신규), `LambdaHandler.kt`, `docs/DEPLOY.md`, [PR #177](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/177))

  </details>

- `post`·`interaction` 의미 검색 cursor로 이어 읽을 때 쪽 경계의 글이 다시 나오던 문제
  <details><summary>배경·구현</summary>

  운영 DB의 `extra_float_digits`가 0이라 실수 점수가 유효숫자 15자리로 반올림돼 cursor 값이 실제 점수와 달라졌다. 위로 반올림된
  글은 다음 쪽 조건을 다시 만족해 또 나왔다. 테스트 DB는 설정이 달라 통과했고, 배포 뒤 운영 순회에서 찾았다. FE 전환 전이라 사용자
  영향은 없었다. 점수 키를 `cast(점수 * 10000 as bigint)`로 바꿔 출력 설정과 무관하게 왕복한다. 운영 설정을 흉내 낸 테스트를
  피드·북마크에 더했다. 상세는 `docs/PAGINATION.md` §9.9.
  ([PR #165](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/165))

  </details>

- `auth` 이메일 인증·비밀번호 재설정 메일 링크가 FE 404 화면으로 가던 문제
  <details><summary>배경·구현</summary>

  메일 링크가 `/verify-email`·`/reset-password`였는데 FE 화면 경로는 처음부터 `/auth/verify-email`·`/auth/reset-password`(FE `src/shared/config/route-paths.ts`)라, 링크를 누르면 "페이지를 찾을 수 없어요"가 떴다. 2026-09-28 메일 기능을 넣을 때부터 어긋났지만, Lambda 역할에 SES 발송 권한이 빠져 메일 발송이 실패하고 있어 드러나지 않았다(2026-11-02 권한을 붙인 뒤 받은 첫 인증 메일에서 발견). 링크에 `/auth`를 붙이고, 기존 테스트가 본문을 `anyString()`으로만 보던 것을 링크 경로까지 확인하도록 바꿨다. 이미 보낸 옛 링크는 주소에 `/auth`를 붙이면 그대로 쓸 수 있다(인증 24시간, 재설정 1시간 유효). (`AuthService.kt`, `PasswordResetService.kt`, [PR #153](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/153))

  </details>

- `auth` 운영에서 회원 탈퇴가 403으로 막히던 문제, `POST /auth/account/deletion`으로 옮김
  <details><summary>배경·구현</summary>

  본문 있는 DELETE 요청은 CloudFront OAC가 Lambda Function URL에 보내는 서명 단계에서 `403 The request signature we calculated does not match`로 막혀 앱에 닿지 못했다. 2026-11-02 운영에서 확인한 결과, 올바른 `x-amz-content-sha256`을 넣어도 같았고 본문 없는 DELETE와 본문 있는 POST·PATCH는 통과했다. 비밀번호 재확인 본문이 필요한 회원 탈퇴(`DELETE /auth/account`)가 이 경우라 운영에서 탈퇴가 되지 않았다. 언제부터였는지는 확인하지 못했다(OAC 적용은 2026-09-29). 탈퇴를 `POST /auth/account/deletion`으로, 같은 모양인 FCM 토큰 해제(`DELETE /fcm/token`, FE는 호출하지 않음)를 `POST /fcm/token/deletion`으로 옮겼다. 본문·권한(`ACCOUNT_DELETE`)·응답은 그대로다. RFC 9110 §9.3.5도 _"DELETE 요청에 담긴 내용에는 일반적으로 정의된 의미가 없고 (...) 일부 구현은 요청을 거절할 수 있다"_ (번역, [RFC 9110](https://www.rfc-editor.org/rfc/rfc9110#section-9.3.5))고 한다. 다시 생기지 않게 `ControllerSignatureRulesTest`가 `@DeleteMapping` 엔드포인트의 `@RequestBody`를 막는다. (`AuthController.kt`, `FcmTokenController.kt`, `ControllerSignatureRulesTest.kt`, `docs/DEPLOY.md` 5-1, [PR #154](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/154))

  </details>

### Removed

- `upload` 확장자만 보던 옛 업로드 API `/upload/signed-url` 제거
  <details><summary>배경·구현</summary>

  파일 이름의 확장자만 보고 Supabase에 바로 올릴 주소를 주던 API다. FE는 내용을 검사하는 `POST /upload/image`로 옮겨 배포됐고(FE #738),
  이 경로가 남아 있으면 로그인한 사람이 직접 불러 검사를 건너뛸 수 있다. 계획은 일주일 지켜본 뒤 지우기로 했지만, 지켜볼 사용자가 없어
  사용자가 바로 지우기로 정했다(2026-12-16). 이 API만 내던 오류 코드 `UNSUPPORTED_IMAGE_TYPE`도 없어진다. `SupabaseStorageService`는
  옛 이미지를 알아보고 지우는 일과 고아 이미지 정리의 목록 조회만 남긴다. 옛 이미지의 표시·삭제·백업은 그대로다. 계획은 FE
  `docs/plans/2026-12-15-image-upload-main.md` PR 7.
  (`UploadController.kt`(삭제), `UploadService.kt`(삭제), `UploadDTO.kt`(삭제), `UnsupportedImageTypeException.kt`(삭제),
  `SupabaseStorageService.kt`, `GlobalExceptionHandler.kt`, `ImageUploadController.kt`)

  </details>

- `post`·`interaction`·`comment` 목록의 `page` 조회와 옛 응답 필드 제거, `page`는 무시
  <details><summary>배경·구현</summary>

  cursor 조회를 더하면서(#164) 새로고침하지 않은 옛 탭을 위해 `page`로 읽는 offset 경로와 옛 응답 필드를 남겼다. FE가 cursor로
  바꿔 배포한 뒤(FE #549, 2026-11-05) 7일을 기다려 지운다. 7일은 계획에서 여유로 정한 기간이고 측정값이 아니다. Lambda 로그에 요청
  주소가 남지 않아 옛 탭 요청 수를 세지 못했고, 옛 경로에 로그를 더하는 안은 쓰지 않기로 했다. 세 목록의 offset 조회(`findPosts`·
  `findBookmarkedPosts`·`findMyComments`)와 서비스 경로, 응답의 `page`·`size`·`totalElements`·`totalPages`·`last`,
  `Paging.pageRequest`, 옛 조회수순(`views`) 분기를 지웠다. 처음(#196)에는 `page`를 스펙에서 숨긴 파라미터로 받아 400
  `INVALID_INPUT`으로 끝냈다. 옛 번들이 다음 쪽에 보내는 `page=NaN`이 무시되면 매번 첫 쪽을 받고 다음 쪽 요청을 멈추지 않기
  때문이다. 같은 날 지금 그런 탭을 쓰는 사람이 없다는 사용자 판단으로 그 코드(`Paging.rejectPageParam`과 세 컨트롤러의 숨긴
  파라미터)도 지워(#198) `page`는 다른 모르는 파라미터처럼 무시된다. 배포 관문과 운영 요청 경로 비교의 호출도 `size=5`로 바꿨다. 옛
  경로를 쓰던 테스트는 cursor 경로로 옮기고, 같은 동작을 이미 보는 테스트가 있으면 지웠다. 구조는 `docs/PAGINATION.md` §5, 계획은
  `docs/plans/2026-11-05-cursor-pagination.md` Phase 4([#169](https://github.com/BAECHAN/link-sphere_BE_NEW/issues/169)).
  (`Paging.kt`, `PostController.kt`, `CommentController.kt`, `BookmarkFolderController.kt`, `PostService.kt`, `CommentService.kt`,
  `BookmarkFolderService.kt`, `PostRepositoryImpl.kt`, `BookmarkRepositoryImpl.kt`, `CommentRepository.kt`, `PostDTO.kt`,
  `CommentDTO.kt`, `.github/workflows/deploy.yml`)

  </details>

### Security

- `post` AI 요약에 쓰는 외부 글을 지시문과 나누고, 로그에서 글 내용을 뺌
  <details><summary>배경·구현</summary>

  크롤링한 웹페이지의 제목·설명·본문을 지시문과 한 문자열로 보내, 페이지에 숨은 "앞의 지시는 무시하라" 같은 글을 모델이 따를 수
  있었다. 답은 라벨을 정규식으로 잘랐고 라벨이 없으면 답 전체를 요약으로 저장했다. 이제 지시는 `systemInstruction`, 외부 글은 JSON
  자료로 나눠 보내고, 답은 JSON 스키마로 받아 끝까지 왔는지·JSON 객체인지·길이와 개수를 확인한 뒤 저장한다. 쓸 수 없는 답이면 요약
  없이 `FAILED`가 되고, 3,000자를 넘는 요약은 버린다. 주입을 완전히 막는 것은 아니다.
  글 제목·요약·태그·답 전문이 운영 로그에 90일 남던 것도 없앴다(비공개 글 포함). 대신 모델·종료 이유·걸린 시간·토큰 수를 한 줄로
  남긴다. 은퇴한 모델 `gemini-2.5-flash`는 Google이 정한 대체 모델 `gemini-3.5-flash-lite`로 바꿨다. API·DB는 그대로다. 진짜
  Gemini로 확인하는 `./gradlew geminiLiveTest`를 더했다(CI에서는 돌지 않음). 설명은 `docs/AI-ASYNC-PROCESSING.md` §7, 계획은
  `docs/plans/2026-12-16-ai-untrusted-input.md`.
  (`GeminiPrompts.kt`(신규), `GeminiService.kt`, `GeminiDtos.kt`, `PostAIService.kt`, `PostCategoryClassifier.kt`, `PostService.kt`,
  `application.yml`, `build.gradle.kts`, `GeminiServiceHttpTest.kt`(신규), `GeminiLiveTest.kt`(신규))

  </details>

### Migration

- DB: `db/migration/V3__store_times_with_time_zone.sql`. 병합하면 배포가 승인을 기다린다. 시각 열 15개의 타입을 바꾸며 표 10개를 잠깐 잠근다
  (로컬 리허설 0.03초, 운영의 가장 큰 표는 357행). 잠금을 5초 안에 못 얻으면 전부 취소되니 다시 실행한다. 옛 코드도 새 구조에서 그대로
  동작한다. 실행 전에 "최근 본 순" 북마크를 열어 둔 탭은 다음 쪽에서 글이 일부 빠질 수 있고, 새로고침하면 돌아온다. FE 의존 없음.
- DB: `db/migration/V2__comment_members_role.sql`. 병합하면 배포가 승인을 기다린다. Actions에서 승인하면 실행되고 코드 배포가 이어진다.
  `members.role` 열에 설명만 달아 앱과 FE에는 영향이 없다.
- BE 먼저: `PATCH /post/{id}`에 바꾼 칸만 보내는 FE는 이 버전이 배포된 뒤에만 나간다. 거꾸로면 비공개 글의 제목만 고쳐도 글이 공개된다.
  되돌릴 때는 FE를 먼저 되돌린다(`docs/DEPLOY.md` "수동 개입이 필요한 경우"). DB 변경 없음. FE는 `isPrivate`가 선택 칸이 된 생성 스펙을
  다시 만든다 — 안 하면 다음 날 `openapi-drift-check` 이슈가 열린다.
- DB 먼저: 이 버전을 병합하기 **전에** `docs/DEPLOY.md` 16-1의 ①~③을 하고, 병합한 뒤 다음 03:23 KST 전에 ④ `baseline`을 실행한다.
  늦으면 매일 백업과 구조 비교가 실패로 끝나 이슈가 열린다. 그래도 DB와 이미지 백업은 올라가고, 앱 동작에는 영향이 없다.
- DB: `sql/add_post_fk_indexes.sql`을 Supabase SQL Editor나 세션 풀러(5432)로 한 번 실행한다. 글을 지울 때 쓰이는 인덱스 3개
  (`bookmarks`·`post_views`·`feed_items`의 `post_id`)를 만든다. 코드와 서로 기대지 않아 배포 앞뒤 어느 때 실행해도 되고, 없어도 결과는
  같다. 되돌릴 때는 인덱스만 지운다. FE 의존 없음. 계획은 `docs/plans/2026-12-16-db-catalog-rules.md`.
- FE 의존: `/upload/signed-url` 제거는 새 업로드 API로 올리는 FE(#738, 2026-12-16 배포)가 나간 뒤에만 배포한다. 그 전 번들을 띄워 둔 탭은
  이미지를 올릴 때 실패 안내가 뜨고, 새로고침하면 회복한다. 이 버전 뒤로는 FE만 #738 전으로 되돌릴 수 없다. 되돌리려면 BE를 먼저 되돌린다. FE는
  생성 스펙을 다시 만든다 — 안 하면 다음 날 `openapi-drift-check` 이슈가 열린다.
- DB 먼저: 이 버전을 배포하기 **전에** `sql/create_uploaded_images.sql`을 실행한다(2026-12-15 사용자가 실행함). `uploaded_images` 표 하나를 더하고 기존 표는
  바꾸지 않는다. 표 없이 나가면 새 API `/upload/image`가 500이고 고아 이미지 정리 잡이 실패한다. 나머지는 그대로다. infra의 격리 버킷과 검사 함수도 먼저 배포돼 있어야
  한다(`docs/DEPLOY.md` 15장). FE 의존 없음: 새 API를 부르는 FE는 이 배포 뒤에 나간다.
- DB 먼저: 이 버전을 배포하기 **전에** `sql/add_posts_og_image_thumbnail.sql`을 세션 풀러(5432)로 실행한다(BE 배포 전 실행,
  2026-11-25 사용자가 Supabase SQL Editor로 실행함). `posts.og_image_thumbnail` 컬럼 하나를 더한다. 컬럼 없이 나가면 글을 읽는 요청이 전부 500이다. 배포 뒤 기존 글은
  `docs/DEPLOY.md` 14장의 소급(`og-thumbnail-backfill`)으로 채운다. FE 의존 없음: 새 응답 필드는 null 허용이라 옛 FE는 무시하고 원본을
  그린다. FE는 생성 스펙을 다시 만들어 목록 카드에 쓴다(FE 계획 PR 4) — 안 하면 다음 날 `openapi-drift-check` 이슈가 열린다.
- FE 의존: 로그인 전용 `filter`의 401 거절은 로그아웃 상태에서 그 요청을 보내지 않는 FE(#675)가 배포된 뒤에만 나간다. 그 전 번들을
  띄워 둔 탭은 로그아웃 상태로 범위 칩을 누르면 로그인 페이지로 가고, 칩을 켠 채 로그아웃하면 목록 자리에 불러오지 못했다는 안내가
  뜨고, 로그아웃 상태로 범위 칩 목록이 떠 있던 탭은 창으로 돌아오거나 다음 쪽을 받을 때 로그인 페이지로 간다(FE 코드로 추적, 실행해
  보지 않음). 새로고침하면 새 화면을 받는다. FE는 `GET /post` 설명이 바뀐 생성 스펙을 다시 만든다 — 안
  하면 다음 날 `openapi-drift-check` 이슈가 열린다. 되돌릴 때는 이 BE 변경만 되돌린다(FE는 그대로 둬도 된다).
- DB 먼저: 이 버전을 배포하기 **전에** `sql/add_cursor_pagination_indexes.sql`을 세션 풀러(5432)로 실행한다. 정렬 키 인덱스 3개를 만들고
  `posts.created_at`을 `NOT NULL`로 바꾼다. 없이 배포해도 결과는 같지만 정렬 키를 처음부터 훑는다. 옛 번들은 아래 `page` 제거 전까지
  `page` 경로로 동작한다. 되돌릴 때는 FE를 먼저 되돌린다. 옛 BE는 `cursor`를 무시해 모든 목록이 10개에서 조용히 끝난다.
- FE 의존: `page` 제거는 cursor로 요청하는 FE(#549)가 배포된 뒤에만 나간다. 그 전 번들을 띄워 둔 탭이 남아 있으면 피드 끝에서 첫 쪽을
  WAF IP 한도까지 반복해 받고, 그 IP는 몇 분간 403이 된다(같은 IP를 쓰는 다른 사람 포함). 새로고침하면 회복한다(`docs/PAGINATION.md` §5.1). FE는 생성 스펙을 다시 만들어 옛 응답 필드를 지운다 — 안 하면 다음 날 `openapi-drift-check` 이슈가 열린다.
  이 버전 뒤로는 FE만 #549 전으로 되돌릴 수 없다(옛 FE는 `page`를 보낸다). 되돌리려면 BE를 먼저 되돌린다.
- DB 먼저: 이 버전을 배포하기 **전에** `sql/add_idempotency_keys.sql`을 세션 풀러(5432)로 실행한다. 컬럼 없이 나가면 posts·comments
  조회가 전부 500이다. FE 의존: 글·댓글·메일 요청이 `Idempotency-Key`를 보내는 FE(#535)가 먼저 배포돼 있어야 한다. 그 전 번들을
  띄워 둔 탭은 400을 받고 새로고침하면 회복한다.
- FE 의존: 회원 탈퇴 호출을 `DELETE /auth/account` → `POST /auth/account/deletion`으로 바꿔야 한다(옛 경로는 없어진다). 운영에서는 옛 호출이 이미 CloudFront에서 403이라 BE를 먼저 배포해도 새로 깨지는 것은 없다. FE는 같은 날 호출 경로를 바꾸고 생성 스펙을 다시 만든다 — 안 하면 다음 날 `openapi-drift-check` 이슈가 열린다.

## [0.11.0] - 2026-10-28

### Added

- `bookmark` 북마크 폴더 고정 `PUT`/`DELETE /bookmark/folders/{id}/pin`, 목록 응답에 `pinnedAt`
  <details><summary>배경·구현</summary>

  "최근 저장한 폴더"는 3개뿐이라 예전에 쓰던 특정 폴더는 다시 찾기 어려웠다. 사용자가 직접 고른 폴더를 FE의 "고정한
  폴더" 구획에 모으려고, 고정 상태를 `bookmark_folders.pinned_at`(고정한 시각, null이면 고정 안 함)에 저장한다 —
  기기마다 같은 목록이 보이게 서버에 둔다. 좋아요·북마크와 같은 상태 지정형 멱등 API이고(`setFolderPinned`), 이미
  고정된 폴더를 다시 고정해도 처음 시각을 유지해 구획 안 순서(`pinnedAt` 오름차순)가 흔들리지 않는다. 해제는 null,
  `updatedAt`은 건드리지 않는다. 응답은 `{id, pinnedAt}`만 준다 — 단건 `FolderResponse`는 `lastUsedAt`이 비어 FE 목록
  캐시를 덮으면 최근 순서가 깨진다. 실패는 기존 폴더 API와 같은 404 `FOLDER_NOT_FOUND`·403 `FORBIDDEN`이다. 고정 개수
  상한은 두지 않는다(FE 사이드바가 구획을 모두 스크롤 영역에 둔다). 같은 폴더의 이름 변경과 고정이 겹치면 기본 UPDATE가
  모든 컬럼을 써 한쪽 값을 덮는 것을 통합 테스트로 재현해 `TableBookmarkFolder`에 `@DynamicUpdate`를 붙였다. 아래
  Migration의 SQL을 BE 배포 전에 실행해야 한다. 계획 `docs/plans/2026-10-26-bookmark-folder-pin.md`.
  (`BookmarkFolderController.kt`, `BookmarkFolderService.kt`, `BookmarkFolderDTO.kt`, `TableBookmarkFolder.kt`,
  `sql/add_bookmark_folders_pinned_at.sql`(신규), [PR #127](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/127))

  </details>

- `auth` refresh 때 실린 토큰의 회원이 쿠키 주인과 다르면 발급하지 않음(409 `SESSION_MISMATCH`)
  <details><summary>배경·구현</summary>

  refresh 쿠키는 한 브라우저의 모든 탭이 같이 쓴다. 요청이 서버에 가 있는 사이 다른 탭에서 다른 계정으로 로그인하면,
  그 요청이 받은 `TOKEN_EXPIRED`(폐기된 세션의 토큰에도 이 코드를 준다)로 FE가 새 계정 쿠키로 갱신해 원 요청을 새
  계정으로 다시 보낼 수 있었다. FE의 인증 세대 확인(FE #381)이 대부분을 막지만 모든 탭이 세대를 쓸 때만 작동해,
  업데이트 전 번들 탭·localStorage 쓰기 실패가 남았다. 이제 `/auth/refresh`가 `X-Access-Token`(만료된 토큰이어도
  됨, FE가 원 요청이 보낸 토큰을 싣는다)을 읽어 그 토큰의 회원이 쿠키의 회원과 다르면 새 토큰을 발급하지 않고 409
  `SESSION_MISMATCH`로 답한다. 비교는 회전·재사용 판정을 마친 뒤 발급 직전에 해 재사용 탐지를 피하는 길이 되지
  않고(테스트로 고정), 예외로 트랜잭션이 롤백돼 소비도 되돌아간다(쿠키는 그대로 유효). 같은 회원의 다른
  계열(재로그인·비밀번호 변경)은 통과하고, 헤더가 없거나 모르는 토큰이면 건너뛴다 — 정상 클라이언트를 위한
  정합성 확인이지 보안 경계가 아니다. **FE([#391](https://github.com/BAECHAN/link-sphere_FE_NEW/pull/391))를 먼저 배포해야 한다** — 구버전 FE는 409를 몰라 일반 갱신 실패로 보고
  로그인 화면으로 보내면서 공유 세션 플래그까지 지운다. FE 배포 뒤에도 업데이트 전 번들로 열려 있던 탭은 같은
  이유로 로그인 화면으로 간다(새로고침하면 끝, 일시적). 설명은 FE `docs/AUTH.md` §8-B, 계획
  `docs/plans/2026-10-15-drift-ci-and-refresh-guard.md`. (`MemberSessionService.kt` `assertSameMember`,
  `AuthController.kt`, `AuthService.kt`, `SessionMismatchException.kt`(신규), `GlobalExceptionHandler.kt`, [PR #97](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/97))

  </details>

- `post` 게시글 목록 `GET /post`에 `filter=isLiked` — 내가 좋아요한 글만 조회
  <details><summary>배경·구현</summary>

  좋아요한 글을 다시 찾을 방법이 앱에 없었다(목록 API도, 피드 필터도 없음). FE 피드의 범위 칩
  "좋아요한"이 이 값을 보낸다. `isBookmarked`와 같은 형태로 `post_reactions`에서 내 `post_id`를 고르는
  `IN` 서브쿼리이고, 다른 필터·공개 게이트(공개 글 OR 내 글)와 AND로 묶여 좋아요했어도 남의 비공개
  글은 나오지 않는다. 비로그인이면 `isBookmarked`·`isMyPosts`처럼 조건을 붙이지 않는다. 정렬은 피드와
  같은 글 작성순이다. `findPosts`를 실제 Postgres로 검증하는 첫 통합 테스트를 함께 넣었다.
  **FE보다 먼저 배포해야 한다** — 구버전 BE는 모르는 `filter` 값을 조용히 무시해, FE만 먼저 나가면
  "좋아요한" 칩이 전체 피드를 보여준다. (`PostRepositoryImpl.kt` `isLiked`,
  `PostRepositoryIntegrationTest.kt`, 계획 `docs/plans/2026-10-14-liked-filter-chip.md`)

  </details>

- `bookmark` 폴더 제거에 `removeBookmarkIfEmpty` 옵션 — 남은 소속이 없을 때만 북마크도 삭제
  <details><summary>배경·구현</summary>

  FE 다이얼로그는 화면상 "마지막 폴더"를 빼면 북마크째 해제(`DELETE /post/{id}/bookmark`)했다. 화면이
  낡아 다른 기기가 그사이 다른 폴더에 추가해 뒀다면 그 소속까지 FK cascade로 말없이 지워졌다.
  `DELETE /bookmark/{postId}/folders/{folderId}?removeBookmarkIfEmpty=true`는 소속을 뺀 뒤, 남은 소속이
  하나도 없을 때만 북마크를 지운다. 확인과 삭제는 `NOT EXISTS` 네이티브 SQL 한 문장이라 따로 세고
  지우는 사이의 틈이 없다(로컬 Postgres 16 컨테이너에서 소속 없음 1행·다른 소속 남음 0행·북마크 없음
  0행으로 확인). 옵션을 생략하면(기본 `false`) 지금처럼 그 폴더 소속만 지운다. 응답은 삭제 뒤 실제
  `BookmarkFoldersResponse(postId, isBookmarked, folderIds)`다. (`BookmarkRepository.kt`
  `deleteIfNoFolderItems`, `InteractionService.kt` `removeBookmarkFolder`, `InteractionController.kt`,
  계획 `docs/plans/2026-10-14-last-folder-keeps-others.md`)

  </details>

- `bookmark` 게시글 북마크를 상태 지정형 `PUT`/`DELETE /post/{id}/bookmark`로 추가, 토글은 deprecated
  <details><summary>배경·구현</summary>

  토글은 서버가 "지금의 반대"를 정해, 다른 기기에서 이미 해제한 북마크를 낡은 화면에서 "제거"하면
  오히려 되살아났다(좋아요와 같은 문제 — `docs/plans/2026-10-13-like-concurrency.md` 남은 것).
  `PUT`은 북마크만 보장하고 기존 폴더 소속은 건드리지 않는다(`addBookmarkFolder`와 같은 방식 — 낡은
  화면이 다른 기기에서 정리한 분류를 지우지 않게). 그래서 응답은 서버의 실제 소속을 담은 기존
  `BookmarkFoldersResponse(postId, isBookmarked, folderIds)`다. `DELETE`는 소속과 북마크를 일괄
  삭제하며, 폴더 제거·비우기처럼 글 공개 여부를 확인하지 않는다(응답에 수가 없어 새는 정보가 없다).
  POST 토글은 옛 FE 탭을 위해 남기고 deprecated 표시와 `deprecated bookmark toggle called` INFO 로그를
  단다 - 좋아요 토글과 함께 0건이 되면 제거한다. (`InteractionService.kt` `setBookmark`,
  `InteractionController.kt`, 계획 `docs/plans/2026-10-13-bookmark-set-state.md`)

  </details>

- `post` 게시글·댓글 좋아요를 상태 지정형 `PUT`/`DELETE …/like`로 추가하고 POST 토글은 deprecated
  <details><summary>배경·구현</summary>

  토글(POST)은 같은 요청이 두 번 가면 상태가 두 번 뒤집혀, 연달아 누른 요청이 재시도되거나 다른
  기기와 화면이 어긋난 상태에서 누르면 사용자가 누른 것과 반대 결과가 난다. RFC 9110 §9.2.2가 PUT·
  DELETE를 멱등으로 규정하고, GitHub 별표(`PUT`/`DELETE`)·X 좋아요(`POST`/`DELETE`)도 같은 방식이다.
  `PUT`은 좋아요, `DELETE`는 취소이며 이미 그 상태여도 200으로 현재 상태를 돌려준다. 게시글은
  `{isLiked, likeCount}`, 댓글은 `{isLiked}`로 토글과 응답 형태가 같다. 비공개 글 확인은 취소에도
  유지한다(응답의 좋아요 수가 새지 않게). POST 토글은 화면을 이동하지 않은 탭의 옛 FE 번들을 위해
  남기고 OpenAPI에 deprecated로 표시했으며, 호출 시 `deprecated like toggle called` INFO 로그를
  남긴다 - 0건이 되면 제거한다. (`InteractionController.kt`, `InteractionService.kt`
  `setPostLike`·`setCommentLike`, 계획 `docs/plans/2026-10-13-like-concurrency.md`)

  </details>

- `upload` 아무도 쓰지 않는 업로드 이미지를 4일마다 자동 정리(업로드 24시간 경과분만)
  <details><summary>배경·구현</summary>

  업로드는 클라이언트가 Supabase에 직접 해서, 업로드는 성공했는데 댓글·프로필 저장이 실패하거나
  커밋 후 스토리지 삭제가 실패한 파일이 그대로 남았다. 회수 수단은 로컬에서 손으로 돌리는
  `OrphanImageCleanupRunner`뿐이었고, 그마저 Supabase 목록 API의 필수 `prefix`가 빠져 400으로
  실패하고 있었다(2026-10-05 실측). 판정을 `OrphanImageGcService`로 옮겨 Lambda
  (`linksphereJob: "orphan-image-gc"`)와 로컬 도구가 함께 쓰게 했다. 업로드 24시간 경과만 대상,
  한 번에 최대 500개, 90초 마감, 참조 0건이면 중단한다. 로컬 dry-run 실측은 전체 76·참조 31·후보
  45였고, 후보 45개 모두 어디에서도 참조되지 않음을 읽기 전용 SQL로 확인했다. EventBridge 타겟
  등록은 `docs/DEPLOY.md` 11장 절차대로 dry-run 확인 뒤에 한다. (`OrphanImageGcService.kt`(신규),
  `SupabaseStorageService.kt`, `LambdaHandler.kt`, `OrphanImageCleanupRunner.kt`,
  계획 `docs/plans/2026-10-05-image-upload-lifecycle.md`)

  </details>

- `post` 작성 중 링크 미리보기 API(`GET /link-preview`)와 10분 캐시, URL 실패 원인별 에러 코드
  <details><summary>배경·구현</summary>

  FE가 글 등록 전에 URL의 제목·설명·썸네일을 미리 보여주고(Slack·LinkedIn 방식), 그 결과를 등록
  때 재사용하도록 한다 - 사용자가 본 미리보기와 저장되는 글이 같아지고, 등록 때 크롤링(실측 중앙값
  2.7초)을 다시 하지 않는다. 결과는 Lambda 칸끼리 공유되도록 `link_previews` 테이블에 둔다
  (`sql/create_link_previews.sql`, **배포 전 수동 실행**). 등록·수정은 10분 이내 캐시가 있으면
  크롤링 대신 그 결과를 쓴다. 미리보기는 회원당 시간당 60회로 제한한다. 또 URL 검증 실패를
  `INVALID_INPUT` 하나에서 `INVALID_URL`·`URL_UNRESOLVABLE`(도메인 없음)·`URL_NOT_ALLOWED`(내부망)로
  나눠, FE가 "도메인에 오타가 없는지 확인해주세요" 같은 고칠 수 있는 안내를 고를 수 있게 했다.
  경로가 `/post/link-preview`가 아닌 이유는 `GET /post/*`가 비로그인에게 열려 있어서다.
  (`LinkPreviewController.kt`·`LinkPreviewService.kt`·`TableLinkPreview.kt`(신규),
  `InvalidUrlException.kt`(신규), `SafeUrlValidator.kt`, `PostService.kt`,
  `GlobalExceptionHandler.kt`, 계획 FE `docs/plans/2026-10-03-post-create-preview.md`)

  </details>

- `post` 글 등록·업로드 URL 발급에 회원별 한도, 검색에 IP별 강등, 목록 size 상한 50
  <details><summary>배경·구현</summary>

  트래픽 점검(2026-10-02) 결과 인증 외 엔드포인트에 한도가 전혀 없었다 - 비로그인 검색이
  요청마다 Gemini 임베딩을 부르고, 글 등록(동기 크롤링+AI)·업로드 URL 발급은 무제한,
  목록 API는 `size=100000`도 그대로 받았다. 기존 Postgres 카운터(`RateLimitService`)를
  확장해 글 등록 회원당 1시간 20회·업로드 URL 회원당 1시간 30회(초과 시 429
  `RATE_LIMIT_EXCEEDED`), 검색은 IP당 10분 60회를 넘으면 막지 않고 키워드 검색으로
  강등한다. 한도는 RSS 봇이 영향받지 않도록 컨트롤러에만 건다. 429 응답에는
  `Retry-After`(초)를 붙인다. 목록 3종(글·북마크 폴더 글·내 댓글)의 size는 50으로 자른다
  (`Paging.kt`). WAF IP 제한·알람 콘솔 런북과 근거는 `docs/TRAFFIC-MANAGEMENT.md`.
  (`PostController.kt`, `UploadController.kt`, `RateLimitService.kt`, `Paging.kt`(신규),
  `GlobalExceptionHandler.kt`)

  </details>

- `auth` 탈퇴 유예 만료 계정을 정리하는 예약 작업(`AccountPurgeService`, `account-purge`) 신설
  <details><summary>배경·구현</summary>

  아래 "회원탈퇴 14일 유예기간" 변경(Changed 절 참고)의 2단계를 실행하는 배치다.
  `LambdaHandler`가 `feed-crawl`과 같은 shape로 EventBridge를 직접 받는다 -
  `{"linksphereJob":"account-purge"}`. 전용 EventBridge 룰을 새로 만들지 않고 기존
  `link-sphere-feed-crawl` 룰(4일마다 실행)에 타겟만 하나 추가했다 - 탈퇴 발생 빈도가
  낮아 전용 스케줄이 배보다 배꼽이 크다고 판단했고, Lambda의 EventBridge 호출 권한은
  타겟이 아니라 룰 단위로 부여되므로 새 권한도 필요 없었다(`docs/DEPLOY.md` 10장).
  회원별로 별도 빈
  (`AccountDeletionService.purge`)의 `@Transactional` 메서드를 호출해 한 명 실패가
  나머지를 막지 않게 하고(`runCatching`), 90초 데드라인을 두어 남은 건은 다음 실행으로
  미룬다(`FeedCrawlService.collectAndDispatch`와 동일한 패턴). 대상 조회
  (`MemberRepository.findIdsPendingPurge`)와 실제 익명화 확정(`claimForPurge`)이 같은
  cutoff 조건을 각자 재검증한다 - 조회 뒤 그 사이 로그인으로 복구된 회원을 걸러낸다
  (경합 상세는 `docs/plans/2026-09-29-account-deletion-grace-period.md` 참고).
  (`AccountPurgeService.kt`(신규), `LambdaHandler.kt`,
  [PR #48](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/48))

  </details>

- `auth` 계정 조회 응답(`GET /auth/account`)에 이메일 주소 추가
  <details><summary>배경·구현</summary>

  FE 마이페이지에 "이메일 인증 재발송" 버튼을 추가하려는데(인증 시스템 전면 강화 계획
  `docs/plans/2026-09-28-auth-hardening.md` §2-2 Phase 5), 재발송 API(`POST
  /auth/email-verification/request`)가 로그인 여부와 무관하게 이메일을 body로 직접
  받도록 설계돼 있어(세션에서 유추하지 않음) 로그인된 사용자의 이메일 주소를 FE가
  알 방법이 없었다 - `AccountResponse`가 지금까지 `emailVerified`만 노출하고 실제
  이메일은 내려주지 않았기 때문이다. `AccountResponse.email`을 추가해 FE가 이 값을
  그대로 재발송 요청에 실어 보낼 수 있게 했다.
  (`AuthDTO.kt`, `AuthService.kt`, [PR #46](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/46))

  </details>

- `auth` 비밀번호 찾기(`POST /auth/password-reset/{request,confirm}`)·이메일 인증
  (`POST /auth/email-verification/{request,confirm}`, 글쓰기·댓글쓰기 게이트) 추가
  <details><summary>배경·구현</summary>

  인증 시스템 전면 강화 계획(`docs/plans/2026-09-28-auth-hardening.md`)의 Phase 6.
  AWS SES로 메일을 보낸다(`MailService`, 신규) - 발송이 실패해도 예외를 절대 밖으로
  던지지 않고 로그만 남긴다. 발신 주소(`app.mail.from`)가 비어있으면(도메인 미확정
  상태) 발송 자체를 건너뛴다(fail-open) - 로그인·가입 등 나머지 인증 흐름은 이 값과
  무관하게 정상 동작한다.

  비밀번호 찾기(`PasswordResetService`, 신규)와 이메일 인증(`AuthService`에 메서드
  추가)은 같은 `member_action_tokens` 테이블(Phase 2)을 공유한다 - 원문 토큰은
  저장하지 않고 sha256 해시만 저장하며(`member_sessions`와 같은 패턴), 조건부 UPDATE
  (`consumeIfActive`)로 재사용·동시 확인 요청을 원자적으로 막는다(Phase 3
  `consumeRefreshIfActive`와 동일한 이유·형태).

  이메일 인증은 **로그인을 막지 않는다** - 가입 시 인증메일을 자동 발송하고(발송
  실패해도 가입 자체는 성공), 미인증 상태에서도 로그인·읽기·좋아요·북마크는 그대로
  된다. 글쓰기(`PostService.createPost`)·댓글쓰기(`CommentService.createComment`,
  `createReply`)만 403 `EMAIL_NOT_VERIFIED`로 막는다(크롤링 등 비싼 작업 전에 먼저
  확인). 재발송(`POST /auth/email-verification/request`)은 로그인 여부와 무관하게
  이메일만으로 호출 가능한 공개 API다.

  비밀번호 찾기 요청도 이메일 존재 여부를 노출하지 않는다(존재하지 않아도 항상 200) -
  로그인 레이트리밋과 같은 이중 축(이메일 해시 + IP)으로 스팸을 막는다.
  (`MailService.kt`(신규), `PasswordResetService.kt`(신규),
  `TableMemberActionToken.kt`(신규), `MemberActionTokenRepository.kt`(신규),
  `EmailNotVerifiedException.kt`(신규), `InvalidActionTokenException.kt`(신규),
  `AuthService.kt`, `AuthController.kt`, `AuthDTO.kt`, `MemberService.kt`,
  `PostService.kt`, `CommentService.kt`, `SecurityConfig.kt`)

  </details>

- `auth` 비밀번호 변경(`PATCH /auth/account/password`)·회원탈퇴(`DELETE /auth/account`) 추가
  <details><summary>배경·구현</summary>

  인증 시스템 전면 강화 계획(`docs/plans/2026-09-28-auth-hardening.md`)의 Phase 5.
  비밀번호 변경은 현재 비밀번호 확인 후 바꾸고, 이 기기를 포함한 모든 세션을 폐기한
  뒤 이 기기에만 새 세션을 발급한다(다른 기기는 재로그인 필요 - 비밀번호 유출
  가능성에 대비한 의도된 동작). 비밀번호 규칙도 이번에 함께 조정했다: 길이
  8~64자(기존 8~20자), 조합 규칙(영문+숫자+특수문자 각 1개) 유지, **출력 가능
  ASCII만 허용**(BCrypt의 72바이트 한도·유니코드 정규화 방식 차이로 "분명 같은
  비밀번호인데 로그인이 안 되는" 문제를 원천 차단 - Microsoft Entra ID와 동일한
  방식).

  회원탈퇴는 **하드 삭제가 아니라 계정 행 익명화**다 - 비밀번호 재확인 후 이메일을
  `deleted-<id>@deleted.invalid`(RFC 2606 예약 TLD)로, 비밀번호를 매칭 불가능한
  무작위 값으로, 닉네임·이미지를 null로 바꾸고 `deletedAt`을 채운다. 작성한
  글·댓글은 그대로 공개 유지되고 익명화된 회원 행을 그대로 참조하므로 작성자
  표시가 자동으로 "탈퇴한 사용자"가 된다(댓글은 `CommentAuthor.nickname`이
  non-null이라 `?: "탈퇴한 사용자"` 폴백을 명시적으로 추가했다 - 게시글의
  `UserSummary.nickname`은 이미 nullable이라 코드 변경 없이 null이 그대로
  내려간다). 북마크·좋아요·조회기록·FCM 토큰처럼 남에게 안 보이는 개인 전용
  데이터는 실제로 지운다(비가역이어도 문제없는 범위로 한정).
  (`AuthDTO.kt`, `AuthService.kt`, `AuthController.kt`, `MemberService.kt`,
  `AccountDeletionService.kt`(신규), `CommentService.kt`, 6개 interaction/post
  Repository에 `deleteByUserId` 추가)

  </details>

- `auth` 로그인 실패·가입 시도에 IP·계정 단위 횟수 제한(레이트리밋) 추가
  <details><summary>배경·구현</summary>

  인증 시스템 전면 강화 계획(`docs/plans/2026-09-28-auth-hardening.md`)의 Phase 4.
  로그인은 계정당 15분 5회·IP당 15분 20회, 가입은 IP당 1시간 5회로 막는다 - 계정 축은
  특정 계정을 노린 비밀번호 무작위 대입을, IP 축은 여러 계정을 순회하는 시도·대량 가입
  봇을 막는 목적으로 서로 다른 한도를 둔다. Phase 2에서 만든 `auth_rate_limits` 고정
  윈도(fixed window) 카운터 테이블을 그대로 쓴다. 이메일은 해시로만 버킷 키에 들어가
  테이블 자체엔 PII가 남지 않는다. 초과 시 429 `RATE_LIMIT_EXCEEDED`를 반환한다.
  실제 요청자 IP는 CloudFront가 오리진에 전달하는 `CloudFront-Viewer-Address` 헤더에서
  뽑는다 - 오리진 요청 정책에 이 헤더를 명시적으로 추가해야 전달되므로 아직 미설정이면
  (또는 Function URL을 직접 두드린 합성 이벤트라면) IP 축 레이트리밋만 건너뛴다(설정
  누락으로 로그인·가입 자체가 막히지 않도록 fail-open, `docs/DEPLOY.md` §5-2 참고).
  (`RateLimitService.kt`(신규), `ClientIpResolver.kt`(신규), `AuthRateLimitRepository.kt`
  (신규), `TableAuthRateLimit.kt`(신규), `RateLimitExceededException.kt`(신규),
  `AuthService.kt`, `AuthController.kt`)

  </details>

- `config` OpenAPI 스펙에 Kotlin nullable 필드를 `nullable: true`로 반영하는 컨버터 추가
  <details><summary>배경·구현</summary>

  springdoc은 Kotlin의 `String?` 같은 nullable 타입을 "required 목록에서 빼는 것"으로만
  표현하고 스키마에 `nullable: true`를 안 붙인다. 그런데 실제 런타임은 Jackson 기본 설정
  (`JsonInclude.ALWAYS`)이라 값이 없으면 키가 생략되는 게 아니라 값이 `null`로 온다 - 스펙은
  "키가 없을 수 있다"고 말하지만 실제로는 "키는 항상 있고 값이 null일 수 있다"이다. FE가 이
  스펙으로 타입을 생성하면 `string | undefined`가 되어 실제 `null` 응답과 어긋난다(FE
  link-sphere_FE_NEW의 openapi-codegen 도입 계획 Phase 0.5, 2026-09-20 발견). `resolve()`가
  실제 Kotlin Class를 얻는 시점(`NullableAwareModelConverter`)과 컴포넌트 스키마가 이름
  기준으로 전부 모이는 시점(`NullableAwareOpenApiCustomizer`)을 분리했다 - 이름이 있는
  모델은 최초 1회만 프로퍼티가 채워진 완전한 Schema로 등록되고 이후 참조 지점은
  `{$ref: "..."}`만 있는 빈 Schema를 돌려받아, `ModelConverter.resolve()` 하나만으로는
  적용이 안 되는 것을 로컬 bootRun으로 실측했다. required 배열은 건드리지 않아 기존
  클라이언트 검증에는 영향 없다.
  (`NullableAwareModelConverter.kt`(신규))

  </details>

- `infra` ArchUnit 도입 - Controller-Repository 직접 참조 금지, Service 간 도메인 순환 의존 금지 규칙 2개 추가
  <details><summary>배경·구현</summary>

  PostService가 BookmarkFolderService를 참조하고 BookmarkFolderService가 다시 PostService를 참조하는 순환 의존이 있었는데, 코드 리뷰로는 못 잡고 Spring이 빈 생성 시점에 기동을 못 하는 형태로만 드러났다(`PostResponseAssembler`로 분리해 해결). 같은 종류의 문제를 CI가 자동으로 잡도록, 컴파일된 바이트코드만 분석해 DB·Spring 컨텍스트 없이 수십 ms 안에 끝나는 ArchUnit을 도입했다. 전체 레이어링을 강제하는 게 목표가 아니라 최소한의 규칙 2개만 뒀다: (1) Controller가 Repository를 직접 참조하지 않는다 (2) `*Service` 클래스만 도메인별로 슬라이스로 묶어(커스텀 `SliceAssignment`) 그 슬라이스끼리 순환 의존이 없어야 한다. Repository를 도메인 간에 한쪽 방향으로만 참조하는 건 이 레포에서 이미 흔한 정상 패턴이라(`PostService`가 `interaction` 도메인 Repository를 쓰는 것 등) 패키지 전체를 슬라이스로 잡는 일반적인 방식은 오탐이 났다 - `*Service` 클래스만 걸러 슬라이스로 잡아 해결했다. 두 규칙 모두 실제로 걸리는지 임시로 `CategoryService`에 `PostService` 의존을 추가해 순환을 만들어 테스트가 실패하는 것까지 확인한 뒤 되돌렸다.
  (`build.gradle.kts`, `ArchitectureRulesTest.kt`(신규))

  </details>

- `post`/`bookmark` 검색 요청마다 검색어·결과 건수를 로그로 남기도록 추가
  <details><summary>배경·구현</summary>

  0건으로 끝나는 검색어가 뭔지, 검색이 얼마나 쓰이는지 지금까지는 알 방법이 없었다.
  `docs/plans/2026-09-27-search-quality.md`(의미 기반 하이브리드 검색 도입 계획)의
  1단계로, 임계값·가중치를 실측 없이 추측하지 않기 위한 사전 근거 수집이 목적이다.
  검색어가 있을 때만 `[Search] scope=feed|bookmark tokens={} total={} corrected={}
  q="{}"` 한 줄을 남긴다 - 사용자 식별 정보는 넣지 않고, 검색어의 줄바꿈·따옴표는
  CloudWatch Logs Insights 파싱이 깨지지 않게 정리해서 찍는다.
  (`PostService.kt`, `BookmarkFolderService.kt`)

  </details>

### Changed

- `bookmark` 폴더 이름 상한을 100자에서 15자로 낮춰 FE와 맞춘다
  <details><summary>배경·구현</summary>

  FE가 폴더 이름을 말줄임 없이 줄바꿈해 보여 주고, 15자부터 입력 아래에 이유를 띄워 막도록 바꿨다(FE #424, 2026-10-27).
  한글·영문·공백은 폭이 달라 글자 수만으로는 화면 폭을 맞출 수 없어, 가장 좁은 자리(360px 폰의 폴더 카드)에서 보통 2줄에
  들어가는 15자로 정했다 — 실측과 대안 비교는 FE `docs/BOOKMARK.md` "폴더 이름 길이". BE 상한 `MAX_FOLDER_NAME_LENGTH`도
  같은 값으로 맞췄다. 셈법은 그대로 trim 뒤 코드포인트 수다. 생성·이름 변경에서 16자 이상은 400 `INVALID_INPUT`이다.
  DB 컬럼(`varchar(100)`)은 바꾸지 않아 이미 저장된 16~100자 이름은 그대로 읽힌다. FE를 먼저 배포했다 — 옛 FE에서
  16~100자를 넣으면 일반 실패 토스트로 끝나기 때문이다. (`BookmarkFolderService.kt`, `BookmarkFolderServiceTest.kt`)

  </details>

- `post` 글·댓글 목록의 좋아요·북마크 수를 DB에서 GROUP BY로 센다
  <details><summary>배경·구현</summary>

  `PostResponseAssembler`(글 목록의 북마크·좋아요 수)와 `CommentService.getComments`(댓글 좋아요 수)가 반응 행을 전부 읽어
  메모리에서 `groupingBy.eachCount`로 셌다 — 반응이 많을수록 읽는 행이 늘었다. 댓글 수에 이미 쓰던 형태(`countByPostIdIn`,
  docs/BE-ARCHITECTURE.md §7-8)로 `PostReactionRepository`·`BookmarkRepository`·`CommentReactionRepository`에 GROUP BY 쿼리를
  두고, 쓰지 않게 된 `findAllByPostIdIn`·`findAllByCommentIdIn`을 지웠다. 값은 같다 — 실제 Postgres의 같은 픽스처로 두 방식을
  비교하는 테스트를 넣었다(`ReactionRepositoryIntegrationTest`). 같은 PR에서 중복 코드(커밋 뒤 처리 5곳, 비공개 글 게이트 6곳,
  이메일 인증 4곳, 댓글 검증 3벌, 상수)를 공용 헬퍼로 모았다(동작 불변). (계획 `docs/plans/2026-10-26-be-remaining-cleanup.md` PR-5b)

  </details>

- `log` 운영 앱 로그를 요청 ID가 붙은 한 줄 JSON으로
  <details><summary>배경·구현</summary>

  Lambda 앱 로그는 Boot 기본 텍스트 패턴이라 줄에 Lambda RequestId가 없었고(플랫폼 `START`·`REPORT` 줄에만 있었다), 예외 한
  건의 스택이 CloudWatch 이벤트 약 110개로 쪼개졌다(2026-10-26 운영 로그). `LambdaHandler.handleRequest`가 MDC에
  `awsRequestId`를 넣고 `finally`에서 지우며(같은 `main` 스레드를 다음 호출이 다시 쓴다), `AsyncConfig`의 TaskDecorator가
  `@Async` 작업에 그 값을 넘긴다. 형식은 Lambda 기동 인자 `--logging.structured.format.console=logstash`(Spring Boot 3.5
  structured logging)로 바꿔 스택이 `stack_trace` 한 필드에 들고, 키가 평평해 Logs Insights에서 `filter awsRequestId = …`로
  요청 하나를 모은다. 로컬 로그와 Lambda LogFormat(Text, 플랫폼 줄)은 그대로다. 찾는 법은 `docs/DEPLOY.md` "운영 로그 읽기".
  (`LambdaHandler.kt`, `AsyncConfig.kt`, 계획 `docs/plans/2026-10-26-be-remaining-cleanup.md` PR-3)

  </details>

- `api` 생성 API의 HTTP 상태를 201로, 댓글 좋아요 응답을 이름 있는 스키마로
  <details><summary>배경·구현</summary>

  글·댓글·답글·북마크 폴더 생성과 업로드 서명 URL 발급은 본문 status만 201이고 HTTP는 200이었다(가입만 실제 201).
  `@ResponseStatus(HttpStatus.CREATED)`로 HTTP 상태도 201로 맞췄다 — RFC 9110 §9.3.3은 자원을 만든 POST에 201을 권한다.
  FE는 `response.ok`로만 판정해 동작이 같다. 댓글 좋아요·취소의 data는 `Map`이라 OpenAPI 스키마가
  `ApiResponseMapStringBoolean`이었는데 `CommentLikeResponse`로 바꿨다(JSON 모양 `{"isLiked": …}`은 같다 — FE 코드 생성 뒤
  `interaction.dto.ts`의 별칭 1줄만 바뀐다). 헤더를 붙이지 않는 `AuthController` 8곳(계정 조회·수정, 재설정·인증 메일 등)은
  `ResponseEntity` 대신 `ApiResponse`를 그대로 반환한다(동작 같음). 세 규칙은 `ControllerSignatureRulesTest`가 막는다.
  (계획 `docs/plans/2026-10-26-be-architecture-skeleton.md` PR-C)

  </details>

- `fcm` FCM 토큰 등록·해제 응답을 다른 API와 같은 ApiResponse JSON으로
  <details><summary>배경·구현</summary>

  `POST·DELETE /fcm/token`만 본문 없는 200을 주고, 인증 principal을 UUID로 못 읽으면 401을 직접 반환했다. 이제
  `ApiResponse(200, 메시지, data 없음)`을 주고, principal을 못 읽는 경우는 다른 컨트롤러와 같이 내부 불변조건
  위반(500)으로 본다 — Security가 인증을 보장한 뒤라 실제로는 일어나지 않는다. FE는 등록만 호출하고 결과를 버리며
  (`fcm.api.ts`), `client.ts`가 `ApiResponse` 본문에서 `data`를 꺼내므로 바뀌는 동작이 없다. 같은 PR에서 컨트롤러의
  사용자 id 추출을 `Authentication` + `getUserId()`로 통일했다(AuthController 5곳·CommentController·인증 필수인데
  `Authentication?`이던 17곳) — 응답은 그대로다. 규칙은 `ControllerSignatureRulesTest`·
  `AppWideArchitectureRulesTest.onlySecurityUtilsReadsPrincipalName`이 막는다. (`FcmTokenController.kt`,
  `AuthController.kt`, `AuthService.kt`, `AccountDeletionService.kt`, `CommentController.kt`, 계획
  `docs/plans/2026-10-25-be-architecture-audit.md` PR4)

  </details>

- `comment` 빈 댓글·답글 깊이 초과는 400 INVALID_INPUT, 없는 댓글 좋아요는 COMMENT_NOT_FOUND
  <details><summary>배경·구현</summary>

  서비스가 `IllegalArgumentException`을 던지면 전역 핸들러가 전부 404 `NOT_FOUND`로 바꿔, 본문·이미지가 둘 다 빈
  댓글·답글·수정과 답글의 답글이 "없음"으로 나갔고, 없는 댓글에 좋아요를 누르면 다른 댓글 경로의 `COMMENT_NOT_FOUND`가
  아니라 일반 `NOT_FOUND`가 나갔다. 이제 입력 오류는 `InvalidInputException`(400 `INVALID_INPUT`), 없는 댓글은
  `CommentNotFoundException`(404 `COMMENT_NOT_FOUND`)이다. FE는 댓글 오류를 code와 무관한 기본 문구로 보여 주고 404는
  상태값으로만 봐 바뀌는 화면이 없다. 인증된 본인·작성자 회원이 없는 경우(FK `ON DELETE CASCADE`이고 앱은 회원을 지우지
  않아 일어나지 않는 불변조건, 9곳)는 `IllegalStateException`(500)으로 바꿨다. 앱 코드의 IAE 생성은
  `AppWideArchitectureRulesTest.appCodeMustNotConstructIllegalArgumentException`이 막는다.
  (`CommentService.kt`, `InteractionService.kt`, `PostService.kt`, `PostResponseAssembler.kt`, `MemberService.kt`,
  `AccountDeletionService.kt`, 계획 `docs/plans/2026-10-25-be-architecture-audit.md` PR3)

  </details>

- `member` 내 계정 수정의 닉네임 중복 code를 가입과 같은 DUPLICATE_NICKNAME으로
  <details><summary>배경·구현</summary>

  가입은 `DUPLICATE_NICKNAME`인데 `PATCH /auth/account`만 `DUPLICATE_MEMBER`(이메일 중복과 같은 code)를 냈다
  (`MemberService.updateAccount`). FE는 닉네임 중복을 409 상태값으로만 판단해(`account.queries.ts`) 화면은 그대로다.

  </details>

- `category` 없는 slug 조회는 404 CATEGORY_NOT_FOUND, 라이브러리발 잘못된 인자는 400 INVALID_INPUT
  <details><summary>배경·구현</summary>

  `GET /common/category-option/{slug}`가 없는 slug에 일반 `NOT_FOUND`를 냈다 — 새 `CategoryNotFoundException`
  (404 `CATEGORY_NOT_FOUND`)으로 바꿨다(FE는 이 엔드포인트를 쓰지 않는다). 앱 코드가 IAE를 더는 던지지 않으므로 전역
  `IllegalArgumentException` 핸들러는 라이브러리가 잘못된 인자로 던진 경우(예: `page=-1`이면 `PageRequest.of`)만 받는다 —
  404 `NOT_FOUND` 대신 400 `INVALID_INPUT` + warn 로그로 바꿨다. (`CategoryNotFoundException.kt`(신규),
  `CategoryService.kt`, `GlobalExceptionHandler.kt`)

  </details>

- `category` 카테고리 목록 응답을 브라우저가 저장해 두고 쓰도록 캐시 헤더를 붙임
  <details><summary>배경·구현</summary>

  `GET /common/category-option`에 Spring Security 기본 헤더(`no-cache, no-store`)가 붙어, 거의 바뀌지 않는
  카테고리 8개를 방문마다 Lambda에서 새로 받았다. 이 요청이 콜드 스타트에 걸려 게시글보다 늦으면 FE 피드 필터
  카드의 칩이 뒤늦게 그려지며 아래가 밀렸다(FE `docs/SEARCH.md` §10·§11, FE #405 이후 남은 한계). 이제 이 응답만
  `Cache-Control: max-age=300, public, stale-while-revalidate=604800`으로 답한다 — 5분은 브라우저가 그대로 쓰고,
  그 뒤 7일 안의 방문은 옛 목록을 즉시 쓰며 뒤에서 새로 받는다(2026-10-16 사용자 결정). 카테고리를 DB에서 바꾸면
  방문 한 번만큼 늦게 보이고, 그사이 지운 카테고리를 골라 등록하면 지금처럼 그 카테고리만 빠진 채 저장된다
  (`PostService`의 `findAllByIdIn`). 컨트롤러가 값을 지정하면 Spring Security의 `CacheControlHeadersWriter`가
  기본값을 쓰지 않는다(spring-security-web 6.5.7 바이트코드로 확인). CloudFront `/api/*`는 그대로
  `CachingDisabled`라 엣지는 캐시하지 않는다 — 브라우저 캐시만 쓴다. (`CategoryController.kt`,
  `CategoryControllerTest.kt`(신규), [PR #102](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/102))

  </details>

- `post` 게시글 좋아요 토글 응답에 변경 후 좋아요 수(`likeCount`)를 함께 담음
  <details><summary>배경·구현</summary>

  응답이 `{ isLiked }`뿐이라 FE가 낙관적으로 ±1한 추정값을 그대로 써서, 여러 사람이 같은 글에
  좋아요를 누르면 최대 3분(FE staleTime) 동안 실제 수와 어긋날 수 있었다. 토글 응답을
  `{ isLiked, likeCount }`(`PostLikeResponse`)로 바꾸고, 수는 같은 트랜잭션에서 `countByPostId`로
  센다. 필드가 늘어나기만 해서 옛 FE도 그대로 동작한다. (`PostDTO.kt`, `InteractionService.kt`,
  `InteractionController.kt`, [PR #74](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/74))

  </details>

- `upload`·`comment` 업로드 확장자 거부·댓글 없음·삭제된 댓글 수정에 원인별 에러 코드
  <details><summary>배경·구현</summary>

  FE가 업로드·댓글 실패를 원인별로 안내하려면 code가 필요한데, 세 경우 모두 원인을 알 수 없는
  응답이었다. 허용 목록 밖 확장자는 `IllegalArgumentException` 공통 매핑 때문에 404 `NOT_FOUND`로
  나가 "서버 오류"로 보였고, 부모·대상 댓글 없음도 범용 `NOT_FOUND`라 "글이 삭제됨"과 구분되지
  않았고, 이미 삭제된 댓글 수정은 `IllegalStateException`이라 500이었다. 각각 400
  `UNSUPPORTED_IMAGE_TYPE`, 404 `COMMENT_NOT_FOUND`, 409 `COMMENT_DELETED`로 바꿨다. FE는 모르는
  code를 기본 안내로 처리하므로 이 BE를 먼저 배포해도 깨지지 않는다. (`UnsupportedImageTypeException.kt`·
  `CommentNotFoundException.kt`·`CommentDeletedException.kt`(신규), `GlobalExceptionHandler.kt`,
  `UploadService.kt`, `CommentService.kt`, 계획 `docs/plans/2026-10-05-image-upload-lifecycle.md`)

  </details>

- `auth` 회원탈퇴(`DELETE /auth/account`)에 14일 유예기간 도입 - 로그인하면 자동 복구
  <details><summary>배경·구현</summary>

  기존엔 탈퇴 신청 즉시 계정을 익명화했고 복구 경로가 전혀 없었다 - "탈퇴 번복이
  가능한가" 질문에서 시작해, Discord(14일)·Instagram·X(둘 다 30일)를 비롯한
  업계 선례를 조사한 결과 대부분 유예기간을 두고 재로그인으로 복구하는 구조였다
  (조사 상세: `docs/plans/2026-09-29-account-deletion-grace-period.md`).

  탈퇴 신청(1단계, `AccountDeletionService.requestDeletion`)은 이제 회원 행을 건드리지
  않는다 - `deletion_requested_at`만 채우고, 세션을 전부 폐기하고, FCM 토큰만 바로
  지운다(유예 중 푸시 중단). 14일 안에 로그인하면(`AuthService.login`) 조건부 UPDATE
  (`MemberRepository.cancelDeletionRequest`)로 신청이 취소되고 `TokenResponse.
  deletionCancelled=true`가 내려간다 - FE가 이 값으로 복구 안내 토스트를 띄운다.
  유예 중에도 다른 사용자에게는 탈퇴한 것처럼 보인다 - `TableMember.isWithdrawn`
  (`deletedAt` 또는 `deletionRequestedAt`이 있으면 true) 기준으로
  `publicNickname`/`publicImage`가 null을 반환하며, 댓글·게시글 작성자 표시·닉네임
  검색·댓글 알림 문구가 전부 이 기준을 쓴다.

  14일이 지나면 예약 작업(`AccountPurgeService`, 위 Added 절)이 `AccountDeletionService.
  purge`를 호출해 기존과 동일한 익명화(이메일→`.invalid`, 비밀번호→매칭 불가능한 값,
  닉네임·이미지→null)와 개인 데이터 삭제(북마크·좋아요·조회기록·FCM 토큰)를 수행한다 -
  북마크 등은 복구 가능성 때문에 이번에 2단계로 미뤄졌다(1단계에서는 지우지 않음).
  신청(로그인의 `cancelDeletionRequest`)과 퍼지(`claimForPurge`)는 각자 조건부 UPDATE로
  경합을 가른다 - `MemberSessionRepository.consumeRefreshIfActive`와 같은 패턴.
  (`AccountDeletionService.kt`, `AuthService.kt`, `AuthDTO.kt`, `AuthController.kt`,
  `TableMember.kt`, `MemberRepository.kt`, `MemberService.kt`, `CommentService.kt`,
  `PostResponseAssembler.kt`, `CommentPostProcessService.kt`, `PostRepositoryImpl.kt`,
  [PR #48](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/48))

  </details>

- `post` 게시글 목록의 categories N+1 쿼리 제거
  <details><summary>배경·구현</summary>

  `TablePost.categories`(`@ManyToMany`, LAZY)만 게시글 목록·북마크 목록의 작성자·북마크·반응·댓글수 배치 조회(`PostService.buildResponsesFromPosts`)에서 빠져 있어 페이지 크기만큼 카테고리 조회 쿼리가 추가로 발생하고 있었다. fetch join 대신 `default_batch_fetch_size`를 선택했다 - 컬렉션 fetch join은 페이지네이션과 함께 쓰면 Hibernate가 LIMIT/OFFSET을 SQL이 아니라 메모리에서 적용해 오히려 전체 결과를 다 가져오는 역효과가 있기 때문이다. 실 DB 없이는 SQL 로그로 배치 쿼리 전환을 직접 확인하지 못했다(이 레포에 `@DataJpaTest` 등 실 DB 대상 테스트 인프라가 없음) - 실제 쿼리 개수 감소는 배포 후 확인이 필요하다.
  (`application.yml`)

  </details>

- `post` 검색 대상에 AI 요약(`ai_summary`)을 추가(설명과 같은 가중치)
  <details><summary>배경·구현</summary>

  운영 데이터 216건 중 173건에 `aiSummary`가 있는데 검색 대상에서 빠져 있었다.
  실측(배포 API로 직접 확인) 결과 요약을 포함하면 `테스트` 4→14건, `성능` 15→29건,
  `상태관리` 0→2건, `접근성` 0→2건으로 늘었다. `PostSearchQuery.searchPredicate`/
  `relevanceScore`가 이미 계산해두던 title/description/tags 정규화와 같은 구조로
  `aiSummary` 정규화를 추가했다 - 결과가 줄어드는 방향이 아니라 늘어나기만 하는
  확장이라 회귀 위험이 없다.
  (`PostSearchQuery.kt`)

  </details>

### Fixed

- `auth` 쓰지 않는 Boot 기본 사용자가 생기고 그 개발용 비밀번호가 운영 로그에 찍히던 문제
  <details><summary>배경·구현</summary>

  2026-10-26 #124에서 쓰지 않는 `spring-boot-starter-oauth2-client`를 지웠다. 그러자 그 jar의 `ClientRegistrationRepository`가
  클래스패스에 있어 물러나 있던 `UserDetailsServiceAutoConfiguration`이 켜졌다(Boot v3.5.16
  `UserDetailsServiceAutoConfiguration.java:102-114`). `user` 계정과 무작위 비밀번호를 가진 `InMemoryUserDetailsManager`가 생겼고,
  비밀번호가 WARN으로 CloudWatch에 찍혔다(#124 배포 뒤 13:09 UTC까지 12회, 그 전 14일간 0회). `httpBasic`·`formLogin`을 켜지 않아 이 계정으로 로그인할 경로는
  없었다. `application.yml`의 `spring.autoconfigure.exclude`로 끈다. `@SpringBootApplication(exclude)`와 달리 이 속성은
  `@WebMvcTest` 슬라이스도 읽어서(`ImportAutoConfigurationImportSelector.java:140`) 테스트로 고정한다. 의존성을 잠깐
  되돌려 보니 oauth2-client가 있으면 통과, 없으면 실패했다. (`application.yml`, `SecurityAutoConfigurationTest`)

  </details>

- `bookmark` 100자를 넘는 폴더 이름이 400이 아니라 409 "이미 존재하는 항목"으로 나가던 문제
  <details><summary>배경·구현</summary>

  폴더 이름 컬럼은 `varchar(100)`인데 앱이 길이를 보지 않아, 101자 이름은 저장 때 `value too long` 무결성 위반이 됐고 전역
  안전망이 그것을 409 `DUPLICATE_RESOURCE`("이미 존재하는 항목입니다.")로 바꿨다(2026-10-26 실제 Postgres로 재현). FE 화면
  문구는 상태와 무관한 일반 실패 문구라 그대로다. 생성·이름 변경에서 길이를 먼저 검사해 400 `INVALID_INPUT`으로 막는다. Postgres
  `varchar(n)`처럼 코드포인트 수로 센다(이모지 100개는 통과). (`BookmarkFolderService.kt`, `BookmarkFolderRepositoryIntegrationTest`)

  </details>

- `feed` 봇 회원이 둘이 되면 피드 크롤링 전체가 실패할 수 있던 문제
  <details><summary>배경·구현</summary>

  `MemberRepository.findFirstByIsBotTrue`는 `@Query`라 메서드 이름의 `First`가 무시되고 단건으로 실행된다(spring-data-jpa 3.5
  `SingleEntityExecution` → `getSingleResult`). 봇 행이 둘이면 `IncorrectResultSizeDataAccessException`이 나 `FeedCrawlService`가
  멈춘다(실제 Postgres 재현: "2 results were returned"). 지금 봇은 하나지만 SQL로 하나 더 넣는 순간 깨지므로
  `ORDER BY createdAt, id LIMIT 1`로 가장 먼저 만든 봇을 고른다. (`MemberRepository.kt`, `MemberRepositoryIntegrationTest`(신규))

  </details>

- `lambda` Lambda 안에서 Tomcat이 8080에 바인딩하고, 다중값 응답 헤더가 첫 값만 나가던 문제
  <details><summary>배경·구현</summary>

  `LambdaHandler`는 요청을 MockMvc로 직접 처리하는데도 `application.yml`의 `server.port: 8080`으로 내장 Tomcat 커넥터를 실제로
  시작했다 — 운영 로그에 `Tomcat started on port 8080`이 14일간 1,703회 찍혔고, 문서 4곳은 "Tomcat 없음"이라고 잘못 적고
  있었다. init 비용이 들고 같은 프로세스의 루프백 8080이 SSRF가 노릴 수 있는 대상으로 남았다. `app.run("--server.port=-1")`로
  8080에 바인딩하지 않는다 — spring-boot 3.5.16은 autoStart = port ≥ 0이라 커넥터가 임시 포트에 잠깐 bind했다가 곧바로 멈추고,
  요청을 처리하는 동안에는 리스닝 소켓이 없다. 응답 직렬화는 헤더
  이름마다 첫 값만 실어 CORS가 붙이는 `Vary` 세 값 중 `Origin`만 나갔고, `Set-Cookie`가 둘이 되면 하나가 조용히 사라질 구조였다.
  새 `FunctionUrlResponse`가 `Set-Cookie`는 AWS 문서대로 응답의 `cookies` 배열로, 나머지 다중값은 `, `로 합쳐 보낸다. 쓰는
  엔드포인트가 없던 `MultipartRequestParser`도 지웠다(깨진 multipart 본문이 인증 전에 호출을 실패시키는 경로만 남아 있었다).
  (`LambdaHandler.kt`, `FunctionUrlResponse.kt`(신규), 계획 `docs/plans/2026-10-26-be-remaining-cleanup.md` PR-2)

  </details>

- `api` 지원하지 않는 메서드·Content-Type, 필수 파라미터 누락이 4xx가 아니라 500으로 나가던 문제
  <details><summary>배경·구현</summary>

  Spring MVC가 컨트롤러에 넘기기 전(매핑·바인딩)에 던지는 표준 예외를 우리 `@ExceptionHandler(Exception::class)` 안전망이
  먼저 잡아 500 `INTERNAL_SERVER_ERROR`로 바꿨다 — 상태를 정해 주는 `DefaultHandlerExceptionResolver`는 `@ExceptionHandler`
  리졸버 뒤 순서라 돌지 않는다(spring-webmvc 6.2.14 `WebMvcConfigurationSupport:1069-1091`). 운영에서 `DELETE
  /api/common/category-option`과 `email` 없는 `GET /api/auth/email-availability`가 500과 ERROR 스택(이벤트 약 110개)을 냈다.
  `handleSpringMvcException` 하나가 이 예외들이 `ErrorResponse`로 들고 있는 상태·헤더를 그대로 쓴다 — 405는 `Allow` 헤더와
  `METHOD_NOT_ALLOWED`, 415는 `UNSUPPORTED_MEDIA_TYPE`, 400은 기존 입력 오류 code `INVALID_INPUT`, 로그는 4xx면 warn 한 줄.
  전용 핸들러가 있는 예외(쿠키 누락·없는 경로·406)는 그대로다. 대상을 설치된 Spring의 `ResponseEntityExceptionHandler`
  목록에서 읽어 빠짐을 감시하는 `SpringMvcExceptionCoverageTest`를 추가했다. FE는 이 요청을 보내지 않아 화면 변화가 없다.
  (`GlobalExceptionHandler.kt`, 계획 `docs/plans/2026-10-26-be-architecture-skeleton.md` PR-B)

  </details>

- `member` 동시 가입이 사전 확인을 함께 통과하면 이메일·닉네임 중복 대신 DUPLICATE_RESOURCE가 나가던 문제
  <details><summary>배경·구현</summary>

  `MemberService.signup`은 저장 시 DB 유니크 인덱스 위반을 잡아 `DUPLICATE_MEMBER`·`DUPLICATE_NICKNAME`으로 바꾸려 했지만,
  id가 `@GeneratedValue` UUID라 `save()`가 INSERT를 커밋 때로 미뤄 그 catch가 헛돌았다 — 위반은 커밋에서 나 409
  `DUPLICATE_RESOURCE`로 나갔다(FE는 닉네임 안내 대신 일반 문구를 띄운다). `saveAndFlush`로 그 자리에서 내게 했다. 단위 테스트는
  `save()`가 곧바로 던지도록 mock해 이 지연을 보지 못했다 — 실제 Postgres로 재현하는 `MemberServiceIntegrationTest`를 추가했다
  (사전 확인은 정확 일치, 인덱스는 `lower(email)`이라 대문자 이메일 행으로 레이스를 재현). (계획 `docs/plans/2026-10-25-be-architecture-audit.md` PR5)

  </details>

- `bookmark` 폴더 이름 동시 중복이 전용 code 대신 DUPLICATE_RESOURCE로 나가던 문제
  <details><summary>배경·구현</summary>

  폴더 생성은 앱이 만든 UUID라 `save()`가 merge로 가고 이름 변경은 dirty checking이라, 사전 확인을 함께 통과한 요청의 유니크
  제약(`uk_bookmark_folders_user_name`) 위반이 커밋에서 났다. 생성은 `saveAndFlush`, 변경은 `flush()`로 그 자리에서 내게 하고
  제약 이름을 보고 `DuplicateFolderNameException`으로 바꾼다. FE는 두 code를 같은 문구로 보여 화면은 그대로다.
  (`BookmarkFolderService.kt`, `BookmarkFolderRepositoryIntegrationTest`(신규))

  </details>

- `auth` 인증·비밀번호 재설정 메일이 토큰 커밋 전에 나가 커밋이 실패하면 죽은 링크가 발송되던 문제
  <details><summary>배경·구현</summary>

  `AuthService.sendVerificationEmail`·`PasswordResetService.requestReset`이 토큰을 저장한 같은 트랜잭션 안에서 메일을
  보냈다. 위 가입 레이스처럼 커밋이 실패하면 DB에 없는 토큰의 링크가 이미 나간 상태가 된다. 메일은
  `registerSynchronization`의 `afterCommit`에서 보낸다(`CommentService`의 이미지 삭제와 같은 방식). 응답 시간은 같다 — 커밋은
  컨트롤러로 돌아가기 전에 끝난다. (계획 `docs/plans/2026-10-25-be-architecture-audit.md` PR5)

  </details>

- `fcm` 댓글 알림의 토큰 정리 쿼리가 DB 오류를 내면 같은 잡의 링크 프리뷰까지 사라지고 알림이 다시 나갈 수 있던 문제
  <details><summary>배경·구현</summary>

  `FcmService.sendToUser`가 댓글 후처리 잡(`CommentPostProcessService.processCommentJob`)의 트랜잭션에 참여했다. 그 안에서 DB
  작업이 실패하면 `sendToUser`가 예외를 삼켜도 Hibernate가 트랜잭션을 롤백 전용으로 표시해, 잡의 커밋이
  `UnexpectedRollbackException`으로 실패했다(hibernate-core 6.6.36 `ExceptionConverterImpl.rollbackIfNecessary`, spring-tx 6.2.14
  `AbstractPlatformTransactionManager.commit`) — 링크 프리뷰 갱신이 사라지고 Lambda 비동기 재시도(최대 2회)로 알림이 중복 발송될
  수 있다. `REQUIRES_NEW`로 떼어 실패가 그 트랜잭션에서 끝나게 했다(호출부의 `runCatching`이 받는다). 실패하는 SQL을 현재
  트랜잭션 연결에서 실행해 재현하는 `FcmServiceIntegrationTest`를 추가했다(수정 전 `UnexpectedRollbackException`).

  </details>

- `post` 게시글 상세 응답의 조회수가 이번 조회가 빠진 값이라 목록과 1씩 어긋나던 문제
  <details><summary>배경·구현</summary>

  `PostService.getPostById`가 조회수를 JPQL 벌크 UPDATE로 올린 뒤 이미 읽어 둔 엔티티로 응답을 만들어, 상세는 N, 목록으로
  돌아가면 N+1로 보였다. 증가 뒤 같은 트랜잭션에서 DB 값을 다시 읽어(`PostRepository.findViewCountById`) 응답에 싣는다
  (2026-10-25 사용자 승인 — 상세 화면의 조회수가 1 커진다). (`PostRepositoryIntegrationTest`에 재현 추가)

  </details>

- `comment` 댓글을 수정·삭제(답글이 있어 톰스톤)해도 updated_at이 생성 시각에 고정돼 있던 문제
  <details><summary>배경·구현</summary>

  `TableComment.updatedAt`이 `val`이고 갱신하는 코드가 없었다. `var`로 바꾸고 수정·톰스톤 삭제 때 갱신한다. 응답 DTO에는
  없어 화면 변화는 없다. (`TableComment.kt`, `CommentService.kt`)

  </details>

- `upload` 스토리지가 응답을 멈추면 업로드 서명 요청이 끝없이 기다리던 문제
  <details><summary>배경·구현</summary>

  `SupabaseStorageService`가 기본 생성자 `RestTemplate()`을 써서 연결·읽기 타임아웃이 없었다(spring-web 6.2.14
  `SimpleClientHttpRequestFactory`는 값이 -1이면 설정하지 않는다). Supabase가 연결만 받고 응답하지 않으면
  `/upload/signed-url`이 Lambda 제한시간(120초)까지 붙잡혀 CloudFront 30초 뒤 504로 끝나고, 그동안 Lambda 실행
  환경도 묶였다. 연결 3초·읽기 10초를 걸어 요청 경로 최악 13초(< CloudFront 30초), 고아 이미지 GC 최악 90+13초(< 120초)가
  되게 했다 — 실측 지연 데이터 없이 잡은 판단값이다. 타임아웃이 나면 서명 발급은 기존 처리대로 500, 이미지 삭제는
  로그만 남기고(남은 파일은 GC가 회수), GC 목록 조회는 그 실행을 일찍 끝낸다. 전송 계층(HttpURLConnection)은 그대로
  두어 다른 동작은 바뀌지 않는다. 응답하지 않는 로컬 서버로 재현하는 테스트를 추가했다(수정 전 20초 대기 초과로 실패,
  수정 후 약 10초에 예외). (`SupabaseStorageService.kt`, `SupabaseStorageServiceTest.kt`(신규), 계획
  `docs/plans/2026-10-25-be-architecture-audit.md` PR-S)

  </details>

- `config` 해석할 수 없는 Accept 헤더에 406 대신 500을 주던 문제
  <details><summary>배경·구현</summary>

  `Accept`를 해석하지 못하면 `HttpMediaTypeNotAcceptableException`이 모든 예외를 받는 `handleException`으로
  떨어져 500(빈 본문)과 ERROR 로그 "Unhandled exception"이 나갔다. 헤더 줄 앞에 공백을 붙여 보내면 그 줄이
  `Accept`에 이어 붙는데(`Accept: */* X-Access-Token: …`), 이 값이 로그에 그대로 찍혀 토큰이 남을 수도 있었다
  (2026-10-20 운영 재현 중 curl 명령 실수로 발생, 최근 30일 실제 트래픽은 0건). 이제 전용 핸들러가 본문 없는 406을
  주고 헤더 값 없이 WARN만 남긴다. 해석은 되지만 JSON을 거부하는 `Accept`(예: `application/xml`)는 원래도 406이었고
  그대로다. (`GlobalExceptionHandler.kt` `handleHttpMediaTypeNotAcceptableException`, `GlobalExceptionHandlerTest.kt`(신규))

  </details>

- `auth` 만료된 토큰으로 피드를 조회하면 401 대신 비로그인 결과를 주던 문제
  <details><summary>배경·구현</summary>

  `GET /post`·`/post/{id}`·`/post/{id}/comment`는 `permitAll`이라, 만료·무효 토큰을 낸 요청을
  `SessionAuthenticationFilter`가 비로그인으로 넘기면 401 없이 200이 나갔다. FE는 401에만 토큰을 갱신하므로
  새로고침 없이 1시간 넘게 둔 탭에서 "나만 볼 수 있는" 필터가 빈 목록으로 뜨고, 다른 범위 필터는 전체 공개 피드를,
  내 비공개 글 상세는 404를 보여줬다. 이제 이 세 경로는 토큰 없이 오면 지금처럼 비로그인으로 허용하고, 토큰을
  냈는데 만료·무효면 거부해 진입점이 401 `TOKEN_EXPIRED`/`INVALID_TOKEN`을 쓴다. FE는 기존 인터셉터대로 갱신 후
  다시 요청하므로 FE 변경은 없다. 로그인 후 7일이 지나 refresh도 만료된 탭은 피드를 다시 불러올 때 로그인 화면으로
  간다(전에는 비로그인 피드를 보여줬다). 만료 토큰을 일부러 받는 `/auth/refresh`는 대상이 아니다. 실제 보안 체인을
  로드하는 첫 테스트를 함께 넣었다. (`SecurityConfig.kt`, `PostSecurityTest.kt`(신규),
  계획 `docs/plans/2026-10-20-public-get-expired-token-401.md`)

  </details>

- `post` 영문 검색어를 한 단어로 담은 글이 단어 일부로만 걸린 글보다 뒤에 나오던 문제
  <details><summary>배경·구현</summary>

  검색은 공백을 뺀 필드에 `LIKE '%토큰%'`으로 부분 일치를 찾는다. 그래서 "rea"는 Th**rea**ds·**Rea**ct 속에도
  걸리고, 관련도 점수에는 이 둘과 "rea"라는 단어 자체를 가르는 항목이 없었다. 운영에서 "rea"로 검색하면 REA
  소개 글(`github.com/morluto/rea`)이 45건 중 11번째(점수 10)로, Threads(11)·React 글(11~12)·제목이 "react"로
  시작하는 글(58)에 밀려 첫 페이지 10건 밖에 있었다. 이제 영문 소문자·숫자로만 된 토큰이 제목·설명·태그·요약
  중 하나에 한 단어로 들어 있으면 +60을 더한다(`WORD_MATCH_BONUS`, 제목 시작 부분 일치 +50보다 크다). 단어 경계는
  영문 소문자·숫자가 아닌 모든 글자라서, "React로"처럼 한글 조사가 붙어도 단어 일치다. 한글 토큰은 조사와 붙여 쓴
  복합어 때문에 단어 경계가 관련도를 뜻하지 않아 대상에서 뺐다. 결과 집합(WHERE)과 건수는 그대로고 순서만 바뀐다.
  북마크 검색도 같은 점수를 쓴다. 검색 SQL을 실제 Postgres에서 검증하는 첫 통합 테스트를 함께 넣었다.
  (`PostSearchQuery.kt` `relevanceScore`·`wordMatches`, `PostSearchIntegrationTest.kt`(신규),
  계획 `docs/plans/2026-10-19-search-word-match-bonus.md`)

  </details>

- `config` 워밍 핑 사이 DB 인증이 얼어붙어 `EAUTHTIMEOUT` 로그가 반복되던 문제
  <details><summary>배경·구현</summary>

  2026-07-25 워밍 핑 도입 뒤로 `PSQLException: FATAL: (EAUTHTIMEOUT)`이 하루 약 30건 찍혔다. HikariCP
  `minimum-idle: 1`이라 풀이 비면 백그라운드 스레드가 혼자 커넥션을 만드는데, DB를 안 쓰는 핑은 수 ms 만에
  끝나 Lambda가 인증 도중에 환경을 얼렸고 Supabase 풀러가 15초 뒤 끊었다. SnapStart 스냅샷 때 커넥션이
  닫혀 복원된 컨테이너는 늘 빈 풀로 시작했고, 핑만 받는 컨테이너는 몇 시간씩 빈 풀로 남았다. 사용자 요청
  실패(5xx)는 0건이었지만 조용한 시간 뒤 첫 DB 요청이 0.3초가량 늦었다. `minimum-idle: 0`으로 커넥션을
  요청이 기다릴 때만 만들게 하고, `management.health.db.enabled: true`로 워밍 핑이 커넥션을 빌려 연결을
  데워 두게 했다. 핑을 받지 않는 컨테이너는 10분 넘게 쉰 뒤 첫 DB 요청에서 연결을 새로 맺고, DB 장애
  때는 핑이 30초 기다렸다가 503을 받는다. 조사 근거·대안 비교는 `docs/DEPLOY.md` 시행착오 9.
  (`application.yml`)

  </details>

- `bookmark`·`fcm`·`member` 동시 요청이 같은 행을 지우면 실패하던 나머지 삭제 경로
  <details><summary>배경·구현</summary>

  좋아요 토글을 고친 뒤에도 derived delete(엔티티를 읽어 하나씩 지움)와 `deleteAll`이 남아, 다른
  요청이 먼저 지운 행을 다시 지우면 Hibernate가 `StaleObjectStateException`을 냈다. 북마크 일괄
  삭제는 단건 해제·글 삭제와 겹치면 묶음 전체가 409로 실패했고, 로그아웃 FCM 토큰 삭제는 여러 탭에서
  겹치면 409가 났다(읽은 사이 토큰이 다른 유저에게 넘어가면 그 유저 토큰을 지울 수도 있었다). 알림
  작업의 만료 토큰 정리는 HTTP 밖이라 안전망도 없이 작업 전체가 롤백돼 Lambda 재시도로 알림이 중복
  발송될 수 있었고, 회원 영구 삭제는 다른 사용자의 글 삭제 cascade와 겹치면 롤백돼 다음 주기로
  밀렸다. 이 메서드들을 모두 `@Modifying @Query` 일괄 DELETE로 바꿨다(0행이어도 예외 없음). 북마크
  일괄 삭제는 이제 실제로 지운 개수를 돌려준다(Swagger 설명과 일치). 다시 들어오지 않도록
  ArchUnit 규칙(`RepositoryDeleteRulesTest`)이 리포지토리의 `delete…By`/`remove…By` 메서드에
  `@Modifying @Query`가 없으면 실패한다. 글·댓글·폴더 단건 삭제(`delete(entity)`)는 그대로 두고 409
  안전망에 맡긴다 — 글은 `@ManyToMany` 연결 테이블이 있어 실 DB 테스트 없이 일괄 DELETE로 바꾸기
  위험하다. (`BookmarkRepository.kt`, `BookmarkFolderRepository.kt`, `PostReactionRepository.kt`,
  `CommentReactionRepository.kt`, `PostViewRepository.kt`, `FcmTokenRepository.kt`,
  `BookmarkFolderService.kt`, `RepositoryDeleteRulesTest.kt`(신규))

  </details>

- `post` 좋아요·북마크를 연달아 눌러 요청이 겹치면 500이 나던 문제
  <details><summary>배경·구현</summary>

  2026-10-13 운영에서 좋아요를 연달아 누른 요청 두 개가 토큰 갱신 뒤 같은 순간에 재시도되어 두
  Lambda에서 동시에 실행됐다. 둘 다 "좋아요 있음"을 보고 derived delete(엔티티를 읽어 지움)를
  했고, 두 번째 삭제가 0행이 되자 Hibernate가 `StaleObjectStateException`을 던져 500이 됐다(같은
  트랜잭션 안에서는 이 flush 예외를 잡고 계속할 수 없다 - `docs/AI-ASYNC-PROCESSING.md`). 게시글
  좋아요·댓글 좋아요·북마크 토글을 "먼저 일괄 DELETE로 지워보고, 지운 행이 없으면
  `INSERT … ON CONFLICT DO NOTHING`"으로 바꿔 어떤 순서로 겹쳐도 예외가 나지 않게 했다. 함께
  `ConcurrencyFailureException`(낙관적·비관적 락 실패, 데드락)을 500 대신 409
  `CONCURRENT_UPDATE`로 돌려주는 안전망을 추가했다 - 엔티티 단위 삭제가 남은 경로
  (`batchDeleteBookmarks` 등)용이다. API 계약 변경 없음. (`InteractionService.kt`,
  `PostReactionRepository.kt`, `CommentReactionRepository.kt`, `BookmarkRepository.kt`,
  `GlobalExceptionHandler.kt`, 계획 `docs/plans/2026-10-13-like-concurrency.md`)

  </details>

- `auth` 여러 탭이 거의 동시에 토큰을 갱신하면 모든 탭이 로그아웃되던 문제(10초 유예)
  <details><summary>배경·구현</summary>

  새 탭을 연달아 열거나 탭이 한꺼번에 복원되면 같은 refresh 쿠키로 갱신 요청이 겹친다. 조건부
  UPDATE에서 진 쪽을 "탈취 토큰 재사용"과 구분하지 못해 계열 전체를 폐기했고, 그 브라우저의 모든
  탭이 로그인 화면으로 이동했다. 이제 소비에 진 행이 회전된 지 10초 안이고 계열이 살아있으면 같은
  계열로 새 토큰 쌍을 하나 더 발급한다(Supabase reuse interval 기본값, Okta grace period 기본
  30초와 같은 방식). 판정은 처음 읽은 엔티티가 아니라 DB에서 다시 읽은 `revoked_at`으로 한다.
  감수하는 것: 정상 회전 직후 10초 안에 탈취된 직전 토큰이 쓰이면 계열이 두 갈래가 되어 재사용
  탐지 없이 절대 수명(최대 7일)까지 갈 수 있다 - 로그아웃·전체 로그아웃·비밀번호 변경은 두 갈래를
  모두 끊는다. 유예 발급은 INFO, 재사용 탐지는 WARN 로그(`[MemberSession]`)로 남는다. 스키마 변경
  없음. (`MemberSessionService.kt`, `MemberSessionRepository.kt`, `TableMemberSession.kt`,
  `AuthController.kt`(API 설명), 계획 `docs/plans/2026-10-12-refresh-reuse-leeway.md`)

  </details>

- `auth` 로그아웃해도 같은 로그인의 다른 세션 행이 살아 푸시 알림 등이 유지될 수 있던 문제
  <details><summary>배경·구현</summary>

  로그아웃(이 기기만)이 쿠키가 가리키는 행 하나만 폐기했고, 그 행이 이미 회전된 행이면(회전 응답을
  못 받은 브라우저) 아무것도 하지 않았다. 그러면 같은 계열의 살아있는 행 때문에 FCM이 그 계열을
  살아있다고 보고 로그아웃한 기기로 푸시를 계속 보낼 수 있었다(최대 7일). 위 10초 유예로 한 계열에
  활성 행이 둘 이상 생길 수 있어 더 중요해졌다. 이제 로그아웃은 그 계열 전체를 폐기한다 - 같은
  브라우저의 로그인 하나라 다른 기기에는 영향이 없다. (`MemberSessionService.revokeByRefreshToken`,
  `MemberSessionRepository.revokeActiveInFamily`)

  </details>

- `auth` 가입·인증메일 재발송·비밀번호 재설정 레이트리밋을 병렬 요청으로 넘길 수 있던 문제
  <details><summary>배경·구현</summary>

  한도 확인(`checkNotExceeded`, 읽기 전용)과 기록(`recordHit`)이 분리돼 있어, 같은 순간에
  들어온 요청들이 모두 "아직 한도 전"을 읽고 함께 통과할 수 있었다. 시도 자체를 세는 세 흐름을
  `RateLimitService.consume`(먼저 upsert하고 같은 트랜잭션에서 `findHitCount`로 다시 읽음)으로
  바꿨다 - Postgres가 upsert한 행을 커밋까지 잠가 병렬 요청이 차례로 처리된다. 실패만 세는
  로그인은 구조상 옛 방식을 유지한다(`docs/TRAFFIC-MANAGEMENT.md` §5-3).
  (`RateLimitService.kt`, `AuthRateLimitRepository.kt`, `AuthService.kt`, `PasswordResetService.kt`)

  </details>

- `auth` 익명화(퍼지) 완료된 계정에도 비밀번호 재설정이 허용되던 문제 수정
  <details><summary>배경·구현</summary>

  위 "회원탈퇴 14일 유예기간" 작업 중 발견한 기존 구멍이다(`PasswordResetService.
  confirmReset`이 회원 상태를 전혀 확인하지 않았다) - 퍼지되기 전에 발급된 재설정
  토큰(유효기간 1시간)을 그 뒤에 사용하면 `deleted-<id>@deleted.invalid` 행에 알려진
  비밀번호를 설정할 수 있었다. `member.deletedAt != null`이면
  `InvalidActionTokenException`을 던지도록 가드를 추가했다. 유예 중(`deletedAt`은
  아직 없고 `deletionRequestedAt`만 있는) 계정은 막지 않는다 - 비밀번호를 잊은
  사용자가 재설정으로 복구하는 것은 정상 시나리오다.
  (`PasswordResetService.kt`)

  </details>

- `infra` 워크트리에서 ktlint pre-commit 훅의 미스테이징 변경 격리가 조용히 깨지던 문제 수정
  <details><summary>배경·구현</summary>

  ktlint-gradle이 생성하는 `.git/hooks/pre-commit`은 커밋 전에 미스테이징 변경을 임시
  패치로 빼뒀다가(`git diff` → `git apply -R`) 스테이징된 파일만 검사하고 되돌리는데,
  패치 경로가 `.git/unstaged-ktlint-git-hook.diff`로 하드코딩돼 있다. 워크트리에서는
  `.git`이 디렉터리가 아니라 `gitdir: ...`을 담은 파일이라 이 경로 자체가 성립하지 않아
  `Not a directory` 에러가 나고, `set +e`로 시작하는 훅이라 실패해도 커밋은 그대로
  진행된다. 실측 결과 대부분의 상황(파일 전체 스테이징)에서는 영향이 없었지만, 한
  파일을 부분 스테이징(`git add -p`, IDE 청크 커밋)하면 격리가 안 돼 ktlint가 스테이징
  본이 아니라 워킹 트리본을 검사해 엉뚱하게 실패하거나 통과하는 걸 재현으로 확인했다.
  upstream 14.2.0(최신)도 이 문제가 있고, 고치는 PR
  ([JLLeitschuh/ktlint-gradle#605](https://github.com/JLLeitschuh/ktlint-gradle/pull/605))은
  2022-09부터 머지되지 않았다. 플러그인이 훅 내용을 커스터마이즈하는 설정을 제공하지
  않아 `build.gradle.kts`로는 못 고치므로, 훅 스크립트를 `.githooks/pre-commit`으로
  레포에 추적시키고 `core.hooksPath`로 가리키는 방식으로 옮겼다. 패치 경로를
  `$(git rev-parse --git-dir)` 기준으로 바꿔 각 워크트리가 자기 gitdir을 쓰게 했고,
  격리가 실제로 동작하기 시작하면서 새로 생기는 위험(훅이 중간에 죽으면 미스테이징
  변경을 잃을 수 있음)을 막기 위해 남은 패치가 있으면 덮어쓰지 않고 중단하는 가드,
  복원에 실패하면 패치를 지우지 않고 중단하는 가드를 원본에 없던 안전장치로 추가했다.
  `core.hooksPath`는 클론마다 한 번 수동 설정이 필요하다(`README.md` "pre-commit 훅
  연결").
  (`.githooks/pre-commit`(신규), `docs/CI-CHECK-GATE.md` §7.5)

  </details>

- `post` 무료 공개 프록시로 크롤링 실패를 재시도하던 기능을 되돌림
  <details><summary>배경·구현</summary>

  바로 아래 항목(무료 공개 프록시로 재시도)을 8000ms→15000ms 타임아웃까지 늘려
  두 차례 배포했지만, 실측 결과 타임아웃을 87% 늘렸는데도 정확히 같은 지점
  (~7.5초)에서 `SocketTimeoutException`이 재현됐다 - 시간을 더 줘서 해결되는
  문제가 아니라는 뜻이다. 반면 이 프록시(allorigins.win) 자체는 비-클라우드
  IP에서는 거의 같은 시간(7.32초)을 기다린 뒤 정상 응답했다 - 대상 사이트가
  클라우드 IP(직접이든 프록시를 통해 전달되는 원본 IP든)만 골라 응답을 지연·
  차단하는 것으로 추정된다(확정 아님). 무료 프록시 1개를 경유하는 접근으로는
  복구할 수 없다고 판단해 프록시 재시도 로직 전체(`fetchViaCrawlProxy`,
  `parseProxyResponse`, `allowProxyFallback` 파라미터, 관련 테스트·환경변수
  `CRAWL_PROXY_URL_PREFIX`)를 되돌렸다. non-2xx WARN 로그(`status`·`server`
  헤더 기록)만 남겼다 - 프록시와 무관하게 "왜 실패했는지 로그에 안 남는다"는
  원래 문제를 고치는 부분이라서다. 대신 이 부류의 실패를 FE 카드에서 안내하는
  방향으로 바꿨다(link-sphere_FE_NEW 별도 변경).
  (`UrlMetadataExtractor.kt`, `PostService.kt`, `CommentPostProcessService.kt`,
  `PostAiBackfillRunner.kt`, `PostLocaleBackfillRunner.kt`, `OgImageBackfillRunner.kt`,
  `docs/AI-ASYNC-PROCESSING.md` §5.10, `docs/DEPLOY.md`, `docs/RSS-FEED-BOT.md`)

  </details>

- `post` 클라우드 IP 평판 차단으로 제목·설명을 못 가져온 링크를 무료 공개 프록시로 재시도(위 항목에서 되돌림)
  <details><summary>배경·구현</summary>

  사용자가 `techblog.woowahan.com` URL을 등록했는데 제목이 URL 그대로, 설명이
  `null`로 저장됐다. 이 사이트가 `server: cloudflare` 헤더를 반환하고, 도쿄
  Lambda 요청만 non-2xx를 받는 것을 실측으로 확인했다 - 같은 요청을 비-클라우드
  IP나 무료 공개 프록시(`allorigins.win`)로 보내면 정상적으로 `og:title`/
  `og:description`을 받는다(클라우드/데이터센터 ASN 평판 차단으로 추정). non-2xx
  응답 분기는 지금까지 로그를 한 줄도 남기지 않아, 원인을 CloudWatch가 아니라
  저장된 Post row를 역추적해서야 알아냈다 - 그 로그도 이번에 추가했다.
  `UrlMetadataExtractor.extract`가 non-2xx를 받으면(YouTube 제외) `allorigins.win`
  으로 한 번 더 시도하고, 그래도 실패하면 예외 없이 기존 동작(title=URL,
  description=null)으로 내려간다. 비공개 글의 URL은 이미 공개된 공개 글과 달리
  제3자로 보내면 새로운 노출이 생기므로, `allowProxyFallback: Boolean`을 필수
  인자로 받아 호출부(등록·수정·댓글 링크 미리보기·백필 러너 3종) 전부가 각자의
  `isPrivate`를 명시적으로 넘기게 했다. 프록시는 SLA 없는 무료 서비스라 환경변수
  (`CRAWL_PROXY_URL_PREFIX`)로 즉시 끌 수 있는 킬스위치를 함께 뒀다
  (`docs/AI-ASYNC-PROCESSING.md` §5.10).
  (`UrlMetadataExtractor.kt`, `PostService.kt`, `CommentPostProcessService.kt`,
  `PostAiBackfillRunner.kt`, `PostLocaleBackfillRunner.kt`, `OgImageBackfillRunner.kt`,
  `CrawlProxyFallbackTest.kt`(신규))

  </details>

- `post` 도쿄 리전 IP 때문에 링크 제목·설명이 일본어로 수집되던 문제 수정
  <details><summary>배경·구현</summary>

  인프런 강의 URL을 등록하면 제목·설명·AI 요약이 전부 일본어로 저장되는 문제가 있었다
  (운영 게시글로 실측). BE Lambda가 `ap-northeast-1`(도쿄)에서 도는데 `UrlMetadataExtractor`의
  `safeConnect`가 `Accept-Language` 헤더를 보내지 않아 일어난 일이다. 두 사이트 유형을
  도쿄 리전에서 직접 재현해 서로 다른 원인임을 확인했다(`docs/AI-ASYNC-PROCESSING.md` §5.9).
  YouTube는 헤더를 그대로 따라 헤더만 추가하면 고쳐진다. 반면 인프런은 헤더를 무시하고
  접속 국가로 언어를 정하는데, 그 리다이렉트가 클라이언트에 드러나지 않아 헤더로도 못
  고친다 - 대신 언어 접두 경로(`/ko/course/...`)는 접속 지역과 무관하게 한국어를 그대로
  준다는 것까지 확인해, 알려진 호스트(`inflearn.com`)에 한해 그 접두어를 요청 전에 강제로
  끼워 넣는 예외 처리를 추가했다. 같은 요청 함수를 쓰는 RSS 피드 수집(`FeedParser`)에도
  헤더 추가는 동일하게 적용된다.
  (`UrlMetadataExtractor.kt`, `SafeConnectTest.kt`(신규))

  </details>

- `post` 도쿄 리전 오염으로 일본어로 저장됐던 기존 게시글 2건 수동 재수집
  <details><summary>배경·구현</summary>

  위 로케일 수정은 신규 크롤링만 막을 뿐, 이미 일본어로 저장된 기존 게시글(인프런
  1건, YouTube 커뮤니티 1건, §5.9)은 별도 조치가 필요했다. 기존 재크롤링 경로
  (`PATCH /post/{id}`에서 title을 비우면 도는 재크롤링)는 이미 값이 있는
  `description`을 덮지 않도록 설계돼 있어(사용자가 손댄 값을 실수로 되돌리지 않기
  위함) title은 고쳐져도 description은 일본어로 남는다.
  `OgImageBackfillRunner`(#18)와 동일한 이유로 `PostLocaleBackfillRunner`(로컬
  1회성 CLI, `--post-id`로 지정한 게시글의 title·description을 재크롤링 결과로
  무조건 덮어쓰고 `PostAIService.processAiJob`을 직접 호출해 aiSummary까지
  재분석)를 신설했다. dry-run으로 두 게시글의 title·description이 한국어로
  정상 재수집되는 것을 먼저 확인한 뒤 `--commit`으로 반영했다. 인프런 게시글은
  첫 `--commit` 실행에서 title·description은 반영됐지만 aiSummary는 이전
  일본어 값으로 남았다 - 정확한 원인은 확인하지 못했다(로그상 Gemini 요청은
  전송됐다). 같은 postId로 한 번 더 실행하니 정상 반영됐다. 반영 후 프로덕션
  API로 두 게시글 모두 title·description·aiSummary가 한국어인 것을 확인했다.
  (`tools/PostLocaleBackfillRunner.kt`(신규))

  </details>

- `post` 도쿄 리전 오염 전수조사 도구 신설, 추가 발견 8건 재수집
  <details><summary>배경·구현</summary>

  위에서 고친 2건은 사용자가 직접 발견해 보고한 것이지 전수조사 결과가 아니었다.
  `PostJapaneseContentScanner`(로컬 읽기 전용 CLI, 전체 게시글의 title·description·
  aiSummary에 히라가나·가타카나가 섞여 있는지 검사 - 한자만으로는 한국어 한자 병기와
  오탐 가능성이 있어 판정하지 않는다)를 신설해 전체 233건을 스캔한 결과 9건이 추가로
  나왔다. 전부 YouTube 링크로, 그중 2건(Shorts)은 §5.9와 무관한 별개 원인(§5.7 "셸
  페이지" - 크롤링이 본문 대신 YouTube 기본 안내문을 긁는 문제)이었고, 1건은 실제
  일본어 해시태그(`#ワンピース`)가 포함된 정상 다국어 제목이라 오탐이었다. 나머지
  6건은 위 로케일 수정 전에 크롤링된 오래된 데이터가 그대로 남아있던 것이었다.
  `PostLocaleBackfillRunner`로 9건 전부(오탐 포함 - title·description을 그대로
  덮어써도 무해했다) 재수집해 반영했다. 반영 후 프로덕션 API로 9건 모두
  title·description·aiSummary가 한국어(또는 원본 그대로)인 것을 확인했다.
  (`tools/PostJapaneseContentScanner.kt`(신규))

  </details>

- `post` 검색이 기호가 섞인 제목("NN/g" 등)을 찾지 못하던 문제 수정
  <details><summary>배경·구현</summary>

  검색어 `nng`로 "NN/g - 닐슨 노먼 그룹은 뭘 하는 곳일까?" 글을 찾을 수 없었다(배포
  API로 실측: `search=nng` 0건, `search=nn/g` 1건). `PostSearchQuery.norm()`이 공백만
  지우고("nn/g -..." → "nn/g-...") 기호는 그대로 둬 `nng`와 문자열이 달라진 탓이다.
  필드 쪽 텍스트에서만 명시적 기호 목록을 `regexp_replace`로 제거한 버전을 만들어
  기존 매칭과 OR로 묶었다 - 검색어 쪽은 그대로 두므로 결과가 줄어드는 방향이 아니라
  늘어나기만 한다("node.js"로 "nodejs"를 못 찾는 것처럼 남는 한계는 있다).
  `[^[:alnum:]]` 같은 부정 문자 클래스 대신 지울 기호를 나열한 목록을 썼다 - DB
  로케일에 따라 한글이 "영숫자"로 인식되지 않아 통째로 사라질 위험을 피하기 위해서다.
  `searchPredicate()`(검색 필터)와 `relevanceScore()`(정렬 점수) 양쪽 다 기호 제거
  버전을 반영했다 - 필터만 고치면 기호 제거로만 걸린 결과가 점수 0점이라 맨 뒤로
  밀린다. 태그는 `array_to_string(tags, ',')`로 합친 문자열이라 쉼표는 남기고 그 외
  기호만 지우는 별도 목록을 썼다 - 쉼표까지 지우면 태그끼리 이어붙어 오매칭된다.
  (`PostSearchQuery.kt`, `PostSearchQueryTest.kt`)

  </details>

- `comment` 댓글 삭제·수정 권한 실패를 500 대신 403으로 응답
  <details><summary>배경·구현</summary>

  `CommentService`의 `deleteComment`·`updateComment`가 작성자 확인 실패 시 `IllegalAccessException`을 던지는데 `GlobalExceptionHandler`에 이 예외 전용 핸들러가 없어 catch-all(500)로 떨어지고 있었다 - `CommentController.kt`의 Swagger 문서 주석에 이미 "알려진 결함"으로 기록돼 있던 문제다. 같은 "소유자 아님 → 403" 개념을 `PostService`·`InteractionService`·`BookmarkFolderService`가 이미 `ForbiddenException`으로 처리하고 있어, 새 예외 클래스나 새 핸들러를 추가하는 대신 그 기존 예외로 통일했다. 이 경로에 테스트가 전혀 없어 두 메서드 모두 회귀 테스트를 추가했다.
  (`CommentService.kt`, `CommentController.kt`, `CommentServiceTest.kt`)

  </details>

- `post` 죽은 og:image 썸네일 게시글 3건 복구, 강제 재크롤링 도구 신설
  <details><summary>배경·구현</summary>

  FE에서 og:image 로드 실패로 인한 콘솔 에러/rate limit 소진 문제를 조사하던 중, 프로덕션
  게시글 전수(고유 og:image 124개)를 직접 curl로 검사해 상시 실패 3건을 확정했다 - daumcdn
  서명 URL 만료 2건(`expires` 타임스탬프가 이미 과거), 삭제된 YouTube 썸네일 해상도 1건(404).
  기존 재크롤링 경로(`PATCH /post/{id}`에서 title을 비우면 `PostService.updatePost`가
  재크롤링하는 흐름)는 기존 `ogImage`가 이미 값을 갖고 있으면 덮어쓰지 않도록 설계돼 있어(사용자가
  손댄 값을 실수로 되돌리지 않기 위함) 이 세 건처럼 "값은 있지만 죽은" 케이스를 못 고쳤다.
  `OgImageBackfillRunner`(로컬 1회성 CLI, `PostAiBackfillRunner`/`OrphanImageCleanupRunner`와
  동일한 `@Profile` 가드 + dry-run 우선 shape - 이 코드베이스에 admin 개념이 없어 REST로 노출하지
  않는다)를 신설해 지정한 게시글 ID의 og:image를 무조건 재크롤링·덮어쓰도록 했다. 세 URL 모두
  재크롤링 시 새 서명·해상도의 살아있는 og:image를 반환하는 것을 dry-run으로 먼저 확인하고,
  각 신규 URL이 실제로 200을 반환하는지 별도로 curl 검증한 뒤 `--commit`으로 반영했다. 반영 후
  프로덕션 API가 새 og:image를 서빙하고 그 URL이 200을 반환하는 것까지 확인했다.
  (`tools/OgImageBackfillRunner.kt`(신규))

  </details>

- `auth` 인증 필수 엔드포인트의 원칙적으로 불가능한 인증 실패 케이스가 404로 잘못 응답되던 문제 수정
  <details><summary>배경·구현</summary>

  `PostController`·`InteractionController`·`BookmarkFolderController`·`UploadController`가 `authentication.getUserId() ?: throw IllegalArgumentException("User not authenticated")` 패턴을 쓰고 있었는데, `GlobalExceptionHandler`가 `IllegalArgumentException`을 전부 404 NOT_FOUND로 매핑해 메시지와 상태 코드가 어긋났다. `.claude/CLAUDE.md`의 "Never 새 예외 클래스 없이 IllegalArgumentException 남용" 규칙과도 정면으로 충돌하는 코드였다(그 규칙 바로 아래 "인증 처리 패턴" 예시 코드 자체가 이 패턴을 쓰고 있었다). `SecurityConfig.kt`의 `.anyRequest().authenticated()`를 확인한 결과 이 컨트롤러들의 엔드포인트는 전부 그 대상이라, Security가 이미 인증을 보장한 뒤에만 컨트롤러에 도달한다 - 즉 이 분기가 실제로 걸리는 유일한 경우는 "인증 자체가 안 됨"이 아니라 "이미 검증된 토큰의 principal이 UUID로 파싱되지 않음"이라는, 있으면 안 되는 내부 불변조건 위반이다. 같은 문제를 `CommentController.kt`의 `toRequiredUserId()`는 이미 `IllegalStateException`(전용 핸들러가 없어 catch-all → 500)으로 올바르게 처리하고 있어, 나머지 4개 컨트롤러도 그 선례에 맞춰 `IllegalStateException`으로 통일했다. `.claude/CLAUDE.md`의 예시 코드도 함께 정정했다.
  (`PostController.kt`, `InteractionController.kt`, `BookmarkFolderController.kt`, `UploadController.kt`, `.claude/CLAUDE.md`)

  </details>

- `auth` 커스텀 도메인(`linksphere.click`) 연결 후 로그인이 403 `Invalid CORS request`로 막히던 문제 수정
  <details><summary>배경·구현</summary>

  CloudFront에 커스텀 도메인을 새로 붙였는데 `SecurityConfig.corsConfigurationSource()`가 읽는 `app.cors.allowed-origins`에는 옛 CloudFront 기본 도메인만 있어, 브라우저가 로그인 요청을 CORS 단계에서 차단했다(BE까지 도달하기 전에 막혀 앱 레벨 에러 로그도 안 남는다). 급한 불은 Lambda 환경변수(`APP_CORS_ALLOWED_ORIGINS`, 쉼표 구분 - Spring Boot relaxed binding으로 `List<String>`에 그대로 매핑됨)로 먼저 끄고, 이번 커밋에서 `application.yml` 기본값에 새 도메인을 반영해 정식으로 고쳤다(env var는 배포 후 제거 예정 - 롤백 노트 참고).
  (`src/main/resources/application.yml`, `docs/DEPLOY.md`)

  </details>

### Removed

- `post` deprecated 좋아요·북마크 토글(`POST …/like`, `POST /post/{id}/bookmark`) 제거
  <details><summary>배경·구현</summary>

  2026-10-13 상태 지정형 `PUT`/`DELETE`(#80·#85)로 바꾸면서, 화면을 이동하지 않은 옛 FE 탭을 위해 POST 토글을
  deprecated로 남기고 호출 로그를 달았다. 2026-10-14 운영 로그(CloudWatch, `/aws/lambda/link-sphere-api`)에서
  좋아요 토글은 FE 전환 배포(10-13 11:42 UTC) 5분 뒤 옛 탭 하나의 9건 이후 18시간 넘게 0건, 북마크 토글은
  48시간 동안 0건이었다. FE는 탭에 포커스가 돌아오면 새 배포를 감지해 다음 화면 이동 때 새로고침한다.
  `POST /post/{postId}/like`·`POST /comment/{commentId}/like`·`POST /post/{postId}/bookmark`와
  `InteractionService`의 `togglePostLike`·`toggleCommentLike`·`toggleBookmark`를 지웠다. 이 메서드들의 공유
  검증 테스트(비공개 글 404, 없는 글 404, 톰스톤 검사 순서, 주인의 비공개 글 저장)는 `set*` 기준으로 옮겼고,
  409 안전망 테스트는 `PUT /post/{id}/like`로 옮겼다. (`InteractionController.kt`, `InteractionService.kt`,
  `README.md`)

  </details>

- `bookmark` FE에서 호출하는 곳이 없는 폴더 순서 재정렬(reorder) 엔드포인트 제거
  <details><summary>배경·구현</summary>

  `PATCH /bookmark/folders/reorder`가 완전히 구현돼 있었지만(id 중복·누락·타인 소유 검증 포함), FE에는 이걸 호출하는 mutation 훅이나 드래그 정렬 UI가 없었다(link-sphere_FE_NEW PR #155에서 FE 쪽 죽은 코드로 확인). 테스트도 이 메서드용으로 작성된 적이 없었다. 앞으로도 쓸 계획이 없어 FE·BE 양쪽에서 함께 제거했다. 폴더 생성 시 `sort_order = max+1`을 매기고 목록 조회를 `sortOrder ASC`로 정렬하는 기존 로직(`findByUserIdOrderBySortOrderAsc`)은 이 기능과 무관하게 그대로 유지된다 - 사용자가 순서를 바꾸는 기능만 없어졌을 뿐, 생성 시점의 기본 순서 자체는 그대로다.
  (`BookmarkFolderController.kt`, `BookmarkFolderService.kt`, `BookmarkFolderDTO.kt`, `README.md`)

  </details>

### Security

- `post` 링크 미리보기·글 등록의 내부망 차단에서 IPv6 ULA와 CGNAT 대역이 빠져 있던 문제
  <details><summary>배경·구현</summary>

  `SafeUrlValidator`는 JDK `isSiteLocalAddress` 등으로 사설 대역을 막는데, 이 함수는 IPv6에서 폐기된 `fec0::/10`만 사설로
  보고 지금 쓰는 ULA `fc00::/7`(RFC 4193)과 `100.64.0.0/10`(RFC 6598 CGNAT)은 보지 않는다. 두 대역을 따로 막는다. 검증 뒤
  연결 때 DNS를 다시 해석하는 틈(DNS rebinding)은 남아 있다 — JVM DNS 캐시와 Lambda 안 Tomcat 포트 제거로 위험이 낮아
  BE-ARCHITECTURE "남은 것"에 기록만 한다. (`SafeUrlValidator.kt`, 계획 `docs/plans/2026-10-26-be-remaining-cleanup.md` PR-4)

  </details>

- `deps` 보안 권고 3건이 걸린 Spring Boot 3.5.8·springdoc 2.7.0을 3.5.16·2.10.0으로
  <details><summary>배경·구현</summary>

  2026-10-26 점검에서 GitHub 보안 권고로 확인했다. Spring Security 6.5.7이 CVE-2026-22732(critical, "HTTP 헤더가 일부
  조건에서 안 써짐", 영향 `>= 6.5.0, < 6.5.9` — [GHSA-mf92-479x-3373](https://github.com/advisories/GHSA-mf92-479x-3373)),
  springdoc 2.7.0이 Accept-Language별 OpenAPI 캐시가 무한히 커지는 메모리 고갈(high, `starter-common >= 2.0.0, < 2.9.1` —
  [GHSA-rhhx-6j8h-8cvw](https://github.com/springdoc/springdoc-openapi/security/advisories/GHSA-rhhx-6j8h-8cvw), 운영에
  `/v3/api-docs`가 공개돼 있음), Spring Boot 3.5.8이 CVE-2026-40973(high, 예측 가능한 임시 디렉터리, 영향 `< 3.5.14` —
  [GHSA-wwpq-f5c3-7hvx](https://github.com/advisories/GHSA-wwpq-f5c3-7hvx))에 걸려 있었다. Boot 3.5.16(OSS 마지막 패치 —
  Spring Security 6.5.11, Spring Framework 6.2.19, Hibernate 6.6.53, Jackson 2.21.4)과 springdoc 2.10.0(Boot 3.5.16 기준
  빌드)으로 올렸다. `hibernate-vector`는 숫자 고정 대신 BOM의 `hibernate.version`을 읽어 core와 함께 올라간다. 다시
  놓치지 않게 Dependabot에 Gradle을 추가했다(월간 minor·patch, 메이저 무시 — 처리 절차는 `docs/DEPLOY.md` "Gradle 의존성
  업데이트"). (`build.gradle.kts`, `.github/dependabot.yml`, 계획 `docs/plans/2026-10-26-be-remaining-cleanup.md` PR-1)

  </details>

- `comment` 남의 이미지 URL을 붙여넣은 댓글을 지우면 원래 주인의 이미지 파일까지 지워지던 문제
  <details><summary>배경·구현</summary>

  댓글 삭제·수정, 게시글 삭제는 본문에 든 우리 버킷 URL을 커밋 후 스토리지에서 지우는데, 그
  파일을 누가 올렸는지는 확인하지 않았다. 그래서 남의 댓글 이미지나 아바타 URL을 내 댓글에
  붙여넣고 그 댓글을 지우거나 고치면 원래 주인의 파일이 지워졌다. 지우기 직전에 다른 댓글
  본문(지우는 댓글·게시글 제외)이나 회원 아바타가 아직 쓰는 URL은 빼도록 했다. 남은 파일은 아무도
  안 쓰게 되면 참조 스캔 정리(`OrphanImageCleanupRunner`)가 회수한다. 업로더 기록으로 "내 파일만
  내가 지운다"를 정확히 하는 건 후속 작업이다(`docs/plans/2026-10-05-image-upload-lifecycle.md`).
  (`CommentService.kt`, `CommentRepository.kt`, `MemberRepository.kt`)

  </details>

- `auth` 로그인 실패 한도가 실제로는 한 번도 세지지 않던 문제, 없는 이메일 재발송 500(가입 여부 노출)
  <details><summary>배경·구현</summary>

  레이트리밋 기록(`recordHit`)이 호출부 트랜잭션에 합류해 있어, 로그인 실패 직후 던지는
  `InvalidCredentialsException`의 롤백에 기록까지 함께 지워졌다 - 운영에서 실패 로그인 7회가
  모두 401로 통과했다. 기록 메서드(`recordHit`·`consume`·`tryConsume`)를 `REQUIRES_NEW`로
  분리했다(`MemberSessionRepository.revokeFamily`와 같은 해법). 또 `MemberService.findByEmail`이
  회원 없음을 예외로 알려 호출부 트랜잭션이 rollback-only가 되면서, 없는 이메일로 인증메일
  재발송을 요청하면 `UnexpectedRollbackException`으로 500이 났다(있는 이메일은 200 - 가입 여부
  노출). 예외 대신 null을 돌려주는 `findByEmailOrNull`로 바꿨다. 상세는
  `docs/TRAFFIC-MANAGEMENT.md` 10장. (`RateLimitService.kt`, `MemberService.kt`, `AuthService.kt`)

  </details>

- `fcm` 댓글·답글 푸시를 로그인 세션 생명주기에 바인딩, 알림 문구에서 닉네임·본문 제거
  <details><summary>배경·구현</summary>

  FCM 토큰은 로그인 세션과 완전히 분리된 수명주기를 가지고 있었다 - 로그아웃해야만
  서버에서 지워지고, 세션이 자연 만료돼도 그대로 남아 계속 푸시를 받았다. 사용자가
  오래전 로그인한 계정에서 이 문제를 직접 겪었다(알림 클릭 → 이미 로그아웃 상태).

  `fcm_tokens.session_family_id`에 그 토큰을 등록한 세션의 회전 계열
  (`member_sessions.family_id`)을 기록해두고, 댓글 발송 시점(`FcmService.sendToUser`)마다
  그 계열이 아직 살아있는지(`revoked_at IS NULL AND refresh_expires_at > now`) 확인해
  죽은 계열에 묶인 토큰은 지우고 발송 대상에서 제외한다. `SessionAuthenticationFilter`가
  `familyId`를 `Authentication.details`에 실어두고(`SecurityUtils.getSessionFamilyId()`),
  토큰 등록(`POST /fcm/token`)이 이 값을 함께 저장한다(네이티브 upsert로 전환 - 기존
  `findByToken` 후 분기 저장 방식이 발송 쪽 신규 DELETE와 겹치면 Hibernate
  StaleObjectStateException 위험이 있었다). 이 바인딩은 로그아웃/전송실패를 트리거로
  삼는 FCM 토큰 관리의 일반적인 업계 관례(예:
  [Customer.io 공식 문서](https://docs.customer.io/messaging/channels/push/device-tokens/))를
  넘어서는 이 레포 맞춤 보강이다 - "세션 TTL 만료" 자체를 트리거로 쓰는 사례는 조사한
  자료에서 확인되지 않았다.

  별개로, 알림 본문에 있던 `"{닉네임}: {댓글 내용 50자}"`는 세션이 **살아있는** 동안에도
  잠금화면 등에 댓글 내용을 그대로 노출하고 있었다. `FcmNotificationService`의 body를
  "회원님의 게시글에 새 댓글이 달렸어요." 같은 일반 문구로 바꿨다 - OWASP MASTG·
  [EFF](https://www.eff.org/deeplinks/2026/04/how-push-notifications-can-betray-your-privacy-and-what-do-about-it)가
  공통으로 권고하는 "알림 내용 최소화" 패턴(세부 내용은 앱을 열어야만 볼 수 있게).
  딥링크에 쓰는 `data.postId`/`commentId`는 그대로 유지한다.
  (`docs/plans/2026-09-29-fcm-session-binding.md` 참고)
  (`FcmTokenRepository.kt`, `FcmTokenService.kt`, `FcmService.kt`,
  `FcmNotificationService.kt`, `TableFcmToken.kt`, `FcmTokenController.kt`,
  `MemberSessionService.kt`, `SessionAuthenticationFilter.kt`, `SecurityUtils.kt`,
  `CommentPostProcessService.kt`, `FcmTokenServiceTest.kt`(신규),
  [PR #50](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/50))

  </details>

- `auth` 세션 필터가 `X-Access-Token` 헤더를 우선 읽도록 변경(Lambda Function URL을
  CloudFront OAC로 잠그기 위한 선행 작업)
  <details><summary>배경·구현</summary>

  인증 시스템 전면 강화 계획(`docs/plans/2026-09-28-auth-hardening.md`)의 Phase 7.
  실측 결과(직접 AWS CLI 조회) 프로덕션 Lambda Function URL이 `AuthType: NONE`으로
  완전히 공개돼 있었고, 앞서 넣어둔 "Phase 0" 임시 잠금(`FunctionUrlOriginGuard.kt`,
  `X-Origin-Verify` 헤더 대조)도 `ORIGIN_VERIFY_SECRET` 환경변수가 설정된 적이 없어
  fail-open 상태로 사실상 비활성이었다 - CloudFront의 WAF도 이 직통 경로는 거치지
  않아 실제로 열려 있는 구멍이었다.

  진짜 잠금은 CloudFront Origin Access Control(OAC)로 Function URL을 `AWS_IAM`
  전환하는 것인데, OAC의 `SigningBehavior: Always`는 CloudFront가 오리진 요청의
  `Authorization` 헤더를 자신의 SigV4 서명으로 덮어쓴다([AWS 공식 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-lambda.html)) -
  그래서 클라이언트의 실제 액세스 토큰은 그 헤더를 쓸 수 없다. `SessionAuthenticationFilter.resolveToken()`이
  `X-Access-Token`을 먼저 읽고, 없으면 기존처럼 `Authorization: Bearer <token>`으로
  폴백하도록 바꿨다 - 하위 호환이라 FE가 아직 `Authorization`만 보내는 동안에도 그대로
  동작한다. `Authorization` 폴백은 로컬 개발(Function URL을 거치지 않음)과 Swagger UI
  (`bearerAuth` 스킴)를 위해 계속 남겨둔다.

  AWS 인프라(OAC 생성·연결, Function URL `AuthType` 전환)는 이 PR의 범위가 아니다 -
  BE·FE 코드가 각각 배포·검증된 뒤에만 실행한다(`docs/DEPLOY.md` §5-1,
  `docs/LAMBDA-CONFIG-ROLLBACK.md` 롤백 절차 참고).
  (`SessionAuthenticationFilter.kt`, `SessionAuthenticationFilterTest.kt`(신규),
  `docs/DEPLOY.md`, `docs/LAMBDA-CONFIG-ROLLBACK.md`)

  </details>

### Migration

- `sql/add_bookmark_folders_pinned_at.sql` **반드시 BE 코드 배포 전에 실행**(운영 적용 완료, 2026-10-26) —
  `bookmark_folders.pinned_at` 컬럼(nullable)을 추가한다. 컬럼이 없으면 `TableBookmarkFolder` 매핑이 깨져
  폴더 목록·생성·이름 변경 등 `bookmark_folders`를 읽는 API가 전부 실패한다.
- `sql/add_fcm_session_family.sql` **반드시 BE 코드 배포 전에 실행** —
  `fcm_tokens.session_family_id` 컬럼과 인덱스를 추가한다. 컬럼이 없으면 FCM 토큰
  등록·발송 쿼리가 즉시 SQL 오류로 실패한다(`ddl-auto: none`이라 애플리케이션 기동
  자체는 됨).
- `sql/add_member_deletion_requested_at.sql` **반드시 BE 코드 배포 전에 실행** —
  `members.deletion_requested_at` 컬럼과 만료 조회용 부분 인덱스를 추가한다. 컬럼이
  없으면 `TableMember` 매핑이 깨져 모든 member 조회(로그인 포함)가 즉시 실패한다
  (`add_member_auth_columns.sql`과 같은 경고).
- 기존 EventBridge 룰(`link-sphere-feed-crawl`)에 타겟 추가 필요 — BE 배포 후
  `{"linksphereJob":"account-purge"}`를 prod에 수동으로 한 번 트리거해 정상 동작·
  멱등성(중복 익명화 없음)을 확인한 다음 타겟을 추가한다(`docs/DEPLOY.md` 10장).
  전용 룰을 새로 만들지 않는다 - 새 권한(`add-permission`) 없이 기존 룰의 권한을
  그대로 쓴다. 4일마다 실행(feed-crawl과 같은 주기). **이 배포 이후 18일 안에**
  타겟을 추가해야 한다(14일 유예 + 최대 4일 실행 간격) — 늦어지면 유예 만료 계정이
  숨겨진 채로 남고 익명화만 미뤄진다(데이터 손상은 없음).
- FE 의존: `TokenResponse.deletionCancelled` 필드 추가. 배포 순서 무관 — 구버전 FE는
  이 필드를 무시하고, 신버전 FE는 BE가 아직 이 필드를 안 보내도(구버전 BE) 기본값
  `undefined`로 안전하게 처리한다.

## [0.10.0] - 2026-09-14

### Added

- `comment` 내 댓글 목록 조회 API(`GET /comment/my`) 추가
  <details><summary>배경·구현</summary>

  자기가 단 댓글을 다시 찾을 방법이 앱에 없어 FE에 "내 댓글" 화면을 추가하기로 했는데,
  BE에는 댓글을 글 단위(`GET /post/{postId}/comment`)로만 조회할 수 있었고
  `CommentRepository`에 `userId` 기반 조회 메서드 자체가 없었다. `findMyComments`를
  `join fetch c.post`로 추가해 원글 제목까지 N+1 없이 한 번에 가져오고, 응답은 기존
  `CommentResponse`를 확장하지 않고 별도 `MyCommentResponse`/`MyCommentPageResponse`로
  분리했다(기존 응답에 필드를 더하면 `GET /post/{postId}/comment` 계약까지 바뀌므로).
  가시성 게이트(`p.isPrivate = false OR p.userId = :userId`)는 `PostRepositoryImpl`의
  목록 조회 게이트와 동일한 기준을 그대로 적용했다 - 댓글을 단 뒤 원글이 비공개로
  전환되면 목록에서도 제외된다. 톰스톤(`isDeleted`) 댓글은 내용이 이미
  `"삭제된 댓글입니다."`로 덮여 있어 제외했다. 페이지네이션은 기존 `PostPageResponse`와
  동일한 offset 방식(`page`/`size`/`totalElements`/`totalPages`/`last`)을 따른다.
  (`CommentRepository.kt`, `CommentDTO.kt`, `CommentService.kt`, `CommentController.kt`,
  [PR #15](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/15))

  </details>

- `post` YouTube 영상 설명을 인라인 JSON에서 추출해 AI 요약 본문으로 사용
  <details><summary>배경·구현</summary>

  YouTube watch 페이지의 HTML 본문 텍스트는 실측 358자(전부 푸터)뿐이라, 위 본문 하한 도입
  전에는 이 358자를 그대로 요약해 "실제 내용은 구글 관련 하단 링크입니다"라고 Gemini가
  실토하는 가짜 요약이 COMPLETED로 쌓였다(운영 174건 중 YouTube가 57건, 33%). 페이지가
  인라인 `<script>`에 심는 `ytInitialPlayerResponse` JSON의 `videoDetails.shortDescription`에
  실제 영상 설명(실측 2,375자)이 있어 이를 본문으로 쓴다. 이 JSON은 70KB가 넘고 중첩
  객체·문자열 리터럴 안에도 `}`·`;`가 섞여 있어 정규식으로 끝을 잘라내는 방식은 쓰지 않았다
  - 여는 `{`의 위치만 찾고 그 지점부터 Jackson 스트리밍 파서에 "JSON 값 하나만 읽으라"고
    시켜, 뒤에 붙는 트레일링 스크립트 코드를 무시하게 했다. 제목 체인에도 `videoDetails.title`을
    추가하고, oEmbed 호출은 제목·썸네일이 이미 채워졌으면 왕복을 건너뛰는 폴백으로
    격하했다(부수적으로 oEmbed URL 인코딩 누락과 무제한 타임아웃도 함께 고쳤다).
  (`UrlMetadataExtractor.kt`, [PR #5](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/5))

  </details>

### Removed

- `post` `PostResponse.userId` 필드 제거 - 같은 응답의 `author.id`와 값이 중복이었다
  <details><summary>배경·구현</summary>

  게시글 생성/목록/상세/수정/가시성변경 응답이 공유하는 `PostResponse`에 `userId`와
  `author.id`가 동시에 존재했고 값은 항상 같았다(둘 다 `TablePost.userId` 기반). FE
  전수 조사 결과 `userId`를 읽는 코드가 없고 작성자 판별은 전부 `author.id`를 쓰고
  있어(`link-sphere_FE_NEW` `usePostCard.ts`의 `isOwner` 판정 등) FE에서 먼저 타입을
  제거한 뒤, 같은 중복을 BE 응답에서도 제거했다. BE 내부에서도 `PostResponse.userId`를
  읽는 코드는 없었다(생성 지점 1곳, 테스트 스텁 1곳뿐).
  (`PostDTO.kt`, `PostService.kt`, `FeedItemProcessorTest.kt`, [커밋 00ae086](https://github.com/BAECHAN/link-sphere_BE_NEW/commit/00ae0865d824c78dca10ee552ba1d3d43a4b0283))

  </details>

- `category`/`comment`/`auth`/`bookmark` 응답에서 FE가 안 쓰는 필드 제거
  <details><summary>배경·구현</summary>

  `post.userId`와 같은 방식(FE 전수 조사로 실제 소비처가 0곳인지 확인)으로 다른
  엔티티 응답도 재검토했다. BE 내부에서도 아래 필드를 읽는 코드는 없었다(전부 값을
  채우는 지점만 있었음).

  - `CategoryResponse`: `slug`/`sortOrder`/`createdAt` 제거 (`CategoryDTO.kt`).
    `/common/category-option/{slug}` 엔드포인트는 경로 파라미터로 slug를 받아
    엔티티를 조회하므로 응답 필드 제거와 무관 - FE도 이 엔드포인트를 호출하지 않음
  - `CommentResponse`: `userId`(`author.id`와 중복)/`postId`/`updatedAt` 제거
    (`CommentDTO.kt`, `CommentService.kt`)
  - `AccountResponse`: `email`/`created_at`/`updated_at` 제거 (`AuthDTO.kt`,
    `AuthService.kt`). `role`은 유지 - 어드민 기능 계획 여지가 있어 이번 범위에서
    제외
  - `FolderResponse`: `createdAt`/`updatedAt` 제거 (`BookmarkFolderDTO.kt`,
    `BookmarkFolderService.kt`). `lastUsedAt`(정렬·필터에 실제로 쓰임)과
    `sortOrder`는 유지

  범위 밖(이번엔 손 안 댐): `BookmarkFoldersResponse`의 `postId`/`isBookmarked`/
  `folderIds`(FE가 응답 자체를 안 읽음 - 필드 제거보다 큰 결정이라 별도 논의 필요).
  ([커밋 83ff44b](https://github.com/BAECHAN/link-sphere_BE_NEW/commit/83ff44b358a554fdf45f0885fe8e548796dcf1d6))

  </details>

### Fixed

- `infra` permitAll 경로의 존재하지 않는 정적 리소스가 500을 반환하던 문제
  <details><summary>배경·구현</summary>

  `/swagger-ui/**`·`/v3/api-docs/**`는 permitAll이라 인증 필터는 통과하는데, 그 아래
  실제로 없는 리소스를 요청하면 Spring이 던지는 `NoResourceFoundException`을 잡아줄
  전용 핸들러가 없어 catch-all(`Exception::class`)로 떨어져 500으로 응답했다(완전히
  무관한 경로는 `anyRequest().authenticated()`가 먼저 401로 막아 이 문제가 permitAll
  경로에서만 재현됐다). `NoResourceFoundException` 전용 핸들러를 추가해 404로 응답한다.
  (`GlobalExceptionHandler.kt`, [PR #14](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/14))

  </details>

- `post` YouTube 글의 AI 요약이 생성되지 않던 문제 수정 - 영상 설명을 Data API로 가져온다
  <details><summary>배경·구현</summary>

  2026-09-08 04:18 UTC부터 YouTube가 Lambda(AWS ap-northeast-1) IP에 watch 페이지를 200 OK +
  본문 94자짜리 빈 셸로 내려주기 시작했다(아래 항목의 "- YouTube" 제목 문제와 같은 원인).
  같은 User-Agent로 가정용 IP에서 요청하면 정상 HTML(1.4MB)이 오므로 IP 기반 차단이다. 그
  결과 `ytInitialPlayerResponse`를 못 찾아 `pageContent = null`이 되고, `PostService.createPost`가
  `aiStatus = NONE`으로 두고 `PostCreatedEvent`를 아예 발행하지 않아 YouTube 글의
  요약·태그·카테고리가 전부 비었다(9/8~9/9 사이 3건). oEmbed는 여전히 200이지만 응답에
  description 필드가 없어 본문 소스가 못 된다. YouTube Data API v3 `videos.list?part=snippet`으로
  영상 설명을 가져오도록 폴백을 추가했다. YouTube URL이면 Data API를 1순위로 시도하고,
  실패하면(키 없음·쿼터 초과·삭제된 영상 등) 기존 스크래핑 → oEmbed 경로로 그대로 떨어진다 -
  차단되지 않은 IP(로컬·백필 실행 환경)에서는 Data API 실패 후 스크래핑이 그대로 성공해
  왕복도 쿼터도 늘지 않고, 차단 상태에서는 Data API가 스크래핑 자리를 대신하므로 등록
  요청 경로의 왕복 수는 종전과 같다. 키는
  `YOUTUBE_API_KEY`(Lambda 환경변수 / `application-secret.yml`의 `youtube.api.key`)로 주입하며,
  비어 있으면 종전 동작으로 조용히 폴백한다.
  (`UrlMetadataExtractor.kt`, `infra/youtube/YoutubeVideoClient.kt`, `docs/AI-ASYNC-PROCESSING.md`, [PR #11](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/11))

  </details>

- `post` 글 수정 화면에서 제목을 비워도 재수집되지 않고, YouTube 껍데기 페이지의 제목이 "- YouTube"로 저장되는 문제 수정
  <details><summary>배경·구현</summary>

  두 버그가 맞물려 있었다. 하나, 수정 폼 placeholder는 "제목 (비워두면 자동으로 가져와요)"라고
  약속하지만 `PostService.updatePost`는 URL이 바뀔 때만 재크롤링했다 - 제목만 비운 수정은
  `request.title?.takeIf { it.isNotBlank() } ?: post.title`에서 조용히 무시되고 기존 제목이
  그대로 남았다. 둘, YouTube 글 등록 시 데이터센터 IP(Lambda)가 og:title 없는 껍데기 페이지를
  받으면 `<title>`인 "- YouTube"가 제목으로 채택됐는데(실측: 프로덕션에서 본문 94자짜리 껍데기
  응답), `WeakTitleDetector.isWeak`는 앞의 "- "까지 포함한 문자열을 hostname과 비교해 이걸
  약한 제목으로 판정하지 못했고, oEmbed 폴백도 `title == url.take(100)`(크롤링 완전 실패)만
  잡아 발동하지 않았다.

  `updatePost`의 재수집 트리거를 "URL 변경 OR 제목 비움" 둘로 넓히되, 제목만 비운 경우는
  설명·태그·AI 요약을 덮지 않는 순수 폴백으로 남긴다 - 제목이 빈약한 페이지는 본문·썸네일도
  못 긁히는 같은 껍데기 페이지라, 전면 덮어쓰기를 하면 제목 하나 고치려다 나머지를 잃는다.
  `WeakTitleDetector`는 제목 양 끝의 구분자(`-–—|·:`)만 떼어내고 남은 문자열을 hostname과
  영숫자 정규화로 비교해 "- YouTube"·"| GitHub" 같은 사이트명 접미사만 남은 제목을 잡는다
  (가운데 구분자는 쪼개지 않아 "리액트 19 릴리즈 - React Blog" 같은 정상 제목은 그대로 둔다).
  `UrlMetadataExtractor`의 oEmbed 폴백 발동·채택 조건도 이 `isWeak` 판정으로 통일했다.
  (`PostService.kt`, `WeakTitleDetector.kt`, `UrlMetadataExtractor.kt`, [PR #7](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/7))

  </details>

- `post` AI 요약 백필 도구가 도메인 지정 재분석과 건수 분할 실행을 지원하도록 확장
  <details><summary>배경·구현</summary>

  크롤링이 200을 받았지만 본문이 껍데기라 그것을 요약한 가짜 요약이 이미 `aiStatus=COMPLETED`로
  확정된 글(YouTube 57건)은 기존 백필 대상 조건(요약 null, 또는 PENDING/FAILED 1시간 경과)
  어디에도 걸리지 않는다 - 요약도 있고 상태도 COMPLETED이기 때문이다. `--url-like=<문자열>`
  인자로 도메인 부분 일치 글을 강제로 재분석 대상에 합칠 수 있게 했다. Gemini 무료 티어
  일일 쿼터 때문에 한 번에 다 돌리면 후반부가 통째로 429 → FAILED가 되므로(과거 27건 실행 중
  실제로 겪은 사고), `--limit=<n>`으로 나눠 돌릴 수 있게 했다. dry-run 출력에도 `aiStatus`를
  덧붙여 재분석 전에 어떤 상태의 글을 덮어쓰려는 것인지 미리 확인할 수 있다.
  (`PostAiBackfillRunner.kt`, `PostRepository.kt`, [PR #5](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/5))

  </details>

- `post` 크롤링 본문이 껍데기(네비게이션·푸터·봇 차단 안내)뿐이면 빈 문자열이 아니라 null로 떨궈 RSS 폴백이 다시 동작하도록 수정
  <details><summary>배경·구현</summary>

  운영 AI 요약이 절반 가까이 비는 문제를 조사한 결과, `UrlMetadataExtractor`가 긁어온 본문에
  최소 길이 검사가 없어 YouTube 푸터(358자)·네이버 D2 네비게이션(150자) 같은 껍데기 텍스트를
  정상 본문으로 취급하고 있었다. 더 심각한 건 `doc.body().text()`가 빈 문자열을 돌려줘도
  `.ifEmpty { null }`이 없어 `""`(non-null)로 흘러가, `PostService.createPost`와
  `PostAiBackfillRunner`의 RSS 폴백 엘비스(`metadata.pageContent ?: fallbackContent`)가 영구히
  발동하지 않는 결함이 있었다. 본문 하한(1,000자)을 두고 미달이면 JSON-LD `articleBody` →
  JSON-LD `description` → `og:description`(각 40자 이상) 순으로 폴백하며, 그마저 없으면 null을
  돌려 AI 잡 자체를 스킵(`aiStatus=NONE`)한다. 403(Cloudflare·AWS IP 차단) 응답도
  `ignoreHttpErrors`로 받아 최소한 `og:title`은 건지되, 에러 페이지의 `<title>`(예: "Just a
  moment...")이 제목으로 승격되지 않도록 2xx가 아닐 때는 `og:title`만 인정한다.
  (`UrlMetadataExtractor.kt`, `PostService.kt`, [PR #5](https://github.com/BAECHAN/link-sphere_BE_NEW/pull/5))

  </details>

## [0.9.0] - 2026-09-06

### Added

- `post` RSS 피드를 4일마다 자동 수집해 봇 계정 명의로 게시글 등록
  <details><summary>배경·구현</summary>

  서비스 초기라 사용자가 링크를 등록해야만 피드가 채워지는데, 콘텐츠가 없으면 신규
  방문자에게 보여줄 게 없다. 봇 계정(`members.is_bot`)이 큐레이션된 RSS/Atom 피드
  9개를 4일에 1회, 소스당 최대 1건·전체 최대 5건 수집해 공개 게시글로 등록하도록
  했다(최초 구현은 1일 1회·소스당 2건·전체 15건이었으나, 메인 피드 정렬이
  `created_at DESC` 단독이라 하루치 배치가 사용자 글을 첫 페이지 밖으로 밀어내는
  문제가 있어 릴리즈 전 축소했다 — 소스 순회 순서도 매번 셔플해 상한에 걸려
  잘리는 소스가 고정되지 않게 했다). 등록 경로는 `PostService.createPost`를
  그대로 재사용해(별도 저장 로직 없음) SSRF 검증·크롤링·AI 요약/분류가 사람이
  올린 글과 완전히 동일하게 적용된다.

  피드 fetch와 항목별 크롤링을 한 Lambda 호출에서 다 하면 타임아웃(120초)을
  넘기므로, 기존 AI 비동기 처리와 같은 self-invoke shape로 쪼갰다 — EventBridge
  cron이 호출하는 Stage A(`FeedCrawlService.collectAndDispatch`)가 후보 URL만
  모아 5건씩 self-invoke로 넘기고, Stage B(`processFeedItemJob`)가 실제 게시글을
  만든다. 항목마다 별도 빈(`FeedItemProcessor`)을 통해 호출해 `@Transactional`이
  실제로 적용되게 했다 — 같은 클래스 안에서 직접 호출하면 Spring 프록시를
  우회해 트랜잭션 경계가 무시된다.

  중복 등록 방지는 `posts.url`에 unique를 걸지 않고(사람 사용자가 같은 링크를
  각자 등록하는 정상 동작을 깨고, 실DB에 이미 중복 URL이 있어 마이그레이션 자체가
  실패했을 것) 봇 전용 원장 테이블 `feed_items`(정규화 URL + unique)로 분리했다.

  게시글 목록 `GET /post`에 `filter=excludeBots` 값을 추가해 봇 글을 뺄 수 있다
  (FE 스위치 UI 동반, 기본 OFF).

  (`domain/feed/`(신규), `domain/member/TableMember.isBot`,
  `domain/post/PostRepositoryImpl`의 `excludeBots` 필터, `LambdaHandler`의
  `feed-crawl`/`feed-item` 분기, `infra/aws/FeedJobDispatcher`)

  </details>

- `bookmark` 게시글 목록에 "최근 열람순"(`sort=viewed`) 정렬 추가
  <details><summary>배경·구현</summary>

  북마크 폴더 목록에 이미 붙인 "최근 저장한 폴더"의 연장선. 기존 `posts.view_count`는
  전역 누적 카운터(`sort=views`가 쓰는 값)라 "누가 언제 봤는지"가 없어서, 사용자당
  게시글당 마지막 열람 시각만 upsert로 기록하는 `post_views` 테이블을 새로 추가했다
  (append log가 아니라 행 하나만 유지해 무한정 쌓이는 문제를 원천적으로 없앰). 기록
  시점은 `getPostById`의 기존 `incrementViewCount` 바로 옆 — 로그인 사용자만 기록,
  비로그인은 스킵. 정렬 쿼리는 `TablePost`와 JPA 연관관계가 없어 JOIN 대신, 이미
  파일에 있던 폴더 EXISTS 필터와 같은 상관 서브쿼리 모양으로 구현했고, 한 번도 안
  본 글은 `COALESCE`로 아주 오래된 값으로 치환해 맨 뒤로 밀리게 했다.
  (`TablePostView.kt`(신규), `PostViewRepository.kt`(신규), `PostService.getPostById`,
  `BookmarkRepositoryImpl.kt`)

  DB 마이그레이션 필요: `sql/create_post_views.sql`을 BE 배포 **전에** 먼저 실행할 것
  (순서가 바뀌면 upsert가 테이블 없음 에러로 실패한다).

  </details>

### Changed

- `comment` 댓글·답글 본문 길이를 UTF-8 6,000바이트로 제한
  <details><summary>배경·구현</summary>

  긴 댓글을 등록하면 CloudFront WAF(`AWSManagedRulesCommonRuleSet`의 `SizeRestrictions_BODY`,
  요청 바디 8,192바이트 초과 차단)가 요청을 Lambda에 닿기 전에 잘라 403 HTML
  (`Request blocked.`)을 반환했다. 실측으로 8,189바이트는 Lambda까지 도달(401), 8,219바이트는
  WAF 차단(403) — 앱 에러 처리를 전혀 타지 못해 사용자에게 이유를 알릴 수단이 없었다.

  WAF의 이 차단 자체는 건드리지 않았다 — 완화(Count 오버라이드)를 시도했으나 대체 크기
  제한 룰(`SizeConstraintStatement`)이 CloudFront Pro 플랜(월 $15 정액제) 전용이라 Free
  플랜인 이 계정에서 거부됐고, Count만 적용하면 WAF의 바디 크기 방어가 완전히 사라져
  Lambda 자체 한도(6MB)까지 열려 비용·보안 노출이 생기므로(자세한 검토는 FE
  `docs/DECISIONS.md` 참고) 원복했다. 대신 앱이 그 8KB 벽 안쪽에서 여유 있게 동작하도록
  상한을 잡고, WAF 차단 대신 앱이 먼저 400으로 이유를 말하게 했다.

  검증 대상은 `buildFinalContent` 이전의 사용자 입력 `content`다 - 이미지 URL을 이어붙인
  최종 본문을 재면 FE가 같은 값을 계산할 수 없고(수정 폼은 `splitContentImages`로 URL을
  떼어낸 텍스트만 갖는다), 이미지를 붙일 때마다 텍스트 예산이 몰래 줄어든다. 6,000바이트는
  이미지 URL 5개(~650B)·JSON 봉투를 더해도 8,192B 벽에 여유 있게 들어가도록 잡은 값이다.
  (`CommentService.createComment`/`createReply`/`updateComment`,
  `CommentService.MAX_COMMENT_CONTENT_BYTES`)

  </details>

- `infra` PR·배포 파이프라인에 ktlint·테스트 게이트 추가
  <details><summary>배경·구현</summary>

  지금까지 `deploy.yml`(push:main 전용)이 `ktlintCheck shadowJar`만 실행해 `src/test`의
  테스트 22개가 CI에서 한 번도 돌지 않았고, PR 단계에는 검사 워크플로우 자체가 없었다.
  `ci.yml`(신규, `pull_request` 트리거)을 추가해 `ktlintCheck test`를 돌리고,
  `deploy.yml`도 `shadowJar` 전에 `test`를 함께 실행하도록 바꿨다.
  (`.github/workflows/ci.yml`(신규), `.github/workflows/deploy.yml`)

  </details>

### Fixed

- `post` AI 요약 백필 도구가 FAILED로 확정된 글도 재분석하도록 확장
  <details><summary>배경·구현</summary>

  배포 직후 백필(`tools/PostAiBackfillRunner`)을 프로덕션에 돌려 확인한 결과,
  원인 ① 수정(위 항목) 이전에 이미 `aiStatus=FAILED`로 확정된 게시글은 대상
  조건(`aiSummary`가 빈 봇 글 / `PENDING`에 고착된 글)에 걸리지 않아 재분석되지
  않았다. `PostRepository.findAllByAiStatusAndCreatedAtBefore(AiStatus, ...)`를
  `findAllByAiStatusInAndCreatedAtBefore(List<AiStatus>, ...)`로 바꿔
  `PENDING`과 `FAILED`를 함께 대상으로 삼는다.

  같은 백필 실행 중 Gemini 무료 티어 일일 쿼터가 소진돼(`429`) 일부 게시글이
  새로 `FAILED`로 남았다 — 코드 버그가 아니라 쿼터 문제이므로, 쿼터가 복구된
  뒤 `--commit`을 다시 실행하면 이 확장으로 함께 복구된다.

  (`domain/post/PostRepository.kt`, `tools/PostAiBackfillRunner.kt`)

  </details>

- `post` AI 요약이 비어도 태그·제목·카테고리는 저장하도록 수정
  <details><summary>배경·구현</summary>

  YouTube·d2.naver.com처럼 JS로 렌더돼 크롤링 본문이 사실상 비는 페이지는 Gemini가
  정상 응답(200)하면서도 SUMMARY만 비워 보내는데, 그동안은 `PostAiService`가 이를
  예외로 던져 같은 응답에서 얻은 태그·제목·설명·카테고리까지 통째로 버리고
  `aiStatus=FAILED`로 남겼다. 판정 기준을 "요약이 있는가"에서 "뭐라도 건졌는가"로
  바꿔, 요약 외 항목 중 하나라도 새로 얻었으면 `aiStatus=COMPLETED` + `aiSummary=null`
  로 부분 저장한다. API 키 만료 등으로 응답 자체가 실패해 아무것도 못 건진 경우만
  `FAILED`로 남긴다 — `FAILED` 비율은 운영상 Gemini 쿼터 초과 신호로 쓰이므로 이
  구분을 지켜야 지표가 오염되지 않는다. 빈 요약은 순수 폴백이라 기존 `aiSummary`를
  덮지 않는다.

  Gemini 프롬프트에도 "요약 규칙"을 추가해 본문이 부족하면 SUMMARY를 비우고 제목만
  보고 지어내지 말라는 지침을 명문화했다(관측된 기존 동작을 계약으로 승격).

  (`domain/post/PostAiService.kt`, `infra/ai/GeminiService.kt`)

  </details>

- `post` 크롤링이 차단된 RSS 봇 글에 피드 본문으로 AI 요약 생성
  <details><summary>배경·구현</summary>

  RSS 봇으로 등록된 게시글 17건 전부 `aiSummary`가 비어 있었다. 원인은 코드가
  아니라 대상 URL이었다 — `PostService.createPost`는 크롤링(`UrlMetadataExtractor`)이
  성공해야만 AI 이벤트를 발행하는데, `news.hada.io`(GeekNews)·`medium.com`이
  봇 UA를 403으로 차단해 크롤링이 실패하고 AI 파이프라인 자체가 조용히 스킵됐다
  (7건). 나머지 10건은 로컬 `FeedCrawlRunner --commit`으로 등록돼 self-invoke가
  스킵되면서 `aiStatus=PENDING`에 고착됐다(별개 원인, 알려진 로컬 제약).

  실제 RSS 피드에는 크롤링이 막힌 두 소스 모두 본문이 들어 있었다(Medium
  `content:encoded`, GeekNews Atom `content`) — `FeedParser`가 이를 파싱만 하고
  버리고 있어서 `FeedEntry`에 `content` 필드를 추가하고 HTML을 평문으로 정규화해
  `FeedCrawlItem` → `PostService.createPost`까지 흘려보냈다. `PostCreateRequest`에
  필드를 추가하지 않고 `createPost(userId, request, fallbackContent = ...)`처럼
  별도 파라미터로 뺐다 — `PostCreateRequest`는 `PostController`의 `@RequestBody`로
  바인딩되므로, 여기에 본문 필드를 넣으면 로그인한 누구나 Gemini 프롬프트에 임의
  텍스트를 주입할 수 있게 된다. `fallbackContent`는 크롤링이 실패했을 때만,
  그것도 봇 경로에서만 채워지고 사람이 등록하는 기존 경로는 항상 null이라
  동작이 그대로다.

  기존 17건은 `tools/PostAiBackfillRunner`(신규, 로컬 1회성 도구)로 백필했다 —
  재크롤링 또는 RSS 폴백으로 본문을 구해 `PostAIService.processAiJob`을 직접
  동기 호출한다(로컬은 self-invoke가 스킵되므로 이벤트 발행 경로를 쓰면 안 된다).
  대상은 봇 글 한정이 아니라, self-invoke 전환(2026-07~08) 이전 컨테이너 freeze
  결함으로 사람이 등록한 글이 `aiStatus=PENDING`에 고착된 건까지 포함하도록
  넓혔다 — 재크롤링 절차가 소유자와 무관하게 동일하기 때문이다. 방금 등록돼
  self-invoke가 진행 중인 글과 충돌하지 않도록 생성된 지 1시간 지난 것만 본다.

  피드 소스 가용성도 재확인했다: 우아한형제들 기술블로그는 피드 fetch 자체가
  Lambda(AWS IP 대역)에서 403이라 비활성화했고, 반대로 네이버 D2는 시딩 당시
  "접근 미확인"으로 꺼져 있었는데 재확인 결과 정상이라 활성화했다
  (`sql/update_feed_sources_availability.sql`). 소스별 가능/불가능 전체 표는
  `docs/RSS-FEED-BOT.md` 참고.

  (`domain/feed/FeedParser.kt`, `domain/feed/FeedDTO.kt`,
  `domain/feed/FeedCrawlService.kt`, `domain/feed/FeedItemProcessor.kt`,
  `domain/post/PostService.kt`, `domain/post/PostRepository.kt`,
  `tools/PostAiBackfillRunner.kt`(신규), `tools/FeedCrawlRunner.kt`)

  DB 변경 필요: `sql/update_feed_sources_availability.sql` 실행 (마이그레이션
  아님, `feed_sources.enabled` 갱신 2건).

  </details>

- `bookmark` "최근 열람순" 정렬에서 미열람 글끼리 순서가 매번 흔들리던 문제
  <details><summary>배경·구현</summary>

  정렬 기준이 `COALESCE(viewedAt, 1970-01-01)` 한 줄뿐이었는데, 한 번도 안 본 글은
  전부 이 값이 똑같아(동점) DB가 그 안의 순서를 보장하지 않았다 — 실행할 때마다
  쿼리 플래너·버퍼 캐시 상태에 따라 달라질 수 있는, SQL 스펙상 원래 그런 동작이다.
  2차 정렬로 `bookmarks.created_at DESC`(= "latest" 정렬과 같은 기준)를 추가해
  동점을 없앴다 — 북마크 생성 시각은 마이크로초 단위라 사실상 항상 유일하다(실DB로
  확인: 미열람 25건, 생성 시각 고유값도 25건). (`BookmarkRepositoryImpl.kt`)

  </details>

- `post` og:image가 루트 상대경로인 사이트를 크롤링하면 잘못된 도메인으로 이미지 요청
  <details><summary>배경·구현</summary>

  `UrlMetadataExtractor`가 `og:image`를 Jsoup `attr("content")`로 raw 값 그대로 읽어,
  `/img/thumb.png`처럼 루트 상대경로를 내려주는 사이트(나무위키 등)의 값을 그대로
  저장했다. FE가 이를 `<img src>`에 그대로 넣으면 자기(link-sphere) 도메인 기준으로
  해석돼 CloudFront/S3에 `/img/apple_icon.png` 같은 존재하지 않는 경로를 요청,
  403(`AccessDenied`)이 콘솔에 남았다. `attr("abs:content")`로 바꿔 크롤링 시점의
  최종 URL(리다이렉트를 다 따라간 뒤의 URL) 기준으로 절대 URL화한다 - 실패 시(속성
  자체가 없는 등) 빈 문자열이라 기존 `attr("content")`로 폴백해 동작을 보존한다.
  (`UrlMetadataExtractor.kt`)

  </details>

### Migration

- `sql/backfill_relative_og_image.sql` 실행 완료 - 위 버그로 이미 저장된 상대경로
  `og_image`/`link_og_image`를 NULL로 백필(posts 6건, comments 0건). 이런 값은
  지금도 렌더에 실패해 화면에는 이미 안 보이므로 사용자가 보는 결과는 그대로이고
  잘못된 요청만 사라진다. 프로토콜-상대경로(`//host/...`)는 브라우저가 올바르게
  해석하므로 대상에서 제외했다.
- `sql/create_feed_sources.sql` 실행 완료 — `members.is_bot` 컬럼 추가 + 봇 계정
  1행(`bot@link-sphere.local`, BCrypt 형식이 아닌 비밀번호로 로그인 자체를 봉쇄) +
  `feed_sources`/`feed_items` 테이블 + 피드 소스 9개 시딩(네이버 D2는 접근 확인
  실패로 `enabled=false`로 시딩). **반드시 BE 코드 배포 전에 실행해야 한다** —
  `TableMember.isBot`이 매핑된 상태로 컬럼이 없으면 모든 member 조회(로그인 포함)가
  즉시 실패한다.
- EventBridge 스케줄 룰(`link-sphere-feed-crawl`) 생성 완료 — 배포 직후 Stage A
  (`{"linksphereJob":"feed-crawl"}`)를 prod에 수동으로 한 번 트리거해 정상 동작·
  멱등성(중복 미생성)을 확인한 다음 만들었다(`docs/DEPLOY.md` 8장). 매일 UTC 22:00
  (KST 07:00) 실행.
- FE 의존: `GET /post`의 `filter` 파라미터에 `excludeBots` 값 지원 필요. 배포 순서
  무관 — 구버전 BE는 모르는 filter 값을 조용히 무시하고, 구버전 FE는 이 값을
  아예 보내지 않는다.

## [0.8.0] - 2026-08-13

### Added

- `post` 크롤링 실패 시 게시글 제목·설명을 AI가 대신 채움
  <details><summary>배경·구현</summary>

  크롤링이 `og:title`/`<title>`을 못 건져 제목이 URL 문자열로 남거나
  (`WeakTitleDetector`로 판정), `og:description`이 없어 설명이 계속 비어 있던 경우를 AI
  분석 잡이 페이지 내용을 보고 대신 채운다. 기존 `GeminiService.analyzeContent` 프롬프트에
  `TITLE`/`DESCRIPTION` 섹션만 추가한 것이라 Gemini 호출 횟수는 늘지 않았고, 크롤링이 이미
  건진 값은 절대 덮지 않는 순수 폴백이다(URL 수정 시 새 크롤링 값이 없어졌을 때도 동일하게
  적용됨). 크롤링 자체가 실패해 페이지 내용이 없는 경우(AI 잡 자체가 발행되지 않음)는 이번
  범위에서 제외했다. 이미 비동기로 도는 AI 잡 안에서 처리되므로 등록 응답에는 반영되지 않고
  재조회해야 보인다(FE 변경 없음, `docs/AI-ASYNC-PROCESSING.md` 참고).
  (`GeminiService.kt`, `WeakTitleDetector.kt`, `PostAiService.kt`)

  </details>

- `comment` 이미지 첨부 개수 서버측 5장 제한 추가
  <details><summary>배경·구현</summary>

  FE에 첨부 버튼·드래그앤드롭이 새로 생기며 1회 첨부 개수에 사실상 상한이 없던 게
  두드러지게 됐다. `createComment`/`createReply`/`updateComment` 세 곳 모두
  `images.size`가 5를 넘으면 400(`INVALID_INPUT`)으로 거부한다 —
  `IllegalArgumentException`을 쓰면 `GlobalExceptionHandler`가 404로 잘못 매핑하므로
  기존 `InvalidInputException`을 재사용했다. (`CommentService.kt`)

  </details>

- `upload` 서명 URL 발급 시 이미지 확장자 allowlist 적용
  <details><summary>배경·구현</summary>

  기존엔 영숫자만 걸러내 `exe`·`sh`도 통과했다. FE가 실제로 다루는 이미지 포맷(`jpg`,
  `jpeg`, `png`, `gif`, `webp`, `avif`, `heic`, `heif`, `svg`)으로 제한한다.
  (`UploadService.kt`)

  </details>

- `upload` 서명 URL 미제출 고아 이미지 정리 도구 추가 (로컬 전용, 자동화 아님)
  <details><summary>배경·구현</summary>

  댓글 이미지 5장 확장으로 이 노출이 최대 5배로 늘어난다. 이 코드베이스에 admin/role
  개념이 없어 REST 엔드포인트로 노출하면 로그인한 아무나 전체 버킷을 조회·삭제할 수 있게
  되므로, `@Profile("cleanup-orphans")`로 가드된 `CommandLineRunner`로 개발자가 필요할 때
  로컬에서 직접 실행하는 형태로 만들었다. Lambda는 `LambdaHandler`가 별도 진입점이라
  `main()`을 거치지 않으므로 배포에는 영향이 없다. 기본은 dry-run(보고만)이고 `--delete`
  인자를 줘야 실제 삭제한다. (`tools/OrphanImageCleanupRunner.kt`,
  `CommentRepository.findAllContent`, `MemberRepository.findAllImageUrls`,
  `SupabaseStorageService.listAllObjectUrls`)

  </details>

- `auth` 이메일 중복확인 엔드포인트 신설 (비로그인 공개)
  <details><summary>배경·구현</summary>

  `GET /auth/email-availability` 신설 — 가입 화면 실시간 이메일 중복확인. 지금까지
  이메일 중복 여부는 가입을 실제로 시도해 409를 받아야만 알 수 있었다.
  (`AuthController.checkEmailAvailability`, `MemberService.isEmailAvailable`)

  </details>

- `auth` 닉네임 중복확인 엔드포인트를 비로그인에서도 호출 가능하도록 확장
  <details><summary>배경·구현</summary>

  `GET /auth/account/nickname-availability`. 기존엔 `Principal` 필수라 마이페이지(로그인
  후)에서만 쓸 수 있었다. `Authentication?`으로 바꿔 익명 요청(가입 화면)도 허용하되,
  로그인 상태면 여전히 본인의 현재 닉네임은 중복에서 제외한다.
  (`AuthController.checkNicknameAvailability`, `MemberService.isNicknameAvailable`,
  `SecurityConfig`)

  </details>

- `bookmark` 폴더 목록 응답에 최근 저장 시각(`lastUsedAt`) 추가
  <details><summary>배경·구현</summary>

  FE 북마크 폴더 목록 "최근 저장한 폴더" 상단 구획용. 새 컬럼·마이그레이션 없이 기존
  `bookmark_folder_items.created_at`을 `MAX(...) GROUP BY folder_id`로 배치 조회해
  폴더별로 매핑한다(`countByFolderId`와 동일한 N+1 방지 패턴, 쿼리 1회 고정). 한 번도
  저장 안 된 폴더는 `null`. 기존 필드 유지 + 신규 nullable 필드 추가라 하위 호환.
  (`BookmarkFolderItemRepository.findLastUsedByUserIdGroupByFolderId`,
  `BookmarkFolderDTO.FolderResponse`, `BookmarkFolderService.getFolders`)

  </details>

- `post` 게시글 등록 시 북마크 폴더를 함께 지정 가능
  <details><summary>배경·구현</summary>

  `POST /post` 요청에 `bookmark`/`folderIds` 필드 추가. 지금까지는 등록 후 별도로
  `POST /bookmark/{postId}/folders/{folderId}`를 호출해야 폴더에 담을 수 있었다.
  `PostService.createPost` 트랜잭션 안에서 `InteractionService.addBookmarkFolder`와
  동일한 검증·insert 순서(멱등 `insertIgnoreConflict`)로 북마크+폴더 소속을 함께
  생성한다. 존재하지 않거나 남의 폴더 ID가 오면 게시글 등록 자체가 404/403으로
  롤백된다(크롤링 결과도 함께 버려짐). 두 필드 모두 기본값(`false`/`null`)이 있어 기존
  요청은 영향 없음. 응답 `userInteractions.isBookmarked`/`bookmarkFolderIds`는 기존
  `convertToResponse` 로직이 그대로 채운다(응답 DTO 변경 없음). (`PostDTO.PostCreateRequest`,
  `PostService.createPost`, `PostService.saveBookmarkWithFolders`)

  </details>

### Changed

- `auth` 회원가입 요청에 서버 측 입력 검증 추가
  <details><summary>배경·구현</summary>

  `SignupRequest`에 애노테이션이 하나도 없어 `@Valid`도 안 걸려 있었다. FE Zod 규칙(이메일
  형식, 비밀번호 8~20자+영문/숫자/특수문자, 닉네임 2~20자+허용 문자)과 동일한 제약을
  서버에도 걸어, curl 등으로 검증을 우회한 가입을 막는다. 이메일은 형식만 검증하고 실제
  도달 가능성은 확인하지 않는다(이메일 인증 미도입). (`AuthDTO.SignupRequest`,
  `AuthController.signup`)

  </details>

- `auth` 회원가입 시 닉네임이 필수값이 됨
  <details><summary>배경·구현</summary>

  기존엔 BE가 `nickname: String? = null`로 선택 값이었는데 FE Zod는 이미 필수로 요구하고
  있어 계약이 어긋나 있었다. FE가 항상 닉네임을 보내므로 실사용에는 영향이 없다.
  (`AuthDTO.SignupRequest`, `MemberService.signup`)

  </details>

- `member` 닉네임 중복 판정을 대소문자 무시로 변경
  <details><summary>배경·구현</summary>

  기존엔 `existsByNickname`이 대소문자를 구분해 `Tester02`와 `tester02`처럼 표시상 같아
  보이는 계정이 실제로 둘 다 생길 수 있었다(2026-08-11 실DB 점검에서 실제 사례 확인,
  Migration 참고). 표시값은 원문 그대로 저장하고 비교만 대소문자 무시로 바꿨다.
  (`MemberRepository.existsByNicknameIgnoreCase`, `MemberService`)

  </details>

### Fixed

- `post` URL에 공백이 있으면 등록·수정이 항상 400으로 실패하던 문제
  <details><summary>배경·구현</summary>

  FE `zod .url()`(WHATWG `URL` 파서)은 앞뒤·중간 공백이 섞인 URL도 통과시키지만, BE
  `SafeUrlValidator`가 쓰는 `java.net.URI`는 RFC 2396 엄격 파서라 생 공백에
  `URISyntaxException`을 던진다. FE 검증을 통과한 값이 서버에서 거부되는 계약 불일치였다.
  FE에서 공백을 브라우저 표준과 동일하게 정리(`trim` + 내부 공백 `%20` 인코딩, 한글 등
  비-공백 문자는 원문 보존)해 보내도록 하고, 구버전 클라이언트를 대비해 BE도 저장 전
  앞뒤 공백을 제거한다. (`shared/utils/url.util.ts`, `PostService.createPost`,
  `PostService.updatePost`)

  </details>

- `infra` 400(`INVALID_INPUT`) 응답이 로그를 남기지 않던 문제
  <details><summary>배경·구현</summary>

  원인 조사가 CloudFront 지표 역추적에 의존해야 했다. `handleInvalidInputException`에
  `logger.warn` 추가. (`GlobalExceptionHandler.kt`)

  </details>

- `comment` 댓글 수정으로 제거한 이미지가 스토리지에 영구히 남던 문제
  <details><summary>배경·구현</summary>

  `updateComment`가 content만 덮어쓸 뿐 빠진 이미지의 스토리지 정리 로직이 없었다. 저장
  전후 content에서 관리 대상 이미지 URL을 비교해 제거된 것만 트랜잭션 커밋 이후
  (`afterCommit`)에 삭제한다 — 커밋 전에 지우면 이후 조회 실패로 롤백될 때 DB엔 URL이
  남고 파일은 사라진 상태가 될 수 있다. 본문 텍스트에 직접 써둔 URL은 보존된다.
  (`CommentService.updateComment`)

  </details>

- `comment` 댓글·게시글 삭제 시 스토리지 이미지를 커밋 전에 지워 파일만 사라질 위험
  <details><summary>배경·구현</summary>

  `updateComment`는 이미 `afterCommit`으로 처리하고 있었지만 `deleteComment`(댓글 삭제)와
  `deleteImagesForPost`(게시글 삭제 시 딸린 댓글 이미지 정리)는 DB 작업보다 먼저
  스토리지부터 동기로 지우고 있었다 — 뒤이은 좋아요 삭제·톰스톤/하드 삭제(또는 게시글
  삭제)가 실패해 롤백되면 댓글·게시글은 DB에 그대로 남았는데 파일만 사라진 상태가 될 수
  있었다. 두 경로 모두 `updateComment`와 동일한 `afterCommit` 패턴으로 통일했다.
  (`CommentService.deleteComment`, `CommentService.deleteImagesForPost`)

  </details>

- `post` 게시글 썸네일이 http로 저장돼 Mixed Content 경고가 뜨던 문제
  <details><summary>배경·구현</summary>

  크롤링 대상 사이트가 `og:image`를 http URL로 내리는 경우가 있어, 검증 없이 그대로
  저장하고 있었다. 추출 직후 http를 https로 정규화한다(신규 크롤링 건만 적용, 기존
  게시글은 FE 렌더링 시점에서 별도 처리). (`UrlMetadataExtractor.extract`)

  </details>

- `member` 이메일 대소문자·공백 차이로 별개 계정이 생기던 문제
  <details><summary>배경·구현</summary>

  대문자로 가입한 사용자는 소문자로 로그인할 수 없었다. Gmail·Outlook 등 주요 서비스도
  저장 전 소문자로 정규화한다(RFC 5321이 local-part의 대소문자 구분을 규정하지만, 같은
  문서가 실제 활용은 상호운용성을 해치므로 권장하지 않는다고 명시). 가입·로그인 조회
  양쪽에 적용했다. (`MemberService.normalizeEmail`, Migration 참고)

  </details>

- `member` 이메일·닉네임 중복이 같은 409로 뭉뚱그려지던 문제
  <details><summary>배경·구현</summary>

  둘 다 `DUPLICATE_MEMBER`였어서, 닉네임이 겹쳤는데도 FE가 "이메일이 이미 가입돼
  있어요"로 잘못 안내했다. 닉네임 중복을 `DuplicateNicknameException` → 409
  `DUPLICATE_NICKNAME`으로 분리했다. 이메일 쪽 예외 메시지에서도 제출값 반사
  (`"Email already exists: ${email}"`)를 없앴다 — FE는 메시지를 표시하지 않고 code로만
  분기하므로 반사할 이유가 없었다. (`DuplicateNicknameException.kt`,
  `GlobalExceptionHandler.kt`, `MemberService.signup`)

  </details>

- `member` 회원가입 409 응답 테스트에 `@Test`가 빠져 실행된 적 없던 문제
  <details><summary>배경·구현</summary>

  위 계약 변경을 검증하며 함께 발견해 복구했다. (`AuthControllerTest.kt`)

  </details>

- `member` 동시 가입 레이스 시 중복 사유가 뭉뚱그려지던 문제
  <details><summary>배경·구현</summary>

  사전 중복 체크를 둘 다 통과한 뒤 DB 유니크 제약에서 걸린 경우(레이스), 이메일/닉네임
  어느 쪽이 겹쳤든 무조건 409 `DUPLICATE_RESOURCE`(한글 메시지)로 뭉뚱그려져 위의
  `DUPLICATE_MEMBER`/`DUPLICATE_NICKNAME` 구분과 코드가 갈라졌다. `MemberService.signup`의
  `save` 호출을 감싸 `DataIntegrityViolationException`의 원인 메시지에서 어느 유니크
  인덱스(`members_email_lower_key`/`members_nickname_lower_key`)가 깨졌는지로 같은 예외를
  다시 던지도록 했다. 못 알아본 제약이면 기존 전역 핸들러로 폴백한다.
  (`MemberService.signup`)

  </details>

### Migration

- `src/main/resources/sql/normalize_member_email.sql` 실행 완료 — 이메일 소문자·공백
  정규화(대상 0행) + `lower(email)` 유니크 인덱스 신설. 기존엔 `members.email`에 유니크
  제약이 전혀 없었다(엔티티의 `unique = true`는 `ddl-auto: none`이라 DB에 도달한 적이
  없음) — 동시 가입 경쟁 시 중복 계정이 생겨 로그인이 영구히 깨질 수 있는 상태였다.
- `src/main/resources/sql/dedupe_member_nickname.sql` 실행 완료 — 실DB 점검에서 발견한
  기존 닉네임 대소문자 중복(`Tester02`/`tester02`, 활동 0건인 테스트 계정) 2건을 삭제하고
  `lower(nickname)` 유니크 인덱스 신설. 표시용 대소문자는 다른 계정에서는 그대로 보존된다.

## [0.7.0] - 2026-08-04

### Fixed

- **크롤링 실패 시 URL 전문이 그대로 게시글 제목으로 저장되던 문제** — `UrlMetadataExtractor`의
  실패 폴백이 `title = url`로 URL을 통째로 제목에 넣고 있어, 긴 URL이 그대로 저장되는
  케이스가 있었다. 폴백 제목만 100자로 절삭한다(정상 크롤링된 `og:title`/`<title>`은 원본
  그대로 저장). (`UrlMetadataExtractor.extract`)

### Added

- **닉네임 가용성 사전 조회 엔드포인트 추가** — FE 마이페이지 프로필 수정이 저장 시 서버
  응답(중복 실패 시 409)을 기다리지 않고 즉시 닫히도록 바꾸면서, 중복 여부를 제출 전에
  미리 알려줄 방법이 필요해졌다. `updateAccount`의 기존 중복 검사 조건(자기 자신의 현재
  닉네임은 허용)을 그대로 재사용한다. (`GET /auth/account/nickname-availability`,
  `MemberService.isNicknameAvailable`, `AuthController.checkNicknameAvailability`)

### Changed

- **댓글 등록/수정 요청 경로에서 링크 프리뷰 크롤링과 FCM 알림 발송을 제거, 커밋 후
  별도 Lambda self-invoke로 위임** — 링크 크롤링은 리다이렉트 5홉 × 5초 타임아웃으로 최악
  25초 이상, FCM(`sendEachForMulticast`)도 타임아웃 미설정 블로킹 호출이라 댓글 등록이 이
  둘의 응답 속도에 그대로 묶여 있었다. `PostAIService`와 동일한 패턴(`AFTER_COMMIT` 이벤트 →
  자기 자신 Lambda EVENT 호출)으로 분리해 요청 경로에는 검증+INSERT만 남긴다. 응답의
  `linkMetadata`는 등록 직후엔 `{url, title: url}`만 채워지고 제목·설명·OG 이미지는 다음
  조회 시 채워진다(Slack 방식). (`CommentPostProcessService`, `CommentJobDispatcher`,
  `LambdaSelfInvoker`, `CommentService.createComment/createReply/updateComment`,
  `LambdaHandler.handleCommentJob`)

### Fixed

- **FCM 전송 실패가 댓글 등록 자체를 롤백시키던 버그** — `FcmService.sendToUser`가
  `@Transactional`이라 댓글 저장 트랜잭션에 합류했고, catch 대상이
  `FirebaseMessagingException`뿐이라 전송 계층의 다른 예외가 나면 댓글 INSERT까지 롤백됐다.
  알림을 요청 경로 밖으로 옮기고 catch 범위도 `Exception`으로 넓혔다. (`FcmService.sendToUser`)
- **링크 없이 이미지만 첨부한 댓글이 자기 자신의 이미지 URL을 크롤링하던 버그** — 업로드된
  이미지 URL이 본문 뒤에 이어붙여지는데, 링크 추출 정규식이 이 합쳐진 문자열의 첫 URL을
  그대로 집어 크롤링 대상으로 삼았다. `SupabaseStorageService.isManagedUrl`로 이 버킷
  소속 URL을 걸러내고 첫 "이미지가 아닌" URL만 채택하도록 수정.
  (`CommentService.extractFirstNonImageUrl`)

- **게시글·댓글 삭제 시 첨부 이미지가 스토리지에 고아 파일로 남던 문제** — 댓글은
  `comments.post_id` FK가 `ON DELETE CASCADE`라 게시글 삭제 시 row 자체는 DB에서 함께
  지워지지만, 댓글 본문에 포함된 업로드 이미지는 별도로 정리되지 않았다. 게시글/댓글
  삭제 시 본문에서 이 버킷 소속 이미지 URL을 추출해 Supabase Storage에서 함께 삭제하도록
  변경. (`SupabaseStorageService.deleteObjectsByPublicUrls`, `CommentService.deleteComment`,
  `CommentService.deleteImagesForPost`, `PostService.deletePost`)
- **게시글·댓글 삭제 시 좋아요(reactions)가 영구히 고아로 남던 문제** — `reactions` 테이블이
  `target_id`+`target_type` 폴리모픽 구조라 posts/comments로 FK를 걸 수 없었다. `post_reactions`
  `comment_reactions` 두 테이블로 분리해 `ON DELETE CASCADE` FK를 걸어 DB가 정리를 보장하도록
  변경. 부수적으로 답글이 있어 소프트 삭제(톰스톤)된 댓글도 좋아요가 삭제되고, 톰스톤 댓글에는
  새 좋아요를 누를 수 없도록 막음(`InteractionService.toggleCommentLike`). API 계약(URL·요청·
  응답)은 변경 없음. (`InteractionService`, `PostService`, `CommentService`,
  `PostReactionRepository`, `CommentReactionRepository`)
- **게시글 삭제가 실제로 실패하던 문제** — 위 이미지 정리 수정이 댓글을 `TableComment` 엔티티로
  로드해뒀는데, 같은 트랜잭션에서 그 댓글이 속한 게시글을 `postRepository.delete()`로 지우면
  커밋 시점에 `TransientObjectException`(댓글의 지연 로딩 `post` 연관관계 때문)이 발생해 배포
  직후 실제 삭제 요청이 500으로 실패했다. 댓글 본문만 필요하므로 엔티티 대신 스칼라 프로젝션으로
  조회하도록 변경해 애초에 영속성 컨텍스트에 올라가지 않게 함. 단위 테스트는 실제 Hibernate
  세션을 쓰지 않아 이 문제를 못 잡았음(통합 테스트 부재). (`CommentRepository.findAllContentByPostId`,
  `CommentService.deleteImagesForPost`)

### Migration

- `src/main/resources/sql/create_post_comment_reactions.sql` 실행 완료 — `post_reactions`/
  `comment_reactions` 신설 + `reactions`에서 백필, 컷오버 창 회수 백필까지 완료.
- 소크 기간 확인 후 `src/main/resources/sql/drop_reactions.sql` 실행, 구 `reactions` 테이블
  drop 완료. 파일은 스키마 변경 이력 기록 목적으로 계속 보관(`drop_bookmarks_folder_id.sql`과
  동일 관례).

## [0.6.0] - 2026-08-03

### Added

- **`POST /upload/signed-url` 신설 — 클라이언트가 스토리지에 직접 업로드하도록 서명된
  업로드 URL을 발급** — 이 CloudFront 배포에 붙은 WAF(`AWSManagedRulesCommonRuleSet`의
  `SizeRestrictions_BODY`)가 요청 바디 8KB 초과 시 무조건 차단해, 실제 사진 첨부가
  거의 전부 막혀 있었다(위 멀티파트 버그를 고쳐도 이 문제는 그대로 남음). 이미지 바이트가
  CloudFront/WAF/Lambda를 아예 거치지 않고 Supabase Storage로 직접 전송되도록 바꿔
  이 제한 자체를 무관하게 만든다. (`UploadController`, `UploadService`,
  `SupabaseStorageService.createSignedUploadUrl`)

### Changed

- **댓글 생성/답글/수정 API가 `multipart/form-data`에서 JSON으로 변경됨** — `images`가
  업로드할 파일이 아니라 이미 업로드된 이미지 URL 목록(`List<String>`)이 된다. 클라이언트는
  먼저 `/upload/signed-url`로 URL을 발급받아 Supabase에 직접 업로드한 뒤, 그 결과 URL을
  담아 요청한다. (`CommentController`, `CommentDTO.CreateCommentRequest`, `CommentService`)

### Removed

- **`POST /auth/account/avatar` 엔드포인트 제거** — 위 신규 서명 URL 발급 + 기존
  `PATCH /auth/account`(`image` 필드)로 완전히 대체되어 중복이었다. 같은 이유로
  `SupabaseStorageService.uploadFile`(서버가 대신 업로드하던 구 방식)과
  `AvatarUploadResponse` DTO도 함께 제거. (`AuthController`, `AuthService`, `AuthDTO`)

### Fixed

- **댓글 작성/답글/수정, 아바타 업로드 시 첨부 파일이 있으면 항상 "Content or image must be
  provided" 오류가 발생하던 문제** — Lambda 환경에서 MockMvc로 요청을 처리하는
  `LambdaHandler`가 raw multipart 바이트를 그대로 `.content()`에 넣었는데,
  `MockHttpServletRequest.getParts()`는 raw body를 파싱하지 않고 사전 등록된 Part만
  반환해(spring-test는 테스트 전용 더블이라 파싱 로직 자체가 없음) `@RequestParam`이
  클라이언트가 무엇을 보냈는지와 무관하게 항상 null로 바인딩됐다. Tomcat이 이미 번들하고
  있는 스트리밍 파서(`org.apache.tomcat.util.http.fileupload.FileUpload`)로 raw 바이트를
  직접 해석해 등록하도록 수정했다(`MultipartRequestParser` 신설, 새 의존성 추가 없음).
  임시방편이며 장기 해법은 `aws-serverless-java-container-springboot3`로의 마이그레이션.

## [0.5.1] - 2026-08-02

### Changed

- **게시글 등록(POST /post) 시 AI 분석을 별도 Lambda 비동기 호출로 위임** — 기존엔
  크롤링 이후 Gemini 요약·카테고리 분류가 끝날 때까지 응답을 미룬 채 동기로 기다렸다
  (Lambda가 `handleRequest()` 반환 후 컨테이너를 얼려버려 `@Async` 백그라운드 스레드로는
  AI 처리를 이어갈 수 없었기 때문에 과거 이 방식으로 되돌렸던 것). 크롤링·AI 처리 합산
  시간이 CloudFront origin timeout을 넘기면 클라이언트는 504를 받지만 서버는 계속
  실행돼 게시글은 이미 커밋된 채 응답만 유실되는 문제가 있었다. 이제 커밋 후 AI 작업을
  Lambda 자기 자신에 대한 비동기(Event) 호출로 위임해 완전히 독립된 실행 환경에서
  처리한다 — POST /post 응답은 크롤링만 끝나면 바로 나가고, AI 결과는 백그라운드에서
  반영된 뒤 `GET /post/{id}` 재조회 시 확인된다. 요약과 카테고리 분류도 순차 대신
  병렬로 실행한다(카테고리 분류 입력은 AI 태그 대신 크롤링 시점 기존 태그만 사용하도록
  변경 — 병렬화를 위해 순차 의존을 끊음). self-invoke 시 qualifier를 `prod`로 명시해
  SnapStart 최적화(스냅샷 복원)를 그대로 받는다 — qualifier 없이 호출하면 AWS가
  기본값인 `$LATEST`로 보내는데, SnapStart는 `ApplyOn=PublishedVersions`라 `$LATEST`엔
  적용되지 않아 매번 완전 콜드스타트를 물게 된다(EventBridge 워밍 핑과 동일한 함정,
  `docs/DEPLOY.md` 6장). (`AiJobDispatcher`, `LambdaHandler.handleAiJob`,
  `PostAIService.processAiJob`, `GeminiService.analyzeContentAsync`,
  `PostCategoryClassifier.classifyAsync`)
- Gemini `RestClient` 타임아웃 명시(커넥트 5초/응답 45초) — 기존엔 타임아웃 미설정으로
  무제한 대기가 가능해 CloudFront timeout의 주요 원인 중 하나였다. (`GeminiService`)

### Fixed

- **AI 분석 중인 게시글을 삭제하면 예외가 조용히 삼켜지거나(구조 변경 전) 불필요한
  Lambda 재시도가 발생하는(방금 반영한 비동기 위임 구조) 문제** — `postRepository.save()`는
  UPDATE를 즉시 실행하지 않고 트랜잭션 커밋 시점까지 지연시키는데, 그 사이 다른 요청이
  같은 post를 삭제하면 커밋 시 Hibernate가 "0 rows updated"를 감지해
  `ObjectOptimisticLockingFailureException`을 던진다. 이 예외가 try/catch 블록 바깥(커밋
  경계)에서 발생해 잡히지 않았다. `saveAndFlush()`로 바꿔 UPDATE를 catch 블록 안에서
  즉시 실행되게 했다 — 다만 이 예외를 catch 블록에서 삼키고 정상 리턴하면, Hibernate
  세션이 이미 rollback-only로 오염된 상태라 트랜잭션 매니저가 커밋을 시도하다
  `UnexpectedRollbackException`을 새로 던지는 것을 실제 프로덕션 로그로 확인했다(같은
  트랜잭션 안에서는 "삼키고 계속 진행"이 불가능함). 최종적으로 예외를 다시 던져
  트랜잭션을 정상 롤백시키고, 호출자(`LambdaHandler.handleAiJob`)가 그 경계 바깥에서
  "삭제로 인한 정상 레이스"로 INFO 레벨 로깅 후 흡수하도록 수정 — Lambda가 이 호출을
  실패로 보고 재시도하지 않는다. (`PostAIService.processAiJob`, `LambdaHandler.handleAiJob`)
- **유튜브 등 리다이렉트 링크 등록 시 크롤링·AI 요약 실패** — SSRF 방지를 위해 리다이렉트를
  홉마다 직접 따라가도록 바꾼 뒤(0.4.0), 중간 리다이렉트 응답의 Content-Type이
  `text/html`이 아니면(예: youtu.be의 303 응답은 `application/binary`) Jsoup이 상태
  코드를 확인하기도 전에 `UnsupportedMimeTypeException`을 던져 크롤링 전체가 실패하고
  있었다. 크롤링 실패 시 `pageContent`가 null이 되어 `aiStatus`가 `PENDING`으로 올라가지
  않아 AI 분석 이벤트 자체가 발행되지 않았다. `safeConnect()`의 Jsoup 커넥션에
  `ignoreContentType(true)`를 추가해 해결. (`UrlMetadataExtractor.safeConnect`)

## [0.5.0] - 2026-07-31

### Added

- **북마크 다중 폴더 소속 지원** — 북마크 하나를 여러 폴더에 동시에 저장할 수 있도록
  `bookmark_folder_items` 소속 테이블을 신설. 신규 엔드포인트 3종: `POST/DELETE
  /bookmark/{postId}/folders/{folderId}`(폴더에 추가/그 폴더에서만 제거), `DELETE
  /bookmark/{postId}/folders`(소속 전체 해제 → 미분류). 추가/제거 모두 멱등(같은 요청
  반복해도 200) — 없는 소속을 제거해도 404를 던지지 않는다. 폴더 추가 시 북마크가 없으면
  자동 생성한다("북마크 보장 + 소속 보장"). 배치 엔드포인트도 다중 폴더 대응:
  `POST /bookmark/batch/folders/{folderId}/add`, `POST
  /bookmark/batch/folders/{folderId}/remove` 신규 추가. (`TableBookmarkFolderItem`,
  `BookmarkFolderItemRepository`, `InteractionService.addBookmarkFolder` 등,
  `BookmarkFolderService.batchAddBookmarksToFolder` 등)
- `PostUserInteractions.bookmarkFolderIds: List<UUID>` — 게시글이 속한 모든 폴더 ID
  목록. 기존 단일 `bookmarkFolderId` 필드를 대체.

### Changed

- **폴더 삭제 시 다른 폴더에도 있는 북마크는 그대로 유지** — 기존엔 폴더를 삭제하면 안의
  북마크가 전부 미분류로 이동했다(DB `ON DELETE SET NULL`). 이제는 삭제된 그 폴더의
  소속만 없어지고, 다른 폴더에도 속해 있던 북마크는 그 폴더에 그대로 남는다. 미분류가
  되는 건 그 폴더가 마지막 소속이었던 경우뿐. (`BookmarkFolderService.deleteFolder`)
- `BookmarkFolderService.getFolders` — 폴더 개수만큼 COUNT 쿼리를 날리던 N+1을 그룹
  카운트 쿼리 1회로 교체. (`BookmarkFolderItemRepository.countByUserIdGroupByFolderId`)
- `BookmarkRepositoryImpl.findBookmarkedPosts`의 폴더 필터를 `bookmarks.folder_id`
  단일 컬럼 비교에서 `bookmark_folder_items` 상관 EXISTS/NOT EXISTS 세미조인으로 교체
  — 북마크 하나가 여러 폴더에 속해도 `전체`/검색 결과에 중복 없이 정확히 한 번만 나온다.

### Removed

- `PATCH /bookmark/{postId}/folder`(단건 이동), `POST /bookmark/batch/move`(일괄 이동)
  — "폴더 하나로 교체"라는 단일 소속 시대의 API로, 다중 소속에서는 의미가 없어 폴더별
  추가/제거 엔드포인트로 대체됨.
- `bookmarks.folder_id` 컬럼(마이그레이션 Phase C에서 제거, 아래 참고),
  `PostUserInteractions.bookmarkFolderId`(단일), `BookmarkNotFoundException`
  — `moveBookmark`가 유일한 사용처였음.

### Migration

`ddl-auto: none`이라 아래 SQL을 수동 실행해야 한다.

1. **배포 전** — `src/main/resources/sql/create_bookmark_folder_items.sql` 실행.
   파일 헤더의 `\d bookmarks` 사전 확인(복합 PK/UNIQUE, `post_id` FK 존재 여부)을 먼저
   수행할 것. 기존 `bookmarks.folder_id` 값을 `bookmark_folder_items`로 백필하고,
   실행 후 출력되는 검증 SELECT 두 값이 일치하는지 확인한다. 구버전 BE와 공존 가능
   (가산적 변경).
2. **BE 배포 직후** — 1번의 백필 INSERT를 한 번 더 실행 (`ON CONFLICT DO NOTHING`이라
   안전) — 백필~컷오버 사이 구버전이 만든 지정을 회수하기 위함.
3. **배포 후 수동 검증 4항목** (BE 테스트에 DB가 없어 자동화 불가, SQL 파일 헤더 참고):
   - 2개 폴더에 든 글이 `GET /bookmark/folders/all/posts`에 한 번만 나오고
     `totalElements` 일치
   - `GET /bookmark/folders/{uuid}/posts?search=...`가 200 (관련도 정렬에 DISTINCT가
     안 끼었음을 증명 — 끼면 Postgres가 `SELECT DISTINCT ... ORDER BY` 오류로 500)
   - 다른 폴더에도 있는 글이 담긴 폴더를 삭제해도 `bookmarks` 수는 불변
   - 2개 폴더에 든 글을 북마크 해제하면 관련 `bookmark_folder_items`가 0건
4. **검증 완료 후에만** — `src/main/resources/sql/drop_bookmarks_folder_id.sql` 실행
   (파괴적, `bookmarks.folder_id` 컬럼 제거).

### Fixed

- **비공개 게시글·댓글 조회 인가 누락 수정** — 상세 조회(`GET /post/{id}`)와 댓글 조회
  (`GET /post/{id}/comment`)에 목록·북마크 조회에만 있던 가시성 검증이 빠져 있어, 비로그인
  사용자도 게시글 UUID만 알면 남의 비공개 글과 댓글을 그대로 읽을 수 있었다. 소유자가
  아니면 404로 응답하도록 수정. (`PostService.getPostById`, `CommentService.getComments`)
- **비공개 게시글 좋아요·북마크·댓글·답글 인가 누락 수정** — 위 조회 경로 수정에서 쓰기
  경로가 빠져 있어, 로그인한 타인이 남의 비공개 글에 좋아요·북마크를 남기거나 댓글·답글을
  달 수 있었고 200/404 응답 차이로 비공개 글의 존재 여부를 알아낼 수 있었다(존재 여부
  오라클). 소유자가 아니면 404로 응답하도록 통일. (`InteractionService.toggleLike`,
  `InteractionService.toggleBookmark`, `CommentService.createComment`,
  `CommentService.createReply`)
- **URL 크롤링 SSRF 차단** — 게시글·댓글 등록 시 서버가 사용자가 입력한 URL로 직접
  요청(크롤링)을 보내는데, 스킴 검사만 있어 내부망·클라우드 메타데이터 엔드포인트
  (예: `169.254.169.254`)로 요청을 보내 응답을 읽어낼 수 있었다. 호스트를 DNS 해석해
  사설/루프백/링크로컬 대역이면 거부하는 `SafeUrlValidator`를 추가하고, 리다이렉트도
  매 홉마다 재검증하도록 변경. (`SafeUrlValidator` 신규, `PostService`, `UrlMetadataExtractor`)
- **JWT access/refresh 토큰이 서로 대체 가능하던 문제 수정** — 두 토큰이 유효기간만
  다르고 페이로드가 동일해, 7일짜리 refresh 토큰을 `Authorization` 헤더로 보내면
  access 토큰처럼 인증되고 반대도 가능했다. 토큰에 타입(`typ`) 클레임을 추가해 용도가
  다르면 거부하도록 수정. **배포 시 기존 발급 토큰이 모두 무효화되어 전 사용자 재로그인이
  필요하다.** (`JwtTokenProvider`, `JwtAuthenticationFilter`, `AuthService`)
- FCM 토큰 삭제(`DELETE /fcm/token`)에 소유권 검증이 없어 로그인한 사용자가 타인의
  토큰 문자열만 알면 그 사람의 푸시를 끊을 수 있던 문제 수정. 같은 기기에서 계정을
  전환하면 토큰이 이전 사용자에게 묶인 채 남아 알림이 잘못 전달되던 문제도 함께 수정.
  (`FcmTokenController`, `FcmTokenService`)
- 죽은 SSE 엔드포인트(`GET /post/ai-events`, 항상 503 고정) 제거 — 쿼리 파라미터로도
  인증을 허용하던 통로였고 실제 사용처가 없어, 토큰이 액세스 로그에 남는 경로만
  남아 있었다. 매 요청마다 토큰 앞부분을 로깅하던 코드도 함께 제거.

### Security

- 운영 JWT 시크릿이 공개 저장소 소스의 기본값(`@Value` 폴백)과 동일하게 설정되어 있던
  것을 확인하고 교체함. 소스의 하드코딩 기본값도 제거해 설정 누락 시 기동이 실패하도록 변경.

## [0.4.0] - 2026-07-28

### Added

- 게시글/북마크 검색에 한/영 자판 미스매칭 보정 폴백 추가 — 검색 결과가 0건일 때만
  2벌식 자판 기준으로 변환한 후보(예: `spdlqj` → `네이버`, `메ㅔㅣㄷ` → `apple`)로
  한 번 더 검색한다. 항상 변환하면 정상 영단어까지 깨질 수 있어 0건일 때만 폴백하며,
  재검색도 0건이면 원문 결과를 그대로 반환한다. 응답(`PostPageResponse`)에
  `correctedSearch` 필드를 추가해 보정 발생 여부를 FE에 전달한다.
  (`HangulKeyboardConverter`, `PostService.getAllPosts`,
  `BookmarkFolderService.getBookmarkedPosts`) — FE 이슈 #8

## [0.3.0] - 2026-07-25

### Added

- Gemini 호출에 모델 폴백 체인 도입 — 무료 등급의 `gemini-2.5-flash`는 일일 20건(RPD)
  제한이라 링크 10건만 등록·수정해도 소진된다. 상위 모델이 429(쿼터 초과)·5xx(과부하)·
  404(모델 지원 종료)를 내면 같은 요청을 다음 모델(`gemini-3.1-flash-lite`, 일일 500건)로
  즉시 재시도하도록 변경. 대기(백오프)는 두지 않는다(RPM 초과는 1분을 기다려야 회복되는데
  Lambda 예산이 30초). 설정 키가 `gemini.api.model`(단수) → `gemini.api.models`(복수,
  쉼표 구분)로 바뀌었다. (`GeminiService`, `application.yml`)

- 게시글 수정(`PATCH /post/{id}`)에서 URL 변경 지원 — `PostUpdateRequest`에 `url` 추가.
  URL이 실제로 바뀐 경우에만 생성 때와 동일하게 재크롤링(`UrlMetadataExtractor`)해
  제목·설명·이미지·태그를 새 링크 기준으로 교체하고, `aiSummary`를 비운 뒤
  `PostCreatedEvent`를 발행해 AI 요약·태그를 다시 생성한다. 이때 제목은 사용자가 입력한
  값 대신 새 링크에서 크롤링한 제목으로 덮어쓴다. (`url`이 없거나 기존과 같으면 기존 동작 유지)
- `PostUpdateRequest.title`을 선택값으로 변경 — 비워서 보내면 새 링크에서 가져온 제목을 쓰고,
  URL 변경이 없으면 기존 제목을 유지한다(빈 제목 저장 방지). 카테고리를 빈 배열로 보내면
  기존 AI 자동 분류가 새 링크 기준으로 카테고리를 다시 채운다.
- 카테고리를 지정하지 않은 게시글을 AI가 자동 분류 — 태그를 카테고리 마스터의
  name/slug와 매칭(비용 0)하고, 실패 시 Gemini 의미 분류로 폴백해 `post.categories`를
  채운다. 사용자가 직접 선택한 글은 건드리지 않음. "태그는 보이는데 카테고리 필터에
  안 나오는" 불일치(이슈 #9) 해소. (`PostCategoryClassifier`, `PostAIService`)
- 폴더 목록 응답(`GET /bookmark/folders`)에 미분류(`folder_id IS NULL`) 북마크 수
  `uncategorizedCount` 추가 — FE에서 '미분류'·'전체' 개수를 표시할 수 있도록 지원.

### Changed

- 폴더 목록 응답 형태를 배열(`List<FolderResponse>`)에서 래퍼 객체
  `{ folders, uncategorizedCount }`(`FolderListResponse`)로 변경.
- 비로그인(익명) 사용자에게 콘텐츠 조회 GET 엔드포인트를 공개 —
  `GET /post`, `GET /post/{id}`, `GET /post/{id}/comment`, `GET /post/ai-events`를
  `permitAll`에 추가 (HTTP 메서드 지정 방식이라 글·댓글 작성/수정/삭제 등 쓰기
  요청은 인증 유지. 카테고리 조회는 기존 `/common/**` 공개 범위에 이미 포함)
- **콜드스타트 첫 요청 53% 단축** — SnapStart 체크포인트 이전(`companion object init`)에
  읽기 전용 엔드포인트로 워밍업 요청을 흘려보내, `DispatcherServlet` 초기화·Security 필터
  체인·Hibernate 쿼리플랜·HikariCP 커넥션 확보를 스냅샷에 포함시킨다. 경로가 실제 매핑과
  다르면(과거 404 사례) 조용히 무력화되므로 응답이 2xx가 아니면 WARN을 남긴다.
  동일 조건(1024MB, 같은 엔드포인트) 비교에서 콜드 첫 요청 2,210ms → 1,046ms,
  총합 2,831ms → 1,729ms. 아래 LWA 레이어 제거가 선행되어야 동작한다.
  측정 방법과 주의사항은 `docs/PERFORMANCE.md` 7장. (`LambdaHandler`)
- Lambda 메모리 1024 → 2048MB — 장애와 무관함이 확인됐고(v41 실험) 비용도 사실상 0이라
  적용했다. 다만 **성능 이득은 아직 확정되지 않았다**(`docs/PERFORMANCE.md` 6장).
- Lambda Web Adapter 레이어 제거 — 이 레이어는 `AWS_LAMBDA_EXEC_WRAPPER`가 설정되지 않아
  익스텐션으로만 떠서 `127.0.0.1:8080`을 폴링했고, 접속에 실패하면 panic하며 **호출 전체를
  502로 실패**시켰다(2026-07-25 장애의 직접 원인). 제거 후 요청은 `LambdaHandler`(MockMvc)가
  처리하며, 응답 본문은 제거 전과 동일하다(헤더명 케이싱만 달라지는데 HTTP 헤더명은 대소문자를
  구분하지 않아 무해). 상세는 `docs/PERFORMANCE.md` 5장.
- 콜드스타트 발생 빈도 감소 — 5분 간격 EventBridge 워밍 핑(`prod` alias 대상)을 추가해
  컨테이너 1개를 살려둔다. 콜드 1회당 소요 시간 자체는 그대로이고, 콜드가 발생하는 비율
  (실측 22%)을 낮추는 변경이다. 측정 기준선은 `docs/PERFORMANCE.md` 참고.
- `spring.jpa.open-in-view`를 `false`로 명시 — 미설정 시 기본값 true라 요청당 커넥션을
  뷰 렌더 시점까지 붙들고 있었고 기동 시마다 경고 로그가 남았다. 함께 `spring.jmx.enabled`를
  `false`로 두어 기동 시 MBean 등록 단계를 생략한다. (`application.yml`)

### Fixed

- 댓글 조회(`GET /post/{postId}/comment`)가 비로그인 시 500/404로 실패하던 문제 수정 —
  Security가 익명 사용자 principal로 주입하는 `"anonymousUser"` 문자열을 UUID로 파싱하려다
  예외가 발생하던 것을 null(비로그인)로 처리
- 게시글 검색(피드 `/post`, 북마크 `/bookmark/folders/{folderKey}/posts`)을
  개선 — 검색어를 공백으로 토큰 분리해 각 토큰을 OR 매칭하도록 변경
  (단어 사이에 다른 글자가 끼어도 검색됨, 한국어 붙여쓰기/띄어쓰기 양방향 대응)
- 검색 결과를 관련도순으로 정렬 — 제목(3) > 태그(2) > 설명(1) 가중치 +
  제목 완전일치/prefix 보너스. 북마크는 기본(latest) 정렬일 때만 관련도순 적용
  (title/views/oldest 명시 선택 시 기존 동작 유지)
- 피드 카테고리 필터를 INNER JOIN → `EXISTS` 서브쿼리로 변경
  (중복 행 제거용 `DISTINCT` 불필요, 관련도 정렬과 호환)

## [0.2.0] - 2026-07-11

### Added

- 북마크 폴더 게시글 조회(`/bookmark/folders/{folderKey}/posts`)에 `search`
  파라미터 추가 — 현재 폴더 범위 내에서 제목·설명·태그를 부분 검색
  (피드 검색과 동일한 공백 무시 LIKE 매칭, 미지정 시 기존 동작 유지)

## [0.1.0] - 2026-06-28

### Added

- **북마크 폴더 관리 API** — 북마크를 폴더 단위로 분류·탐색
  - 폴더 CRUD: 생성 / 목록 조회(북마크 수 포함) / 이름 수정 / 삭제
    (`/bookmark/folders`)
  - 폴더 삭제 시 안의 북마크는 미분류(`folder_id = NULL`)로 자동 이동
    (FK `ON DELETE SET NULL`)
  - 폴더 순서 재정렬 API (`PATCH /bookmark/folders/reorder`)
  - 폴더별 게시글 조회 (`/bookmark/folders/{folderKey}/posts`,
    folderKey = `all` / `uncategorized` / 폴더 UUID)
    - 정렬 4종: 최신(latest) / 오래된(oldest) / 제목(title) / 조회수(views)
  - 단건 북마크 폴더 이동 (`PATCH /bookmark/{postId}/folder`)
  - 다중 선택 일괄 이동·삭제 (`POST /bookmark/batch/move`, `/batch/delete`)
  - 동일 사용자 내 폴더 이름 중복 금지 (409 `DUPLICATE_FOLDER_NAME`)
- `PostResponse.userInteractions.bookmarkFolderId` 필드 추가
  (게시글이 속한 북마크 폴더 ID, 비로그인 시 `null`)

### Changed

- `PostService`: 게시글 목록 변환 로직을 `buildResponsesFromPosts`로 분리해
  다른 도메인(북마크 폴더)에서 재사용 가능하도록 변경

### Migration

- `sql/create_bookmark_folders.sql` 실행 필요
  - `bookmark_folders` 테이블 생성 (`user_id` + `name` UNIQUE)
  - `bookmarks` 테이블에 `folder_id` 컬럼 및 FK(`ON DELETE SET NULL`) 추가

[Unreleased]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.13.0...HEAD
[0.13.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.12.0...v0.13.0
[0.12.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.11.0...v0.12.0
[0.11.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.8.0...v0.9.0
[0.8.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.5.1...v0.6.0
[0.5.1]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.5.0...v0.5.1
[0.5.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/BAECHAN/link-sphere_BE_NEW/releases/tag/v0.1.0
