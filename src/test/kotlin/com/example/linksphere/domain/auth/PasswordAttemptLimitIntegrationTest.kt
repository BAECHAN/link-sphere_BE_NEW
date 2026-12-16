package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountDeletionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailService
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

// 비밀번호 시도 제한을 실제 Postgres로 본다(docs/plans/2026-12-16-password-attempt-limits.md). 실패한 요청은 롤백되는데 횟수는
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

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var mailService: MailService

    private val memberId = UUID.randomUUID()
    private val email = "$memberId@example.com"

    @BeforeEach
    fun seed() {
        waitOutWindowEnd()
        insertMember(role = "USER")
        `when`(memberSessionService.createSession(memberId)).thenReturn(IssuedSession("access", "refresh", 604800L))
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM members WHERE id = ?", memberId)
        jdbc.update("DELETE FROM auth_rate_limits")
    }

    @Test
    fun `로그인은 5번 틀리면 맞는 비밀번호도 막고 남은 시간을 알린다`() {
        repeat(5) { assertWrong { login(WRONG) } }

        val blocked = assertThrows(RateLimitExceededException::class.java) { login(RIGHT) }

        assertTrue(blocked.retryAfterSeconds!! in 1..Duration.ofMinutes(15).seconds)
    }

    @Test
    fun `로그인에 성공하면 앞서 틀린 횟수를 지운다`() {
        repeat(4) { assertWrong { login(WRONG) } }
        login(RIGHT)

        repeat(4) { assertWrong { login(WRONG) } }

        assertNotNull(login(RIGHT))
    }

    @Test
    fun `비밀번호를 재설정하면 막힌 로그인이 바로 풀린다`() {
        repeat(5) { assertWrong { login(WRONG) } }

        passwordResetService.confirmReset(issueResetToken(), NEW)

        assertNotNull(login(NEW))
    }

    @Test
    fun `비밀번호를 재설정하면 막힌 현재 비밀번호 확인도 풀린다`() {
        repeat(5) { assertWrong { changePassword(WRONG) } }

        passwordResetService.confirmReset(issueResetToken(), NEW)

        assertNotNull(changePassword(NEW))
    }

    @Test
    fun `없는 이메일도 5번 틀리면 똑같이 막는다`() {
        repeat(5) { assertWrong { authService.login(LoginRequest("nobody@example.com", WRONG), null) } }

        assertThrows(RateLimitExceededException::class.java) { authService.login(LoginRequest("nobody@example.com", WRONG), null) }
    }

    // 비밀번호를 공개한 계정이라 누가 틀려도 다른 방문자를 막지 않는다(MemberRole.sharedCredentials)
    @Test
    fun `데모 계정은 여러 번 틀려도 잠기지 않는다`() {
        jdbc.update("UPDATE members SET role = 'DEMO' WHERE id = ?", memberId)
        repeat(8) { assertWrong { login(WRONG) } }

        assertNotNull(login(RIGHT))
    }

    @Test
    fun `비밀번호 변경과 탈퇴는 틀린 횟수를 합쳐 5번까지 허용한다`() {
        repeat(3) { assertWrong { changePassword(WRONG) } }
        repeat(2) { assertWrong { accountDeletionService.requestDeletion(memberId, WRONG) } }

        assertThrows(RateLimitExceededException::class.java) { changePassword(RIGHT) }
        assertThrows(RateLimitExceededException::class.java) { accountDeletionService.requestDeletion(memberId, RIGHT) }
        assertEquals(null, jdbc.queryForObject("SELECT deletion_requested_at FROM members WHERE id = ?", Timestamp::class.java, memberId))
    }

    @Test
    fun `현재 비밀번호를 맞히면 앞서 틀린 횟수를 지운다`() {
        repeat(4) { assertWrong { changePassword(WRONG) } }
        changePassword(RIGHT, newPassword = NEW)

        repeat(4) { assertWrong { changePassword(WRONG) } }

        assertNotNull(changePassword(NEW))
    }

    // 켜 둔 기기에서 누가 현재 비밀번호를 찍어 봐도 주인이 다른 기기에서 로그인할 수 있어야 한다
    @Test
    fun `현재 비밀번호 확인이 막혀도 로그인은 막히지 않는다`() {
        repeat(5) { assertWrong { changePassword(WRONG) } }

        assertNotNull(login(RIGHT))
    }

    @Test
    fun `하루에 100번 틀린 계정은 15분이 지나도 그날은 막는다`() {
        insertDayHits("login-fail-day:${SecureToken.hash(email)}", 100)
        insertDayHits("password-confirm-day:$memberId", 100)

        val blocked = assertThrows(RateLimitExceededException::class.java) { login(RIGHT) }

        assertTrue(blocked.retryAfterSeconds!! <= Duration.ofDays(1).seconds)
        assertThrows(RateLimitExceededException::class.java) { changePassword(RIGHT) }
    }

    // 15분 창을 먼저 보면 여섯 번째부터 "15분 안에 풀린다"고 잘못 알린다
    @Test
    fun `하루 상한에 닿은 뒤에는 계속 눌러도 남은 시간을 자정까지로 알린다`() {
        insertDayHits("login-fail-day:${SecureToken.hash(email)}", 100)

        val waits = (1..7).map { assertThrows(RateLimitExceededException::class.java) { login(RIGHT) }.retryAfterSeconds!! }

        assertTrue(waits.max() - waits.min() < 60) { waits.toString() }
    }

    // UTC 자정에는 15분 창과 하루 창의 시작이 같아, 같은 이름을 쓰면 한 행을 두 번 올린다
    @Test
    fun `15분 기록과 하루 기록은 서로 다른 행에 센다`() {
        assertWrong { login(WRONG) }

        val hits = jdbc.queryForList("SELECT bucket_key, hit_count FROM auth_rate_limits").associate { it["bucket_key"] to it["hit_count"] }

        assertEquals(mapOf<Any?, Any?>("login-fail:${SecureToken.hash(email)}" to 1, "login-fail-day:${SecureToken.hash(email)}" to 1), hits)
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

            assertEquals(2, errors.count { it is InvalidCredentialsException }) { errors.toString() }
            assertEquals(2, errors.count { it is RateLimitExceededException })
        } finally {
            executor.shutdownNow()
        }
    }

    private fun login(password: String) = authService.login(LoginRequest(email, password), null)

    private fun changePassword(current: String, newPassword: String = NEW) = authService.changePassword(memberId, ChangePasswordRequest(current, newPassword))

    private fun assertWrong(attempt: () -> Unit) {
        assertThrows(InvalidCredentialsException::class.java) { attempt() }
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

    private fun insertDayHits(bucketKey: String, hits: Int) {
        val today = Instant.now().truncatedTo(ChronoUnit.DAYS)
        jdbc.update("INSERT INTO auth_rate_limits (bucket_key, window_start, hit_count) VALUES (?, ?, ?)", bucketKey, Timestamp.from(today), hits)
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

    // 15분 창이 시계에 맞춰 바뀌어, 바뀌는 순간에 걸치면 횟수가 0부터 다시 세어진다. 얼마 안 남았으면 다음 창에서 시작한다
    private fun waitOutWindowEnd() {
        val window = Duration.ofMinutes(15).seconds
        val remaining = window - Instant.now().epochSecond % window

        if (remaining < 10) {
            Thread.sleep((remaining + 1) * 1000)
        }
    }

    companion object {
        private const val RIGHT = "password1!"
        private const val WRONG = "wrong-password1!"
        private const val NEW = "newPassword1!"
    }
}
