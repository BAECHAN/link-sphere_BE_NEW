package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountResponse
import com.example.linksphere.domain.member.MemberCredentials
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.SignupRequest
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.PasswordLockedException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.exception.WeakPasswordException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.contains
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Duration
import java.time.Instant
import java.util.UUID

// bucketKey·limit·window는 전부 AuthService가 실제로 만드는 값을 그대로 리터럴로 넘겨
// 검증한다(any()/eq() 없이) - RateLimitService는 인터페이스가 아니라 클래스지만 Kotlin
// non-null 파라미터에 any()를 쓰면 같은 Mockito/Kotlin NPE가 재현됨을 실측으로 확인했다
// (RateLimitRepository.kt 주석의 문제와 동일 메커니즘). "호출 안 됨"을 확인할 때는
// verifyNoMoreInteractions로 대신한다.
@ExtendWith(OutputCaptureExtension::class)
class AuthServiceTest {

    private lateinit var memberService: MemberService
    private lateinit var memberSessionService: MemberSessionService
    private lateinit var passwordEncoder: PasswordEncoder
    private lateinit var rateLimitService: RateLimitService
    private lateinit var passwordAttemptLimiter: PasswordAttemptLimiter
    private lateinit var memberActionTokenRepository: MemberActionTokenRepository
    private lateinit var mailClient: MailClient
    private lateinit var authService: AuthService

