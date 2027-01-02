package com.example.linksphere.domain.purge

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.member.AccountPurgeService
import com.example.linksphere.domain.member.PasswordAttemptLimiter
import com.example.linksphere.domain.moderation.ContentHideService
import com.example.linksphere.domain.moderation.ReportService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_DEFAULTS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import tools.jackson.databind.node.JsonNodeFactory

class AccountPurgeJobHandlerTest {

    private var summary = AccountPurgeService.PurgeSummary(purged = 0, skipped = 0, failed = 0)

    // 기준 시각이 기본 인자(Instant.now())라 값으로 스텁하지 못한다. 어떤 시각으로 불러도 summary를 돌려준다
    private val accountPurgeService =
        mock(AccountPurgeService::class.java) { call ->
            if (call.method.name == "purgeExpired") summary else RETURNS_DEFAULTS.answer(call)
        }
    private val rateLimitService = mock(RateLimitService::class.java)
    private val passwordAttemptLimiter = mock(PasswordAttemptLimiter::class.java)
    private val notificationService = mock(NotificationService::class.java)
    private val linkPreviewService = mock(LinkPreviewService::class.java)
    private val reportService = mock(ReportService::class.java)
    private val contentHideService = mock(ContentHideService::class.java)
    private val adminAccessLogService = mock(AdminAccessLogService::class.java)
    private val memberSessionService = mock(MemberSessionService::class.java)

    private val handler =
        AccountPurgeJobHandler(
            accountPurgeService,
            rateLimitService,
            passwordAttemptLimiter,
            notificationService,
            linkPreviewService,
            reportService,
            contentHideService,
            adminAccessLogService,
            memberSessionService,
        )

    // 하나라도 빠지면 예외 없이 개인정보가 쌓인다(docs/DATA-PROTECTION.md)
    @Test
    fun `탈퇴 계정, 끝난 한도 기록, 오래된 비밀번호 실패 기록, 오래된 알림, 지난 링크 미리보기, 지난 신고와 숨긴 기록과 접속 기록과 로그인 세션을 모두 정리한다`() {
        handler.handle(JsonNodeFactory.instance.objectNode())

        assertEveryPurgeCalled()
    }

    // 예외로 끝나야 link-sphere-api-errors 알람이 운영자에게 메일을 보내고 Lambda가 다시 시도한다(docs/TRAFFIC-MANAGEMENT.md 8-2)
    @Test
    fun `회원 한 명이라도 영구 삭제에 실패하면 나머지를 모두 정리한 뒤 예외로 끝난다`() {
        summary = AccountPurgeService.PurgeSummary(purged = 2, skipped = 0, failed = 1)

        assertThrows(IllegalStateException::class.java) { handler.handle(JsonNodeFactory.instance.objectNode()) }

        assertEveryPurgeCalled()
    }

    // 유예 중에 로그인해 건너뛴 회원은 실패가 아니다
    @Test
    fun `지우거나 건너뛴 회원만 있으면 예외 없이 끝난다`() {
        summary = AccountPurgeService.PurgeSummary(purged = 2, skipped = 1, failed = 0)

        assertDoesNotThrow { handler.handle(JsonNodeFactory.instance.objectNode()) }
    }

    private fun assertEveryPurgeCalled() {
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
            memberSessionService,
        ).forEach { target ->
            assertTrue(mockingDetails(target).invocations.any { it.method.name.startsWith("purgeExpired") }, target.toString())
        }
    }
}
