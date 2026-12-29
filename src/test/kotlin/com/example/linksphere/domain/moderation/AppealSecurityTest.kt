package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionSite
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.AppealNotPendingException
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.ContentNotHiddenException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostNotFoundException
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/** 누가 다시 봐 달라고 하고 누가 답하는지, 요청을 본 기록이 남는지 실제 보안 체인으로 본다(ReportSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [AppealController::class, AppealAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class AppealSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var appealService: AppealService

    @MockitoBean private lateinit var adminAccessLogService: AdminAccessLogService

    private val memberId = UUID.randomUUID()
    private val targetId = UUID.randomUUID()
    private val hideId = UUID.randomUUID()

    private fun appealRequest(body: String = """{"targetType":"POST","targetId":"$targetId","message":"다시 봐 주세요"}""") = post("/appeal").json(body)

    private fun rejectRequest(body: String = """{"answer":"그대로 둘게요"}""") = post("/admin/appeal/$hideId/rejection").json(body)

    @Test
    fun `회원은 다시 봐 달라고 하고 내 상태를 볼 수 있다`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)
        `when`(appealService.getAppeals(memberId))
            .thenReturn(listOf(AppealStatusResponse(ModerationTarget.POST, targetId, HideReason.SPAM, appealedAt = null, answer = null)))

        perform(appealRequest("""{"targetType":"COMMENT","targetId":"$targetId","message":"욕이 아니에요"}""")).andExpect(status().isOk)
        perform(get("/appeal")).andExpect(status().isOk).andExpect(jsonPath("$.data[0].targetId").value(targetId.toString()))

        verify(appealService).appeal(memberId, AppealRequest(ModerationTarget.COMMENT, targetId, "욕이 아니에요"))
    }

    @Test
    fun `로그인하지 않으면 401`() {
        listOf(appealRequest(), get("/appeal"), get("/admin/appeal"), rejectRequest()).forEach { mockMvc.perform(it).andExpect(status().isUnauthorized) }

        verifyNoInteractions(appealService, adminAccessLogService)
    }

    @Test
    fun `보낼 수 없는 까닭마다 정한 code로 답한다`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)
        val expected =
            mapOf(
                PostNotFoundException(targetId) to (404 to "POST_NOT_FOUND"),
                CommentNotFoundException(targetId) to (404 to "COMMENT_NOT_FOUND"),
                ContentNotHiddenException(targetId) to (409 to "CONTENT_NOT_HIDDEN"),
                InvalidInputException("Message is required") to (400 to "INVALID_INPUT"),
            )

        expected.forEach { (exception, response) ->
            reset(appealService)
            doThrow(exception).`when`(appealService).appeal(memberId, AppealRequest(ModerationTarget.POST, targetId, "다시 봐 주세요"))

            perform(appealRequest()).andExpect(status().`is`(response.first)).andExpect(jsonPath("$.code").value(response.second))
        }
    }

    @Test
    fun `빠진 값이나 모르는 값이 있거나 500자를 넘으면 서비스에 닿기 전에 400`() {
        loginAs(MemberRole.USER, SessionSite.MEMBER)

        mapOf(
            """{"targetType":"POST","targetId":"$targetId"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"MEMBER","targetId":"$targetId","message":"왜요"}""" to "INVALID_REQUEST_BODY",
            """{"targetType":"POST","targetId":"$targetId","message":"${"가".repeat(501)}"}""" to "INVALID_INPUT",
        ).forEach { (body, code) -> perform(appealRequest(body)).andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value(code)) }

        verifyNoInteractions(appealService)
    }

    // 요청에는 글쓴이의 닉네임이 보인다. 신고 목록처럼 읽기 전에 남긴다
    @Test
    fun `관리자가 요청 목록을 열면 읽기 전에 접속 기록을 남기고, 답할 때는 남기지 않는다`() {
        loginAs(MemberRole.ADMIN, SessionSite.ADMIN)
        `when`(appealService.getPendingAppeals(memberId, 1, 10)).thenReturn(AppealPageResponse(content = emptyList(), totalCount = 0))

        perform(get("/admin/appeal").header("CloudFront-Viewer-Address", "203.0.113.7:51234")).andExpect(status().isOk)

        inOrder(adminAccessLogService, appealService).run {
            verify(adminAccessLogService).recordReportView(memberId, "203.0.113.7")
            verify(appealService).getPendingAppeals(memberId, 1, 10)
        }

        reset(adminAccessLogService)
        perform(rejectRequest()).andExpect(status().isOk)
        // 대상이 지워진 요청은 설명 없이 닫는다
        perform(rejectRequest("{}")).andExpect(status().isOk)
        verify(appealService).reject(memberId, hideId, AppealRejectRequest("그대로 둘게요"))
        verify(appealService).reject(memberId, hideId, AppealRejectRequest(null))
        verifyNoInteractions(adminAccessLogService)
    }

    @Test
    fun `이미 답한 요청이면 409, 설명이 500자를 넘으면 400`() {
        loginAs(MemberRole.ADMIN, SessionSite.ADMIN)
        doThrow(AppealNotPendingException(hideId)).`when`(appealService).reject(memberId, hideId, AppealRejectRequest("그대로 둘게요"))

        perform(rejectRequest()).andExpect(status().isConflict).andExpect(jsonPath("$.code").value("APPEAL_NOT_PENDING"))
        perform(rejectRequest("""{"answer":"${"가".repeat(501)}"}""")).andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
    }

    @ParameterizedTest
    @EnumSource(MemberRole::class, names = ["ADMIN"], mode = EnumSource.Mode.EXCLUDE)
    fun `관리자가 아닌 역할은 요청을 보거나 답할 수 없고 접속 기록도 남지 않는다`(role: MemberRole) {
        loginAs(role, SessionSite.ADMIN)

        expectAdminDenied()
    }

    @Test
    fun `관리자여도 일반 사이트에서 만든 로그인이면 요청을 보거나 답할 수 없다`() {
        loginAs(MemberRole.ADMIN, SessionSite.MEMBER)

        expectAdminDenied()
    }

    private fun expectAdminDenied() {
        listOf(get("/admin/appeal"), rejectRequest()).forEach { perform(it).andExpect(status().isForbidden).andExpect(jsonPath("$.code").value("ACCESS_DENIED")) }

        verifyNoInteractions(appealService, adminAccessLogService)
    }

    private fun perform(request: MockHttpServletRequestBuilder) = mockMvc.perform(request.header("X-Access-Token", "token"))

    private fun loginAs(role: MemberRole, site: SessionSite) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, site))
    }

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)
}
