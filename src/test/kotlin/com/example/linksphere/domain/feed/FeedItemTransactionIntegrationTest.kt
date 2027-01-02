package com.example.linksphere.domain.feed

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostAIAnalysisLogService
import com.example.linksphere.domain.post.PostCommentPort
import com.example.linksphere.domain.post.PostDeleteFlow
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostMemoService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.domain.post.PostService
import com.example.linksphere.domain.post.PostWriteProcessor
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidUrlException
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID
import javax.sql.DataSource

// 봇은 원장(feed_items) 기록과 글 저장을 한 트랜잭션으로 묶어 실패하면 둘 다 되돌린다. 그 트랜잭션 안에서 외부 사이트를 읽지
// 않는지, 그러면서도 되돌리기가 그대로인지 실제 Postgres로 본다(docs/plans/2026-12-16-crawl-outside-transaction.md).
@PostgresIntegrationTest
@Import(
    FeedCrawlService::class,
    FeedItemProcessor::class,
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostLookupService::class,
    PostSearchFlow::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    LinkPreviewService::class,
    CategoryService::class,
    AdvisoryLock::class,
    MemberService::class,
    PostDeleteFlow::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FeedItemTransactionIntegrationTest {

    @Autowired private lateinit var feedCrawlService: FeedCrawlService

    @Autowired private lateinit var dataSource: DataSource

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var feedParser: FeedParser

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var postCommentPort: PostCommentPort

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val botId = UUID.randomUUID()
    private val sourceId = UUID.randomUUID()
    private val url = "https://example.com/feed/$botId"

    // 크롤러가 불린 순간의 (트랜잭션이 열려 있나, 풀에서 빌려 간 연결 수)
    private val heldWhileCrawling = mutableListOf<Pair<Boolean, Int>>()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", botId, "$botId@example.com", botId.toString())
        jdbc.update("INSERT INTO feed_bots (member_id, topic) VALUES (?, '관심사')", botId)
        jdbc.update("INSERT INTO feed_sources (id, name, url, bot_id) VALUES (?, '소스', ?, ?)", sourceId, "https://example.com/rss/$sourceId", botId)
        crawlReturns(UrlMetadata(title = "원문 제목", description = "원문 설명", ogImage = null, tags = emptyList(), pageContent = "본문"))
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM feed_items WHERE normalized_url = ?", normalizedUrl())
        jdbc.update("DELETE FROM feed_sources WHERE id = ?", sourceId)
        jdbc.update("DELETE FROM feed_bots WHERE member_id = ?", botId)
        jdbc.update("DELETE FROM members WHERE id = ?", botId)
        jdbc.update("DELETE FROM link_previews WHERE url = ?", url)
    }

    @Test
    fun `봇이 글을 등록하며 크롤링하는 동안 DB 연결을 쥐지 않고 한 번만 읽는다`() {
        runJob()

        assertEquals(listOf(false to 0), heldWhileCrawling)
        assertEquals("원문 설명", jdbc.queryForObject("SELECT description FROM posts WHERE user_id = ?", String::class.java, botId))
        assertEquals(1, countClaims(postAttached = true))
    }

    // 읽지 못한 결과는 캐시에 남지 않는다. 미리 읽은 것을 넘겨받지 않으면 글을 저장하는 트랜잭션 안에서 다시 읽게 된다
    @Test
    fun `봇이 원문을 읽지 못해도 한 번만 읽고 피드 내용으로 등록한다`() {
        crawlReturns(UrlMetadata(title = url, description = null, ogImage = null, tags = emptyList(), pageContent = null, readFailed = true))

        runJob(content = "피드 본문")

        assertEquals(listOf(false to 0), heldWhileCrawling)
        val post = jdbc.queryForMap("SELECT title, ai_status FROM posts WHERE user_id = ?", botId)
        assertEquals("피드 제목", post["title"])
        assertEquals("PENDING", post["ai_status"])
        assertEquals(1, countClaims(postAttached = true))
    }

    // 원장에 남으면 그 주소는 다시 수집되지 않는다
    @Test
    fun `글 저장이 실패하면 원장 기록도 되돌린다`() {
        doThrow(InvalidUrlException(ErrorCode.INVALID_URL, "막힌 주소")).`when`(safeUrlValidator).validate(url)

        runJob()

        assertEquals(0, countClaims(postAttached = false))
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE user_id = ?", Int::class.java, botId))
    }

    @Test
    fun `이미 처리한 주소는 크롤링하지 않는다`() {
        jdbc.update("INSERT INTO feed_items (id, source_id, normalized_url) VALUES (?, ?, ?)", UUID.randomUUID(), sourceId, normalizedUrl())

        runJob()

        verifyNoInteractions(urlMetadataExtractor)
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE user_id = ?", Int::class.java, botId))
    }

    private fun crawlReturns(metadata: UrlMetadata) {
        // 다시 정하려고 부르는 extract가 앞서 정한 응답을 실행하지 않게 doAnswer로 건다
        doAnswer {
            heldWhileCrawling.add(
                TransactionSynchronizationManager.isActualTransactionActive() to
                    dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean.activeConnections,
            )
            metadata
        }.`when`(urlMetadataExtractor).extract(url)
    }

    private fun runJob(content: String? = null) = feedCrawlService.processFeedItemAll(FeedItemJobEvent(botId, listOf(FeedCrawlItem(sourceId, "피드 제목", url, content))))

    private fun normalizedUrl() = FeedUrlNormalizer.normalize(url)

    private fun countClaims(postAttached: Boolean): Int = jdbc.queryForObject(
        "SELECT COUNT(*) FROM feed_items WHERE normalized_url = ? AND (post_id IS NOT NULL OR NOT ?)",
        Int::class.java,
        normalizedUrl(),
        postAttached,
    )!!
}
