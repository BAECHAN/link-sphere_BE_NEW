package com.example.linksphere.domain.post

import jakarta.validation.constraints.Size
import java.util.UUID

data class PostAIRetryRequest(
    @field:Size(min = 1, max = PostAIAdminService.MAX_RETRY)
    val postIds: List<UUID>,
)

data class PostAIRetryResponse(
    // 다시 맡긴 글
    val requestedIds: List<UUID>,
    // 다시 맡길 수 있는 상태가 아니거나 지워져 건너뛴 글
    val skippedIds: List<UUID>,
)
