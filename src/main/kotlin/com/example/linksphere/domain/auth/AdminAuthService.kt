package com.example.linksphere.domain.auth

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.member.MemberCredentials
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 관리자 사이트의 로그인. 회원과 비밀번호는 일반 사이트와 같고, 로그인은 따로 만든다(SessionSite.ADMIN).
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
) {

    @Transactional
    fun login(request: LoginRequest, clientIP: String?): IssuedSession {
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
        adminAccessLogService.recordLogin(member.id, clientIP)

        return memberSessionService.createSession(member.id, SessionSite.ADMIN)
    }

    @Transactional
    fun refresh(refreshToken: String, accessTokenHint: String?): IssuedSession = memberSessionService.rotate(refreshToken, accessTokenHint, SessionSite.ADMIN)

    @Transactional
    fun logout(refreshToken: String?, clientIP: String?) {
        val memberId = memberSessionService.revokeByRefreshToken(refreshToken, SessionSite.ADMIN) ?: return
        adminAccessLogService.recordLogout(memberId, clientIP)
    }

    // 일반 사이트는 로그인하면 탈퇴 신청이 취소된다. 여기서는 취소를 알리지 않으므로 신청을 그대로 두고 로그인을 막는다. 신청은 회원을
    // 잠근 뒤에 본다 - 먼저 읽은 값으로 보면 대조하는 동안 들어온 신청을 놓친다
    private fun canLogin(member: MemberCredentials): Boolean = member.role == SessionSite.ADMIN.requiredRole &&
        memberService.holdSessionsIfPasswordUnchanged(member.id, member.encodedPassword) &&
        !memberService.isDeletionRequested(member.id)
}
