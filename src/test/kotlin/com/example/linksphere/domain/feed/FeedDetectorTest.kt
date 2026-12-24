package com.example.linksphere.domain.feed

import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.global.exception.InvalidFeedException
import com.example.linksphere.global.exception.InvalidUrlException
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import com.example.linksphere.infra.youtube.dto.YoutubeChannel
import com.example.linksphere.infra.youtube.dto.YoutubeVideo
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.spy
import tools.jackson.databind.ObjectMapper
import java.net.InetSocketAddress
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/** 로컬 HttpServer를 사이트로 두고 실제로 읽는다. 내부망 검사는 이 서버(127.0.0.1)만 통과시키고 나머지는 진짜 검사를 쓴다. */
class FeedDetectorTest {

    private class LocalServerAllowed(private val origin: () -> String) : SafeUrlValidator() {
        override fun validate(url: String) {
            if (!url.startsWith(origin())) {
                super.validate(url)
            }
        }
    }

    private val pages = mutableMapOf<String, Pair<Int, String>>()
    private val received = CopyOnWriteArrayList<String>()
    private val youtubeVideoClient = spy(YoutubeVideoClient(apiKey = "test-key"))
    private lateinit var server: HttpServer
    private lateinit var origin: String
    private lateinit var detector: FeedDetector

    @BeforeEach
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            received += exchange.requestURI.path
            val (status, body) = pages[exchange.requestURI.path] ?: (404 to "없음")
            if (status in 300..399) {
                exchange.responseHeaders.add("Location", body)
            }
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=UTF-8")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        origin = "http://127.0.0.1:${server.address.port}"
        val extractor = UrlMetadataExtractor(ObjectMapper(), LocalServerAllowed { origin }, youtubeVideoClient)
        detector = FeedDetector(extractor, FeedParser(extractor, youtubeVideoClient), youtubeVideoClient)
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `피드 주소면 그 주소와 피드 이름과 최근 글 제목 5개를 준다`() {
        pages["/rss.xml"] = 200 to rss("토스 테크", *(1..6).map { "글 $it" }.toTypedArray())

        assertEquals(DetectedFeed("$origin/rss.xml", "토스 테크", listOf("글 1", "글 2", "글 3", "글 4", "글 5")), detector.detect("  $origin/rss.xml "))
        assertEquals(listOf("/rss.xml"), received)
    }

    @Test
    fun `Atom과 RSS 1_0 피드도 이름과 글을 읽는다`() {
        pages["/atom"] = 200 to """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>아톰</title><entry><title>글</title><link href="https://example.com/1"/></entry></feed>"""
        pages["/rdf"] = 200 to
            """<?xml version="1.0"?><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"><channel><title>알디에프</title></channel><item><title>글</title><link>https://example.com/1</link></item></rdf:RDF>"""

        assertEquals("아톰", detector.detect("$origin/atom").name)
        assertEquals("알디에프", detector.detect("$origin/rdf").name)
    }

    // 피드 안의 그림(image > title)이나 글의 제목을 피드 이름으로 읽지 않는다
    @Test
    fun `피드에 이름이 없으면 이름은 null이다`() {
        pages["/rss.xml"] = 200 to "<rss><channel><image><title>로고</title></image><item><title>글</title><link>https://example.com/1</link></item></channel></rss>"

        assertEquals(null, detector.detect("$origin/rss.xml").name)
    }

    @Test
    fun `블로그 주소면 페이지에 적힌 첫 피드를 상대 주소까지 풀어 찾는다`() {
        pages["/blog/"] = 200 to
            """
            <html><head>
              <link rel="stylesheet" type="text/css" href="/style.css">
              <link rel="alternate" hreflang="en" href="/en">
              <LINK REL="Alternate" TYPE="application/rss+xml; charset=UTF-8" HREF="feed">
              <link rel="alternate" type="application/rss+xml" title="댓글" href="/comments/feed">
            </head></html>
            """
        pages["/blog/feed"] = 200 to rss("블로그", "글")

        assertEquals(DetectedFeed("$origin/blog/feed", "블로그", listOf("글")), detector.detect("$origin/blog/"))
    }

    @Test
    fun `상대 주소는 옮겨 간 페이지를 기준으로 푼다`() {
        pages["/old"] = 301 to "/new/"
        pages["/new/"] = 200 to """<html><head><link rel="alternate" type="application/atom+xml" href="feed"></head></html>"""
        pages["/new/feed"] = 200 to rss("블로그", "글")

        assertEquals("$origin/new/feed", detector.detect("$origin/old").url)
    }

    @Test
    fun `페이지에 적힌 피드 주소가 내부망이면 읽지 않고 막는다`() {
        pages["/blog"] = 200 to """<html><head><link rel="alternate" type="application/rss+xml" href="http://169.254.169.254/latest/meta-data"></head></html>"""

        assertEquals(InvalidUrlException.URL_NOT_ALLOWED, assertThrows(InvalidUrlException::class.java) { detector.detect("$origin/blog") }.code)
    }

    @Test
    fun `피드가 내부망으로 옮겨 가라고 답하면 막는다`() {
        pages["/rss.xml"] = 302 to "http://10.0.0.1/rss.xml"

        assertEquals(InvalidUrlException.URL_NOT_ALLOWED, assertThrows(InvalidUrlException::class.java) { detector.detect("$origin/rss.xml") }.code)
    }

