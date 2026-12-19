package com.example.linksphere.domain.member

import com.example.linksphere.global.exception.WeakPasswordException

/**
 * 남이 추측하기 쉬운 비밀번호를 막는다. 가입·비밀번호 변경·재설정처럼 새로 정할 때만 보고 로그인에서는 보지 않는다
 * (기준과 근거는 docs/TRAFFIC-MANAGEMENT.md §7-1-2).
 *
 * 대소문자는 구분하지 않는다. FE `PasswordUtil.isWeak`와 같은 규칙이고 비밀번호 예시 표도 같다(PasswordStrengthPolicyTest ↔ FE
 * auth.util.test.ts) - 한쪽을 바꾸면 함께 고친다. 단어와 글자 수 경계는 우리가 정한 값이다.
 */
object PasswordStrengthPolicy {

    private const val SEQUENCE_LENGTH = 4

    // 이메일 앞부분이 이보다 짧으면 비밀번호에 들어 있어도 막지 않는다 - 짧은 글자는 우연히 겹친다
    private const val EMAIL_ID_MIN_LENGTH = 4

    private val REPEATED_CHARACTER = Regex("""(.)\1\1""")
    private val REPEATED_CHUNK = Regex("""(.{3,})\1""")

    private val SEQUENCES =
        listOf("01234567890", "abcdefghijklmnopqrstuvwxyz", "qwertyuiop", "asdfghjkl", "zxcvbnm")
            .flatMap { listOf(it, it.reversed()) }
            .flatMap { it.windowed(SEQUENCE_LENGTH) }

    // 흔한 단어를 비슷한 글자로 바꿔 쓴 것도 같은 단어로 본다(P@ssw0rd)
    private val LOOKALIKE_LETTERS =
        mapOf('a' to "[a@4]", 'e' to "[e3]", 'i' to "[i1!]", 'l' to "[l1]", 'o' to "[o0]", 's' to "[s$5]", 't' to "[t7]")

    // 끝의 여섯은 한글을 영문 자판으로 친 것이다(안녕·사랑·사랑해·비밀번호 등)
    private val COMMON_WORDS =
        listOf(
            "password", "passwd", "pass", "pwd", "admin", "administrator", "root", "master", "manager", "user",
            "guest", "test", "tester", "login", "welcome", "hello", "secret", "security", "default", "changeme",
            "letmein", "computer", "internet", "iloveyou", "love", "lovely", "happy", "angel", "princess", "sunshine",
            "dragon", "monkey", "shadow", "superman", "batman", "football", "baseball", "soccer", "abc", "qwe",
            "asd", "zxc", "qazwsx", "linksphere", "link", "google", "naver", "kakao", "samsung", "apple",
            "korea", "seoul", "sarang", "saranghae", "dkssud", "dkssudgktpdy", "tkfkd", "tkfkdgo", "qlalfqjsgh", "qlqjs",
        )

    // 흔한 단어의 앞뒤에 숫자·특수문자만 붙은 것
    private val COMMON_WORD_ONLY =
        COMMON_WORDS
            .joinToString("|") { word -> word.map { LOOKALIKE_LETTERS[it] ?: it.toString() }.joinToString("") }
            .let { Regex("[^a-z]*(?:$it)[^a-z]*") }

    /** 쉬운 비밀번호면 [WeakPasswordException]을 던진다. 저장하기 전에, 인코딩하지 않은 값으로 부른다. */
    fun validate(rawPassword: String, email: String) {
        if (isWeak(rawPassword, email)) {
            throw WeakPasswordException()
        }
    }

    internal fun isWeak(rawPassword: String, email: String): Boolean {
        val password = rawPassword.lowercase()
        val emailId = EmailNormalizer.normalize(email).substringBefore('@')

        return REPEATED_CHARACTER.containsMatchIn(password) ||
            REPEATED_CHUNK.containsMatchIn(password) ||
            SEQUENCES.any { it in password } ||
            COMMON_WORD_ONLY.matches(password) ||
            (emailId.length >= EMAIL_ID_MIN_LENGTH && emailId in password)
    }
}
