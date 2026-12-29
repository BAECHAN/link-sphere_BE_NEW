package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.common.Paging
import com.example.linksphere.global.exception.AppealNotPendingException
import com.example.linksphere.global.exception.ContentNotHiddenException
import com.example.linksphere.global.exception.InvalidInputException
import org.springframework.data.domain.PageRequest
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

private const val MAX_STATUSES = 100

/**
 * 숨긴 글이나 댓글을 쓴 회원이 다시 봐 달라고 하고, 운영자가 그대로 두기로 답한다(docs/CONTENT-MODERATION.md). 숨겨져 있는 동안 한 번만 보낼 수
 * 있어 숨긴 기록(content_hides)에 함께 적는다. 받아들여 되돌리는 일은 ContentHideService.restore가 한다.
 */
@Service
@Transactional(readOnly = true)
class AppealService(
    private val contentHideRepository: ContentHideRepository,
    private val moderationTargetLock: ModerationTargetLock,
    private val moderationTargetAssembler: ModerationTargetAssembler,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val notificationService: NotificationService,
    private val adminActionService: AdminActionService,
) {

    /** 숨겨져 있는 내 글과 댓글의 이의 상태(최근에 숨긴 것부터 100개). 지워진 것은 뺀다. */
    fun getAppeals(authorId: UUID): List<AppealStatusResponse> = filterShownToAuthor(contentHideRepository.findOpenByAuthorId(authorId))
        .take(MAX_STATUSES)
        .map { AppealStatusResponse(it.targetType, it.targetId, it.reason, it.appealedAt, it.appealAnswer) }

    /** 이미 보냈으면 바꾸지 않는다 - 응답을 받지 못해 다시 보내도 한 건이다. */
    @Transactional
    fun appeal(authorId: UUID, request: AppealRequest) {
        val message = request.message.trim()

        if (message.isEmpty()) {
            throw InvalidInputException("Message is required")
        }

        moderationTargetLock.lockForTransaction(request.targetType, request.targetId)
        requireExists(request.targetType, request.targetId)

        val hide =
            filterShownToAuthor(contentHideRepository.findOpenByTargetIds(listOf(request.targetId))).firstOrNull { it.authorId == authorId }
                ?: throw ContentNotHiddenException(request.targetId)

        contentHideRepository.updateAppeal(hide.id, message, Instant.now())
    }

    /** 답을 기다리는 요청을 오래된 것부터 준다. [page]는 1부터다. */
    fun getPendingAppeals(viewerId: UUID, page: Int, size: Int): AppealPageResponse {
        val hides = contentHideRepository.findPendingAppeals(PageRequest.of(Paging.coercePage(page) - 1, Paging.coerceSize(size)))
        val targets = moderationTargetAssembler.toResponses(hides.map { ModerationTargetRecord(it.targetType, it.targetId, it.authorId) }, viewerId)

        return AppealPageResponse(
            content =
            hides.map {
                AppealCardResponse(
                    hideId = it.id,
                    target = targets.getValue(it.targetId),
                    reason = it.reason,
                    note = it.note,
                    hiddenAt = it.createdAt,
                    message = it.appealMessage!!,
                    appealedAt = it.appealedAt!!,
                )
            },
            totalCount = contentHideRepository.countPendingAppeals(),
        )
    }

    /** 그대로 숨겨 두기로 답하고 쓴 회원에게 알린다. 대상이 이미 지워졌으면 답과 알림 없이 닫기만 한다. */
    @Transactional
    fun reject(adminId: UUID, hideId: UUID, request: AppealRejectRequest) {
        val hide = contentHideRepository.findByIdOrNull(hideId) ?: throw AppealNotPendingException(hideId)
        moderationTargetLock.lockForTransaction(hide.targetType, hide.targetId)

        val exists = exists(hide.targetType, hide.targetId)
        val answer = request.answer?.trim()?.takeIf { it.isNotEmpty() && exists }

        if (exists && answer == null) {
            throw InvalidInputException("Answer is required")
        }

        val now = Instant.now()

        if (contentHideRepository.answerAppeal(hideId, answer, now) == 0) {
            throw AppealNotPendingException(hideId)
        }

        if (exists) {
            notificationService.recordModeration(listOf(hide.authorId), NotificationType.APPEAL_REJECTED, hide.targetType.notificationTarget, hide.targetId, now)
        }

        adminActionService.record(adminId, AdminActionType.APPEAL_REJECT, hide.targetType.adminActionTarget, listOf(hide.targetId), now)
    }

    // 지워진 것과, 쓴 사람에게도 숨긴 것(비밀번호를 공개한 계정이 쓴 것)을 뺀다
    private fun filterShownToAuthor(hides: List<TableContentHide>): List<TableContentHide> {
        val ids = hides.groupBy({ it.targetType }, { it.targetId })
        val posts = postModerationService.findStates(ids[ModerationTarget.POST].orEmpty()).filterValues { !it.hiddenFromAuthor }
        val comments = commentModerationService.findStates(ids[ModerationTarget.COMMENT].orEmpty()).filterValues { !it.isDeleted && !it.hiddenFromAuthor }

        return hides.filter { it.targetId in posts || it.targetId in comments }
    }

    private fun exists(targetType: ModerationTarget, targetId: UUID): Boolean = when (targetType) {
        ModerationTarget.POST -> postModerationService.filterExistingIds(listOf(targetId))
        ModerationTarget.COMMENT -> commentModerationService.filterExistingIds(listOf(targetId))
    }.isNotEmpty()

    private fun requireExists(targetType: ModerationTarget, targetId: UUID) {
        when (targetType) {
            ModerationTarget.POST -> postModerationService.getAuthorId(targetId)
            ModerationTarget.COMMENT -> commentModerationService.getAuthorId(targetId)
        }
    }
}
