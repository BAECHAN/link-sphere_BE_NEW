package com.example.linksphere.domain.member

import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.PasswordLockedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertInstanceOf
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

// 실제로 잠기고 풀리는지는 PasswordAttemptLimitIntegrationTest가 본다. 여기서는 정한 숫자와 이름을 고정한다.
class PasswordAttemptLimiterTest {

    private val repository = mock(PasswordAttemptRepository::class.java)
    private val limiter = PasswordAttemptLimiter(repository)
    private val loginKey = "login-fail:${SecureToken.hash("test@example.com")}"
    private val memberId = UUID.randomUUID()

    @Test
    fun `로그인은 정규화한 이메일로 세고 몇 번째인지 돌려준다`() {
        `when`(repository.incrementAndGet(loginKey)).thenReturn(5)

        assertEquals(5, limiter.consumeLogin(" Test@Example.com "))
    }

    @Test
    fun `여섯 번째부터는 대조하기 전에 잠김으로 막는다`() {
        `when`(repository.incrementAndGet(loginKey)).thenReturn(6)
        `when`(repository.incrementAndGet("password-confirm:$memberId")).thenReturn(6)

        assertThrows(PasswordLockedException::class.java) { limiter.consumeLogin("test@example.com") }
        assertThrows(PasswordLockedException::class.java) { limiter.consumeConfirmation(memberId) }
    }

    @Test
    fun `틀리면 네 번째까지는 횟수를 싣고 다섯 번째는 잠김으로 답한다`() {
        val fourth = assertInstanceOf<InvalidCredentialsException>(PasswordAttemptLimiter.wrongPassword(4, "wrong"))

        assertEquals("wrong", fourth.message)
        assertEquals(4 to 5, fourth.failedAttempts to fourth.maxAttempts)
        assertInstanceOf<PasswordLockedException>(PasswordAttemptLimiter.wrongPassword(5, "wrong"))
    }

    @Test
    fun `회원이 지워지면 로그인과 현재 비밀번호 확인 기록을 함께 지운다`() {
        limiter.clearMember(memberId, "TEST@example.com")

        verify(repository).deleteByAttemptKeyIn(listOf(loginKey, "admin-$loginKey", "password-confirm:$memberId"))
    }
}
