package com.example.linksphere.domain.notification

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** 내 글에 달린 댓글(COMMENT)이나 내 댓글에 달린 답글(REPLY). DB의 notifications_type_check와 값이 같아야 한다. */
enum class NotificationType { COMMENT, REPLY }

// 확인·읽음 시각은 NotificationRepository의 UPDATE 문만 바꾼다
@Entity
@Table(name = "notifications")
class TableNotification(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "recipient_id", nullable = false) val recipientId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    val type: NotificationType,
    @Column(name = "post_id", nullable = false) val postId: UUID,
    @Column(name = "comment_id", nullable = false) val commentId: UUID,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
    @Column(name = "seen_at") val seenAt: Instant? = null,
    @Column(name = "read_at") val readAt: Instant? = null,
)
