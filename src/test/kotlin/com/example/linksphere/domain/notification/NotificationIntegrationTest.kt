package com.example.linksphere.domain.notification

import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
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
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * 알림함을 댓글 등록부터 실제 Postgres까지 본다(docs/plans/2026-12-21-notification-inbox.md). 알림은 이름·본문·제목을 저장하지 않고
 * 볼 때 댓글과 글에서 읽으므로, "지우거나 비공개로 바꾸면 사라진다"는 세 패키지의 쿼리가 함께 돌아야 확인된다.
 */
@PostgresIntegrationTest
@Import(
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    CommentService::class,
    CommentImageService::class,
    MyCommentFinder::class,
    PostLookupService::class,
    PostLinkParser::class,
    UploadedImageUrls::class,
    MemberService::class,
    CommentDeleteFlow::class,
)
class NotificationIntegrationTest {

    @Autowired private lateinit var notificationService: NotificationService

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    private val owner = UUID.randomUUID()
    private val friend = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val post = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        insertMember(owner, "글쓴이")
        insertMember(friend, "친구")
        insertMember(stranger, "남")
        insertPost(post, owner, "글 제목")
    }

    @Test
    fun `내 글에 댓글이 달리면 누가 무슨 말을 어느 글에 썼는지 알림이 하나 생긴다`() {
        val comment = comment(friend, "반가워요")

        val notification = notificationsOf(owner).single()

        assertEquals(NotificationType.COMMENT, notification.type)
        assertEquals(friend, notification.author?.id)
        assertEquals("친구", notification.author?.nickname)
        assertEquals("반가워요", notification.content)
        assertEquals(post, notification.postId)
        assertEquals("글 제목", notification.postTitle)
        assertEquals(comment, notification.commentId)
        assertFalse(notification.isRead)
        assertTrue(notificationsOf(friend).isEmpty())
    }

    // 답글의 알림은 부모 댓글을 쓴 사람만 받는다. 글쓴이는 받지 않는다(푸시와 같다)
    @Test
    fun `내 댓글에 답글이 달리면 댓글을 쓴 사람에게만 알림이 생긴다`() {
        val parent = comment(friend, "댓글")
        val reply = reply(parent, stranger, "답글")

        val notification = notificationsOf(friend).single()

        assertEquals(NotificationType.REPLY, notification.type)
        assertEquals(reply, notification.commentId)
        assertEquals(listOf(parent), notificationsOf(owner).map { it.commentId })
    }

    @Test
    fun `내 글에 내가 단 댓글과 내 댓글에 내가 단 답글은 알림이 생기지 않는다`() {
        val mine = comment(owner, "내 댓글")
        reply(mine, owner, "내 답글")

        assertTrue(notificationsOf(owner).isEmpty())
        assertEquals(0, notificationService.getSummary(owner).unseenCount)
    }

    @Test
    fun `댓글을 고치면 알림에도 고친 내용이 보인다`() {
        val comment = comment(friend, "오타")
        commentService.updateComment(comment, friend, "고침", null)
        sync()

        assertEquals("고침", notificationsOf(owner).single().content)
    }

    @Test
    fun `댓글을 지우면 답글이 있어 자리가 남아도 알림이 사라진다`() {
        val alone = comment(friend, "답글 없음")
        val withReply = comment(friend, "답글 있음")
        reply(withReply, stranger, "답글")

        assertEquals(2, countRows(owner))

        listOf(alone, withReply).forEach { commentService.deleteComment(it, friend) }
        sync()

        assertTrue(notificationsOf(owner).isEmpty())
        assertEquals(0, notificationService.getSummary(owner).unseenCount)
        assertEquals(0, countRows(owner))
    }

    @Test
    fun `글이 지워지면 그 글의 알림도 사라진다`() {
        val parent = comment(friend, "댓글")
        reply(parent, owner, "답글")
        assertEquals(2, countRows(owner) + countRows(friend))

        jdbc.update("DELETE FROM posts WHERE id = ?", post)

        assertEquals(0, countRows(owner) + countRows(friend))
    }

    // 볼 수 없는 글의 알림까지 세면 알림함을 열어도 사라지지 않는 숫자가 된다
    @Test
    fun `글이 비공개로 바뀌면 글쓴이가 아닌 사람의 알림은 목록에도 숫자에도 없다`() {
        val parent = comment(friend, "댓글")
        reply(parent, owner, "답글")
        assertEquals(1, notificationService.getSummary(friend).unseenCount)

        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", post)
        entityManager.clear()

        assertTrue(notificationsOf(friend).isEmpty())
        assertEquals(0, notificationService.getSummary(friend).unseenCount)
        assertEquals(1, notificationsOf(owner).size)
    }

    // 기록은 지우지 않으므로 다시 공개하면 돌아온다
    @Test
    fun `글이 비공개인 동안 글쓴이가 아닌 사람의 요약에서 안 읽은 알림이 빠지고 다시 공개하면 돌아온다`() {
        val parent = comment(friend, "댓글")
        setPrivate(true)
        val reply = reply(parent, owner, "비공개로 바꾼 뒤의 답글")

        assertTrue(notificationService.getSummary(friend).unread.isEmpty())
        assertEquals(listOf(parent), notificationService.getSummary(owner).unread.map { it.commentId })

        setPrivate(false)

        assertEquals(listOf(reply), notificationService.getSummary(friend).unread.map { it.commentId })
    }

    // 알림함을 열어 확인한 알림은 숫자를 세는 조회에 나오지 않는다
    @Test
    fun `확인했지만 읽지 않은 알림도 볼 수 있는 글이면 요약에 남고 볼 수 없는 글이면 빠진다`() {
        val reply = reply(comment(friend, "댓글"), owner, "답글")
        notificationService.markSeen(friend, notificationsOf(friend).single().id)
        entityManager.clear()

        assertEquals(listOf(reply), notificationService.getSummary(friend).unread.map { it.commentId })

        setPrivate(true)

        assertTrue(notificationService.getSummary(friend).unread.isEmpty())
    }

    // 탈퇴해도 글은 남아 댓글이 계속 달린다. 영구 삭제 때 이미 비운 알림이 다시 쌓이면 안 된다
    @Test
    fun `탈퇴가 끝난 회원에게는 알림을 저장하지 않고 유예 중인 회원에게는 저장한다`() {
        jdbc.update("UPDATE members SET deletion_requested_at = now() WHERE id = ?", owner)
        comment(friend, "유예 중")
        assertEquals(1, countRows(owner))

        jdbc.update("UPDATE members SET deleted_at = now() WHERE id = ?", owner)
        entityManager.clear()
        comment(friend, "영구 삭제 뒤")

        assertEquals(1, countRows(owner))
    }

    @Test
    fun `쓴 사람이 탈퇴하면 알림은 남고 이름만 바뀐다`() {
        comment(friend, "댓글")

        jdbc.update("UPDATE members SET deleted_at = now() WHERE id = ?", friend)
        entityManager.clear()

        assertEquals("탈퇴한 사용자", notificationsOf(owner).single().author?.nickname)
    }

    @Test
    fun `가려진 알림이 섞여 있어도 쪽을 채워 가며 끝까지 중복·누락 없이 최신순으로 읽는다`() {
        val hiddenPost = UUID.randomUUID()
        insertPost(hiddenPost, stranger, "남의 비공개 글", isPrivate = true)
        val visible =
            (1..12).mapNotNull { hour ->
                val hidden = hour % 3 == 0 || hour == 11
                insertNotification(owner, at(hour), postId = if (hidden) hiddenPost else post).takeIf { !hidden }
            }.reversed()

        val pages = mutableListOf<List<UUID>>()
        var cursor: String? = null
        do {
            val page = notificationService.getNotificationsByCursor(owner, cursor, 2)
            pages.add(page.content.map { it.id })
            cursor = page.nextCursor
        } while (cursor != null && pages.size < 20)

        assertEquals(visible, pages.flatten())
        assertEquals(List(pages.size - 1) { 2 }, pages.dropLast(1).map { it.size })
    }

    // 알림함을 연 뒤에 온 알림까지 확인한 것으로 바꾸면 보지 못한 알림의 숫자가 사라진다
    @Test
    fun `확인하면 화면에 보인 알림까지만 숫자에서 빠지고 점은 남는다`() {
        val old = insertNotification(owner, at(1))
        val shown = insertNotification(owner, at(2))
        val later = insertNotification(owner, at(3))

        notificationService.markSeen(owner, shown)
        entityManager.clear()

        val summary = notificationService.getSummary(owner)
        assertEquals(1, summary.unseenCount)
        assertEquals(listOf(later, shown, old), summary.unread.map { it.id })
        assertTrue(notificationsOf(owner).none { it.isRead })
    }

    @Test
    fun `읽은 알림은 점이 사라지고 알림함을 열지 않았어도 숫자에서 빠진다`() {
        val read = insertNotification(owner, at(1))
        val other = insertNotification(owner, at(2))

        notificationService.markRead(owner, listOf(read))
        entityManager.clear()

        assertEquals(mapOf(other to false, read to true), notificationsOf(owner).associate { it.id to it.isRead })
        val summary = notificationService.getSummary(owner)
        assertEquals(1, summary.unseenCount)
        assertEquals(listOf(other), summary.unread.map { it.id })
    }

    @Test
    fun `남의 알림은 확인하거나 읽음으로 바꿀 수 없다`() {
        val mine = insertNotification(owner, at(1))

        notificationService.markSeen(friend, mine)
        notificationService.markRead(friend, listOf(mine))
        entityManager.clear()

        assertEquals(1, notificationService.getSummary(owner).unseenCount)
        assertFalse(notificationsOf(owner).single().isRead)
    }

    // 다른 사람의 알림 id로 내 알림을 확인 처리하면 그 알림의 시각을 떠볼 수 있다
    @Test
    fun `남의 알림을 기준으로는 내 알림도 확인되지 않는다`() {
        insertNotification(owner, at(1))
        val others = insertNotification(friend, at(2))

        notificationService.markSeen(owner, others)
        entityManager.clear()

        assertEquals(1, notificationService.getSummary(owner).unseenCount)
    }

    @Test
    fun `90일이 지난 알림만 지운다`() {
        val now = Instant.parse("2026-12-21T00:00:00Z")
        insertNotification(owner, now.minus(Duration.ofDays(90)).minusSeconds(1))
        val kept = insertNotification(owner, now.minus(Duration.ofDays(90)).plusSeconds(1))

        assertEquals(1, notificationService.purgeExpired(now))

        assertEquals(listOf(kept), jdbc.queryForList("SELECT id FROM notifications", UUID::class.java))
    }

    // 배포 때 한 번만 도는 SQL이라 파일을 그대로 다시 실행해 무엇이 채워지는지 본다
    @Test
    fun `배포 때 최근 90일의 댓글만 읽은 상태로 채운다`() {
        val leaver = UUID.randomUUID()
        val leaversPost = UUID.randomUUID()
        insertMember(leaver, "탈퇴 신청")
        jdbc.update("UPDATE members SET deleted_at = now() WHERE id = ?", leaver)
        insertPost(leaversPost, leaver, "탈퇴한 사람의 글")
        val recent = Instant.now().minus(Duration.ofDays(1))
        val comment = insertComment(friend, recent)
        val reply = insertComment(owner, recent, parentId = comment)
        insertComment(friend, recent.minus(Duration.ofDays(90)))
        insertComment(owner, recent)
        insertComment(friend, recent, parentId = comment) // 자기 댓글에 단 답글
        insertComment(friend, recent, isDeleted = true)
        insertComment(friend, recent, postId = leaversPost)

        jdbc.execute(ClassPathResource("db/migration/V7__fill_recent_notifications.sql").getContentAsString(Charsets.UTF_8))

        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM notifications", Int::class.java))
        assertEquals(listOf(comment to true), notificationsOf(owner).map { it.commentId to it.isRead })
        assertEquals(listOf(reply to true), notificationsOf(friend).map { it.commentId to it.isRead })
        assertEquals(0, notificationService.getSummary(owner).unseenCount)
    }

    private fun setPrivate(isPrivate: Boolean) {
        jdbc.update("UPDATE posts SET is_private = ? WHERE id = ?", isPrivate, post)
        entityManager.clear()
    }

    private fun comment(author: UUID, content: String): UUID = commentService.createComment(post, author, content, null).id.also { sync() }

    private fun reply(parent: UUID, author: UUID, content: String): UUID = commentService.createReply(parent, author, content, null).id.also { sync() }

    // 요청마다 트랜잭션이 다른 운영처럼, 앞 단계가 읽어 둔 엔티티가 다음 단계에 남지 않게 한다
    private fun sync() {
        entityManager.flush()
        entityManager.clear()
    }

    private fun notificationsOf(member: UUID): List<NotificationResponse> {
        val page = notificationService.getNotificationsByCursor(member, null, 50)
        assertNull(page.nextCursor)

        return page.content
    }

    private fun at(hour: Int): Instant = Instant.parse("2026-12-01T00:00:00Z").plus(Duration.ofHours(hour.toLong()))

    private fun countRows(member: UUID): Int = jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Int::class.java, member)!!

    private fun insertMember(id: UUID, nickname: String) {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", id, "$id@example.com", nickname)
    }

    private fun insertPost(id: UUID, author: UUID, title: String, isPrivate: Boolean = false) {
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', ?, ?)", id, author, title, isPrivate)
    }

    private fun insertComment(author: UUID, createdAt: Instant, parentId: UUID? = null, postId: UUID = post, isDeleted: Boolean = false): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO comments (id, post_id, user_id, parent_id, content, is_deleted, created_at) VALUES (?, ?, ?, ?, 'c', ?, ?)",
            id,
            postId,
            author,
            parentId,
            isDeleted,
            Timestamp.from(createdAt),
        )

        return id
    }

    private fun insertNotification(recipient: UUID, createdAt: Instant, postId: UUID = post): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (?, ?, 'COMMENT', ?, ?, ?)",
            id,
            recipient,
            postId,
            insertComment(stranger, createdAt, postId = postId),
            Timestamp.from(createdAt),
        )

        return id
    }
}
