package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionSite
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.PostNotFoundException
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.mockito.Mockito.doThrow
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/** 숨기고 되돌리고 완전히 지우는 일을 관리자만 할 수 있는지, 실패가 어떤 code로 나가는지 실제 보안 체인으로 본다(FeedAdminSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [ContentHideAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class ContentHideAdminSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var contentHideService: ContentHideService

    private val memberId = UUID.randomUUID()
    private val targetId = UUID.randomUUID()

    private fun requests(): List<MockHttpServletRequestBuilder> = listOf(
        put("/admin/post/$targetId/hide").json("""{"reason":"SPAM","note":"광고 링크"}"""),
        delete("/admin/post/$targetId/hide"),
        put("/admin/comment/$targetId/hide").json("""{"reason":"ABUSE"}"""),
        delete("/admin/comment/$targetId/hide"),
        delete("/admin/post/$targetId"),
        delete("/admin/comment/$targetId"),
    )

    @Test
    fun `관리자는 글과 댓글을 숨기고 되돌리고 완전히 지울 수 있다`() {
        tokenFor(MemberRole.ADMIN)

        requests().forEach { mockMvc.perform(it.header("X-Access-Token", "token")).andExpect(status().isOk) }

        verify(contentHideService).hide(memberId, ModerationTarget.POST, targetId, ContentHideRequest(HideReason.SPAM, "광고 링크"))
        verify(contentHideService).restore(memberId, ModerationTarget.POST, targetId)
        verify(contentHideService).hide(memberId, ModerationTarget.COMMENT, targetId, ContentHideRequest(HideReason.ABUSE))
        verify(contentHideService).restore(memberId, ModerationTarget.COMMENT, targetId)
        verify(contentHideService).delete(memberId, ModerationTarget.POST, targetId)
        verify(contentHideService).delete(memberId, ModerationTarget.COMMENT, targetId)
    }

    @ParameterizedTest
    @EnumSource(MemberRole::class, names = ["ADMIN"], mode = EnumSource.Mode.EXCLUDE)
    fun `관리자가 아닌 역할은 서비스에 닿기 전에 403 ACCESS_DENIED`(role: MemberRole) {
        tokenFor(role)

        requests().forEach { expectDenied(it) }
    }

    @Test
    fun `관리자여도 일반 사이트에서 만든 로그인이면 403 ACCESS_DENIED`() {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), MemberRole.ADMIN, SessionSite.MEMBER))

        requests().forEach { expectDenied(it) }
    }

    @Test
    fun `로그인하지 않으면 401`() {
        requests().forEach { mockMvc.perform(it).andExpect(status().isUnauthorized) }

        verifyNoInteractions(contentHideService)
    }

    @Test
    fun `이유가 없거나 모르는 값이거나 메모가 너무 길면 서비스에 닿기 전에 400`() {
        tokenFor(MemberRole.ADMIN)
        val bodies =
            mapOf(
                "{}" to "INVALID_REQUEST_BODY",
                """{"reason":"NONCONSENSUAL_IMAGE"}""" to "INVALID_REQUEST_BODY",
                """{"reason":"SPAM","note":"${"가".repeat(501)}"}""" to "INVALID_INPUT",
            )

        listOf("/admin/post/$targetId/hide", "/admin/comment/$targetId/hide").forEach { path ->
            bodies.forEach { (body, code) ->
                mockMvc.perform(put(path).json(body).header("X-Access-Token", "token"))
                    .andExpect(status().isBadRequest)
                    .andExpect(jsonPath("$.code").value(code))
            }
        }

        verifyNoInteractions(contentHideService)
    }

    @Test
    fun `대상이 없으면 404로 답한다`() {
        tokenFor(MemberRole.ADMIN)
        doThrow(PostNotFoundException(targetId)).`when`(contentHideService).restore(memberId, ModerationTarget.POST, targetId)
        doThrow(CommentNotFoundException(targetId)).`when`(contentHideService).restore(memberId, ModerationTarget.COMMENT, targetId)

        mapOf("post" to "POST_NOT_FOUND", "comment" to "COMMENT_NOT_FOUND").forEach { (type, code) ->
            mockMvc.perform(delete("/admin/$type/$targetId/hide").header("X-Access-Token", "token"))
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.code").value(code))
        }
    }

    private fun expectDenied(request: MockHttpServletRequestBuilder) {
        mockMvc.perform(request.header("X-Access-Token", "token"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))

        verifyNoInteractions(contentHideService)
    }

    private fun tokenFor(role: MemberRole) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, SessionSite.ADMIN))
    }

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)
}
