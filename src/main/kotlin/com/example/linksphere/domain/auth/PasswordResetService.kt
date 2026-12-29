package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.EmailNormalizer
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.member.PasswordStrengthPolicy
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.common.TransactionCallbacks
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.ratelimit.IPBucketKey
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.mail.MailClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * 비밀번호 찾기 - 요청/확인 두 단계. 회원은 MemberService로만 읽고 바꾼다(TableMember·MemberRepository를 직접 쓰지 않는다).
 */
@Service
class PasswordResetService(
    private val memberService: MemberService,
    private val memberActionTokenRepository: MemberActionTokenRepository,
    private val memberSessionService: MemberSessionService,
    private val passwordEncoder: PasswordEncoder,
    private val mailClient: MailClient,
    private val rateLimitService: RateLimitService,
    private val passwordAttemptLimiter: PasswordAttemptLimiter,
    @Value("\${app.frontend.url:}") private val frontendUrl: String,
) {

    companion object {
        private val TOKEN_VALIDITY = Duration.ofHours(1)

        // 한 이메일함을 반복 스팸하는 것을 막는 축과, 한 IP가 여러 이메일을 훑는 것을
        // 막는 축 - AuthService의 signup/login 레이트리밋과 같은 이중 구조.
        private val REQUEST_EMAIL_WINDOW = Duration.ofHours(1)
        private const val REQUEST_EMAIL_LIMIT = 3
        private val REQUEST_IP_WINDOW = Duration.ofHours(1)
        private const val REQUEST_IP_LIMIT = 10
    }

    // 이메일이 존재하지 않아도 항상 같은 방식으로 조용히 끝난다(컨트롤러가 항상 200) -
    // 존재 여부를 응답 차이로 노출하지 않는다.
    @Transactional
    fun requestReset(email: String, clientIP: String?, idempotencyKey: UUID) {
        val normalizedEmail = EmailNormalizer.normalize(email)
        val emailBucket = "password-reset:${SecureToken.hash(normalizedEmail)}"
        val ipBucket = IPBucketKey.resolve("password-reset", clientIP)
        rateLimitService.consume(emailBucket, REQUEST_EMAIL_LIMIT, REQUEST_EMAIL_WINDOW)
        rateLimitService.consume(ipBucket, REQUEST_IP_LIMIT, REQUEST_IP_WINDOW)

        val member = memberService.findCredentialsByEmailOrNull(normalizedEmail) ?: return

        // 비밀번호를 공개한 공유 계정(데모)은 재설정 메일을 보내지 않는다 - 수신함이 없는 주소로 반복해 보내면 반송이 쌓여 SES
        // 발신 평판이 깎인다. 응답은 없는 이메일과 같다(MemberRole.sharedCredentials).
        if (member.role.sharedCredentials) {
            return
        }

        // 같은 키의 토큰이 아직 쓸 수 있으면 받은 메일의 링크가 유효하니 다시 보내지 않는다. 만료·사용된 뒤에는 응답이 끊긴 탭에서
        // 나중에 다시 요청한 경우라 메일이 가야 한다 - 키는 이미 옛 토큰이 쓰고 있어 새 토큰에는 싣지 않는다.
        val existing = memberActionTokenRepository.findByMemberIdAndIdempotencyKey(member.id, idempotencyKey)

        if (existing?.isActive(Instant.now()) == true) {
            return
        }

        val raw = SecureToken.generate()
        memberActionTokenRepository.save(
            TableMemberActionToken(
                memberId = member.id,
                purpose = MemberActionTokenPurpose.PASSWORD_RESET,
                tokenHash = SecureToken.hash(raw),
                expiresAt = Instant.now().plus(TOKEN_VALIDITY),
                idempotencyKey = idempotencyKey.takeIf { existing == null },
            ),
        )

        // 경로는 FE 라우트(FE src/shared/config/route-paths.ts의 AUTH.RESET_PASSWORD)와 같아야 한다
        val link = "$frontendUrl/auth/reset-password?token=$raw"
        // 메일은 토큰이 커밋된 뒤에 보낸다 - 같은 트랜잭션 안에서 먼저 보내면 커밋이 실패했을 때 DB에 없는 토큰의 링크가
        // 이미 나가 있다. MailClient는 실패해도 로그만 남겨 커밋 뒤 예외가 새지 않는다(AuthService.sendVerificationEmail,
        // CommentImageService의 이미지 삭제와 같은 방식, docs/plans/2026-10-25-be-architecture-audit.md PR5).
        TransactionCallbacks.afterCommit {
            mailClient.send(
                member.email,
                "비밀번호 재설정 안내",
                "<p>아래 링크에서 새 비밀번호를 설정해주세요. 1시간 동안 유효합니다.</p><p><a href=\"$link\">$link</a></p>",
            )
        }
    }

    @Transactional
    fun confirmReset(rawToken: String, newPassword: String) {
        val token =
            memberActionTokenRepository.findByTokenHash(SecureToken.hash(rawToken))
                ?.takeIf { it.purpose == MemberActionTokenPurpose.PASSWORD_RESET }
                ?: throw InvalidActionTokenException("Invalid or expired token")

        val consumed = memberActionTokenRepository.consumeIfActive(token.id, Instant.now())
        if (consumed == 0) {
            throw InvalidActionTokenException("Invalid or expired token")
        }

        val member = memberService.getCredentials(token.memberId)

        // 익명화(퍼지)가 끝난 뒤에는 막는다 - 막지 않으면 퍼지 전에 발급된 토큰으로
        // deleted-<id>@deleted.invalid 행에 알려진 비밀번호를 설정할 수 있게 된다. 탈퇴
        // 유예 중(deletionRequestedAt만 있고 deletedAt은 아직 없음)인 계정은 오히려 이
        // 경로로 비밀번호를 복구해 로그인하는 것이 정상 시나리오라 막지 않는다.
        if (member.deletedAt != null) {
            throw InvalidActionTokenException("Invalid or expired token")
        }

        // 던지면 이 트랜잭션이 취소돼 위에서 쓴 링크도 되돌아간다 - 비밀번호를 고쳐 같은 링크로 다시 할 수 있다
        PasswordStrengthPolicy.validate(newPassword, member.email)

        memberService.changePassword(token.memberId, passwordEncoder.encode(newPassword)!!)

        memberSessionService.revokeAllForMember(token.memberId)

        // 잠긴 계정의 주인이 들어올 길이다 - 메일함을 확인하고 새로 정했으므로 옛 비밀번호로 틀린 횟수를 더 세지 않는다
        passwordAttemptLimiter.clearLogin(member.email)
        passwordAttemptLimiter.clearAdminLogin(member.email)
        passwordAttemptLimiter.clearConfirmation(token.memberId)
    }
}
