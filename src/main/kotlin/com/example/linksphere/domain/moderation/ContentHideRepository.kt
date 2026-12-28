package com.example.linksphere.domain.moderation

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface ContentHideRepository : JpaRepository<TableContentHide, UUID> {

    // 지금 걸린 숨김(되돌리지 않은 행)을 되돌린 것으로 바꾼다. 앞서 되돌린 행의 시각은 그대로 둔다
    @Modifying
    @Query("UPDATE TableContentHide h SET h.restoredAt = :restoredAt WHERE h.targetType = :targetType AND h.targetId = :targetId AND h.restoredAt IS NULL")
    fun markRestored(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID, @Param("restoredAt") restoredAt: Instant)
}
