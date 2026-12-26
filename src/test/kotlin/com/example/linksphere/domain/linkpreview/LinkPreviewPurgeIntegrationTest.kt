package com.example.linksphere.domain.linkpreview

import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant

// 하루 지난 미리보기만 지우는지 실제 Postgres로 본다
@PostgresIntegrationTest
@Import(LinkPreviewService::class)
class LinkPreviewPurgeIntegrationTest {

    @Autowired private lateinit var service: LinkPreviewService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    // 다른 통합 테스트가 남긴 행(실행 시각 근처)이 지워지지 않게 과거를 지금으로 둔다
    private val now = Instant.parse("2020-01-10T00:00:00Z")

    @Test
    fun `purgeExpired는 하루가 지난 미리보기만 지운다`() {
        insert("하루 지남", now.minus(Duration.ofDays(1)).minusSeconds(1))
        insert("딱 하루", now.minus(Duration.ofDays(1)))
        insert("방금", now)

        assertEquals(1, service.purgeExpired(now))

        assertEquals(setOf("딱 하루", "방금"), jdbc.queryForList("SELECT url_hash FROM link_previews WHERE fetched_at <= ?", String::class.java, Timestamp.from(now)).toSet())
    }

    private fun insert(hash: String, fetchedAt: Instant) {
        jdbc.update("INSERT INTO link_previews (url_hash, url, title, fetched_at) VALUES (?, 'https://example.com', 't', ?)", hash, Timestamp.from(fetchedAt))
    }
}
