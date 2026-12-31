package com.example.linksphere.infra.aws

import com.example.linksphere.global.storage.ImageCheckResult
import com.example.linksphere.global.storage.ImageStorage
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.http.AbortableInputStream
import software.amazon.awssdk.http.ExecutableHttpRequest
import software.amazon.awssdk.http.HttpExecuteRequest
import software.amazon.awssdk.http.HttpExecuteResponse
import software.amazon.awssdk.http.SdkHttpClient
import software.amazon.awssdk.http.SdkHttpMethod
import software.amazon.awssdk.http.SdkHttpResponse
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3ClientBuilder
import software.amazon.awssdk.services.s3.model.CopyObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.MetadataDirective
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.ObjectIdentifier
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** 격리 버킷(도쿄)과 공개 버킷(서울)의 리전이 다를 수 있어 클라이언트를 따로 둔다. */
class ImageBucket(val name: String, val client: () -> S3Client)

/**
 * 운영용 — 올라온 파일은 격리 버킷이 받고, 검사를 통과한 사본만 FE 버킷의 `uploads/`로 복사한다. API Lambda 역할에는 격리 버킷의
 * `incoming/` 쓰기, `processed/` 읽기, 버킷 전체 목록과 FE 버킷 `uploads/` 쓰기·삭제만 있다(infra `lib/baseline-stack.ts`). 목록 권한이
 * 있어야 아직 없는 결과 파일이 403이 아니라 404로 온다. LambdaHandler가 init에서 `app.image-upload.storage=s3`를 넣어 이 구현을 고른다.
 */
