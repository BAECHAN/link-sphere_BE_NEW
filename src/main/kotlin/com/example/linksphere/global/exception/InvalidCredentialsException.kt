package com.example.linksphere.global.exception

/** 횟수를 세는 곳(PasswordAttemptLimiter)에서만 [failedAttempts]번째 실패와 잠그는 횟수 [maxAttempts]를 싣는다. */
class InvalidCredentialsException(message: String, val failedAttempts: Int? = null, val maxAttempts: Int? = null) : RuntimeException(message)
