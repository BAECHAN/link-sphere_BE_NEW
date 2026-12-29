package com.example.linksphere.domain.moderation

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface AuthorHideCount {
    val authorId: UUID
    val targetType: ModerationTarget
    val count: Long
}

interface HiddenTarget {
    val id: UUID
    val targetType: ModerationTarget
    val targetId: UUID
}

// 답을 기다리는 이의. 목록과 수, 답하기가 같은 조건을 쓴다
private const val APPEAL_PENDING = "h.appealedAt IS NOT NULL AND h.appealAnsweredAt IS NULL AND h.restoredAt IS NULL"

interface ContentHideRepository : JpaRepository<TableContentHide, UUID> {

    @Query("SELECT h FROM TableContentHide h WHERE h.targetId IN :targetIds AND h.restoredAt IS NULL")
    fun findOpenByTargetIds(@Param("targetIds") targetIds: Collection<UUID>): List<TableContentHide>

    // 되돌린 기록까지 모두, 최근에 숨긴 것부터
    fun findAllByTargetIdInOrderByCreatedAtDesc(targetIds: Collection<UUID>): List<TableContentHide>

    // 되돌리지 않은 것만 센다 - 잘못 숨긴 것을 쓴 사람에게 불리하게 세지 않는다
    @Query(
        "SELECT h.authorId AS authorId, h.targetType AS targetType, COUNT(h) AS count FROM TableContentHide h " +
            "WHERE h.authorId IN :authorIds AND h.restoredAt IS NULL GROUP BY h.authorId, h.targetType",
    )
    fun countOpenByAuthorIds(@Param("authorIds") authorIds: Collection<UUID>): List<AuthorHideCount>

    @Query("SELECT h.id AS id, h.targetType AS targetType, h.targetId AS targetId FROM TableContentHide h WHERE h.createdAt < :cutoff")
    fun findTargetsByCreatedAtBefore(@Param("cutoff") cutoff: Instant): List<HiddenTarget>

    // 지금 걸린 숨김(되돌리지 않은 행)을 되돌린 것으로 바꾼다. 앞서 되돌린 행의 시각은 그대로 둔다
    @Modifying
    @Query("UPDATE TableContentHide h SET h.restoredAt = :restoredAt WHERE h.targetType = :targetType AND h.targetId = :targetId AND h.restoredAt IS NULL")
    fun markRestored(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID, @Param("restoredAt") restoredAt: Instant)

    @Query("SELECT h FROM TableContentHide h WHERE h.authorId = :authorId AND h.restoredAt IS NULL ORDER BY h.createdAt DESC, h.id")
    fun findOpenByAuthorId(@Param("authorId") authorId: UUID): List<TableContentHide>

    @Query("SELECT h FROM TableContentHide h WHERE $APPEAL_PENDING ORDER BY h.appealedAt, h.id")
    fun findPendingAppeals(pageable: Pageable): List<TableContentHide>

    @Query("SELECT COUNT(h) FROM TableContentHide h WHERE $APPEAL_PENDING")
    fun countPendingAppeals(): Long

    // 이의는 아래 세 UPDATE로만 쓴다. 바뀐 행 수를 돌려준다 - 0이면 이미 보냈거나 답했거나 되돌렸다
    @Modifying
    @Query("UPDATE TableContentHide h SET h.appealMessage = :message, h.appealedAt = :appealedAt WHERE h.id = :id AND h.appealedAt IS NULL AND h.restoredAt IS NULL")
    fun updateAppeal(@Param("id") id: UUID, @Param("message") message: String, @Param("appealedAt") appealedAt: Instant): Int

    @Modifying
    @Query("UPDATE TableContentHide h SET h.appealAnswer = :answer, h.appealAnsweredAt = :answeredAt WHERE h.id = :id AND $APPEAL_PENDING")
    fun answerAppeal(@Param("id") id: UUID, @Param("answer") answer: String?, @Param("answeredAt") answeredAt: Instant): Int

    @Modifying
    @Query("UPDATE TableContentHide h SET h.appealAnsweredAt = :answeredAt WHERE h.targetType = :targetType AND h.targetId = :targetId AND $APPEAL_PENDING")
    fun closeAppealByTarget(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID, @Param("answeredAt") answeredAt: Instant): Int

    @Modifying
    @Query("DELETE FROM TableContentHide h WHERE h.restoredAt < :cutoff")
    fun deleteByRestoredAtBefore(@Param("cutoff") cutoff: Instant): Int
}
