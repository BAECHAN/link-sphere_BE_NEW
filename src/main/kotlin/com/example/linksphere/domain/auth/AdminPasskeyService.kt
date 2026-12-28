package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberCredentials
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.ratelimit.RateLimitService
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.nio.ByteBuffer
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID

/**
 * 관리자 로그인의 둘째 단계인 패스키와 복구 코드(docs/plans/2026-12-28-admin-passkey-login.md). 순서와 기록, 로그인을 만드는 일은
 * AdminAuthService가 맡는다.
 *
 * 비밀번호가 맞으면 5분짜리 토큰을 주고, 다음 요청이 그 토큰을 돌려보낸다. 토큰이 곧 패스키가 서명할 일회용 값이라, 다른 요청에 받은 서명을
 * 여기에 쓸 수 없다. 토큰은 단계를 끝낸 요청이 커밋될 때 소비되고, 틀려서 취소되면 남아 있어 같은 화면에서 다시 할 수 있다.
 */
@Service
@Transactional(readOnly = true)
class AdminPasskeyService(
    private val adminPasskeyRepository: AdminPasskeyRepository,
    private val adminRecoveryCodeRepository: AdminRecoveryCodeRepository,
    private val memberActionTokenRepository: MemberActionTokenRepository,
    private val memberService: MemberService,
    private val passkeyValidator: PasskeyValidator,
    private val rateLimitService: RateLimitService,
) {

    /** 등록한 패스키가 있으면 확인 단계를, 없으면 등록 단계를 준다. 부르기 전에 회원을 잠근다(MemberService.holdSessions). */
    @Transactional(propagation = Propagation.MANDATORY)
    fun issueStep(member: MemberCredentials): AdminLoginStepResponse {
        val passkey = adminPasskeyRepository.findByMemberId(member.id) ?: return issueRegistration(member)
        val token = issueToken(member.id, MemberActionTokenPurpose.ADMIN_VERIFY)

        return AdminLoginStepResponse(
            step = AdminLoginStep.VERIFY,
            token = token,
            requestOptions = PasskeyRequestOptions(
                challenge = token,
                timeout = TOKEN_VALIDITY.toMillis(),
                rpId = passkeyValidator.relyingPartyId,
                allowCredentials = listOf(PasskeyDescriptor(CREDENTIAL_TYPE, encode(passkey.credentialId))),
                userVerification = USER_VERIFICATION,
            ),
        )
    }

    /**
     * 토큰의 주인을 잠그고 토큰을 소비한 뒤 지금의 회원을 돌려준다. 잠근 뒤에 소비해야 겹친 비밀번호 재설정·등록·복구가 끊은 토큰이 보인다.
     *
     * @param purpose 이 단계의 용도. 다른 단계에서 받은 토큰이면 던진다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun consumeToken(rawToken: String, purpose: String): MemberCredentials {
        val token =
            memberActionTokenRepository.findByTokenHash(SecureToken.hash(rawToken))?.takeIf { it.purpose == purpose }
                ?: throw InvalidActionTokenException(INVALID_TOKEN_MESSAGE)

        memberService.holdSessions(token.memberId)

        if (memberActionTokenRepository.consumeIfActive(token.id, Instant.now()) == 0) {
            throw InvalidActionTokenException(INVALID_TOKEN_MESSAGE)
        }

        return memberService.getCredentials(token.memberId)
    }

    /** 등록한 패스키로 [token]에 서명했으면 true. 사용 횟수와 마지막 사용 시각도 맞춘다. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun verify(memberId: UUID, token: String, credential: String): Boolean {
        val passkey = adminPasskeyRepository.findByMemberId(memberId) ?: return false
        val signCount =
            passkeyValidator.validateAuthentication(credential, token, ValidPasskey(passkey.credentialId, passkey.publicKey, passkey.signCount))
                ?: return false

        passkey.signCount = signCount
        passkey.lastUsedAt = Instant.now()

        return true
    }

    /**
     * 새 패스키를 저장하고 복구 코드를 돌려준다. 패스키 응답이 맞지 않으면 null이다.
     * 먼저 받아 둔 다른 등록 토큰은 끊는다 - 남겨 두면 패스키를 하나 더 등록할 수 있다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun register(memberId: UUID, token: String, credential: String): String? {
        val passkey = passkeyValidator.validateRegistration(credential, token) ?: return null
        val recoveryCode = SecureToken.generate()
        val now = Instant.now()

        memberActionTokenRepository.consumeAllForMember(memberId, MemberActionTokenPurpose.ADMIN_LOGIN_STEPS, now)
        adminPasskeyRepository.save(
            TableAdminPasskey(
                memberId = memberId,
                credentialId = passkey.credentialId,
                publicKey = passkey.publicKey,
                signCount = passkey.signCount,
                createdAt = now,
                lastUsedAt = now,
            ),
        )
        adminRecoveryCodeRepository.save(TableAdminRecoveryCode(memberId, SecureToken.hash(recoveryCode), createdAt = now))

        return recoveryCode
    }

    /** 복구 코드가 맞으면 코드와 예전 패스키를 지우고 등록 단계를 준다. 틀렸으면 null이다. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun recover(member: MemberCredentials, recoveryCode: String): AdminLoginStepResponse? {
        rateLimitService.consume("admin-recovery:${member.id}", RECOVERY_LIMIT, RECOVERY_WINDOW)

        val saved = adminRecoveryCodeRepository.findByIdOrNull(member.id)

        if (saved?.codeHash != SecureToken.hash(recoveryCode.trim())) {
            return null
        }

        memberActionTokenRepository.consumeAllForMember(member.id, MemberActionTokenPurpose.ADMIN_LOGIN_STEPS, Instant.now())
        adminRecoveryCodeRepository.deleteByMemberId(member.id)
        adminPasskeyRepository.deleteByMemberId(member.id)

        return issueRegistration(member)
    }

    private fun issueRegistration(member: MemberCredentials): AdminLoginStepResponse {
        val token = issueToken(member.id, MemberActionTokenPurpose.ADMIN_REGISTER)

        return AdminLoginStepResponse(
            step = AdminLoginStep.REGISTER,
            token = token,
            creationOptions = PasskeyCreationOptions(
                rp = PasskeyRelyingParty(passkeyValidator.relyingPartyId, "LinkSphere 관리자"),
                user = PasskeyUser(id = encode(toBytes(member.id)), name = member.email, displayName = member.email),
                challenge = token,
                pubKeyCredParams = PasskeyValidator.ALGORITHMS.map { PasskeyAlgorithm(CREDENTIAL_TYPE, it.value) },
                timeout = TOKEN_VALIDITY.toMillis(),
                // 비밀번호 관리자(iCloud 키체인, Google)에 저장되게 한다 - 같은 계정의 기기에서 함께 쓰고, 기기를 바꿔도 남는다
                authenticatorSelection = PasskeyAuthenticatorSelection("required", requireResidentKey = true, USER_VERIFICATION),
                attestation = "none",
            ),
        )
    }

    private fun issueToken(memberId: UUID, purpose: String): String {
        val raw = SecureToken.generate()
        memberActionTokenRepository.save(
            TableMemberActionToken(memberId = memberId, purpose = purpose, tokenHash = SecureToken.hash(raw), expiresAt = Instant.now().plus(TOKEN_VALIDITY)),
        )

        return raw
    }

    private fun toBytes(id: UUID): ByteArray = ByteBuffer.allocate(16).putLong(id.mostSignificantBits).putLong(id.leastSignificantBits).array()

    private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private companion object {
        val TOKEN_VALIDITY: Duration = Duration.ofMinutes(5)
        val RECOVERY_WINDOW: Duration = Duration.ofHours(1)
        const val RECOVERY_LIMIT = 10
        const val INVALID_TOKEN_MESSAGE = "Invalid or expired token"
        const val CREDENTIAL_TYPE = "public-key"

        // 지문·얼굴·기기 비밀번호 중 하나로 본인을 확인한 응답만 받는다(PasskeyValidator)
        const val USER_VERIFICATION = "required"
    }
}
