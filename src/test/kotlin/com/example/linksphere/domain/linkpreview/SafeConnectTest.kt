package com.example.linksphere.domain.linkpreview

import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidUrlException
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.mockito.Mockito.doNothing
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.`when`
import tools.jackson.databind.ObjectMapper
import java.io.IOException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * safeConnect가 실제로 보내는 요청 헤더를 검증한다. 로컬 HttpServer를 띄우고 붙어서, 목이 아니라
 * 진짜 소켓 요청을 관찰한다 - UrlMetadataExtractorTest의 parseMetadata 검증(네트워크 없는 순수
 * 함수)과 성격이 달라 별도 파일로 뒀다.
 *
 * SafeUrlValidator는 실제 구현을 쓰면 127.0.0.1이 loopback이라 거부되므로 목으로 통과시킨다
 * (UrlMetadataExtractorTest와 같은 이유).
 */
class SafeConnectTest {

    private lateinit var server: HttpServer

    @AfterEach
    fun tearDown() {
        server.stop(0)
    }

    private fun startServer(handler: (com.sun.net.httpserver.HttpExchange) -> Unit): String {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> handler(exchange) }
        server.start()
        return "http://127.0.0.1:${server.address.port}"
    }

    @Test
    fun `Accept-Language 헤더를 ko-KR 우선으로 보낸다`() {
        var receivedAcceptLanguage: String? = null
        val baseUrl =
            startServer { exchange ->
                receivedAcceptLanguage = exchange.requestHeaders.getFirst("Accept-Language")
                val body = "<html><body></body></html>".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }

        val extractor =
            UrlMetadataExtractor(ObjectMapper(), mock(SafeUrlValidator::class.java), mock(YoutubeVideoClient::class.java))
        extractor.safeConnect(baseUrl)

        assertTrue(receivedAcceptLanguage?.startsWith("ko-KR") == true, "actual=$receivedAcceptLanguage")
    }

    // 사본 잡의 원본 받기(OGThumbnailService). 시간 한도는 연결부터 본문 끝까지 합친 값이라야 한다 - 한 바이트씩 흘려 보내는 서버가
    // 읽기마다 한도 안에 들어와도 잡이 끝나지 않으면 안 된다. 합친 값이 아니면 이 테스트는 @Timeout(10초)에 걸린다
    @Test
    @Timeout(10, unit = TimeUnit.SECONDS)
    fun `safeConnectImage는 본문이 시간 한도 안에 다 오지 않으면 SocketTimeoutException을 던진다`() {
        val baseUrl =
            startServer { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, 100)
                exchange.responseBody.use { out ->
                    repeat(100) {
                        out.write(0)
                        out.flush()
                        Thread.sleep(200)
                    }
                }
            }

        val extractor =
            UrlMetadataExtractor(ObjectMapper(), mock(SafeUrlValidator::class.java), mock(YoutubeVideoClient::class.java))

        assertThrows(SocketTimeoutException::class.java) {
            extractor.safeConnectImage(baseUrl, maxBodyBytes = 1024, timeoutMillis = 1000).bodyAsBytes()
        }
    }

    // 요청마다 시간을 새로 주면 주소를 여러 번 넘기는 사이트가 그 배수만큼 붙잡는다. 요청 하나(400ms)는 한도(1초) 안이고 넷을 합치면 넘는다
    @Test
    @Timeout(10, unit = TimeUnit.SECONDS)
    fun `safeConnectImage의 시간 한도는 넘어간 주소까지 합친 값이다`() {
        val requests = AtomicInteger()
        val baseUrl =
            startServer { exchange ->
                Thread.sleep(400)

                if (requests.incrementAndGet() < 4) {
                    exchange.responseHeaders.add("Location", "/next")
                    exchange.sendResponseHeaders(302, -1)
                } else {
                    exchange.sendResponseHeaders(200, -1)
                }

                exchange.close()
            }

        val error =
            assertThrows(IOException::class.java) {
                extractor().safeConnectImage(baseUrl, maxBodyBytes = 1024, timeoutMillis = 1000)
            }

        assertEquals(PageContentFailure.SITE_TIMEOUT, PageContentFailure.from(error))
    }

    // safeConnect의 4MB 상한처럼 넘으면 조용히 잘린다 - 호출하는 쪽이 상한+1을 넘겨 "넘었는지"를 길이로 가린다
    @Test
    fun `safeConnectImage는 본문을 상한에서 자르고 이미지 Content-Type을 그대로 돌려준다`() {
        val baseUrl =
            startServer { exchange ->
                val body = ByteArray(5000)
                exchange.responseHeaders.add("Content-Type", "image/jpeg")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }

        val extractor =
            UrlMetadataExtractor(ObjectMapper(), mock(SafeUrlValidator::class.java), mock(YoutubeVideoClient::class.java))
        val response = extractor.safeConnectImage(baseUrl, maxBodyBytes = 1001, timeoutMillis = 5000)

        assertEquals("image/jpeg", response.contentType())
        assertEquals(1001, response.bodyAsBytes().size)
    }

    // 접속할 때 이름을 다시 IP로 바꾸므로, 검사한 주소와 접속한 주소가 다를 수 있다
    @Test
    fun `접속한 뒤 다시 검사해 내부 주소면 읽은 응답을 돌려주지 않는다`() {
        val requests = AtomicInteger()
        val url =
            startServer {
                requests.incrementAndGet()
                it.respondHtml(200, "<html><body>내부 내용</body></html>")
            }

        val page = assertThrows(InvalidUrlException::class.java) { extractorRejectingAfterConnect(url).safeConnect(url) }
        val image =
            assertThrows(InvalidUrlException::class.java) {
                extractorRejectingAfterConnect(url).safeConnectImage(url, maxBodyBytes = 1024, timeoutMillis = 5000)
            }

        assertEquals(ErrorCode.URL_NOT_ALLOWED, page.code)
        assertEquals(ErrorCode.URL_NOT_ALLOWED, image.code)
        assertEquals(2, requests.get())
    }

    @Test
    fun `접속한 뒤의 검사에서 거부되면 응답이 가리킨 다음 주소로 접속하지 않는다`() {
        val paths = CopyOnWriteArrayList<String>()
        val url =
            startServer {
                paths.add(it.requestURI.path)
                it.responseHeaders.add("Location", "/next")
                it.sendResponseHeaders(302, -1)
                it.close()
            }

        assertThrows(InvalidUrlException::class.java) { extractorRejectingAfterConnect("$url/first").safeConnect("$url/first") }

        assertEquals(listOf("/first"), paths)
    }

    private fun extractorRejectingAfterConnect(url: String): UrlMetadataExtractor {
        val validator = mock(SafeUrlValidator::class.java)
        doNothing().doThrow(InvalidUrlException(ErrorCode.URL_NOT_ALLOWED, "private")).`when`(validator).validate(url)

        return UrlMetadataExtractor(ObjectMapper(), validator, mock(YoutubeVideoClient::class.java))
    }

    // readFailed가 켜진 결과는 캐시되지 않아 등록할 때 다시 읽는다(LinkPreviewService.get)
    @Test
    fun `extract는 서버 오류로 제목도 못 얻으면 읽지 못했다고 표시한다`() {
        val url = startServer { it.respondHtml(503, "<html><head><title>잠시 뒤 다시</title></head></html>") }

        val metadata = extractor().extract(url)

        assertTrue(metadata.readFailed)
        assertEquals(url, metadata.title)
    }

    @Test
    fun `extract는 연결이 끊기면 읽지 못했다고 표시한다`() {
        val url = startServer { it.close() }

        assertTrue(extractor().extract(url).readFailed)
    }

    @Test
    fun `extract는 거절 응답이라도 제목을 얻었으면 읽은 것으로 본다`() {
        val url = startServer { it.respondHtml(403, """<html><head><meta property="og:title" content="진짜 글 제목"></head></html>""") }

        val metadata = extractor().extract(url)

        assertFalse(metadata.readFailed)
        assertEquals("진짜 글 제목", metadata.title)
    }

    // 다시 읽어도 같은 결과라 실패로 보지 않는다
    @Test
    fun `extract는 정상 응답이면 제목과 본문이 없어도 읽은 것으로 본다`() {
        val url = startServer { it.respondHtml(200, "<html><body></body></html>") }

        val metadata = extractor().extract(url)

        assertFalse(metadata.readFailed)
        assertNull(metadata.pageContent)
    }

    private fun extractor() = UrlMetadataExtractor(ObjectMapper(), mock(SafeUrlValidator::class.java), mock(YoutubeVideoClient::class.java))

    private fun com.sun.net.httpserver.HttpExchange.respondHtml(status: Int, html: String) {
        val body = html.toByteArray()
        responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        sendResponseHeaders(status, body.size.toLong())
        responseBody.use { it.write(body) }
    }

    @Test
    fun `extract는 본문을 얻지 못한 이유를 남긴다`() {
        val failures =
            mapOf(
                401 to PageContentFailure.SITE_BLOCKED,
                403 to PageContentFailure.SITE_BLOCKED,
                429 to PageContentFailure.SITE_BLOCKED,
                404 to PageContentFailure.PAGE_NOT_FOUND,
                410 to PageContentFailure.PAGE_NOT_FOUND,
                504 to PageContentFailure.SITE_TIMEOUT,
                500 to PageContentFailure.SITE_ERROR,
            )
        val statuses = failures.keys.iterator()
        val url = startServer { it.respondHtml(statuses.next(), "<html><body>${"가".repeat(2000)}</body></html>") }

        failures.forEach { (status, failure) -> assertEquals(failure, extractor().extract(url).contentFailure, "$status") }
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    fun `extract는 응답하지 않는 사이트를 시간 초과로 남긴다`() {
        val release = CountDownLatch(1)
        val url = startServer { release.await() }

        try {
            assertEquals(PageContentFailure.SITE_TIMEOUT, extractor().extract(url).contentFailure)
        } finally {
            release.countDown()
        }
    }

    @Test
    fun `YouTube는 API로 설명을 확인했을 때만 글자가 모자란 것으로 본다`() {
        // 서버 IP에는 YouTube가 200으로 빈 껍데기를 준다
        val page = "<html><head><meta property='og:title' content='영상'><meta property='og:image' content='https://i.ytimg.com/a.jpg'></head></html>"
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        val shellUrl = startServer { it.respondHtml(200, page) }

        fun extractWith(snippet: YoutubeSnippet?): UrlMetadata {
            val youtube = mock(YoutubeVideoClient::class.java)
            val extractor = spy(UrlMetadataExtractor(ObjectMapper(), mock(SafeUrlValidator::class.java), youtube))
            `when`(youtube.fetchSnippet(url)).thenReturn(snippet)
            doReturn(extractor().safeConnect(shellUrl)).`when`(extractor).safeConnect(url)

            return extractor.extract(url)
        }

        val unknown = extractWith(null)
        val short = extractWith(YoutubeSnippet("영상", " 짧은 설명 ", null))

        assertEquals(PageContentFailure.SITE_ERROR, unknown.contentFailure)
        assertNull(unknown.contentLength)
        assertEquals(PageContentFailure.CONTENT_TOO_SHORT, short.contentFailure)
        assertEquals(5, short.contentLength)
    }

    @Test
    fun `extract는 글자가 모자라면 읽은 글자 수를 함께 남기고, 본문이 있으면 이유를 비운다`() {
        val bodies = listOf("가".repeat(26), "가".repeat(2000)).iterator()
        val url = startServer { it.respondHtml(200, "<html><body>${bodies.next()}</body></html>") }

        val short = extractor().extract(url)
        val enough = extractor().extract(url)

        assertEquals(PageContentFailure.CONTENT_TOO_SHORT, short.contentFailure)
        assertEquals(26, short.contentLength)
        assertNull(enough.contentFailure)
        assertNull(enough.contentLength)
    }

    @Test
    fun `extract는 상한보다 긴 제목과 설명을 줄이고 말줄임표를 붙인다`() {
        val url = startServer { it.respondHtml(200, ogPage(title = "가".repeat(301), description = "나".repeat(1_001))) }

        val metadata = extractor().extract(url)

        assertEquals("가".repeat(299) + "…", metadata.title)
        assertEquals("나".repeat(999) + "…", metadata.description)
    }

    @Test
    fun `extract는 상한과 같은 길이의 제목과 설명, 그림 주소를 그대로 둔다`() {
        val title = "가".repeat(300)
        val description = "나".repeat(1_000)
        val image = "https://example.com/".padEnd(2_048, 'a')
        val url = startServer { it.respondHtml(200, ogPage(title, description, image)) }

        val metadata = extractor().extract(url)

        assertEquals(title, metadata.title)
        assertEquals(description, metadata.description)
        assertEquals(image, metadata.ogImage)
    }

    @Test
    fun `extract는 너무 긴 그림 주소만 버리고 제목과 설명은 남긴다`() {
        val url = startServer { it.respondHtml(200, ogPage("제목", "설명", "https://example.com/".padEnd(2_049, 'a'))) }

        val metadata = extractor().extract(url)

        assertNull(metadata.ogImage)
        assertEquals("제목", metadata.title)
        assertEquals("설명", metadata.description)
    }

    // 이모지는 Char 두 개라 자르는 자리에 걸리면 반쪽이 남아 깨진 글자로 저장된다
    @Test
    fun `extract는 자르는 자리에 걸린 이모지를 반으로 나누지 않는다`() {
        val url = startServer { it.respondHtml(200, ogPage(title = "가".repeat(298) + "😀".repeat(5), description = "설명")) }

        assertEquals("가".repeat(298) + "…", extractor().extract(url).title)
    }

    private fun ogPage(title: String, description: String, image: String = "https://example.com/a.png") = """
        <html><head>
          <meta property="og:title" content="$title">
          <meta property="og:description" content="$description">
          <meta property="og:image" content="$image">
        </head></html>
    """.trimIndent()
}
