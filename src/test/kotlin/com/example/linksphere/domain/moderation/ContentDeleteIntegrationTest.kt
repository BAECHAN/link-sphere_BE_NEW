package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentImagesRemovedEvent
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostDeletingEvent
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.storage.UploadedImageUrls
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.util.UUID

/** 운영자가 불법촬영물을 완전히 지운 뒤 무엇이 사라지고 무엇이 남는지 실제 Postgres로 본다(docs/CONTENT-MODERATION.md). */
@ModerationIntegrationTest
@RecordApplicationEvents
class ContentDeleteIntegrationTest {

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var uploadedImageUrls: UploadedImageUrls

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var events: ApplicationEvents

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private lateinit var post: UUID

    @BeforeEach
    fun seed() {
        jdbc.insertMember(admin, role = "ADMIN")
        listOf(author, other).forEach { jdbc.insertMember(it) }
        post = jdbc.insertPost(author)
    }

    @Test
    fun `글을 완전히 지우면 딸린 댓글까지 사라지고 신고에는 결과만 남는다`() {
        jdbc.insertComment(post, other)
        // 앞서 숨겼다가 되돌린 때의 신고와 문제없음으로 닫은 신고는 그 결과 그대로다
        val closedByRestoredHide = insertReport(ModerationTarget.POST, post)
        hide(ModerationTarget.POST, post)
        contentHideService.restore(admin, ModerationTarget.POST, post)
        val closedAsFine = insertReport(ModerationTarget.POST, post, resolution = ReportResolution.NO_VIOLATION)
        val closedByCurrentHide = insertReport(ModerationTarget.POST, post)
        hide(ModerationTarget.POST, post, HideReason.SEXUAL)
        val open = insertReport(ModerationTarget.POST, post)
        val onAnotherPost = insertReport(ModerationTarget.POST, jdbc.insertPost(author))

        delete(ModerationTarget.POST, post)

        assertEquals(0, count("posts WHERE id = '$post'") + count("comments WHERE post_id = '$post'"))
        // 댓글의 이미지는 글을 지우는 다른 길과 같이 comment가 이 알림을 듣고 정리한다
        assertEquals(listOf(post), events.stream(PostDeletingEvent::class.java).map { it.postId }.toList())
        assertEquals(
            mapOf(closedByRestoredHide to "HIDDEN", closedAsFine to "NO_VIOLATION", closedByCurrentHide to "DELETED", open to "DELETED", onAnotherPost to null),
            listOf(closedByRestoredHide, closedAsFine, closedByCurrentHide, open, onAnotherPost).associateWith(::resolutionOf),
        )
        // 신고할 때의 글자는 결과와 상관없이 모두 비우고 다른 글의 것은 둔다
        assertEquals(1, count("content_reports WHERE num_nonnulls(snapshot_title, snapshot_url, snapshot_content) > 0"))
        // 이미 닫힌 신고를 닫은 때는 그대로다
        assertEquals(1, count("content_reports r JOIN content_hides h ON h.created_at = r.resolved_at WHERE r.id = '$closedByCurrentHide'"))
        assertEquals(2, count("content_hides WHERE target_id = '$post'"))
        assertEquals(1, count("admin_actions WHERE actor_id = '$admin' AND action = 'CONTENT_DELETE' AND target_type = 'POST' AND target_id = '$post'"))
    }

    // 보통 삭제는 다른 곳이 쓰는 사진을 남긴다(CommentServiceTest). 불법촬영물은 파일이 남으면 안 된다
    @Test
    fun `댓글을 완전히 지우면 다른 댓글과 프로필이 쓰는 사진 파일까지 지운다`() {
        val image = UUID.randomUUID()
        val url = uploadedImageUrls.urlOf(image)
        val comment = jdbc.insertComment(post, author, "본문\n\n$url")
        jdbc.insertComment(post, other, "같은 사진\n\n$url")
        jdbc.update("UPDATE members SET image = ? WHERE id = ?", url, other)
        val report = insertReport(ModerationTarget.COMMENT, comment)

        delete(ModerationTarget.COMMENT, comment)

        assertEquals(listOf(listOf(image)), events.stream(CommentImagesRemovedEvent::class.java).map { it.imageIds }.toList())
        assertEquals(0, count("comments WHERE id = '$comment'"))
        assertEquals("DELETED", resolutionOf(report))
        assertEquals(0, count("content_reports WHERE id = '$report' AND num_nonnulls(snapshot_title, snapshot_url, snapshot_content) > 0"))
        assertEquals(1, count("admin_actions WHERE actor_id = '$admin' AND action = 'CONTENT_DELETE' AND target_type = 'COMMENT' AND target_id = '$comment'"))
    }

    @Test
    fun `답글이 있는 댓글을 완전히 지우면 자리만 남고 본문과 링크와 숨긴 이유가 비워진다`() {
        val comment = jdbc.insertComment(post, author, "본문 https://ad.example.com")
        jdbc.update("UPDATE comments SET link_url = 'https://ad.example.com', link_title = '제목', link_description = '설명', link_og_image = 'https://ad.example.com/a.png' WHERE id = ?", comment)
        val reply = jdbc.insertComment(post, other, "답글", parent = comment)
        hide(ModerationTarget.COMMENT, comment)

        delete(ModerationTarget.COMMENT, comment)

        assertEquals(
            mapOf("content" to "삭제된 댓글입니다.", "is_deleted" to true, "links" to 0, "hidden_reason" to null, "hidden_from_author" to false),
            jdbc.queryForMap(
                "SELECT content, is_deleted, num_nonnulls(link_url, link_title, link_description, link_og_image) AS links, hidden_reason, hidden_from_author FROM comments WHERE id = ?",
                comment,
            ),
        )
        assertEquals("답글", jdbc.queryForObject("SELECT content FROM comments WHERE id = ?", String::class.java, reply))
    }

    @Test
    fun `없는 글과 댓글, 지워져 자리만 남은 댓글은 완전히 지울 수 없고 기록도 남지 않는다`() {
        val tombstone = jdbc.insertComment(post, author, isDeleted = true)

        assertThrows<PostNotFoundException> { delete(ModerationTarget.POST, UUID.randomUUID()) }
        listOf(UUID.randomUUID(), tombstone).forEach { assertThrows<CommentNotFoundException> { delete(ModerationTarget.COMMENT, it) } }

        assertEquals(0, count("admin_actions WHERE actor_id = '$admin'"))
    }

    // 신고는 회원마다 하나라 신고할 때마다 다른 회원을 쓴다
    private fun insertReport(type: ModerationTarget, target: UUID, resolution: ReportResolution? = null): UUID {
        val reporter = UUID.randomUUID()
        jdbc.insertMember(reporter)

        return jdbc.insertReport(type, target, reporter, author, ReportReason.NONCONSENSUAL_IMAGE, resolution = resolution)
    }

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason = HideReason.SPAM) {
        contentHideService.hide(admin, type, target, ContentHideRequest(reason))
        entityManager.flush()
    }

    private fun delete(type: ModerationTarget, target: UUID) {
        // JDBC로 바꾼 값을 다시 읽게 한다
        entityManager.clear()
        contentHideService.delete(admin, type, target)
        entityManager.flush()
    }

    private fun count(fromClause: String): Int = jdbc.queryForObject("SELECT count(*) FROM $fromClause", Int::class.java)!!

    private fun resolutionOf(report: UUID): String? = jdbc.queryForObject("SELECT resolution FROM content_reports WHERE id = ?", String::class.java, report)
}
