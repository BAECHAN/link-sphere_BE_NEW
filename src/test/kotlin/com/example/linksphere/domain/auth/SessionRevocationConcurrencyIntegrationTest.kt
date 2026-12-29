package com.example.linksphere.domain.auth

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.member.AccountDeletionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.InvalidTokenException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

// 비밀번호를 새로 정하거나 로그아웃·탈퇴하는 요청이 로그인·갱신과 겹쳐도 끊긴 세션이 되살아나지 않는지 실제 Postgres로 본다
// (docs/plans/2026-12-17-session-revocation-race.md). 겹치는 순간은 둘로 잡는다 - 비밀번호를 대조한 직후(whileVerifying)와 쓰기를
// 마치고 커밋하기 전(beforeCommit). 그때 다른 스레드에서 겹치는 요청을 보내고, 끝나거나 잠금을 기다리기 시작하면 원래 요청을 이어
// 간다(CommentDeleteConcurrencyIntegrationTest와 같은 방식). 커밋이 실제로 겹쳐야 하므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(
    AdminAuthService::class,
    AdminAccessLogService::class,
    AdminNetworkValidator::class,
    AdminPasskeyService::class,
    PasskeyValidator::class,
    AuthService::class,
    PasswordResetService::class,
    AccountDeletionService::class,
    MemberService::class,
    MemberSessionService::class,
    SessionMemberEventListener::class,
    RateLimitService::class,
    PasswordAttemptLimiter::class,
    SessionRevocationConcurrencyIntegrationTest.PasswordEncoderConfig::class,
)
@TestPropertySource(properties = ["app.admin.network-restriction=false"])
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Timeout(30)
class SessionRevocationConcurrencyIntegrationTest {

    /** 비밀번호를 한 번 대조한 직후에 [afterMatch]를 부른다. */
    class HookedPasswordEncoder : PasswordEncoder {
        private val delegate = BCryptPasswordEncoder(4)

        @Volatile var afterMatch: (() -> Unit)? = null

        override fun encode(rawPassword: CharSequence?): String? = delegate.encode(rawPassword)

