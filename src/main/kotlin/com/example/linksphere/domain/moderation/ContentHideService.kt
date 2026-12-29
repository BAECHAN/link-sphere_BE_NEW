package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.common.AdvisoryLock
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 운영자가 글과 댓글을 숨기고 되돌린다(docs/CONTENT-MODERATION.md). 권한은 ContentHideAdminController의 @PreAuthorize가 본다. 글과 댓글의
 * 칸을 바꾸는 일은 post·comment에 맡기고, 여기서는 숨긴 기록과 관리자가 한 일을 같은 트랜잭션에 남긴다.
 *
 * 같은 대상의 일은 대상을 읽기 전에 잠가 한 줄로 세운다. 이미 그 상태면 아무것도 바꾸지 않고 기록도 남기지 않는다.
 */
@Service
@Transactional(readOnly = true)
class ContentHideService(
    private val contentHideRepository: ContentHideRepository,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val memberService: MemberService,
    private val adminActionService: AdminActionService,
    private val advisoryLock: AdvisoryLock,
) {

    @Transactional
    fun hide(adminId: UUID, targetType: ModerationTarget, targetId: UUID, request: ContentHideRequest) {
        lockTarget(targetType, targetId)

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

        if (!changed) {
            return
        }

        val now = Instant.now()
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

    @Transactional
    fun restore(adminId: UUID, targetType: ModerationTarget, targetId: UUID) {
        lockTarget(targetType, targetId)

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

    private fun lockTarget(targetType: ModerationTarget, targetId: UUID) {
        advisoryLock.lockForTransaction("moderation:$targetType:$targetId")
    }
}
