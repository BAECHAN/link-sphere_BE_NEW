package com.example.linksphere.global.exception

import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.HttpStatus

/**
 * 오류 응답의 `code`와 HTTP 상태를 모은 목록. 화면은 이 이름으로 안내를 고르므로 이름을 바꾸면 FE와 관리자 사이트가 깨진다.
 * 새로 더하면 docs/BE-ARCHITECTURE.md §4 "code 표"에도 적는다(ErrorCodeDocTest가 둘을 대조한다). Spring이 상태를 정하는
 * 예외(405·415 등)는 상태 이름이 그대로 code가 되어 여기에 없다(GlobalExceptionHandler.handleSpringMvcException).
 * FE와 관리자 사이트가 자기가 쓰는 code를 컴파일할 때 검사하도록 스펙에 이 이름(components.schemas.ErrorCode)으로 싣는다.
 */
@Schema(enumAsRef = true)
enum class ErrorCode(val status: HttpStatus) {
    // 400
    INVALID_INPUT(HttpStatus.BAD_REQUEST),
    INVALID_PATH_VARIABLE(HttpStatus.BAD_REQUEST),
    INVALID_REQUEST_BODY(HttpStatus.BAD_REQUEST),
    WEAK_PASSWORD(HttpStatus.BAD_REQUEST),

    /** 빈 값·문법 오류·http(s)가 아닌 스킴·host 없음 */
    INVALID_URL(HttpStatus.BAD_REQUEST),

    /** DNS로 host를 찾을 수 없음 - 대개 도메인 오타 */
    URL_UNRESOLVABLE(HttpStatus.BAD_REQUEST),

    /** 사설·루프백·링크로컬 등 내부망 주소(SSRF 방지) */
    URL_NOT_ALLOWED(HttpStatus.BAD_REQUEST),

    /** 접속하지 못했거나 오류로 답함 */
    FEED_UNREACHABLE(HttpStatus.BAD_REQUEST),

    /** 열리지만 피드가 아니고, 페이지에 적힌 피드도 없음. 유튜브면 채널 주소가 아니거나 없는 채널 */
    FEED_NOT_DETECTED(HttpStatus.BAD_REQUEST),

    /** 피드에 글이 없거나, 채널의 최근 영상 가운데 3분을 넘는 것이 없음 */
    FEED_EMPTY(HttpStatus.BAD_REQUEST),
    INVALID_IMAGE(HttpStatus.BAD_REQUEST),
    IMAGE_TOO_LARGE(HttpStatus.BAD_REQUEST),
    IMAGE_TOO_COMPLEX(HttpStatus.BAD_REQUEST),
    IMAGE_TOO_MANY_FRAMES(HttpStatus.BAD_REQUEST),

    // 401
    NOT_LOGGED_IN(HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED),
    MISSING_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    INVALID_ACTION_TOKEN(HttpStatus.UNAUTHORIZED),
    INVALID_PASSKEY(HttpStatus.UNAUTHORIZED),
    INVALID_RECOVERY_CODE(HttpStatus.UNAUTHORIZED),

    // 403
    FORBIDDEN(HttpStatus.FORBIDDEN),
    ACCESS_DENIED(HttpStatus.FORBIDDEN),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN),
    ADMIN_NETWORK_NOT_ALLOWED(HttpStatus.FORBIDDEN),

    // 404
    NOT_FOUND(HttpStatus.NOT_FOUND),
    POST_NOT_FOUND(HttpStatus.NOT_FOUND),
    POST_HIDDEN(HttpStatus.NOT_FOUND),
    POST_HIDDEN_FOR_RIGHTS(HttpStatus.NOT_FOUND),
    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND),
    FOLDER_NOT_FOUND(HttpStatus.NOT_FOUND),
    FEED_SOURCE_NOT_FOUND(HttpStatus.NOT_FOUND),
    UPLOADED_IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND),

    // 409
    COMMENT_DELETED(HttpStatus.CONFLICT),
    CONTENT_NOT_HIDDEN(HttpStatus.CONFLICT),
    APPEAL_NOT_PENDING(HttpStatus.CONFLICT),
    DUPLICATE_MEMBER(HttpStatus.CONFLICT),
    DUPLICATE_NICKNAME(HttpStatus.CONFLICT),
    DUPLICATE_POST(HttpStatus.CONFLICT),
    DUPLICATE_COMMENT(HttpStatus.CONFLICT),
    DUPLICATE_FOLDER_NAME(HttpStatus.CONFLICT),
    DUPLICATE_FEED_SOURCE(HttpStatus.CONFLICT),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT),
    BOOKMARK_LIMIT_EXCEEDED(HttpStatus.CONFLICT),
    BOOKMARK_FOLDER_LIMIT_EXCEEDED(HttpStatus.CONFLICT),
    COMMENT_LIMIT_EXCEEDED(HttpStatus.CONFLICT),
    SESSION_MISMATCH(HttpStatus.CONFLICT),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT),

    // 429
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS),
    UPLOAD_LIMIT_PER_MINUTE(HttpStatus.TOO_MANY_REQUESTS),
    UPLOAD_LIMIT_PER_HOUR(HttpStatus.TOO_MANY_REQUESTS),
    PASSWORD_LOCKED(HttpStatus.TOO_MANY_REQUESTS),

    // 500
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
}
