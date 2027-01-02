# 🔗 Link Sphere Backend

링크를 저장하고 관리하는 웹 서비스의 백엔드 API 서버입니다.
게시글 작성 시 **Gemini AI**가 자동으로 요약과 태그를 생성하고, 크롤링한
제목·설명이 빈약할 때는 내용을 분석해 대신 채워줍니다. 게시글은 Gemini
임베딩(pgvector)으로도 색인되어, 게시글 목록 검색은 키워드 매칭과 의미
기반 검색을 함께 쓰는 하이브리드 방식으로 동작합니다.

**공개 API 문서(Swagger UI, 읽기 전용)**: <https://baechan.github.io/link-sphere_BE_NEW/api-docs/> — `main` 병합마다
갱신됩니다. 자세한 내용은 아래 [📚 Swagger UI](#-swagger-ui) 절을 참고하세요.

---

## 기술 스택

| 구분           | 기술                                              |
| -------------- | ------------------------------------------------- |
| **Language**   | Kotlin 2.5.0                                      |
| **Framework**  | Spring Boot 4.2.1                                 |
| **JDK**        | Java 17                                           |
| **Build Tool** | Gradle 9.9.4 (Kotlin DSL) + Shadow JAR(`com.gradleup.shadow` 9.6.1) |
| **Database**   | Supabase (PostgreSQL)                             |
| **ORM**        | Spring Data JPA / Hibernate                       |
| **Auth**       | 서버 관리 세션 토큰(access/refresh, member_sessions 테이블) + Spring Security |
| **AI**         | Google Gemini API (gemini-3.5-flash-lite, 실패 시 gemini-3.1-flash-lite로 폴백) |
| **검색/임베딩** | Gemini Embedding (gemini-embedding-2) + pgvector(hibernate-vector), 키워드+의미 하이브리드 검색 |
| **Push**       | Firebase Cloud Messaging (firebase-admin 9.12.0) |
| **Storage**    | S3 (이미지 업로드), Supabase Storage (2026-12-16 전에 올린 이미지) |
| **Mail**       | AWS SES (비밀번호 찾기·이메일 인증)               |
| **API Docs**   | SpringDoc OpenAPI 3.3.1 (Swagger UI: 로컬, GitHub Pages 읽기 전용) |
| **Infra**      | AWS Lambda (SnapStart) + CRaC                     |
| **기타**       | Jsoup (HTML 파싱), Jackson, Spring Boot Actuator  |

---

## 프로젝트 구조

> ※ 주요 파일만 표시 — 전체 구조는 소스 참고

```
src/main/kotlin/com/example/linksphere/
├── LambdaHandler.kt                     # AWS Lambda 진입점 (serverless-java-container)
├── LinkSphereBeApplication.kt           # 메인 애플리케이션
├── FunctionUrlOriginGuard.kt            # Function URL 직접 호출 차단(비밀 헤더 비교, 미설정이면 통과)
├── FunctionUrlResponse.kt               # 라이브러리 응답 → Function URL 응답(cookies 배열·다중값 헤더)
├── domain/
│   ├── auth/                            # 인증 도메인
│   │   ├── AuthController.kt            # 회원가입, 로그인, 토큰 갱신, 로그아웃, 비밀번호 변경, 회원탈퇴
│   │   ├── AdminAuthController.kt / AdminAuthService.kt  # 관리자 사이트의 로그인·갱신·로그아웃(관리자만 성공)
│   │   ├── AuthDTO.kt
│   │   ├── AuthService.kt
│   │   ├── SessionMemberEventListener.kt # 탈퇴 신청·영구 삭제 때 세션 폐기
│   │   ├── PasswordResetService.kt      # 비밀번호 찾기 요청/확인
│   │   ├── TableMemberActionToken.kt    # 비밀번호재설정·이메일인증용 단발성 토큰(해시 저장)
│   │   ├── MemberActionTokenRepository.kt
│   │   ├── TableMemberSession.kt        # 로그인 세션(access/refresh 해시) 1행 = 1세션
│   │   ├── MemberSessionRepository.kt
│   │   ├── MemberSessionService.kt      # 세션 발급·회전·폐기
│   │   ├── SessionSite.kt               # 로그인한 사이트(일반·관리자)마다 로그인이 가는 시간과 필요한 역할
│   │   └── SessionAuthenticationFilter.kt
│   ├── member/                          # 회원 도메인
│   │   ├── TableMember.kt
│   │   ├── MemberRepository.kt
│   │   ├── MemberController.kt          # 내 계정 조회·수정, 닉네임 확인(경로는 /auth/account…)
│   │   ├── MemberService.kt
│   │   ├── MemberDTO.kt                 # 가입·계정 수정 요청과 계정 응답(SignupRequest·UpdateAccountRequest·AccountResponse)
│   │   ├── MemberCredentials.kt         # auth에 내주는 전용 객체(로그인·비밀번호 확인에 필요한 값만, TableMember 대신)
│   │   ├── MemberProfile.kt             # post·comment에 내주는 전용 객체(작성자로 보이는 닉네임·이미지, 탈퇴한 회원은 null)
│   │   ├── PasswordAttemptLimiter.kt    # 비밀번호를 이어서 5번 틀리면 잠금(로그인, 관리자 사이트 로그인, 변경·탈퇴를 따로 셈)
│   │   ├── PasswordAttemptRepository.kt # 그 횟수를 올리고 읽기·지우기(테이블 password_attempts)
│   │   ├── TablePasswordAttempt.kt
│   │   ├── PasswordPattern.kt           # 가입·비밀번호 변경·재설정이 공유하는 비밀번호 정규식
│   │   ├── PasswordStrengthPolicy.kt    # 새로 정하는 비밀번호가 추측하기 쉬우면 거절(FE와 같은 규칙)
│   │   ├── EmailNormalizer.kt           # 이메일 비교·저장 전 정규화(trim·소문자)
│   │   ├── EmailVerificationGate.kt     # 이메일 인증 전 회원의 글·댓글·답글 작성과 신고, 링크 미리보기 차단
│   │   ├── AccountDeletionService.kt    # 회원탈퇴 신청(14일 유예)·유예 만료 시 익명화, 단계마다 이벤트 발행
│   │   ├── AccountPurgeService.kt       # 유예 만료 계정을 4일마다 익명화하는 예약 작업(feed-crawl EventBridge 룰과 공유)
│   │   └── MemberEvents.kt              # 탈퇴 신청·영구 삭제 이벤트(다른 패키지가 듣고 자기 데이터를 정리)
│   ├── post/                            # 게시글 도메인
│   │   ├── PostController.kt            # 게시글 CRUD + 비공개 토글
│   │   ├── PostDTO.kt
│   │   ├── PostRepository.kt
│   │   ├── PostRepositoryCustom.kt      # 커스텀 쿼리 인터페이스
│   │   ├── PostRepositoryImpl.kt        # JPA Criteria/JPQL 검색·필터 구현
│   │   ├── PostService.kt
│   │   ├── PostVisibility.kt            # 비공개 글과 숨긴 글을 볼 수 있는 사람(글 하나는 404, 목록은 쿼리 조건)
│   │   ├── HideReason.kt                # 운영자가 글이나 댓글을 숨긴 이유 7가지
│   │   ├── PostModerationService.kt     # 신고된 글을 읽고, 숨기고, 되돌리고, 완전히 지우는 창구(moderation이 부름)
│   │   ├── PostDeleteFlow.kt            # 글을 지우는 순서(글쓴이의 삭제와 운영자의 완전히 지우기가 함께 씀)
│   │   ├── PostLookupService.kt         # 다른 패키지가 글을 id로 묻는 창구(볼 수 있는 글인지·작성자·제목·링크 카드 정보)
│   │   ├── PostLinkParser.kt            # 주소가 우리 글 상세(/post/<id>)인지 읽어 글 id를 줌(댓글 링크 카드용)
│   │   ├── PostOGController.kt          # 메신저 미리보기 봇용 글 OG 태그 HTML(GET /og/post/{id}) — ApiResponse로 감싸지 않음
│   │   ├── PostOGService.kt             # 그 HTML 조립(항상 비로그인 기준, 볼 수 없는 글은 사이트 기본값)
│   │   ├── PostLinkPreview.kt           # comment에 내주는 전용 객체(링크 카드에 쓸 글 제목·설명·썸네일, TablePost 대신)
│   │   ├── PostCandidateService.kt      # 다른 패키지가 가진 글 id 가운데로 목록을 묻는 창구(보이는 글·정렬 키·응답 조립)
│   │   ├── PostSearchFlow.kt            # 피드·북마크함 공통 검색 흐름(임베딩·자판 보정·검색 로그)
│   │   ├── PostCommentPort.kt           # 글 응답의 댓글 수를 묻는 약속(comment가 구현)
│   │   ├── PostInteractionPort.kt       # 글 응답의 좋아요·북마크와 글 등록 때의 북마크 저장을 묻는 약속(interaction이 구현)
│   │   ├── PostEvents.kt                # 글이 알리는 이벤트(본문을 새로 읽음·og 이미지 바뀜·삭제 직전)
│   │   ├── PostAIService.kt             # AI 분석 비동기 처리
│   │   ├── PostVideoRefreshService.kt   # 유튜브 영상 글의 제목을 새로 맞추거나 사라진 영상의 정보를 비움(docs/YOUTUBE-DATA.md)
│   │   ├── PostAIResultProcessor.kt     # 그 분석이 글을 읽고 쓰는 짧은 트랜잭션(저장 직전에 잠그고 다시 읽음)
│   │   ├── PostWriteProcessor.kt        # 글 등록·수정이 읽고 쓰는 짧은 트랜잭션(크롤링은 그 밖에서, 저장 직전에 다시 확인)
│   │   ├── AIAnalysisJobHandler.kt      # ai-analysis 잡 처리기(JobHandler)
│   │   ├── PostAdminController.kt / PostAdminService.kt / PostAdminDTO.kt  # 관리자의 글 목록·검색과 글마다의 AI 분석 상태(/admin/post)
│   │   ├── PostAIAdminController.kt / PostAIAdminService.kt / PostAIAdminDTO.kt  # 관리자가 글을 골라 AI 분석을 다시 맡김
│   │   ├── PostAIAnalysisLogService.kt / PostAIAnalysisLogRepository.kt  # 글을 분석할 때마다 남기는 기록(post_ai_analysis_logs)
│   │   ├── AIStatusReason.kt            # AI 분석이 그 상태로 끝난 이유(posts.ai_status_reason)
│   │   ├── PostReanalysisService.kt / PostReanalysisJobHandler.kt  # 다시 맡긴 글의 링크를 읽어 차례로 분석(post-reanalysis 잡)
│   │   ├── PostResponseAssembler.kt     # 목록·상세 응답 조립(작성자·좋아요·북마크·댓글수 batch fetch)
│   │   ├── PostCategoryClassifier.kt    # AI 카테고리 분류
│   │   ├── PostSearchQuery.kt           # 키워드·의미·내 메모 검색 조건 조립
│   │   ├── LinkPreviewController.kt     # 등록 전 링크 미리보기 API(GET /link-preview) — 부품은 linkpreview/
│   │   ├── OGThumbnailService.kt        # 피드 카드용 og 이미지 사본: 받기·줄이기·저장, 원본 주소가 그대로일 때만 컬럼 갱신(docs/OG-THUMBNAIL.md)
│   │   ├── OGThumbnailResizer.kt        # 사본 줄이기(960×540을 덮는 최소 크기, 투명하면 PNG·아니면 JPEG)
│   │   ├── OGThumbnailJobHandler.kt     # og-thumbnail 잡 처리기
│   │   ├── OGThumbnailBackfillService.kt / OGThumbnailBackfillJobHandler.kt  # 사본 없는 기존 글 소급(og-thumbnail-backfill, 사람이 부름)
│   │   ├── PostMemberEventListener.kt   # 회원 영구 삭제 때 그 회원의 조회 기록과 메모 삭제
│   │   ├── PostMemoService.kt           # 나만 보는 메모의 길이 확인·저장·삭제(내 글이 아니어도 볼 수 있는 글이면)
│   │   ├── PostMemoRepository.kt        # 나만 보는 메모(post_memos) 저장·삭제·내 메모 읽기
│   │   ├── PostMemoLimits.kt            # 메모 200자(서비스 검사, 스펙에도 실림)
│   │   ├── TablePostMemo.kt
│   │   ├── TablePostAIAnalysisLog.kt
│   │   └── TablePost.kt
│   ├── linkrefresh/                     # 유튜브에서 받은 정보를 4일마다 새로 확인(youtube-refresh 잡, docs/YOUTUBE-DATA.md)
│   │   ├── YoutubeRefreshJobHandler.kt
│   │   └── YoutubeRefreshService.kt
│   ├── linkpreview/                     # URL 검증·메타데이터 추출·미리보기 캐시(API는 post/LinkPreviewController)
│   │   ├── SafeUrlValidator.kt          # SSRF 방어(내부망·해석 불가 URL 거부)
│   │   ├── PageContentFailure.kt        # 링크에서 본문을 얻지 못한 이유
│   │   ├── UrlMetadataExtractor.kt      # URL 크롤링 / YouTube 인라인 JSON·oEmbed
│   │   ├── WeakTitleDetector.kt         # 크롤링한 제목이 URL·사이트명 수준인지 판정
│   │   ├── LinkPreviewService.kt        # 미리보기 결과 10분 캐시(link_previews, 읽지 못한 결과는 제외). 하루 지난 것은 account-purge 잡이 지움
│   │   ├── LinkPreviewLimits.kt         # 읽은 제목·설명·그림 주소의 길이 상한과 줄이는 함수
│   │   ├── LinkPreviewRepository.kt
│   │   └── TableLinkPreview.kt
│   ├── comment/                         # 댓글 도메인
│   │   ├── CommentController.kt         # 댓글·답글 CRUD (이미지 포함)
│   │   ├── CommentDTO.kt
│   │   ├── CommentEvents.kt             # 댓글이 알리는 이벤트(후처리 요청·업로드 이미지를 더 쓰지 않음)
│   │   ├── CommentRepository.kt
│   │   ├── CommentService.kt            # 댓글·답글 CRUD (알림·외부 링크 프리뷰는 CommentPostProcessService가 커밋 후 별도 처리하고 크롤링 전에는 링크 카드에 isPending을 실음, 링크가 그대로이고 크롤링으로 얻은 저장값이 있는 수정은 그 값을 유지, 우리 글 링크 카드는 응답 때 post에 물음)
│   │   ├── CommentModerationService.kt  # 신고된 댓글을 읽고, 숨기고, 되돌리고, 완전히 지우는 창구(moderation이 부름)
│   │   ├── CommentDeleteFlow.kt         # 댓글을 지우는 순서(쓴 사람의 삭제와 운영자의 완전히 지우기가 함께 씀)
│   │   ├── CommentImageService.kt       # 댓글 본문에 든 이미지 파일 정리(다른 댓글이나 아바타가 쓰면 남김, 완전히 지울 때는 모두)
│   │   ├── MyCommentFinder.kt           # 내 댓글을 cursor로 읽음(볼 수 있는 원글의 제목은 post에 물음)
│   │   ├── CommentLimits.kt             # 댓글 이미지 5장·본문 6,000바이트(스펙에도 실림), 글 하나에 500개·합계 500KB(서비스 검사)
│   │   ├── CommentVideoRefreshService.kt # 유튜브 링크 카드의 제목을 새로 맞추거나 사라진 영상의 카드를 비움
│   │   ├── CommentPostProcessService.kt # 커밋 뒤 뒷일(잡): FCM 알림·링크 프리뷰
│   │   ├── CommentPostProcessJobHandler.kt # comment-postprocess 잡 처리기
│   │   ├── TableComment.kt
│   │   ├── CommentLikeController.kt     # 댓글 좋아요·취소(API 문서에서는 "좋아요·북마크" 묶음)
│   │   ├── CommentMemberEventListener.kt # 회원 영구 삭제 때 그 회원의 댓글 좋아요 삭제
│   │   ├── CommentPostEventListener.kt  # 글 삭제 직전에 그 글 댓글의 스토리지 이미지 정리
│   │   ├── CommentCountAdapter.kt       # post의 PostCommentPort 구현(글별 댓글 수)
│   │   ├── NotificationCommentAdapter.kt # notification의 NotificationCommentPort 구현(댓글의 작성자·내용)
│   │   ├── CommentReactionRepository.kt
│   │   └── TableCommentReaction.kt
│   ├── notification/                    # 서버에 저장하는 알림함(푸시는 infra/fcm)
│   │   ├── NotificationController.kt    # 목록·요약(숫자)·확인·읽음
│   │   ├── NotificationDTO.kt
│   │   ├── NotificationService.kt       # 저장(댓글 등록이나 운영자의 처리와 같은 트랜잭션)·조회·확인·읽음·90일 삭제
│   │   ├── NotificationFinder.kt        # 알림을 cursor로 읽음(볼 수 있는 글의 제목은 post에 물음)
│   │   ├── NotificationCommentPort.kt   # 알림에 보일 댓글의 내용을 묻는 약속(comment가 구현)
│   │   ├── NotificationMemberEventListener.kt # 회원 영구 삭제 때 그 회원이 받은 알림 삭제
│   │   ├── NotificationRepository.kt
│   │   └── TableNotification.kt
│   ├── interaction/                     # 좋아요·북마크(폴더 다중 소속 포함) 도메인
│   │   ├── InteractionController.kt     # 좋아요·북마크 저장/해제 + 폴더 소속 추가/제거
│   │   ├── InteractionService.kt
│   │   ├── BookmarkFolderController.kt  # 폴더 CRUD·폴더별 게시글 조회
│   │   ├── BookmarkFolderService.kt
│   │   ├── BookmarkFolderDTO.kt
│   │   ├── BookmarkFolderLimits.kt      # 폴더 이름 15자(스펙에도 실림), 회원당 200개(서비스 검사)
│   │   ├── BookmarkRepository.kt
│   │   ├── BookmarkRepositoryCustom.kt
│   │   ├── BookmarkRepositoryImpl.kt    # 북마크만 시각순으로 읽음(폴더 필터 EXISTS/NOT EXISTS 세미조인)
│   │   ├── BookmarkedPostFinder.kt      # 북마크한 글 id를 cursor로 읽음(보이는 글·검색·글 쪽 정렬 키는 post에 물음)
│   │   ├── BookmarkFolderRepository.kt
│   │   ├── BookmarkFolderItemRepository.kt  # bookmark_folder_items (N:M 소속)
│   │   ├── PostReactionRepository.kt
│   │   ├── PostInteractionAdapter.kt    # post의 PostInteractionPort 구현(좋아요·북마크 수와 내 상태, 등록 때 북마크)
│   │   ├── TableBookmark.kt
│   │   ├── TableBookmarkFolder.kt
│   │   ├── TableBookmarkFolderItem.kt
│   │   ├── TablePostReaction.kt
│   │   └── InteractionMemberEventListener.kt # 회원 영구 삭제 때 그 회원의 북마크·폴더·글 좋아요 삭제
│   ├── category/                        # 카테고리 도메인
│   │   ├── CategoryController.kt
│   │   ├── CategoryDTO.kt
│   │   ├── CategoryRepository.kt
│   │   ├── CategoryService.kt
│   │   └── TableCategory.kt
│   ├── admin/                           # 관리자가 한 일과 관리자 사이트 접속의 기록(관리 기능은 그 데이터를 가진 도메인에 있음)
│   │   ├── AdminActionService.kt
│   │   ├── AdminActionRepository.kt
│   │   ├── TableAdminAction.kt
│   │   ├── AdminAccessLogService.kt     # 관리자 사이트의 로그인·로그인 실패·로그아웃과 신고·이의 목록을 연 기록(366일 뒤 삭제)
│   │   ├── AdminAccessLogRepository.kt
│   │   └── TableAdminAccessLog.kt
│   ├── moderation/                      # 글과 댓글의 신고, 숨기기, 이의, 완전히 지우기(docs/CONTENT-MODERATION.md)
│   │   ├── ReportController.kt / ReportService.kt  # 회원의 신고와 처리하지 않은 내 신고(/report)
│   │   ├── ReportAdminController.kt / ReportAdminService.kt  # 관리자의 신고 목록과 "문제없음"으로 닫기(/admin/report)
│   │   ├── ContentHideAdminController.kt # /admin/post·/admin/comment 아래의 숨기기·되돌리기·완전히 지우기
│   │   ├── ContentHideService.kt        # 대상을 잠그고, 칸을 바꾸고, 숨긴 기록과 관리자 기록을 남기고, 신고를 닫고, 결과를 알림
│   │   ├── AppealController.kt          # 숨겨진 내 글과 댓글을 다시 봐 달라고 하기(/appeal)
│   │   ├── AppealAdminController.kt     # 관리자의 요청 목록과 그대로 두기(/admin/appeal)
│   │   ├── AppealService.kt             # 이의를 받고, 상태와 요청 목록을 주고, 그대로 두기로 답함
│   │   ├── ModerationTargetAssembler.kt # 신고 카드와 요청 카드에 보일 글과 댓글의 지금 모습
│   │   ├── ModerationTargetLock.kt      # 같은 글이나 댓글의 일을 한 줄로 세움
│   │   ├── ReportDTO.kt / ContentHideDTO.kt / AppealDTO.kt / ModerationTargetDTO.kt
│   │   ├── ContentReportRepository.kt / ContentHideRepository.kt
│   │   ├── ModerationTarget.kt          # 신고하고 숨길 수 있는 것(글·댓글)
│   │   ├── ReportReason.kt / ReportResolution.kt  # 신고 이유 9가지, 신고를 닫은 결과 4가지
│   │   ├── TableContentReport.kt        # 신고마다 한 행(이유·신고할 때의 글자·처리한 때와 결과)
│   │   └── TableContentHide.kt          # 숨길 때마다 한 행(이유·메모·되돌린 때·이의와 답)
│   ├── purge/                           # 보관 기간이 지난 것(로그인 세션 포함)을 4일마다 치우는 잡(여러 도메인을 부르기만 함)
│   │   └── AccountPurgeJobHandler.kt    # account-purge 잡 처리기
│   ├── feed/                            # RSS 피드 자동 수집 (봇 계정)과 봇이 읽는 출처 관리
│   │   ├── FeedCrawlService.kt          # Stage A: 후보 모으기 → AI로 고르기 → 봇마다 뒷일로 맡김
│   │   ├── FeedCrawlJobHandler.kt / FeedItemJobHandler.kt  # feed-crawl·feed-item 잡 처리기
│   │   ├── FeedItemProcessor.kt         # Stage B: 원문 미리 읽기 → claim → createPost (항목당 독립 트랜잭션)
│   │   ├── FeedParser.kt                # Jsoup xmlParser로 RSS 2.0 / Atom 파싱, 유튜브 채널은 공식 API로
│   │   ├── FeedAdminController.kt / FeedAdminService.kt  # 관리자의 출처·관심사 관리(/admin/feed)
│   │   ├── FeedSourceWriteProcessor.kt  # 출처 추가·수정의 짧은 쓰기 트랜잭션
│   │   ├── FeedDetector.kt              # 관리자가 넣은 주소에서 피드나 유튜브 채널 찾기
│   │   ├── FeedUrlNormalizer.kt         # 중복 판정용 URL 정규화 (dedupe 키 전용)
│   │   ├── FeedBotRepository.kt / FeedSourceRepository.kt / FeedItemRepository.kt
│   │   └── TableFeedBot.kt / TableFeedSource.kt / TableFeedItem.kt
│   └── upload/                          # 이미지 업로드
│       ├── ImageUploadController.kt     # 격리 버킷에 받고 검사를 통과한 것만 공개
│       ├── ImageUploadService.kt
│       ├── ImageUploadDTO.kt
│       ├── UploadedImageRepository.kt / TableUploadedImage.kt
│       ├── UploadedImageCleaner.kt      # 쓰지 않게 된 이미지의 사본과 기록 삭제(댓글 삭제 이벤트·삭제 API·정리 잡)
│       ├── OrphanImageGCService.kt      # 어디서도 참조하지 않는 스토리지 이미지 회수(EventBridge 잡)
│       └── OrphanImageGCJobHandler.kt   # orphan-image-gc 잡 처리기
├── global/
│   ├── common/
│   │   ├── ApiResponse.kt               # 공통 응답 래퍼
│   │   ├── SecurityUtils.kt             # Authentication?.getUserId() 확장 함수
│   │   ├── SecureToken.kt               # 세션·비밀번호재설정 등 불투명 토큰 발급·해시
│   │   ├── Paging.kt                    # 목록 size 상한(1~50)과 관리자 목록의 쪽 번호 범위
│   │   ├── CursorCodec.kt               # 목록 cursor 인코딩·검증
│   │   ├── SeekPredicate.kt             # "이 키 다음부터" 조건식(방향 혼합)
│   │   ├── LikePattern.kt               # 입력한 글자를 LIKE로 그대로 찾는 패턴(%·_ 이스케이프)
│   │   ├── KeysetQuery.kt               # cursor 목록 조회(WHERE·파생 테이블 형태)
│   │   ├── BatchJobLimits.kt            # 배치 잡 공용 마감(90초) — 예약 배치 3종과 og 이미지 사본 소급
│   │   ├── TransactionCallbacks.kt      # 커밋 뒤 실행 등록(afterCommit)
│   │   └── SupabaseStorageClient.kt     # 2026-12-16 전에 올린 Supabase 이미지의 목록 조회·삭제
│   ├── web/
│   │   └── ClientIPResolver.kt          # CloudFront-Viewer-Address 헤더에서 요청자 IP 추출
│   ├── ratelimit/
│   │   ├── RateLimitService.kt          # bucketKey·limit·window 기반 범용 고정윈도 카운터
│   │   ├── IPBucketKey.kt               # 인터넷 주소로 셀 때의 키(IPv6은 앞 64비트)
│   │   ├── RateLimitRepository.kt
│   │   └── TableRateLimit.kt            # 카운터 행(시간 창으로 세는 요청 한도와 조회수 집계가 함께 씀, 테이블 auth_rate_limits)
│   ├── storage/                         # og 이미지 사본·업로드 이미지 저장 인터페이스(구현은 infra/aws)
│   │   ├── ImageStorage.kt
│   │   ├── UploadedImageUrls.kt         # 공개 주소 ↔ 이미지 id
│   │   ├── DisabledImageStorage.kt      # 로컬·테스트용 — 업로드를 받지 않음(app.image-upload.storage=off)
│   │   ├── ThumbnailStorage.kt
│   │   └── SkippingThumbnailStorage.kt  # 로컬·테스트용 — 저장하지 않음(app.og-thumbnail.storage=skip)
│   ├── job/                             # 뒷일 전달(docs/BE-ARCHITECTURE.md §7-5)
│   │   ├── JobPublisher.kt              # 뒷일을 맡기는 인터페이스 + {linksphereJob, event} 모양(JobMessage)
│   │   ├── JobHandler.kt                # 뒷일 한 종류를 처리하는 인터페이스(각 도메인이 구현)
│   │   ├── JobRunner.kt                 # 잡 이름으로 처리기를 찾아 실행
│   │   ├── InProcessJobPublisher.kt     # 개발 환경용 — 같은 프로세스의 전용 스레드
│   │   └── SkippingJobPublisher.kt      # 로컬 도구용 — 맡기지 않고 버림
│   ├── config/
│   │   ├── AsyncConfig.kt               # 비동기 스레드풀 설정
│   │   ├── SecurityConfig.kt            # Spring Security & CORS 설정
│   │   ├── SwaggerConfig.kt
│   │   ├── NullableAwareModelConverter.kt  # Kotlin nullability를 OpenAPI 스키마에 반영
│   │   └── security/
│   │       ├── CustomAccessDeniedHandler.kt
│   │       ├── CustomAuthenticationEntryPoint.kt
│   │       └── RequestAuthenticationFilter.kt  # 요청 인증 필터 타입 — 구현은 auth의 SessionAuthenticationFilter
│   └── exception/
│       ├── GlobalExceptionHandler.kt    # 예외 → ErrorResponse(status, code, message)
│       ├── ErrorCode.kt                 # 오류 code와 HTTP 상태의 목록
│       ├── ErrorResponse.kt             # 오류 응답 봉투(비밀번호를 틀린 응답에는 횟수도 담음)
│       └── *Exception.kt                # 커스텀 예외 36개 — status·code 표는 docs/BE-ARCHITECTURE.md §4
├── tools/                               # 로컬 1회성 CLI 7개(@Profile CommandLineRunner) — AI·임베딩·OG 이미지·언어 백필, 일본어 글 점검, 고아 이미지 정리, 피드 수동 수집
└── infra/
    ├── ai/
    │   ├── GeminiClient.kt              # Gemini AI 콘텐츠 분석·임베딩 생성 (폴백 모델 포함)
    │   ├── GeminiPrompts.kt             # 고정 지시문·출력 스키마, 외부 글을 JSON 자료로 만들기
    │   └── dto/GeminiDtos.kt
    ├── aws/                             # 운영용 뒷일 전달(Lambda self-invoke)과 og 이미지 사본·업로드 이미지 저장(S3)
    │   ├── LambdaJobPublisher.kt        # JobPublisher 구현(app.job.publisher=lambda)
    │   ├── LambdaSelfInvoker.kt
    │   ├── S3ImageStorage.kt            # ImageStorage 구현(app.image-upload.storage=s3) — 격리 버킷과 FE 버킷 uploads/
    │   └── S3ThumbnailStorage.kt        # ThumbnailStorage 구현(app.og-thumbnail.storage=s3) — FE 버킷 og-thumbnails/
    ├── mail/
    │   └── MailClient.kt                # AWS SES 메일 발송(실패해도 로그만, fail-open)
    ├── youtube/                         # YouTube Data API v3로 영상·채널 정보 받기
    │   ├── YoutubeVideoClient.kt
    │   ├── YoutubeVideoUrl.kt           # 주소에서 영상 id 뽑기, 유튜브 그림 주소인지 보기
    │   └── dto/
    └── fcm/
        ├── AwsWorkloadIdentity.kt       # 키 없이 AWS 역할로 Google에 인증(운영, docs/SECRETS-AND-CONFIG.md 7장)
        ├── FcmConfig.kt
        ├── FcmService.kt
        ├── FcmNotificationService.kt
        ├── FcmTokenController.kt        # FCM 토큰 등록/해제
        ├── FcmTokenDTO.kt
        ├── FcmTokenRepository.kt
        ├── FcmTokenService.kt
        ├── FcmTokenMemberEventListener.kt # 탈퇴 신청·영구 삭제 때 알림 토큰 삭제
        └── TableFcmToken.kt
```

---

## API 엔드포인트

글·댓글·답글 등록과 메일 요청 2개(`password-reset/request`, `email-verification/request`)는 `Idempotency-Key` 헤더(UUID)가
필수다. 없으면 400이고, 같은 회원이 같은 키로 다시 보내면 새로 만들지 않는다(`docs/BE-ARCHITECTURE.md` §7-14).

### 🔐 Auth (`/auth`)

| Method   | Endpoint                                | 설명                                          | 인증 |
| -------- | ---------------------------------------- | --------------------------------------------- | ---- |
| `POST`   | `/auth/signup`                           | 회원가입 (인증메일 자동 발송)                 | ❌   |
| `POST`   | `/auth/login`                            | 로그인 (미인증 이메일이어도 성공)             | ❌   |
| `POST`   | `/auth/refresh`                          | Access Token 갱신 (회전 + 재사용 탐지 + 회원 확인, 7일 안 쓰거나 30일이 지나면 다시 로그인) | ❌   |
| `POST`   | `/auth/logout`                           | 로그아웃 (이 기기만)                          | ❌   |
| `POST`   | `/auth/logout-all`                       | 로그아웃 (전체 기기)                          | ✅   |
| `POST`   | `/auth/admin/login`                      | 관리자 로그인 1단계: 비밀번호 (관리자가 아니면 비밀번호가 틀린 것과 같은 401) | ❌   |
| `POST`   | `/auth/admin/login/passkey`              | 관리자 로그인 2단계: 패스키 확인              | ❌   |
| `POST`   | `/auth/admin/login/passkey/registration` | 관리자 로그인 2단계: 패스키 등록 (복구 코드를 한 번만 줌) | ❌   |
| `POST`   | `/auth/admin/login/recovery`             | 관리자 로그인 2단계: 복구 코드 (예전 패스키를 지우고 관리자 로그인을 모두 끊음) | ❌   |
| `POST`   | `/auth/admin/refresh`                    | 관리자 Access Token 갱신 (35분 안 쓰거나 8시간이 지나면 다시 로그인) | ❌   |
| `POST`   | `/auth/admin/logout`                     | 관리자 사이트 로그아웃                        | ❌   |
| `GET`    | `/auth/account`                          | 내 계정 정보 조회                             | ✅   |
| `PATCH`  | `/auth/account`                          | 닉네임·이미지 수정                            | ✅   |
| `PATCH`  | `/auth/account/password`                 | 비밀번호 변경                                 | ✅   |
| `POST`   | `/auth/account/deletion`                 | 회원탈퇴 신청 (14일 유예, 로그인 시 자동 복구)| ✅   |
| `GET`    | `/auth/account/nickname-availability`    | 닉네임 사용 가능 여부                         | ❌   |
| `GET`    | `/auth/email-availability`               | 이메일 사용 가능 여부                         | ❌   |
| `POST`   | `/auth/password-reset/request`           | 비밀번호 찾기 요청 (항상 200)                 | ❌   |
| `POST`   | `/auth/password-reset/confirm`           | 비밀번호 재설정                               | ❌   |
| `POST`   | `/auth/email-verification/request`       | 인증메일 발송/재발송                          | ❌   |
| `POST`   | `/auth/email-verification/confirm`       | 이메일 인증 확인                              | ❌   |

### 📝 Post (`/post`)

| Method   | Endpoint                  | 설명                           | 인증 |
| -------- | ------------------------- | ------------------------------ | ---- |
| `POST`   | `/post`                   | 게시글 생성 (AI 분석 포함, 이메일 미인증 시 403) | ✅   |
| `GET`    | `/post`                   | 게시글 목록 조회 (검색·필터)   | 선택(로그인 시 좋아요·북마크 반영) |
| `GET`    | `/post/{id}`              | 게시글 상세 조회               | 선택(로그인 시 좋아요·북마크 반영) |
| `POST`   | `/post/{id}/view`         | 조회 기록 (같은 회원·IP는 하루 한 번만 조회수 증가, 응답에 조회수) | 선택(로그인 시 최근 열람 시각 갱신) |
| `PATCH`  | `/post/{id}`              | 게시글 수정                    | ✅   |
| `PATCH`  | `/post/{id}/visibility`   | 게시글 공개/비공개 토글        | ✅   |
| `PUT`    | `/post/{id}/memo`         | 나만 보는 메모 저장 (남의 글도 가능, 빈 글자면 삭제) | ✅   |
| `DELETE` | `/post/{id}`              | 게시글 삭제                    | ✅   |
| `GET`    | `/link-preview?url=`      | 등록 전 링크 미리보기 (읽은 결과만 10분 캐시, 이메일 미인증 시 403) | ✅   |
| `GET`    | `/og/post/{id}`           | 메신저 미리보기 봇용 글 OG 태그 HTML (`text/html`, 5분 공개 캐시) | ❌   |

`/link-preview`는 `/post` 아래가 아니다 — `GET /post/*`가 비로그인에게 열려 있어, 그 아래 두면 로그인 없이 크롤링을
시키는 경로가 된다(`LinkPreviewController`).

`/og/post/{id}`는 JSON이 아니라 HTML을 준다. 카카오톡·Slack 같은 미리보기 봇이 글 주소(`/post/<id>`)를 열면 CloudFront Function이
그 요청만 이리로 보낸다. 항상 비로그인 기준이라 공개 글만 그 글의 제목·설명·썸네일이 실리고, 볼 수 없는 글·없는 글은 사이트 이름·소개만
실린다(`PostOGController`).

**게시글 목록 쿼리 파라미터**: `category`, `search`, `filter`, `nickname`, `author`, `cursor`, `size`. 첫 쪽은 `cursor` 없이 요청하고 다음 쪽은 응답의 `nextCursor`를 보낸다(`null`이면 끝). `page`는 받지 않는다([`docs/PAGINATION.md`](docs/PAGINATION.md) §5.1).

### 💬 Comment (`/post/{postId}/comment`, `/comment/{id}`)

| Method   | Endpoint                                      | 설명                    | 인증 |
| -------- | --------------------------------------------- | ----------------------- | ---- |
| `GET`    | `/post/{postId}/comment`                      | 댓글 목록 조회          | 선택(로그인 시 좋아요 반영) |
| `GET`    | `/comment/my`                                 | 내 댓글 목록 조회 (cursor) | ✅   |
| `POST`   | `/post/{postId}/comment`                      | 댓글 작성 (이미지 포함, 이메일 미인증 시 403) | ✅   |
| `POST`   | `/comment/{commentId}/reply`                  | 답글 작성 (이미지 포함, 이메일 미인증 시 403) | ✅   |
| `PATCH`  | `/comment/{commentId}`                        | 댓글/답글 수정          | ✅   |
| `DELETE` | `/comment/{commentId}`                        | 댓글/답글 삭제          | ✅   |

### ❤️ Interaction

| Method   | Endpoint                              | 설명                                     | 인증 |
| -------- | -------------------------------------- | ---------------------------------------- | ---- |
| `PUT`    | `/post/{postId}/like`                  | 게시글 좋아요 (멱등)                     | ✅   |
| `DELETE` | `/post/{postId}/like`                  | 게시글 좋아요 취소 (멱등)                | ✅   |
| `PUT`    | `/comment/{commentId}/like`            | 댓글 좋아요 (멱등)                       | ✅   |
| `DELETE` | `/comment/{commentId}/like`            | 댓글 좋아요 취소 (멱등)                  | ✅   |
| `PUT`    | `/post/{postId}/bookmark`              | 게시글 북마크 (멱등, 기존 폴더 소속은 유지) | ✅   |
| `DELETE` | `/post/{postId}/bookmark`              | 게시글 북마크 해제 (멱등, 소속도 전부 삭제) | ✅   |
| `POST`   | `/bookmark/{postId}/folders/{folderId}` | 폴더에 추가 (북마크 없으면 자동 생성)    | ✅   |
| `DELETE` | `/bookmark/{postId}/folders/{folderId}` | 그 폴더에서만 제거 (북마크는 유지). `?removeBookmarkIfEmpty=true`면 남은 소속이 없을 때만 북마크도 삭제 | ✅   |
| `DELETE` | `/bookmark/{postId}/folders`           | 폴더 소속 전체 해제 (→ 미분류)           | ✅   |
| `POST`   | `/bookmark/batch/folders/{folderId}/add`    | 여러 게시글을 한 폴더에 일괄 추가 (북마크 없으면 자동 생성) | ✅   |
| `POST`   | `/bookmark/batch/folders/{folderId}/remove` | 여러 게시글을 한 폴더에서 일괄 제거      | ✅   |
| `POST`   | `/bookmark/batch/delete`               | 여러 북마크 일괄 삭제 (폴더 구분 없이 북마크 자체를 삭제) | ✅   |

북마크 하나가 **여러 폴더에 동시에 소속**될 수 있다(N:M). 위 단건 세 엔드포인트는 모두
멱등 — 이미 그 상태여도 200을 반환하며 404를 던지지 않는다. 자세한 폴더 모델은 아래
Bookmark Folder 섹션 참고.

### 📁 Bookmark Folder (`/bookmark/folders`)

| Method   | Endpoint                          | 설명                                             | 인증 |
| -------- | ---------------------------------- | ------------------------------------------------ | ---- |
| `GET`    | `/bookmark/folders`                | 내 폴더 목록 (폴더별 소속 수 + 미분류 수)         | ✅   |
| `POST`   | `/bookmark/folders`                | 폴더 생성                                         | ✅   |
| `PATCH`  | `/bookmark/folders/{folderId}`     | 폴더 이름 수정                                    | ✅   |
| `PUT`    | `/bookmark/folders/{folderId}/pin` | 폴더 고정 (멱등, 이미 고정이면 처음 고정한 시각 유지) | ✅   |
| `DELETE` | `/bookmark/folders/{folderId}/pin` | 폴더 고정 해제 (멱등)                             | ✅   |
| `DELETE` | `/bookmark/folders/{folderId}`     | 폴더 삭제 (그 폴더에만 있던 북마크만 미분류로)    | ✅   |
| `GET`    | `/bookmark/folders/{folderKey}/posts` | 폴더별 게시글 조회. `folderKey`: `all` \| `uncategorized` \| 폴더 UUID | ✅   |

**미분류** = 어느 폴더에도 소속되지 않은 상태(소속 row 0개), `folder_id IS NULL`이 아니다.
**전체**(`all`)는 소속 폴더 수와 무관하게 북마크 하나당 한 번만 나온다(EXISTS 세미조인으로
중복 방지).
**고정**은 폴더의 `pinnedAt`(고정한 시각, 목록 응답에 포함)이다. 서버는 고정 여부로 목록을 거르거나 정렬하지 않고,
"고정한 폴더" 구획(`pinnedAt` 오름차순)과 최근 구획에서의 제외는 FE가 계산한다.

### 📁 Category (`/common/category-option`)

| Method | Endpoint                         | 설명               | 인증 |
| ------ | -------------------------------- | ------------------ | ---- |
| `GET`  | `/common/category-option`        | 전체 카테고리 목록 | ❌   |
| `GET`  | `/common/category-option/{slug}` | 카테고리 상세 조회 | ❌   |

전체 목록 응답은 `Cache-Control: max-age=300, public, stale-while-revalidate=604800`으로 브라우저가 저장해 두고 쓴다
(`CategoryController`) — 카테고리를 DB에서 바꾸면 방문 한 번만큼 늦게 보인다.

### 🔔 FCM Token (`/fcm`)

| Method   | Endpoint              | 설명                | 인증 |
| -------- | --------------------- | ------------------- | ---- |
| `POST`   | `/fcm/token`          | FCM 토큰 등록       | ✅   |
| `POST`   | `/fcm/token/deletion` | FCM 토큰 해제       | ✅   |

### 📥 Notification (`/notifications`)

| Method   | Endpoint                 | 설명                                                          | 인증 |
| -------- | ------------------------ | ------------------------------------------------------------- | ---- |
| `GET`    | `/notifications`         | 받은 알림 목록 (cursor). 댓글·답글과 운영자가 처리한 결과     | ✅   |
| `GET`    | `/notifications/summary` | 확인하지 않은 알림 수와 읽지 않은 댓글·답글 알림              | ✅   |
| `POST`   | `/notifications/seen`    | 넘긴 알림과 그보다 먼저 온 알림을 확인함으로 바꾼다           | ✅   |
| `POST`   | `/notifications/read`    | 넘긴 알림을 읽음으로 바꾼다                                   | ✅   |

### 🚩 Report (`/report`)

| Method   | Endpoint          | 설명                                                                 | 인증 |
| -------- | ----------------- | -------------------------------------------------------------------- | ---- |
| `POST`   | `/report`         | 글이나 댓글 신고 (이유, 설명). 하루 20건. 이메일 미인증·데모 계정은 403 | ✅   |
| `GET`    | `/report/pending` | 아직 처리하지 않은 내 신고의 글·댓글 id (최근 100개)                 | ✅   |

### 🙋 Appeal (`/appeal`)

| Method   | Endpoint  | 설명                                                                  | 인증 |
| -------- | --------- | --------------------------------------------------------------------- | ---- |
| `GET`    | `/appeal` | 숨겨져 있는 내 글과 댓글의 이유와 이의 상태 (최근 100개)               | ✅   |
| `POST`   | `/appeal` | 숨겨진 내 글이나 댓글을 다시 봐 달라고 하기. 숨겨져 있는 동안 한 번    | ✅   |

### 🛠️ Admin (`/admin`)

관리자 역할(`ADMIN`)이 `/auth/admin/login`으로 로그인했을 때만 부를 수 있고 나머지는 403이다. 역할은 운영 DB에서 SQL로만 준다([docs/BE-ARCHITECTURE.md](docs/BE-ARCHITECTURE.md) §5).

| Method   | Endpoint                  | 설명                                                                      | 인증 |
| -------- | ------------------------- | ------------------------------------------------------------------------- | ---- |
| `GET`    | `/admin/post`             | 글마다의 AI 분석 상태와 이유, 분석 기록, 상태별 수 (쪽 번호, `sort`·`status`·`query`·`ids`·`openedAt`) | ✅   |
| `POST`   | `/admin/post/ai-analysis` | 고른 글(1~50개)의 AI 분석을 다시 맡긴다                                   | ✅   |
| `GET`    | `/admin/feed`             | 봇 전체와 봇이 읽는 출처 전체(등록한 시각, 상태, 올린 글 수)               | ✅   |
| `POST`   | `/admin/feed/source/check` | 주소를 읽어 저장될 피드 주소·이름·최근 글 제목을 확인 (저장 안 함)       | ✅   |
| `POST`   | `/admin/feed/source`      | 출처 추가 (피드·블로그·유튜브 채널 주소)                                  | ✅   |
| `PUT`    | `/admin/feed/source/{id}` | 출처의 이름·주소·봇 수정                                                  | ✅   |
| `PUT`    | `/admin/feed/source/{id}/enabled` | 출처 켜기·끄기                                                    | ✅   |
| `DELETE` | `/admin/feed/source/{id}` | 출처 삭제 (올린 글은 남음)                                                | ✅   |
| `PUT`    | `/admin/feed/bot/{botId}/topic` | 봇의 관심사 수정 (1~300자)                                          | ✅   |
| `PUT`    | `/admin/post/{postId}/hide` | 글 숨기기 (이유, 관리자만 보는 메모). 쓴 사람에게만 보인다              | ✅   |
| `DELETE` | `/admin/post/{postId}/hide` | 숨긴 글 되돌리기                                                        | ✅   |
| `PUT`    | `/admin/comment/{commentId}/hide` | 댓글 숨기기. 다른 사람에게는 자리만 보인다                        | ✅   |
| `DELETE` | `/admin/comment/{commentId}/hide` | 숨긴 댓글 되돌리기                                                | ✅   |
| `DELETE` | `/admin/post/{postId}`    | 글을 완전히 지우기 (불법촬영물일 때만, 되돌릴 수 없음)                    | ✅   |
| `DELETE` | `/admin/comment/{commentId}` | 댓글을 사진 파일까지 완전히 지우기 (불법촬영물일 때만, 되돌릴 수 없음) | ✅   |
| `GET`    | `/admin/report`           | 신고 목록. 같은 글이나 댓글의 신고를 하나로 묶는다 (쪽 번호, `status`)    | ✅   |
| `GET`    | `/admin/report/count`     | 처리할 신고, 다시 봐 달라는 요청, 처리한 신고의 수                        | ✅   |
| `POST`   | `/admin/report/dismissal` | 신고(1~100개)를 문제없음으로 닫는다                                       | ✅   |
| `GET`    | `/admin/appeal`           | 다시 봐 달라는 요청 목록. 오래 기다린 것부터 (쪽 번호)                    | ✅   |
| `POST`   | `/admin/appeal/{hideId}/rejection` | 그대로 숨겨 두기로 답한다 (쓴 회원에게 보일 설명)                | ✅   |

### 📤 Upload (`/upload`)

| Method | Endpoint              | 설명                                                     | 인증 |
| ------ | ---------------------- | -------------------------------------------------------- | ---- |
| `POST` | `/upload/image`        | 이미지 업로드 시작. 격리 버킷에 올릴 주소를 준다            | ✅   |
| `POST` | `/upload/image/{uploadId}/complete` | 검사 결과 확인. `READY`가 될 때까지 부른다 | ✅   |
| `DELETE` | `/upload/image/{uploadId}` | 올렸지만 등록하지 않은 이미지 삭제. 쓰이는 이미지는 남긴다 | ✅   |

### 📚 Swagger UI

**공개 API 문서**: <https://baechan.github.io/link-sphere_BE_NEW/api-docs/> — `main` 코드의 스펙을
읽기 전용으로 보여 줍니다("Try it out" 없음, 이 페이지에서 운영 API로 요청이 나가지 않음).
`src/main/**`·`build.gradle.kts` 등이 바뀐 `main` 병합마다 `api-docs-pages.yml`이 다시
올립니다(운영 도메인이 아니라 GitHub Pages에 두는 이유와 설정은 `docs/DEPLOY.md`
"공개 API 문서 (GitHub Pages)").

운영 Lambda에는 Swagger UI가 없습니다 — `developmentOnly` 의존성이라 운영 Lambda
아티팩트(shadowJar)에는 포함되지 않습니다. 요청을 직접 보내 보려면 로컬 서버 실행 후
아래 주소를 씁니다(context-path `/api` 포함):

```
http://localhost:8080/api/swagger-ui/index.html
```

운영 환경에서도 스펙 JSON(`/api/v3/api-docs`)은 계속 제공됩니다.

**⚠️ 이 스펙 JSON을 FE가 실제로 소비합니다.** FE 레포는 `openapi-typescript`로
이 스펙을 읽어 응답 타입을 코드젠하고(`src/shared/api/generated/`, 상세는 FE
`docs/OPENAPI-CODEGEN.md` 참고), `openapi-drift-check.yml`이 매일 한 번 운영
`/api/v3/api-docs`를 호출해 FE에 커밋된 스냅샷과 비교합니다 — 불일치하면 FE
레포에 GitHub Issue가 자동으로 열립니다. 즉 BE에서 DTO 필드를 추가/제거하거나
nullable 여부를 바꾸면 FE 레포에 영향이 전파됩니다.

Kotlin `String?` 같은 nullable 타입은 springdoc이 기본적으로 `required` 배열에서만
빼고 스펙에 `nullable: true`를 붙이지 않는데, 실제 런타임(Jackson)은 그 필드를 항상
포함하고 값만 `null`로 내려보냅니다. `global/config/NullableAwareModelConverter.kt`가
빌드된 스펙을 후처리해 이 간극을 메꿉니다. `$ref`로 참조되는 중첩 객체 프로퍼티(예:
`CommentResponse.linkMetadata`)도 스펙이 OpenAPI 3.1이 된 뒤(springdoc 2.10.0, BE #116 /
FE #419)로는 `oneOf: [{"$ref": ...}, {"type": "null"}]`로 nullable이 실립니다 — 3.0
시절에는 원시 타입 프로퍼티에만 통했습니다(경위는 FE `docs/OPENAPI-CODEGEN.md` §8·§10).

---

## 시작하기

### 사전 요구사항

- **JDK 17** 이상
- **Supabase (PostgreSQL)** 데이터베이스

### 1. 설정 파일 생성

`src/main/resources/application-secret.yml` 파일을 생성하고 아래 내용을 본인 환경에 맞게 수정합니다:

```yaml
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

> ⚠️ 이 파일은 `.gitignore`에 등록되어 있으므로 git에 커밋되지 않습니다.

운영 DB에 붙을 때 `username`은 내용만 읽고 쓰는 `link_sphere_app.<ref>`입니다([docs/DEPLOY.md](docs/DEPLOY.md) 16-3).

FCM을 사용하려면 `src/main/resources/firebase-service-account.json` 파일도 추가해야 합니다.
로컬에서만 쓰는 파일입니다. 없으면 경고만 남기고 알림이 꺼집니다. 운영은 키 없이 인증합니다([docs/SECRETS-AND-CONFIG.md](docs/SECRETS-AND-CONFIG.md) 7장).
키는 Firebase Console > 프로젝트 설정 > 서비스 계정 > 새 비공개 키 생성에서 받습니다. 옛 키는 2026-12-23에 지워서 쓸 수 없습니다.

### 2. 실행

```bash
./gradlew bootRun
```

서버가 **`http://localhost:8080`** 에서 시작됩니다.

### 3. 빌드

```bash
./gradlew build
```

### 4. pre-commit 훅 연결 (클론마다 1회)

```bash
git config core.hooksPath .githooks
```

커밋 전 자동으로 `ktlintCheck`를 실행하는 훅이다(`.githooks/pre-commit`). 상대 경로라
클론·워크트리마다 한 번씩 실행해야 한다. ktlint-gradle 플러그인이 제공하는
`./gradlew addKtlintCheckGitPreCommitHook`은 `git worktree`에서 깨지므로(`docs/CI-CHECK-GATE.md`
§7.5) 쓰지 않는다.

### 5. 테스트

```bash
./gradlew test             # 단위 테스트 - DB·Docker 없이 돈다
./gradlew integrationTest  # 저장소 통합 테스트 - Docker 필요(실제 Postgres 컨테이너)
./gradlew coverageReport   # 위 둘을 돌린 뒤 합친 커버리지 → build/reports/jacoco/coverageReport/html/index.html
```

- `integrationTest`는 `@PostgresIntegrationTest`(`src/test/kotlin/com/example/linksphere/support/PostgresIntegrationTest.kt`)를
  붙인 테스트만 돌린다. 운영과 같은 스키마(번호 붙은 SQL `src/main/resources/db/migration/`)를 Flyway가 pgvector
  Postgres 17 컨테이너에 만들어 네이티브 SQL·일괄 DELETE·FK cascade·동시 요청을 실제로 실행한다.
- CI `check` 잡과 배포 워크플로 모두 둘 다 돌린다.
- PR CI는 바뀐 `src/main/kotlin` 파일의 커버리지와 테스트가 실행하지 않는 줄을 PR 댓글로 보인다(정보용, 머지를 막지
  않음 — `docs/CI-CHECK-GATE.md` §4.2).
- DB 구조를 바꿀 때는 `src/main/resources/db/migration/`에 다음 번호의 SQL을 더한다(`docs/DEPLOY.md` 16장). `src/main/resources/sql/`은
  번호를 붙이기 전의 기록이라 더 늘리지 않는다.

---

## 🚀 배포 (Deployment)

이 프로젝트는 **AWS Lambda SnapStart** 기반으로 배포됩니다.

- **GitHub Actions**: CI/CD 자동화 워크플로우
- **AWS Lambda (SnapStart)**: Shadow JAR 기반 서버리스 실행 (도쿄 리전, arm64 / 2048MB)
- **AWS S3**: Lambda 배포 JAR 저장소 (`deployments/` 30일 만료 수명 주기)
- **Amazon EventBridge**: 5분 간격 워밍 핑(콜드스타트 완화) + 4일 1회 RSS 피드 자동
  수집 트리거(`domain/feed/`, `docs/DEPLOY.md` 8장). 회원탈퇴 유예 만료 정리
  (`account-purge`)도 전용 룰 없이 같은 RSS 피드 룰에 타겟만 추가하는 방식으로
  **이미 적용돼 운영 중**이다(`docs/DEPLOY.md` §10).
  설계·시행착오·프로덕션 검증 기록은 [**docs/RSS-FEED-BOT.md**](./docs/RSS-FEED-BOT.md) 참고
- **Amazon CloudFront**: `/api/*` → Lambda, 그 외 → S3(FE). FE와 같은 오리진
  - 커스텀 도메인(`linksphere.click`)이 연결돼 있고, WAF가 요청 바디 크기 등을
    제한한다(`SizeRestrictions_BODY`, 8,192바이트 초과 차단). Lambda Origin Access
    Control(OAC)도 **이미 적용 완료**됐다 — Function URL AuthType은 `AWS_IAM`이고
    CloudFront가 SigV4로 서명해 호출하는 경로로만 접근 가능하다(`docs/DEPLOY.md` §5-1)
  - SPA 클라이언트 라우팅 폴백은 CloudFront Function(FE 저장소 `infra/cloudfront-functions/`)이
    담당하며 S3 비헤이비어에만 연결되어 있다. **배포 레벨 `CustomErrorResponses`에 403/404를
    다시 추가하지 말 것** — 오리진 구분 없이 걸려서 이 API가 반환하는 403/404까지 index.html로
    가려버린 적이 있다(2026-07-28). 자세한 내용은 FE 저장소
    `docs/SYSTEM-ARCHITECTURE.md`의 "SPA 라우팅 폴백" 절 참고
- **Supabase**: 클라우드 PostgreSQL 데이터베이스 (도쿄 리전)

> App Runner로 운영했던 이전 배포 방식은 [**docs/DEPLOY-WHEN-APP-RUNNER.md**](./docs/DEPLOY-WHEN-APP-RUNNER.md)를 참고하세요.

### 배포 프로세스 요약

1. **GitHub Push**: `main` 브랜치에 코드가 푸시됩니다.
2. **검사와 DB 변경**: `./gradlew ktlintCheck test integrationTest shadowJar`로 검사합니다. 운영에 실행할 SQL이 있으면 사람의 승인을 받은 뒤 Flyway로 실행합니다. 실패하거나 거절하면 배포하지 않습니다.
3. **JAR 빌드**: fat JAR를 빌드하고 **AWS S3**에 업로드합니다.
4. **Lambda 코드 업데이트**: S3의 새 JAR를 참조하도록 Lambda 함수를 업데이트합니다.
5. **버전 발행**: `publish-version`으로 **SnapStart 스냅샷**을 생성합니다.
6. **연속 호출 검증**: 방금 발행한 버전을 5회 연속 직접 호출해 전부 `statusCode 200`인지 확인하고, cursor로 첫 쪽과 다음 쪽도 읽고, 로그아웃 응답의 삭제 쿠키와 HSTS를 확인합니다. 이어서 데모 계정으로 로그인해 내 정보·북마크·알림·내 댓글을 읽고 로그아웃합니다. 하나라도 실패하면 아래 승격 없이 워크플로우가 실패합니다.
7. **alias 업데이트**: 검증을 통과했을 때만 `prod` alias가 새 버전을 가리키도록 교체합니다.

자세한 배포 과정은 [**docs/DEPLOY.md**](./docs/DEPLOY.md) 문서를 참고해주세요.

### Lambda 핵심 구조

Lambda에서는 **serverless-java-container**가 이벤트를 서블릿 요청으로 바꿔 필터 체인과 `DispatcherServlet`을 돌립니다(Tomcat 소켓 없음, 경위는 [docs/DEPLOY.md](./docs/DEPLOY.md) "요청 경로를 serverless-java-container로 처리하는 이유"):

```
API 요청 → CloudFront(/api/*) → Lambda Function URL(prod alias)
  → LambdaHandler.handleRequest()
    → serverless-java-container(container.proxy)
      → 서블릿 필터 → Spring DispatcherServlet → 응답
```

### 콜드스타트 대응

SnapStart 체크포인트 **이전**(`companion object init`)에 읽기 전용 엔드포인트로 워밍업 요청을
흘려보내, 처음 쓰는 클래스 로딩·Security 필터 체인 첫 통과·Hibernate 쿼리 처리 같은 준비를
스냅샷에 포함시킵니다. DB 커넥션은 스냅샷에 남지 않아 복원 뒤 다시 맺습니다. 동일 조건 비교에서
**콜드 첫 요청 2,210ms → 1,046ms(53% 감소)**.

> ⚠️ 이 워밍업은 **Lambda Web Adapter 레이어가 없는 상태**를 전제로 합니다. 레이어를 되돌리면
> 워밍업이 깨져 502가 발생합니다. 측정 데이터·장애 사후 분석·측정 방법론은
> [**docs/PERFORMANCE.md**](./docs/PERFORMANCE.md), 롤백 절차는
> [**docs/LAMBDA-CONFIG-ROLLBACK.md**](./docs/LAMBDA-CONFIG-ROLLBACK.md)를 참고하세요.

---

## 환경 설정

| 항목                   | 설명                 | 파일                     |
| ---------------------- | -------------------- | ------------------------ |
| 서버 포트, JPA 설정 등 | 공통 설정            | `application.yml`        |
| DB 접속 정보, API 키   | 민감 정보 (git 제외) | `application-secret.yml` |
| Firebase 서비스 계정   | FCM 인증 (git 제외)  | `firebase-service-account.json` |

위 표는 로컬 실행 기준입니다. 운영(Lambda)은 DB 비밀번호와 외부 서비스 키 3개를 AWS Parameter Store에서, 나머지 설정을 환경변수에서
읽습니다. Firebase에는 키 없이 AWS 역할로 인증합니다. 모든 비밀값과 설정의 위치, 바꾸는 방법은
[docs/SECRETS-AND-CONFIG.md](docs/SECRETS-AND-CONFIG.md)에 모아 두었습니다.

---

## 문서

**처음 왔다면** — 여기서 시작

- [FE 레포 `docs/ONBOARDING.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/ONBOARDING.md) — FE·BE 공통 길잡이: 전체 그림, 기능별 문서·코드 지도, 읽는 순서, 공통 용어 (정본은 FE 레포)

**프로젝트 전반**

- [`CHANGELOG.md`](CHANGELOG.md) — 버전별 변경 사항 (Keep a Changelog)

**서사형** — "왜 만들었고 어떻게 동작하는지"

- [`docs/RSS-FEED-BOT.md`](docs/RSS-FEED-BOT.md) — RSS·유튜브 자동 수집 봇 3명: 발견(RSS·유튜브 API, AI로 고르기)·등록(크롤링)·분석(AI) 3단계 구조
- [`docs/AI-ASYNC-PROCESSING.md`](docs/AI-ASYNC-PROCESSING.md) — 게시글 AI 분석을 비동기(Lambda self-invoke)로 뺀 이유와 구조
- [`docs/CI-CHECK-GATE.md`](docs/CI-CHECK-GATE.md) — ktlint·테스트를 PR·배포 파이프라인의 실제 게이트로 정비한 과정
- [`docs/PERFORMANCE.md`](docs/PERFORMANCE.md) — Lambda 콜드스타트 원인 분석과 최적화 근거
- [`docs/TRAFFIC-MANAGEMENT.md`](docs/TRAFFIC-MANAGEMENT.md) — 트래픽 관리 다층 방어: WAF IP 제한·앱 엔드포인트별 한도·검색 강등·알람과 콘솔 런북
- [`docs/ACCOUNT-DELETION.md`](docs/ACCOUNT-DELETION.md) — 회원탈퇴 14일 유예기간: 즉시 익명화 대신 신청→유예→로그인 복구/만료 익명화 2단계로 바꾼 이유와 구조
- [`docs/PAGINATION.md`](docs/PAGINATION.md) — 목록 페이지네이션: offset과 cursor를 합성 데이터로 비교한 실험, 전환된 cursor 구조와 판단 근거
- [`docs/SECRETS-AND-CONFIG.md`](docs/SECRETS-AND-CONFIG.md) — 비밀값과 설정: 무엇이 어디에 있는지 위치표, 그 자리에 둔 이유, 바꾸고 더하는 순서, 서버가 시작하지 못할 때
- [`docs/DATA-PROTECTION.md`](docs/DATA-PROTECTION.md) — 개인정보 보호 정책: 이메일 컬럼을 암호화하지 않기로 한 근거와 실제 유출 지점 보완
- [`docs/OG-THUMBNAIL.md`](docs/OG-THUMBNAIL.md) — 피드 카드용 og 이미지 사본: 글을 쓸 때 서버가 줄인 사본을 만들어 두는 흐름, 늦게 온 잡을 버리는 방법, 기존 글 소급
- [`docs/YOUTUBE-DATA.md`](docs/YOUTUBE-DATA.md) — 유튜브에서 받은 정보: 30일 규정, 4일마다 새로 확인하고 사라진 영상의 정보를 지우는 방법, 직접 쓴 제목을 지키는 방법
- [`docs/CONTENT-MODERATION.md`](docs/CONTENT-MODERATION.md) — 신고와 글·댓글 숨기기: 신고가 들어와 닫히기까지, 숨긴 것이 누구에게 어떻게 보이는지, 완전히 지우기, 결과를 알리는 알림과 이의, 운영자가 지킬 것

**절차** — "이럴 땐 이렇게 한다"

- [`docs/DEPLOY.md`](docs/DEPLOY.md) — 배포 인프라 설정·변경, EventBridge 룰 조작, GitHub Actions 배포 흐름
- [`docs/LAMBDA-CONFIG-ROLLBACK.md`](docs/LAMBDA-CONFIG-ROLLBACK.md) — `prod` alias를 안전 버전으로 롤백해야 할 때

**레퍼런스** — "지금 무엇으로, 왜 이렇게 구성되어 있는가"

- [`docs/BE-ARCHITECTURE.md`](docs/BE-ARCHITECTURE.md) — 요청 파이프라인, 레이어 규칙과 허용 예외, 응답·에러 계약, 패턴 카탈로그, 자동 검사, 알려진 예외. 새 코드를 쓰기 전에 먼저 읽는다

**보관** — 더 이상 갱신하지 않음

- [`docs/HISTORY.md`](docs/HISTORY.md) — 2026-08-01부터 갱신 중단. 이후 이력은 FE 레포에서 통합 관리
- [`docs/VERSION-COMPATIBILITY.md`](docs/VERSION-COMPATIBILITY.md) — 2026-09-14부터 갱신 중단. BE·FE 버전 호환 매트릭스는 FE 레포에서 통합 관리
- [`docs/DEPLOY-WHEN-APP-RUNNER.md`](docs/DEPLOY-WHEN-APP-RUNNER.md) — App Runner로 운영하던 이전 배포 방식

**작업 계획** — "무엇을 하기로 했는지"

- [`docs/plans/`](docs/plans/) — plan mode로 세운 계획의 스냅샷 (원문 append-only — H1 아래 "구현 결과" 블록만 병합 뒤에도 고침, 파일마다 여기 개별 등록하지 않음)

> 문서 분류 기준과 작성 규칙은 [`.claude/rules/docs-format.md`](.claude/rules/docs-format.md) 참고.

---

## Frontend

프론트엔드 프로젝트: [link-sphere_FE_NEW](https://github.com/BAECHAN/link-sphere_FE_NEW)

- 회원 API의 CORS 허용 Origin(`application.yml`의 `app.cors.allowed-origins`): `http://localhost:*`,
  `https://localhost:*`, `https://dbw3brui6htwk.cloudfront.net`, `https://linksphere.click`,
  `https://www.linksphere.click`
- 관리자 API(`/admin/**`, `/auth/admin/**`)의 CORS 허용 Origin: 관리자 사이트 하나(`app.admin.url`, `https://admin.linksphere.click`)
