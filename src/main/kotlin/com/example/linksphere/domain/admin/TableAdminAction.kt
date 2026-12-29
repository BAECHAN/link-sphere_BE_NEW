package com.example.linksphere.domain.admin

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** DB의 admin_actions_action_check와 값이 같아야 한다. */
enum class AdminActionType {
    AI_ANALYSIS_RETRY,
    FEED_SOURCE_CREATE,
    FEED_SOURCE_UPDATE,
    FEED_SOURCE_ENABLE,
    FEED_SOURCE_DISABLE,
    FEED_SOURCE_DELETE,
    FEED_BOT_TOPIC_UPDATE,
    CONTENT_HIDE,
    CONTENT_RESTORE,
    CONTENT_DELETE,
    REPORT_DISMISS,
    APPEAL_REJECT,
}

/** DB의 admin_actions_target_type_check와 값이 같아야 한다. */
enum class AdminActionTarget { POST, FEED_SOURCE, FEED_BOT, COMMENT }

@Entity
@Table(name = "admin_actions")
class TableAdminAction(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "actor_id", nullable = false) val actorId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 50)
    val action: AdminActionType,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: AdminActionTarget,
    @Column(name = "target_id", nullable = false) val targetId: UUID,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
)
