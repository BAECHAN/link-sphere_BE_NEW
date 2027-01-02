package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidImageException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.exception.UploadedImageNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitRepository
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.aws.ImageBucket
import com.example.linksphere.infra.aws.S3ImageStorage
import com.example.linksphere.support.PostgresIntegrationTest
import com.example.linksphere.support.emptyDatabase
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.TestingAuthenticationToken
import org.testcontainers.containers.GenericContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.S3Exception
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 업로드 기록(실제 Postgres)과 두 버킷(S3 호환 서버)을 함께 본다. 검사 함수가 할 일은 결과 파일을 직접 써서 대신한다.
@PostgresIntegrationTest
class ImageUploadIntegrationTest {

    companion object {
        private const val QUARANTINE = "quarantine"
        private const val SITE = "site"

        private val s3Server = GenericContainer("versity/versitygw:v1.12.0")
            .withExposedPorts(7070)
            .withEnv(mapOf("ROOT_ACCESS_KEY" to "test", "ROOT_SECRET_KEY" to "testtest"))
            .withCreateContainerCmdModifier { it.withEntrypoint("sh") }
            .withCommand("-c", "mkdir -p /tmp/gw/$QUARANTINE /tmp/gw/$SITE && versitygw --port :7070 posix /tmp/gw")

        private val credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "testtest"))
        private lateinit var s3: S3Client
        private lateinit var presigner: S3Presigner

        @JvmStatic
        @BeforeAll
        fun startS3() {
            s3Server.start()
            val endpoint = URI.create("http://${s3Server.host}:${s3Server.getMappedPort(7070)}")
            s3 = S3Client.builder().endpointOverride(endpoint).region(Region.US_EAST_1).credentialsProvider(credentials)
                .httpClientBuilder(UrlConnectionHttpClient.builder()).forcePathStyle(true).build()
            presigner = S3Presigner.builder().endpointOverride(endpoint).region(Region.US_EAST_1).credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build()
        }

        @JvmStatic
        @AfterAll
        fun stopS3() = s3Server.stop()
    }

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Autowired private lateinit var repository: UploadedImageRepository

    @Autowired private lateinit var rateLimitRepository: RateLimitRepository

    private lateinit var storage: S3ImageStorage
    private lateinit var service: ImageUploadService
    private val member = UUID.randomUUID()
    private val png = "png-bytes".toByteArray()

    @BeforeEach
    fun setUp() {
        jdbc.update("INSERT INTO members (id) VALUES (?)", member)
        storage = S3ImageStorage(
            ImageBucket(QUARANTINE) { s3 },
            ImageBucket(SITE) { s3 },
            "uploads/",
            ObjectMapper(),
            { presigner },
        )
        service = ImageUploadService(
            repository,
            storage,
            UploadedImageUrls("https://linksphere.click/uploads/"),
            UploadedImageCleaner(repository, storage),
            mock(CommentImageService::class.java),
        )
    }

    @Test
    fun `검사를 통과하면 사본 3개를 공개 버킷에 옮기고 READY로 남긴다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", png.size.toLong()))
        repository.flush()

        assertEquals(200, put(upload.uploadUrl, png, "image/png"))
        assertEquals(ImageUploadStatusResponse("PROCESSING", null), service.complete(member, upload.uploadId))
        assertEquals("PENDING", row(upload.uploadId)["status"])

        listOf("", "_800", "_160").forEach { write("processed/${upload.uploadId}/image$it.webp", "webp$it") }
        write("processed/${upload.uploadId}/result.json", """{"status":"READY","source":{"format":"png","width":1,"height":1,"frames":1}}""")

        val ready = ImageUploadStatusResponse("READY", "https://linksphere.click/uploads/${upload.uploadId}.webp")
        assertEquals(ready, service.complete(member, upload.uploadId))
        assertEquals("READY", row(upload.uploadId)["status"])
        assertNotNull(row(upload.uploadId)["completed_at"])
        listOf("", "_800", "_160").forEach { suffix ->
            val copied = s3.getObjectAsBytes { it.bucket(SITE).key("uploads/${upload.uploadId}$suffix.webp") }
            assertArrayEquals("webp$suffix".toByteArray(), copied.asByteArray())
            assertEquals("image/webp", copied.response().contentType())
            assertEquals("public, s-maxage=86400, max-age=31536000", copied.response().cacheControl())
        }

        val firstCompletedAt = row(upload.uploadId)["completed_at"]
        assertEquals(ready, service.complete(member, upload.uploadId))
        assertEquals(firstCompletedAt, row(upload.uploadId)["completed_at"])
    }

    @Test
    fun `사본 하나를 못 옮기면 PENDING으로 남고 다음 확인 때 다시 옮긴다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", png.size.toLong()))
        repository.flush()
        listOf("", "_160").forEach { write("processed/${upload.uploadId}/image$it.webp", "webp$it") }
        write("processed/${upload.uploadId}/result.json", """{"status":"READY"}""")

        assertThrows(S3Exception::class.java) { service.complete(member, upload.uploadId) }
        assertEquals("PENDING", row(upload.uploadId)["status"])

        write("processed/${upload.uploadId}/image_800.webp", "webp_800")
        assertEquals("READY", service.complete(member, upload.uploadId).status)
        assertEquals(3, s3.listObjectsV2 { it.bucket(SITE).prefix("uploads/${upload.uploadId}") }.keyCount())
    }

    @Test
    fun `거절되면 이유를 남기고 공개 버킷에는 아무것도 옮기지 않는다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", png.size.toLong()))
        repository.flush()
        write("processed/${upload.uploadId}/result.json", """{"status":"REJECTED","reason":"NOT_IMAGE"}""")

        repeat(2) {
            assertEquals("NOT_IMAGE", assertThrows(InvalidImageException::class.java) { service.complete(member, upload.uploadId) }.reason)
        }

        assertEquals("REJECTED", row(upload.uploadId)["status"])
        assertEquals("NOT_IMAGE", row(upload.uploadId)["reason"])
        assertEquals(0, s3.listObjectsV2 { it.bucket(SITE).prefix("uploads/${upload.uploadId}") }.keyCount())
    }

    @Test
    fun `서명한 형식이나 크기와 다른 파일은 저장소가 거절한다`() {
        val url = service.createUpload(member, ImageUploadRequest("image/png", png.size.toLong())).uploadUrl

        assertEquals(403, put(url, png, "text/html"))
        assertEquals(403, put(url, png + 1, "image/png"))
        assertEquals(200, put(url, png, "image/png"))
    }

    // 한도는 주소를 줄 때 센다. 주소 하나로 여러 번 올릴 수 있으면 한도를 넘겨 올릴 수 있다.
    @Test
    fun `받은 주소로는 한 번만 올릴 수 있고 처음 올린 파일이 남는다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", png.size.toLong()))
        val other = "other-png".toByteArray()

        assertEquals(403, put(upload.uploadUrl, png, "image/png", ifNoneMatch = null))
        assertEquals(200, put(upload.uploadUrl, png, "image/png"))
        assertEquals(412, put(upload.uploadUrl, other, "image/png"))
        assertArrayEquals(png, s3.getObjectAsBytes { it.bucket(QUARANTINE).key("incoming/${upload.uploadId}") }.asByteArray())
    }

    @Test
    fun `1분에 10장까지 받고 막힌 시도는 한 시간 몫을 쓰지 않는다`() {
        val controller = ImageUploadController(service, RateLimitService(rateLimitRepository))
        val authentication = TestingAuthenticationToken(member.toString(), null)
        val request = ImageUploadRequest("image/png", 1)

        // 창이 바뀌는 순간에 걸치면 횟수가 둘로 나뉜다. 다음 분이 5초 안이면 넘긴 뒤 시작한다.
        val secondsLeft = 60 - Instant.now().epochSecond % 60
        if (secondsLeft <= 5) {
            Thread.sleep(secondsLeft * 1000)
        }

        repeat(10) { controller.createUpload(request, authentication) }
        repeat(2) {
            val blocked = assertThrows(RateLimitExceededException::class.java) { controller.createUpload(request, authentication) }
            assertEquals(ErrorCode.UPLOAD_LIMIT_PER_MINUTE, blocked.code)
            assertTrue(blocked.retryAfterSeconds!! in 1..60)
        }

        assertEquals(10, jdbc.queryForObject("SELECT hit_count FROM auth_rate_limits WHERE bucket_key = ?", Int::class.java, "upload:member:$member"))
        assertEquals(10, jdbc.queryForObject("SELECT count(*) FROM uploaded_images WHERE member_id = ?", Int::class.java, member))
    }

    @Test
    fun `남의 업로드는 없는 것으로 답한다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", 1))
        repository.flush()

        assertThrows(UploadedImageNotFoundException::class.java) { service.complete(UUID.randomUUID(), upload.uploadId) }
    }

    @Test
    fun `회원을 지우면 기록도 지워지고 표를 지워도 다른 표는 그대로다`() {
        val upload = service.createUpload(member, ImageUploadRequest("image/png", 1))
        repository.flush()
        assertNull(row(upload.uploadId)["completed_at"])

        jdbc.update("DELETE FROM members WHERE id = ?", member)
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM uploaded_images WHERE id = ?", Int::class.java, upload.uploadId))

        // 되돌리기 SQL이다. 이 표를 가리키는 것이 있으면 CASCADE 없이는 실패한다. 표는 주인만 지울 수 있어 따로 만든 DB에서 실행한다.
        val database = postgres.emptyDatabase("uploaded_images_rollback")
        Flyway.configure().dataSource(database.dataSource).defaultSchema("flyway").load().migrate()
        database.execute("DROP TABLE public.uploaded_images")
    }

    // 댓글을 쓰는 동안에는 올린 사진을 가리키는 댓글이 아직 없다. 시각을 보지 않으면 그 사진까지 정리된다(OrphanImageGCService)
    @Test
    fun `올린 지 24시간이 지난 기록만 정리 대상으로 찾는다`() {
        val now = Instant.now()
        val (old, recent) = listOf(25L, 23L).map { hoursAgo ->
            UUID.randomUUID().also {
                jdbc.update("INSERT INTO uploaded_images (id, member_id, status, created_at) VALUES (?, ?, 'READY', ?)", it, member, Timestamp.from(now.minus(Duration.ofHours(hoursAgo))))
            }
        }

        val found = repository.findIdsCreatedBefore(now.minus(Duration.ofHours(24)))

        assertEquals(mapOf("25시간 전" to true, "23시간 전" to false), mapOf("25시간 전" to (old in found), "23시간 전" to (recent in found)))
    }

    @Test
    fun `지우면 그 이미지의 사본만 사라지고 이미 없는 사본이 섞여도 실패하지 않는다`() {
        val (removed, kept, neverCopied) = List(3) { UUID.randomUUID() }
        listOf(removed, kept).forEach { id ->
            listOf("", "_800", "_160").forEach { suffix -> s3.putObject({ it.bucket(SITE).key("uploads/$id$suffix.webp") }, RequestBody.fromString("webp")) }
        }

        storage.delete(listOf(removed, neverCopied))

        assertEquals(0, s3.listObjectsV2 { it.bucket(SITE).prefix("uploads/$removed") }.keyCount())
        assertEquals(3, s3.listObjectsV2 { it.bucket(SITE).prefix("uploads/$kept") }.keyCount())
    }

    private fun row(id: UUID): Map<String, Any?> = jdbc.queryForMap("SELECT status, reason, completed_at FROM uploaded_images WHERE id = ?", id)

    private fun write(key: String, body: String) = s3.putObject({ it.bucket(QUARANTINE).key(key) }, RequestBody.fromString(body))

    private fun put(url: String, body: ByteArray, contentType: String, ifNoneMatch: String? = "*"): Int {
        val request = HttpRequest.newBuilder(URI.create(url)).header("Content-Type", contentType).PUT(HttpRequest.BodyPublishers.ofByteArray(body))
        ifNoneMatch?.let { request.header("If-None-Match", it) }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode()
    }
}
