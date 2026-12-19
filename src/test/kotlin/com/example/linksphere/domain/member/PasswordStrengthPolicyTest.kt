package com.example.linksphere.domain.member

import com.example.linksphere.global.exception.WeakPasswordException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// FE src/entities/auth/utils/auth.util.test.ts의 PasswordUtil.isWeak와 같은 예시다 - 기준을 바꾸면 두 표를 함께 고친다
class PasswordStrengthPolicyTest {

    @ParameterizedTest(name = "{0}({1})")
    @CsvSource(
        "같은 글자 3개, aaa97x5!",
        "같은 글자 3개(대소문자 섞음), aAa97x5!",
        "이어지는 숫자, blue1234!",
        "거꾸로 이어지는 숫자, blue9876!",
        "9 다음 0, blue7890!",
        "이어지는 알파벳, bcde97!!",
        "이어지는 키보드 줄, Qwer97!!",
        "거꾸로 이어지는 키보드 줄, fdsa97!!",
        "덩어리 반복, 135135a!",
        "글자가 섞인 덩어리 반복, x7!x7!ab",
        "흔한 단어 뒤에 숫자·특수문자, password1!",
        "흔한 단어 앞뒤에 숫자·특수문자, 77!Admin!9",
        "비슷한 글자로 바꾼 흔한 단어, P@ssw0rd!",
        "첫 글자를 비슷한 글자로 바꾼 흔한 단어, @dmin97!",
        "한글을 영문 자판으로 친 흔한 단어, tkfkdgo97!",
        "서비스 이름, LinkSphere7!",
    )
    fun `추측하기 쉬운 비밀번호를 가려낸다`(reason: String, password: String) {
        assertTrue(PasswordStrengthPolicy.isWeak(password, EMAIL), reason)
    }

    @ParameterizedTest(name = "{0}({1})")
    @CsvSource(
        "같은 글자 2개, aabb97x!",
        "이어지는 숫자 3개, blue123!",
        "2글자 반복, x7x7ab!9",
        "흔한 단어에 다른 글자를 더함, newPassword1!",
        "단어 둘, TestPass1!",
        "단어 셋, maple7!River",
    )
    fun `그 밖의 비밀번호는 막지 않는다`(reason: String, password: String) {
        assertFalse(PasswordStrengthPolicy.isWeak(password, EMAIL), reason)
    }

    @ParameterizedTest(name = "{0}: {1} + {2}")
    @CsvSource(
        "이메일 앞부분이 들어 있다, Hong97!!, hong@example.com, true",
        "이메일에 대문자가 섞였다, hong97!!, Hong@Example.com, true",
        "이메일 앞부분이 4글자보다 짧다, kim97x!!, kim@example.com, false",
        "이메일 앞부분이 들어 있지 않다, maple7!River, hong@example.com, false",
    )
    fun `이메일 앞부분이 든 비밀번호를 가려낸다`(reason: String, password: String, email: String, expected: Boolean) {
        assertEquals(expected, PasswordStrengthPolicy.isWeak(password, email), reason)
    }

    @Test
    fun `쉬운 비밀번호면 던지고 아니면 지나간다`() {
        assertThrows(WeakPasswordException::class.java) { PasswordStrengthPolicy.validate("password1!", EMAIL) }
        assertDoesNotThrow { PasswordStrengthPolicy.validate("maple7!River", EMAIL) }
    }

    companion object {
        private const val EMAIL = "hong@example.com"
    }
}
