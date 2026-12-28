package com.example.linksphere.domain.admin

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 고시는 접속 기록을 1년 이상 두라고 한다(개인정보의 안전성 확보조치 기준 8조). 윤년에도 1년이 되도록 하루를 더한다
private val RETENTION = Duration.ofDays(366)

/** 관리자 사이트에 누가 언제 어디서 들어와 신고 화면을 열었는지 남긴다. 로그인과 조회는 auth와 moderation이 맡고 여기에는 기록만 맡긴다. */
@Service
@Transactional(readOnly = true)
class AdminAccessLogService(private val adminAccessLogRepository: AdminAccessLogRepository) {

    /** 부르는 쪽의 트랜잭션에 합류한다 - 로그인이 취소되면 기록도 남지 않는다. */
    @Transactional
    fun recordLogin(memberId: UUID, clientIP: String?) {
        save(AdminAccessType.LOGIN, memberId, clientIP)
    }

    /**
     * 부르는 쪽이 예외를 던져 트랜잭션이 취소돼도 남도록 따로 커밋한다(PasswordAttemptLimiter와 같은 이유).
     *
     * @param memberId 시도한 이메일의 회원. 관리자가 아닐 수 있고, 회원이 없는 이메일이면 null이다 - 입력한 이메일은 남기지 않는다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun recordLoginFailure(memberId: UUID?, clientIP: String?) {
        save(AdminAccessType.LOGIN_FAILED, memberId, clientIP)
    }

    @Transactional
    fun recordLogout(memberId: UUID, clientIP: String?) {
        save(AdminAccessType.LOGOUT, memberId, clientIP)
    }

    @Transactional
    fun recordPasskeyRegistration(memberId: UUID, clientIP: String?) {
        save(AdminAccessType.PASSKEY_REGISTERED, memberId, clientIP)
    }

    @Transactional
    fun recordRecovery(memberId: UUID, clientIP: String?) {
        save(AdminAccessType.RECOVERY_CODE_USED, memberId, clientIP)
    }

    /** 신고 화면을 연 것. 누가 무엇을 신고했는지 보이는 화면이라 남긴다. */
    @Transactional
    fun recordReportView(memberId: UUID, clientIP: String?) {
        save(AdminAccessType.REPORT_VIEW, memberId, clientIP)
    }

    @Transactional
    fun purgeExpired(now: Instant = Instant.now()) {
        adminAccessLogRepository.deleteByCreatedAtBefore(now.minus(RETENTION))
    }

    private fun save(event: AdminAccessType, memberId: UUID?, clientIP: String?) {
        adminAccessLogRepository.save(TableAdminAccessLog(event = event, memberId = memberId, clientIP = clientIP, createdAt = Instant.now()))
    }
}
