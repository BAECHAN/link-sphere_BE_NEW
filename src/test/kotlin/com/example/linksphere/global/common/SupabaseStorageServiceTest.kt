package com.example.linksphere.global.common

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.InetSocketAddress
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Supabase에 실제로 나가는 요청을 로컬 HttpServer로 본다(SafeConnectTest와 같은 방식). 응답하지 않을 때 호출이 끝없이 멈추지
 * 않는지(기본 생성자 RestTemplate()에는 타임아웃이 없어 부른 쪽이 Lambda 제한시간까지 붙잡혔다)와, 지우기·목록 요청의
 * 메서드·경로·헤더·본문을 확인한다. 뒤의 두 가지는 HTTP 클라이언트를 바꿔도 요청이 같은지 보려고 더했다.
 */
class SupabaseStorageServiceTest {

    private class Received(val method: String, val path: String, val authorization: String?, val apiKey: String?, val contentType: String?, val body: String)

    private lateinit var server: HttpServer
    private val release = CountDownLatch(1)
    private val received = CopyOnWriteArrayList<Received>()
    private val mapper = jacksonObjectMapper()

    @AfterEach
    fun tearDown() {
        release.countDown()
        server.stop(0)
    }

    /** 받은 요청을 적어 두고, 몇 번째 요청인지(0부터)에 따라 [responseFor]가 준 JSON을 200으로 돌려준다. */
    private fun startServer(responseFor: (Int) -> String): SupabaseStorageService {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders
            val body = exchange.requestBody.readAllBytes().toString(Charsets.UTF_8)

            received += Received(exchange.requestMethod, exchange.requestURI.path, headers.getFirst("Authorization"), headers.getFirst("apikey"), headers.getFirst("Content-Type"), body)

            val response = responseFor(received.size - 1).toByteArray()

            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()

        return SupabaseStorageService("http://127.0.0.1:${server.address.port}", "test-key", "test-bucket")
    }

    private fun publicUrl(name: String) = "http://127.0.0.1:${server.address.port}/storage/v1/object/public/test-bucket/$name"

    @Test
    fun `스토리지가 응답하지 않으면 목록 조회가 읽기 타임아웃 뒤 실패한다`() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            // 응답을 보내지 않고 붙잡아 둔다 - 테스트가 끝나면 tearDown이 풀어 준다
            release.await(30, TimeUnit.SECONDS)
            exchange.close()
        }
        server.start()
        val service = SupabaseStorageService("http://127.0.0.1:${server.address.port}", "test-key", "test-bucket")

        // 읽기 타임아웃보다 넉넉하되 "끝없이 멈춤"은 잡을 만큼만 기다린다
        assertTimeoutPreemptively(Duration.ofSeconds(20)) {
            assertThrows(RuntimeException::class.java) { service.listAllObjects() }
        }
    }

    @Test
    fun `지우기는 버킷 경로로 DELETE를 보내고 이 버킷의 파일 이름만 중복 없이 본문에 싣는다`() {
        val service = startServer { "[]" }

        service.deleteObjectsByPublicUrls(listOf(publicUrl("a.png"), publicUrl("a.png"), "https://example.com/other.png", publicUrl("b.jpg")))

        assertEquals(1, received.size)

        val request = received.single()

        assertEquals("DELETE", request.method)
        assertEquals("/storage/v1/object/test-bucket", request.path)
        assertEquals("Bearer test-key", request.authorization)
        assertEquals("test-key", request.apiKey)
        assertEquals("application/json", request.contentType)
        assertEquals(mapper.readTree("""{"prefixes":["a.png","b.jpg"]}"""), mapper.readTree(request.body))
    }

    @Test
    fun `목록은 100개가 찬 쪽이면 다음 offset으로 다시 묻고 생성 시각의 두 표기를 모두 읽는다`() {
        val firstPage =
            List(100) { i ->
                when (i) {
                    0 -> """{"name":"f0.png","created_at":"2026-01-01T00:00:00Z"}"""
                    1 -> """{"name":"f1.png","created_at":"2026-01-02T00:00:00+00:00"}"""
                    2 -> """{"name":"folder"}"""
                    else -> """{"name":"f$i.png","created_at":"2026-01-03T00:00:00Z"}"""
                }
            }.joinToString(",", "[", "]")
        val service = startServer { index -> if (index == 0) firstPage else """[{"name":"last.png","created_at":"2026-01-04T00:00:00Z"}]""" }

        val objects = service.listAllObjects()

        assertEquals(2, received.size)
        received.forEachIndexed { index, request ->
            assertEquals("POST", request.method)
            assertEquals("/storage/v1/object/list/test-bucket", request.path)
            assertEquals("Bearer test-key", request.authorization)
            assertEquals("test-key", request.apiKey)
            assertEquals("application/json", request.contentType)
            assertEquals(
                mapper.readTree("""{"prefix":"","limit":100,"offset":${index * 100},"sortBy":{"column":"name","order":"asc"}}"""),
                mapper.readTree(request.body),
            )
        }

        assertEquals(101, objects.size)
        assertEquals(publicUrl("f0.png"), objects[0].publicUrl)
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), objects[0].createdAt)
        assertEquals(Instant.parse("2026-01-02T00:00:00Z"), objects[1].createdAt)
        assertNull(objects[2].createdAt)
        assertEquals(publicUrl("last.png"), objects[100].publicUrl)
    }
}
