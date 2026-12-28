package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.HideReason
import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "comments")
class TableComment(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "post_id", nullable = false) val postId: UUID,
    @Column(name = "user_id", nullable = false) val userId: UUID,
    @Column(name = "parent_id") val parentId: UUID? = null,
    @Column(name = "content", columnDefinition = "text", nullable = false) var content: String,
    @Column(name = "is_deleted", nullable = false) var isDeleted: Boolean = false,
    @Column(name = "link_url", columnDefinition = "text") var linkUrl: String? = null,
    @Column(name = "link_title", columnDefinition = "text") var linkTitle: String? = null,
    @Column(name = "link_description", columnDefinition = "text") var linkDescription: String? = null,
    @Column(name = "link_og_image", columnDefinition = "text") var linkOGImage: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    // 수정·톰스톤 삭제 때 CommentService가 갱신한다 - val이던 동안은 생성 시각에 고정돼 있었다
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
    // 브라우저가 만든 Idempotency-Key. 이 컬럼 이전의 댓글은 null이다.
    @Column(name = "idempotency_key", updatable = false) val idempotencyKey: UUID? = null,
    // 운영자가 숨긴 이유(null이면 숨기지 않은 댓글)와, 쓴 사람에게도 보이지 않게 하는지. 지워져 자리만 남은 댓글은 둘 다 비운다.
    // 쓰기는 CommentRepository의 네이티브 UPDATE로만 한다 - insertable/updatable=false로 막아, 댓글을 읽어 둔 채 save하는 경로가
    // 그 사이 숨긴 댓글을 옛 값(null)으로 풀지 않는다.
    @Enumerated(EnumType.STRING)
    @Column(name = "hidden_reason", length = 20, insertable = false, updatable = false)
    val hiddenReason: HideReason? = null,
    @Column(name = "hidden_from_author", nullable = false, insertable = false, updatable = false)
    val hiddenFromAuthor: Boolean = false,
)
