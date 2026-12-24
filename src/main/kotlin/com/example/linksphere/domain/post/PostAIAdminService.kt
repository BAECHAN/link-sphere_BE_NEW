package com.example.linksphere.domain.post

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionTarget
import com.example.linksphere.domain.admin.AdminActionType
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

// claimForReanalysis는 상태를 이름으로 받는다
private val RETRYABLE_STATUSES = PostAdminStatus.entries.filter { it.retryable }.map { it.name }

/** 관리자가 고른 글의 AI 분석을 다시 맡긴다. 목록은 PostAdminService가 준다. 권한은 PostAIAdminController의 @PreAuthorize가 본다. */
@Service
@Transactional(readOnly = true)
class PostAIAdminService(
    private val postRepository: PostRepository,
    private val adminActionService: AdminActionService,
    private val postAIAnalysisLogService: PostAIAnalysisLogService,
    private val eventPublisher: ApplicationEventPublisher,
) {

    companion object {
        // 관리자 화면이 한 쪽에 보여 주는 최대 수와 같다 - 보이는 글을 모두 골라 맡긴다(사용자 결정, docs/plans/2026-12-24-post-page-size-and-bulk-retry.md)
        const val MAX_RETRY = 50

        // 맡긴 지 이만큼 지나도 안 끝났으면 멈춘 글로 본다. PostAIBackfillRunner가 처리 중인 글을 피하려고 쓰는 값과 같다
        val STALLED_AFTER: Duration = Duration.ofHours(1)
    }

    /** 다시 맡길 수 있는 글만 PENDING으로 바꾸고 기록을 남긴다. 분석은 커밋된 뒤 잡이 한다(PostReanalysisService). */
    @Transactional
    fun retry(adminId: UUID, postIds: List<UUID>): PostAIRetryResponse {
        val now = Instant.now()
        val stalledBefore = now.minus(STALLED_AFTER)

        // id 순으로 바꾼다 - 겹친 요청이 같은 글들을 다른 순서로 잠그면 서로 기다린다
        val (requested, skipped) = postIds.distinct().sorted().partition { postRepository.claimForReanalysis(it, now, stalledBefore, RETRYABLE_STATUSES) == 1 }

        if (requested.isNotEmpty()) {
            adminActionService.record(adminId, AdminActionType.AI_ANALYSIS_RETRY, AdminActionTarget.POST, requested, now)
            postAIAnalysisLogService.recordRetries(requested, now)
            eventPublisher.publishEvent(PostReanalysisRequestedEvent(requested))
        }

        return PostAIRetryResponse(requestedIds = requested, skippedIds = skipped)
    }
}
