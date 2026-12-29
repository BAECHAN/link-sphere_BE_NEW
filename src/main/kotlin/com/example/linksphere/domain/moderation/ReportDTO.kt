package com.example.linksphere.domain.moderation

import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class ReportRequest(
    val targetType: ModerationTarget,
    val targetId: UUID,
    val reason: ReportReason,
    // reason이 RIGHTS나 OTHER면 꼭 적는다
    @field:Size(max = 500)
    val detail: String? = null,
)

data class PendingReportResponse(
    val postIds: List<UUID>,
    val commentIds: List<UUID>,
)

/** 신고 화면의 탭. 처리하기 전과 뒤다. */
enum class ReportStatus { OPEN, RESOLVED }

/** 처리한 신고 카드의 배지. 저장하지 않고 처리한 결과와 그 뒤의 상태로 정한다(ReportAdminService). */
enum class ReportBadge {
    HIDDEN, // 숨김
    RESTORED, // 숨겼다가 다시 보이게 함
    GONE_AFTER_HIDDEN, // 숨긴 뒤 지워짐
    DELETED, // 완전히 지움
    NO_VIOLATION, // 문제없음
    ALREADY_GONE, // 처리할 때 이미 지워져 있었음
}

data class ReportPageResponse(
    val content: List<ReportCardResponse>,
    // 이 상태의 카드 전체 수
    val totalCount: Long,
)

/** 신고 화면의 카드 하나. 같은 대상의 신고를 묶는다. 처리한 신고는 한 번에 처리한 것끼리 묶는다. */
data class ReportCardResponse(
    val target: ModerationTargetResponse,
    // 가장 최근 신고가 저장해 둔 글자. 90일이 지났거나 완전히 지운 대상이면 null이다
    val reportedContent: ModerationContentResponse?,
    // 오래된 것부터
    val reports: List<ReportResponse>,
    // 처리하기 전이면 둘 다 null이다
    val badge: ReportBadge?,
    val resolvedAt: Instant?,
)

data class ReportResponse(
    val id: UUID,
    // 탈퇴한 회원이면 null이다
    val reporterNickname: String?,
    val reason: ReportReason,
    val detail: String?,
    val createdAt: Instant,
)

/** 신고 화면의 탭과 메뉴에 붙는 수. 목록의 totalCount와 같다. */
data class ReportCountResponse(
    val openCount: Long,
    val resolvedCount: Long,
    // 답을 기다리는 "다시 봐 달라는 요청"의 수
    val appealCount: Long,
)

data class ReportDismissRequest(
    // 화면에서 본 신고만 닫는다. 보는 동안 새로 온 신고는 남는다
    @field:Size(min = 1, max = 100)
    val reportIds: List<UUID>,
)
