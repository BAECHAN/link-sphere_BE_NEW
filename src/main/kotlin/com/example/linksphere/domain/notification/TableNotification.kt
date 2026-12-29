package com.example.linksphere.domain.notification

import com.example.linksphere.domain.post.HideReason
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * DB의 notifications_type_check와 값이 같아야 한다(DBCatalogRulesIntegrationTest).
 *
 * @property opensTarget 누르면 그 글이나 댓글을 여는 종류인지. 아니면 볼 수 없는 것의 알림이라 글과 댓글의 id를 저장하지 않는다
 */
enum class NotificationType(val opensTarget: Boolean) {
    COMMENT(true), // 내 글에 달린 댓글
    REPLY(true), // 내 댓글에 달린 답글

    // 아래 넷은 운영자가 처리한 글이나 댓글을 쓴 회원이 받는다
    CONTENT_HIDDEN(true), // 숨겼다
    CONTENT_RESTORED(true), // 다시 보이게 했다
    CONTENT_DELETED(false), // 완전히 지웠다
    APPEAL_REJECTED(true), // 다시 봐 달라고 했지만 그대로 숨겨 두기로 했다

    // 아래 다섯은 신고한 회원이 받는다
    REPORT_HIDDEN(false), // 숨겼다
    REPORT_DELETED(false), // 완전히 지웠다
    REPORT_NO_VIOLATION(true), // 문제없다고 보고 그대로 두었다
    REPORT_ALREADY_GONE(false), // 처리할 때 이미 지워져 있었다
    REPORT_RESTORED(true), // 숨겼다가 다시 보이게 했다
}

/** 운영자가 처리한 대상의 종류. DB의 notifications_target_type_check와 값이 같아야 한다(DBCatalogRulesIntegrationTest). */
enum class NotificationTarget { POST, COMMENT }

// 확인·읽음 시각은 NotificationRepository의 UPDATE 문만 바꾼다
@Entity
@Table(name = "notifications")
class TableNotification(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "recipient_id", nullable = false) val recipientId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    val type: NotificationType,
    // 누르면 열 글과 댓글. 댓글·답글 알림에는 늘 둘 다 있다. 운영자가 처리한 알림은 받는 회원이 볼 수 있는 글일 때만 있다
    @Column(name = "post_id") val postId: UUID?,
    @Column(name = "comment_id") val commentId: UUID?,
    // 운영자가 처리한 알림에만 있다
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20)
    val targetType: NotificationTarget? = null,
    // CONTENT_HIDDEN에만 있다. 신고한 회원에게는 숨긴 이유를 알리지 않는다
    @Enumerated(EnumType.STRING)
    @Column(name = "hide_reason", length = 20)
    val hideReason: HideReason? = null,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
    @Column(name = "seen_at") val seenAt: Instant? = null,
    @Column(name = "read_at") val readAt: Instant? = null,
)
