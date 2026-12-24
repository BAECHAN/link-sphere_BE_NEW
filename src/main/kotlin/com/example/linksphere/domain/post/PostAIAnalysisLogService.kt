package com.example.linksphere.domain.post

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 글을 분석할 때마다 기록을 남기고 관리자 화면에 준다. 맡길 때 한 행을 만들고, 끝나면 가장 최근 행에 결과를 적는다 - 끝날 때만 남기면
 * 멈춘 분석이 보이지 않는다.
 *
 * 쓰는 함수는 부르는 쪽의 트랜잭션에 합류한다. 글의 ai_* 값과 함께 저장되거나 함께 취소된다.
 */
@Service
@Transactional(readOnly = true)
class PostAIAnalysisLogService(private val postAIAnalysisLogRepository: PostAIAnalysisLogRepository) {

    /** 저장한 글의 지금 상태로 한 행을 더한다. 본문을 읽지 못해 맡기지 못한 글은 끝난 채로 남는다. */
    @Transactional
    fun record(post: TablePost, trigger: PostAIAnalysisTrigger) {
        postAIAnalysisLogRepository.save(
            TablePostAIAnalysisLog(
                postId = post.id!!,
                trigger = trigger,
                status = post.aiStatus,
                reason = post.aiStatusReason,
                contentLength = post.aiContentLength,
                requestedAt = post.aiRequestedAt ?: Instant.now(),
            ),
        )
    }

    /** 관리자가 다시 맡긴 글마다 한 행을 더한다. */
    @Transactional
    fun recordRetries(postIds: List<UUID>, requestedAt: Instant) {
        postAIAnalysisLogRepository.saveAll(
            postIds.map { TablePostAIAnalysisLog(postId = it, trigger = PostAIAnalysisTrigger.ADMIN, status = AIStatus.PENDING, requestedAt = requestedAt) },
        )
    }

    /**
     * 분석이 끝난 글의 가장 최근 행에 결과를 적는다. 잡이 다시 실행돼도 행이 늘지 않는다. 기록을 남기기 전에 맡긴 글이면 적을 행이 없다.
     * 글을 잠그고 링크가 그대로인지 본 뒤에 부른다 - 새 링크로 맡긴 행에 옛 링크의 결과를 적지 않는다.
     */
    @Transactional
    fun recordResult(post: TablePost) {
        val log = postAIAnalysisLogRepository.findFirstByPostIdOrderByRequestedAtDesc(post.id!!) ?: return

        log.status = post.aiStatus
        log.reason = post.aiStatusReason
        log.contentLength = post.aiContentLength
        postAIAnalysisLogRepository.save(log)
    }

    /** 글마다의 기록을 최신부터 준다. [stalledBefore]보다 먼저 맡겼는데 끝나지 않았으면 멈춘 것이다. */
    fun findByPostIds(postIds: List<UUID>, stalledBefore: Instant): Map<UUID, List<PostAIAnalysisLogResponse>> = postAIAnalysisLogRepository
        .findAllByPostIdInOrderByRequestedAtDesc(postIds)
        .groupBy { it.postId }
        .mapValues { (_, logs) -> logs.mapIndexed { index, log -> log.toResponse(isLatest = index == 0, stalledBefore) } }

    private fun TablePostAIAnalysisLog.toResponse(isLatest: Boolean, stalledBefore: Instant) = PostAIAnalysisLogResponse(
        status = getAdminStatus(isLatest, stalledBefore),
        reason = reason,
        contentLength = contentLength,
        trigger = trigger,
        requestedAt = requestedAt,
    )

    // 글 목록의 상태(PostRepository의 ADMIN_STATUS)와 같은 규칙이다. 다만 요약이 비었으면 예전 요약이 남아 있어도 완료로 보지 않고,
    // 요약이 있으면 누가 맡겼든 COMPLETED다 - 글이 아니라 그 분석의 결과를 알린다
    private fun TablePostAIAnalysisLog.getAdminStatus(isLatest: Boolean, stalledBefore: Instant): PostAdminStatus {
        val byAdmin = trigger == PostAIAnalysisTrigger.ADMIN

        return when (status) {
            // 뒤에 새로 맡긴 것이 있으면 결과를 적을 일이 없으니 끝나지 못한 것이다
            AIStatus.PENDING -> if (isLatest && requestedAt >= stalledBefore) PostAdminStatus.PROCESSING else PostAdminStatus.STALLED
            AIStatus.FAILED -> PostAdminStatus.FAILED
            AIStatus.NONE ->
                when {
                    !byAdmin -> PostAdminStatus.NOT_ANALYZED
                    reason == AIStatusReason.CONTENT_TOO_SHORT -> PostAdminStatus.INSUFFICIENT_CONTENT
                    else -> PostAdminStatus.UNREACHABLE
                }
            AIStatus.COMPLETED ->
                when {
                    reason != AIStatusReason.SUMMARY_EMPTY -> PostAdminStatus.COMPLETED
                    byAdmin -> PostAdminStatus.INSUFFICIENT_CONTENT
                    else -> PostAdminStatus.SUMMARY_MISSING
                }
        }
    }
}
