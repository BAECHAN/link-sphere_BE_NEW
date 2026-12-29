package com.example.linksphere.domain.post

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.dto.AIAnalysisResult
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

// 글을 올리고 고치고 다시 맡기고 분석이 끝날 때 기록이 어떻게 쌓이는지 실제 Postgres로 본다(docs/plans/2026-12-24-post-analysis-logs.md).
// 운영처럼 단계마다 커밋되게 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostLookupService::class,
    PostSearchFlow::class,
    PostAIResultProcessor::class,
    PostAIAdminService::class,
    PostAdminService::class,
    AdminActionService::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    LinkPreviewService::class,
    CategoryService::class,
    AdvisoryLock::class,
    MemberService::class,
    PostDeleteFlow::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostAIAnalysisLogIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var postWriteProcessor: PostWriteProcessor

    @Autowired private lateinit var postAIResultProcessor: PostAIResultProcessor

    @Autowired private lateinit var postAIAdminService: PostAIAdminService

    @Autowired private lateinit var postAdminService: PostAdminService

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var postCommentPort: PostCommentPort

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val author = UUID.randomUUID()
    private val admin = UUID.randomUUID()
    private val url = "https://example.com/$author"
    private val newUrl = "https://example.org/$author"

    @BeforeEach
    fun seed() {
        listOf(author, admin).forEach {
            jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", it, "$it@example.com", it.toString())
        }
        `when`(urlMetadataExtractor.extract(url)).thenReturn(READABLE)
        `when`(urlMetadataExtractor.extract(newUrl)).thenReturn(READABLE)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_actions WHERE actor_id = ?", admin)
        // 글과 기록은 외래 키를 따라 함께 지워진다
        listOf(author, admin).forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
        jdbc.update("DELETE FROM link_previews WHERE url IN (?, ?)", url, newUrl)
    }

    @Test
    fun `올릴 때, 링크를 바꿀 때, 제목을 비워 다시 읽을 때, 관리자가 다시 맡길 때마다 한 건씩 쌓인다`() {
        val post = upload()
        assertEquals(listOf(PostAIAnalysisTrigger.UPLOAD to PostAdminStatus.PROCESSING), summaries(post))

        succeed(post, url)
        postService.updatePost(post, author, PostUpdateRequest(url = newUrl))
        succeed(post, newUrl)
        postService.updatePost(post, author, PostUpdateRequest(title = ""))
        fail(post, newUrl)
        assertEquals(listOf(post), postAIAdminService.retry(admin, listOf(post)).requestedIds)

        assertEquals(
            listOf(
                PostAIAnalysisTrigger.ADMIN to PostAdminStatus.PROCESSING,
                PostAIAnalysisTrigger.EDIT to PostAdminStatus.FAILED,
                PostAIAnalysisTrigger.EDIT to PostAdminStatus.COMPLETED,
                PostAIAnalysisTrigger.UPLOAD to PostAdminStatus.COMPLETED,
            ),
            summaries(post),
        )
        // 맨 위 기록의 시각은 목록의 마지막 분석 시각과 같다
        val row = postAdminService.getPostsByIds(admin, listOf(post)).content.single()
        assertEquals(row.requestedAt, row.analysisLogs.first().requestedAt)
    }

    @Test
    fun `다시 분석하지 않는 수정은 기록을 남기지 않는다`() {
        val post = upload()
        succeed(post, url)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(BLOCKED)
        jdbc.update("DELETE FROM link_previews WHERE url = ?", url)

        postService.updatePost(post, author, PostUpdateRequest(memo = "메모", isPrivate = true))
        postService.updatePost(post, author, PostUpdateRequest(title = "직접 쓴 제목"))
        // 제목을 비워 다시 읽었지만 본문을 못 읽으면 글의 상태를 그대로 둔다
        postService.updatePost(post, author, PostUpdateRequest(title = ""))

        assertEquals(listOf(PostAIAnalysisTrigger.UPLOAD to PostAdminStatus.COMPLETED), summaries(post))
    }

    @Test
    fun `본문을 읽지 못해 맡기지 못한 글도 이유와 함께 남는다`() {
        `when`(urlMetadataExtractor.extract(url)).thenReturn(TOO_SHORT)
        `when`(urlMetadataExtractor.extract(newUrl)).thenReturn(BLOCKED)

        val post = upload()
        postService.updatePost(post, author, PostUpdateRequest(url = newUrl))

        val row = postAdminService.getPostsByIds(admin, listOf(post)).content.single()
        assertNull(row.requestedAt)
        assertEquals(
            listOf(
                Triple(PostAdminStatus.NOT_ANALYZED, AIStatusReason.SITE_BLOCKED, null),
                Triple(PostAdminStatus.NOT_ANALYZED, AIStatusReason.CONTENT_TOO_SHORT, 26),
            ),
            row.analysisLogs.map { Triple(it.status, it.reason, it.contentLength) },
        )
    }

    @Test
    fun `결과는 가장 최근 기록에만 적고, 작업이 다시 실행돼도 기록이 늘지 않는다`() {
        val post = upload()
        fail(post, url)
        postAIAdminService.retry(admin, listOf(post))
        assertTrue(postAIResultProcessor.markWithoutContent(post, url, TOO_SHORT))

        assertEquals(
            listOf(
                Triple(PostAdminStatus.INSUFFICIENT_CONTENT, AIStatusReason.CONTENT_TOO_SHORT, 26),
                Triple(PostAdminStatus.FAILED, AIStatusReason.AI_REFUSED, null),
            ),
            details(post),
        )

        // Lambda가 같은 작업을 다시 실행했다
        succeed(post, url)
        succeed(post, url)

        assertEquals(
            listOf(Triple(PostAdminStatus.COMPLETED, null, null), Triple(PostAdminStatus.FAILED, AIStatusReason.AI_REFUSED, null)),
            details(post),
        )
    }

    // 예전 요약이 남아 있으면 글은 완료지만, 그 분석이 요약을 만든 것은 아니다(사용자 결정)
    @Test
    fun `새 요약이 비면 예전 요약이 남아 있어도 기록에는 요약이 비었다고 남는다`() {
        val post = upload()
        succeed(post, url)
        fail(post, url)
        postAIAdminService.retry(admin, listOf(post))
        succeed(post, url, summary = "")

        val row = postAdminService.getPostsByIds(admin, listOf(post)).content.single()
        assertEquals(PostAdminStatus.COMPLETED, row.status)
        assertEquals(PostAdminStatus.INSUFFICIENT_CONTENT to AIStatusReason.SUMMARY_EMPTY, row.analysisLogs.first().let { it.status to it.reason })
    }

    @Test
    fun `분석하는 사이 링크를 바꾸면 옛 결과를 새 기록에 적지 않고 옛 기록은 끝나지 못한 것으로 남는다`() {
        val post = upload()
        postService.updatePost(post, author, PostUpdateRequest(url = newUrl))

        assertNull(save(post, url))
        assertEquals(false, postAIResultProcessor.markFailed(post, url, AIStatusReason.AI_ERROR))

        assertEquals(
            listOf(PostAIAnalysisTrigger.EDIT to PostAdminStatus.PROCESSING, PostAIAnalysisTrigger.UPLOAD to PostAdminStatus.STALLED),
            summaries(post),
        )
    }

    @Test
    fun `기록을 남기기 전에 맡긴 글은 끝나도 기록이 생기지 않는다`() {
        val post = upload()
        jdbc.update("DELETE FROM post_ai_analysis_logs WHERE post_id = ?", post)

        succeed(post, url)

        assertEquals("COMPLETED", jdbc.queryForObject("SELECT ai_status FROM posts WHERE id = ?", String::class.java, post))
        assertEquals(0, countLogs())
    }

    @Test
    fun `글 등록이 취소되면 기록도 남지 않고, 글을 지우면 기록도 지워진다`() {
        TransactionTemplate(transactionManager).executeWithoutResult {
            postWriteProcessor.create(author, url, PostCreateRequest(url = url), READABLE, fallbackContent = null, idempotencyKey = null)
            it.setRollbackOnly()
        }
        assertEquals(0, countLogs())

        val post = upload()
        assertEquals(1, countLogs())
        postService.deletePost(post, author)
        assertEquals(0, countLogs())
    }

    private fun upload(): UUID = postService.createPost(author, PostCreateRequest(url = url)).id

    private fun save(post: UUID, url: String, summary: String = "요약"): String? {
        val target = PostAITarget(url = url, title = READABLE.title, titleIsWeak = false, hasCategories = false)

        return postAIResultProcessor.saveResult(post, target, AIAnalysisResult(summary = summary, tags = emptyList()), emptyList(), emptyList())
    }

    private fun succeed(post: UUID, url: String, summary: String = "요약") = assertTrue(save(post, url, summary) != null)

    private fun fail(post: UUID, url: String) = assertTrue(postAIResultProcessor.markFailed(post, url, AIStatusReason.AI_REFUSED))

    private fun logs(post: UUID) = postAdminService.getPostsByIds(admin, listOf(post)).content.single().analysisLogs

    private fun summaries(post: UUID) = logs(post).map { it.trigger to it.status }

    private fun details(post: UUID) = logs(post).map { Triple(it.status, it.reason, it.contentLength) }

    // 롤백되거나 지운 글의 기록은 글로 찾을 수 없어 이 회원의 글이 아닌 기록까지 센다. 다른 테스트는 기록을 커밋하고 남기지 않는다
    private fun countLogs(): Int = jdbc.queryForObject("SELECT count(*) FROM post_ai_analysis_logs", Int::class.java)!!

    private companion object {
        val READABLE = UrlMetadata(title = "읽어 온 제목", description = "설명", ogImage = null, tags = listOf("태그"), pageContent = "본문")
        val BLOCKED = READABLE.copy(pageContent = null, readFailed = true, contentFailure = PageContentFailure.SITE_BLOCKED)
        val TOO_SHORT = READABLE.copy(pageContent = null, contentFailure = PageContentFailure.CONTENT_TOO_SHORT, contentLength = 26)
    }
}
