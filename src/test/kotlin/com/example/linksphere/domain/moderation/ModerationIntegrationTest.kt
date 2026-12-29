package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostDeleteFlow
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.support.PostgresIntegrationTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

/** 신고와 숨기기에 드는 빈을 함께 띄운다. 이 표시만 붙인 테스트끼리는 컨테이너 하나를 함께 쓴다(SupabaseStorageClient는 저마다 가짜로 둔다). */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@PostgresIntegrationTest
@Import(
    ReportService::class,
    ReportAdminService::class,
    AppealService::class,
    ContentHideService::class,
    ModerationTargetLock::class,
    ModerationTargetAssembler::class,
    PostModerationService::class,
    PostLookupService::class,
    PostDeleteFlow::class,
    CommentModerationService::class,
    CommentImageService::class,
    CommentDeleteFlow::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    MemberService::class,
    AdminActionService::class,
    AdvisoryLock::class,
    UploadedImageUrls::class,
)
annotation class ModerationIntegrationTest

internal fun JdbcTemplate.insertMember(id: UUID, nickname: String = id.toString(), role: String = "USER") {
    update("INSERT INTO members (id, email, nickname, role) VALUES (?, ?, ?, ?)", id, "$id@example.com", nickname, role)
}

internal fun JdbcTemplate.insertPost(
    author: UUID,
    title: String = "글",
    isPrivate: Boolean = false,
    url: String = "https://example.com",
    description: String? = null,
    videoTitle: String? = null,
): UUID {
    val id = UUID.randomUUID()
    update("INSERT INTO posts (id, user_id, url, title, is_private, description, video_title) VALUES (?, ?, ?, ?, ?, ?, ?)", id, author, url, title, isPrivate, description, videoTitle)

    return id
}

internal fun JdbcTemplate.insertComment(post: UUID, author: UUID, content: String = "댓글", parent: UUID? = null, isDeleted: Boolean = false): UUID {
    val id = UUID.randomUUID()
    update("INSERT INTO comments (id, post_id, user_id, parent_id, content, is_deleted) VALUES (?, ?, ?, ?, ?, ?)", id, post, author, parent, content, isDeleted)

    return id
}

/** 신고한 글이나 댓글을 쓴 때. 신고한 때와 달라서, 둘을 바꿔 보이면 드러난다. */
internal val WRITTEN_AT: Instant = Instant.parse("2026-12-01T00:00:00Z")

/** 신고할 때의 글자는 글이면 제목, 댓글이면 본문에 [snapshot]을 넣는다. */
internal fun JdbcTemplate.insertReport(
    type: ModerationTarget,
    target: UUID,
    reporter: UUID,
    author: UUID,
    reason: ReportReason = ReportReason.SPAM,
    detail: String? = null,
    createdAt: Instant = Instant.now(),
    resolution: ReportResolution? = null,
    snapshot: String? = "신고할 때의 글자",
): UUID {
    val id = UUID.randomUUID()
    update(
        "INSERT INTO content_reports (id, reporter_id, target_type, target_id, author_id, reason, detail, snapshot_title, snapshot_content, target_created_at, created_at, resolved_at, resolution) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        id,
        reporter,
        type.name,
        target,
        author,
        reason.name,
        detail,
        snapshot.takeIf { type == ModerationTarget.POST },
        snapshot.takeIf { type == ModerationTarget.COMMENT },
        Timestamp.from(WRITTEN_AT),
        Timestamp.from(createdAt),
        resolution?.let { Timestamp.from(createdAt) },
        resolution?.name,
    )

    return id
}
