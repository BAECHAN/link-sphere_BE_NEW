package com.example.linksphere.domain.post

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** 무엇 때문에 분석했는지. DB의 post_ai_analysis_logs_trigger_type_check와 값이 같아야 한다. */
enum class PostAIAnalysisTrigger {
    UPLOAD, // 글을 올렸다
    EDIT, // 글쓴이가 링크를 바꾸거나 제목을 비워 링크를 다시 읽었다
    ADMIN, // 관리자가 다시 맡겼다
}

/** 글을 분석할 때마다 한 행. status·reason·contentLength의 뜻은 TablePost의 aiStatus·aiStatusReason·aiContentLength와 같다. */
@Entity
@Table(name = "post_ai_analysis_logs")
class TablePostAIAnalysisLog(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "post_id", nullable = false) val postId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 20)
    val trigger: PostAIAnalysisTrigger,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    var status: AIStatus,
    @Enumerated(EnumType.STRING)
    @Column(name = "reason", length = 30)
    var reason: AIStatusReason? = null,
    @Column(name = "content_length") var contentLength: Int? = null,
    @Column(name = "requested_at", nullable = false) val requestedAt: Instant,
)
