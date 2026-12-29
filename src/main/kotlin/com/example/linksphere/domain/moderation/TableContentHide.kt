package com.example.linksphere.domain.moderation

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
 * 글이나 댓글을 숨긴 기록. 숨길 때마다 한 행이고, 되돌리면 restoredAt이 채워진다. 대상마다 되돌리지 않은 행은 하나다. 되돌린 때와 이의 네
 * 칸은 ContentHideRepository의 UPDATE 문만 바꾼다.
 */
@Entity
@Table(name = "content_hides")
class TableContentHide(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: ModerationTarget,
    @Column(name = "target_id", nullable = false) val targetId: UUID,
    @Column(name = "author_id", nullable = false) val authorId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    val reason: HideReason,
    // 관리자만 보는 메모
    @Column(name = "note", length = 500) val note: String? = null,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
    @Column(name = "restored_at") val restoredAt: Instant? = null,
    // 쓴 회원이 다시 봐 달라며 적은 이유와 보낸 때. 숨겨져 있는 동안 한 번만 보낼 수 있다
    @Column(name = "appeal_message", length = 500) val appealMessage: String? = null,
    @Column(name = "appealed_at") val appealedAt: Instant? = null,
    // 그대로 숨겨 두기로 한 까닭과 답한 때. 대상이 지워져 답 없이 닫았으면 때만 있다
    @Column(name = "appeal_answer", length = 500) val appealAnswer: String? = null,
    @Column(name = "appeal_answered_at") val appealAnsweredAt: Instant? = null,
)
