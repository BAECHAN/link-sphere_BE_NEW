package com.example.linksphere.global.common

import com.fasterxml.jackson.annotation.JsonProperty
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/**
 * 2026-12-16 전에 올린 이미지가 남아 있는 Supabase Storage. 새 이미지는 여기에 올리지 않는다(`ImageUploadService`) -
 * 남은 이미지를 우리 것으로 알아보고 지우는 일만 한다.
 */
@Component
class SupabaseStorageClient(
    @Value("\${supabase.url}") private val supabaseUrl: String,
    @Value("\${supabase.key}") private val supabaseKey: String,
    @Value("\${supabase.bucket}") private val bucketName: String,
) {
    private val logger = LoggerFactory.getLogger(SupabaseStorageClient::class.java)

    // 타임아웃을 주지 않은 SimpleClientHttpRequestFactory는 연결·읽기 타임아웃이 없다(spring-web 6.2.14는 값이 -1이면
    // 설정하지 않는다) - Supabase가 응답을 멈추면 부른 쪽이 Lambda 제한시간(120초)까지 붙잡힌다. 요청 경로 최악 13초 <
    // CloudFront origin 30초, 고아 이미지 GC 최악 90+13초 < 120초가 되게 잡았다(실측 지연 데이터는 없는 판단값,
    // docs/plans/2026-10-25-be-architecture-audit.md PR-S). RestTemplate(Spring 8에서 삭제)에서 옮길 때 DELETE+본문을 보내는
    // 층이 바뀌지 않게 같은 팩토리를 그대로 넘겼다(docs/plans/2026-12-21-kotlin-deprecation-warnings.md).
    private val restClient =
        RestClient.builder()
            .requestFactory(
                SimpleClientHttpRequestFactory().apply {
                    setConnectTimeout(Duration.ofSeconds(3))
                    setReadTimeout(Duration.ofSeconds(10))
                },
            )
            .build()
    private val publicUrlPrefix = "$supabaseUrl/storage/v1/object/public/$bucketName/"

    // 이미지는 버킷 루트에 "<uuid>.<확장자>"로 올렸다
    private val imageUrl = Regex(Regex.escape(publicUrlPrefix) + "[0-9a-f-]{36}\\.[a-z]{3,4}")

    /** 버킷 객체 하나. createdAt은 폴더 같은 가상 항목이면 비어 있다. */
    data class StoredObject(val publicUrl: String, val createdAt: Instant?)

    private data class StorageObjectApiResponse(
        val name: String,
        @JsonProperty("created_at") val createdAt: String? = null,
    )

    /** 이 버킷의 공개 URL 형태(`.../object/public/$bucketName/...`)인지 여부. 외부 링크는 false. */
    fun isManagedUrl(url: String): Boolean = url.startsWith(publicUrlPrefix)

    /** 이 버킷에 올린 이미지 하나의 주소인가. 다른 글자와 붙어 있으면 아니다. */
    fun isImageUrl(url: String): Boolean = imageUrl.matches(url)

    /**
     * 댓글/아바타 이미지 등 이 버킷에 업로드된 공개 URL들을 스토리지에서 삭제한다.
     * 게시글·댓글 삭제에 딸린 정리 작업이라 실패해도 본 삭제 트랜잭션은 막지 않고 로그만 남긴다.
     */
    fun deleteObjectsByPublicUrls(urls: Collection<String>) {
        val fileNames = urls.filter { isManagedUrl(it) }.map { it.removePrefix(publicUrlPrefix) }.distinct()
        if (fileNames.isEmpty()) return

        val deleteUrl = "$supabaseUrl/storage/v1/object/$bucketName"

        try {
            restClient.method(HttpMethod.DELETE)
                .uri(deleteUrl)
                .header("Authorization", "Bearer $supabaseKey")
                .header("apikey", supabaseKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("prefixes" to fileNames))
                .retrieve()
                .toBodilessEntity()
        } catch (e: Exception) {
            logger.error("Failed to delete storage objects. fileNames: {}", fileNames, e)
        }
    }

    /**
     * 버킷에 있는 모든 객체의 공개 URL과 생성 시각을 페이지네이션을 따라가며 전부 모은다.
     * 고아 이미지 정리(OrphanImageGCService) 전용 — 일반 요청 경로에서는 쓰지 않는다.
     */
    fun listAllObjects(): List<StoredObject> {
        val listUrl = "$supabaseUrl/storage/v1/object/list/$bucketName"
        val limit = 100
        var offset = 0
        val objects = mutableListOf<StorageObjectApiResponse>()

        while (true) {
            // prefix는 필수다 - 빠지면 400 "body must have required property 'prefix'"(2026-10-05 실측).
            // 파일은 버킷 루트에 "<uuid>.<확장자>"로 놓이므로 빈 문자열(루트)로 연다.
            val body =
                mapOf(
                    "prefix" to "",
                    "limit" to limit,
                    "offset" to offset,
                    "sortBy" to mapOf("column" to "name", "order" to "asc"),
                )
            val page =
                try {
                    restClient.post()
                        .uri(listUrl)
                        .header("Authorization", "Bearer $supabaseKey")
                        .header("apikey", supabaseKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(Array<StorageObjectApiResponse>::class.java)
                        ?.toList() ?: emptyList()
                } catch (e: Exception) {
                    logger.error("Failed to list storage objects. offset: {}", offset, e)
                    throw RuntimeException("Failed to list storage objects")
                }

            objects += page
            if (page.size < limit) break
            offset += limit
        }

        return objects.map { StoredObject("$publicUrlPrefix${it.name}", it.createdAt?.let(::parseInstantOrNull)) }
    }

    // Supabase는 created_at을 "...Z"나 "+00:00" 오프셋으로 준다 - 둘 다 받도록 OffsetDateTime으로 읽는다.
    private fun parseInstantOrNull(value: String): Instant? = runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()
}
