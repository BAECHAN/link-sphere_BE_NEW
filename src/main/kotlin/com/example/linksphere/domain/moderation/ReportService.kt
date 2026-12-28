package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.RateLimitExceededException
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

// 회원 한 명이 하루에 신고할 수 있는 수(사용자 결정). 한국 시각 자정에 다시 센다 - RateLimitService의 24시간 창은 오전 9시에 바뀌어
// "오늘은 더 신고할 수 없어요"라는 안내와 맞지 않는다
private const val DAILY_LIMIT = 20
private val KOREA = ZoneId.of("Asia/Seoul")

private const val MAX_PENDING = 100

// 사용자 결정(docs/plans/2026-12-26-report-and-hide.md). 처리하지 않은 신고도 같다. 잡이 4일마다 돌아 실제로는 며칠 더 남는다
private val RETENTION = Duration.ofDays(365)
private val SNAPSHOT_RETENTION = Duration.ofDays(90)

/** 회원이 글과 댓글을 신고한다(docs/CONTENT-MODERATION.md). 데모 계정은 ReportController의 @PreAuthorize가 막는다. */
@Service
@Transactional(readOnly = true)
class ReportService(
    private val contentReportRepository: ContentReportRepository,
    private val moderationTargetLock: ModerationTargetLock,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val memberService: MemberService,
) {

    // 신고할 때의 모습. 글이면 content는 링크에서 읽은 설명이다
    private class TargetSnapshot(val authorId: UUID, val createdAt: Instant, val title: String?, val url: String?, val content: String?)

    /** 처리하지 않은 내 신고가 이미 있으면 아무것도 바꾸지 않는다 - 응답을 받지 못해 다시 보내도 한 건이고 하루 한도도 쓰지 않는다. */
    @Transactional
    fun report(reporterId: UUID, request: ReportRequest, now: Instant = Instant.now()) {
        memberService.requireEmailVerified(reporterId, "report content")

        val detail = request.detail?.trim()?.takeIf { it.isNotEmpty() }

        if (request.reason.detailRequired && detail == null) {
            throw InvalidInputException("Detail is required for ${request.reason}")
        }

        moderationTargetLock.lockForTransaction(request.targetType, request.targetId)

        val snapshot = getVisibleSnapshot(request.targetType, request.targetId, reporterId)

        if (snapshot.authorId == reporterId) {
            throw InvalidInputException("You cannot report your own content")
        }

        if (contentReportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndResolvedAtIsNull(reporterId, request.targetType, request.targetId)) {
            return
        }

        requireWithinDailyLimit(reporterId, now)

        contentReportRepository.save(
            TableContentReport(
                reporterId = reporterId,
                targetType = request.targetType,
                targetId = request.targetId,
                authorId = snapshot.authorId,
                reason = request.reason,
                detail = detail,
                snapshotTitle = snapshot.title,
                snapshotUrl = snapshot.url,
                snapshotContent = snapshot.content,
                targetCreatedAt = snapshot.createdAt,
                createdAt = now,
            ),
        )
    }

    /** 처리하지 않은 내 신고의 대상(최근 100개). 화면이 "신고하기"를 "신고함"으로 바꿀 때 쓴다. */
    fun getPendingReports(reporterId: UUID): PendingReportResponse {
        val targets = contentReportRepository.findPendingTargets(reporterId, Limit.of(MAX_PENDING)).groupBy({ it.targetType }, { it.targetId })

        return PendingReportResponse(
            postIds = targets[ModerationTarget.POST].orEmpty(),
            commentIds = targets[ModerationTarget.COMMENT].orEmpty(),
        )
    }

    /** 1년이 지난 신고를 지우고, 90일이 지난 신고에서 신고할 때의 글자를 비운다. */
    @Transactional
    fun purgeExpired(now: Instant = Instant.now()) {
        contentReportRepository.deleteByCreatedAtBefore(now.minus(RETENTION))
        contentReportRepository.clearSnapshotsByCreatedAtBefore(now.minus(SNAPSHOT_RETENTION))
    }

    private fun getVisibleSnapshot(targetType: ModerationTarget, targetId: UUID, viewerId: UUID): TargetSnapshot = when (targetType) {
        ModerationTarget.POST ->
            postModerationService.getVisibleSnapshot(targetId, viewerId).let { TargetSnapshot(it.authorId, it.createdAt, it.title, it.url, it.description) }

        ModerationTarget.COMMENT ->
            commentModerationService.getVisibleSnapshot(targetId, viewerId).let { TargetSnapshot(it.authorId, it.createdAt, title = null, url = null, content = it.content) }
    }

    // 여러 글을 한꺼번에 신고하면 한도를 조금 넘을 수 있다 - 서로 다른 글은 한 줄로 서지 않는다. 넘어도 해가 없어 막지 않는다
    private fun requireWithinDailyLimit(reporterId: UUID, now: Instant) {
        val today = now.atZone(KOREA).truncatedTo(ChronoUnit.DAYS)

        if (contentReportRepository.countByReporterIdAndCreatedAtGreaterThanEqual(reporterId, today.toInstant()) >= DAILY_LIMIT) {
            val untilTomorrow = Duration.between(now, today.plusDays(1).toInstant())
            throw RateLimitExceededException("Daily report limit exceeded", untilTomorrow.seconds.coerceAtLeast(1))
        }
    }
}
