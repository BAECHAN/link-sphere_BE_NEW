package com.example.linksphere.domain.feed

import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionSite
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.exception.DuplicateFeedSourceException
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.FeedSourceNotFoundException
import com.example.linksphere.global.exception.InvalidFeedException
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/** 봇 관리를 관리자만 쓸 수 있는지, 실패가 어떤 code로 나가는지 실제 보안 체인으로 본다(PostAIAdminSecurityTest와 같은 방식). */
@WebMvcTest(controllers = [FeedAdminController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class FeedAdminSecurityTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var feedAdminService: FeedAdminService

    private val memberId = UUID.randomUUID()
    private val sourceId = UUID.randomUUID()
    private val botId = UUID.randomUUID()
    private val save = FeedSourceSaveRequest("https://example.com/feed", "새 출처", botId)

    private fun requests(): List<MockHttpServletRequestBuilder> = listOf(
        get("/admin/feed"),
        post("/admin/feed/source/check").json("""{"url":"https://example.com"}"""),
        post("/admin/feed/source").json(saveJson()),
        put("/admin/feed/source/$sourceId").json(saveJson()),
        put("/admin/feed/source/$sourceId/enabled").json("""{"enabled":false}"""),
        delete("/admin/feed/source/$sourceId"),
        put("/admin/feed/bot/$botId/topic").json("""{"topic":"관심사"}"""),
    )

    @Test
    fun `관리자는 모두 쓸 수 있다`() {
        tokenFor(MemberRole.ADMIN)
        `when`(feedAdminService.getFeed()).thenReturn(FeedAdminResponse(emptyList(), emptyList()))
        `when`(feedAdminService.checkSource("https://example.com")).thenReturn(FeedSourceCheckResponse("https://example.com/feed", null, emptyList()))
        `when`(feedAdminService.createSource(memberId, save)).thenReturn(FeedSourceCreateResponse(sourceId))

        requests().forEach { mockMvc.perform(it.header("X-Access-Token", "token")).andExpect(status().is2xxSuccessful) }

        verify(feedAdminService).updateSource(memberId, sourceId, save)
        verify(feedAdminService).setSourceEnabled(memberId, sourceId, false)
        verify(feedAdminService).deleteSource(memberId, sourceId)
        verify(feedAdminService).updateBotTopic(memberId, botId, "관심사")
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

        verifyNoInteractions(feedAdminService)
    }

    @Test
    fun `이름이나 주소가 비었거나 너무 길면 서비스에 닿기 전에 400`() {
        tokenFor(MemberRole.ADMIN)

        listOf(saveJson(name = " "), saveJson(name = "가".repeat(101)), saveJson(url = ""), saveJson(url = "https://example.com/" + "a".repeat(2000))).forEach {
            mockMvc.perform(post("/admin/feed/source").json(it).header("X-Access-Token", "token"))
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        }

        verifyNoInteractions(feedAdminService)
    }

    // 빠진 값을 false로 읽으면 출처가 꺼진다
    @Test
    fun `켜고 끄기에 enabled가 없으면 바꾸지 않고 400`() {
        tokenFor(MemberRole.ADMIN)

        listOf("{}", """{"enabled":null}""").forEach {
            mockMvc.perform(put("/admin/feed/source/$sourceId/enabled").json(it).header("X-Access-Token", "token"))
                .andExpect(status().isBadRequest)
        }

        verifyNoInteractions(feedAdminService)
    }

    @Test
    fun `실패 이유가 code로 나간다`() {
        tokenFor(MemberRole.ADMIN)
        val failures =
            listOf(
                InvalidFeedException(ErrorCode.FEED_UNREACHABLE, "막힘") to (400 to "FEED_UNREACHABLE"),
                DuplicateFeedSourceException("https://example.com/feed") to (409 to "DUPLICATE_FEED_SOURCE"),
                FeedSourceNotFoundException(sourceId) to (404 to "FEED_SOURCE_NOT_FOUND"),
            )

        failures.forEach { (exception, expected) ->
            doThrow(exception).`when`(feedAdminService).updateSource(memberId, sourceId, save)

            mockMvc.perform(put("/admin/feed/source/$sourceId").json(saveJson()).header("X-Access-Token", "token"))
                .andExpect(status().`is`(expected.first))
                .andExpect(jsonPath("$.code").value(expected.second))
        }
    }

    private fun expectDenied(request: MockHttpServletRequestBuilder) {
        mockMvc.perform(request.header("X-Access-Token", "token"))
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))

        verifyNoInteractions(feedAdminService)
    }

    private fun tokenFor(role: MemberRole) {
        `when`(memberSessionService.checkAccessToken("token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), role, SessionSite.ADMIN))
    }

    private fun saveJson(url: String = save.url, name: String = save.name) = """{"url":"$url","name":"$name","botId":"$botId"}"""

    private fun MockHttpServletRequestBuilder.json(body: String) = contentType(MediaType.APPLICATION_JSON).content(body)
}
