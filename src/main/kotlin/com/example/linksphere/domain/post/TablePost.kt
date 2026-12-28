package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.UrlMetadata
import jakarta.persistence.*
import org.hibernate.annotations.DynamicUpdate
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

enum class AIStatus {
    NONE,
    PENDING,
    COMPLETED,
    FAILED,
}

// 글 수정·공개 설정·AI 분석·조회수가 같은 행을 겹쳐 고친다. 기본 UPDATE는 갱신 가능한 컬럼을 모두 써서 고치지 않은 값까지
// 옛값으로 덮으므로 바뀐 컬럼만 쓴다(PostAIJobConcurrencyIntegrationTest에서 재현)
@Entity
@Table(name = "posts")
@DynamicUpdate
class TablePost(
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", nullable = false)
    val id: UUID? = null,
    @Column(name = "user_id", nullable = false) val userId: UUID,
    @Column(name = "url", nullable = false, columnDefinition = "text") var url: String,
    @Column(name = "title", nullable = false, columnDefinition = "text") var title: String,
    @Column(name = "description", columnDefinition = "text") var description: String? = null,
    @Column(name = "tags") @JdbcTypeCode(SqlTypes.ARRAY) var tags: List<String>? = null,
    // 카테고리는 id로만 든다 - 이름·slug는 category 도메인에 묻는다(CategoryService). 테이블은 연결 테이블 그대로다.
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "post_categories", joinColumns = [JoinColumn(name = "post_id")])
    @Column(name = "category_id", nullable = false)
    val categoryIds: MutableSet<Long> = mutableSetOf(),
    @Column(name = "og_image", columnDefinition = "text") var ogImage: String? = null,
    @Column(name = "ai_summary", columnDefinition = "text") var aiSummary: String? = null,
    @Column(name = "view_count") val viewCount: Int? = 0,
    @Column(name = "created_at") val createdAt: Instant? = Instant.now(),
    @Enumerated(EnumType.STRING)
    @Column(name = "ai_status")
    var aiStatus: AIStatus = AIStatus.NONE,
    @Column(name = "is_private", nullable = false) var isPrivate: Boolean = false,
    // 검색 의미 매칭용 임베딩(pgvector). 쓰기는 항상 PostRepository.updateEmbedding()의
    // 네이티브 UPDATE로만 한다 - insertable/updatable=false로 막아, 다른 경로의 save()가
    // AI 잡이 막 써넣은 새 임베딩을 옛 값(또는 null)으로 덮어쓰지 못하게 한다.
    @Column(name = "embedding", insertable = false, updatable = false)
    @JdbcTypeCode(SqlTypes.VECTOR)
    val embedding: FloatArray? = null,
    // 브라우저가 만든 Idempotency-Key. 봇과 이 컬럼 이전의 글은 null이다.
    @Column(name = "idempotency_key", updatable = false) val idempotencyKey: UUID? = null,
    // 피드 카드용 사본(960px)의 절대 주소. null이면 사본이 없어 FE가 ogImage를 그린다. 쓰기는 PostRepository의 네이티브
    // UPDATE로만 한다(사본 잡의 조건부 채우기, og_image가 바뀔 때 비우기) - embedding과 같은 이유로 insertable/updatable=false다:
    // 글을 읽어 둔 채 save하는 경로가 그 사이 사본 잡이 채운 값을 옛 값(null)으로 덮지 않는다. 메모리 값은 응답용이다.
    @Column(name = "og_image_thumbnail", columnDefinition = "text", insertable = false, updatable = false)
    var ogImageThumbnail: String? = null,
    // AI 분석을 마지막으로 맡긴 시각. PENDING으로 바꿀 때 함께 채운다. null이면 이 열이 생기기 전에 맡긴 글이라 createdAt으로 본다
    @Column(name = "ai_requested_at") var aiRequestedAt: Instant? = null,
    // 지금 링크를 관리자가 다시 맡긴 적이 있는지(PostRepository.claimForReanalysis). 회원이 새로 분석하게 하면 false로 돌린다
    @Column(name = "ai_retried", nullable = false) var aiRetried: Boolean = false,
    // aiStatus가 그렇게 된 이유와, 이유가 CONTENT_TOO_SHORT일 때 읽은 글자 수. 관리자 화면에만 보인다
    @Enumerated(EnumType.STRING)
    @Column(name = "ai_status_reason", length = 30)
    var aiStatusReason: AIStatusReason? = null,
    @Column(name = "ai_content_length") var aiContentLength: Int? = null,
    // 유튜브에서 마지막으로 받은 영상 제목과 그 시각(docs/YOUTUBE-DATA.md). title이 videoTitle과 같으면 유튜브 제목이라 새 제목으로
    // 바꾸고, 다르면 회원이 직접 쓴 제목이라 두고 본다. 유튜브 영상이 아니면 둘 다 null이다
    @Column(name = "video_title", columnDefinition = "text") var videoTitle: String? = null,
    @Column(name = "video_checked_at") var videoCheckedAt: Instant? = null,
    // 운영자가 숨긴 이유(null이면 숨기지 않은 글)와, 글쓴이에게도 보이지 않게 하는지. 누가 볼 수 있는지는 PostVisibility가 정한다.
    // 쓰기는 PostRepository의 네이티브 UPDATE로만 한다 - embedding과 같은 이유로 insertable/updatable=false다: 글을 읽어 둔
    // 채 save하는 경로가 그 사이 숨긴 글을 옛 값(null)으로 풀지 않는다.
    @Enumerated(EnumType.STRING)
    @Column(name = "hidden_reason", length = 20, insertable = false, updatable = false)
    val hiddenReason: HideReason? = null,
    @Column(name = "hidden_from_author", nullable = false, insertable = false, updatable = false)
    val hiddenFromAuthor: Boolean = false,
) {
    /** 본문을 읽지 못해 분석할 수 없음을 이유와 함께 남긴다. */
    fun markWithoutContent(metadata: UrlMetadata) {
        aiStatus = AIStatus.NONE
        aiStatusReason = metadata.contentFailure?.let(AIStatusReason::from)
        aiContentLength = metadata.contentLength
    }
}
