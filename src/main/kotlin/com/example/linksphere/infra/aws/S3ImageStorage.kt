package com.example.linksphere.infra.aws

import com.example.linksphere.global.storage.ImageCheckResult
import com.example.linksphere.global.storage.ImageStorage
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.CopyObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.MetadataDirective
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.ObjectIdentifier
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import java.time.Duration
import java.util.UUID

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
    private val objectMapper: ObjectMapper,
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
        ImageBucket(quarantineBucket) { clientIn(quarantineRegion) },
        ImageBucket(bucket) { clientIn(region) },
        keyPrefix,
        objectMapper,
        { S3Presigner.builder().region(Region.of(quarantineRegion)).build() },
    )

    override val enabled = true

    // 실제 클라이언트는 복원 뒤 첫 호출에서 만든다(S3ThumbnailStorage와 같다)
    private val quarantineClient by lazy(quarantine.client)
    private val siteClient by lazy(site.client)
    private val presigner by lazy(presignerFactory)

    override fun createUploadUrl(id: UUID, contentType: String, size: Long): String {
        val put = PutObjectRequest.builder().bucket(quarantine.name).key("incoming/$id").contentType(contentType).contentLength(size).build()
        val request = PutObjectPresignRequest.builder().signatureDuration(UPLOAD_URL_TTL).putObjectRequest(put).build()
        return presigner.presignPutObject(request).url().toString()
    }

    override fun findCheckResult(id: UUID): ImageCheckResult? {
        val request = GetObjectRequest.builder().bucket(quarantine.name).key("processed/$id/result.json").build()
        val json =
            try {
                quarantineClient.getObjectAsBytes(request).asByteArray()
            } catch (_: NoSuchKeyException) {
                return null
            }
        val result = objectMapper.readTree(json)
        return when (val status = result.path("status").asText()) {
            "READY" -> ImageCheckResult(rejectedReason = null)
            "REJECTED" -> ImageCheckResult(rejectedReason = result.path("reason").asText())
            else -> throw IllegalStateException("unknown image check status: $status")
        }
    }

    override fun publish(id: UUID) {
        SIZES.forEach { suffix ->
            siteClient.copyObject(
                CopyObjectRequest.builder()
                    .sourceBucket(quarantine.name)
                    .sourceKey("processed/$id/image$suffix.webp")
                    .destinationBucket(site.name)
                    .destinationKey("$keyPrefix$id$suffix.webp")
                    // 이름에 매번 새 id가 들어가 내용이 바뀌지 않는다. CloudFront(s-maxage)만 하루로 줄여, 지운 이미지가 주소로 열리는
                    // 기간을 하루로 묶는다(https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/Expiration.html)
                    .metadataDirective(MetadataDirective.REPLACE)
                    .contentType("image/webp")
                    .cacheControl("public, s-maxage=86400, max-age=31536000")
                    .build(),
            )
        }
    }

    override fun delete(ids: List<UUID>) {
        // 한 번에 1,000개까지 지울 수 있다(https://docs.aws.amazon.com/AmazonS3/latest/API/API_DeleteObjects.html). 정리 작업은 100장(300개)씩 부른다.
        val keys = ids.flatMap { id -> SIZES.map { suffix -> ObjectIdentifier.builder().key("$keyPrefix$id$suffix.webp").build() } }
        val response = siteClient.deleteObjects { it.bucket(site.name).delete { delete -> delete.objects(keys).quiet(true) } }

        // 일부만 실패해도 응답은 200이고 실패한 이름이 본문에 온다.
        check(!response.hasErrors()) { "failed to delete: ${response.errors().map { "${it.key()} ${it.code()}" }}" }
    }

    companion object {
        private val UPLOAD_URL_TTL = Duration.ofMinutes(10)
        private val SIZES = listOf("", "_800", "_160")

        private fun clientIn(region: String): S3Client = S3Client.builder()
            .region(Region.of(region))
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .overrideConfiguration { it.apiCallTimeout(Duration.ofSeconds(10)) }
            .build()
    }
}