    @ParameterizedTest
    @ValueSource(strings = ["http://10.0.0.1/feed", "http://localhost/feed", "http://[::1]/feed"])
    fun `넣은 주소가 내부망이면 막는다`(url: String) {
        assertEquals(InvalidUrlException.URL_NOT_ALLOWED, assertThrows(InvalidUrlException::class.java) { detector.detect(url) }.code)
    }

    @ParameterizedTest
    @ValueSource(strings = ["toss.tech/rss.xml", "ftp://example.com/feed", "주소 아님"])
    fun `http 주소가 아니면 INVALID_URL이다`(url: String) {
        assertEquals(InvalidUrlException.INVALID_URL, assertThrows(InvalidUrlException::class.java) { detector.detect(url) }.code)
    }

    @ParameterizedTest
    @ValueSource(ints = [403, 404, 503])
    fun `오류로 답하면 FEED_UNREACHABLE이다`(status: Int) {
        pages["/rss.xml"] = status to rss("막힌 피드", "글")

        assertEquals(InvalidFeedException.FEED_UNREACHABLE, failureOf("$origin/rss.xml"))
    }

    @Test
    fun `접속하지 못하면 FEED_UNREACHABLE이다`() {
        server.stop(0)

        assertEquals(InvalidFeedException.FEED_UNREACHABLE, failureOf("$origin/rss.xml"))
    }

    @Test
    fun `피드를 적지 않은 페이지면 FEED_NOT_DETECTED이다`() {
        pages["/"] = 200 to """<html><head><title>블로그</title><link rel="alternate" type="application/json" href="/feed.json"></head></html>"""

        assertEquals(InvalidFeedException.FEED_NOT_DETECTED, failureOf("$origin/"))
        assertEquals(listOf("/"), received)
    }

    @Test
    fun `적힌 주소도 피드가 아니면 더 따라가지 않고 FEED_NOT_DETECTED이다`() {
        val page = """<html><head><link rel="alternate" type="application/rss+xml" href="/again"></head></html>"""
        pages["/"] = 200 to page
        pages["/again"] = 200 to page

        assertEquals(InvalidFeedException.FEED_NOT_DETECTED, failureOf("$origin/"))
        assertEquals(listOf("/", "/again"), received)
    }

    @Test
    fun `글이 없는 피드면 FEED_EMPTY이다`() {
        pages["/rss.xml"] = 200 to rss("빈 피드")

        assertEquals(InvalidFeedException.FEED_EMPTY, failureOf("$origin/rss.xml"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["https://www.youtube.com/@toss", "https://www.youtube.com/channel/$CHANNEL_ID/videos"])
    fun `유튜브 채널이면 채널 ID 주소와 채널 이름과 영상 제목을 준다`(url: String) {
        doReturn(YoutubeChannel(CHANNEL_ID, "토스")).`when`(youtubeVideoClient).findChannel(url)
        doReturn(listOf(YoutubeVideo("v1", "영상", Instant.EPOCH))).`when`(youtubeVideoClient).findRecentVideos(CHANNEL_ID)

        assertEquals(DetectedFeed("https://www.youtube.com/channel/$CHANNEL_ID", "토스", listOf("영상")), detector.detect(url))
    }

    // 영상 주소 같은 유튜브의 다른 페이지에도 읽히지 않는 피드(feeds/videos.xml)가 적혀 있어, 페이지를 읽지 않는다
    @Test
    fun `채널이 아닌 유튜브 주소면 FEED_NOT_DETECTED이다`() {
        assertEquals(InvalidFeedException.FEED_NOT_DETECTED, failureOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(InvalidFeedException.FEED_NOT_DETECTED, failureOf("https://youtu.be/dQw4w9WgXcQ"))
    }

    // YoutubeVideoClient가 3분 이하 영상을 뺀 목록이 비어 있는 채널
    @Test
    fun `3분을 넘는 영상이 없는 채널이면 FEED_EMPTY이다`() {
        doReturn(YoutubeChannel(CHANNEL_ID, "쇼츠만")).`when`(youtubeVideoClient).findChannel("https://www.youtube.com/@shorts")
        doReturn(emptyList<YoutubeVideo>()).`when`(youtubeVideoClient).findRecentVideos(CHANNEL_ID)

        assertEquals(InvalidFeedException.FEED_EMPTY, failureOf("https://www.youtube.com/@shorts"))
    }

    @Test
    fun `유튜브가 오류로 답하면 FEED_UNREACHABLE이다`() {
        doThrow(IllegalStateException("한도 초과")).`when`(youtubeVideoClient).findChannel("https://www.youtube.com/@toss")

        assertEquals(InvalidFeedException.FEED_UNREACHABLE, failureOf("https://www.youtube.com/@toss"))
    }

    private fun failureOf(url: String): String = assertThrows(InvalidFeedException::class.java) { detector.detect(url) }.code

    private fun rss(title: String, vararg titles: String) = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel><title>$title</title>" +
        titles.joinToString("") { "<item><title>$it</title><link>https://example.com/$it</link></item>" } + "</channel></rss>"

    private companion object {
        const val CHANNEL_ID = "UC-mOekGSesms0agFntnQang"
    }
}
