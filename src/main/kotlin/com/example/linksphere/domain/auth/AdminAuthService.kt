package com.example.linksphere.domain.auth

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.member.MemberCredentials
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.global.common.TransactionCallbacks
import com.example.linksphere.global.exception.InvalidActionTokenException
import com.example.linksphere.global.exception.InvalidPasskeyException
import com.example.linksphere.global.exception.InvalidRecoveryCodeException
import com.example.linksphere.infra.mail.MailClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * 관리자 사이트의 로그인. 회원과 비밀번호는 일반 사이트와 같고, 로그인은 따로 만든다(SessionSite.ADMIN). 허용한 주소에서 비밀번호를 맞힌 뒤
 * 패스키까지 확인해야 로그인된다(docs/plans/2026-12-28-admin-passkey-login.md).
 *
 * 관리자가 아닌 회원은 비밀번호가 맞아도 틀린 것과 똑같이 실패한다 - 상태·코드·문구·횟수·잠금이 하나라도 다르면 그 비밀번호가 맞다는
 * 사실이 드러난다(docs/plans/2026-12-23-admin-login.md).
 */
@Service
@Transactional(readOnly = true)
class AdminAuthService(
    private val authService: AuthService,
    private val memberService: MemberService,
    private val memberSessionService: MemberSessionService,
    private val passwordAttemptLimiter: PasswordAttemptLimiter,
    private val adminAccessLogService: AdminAccessLogService,
    private val adminNetworkValidator: AdminNetworkValidator,
    private val adminPasskeyService: AdminPasskeyService,
    private val mailClient: MailClient,
    @Value("\${app.frontend.url:}") private val frontendUrl: String,
) {

    private val logger = LoggerFactory.getLogger(AdminAuthService::class.java)

    /** 비밀번호만 확인한다. 로그인은 돌려준 단계(패스키 확인이나 등록)를 마쳐야 만들어진다. */
    @Transactional
    fun login(request: LoginRequest, clientIP: String?): AdminLoginStepResponse {
        // 비밀번호를 보기 전에 막는다 - 허용하지 않은 주소에서 틀린 횟수를 올려 관리자를 잠글 수 없다
        adminNetworkValidator.requireAllowed(clientIP)
        authService.requireLoginFailuresNotExceeded(clientIP)
        val attempt = passwordAttemptLimiter.consumeAdminLogin(request.email)

        val member = memberService.findCredentialsByEmailOrNull(request.email)

        // 비밀번호를 먼저 대조한다 - 역할을 먼저 보면 관리자가 아닌 이메일만 응답이 빨라진다
        if (!authService.hasMatchingPassword(request.password, member) || member == null || !canLogin(member)) {
            authService.recordLoginFailure(clientIP)
            adminAccessLogService.recordLoginFailure(member?.id, clientIP)
            throw PasswordAttemptLimiter.wrongPassword(attempt, "Invalid email or password")
        }

        passwordAttemptLimiter.clearAdminLogin(request.email)

        // 패스키를 끝내야 admin_access_logs에 로그인이 남는다 - 이 줄만 있고 로그인이 없으면 비밀번호만 아는 사람의 시도일 수 있다
        logger.info("[AdminLogin] 비밀번호 통과, 패스키 대기 - memberId: {}, ip: {}", member.id, clientIP)

        return adminPasskeyService.issueStep(member)
    }

    @Transactional
    fun verifyPasskey(request: AdminPasskeyRequest, clientIP: String?): IssuedSession {
        val member = resumeLogin(request.token, MemberActionTokenPurpose.ADMIN_VERIFY, clientIP)

        if (!adminPasskeyService.verify(member.id, request.token, request.credential)) {
            adminAccessLogService.recordLoginFailure(member.id, clientIP)
            throw InvalidPasskeyException()
        }

        return completeLogin(member, clientIP)
    }

    @Transactional
    fun registerPasskey(request: AdminPasskeyRequest, clientIP: String?): AdminPasskeyRegistration {
        val member = resumeLogin(request.token, MemberActionTokenPurpose.ADMIN_REGISTER, clientIP)
        val recoveryCode = adminPasskeyService.register(member.id, request.token, request.credential)

        if (recoveryCode == null) {
            adminAccessLogService.recordLoginFailure(member.id, clientIP)
            throw InvalidPasskeyException()
        }

        adminAccessLogService.recordPasskeyRegistration(member.id, clientIP)

        return AdminPasskeyRegistration(completeLogin(member, clientIP), recoveryCode)
    }

    /** 복구 코드로 예전 패스키를 지우고 등록 단계로 보낸다. 잃어버린 기기에 열려 있던 관리자 로그인도 끊는다. */
    @Transactional
    fun recover(request: AdminRecoveryRequest, clientIP: String?): AdminLoginStepResponse {
        val member = resumeLogin(request.token, MemberActionTokenPurpose.ADMIN_VERIFY, clientIP)
        val step = adminPasskeyService.recover(member, request.recoveryCode)

        if (step == null) {
            adminAccessLogService.recordLoginFailure(member.id, clientIP)
            throw InvalidRecoveryCodeException()
        }

        memberSessionService.revokeAllForMemberOnSite(member.id, SessionSite.ADMIN)
        adminAccessLogService.recordRecovery(member.id, clientIP)
        sendAlert(member, clientIP, "관리자 복구 코드를 사용했어요", "복구 코드를 사용해 등록한 패스키를 지웠어요.")

        return step
    }

    @Transactional
    fun refresh(refreshToken: String, accessTokenHint: String?, clientIP: String?): IssuedSession {
        adminNetworkValidator.requireAllowed(clientIP)

        return memberSessionService.rotate(refreshToken, accessTokenHint, SessionSite.ADMIN)
    }

    @Transactional
    fun logout(refreshToken: String?, clientIP: String?) {
        val memberId = memberSessionService.revokeByRefreshToken(refreshToken, SessionSite.ADMIN) ?: return
        adminAccessLogService.recordLogout(memberId, clientIP)
    }

    // 비밀번호를 맞힌 뒤에 역할을 거두거나 탈퇴를 신청했을 수 있어, 회원을 잠근 뒤 다시 본다
    private fun resumeLogin(token: String, purpose: String, clientIP: String?): MemberCredentials {
        adminNetworkValidator.requireAllowed(clientIP)

        val member = adminPasskeyService.consumeToken(token, purpose)

        if (member.role != SessionSite.ADMIN.requiredRole || member.deletionRequestedAt != null) {
            throw InvalidActionTokenException("Invalid or expired token")
        }

        return member
    }

    private fun completeLogin(member: MemberCredentials, clientIP: String?): IssuedSession {
        adminAccessLogService.recordLogin(member.id, clientIP)
        sendAlert(member, clientIP, "관리자 사이트에 로그인했어요", "관리자 사이트에 로그인했어요.")

        return memberSessionService.createSession(member.id, SessionSite.ADMIN)
    }

    // 경로는 FE 라우트(FE src/shared/config/route-paths.ts의 AUTH.FORGOT_PASSWORD)와 같아야 한다
    private fun sendAlert(member: MemberCredentials, clientIP: String?, subject: String, summary: String) {
        val time = ZonedDateTime.now(SEOUL).format(TIME_FORMAT)
        val link = "$frontendUrl/auth/forgot-password"

        TransactionCallbacks.afterCommit {
            mailClient.send(
                member.email,
                subject,
                "<p>$summary</p><p>시각: $time (한국 시간)<br>인터넷 주소: ${clientIP ?: "알 수 없음"}</p>" +
                    "<p>본인이 아니라면 바로 비밀번호를 새로 정해 주세요. 로그인한 기기가 모두 로그아웃돼요.</p><p><a href=\"$link\">$link</a></p>",
            )
        }
    }

    // 일반 사이트는 로그인하면 탈퇴 신청이 취소된다. 여기서는 취소를 알리지 않으므로 신청을 그대로 두고 로그인을 막는다. 신청은 회원을
    // 잠근 뒤에 본다 - 먼저 읽은 값으로 보면 대조하는 동안 들어온 신청을 놓친다
    private fun canLogin(member: MemberCredentials): Boolean = member.role == SessionSite.ADMIN.requiredRole &&
        memberService.holdSessionsIfPasswordUnchanged(member.id, member.encodedPassword) &&
        !memberService.isDeletionRequested(member.id)

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
