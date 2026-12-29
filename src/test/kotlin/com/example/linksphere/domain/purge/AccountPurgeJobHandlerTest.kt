package com.example.linksphere.domain.purge

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.member.AccountPurgeService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.moderation.ContentHideService
import com.example.linksphere.domain.moderation.ReportService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import tools.jackson.databind.node.JsonNodeFactory

class AccountPurgeJobHandlerTest {

    // 하나라도 빠지면 예외 없이 개인정보가 쌓인다(docs/DATA-PROTECTION.md)
    @Test
    fun `탈퇴 계정, 끝난 한도 기록, 오래된 비밀번호 실패 기록, 오래된 알림, 지난 링크 미리보기, 지난 신고와 숨긴 기록과 접속 기록을 모두 정리한다`() {
        val accountPurgeService = mock(AccountPurgeService::class.java)
        val rateLimitService = mock(RateLimitService::class.java)
        val passwordAttemptLimiter = mock(PasswordAttemptLimiter::class.java)
        val notificationService = mock(NotificationService::class.java)
        val linkPreviewService = mock(LinkPreviewService::class.java)
        val reportService = mock(ReportService::class.java)
        val contentHideService = mock(ContentHideService::class.java)
        val adminAccessLogService = mock(AdminAccessLogService::class.java)

        AccountPurgeJobHandler(
            accountPurgeService,
            rateLimitService,
            passwordAttemptLimiter,
            notificationService,
            linkPreviewService,
            reportService,
            contentHideService,
            adminAccessLogService,
        ).handle(JsonNodeFactory.instance.objectNode())

        // 기준 시각이 기본 인자(Instant.now())라 값으로 확인하지 못한다. 부른 적이 있는지만 본다
        listOf(
            accountPurgeService,
            rateLimitService,
            passwordAttemptLimiter,
            notificationService,
            linkPreviewService,
            reportService,
            contentHideService,
            adminAccessLogService,
        ).forEach { target ->
            assertTrue(mockingDetails(target).invocations.any { it.method.name.startsWith("purgeExpired") }, target.toString())
        }
    }
}
