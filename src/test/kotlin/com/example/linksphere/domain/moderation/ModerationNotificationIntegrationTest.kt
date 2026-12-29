package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.notification.NotificationResponse
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.notification.NotificationTarget
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.common.SupabaseStorageClient
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * 운영자가 글과 댓글을 처리한 결과가 누구의 알림함에 어떻게 남는지 실제 Postgres로 본다(docs/CONTENT-MODERATION.md). 볼 수 없는 글의 알림은 글과
 * 댓글을 싣지 않아야 받는 회원에게 보인다 - 실으면 목록에서 빠진다.
 */
@ModerationIntegrationTest
class ModerationNotificationIntegrationTest {

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var reportAdminService: ReportAdminService

    @Autowired private lateinit var notificationService: NotificationService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val reporter = UUID.randomUUID()
    private val other = UUID.randomUUID()

    // 댓글은 남의 글에 달려 있다. 글쓴이(postOwner)는 댓글이 처리돼도 알림을 받지 않는다
    private val postOwner = UUID.randomUUID()
    private lateinit var commentedPost: UUID

    @BeforeEach
    fun seed() {
        jdbc.insertMember(admin, role = "ADMIN")
        listOf(author, reporter, other, postOwner).forEach { jdbc.insertMember(it) }
        commentedPost = jdbc.insertPost(postOwner, title = "댓글이 달린 글")
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기면 쓴 회원은 이유와 함께, 신고한 회원은 이유 없이 한 번씩 받는다`(type: ModerationTarget) {
        val target = insertTarget(type)
        listOf(reporter, other).forEach { report(type, target, it) }

        hide(type, target, HideReason.ABUSE)

        val toAuthor = inboxOf(author).single()
        val toReporter = inboxOf(reporter).single()
        assertAll(
            { assertEquals(NotificationType.CONTENT_HIDDEN, toAuthor.type) },
            { assertEquals(NotificationTarget.valueOf(type.name), toAuthor.targetType) },
            { assertEquals(HideReason.ABUSE, toAuthor.hideReason) },
            { assertOpens(type, target, toAuthor) },
            { assertEquals(NotificationType.REPORT_HIDDEN, toReporter.type) },
            { assertEquals(NotificationTarget.valueOf(type.name), toReporter.targetType) },
            { assertNull(toReporter.hideReason) },
            { assertOpensNothing(toReporter) },
            { assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(other)) },
            { assertEquals(emptyList<NotificationType>(), typesOf(postOwner) + typesOf(admin)) },
            { assertEquals(listOf(1, 1), listOf(author, reporter).map { notificationService.getSummary(it).unseenCount }) },
        )
    }

    // 이미 숨긴 것을 다시 숨기면 이유가 바뀌지 않으므로 쓴 회원에게 다시 알리지 않는다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `이미 숨긴 것을 다시 숨기면 남아 있던 신고의 회원만 새로 받는다`(type: ModerationTarget) {
        val target = insertTarget(type)
        report(type, target, reporter)
        hide(type, target)
        report(type, target, other)

        hide(type, target)

        assertEquals(listOf(NotificationType.CONTENT_HIDDEN), typesOf(author))
        assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(reporter))
        assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(other))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `되돌리면 쓴 회원과, 이번에 숨겼다고 알린 회원이 받는다`(type: ModerationTarget) {
        val target = insertTarget(type)
        report(type, target, reporter)
        hide(type, target)
        restore(type, target)
        assertEquals(listOf(NotificationType.REPORT_RESTORED, NotificationType.REPORT_HIDDEN), typesOf(reporter))
        report(type, target, other)
        hide(type, target)

        restore(type, target)

        assertAll(
            { assertEquals(listOf(NotificationType.REPORT_RESTORED, NotificationType.REPORT_HIDDEN), typesOf(other)) },
            { assertOpens(type, target, inboxOf(other).first()) },
            // 앞서 숨겼을 때 신고한 회원은 이미 한 번 받았다
            { assertEquals(listOf(NotificationType.REPORT_RESTORED, NotificationType.REPORT_HIDDEN), typesOf(reporter)) },
            { assertEquals(NotificationType.CONTENT_RESTORED, inboxOf(author).first().type) },
            { assertOpens(type, target, inboxOf(author).first()) },
            { assertEquals(4, inboxOf(author).size) },
        )

        restore(type, target)
        assertEquals(4, inboxOf(author).size)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `문제없다고 답한 회원은 나중에 숨기거나 되돌려도 다시 받지 않는다`(type: ModerationTarget) {
        val target = insertTarget(type)
        val report = report(type, target, reporter)
        dismiss(report)

        hide(type, target)
        restore(type, target)

        assertEquals(listOf(NotificationType.REPORT_NO_VIOLATION), typesOf(reporter))
    }

    @Test
    fun `비공개로 바뀐 글을 되돌리면 글쓴이만 받는다`() {
        val post = insertTarget(ModerationTarget.POST)
        report(ModerationTarget.POST, post, reporter)
        hide(ModerationTarget.POST, post)
        makePrivate(post)

        restore(ModerationTarget.POST, post)

        assertEquals(listOf(NotificationType.CONTENT_RESTORED, NotificationType.CONTENT_HIDDEN), typesOf(author))
        assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(reporter))
    }

    @Test
    fun `볼 수 없는 글에 단 댓글을 숨기고 되돌리면 댓글을 쓴 회원은 글 제목 없이 받는다`() {
        val comment = insertTarget(ModerationTarget.COMMENT)
        report(ModerationTarget.COMMENT, comment, reporter)
        makePrivate(commentedPost)

        hide(ModerationTarget.COMMENT, comment)
        restore(ModerationTarget.COMMENT, comment)

        val inbox = inboxOf(author)
        assertEquals(listOf(NotificationType.CONTENT_RESTORED, NotificationType.CONTENT_HIDDEN), inbox.map { it.type })
        inbox.forEach(::assertOpensNothing)
        assertEquals(2, notificationService.getSummary(author).unseenCount)
        assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(reporter))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `완전히 지우면 쓴 회원과, 처리 전이거나 숨겼다고 알린 신고의 회원이 받는다`(type: ModerationTarget) {
        val target = insertTarget(type)
        report(type, target, reporter)
        hide(type, target)
        report(type, target, other)

        delete(type, target)

        // 댓글은 행까지 지워져 앞서 보낸 숨김 알림도 외래 키를 따라 사라진다. 글은 볼 수 없는 글이라 목록에서 빠진다
        assertEquals(listOf(NotificationType.CONTENT_DELETED), typesOf(author))
        assertOpensNothing(inboxOf(author).single())
        assertEquals(1, notificationService.getSummary(author).unseenCount)
        assertEquals(listOf(NotificationType.REPORT_DELETED, NotificationType.REPORT_HIDDEN), typesOf(reporter))
        assertEquals(listOf(NotificationType.REPORT_DELETED), typesOf(other))
        assertOpensNothing(inboxOf(other).single())
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `신고를 닫으면 그때의 상태에 맞는 결과를 받는다`(type: ModerationTarget) {
        val visible = insertTarget(type)
        val hidden = insertTarget(type).also { hide(type, it) }
        val gone = UUID.randomUUID()
        val private = insertTarget(type)
        makePrivate(if (type == ModerationTarget.POST) private else postOf(private))

        // 글과 댓글의 비공개는 글 하나를 함께 쓰므로, 댓글이면 보이는 댓글을 다른 글로 옮긴다
        if (type == ModerationTarget.COMMENT) {
            jdbc.update("UPDATE comments SET post_id = ? WHERE id = ?", jdbc.insertPost(postOwner, title = "보이는 글"), visible)
            entityManager.clear()
        }

        val inbox =
            listOf(visible, hidden, gone, private).map { target ->
                val member = UUID.randomUUID().also { jdbc.insertMember(it) }
                dismiss(report(type, target, member))
                inboxOf(member).single()
            }

        assertEquals(
            listOf(
                NotificationType.REPORT_NO_VIOLATION,
                NotificationType.REPORT_HIDDEN,
                NotificationType.REPORT_ALREADY_GONE,
                NotificationType.REPORT_NO_VIOLATION,
            ),
            inbox.map { it.type },
        )
        assertOpens(type, visible, inbox.first())
        inbox.drop(1).forEach(::assertOpensNothing)
    }

    @Test
    fun `한 번에 여러 글의 신고를 닫아도 글마다 한 번씩 받고, 이미 닫힌 신고는 다시 알리지 않는다`() {
        val posts = List(2) { insertTarget(ModerationTarget.POST) }
        val reports = posts.flatMap { post -> listOf(reporter, other).map { report(ModerationTarget.POST, post, it) } }

        repeat(2) { dismiss(*reports.toTypedArray()) }

        listOf(reporter, other).forEach { member -> assertEquals(posts.toSet(), inboxOf(member).also { assertEquals(2, it.size) }.map { it.postId }.toSet()) }
    }

    // 볼 수 없게 된 글의 제목을 계속 보이지 않는다. 댓글 알림과 같다
    @Test
    fun `제목이 보이던 답은 글을 볼 수 없게 되면 목록과 숫자에서 빠진다`() {
        val post = insertTarget(ModerationTarget.POST)
        dismiss(report(ModerationTarget.POST, post, reporter))
        assertEquals("글", inboxOf(reporter).single().postTitle)

        makePrivate(post)

        assertEquals(emptyList<NotificationType>(), typesOf(reporter))
        assertEquals(0, notificationService.getSummary(reporter).unseenCount)
    }

    @Test
    fun `댓글을 숨기면 그 댓글이 달렸다는 알림만 사라지고 되돌려도 다시 생기지 않는다`() {
        val comment = insertTarget(ModerationTarget.COMMENT)
        val otherComment = insertTarget(ModerationTarget.COMMENT)
        listOf(comment, otherComment).forEach { insertCommentNotification(it) }
        assertEquals(2, inboxOf(postOwner).size)
        hide(ModerationTarget.COMMENT, comment)
        restore(ModerationTarget.COMMENT, comment)

        hide(ModerationTarget.COMMENT, comment)

        assertEquals(listOf(otherComment), inboxOf(postOwner).map { it.commentId })
        assertEquals(1, notificationService.getSummary(postOwner).unseenCount)
        assertEquals(listOf(NotificationType.CONTENT_HIDDEN, NotificationType.CONTENT_RESTORED, NotificationType.CONTENT_HIDDEN), typesOf(author))
    }

    // 화면에 나온 댓글을 읽음으로 바꾸는 데 쓰는 칸이라, 댓글 id가 없는 알림이 섞이면 옛 화면이 깨진다
    @Test
    fun `안 읽은 알림 목록에는 댓글과 답글만 있고 숫자에는 모두 센다`() {
        val comment = insertTarget(ModerationTarget.COMMENT)
        insertCommentNotification(comment)
        val post = jdbc.insertPost(postOwner)

        hide(ModerationTarget.POST, post)

        val summary = notificationService.getSummary(postOwner)
        assertEquals(2, summary.unseenCount)
        assertEquals(listOf(comment), summary.unread.map { it.commentId })
    }

    // 데모 계정은 비밀번호가 공개돼 누구나 알림함을 연다. 영구 삭제된 회원의 알림은 지울 기회가 다시 없다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `데모 계정과 영구 삭제된 회원에게는 저장하지 않고 탈퇴 유예 중인 회원에게는 저장한다`(type: ModerationTarget) {
        jdbc.update("UPDATE members SET role = 'DEMO' WHERE id = ?", author)
        jdbc.update("UPDATE members SET deleted_at = now() WHERE id = ?", reporter)
        jdbc.update("UPDATE members SET deletion_requested_at = now() WHERE id = ?", other)
        val target = insertTarget(type)
        listOf(reporter, other).forEach { report(type, target, it) }

        hide(type, target)
        restore(type, target)
        delete(type, target)

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id IN (?, ?)", Int::class.java, author, reporter))
        assertEquals(listOf(NotificationType.REPORT_HIDDEN), typesOf(other))
    }

    private fun assertOpens(type: ModerationTarget, target: UUID, notification: NotificationResponse) {
        val isPost = type == ModerationTarget.POST
        assertAll(
            { assertEquals(if (isPost) target else postOf(target), notification.postId) },
            { assertEquals(jdbc.queryForObject("SELECT title FROM posts WHERE id = ?", String::class.java, notification.postId), notification.postTitle) },
            { assertEquals(target.takeUnless { isPost }, notification.commentId) },
            { assertNull(notification.author) },
            { assertNull(notification.content) },
        )
    }

    private fun assertOpensNothing(notification: NotificationResponse) {
        assertEquals(listOf(null, null, null, null, null), listOf(notification.postId, notification.postTitle, notification.commentId, notification.author, notification.content))
    }

    private fun insertTarget(type: ModerationTarget): UUID = when (type) {
        ModerationTarget.POST -> jdbc.insertPost(author)
        ModerationTarget.COMMENT -> jdbc.insertComment(commentedPost, author)
    }

    private fun postOf(comment: UUID): UUID = jdbc.queryForObject("SELECT post_id FROM comments WHERE id = ?", UUID::class.java, comment)!!

    private fun report(type: ModerationTarget, target: UUID, member: UUID): UUID = jdbc.insertReport(type, target, member, author)

    private fun insertCommentNotification(comment: UUID) {
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (?, ?, 'COMMENT', ?, ?, now())",
            UUID.randomUUID(),
            postOwner,
            commentedPost,
            comment,
        )
    }

    private fun makePrivate(post: UUID) {
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", post)
        entityManager.clear()
    }

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason = HideReason.SPAM) = contentHideService.hide(admin, type, target, ContentHideRequest(reason)).also { sync() }

    private fun restore(type: ModerationTarget, target: UUID) = contentHideService.restore(admin, type, target).also { sync() }

    private fun delete(type: ModerationTarget, target: UUID) = contentHideService.delete(admin, type, target).also { sync() }

    private fun dismiss(vararg reports: UUID) = reportAdminService.dismiss(admin, reports.toList()).also { sync() }

    // 요청마다 트랜잭션이 다른 운영처럼, 앞 단계가 읽어 둔 엔티티가 다음 단계에 남지 않게 한다
    private fun sync() {
        entityManager.flush()
        entityManager.clear()
    }

    private fun inboxOf(member: UUID): List<NotificationResponse> = notificationService.getNotificationsByCursor(member, null, 50).content

    private fun typesOf(member: UUID): List<NotificationType> = inboxOf(member).map { it.type }
}
