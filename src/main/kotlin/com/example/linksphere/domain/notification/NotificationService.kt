package com.example.linksphere.domain.notification

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.CursorKeyType
import com.example.linksphere.global.common.Paging
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 정렬이 하나뿐이다. cursor에 담는 키는 findLatestAfter의 인자 순서와 맞춘다
private const val SORT = "LATEST"
private val KEYS = listOf(CursorKeyType.TIME, CursorKeyType.ID)

// CommentService의 같은 이름 상수와 문구가 같다
private const val DELETED_MEMBER_NICKNAME = "탈퇴한 사용자"

// 사용자 결정(docs/plans/2026-12-21-notification-inbox.md). 잡이 4일마다 돌아 실제로는 최대 약 94일 남는다
private val RETENTION = Duration.ofDays(90)

/**
 * 서버에 저장하는 알림함. 푸시(infra/fcm)와 별개다 - 푸시를 놓치거나 받지 못하는 브라우저에서도 다시 볼 수 있게 한다.
 *
 * 상태가 둘이다. 확인(seenAt)은 알림함을 열었는가로 종 위의 숫자를, 읽음(readAt)은 그 댓글을 봤는가로 줄의 점을 정한다.
 */
@Service
@Transactional(readOnly = true)
class NotificationService(
    private val notificationRepository: NotificationRepository,
    private val notificationFinder: NotificationFinder,
    private val notificationCommentPort: NotificationCommentPort,
    private val postLookupService: PostLookupService,
    private val memberService: MemberService,
) {

    companion object {
        const val MAX_UNREAD = 100
    }

    /**
     * 댓글을 저장하는 트랜잭션에 합류한다 - 댓글이 취소되면 알림도 남지 않는다. 부르기 전에 댓글을 먼저 save해야 한다(외래 키).
     * 영구 삭제된 회원의 글에도 댓글은 달리므로, 그 회원의 알림을 비운 뒤 다시 쌓이지 않게 저장하지 않는다.
     */
    @Transactional
    fun record(recipientId: UUID, type: NotificationType, postId: UUID, commentId: UUID, createdAt: Instant) {
        if (memberService.isPurged(recipientId)) {
            return
        }

        notificationRepository.save(
            TableNotification(recipientId = recipientId, type = type, postId = postId, commentId = commentId, createdAt = createdAt),
        )
    }

    /** 답글이 있어 댓글 행이 남는 삭제용이다. 행까지 지우는 삭제는 외래 키가 알림을 함께 지운다. */
    @Transactional
    fun deleteByComment(commentId: UUID) {
        notificationRepository.deleteByCommentId(commentId)
    }

    fun getNotificationsByCursor(userId: UUID, cursor: String?, size: Int): NotificationPageResponse {
        val after = cursor?.let { CursorCodec.decode(it, SORT, KEYS).keys }
        val slice = notificationFinder.findAfter(userId, after, Paging.coerceSize(size))
        val comments = notificationCommentPort.findByIds(slice.content.map { it.notification.commentId })
        val profiles = memberService.findProfiles(comments.values.map { it.authorId })

        return NotificationPageResponse(
            // 알림을 읽은 뒤 댓글이 지워졌으면 그 줄은 뺀다
            content =
            slice.content.mapNotNull { visible ->
                comments[visible.notification.commentId]?.let { comment ->
                    val profile = profiles[comment.authorId]
                    val author = NotificationAuthor(comment.authorId, profile?.nickname ?: DELETED_MEMBER_NICKNAME, profile?.image)

                    toResponse(visible, comment, author)
                }
            },
            nextCursor = slice.nextKeys?.let { CursorCodec.encode(SORT, it) },
        )
    }

    /** 볼 수 없게 된 글의 알림은 목록에서처럼 세지 않는다 - 세면 알림함을 열어도 사라지지 않는 숫자가 된다. */
    fun getSummary(userId: UUID): NotificationSummaryResponse {
        val unseen = notificationRepository.countUnseenByPost(userId)
        val visiblePostIds = postLookupService.findVisibleTitles(unseen.map { it.postId }, userId).keys

        return NotificationSummaryResponse(
            unseenCount = unseen.filter { it.postId in visiblePostIds }.sumOf { it.count }.toInt(),
            unread = notificationRepository.findUnread(userId, Limit.of(MAX_UNREAD)).map { UnreadNotification(it.id, it.postId, it.commentId) },
        )
    }

    /** throughId보다 늦게 온 알림은 건드리지 않는다 - 화면에 아직 보이지 않았다. */
    @Transactional
    fun markSeen(userId: UUID, throughId: UUID) {
        notificationRepository.markSeenThrough(userId, throughId, Instant.now())
    }

    /** 남의 알림이나 없는 알림의 id는 무시한다. */
    @Transactional
    fun markRead(userId: UUID, ids: List<UUID>) {
        notificationRepository.markRead(userId, ids, Instant.now())
    }

    @Transactional
    fun purgeExpired(now: Instant = Instant.now()): Int = notificationRepository.deleteByCreatedAtBefore(now.minus(RETENTION))

    private fun toResponse(visible: VisibleNotification, comment: NotificationComment, author: NotificationAuthor) = NotificationResponse(
        id = visible.notification.id,
        type = visible.notification.type,
        author = author,
        content = comment.content,
        postId = visible.notification.postId,
        postTitle = visible.postTitle,
        commentId = visible.notification.commentId,
        createdAt = visible.notification.createdAt,
        isRead = visible.notification.readAt != null,
    )
}
