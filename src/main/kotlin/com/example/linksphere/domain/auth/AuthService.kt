package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.AccountResponse
import com.example.linksphere.domain.member.EmailNormalizer
import com.example.linksphere.domain.member.MemberCredentials
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.PasswordStrengthPolicy
import com.example.linksphere.domain.member.SignupRequest
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.common.TransactionCallbacks
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.ratelimit.IPBucketKey
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Service
@Transactional(readOnly = true)
class AuthService(
    private val memberService: MemberService,
    private val memberSessionService: MemberSessionService,
    private val passwordEncoder: org.springframework.security.crypto.password.PasswordEncoder,
    private val rateLimitService: RateLimitService,
    private val passwordAttemptLimiter: PasswordAttemptLimiter,
    private val memberActionTokenRepository: MemberActionTokenRepository,
    private val mailClient: MailClient,
    @Value("\${app.frontend.url:}") private val frontendUrl: String,
) {

    private val logger = LoggerFactory.getLogger(AuthService::class.java)

    // 없는 이메일로 로그인할 때 대조할 해시. 실제 비밀번호와 같은 passwordEncoder로 만들어 계산 비용이 같다. 요청이 아니라
    // 서비스가 만들어질 때 계산해 첫 로그인도 느려지지 않는다.
    private val absentMemberPassword: String = passwordEncoder.encode(SecureToken.generate())!!

    companion object {
        // "여러 계정을 순회하며 시도"를 막는다. 한 계정을 노린 시도는 PasswordAttemptLimiter가 막는다 - 사무실·카페 공유
        // IP(NAT)에서 여러 사용자가 동시에 로그인 실패할 수 있어 계정 한도보다 넉넉하게 잡는다.
        private val LOGIN_FAIL_IP_WINDOW = Duration.ofMinutes(15)
        private const val LOGIN_FAIL_IP_LIMIT = 20

        // 대량 가입(봇)을 막는다 - 이메일 인증 전이라 이메일 축은 의미가 없어(매번 새 이메일)
        // IP만 본다.
        private val SIGNUP_IP_WINDOW = Duration.ofHours(1)
        private const val SIGNUP_IP_LIMIT = 5

        private val EMAIL_VERIFY_TOKEN_VALIDITY = Duration.ofHours(24)
        private val EMAIL_VERIFY_EMAIL_WINDOW = Duration.ofHours(1)
        private const val EMAIL_VERIFY_EMAIL_LIMIT = 3
        private val EMAIL_VERIFY_IP_WINDOW = Duration.ofHours(1)
        private const val EMAIL_VERIFY_IP_LIMIT = 10
    }

    @Transactional
    fun signup(request: SignupRequest, clientIP: String?): AccountResponse {
        // IP 한도보다 먼저 본다 - 비밀번호를 고쳐 다시 내는 사람의 가입 횟수를 깎지 않는다
        PasswordStrengthPolicy.validate(request.password, request.email)

        val ipBucket = IPBucketKey.resolve("signup", clientIP)
        rateLimitService.consume(ipBucket, SIGNUP_IP_LIMIT, SIGNUP_IP_WINDOW)

        val account =
            memberService.signup(
                request.copy(password = passwordEncoder.encode(request.password)!!),
            )

        // 가입한 줄 알고 여러 번 틀린 뒤 가입한 이메일은 이미 잠겨 있을 수 있다. 없던 회원이라 지킬 비밀번호가 없었다
        passwordAttemptLimiter.clearLogin(account.email)
        passwordAttemptLimiter.clearAdminLogin(account.email)

        // 발송(토큰 생성 포함)이 실패해도 가입 자체는 성공해야 한다 - MailClient 자신도
        // 내부에서 예외를 삼키지만, 토큰 저장 등 그 앞단이 실패하는 경우까지 방어한다.
        try {
            sendVerificationEmail(UUID.fromString(account.id), account.email)
        } catch (e: Exception) {
            logger.error("[AuthService] 가입 인증메일 준비 실패(memberId=${account.id}): ${e.message}")
        }

        return account
    }

    // 공개 API - 로그인 여부와 무관하게 이메일만으로 재발송 가능하다. 존재하지 않는 이메일·
    // 이미 인증된 이메일이어도 항상 같은 방식으로 조용히 끝난다(컨트롤러가 항상 200).
    @Transactional
    fun requestEmailVerification(email: String, clientIP: String?, idempotencyKey: UUID) {
        val normalizedEmail = EmailNormalizer.normalize(email)
        val emailBucket = "email-verify:${SecureToken.hash(normalizedEmail)}"
        val ipBucket = IPBucketKey.resolve("email-verify", clientIP)
        rateLimitService.consume(emailBucket, EMAIL_VERIFY_EMAIL_LIMIT, EMAIL_VERIFY_EMAIL_WINDOW)
        rateLimitService.consume(ipBucket, EMAIL_VERIFY_IP_LIMIT, EMAIL_VERIFY_IP_WINDOW)

        val member = memberService.findCredentialsByEmailOrNull(normalizedEmail) ?: return
        if (member.emailVerified) return

        // 같은 키의 토큰이 아직 쓸 수 있으면 받은 메일의 링크가 유효하니 다시 보내지 않는다. 만료·사용된 뒤에는 응답이 끊긴 탭에서
        // 나중에 다시 요청한 경우라 메일이 가야 한다 - 키는 이미 옛 토큰이 쓰고 있어 새 토큰에는 싣지 않는다.
        val existing = memberActionTokenRepository.findByMemberIdAndIdempotencyKey(member.id, idempotencyKey)

        if (existing?.isActive(Instant.now()) == true) {
            return
        }

        sendVerificationEmail(member.id, member.email, idempotencyKey.takeIf { existing == null })
    }

    @Transactional
    fun confirmEmailVerification(rawToken: String) {
        val token =
            memberActionTokenRepository.findByTokenHash(SecureToken.hash(rawToken))
                ?.takeIf { it.purpose == MemberActionTokenPurpose.EMAIL_VERIFY }
                ?: throw InvalidActionTokenException("Invalid or expired token")

        val consumed = memberActionTokenRepository.consumeIfActive(token.id, Instant.now())
        if (consumed == 0) {
            throw InvalidActionTokenException("Invalid or expired token")
        }

        memberService.markEmailVerified(token.memberId)
    }

    private fun sendVerificationEmail(memberId: UUID, email: String, idempotencyKey: UUID? = null) {
        val raw = SecureToken.generate()
        memberActionTokenRepository.save(
            TableMemberActionToken(
                memberId = memberId,
                purpose = MemberActionTokenPurpose.EMAIL_VERIFY,
                tokenHash = SecureToken.hash(raw),
                expiresAt = Instant.now().plus(EMAIL_VERIFY_TOKEN_VALIDITY),
                idempotencyKey = idempotencyKey,
            ),
        )

        // 경로는 FE 라우트(FE src/shared/config/route-paths.ts의 AUTH.VERIFY_EMAIL)와 같아야 한다
        val link = "$frontendUrl/auth/verify-email?token=$raw"
        // 메일은 토큰이 커밋된 뒤에 보낸다 - 같은 트랜잭션 안에서 먼저 보내면 커밋이 실패했을 때(예: 동시 가입으로 회원
        // INSERT가 막힘) DB에 없는 토큰의 링크가 이미 나가 있다. MailClient는 실패해도 로그만 남겨 커밋 뒤 예외가 새지
        // 않는다(CommentImageService의 이미지 삭제와 같은 방식, docs/plans/2026-10-25-be-architecture-audit.md PR5).
        TransactionCallbacks.afterCommit {
            mailClient.send(
                email,
                "이메일 인증 안내",
                "<p>아래 링크를 눌러 이메일 인증을 완료해주세요. 24시간 동안 유효합니다.</p><p><a href=\"$link\">$link</a></p>",
            )
        }
    }

    @Transactional
    fun login(request: LoginRequest, clientIP: String?): AuthResult {
        requireLoginFailuresNotExceeded(clientIP)
        val attempt = passwordAttemptLimiter.consumeLogin(request.email)

        val member = memberService.findCredentialsByEmailOrNull(request.email)
        if (member == null) {
            hasMatchingPassword(request.password, null)
            recordLoginFailure(clientIP)
            logLoginFailure(null, clientIP, attempt)
            throw PasswordAttemptLimiter.wrongPassword(attempt, "Invalid email or password")
        }

        if (!isCurrentPassword(request.password, member)) {
            recordLoginFailure(clientIP)
            logLoginFailure(member.id, clientIP, attempt)

            // 비밀번호를 공개한 공유 계정(데모)은 계정 잠금을 걸지 않는다 - 누구나 아는 비밀번호라 잠그면 방문자만 막힌다.
            // IP 버킷은 그대로 기록해 한 IP의 반복 대입은 계속 막는다(MemberRole.sharedCredentials).
            if (member.role.sharedCredentials) {
                passwordAttemptLimiter.clearLogin(request.email)
                throw InvalidCredentialsException("Invalid email or password")
            }

            throw PasswordAttemptLimiter.wrongPassword(attempt, "Invalid email or password")
        }

        passwordAttemptLimiter.clearLogin(request.email)

        // 비밀번호가 일치한 뒤에만 유예 상태를 확인한다 - 먼저 확인하면 "이 이메일이 탈퇴
        // 유예 중"이라는 사실이 비밀번호 없이도 외부에 드러난다. cancelPendingDeletion은
        // 유예 중이 아니었으면 그냥 0행 업데이트로 끝나 false를 반환한다(정상 로그인).
        // false인데 member.deletionRequestedAt이 채워져 있다면, 이 회원을 읽은 뒤 잠그기
        // 전에 다른 로그인이 먼저 탈퇴를 취소한 것이다 - 실패 기록 없이 로그인 실패로
        // 처리한다(다시 로그인하면 된다, docs/ACCOUNT-DELETION.md §11). 퍼지가 먼저 끝난
        // 회원은 여기 오지 않는다 - 퍼지가 비밀번호를 바꿔 위의 isCurrentPassword에서
        // 걸린다.
        val deletionCancelled = memberService.cancelPendingDeletion(member.id)
        if (!deletionCancelled && member.deletionRequestedAt != null) {
            throw InvalidCredentialsException("Invalid email or password")
        }

        val session = memberSessionService.createSession(member.id)
        logger.info("[Login] 성공 - memberId: {}, ip: {}", member.id, clientIP)

        return AuthResult(session.accessToken, session.refreshToken, session.refreshExpiresInSeconds, deletionCancelled)
    }

    /** 한 IP에서 로그인을 너무 많이 틀렸으면 던진다. 일반 로그인과 관리자 로그인을 합쳐서 센다 - 따로 세면 한 IP가 두 배로 시도한다. */
    fun requireLoginFailuresNotExceeded(clientIP: String?) {
        rateLimitService.requireNotExceeded(loginFailIPBucket(clientIP), LOGIN_FAIL_IP_LIMIT, LOGIN_FAIL_IP_WINDOW)
    }

    @Transactional
    fun recordLoginFailure(clientIP: String?) {
        rateLimitService.recordHit(loginFailIPBucket(clientIP), LOGIN_FAIL_IP_WINDOW)
    }

    // 입력한 이메일은 적지 않는다. 이미 잠긴 뒤의 시도는 여기 오지 않고 GlobalExceptionHandler가 [Denied]로 남긴다
    private fun logLoginFailure(memberId: UUID?, clientIP: String?, attempt: Int) {
        logger.warn("[Login] 실패 - memberId: {}, ip: {}, attempt: {}", memberId, clientIP, attempt)
    }

    /**
     * [member]의 비밀번호가 맞는지. 회원이 없어도 대조는 한다 - 건너뛰면 없는 이메일만 응답이 빨라 가입 여부가 드러난다.
     */
    fun hasMatchingPassword(rawPassword: String, member: MemberCredentials?): Boolean {
        val matched = passwordEncoder.matches(rawPassword, member?.encodedPassword ?: absentMemberPassword)

        return matched && member != null
    }

    private fun loginFailIPBucket(clientIP: String?): String? = IPBucketKey.resolve("login-fail", clientIP)

    // 회전(재사용 탐지 포함)은 MemberSessionService.rotate가 전담한다 - 실패 시
    // InvalidTokenException을 직접 던지므로 여기서 다시 감쌀 필요가 없다.
    @Transactional
    fun refresh(refreshToken: String, accessTokenHint: String? = null): AuthResult {
        val session = memberSessionService.rotate(refreshToken, accessTokenHint)
        return AuthResult(session.accessToken, session.refreshToken, session.refreshExpiresInSeconds)
    }

    // refreshToken이 없거나(쿠키 미전송) 이미 무효해도 조용히 넘어간다 - 로그아웃은
    // "이 세션이 더 이상 못 쓰이게" 하는 게 목적이지, 세션이 이미 없다고 에러를 낼 이유가 없다.
    @Transactional
    fun logout(refreshToken: String?, clientIP: String?) {
        val memberId = memberSessionService.revokeByRefreshToken(refreshToken) ?: return
        logger.info("[Login] 로그아웃 - memberId: {}, ip: {}", memberId, clientIP)
    }

    @Transactional
    fun logoutAll(userId: UUID, clientIP: String?) {
        memberSessionService.revokeAllForMember(userId)
        logger.info("[Login] 모든 기기 로그아웃 - memberId: {}, ip: {}", userId, clientIP)
    }

    // 성공하면 모든 세션(이 기기 포함)을 폐기한 뒤 이 기기에만 새 세션을 발급한다 - 다른
    // 기기는 재로그인이 필요해진다(비밀번호가 유출됐을 가능성에 대비한 의도된 동작).
    @Transactional
    fun changePassword(id: UUID, request: ChangePasswordRequest): AuthResult {
        val member = memberService.getCredentials(id)

        // 횟수를 세기 전에 본다 - 현재 비밀번호와 상관없는 거절이 실패로 세지지 않는다
        PasswordStrengthPolicy.validate(request.newPassword, member.email)

        val attempt = passwordAttemptLimiter.consumeConfirmation(id)

        // 느린 계산이라 회원을 잠그기 전에 끝낸다
        val newEncodedPassword = passwordEncoder.encode(request.newPassword)!!

        if (!isCurrentPassword(request.currentPassword, member)) {
            throw PasswordAttemptLimiter.wrongPassword(attempt, "Current password is incorrect")
        }

        passwordAttemptLimiter.clearConfirmation(id)

        memberService.changePassword(id, newEncodedPassword)
        memberSessionService.revokeAllForMember(id)
        val session = memberSessionService.createSession(id)
        return AuthResult(session.accessToken, session.refreshToken, session.refreshExpiresInSeconds)
    }

    // 대조하는 동안 비밀번호가 바뀌었으면 옛 비밀번호다 - 틀린 것과 똑같이 다룬다. 통과하면 이 트랜잭션이 회원을 잠근 채로 이어진다
    private fun isCurrentPassword(rawPassword: String, member: MemberCredentials): Boolean {
        if (!hasMatchingPassword(rawPassword, member)) {
            return false
        }

        return memberService.holdSessionsIfPasswordUnchanged(member.id, member.encodedPassword)
    }

    fun checkEmailAvailability(email: String): EmailAvailabilityResponse = EmailAvailabilityResponse(memberService.isEmailAvailable(email))
}
