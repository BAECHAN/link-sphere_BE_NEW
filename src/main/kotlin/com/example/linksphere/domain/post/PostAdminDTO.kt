package com.example.linksphere.domain.post

import java.time.Instant
import java.util.UUID

/**
 * 글 관리 화면이 보는 AI 분석 상태. 저장하지 않고 PostRepository의 ADMIN_STATUS 식이 저장된 값으로 정한다. 기록마다의 상태는
 * PostAIAnalysisLogService가 같은 규칙으로 정한다 - 값을 더하면 둘 다 고친다.
 *
 * @property retryable 다시 맡길 수 있는지
 */
enum class PostAdminStatus(val retryable: Boolean) {
    FAILED(retryable = true), // AI가 오류로 끝났다
    SUMMARY_MISSING(retryable = true), // AI가 돌았지만 요약이 비었다. 아직 다시 맡기지 않았다
    NOT_ANALYZED(retryable = true), // 글을 올릴 때 본문을 읽지 못했다. 아직 다시 맡기지 않았다
    UNREACHABLE(retryable = true), // 다시 맡겼지만 링크를 열지 못했다
    STALLED(retryable = true), // 맡긴 지 1시간이 넘도록 끝나지 않았다
    PROCESSING(retryable = false), // 맡긴 지 1시간이 안 됐다
    INSUFFICIENT_CONTENT(retryable = false), // 다시 맡겼지만 요약할 내용이 모자랐다. 또 맡겨도 같다
    COMPLETED(retryable = false), // 다시 맡겨 요약이 만들어졌다
    SUMMARIZED_ON_UPLOAD(retryable = false), // 글을 올릴 때 요약이 만들어졌다. 검색하거나 이 상태를 지정했을 때만 나온다
}

/** 글 관리 화면의 정렬. 순서는 PostRepository의 ADMIN_ORDER가 정한다. */
enum class PostAdminSort {
    LATEST, // 올린 날 최신순
    OLDEST, // 올린 날 오래된순
    ANALYSIS_LATEST, // 마지막 분석 최신순. 분석한 시각이 없는 글은 맨 뒤다
    ANALYSIS_OLDEST, // 마지막 분석 오래된순. 분석한 시각이 없는 글은 맨 뒤다
}

data class PostAdminResponse(
    val id: UUID,
    // 다른 회원의 비공개 글이면 제목, 링크, 닉네임이 null이다. 탈퇴한 회원의 글도 닉네임이 null이다
    val title: String?,
    val url: String?,
    val nickname: String?,
    val isPrivate: Boolean,
    // 숨긴 이유. 숨기지 않은 글은 null이다. 다른 회원의 비공개 글에도 싣는다 - 숨긴 뒤 비공개로 바뀐 글도 되돌릴 수 있어야 한다
    val hiddenReason: HideReason?,
    val status: PostAdminStatus,
    // 그 상태가 된 이유. 이유를 남기기 전에 끝난 글과 이유가 없는 상태는 null이다
    val reason: AIStatusReason?,
    // reason이 CONTENT_TOO_SHORT일 때 읽은 글자 수
    val contentLength: Int?,
    val hasSummary: Boolean,
    val createdAt: Instant,
    // 마지막으로 분석을 맡긴 시각. 기록이 없으면 null이다
    val requestedAt: Instant?,
    // 분석할 때마다의 기록. 최신부터다. 기록을 남기기 전에 맡긴 분석은 없다
    val analysisLogs: List<PostAIAnalysisLogResponse>,
)

data class PostAIAnalysisLogResponse(
    // 글이 아니라 그 분석이 어떻게 끝났는지
    val status: PostAdminStatus,
    val reason: AIStatusReason?,
    // reason이 CONTENT_TOO_SHORT일 때 읽은 글자 수
    val contentLength: Int?,
    val trigger: PostAIAnalysisTrigger,
    val requestedAt: Instant,
)

data class PostAdminPageResponse(
    val content: List<PostAdminResponse>,
    // 조건에 맞는 전체 수
    val totalCount: Long,
    // 조건과 상관없이 상태마다 센 전체 수
    val counts: PostAdminStatusCounts,
    // 이 목록을 처음 연 시각. 다른 쪽을 읽을 때 그대로 돌려보낸다
    val openedAt: Instant,
)

data class PostAdminStatusCounts(
    val failed: Long,
    val summaryMissing: Long,
    val notAnalyzed: Long,
    val unreachable: Long,
    val stalled: Long,
    val processing: Long,
    val insufficientContent: Long,
    val completed: Long,
)
