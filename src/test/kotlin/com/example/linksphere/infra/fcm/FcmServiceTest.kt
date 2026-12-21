package com.example.linksphere.infra.fcm

import com.example.linksphere.domain.auth.MemberSessionService
import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.auth.http.HttpTransportFactory
import com.google.auth.oauth2.AccessToken
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 어떤 주소로 무엇을 담아 보내는지, 그리고 알림 발송이 실패했을 때 로그에 무엇이 남는지 본다. 여기서 보는 두 실패(Google의 인증 거절, 무효가
 * 된 기기 토큰)는 예외로 던져지지 않고 응답 안에 기기마다 담겨 돌아온다 - 그 이유를 남기지 않으면 로그에는 실패한 개수만 보인다.
 *
 * 발송은 기본 FirebaseApp(JVM 전역)으로 나간다. 테스트마다 만들고 지우며, Google로 나가는 요청은 모두 가짜 응답이 받는다.
 */
@ExtendWith(MockitoExtension::class, OutputCaptureExtension::class)
class FcmServiceTest {

    @Mock private lateinit var fcmTokenRepository: FcmTokenRepository

    @Mock private lateinit var memberSessionService: MemberSessionService

    private val userId = UUID.randomUUID()
    private val liveFamily = UUID.randomUUID()
    private val otherReasonLog = "[FCM] Send failed for a reason other than an invalid token — userId: $userId"

    private lateinit var firebaseApp: FirebaseApp

    @BeforeEach
    fun setUp() {
        `when`(memberSessionService.findLiveFamilyIds(userId)).thenReturn(setOf(liveFamily))
    }

    @AfterEach
    fun tearDown() {
        firebaseApp.delete()
    }

    @Test
    fun `인증이 거절돼 발송이 실패하면 거절한 이유를 경고로 한 번 남기고 기기 토큰은 지우지 않는다`(output: CapturedOutput) {
        val awsRole = StaticCredentialsProvider.create(AwsSessionCredentials.create("test-access-key-id", "test-secret", "test-session-token"))
        val rejected =
            AwsWorkloadIdentity.credentials(
                audience = "//iam.googleapis.com/projects/0/locations/global/workloadIdentityPools/test-pool/providers/test-aws",
                serviceAccountEmail = "sender@test-project.iam.gserviceaccount.com",
                region = "ap-northeast-1",
                awsCredentials = awsRole,
                transportFactory = HttpTransportFactory { respond(400, """{"error":"invalid_target","error_description":"The audience is not registered"}""") },
            )
        initializeDefaultApp(rejected, fcm = MockHttpTransport())
        registerTokens("first-device", "second-device")

        FcmService(fcmTokenRepository, memberSessionService).sendToUser(userId, "새 댓글", "내용")

        val warning = output.all.lines().single { it.contains(otherReasonLog) }

        assertTrue(warning.contains("WARN"), warning)
        assertTrue(warning.contains("count: 2"), warning)
        assertTrue(output.all.contains("invalid_target"), output.all)
        // 이유를 남기려다 Google에 낸 서명(AWS 임시 자격증명이 담긴다)까지 로그로 새면 안 된다
        assertFalse(output.all.contains("test-secret"), output.all)
        assertFalse(output.all.contains("test-session-token"), output.all)
        verify(fcmTokenRepository, never()).deleteByToken(anyString())
    }

    @Test
    fun `기기 토큰이 무효라서 실패한 것은 토큰만 지우고 다른 이유의 실패로 적지 않는다`(output: CapturedOutput) {
        val unregistered =
            """{"error":{"code":404,"message":"Requested entity was not found.","status":"NOT_FOUND",""" +
                """"details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"UNREGISTERED"}]}}"""
        initializeDefaultApp(GoogleCredentials.create(AccessToken("test-token", null)), fcm = respond(404, unregistered))
        registerTokens("gone-device")

        FcmService(fcmTokenRepository, memberSessionService).sendToUser(userId, "새 댓글", "내용")

        assertTrue(output.all.contains("success: 0, fail: 1"), output.all)
        verify(fcmTokenRepository).deleteByToken("gone-device")
        assertFalse(output.all.contains(otherReasonLog), output.all)
    }

    @Test
    fun `저장된 기기 주소를 등록 토큰이 아니라 FID로 보낸다`() {
        registerTokens("first-fid", "second-fid")

        val messages = captureMessages { it.sendToUser(userId, "새 댓글", "내용") }

        assertEquals(setOf("first-fid", "second-fid"), messages.map { it.path("fid").asString("") }.toSet())
        assertTrue(messages.none { it.has("token") }, messages.toString())
    }

    @Test
    fun `알림이 두 개 뜨지 않게 제목과 내용을 notification이 아니라 data로 보낸다`() {
        registerTokens("fid")

        val message = captureMessages { it.sendToUser(userId, "새 댓글", "내용", mapOf("type" to "COMMENT", "postId" to "p1")) }.single()

        val data = message.path("data")

        assertEquals("새 댓글", data.path("title").asString(""))
        assertEquals("내용", data.path("body").asString(""))
        assertEquals("COMMENT", data.path("type").asString(""))
        assertEquals("p1", data.path("postId").asString(""))
        assertFalse(message.has("notification"), message.toString())
    }

    /** 발송이 성공하는 가짜 Firebase로 [send]를 실행하고, 기기마다 나간 메시지를 돌려준다. */
    private fun captureMessages(send: (FcmService) -> Unit): List<JsonNode> {
        val sent = CopyOnWriteArrayList<MockLowLevelHttpRequest>()
        val fcm = object : MockHttpTransport() {
            override fun buildRequest(method: String, url: String): LowLevelHttpRequest = MockLowLevelHttpRequest(url)
                .setResponse(MockLowLevelHttpResponse().setContentType("application/json").setContent("""{"name":"projects/test/messages/1"}"""))
                .also { sent.add(it) }
        }
        initializeDefaultApp(GoogleCredentials.create(AccessToken("test-token", null)), fcm)

        send(FcmService(fcmTokenRepository, memberSessionService))

        return sent.map { ObjectMapper().readTree(it.contentAsString).path("message") }
    }

    private fun initializeDefaultApp(credentials: GoogleCredentials, fcm: MockHttpTransport) {
        firebaseApp = FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).setProjectId("test").setHttpTransport(fcm).build())
    }

    private fun registerTokens(vararg tokens: String) {
        `when`(fcmTokenRepository.findAllByUserId(userId)).thenReturn(tokens.map { TableFcmToken(userId = userId, token = it, sessionFamilyId = liveFamily) })
    }

    private fun respond(status: Int, body: String) = object : MockHttpTransport() {
        override fun buildRequest(method: String, url: String): LowLevelHttpRequest = MockLowLevelHttpRequest(url).setResponse(MockLowLevelHttpResponse().setStatusCode(status).setContentType("application/json").setContent(body))
    }
}
