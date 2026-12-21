package com.example.linksphere.infra.fcm

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.auth.http.HttpTransportFactory
import com.google.auth.oauth2.ExternalAccountCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.MulticastMessage
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.jupiter.api.Test
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import java.net.URLDecoder
import kotlin.test.assertContains
import kotlin.test.assertEquals

/**
 * 서비스 계정 키 없이 AWS 역할의 신분으로 Google에 인증하는 자격증명을 고정한다. Google과 실제로 토큰을 바꾸는 것은 여기서 볼 수
 * 없다 - 가짜 응답으로 요청의 모양만 본다(docs/plans/2026-12-19-secrets-config-placement.md Phase 3).
 */
class AwsWorkloadIdentityTest {

    private val audience = "//iam.googleapis.com/projects/0/locations/global/workloadIdentityPools/test-pool/providers/test-aws"
    private val serviceAccountEmail = "sender@test-project.iam.gserviceaccount.com"

    private fun credentials(awsCredentials: AwsCredentialsProvider, transport: MockHttpTransport? = null) = AwsWorkloadIdentity.credentials(
        audience = audience,
        serviceAccountEmail = serviceAccountEmail,
        region = "ap-northeast-1",
        awsCredentials = awsCredentials,
        transportFactory = transport?.let { mock -> HttpTransportFactory { mock } },
    ) as ExternalAccountCredentials

    // Google에 넘기는 주체 토큰은 서명한 AWS 요청(GetCallerIdentity)을 URL 인코딩한 JSON이다
    private fun signedRequest(credentials: ExternalAccountCredentials): JsonObject = JsonParser.parseString(URLDecoder.decode(credentials.retrieveSubjectToken(), Charsets.UTF_8)).asJsonObject

    private fun headers(credentials: ExternalAccountCredentials): Map<String, String> = signedRequest(credentials)["headers"].asJsonArray
        .map { it.asJsonObject }
        .associate { it["key"].asString.lowercase() to it["value"].asString }

    @Test
    fun `AWS 임시 자격증명의 세션 토큰까지 서명한 요청에 담는다`() {
        val session = StaticCredentialsProvider.create(AwsSessionCredentials.create("test-access-key-id", "test-secret", "test-session-token"))

        val credentials = credentials(session)

        val headers = headers(credentials)

        assertEquals("test-session-token", headers["x-amz-security-token"], "Lambda의 자격증명은 임시라 세션 토큰이 빠지면 AWS가 서명을 거절한다")
        assertContains(headers.getValue("authorization"), "Credential=test-access-key-id/")
        assertEquals(audience, headers["x-goog-cloud-target-resource"])
        assertContains(signedRequest(credentials)["url"].asString, "sts.ap-northeast-1.amazonaws.com")
    }

    @Test
    fun `AWS 자격증명은 만들 때가 아니라 토큰을 받을 때마다 다시 읽는다`() {
        var calls = 0
        val rotating = AwsCredentialsProvider { AwsSessionCredentials.create("test-access-key-id", "test-secret", "session-${++calls}") }

        val credentials = credentials(rotating)

        assertEquals(0, calls, "SnapStart 스냅샷에 그때의 임시 자격증명이 담기면 복원 뒤에는 만료된 값이다")
        assertEquals("session-1", headers(credentials)["x-amz-security-token"])
        assertEquals("session-2", headers(credentials)["x-amz-security-token"])
    }

    @Test
    fun `Google에서 바꾼 토큰으로 서비스 계정을 빌려 쓴 토큰을 받는다`() {
        val transport = GoogleTokenTransport()
        val session = StaticCredentialsProvider.create(AwsSessionCredentials.create("test-access-key-id", "test-secret", "test-session-token"))

        val token = credentials(session, transport).refreshAccessToken()

        assertEquals("impersonated-token", token.tokenValue)
        assertEquals(
            listOf(
                "https://sts.googleapis.com/v1/token",
                "https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/$serviceAccountEmail:generateAccessToken",
            ),
            transport.requests.map { it.url },
        )

        val exchange = URLDecoder.decode(transport.requests.first().contentAsString, Charsets.UTF_8)

        assertContains(exchange, "audience=$audience")
        assertContains(exchange, "subject_token_type=urn:ietf:params:aws:token-type:aws4_request")
    }

    @Test
    fun `토큰 교환이 거절되면 발송은 예외 없이 실패로 돌아오고 기기 토큰이 무효라는 오류가 아니다`() {
        val session = StaticCredentialsProvider.create(AwsSessionCredentials.create("test-access-key-id", "test-secret", "test-session-token"))
        val fcm = CountingTransport()
        val options =
            FirebaseOptions.builder()
                .setCredentials(credentials(session, RejectingTransport()))
                .setProjectId("test")
                .setHttpTransport(fcm)
                .build()
        val app = FirebaseApp.initializeApp(options, "workload-identity-rejected")

        try {
            // 운영 FcmService와 같은 등록 토큰 방식으로 보낸다(addAllTokens가 deprecated인 이유는 FcmService의 주석)
            @Suppress("DEPRECATION")
            val response = FirebaseMessaging.getInstance(app).sendEachForMulticast(MulticastMessage.builder().addAllTokens(listOf("first", "second")).build())

            assertEquals(0, response.successCount)
            assertEquals(2, response.failureCount)
            assertEquals(0, fcm.calls, "토큰을 받지 못했으니 FCM까지 가지 않는다")
            // FcmService는 UNREGISTERED·INVALID_ARGUMENT인 실패만 기기 토큰을 지운다. 인증 실패가 거기에 걸리면 멀쩡한 토큰이 지워진다
            assertEquals(listOf(null, null), response.responses.map { it.exception?.messagingErrorCode })
        } finally {
            app.delete()
        }
    }

    private class RejectingTransport : MockHttpTransport() {
        override fun buildRequest(method: String, url: String): LowLevelHttpRequest = MockLowLevelHttpRequest(url).setResponse(
            MockLowLevelHttpResponse().setStatusCode(400).setContentType("application/json").setContent("""{"error":"invalid_grant"}"""),
        )
    }

    private class CountingTransport : MockHttpTransport() {
        var calls = 0

        override fun buildRequest(method: String, url: String): LowLevelHttpRequest {
            calls++

            return MockLowLevelHttpRequest(url).setResponse(
                MockLowLevelHttpResponse().setContentType("application/json").setContent("""{"name":"projects/test/messages/1"}"""),
            )
        }
    }

    // 토큰 교환(STS)과 서비스 계정 가장(IAM Credentials) 두 요청에만 답한다. 다른 주소로 나가면 실패한다
    private class GoogleTokenTransport : MockHttpTransport() {
        val requests = mutableListOf<MockLowLevelHttpRequest>()

        override fun buildRequest(method: String, url: String): LowLevelHttpRequest {
            val body =
                when {
                    url.startsWith("https://sts.googleapis.com/") ->
                        """{"access_token":"federated-token","issued_token_type":"urn:ietf:params:oauth:token-type:access_token","token_type":"Bearer","expires_in":3600}"""

                    url.startsWith("https://iamcredentials.googleapis.com/") -> """{"accessToken":"impersonated-token","expireTime":"2099-01-01T00:00:00Z"}"""

                    else -> error("예상하지 못한 요청: $url")
                }

            return MockLowLevelHttpRequest(url)
                .setResponse(MockLowLevelHttpResponse().setContentType("application/json").setContent(body))
                .also { requests += it }
        }
    }
}
