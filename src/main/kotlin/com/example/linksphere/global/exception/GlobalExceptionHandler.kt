package com.example.linksphere.global.exception

import com.example.linksphere.global.web.ClientIPResolver
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(PostNotFoundException::class)
    fun handlePostNotFoundException(e: PostNotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.POST_NOT_FOUND, e.message ?: "Post not found")

    @ExceptionHandler(PostHiddenException::class)
    fun handlePostHiddenException(e: PostHiddenException): ResponseEntity<ErrorResponse> = toResponse(e.code, e.message.orEmpty())

    @ExceptionHandler(CommentNotFoundException::class)
    fun handleCommentNotFoundException(e: CommentNotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.COMMENT_NOT_FOUND, e.message ?: "Comment not found")

    @ExceptionHandler(CategoryNotFoundException::class)
    fun handleCategoryNotFoundException(e: CategoryNotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.CATEGORY_NOT_FOUND, e.message ?: "Category not found")

    @ExceptionHandler(CommentDeletedException::class)
    fun handleCommentDeletedException(e: CommentDeletedException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.COMMENT_DELETED, e.message ?: "Comment was deleted")

    @ExceptionHandler(ContentNotHiddenException::class)
    fun handleContentNotHiddenException(e: ContentNotHiddenException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.CONTENT_NOT_HIDDEN, e.message.orEmpty())

    @ExceptionHandler(AppealNotPendingException::class)
    fun handleAppealNotPendingException(e: AppealNotPendingException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.APPEAL_NOT_PENDING, e.message.orEmpty())

    @ExceptionHandler(InvalidImageException::class)
    fun handleInvalidImageException(e: InvalidImageException): ResponseEntity<ErrorResponse> = toResponse(e.code, e.message.orEmpty())

    @ExceptionHandler(UploadedImageNotFoundException::class)
    fun handleUploadedImageNotFoundException(e: UploadedImageNotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.UPLOADED_IMAGE_NOT_FOUND, e.message.orEmpty())

    @ExceptionHandler(ForbiddenException::class)
    fun handleForbiddenException(e: ForbiddenException, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        logDenied(ErrorCode.FORBIDDEN, request)
        return toResponse(ErrorCode.FORBIDDEN, e.message ?: "Access denied")
    }

    // 컨트롤러 @PreAuthorize가 거절한 요청 - 역할에 그 권한이 없다(데모 계정의 계정 설정 변경 등, MemberRole). 메서드 보안이
    // 던지는 AuthorizationDeniedException은 AccessDeniedException 하위인데, 이 핸들러가 없으면 아래 Exception 안전망이 먼저 잡아
    // 500 + "Unhandled exception" 로그(App5xx 알람)로 샌다. 코드는 URL 단계 거절(CustomAccessDeniedHandler)과 같은 ACCESS_DENIED다.
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException::class)
    fun handleAccessDeniedException(e: org.springframework.security.access.AccessDeniedException, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        logDenied(ErrorCode.ACCESS_DENIED, request)
        return toResponse(ErrorCode.ACCESS_DENIED, "Access is denied")
    }

    @ExceptionHandler(DuplicateMemberException::class)
    fun handleDuplicateMemberException(
        e: DuplicateMemberException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_MEMBER, e.message ?: "Duplicate member")

    @ExceptionHandler(DuplicateNicknameException::class)
    fun handleDuplicateNicknameException(
        e: DuplicateNicknameException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_NICKNAME, e.message ?: "Duplicate nickname")

    @ExceptionHandler(DuplicatePostException::class)
    fun handleDuplicatePostException(
        e: DuplicatePostException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_POST, e.message ?: "Duplicate post")

    @ExceptionHandler(DuplicateCommentException::class)
    fun handleDuplicateCommentException(
        e: DuplicateCommentException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_COMMENT, e.message ?: "Duplicate comment")

    @ExceptionHandler(BookmarkFolderNotFoundException::class)
    fun handleBookmarkFolderNotFoundException(
        e: BookmarkFolderNotFoundException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.FOLDER_NOT_FOUND, e.message ?: "Folder not found")

    @ExceptionHandler(DuplicateBookmarkFolderNameException::class)
    fun handleDuplicateBookmarkFolderNameException(
        e: DuplicateBookmarkFolderNameException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_FOLDER_NAME, e.message ?: "Folder name already exists")

    // 북마크 저장 한도(BookmarkLimits) - 지금 상태로는 더 담을 수 없다는 뜻이라 DUPLICATE_*처럼 409다. 북마크를 지우면 풀린다
    @ExceptionHandler(BookmarkLimitExceededException::class)
    fun handleBookmarkLimitExceededException(
        e: BookmarkLimitExceededException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.BOOKMARK_LIMIT_EXCEEDED, e.message ?: "Bookmark limit exceeded")

    // 회원당 폴더 수의 한도(BookmarkFolderLimits). 북마크 한도와 문구가 달라 code를 나눈다
    @ExceptionHandler(BookmarkFolderLimitExceededException::class)
    fun handleBookmarkFolderLimitExceededException(
        e: BookmarkFolderLimitExceededException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.BOOKMARK_FOLDER_LIMIT_EXCEEDED, e.message ?: "Bookmark folder limit exceeded")

    // 글 하나에 달 수 있는 댓글의 한도(CommentLimits)
    @ExceptionHandler(CommentLimitExceededException::class)
    fun handleCommentLimitExceededException(
        e: CommentLimitExceededException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.COMMENT_LIMIT_EXCEEDED, e.message ?: "Comment limit exceeded")

    @ExceptionHandler(InvalidCredentialsException::class)
    fun handleInvalidCredentialsException(
        e: InvalidCredentialsException,
    ): ResponseEntity<ErrorResponse> {
        val response =
            ErrorResponse.from(
                code = ErrorCode.INVALID_CREDENTIALS,
                message = e.message ?: "Invalid credentials",
                failedAttempts = e.failedAttempts,
                maxAttempts = e.maxAttempts,
            )
        return ResponseEntity.status(ErrorCode.INVALID_CREDENTIALS.status).body(response)
    }

    // 423(Locked)이 아니라 429다 - 이 코드를 모르는 옛 화면도 429면 "시도가 너무 많다"고 안내한다
    @ExceptionHandler(PasswordLockedException::class)
    fun handlePasswordLockedException(e: PasswordLockedException, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        logDenied(ErrorCode.PASSWORD_LOCKED, request)
        val response =
            ErrorResponse.from(
                code = ErrorCode.PASSWORD_LOCKED,
                message = e.message ?: "Password locked",
                failedAttempts = e.failedAttempts,
                maxAttempts = e.maxAttempts,
            )
        return ResponseEntity.status(ErrorCode.PASSWORD_LOCKED.status).body(response)
    }

    @ExceptionHandler(WeakPasswordException::class)
    fun handleWeakPasswordException(e: WeakPasswordException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.WEAK_PASSWORD, e.message ?: "Weak password")

    // 공개 엔드포인트가 로그인이 필요한 요청을 비로그인으로 받았을 때. 보안 진입점(CustomAuthenticationEntryPoint)의
    // "토큰 없음"과 같은 code·메시지로 낸다 - FE는 NOT_LOGGED_IN 하나로 두 경우를 같이 처리한다.
    @ExceptionHandler(LoginRequiredException::class)
    fun handleLoginRequiredException(e: LoginRequiredException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.NOT_LOGGED_IN, e.message ?: "Authentication required")

    @ExceptionHandler(org.springframework.web.bind.MissingRequestCookieException::class)
    fun handleMissingRequestCookieException(
        _e: org.springframework.web.bind.MissingRequestCookieException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.MISSING_REFRESH_TOKEN, "Refresh token is missing")

    @ExceptionHandler(InvalidTokenException::class)
    fun handleInvalidTokenException(e: InvalidTokenException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_REFRESH_TOKEN, e.message ?: "Invalid token")

    // refresh에 실린 토큰의 회원이 쿠키 주인과 다름 - FE는 그 탭만 로그아웃한다(FE client.ts handleTokenExpired).
    // INVALID_REFRESH_TOKEN으로 내면 FE가 일반 갱신 실패로 보고 공유 세션 플래그까지 지운다.
    @ExceptionHandler(SessionMismatchException::class)
    fun handleSessionMismatchException(e: SessionMismatchException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.SESSION_MISMATCH, e.message ?: "Session mismatch")

    @ExceptionHandler(EmailNotVerifiedException::class)
    fun handleEmailNotVerifiedException(e: EmailNotVerifiedException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.EMAIL_NOT_VERIFIED, e.message ?: "Email verification required")

    @ExceptionHandler(InvalidActionTokenException::class)
    fun handleInvalidActionTokenException(e: InvalidActionTokenException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_ACTION_TOKEN, e.message ?: "Invalid or expired token")

    @ExceptionHandler(InvalidPasskeyException::class)
    fun handleInvalidPasskeyException(e: InvalidPasskeyException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_PASSKEY, e.message ?: "Invalid passkey")

    @ExceptionHandler(InvalidRecoveryCodeException::class)
    fun handleInvalidRecoveryCodeException(e: InvalidRecoveryCodeException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_RECOVERY_CODE, e.message ?: "Invalid recovery code")

    @ExceptionHandler(AdminNetworkNotAllowedException::class)
    fun handleAdminNetworkNotAllowedException(e: AdminNetworkNotAllowedException, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        logDenied(ErrorCode.ADMIN_NETWORK_NOT_ALLOWED, request)
        val response =
            ErrorResponse.from(
                code = ErrorCode.ADMIN_NETWORK_NOT_ALLOWED,
                message = e.message ?: "This network is not allowed",
                clientNetwork = e.clientNetwork,
            )
        return ResponseEntity.status(ErrorCode.ADMIN_NETWORK_NOT_ALLOWED.status).body(response)
    }

    @ExceptionHandler(RateLimitExceededException::class)
    fun handleRateLimitExceededException(e: RateLimitExceededException, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        logDenied(e.code, request)
        val response = ErrorResponse.from(e.code, e.message ?: "Too many requests")
        val builder = ResponseEntity.status(e.code.status)
        e.retryAfterSeconds?.let { builder.header(HttpHeaders.RETRY_AFTER, it.toString()) }
        return builder.body(response)
    }

    // 메서드 파라미터(@RequestParam 등)에 직접 붙인 @Size 같은 제약 위반 - @Valid @RequestBody의
    // MethodArgumentNotValidException과 달리 클래스 레벨 @Validated가 있는 컨트롤러에서
    // jakarta.validation.ConstraintViolationException으로 던져진다. 핸들러가 없으면
    // handleException(500)으로 떨어진다.
    @ExceptionHandler(jakarta.validation.ConstraintViolationException::class)
    fun handleConstraintViolationException(
        e: jakarta.validation.ConstraintViolationException,
    ): ResponseEntity<ErrorResponse> {
        val message = e.constraintViolations.joinToString("; ") { "${it.propertyPath}: ${it.message}" }
        logger.warn("Constraint violation: {}", message)
        return toResponse(ErrorCode.INVALID_INPUT, message.ifBlank { "Invalid input" })
    }

    // 앱 코드는 IllegalArgumentException을 던지지 않는다(AppWideArchitectureRulesTest가 막는다) - 여기 오는 건
    // 라이브러리가 잘못된 인자로 던진 것뿐이라 입력 오류로 본다. 예전에는 404
    // NOT_FOUND로 매핑해 빈 댓글 같은 입력 오류까지 "없음"으로 나갔다(docs/plans/2026-10-25-be-architecture-audit.md PR3).
    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgumentException(e: IllegalArgumentException): ResponseEntity<ErrorResponse> {
        logger.warn("Illegal argument: {}", e.message)
        return toResponse(ErrorCode.INVALID_INPUT, e.message ?: "Invalid input")
    }

    @ExceptionHandler(InvalidUrlException::class)
    fun handleInvalidUrlException(e: InvalidUrlException): ResponseEntity<ErrorResponse> {
        logger.warn("Invalid url ({}): {}", e.code, e.message)
        return toResponse(e.code, e.message ?: "Invalid URL")
    }

    @ExceptionHandler(InvalidFeedException::class)
    fun handleInvalidFeedException(e: InvalidFeedException): ResponseEntity<ErrorResponse> {
        logger.warn("Invalid feed ({}): {}", e.code, e.message)
        return toResponse(e.code, e.message ?: "Invalid feed")
    }

    @ExceptionHandler(FeedSourceNotFoundException::class)
    fun handleFeedSourceNotFoundException(e: FeedSourceNotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.FEED_SOURCE_NOT_FOUND, e.message ?: "Feed source not found")

    @ExceptionHandler(DuplicateFeedSourceException::class)
    fun handleDuplicateFeedSourceException(e: DuplicateFeedSourceException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.DUPLICATE_FEED_SOURCE, e.message ?: "Feed source already exists")

    @ExceptionHandler(InvalidInputException::class)
    fun handleInvalidInputException(e: InvalidInputException): ResponseEntity<ErrorResponse> {
        logger.warn("Invalid input: {}", e.message)
        return toResponse(ErrorCode.INVALID_INPUT, e.message ?: "Invalid input")
    }

    // @Valid 검증 실패 - 이 핸들러가 없으면 handleException(500)으로 떨어진다
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException::class)
    fun handleMethodArgumentNotValidException(
        e: org.springframework.web.bind.MethodArgumentNotValidException,
    ): ResponseEntity<ErrorResponse> {
        val message = e.bindingResult.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
        logger.warn("Validation failed: {}", message)
        return toResponse(ErrorCode.INVALID_INPUT, message.ifBlank { "Invalid input" })
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException::class)
    fun handleMethodArgumentTypeMismatchException(
        e: org.springframework.web.method.annotation.MethodArgumentTypeMismatchException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_PATH_VARIABLE, "Invalid value for parameter '${e.name}': ${e.value}")

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException::class)
    fun handleHttpMessageNotReadableException(
        e: org.springframework.http.converter.HttpMessageNotReadableException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.INVALID_REQUEST_BODY, "Invalid request body")

    // DB UNIQUE 등 무결성 제약 위반 — Service 의 사전 체크와 DB 제약 사이 race condition 까지 흡수
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException::class)
    fun handleDataIntegrityViolationException(
        e: org.springframework.dao.DataIntegrityViolationException,
    ): ResponseEntity<ErrorResponse> {
        logger.warn("Data integrity violation: {}", e.mostSpecificCause.message)
        return toResponse(ErrorCode.DUPLICATE_RESOURCE, "이미 존재하는 항목입니다.")
    }

    // 동시 요청끼리 부딪힌 경우 — 낙관적 락(엔티티로 지우려던 행을 다른 요청이 먼저 지움) · 비관적 락 ·
    // 데드락 실패가 모두 ConcurrencyFailureException 하위다. 서버 결함이 아니라 재시도하면 풀리는
    // 충돌이라 500 대신 409로 돌려준다. 좋아요·북마크와 batchDeleteBookmarks는 일괄 DELETE로 바꿔 더는 여기
    // 오지 않고, 엔티티 단위 삭제(delete(entity))가 남은 PostDeleteFlow·CommentDeleteFlow·
    // BookmarkFolderService.deleteBookmarkFolder의 안전망이다(docs/plans/2026-10-13-like-concurrency.md).
    @ExceptionHandler(org.springframework.dao.ConcurrencyFailureException::class)
    fun handleConcurrencyFailureException(
        e: org.springframework.dao.ConcurrencyFailureException,
    ): ResponseEntity<ErrorResponse> {
        logger.warn("Concurrency failure: {}", e.mostSpecificCause.message)
        return toResponse(ErrorCode.CONCURRENT_UPDATE, "다른 요청과 동시에 처리되어 실패했습니다. 다시 시도해 주세요.")
    }

    // 정적 리소스가 클래스패스에 없을 때(예: 운영에 번들되지 않는 Swagger UI 경로) - 이 핸들러가
    // 없으면 permitAll이라 401은 피해가고 handleException(500)으로 떨어져 "서버 에러"처럼 보인다.
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException::class)
    fun handleNoResourceFoundException(
        e: org.springframework.web.servlet.resource.NoResourceFoundException,
    ): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.NOT_FOUND, "Resource not found: ${e.resourcePath}")

    // Accept 헤더를 해석할 수 없거나(형식이 깨짐) JSON을 받지 않겠다는 요청 - 이 핸들러가 없으면
    // handleException(500)으로 떨어진다. 본문은 싣지 않는다: JSON을 쓰려면 같은 Accept로 다시 협상해야 해
    // 또 실패한다. 헤더 값도 로그에 남기지 않는다 - 클라이언트가 헤더 줄 앞에 공백을 붙여 보내면 다음 헤더
    // (X-Access-Token 등)가 Accept에 이어 붙어 함께 찍힌다(2026-10-20 운영 재현에서 실제로 일어남).
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotAcceptableException::class)
    fun handleHttpMediaTypeNotAcceptableException(): ResponseEntity<Void> {
        logger.warn("Not acceptable: unparseable or non-JSON Accept header")
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build()
    }

    // Spring MVC가 요청을 컨트롤러에 넘기기 전(매핑·바인딩)에 던지는 표준 예외 - 405(지원하지 않는 메서드)·415(Content-Type)·
    // 400(필수 파라미터 누락) 등. 이 핸들러가 없으면 아래 Exception 안전망이 먼저 잡아 500으로 바꾼다 - 상태를 정해 주는
    // DefaultHandlerExceptionResolver는 @ExceptionHandler 리졸버 뒤 순서라 돌지 않는다(spring-webmvc 7.1.1
    // WebMvcConfigurationSupport.addDefaultHandlerExceptionResolvers). 이 예외들은
    // org.springframework.web.ErrorResponse로 상태와 헤더(405의 Allow - RFC 9110 §10.2.1이 필수로 요구한다)를 들고
    // 있어 그대로 쓴다. 전용 핸들러가 있는 예외(쿠키 누락·없는 경로·406)는 더
    // 구체적인 타입이라 그쪽이 이긴다. 뒤의 두 타입은 ServletException이 아니지만 ErrorResponse를 구현한다. 빠진 예외가
    // 없는지는 SpringMvcExceptionCoverageTest가 감시한다.
    @ExceptionHandler(
        jakarta.servlet.ServletException::class,
        org.springframework.web.ErrorResponseException::class,
        org.springframework.web.context.request.async.AsyncRequestTimeoutException::class,
        org.springframework.web.multipart.MaxUploadSizeExceededException::class,
    )
    fun handleSpringMvcException(e: Exception): ResponseEntity<ErrorResponse> {
        if (e !is org.springframework.web.ErrorResponse) {
            return handleException(e)
        }

        val status = HttpStatus.resolve(e.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR

        if (status.is5xxServerError) {
            logger.error("Spring MVC error", e)
        } else {
            logger.warn("Rejected request ({}): {}", status.value(), e.message)
        }

        val response =
            ErrorResponse(
                status = status.value(),
                code = if (status == HttpStatus.BAD_REQUEST) ErrorCode.INVALID_INPUT.name else status.name,
                message = e.message ?: status.reasonPhrase,
            )
        return ResponseEntity.status(status).headers(e.headers).body(response)
    }

    // Tomcat 11은 깨진 쿼리(이름 없는 쌍 `?=x`, 잘못된 퍼센트 인코딩 `%ZZ`)와 파라미터 한도 초과를 getParameter에서 이 예외로
    // 알린다(Tomcat 11 이동 안내 "Servlet 6.1 API"). 예외가 Tomcat까지 가면 담긴 상태(기본 400, 한도 초과 413)로 답하는데
    // (tomcat-embed-core 11.0.30 StandardWrapperValve.java:203-209), 아래 Exception 안전망이 먼저 잡으면 500이 되므로 같은 상태로
    // 답한다. 로컬 Tomcat에서만 생긴다 - Lambda는 쿼리를 serverless-java-container가 따로 읽어 이 예외가 나지 않는다.
    @ExceptionHandler(org.apache.tomcat.util.http.InvalidParameterException::class)
    fun handleInvalidParameterException(e: org.apache.tomcat.util.http.InvalidParameterException): ResponseEntity<ErrorResponse> {
        val status = HttpStatus.resolve(e.errorCode) ?: HttpStatus.BAD_REQUEST

        logger.warn("Rejected request parameters ({}): {}", status.value(), e.message)

        val response =
            ErrorResponse(
                status = status.value(),
                code = if (status == HttpStatus.BAD_REQUEST) ErrorCode.INVALID_INPUT.name else status.name,
                message = e.message ?: status.reasonPhrase,
            )
        return ResponseEntity.status(status).body(response)
    }

    // springdoc은 Exception 처리기에 적은 응답을 모든 API에 붙인다(springdoc 3.3.1 GenericResponseService의 isGlobalException).
    // 그래서 이 한 곳에 적은 오류 응답이 스펙의 모든 API에 실린다
    @ApiResponse(
        responseCode = "default",
        description = "오류 응답",
        content = [Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = Schema(implementation = ErrorResponse::class))],
    )
    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unhandled exception", e)
        return toResponse(ErrorCode.INTERNAL_SERVER_ERROR, "Internal Server Error")
    }

    private fun toResponse(code: ErrorCode, message: String): ResponseEntity<ErrorResponse> = ResponseEntity.status(code.status).body(ErrorResponse.from(code, message))

    // 누가 어디서 무엇을 하려다 막혔는지 남긴다. 평소에도 늘 생기는 401과 이메일 미인증은 남기지 않는다. 주소의 `?` 뒤에는 검색어가
    // 들 수 있어 뺀다. remoteUser는 SessionAuthenticationFilter가 실은 회원 id이고 로그인하지 않았으면 null이다 - getUserId()는 global/common에
    // 있어 여기서 쓰면 패키지가 순환한다(CursorCodec이 이 패키지의 예외를 던진다). 찾는 법은 docs/DEPLOY.md "운영 로그 읽기"
    private fun logDenied(code: ErrorCode, request: HttpServletRequest) {
        logger.warn(
            "[Denied] {} - {} {}, memberId: {}, ip: {}",
            code,
            request.method,
            request.requestURI,
            request.remoteUser,
            ClientIPResolver.resolve(request),
        )
    }
}
