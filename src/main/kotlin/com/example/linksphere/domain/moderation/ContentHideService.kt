package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.member.MemberService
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
 * @PreAuthorize가 본다. 글과 댓글을 바꾸는 일은 post·comment에 맡기고, 여기서는 숨긴 기록, 신고를 닫는 일, 관리자가 한 일을 같은 트랜잭션에
 * 남긴다.
 *
 * 같은 대상의 일은 대상을 읽기 전에 잠가 한 줄로 세운다. 이미 숨겼거나 되돌린 것이면 바꾸지 않고 기록도 남기지 않는다.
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
    private val adminActionService: AdminActionService,
) {

    /** 처리하지 않은 신고는 이미 숨긴 것이어도 모두 닫는다. */
    @Transactional
    fun hide(adminId: UUID, targetType: ModerationTarget, targetId: UUID, request: ContentHideRequest) {
        moderationTargetLock.lockForTransaction(targetType, targetId)

        val authorId =
            when (targetType) {
                ModerationTarget.POST -> postModerationService.getAuthorId(targetId)
                ModerationTarget.COMMENT -> commentModerationService.getAuthorId(targetId)
            }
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
        }

        contentReportRepository.closeByTarget(targetType, targetId, ReportResolution.HIDDEN, now)
    }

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
        contentHideRepository.markRestored(targetType, targetId, now)
        adminActionService.record(adminId, AdminActionType.CONTENT_RESTORE, targetType.adminActionTarget, listOf(targetId), now)
    }

    /** 숨기지 않은 것도, 이미 숨긴 것도 지운다. 되돌릴 수 없다. 신고할 때 저장한 글자도 비우고, 숨긴 기록은 보관 기간까지 남긴다. */
    @Transactional
    fun delete(adminId: UUID, targetType: ModerationTarget, targetId: UUID) {
        moderationTargetLock.lockForTransaction(targetType, targetId)

        when (targetType) {
            ModerationTarget.POST -> postModerationService.delete(targetId)
            ModerationTarget.COMMENT -> commentModerationService.delete(targetId)
        }

        val now = Instant.now()
        contentReportRepository.markCurrentlyHiddenAsDeleted(targetType, targetId)
        contentReportRepository.closeByTarget(targetType, targetId, ReportResolution.DELETED, now)
        contentReportRepository.clearSnapshotsByTarget(targetType, targetId)
        adminActionService.record(adminId, AdminActionType.CONTENT_DELETE, targetType.adminActionTarget, listOf(targetId), now)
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
}
