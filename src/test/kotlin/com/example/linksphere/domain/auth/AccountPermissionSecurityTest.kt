package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountDeletionService
import com.example.linksphere.domain.member.AccountResponse
import com.example.linksphere.domain.member.MemberController
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.UpdateAccountRequest
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.PasswordLockedException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/**
 * 계정 설정 4개 엔드포인트의 @PreAuthorize가 실제 SecurityConfig·SessionAuthenticationFilter로 역할 권한을 판정하는지
 * 검증한다(MemberRole.permissions). 계정 수정은 MemberController, 나머지 셋은 AuthController에 있다.
 * AuthControllerTest·MemberControllerTest는 보안 체인을 빼고 돌아 메서드 보안을 볼 수 없다.
 * 권한 거부는 GlobalExceptionHandler가 403 ACCESS_DENIED로 바꿔야 한다 - 처리기가 없으면 Exception 전체 처리기가
 * 500으로 내보내 App5xx 알람이 울린다.
 */
@WebMvcTest(controllers = [AuthController::class, MemberController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
@ExtendWith(OutputCaptureExtension::class)
class AccountPermissionSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var authService: AuthService

    @MockitoBean private lateinit var memberService: MemberService

    @MockitoBean private lateinit var accountDeletionService: AccountDeletionService

    @MockitoBean private lateinit var passwordResetService: PasswordResetService

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val memberId = UUID.randomUUID()

    @Test
    fun `USER 토큰이면 계정 설정 4개 엔드포인트를 모두 통과한다`() {
        tokenFor(MemberRole.USER)
        `when`(memberService.updateAccountAndGet(memberId, UpdateAccountRequest(nickname = "newNick", image = null)))
            .thenReturn(AccountResponse(id = memberId.toString(), nickname = "newNick"))
        `when`(authService.changePassword(memberId, ChangePasswordRequest(currentPassword = "current1!", newPassword = "newPassword1!")))
            .thenReturn(AuthResult("new-access-token", "new-refresh-token", refreshExpiresInSeconds = 604800L))

        accountRequests().forEach { request ->
            mockMvc.perform(request.header("X-Access-Token", "token")).andExpect(status().isOk)
        }

        verify(authService).logoutAll(memberId, null)
        verify(accountDeletionService).requestDeletion(memberId, "correct1!")
    }

    @Test
    fun `DEMO 토큰이면 계정 설정 4개 엔드포인트가 서비스에 닿기 전에 403 ACCESS_DENIED`() {
        tokenFor(MemberRole.DEMO)

        accountRequests().forEach { request ->
            mockMvc.perform(request.header("X-Access-Token", "token"))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
        }

        verifyNoInteractions(authService, memberService, accountDeletionService)
    }

    // ── 막힌 요청의 로그 (docs/plans/2026-12-29-login-denial-logs.md) ──────

    @Test
    fun `권한이 없어 막힌 요청은 누가 어디서 무엇을 하려 했는지 로그에 남는다`(output: CapturedOutput) {
        tokenFor(MemberRole.DEMO)

        mockMvc.perform(withToken(post("/auth/logout-all?q=search-secret"))).andExpect(status().isForbidden)

        assertEquals("[Denied] ACCESS_DENIED - POST /auth/logout-all, memberId: $memberId, ip: 203.0.113.7", deniedLog(output))
        assertTrue("search-secret" !in output.all && "\"token\"" !in output.all, output.all)
    }

    @Test
    fun `서비스가 막은 요청도 응답의 코드와 함께 로그에 남는다`(output: CapturedOutput) {
        tokenFor(MemberRole.USER)
        val body = ChangePasswordRequest(currentPassword = "current1!", newPassword = "newPassword1!")

        listOf(
            ForbiddenException("Not allowed") to (403 to "FORBIDDEN"),
            PasswordLockedException(failedAttempts = 5, maxAttempts = 5) to (429 to "PASSWORD_LOCKED"),
            RateLimitExceededException("Too many requests") to (429 to "RATE_LIMIT_EXCEEDED"),
        ).forEach { (exception, expected) ->
            val before = output.all.length
            doThrow(exception).`when`(authService).changePassword(memberId, body)

            mockMvc.perform(withToken(accountRequests()[2]))
                .andExpect(status().`is`(expected.first))
                .andExpect(jsonPath("$.code").value(expected.second))

            assertEquals(
                "[Denied] ${expected.second} - PATCH /auth/account/password, memberId: $memberId, ip: 203.0.113.7",
                deniedLog(output, before),
            )
        }
        assertTrue("current1!" !in output.all && "newPassword1!" !in output.all, output.all)
    }

    // 평소 사용에서도 늘 생긴다 - 남기면 막힌 요청이 묻힌다
    @Test
    fun `로그인하지 않았거나 만료된 토큰의 401은 로그에 남지 않는다`(output: CapturedOutput) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Expired)

        mockMvc.perform(post("/auth/logout-all")).andExpect(status().isUnauthorized)
        mockMvc.perform(withToken(post("/auth/logout-all"))).andExpect(status().isUnauthorized)

        assertTrue("[Denied]" !in output.all, output.all)
    }

    private fun withToken(request: MockHttpServletRequestBuilder) = request.header("X-Access-Token", "token").header("CloudFront-Viewer-Address", "203.0.113.7:4711")

    private fun deniedLog(output: CapturedOutput, from: Int = 0): String {
        val line = output.all.substring(from).lines().single { "[Denied]" in it }
        assertTrue(" WARN " in line, line)

        return line.substring(line.indexOf("[Denied]"))
    }

    private fun tokenFor(role: MemberRole) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role))
    }

    private fun accountRequests(): List<MockHttpServletRequestBuilder> = listOf(
        post("/auth/logout-all"),
        patch("/auth/account").contentType(MediaType.APPLICATION_JSON).content("""{"nickname":"newNick","image":null}"""),
        patch("/auth/account/password").contentType(MediaType.APPLICATION_JSON)
            .content("""{"currentPassword":"current1!","newPassword":"newPassword1!"}"""),
        post("/auth/account/deletion").contentType(MediaType.APPLICATION_JSON).content("""{"password":"correct1!"}"""),
    )
}
