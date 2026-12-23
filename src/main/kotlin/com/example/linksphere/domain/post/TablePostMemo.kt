package com.example.linksphere.domain.post

import jakarta.persistence.*
import java.io.Serializable
import java.util.UUID

data class PostMemoId(
    val userId: UUID = UUID(0, 0),
    val postId: UUID = UUID(0, 0),
) : Serializable

/**
 * 나만 보는 메모. TablePost에 두지 않는다 - 글 엔티티는 AI 분석·임베딩과 남의 응답에도 쓰여 메모가 새기 쉽다.
 * 읽을 때는 항상 보는 사람의 id로 거른다(PostMemoRepository, PostSearchQuery.findMemoMatches).
 */
@Entity
@Table(name = "post_memos")
@IdClass(PostMemoId::class)
class TablePostMemo(
    @Id @Column(name = "user_id", nullable = false) val userId: UUID,
    @Id @Column(name = "post_id", nullable = false) val postId: UUID,
    @Column(name = "content", nullable = false, length = PostMemoLimits.MAX_LENGTH) val content: String,
)
