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
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant
import java.util.UUID

/** 글 관리 목록을 관리자만 볼 수 있는지 실제 보안 체인으로 본다(PostAIAdminSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [PostAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class PostAdminSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var postAdminService: PostAdminService

    private val memberId = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val page =
        PostAdminPageResponse(emptyList(), totalCount = 7, counts = PostAdminStatusCounts(1, 2, 3, 4, 5, 6, 7, 8), openedAt = Instant.parse("2026-12-24T01:02:03.456789Z"))

    @Test
    fun `관리자는 상태 여러 개와 검색어와 쪽으로 읽고, ids를 주면 그 글들만 읽는다`() {
        tokenFor(MemberRole.ADMIN)
        `when`(postAdminService.getPosts(memberId, listOf(PostAdminStatus.FAILED, PostAdminStatus.STALLED), "검색", 2, 20)).thenReturn(page)
        `when`(postAdminService.getPosts(memberId, emptyList(), null, 1, 10)).thenReturn(page)
        `when`(postAdminService.getPostsByIds(memberId, listOf(postId))).thenReturn(page.copy(totalCount = 1))

        mockMvc.perform(request().param("status", "FAILED", "STALLED").param("query", "검색").param("page", "2").param("size", "20").header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.totalCount").value(7))
            .andExpect(jsonPath("$.data.counts.insufficientContent").value(7))
        mockMvc.perform(request().header("X-Access-Token", "token")).andExpect(status().isOk)
        mockMvc.perform(request().param("ids", postId.toString()).header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.totalCount").value(1))
    }

    @Test
    fun `응답의 openedAt을 그대로 돌려받아 같은 목록의 다른 쪽을 읽는다`() {
        tokenFor(MemberRole.ADMIN)
        `when`(postAdminService.getPosts(memberId, emptyList(), null, 2, 10, page.openedAt)).thenReturn(page)

        mockMvc.perform(request().param("page", "2").param("openedAt", "2026-12-24T01:02:03.456789Z").header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.openedAt").value("2026-12-24T01:02:03.456789Z"))
    }

    @Test
    fun `고른 정렬을 넘긴다`() {
        tokenFor(MemberRole.ADMIN)
        `when`(postAdminService.getPosts(memberId, emptyList(), null, 1, 10, sort = PostAdminSort.ANALYSIS_LATEST)).thenReturn(page)

        mockMvc.perform(request().param("sort", "ANALYSIS_LATEST").header("X-Access-Token", "token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.totalCount").value(7))
    }

    @ParameterizedTest
    @EnumSource(MemberRole::class, names = ["ADMIN"], mode = EnumSource.Mode.EXCLUDE)
    fun `관리자가 아닌 역할은 서비스에 닿기 전에 403 ACCESS_DENIED`(role: MemberRole) {
        tokenFor(role)

        mockMvc.perform(request().header("X-Access-Token", "token"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))

        verifyNoInteractions(postAdminService)
    }

    @Test
    fun `관리자여도 일반 사이트에서 만든 로그인이면 403이고, 로그인하지 않으면 401`() {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), MemberRole.ADMIN, SessionSite.MEMBER))

        mockMvc.perform(request().header("X-Access-Token", "token")).andExpect(status().isForbidden)
        mockMvc.perform(request()).andExpect(status().isUnauthorized)

        verifyNoInteractions(postAdminService)
    }

    @Test
    fun `모르는 상태나 정렬, id나 시각이 아닌 값이면 400`() {
        tokenFor(MemberRole.ADMIN)

        listOf(
            request().param("status", "UNKNOWN"),
            request().param("ids", "abc"),
            request().param("page", "abc"),
            request().param("openedAt", "abc"),
            request().param("sort", "UNKNOWN"),
        ).forEach {
            mockMvc.perform(it.header("X-Access-Token", "token")).andExpect(status().isBadRequest)
        }

        verifyNoInteractions(postAdminService)
    }

    private fun tokenFor(role: MemberRole) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, SessionSite.ADMIN))
    }

    private fun request(): MockHttpServletRequestBuilder = get("/admin/post")
}
