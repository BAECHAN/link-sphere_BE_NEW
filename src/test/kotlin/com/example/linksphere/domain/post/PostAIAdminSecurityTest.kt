package com.example.linksphere.domain.post

import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionSite
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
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

/** 관리자 API 두 개를 관리자만 쓸 수 있는지 실제 보안 체인으로 본다(AccountPermissionSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [PostAIAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class PostAIAdminSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var postAIAdminService: PostAIAdminService

    private val memberId = UUID.randomUUID()
    private val postId = UUID.randomUUID()

    @Test
    fun `관리자는 목록을 보고 다시 맡길 수 있다`() {
        tokenFor(MemberRole.ADMIN)
        `when`(postAIAdminService.getStatusesByCursor(memberId, PostAIAdminStatus.FAILED, null, 10))
            .thenReturn(PostAIStatusPageResponse(emptyList(), counts = PostAIStatusCounts(3, 2, 1, 0)))
        `when`(postAIAdminService.retry(memberId, listOf(postId))).thenReturn(PostAIRetryResponse(listOf(postId), emptyList()))

        mockMvc.perform(statusRequest("FAILED").header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.counts.failed").value(3))
        mockMvc.perform(retryRequest(listOf(postId)).header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.requestedIds[0]").value(postId.toString()))
    }

    @ParameterizedTest
    @EnumSource(MemberRole::class, names = ["ADMIN"], mode = EnumSource.Mode.EXCLUDE)
    fun `관리자가 아닌 역할은 서비스에 닿기 전에 403 ACCESS_DENIED`(role: MemberRole) {
        tokenFor(role)

        listOf(statusRequest("FAILED"), retryRequest(listOf(postId))).forEach { request ->
            mockMvc.perform(request.header("X-Access-Token", "token"))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
        }

        verifyNoInteractions(postAIAdminService)
    }

    @Test
    fun `관리자여도 일반 사이트에서 만든 로그인이면 403 ACCESS_DENIED`() {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), MemberRole.ADMIN, SessionSite.MEMBER))

        listOf(statusRequest("FAILED"), retryRequest(listOf(postId))).forEach { request ->
            mockMvc.perform(request.header("X-Access-Token", "token"))
                .andExpect(status().isForbidden)
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
        }

        verifyNoInteractions(postAIAdminService)
    }

    @Test
    fun `로그인하지 않으면 401`() {
        listOf(statusRequest("FAILED"), retryRequest(listOf(postId))).forEach { request ->
            mockMvc.perform(request).andExpect(status().isUnauthorized)
        }

        verifyNoInteractions(postAIAdminService)
    }

    @Test
    fun `다시 맡길 글이 없거나 10개를 넘거나 상태가 모르는 값이면 400`() {
        tokenFor(MemberRole.ADMIN)

        listOf(retryRequest(emptyList()), retryRequest(List(11) { UUID.randomUUID() }), statusRequest("COMPLETED")).forEach { request ->
            mockMvc.perform(request.header("X-Access-Token", "token")).andExpect(status().isBadRequest)
        }

        verifyNoInteractions(postAIAdminService)
    }

    private fun tokenFor(role: MemberRole) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, SessionSite.ADMIN))
    }

    private fun statusRequest(status: String): MockHttpServletRequestBuilder = get("/admin/post/ai-status").param("status", status)

    private fun retryRequest(postIds: List<UUID>): MockHttpServletRequestBuilder = post("/admin/post/ai-analysis")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""{"postIds":[${postIds.joinToString(",") { "\"$it\"" }}]}""")
}
