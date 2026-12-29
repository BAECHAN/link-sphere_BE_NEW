package com.example.linksphere.domain.auth

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.ClientIPResolver
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.CookieValue
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

// 로그인 전에 부르는 주소라 권한 검사가 없다. /admin 아래는 모든 주소에 권한 검사가 있어야 해서(ControllerSignatureRulesTest) /auth 아래에 둔다.
@Tag(name = "관리자 인증", description = "관리자 사이트의 로그인·토큰 갱신·로그아웃")
@RestController
@RequestMapping("/auth/admin")
class AdminAuthController(private val adminAuthService: AdminAuthService) {

    companion object {
        // 일반 사이트의 쿠키(AuthController)와 이름이 다르다 - 로컬에서는 두 사이트의 주소가 같은 localhost라 이름이 같으면 섞인다
        private const val REFRESH_COOKIE_NAME = "__Host-adminRefreshToken"
    }

    @Operation(
        summary = "관리자 로그인 1단계: 비밀번호",
        description = "비밀번호가 맞으면 다음에 할 일(step)과 5분 동안 한 번 쓰는 token을 준다. 로그인은 아직 되지 않았고 쿠키도 없다. " +
            "VERIFY면 requestOptions로 패스키를 확인해 /auth/admin/login/passkey로, REGISTER(등록한 패스키 없음)면 creationOptions로 만들어 " +
            "/auth/admin/login/passkey/registration으로 보낸다. " +
            "관리자가 아니거나 탈퇴를 신청한 회원은 비밀번호가 맞아도 틀린 것과 같은 응답을 받는다(탈퇴 신청은 취소되지 않는다). " +
            "틀린 횟수는 일반 로그인과 따로 센다. " +
            "실패: 403 ADMIN_NETWORK_NOT_ALLOWED(허용하지 않은 인터넷 주소, clientNetwork) · 401 INVALID_CREDENTIALS(failedAttempts번째로 실패) · 429 PASSWORD_LOCKED(이어서 5번 실패, 메일로 재설정해야 풀림) · " +
            "429 RATE_LIMIT_EXCEEDED(같은 IP의 실패가 많음, 일반 로그인과 합쳐서 셈)",
    )
    @SecurityRequirements
    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest, httpRequest: HttpServletRequest): ApiResponse<AdminLoginStepResponse> = ApiResponse(HttpStatus.OK.value(), "Passkey required", adminAuthService.login(request, ClientIPResolver.resolve(httpRequest)))

    @Operation(
        summary = "관리자 로그인 2단계: 패스키 확인",
        description = "credential은 navigator.credentials.get()이 돌려준 값의 toJSON()을 글자로 바꾼 것이다. " +
            "accessToken(5분)은 본문으로, 갱신용 토큰(35분)은 HttpOnly·Secure·SameSite=Lax 쿠키로 내려가고, 로그인했다는 메일을 보낸다. " +
            "실패: 403 ADMIN_NETWORK_NOT_ALLOWED · 401 INVALID_ACTION_TOKEN(token이 끝났거나 이미 씀, 비밀번호부터 다시) · " +
            "401 INVALID_PASSKEY(token은 남아 있어 다시 할 수 있음)",
    )
    @SecurityRequirements
    @PostMapping("/login/passkey")
    fun verifyPasskey(
        @Valid @RequestBody request: AdminPasskeyRequest,
        httpRequest: HttpServletRequest,
    ): ResponseEntity<ApiResponse<AdminTokenResponse>> {
        val session = adminAuthService.verifyPasskey(request, ClientIPResolver.resolve(httpRequest))

        return createCookieResponse("Login successful", session, AdminTokenResponse(session.accessToken))
    }

    @Operation(
        summary = "관리자 로그인 2단계: 패스키 등록",
        description = "credential은 navigator.credentials.create()가 돌려준 값의 toJSON()을 글자로 바꾼 것이다. 등록하면 바로 로그인되고 " +
            "recoveryCode를 한 번만 준다. 쿠키와 메일, 실패 응답은 패스키 확인과 같다.",
    )
    @SecurityRequirements
    @PostMapping("/login/passkey/registration")
    fun registerPasskey(
        @Valid @RequestBody request: AdminPasskeyRequest,
        httpRequest: HttpServletRequest,
    ): ResponseEntity<ApiResponse<AdminPasskeyRegistrationResponse>> {
        val registration = adminAuthService.registerPasskey(request, ClientIPResolver.resolve(httpRequest))
        val body = AdminPasskeyRegistrationResponse(registration.session.accessToken, registration.recoveryCode)

        return createCookieResponse("Passkey registered", registration.session, body)
    }

    @Operation(
        summary = "관리자 로그인 2단계: 복구 코드",
        description = "VERIFY 단계의 token과 복구 코드를 보내면 예전 패스키와 그 코드를 지우고 REGISTER 단계를 준다. " +
            "열려 있던 관리자 로그인도 모두 끊고, 사용했다는 메일을 보낸다. " +
            "실패: 403 ADMIN_NETWORK_NOT_ALLOWED · 401 INVALID_ACTION_TOKEN(비밀번호부터 다시) · 401 INVALID_RECOVERY_CODE · " +
            "429 RATE_LIMIT_EXCEEDED(1시간에 10번)",
    )
    @SecurityRequirements
    @PostMapping("/login/recovery")
    fun recover(
        @Valid @RequestBody request: AdminRecoveryRequest,
        httpRequest: HttpServletRequest,
    ): ApiResponse<AdminLoginStepResponse> = ApiResponse(HttpStatus.OK.value(), "Passkey removed", adminAuthService.recover(request, ClientIPResolver.resolve(httpRequest)))

    @Operation(
        summary = "관리자 액세스 토큰 갱신",
        description = "요청 본문이 아니라 관리자 사이트의 쿠키를 읽는다. 갱신하면 쿠키가 다시 35분을 가고, 로그인한 때부터 8시간이 지나면 " +
            "다시 로그인해야 한다. 일반 사이트의 토큰은 받지 않는다. 나머지는 POST /auth/refresh와 같다. " +
            "실패: 401 MISSING_REFRESH_TOKEN(쿠키 없음) · 401 INVALID_REFRESH_TOKEN(만료·위조·이미 소비됨·관리자가 아니게 됨) · " +
            "409 SESSION_MISMATCH(X-Access-Token의 회원이 쿠키의 회원과 다름) · 403 ADMIN_NETWORK_NOT_ALLOWED(허용하지 않은 인터넷 주소, 쿠키는 그대로)",
    )
    @SecurityRequirements
    @PostMapping("/refresh")
    fun refresh(
        @CookieValue(REFRESH_COOKIE_NAME) refreshToken: String,
        @RequestHeader("X-Access-Token", required = false) accessTokenHint: String?,
        httpRequest: HttpServletRequest,
    ): ResponseEntity<ApiResponse<AdminTokenResponse>> {
        val session = adminAuthService.refresh(refreshToken, accessTokenHint, ClientIPResolver.resolve(httpRequest))

        return createCookieResponse("Token refreshed", session, AdminTokenResponse(session.accessToken))
    }

    @Operation(
        summary = "관리자 로그아웃",
        description = "이 기기의 관리자 로그인만 끝내고 쿠키를 만료시킨다. 일반 사이트의 로그인은 그대로다. 쿠키가 없거나 이미 무효해도 200을 반환한다.",
    )
    @SecurityRequirements
    @PostMapping("/logout")
    fun logout(
        @CookieValue(name = REFRESH_COOKIE_NAME, required = false) refreshToken: String?,
        httpRequest: HttpServletRequest,
    ): ResponseEntity<ApiResponse<Unit>> {
        adminAuthService.logout(refreshToken, ClientIPResolver.resolve(httpRequest))

        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, refreshCookie("", 0))
            .body(ApiResponse(HttpStatus.OK.value(), "Logout successful", Unit))
    }

    private fun <T> createCookieResponse(message: String, session: IssuedSession, body: T): ResponseEntity<ApiResponse<T>> = ResponseEntity.ok()
        .header(HttpHeaders.SET_COOKIE, refreshCookie(session.refreshToken, session.refreshExpiresInSeconds))
        .body(ApiResponse(HttpStatus.OK.value(), message, body))

    private fun refreshCookie(value: String, maxAgeSeconds: Long): String = ResponseCookie.from(REFRESH_COOKIE_NAME, value)
        .httpOnly(true)
        .secure(true)
        .path("/")
        .maxAge(maxAgeSeconds)
        .sameSite("Lax")
        .build()
        .toString()
}
