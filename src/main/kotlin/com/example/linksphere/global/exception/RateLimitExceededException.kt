package com.example.linksphere.global.exception

/** retryAfterSeconds는 응답의 Retry-After 헤더(RFC 9110 §10.2.3, 초 단위)로 나간다. [code]는 화면이 어느 한도인지 구분해 안내할 때만 바꾼다. */
class RateLimitExceededException(message: String, val retryAfterSeconds: Long? = null, val code: ErrorCode = ErrorCode.RATE_LIMIT_EXCEEDED) : RuntimeException(message)
