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

/** 글이나 댓글을 숨긴 기록. 숨길 때마다 한 행이고, 되돌리면 restoredAt이 채워진다. 대상마다 되돌리지 않은 행은 하나다. */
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
)
