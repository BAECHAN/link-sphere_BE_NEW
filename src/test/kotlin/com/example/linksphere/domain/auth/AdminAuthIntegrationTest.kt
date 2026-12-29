package com.example.linksphere.domain.auth

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.SignupRequest
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.InvalidTokenException
import com.example.linksphere.global.exception.PasswordLockedException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import com.example.linksphere.support.FakePasskeyDevice
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 관리자 사이트의 로그인을 실제 Postgres로 본다(docs/plans/2026-12-23-admin-login.md). 실패한 로그인은 롤백되는데 횟수와 접속 기록은
// 남아야 하므로 PasswordAttemptLimitIntegrationTest처럼 테스트 트랜잭션 밖에서 돌고 끝나면 지운다. 패스키와 접속 주소는
// AdminPasskeyIntegrationTest가 본다 - 여기서는 주소 제한을 끄고, 로그인은 가짜 기기로 패스키까지 마친다.
@PostgresIntegrationTest
@Import(
    AdminAuthService::class,
    AdminAccessLogService::class,
    AdminNetworkValidator::class,
    AdminPasskeyService::class,
    PasskeyValidator::class,
    AuthService::class,
    MemberSessionService::class,
    PasswordResetService::class,
    MemberService::class,
    RateLimitService::class,
    PasswordAttemptLimiter::class,
    AdminAuthIntegrationTest.PasswordEncoderConfig::class,
)
@TestPropertySource(properties = ["app.admin.network-restriction=false"])
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension::class)
class AdminAuthIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    class PasswordEncoderConfig {
        @Bean
        fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(4)
    }

    @Autowired private lateinit var adminAuthService: AdminAuthService

    @Autowired private lateinit var authService: AuthService

    @Autowired private lateinit var memberSessionService: MemberSessionService

    @Autowired private lateinit var passwordResetService: PasswordResetService

    @Autowired private lateinit var passwordAttemptLimiter: PasswordAttemptLimiter

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var mailClient: MailClient

    private val admin = UUID.randomUUID()
    private val user = UUID.randomUUID()
    private val device = FakePasskeyDevice()

    @BeforeEach
    fun seed() {
        insertMember(admin, "ADMIN")
        insertMember(user, "USER")
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_access_logs")
        jdbc.update("DELETE FROM member_action_tokens")
        jdbc.update("DELETE FROM members WHERE id IN (?, ?) OR email = ?", admin, user, NOT_A_MEMBER)
        jdbc.update("DELETE FROM auth_rate_limits")
        jdbc.update("DELETE FROM password_attempts")
    }

    // ── 누가 들어올 수 있나 ────────────────────────────────────────

    @Test
    fun `관리자는 관리자 사이트의 로그인을 받는다`() {
        val check = memberSessionService.checkAccessToken(login(admin).accessToken)

        assertEquals(admin to MemberRole.ADMIN, (check as AccessTokenCheck.Valid).let { it.memberId to it.role })
        assertEquals(SessionSite.ADMIN, check.site)
    }

    // 하나라도 다르면 "그 비밀번호는 맞다"나 "그 이메일은 회원이다"가 드러난다
    @Test
    fun `관리자가 아니면 비밀번호가 맞아도 틀린 관리자 비밀번호와 똑같이 실패하고 잠긴다`() {
        val demo = UUID.randomUUID().also { insertMember(it, "DEMO") }

        try {
            val wrongPassword = failSixTimes { login(admin, WRONG) }

            assertEquals(4, wrongPassword.count { it.type == InvalidCredentialsException::class })
            assertEquals(2, wrongPassword.count { it.type == PasswordLockedException::class })
            assertEquals(wrongPassword, failSixTimes { login(user) })
            assertEquals(wrongPassword, failSixTimes { login(demo) })
            assertEquals(wrongPassword, failSixTimes { adminAuthService.login(LoginRequest(NOT_A_MEMBER, RIGHT), null) })
        } finally {
            jdbc.update("DELETE FROM admin_access_logs WHERE member_id = ?", demo)
            jdbc.update("DELETE FROM members WHERE id = ?", demo)
        }

        assertEquals(0, sessionCount(user))
    }

    // 일반 사이트는 로그인하면 신청이 취소된다. 관리자 사이트는 취소를 알리지 않으므로 신청을 건드리지 않는다
    @Test
    fun `탈퇴를 신청한 관리자는 로그인할 수 없고 신청은 그대로 남는다`() {
        jdbc.update("UPDATE members SET deletion_requested_at = now() WHERE id = ?", admin)

        assertEquals(1 to 5, assertWrong { login(admin) })
        assertNotNull(jdbc.queryForObject("SELECT deletion_requested_at FROM members WHERE id = ?", Timestamp::class.java, admin))
    }

    @Test
    fun `관리자 역할을 거두면 하던 로그인도 바로 끝나고 갱신도 안 된다`() {
        val session = login(admin)
        jdbc.update("UPDATE members SET role = 'USER' WHERE id = ?", admin)

        assertEquals(AccessTokenCheck.Invalid, memberSessionService.checkAccessToken(session.accessToken))
        assertThrows(InvalidTokenException::class.java) { refresh(session.refreshToken) }
    }

    // ── 두 사이트의 로그인은 서로 쓰이지 않는다 ──────────────────────

    @Test
    fun `관리자가 일반 사이트에서 로그인하면 일반 사이트의 로그인이다`() {
        val check = memberSessionService.checkAccessToken(authService.login(LoginRequest(email(admin), RIGHT), null).accessToken)

        assertEquals(SessionSite.MEMBER, (check as AccessTokenCheck.Valid).site)
    }

    @Test
    fun `다른 사이트의 토큰으로 갱신하거나 로그아웃하려 해도 그 로그인은 그대로 남는다`() {
        val memberSession = authService.login(LoginRequest(email(admin), RIGHT), null)
        val adminSession = login(admin)

        assertThrows(InvalidTokenException::class.java) { refresh(memberSession.refreshToken) }
        assertThrows(InvalidTokenException::class.java) { authService.refresh(adminSession.refreshToken) }
        adminAuthService.logout(memberSession.refreshToken, null)
        authService.logout(adminSession.refreshToken, null)

        assertNotNull(authService.refresh(memberSession.refreshToken))
        assertNotNull(refresh(adminSession.refreshToken))
    }

    // ── 얼마나 가나 ───────────────────────────────────────────────

    @Test
    fun `access는 5분, refresh는 35분을 간다`() {
        val session = login(admin)

        assertEquals(35 * 60L, session.refreshExpiresInSeconds)
        assertNear(Duration.ofMinutes(5), expiresAt(session, "access_expires_at"))
        assertNear(Duration.ofMinutes(35), expiresAt(session, "refresh_expires_at"))
    }

    @Test
    fun `갱신하면 다시 35분을 가고 35분 동안 갱신하지 않으면 끝난다`() {
        val session = login(admin)
        jdbc.update("UPDATE member_sessions SET refresh_expires_at = ? WHERE member_id = ?", after(Duration.ofMinutes(10)), admin)

        val refreshed = adminAuthService.refresh(session.refreshToken, session.accessToken, null)

        assertNear(Duration.ofMinutes(35), expiresAt(refreshed, "refresh_expires_at"))
        assertEquals(SessionSite.ADMIN, (memberSessionService.checkAccessToken(refreshed.accessToken) as AccessTokenCheck.Valid).site)

        jdbc.update("UPDATE member_sessions SET refresh_expires_at = ? WHERE revoked_at IS NULL AND member_id = ?", after(Duration.ofSeconds(-1)), admin)

        assertThrows(InvalidTokenException::class.java) { refresh(refreshed.refreshToken) }
    }

    @Test
    fun `계속 써도 로그인한 때부터 8시간을 넘지 않는다`() {
        val session = login(admin)
        jdbc.update("UPDATE member_sessions SET created_at = ? WHERE member_id = ?", after(Duration.ofMinutes(-(8 * 60 - 3))), admin)

        // 두 번 갱신해도 가장 처음 로그인한 때부터 센다
        val once = refresh(session.refreshToken)
        val twice = refresh(once.refreshToken)

        assertNear(Duration.ofMinutes(3), expiresAt(twice, "refresh_expires_at"))
        assertNear(Duration.ofMinutes(3), expiresAt(twice, "access_expires_at"))
        assertTrue(twice.refreshExpiresInSeconds in 170..180)
    }

    // ── 틀린 횟수 ─────────────────────────────────────────────────

    @Test
    fun `관리자 사이트에서 잠겨도 일반 사이트에는 로그인할 수 있고 반대도 같다`() {
        lockAdminSite(admin)

        assertNotNull(authService.login(LoginRequest(email(admin), RIGHT), null))
        assertThrows(PasswordLockedException::class.java) { login(admin) }

        lockMemberSite(user)
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE id = ?", user)

        assertNotNull(login(user))
    }

    @Test
    fun `로그인에 성공하면 관리자 사이트에서 틀린 횟수를 지운다`() {
        repeat(4) { assertWrong { login(admin, WRONG) } }
        login(admin)

        assertEquals(1 to 5, assertWrong { login(admin, WRONG) })
    }

    @Test
    fun `비밀번호를 재설정하면 두 사이트의 잠금이 함께 풀린다`() {
        lockAdminSite(admin)
        lockMemberSite(admin)

        passwordResetService.confirmReset(issueResetToken(admin), NEW)

        assertNotNull(login(admin, NEW))
        assertNotNull(authService.login(LoginRequest(email(admin), NEW), null))
    }

    @Test
    fun `가입하면 그 이메일이 관리자 사이트에서 틀린 횟수도 지운다`() {
        repeat(4) { assertWrong { adminAuthService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) } }

        authService.signup(SignupRequest(NOT_A_MEMBER, NEW, "joined"), null)

        assertEquals(1 to 5, assertWrong { adminAuthService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) })
    }

    @Test
    fun `정리 잡은 회원의 관리자 로그인 잠금을 남기고 회원이 아닌 이메일의 것은 지운다`() {
        lockAdminSite(admin)
        lock { adminAuthService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) }
        jdbc.update("UPDATE password_attempts SET last_failed_at = ?", after(Duration.ofDays(-31)))

        assertEquals(1, passwordAttemptLimiter.purgeExpired())

        assertThrows(PasswordLockedException::class.java) { login(admin) }
    }

    @Test
    fun `한 IP의 실패는 두 사이트를 합쳐서 센다`() {
        repeat(10) { assertWrong { adminAuthService.login(LoginRequest("a$it@example.com", WRONG), IP) } }
        repeat(10) { assertWrong { authService.login(LoginRequest("b$it@example.com", WRONG), IP) } }

        assertThrows(RateLimitExceededException::class.java) { adminAuthService.login(LoginRequest(email(admin), RIGHT), IP) }
        assertThrows(RateLimitExceededException::class.java) { authService.login(LoginRequest(email(admin), RIGHT), IP) }
    }

    // ── 접속 기록 ─────────────────────────────────────────────────

    @Test
    fun `로그인과 로그아웃을 회원과 IP와 함께 남기고 같은 로그아웃은 한 번만 남긴다`() {
        login(admin)
        jdbc.update("DELETE FROM admin_access_logs")

        val session = login(admin, clientIP = IP)
        adminAuthService.logout(session.refreshToken, IP)
        adminAuthService.logout(session.refreshToken, IP)
        adminAuthService.logout(null, IP)

        assertEquals(listOf(Triple("LOGIN", admin, IP), Triple("LOGOUT", admin, IP)), accessLogs())
        assertEquals(AccessTokenCheck.Expired, memberSessionService.checkAccessToken(session.accessToken))
    }

    @Test
    fun `실패한 로그인도 남기고 회원이 없는 이메일이면 회원을 비워 둔다`() {
        assertWrong { adminAuthService.login(LoginRequest(email(admin), WRONG), IP) }
        assertWrong { adminAuthService.login(LoginRequest(email(user), RIGHT), IP) }
        assertWrong { adminAuthService.login(LoginRequest(NOT_A_MEMBER, WRONG), null) }

        assertEquals(
            listOf(Triple("LOGIN_FAILED", admin, IP), Triple("LOGIN_FAILED", user, IP), Triple("LOGIN_FAILED", null, null)),
            accessLogs(),
        )
    }

    // 패스키를 끝내지 않으면 DB의 접속 기록에는 아무것도 없다 - 비밀번호가 새어 나갔다는 신호라 앱 로그에 남긴다
    @Test
    fun `비밀번호만 맞고 패스키를 끝내지 않은 시도는 앱 로그에만 남는다`(output: CapturedOutput) {
        adminAuthService.login(LoginRequest(email(admin), RIGHT), IP)
        assertWrong { adminAuthService.login(LoginRequest(email(user), RIGHT), IP) }

        val line = output.all.lines().single { "[AdminLogin]" in it }
        assertEquals("[AdminLogin] 비밀번호 통과, 패스키 대기 - memberId: $admin, ip: $IP", line.substring(line.indexOf("[AdminLogin]")))
        assertEquals(listOf(Triple("LOGIN_FAILED", user, IP)), accessLogs())
    }

    // 접속 기록은 관리자 사이트만 남긴다
    @Test
    fun `일반 사이트의 로그인은 접속 기록에 남지 않는다`() {
        val session = authService.login(LoginRequest(email(admin), RIGHT), IP)
        authService.logout(session.refreshToken, IP)

        assertEquals(emptyList<Any>(), accessLogs())
    }

    private data class Failure(val type: Any, val message: String?, val counts: Pair<Int?, Int?>)

    private fun failSixTimes(attempt: () -> Unit): List<Failure> = (1..6).map {
        when (val e = runCatching { attempt() }.exceptionOrNull()) {
            is InvalidCredentialsException -> Failure(e::class, e.message, e.failedAttempts to e.maxAttempts)
            is PasswordLockedException -> Failure(e::class, e.message, e.failedAttempts to e.maxAttempts)
            else -> throw AssertionError("로그인이 실패해야 한다: $e")
        }
    }

    // 처음이면 패스키를 등록하고, 등록했으면 그 패스키로 확인한다
    private fun login(member: UUID, password: String = RIGHT, clientIP: String? = null): IssuedSession {
        val step = adminAuthService.login(LoginRequest(email(member), password), clientIP)
        val creationOptions = step.creationOptions

        return if (creationOptions == null) {
            adminAuthService.verifyPasskey(AdminPasskeyRequest(step.token, device.sign(step.requestOptions!!)), clientIP)
        } else {
            adminAuthService.registerPasskey(AdminPasskeyRequest(step.token, device.register(creationOptions)), clientIP).session
        }
    }

    private fun refresh(refreshToken: String) = adminAuthService.refresh(refreshToken, null, null)

    private fun lockAdminSite(member: UUID) = lock { login(member, WRONG) }

    private fun lockMemberSite(member: UUID) = lock { authService.login(LoginRequest(email(member), WRONG), null) }

    private fun lock(attempt: () -> Unit) {
        repeat(4) { assertWrong(attempt) }
        assertThrows(PasswordLockedException::class.java) { attempt() }
    }

    private fun assertWrong(attempt: () -> Unit): Pair<Int?, Int?> = assertThrows(InvalidCredentialsException::class.java) { attempt() }.let { it.failedAttempts to it.maxAttempts }

    private fun assertNear(expected: Duration, actual: Instant) {
        val left = Duration.between(Instant.now(), actual)

        assertTrue(left <= expected && left > expected.minusSeconds(10)) { "expected about $expected but was $left" }
    }

    private fun after(duration: Duration): Timestamp = Timestamp.from(Instant.now().plus(duration))

    private fun expiresAt(session: IssuedSession, column: String): Instant = jdbc.queryForObject(
        "SELECT $column FROM member_sessions WHERE refresh_token_hash = ?",
        Timestamp::class.java,
        SecureToken.hash(session.refreshToken),
    )!!.toInstant()

    private fun sessionCount(member: UUID): Int = jdbc.queryForObject("SELECT count(*) FROM member_sessions WHERE member_id = ?", Int::class.java, member)!!

    private fun accessLogs(): List<Triple<String, UUID?, String?>> = jdbc.query("SELECT event, member_id, client_ip FROM admin_access_logs ORDER BY created_at") { rs, _ ->
        Triple(rs.getString("event"), rs.getObject("member_id", UUID::class.java), rs.getString("client_ip"))
    }

    private fun email(member: UUID) = "$member@example.com"

    private fun insertMember(id: UUID, role: String) {
        jdbc.update(
            "INSERT INTO members (id, email, nickname, password, email_verified, role) VALUES (?, ?, ?, ?, true, ?)",
            id,
            email(id),
            id.toString(),
            passwordEncoder.encode(RIGHT),
            role,
        )
    }

    private fun issueResetToken(member: UUID): String {
        val raw = SecureToken.generate()
        jdbc.update(
            "INSERT INTO member_action_tokens (id, member_id, purpose, token_hash, expires_at) VALUES (?, ?, 'PASSWORD_RESET', ?, ?)",
            UUID.randomUUID(),
            member,
            SecureToken.hash(raw),
            after(Duration.ofMinutes(10)),
        )
        return raw
    }

    private companion object {
        const val RIGHT = "password1!"
        const val WRONG = "wrong-password1!"
        const val NEW = "brandNew-secret7!"
        const val NOT_A_MEMBER = "nobody@example.com"
        const val IP = "203.0.113.7"
    }
}
