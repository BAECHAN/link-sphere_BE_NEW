package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionSite
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.EmailNotVerifiedException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostHiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.exception.RateLimitExceededException
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.reset
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant
import java.util.UUID

/** 누가 신고하고 누가 신고 화면을 보는지, 본 기록이 남는지 실제 보안 체인으로 본다(ContentHideAdminSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [ReportController::class, ReportAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class ReportSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var reportService: ReportService

    @MockitoBean private lateinit var reportAdminService: ReportAdminService

    @MockitoBean private lateinit var adminAccessLogService: AdminAccessLogService

    private val memberId = UUID.randomUUID()
    private val targetId = UUID.randomUUID()

    private fun reportRequest(body: String = """{"targetType":"POST","targetId":"$targetId","reason":"SPAM"}""") = post("/report").json(body)

    private fun adminRequests(): List<MockHttpServletRequestBuilder> = listOf(
        get("/admin/report"),
        get("/admin/report/count"),
        post("/admin/report/dismissal").json("""{"reportIds":["$targetId"]}"""),
    )

    @Test
    fun `회원은 신고하고 처리 전인 내 신고를 볼 수 있다`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)
        `when`(reportService.getPendingReports(memberId)).thenReturn(PendingReportResponse(postIds = listOf(targetId), commentIds = emptyList()))

        perform(reportRequest("""{"targetType":"COMMENT","targetId":"$targetId","reason":"OTHER","detail":"설명"}""")).andExpect(status().isOk)
        perform(get("/report/pending")).andExpect(status().isOk).andExpect(jsonPath("$.data.postIds[0]").value(targetId.toString()))

        verify(reportService).reportAtAnyTime(ReportRequest(ModerationTarget.COMMENT, targetId, ReportReason.OTHER, "설명"))
    }

    // 비밀번호가 공개돼 있어 누구나 쓰는 계정이다
    @Test
    fun `데모 계정은 신고할 수 없다`() {
        loginAs(MemberRole.DEMO, SessionSite.MEMBER)

        perform(reportRequest()).andExpect(status().isForbidden).andExpect(jsonPath("$.code").value("ACCESS_DENIED"))

        verifyNoInteractions(reportService)
    }

    @Test
    fun `로그인하지 않으면 401`() {
        (adminRequests() + reportRequest() + get("/report/pending")).forEach { mockMvc.perform(it).andExpect(status().isUnauthorized) }

        verifyNoInteractions(reportService, reportAdminService, adminAccessLogService)
    }

    @Test
    fun `신고할 수 없는 까닭마다 정한 code로 답한다`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)
        val expected =
            mapOf(
                EmailNotVerifiedException("report content") to (403 to "EMAIL_NOT_VERIFIED"),
                PostNotFoundException(targetId) to (404 to "POST_NOT_FOUND"),
                CommentNotFoundException(targetId) to (404 to "COMMENT_NOT_FOUND"),
                PostHiddenException(targetId, forRights = false) to (404 to "POST_HIDDEN"),
                InvalidInputException("You cannot report your own content") to (400 to "INVALID_INPUT"),
                RateLimitExceededException("Daily report limit exceeded", 3600) to (429 to "RATE_LIMIT_EXCEEDED"),
            )

        expected.forEach { (exception, response) ->
            reset(reportService)
            doThrow(exception).`when`(reportService).reportAtAnyTime(ReportRequest(ModerationTarget.POST, targetId, ReportReason.SPAM))

            val result = perform(reportRequest()).andExpect(status().`is`(response.first)).andExpect(jsonPath("$.code").value(response.second))

            if (exception is RateLimitExceededException) {
                result.andExpect(header().string("Retry-After", "3600"))
            }
        }
    }

    @Test
    fun `신고에 빠진 값이나 모르는 값이 있거나 설명이 길면 서비스에 닿기 전에 400`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)

        mapOf(
            """{"targetId":"$targetId","reason":"SPAM"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"POST","targetId":"$targetId"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"MEMBER","targetId":"$targetId","reason":"SPAM"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"POST","targetId":"$targetId","reason":"BORING"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"POST","targetId":"$targetId","reason":"OTHER","detail":"${"가".repeat(501)}"}""" to "INVALID_INPUT",
        ).forEach { (body, code) -> perform(reportRequest(body)).andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value(code)) }

        verifyNoInteractions(reportService)
    }

    // 목록에는 누가 무엇을 신고했는지 보인다. 읽다가 실패해도 열려고 한 것은 남아야 해서 먼저 남긴다
    @Test
    fun `관리자가 목록을 열면 읽기 전에 접속 기록을 남기고, 수를 보거나 닫을 때는 남기지 않는다`() {
        loginAs(MemberRole.ADMIN, SessionSite.ADMIN)
        `when`(reportAdminService.getReports(memberId, ReportStatus.OPEN, 1, 10)).thenReturn(ReportPageResponse(content = emptyList(), totalCount = 0))
        `when`(reportAdminService.getCounts()).thenReturn(ReportCountResponse(openCount = 6, resolvedCount = 34, appealCount = 2))

        perform(get("/admin/report").header("CloudFront-Viewer-Address", "203.0.113.7:51234")).andExpect(status().isOk)

        inOrder(adminAccessLogService, reportAdminService).run {
            verify(adminAccessLogService).recordReportView(memberId, "203.0.113.7")
            verify(reportAdminService).getReports(memberId, ReportStatus.OPEN, 1, 10)
        }

        reset(adminAccessLogService)
        perform(get("/admin/report/count")).andExpect(status().isOk).andExpect(jsonPath("$.data.openCount").value(6)).andExpect(jsonPath("$.data.appealCount").value(2))
        perform(post("/admin/report/dismissal").json("""{"reportIds":["$targetId"]}""")).andExpect(status().isOk)
        verify(reportAdminService).dismiss(memberId, listOf(targetId))
        verifyNoInteractions(adminAccessLogService)
    }

    @ParameterizedTest
    @EnumSource(MemberRole::class, names = ["ADMIN"], mode = EnumSource.Mode.EXCLUDE)
    fun `관리자가 아닌 역할은 신고 화면을 열 수 없고 접속 기록도 남지 않는다`(role: MemberRole) {
        loginAs(role, SessionSite.ADMIN)

        expectAdminDenied()
    }

    @Test
    fun `관리자여도 일반 사이트에서 만든 로그인이면 신고 화면을 열 수 없다`() {
        loginAs(MemberRole.ADMIN, SessionSite.MEMBER)

        expectAdminDenied()
    }

    @Test
    fun `모르는 탭이거나 닫을 신고가 없거나 100개를 넘으면 400`() {
        loginAs(MemberRole.ADMIN, SessionSite.ADMIN)

        perform(get("/admin/report?status=DONE")).andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value("INVALID_PATH_VARIABLE"))
        listOf(0, 101).forEach { count ->
            val ids = List(count) { "\"${UUID.randomUUID()}\"" }.joinToString(",")
            perform(post("/admin/report/dismissal").json("""{"reportIds":[$ids]}""")).andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        }

        verifyNoInteractions(reportAdminService, adminAccessLogService)
    }

    // 시각은 서비스가 정하는 기본값이라 보지 않는다. 매처가 돌려주는 null을 non-null 인자에 넘기지 않는 방법은 FeedCrawlServiceTest와 같다
    private fun ReportService.reportAtAnyTime(request: ReportRequest) = report(eq(memberId) ?: memberId, eq(request) ?: request, any<Instant>() ?: Instant.EPOCH)

    private fun expectAdminDenied() {
        adminRequests().forEach { perform(it).andExpect(status().isForbidden).andExpect(jsonPath("$.code").value("ACCESS_DENIED")) }

        verifyNoInteractions(reportAdminService, adminAccessLogService)
    }

    private fun perform(request: MockHttpServletRequestBuilder) = mockMvc.perform(request.header("X-Access-Token", "token"))

    private fun loginAs(role: MemberRole, site: SessionSite) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, site))
    }

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)
}