    private val ipBucket = "login-fail:ip:203.0.113.1"
    private val idempotencyKey = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        memberService = mock(MemberService::class.java)
        memberSessionService = mock(MemberSessionService::class.java)
        passwordEncoder = mock(PasswordEncoder::class.java)
        rateLimitService = mock(RateLimitService::class.java)
        passwordAttemptLimiter = mock(PasswordAttemptLimiter::class.java)
        memberActionTokenRepository = mock(MemberActionTokenRepository::class.java)
        mailClient = mock(MailClient::class.java)
        // AuthService가 만들어질 때 없는 회원용 해시를 한 번 만든다
        `when`(passwordEncoder.encode(anyString())).thenReturn("absentMemberHash")
        authService =
            AuthService(
                memberService,
                memberSessionService,
                passwordEncoder,
                rateLimitService,
                passwordAttemptLimiter,
                memberActionTokenRepository,
                mailClient,
                "https://test.example",
            )
    }

    private fun credentials(
        id: UUID = UUID.randomUUID(),
        email: String = "test@example.com",
        password: String = "encoded",
        role: MemberRole = MemberRole.USER,
        emailVerified: Boolean = false,
        deletionRequestedAt: Instant? = null,
    ) = MemberCredentials(id, email, password, role, emailVerified, deletionRequestedAt, deletedAt = null)

    @Test
    fun `login은 시도 전에 계정·IP 한도 확인을 모두 거친다`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(null)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verify(passwordAttemptLimiter).consumeLogin(request.email)
        verify(rateLimitService).requireNotExceeded(ipBucket, 20, Duration.ofMinutes(15))
    }

    @Test
    fun `login은 한도 초과 시 회원 조회 자체를 하지 않는다`() {
        val request = LoginRequest("test@example.com", "password1!")
        `when`(passwordAttemptLimiter.consumeLogin(request.email))
            .thenThrow(PasswordLockedException(failedAttempts = 5, maxAttempts = 5))

        assertThrows(PasswordLockedException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verifyNoInteractions(memberService)
    }

    @Test
    fun `login은 회원이 없으면 계정 시도를 지우지 않고 IP 버킷에 실패를 기록한다`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(null)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verify(passwordAttemptLimiter, never()).clearLogin(request.email)
        verify(rateLimitService).recordHit(ipBucket, Duration.ofMinutes(15))
    }

    // 대조를 건너뛰면 없는 이메일만 응답이 빨라져 가입 여부가 드러난다
    @Test
    fun `login은 회원이 없어도 비밀번호 대조를 한 번 한다`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(null)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verify(passwordEncoder).matches(request.password, "absentMemberHash")
    }

    @Test
    fun `login은 비밀번호가 틀리면 로그인 실패를 기록한다`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        val member = credentials(id = UUID.randomUUID(), email = request.email, password = "encoded")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verify(passwordAttemptLimiter, never()).clearLogin(request.email)
        verify(rateLimitService).recordHit(ipBucket, Duration.ofMinutes(15))
    }

    // 비밀번호를 공개한 공유 계정은 계정 잠금을 걸지 않는다(MemberRole.sharedCredentials) - IP 버킷은 그대로다
    @Test
    fun `login은 데모 계정의 비밀번호가 틀리면 계정 시도를 지우고 IP 버킷에만 실패를 기록한다`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        val member = credentials(id = UUID.randomUUID(), email = request.email, password = "encoded", role = MemberRole.DEMO)
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verify(rateLimitService).recordHit(ipBucket, Duration.ofMinutes(15))
        verify(passwordAttemptLimiter).clearLogin(request.email)
    }

    @Test
    fun `login은 clientIP가 null이면 IP 버킷을 건드리지 않는다(RateLimitService의 null 무시에 위임)`() {
        val request = LoginRequest("test@example.com", "wrongpassword")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(null)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, null)
        }

        verify(rateLimitService).requireNotExceeded(null, 20, Duration.ofMinutes(15))
        verify(rateLimitService).recordHit(null, Duration.ofMinutes(15))
    }

    @Test
    fun `login은 성공하면 실패 기록을 남기지 않고 앞선 시도를 지운 뒤 세션을 발급한다`() {
        val request = LoginRequest("test@example.com", "password1!")
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = request.email, password = "encoded")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, member.encodedPassword)).thenReturn(true)
        `when`(memberSessionService.createSession(memberId))
            .thenReturn(IssuedSession("access", "refresh", 604800L))

        val result = authService.login(request, "203.0.113.1")

        verify(passwordAttemptLimiter).consumeLogin(request.email)
        verify(rateLimitService).requireNotExceeded(ipBucket, 20, Duration.ofMinutes(15))
        verifyNoMoreInteractions(rateLimitService)
        verify(passwordAttemptLimiter).clearLogin(request.email)
        assertEquals("access", result.accessToken)
        assertEquals(false, result.deletionCancelled)
    }

    @Test
    fun `login은 대조하는 사이 비밀번호가 바뀌었으면 틀린 비밀번호로 다룬다`() {
        val request = LoginRequest("test@example.com", "password1!")
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = request.email, password = "encoded")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, "encoded")).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, "encoded")).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verifyNoInteractions(memberSessionService)
        verify(passwordAttemptLimiter, never()).clearLogin(request.email)
        verify(rateLimitService).recordHit(ipBucket, Duration.ofMinutes(15))
    }

    // 분기 순서가 바뀌면 안 된다 - 한도 확인 → 회원 조회 → 비밀번호 대조 → 탈퇴 신청 취소 → 세션 발급. 비밀번호보다 유예 확인이
    // 앞서면 "이 이메일이 탈퇴 유예 중"이라는 사실이 비밀번호 없이 드러난다
    @Test
    fun `login은 한도 확인, 회원 조회, 비밀번호 대조, 탈퇴 신청 취소, 세션 발급 순으로 진행한다`() {
        val request = LoginRequest("test@example.com", "password1!")
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = request.email, password = "encoded")
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, member.encodedPassword)).thenReturn(true)
        `when`(memberSessionService.createSession(memberId))
            .thenReturn(IssuedSession("access", "refresh", 604800L))

        authService.login(request, "203.0.113.1")

        val order = inOrder(passwordAttemptLimiter, rateLimitService, memberService, passwordEncoder, memberSessionService)
        order.verify(rateLimitService).requireNotExceeded(ipBucket, 20, Duration.ofMinutes(15))
        order.verify(passwordAttemptLimiter).consumeLogin(request.email)
        order.verify(memberService).findCredentialsByEmailOrNull(request.email)
        order.verify(passwordEncoder).matches(request.password, "encoded")
        order.verify(memberService).cancelPendingDeletion(memberId)
        order.verify(memberSessionService).createSession(memberId)
    }

    @Test
    fun `login은 유예 중인 회원이 로그인하면 탈퇴 신청을 취소하고 deletionCancelled를 true로 반환한다`() {
        val request = LoginRequest("test@example.com", "password1!")
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = request.email, password = "encoded", deletionRequestedAt = Instant.now())
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, member.encodedPassword)).thenReturn(true)
        `when`(memberService.cancelPendingDeletion(memberId)).thenReturn(true)
        `when`(memberSessionService.createSession(memberId))
            .thenReturn(IssuedSession("access", "refresh", 604800L))

        val result = authService.login(request, "203.0.113.1")

        verify(memberService).cancelPendingDeletion(memberId)
        assertEquals(true, result.deletionCancelled)
    }

    @Test
    fun `login은 다른 로그인이 먼저 탈퇴를 취소했으면(cancelPendingDeletion이 false) 실패 기록 없이 로그인 실패로 처리한다`() {
        val request = LoginRequest("test@example.com", "password1!")
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = request.email, password = "encoded", deletionRequestedAt = Instant.now())
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, member.encodedPassword)).thenReturn(true)
        `when`(memberService.cancelPendingDeletion(memberId)).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.login(request, "203.0.113.1")
        }

        verifyNoInteractions(memberSessionService)
        verify(passwordAttemptLimiter).clearLogin(request.email)
        verify(rateLimitService, never()).recordHit(ipBucket, Duration.ofMinutes(15))
    }

    // ── 앱 로그 (docs/plans/2026-12-29-login-denial-logs.md) ──────────

    @Test
    fun `login은 성공하면 회원과 IP를 로그에 남긴다`(output: CapturedOutput) {
        val request = LoginRequest("test@example.com", "password1!")
        val member = credentials(email = request.email)
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)
        `when`(passwordEncoder.matches(request.password, member.encodedPassword)).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(member.id, member.encodedPassword)).thenReturn(true)
        `when`(memberSessionService.createSession(member.id)).thenReturn(IssuedSession("access-secret", "refresh-secret", 604800L))

        authService.login(request, "203.0.113.1")

        assertEquals("[Login] 성공 - memberId: ${member.id}, ip: 203.0.113.1", loginLog(output, "INFO"))
        assertNoSecrets(output, request.email, request.password, "access-secret", "refresh-secret")
    }

    @Test
    fun `login은 비밀번호가 틀리면 시도한 회원과 IP, 몇 번째인지를 로그에 남긴다`(output: CapturedOutput) {
        val request = LoginRequest("test@example.com", "wrongpassword")
        val member = credentials(email = request.email)
        `when`(passwordAttemptLimiter.consumeLogin(request.email)).thenReturn(3)
        `when`(memberService.findCredentialsByEmailOrNull(request.email)).thenReturn(member)

        assertThrows(InvalidCredentialsException::class.java) { authService.login(request, "203.0.113.1") }

        assertEquals("[Login] 실패 - memberId: ${member.id}, ip: 203.0.113.1, attempt: 3", loginLog(output, "WARN"))
        assertNoSecrets(output, request.email, request.password)
    }

    @Test
    fun `login은 없는 이메일이면 이메일을 적지 않고 회원을 비워 로그에 남긴다`(output: CapturedOutput) {
        val request = LoginRequest("test@example.com", "wrongpassword")
        `when`(passwordAttemptLimiter.consumeLogin(request.email)).thenReturn(1)

        assertThrows(InvalidCredentialsException::class.java) { authService.login(request, "203.0.113.1") }

        assertEquals("[Login] 실패 - memberId: null, ip: 203.0.113.1, attempt: 1", loginLog(output, "WARN"))
        assertNoSecrets(output, request.email, request.password)
    }

    @Test
    fun `logout은 끊은 로그인의 회원과 IP를 로그에 남긴다`(output: CapturedOutput) {
        val memberId = UUID.randomUUID()
        `when`(memberSessionService.revokeByRefreshToken("refresh-secret")).thenReturn(memberId)

        authService.logout("refresh-secret", "203.0.113.1")

        assertEquals("[Login] 로그아웃 - memberId: $memberId, ip: 203.0.113.1", loginLog(output, "INFO"))
        assertNoSecrets(output, "refresh-secret")
    }

    @Test
    fun `logout은 끊을 로그인이 없으면 로그를 남기지 않는다`(output: CapturedOutput) {
        authService.logout(null, "203.0.113.1")

        assertTrue("[Login]" !in output.all, output.all)
    }

    @Test
    fun `logoutAll은 회원과 IP를 로그에 남긴다`(output: CapturedOutput) {
        val memberId = UUID.randomUUID()

        authService.logoutAll(memberId, "203.0.113.1")

        assertEquals("[Login] 모든 기기 로그아웃 - memberId: $memberId, ip: 203.0.113.1", loginLog(output, "INFO"))
    }

    private fun loginLog(output: CapturedOutput, level: String): String {
        val line = output.all.lines().single { "[Login]" in it }
        assertTrue(" $level " in line, line)

        return line.substring(line.indexOf("[Login]"))
    }

    private fun assertNoSecrets(output: CapturedOutput, vararg secrets: String) {
        secrets.forEach { assertTrue(it !in output.all, "로그에 $it 이 남았다") }
    }

    @Test
    fun `signup은 IP 버킷 한도를 소비(기록+확인)한 뒤 가입을 진행한다`() {
        val request = SignupRequest("new@example.com", "maple7!River", "newuser")
        `when`(passwordEncoder.encode(request.password)).thenReturn("encoded")
        `when`(memberService.signup(request.copy(password = "encoded")))
            .thenReturn(AccountResponse(id = UUID.randomUUID().toString(), email = request.email))

        authService.signup(request, "203.0.113.1")

        verify(rateLimitService).consume("signup:ip:203.0.113.1", 5, Duration.ofHours(1))
    }

    @Test
    fun `signup은 clientIP가 null이면 IP 버킷을 건드리지 않는다(RateLimitService의 null 무시에 위임)`() {
        val request = SignupRequest("new@example.com", "maple7!River", "newuser")
        `when`(passwordEncoder.encode(request.password)).thenReturn("encoded")
        `when`(memberService.signup(request.copy(password = "encoded")))
            .thenReturn(AccountResponse(id = UUID.randomUUID().toString(), email = request.email))

        authService.signup(request, null)

        verify(rateLimitService).consume(null, 5, Duration.ofHours(1))
    }

    @Test
    fun `signup은 한도 초과 시 회원 가입 자체를 하지 않는다`() {
        val request = SignupRequest("new@example.com", "maple7!River", "newuser")
        `when`(rateLimitService.consume("signup:ip:203.0.113.1", 5, Duration.ofHours(1)))
            .thenThrow(RateLimitExceededException("Too many requests, please try again later"))

        assertThrows(RateLimitExceededException::class.java) {
            authService.signup(request, "203.0.113.1")
        }

        verifyNoInteractions(memberService)
    }

    @Test
    fun `signup은 쉬운 비밀번호면 IP 한도를 쓰지 않고 거절한다`() {
        assertThrows(WeakPasswordException::class.java) {
            authService.signup(SignupRequest("new@example.com", "password1!", "newuser"), "203.0.113.1")
        }

        verifyNoInteractions(rateLimitService, memberService)
    }

    @Test
    fun `changePassword는 쉬운 비밀번호면 현재 비밀번호 횟수를 쓰지 않고 거절한다`() {
        val memberId = UUID.randomUUID()
        `when`(memberService.getCredentials(memberId)).thenReturn(credentials(id = memberId, email = "maple@example.com", password = "encoded"))

        // 이메일 앞부분이 들어 있다 - 로그인한 회원의 이메일까지 보는지 확인한다
        assertThrows(WeakPasswordException::class.java) {
            authService.changePassword(memberId, ChangePasswordRequest(currentPassword = "current", newPassword = "maple7!River"))
        }

        verifyNoInteractions(passwordAttemptLimiter, memberSessionService)
    }

    @Test
    fun `changePassword는 현재 비밀번호가 틀리면 아무것도 바꾸지 않는다`() {
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = "test@example.com", password = "encoded")
        val request = ChangePasswordRequest(currentPassword = "wrong", newPassword = "newPassword1!")
        `when`(memberService.getCredentials(memberId)).thenReturn(member)
        `when`(passwordEncoder.matches("wrong", "encoded")).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.changePassword(memberId, request)
        }

        verifyNoInteractions(memberSessionService)
        verify(passwordAttemptLimiter, never()).clearConfirmation(memberId)
    }

    @Test
    fun `changePassword는 대조하는 사이 비밀번호가 바뀌었으면 아무것도 바꾸지 않는다`() {
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = "test@example.com", password = "encoded")
        val request = ChangePasswordRequest(currentPassword = "current", newPassword = "newPassword1!")
        `when`(memberService.getCredentials(memberId)).thenReturn(member)
        `when`(passwordEncoder.matches("current", "encoded")).thenReturn(true)
        `when`(passwordEncoder.encode("newPassword1!")).thenReturn("newEncoded")
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, "encoded")).thenReturn(false)

        assertThrows(InvalidCredentialsException::class.java) {
            authService.changePassword(memberId, request)
        }

        verifyNoInteractions(memberSessionService)
        verify(memberService, never()).changePassword(memberId, "newEncoded")
        verify(passwordAttemptLimiter, never()).clearConfirmation(memberId)
    }

    @Test
    fun `changePassword는 한도를 넘으면 비밀번호를 대조하지 않는다`() {
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = "test@example.com", password = "encoded")
        `when`(memberService.getCredentials(memberId)).thenReturn(member)
        `when`(passwordAttemptLimiter.consumeConfirmation(memberId)).thenThrow(PasswordLockedException(failedAttempts = 5, maxAttempts = 5))

        assertThrows(PasswordLockedException::class.java) {
            authService.changePassword(memberId, ChangePasswordRequest(currentPassword = "current", newPassword = "newPassword1!"))
        }

        verify(passwordEncoder, never()).matches("current", "encoded")
    }

    @Test
    fun `changePassword는 성공하면 비밀번호를 바꾸고 모든 세션을 폐기한 뒤 이 기기에 새 세션을 발급한다`() {
        val memberId = UUID.randomUUID()
        val member = credentials(id = memberId, email = "test@example.com", password = "oldEncoded")
        val request = ChangePasswordRequest(currentPassword = "current", newPassword = "newPassword1!")
        `when`(memberService.getCredentials(memberId)).thenReturn(member)
        `when`(passwordEncoder.matches("current", "oldEncoded")).thenReturn(true)
        `when`(memberService.holdSessionsIfPasswordUnchanged(memberId, "oldEncoded")).thenReturn(true)
        `when`(passwordEncoder.encode("newPassword1!")).thenReturn("newEncoded")
        `when`(memberSessionService.createSession(memberId))
            .thenReturn(IssuedSession("access", "refresh", 604800L))

        val result = authService.changePassword(memberId, request)

        verify(memberService).changePassword(memberId, "newEncoded")
        verify(memberSessionService).revokeAllForMember(memberId)
        verify(memberSessionService).createSession(memberId)
        assertEquals("access", result.accessToken)
    }

    @Test
    fun `signup은 성공하면 인증메일용 토큰을 저장하고 메일은 커밋 뒤에 보낸다`() {
        val request = SignupRequest("new@example.com", "maple7!River", "newuser")
        val savedMember = AccountResponse(id = UUID.randomUUID().toString(), email = request.email)
        `when`(passwordEncoder.encode(request.password)).thenReturn("encoded")
        `when`(memberService.signup(request.copy(password = "encoded"))).thenReturn(savedMember)

        afterCommitOf { authService.signup(request, "203.0.113.1") }

        verify(memberActionTokenRepository).save(any())
        // 링크는 FE 라우트(route-paths.ts의 AUTH.VERIFY_EMAIL)와 같아야 한다 - 2026-11-02까지 /auth가 빠져 404였다
        verify(mailClient).send(anyString(), anyString(), contains("https://test.example/auth/verify-email?token="))
    }

    @Test
    fun `signup은 인증메일 준비가 실패해도 가입 자체는 성공한다`() {
        val request = SignupRequest("new@example.com", "maple7!River", "newuser")
        val savedMember = AccountResponse(id = UUID.randomUUID().toString(), email = request.email)
        `when`(passwordEncoder.encode(request.password)).thenReturn("encoded")
        `when`(memberService.signup(request.copy(password = "encoded"))).thenReturn(savedMember)
        `when`(memberActionTokenRepository.save(any())).thenThrow(RuntimeException("DB hiccup"))

        val result = authService.signup(request, "203.0.113.1")

        assertEquals(savedMember.id, result.id)
    }

    @Test
    fun `requestEmailVerification은 존재하지 않는 이메일이어도 조용히 끝난다`() {
        `when`(memberService.findCredentialsByEmailOrNull("unknown@example.com")).thenReturn(null)

        authService.requestEmailVerification("unknown@example.com", "203.0.113.1", idempotencyKey)

        verifyNoInteractions(memberActionTokenRepository, mailClient)
    }

    @Test
    fun `requestEmailVerification은 이미 인증된 회원이면 메일을 보내지 않는다`() {
        val member = credentials(id = UUID.randomUUID(), email = "test@example.com", password = "enc", emailVerified = true)
        `when`(memberService.findCredentialsByEmailOrNull("test@example.com")).thenReturn(member)

        authService.requestEmailVerification("test@example.com", "203.0.113.1", idempotencyKey)

        verifyNoInteractions(memberActionTokenRepository, mailClient)
    }

    @Test
    fun `requestEmailVerification은 미인증 회원이면 토큰을 저장하고 메일을 보낸다`() {
        val member = credentials(id = UUID.randomUUID(), email = "test@example.com", password = "enc", emailVerified = false)
        `when`(memberService.findCredentialsByEmailOrNull("test@example.com")).thenReturn(member)

        afterCommitOf { authService.requestEmailVerification("test@example.com", "203.0.113.1", idempotencyKey) }

        verify(memberActionTokenRepository).save(any())
        verify(mailClient).send(anyString(), anyString(), anyString())
    }

    @Test
    fun `requestEmailVerification은 첫 요청이면 토큰에 키를 저장한다`() {
        val member = credentials(id = UUID.randomUUID(), email = "test@example.com", password = "enc", emailVerified = false)
        `when`(memberService.findCredentialsByEmailOrNull("test@example.com")).thenReturn(member)

        val captor = ArgumentCaptor.forClass(TableMemberActionToken::class.java)
        afterCommitOf { authService.requestEmailVerification("test@example.com", "203.0.113.1", idempotencyKey) }
        verify(memberActionTokenRepository).save(captor.capture())

        assertEquals(idempotencyKey, captor.value.idempotencyKey)
    }

    @Test
    fun `requestEmailVerification은 같은 키의 토큰이 아직 유효하면 토큰도 메일도 만들지 않는다`() {
        val member = credentials(id = UUID.randomUUID(), email = "test@example.com", password = "enc", emailVerified = false)
        `when`(memberService.findCredentialsByEmailOrNull("test@example.com")).thenReturn(member)
        `when`(memberActionTokenRepository.findByMemberIdAndIdempotencyKey(member.id, idempotencyKey))
            .thenReturn(verifyTokenOf(member.id, expiresAt = Instant.now().plusSeconds(60)))

        authService.requestEmailVerification("test@example.com", "203.0.113.1", idempotencyKey)

        verify(memberActionTokenRepository, never()).save(any())
        verifyNoInteractions(mailClient)
    }

    @Test
    fun `requestEmailVerification은 같은 키의 토큰이 만료됐으면 키 없는 새 토큰과 메일을 만든다`() {
        val member = credentials(id = UUID.randomUUID(), email = "test@example.com", password = "enc", emailVerified = false)
        `when`(memberService.findCredentialsByEmailOrNull("test@example.com")).thenReturn(member)
        `when`(memberActionTokenRepository.findByMemberIdAndIdempotencyKey(member.id, idempotencyKey))
            .thenReturn(verifyTokenOf(member.id, expiresAt = Instant.now().minusSeconds(60)))

        val captor = ArgumentCaptor.forClass(TableMemberActionToken::class.java)
        afterCommitOf { authService.requestEmailVerification("test@example.com", "203.0.113.1", idempotencyKey) }
        verify(memberActionTokenRepository).save(captor.capture())

        assertNull(captor.value.idempotencyKey)
        verify(mailClient).send(anyString(), anyString(), anyString())
    }

    private fun verifyTokenOf(memberId: UUID, expiresAt: Instant) = TableMemberActionToken(
        memberId = memberId,
        purpose = MemberActionTokenPurpose.EMAIL_VERIFY,
        tokenHash = "hash",
        expiresAt = expiresAt,
        idempotencyKey = idempotencyKey,
    )

    // 메일은 토큰 커밋 뒤에만 나가야 한다 - 커밋 전에는 보내지 않았는지 확인한 뒤 afterCommit을 직접 부른다
    // (CommentServiceTest의 이미지 삭제와 같은 방식).
    private fun afterCommitOf(block: () -> Unit) {
        TransactionSynchronizationManager.initSynchronization()
        try {
            block()
            verify(mailClient, never()).send(anyString(), anyString(), anyString())
            TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
        } finally {
            TransactionSynchronizationManager.clearSynchronization()
        }
    }

    @Test
    fun `confirmEmailVerification은 유효하지 않은 토큰이면 InvalidActionTokenException을 던진다`() {
        `when`(memberActionTokenRepository.findByTokenHash(SecureToken.hash("bad-token"))).thenReturn(null)

        assertThrows(InvalidActionTokenException::class.java) {
            authService.confirmEmailVerification("bad-token")
        }
    }

    @Test
    fun `confirmEmailVerification은 목적이 다른 토큰이면 InvalidActionTokenException을 던진다`() {
        val token =
            TableMemberActionToken(
                memberId = UUID.randomUUID(),
                purpose = MemberActionTokenPurpose.PASSWORD_RESET,
                tokenHash = SecureToken.hash("raw-token"),
                expiresAt = Instant.now().plusSeconds(3600),
            )
        `when`(memberActionTokenRepository.findByTokenHash(SecureToken.hash("raw-token"))).thenReturn(token)

        assertThrows(InvalidActionTokenException::class.java) {
            authService.confirmEmailVerification("raw-token")
        }

        verify(memberActionTokenRepository, never()).consumeIfActive(any(), any())
    }

    @Test
    fun `confirmEmailVerification은 성공하면 회원을 인증 완료 처리한다`() {
        val memberId = UUID.randomUUID()
        val token =
            TableMemberActionToken(
                memberId = memberId,
                purpose = MemberActionTokenPurpose.EMAIL_VERIFY,
                tokenHash = SecureToken.hash("raw-token"),
                expiresAt = Instant.now().plusSeconds(3600),
            )
        `when`(memberActionTokenRepository.findByTokenHash(SecureToken.hash("raw-token"))).thenReturn(token)
        `when`(memberActionTokenRepository.consumeIfActive(any(), any())).thenReturn(1)

        authService.confirmEmailVerification("raw-token")

        verify(memberService).markEmailVerified(memberId)
    }
}
