package com.example.linksphere.domain.feed

import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doAnswer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

// 수집이 출처를 읽는 몇 초 사이에 관리자가 그 출처를 고친다. 수집이 읽은 결과를 적을 때 관리자가 바꾼 값을 되돌리지 않는지 실제
// Postgres로 본다(docs/plans/2026-12-24-bot-management.md).
@PostgresIntegrationTest
@Import(FeedCrawlService::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FeedCrawlResultIntegrationTest {

    @Autowired private lateinit var feedCrawlService: FeedCrawlService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var feedParser: FeedParser

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var feedItemProcessor: FeedItemProcessor

    private val botId = UUID.randomUUID()
    private val sourceId = UUID.randomUUID()
    private val url = "https://example.com/rss/$sourceId"

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", botId, "$botId@example.com", botId.toString())
        jdbc.update("INSERT INTO feed_bots (member_id, topic) VALUES (?, '관심사')", botId)
        jdbc.update("INSERT INTO feed_sources (id, name, url, bot_id, last_error, last_error_at) VALUES (?, '소스', ?, ?, '지난 오류', '2026-12-01T00:00:00Z')", sourceId, url, botId)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM feed_sources WHERE bot_id = ?", botId)
        jdbc.update("DELETE FROM feed_bots WHERE member_id = ?", botId)
        jdbc.update("DELETE FROM members WHERE id = ?", botId)
    }

    @Test
    fun `읽은 시각을 적고 지난 오류를 지운다`() {
        crawlWhile {}

        assertNotNull(source()["last_fetched_at"])
        assertNull(source()["last_error"])
        assertNull(source()["last_error_at"])
    }

    @Test
    fun `읽지 못하면 오류와 그 시각만 적고 마지막으로 읽은 시각은 그대로 둔다`() {
        val before = Instant.now()

        crawlWhile { throw IllegalStateException("피드가 HTTP 403로 답함") }

        assertEquals("피드가 HTTP 403로 답함", source()["last_error"])
        assertFalse((source()["last_error_at"] as Timestamp).toInstant().isBefore(before.truncatedTo(ChronoUnit.MILLIS)))
        assertNull(source()["last_fetched_at"])
    }

    @Test
    fun `수집 중에 끈 출처를 다시 켜지 않는다`() {
        crawlWhile { jdbc.update("UPDATE feed_sources SET enabled = false, name = '새 이름' WHERE id = ?", sourceId) }

        assertEquals(false, source()["enabled"])
        assertEquals("새 이름", source()["name"])
        assertNotNull(source()["last_fetched_at"])
    }

    @Test
    fun `수집 중에 지운 출처를 되살리지 않는다`() {
        crawlWhile { jdbc.update("DELETE FROM feed_sources WHERE id = ?", sourceId) }

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM feed_sources WHERE id = ?", Int::class.java, sourceId))
    }

    // 옛 주소를 읽은 결과라 새 주소의 상태가 아니다
    @Test
    fun `수집 중에 주소가 바뀌면 결과를 적지 않는다`() {
        crawlWhile { jdbc.update("UPDATE feed_sources SET url = ?, last_error = NULL, last_error_at = NULL WHERE id = ?", "$url/new", sourceId) }

        assertEquals("$url/new", source()["url"])
        assertNull(source()["last_fetched_at"])
    }

    /** 수집이 피드를 읽는 순간 [change]를 실행한다. */
    private fun crawlWhile(change: () -> Unit) {
        doAnswer {
            change()
            emptyList<FeedEntry>()
        }.`when`(feedParser).fetch(url)

        feedCrawlService.collectAndDispatch()
    }

    private fun source(): Map<String, Any?> = jdbc.queryForMap("SELECT * FROM feed_sources WHERE id = ?", sourceId)
}
