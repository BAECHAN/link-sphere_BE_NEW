package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.dto.AIAnalysisResult
import com.example.linksphere.support.PostgresIntegrationTest
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

// 글 등록·수정·미리보기는 외부 사이트를 읽는 몇 초 동안 DB 연결을 쥐지 않아야 하고, 수정은 그 사이 커밋된 변경을 다시 읽어
// 판단해야 한다(docs/plans/2026-12-16-crawl-outside-transaction.md). 풀에서 빌려 간 연결 수와 겹친 커밋은 mock으로 보이지 않아
// 실제 Postgres로 본다. "크롤링 도중"은 크롤러 대역이 불리는 순간 새 트랜잭션(REQUIRES_NEW)으로 커밋해 만든다
// (PostAIJobConcurrencyIntegrationTest와 같은 방식). 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostLookupService::class,
    PostSearchFlow::class,
    PostAIService::class,
    PostAIResultProcessor::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    LinkPreviewService::class,
    CategoryService::class,
    AdvisoryLock::class,
    MemberService::class,
    PostDeleteFlow::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostCrawlTransactionIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var postAIResultProcessor: PostAIResultProcessor

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var dataSource: DataSource

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var postCommentPort: PostCommentPort

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var postCategoryClassifier: PostCategoryClassifier

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val userId = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val url = "https://example.com/$postId"
    private val newUrl = "https://example.org/$postId"
    private val slugs = listOf("crawl-a-$postId", "crawl-b-$postId")
    private lateinit var categoryIds: List<Long>

    // 크롤러가 불린 순간의 (트랜잭션이 열려 있나, 풀에서 빌려 간 연결 수)
    private val heldWhileCrawling = mutableListOf<Pair<Boolean, Int>>()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", userId, "$userId@example.com", userId.toString())
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, tags, ai_status, is_private, view_count) VALUES (?, ?, ?, '처음 제목', ARRAY['처음태그'], 'PENDING', false, 0)",
            postId,
            userId,
            url,
        )
        slugs.forEach { jdbc.update("INSERT INTO categories (name, slug) VALUES (?, ?)", it, it) }
        categoryIds = slugs.map { jdbc.queryForObject("SELECT id FROM categories WHERE slug = ?", Long::class.java, it)!! }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
        slugs.forEach { jdbc.update("DELETE FROM categories WHERE slug = ?", it) }
        jdbc.update("DELETE FROM link_previews WHERE url IN (?, ?)", url, newUrl)
    }

    @Test
    fun `글을 등록하며 크롤링하는 동안 DB 연결을 쥐지 않는다`() {
        crawl(newUrl)

        val created = postService.createPost(userId, PostCreateRequest(url = newUrl, categoryIds = listOf(categoryIds[0])), idempotencyKey = UUID.randomUUID())

        assertEquals(listOf(false to 0), heldWhileCrawling)
        assertEquals(CRAWLED.title, row(created.id)["title"])
        assertEquals(listOf(categoryIds[0]), savedCategoryIds(created.id))
    }

    // 관리자 화면이 이 시각으로 멈춘 글을 가린다(PostAdminService)
    @Test
    fun `등록하거나 수정하며 분석을 맡기면 맡긴 시각을 남긴다`() {
        crawl(newUrl)
        val before = Instant.now().minusSeconds(1)

        val created = postService.createPost(userId, PostCreateRequest(url = newUrl))
        postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl))

        listOf(created.id, postId).forEach { id ->
            val requestedAt = jdbc.queryForObject("SELECT ai_requested_at FROM posts WHERE id = ?", OffsetDateTime::class.java, id)
            assertEquals(true, requestedAt?.toInstant()?.isAfter(before), "$id: $requestedAt")
        }
    }

    @Test
    fun `글을 수정하며 크롤링하는 동안 DB 연결을 쥐지 않는다`() {
        crawl(newUrl)

        postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl))

        assertEquals(listOf(false to 0), heldWhileCrawling)
        assertEquals(newUrl, row()["url"])
        assertEquals(CRAWLED.title, row()["title"])
    }

    @Test
    fun `미리보기로 크롤링하는 동안 DB 연결을 쥐지 않고 결과를 캐시한다`() {
        crawl(newUrl)

        val first = postService.previewLink(userId, newUrl)
        val second = postService.previewLink(userId, newUrl)

        assertEquals(listOf(false to 0), heldWhileCrawling)
        assertEquals(CRAWLED.title, first.title)
        assertEquals(first, second)
    }

    // 실패를 캐시하면 10분 안에 등록한 글은 제목이 주소로 남고 AI 분석도 받지 못했다(docs/plans/2026-12-17-preview-retry-search-limit.md)
    @Test
    fun `미리보기가 실패한 링크는 등록할 때 다시 읽는다`() {
        crawlFailsThenSucceeds(newUrl)
        postService.previewLink(userId, newUrl)

        val created = postService.createPost(userId, PostCreateRequest(url = newUrl))

        verify(urlMetadataExtractor, times(2)).extract(newUrl)
        assertEquals(CRAWLED.title, row(created.id)["title"])
        assertEquals("PENDING", row(created.id)["ai_status"])
    }

    @Test
    fun `미리보기가 실패한 링크는 수정할 때 다시 읽는다`() {
        crawlFailsThenSucceeds(newUrl)
        postService.previewLink(userId, newUrl)

        postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl))

        verify(urlMetadataExtractor, times(2)).extract(newUrl)
        assertEquals(CRAWLED.title, row()["title"])
    }

    @Test
    fun `미리보기가 성공한 링크는 등록할 때 다시 읽지 않는다`() {
        crawl(newUrl)
        postService.previewLink(userId, newUrl)

        val created = postService.createPost(userId, PostCreateRequest(url = newUrl))

        verify(urlMetadataExtractor, times(1)).extract(newUrl)
        assertEquals(CRAWLED.title, row(created.id)["title"])
    }

    // 수정이 크롤링하는 사이 AI가 카테고리를 채운다. 사용자가 고른 것만 남아야 한다
    @Test
    fun `수정 도중 AI가 넣은 카테고리가 사용자가 고른 것에 섞이지 않는다`() {
        crawl(url) { finishAnalysis(categoryIds[0]) }

        postService.updatePost(postId, userId, PostUpdateRequest(title = "", categoryIds = listOf(categoryIds[1])))

        assertEquals(listOf(categoryIds[1]), savedCategoryIds())
    }

    @Test
    fun `수정 도중 AI가 사용자와 같은 카테고리를 넣어도 수정이 성공한다`() {
        crawl(url) { finishAnalysis(categoryIds[0]) }

        postService.updatePost(postId, userId, PostUpdateRequest(title = "", categoryIds = listOf(categoryIds[0])))

        assertEquals(listOf(categoryIds[0]), savedCategoryIds())
        assertEquals(CRAWLED.title, row()["title"])
    }

    // 크롤링 없이 저장끼리 겹치는 경우다. 수정이 글을 잠그지 않고 읽으면 AI가 아직 커밋하지 않은 카테고리를 못 보고 자기 것만 더한다
    @Test
    fun `AI가 결과를 저장하는 중이면 수정은 기다렸다가 그 결과를 읽고 저장한다`() {
        val update =
            TransactionTemplate(transactionManager).execute {
                jdbc.queryForList("SELECT id FROM posts WHERE id = ? FOR UPDATE", postId)
                val update = CompletableFuture.runAsync { postService.updatePost(postId, userId, PostUpdateRequest(title = "내 제목", categoryIds = listOf(categoryIds[1]))) }
                awaitBlockedByMe()
                finishAnalysis(categoryIds[0])
                update
            }!!
        update.get(10, TimeUnit.SECONDS)

        assertEquals(listOf(categoryIds[1]), savedCategoryIds())
        assertEquals("내 제목", row()["title"])
        assertEquals("COMPLETED", row()["ai_status"])
    }

    @Test
    fun `수정 도중 글이 지워지면 없는 글로 알린다`() {
        crawl(url) { jdbc.update("DELETE FROM posts WHERE id = ?", postId) }

        assertThrows(PostNotFoundException::class.java) { postService.updatePost(postId, userId, PostUpdateRequest(title = "")) }
    }

    // 제목을 비운 수정은 지금 링크를 다시 읽는다. 그 사이 다른 탭이 링크를 바꿨으면 옛 링크에서 읽은 것을 새 링크에 붙이지 않는다
    @Test
    fun `제목을 비운 수정 도중 링크가 바뀌면 옛 링크의 크롤링 결과를 쓰지 않는다`() {
        crawl(url) { jdbc.update("UPDATE posts SET url = ?, title = '새 링크 제목', ai_status = 'NONE' WHERE id = ?", newUrl, postId) }

        postService.updatePost(postId, userId, PostUpdateRequest(title = "", isPrivate = true))

        val row = row()
        assertEquals(newUrl, row["url"])
        assertEquals("새 링크 제목", row["title"])
        assertEquals(null, row["description"])
        assertEquals("NONE", row["ai_status"])
        assertEquals(true, row["is_private"])
        verifyNoInteractions(jobPublisher)
    }

    // 수정 화면을 열어 둔 사이 다른 기기에서 비공개로 바꾸고 AI가 관심 분야를 넣었다. 화면은 바꾼 칸만 보낸다
    // (FE docs/plans/2026-12-16-post-edit-changed-fields.md)
    @Test
    fun `제목만 보낸 수정은 보내지 않은 공개 여부와 관심 분야를 그대로 둔다`() {
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", postId)
        jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, ?)", postId, categoryIds[0])

        postService.updatePost(postId, userId, PostUpdateRequest(title = "고친 제목"))

        val row = row()
        assertEquals("고친 제목", row["title"])
        assertEquals(true, row["is_private"])
        assertEquals(listOf(categoryIds[0]), savedCategoryIds())
    }

    @Test
    fun `제목을 보내지 않은 수정은 링크를 다시 읽지 않고 제목을 그대로 둔다`() {
        postService.updatePost(postId, userId, PostUpdateRequest(isPrivate = true))

        assertEquals(true, row()["is_private"])
        assertEquals("처음 제목", row()["title"])
        verifyNoInteractions(urlMetadataExtractor)
    }

    @Test
    fun `아무 칸도 보내지 않은 수정은 아무것도 바꾸지 않는다`() {
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", postId)
        jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, ?)", postId, categoryIds[0])
        val before = row()

        postService.updatePost(postId, userId, PostUpdateRequest())

        assertEquals(before, row())
        assertEquals(listOf(categoryIds[0]), savedCategoryIds())
        verifyNoInteractions(urlMetadataExtractor, jobPublisher)
    }

    // 카테고리·태그를 읽으려면 조회도 트랜잭션 안이어야 한다. 테스트 트랜잭션이 없는 여기서 선언이 빠지면 지연 로딩이 실패한다
    @Test
    fun `조회 메서드는 트랜잭션 없이 불러도 카테고리까지 읽는다`() {
        val key = UUID.randomUUID()
        jdbc.update("UPDATE posts SET idempotency_key = ? WHERE id = ?", key, postId)
        jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, ?)", postId, categoryIds[0])

        assertEquals(listOf(slugs[0]), postService.getPostById(postId, userId).categories.map { it.name })
        assertEquals(listOf(slugs[0]), postService.findByIdempotencyKey(userId, key)?.categories?.map { it.name })
        // 닉네임이 회원 id라 이 회원의 글만 나온다
        val page = postService.getPostsByCursor(category = null, search = null, filter = null, nickname = userId.toString(), cursor = null, size = 20, currentUserId = userId)
        assertEquals(listOf(slugs[0]), page.content.single().categories.map { it.name })
    }

    /** 크롤러가 [target]을 읽는 동안 쥔 연결을 적고, [duringCrawl]이 다른 트랜잭션으로 커밋된 뒤 결과가 돌아오게 한다. */
    private fun crawl(target: String, duringCrawl: () -> Unit = {}) {
        `when`(urlMetadataExtractor.extract(target)).thenAnswer {
            heldWhileCrawling.add(
                TransactionSynchronizationManager.isActualTransactionActive() to
                    dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean.activeConnections,
            )
            // 수정이 글 행을 잠근 채면 같은 스레드의 이 저장은 영원히 기다린다 - 한도를 두어 멈추지 않고 실패하게 한다
            TransactionTemplate(transactionManager)
                .apply { propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW }
                .executeWithoutResult {
                    jdbc.execute("SET LOCAL lock_timeout = '2s'")
                    duringCrawl()
                }
            CRAWLED
        }
    }

    private fun crawlFailsThenSucceeds(target: String) {
        val failed = UrlMetadata(title = target, description = null, ogImage = null, tags = emptyList(), pageContent = null, readFailed = true)
        `when`(urlMetadataExtractor.extract(target)).thenReturn(failed, CRAWLED)
    }

    /** 다른 연결이 지금 트랜잭션의 잠금을 기다리기 시작할 때까지 기다린다. pg_stat_activity로 보면 같은 트랜잭션에서 다시 읽어도 대기가 보이지 않았다. */
    private fun awaitBlockedByMe() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted AND pg_backend_pid() = ANY (pg_blocking_pids(pid))", Int::class.java) == 0) {
            check(System.nanoTime() < deadline) { "수정이 잠금을 기다리지 않았다" }
            Thread.sleep(20)
        }
    }

    private fun finishAnalysis(categoryId: Long) {
        postAIResultProcessor.saveResult(
            postId,
            PostAITarget(url = url, title = "처음 제목", titleIsWeak = false, hasCategories = false),
            AIAnalysisResult(summary = "요약", tags = listOf("새태그")),
            listOf("새태그"),
            listOf(categoryId),
        )
    }

    private fun row(id: UUID = postId): Map<String, Any?> = jdbc.queryForMap("SELECT url, title, description, ai_status, is_private FROM posts WHERE id = ?", id)

    private fun savedCategoryIds(id: UUID = postId): List<Long> = jdbc.queryForList("SELECT category_id FROM post_categories WHERE post_id = ? ORDER BY category_id", Long::class.java, id).filterNotNull()

    private companion object {
        val CRAWLED = UrlMetadata(title = "크롤링으로 얻은 제목", description = "크롤링 설명", ogImage = null, tags = listOf("example.org"), pageContent = "본문")
    }
}
