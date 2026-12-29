package com.example.linksphere.domain.moderation

import org.springframework.data.domain.Limit
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface ReportedTarget {
    val targetType: ModerationTarget
    val targetId: UUID
}

// 한 번에 처리한 신고 묶음. 같은 대상이 다시 신고되면 처리할 때마다 묶음이 하나씩이다
interface ResolvedReportGroup : ReportedTarget {
    val resolvedAt: Instant
}

// 먼저 볼 순서. 작을수록 먼저다
private const val URGENCY =
    "CASE WHEN r.reason = ReportReason.NONCONSENSUAL_IMAGE THEN 0 WHEN r.reason = ReportReason.SELF_HARM THEN 1 " +
        "WHEN r.reason IN (ReportReason.PRIVACY, ReportReason.RIGHTS) THEN 2 ELSE 3 END"

private const val SAME_TARGET = "r.targetType = :targetType AND r.targetId = :targetId"

// 지금 걸린 숨김으로 닫은 신고. 앞서 숨겼다가 되돌린 때의 신고는 들지 않는다
private const val CLOSED_BY_CURRENT_HIDE =
    "r.resolution = ReportResolution.HIDDEN AND r.resolvedAt >= " +
        "(SELECT h.createdAt FROM TableContentHide h WHERE h.targetType = r.targetType AND h.targetId = r.targetId AND h.restoredAt IS NULL)"

private const val CLEAR_SNAPSHOT = "UPDATE TableContentReport r SET r.snapshotTitle = NULL, r.snapshotUrl = NULL, r.snapshotContent = NULL"

// 빈 id 목록으로 부르지 않는다
interface ContentReportRepository : JpaRepository<TableContentReport, UUID> {

    fun existsByReporterIdAndTargetTypeAndTargetIdAndResolvedAtIsNull(reporterId: UUID, targetType: ModerationTarget, targetId: UUID): Boolean

    fun countByReporterIdAndCreatedAtGreaterThanEqual(reporterId: UUID, from: Instant): Long

    @Query("SELECT r.targetType AS targetType, r.targetId AS targetId FROM TableContentReport r WHERE r.reporterId = :reporterId AND r.resolvedAt IS NULL ORDER BY r.createdAt DESC, r.id")
    fun findPendingTargets(@Param("reporterId") reporterId: UUID, limit: Limit): List<ReportedTarget>

    // 처리할 신고를 대상마다 하나로 묶는다. 급한 이유가 하나라도 든 것이 먼저고, 같으면 오래 기다린 것부터다
    @Query(
        "SELECT r.targetType AS targetType, r.targetId AS targetId FROM TableContentReport r WHERE r.resolvedAt IS NULL " +
            "GROUP BY r.targetType, r.targetId ORDER BY MIN($URGENCY), MIN(r.createdAt), r.targetId",
    )
    fun findOpenTargets(pageable: Pageable): List<ReportedTarget>

    @Query("SELECT COUNT(DISTINCT r.targetId) FROM TableContentReport r WHERE r.resolvedAt IS NULL")
    fun countOpenTargets(): Long

    @Query(
        "SELECT r.targetType AS targetType, r.targetId AS targetId, r.resolvedAt AS resolvedAt FROM TableContentReport r WHERE r.resolvedAt IS NOT NULL " +
            "GROUP BY r.targetType, r.targetId, r.resolvedAt ORDER BY r.resolvedAt DESC, r.targetId",
    )
    fun findResolvedGroups(pageable: Pageable): List<ResolvedReportGroup>

    @Query(
        value = "SELECT count(*) FROM (SELECT 1 FROM content_reports WHERE resolved_at IS NOT NULL GROUP BY target_type, target_id, resolved_at) resolved_groups",
        nativeQuery = true,
    )
    fun countResolvedGroups(): Long

    @Query("SELECT r FROM TableContentReport r WHERE r.targetId IN :targetIds AND r.resolvedAt IS NULL ORDER BY r.createdAt, r.id")
    fun findOpenByTargetIds(@Param("targetIds") targetIds: Collection<UUID>): List<TableContentReport>

