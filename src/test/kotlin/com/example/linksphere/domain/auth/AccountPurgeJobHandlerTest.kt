package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountPurgeService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.global.ratelimit.RateLimitService
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails

class AccountPurgeJobHandlerTest {

    // 하나라도 빠지면 예외 없이 개인정보가 쌓인다(docs/DATA-PROTECTION.md)
    @Test
    fun `탈퇴 계정, 끝난 한도 기록, 오래된 비밀번호 실패 기록을 모두 정리한다`() {
        val accountPurgeService = mock(AccountPurgeService::class.java)
        val rateLimitService = mock(RateLimitService::class.java)
        val passwordAttemptLimiter = mock(PasswordAttemptLimiter::class.java)

        AccountPurgeJobHandler(accountPurgeService, rateLimitService, passwordAttemptLimiter).handle(JsonNodeFactory.instance.objectNode())

        // 기준 시각이 기본 인자(Instant.now())라 값으로 확인하지 못한다. 부른 적이 있는지만 본다
        listOf(accountPurgeService, rateLimitService, passwordAttemptLimiter).forEach { target ->
            assertTrue(mockingDetails(target).invocations.any { it.method.name.startsWith("purgeExpired") }, target.toString())
        }
    }
}
