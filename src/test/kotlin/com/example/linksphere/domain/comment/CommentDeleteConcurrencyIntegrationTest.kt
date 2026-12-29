package com.example.linksphere.domain.comment

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.assertThrows
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// 댓글을 지우는 요청이 같은 댓글의 수정·답글과 겹칠 때 삭제가 남는지 실제 Postgres로 본다
// (docs/plans/2026-12-16-password-attempt-limits.md Phase 3). "처리 도중"은 본문의 링크를 검사하는 저장소 대역이 불리는 순간으로
// 잡는다 - 댓글을 읽은 뒤이고 저장하기 전이다. 그때 다른 스레드에서 겹치는 요청을 보내고, 끝나거나 잠금을 기다리기 시작하면
// 원래 요청을 이어 간다. 두 커밋이 실제로 겹쳐야 하므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(CommentService::class, NotificationService::class, NotificationFinder::class, NotificationCommentAdapter::class, CommentImageService::class, MyCommentFinder::class, AdvisoryLock::class, MemberService::class, PostLookupService::class, PostLinkParser::class, UploadedImageUrls::class, CommentDeleteFlow::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Timeout(30)
class CommentDeleteConcurrencyIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val userId = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val commentId = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update(
            "INSERT INTO members (id, email, nickname, password, email_verified) VALUES (?, ?, ?, 'enc', true)",
            userId,
            "$userId@example.com",
            userId.toString(),
        )
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", postId, userId)
        insertComment(commentId, parentId = null, content = "처음 $LINK")
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
    }

    @Test
    fun `수정하는 사이 지운 댓글은 되살아나지 않는다`() {
        insertComment(UUID.randomUUID(), parentId = commentId, content = "답글")

        val delete = whileProcessing({ commentService.deleteComment(commentId, userId) }) {
            commentService.updateComment(commentId, userId, "고친 내용 $LINK", null)
        }

        delete.get(10, TimeUnit.SECONDS)
        assertTrue(isDeleted(commentId))
    }

    @Test
    fun `지운 댓글에는 답글을 달 수 없다`() {
        insertComment(UUID.randomUUID(), parentId = commentId, content = "먼저 단 답글")
        commentService.deleteComment(commentId, userId)

        assertThrows<CommentNotFoundException> { commentService.createReply(commentId, userId, "늦은 답글", null, UUID.randomUUID()) }

        assertEquals(1, replyCount())
    }

    @Test
    fun `등록된 답글을 다시 보내면 그 사이 부모가 지워졌어도 처음 답글을 돌려준다`() {
        val key = UUID.randomUUID()
        val images = listOf("https://img.example.com/a.png")
        val textReply = commentService.createReply(commentId, userId, "답글", null, key)
        val imageKey = UUID.randomUUID()
        val imageReply = commentService.createReply(commentId, userId, "그림", images, imageKey)
        commentService.deleteComment(commentId, userId)

        assertEquals(textReply.id, commentService.createReply(commentId, userId, "답글", null, key).id)
        assertEquals(imageReply.id, commentService.createReply(commentId, userId, "그림", images, imageKey).id)
    }

    @Test
    fun `답글을 다는 사이 부모를 지워도 답글이 일반 댓글로 올라오지 않는다`() {
        val delete = whileProcessing({ commentService.deleteComment(commentId, userId) }) {
            commentService.createReply(commentId, userId, "답글 $LINK", null, UUID.randomUUID())
        }

        delete.get(10, TimeUnit.SECONDS)
        assertTrue(isDeleted(commentId))
        assertEquals(1, replyCount())
    }

    @Test
    fun `답글을 다는 사이 글을 지우면 글 삭제는 실패하지 않는다`() {
        val deletePost = whileProcessing({ jdbc.update("DELETE FROM posts WHERE id = ?", postId) }) {
            runCatching { commentService.createReply(commentId, userId, "답글 $LINK", null, UUID.randomUUID()) }.onFailure { }
        }

        deletePost.get(10, TimeUnit.SECONDS)
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Int::class.java, postId))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comments WHERE post_id = ?", Int::class.java, postId))
    }

    private fun whileProcessing(overlapping: () -> Unit, request: () -> Unit): CompletableFuture<Void> {
        var overlap: CompletableFuture<Void>? = null
        `when`(supabaseStorageClient.isManagedUrl(anyString())).thenAnswer {
            // 겹치는 요청도 이 대역을 부른다 - 한 번만 겹치게 한다
            if (overlap == null) {
                overlap = CompletableFuture()
                val started = CompletableFuture.runAsync { overlapping() }
                overlap = started
                awaitFinishedOrBlocked(started)
            }
            false
        }

        request()

        return requireNotNull(overlap) { "본문의 링크를 검사하지 않아 요청이 겹치지 않았다" }
    }

    private fun awaitFinishedOrBlocked(task: CompletableFuture<Void>) {
        while (!task.isDone && waitingLocks() == 0) {
            Thread.sleep(20)
        }
    }

    private fun waitingLocks(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java))

    private fun isDeleted(id: UUID): Boolean = requireNotNull(jdbc.queryForObject("SELECT is_deleted FROM comments WHERE id = ?", Boolean::class.java, id))

    private fun replyCount(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM comments WHERE parent_id = ?", Int::class.java, commentId))

    private fun insertComment(id: UUID, parentId: UUID?, content: String) {
        jdbc.update("INSERT INTO comments (id, post_id, user_id, parent_id, content) VALUES (?, ?, ?, ?, ?)", id, postId, userId, parentId, content)
    }

    private companion object {
        const val LINK = "https://example.com/article"
    }
}
