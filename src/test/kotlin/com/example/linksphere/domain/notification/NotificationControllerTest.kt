package com.example.linksphere.domain.notification

import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.global.config.SecurityConfig
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/** 알림은 로그인한 본인 것만 다룬다 - 토큰이 없으면 막히고, 있으면 그 세션의 회원 id로 위임하는지 실제 SecurityConfig로 본다. */
@WebMvcTest(controllers = [NotificationController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class NotificationControllerTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @MockitoBean private lateinit var notificationService: NotificationService

    @Test
    fun `토큰이 없으면 네 요청 모두 401이다`() {
        listOf(get("/notifications"), get("/notifications/summary"), post("/notifications/seen"), post("/notifications/read"))
            .forEach { mockMvc.perform(it).andExpect(status().isUnauthorized) }

        verifyNoInteractions(notificationService)
    }

    @Test
    fun `목록은 cursor와 size를 그대로 넘기고 size를 안 보내면 10건이다`() {
        val memberId = givenValidToken()
        `when`(notificationService.getNotificationsByCursor(memberId, null, 10)).thenReturn(NotificationPageResponse(emptyList(), "next"))
        `when`(notificationService.getNotificationsByCursor(memberId, "next", 20)).thenReturn(NotificationPageResponse(emptyList()))

        mockMvc.perform(get("/notifications").header("X-Access-Token", "valid-token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.nextCursor").value("next"))
        mockMvc.perform(get("/notifications?cursor=next&size=20").header("X-Access-Token", "valid-token"))
            .andExpect(status().isOk)
    }

    @Test
    fun `요약은 숫자와 안 읽은 알림을 돌려준다`() {
        val memberId = givenValidToken()
        val unread = UnreadNotification(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        `when`(notificationService.getSummary(memberId)).thenReturn(NotificationSummaryResponse(3, listOf(unread)))

        mockMvc.perform(get("/notifications/summary").header("X-Access-Token", "valid-token"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.unseenCount").value(3))
            .andExpect(jsonPath("$.data.unread[0].commentId").value(unread.commentId.toString()))
    }

    @Test
    fun `확인과 읽음은 로그인한 회원의 id로 위임한다`() {
        val memberId = givenValidToken()
        val id = UUID.randomUUID()

        postJson("/notifications/seen", """{"throughId":"$id"}""").andExpect(status().isOk)
        postJson("/notifications/read", """{"ids":["$id"]}""").andExpect(status().isOk)

        verify(notificationService).markSeen(memberId, id)
        verify(notificationService).markRead(memberId, listOf(id))
    }

    @Test
    fun `읽음에 id를 하나도 안 보내거나 100개를 넘기면 400이다`() {
        givenValidToken()
        val tooMany = List(101) { "\"${UUID.randomUUID()}\"" }.joinToString(",")

        postJson("/notifications/read", """{"ids":[]}""").andExpect(status().isBadRequest)
        postJson("/notifications/read", """{"ids":[$tooMany]}""").andExpect(status().isBadRequest)

        verifyNoInteractions(notificationService)
    }

    private fun postJson(path: String, body: String) = mockMvc.perform(
        post(path).header("X-Access-Token", "valid-token").contentType(MediaType.APPLICATION_JSON).content(body),
    )

    private fun givenValidToken(): UUID {
        val memberId = UUID.randomUUID()
        `when`(memberSessionService.checkAccessToken("valid-token")).thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), MemberRole.USER))

        return memberId
    }
}