    // 받은 대상과 시각이 엇갈려 맞는 신고도 섞여 나온다. 묶음을 가르는 일은 부르는 쪽이 한다
    @Query("SELECT r FROM TableContentReport r WHERE r.targetId IN :targetIds AND r.resolvedAt IN :resolvedAts ORDER BY r.createdAt, r.id")
    fun findResolvedByTargetIds(@Param("targetIds") targetIds: Collection<UUID>, @Param("resolvedAts") resolvedAts: Collection<Instant>): List<TableContentReport>

    @Query("SELECT DISTINCT r.targetType AS targetType, r.targetId AS targetId FROM TableContentReport r WHERE r.id IN :ids AND r.resolvedAt IS NULL")
    fun findOpenTargetsByIds(@Param("ids") ids: Collection<UUID>): List<ReportedTarget>

    @Query("SELECT r FROM TableContentReport r WHERE r.id IN :ids AND r.resolvedAt IS NULL")
    fun findOpenByIds(@Param("ids") ids: Collection<UUID>): List<TableContentReport>

    // 처리하지 않은 신고를 한 회원
    @Query("SELECT DISTINCT r.reporterId FROM TableContentReport r WHERE $SAME_TARGET AND r.resolvedAt IS NULL")
    fun findOpenReporterIds(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID): Set<UUID>

    // 숨겼다고 알린 회원. 되돌리거나 완전히 지우기 전에 읽는다
    @Query("SELECT DISTINCT r.reporterId FROM TableContentReport r WHERE $SAME_TARGET AND $CLOSED_BY_CURRENT_HIDE")
    fun findReporterIdsClosedByCurrentHide(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID): Set<UUID>

    // 신고는 아래 두 UPDATE로만 닫는다. 이미 닫힌 신고의 결과와 시각은 바꾸지 않는다
    @Modifying
    @Query("UPDATE TableContentReport r SET r.resolution = :resolution, r.resolvedAt = :resolvedAt WHERE $SAME_TARGET AND r.resolvedAt IS NULL")
    fun closeByTarget(
        @Param("targetType") targetType: ModerationTarget,
        @Param("targetId") targetId: UUID,
        @Param("resolution") resolution: ReportResolution,
        @Param("resolvedAt") resolvedAt: Instant,
    ): Int

    @Modifying
    @Query("UPDATE TableContentReport r SET r.resolution = :resolution, r.resolvedAt = :resolvedAt WHERE r.id IN :ids AND r.resolvedAt IS NULL")
    fun closeByIds(@Param("ids") ids: Collection<UUID>, @Param("resolution") resolution: ReportResolution, @Param("resolvedAt") resolvedAt: Instant): Int

    // 숨겨 둔 것을 완전히 지울 때 결과를 고친다
    @Modifying
    @Query("UPDATE TableContentReport r SET r.resolution = ReportResolution.DELETED WHERE $SAME_TARGET AND $CLOSED_BY_CURRENT_HIDE")
    fun markCurrentlyHiddenAsDeleted(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID): Int

    @Modifying
    @Query("$CLEAR_SNAPSHOT WHERE $SAME_TARGET")
    fun clearSnapshotsByTarget(@Param("targetType") targetType: ModerationTarget, @Param("targetId") targetId: UUID): Int

    @Modifying
    @Query("$CLEAR_SNAPSHOT WHERE r.createdAt < :cutoff AND (r.snapshotTitle IS NOT NULL OR r.snapshotUrl IS NOT NULL OR r.snapshotContent IS NOT NULL)")
    fun clearSnapshotsByCreatedAtBefore(@Param("cutoff") cutoff: Instant): Int

    @Modifying
    @Query("DELETE FROM TableContentReport r WHERE r.createdAt < :cutoff")
    fun deleteByCreatedAtBefore(@Param("cutoff") cutoff: Instant): Int
}
