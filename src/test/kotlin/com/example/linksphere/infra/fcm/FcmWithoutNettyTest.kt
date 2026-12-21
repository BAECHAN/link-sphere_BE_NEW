package com.example.linksphere.infra.fcm

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.auth.oauth2.AccessToken
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.MulticastMessage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.Date

// build.gradle.kts가 firebase-admin에서 Netty를 뺀다. 그래도 푸시 발송이 되는지 본다 - firebase-admin을 올려 발송이 Netty를 쓰게 되면 여기서 실패한다.
class FcmWithoutNettyTest {

    @Test
    fun `Netty 없이 여러 기기로 보낸다`() {
        assertThrows(ClassNotFoundException::class.java) { Class.forName("io.netty.channel.Channel") }

        val options =
            FirebaseOptions.builder()
                .setCredentials(GoogleCredentials.create(AccessToken("test", Date(System.currentTimeMillis() + 3_600_000))))
                .setProjectId("test")
                .setHttpTransport(AcceptingTransport())
                .build()
        val app = FirebaseApp.initializeApp(options, "fcm-without-netty")

        try {
            // 운영 FcmService와 같은 등록 토큰 방식으로 보낸다(addToken이 deprecated인 이유는 FcmService의 주석)
            @Suppress("DEPRECATION")
            val message = MulticastMessage.builder().addToken("first").addToken("second").build()

            assertEquals(2, FirebaseMessaging.getInstance(app).sendEachForMulticast(message).successCount)
        } finally {
            app.delete()
        }
    }

    // 여러 건이 동시에 나가므로 응답을 요청마다 새로 만든다. 하나를 나눠 쓰면 한쪽이 빈 본문을 읽는다
    private class AcceptingTransport : MockHttpTransport() {
        override fun buildRequest(method: String, url: String): LowLevelHttpRequest = MockLowLevelHttpRequest(url).setResponse(
            MockLowLevelHttpResponse().setContentType("application/json").setContent("""{"name":"projects/test/messages/1"}"""),
        )
    }
}