@Component
@ConditionalOnProperty(name = ["app.image-upload.storage"], havingValue = "s3")
class S3ImageStorage internal constructor(
    private val quarantine: ImageBucket,
    private val site: ImageBucket,
    private val keyPrefix: String,
    objectMapper: ObjectMapper,
    presignerFactory: () -> S3Presigner,
) : ImageStorage {

    @Autowired
    constructor(
        @Value("\${app.image-upload.quarantine-bucket}") quarantineBucket: String,
        @Value("\${app.image-upload.quarantine-region}") quarantineRegion: String,
        @Value("\${app.image-upload.bucket}") bucket: String,
        @Value("\${app.image-upload.region}") region: String,
        @Value("\${app.image-upload.key-prefix}") keyPrefix: String,
        objectMapper: ObjectMapper,
    ) : this(
        ImageBucket(quarantineBucket) { clientIn(quarantineRegion).httpClientBuilder(UrlConnectionHttpClient.builder()).build() },
        ImageBucket(bucket) { clientIn(region).httpClientBuilder(UrlConnectionHttpClient.builder()).build() },
        keyPrefix,
        objectMapper,
        { S3Presigner.builder().region(Region.of(quarantineRegion)).build() },
    )

    override val enabled = true

    private val logger = LoggerFactory.getLogger(S3ImageStorage::class.java)

    // 검사 함수가 쓴 결과 파일을 읽는다. 값 뒤에 글자가 남아도 예전처럼 앞의 값만 읽는다(Jackson 3은 기본으로 예외를 던진다)
    private val jsonReader = objectMapper.reader().without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

    // 첫 사용 구간 로그용 상태(docs/PERFORMANCE.md 4.7). 실행 환경당 요청은 한 번에 하나라 동기화하지 않는다.
    private var firstUploadUrlPending = true
    private var firstCopyPending = true

    // 실제 클라이언트는 복원 뒤 첫 호출에서 만든다(S3ThumbnailStorage와 같다)
    private val quarantineClient by lazy(quarantine.client)
    private val siteClient by lazy(site.client)
    private val presigner by lazy(presignerFactory)

    override fun createUploadUrl(id: UUID, contentType: String, size: Long): String {
        val isFirst = firstUploadUrlPending
        firstUploadUrlPending = false

        val startedAt = System.nanoTime()
        val presigner = this.presigner
        val clientReadyAt = System.nanoTime()
        val put =
            PutObjectRequest.builder()
                .bucket(quarantine.name)
                .key("incoming/$id")
                .contentType(contentType)
                .contentLength(size)
                // 같은 이름이 없을 때만 저장한다. 업로드 한도는 주소를 줄 때 세므로 주소 하나로 한 번만 올리게 한다
                .ifNoneMatch("*")
                .build()
        val request = PutObjectPresignRequest.builder().signatureDuration(UPLOAD_URL_TTL).putObjectRequest(put).build()
        val url = presigner.presignPutObject(request).url().toString()

        if (isFirst) {
            val finishedAt = System.nanoTime()
            logger.info(
                "[S3ImageStorage] 첫 업로드 주소 구간 - uploadId: $id, totalMs=${elapsedMillis(startedAt, finishedAt)}, " +
                    "clientMs=${elapsedMillis(startedAt, clientReadyAt)}, signMs=${elapsedMillis(clientReadyAt, finishedAt)}",
            )
        }

        return url
    }

    override fun findCheckResult(id: UUID): ImageCheckResult? {
        val request = GetObjectRequest.builder().bucket(quarantine.name).key("processed/$id/result.json").build()
        val json =
            try {
                quarantineClient.getObjectAsBytes(request).asByteArray()
            } catch (_: NoSuchKeyException) {
                return null
            }
        val result = jsonReader.readTree(json)
        return when (val status = result.path("status").asString("")) {
            "READY" -> ImageCheckResult(rejectedReason = null)
            "REJECTED" -> ImageCheckResult(rejectedReason = result.path("reason").asString(""))
            else -> throw IllegalStateException("unknown image check status: $status")
        }
    }

    // 셋을 동시에 옮긴다(서비스 클라이언트는 여러 스레드가 함께 써도 된다,
    // https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/best-practices.html). 하나가 실패해도 invokeAll이 나머지를 끝까지
    // 기다린다. 먼저 답하면 Lambda가 실행 환경을 얼려 남은 복사가 중간에 끊길 수 있다.
    override fun copyToPublic(id: UUID) {
        val isFirst = firstCopyPending
        firstCopyPending = false

        val startedAt = System.nanoTime()
        val client = siteClient
        val clientReadyAt = System.nanoTime()
        val copies =
            SIZES.map { suffix ->
                Callable {
                    val copyStartedAt = System.nanoTime()
                    client.copyObject(copyRequest(id, suffix))
                    elapsedMillis(copyStartedAt, System.nanoTime())
                }
            }
        val threads = Executors.newFixedThreadPool(SIZES.size)
        val copyMillis =
            try {
                threads.invokeAll(copies).map { it.get() }
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            } finally {
                threads.shutdown()
            }

        if (isFirst) {
            logger.info(
                "[S3ImageStorage] 첫 공개 구간 - uploadId: $id, totalMs=${elapsedMillis(startedAt, System.nanoTime())}, " +
                    "clientMs=${elapsedMillis(startedAt, clientReadyAt)}, copyMs=$copyMillis",
            )
        }
    }

    private fun copyRequest(id: UUID, suffix: String): CopyObjectRequest = CopyObjectRequest.builder()
        .sourceBucket(quarantine.name)
        .sourceKey("processed/$id/image$suffix.webp")
        .destinationBucket(site.name)
        .destinationKey("$keyPrefix$id$suffix.webp")
        // 이름에 매번 새 id가 들어가 내용이 바뀌지 않는다. CloudFront(s-maxage)만 하루로 줄여, 지운 이미지가 주소로 열리는
        // 기간을 하루로 묶는다(https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/Expiration.html)
        .metadataDirective(MetadataDirective.REPLACE)
        .contentType("image/webp")
        .cacheControl("public, s-maxage=86400, max-age=31536000")
        .build()

    override fun delete(ids: List<UUID>) {
        // 한 번에 1,000개까지 지울 수 있다(https://docs.aws.amazon.com/AmazonS3/latest/API/API_DeleteObjects.html). 정리 작업은 100장(300개)씩 부른다.
        val keys = ids.flatMap { id -> SIZES.map { suffix -> ObjectIdentifier.builder().key("$keyPrefix$id$suffix.webp").build() } }
        val response = siteClient.deleteObjects { it.bucket(site.name).delete { delete -> delete.objects(keys).quiet(true) } }

        // 일부만 실패해도 응답은 200이고 실패한 이름이 본문에 온다.
        check(!response.hasErrors()) { "failed to delete: ${response.errors().map { "${it.key()} ${it.code()}" }}" }
    }

    private fun elapsedMillis(fromNanos: Long, toNanos: Long): Long = (toNanos - fromNanos) / 1_000_000

    companion object {
        private val UPLOAD_URL_TTL = Duration.ofMinutes(10)
        private val SIZES = listOf("", "_800", "_160")

        private fun clientIn(region: String): S3ClientBuilder = S3Client.builder()
            .region(Region.of(region))
            .overrideConfiguration { it.apiCallTimeout(Duration.ofSeconds(10)) }

        /**
         * 첫 업로드가 떠안던 준비를 스냅샷 전에 해 둔다 - 주소 만들기, 아직 없는 검사 결과 읽기, 복사를 실제와 같은 코드로 한 번씩 지난다.
         *
         * `SdkWarmUp`은 S3에서 `listBuckets`만 지나 이 셋을 덮지 못한다(s3 2.59.11 `S3WarmUpProvider`를 `javap`로 확인). 가짜 자격 증명과 준비된
         * 응답만 쓰므로 네트워크를 쓰지 않고, 여기서 만든 클라이언트는 닫아 실제 요청에 쓰이지 않는다. 구간 로그의 uploadId가 모두 0이면
         * 이 연습이 남긴 줄이다.
         */
        internal fun rehearse(httpClient: SdkHttpClient = CannedS3HttpClient) {
            val id = UUID(0, 0)
            val credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("warmup", "warmup"))

            S3Presigner.builder().region(Region.AP_NORTHEAST_1).credentialsProvider(credentials).build().use { presigner ->
                clientIn("ap-northeast-2").credentialsProvider(credentials).httpClient(httpClient).build().use { client ->
                    val bucket = ImageBucket("warmup") { client }
                    val storage = S3ImageStorage(bucket, bucket, "uploads/", ObjectMapper()) { presigner }
                    storage.createUploadUrl(id, "image/png", 1)
                    storage.findCheckResult(id)
                    storage.copyToPublic(id)
                }
            }
        }
    }
}

/** 조회는 아직 없는 파일(404)로, 복사는 성공으로 답한다. 조회의 404는 검사가 끝나기 전에 확인할 때 실제로 오는 응답이다. */
private object CannedS3HttpClient : SdkHttpClient {
    private const val MISSING = "<Error><Code>NoSuchKey</Code><Message>warmup</Message></Error>"
    private const val COPIED = "<CopyObjectResult><ETag>\"warmup\"</ETag></CopyObjectResult>"

    override fun prepareRequest(request: HttpExecuteRequest) = object : ExecutableHttpRequest {
        override fun call(): HttpExecuteResponse {
            val (status, body) = if (request.httpRequest().method() == SdkHttpMethod.GET) 404 to MISSING else 200 to COPIED
            return HttpExecuteResponse.builder()
                .response(SdkHttpResponse.builder().statusCode(status).putHeader("Content-Type", "application/xml").build())
                .responseBody(AbortableInputStream.create(body.byteInputStream()))
                .build()
        }

        override fun abort() = Unit
    }

    override fun close() = Unit
}
