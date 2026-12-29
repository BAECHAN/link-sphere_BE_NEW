package com.example.linksphere.domain.notification

import com.example.linksphere.domain.post.HideReason
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class NotificationResponse(
    val id: UUID,
    val type: NotificationType,
    // 운영자가 처리한 글이나 댓글의 종류. 댓글·답글 알림이면 null이다
    val targetType: NotificationTarget?,
    // 숨긴 이유. type이 CONTENT_HIDDEN일 때만 있다
    val hideReason: HideReason?,
    // 댓글을 쓴 회원과 댓글 본문. 댓글·답글 알림에만 있다
    val author: NotificationAuthor?,
    // 댓글 본문 그대로다. 첨부 이미지는 본문 끝에 한 줄에 주소 하나로 붙어 있다(CommentService.buildFinalContent)
    val content: String?,
    // 누르면 열 글과 댓글. 받는 회원이 볼 수 없는 것의 알림이면 null이고, 대상이 글이면 commentId만 null이다
    val postId: UUID?,
    val postTitle: String?,
    val commentId: UUID?,
    val createdAt: Instant,
    val isRead: Boolean,
)

data class NotificationAuthor(val id: UUID, val nickname: String, val image: String?)

data class NotificationPageResponse(
    val content: List<NotificationResponse>,
    // 다음 쪽을 읽을 cursor. null이면 마지막 쪽이다.
    val nextCursor: String? = null,
)

data class NotificationSummaryResponse(
    // 알림함을 열어 확인하지 않은 알림 수. 목록에 나오지 않는 알림은 세지 않는다
    val unseenCount: Int,
    // 읽지 않은 댓글·답글 알림(최근 것부터 100건까지). 화면이 보여 준 댓글과 견주어 읽음으로 바꾼다
    val unread: List<UnreadNotification>,
)

data class UnreadNotification(val id: UUID, val postId: UUID, val commentId: UUID)

// 이 알림까지, 그보다 먼저 온 것을 모두 확인했다
data class MarkNotificationsSeenRequest(val throughId: UUID)

data class MarkNotificationsReadRequest(
    @field:Size(min = 1, max = NotificationService.MAX_UNREAD)
    val ids: List<UUID>,
)
