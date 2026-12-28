package com.example.linksphere.domain.comment

import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.fcm.FcmNotificationService
import com.example.linksphere.support.PostgresIntegrationTest
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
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
import java.util.UUID
import javax.sql.DataSource

// 댓글 후처리 뒷일이 댓글을 읽고 크롤링하는 데 몇 초가 걸린다. 그 사이 다른 요청이 같은 댓글을 고치거나 지우고
// 커밋했을 때 뒷일의 저장이 그 변경을 덮지 않는지 실제 Postgres로 본다(docs/plans/2026-11-29-comment-link-preview-pending.md
// Phase 1). "크롤링 도중"은 크롤러 대역이 불리는 순간 새 트랜잭션(REQUIRES_NEW)으로 수정·삭제를 커밋해 만든다
// (BookmarkFolderRepositoryIntegrationTest와 같은 방식). 두 커밋이 실제로 겹쳐야 하므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(CommentService::class, NotificationService::class, NotificationFinder::class, NotificationCommentAdapter::class, CommentImageService::class, MyCommentFinder::class, CommentPostProcessService::class, AdvisoryLock::class, MemberService::class, PostLookupService::class, PostLinkParser::class, UploadedImageUrls::class, CommentDeleteFlow::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentPostProcessConcurrencyIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var commentPostProcessService: CommentPostProcessService

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var dataSource: DataSource

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var fcmNotificationService: FcmNotificationService

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    private val userId = UUID.randomUUID()
    private val postId = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", userId, "$userId@example.com", userId.toString())
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", postId, userId)
    }

    @AfterEach
    fun cleanUp() {
        // members를 지우면 posts → comments가 FK cascade로 함께 지워진다
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
    }

    @Test
    fun `크롤링 도중 커밋된 본문 수정을 뒷일이 옛 본문으로 덮지 않는다`() {
        val commentId = insertComment("원래 본문 $LINK", LINK)
        crawlWhile(LINK, CRAWLED) { commentService.updateComment(commentId, userId, "고친 본문 $LINK", null) }

        runJob(commentId)

        val row = rowOf(commentId)
        assertEquals("고친 본문 $LINK", row["content"])
        // 링크는 그대로라 크롤링 결과는 저장된다
        assertEquals(CRAWLED.title, row["link_title"])
        assertEquals(CRAWLED.description, row["link_description"])
        assertEquals(CRAWLED.ogImage, row["link_og_image"])
    }

    // 답글이 달린 댓글은 지워도 행이 남는다(톰스톤). 뒷일이 읽어 둔 옛 행을 통째로 저장하면 삭제가 되살아난다
    @Test
    fun `크롤링 도중 커밋된 톰스톤 삭제를 뒷일이 되살리지 않는다`() {
        val commentId = insertComment("원래 본문 $LINK", LINK)
        insertComment("답글", linkUrl = null, parentId = commentId)
        crawlWhile(LINK, CRAWLED) { commentService.deleteComment(commentId, userId) }

        runJob(commentId)

        val row = rowOf(commentId)
        assertEquals(true, row["is_deleted"])
        assertEquals("삭제된 댓글입니다.", row["content"])
    }

    @Test
    fun `크롤링 도중 링크가 바뀌면 옛 주소의 크롤링 결과를 쓰지 않는다`() {
        val commentId = insertComment("본문 $LINK", LINK)
        crawlWhile(LINK, CRAWLED) { commentService.updateComment(commentId, userId, "본문 $OTHER_LINK", null) }

        runJob(commentId)

        val row = rowOf(commentId)
        assertEquals(OTHER_LINK, row["link_url"])
        assertNull(row["link_title"])
        assertNull(row["link_description"])
        assertNull(row["link_og_image"])
    }

    // 답글이 없는 댓글은 지우면 행이 사라진다
    @Test
    fun `크롤링 도중 댓글이 지워지면 뒷일은 예외 없이 끝난다`() {
        val commentId = insertComment("본문 $LINK", LINK)
        crawlWhile(LINK, CRAWLED) { commentService.deleteComment(commentId, userId) }

        assertDoesNotThrow { runJob(commentId) }

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM comments WHERE id = ?", Int::class.java, commentId))
    }

    // 크롤링이 실패하거나 og 태그가 없는 페이지는 설명·썸네일이 null로 온다. 칸에 값이 있던 행에서 시작해 null이 실제로 쓰이는지 본다
    @Test
    fun `설명과 썸네일이 없는 크롤링 결과도 저장한다`() {
        val commentId = insertComment("본문 $LINK", LINK)
        jdbc.update("UPDATE comments SET link_description = '옛 설명', link_og_image = 'https://img.example.com/old.png' WHERE id = ?", commentId)
        `when`(urlMetadataExtractor.extract(LINK))
            .thenReturn(UrlMetadata(title = "제목만", description = null, ogImage = null, tags = emptyList(), pageContent = null))

        runJob(commentId)

        val row = rowOf(commentId)
        assertEquals("제목만", row["link_title"])
        assertNull(row["link_description"])
        assertNull(row["link_og_image"])
    }

    @Test
    fun `크롤링하는 동안 DB 연결을 쥐지 않는다`() {
        val commentId = insertComment("본문 $LINK", LINK)
        val heldWhileCrawling = mutableListOf<Pair<Boolean, Int>>()
        `when`(urlMetadataExtractor.extract(LINK)).thenAnswer {
            heldWhileCrawling.add(
                TransactionSynchronizationManager.isActualTransactionActive() to
                    dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean.activeConnections,
            )
            CRAWLED
        }

        runJob(commentId)

        assertEquals(listOf(false to 0), heldWhileCrawling)
        assertEquals(CRAWLED.title, rowOf(commentId)["link_title"])
    }

    /** 크롤러가 [url]을 읽는 동안 [concurrentChange]가 다른 트랜잭션으로 커밋되게 하고, 크롤링 결과로 [meta]를 돌려준다. */
    private fun crawlWhile(url: String, meta: UrlMetadata, concurrentChange: () -> Unit) {
        val otherTx = TransactionTemplate(transactionManager).apply { propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW }

        `when`(urlMetadataExtractor.extract(url)).thenAnswer {
            otherTx.executeWithoutResult { concurrentChange() }
            meta
        }
    }

    private fun runJob(commentId: UUID) = commentPostProcessService.notifyAndUpdateLinkMetadata(CommentPostProcessEvent(commentId = commentId, notify = false))

    private fun insertComment(content: String, linkUrl: String?, parentId: UUID? = null): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO comments (id, post_id, user_id, parent_id, content, link_url) VALUES (?, ?, ?, ?, ?, ?)",
            id,
            postId,
            userId,
            parentId,
            content,
            linkUrl,
        )
        return id
    }

    private fun rowOf(commentId: UUID): Map<String, Any?> = jdbc.queryForMap(
        "SELECT content, is_deleted, link_url, link_title, link_description, link_og_image FROM comments WHERE id = ?",
        commentId,
    )

    companion object {
        private const val LINK = "https://example.com/article"
        private const val OTHER_LINK = "https://example.org/other"
        private val CRAWLED =
            UrlMetadata(title = "Article", description = "desc", ogImage = "https://img.example.com/a.png", tags = emptyList(), pageContent = null)
    }
}
