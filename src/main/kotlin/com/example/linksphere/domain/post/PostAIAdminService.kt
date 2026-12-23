package com.example.linksphere.domain.post

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionTarget
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.CursorKeyType
import com.example.linksphere.global.common.Paging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

// 정렬이 하나뿐이다. cursor에 담는 키는 PostRepository.findUnfinishedAIStatusesAfter의 인자 순서와 맞춘다
private const val SORT = "LATEST"
private val KEYS = listOf(CursorKeyType.TIME, CursorKeyType.ID)

private val FAR_FUTURE = Instant.parse("9999-12-31T00:00:00Z")

// 모든 비트가 1이라 Postgres의 uuid 순서에서 가장 뒤다
private val LAST_ID = UUID(-1L, -1L)

// claimForReanalysis는 상태를 이름으로 받는다
private val RETRYABLE_STATUSES = PostAdminStatus.entries.filter { it.retryable }.map { it.name }

/**
 * 관리자가 AI 요약이 없는 글을 보고 다시 맡긴다. 권한은 PostAIAdminController의 @PreAuthorize가 본다.
 *
 * 목록은 PostAdminService가 새로 맡았다. 여기 남은 목록은 새 화면이 배포된 뒤 지운다(docs/plans/2026-12-23-post-management.md Phase 3).
 */
@Service
@Transactional(readOnly = true)
class PostAIAdminService(
    private val postRepository: PostRepository,
    private val adminActionService: AdminActionService,
    private val eventPublisher: ApplicationEventPublisher,
) {

    companion object {
        // 사용자 결정(docs/plans/2026-12-23-admin-ai-analysis.md)
        const val MAX_RETRY = 10

        // 맡긴 지 이만큼 지나도 안 끝났으면 멈춘 글로 본다. PostAIBackfillRunner가 처리 중인 글을 피하려고 쓰는 값과 같다
        val STALLED_AFTER: Duration = Duration.ofHours(1)
    }

    fun getStatusesByCursor(viewerId: UUID, status: PostAIAdminStatus?, cursor: String?, size: Int): PostAIStatusPageResponse {
        val stalledBefore = Instant.now().minus(STALLED_AFTER)
        val after = cursor?.let { CursorCodec.decode(it, SORT, KEYS).keys } ?: listOf(FAR_FUTURE, LAST_ID)
        val pageSize = Paging.coerceSize(size)

        val rows =
            postRepository.findUnfinishedAIStatusesAfter(
                statuses = status.toAIStatuses(),
                requestedFrom = if (status == PostAIAdminStatus.PROCESSING) stalledBefore else Instant.EPOCH,
                requestedBefore = if (status == PostAIAdminStatus.STALLED) stalledBefore else FAR_FUTURE,
                createdAt = after[0] as Instant,
                id = after[1] as UUID,
                limit = Limit.of(pageSize + 1),
            )
        val page = rows.take(pageSize)

        return PostAIStatusPageResponse(
            content = page.map { toResponse(it, viewerId, stalledBefore) },
            nextCursor = page.lastOrNull()?.takeIf { rows.size > pageSize }?.let { CursorCodec.encode(SORT, listOf(it.createdAt, it.id)) },
            counts = countStatuses(stalledBefore),
        )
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
            eventPublisher.publishEvent(PostReanalysisRequestedEvent(requested))
        }

        return PostAIRetryResponse(requestedIds = requested, skippedIds = skipped)
    }

    private fun PostAIAdminStatus?.toAIStatuses(): List<AIStatus> = when (this) {
        null -> listOf(AIStatus.FAILED, AIStatus.NONE, AIStatus.PENDING)
        PostAIAdminStatus.FAILED -> listOf(AIStatus.FAILED)
        PostAIAdminStatus.NONE -> listOf(AIStatus.NONE)
        PostAIAdminStatus.STALLED, PostAIAdminStatus.PROCESSING -> listOf(AIStatus.PENDING)
    }

    private fun countStatuses(stalledBefore: Instant): PostAIStatusCounts {
        val counts = postRepository.countUnfinishedAIStatuses(stalledBefore).associateBy { it.aiStatus }
        val pending = counts[AIStatus.PENDING]
        val stalled = pending?.staleCount ?: 0

        return PostAIStatusCounts(
            failed = counts[AIStatus.FAILED]?.count ?: 0,
            none = counts[AIStatus.NONE]?.count ?: 0,
            stalled = stalled,
            processing = (pending?.count ?: 0) - stalled,
        )
    }

    // 다른 회원의 비공개 글은 제목과 링크를 응답에 싣지 않는다(사용자 결정) - 다시 맡기는 데 필요 없다
    private fun toResponse(row: PostAIStatusRow, viewerId: UUID, stalledBefore: Instant): PostAIStatusResponse {
        val hidden = row.privatePost && row.userId != viewerId

        return PostAIStatusResponse(
            id = row.id,
            title = row.title.takeUnless { hidden },
            url = row.url.takeUnless { hidden },
            isPrivate = row.privatePost,
            status = row.toAdminStatus(stalledBefore),
            createdAt = row.createdAt,
            requestedAt = row.aiRequestedAt,
        )
    }

    private fun PostAIStatusRow.toAdminStatus(stalledBefore: Instant): PostAIAdminStatus = when (aiStatus) {
        AIStatus.FAILED -> PostAIAdminStatus.FAILED
        AIStatus.NONE -> PostAIAdminStatus.NONE
        AIStatus.PENDING -> if ((aiRequestedAt ?: createdAt) < stalledBefore) PostAIAdminStatus.STALLED else PostAIAdminStatus.PROCESSING
        AIStatus.COMPLETED -> throw IllegalStateException("COMPLETED post in unfinished list: $id")
    }
}
