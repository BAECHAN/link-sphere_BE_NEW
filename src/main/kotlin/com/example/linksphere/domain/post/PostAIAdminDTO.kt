package com.example.linksphere.domain.post

import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

/** 관리자 화면이 보는 AI 분석 상태. AIStatus의 PENDING을 맡긴 지 얼마나 됐는지로 둘로 나눈다. COMPLETED는 목록에 나오지 않는다. */
enum class PostAIAdminStatus {
    FAILED, // 분석하다 실패했다
    NONE, // 읽을 본문이 없어 분석하지 않았다
    STALLED, // 맡긴 지 1시간이 넘도록 끝나지 않았다
    PROCESSING, // 맡긴 지 1시간이 안 됐다. 다시 맡길 수 없다
}

data class PostAIStatusResponse(
    val id: UUID,
    // 다른 회원의 비공개 글이면 제목과 링크가 null이다
    val title: String?,
    val url: String?,
    val isPrivate: Boolean,
    val status: PostAIAdminStatus,
    val createdAt: Instant,
    // 마지막으로 맡긴 시각. 기록이 없으면 null이다
    val requestedAt: Instant?,
)

data class PostAIStatusPageResponse(
    val content: List<PostAIStatusResponse>,
    // 다음 쪽을 읽을 cursor. null이면 마지막 쪽이다.
    val nextCursor: String? = null,
    // 고른 상태와 상관없이 상태마다 센 전체 수
    val counts: PostAIStatusCounts,
)

data class PostAIStatusCounts(val failed: Long, val none: Long, val stalled: Long, val processing: Long)

data class PostAIRetryRequest(
    @field:Size(min = 1, max = PostAIAdminService.MAX_RETRY)
    val postIds: List<UUID>,
)

data class PostAIRetryResponse(
    // 다시 맡긴 글
    val requestedIds: List<UUID>,
    // 이미 처리 중이거나, 분석이 끝났거나, 지워져 건너뛴 글
    val skippedIds: List<UUID>,
)
