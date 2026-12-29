package com.example.linksphere.domain.purge

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.member.AccountPurgeService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.moderation.ContentHideService
import com.example.linksphere.domain.moderation.ReportService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.global.job.JobHandler
import com.example.linksphere.global.ratelimit.RateLimitService
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode

// EventBridge cron(4일마다, link-sphere-feed-crawl 룰을 feed-crawl과 공유)이 직접
// 호출하는 진입점 - 탈퇴 유예 14일이 지난 계정을 익명화하고, 끝난 레이트리밋 창의 행, 오래된 비밀번호 실패 기록, 90일 지난 알림,
// 하루 지난 링크 미리보기, 보관 기간이 지난 신고와 숨긴 기록과 관리자 접속 기록을 지운다.
// 회원 한 명이 실패해도 나머지는 계속 처리하므로(AccountPurgeService 내부의 runCatching)
// 여기서 별도 예외 처리는 필요 없다. 행 삭제가 실패하면 잡 오류로 드러나고, 다시 돌아도 결과가 같다.
// 여러 기능을 부르기만 하므로 아무도 참조하지 않는 패키지에 둔다 - auth에 두면 auth → moderation → comment → … → auth로 패키지가 돈다.
@Component
class AccountPurgeJobHandler(
    private val accountPurgeService: AccountPurgeService,
    private val rateLimitService: RateLimitService,
    private val passwordAttemptLimiter: PasswordAttemptLimiter,
    private val notificationService: NotificationService,
    private val linkPreviewService: LinkPreviewService,
    private val reportService: ReportService,
    private val contentHideService: ContentHideService,
    private val adminAccessLogService: AdminAccessLogService,
) : JobHandler {

    override val jobName = JOB_NAME

    override fun handle(job: JsonNode) {
        accountPurgeService.purgeExpired()
        rateLimitService.purgeExpired()
        passwordAttemptLimiter.purgeExpired()
        notificationService.purgeExpired()
        linkPreviewService.purgeExpired()
        reportService.purgeExpired()
        contentHideService.purgeExpired()
        adminAccessLogService.purgeExpired()
    }

    companion object {
        const val JOB_NAME = "account-purge"
    }
}
