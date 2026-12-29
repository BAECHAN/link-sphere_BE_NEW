package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.common.Paging
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 운영자가 신고를 보고 "문제없음"으로 닫는다(docs/CONTENT-MODERATION.md). 권한은 ReportAdminController의 @PreAuthorize가 본다. 숨기거나 완전히
 * 지우면서 신고를 닫는 일은 ContentHideService가 한다.
 */
@Service
@Transactional(readOnly = true)
class ReportAdminService(
    private val contentReportRepository: ContentReportRepository,
    private val contentHideRepository: ContentHideRepository,
    private val moderationTargetLock: ModerationTargetLock,
    private val moderationTargetAssembler: ModerationTargetAssembler,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val memberService: MemberService,
    private val notificationService: NotificationService,
    private val adminActionService: AdminActionService,
) {

    /** 같은 대상의 신고를 카드 하나로 묶어 준다. [page]는 1부터다. */
    fun getReports(viewerId: UUID, status: ReportStatus, page: Int, size: Int): ReportPageResponse {
        val pageable = PageRequest.of(Paging.coercePage(page) - 1, Paging.coerceSize(size))

        return when (status) {
            ReportStatus.OPEN -> ReportPageResponse(toCards(findOpenGroups(pageable), viewerId), contentReportRepository.countOpenTargets())
            ReportStatus.RESOLVED -> ReportPageResponse(toCards(findResolvedGroups(pageable), viewerId), contentReportRepository.countResolvedGroups())
        }
    }

    fun getCounts(): ReportCountResponse = ReportCountResponse(
        openCount = contentReportRepository.countOpenTargets(),
        resolvedCount = contentReportRepository.countResolvedGroups(),
        appealCount = contentHideRepository.countPendingAppeals(),
    )

    /**
     * 받은 신고를 닫고 신고한 회원에게 결과를 알린다. 이미 닫힌 신고는 넘긴다. 결과는 대상의 지금 상태로 정한다 - 다른 탭에서 방금 숨긴 글의 신고가 "문제없음"으로 닫히지
     * 않게 하려는 것이다.
     */
    @Transactional
    fun dismiss(adminId: UUID, reportIds: List<UUID>) {
        contentReportRepository.findOpenTargetsByIds(reportIds).sortedBy { it.targetId }.forEach { moderationTargetLock.lockForTransaction(it.targetType, it.targetId) }

        // 잠금을 기다리는 동안 다른 요청이 닫았을 수 있어 신고를 다시 읽는다
        val reportsByTarget = contentReportRepository.findOpenByIds(reportIds).groupBy { it.targetType to it.targetId }
        val targetIds = reportsByTarget.keys.groupBy({ (type, _) -> type }, { (_, id) -> id })
        val posts = postModerationService.findStates(targetIds[ModerationTarget.POST].orEmpty())
        val comments = commentModerationService.findStates(targetIds[ModerationTarget.COMMENT].orEmpty())
        val now = Instant.now()

        reportsByTarget.forEach { (target, reports) ->
            val (targetType, targetId) = target
            val comment = comments[targetId]
            val exists = targetId in posts || comment?.isDeleted == false
            val resolution =
                when {
                    !exists -> ReportResolution.ALREADY_GONE
                    (posts[targetId]?.hiddenReason ?: comment?.hiddenReason) != null -> ReportResolution.HIDDEN
                    else -> ReportResolution.NO_VIOLATION
                }

            contentReportRepository.closeByIds(reports.map { it.id }, resolution, now)
            notificationService.recordModeration(reports.map { it.reporterId }, resolution.notificationType, targetType.notificationTarget, targetId, now)
            adminActionService.record(adminId, AdminActionType.REPORT_DISMISS, targetType.adminActionTarget, listOf(targetId), now)
        }
    }

    // 묶음을 읽고 신고를 읽는 사이에 다른 요청이 닫아 비어 버린 묶음은 뺀다
    private fun findOpenGroups(pageable: Pageable): List<List<TableContentReport>> {
        val targets = contentReportRepository.findOpenTargets(pageable)

        if (targets.isEmpty()) {
            return emptyList()
        }

        val reports = contentReportRepository.findOpenByTargetIds(targets.map { it.targetId }).groupBy { it.targetId }

        return targets.mapNotNull { reports[it.targetId] }
    }

    private fun findResolvedGroups(pageable: Pageable): List<List<TableContentReport>> {
        val groups = contentReportRepository.findResolvedGroups(pageable)

        if (groups.isEmpty()) {
            return emptyList()
        }

        val reports = contentReportRepository.findResolvedByTargetIds(groups.map { it.targetId }, groups.map { it.resolvedAt }).groupBy { it.targetId to it.resolvedAt }

        return groups.mapNotNull { reports[it.targetId to it.resolvedAt] }
    }

    // 묶음 하나는 같은 대상의, 함께 처리한(또는 아직 처리하지 않은) 신고이고 오래된 것부터다
    private fun toCards(groups: List<List<TableContentReport>>, viewerId: UUID): List<ReportCardResponse> {
        if (groups.isEmpty()) {
            return emptyList()
        }

        val targets = moderationTargetAssembler.toResponses(groups.map { it.first() }.map { ModerationTargetRecord(it.targetType, it.targetId, it.authorId, it.targetCreatedAt) }, viewerId)
        val nicknames = memberService.findProfiles(groups.flatten().map { it.reporterId }).mapValues { (_, profile) -> profile.nickname }
        val hiddenTargetIds = groups.map { it.first() }.filter { it.resolution == ReportResolution.HIDDEN }.map { it.targetId }
        val hides = if (hiddenTargetIds.isEmpty()) emptyMap() else contentHideRepository.findAllByTargetIdInOrderByCreatedAtDesc(hiddenTargetIds).groupBy { it.targetId }

        return groups.map { reports ->
            val first = reports.first()
            val target = targets.getValue(first.targetId)

            ReportCardResponse(
                target = target,
                reportedContent = toReportedContent(reports.last()),
                reports = reports.map { ReportResponse(it.id, nicknames[it.reporterId], it.reason, it.detail, it.createdAt) },
                badge = toBadge(first, target.exists, hides[first.targetId].orEmpty()),
                resolvedAt = first.resolvedAt,
            )
        }
    }

    private fun toReportedContent(report: TableContentReport): ModerationContentResponse? = when {
        report.snapshotTitle == null && report.snapshotUrl == null && report.snapshotContent == null -> null
        report.targetType == ModerationTarget.COMMENT -> moderationTargetAssembler.toCommentContent(report.snapshotContent.orEmpty())
        else -> ModerationContentResponse(title = report.snapshotTitle, url = report.snapshotUrl, text = report.snapshotContent, imageUrls = emptyList())
    }

    private fun toBadge(report: TableContentReport, exists: Boolean, hides: List<TableContentHide>): ReportBadge? = when (report.resolution) {
        null -> null

        ReportResolution.NO_VIOLATION -> ReportBadge.NO_VIOLATION

        ReportResolution.ALREADY_GONE -> ReportBadge.ALREADY_GONE

        ReportResolution.DELETED -> ReportBadge.DELETED

        ReportResolution.HIDDEN -> {
            // 이 신고를 닫은 숨김. 되돌린 지 오래돼 기록이 먼저 지워졌으면 없다
            val hide = hides.firstOrNull { it.createdAt <= report.resolvedAt }
            val restored = if (hide == null) exists else hide.restoredAt != null

            when {
                restored -> ReportBadge.RESTORED
                exists -> ReportBadge.HIDDEN
                else -> ReportBadge.GONE_AFTER_HIDDEN
            }
        }
    }
}