        override fun matches(rawPassword: CharSequence?, encodedPassword: String?): Boolean {
            val matches = delegate.matches(rawPassword, encodedPassword)
            // 겹치는 요청도 이 대역을 부른다 - 한 번만 겹치게 한다
            val hook = afterMatch
            afterMatch = null
            hook?.invoke()

            return matches
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class PasswordEncoderConfig {
        @Bean
        fun passwordEncoder(): HookedPasswordEncoder = HookedPasswordEncoder()
    }

    @Autowired private lateinit var authService: AuthService

    @Autowired private lateinit var adminAuthService: AdminAuthService

    @Autowired private lateinit var passwordResetService: PasswordResetService

    @Autowired private lateinit var accountDeletionService: AccountDeletionService

    @Autowired private lateinit var memberSessionService: MemberSessionService

    @Autowired private lateinit var passwordEncoder: HookedPasswordEncoder

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var mailClient: MailClient

    private val memberId = UUID.randomUUID()
    private val email = "$memberId@example.com"

    @BeforeEach
    fun seed() {
        jdbc.update(
            "INSERT INTO members (id, email, nickname, password, email_verified) VALUES (?, ?, ?, ?, true)",
            memberId,
            email,
            memberId.toString(),
            passwordEncoder.encode(OLD),
        )
    }

    @AfterEach
    fun cleanUp() {
        passwordEncoder.afterMatch = null
        jdbc.update("DELETE FROM password_attempts")
        jdbc.update("DELETE FROM member_action_tokens")
        jdbc.update("DELETE FROM admin_access_logs")
        jdbc.update("DELETE FROM members WHERE id = ?", memberId)
    }

    @Test
    fun `옛 비밀번호로 로그인하는 사이 재설정이 끝나면 그 로그인을 거절한다`() {
        val token = issueResetToken()

        assertThrows<InvalidCredentialsException> {
            whileVerifying({ passwordResetService.confirmReset(token, NEW) }) { login(OLD) }
        }

        assertEquals(0, liveSessions())
    }

    @Test
    fun `옛 비밀번호로 비밀번호를 바꾸는 사이 재설정이 끝나면 재설정한 비밀번호가 남는다`() {
        val token = issueResetToken()

        assertThrows<InvalidCredentialsException> {
            whileVerifying({ passwordResetService.confirmReset(token, NEW) }) {
                authService.changePassword(memberId, ChangePasswordRequest(OLD, "Tiger!lake58"))
            }
        }

        assertTrue(passwordEncoder.matches(NEW, storedPassword()))
        assertEquals(0, liveSessions())
    }

    @Test
    fun `옛 비밀번호로 탈퇴를 신청하는 사이 재설정이 끝나면 그 신청을 거절한다`() {
        val token = issueResetToken()

        assertThrows<InvalidCredentialsException> {
            whileVerifying({ passwordResetService.confirmReset(token, NEW) }) { accountDeletionService.requestDeletion(memberId, OLD) }
        }

        assertNull(deletionRequestedAt())
    }

    @Test
    fun `다른 기기가 갱신하는 사이 모두 끊으면 갱신한 세션도 끊긴다`() {
        val cookie = createSession()

        beforeCommit({ memberSessionService.revokeAllForMember(memberId) }) { memberSessionService.rotate(cookie) }

        assertEquals(0, liveSessions())
    }

    @Test
    fun `갱신하는 사이 이 기기에서 로그아웃하면 갱신한 세션도 끊긴다`() {
        val cookie = createSession()

        beforeCommit({ authService.logout(cookie, null) }) { memberSessionService.rotate(cookie) }

        assertEquals(0, liveSessions())
    }

    @Test
    fun `모두 끊는 사이 다른 기기가 갱신하면 갱신을 거절한다`() {
        val cookie = createSession()

        val failure = assertThrows<ExecutionException> {
            beforeCommit({ memberSessionService.rotate(cookie) }) { memberSessionService.revokeAllForMember(memberId) }
        }

        assertInstanceOf(InvalidTokenException::class.java, failure.cause)
        assertEquals(0, liveSessions())
    }

    @Test
    fun `로그인하는 사이 탈퇴를 신청하면 그 로그인도 끊긴다`() {
        beforeCommit({ accountDeletionService.requestDeletion(memberId, OLD) }) { login(OLD) }

        assertNotNull(deletionRequestedAt())
        assertEquals(0, liveSessions())
    }

    @Test
    fun `탈퇴를 신청하는 사이 로그인하면 신청이 취소되고 로그인이 남는다`() {
        beforeCommit({ login(OLD) }) { accountDeletionService.requestDeletion(memberId, OLD) }

        assertNull(deletionRequestedAt())
        assertEquals(1, liveSessions())
    }

    @Test
    fun `유예가 끝난 회원이 로그인하는 사이 영구 삭제가 끝나면 틀린 비밀번호로 거절한다`() {
        requestDeletionDaysAgo(15)

        val failure = assertThrows<InvalidCredentialsException> {
            whileVerifying({ accountDeletionService.purge(memberId, Instant.now().minus(AccountDeletionService.GRACE_PERIOD)) }) { login(OLD) }
        }

        assertEquals(1, failure.failedAttempts)
        assertEquals(0, liveSessions())
    }

    @Test
    fun `탭 둘이 같은 쿠키로 함께 갱신하면 둘 다 성공한다`() {
        val cookie = createSession()

        beforeCommit({ memberSessionService.rotate(cookie) }) { memberSessionService.rotate(cookie) }

        assertEquals(2, liveSessions())
    }

    // 관리자 사이트의 로그인은 탈퇴 신청을 취소하지 않는다 - 통과시키면 탈퇴를 신청한 회원의 관리자 로그인이 남는다
    @Test
    fun `관리자 사이트에 로그인하는 사이 탈퇴 신청이 끝나면 그 로그인을 거절하고 신청은 남는다`() {
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE id = ?", memberId)

        assertThrows<InvalidCredentialsException> {
            whileVerifying({ accountDeletionService.requestDeletion(memberId, OLD) }) { adminAuthService.login(LoginRequest(email, OLD), null) }
        }

        assertEquals(0, liveSessions())
        assertNotNull(deletionRequestedAt())
    }

    @Test
    fun `관리자 사이트에 로그인하는 사이 재설정이 끝나면 그 로그인을 거절하고 실패를 기록한다`() {
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE id = ?", memberId)
        val token = issueResetToken()

        assertThrows<InvalidCredentialsException> {
            whileVerifying({ passwordResetService.confirmReset(token, NEW) }) { adminAuthService.login(LoginRequest(email, OLD), null) }
        }

        assertEquals(0, liveSessions())
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM admin_access_logs WHERE event = 'LOGIN_FAILED' AND member_id = ?", Int::class.java, memberId))
    }

    /** [request]가 비밀번호를 대조한 직후에 [overlapping]을 끝까지 돌린다. */
    private fun whileVerifying(overlapping: () -> Unit, request: () -> Unit) {
        var overlap: CompletableFuture<Void>? = null
        passwordEncoder.afterMatch = {
            overlap = CompletableFuture.runAsync(overlapping).also { awaitFinishedOrBlocked(it) }
        }

        try {
            request()
        } finally {
            requireNotNull(overlap) { "비밀번호를 대조하지 않아 요청이 겹치지 않았다" }.get(10, TimeUnit.SECONDS)
        }
    }

    /** [request]가 쓰기를 마치고 커밋하기 전에 [overlapping]을 시작한다. */
    private fun beforeCommit(overlapping: () -> Unit, request: () -> Unit) {
        val overlap = TransactionTemplate(transactionManager).execute {
            request()
            CompletableFuture.runAsync(overlapping).also { awaitFinishedOrBlocked(it) }
        }

        requireNotNull(overlap).get(10, TimeUnit.SECONDS)
    }

    private fun awaitFinishedOrBlocked(task: CompletableFuture<Void>) {
        while (!task.isDone && waitingLocks() == 0) {
            Thread.sleep(20)
        }
    }

    private fun waitingLocks(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java))

    private fun login(password: String) = authService.login(LoginRequest(email, password), null)

    private fun createSession(): String = memberSessionService.createSession(memberId).refreshToken

    private fun liveSessions(): Int = requireNotNull(
        jdbc.queryForObject("SELECT count(*) FROM member_sessions WHERE member_id = ? AND revoked_at IS NULL", Int::class.java, memberId),
    )

    private fun storedPassword(): String = requireNotNull(jdbc.queryForObject("SELECT password FROM members WHERE id = ?", String::class.java, memberId))

    private fun deletionRequestedAt(): Timestamp? = jdbc.queryForObject("SELECT deletion_requested_at FROM members WHERE id = ?", Timestamp::class.java, memberId)

    private fun requestDeletionDaysAgo(days: Long) {
        jdbc.update("UPDATE members SET deletion_requested_at = ? WHERE id = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(days))), memberId)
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

    private companion object {
        const val OLD = "Mango!river82"
        const val NEW = "Cherry!hill46"
    }
}
