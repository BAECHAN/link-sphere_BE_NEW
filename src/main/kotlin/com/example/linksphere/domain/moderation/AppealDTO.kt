package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.post.HideReason
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class AppealRequest(
    val targetType: ModerationTarget,
    val targetId: UUID,
    // 잘못 숨겼다고 생각하는 이유. 비울 수 없다
    @field:Size(max = 500)
    val message: String,
)

/** 숨겨져 있는 내 글이나 댓글 하나의 이의 상태. */
data class AppealStatusResponse(
    val targetType: ModerationTarget,
    val targetId: UUID,
    val reason: HideReason,
    // 다시 봐 달라고 한 때. 아직 보내지 않았으면 null이다
    val appealedAt: Instant?,
    // 그대로 두기로 한 까닭. 아직 답하지 않았으면 null이다
    val answer: String?,
)

data class AppealPageResponse(
    val content: List<AppealCardResponse>,
    // 답을 기다리는 요청 전체 수
    val totalCount: Long,
)

/** "다시 봐 달라는 요청" 탭의 카드 하나. */
data class AppealCardResponse(
    // 답할 때 보낼 id
    val hideId: UUID,
    val target: ModerationTargetResponse,
    // 숨긴 이유와 관리자만 보는 메모, 숨긴 때. 대상이 지워져 target의 hide가 null이어도 있다
    val reason: HideReason,
    val note: String?,
    val hiddenAt: Instant,
    val message: String,
    val appealedAt: Instant,
)

data class AppealRejectRequest(
    // 쓴 사람에게 보인다. 대상이 남아 있으면 꼭 적는다
    @field:Size(max = 500)
    val answer: String? = null,
)
