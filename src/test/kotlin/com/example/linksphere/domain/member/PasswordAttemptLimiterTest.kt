package com.example.linksphere.domain.member

import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import java.time.Duration
import java.util.UUID

// 실제로 막히고 풀리는지는 PasswordAttemptLimitIntegrationTest가 본다. 여기서는 정한 숫자와 이름을 고정한다.
class PasswordAttemptLimiterTest {

    private val rateLimitService = mock(RateLimitService::class.java)
    private val limiter = PasswordAttemptLimiter(rateLimitService)
    private val emailHash = SecureToken.hash("test@example.com")
    private val memberId = UUID.randomUUID()

    @Test
    fun `로그인은 정규화한 이메일로 15분 5번과 하루 100번을 센다`() {
        limiter.consumeLogin(" Test@Example.com ")

        verify(rateLimitService).checkNotExceeded("login-fail-day:$emailHash", 100, Duration.ofDays(1))
        verify(rateLimitService).consume("login-fail:$emailHash", 5, Duration.ofMinutes(15))
        verify(rateLimitService).consume("login-fail-day:$emailHash", 100, Duration.ofDays(1))
        verifyNoMoreInteractions(rateLimitService)
    }

    @Test
    fun `현재 비밀번호 확인은 로그인과 다른 이름으로 같은 횟수를 센다`() {
        limiter.consumeConfirmation(memberId)

        verify(rateLimitService).checkNotExceeded("password-confirm-day:$memberId", 100, Duration.ofDays(1))
        verify(rateLimitService).consume("password-confirm:$memberId", 5, Duration.ofMinutes(15))
        verify(rateLimitService).consume("password-confirm-day:$memberId", 100, Duration.ofDays(1))
        verifyNoMoreInteractions(rateLimitService)
    }

    @Test
    fun `지울 때는 두 창의 기록을 함께 지운다`() {
        limiter.clearLogin("TEST@example.com")
        limiter.clearConfirmation(memberId)

        verify(rateLimitService).clear(listOf("login-fail:$emailHash", "login-fail-day:$emailHash"))
        verify(rateLimitService).clear(listOf("password-confirm:$memberId", "password-confirm-day:$memberId"))
    }
}
