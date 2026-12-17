package com.example.linksphere.global.exception

/** 비밀번호를 이어서 틀려 잠겼다. 기다려도 풀리지 않아 RateLimitExceededException과 달리 Retry-After가 없다. */
class PasswordLockedException(val failedAttempts: Int, val maxAttempts: Int) : RuntimeException("Password attempts exceeded, reset the password to unlock")
