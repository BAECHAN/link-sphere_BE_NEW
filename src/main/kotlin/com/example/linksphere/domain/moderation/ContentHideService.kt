package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostModerationService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 회원에게는 "최대 1년"이라고 알린다. 잡이 4일마다 돌아 360일로 두어야 1년을 넘지 않는다
private val RETENTION = Duration.ofDays(360)

/**
 * 운영자가 글과 댓글을 숨기고, 되돌리고, 불법촬영물이면 완전히 지운다(docs/CONTENT-MODERATION.md). 권한은 ContentHideAdminController의
 * @PreAuthorize가 본다. 글과 댓글을 바꾸는 일은 post·comment에 맡기고, 여기서는 숨긴 기록, 신고를 닫는 일, 쓴 회원과 신고한 회원에게
 * 보내는 알림, 관리자가 한 일을 같은 트랜잭션에 남긴다.
 *
 * 같은 대상의 일은 대상을 읽기 전에 잠가 한 줄로 세운다. 이미 숨겼거나 되돌린 것이면 바꾸지 않고 기록과 알림도 남기지 않는다.
 */
@Service
@Transactional(readOnly = true)
class ContentHideService(
    private val contentHideRepository: ContentHideRepository,
    private val contentReportRepository: ContentReportRepository,
    private val moderationTargetLock: ModerationTargetLock,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val memberService: MemberService,
    private val notificationService: NotificationService,
    private val adminActionService: AdminActionService,
) {

    /** 처리하지 않은 신고는 이미 숨긴 것이어도 모두 닫고 결과를 알린다. */
    @Transactional
    fun hide(adminId: UUID, targetType: ModerationTarget, targetId: UUID, request: ContentHideRequest) {
        moderationTargetLock.lockForTransaction(targetType, targetId)

        val authorId = getAuthorId(targetType, targetId)
        // 비밀번호를 공개한 계정은 누구나 쓴 사람으로 들어올 수 있어, 쓴 사람에게도 숨긴다
        val hiddenFromAuthor = memberService.findRole(authorId)?.sharedCredentials == true
        val changed =
            when (targetType) {
                ModerationTarget.POST -> postModerationService.hide(targetId, request.reason, hiddenFromAuthor)
                ModerationTarget.COMMENT -> commentModerationService.hide(targetId, request.reason, hiddenFromAuthor)
            }
        // 숨긴 때와 신고를 닫은 때는 같아야 한다 - 신고가 어느 숨김으로 닫혔는지 이 시각으로 가린다
        val now = Instant.now()

        if (changed) {
            contentHideRepository.save(
                TableContentHide(
                    targetType = targetType,
                    targetId = targetId,
                    authorId = authorId,
                    reason = request.reason,
                    note = request.note?.trim()?.takeIf { it.isNotEmpty() },
                    createdAt = now,
                ),
            )
            adminActionService.record(adminId, AdminActionType.CONTENT_HIDE, targetType.adminActionTarget, listOf(targetId), now)

            if (targetType == ModerationTarget.COMMENT) {
                notificationService.deleteByHiddenComment(targetId)
            }

            notify(listOf(authorId), NotificationType.CONTENT_HIDDEN, targetType, targetId, now, request.reason)
        }

        val reporterIds = contentReportRepository.findOpenReporterIds(targetType, targetId)
        contentReportRepository.closeByTarget(targetType, targetId, ReportResolution.HIDDEN, now)
        notify(reporterIds, ReportResolution.HIDDEN.notificationType, targetType, targetId, now)
    }

    /** 쓴 회원과, 이번에 숨겼다고 알린 신고한 회원에게 알린다. */
    @Transactional
    fun restore(adminId: UUID, targetType: ModerationTarget, targetId: UUID) {
        moderationTargetLock.lockForTransaction(targetType, targetId)

        val changed =
            when (targetType) {
                ModerationTarget.POST -> postModerationService.restore(targetId)
                ModerationTarget.COMMENT -> commentModerationService.restore(targetId)
            }

        if (!changed) {
            return
        }

        val now = Instant.now()
        val reporterIds = contentReportRepository.findReporterIdsClosedByCurrentHide(targetType, targetId)
        contentHideRepository.markRestored(targetType, targetId, now)
        adminActionService.record(adminId, AdminActionType.CONTENT_RESTORE, targetType.adminActionTarget, listOf(targetId), now)
        notify(listOf(getAuthorId(targetType, targetId)), NotificationType.CONTENT_RESTORED, targetType, targetId, now)
        notify(reporterIds, NotificationType.REPORT_RESTORED, targetType, targetId, now)
    }

    /**
     * 숨기지 않은 것도, 이미 숨긴 것도 지운다. 되돌릴 수 없다. 신고할 때 저장한 글자도 비우고, 숨긴 기록은 보관 기간까지 남긴다. 숨겼다고 알린
     * 신고한 회원에게도 다시 알리고, 답을 기다리던 이의는 답 없이 닫는다.
     */
    @Transactional
    fun delete(adminId: UUID, targetType: ModerationTarget, targetId: UUID) {
        moderationTargetLock.lockForTransaction(targetType, targetId)

        val authorId = getAuthorId(targetType, targetId)

        when (targetType) {
            ModerationTarget.POST -> postModerationService.delete(targetId)
            ModerationTarget.COMMENT -> commentModerationService.delete(targetId)
        }

        val now = Instant.now()
        val reporterIds =
            contentReportRepository.findOpenReporterIds(targetType, targetId) + contentReportRepository.findReporterIdsClosedByCurrentHide(targetType, targetId)
        contentReportRepository.markCurrentlyHiddenAsDeleted(targetType, targetId)
        contentReportRepository.closeByTarget(targetType, targetId, ReportResolution.DELETED, now)
        contentReportRepository.clearSnapshotsByTarget(targetType, targetId)
        contentHideRepository.closeAppealByTarget(targetType, targetId, now)
        adminActionService.record(adminId, AdminActionType.CONTENT_DELETE, targetType.adminActionTarget, listOf(targetId), now)
        notify(listOf(authorId), NotificationType.CONTENT_DELETED, targetType, targetId, now)
        notify(reporterIds, ReportResolution.DELETED.notificationType, targetType, targetId, now)
    }

    /** 되돌린 지 360일이 지난 기록과, 숨긴 지 360일이 지났고 대상이 지워진 기록을 지운다. 대상이 숨겨져 있는 동안은 남긴다. */
    @Transactional
    fun purgeExpired(now: Instant = Instant.now()) {
        val cutoff = now.minus(RETENTION)
        contentHideRepository.deleteByRestoredAtBefore(cutoff)

        val hides = contentHideRepository.findTargetsByCreatedAtBefore(cutoff)
        val ids = hides.groupBy({ it.targetType }, { it.targetId })
        val existingIds =
            postModerationService.filterExistingIds(ids[ModerationTarget.POST].orEmpty()) +
                commentModerationService.filterExistingIds(ids[ModerationTarget.COMMENT].orEmpty())

        contentHideRepository.deleteAllByIdInBatch(hides.filterNot { it.targetId in existingIds }.map { it.id })
    }

    private fun getAuthorId(targetType: ModerationTarget, targetId: UUID): UUID = when (targetType) {
        ModerationTarget.POST -> postModerationService.getAuthorId(targetId)
        ModerationTarget.COMMENT -> commentModerationService.getAuthorId(targetId)
    }

    private fun notify(recipientIds: Collection<UUID>, type: NotificationType, targetType: ModerationTarget, targetId: UUID, now: Instant, reason: HideReason? = null) {
        notificationService.recordModeration(recipientIds, type, targetType.notificationTarget, targetId, now, reason)
    }
}
