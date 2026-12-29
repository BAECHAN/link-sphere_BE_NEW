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
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

// 댓글 링크 카드의 "크롤링 중" 표시(isPending)와, 수정이 저장된 링크 카드를 언제 지우고 뒷일을 맡기는지를 Service부터 실제
// Postgres까지 본다(docs/plans/2026-11-29-comment-link-preview-pending.md Phase 2). 뒷일은 커밋 뒤에 맡겨지므로
// (CommentPostProcessService.onCommentPostProcess) 테스트 트랜잭션 밖에서 돌고 끝나면 지운다
// (CommentIdempotencyIntegrationTest와 같은 방식).
@PostgresIntegrationTest
@Import(CommentService::class, NotificationService::class, NotificationFinder::class, NotificationCommentAdapter::class, CommentImageService::class, MyCommentFinder::class, CommentPostProcessService::class, AdvisoryLock::class, MemberService::class, PostLookupService::class, PostLinkParser::class, UploadedImageUrls::class, CommentDeleteFlow::class)
@TestPropertySource(properties = ["app.frontend.url=https://linksphere.click"])
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentLinkPendingIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var commentPostProcessService: CommentPostProcessService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var fcmNotificationService: FcmNotificationService

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    private val userId = UUID.randomUUID()

    // 댓글이 달리는 글
    private val postId = UUID.randomUUID()

    // 댓글 본문의 우리 글 주소가 가리키는 글
    private val linkedPostId = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", userId, "$userId@example.com", userId.toString())
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", postId, userId)
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', '링크된 글')", linkedPostId, userId)
    }

    @AfterEach
    fun cleanUp() {
        // members를 지우면 posts → comments가 FK cascade로 함께 지워진다
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
    }

    @Test
    fun `외부 링크 댓글을 등록한 응답은 크롤링 중으로 표시되고 뒷일이 맡겨진다`() {
        val created = commentService.createComment(postId, userId, "본문 $LINK", null)

        assertEquals(LinkMetadata(url = LINK, title = LINK, description = null, ogImage = null, isPending = true), created.linkMetadata)
        verifyJobPublished(created.id)
    }

    @Test
    fun `뒷일이 끝나면 목록에 저장값이 실리고 표시가 내려간다`() {
        val created = commentService.createComment(postId, userId, "본문 $LINK", null)
        `when`(urlMetadataExtractor.extract(LINK)).thenReturn(CRAWLED)

        assertEquals(true, linkMetadataOf(created.id)?.isPending)

        commentPostProcessService.notifyAndUpdateLinkMetadata(CommentPostProcessEvent(commentId = created.id, notify = false))

        assertEquals(
            LinkMetadata(url = LINK, title = CRAWLED.title, description = CRAWLED.description, ogImage = CRAWLED.ogImage, isPending = false),
            linkMetadataOf(created.id),
        )
    }

    // 뒷일이 유실되면 제목 칸이 영영 비어 있다. 화면이 끝없이 다시 묻지 않게 마지막으로 쓴 지 1분이 지나면 표시를 내린다
    @Test
    fun `뒷일이 끝나지 않아도 1분이 지나면 표시가 내려간다`() {
        val created = commentService.createComment(postId, userId, "본문 $LINK", null)

        assertEquals(true, linkMetadataOf(created.id)?.isPending)

        jdbc.update("UPDATE comments SET updated_at = updated_at - interval '61 seconds' WHERE id = ?", created.id)

        assertEquals(LinkMetadata(url = LINK, title = LINK, description = null, ogImage = null, isPending = false), linkMetadataOf(created.id))
    }

    // 우리 글 주소는 크롤링하지 않아 저장된 제목이 계속 비어 있다. 표시를 내지 않으면 등록 뒤 1분 동안 화면이 헛돈다
    @Test
    fun `우리 글 링크는 크롤링하지 않으므로 등록 응답에 표시가 없다`() {
        val created = commentService.createComment(postId, userId, "이 글 보세요 $POST_LINK_PREFIX$linkedPostId", null)

        assertEquals("링크된 글", created.linkMetadata?.title)
        assertEquals(false, created.linkMetadata?.isPending)
    }

    @Test
    fun `링크가 그대로인 수정은 크롤링으로 얻은 저장값을 유지하고 뒷일을 맡기지 않는다`() {
        val commentId = insertComment("원래 본문 $LINK", LINK, linkTitle = "Article", linkDescription = "desc", linkOGImage = IMAGE)

        val updated = commentService.updateComment(commentId, userId, "고친 본문 $LINK", null)

        assertEquals("고친 본문 $LINK", updated.content)
        assertEquals(LinkMetadata(url = LINK, title = "Article", description = "desc", ogImage = IMAGE, isPending = false), updated.linkMetadata)
        assertEquals(LinkMetadata(url = LINK, title = "Article", description = "desc", ogImage = IMAGE, isPending = false), linkMetadataOf(commentId))
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `링크가 바뀐 수정은 저장값을 비우고 크롤링 중으로 표시하며 뒷일을 맡긴다`() {
        val commentId = insertComment("본문 $LINK", LINK, linkTitle = "Article", linkDescription = "desc", linkOGImage = IMAGE)

        val updated = commentService.updateComment(commentId, userId, "본문 $OTHER_LINK", null)

        assertEquals(LinkMetadata(url = OTHER_LINK, title = OTHER_LINK, description = null, ogImage = null, isPending = true), updated.linkMetadata)
        verifyJobPublished(commentId)
    }

    @Test
    fun `링크를 지운 수정은 카드가 없고 뒷일을 맡기지 않는다`() {
        val commentId = insertComment("본문 $LINK", LINK, linkTitle = "Article", linkDescription = "desc", linkOGImage = IMAGE)

        val updated = commentService.updateComment(commentId, userId, "링크 없는 본문", null)

        assertNull(updated.linkMetadata)
        assertEquals(
            mapOf("link_url" to null, "link_title" to null, "link_description" to null, "link_og_image" to null),
            jdbc.queryForMap("SELECT link_url, link_title, link_description, link_og_image FROM comments WHERE id = ?", commentId),
        )
        verifyNoInteractions(jobPublisher)
    }

    // 크롤링이 실패해도 제목 칸은 주소 앞 100자로 채워진다(UrlMetadataExtractor의 대체값). 이런 값까지 지키면 수정으로 되던 재시도가
    // 사라진다. 100자를 넘는 주소로 잘린 대체값도 알아보는지 함께 본다
    @Test
    fun `링크가 그대로여도 크롤링으로 얻은 게 없는 저장값이면 비우고 다시 크롤링한다`() {
        val commentId = insertComment("원래 본문 $LONG_LINK", LONG_LINK, linkTitle = LONG_LINK.take(100))

        val updated = commentService.updateComment(commentId, userId, "고친 본문 $LONG_LINK", null)

        assertEquals(LinkMetadata(url = LONG_LINK, title = LONG_LINK, description = null, ogImage = null, isPending = true), updated.linkMetadata)
        assertNull(jdbc.queryForObject("SELECT link_title FROM comments WHERE id = ?", String::class.java, commentId))
        verifyJobPublished(commentId)
    }

    // 제목은 대체값이어도 썸네일을 얻었으면 지킬 값이다
    @Test
    fun `제목이 주소 대체값이어도 썸네일이 있으면 저장값을 유지하고 뒷일을 맡기지 않는다`() {
        val commentId = insertComment("원래 본문 $LINK", LINK, linkTitle = LINK, linkOGImage = IMAGE)

        val updated = commentService.updateComment(commentId, userId, "고친 본문 $LINK", null)

        assertEquals(LinkMetadata(url = LINK, title = LINK, description = null, ogImage = IMAGE, isPending = false), updated.linkMetadata)
        verifyNoInteractions(jobPublisher)
    }

    // 크롤링이 아직 안 끝났거나 뒷일이 유실된 댓글이다. 지킬 값이 없으니 다시 맡기고, 표시도 수정 시각부터 다시 1분 동안 켠다
    @Test
    fun `링크가 그대로여도 저장된 제목이 아직 없으면 다시 크롤링을 맡긴다`() {
        val commentId = insertComment("원래 본문 $LINK", LINK)

        val updated = commentService.updateComment(commentId, userId, "고친 본문 $LINK", null)

        assertEquals(LinkMetadata(url = LINK, title = LINK, description = null, ogImage = null, isPending = true), updated.linkMetadata)
        verifyJobPublished(commentId)
    }

    // 뒷일은 우리 글 주소를 보면 바로 돌아 나온다(CommentPostProcessService.updateLinkMetadata). 수정은 알림도 없어 맡길 일이 없다
    @Test
    fun `우리 글 링크 댓글의 수정은 뒷일을 맡기지 않는다`() {
        val link = "$POST_LINK_PREFIX$linkedPostId"
        val commentId = insertComment("이 글 보세요 $link", link)

        val updated = commentService.updateComment(commentId, userId, "이 글 꼭 보세요 $link", null)

        assertEquals("링크된 글", updated.linkMetadata?.title)
        assertEquals(false, updated.linkMetadata?.isPending)
        verifyNoInteractions(jobPublisher)
    }

    // 이 글의 주인이 쓴 댓글이라 알림은 없다(notify = false)
    private fun verifyJobPublished(commentId: UUID) {
        verify(jobPublisher).publish(
            CommentPostProcessJobHandler.JOB_NAME,
            CommentPostProcessEvent(commentId = commentId, notify = false),
            "commentId: $commentId",
        )
    }

    private fun linkMetadataOf(commentId: UUID): LinkMetadata? = commentService.getComments(postId, userId).single { it.id == commentId }.linkMetadata

    // 수정 사례의 시작 상태를 넣는다. 표시 판정에 쓰이는 updated_at은 수정이 앱 시계로 다시 쓴다
    private fun insertComment(
        content: String,
        linkUrl: String,
        linkTitle: String? = null,
        linkDescription: String? = null,
        linkOGImage: String? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO comments (id, post_id, user_id, content, link_url, link_title, link_description, link_og_image) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            id,
            postId,
            userId,
            content,
            linkUrl,
            linkTitle,
            linkDescription,
            linkOGImage,
        )

        return id
    }

    companion object {
        private const val LINK = "https://example.com/article"
        private const val OTHER_LINK = "https://example.org/other"
        private val LONG_LINK = "https://example.com/" + "a".repeat(120)
        private const val IMAGE = "https://img.example.com/a.png"
        private const val POST_LINK_PREFIX = "https://linksphere.click/post/"
        private val CRAWLED = UrlMetadata(title = "Article", description = "desc", ogImage = IMAGE, tags = emptyList(), pageContent = null)
    }
}
