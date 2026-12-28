package com.example.linksphere.domain.moderation

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * 회원이 글이나 댓글을 신고한 기록. 처리하지 않은 신고는 회원과 대상마다 하나다. 닫거나 사본을 비우는 일은 ContentReportRepository의
 * UPDATE로만 한다.
 */
@Entity
@Table(name = "content_reports")
class TableContentReport(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "reporter_id", nullable = false) val reporterId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: ModerationTarget,
    @Column(name = "target_id", nullable = false) val targetId: UUID,
    @Column(name = "author_id", nullable = false) val authorId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    val reason: ReportReason,
    @Column(name = "detail", length = 500) val detail: String? = null,
    // 신고할 때의 글자. 신고한 뒤 고치거나 지워도 판단할 수 있게 남긴다. 글이면 content는 링크에서 읽은 설명이다. 90일이 지나거나 완전히
    // 지우면 모두 비운다
    @Column(name = "snapshot_title", columnDefinition = "text") val snapshotTitle: String? = null,
    @Column(name = "snapshot_url", columnDefinition = "text") val snapshotUrl: String? = null,
    @Column(name = "snapshot_content", columnDefinition = "text") val snapshotContent: String? = null,
    // 신고한 글이나 댓글을 쓴 때
    @Column(name = "target_created_at", nullable = false) val targetCreatedAt: Instant,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
    // 처리하지 않았으면 둘 다 null이다
    @Column(name = "resolved_at") val resolvedAt: Instant? = null,
    @Enumerated(EnumType.STRING)
    @Column(name = "resolution", length = 20)
    val resolution: ReportResolution? = null,
)
