package com.example.linksphere.domain.auth

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.AdminNetworkNotAllowedException
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.InvalidPasskeyException
import com.example.linksphere.global.exception.InvalidRecoveryCodeException
import com.example.linksphere.global.exception.InvalidTokenException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import com.example.linksphere.support.FakePasskeyDevice
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mockingDetails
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
import java.util.UUID

// 관리자 로그인의 패스키·복구 코드·접속 주소를 실제 Postgres로 본다(docs/plans/2026-12-28-admin-passkey-login.md). 기기는 가짜지만 서명과
// 검증은 진짜다. 실패한 단계는 롤백되는데 기록과 횟수는 남아야 하므로 AdminAuthIntegrationTest처럼 테스트 트랜잭션 밖에서 돈다.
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
    AdminPasskeyIntegrationTest.PasswordEncoderConfig::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AdminPasskeyIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    class PasswordEncoderConfig {
        @Bean
        fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(4)
    }

    @Autowired private lateinit var adminAuthService: AdminAuthService

    @Autowired private lateinit var authService: AuthService

    @Autowired private lateinit var memberSessionService: MemberSessionService

    @Autowired private lateinit var passwordResetService: PasswordResetService

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var mailClient: MailClient

    private val admin = UUID.randomUUID()
    private val otherAdmin = UUID.randomUUID()
    private val user = UUID.randomUUID()
    private var device = FakePasskeyDevice()

    @BeforeEach
    fun seed() {
        insertMember(admin, "ADMIN")
        insertMember(otherAdmin, "ADMIN")
        insertMember(user, "USER")
        allow("$IP/32")
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_allowed_networks")
        jdbc.update("DELETE FROM admin_access_logs")
        jdbc.update("DELETE FROM members WHERE id IN (?, ?, ?)", admin, otherAdmin, user)
        jdbc.update("DELETE FROM auth_rate_limits")
        jdbc.update("DELETE FROM password_attempts")
    }

    // ── 비밀번호만으로는 들어올 수 없다 ─────────────────────────────

    @Test
    fun `비밀번호만 맞으면 다음 단계만 주고 로그인도 기록도 메일도 없다`() {
        val step = login()

        assertEquals(AdminLoginStep.REGISTER, step.step)
        assertEquals(step.token, step.creationOptions?.challenge)
        assertEquals(0, sessions())
        assertEquals(emptyList<String>(), accessLogs())
        assertEquals(emptyList<String>(), mailSubjects())
        assertEquals(AccessTokenCheck.Invalid, memberSessionService.checkAccessToken(step.token))
    }

    @Test
    fun `처음에는 패스키를 등록하고 다음부터는 그 패스키로 로그인한다`() {
        val registration = register()

        assertTrue(memberSessionService.checkAccessToken(registration.session.accessToken) is AccessTokenCheck.Valid)
        assertEquals(43, registration.recoveryCode.length)

        val step = login()

        assertEquals(AdminLoginStep.VERIFY, step.step)
        assertNull(step.creationOptions)

        val check = memberSessionService.checkAccessToken(verify(step).accessToken) as AccessTokenCheck.Valid

        assertEquals(admin to SessionSite.ADMIN, check.memberId to check.site)
        assertEquals(listOf("PASSKEY_REGISTERED", "LOGIN", "LOGIN"), accessLogs())
        assertEquals(List(2) { "관리자 사이트에 로그인했어요" }, mailSubjects())
    }

    @Test
    fun `로그인 메일에는 시각과 접속 주소와 비밀번호를 새로 정하는 링크가 있다`() {
        register()

        val (to, _, body) = mails().single()

        assertEquals(email(admin), to)
        assertTrue(Regex("""시각: \d{4}-\d{2}-\d{2} \d{2}:\d{2} \(한국 시간\)""").containsMatchIn(body), body)
        assertTrue("인터넷 주소: $IP" in body && "https://linksphere.click/auth/forgot-password" in body, body)
    }

    @Test
    fun `일회용 값은 한 번만 쓰고 5분이 지나면 쓸 수 없다`() {
        val registration = login()
        val credential = device.register(registration.creationOptions!!)
        adminAuthService.registerPasskey(AdminPasskeyRequest(registration.token, credential), IP)
        assertThrows<InvalidActionTokenException> { adminAuthService.registerPasskey(AdminPasskeyRequest(registration.token, credential), IP) }

        val step = login()
        val signed = AdminPasskeyRequest(step.token, device.sign(step.requestOptions!!))
        adminAuthService.verifyPasskey(signed, IP)
        assertThrows<InvalidActionTokenException> { adminAuthService.verifyPasskey(signed, IP) }

        val late = login()
        assertEquals(300, jdbc.queryForObject("SELECT round(extract(epoch FROM expires_at - created_at)) FROM member_action_tokens WHERE token_hash = ?", Int::class.java, SecureToken.hash(late.token)))
        jdbc.update("UPDATE member_action_tokens SET expires_at = now() - interval '1 second' WHERE token_hash = ?", SecureToken.hash(late.token))
        assertThrows<InvalidActionTokenException> { verify(late) }
    }

    // 등록 단계로 넘어갈 수 있으면 비밀번호만으로 새 패스키를 붙일 수 있다
    @Test
    fun `한 단계의 일회용 값은 다른 단계에 쓸 수 없다`() {
        val registration = login()
        val credential = device.register(registration.creationOptions!!)
        assertThrows<InvalidActionTokenException> { adminAuthService.verifyPasskey(AdminPasskeyRequest(registration.token, credential), IP) }
        assertThrows<InvalidActionTokenException> { adminAuthService.recover(AdminRecoveryRequest(registration.token, "code"), IP) }
        register()

        val step = login()
        val forged = step.requestOptions!!.let { registration.creationOptions.copy(challenge = it.challenge) }
        assertThrows<InvalidActionTokenException> { adminAuthService.registerPasskey(AdminPasskeyRequest(step.token, device.register(forged)), IP) }

        assertEquals(1, passkeys(admin))
    }

    @Test
    fun `비밀번호 재설정과 이메일 인증 링크의 값은 로그인에 쓸 수 없다`() {
        listOf("PASSWORD_RESET", "EMAIL_VERIFY").forEach { purpose ->
            val token = issueToken(admin, purpose)

            assertThrows<InvalidActionTokenException> { adminAuthService.registerPasskey(AdminPasskeyRequest(token, "{}"), IP) }
            assertThrows<InvalidActionTokenException> { adminAuthService.verifyPasskey(AdminPasskeyRequest(token, "{}"), IP) }
        }
        // 반대로 로그인 단계의 값으로 비밀번호를 바꿀 수도 없다
        assertThrows<InvalidActionTokenException> { passwordResetService.confirmReset(login().token, NEW) }
    }

    @Test
    fun `먼저 받아 둔 등록 값으로 이미 등록한 패스키를 바꿀 수 없다`() {
        val early = login()
        register()

        assertThrows<InvalidActionTokenException> { adminAuthService.registerPasskey(AdminPasskeyRequest(early.token, device.register(early.creationOptions!!)), IP) }
    }

    // ── 틀린 패스키 ────────────────────────────────────────────────

    @Test
    fun `다른 회원의 패스키로는 들어올 수 없고 실패를 남긴다`() {
        register(admin)
        register(otherAdmin)
        val step = login(admin)
        val others = login(otherAdmin).requestOptions!!.copy(challenge = step.token)

        assertThrows<InvalidPasskeyException> { adminAuthService.verifyPasskey(AdminPasskeyRequest(step.token, device.sign(others)), IP) }

        assertEquals("LOGIN_FAILED", accessLogs().last())
        // 취소하거나 틀렸으면 같은 화면에서 다시 할 수 있다
        assertNotNull(verify(step))
    }

    @Test
    fun `틀린 등록 응답은 아무것도 저장하지 않는다`() {
        val step = login()

        assertThrows<InvalidPasskeyException> {
            adminAuthService.registerPasskey(AdminPasskeyRequest(step.token, device.register(step.creationOptions!!, "https://evil.example")), IP)
        }

        assertEquals(0, passkeys(admin))
        assertEquals(0, sessions())
        assertEquals(listOf("LOGIN_FAILED"), accessLogs())
    }

    @Test
    fun `쓴 횟수를 저장해 같은 횟수의 응답을 거절한다`() {
        register()
        val registered = signCount()
        verify(login())
        assertTrue(signCount() > registered)
        jdbc.update("UPDATE admin_passkeys SET sign_count = 1000 WHERE member_id = ?", admin)

        assertThrows<InvalidPasskeyException> { verify(login()) }
    }

    // ── 하는 사이에 바뀐 회원 ───────────────────────────────────────

    @Test
    fun `비밀번호를 맞힌 뒤 역할을 거두거나 탈퇴를 신청하면 로그인할 수 없다`() {
        register()
        val before = sessions()

        listOf("role = 'USER'", "deletion_requested_at = now()").forEach { change ->
            val step = login()
            jdbc.update("UPDATE members SET $change WHERE id = ?", admin)
            assertThrows<InvalidActionTokenException> { verify(step) }
            jdbc.update("UPDATE members SET role = 'ADMIN', deletion_requested_at = NULL WHERE id = ?", admin)
        }

        assertEquals(before, sessions())
    }

    // 끊지 않으면 옛 비밀번호를 아는 사람이 재설정 뒤에 자기 패스키를 등록할 수 있다
    @Test
    fun `비밀번호를 새로 정하면 옛 비밀번호로 시작한 로그인을 마칠 수 없다`() {
        val step = login()
        passwordResetService.confirmReset(issueToken(admin, "PASSWORD_RESET"), NEW)

        assertThrows<InvalidActionTokenException> { register(step) }
        assertEquals(0, passkeys(admin))
    }

    // ASVS 6.4.3 - 비밀번호 재설정이 둘째 확인을 건너뛰게 하면 안 된다
    @Test
    fun `비밀번호를 재설정해도 패스키는 그대로 필요하다`() {
        register()
        passwordResetService.confirmReset(issueToken(admin, "PASSWORD_RESET"), NEW)

        assertEquals(AdminLoginStep.VERIFY, login(admin, NEW).step)
    }

    // ── 복구 코드 ─────────────────────────────────────────────────

    @Test
    fun `복구 코드를 쓰면 예전 패스키가 지워지고 새로 등록하며 새 코드를 받는다`() {
        val old = register()
        val oldOptions = login().requestOptions!!

        val step = recover(login(), " ${old.recoveryCode} ")

        assertEquals(AdminLoginStep.REGISTER, step.step)
        assertEquals(0, passkeys(admin))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM admin_recovery_codes WHERE member_id = ?", Int::class.java, admin))
        assertEquals("관리자 복구 코드를 사용했어요", mailSubjects().last())

        val lostDevice = device
        device = FakePasskeyDevice()
        val renewed = register(step)

        assertNotEquals(old.recoveryCode, renewed.recoveryCode)
        assertEquals(listOf("PASSKEY_REGISTERED", "LOGIN", "RECOVERY_CODE_USED", "PASSKEY_REGISTERED", "LOGIN"), accessLogs())

        val next = login()
        assertThrows<InvalidPasskeyException> {
            adminAuthService.verifyPasskey(AdminPasskeyRequest(next.token, lostDevice.sign(oldOptions.copy(challenge = next.token))), IP)
        }
        assertNotNull(verify(next))
        assertThrows<InvalidRecoveryCodeException> { recover(login(), old.recoveryCode) }
    }

    // 잃어버린 기기에 열려 있던 로그인이 남으면 복구한 뒤에도 최대 8시간 동안 그 기기로 쓸 수 있다
    @Test
    fun `복구 코드를 쓰면 열려 있던 관리자 로그인이 끊기고 일반 사이트의 로그인은 남는다`() {
        val lost = register()
        val member = authService.login(LoginRequest(email(admin), RIGHT), IP)

        recover(login(), lost.recoveryCode)

        assertEquals(AccessTokenCheck.Expired, memberSessionService.checkAccessToken(lost.session.accessToken))
        assertThrows<InvalidTokenException> { adminAuthService.refresh(lost.session.refreshToken, null, IP) }
        assertTrue(memberSessionService.checkAccessToken(member.accessToken) is AccessTokenCheck.Valid)
    }

    @Test
    fun `복구 코드를 쓴 뒤 등록하지 않고 나가면 다음 로그인에서 등록한다`() {
        recover(login().let { register(it) }.let { login() }, lastRecoveryCode)

        assertEquals(AdminLoginStep.REGISTER, login().step)
    }

    @Test
    fun `틀린 복구 코드는 실패로 남고 1시간에 10번까지만 받는다`() {
        val code = register().recoveryCode
        val step = login()

        repeat(10) { assertThrows<InvalidRecoveryCodeException> { recover(step, "wrong") } }
        assertThrows<RateLimitExceededException> { recover(step, code) }

        assertEquals(10, accessLogs().count { it == "LOGIN_FAILED" })
        assertEquals(1, passkeys(admin))
    }

    // ── 접속 주소 ─────────────────────────────────────────────────

    @Test
    fun `허용하지 않은 주소는 로그인의 모든 단계와 갱신에서 막고 틀린 횟수를 세지 않는다`() {
        val first = register()
        val step = login()
        val elsewhere = "198.51.100.9"

        val attempts =
            listOf<() -> Unit>(
                { adminAuthService.login(LoginRequest(email(admin), WRONG), elsewhere) },
                { adminAuthService.verifyPasskey(AdminPasskeyRequest(step.token, device.sign(step.requestOptions!!)), elsewhere) },
                { adminAuthService.registerPasskey(AdminPasskeyRequest(step.token, "{}"), elsewhere) },
                { adminAuthService.recover(AdminRecoveryRequest(step.token, first.recoveryCode), elsewhere) },
                { adminAuthService.refresh(first.session.refreshToken, null, elsewhere) },
            )

        attempts.forEach { assertEquals("$elsewhere/32", assertThrows<AdminNetworkNotAllowedException> { it() }.clientNetwork) }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM password_attempts", Int::class.java))
        // 막힌 갱신은 로그인을 끊지 않는다 - 허용한 주소로 돌아오면 이어 쓴다
        assertNotNull(adminAuthService.refresh(first.session.refreshToken, null, IP))
        assertNotNull(verify(step))
    }

    @Test
    fun `IPv6은 앞 64비트가 같으면 받고 다르면 넣을 주소를 알려 준다`() {
        allow("2001:db8:1:2::/64")

        assertNotNull(login(clientIP = "2001:db8:1:2:aaaa:bbbb:cccc:dddd"))
        val e = assertThrows<AdminNetworkNotAllowedException> { login(clientIP = "2001:db8:1:3:aaaa:bbbb:cccc:dddd") }

        assertEquals("2001:db8:1:3::/64", e.clientNetwork)
    }

    @Test
    fun `목록이 비었거나 주소를 모르면 막는다`() {
        assertNull(assertThrows<AdminNetworkNotAllowedException> { login(clientIP = null) }.clientNetwork)
        jdbc.update("DELETE FROM admin_allowed_networks")

        assertThrows<AdminNetworkNotAllowedException> { login() }
    }

    @Test
    fun `일반 사이트의 로그인은 주소를 보지 않고 관리자가 아니면 지금처럼 비밀번호가 틀린 것으로 답한다`() {
        assertNotNull(authService.login(LoginRequest(email(admin), RIGHT), "198.51.100.9"))

        assertThrows<InvalidCredentialsException> { login(user) }
    }

    private lateinit var lastRecoveryCode: String

    private fun login(member: UUID = admin, password: String = RIGHT, clientIP: String? = IP) = adminAuthService.login(LoginRequest(email(member), password), clientIP)

    private fun register(member: UUID = admin) = register(login(member))

    private fun register(step: AdminLoginStepResponse): AdminPasskeyRegistration = adminAuthService
        .registerPasskey(AdminPasskeyRequest(step.token, device.register(step.creationOptions!!)), IP)
        .also { lastRecoveryCode = it.recoveryCode }

    private fun verify(step: AdminLoginStepResponse) = adminAuthService.verifyPasskey(AdminPasskeyRequest(step.token, device.sign(step.requestOptions!!)), IP)

    private fun recover(step: AdminLoginStepResponse, code: String) = adminAuthService.recover(AdminRecoveryRequest(step.token, code), IP)

    private fun allow(network: String) {
        jdbc.update("INSERT INTO admin_allowed_networks (network, note) VALUES (CAST(? AS cidr), '테스트')", network)
    }

    private fun signCount(): Long = jdbc.queryForObject("SELECT sign_count FROM admin_passkeys WHERE member_id = ?", Long::class.java, admin)!!

    private fun sessions(): Int = jdbc.queryForObject("SELECT count(*) FROM member_sessions WHERE member_id = ?", Int::class.java, admin)!!

    private fun passkeys(member: UUID): Int = jdbc.queryForObject("SELECT count(*) FROM admin_passkeys WHERE member_id = ?", Int::class.java, member)!!

    private fun accessLogs(): List<String> = jdbc.queryForList("SELECT event FROM admin_access_logs ORDER BY created_at", String::class.java).filterNotNull()

    private fun mails(): List<Triple<String, String, String>> = mockingDetails(mailClient).invocations
        .filter { it.method.name == "send" }
        .map { Triple(it.getArgument(0), it.getArgument(1), it.getArgument(2)) }

    private fun mailSubjects(): List<String> = mails().map { it.second }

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

    private fun issueToken(member: UUID, purpose: String): String {
        val raw = SecureToken.generate()
        jdbc.update(
            "INSERT INTO member_action_tokens (id, member_id, purpose, token_hash, expires_at) VALUES (?, ?, ?, ?, now() + interval '10 minutes')",
            UUID.randomUUID(),
            member,
            purpose,
            SecureToken.hash(raw),
        )
        return raw
    }

    private companion object {
        const val RIGHT = "password1!"
        const val WRONG = "wrong-password1!"
        const val NEW = "brandNew-secret7!"
        const val IP = "203.0.113.7"
    }
}
