package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.Permission
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.AdminNetworkNotAllowedException
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.exception.InvalidPasskeyException
import com.example.linksphere.global.exception.InvalidRecoveryCodeException
import com.example.linksphere.global.exception.InvalidTokenException
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** 관리자 로그인 주소들이 로그인 없이 열려 있는지, 쿠키와 응답이 무엇인지 실제 보안 체인으로 본다. */
@WebMvcTest(controllers = [AdminAuthController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
@ExtendWith(OutputCaptureExtension::class)
class AdminAuthSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var adminAuthService: AdminAuthService

    private val credentials = LoginRequest("admin@example.com", "password1!")
    private val ip = "203.0.113.7"

    @Test
    fun `비밀번호만 맞으면 다음 단계만 주고 토큰도 쿠키도 주지 않는다`() {
        val options = PasskeyRequestOptions("once", 300_000, "admin.linksphere.click", listOf(PasskeyDescriptor("public-key", "id")), "required")
        `when`(adminAuthService.login(credentials, ip)).thenReturn(AdminLoginStepResponse(AdminLoginStep.VERIFY, "once", requestOptions = options))

        mockMvc.perform(login())
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.step").value("VERIFY"))
            .andExpect(jsonPath("$.data.requestOptions.challenge").value("once"))
            .andExpect(jsonPath("$.data.accessToken").doesNotExist())
            .andExpect(cookie().doesNotExist(COOKIE))
    }

    @Test
    fun `패스키를 확인하면 accessToken만 본문으로 주고 갱신용 토큰은 관리자 쿠키로 준다`() {
        `when`(adminAuthService.verifyPasskey(AdminPasskeyRequest("once", "{}"), ip)).thenReturn(IssuedSession("access", "refresh", 2100L))

        mockMvc.perform(step("/auth/admin/login/passkey", """{"token":"once","credential":"{}"}"""))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data.accessToken").value("access"))
            .andExpect(cookie().value(COOKIE, "refresh"))
            .andExpect(cookie().maxAge(COOKIE, 2100))
            .andExpect(cookie().httpOnly(COOKIE, true))
            .andExpect(cookie().secure(COOKIE, true))
            .andExpect(cookie().path(COOKIE, "/"))
            .andExpect(cookie().sameSite(COOKIE, "Lax"))
            .andExpect(cookie().doesNotExist("__Host-refreshToken"))
    }

    @Test
    fun `로그인에 실패하면 쿠키 없이 401 INVALID_CREDENTIALS와 횟수를 준다`() {
        `when`(adminAuthService.login(credentials, ip)).thenThrow(PasswordAttemptLimiter.wrongPassword(2, "Invalid email or password"))

        mockMvc.perform(login())
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
            .andExpect(jsonPath("$.failedAttempts").value(2))
            .andExpect(cookie().doesNotExist(COOKIE))
    }

    @Test
    fun `패스키를 등록하면 복구 코드를 함께 준다`() {
        `when`(adminAuthService.registerPasskey(AdminPasskeyRequest("once", "{}"), ip))
            .thenReturn(AdminPasskeyRegistration(IssuedSession("access", "refresh", 2100L), "recovery"))

        mockMvc.perform(step("/auth/admin/login/passkey/registration", """{"token":"once","credential":"{}"}"""))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.accessToken").value("access"))
            .andExpect(jsonPath("$.data.recoveryCode").value("recovery"))
            .andExpect(cookie().value(COOKIE, "refresh"))
    }

    @Test
    fun `복구 코드가 맞아도 쿠키 없이 등록 단계만 준다`() {
        `when`(adminAuthService.recover(AdminRecoveryRequest("once", "code"), ip)).thenReturn(AdminLoginStepResponse(AdminLoginStep.REGISTER, "next"))

        mockMvc.perform(step("/auth/admin/login/recovery", """{"token":"once","recoveryCode":"code"}"""))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.step").value("REGISTER"))
            .andExpect(cookie().doesNotExist(COOKIE))
    }

    @Test
    fun `둘째 단계의 실패는 코드로 구분하고 쿠키를 주지 않는다`() {
        val request = AdminPasskeyRequest("once", "{}")

        listOf(
            InvalidPasskeyException() to (401 to "INVALID_PASSKEY"),
            InvalidRecoveryCodeException() to (401 to "INVALID_RECOVERY_CODE"),
            InvalidActionTokenException("Invalid or expired token") to (401 to "INVALID_ACTION_TOKEN"),
            AdminNetworkNotAllowedException("203.0.113.7/32") to (403 to "ADMIN_NETWORK_NOT_ALLOWED"),
        ).forEach { (exception, expected) ->
            doThrow(exception).`when`(adminAuthService).verifyPasskey(request, ip)

            mockMvc.perform(step("/auth/admin/login/passkey", """{"token":"once","credential":"{}"}"""))
                .andExpect(status().`is`(expected.first))
                .andExpect(jsonPath("$.code").value(expected.second))
                .andExpect(cookie().doesNotExist(COOKIE))
        }
    }

    @Test
    fun `허용하지 않은 주소라는 응답에는 목록에 넣을 주소가 있다`() {
        `when`(adminAuthService.login(credentials, ip)).thenThrow(AdminNetworkNotAllowedException("203.0.113.7/32"))

        mockMvc.perform(login()).andExpect(status().isForbidden).andExpect(jsonPath("$.clientNetwork").value("203.0.113.7/32"))
    }

    // 비밀번호를 보기 전에 막혀 DB의 접속 기록에는 남지 않는다. 로그인 전이라 회원은 비고, 익명 사용자를 UUID로 읽다 난 경고도 없어야 한다
    @Test
    fun `허용하지 않은 주소의 관리자 로그인은 회원을 비워 로그에 남긴다`(output: CapturedOutput) {
        `when`(adminAuthService.login(credentials, ip)).thenThrow(AdminNetworkNotAllowedException("203.0.113.7/32"))

        mockMvc.perform(login()).andExpect(status().isForbidden)

        val line = output.all.lines().single { "[Denied]" in it }
        assertEquals("[Denied] ADMIN_NETWORK_NOT_ALLOWED - POST /auth/admin/login, memberId: null, ip: $ip", line.substring(line.indexOf("[Denied]")))
        listOf("Failed to parse UUID", credentials.email, credentials.password).forEach { assertTrue(it !in output.all, output.all) }
    }

    // 갱신은 만료된 토큰을 일부러 싣고 온다 - 보안 체인이 401로 막으면 안 된다
    @Test
    fun `만료된 토큰을 함께 보내도 갱신하고 새 쿠키를 준다`() {
        `when`(memberSessionService.checkAccessToken("old-access")).thenReturn(AccessTokenCheck.Expired)
        `when`(adminAuthService.refresh("old", "old-access", null)).thenReturn(IssuedSession("new-access", "new", 180L))

        mockMvc.perform(post("/auth/admin/refresh").cookie(Cookie(COOKIE, "old")).header("X-Access-Token", "old-access"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.accessToken").value("new-access"))
            .andExpect(cookie().value(COOKIE, "new"))
            .andExpect(cookie().maxAge(COOKIE, 180))
    }

    @Test
    fun `일반 사이트의 쿠키로는 갱신할 수 없고 8시간이 지났거나 모르는 쿠키면 401`() {
        `when`(adminAuthService.refresh("expired", null, null)).thenThrow(InvalidTokenException("Invalid refresh token"))

        mockMvc.perform(post("/auth/admin/refresh").cookie(Cookie("__Host-refreshToken", "member")))
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("MISSING_REFRESH_TOKEN"))
        mockMvc.perform(post("/auth/admin/refresh").cookie(Cookie(COOKIE, "expired")))
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"))
    }

    @Test
    fun `로그아웃하면 관리자 쿠키만 지우고 쿠키가 없어도 200이다`() {
        mockMvc.perform(post("/auth/admin/logout").cookie(Cookie(COOKIE, "refresh")).header("CloudFront-Viewer-Address", "$ip:1234"))
            .andExpect(status().isOk)
            .andExpect(cookie().maxAge(COOKIE, 0))
            .andExpect(cookie().doesNotExist("__Host-refreshToken"))
        mockMvc.perform(post("/auth/admin/logout")).andExpect(status().isOk)

        verify(adminAuthService).logout("refresh", ip)
    }

    // 관리자 기능의 권한을 더하면서 표시를 빠뜨리면 일반 사이트의 로그인으로도 쓸 수 있게 된다
    @Test
    fun `이름이 ADMIN으로 시작하는 권한은 모두 관리자 사이트 전용이다`() {
        assertEquals(Permission.entries.filter { it.name.startsWith("ADMIN_") }, Permission.entries.filter { it.adminSiteOnly })
    }

    private fun login() = post("/auth/admin/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""{"email":"admin@example.com","password":"password1!"}""")
        .header("CloudFront-Viewer-Address", "$ip:1234")

    private fun step(path: String, body: String) = post(path)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .header("CloudFront-Viewer-Address", "$ip:1234")

    private companion object {
        const val COOKIE = "__Host-adminRefreshToken"
    }
}
