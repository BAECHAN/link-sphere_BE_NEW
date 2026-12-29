package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentAuthor
import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentResponse
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.support.PostgresIntegrationTest
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * 운영자가 숨긴 댓글이 누구에게 어떻게 보이는지 실제 Postgres로 본다(docs/plans/2026-12-26-report-and-hide.md). 자리는 늘 남고, 쓴 사람이
 * 아니면 내용과 쓴 사람을 알 수 있는 값이 모두 비어야 한다 - 지운 댓글은 이름과 사진이 남으므로 같은 처리로는 모자라다.
 */
@PostgresIntegrationTest
@Import(
    CommentService::class,
    CommentImageService::class,
    MyCommentFinder::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    PostLookupService::class,
    PostLinkParser::class,
    UploadedImageUrls::class,
    MemberService::class,
    CommentDeleteFlow::class,
)
@TestPropertySource(properties = ["app.frontend.url=https://linksphere.click"])
class HiddenCommentIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    private val postAuthor = UUID.randomUUID()
    private val writer = UUID.randomUUID()
    private val reader = UUID.randomUUID()
    private val post = UUID.randomUUID()

    // writer가 쓴 댓글과, 거기 달린 reader의 답글
    private val comment = UUID.randomUUID()
    private val reply = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        mapOf(postAuthor to "글쓴이", writer to "댓글쓴이", reader to "읽는이").forEach { (id, nickname) ->
            jdbc.update("INSERT INTO members (id, email, nickname, image) VALUES (?, ?, ?, ?)", id, "$id@example.com", nickname, "https://img.example.com/$id.webp")
        }
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', '글', false)", post, postAuthor)
        jdbc.update(
            "INSERT INTO comments (id, post_id, user_id, content, link_url, link_title) VALUES (?, ?, ?, ?, 'https://ad.example.com', '광고 제목')",
            comment,
            post,
            writer,
            CONTENT,
        )
        jdbc.update("INSERT INTO comments (id, post_id, user_id, parent_id, content) VALUES (?, ?, ?, ?, '답글')", reply, post, reader, comment)
        listOf(writer, reader).forEach { jdbc.update("INSERT INTO comment_reactions (user_id, comment_id) VALUES (?, ?)", it, comment) }
    }

    @Test
    fun `쓴 사람이 아니면 자리만 남고 내용과 쓴 사람이 비워진다`() {
        val before = seenBy(reader)
        assertEquals(CONTENT, before.content)
        assertEquals("댓글쓴이", before.author.nickname)
        assertEquals("광고 제목", before.linkMetadata?.title)
        assertEquals(2, before.likeCount)
        assertTrue(before.isLiked)

        hide()

        assertAll(
            listOf(reader, postAuthor, null).map { viewer ->
                {
                    val seen = seenBy(viewer)

                    assertEquals(
                        CommentResponse(
                            id = comment,
                            content = "운영자가 숨긴 댓글이에요.",
                            isDeleted = false,
                            author = CommentAuthor(UUID(0, 0), "", null),
                            likeCount = 0,
                            isLiked = false,
                            createdAt = before.createdAt,
                            linkMetadata = null,
                            isHidden = true,
                            hiddenReason = null,
                        ),
                        seen.copy(replies = emptyList()),
                    )
                    assertEquals(listOf("답글"), seen.replies.map { it.content })
                }
            },
        )
    }

    @Test
    fun `쓴 사람에게는 그대로 보이고 이유가 붙는다`() {
        val before = seenBy(writer)

        hide(HideReason.ABUSE)

        assertEquals(before.copy(isHidden = true, hiddenReason = HideReason.ABUSE), seenBy(writer))
        assertEquals(mapOf(comment to HideReason.ABUSE), myCommentsOf(writer))
    }

    @Test
    fun `숨긴 댓글에는 쓴 사람도 좋아요와 답글을 남길 수 없다`() {
        hide()

        assertAll(
            listOf(writer, reader).flatMap { member ->
                listOf(
                    { assertThrows<InvalidInputException> { commentService.setCommentLike(comment, member, liked = true) } },
                    { assertThrows<InvalidInputException> { commentService.setCommentLike(comment, member, liked = false) } },
                    { assertThrows<CommentNotFoundException> { commentService.createReply(comment, member, "새 답글", null) } },
                )
            },
        )
    }

    // 응답을 못 받아 다시 보낸 요청이다 - 그 사이 부모가 숨겨졌어도 이미 등록된 답글은 실패로 답하지 않는다(지운 댓글과 같다)
    @Test
    fun `이미 등록된 답글을 다시 보내면 그 답글을 돌려준다`() {
        val key = UUID.randomUUID()
        val registered = commentService.createReply(comment, reader, "새 답글", null, key)
        entityManager.flush()

        hide()

        assertEquals(registered.id, commentService.createReply(comment, reader, "새 답글", null, key).id)
    }

    @Test
    fun `쓴 사람이 고쳐도 숨김이 풀리지 않는다`() {
        // 댓글을 읽어 둔 뒤에 숨긴다 - 옛 값(숨기지 않음)을 든 채 저장해도 숨김을 덮지 않아야 한다
        seenBy(writer)
        jdbc.update("UPDATE comments SET hidden_reason = 'SPAM' WHERE id = ?", comment)

        commentService.updateComment(comment, writer, "고친 댓글", null)
        entityManager.flush()
        entityManager.clear()

        assertEquals("운영자가 숨긴 댓글이에요.", seenBy(reader).content)
        assertEquals("고친 댓글", seenBy(writer).content)
    }

    @Test
    fun `답글이 있는 숨긴 댓글을 쓴 사람이 지우면 지운 댓글로 보이고 숨긴 이유가 남지 않는다`() {
        hide(fromAuthor = false)

        commentService.deleteComment(comment, writer)
        entityManager.flush()
        entityManager.clear()

        val seen = seenBy(reader)
        assertEquals("삭제된 댓글입니다.", seen.content)
        assertTrue(seen.isDeleted)
        assertFalse(seen.isHidden)
        assertNull(seenBy(writer).hiddenReason)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM comments WHERE id = ? AND hidden_reason IS NULL AND NOT hidden_from_author", Int::class.java, comment))
    }

    // 데모 계정은 비밀번호가 공개돼 있어 누구나 쓴 사람으로 들어온다
    @Test
    fun `쓴 사람에게도 숨긴 댓글은 쓴 사람 화면에서도 비워지고 고치거나 지울 수 없다`() {
        hide(fromAuthor = true)

        val seen = seenBy(writer)

        assertEquals("운영자가 숨긴 댓글이에요.", seen.content)
        assertEquals(CommentAuthor(UUID(0, 0), "", null), seen.author)
        assertNull(seen.hiddenReason)
        assertEquals(emptyMap<UUID, HideReason?>(), myCommentsOf(writer))
        assertThrows<CommentNotFoundException> { commentService.updateComment(comment, writer, "고친 댓글", null) }
        assertThrows<CommentNotFoundException> { commentService.deleteComment(comment, writer) }
    }

    private fun seenBy(viewer: UUID?): CommentResponse = commentService.getComments(post, viewer).single()

    private fun myCommentsOf(member: UUID): Map<UUID, HideReason?> = commentService.getMyCommentsByCursor(member, null, 20).content.associate { it.id to it.hiddenReason }

    private fun hide(reason: HideReason = HideReason.SPAM, fromAuthor: Boolean = false) {
        jdbc.update("UPDATE comments SET hidden_reason = ?, hidden_from_author = ? WHERE id = ?", reason.name, fromAuthor, comment)
        entityManager.clear()
    }

    private companion object {
        const val CONTENT = "이 링크 보세요 https://ad.example.com"
    }
}
