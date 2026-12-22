package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountDeletionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.PasswordStrengthPolicy
import com.example.linksphere.domain.member.SignupRequest
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.PasswordLockedException
import com.example.linksphere.global.exception.WeakPasswordException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

// 비밀번호 시도 제한을 실제 Postgres로 본다(docs/plans/2026-12-17-password-lockout-domestic.md). 실패한 요청은 롤백되는데 횟수는
// 남아야 하고(REQUIRES_NEW) 동시 요청은 행 잠금으로 줄을 서야 해서 mock으로는 볼 수 없다. 커밋이 필요하므로 테스트 트랜잭션
// 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(
    AuthService::class,
    PasswordResetService::class,
    AccountDeletionService::class,
    MemberService::class,
    RateLimitService::class,
    PasswordAttemptLimiter::class,
    PasswordAttemptLimitIntegrationTest.PasswordEncoderConfig::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PasswordAttemptLimitIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    class PasswordEncoderConfig {
        @Bean
        fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(4)
    }

    @Autowired private lateinit var authService: AuthService

    @Autowired private lateinit var passwordResetService: PasswordResetService

    @Autowired private lateinit var accountDeletionService: AccountDeletionService

    @Autowired private lateinit var passwordAttemptLimiter: PasswordAttemptLimiter

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var mailClient: MailClient

    private val memberId = UUID.randomUUID()
    private val email = "$memberId@example.com"

    @BeforeEach
    fun seed() {
        insertMember(role = "USER")
        `when`(memberSessionService.createSession(memberId)).thenReturn(IssuedSession("access", "refresh", 604800L))
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM member_action_tokens")
        jdbc.update("DELETE FROM members WHERE email IN (?, ?)", email, NOT_A_MEMBER)
        jdbc.update("DELETE FROM auth_rate_limits")
        jdbc.update("DELETE FROM password_attempts")
    }

    @Test
    fun `로그인은 네 번째까지 몇 번째 실패인지 알리고 다섯 번째에 잠근다`() {
        val counts = (1..4).map { assertWrong { login(WRONG) } }

        assertEquals((1..4).map { it to 5 }, counts)
        assertLocked { login(WRONG) }
    }

    @Test
    fun `잠긴 뒤에는 맞는 비밀번호로도 로그인할 수 없다`() {
        lockLogin()

        assertLocked { login(RIGHT) }
    }

    // 안전성 확보조치 기준 안내서 - 다시 들어오게 할 때는 정당한 사람인지 확인한다. 시간이 지났다고 풀지 않는다
    @Test
    fun `시간이 지나도 잠금이 저절로 풀리지 않는다`() {
        lockLogin()
        lockConfirmation()
        jdbc.update("UPDATE password_attempts SET last_failed_at = now() - interval '400 days'")

        assertLocked { login(RIGHT) }
        assertLocked { changePassword(RIGHT) }
    }

    @Test
    fun `로그인에 성공하면 앞서 틀린 횟수를 지운다`() {
        repeat(4) { assertWrong { login(WRONG) } }
        login(RIGHT)

        assertEquals(1 to 5, assertWrong { login(WRONG) })
    }

    @Test
    fun `비밀번호를 재설정하면 잠긴 로그인이 바로 풀린다`() {
        lockLogin()

        passwordResetService.confirmReset(issueResetToken(), NEW)

        assertNotNull(login(NEW))
    }

    @Test
    fun `비밀번호를 재설정하면 잠긴 현재 비밀번호 확인도 풀린다`() {
        lockConfirmation()

        passwordResetService.confirmReset(issueResetToken(), NEW)

        assertNotNull(changePassword(NEW))
    }

    // 거절하면 트랜잭션이 취소돼 링크도 쓰지 않은 것이 된다 - 실제 DB여야 보인다(§7-1-2)
    @Test
    fun `쉬운 비밀번호로 재설정하면 거절하고 같은 링크로 다시 할 수 있다`() {
        val token = issueResetToken()

        assertThrows(WeakPasswordException::class.java) { passwordResetService.confirmReset(token, "qwer1234!") }
        assertNotNull(login(RIGHT))

        passwordResetService.confirmReset(token, NEW)

        assertNotNull(login(NEW))
    }

    // 쉬운 비밀번호는 새로 정할 때만 막는다 - 규칙이 생기기 전에 정한 회원이 로그인하지 못하면 안 된다
    @Test
    fun `이미 쓰고 있는 쉬운 비밀번호로는 그대로 로그인된다`() {
        assertThrows(WeakPasswordException::class.java) { PasswordStrengthPolicy.validate(RIGHT, email) }

        assertNotNull(login(RIGHT))
    }

    // 없는 이메일만 다르게 답하면 가입 여부가 드러난다
    @Test
    fun `없는 이메일도 똑같이 세고 똑같이 잠근다`() {
        val attempt: () -> Unit = { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) }

        assertEquals((1..4).map { it to 5 }, (1..4).map { assertWrong { attempt() } })
        assertLocked { attempt() }
        assertLocked { attempt() }
    }

    // 가입한 줄 알고 여러 번 틀린 뒤 가입하는 사람이 있다. 지우지 않으면 가입하자마자 잠겨 있다
    @Test
    fun `잠긴 이메일로 가입하면 바로 로그인할 수 있다`() {
        repeat(4) { assertWrong { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) } }
        assertLocked { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) }

        val joined = UUID.fromString(authService.signup(SignupRequest(NOT_A_MEMBER, NEW, "joined"), null).id)
        `when`(memberSessionService.createSession(joined)).thenReturn(IssuedSession("access", "refresh", 604800L))

        assertNotNull(authService.login(LoginRequest(NOT_A_MEMBER, NEW), null))
    }

    // 비밀번호를 공개한 계정이라 누가 틀려도 다른 방문자를 막지 않는다(MemberRole.sharedCredentials)
    @Test
    fun `데모 계정은 여러 번 틀려도 잠기지 않고 횟수도 알리지 않는다`() {
        jdbc.update("UPDATE members SET role = 'DEMO' WHERE id = ?", memberId)

        repeat(8) { assertEquals(null to null, assertWrong { login(WRONG) }) }

        assertNotNull(login(RIGHT))
    }

    @Test
    fun `비밀번호 변경과 탈퇴는 틀린 횟수를 합쳐 다섯 번째에 잠근다`() {
        repeat(3) { assertWrong { changePassword(WRONG) } }
        assertEquals(4 to 5, assertWrong { accountDeletionService.requestDeletion(memberId, WRONG) })

        assertLocked { accountDeletionService.requestDeletion(memberId, WRONG) }
        assertLocked { changePassword(RIGHT) }
        assertLocked { accountDeletionService.requestDeletion(memberId, RIGHT) }
        assertEquals(null, jdbc.queryForObject("SELECT deletion_requested_at FROM members WHERE id = ?", Timestamp::class.java, memberId))
    }

    @Test
    fun `현재 비밀번호를 맞히면 앞서 틀린 횟수를 지운다`() {
        repeat(4) { assertWrong { changePassword(WRONG) } }
        changePassword(RIGHT, newPassword = NEW)

        assertEquals(1 to 5, assertWrong { changePassword(WRONG) })
    }

    // 켜 둔 기기에서 누가 현재 비밀번호를 찍어 봐도 주인이 다른 기기에서 로그인할 수 있어야 한다
    @Test
    fun `현재 비밀번호 확인이 잠겨도 로그인은 잠기지 않는다`() {
        lockConfirmation()

        assertNotNull(login(RIGHT))
    }

    // 연결 풀이 5개이고(application.yml) 로그인 하나가 최대 2개를 쓰므로 4개까지만 겹친다
    @Test
    fun `한꺼번에 시도해도 5번까지만 비밀번호를 대조한다`() {
        repeat(3) { assertWrong { login(WRONG) } }
        val executor = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)

        try {
            val results =
                (1..4).map {
                    executor.submit(
                        Callable {
                            start.await()
                            runCatching { login(WRONG) }.exceptionOrNull()
                        },
                    )
                }
            start.countDown()
            val errors = results.map { it.get() }

            // 네 번째는 횟수를 알리고, 다섯 번째는 대조한 뒤 잠그고, 나머지 둘은 대조하지 않고 막는다
            assertEquals(1, errors.count { it is InvalidCredentialsException }) { errors.toString() }
            assertEquals(3, errors.count { it is PasswordLockedException })
            assertEquals(5, jdbc.queryForObject("SELECT failed_count FROM password_attempts", Int::class.java))
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `정리 잡은 30일 지난 행을 지우되 회원의 잠금은 남긴다`() {
        lockLogin()
        lockConfirmation()
        repeat(4) { assertWrong { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) } }
        assertLocked { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) }
        jdbc.update("UPDATE password_attempts SET last_failed_at = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(31))))

        assertEquals(1, passwordAttemptLimiter.purgeExpired())

        assertLocked { login(RIGHT) }
        assertLocked { changePassword(RIGHT) }
        assertEquals(1 to 5, assertWrong { authService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) })
    }

    @Test
    fun `정리 잡은 잠기지 않은 회원의 오래된 횟수를 지우고 최근 횟수는 남긴다`() {
        repeat(2) { assertWrong { login(WRONG) } }
        repeat(2) { assertWrong { changePassword(WRONG) } }
        jdbc.update(
            "UPDATE password_attempts SET last_failed_at = ? WHERE attempt_key LIKE 'login-fail:%'",
            Timestamp.from(Instant.now().minus(Duration.ofDays(31))),
        )

        assertEquals(1, passwordAttemptLimiter.purgeExpired())

        assertEquals(1 to 5, assertWrong { login(WRONG) })
        assertEquals(3 to 5, assertWrong { changePassword(WRONG) })
    }

    private fun login(password: String) = authService.login(LoginRequest(email, password), null)

    private fun changePassword(current: String, newPassword: String = NEW) = authService.changePassword(memberId, ChangePasswordRequest(current, newPassword))

    private fun lockLogin() {
        repeat(4) { assertWrong { login(WRONG) } }
        assertLocked { login(WRONG) }
    }

    private fun lockConfirmation() {
        repeat(4) { assertWrong { changePassword(WRONG) } }
        assertLocked { changePassword(WRONG) }
    }

    /** 몇 번째 실패인지와 잠그는 횟수를 돌려준다. */
    private fun assertWrong(attempt: () -> Unit): Pair<Int?, Int?> = assertThrows(InvalidCredentialsException::class.java) { attempt() }.let { it.failedAttempts to it.maxAttempts }

    private fun assertLocked(attempt: () -> Unit) {
        val locked = assertThrows(PasswordLockedException::class.java) { attempt() }

        assertEquals(5 to 5, locked.failedAttempts to locked.maxAttempts)
    }

    private fun insertMember(role: String) {
        jdbc.update(
            "INSERT INTO members (id, email, nickname, password, email_verified, role) VALUES (?, ?, ?, ?, true, ?)",
            memberId,
            email,
            memberId.toString(),
            passwordEncoder.encode(RIGHT),
            role,
        )
    }

    private fun issueResetToken(): String {
        val raw = SecureToken.generate()
        jdbc.update(
            "INSERT INTO member_action_tokens (id, member_id, purpose, token_hash, expires_at) VALUES (?, ?, 'PASSWORD_RESET', ?, ?)",
            UUID.randomUUID(),
            memberId,
            SecureToken.hash(raw),
            Timestamp.from(Instant.now().plusSeconds(600)),
        )
        return raw
    }

    companion object {
        private const val RIGHT = "password1!"
        private const val WRONG = "wrong-password1!"
        private const val NEW = "newPassword1!"
        private const val NOT_A_MEMBER = "nobody@example.com"
    }
}
