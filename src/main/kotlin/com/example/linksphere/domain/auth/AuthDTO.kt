package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.PasswordPattern
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class LoginRequest(
    val email: String,
    val password: String, // Password is now required
)

data class ChangePasswordRequest(
    @field:NotBlank
    val currentPassword: String,
    // SignupRequest.password와 같은 규칙(길이·조합·ASCII 전용) - 비밀번호 확인 칸은
    // FE 전용 UX 가드다(SignUpForm의 confirmPassword와 같은 이유로 서버에는 안 보낸다).
    @field:Size(min = 8, max = 64)
    @field:Pattern(regexp = PasswordPattern.REGEXP, message = PasswordPattern.MESSAGE)
    val newPassword: String,
)

data class DeleteAccountRequest(
    @field:NotBlank
    val password: String,
)

data class PasswordResetRequest(
    @field:NotBlank
    @field:Email
    val email: String,
)

data class PasswordResetConfirmRequest(
    @field:NotBlank
    val token: String,
    // SignupRequest.password와 같은 규칙(길이·조합·ASCII 전용)
    @field:Size(min = 8, max = 64)
    @field:Pattern(regexp = PasswordPattern.REGEXP, message = PasswordPattern.MESSAGE)
    val newPassword: String,
)

data class EmailVerificationRequest(
    @field:NotBlank
    @field:Email
    val email: String,
)

data class EmailVerificationConfirmRequest(
    @field:NotBlank
    val token: String,
)

// deletionCancelled: 탈퇴 유예 중이던 계정이 이번 로그인으로 복구됐으면 true(로그인에서만
// 의미 있음 - refresh·changePassword 응답은 항상 기본값 false를 그대로 쓴다). FE가 이 값을
// 보고 "탈퇴 신청이 취소됐어요" 안내를 띄운다.
data class TokenResponse(val accessToken: String, val deletionCancelled: Boolean = false)

data class AdminTokenResponse(val accessToken: String)

enum class AdminLoginStep { VERIFY, REGISTER }

/**
 * 비밀번호가 맞은 뒤에 할 일. [token]은 다음 요청에 그대로 돌려보낸다(5분, 한 번).
 * VERIFY면 [requestOptions]를 navigator.credentials.get()에, REGISTER면 [creationOptions]를 navigator.credentials.create()에 넘긴다.
 */
data class AdminLoginStepResponse(
    val step: AdminLoginStep,
    val token: String,
    val creationOptions: PasskeyCreationOptions? = null,
    val requestOptions: PasskeyRequestOptions? = null,
)

/** 브라우저의 PublicKeyCredentialCreationOptionsJSON. 이름과 모양은 WebAuthn 표준이 정한다. */
data class PasskeyCreationOptions(
    val rp: PasskeyRelyingParty,
    val user: PasskeyUser,
    val challenge: String,
    val pubKeyCredParams: List<PasskeyAlgorithm>,
    val timeout: Long,
    val authenticatorSelection: PasskeyAuthenticatorSelection,
    val attestation: String,
)

data class PasskeyRelyingParty(val id: String, val name: String)

data class PasskeyUser(val id: String, val name: String, val displayName: String)

data class PasskeyAlgorithm(val type: String, val alg: Long)

data class PasskeyAuthenticatorSelection(val residentKey: String, val requireResidentKey: Boolean, val userVerification: String)

/** 브라우저의 PublicKeyCredentialRequestOptionsJSON. 이름과 모양은 WebAuthn 표준이 정한다. */
data class PasskeyRequestOptions(
    val challenge: String,
    val timeout: Long,
    val rpId: String,
    val allowCredentials: List<PasskeyDescriptor>,
    val userVerification: String,
)

data class PasskeyDescriptor(val type: String, val id: String)

data class AdminPasskeyRequest(
    @field:NotBlank
    val token: String,
    // 브라우저의 PublicKeyCredential.toJSON()을 글자로 바꾼 것. 표준이 정한 모양이라 서버가 필드를 나누지 않고 라이브러리에 넘긴다
    @field:NotBlank
    val credential: String,
)

data class AdminRecoveryRequest(
    @field:NotBlank
    val token: String,
    @field:NotBlank
    val recoveryCode: String,
)

/** [recoveryCode]는 이 응답에서 한 번만 준다. 서버에는 해시만 있어 다시 보여 줄 수 없다. */
data class AdminPasskeyRegistrationResponse(val accessToken: String, val recoveryCode: String)

data class AdminPasskeyRegistration(val session: IssuedSession, val recoveryCode: String)

data class AuthResult(val accessToken: String, val refreshToken: String, val refreshExpiresInSeconds: Long, val deletionCancelled: Boolean = false)

data class EmailAvailabilityResponse(val available: Boolean)
