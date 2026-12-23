package com.example.linksphere.domain.post

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

/** 글 하나에 적은 메모. 엔티티로 읽으면 upsert(네이티브) 뒤에 옛 값이 남을 수 있어 값만 읽는다. */
data class PostMemo(val postId: UUID, val content: String)

interface PostMemoRepository : JpaRepository<TablePostMemo, PostMemoId> {

    /** 보는 사람이 이 글들에 적은 메모. 남의 메모는 돌려주지 않는다. */
    @Query("SELECT new com.example.linksphere.domain.post.PostMemo(m.postId, m.content) FROM TablePostMemo m WHERE m.userId = :userId AND m.postId IN :postIds")
    fun findMemos(@Param("userId") userId: UUID, @Param("postIds") postIds: Collection<UUID>): List<PostMemo>

    @Modifying
    @Query(
        value = "INSERT INTO post_memos (user_id, post_id, content) VALUES (:userId, :postId, :content) " +
            "ON CONFLICT (user_id, post_id) DO UPDATE SET content = EXCLUDED.content",
        nativeQuery = true,
    )
    fun upsertMemo(@Param("userId") userId: UUID, @Param("postId") postId: UUID, @Param("content") content: String)

    @Modifying
    @Query("DELETE FROM TablePostMemo m WHERE m.userId = :userId AND m.postId = :postId")
    fun deleteByUserIdAndPostId(@Param("userId") userId: UUID, @Param("postId") postId: UUID): Int

    // 회원 영구 삭제 때(MemberPurgedEvent를 듣는 리스너) 그 회원의 메모를 전부 지운다. 글은 남으므로 cascade로는 지워지지 않는다.
    @Modifying
    @Query("DELETE FROM TablePostMemo m WHERE m.userId = :userId")
    fun deleteByUserId(@Param("userId") userId: UUID): Int
}
