package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.post.HideReason
import jakarta.validation.constraints.Size

data class ContentHideRequest(
    // 쓴 사람에게도 보인다
    val reason: HideReason,
    // 관리자만 본다
    @field:Size(max = 500)
    val note: String? = null,
)
