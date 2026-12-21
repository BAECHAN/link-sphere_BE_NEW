package com.example.linksphere.infra.aws

import com.example.linksphere.global.storage.ImageCheckResult
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.http.AbortableInputStream
import software.amazon.awssdk.http.ExecutableHttpRequest
import software.amazon.awssdk.http.HttpExecuteRequest
import software.amazon.awssdk.http.HttpExecuteResponse
import software.amazon.awssdk.http.SdkHttpClient
import software.amazon.awssdk.http.SdkHttpMethod
import software.amazon.awssdk.http.SdkHttpRequest
import software.amazon.awssdk.http.SdkHttpResponse
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.S3Exception
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// 사본 3개가 실제 저장소에 옮겨지는지는 ImageUploadIntegrationTest가 본다. 여기서는 요청이 나가는 때만 가짜 응답으로 본다.
class S3ImageStorageTest {

    @Test
    fun `사본 3개의 복사 요청을 동시에 보낸다`() {
        // 셋이 모두 와야 풀린다. 하나씩 보내면 첫 요청이 혼자 기다리다 실패한다.
        val allArrived = CyclicBarrier(3)
        val storage =
            storageWith {
                allArrived.await(3, TimeUnit.SECONDS)
                COPIED
            }

        storage.copyToPublic(UUID.randomUUID())
    }

    @Test
    fun `하나가 실패해도 나머지가 끝난 뒤에 S3의 예외를 그대로 던진다`() {
        val finished = AtomicInteger()
        val storage =
            storageWith { request ->
                if (request.encodedPath().endsWith("_800.webp")) {
                    DENIED
                } else {
                    Thread.sleep(300)
                    finished.incrementAndGet()
                    COPIED
                }
            }

        val thrown = assertThrows(S3Exception::class.java) { storage.copyToPublic(UUID.randomUUID()) }

        assertEquals("AccessDenied", thrown.awsErrorDetails().errorCode())
        assertEquals(2, finished.get())
    }

    @Test
    fun `연습은 가짜 자격 증명으로 조회 한 번과 복사 세 번을 지난다`() {
        val requests = ConcurrentLinkedQueue<SdkHttpRequest>()

        S3ImageStorage.rehearse(
            FakeHttpClient { request ->
                requests.add(request)
                if (request.method() == SdkHttpMethod.GET) MISSING else COPIED
            },
        )

        assertEquals(mapOf(SdkHttpMethod.GET to 1, SdkHttpMethod.PUT to 3), requests.groupingBy { it.method() }.eachCount())
        requests.forEach { request ->
            val authorization = request.firstMatchingHeader("Authorization").orElse("")
            assertTrue(authorization.contains("Credential=warmup/"), authorization)
        }
    }

    @Test
    fun `운영에서 쓰는 준비된 응답으로 연습이 끝까지 돈다`() {
        assertDoesNotThrow { S3ImageStorage.rehearse() }
    }

    @Test
    fun `검사 결과 파일의 통과와 거절을 읽는다`() {
        assertEquals(ImageCheckResult(rejectedReason = null), checkResultOf("""{"status":"READY"}"""))
        assertEquals(ImageCheckResult(rejectedReason = "too-large"), checkResultOf("""{"status":"REJECTED","reason":"too-large"}"""))
        assertEquals(ImageCheckResult(rejectedReason = null), checkResultOf("""{"status":"READY"} 끝"""))
    }

    @Test
    fun `거절 이유가 없거나 글자가 아니어도 거절로 읽는다`() {
        listOf("", ""","reason":null""", ""","reason":1""", ""","reason":["too-large"]""").forEach { reason ->
            assertNotNull(checkResultOf("""{"status":"REJECTED"$reason}""")!!.rejectedReason, reason)
        }
    }

    @Test
    fun `검사 결과 파일의 상태를 모르면 통과시키지 않는다`() {
        listOf("{}", """{"status":null}""", """{"status":1}""", """{"status":["READY"]}""").forEach { json ->
            assertThrows(IllegalStateException::class.java, { checkResultOf(json) }, json)
        }
    }

    private fun checkResultOf(json: String) = storageWith { 200 to json }.findCheckResult(UUID.randomUUID())

    private fun storageWith(respond: (SdkHttpRequest) -> Pair<Int, String>): S3ImageStorage {
        val client =
            S3Client.builder()
                .region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .httpClient(FakeHttpClient(respond))
                .build()
        val bucket = ImageBucket("test") { client }
        return S3ImageStorage(bucket, bucket, "uploads/", ObjectMapper()) { throw AssertionError("주소는 만들지 않는다") }
    }

    private class FakeHttpClient(private val respond: (SdkHttpRequest) -> Pair<Int, String>) : SdkHttpClient {
        override fun prepareRequest(request: HttpExecuteRequest) = object : ExecutableHttpRequest {
            override fun call(): HttpExecuteResponse {
                val (status, body) = respond(request.httpRequest())
                return HttpExecuteResponse.builder()
                    .response(SdkHttpResponse.builder().statusCode(status).putHeader("Content-Type", "application/xml").build())
                    .responseBody(AbortableInputStream.create(body.byteInputStream()))
                    .build()
            }

            override fun abort() = Unit
        }

        override fun close() = Unit
    }

    private companion object {
        val COPIED = 200 to "<CopyObjectResult><ETag>\"etag\"</ETag></CopyObjectResult>"
        val MISSING = 404 to "<Error><Code>NoSuchKey</Code><Message>missing</Message></Error>"
        val DENIED = 403 to "<Error><Code>AccessDenied</Code><Message>denied</Message></Error>"
    }
}
