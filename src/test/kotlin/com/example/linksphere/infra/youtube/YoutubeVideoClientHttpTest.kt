package com.example.linksphere.infra.youtube

import com.example.linksphere.infra.youtube.dto.YoutubeVideo
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/** 채널의 새 영상을 읽는 요청을 로컬 HttpServer로 본다(GeminiClientHttpTest와 같은 방식). */
class YoutubeVideoClientHttpTest {

    private class Received(val uri: String, val key: String?)

    private val received = CopyOnWriteArrayList<Received>()
    private val replies = mutableMapOf<String, Pair<Int, String>>()
    private lateinit var server: HttpServer
    private lateinit var client: YoutubeVideoClient

    @BeforeEach
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            received += Received(exchange.requestURI.toString(), exchange.requestHeaders.getFirst("X-Goog-Api-Key"))
            val (status, body) = replies.getValue(exchange.requestURI.path)
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json; charset=UTF-8")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        client = YoutubeVideoClient(apiKey = KEY, baseUrl = "http://127.0.0.1:${server.address.port}")
        replies["/channels"] = 200 to """{"items":[{"contentDetails":{"relatedPlaylists":{"uploads":"UU-uploads"}}}]}"""
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
    }

    private fun uploads(vararg videos: String) {
        val ids = videos.indices.joinToString(",") { """{"contentDetails":{"videoId":"video-$it"}}""" }
        replies["/playlistItems"] = 200 to """{"items":[$ids]}"""
        replies["/videos"] = 200 to """{"items":[${videos.joinToString(",")}]}"""
    }

    private fun video(id: String, duration: String, publishedAt: String = "2026-12-20T00:00:00Z") = """{"id":"$id","snippet":{"title":"$id 제목","publishedAt":"$publishedAt"},"contentDetails":{"duration":"$duration"}}"""

    @Test
    fun `채널의 업로드 목록을 찾아 새 영상부터 돌려준다`() {
        uploads(video("old", "PT10M", "2026-12-01T00:00:00Z"), video("new", "PT1H2M", "2026-12-20T00:00:00Z"))

        val videos = client.findRecentVideos(CHANNEL_ID)

        assertEquals(
            listOf(
                YoutubeVideo("new", "new 제목", Instant.parse("2026-12-20T00:00:00Z")),
                YoutubeVideo("old", "old 제목", Instant.parse("2026-12-01T00:00:00Z")),
            ),
            videos,
        )
        assertEquals(listOf("/channels", "/playlistItems", "/videos"), received.map { it.uri.substringBefore("?") })
        assertTrue(received[0].uri.contains("id=$CHANNEL_ID"), received[0].uri)
        assertTrue(received[1].uri.contains("playlistId=UU-uploads"), received[1].uri)
        assertTrue(received[2].uri.contains("id=video-0,video-1"), received[2].uri)
    }

    // 쇼츠는 3분까지다. 예정된 방송은 길이가 P0D로 온다
    @Test
    fun `3분 이하 영상과 예정된 방송과 길이를 모르는 영상은 뺀다`() {
        uploads(
            video("three-minutes", "PT3M"),
            video("over-three-minutes", "PT3M1S"),
            video("upcoming", "P0D"),
            """{"id":"no-duration","snippet":{"title":"제목","publishedAt":"2026-12-20T00:00:00Z"}}""",
        )

        assertEquals(listOf("over-three-minutes"), client.findRecentVideos(CHANNEL_ID).map { it.id })
    }

    // 삭제·비공개 영상은 업로드 목록에 남아 있어도 영상 정보에는 오지 않는다
    @Test
    fun `목록에는 있지만 삭제된 영상은 뺀다`() {
        uploads(video("alive", "PT10M"))
        replies["/playlistItems"] = 200 to """{"items":[{"contentDetails":{"videoId":"deleted"}},{"contentDetails":{"videoId":"alive"}}]}"""

        assertEquals(listOf("alive"), client.findRecentVideos(CHANNEL_ID).map { it.id })
        assertTrue(received[2].uri.contains("id=deleted,alive"), received[2].uri)
    }

    @Test
    fun `올린 영상이 없으면 빈 목록이고 영상 정보를 묻지 않는다`() {
        replies["/playlistItems"] = 200 to """{"items":[]}"""

        assertEquals(emptyList<YoutubeVideo>(), client.findRecentVideos(CHANNEL_ID))
        assertEquals(2, received.size)
    }

    @Test
    fun `없는 채널이면 예외를 던진다`() {
        replies["/channels"] = 200 to "{}"

        assertThrows(IllegalStateException::class.java) { client.findRecentVideos(CHANNEL_ID) }
    }

    // 오류 문구는 feed_sources.last_error와 로그에 남는다
    @Test
    fun `키는 헤더로만 보내고 오류 문구에 남지 않는다`() {
        replies["/channels"] = 403 to """{"error":{"code":403,"message":"quotaExceeded"}}"""

        val error = assertThrows(Exception::class.java) { client.findRecentVideos(CHANNEL_ID) }
        server.stop(0)
        val refused = assertThrows(Exception::class.java) { client.findRecentVideos(CHANNEL_ID) }

        assertEquals(KEY, received.single().key)
        assertFalse(received.single().uri.contains(KEY), received.single().uri)
        assertFalse(error.stackTraceToString().contains(KEY))
        assertFalse(refused.stackTraceToString().contains(KEY))
    }

    @Test
    fun `키가 없으면 부르지 않고 예외를 던진다`() {
        val withoutKey = YoutubeVideoClient(apiKey = "", baseUrl = "http://127.0.0.1:${server.address.port}")

        assertThrows(IllegalStateException::class.java) { withoutKey.findRecentVideos(CHANNEL_ID) }
        assertTrue(received.isEmpty())
    }

    private companion object {
        const val KEY = "test-key"
        const val CHANNEL_ID = "UC-mOekGSesms0agFntnQang"
    }
}
