package com.example.linksphere.domain.notification

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface UnseenPostCount {
    // 글을 싣지 않은 알림의 묶음이면 null이다
    val postId: UUID?
    val count: Long
}

interface UnreadCommentNotification {
    val id: UUID
    val postId: UUID
    val commentId: UUID
}

private const val COMMENT_TYPES = "n.type IN (NotificationType.COMMENT, NotificationType.REPLY)"

interface NotificationRepository : JpaRepository<TableNotification, UUID> {

    @Query("SELECT n FROM TableNotification n WHERE n.recipientId = :recipientId ORDER BY n.createdAt DESC, n.id DESC")
    fun findLatest(@Param("recipientId") recipientId: UUID, limit: Limit): List<TableNotification>

    // 다음 쪽. 앞의 상한이 있어야 인덱스로 시작 지점을 찾는다(CommentRepository.findMyCommentsAfter와 같다)
    @Query(
        "SELECT n FROM TableNotification n WHERE n.recipientId = :recipientId " +
            "AND n.createdAt <= :createdAt AND (n.createdAt < :createdAt OR (n.createdAt = :createdAt AND n.id < :id)) " +
            "ORDER BY n.createdAt DESC, n.id DESC",
    )
    fun findLatestAfter(
        @Param("recipientId") recipientId: UUID,
        @Param("createdAt") createdAt: Instant,
        @Param("id") id: UUID,
        limit: Limit,
    ): List<TableNotification>

    // 화면이 보여 준 댓글을 읽음으로 바꾸는 데만 쓰여 댓글·답글 알림만 준다
    @Query(
        "SELECT n.id AS id, n.postId AS postId, n.commentId AS commentId FROM TableNotification n " +
            "WHERE n.recipientId = :recipientId AND n.readAt IS NULL AND $COMMENT_TYPES ORDER BY n.createdAt DESC, n.id DESC",
    )
    fun findUnreadComments(@Param("recipientId") recipientId: UUID, limit: Limit): List<UnreadCommentNotification>

    // 글마다 나눠 센다 - 볼 수 없게 된 글의 알림을 빼려면 어느 글의 것인지 알아야 한다(NotificationService.getSummary)
    @Query(
        "SELECT n.postId as postId, COUNT(n) as count FROM TableNotification n " +
            "WHERE n.recipientId = :recipientId AND n.seenAt IS NULL GROUP BY n.postId",
    )
    fun countUnseenByPost(@Param("recipientId") recipientId: UUID): List<UnseenPostCount>

    // throughId가 받는 사람의 알림이 아니거나 그 사이 지워졌으면 안쪽 조회가 비어 아무것도 바꾸지 않는다
    @Modifying
    @Query(
        "UPDATE TableNotification n SET n.seenAt = :now WHERE n.recipientId = :recipientId AND n.seenAt IS NULL " +
            "AND n.createdAt <= (SELECT t.createdAt FROM TableNotification t WHERE t.id = :throughId AND t.recipientId = :recipientId)",
    )
    fun markSeenThrough(
        @Param("recipientId") recipientId: UUID,
        @Param("throughId") throughId: UUID,
        @Param("now") now: Instant,
    ): Int

    // 읽은 알림은 확인한 것이기도 하다 - 알림함을 열지 않고 댓글을 봐도 숫자에서 빠진다
    @Modifying
    @Query(
        "UPDATE TableNotification n SET n.readAt = :now, n.seenAt = COALESCE(n.seenAt, :now) " +
            "WHERE n.recipientId = :recipientId AND n.id IN :ids AND n.readAt IS NULL",
    )
    fun markRead(
        @Param("recipientId") recipientId: UUID,
        @Param("ids") ids: Collection<UUID>,
        @Param("now") now: Instant,
    ): Int

    @Modifying
    @Query("DELETE FROM TableNotification n WHERE n.commentId = :commentId")
    fun deleteByCommentId(@Param("commentId") commentId: UUID): Int

    // 댓글이 달렸다는 알림만 지운다. 그 댓글을 숨기거나 되돌렸다고 알린 것은 남긴다
    @Modifying
    @Query("DELETE FROM TableNotification n WHERE n.commentId = :commentId AND $COMMENT_TYPES")
    fun deleteCommentTypesByCommentId(@Param("commentId") commentId: UUID): Int

    @Modifying
    @Query("DELETE FROM TableNotification n WHERE n.recipientId = :recipientId")
    fun deleteByRecipientId(@Param("recipientId") recipientId: UUID): Int

    @Modifying
    @Query("DELETE FROM TableNotification n WHERE n.createdAt < :cutoff")
    fun deleteByCreatedAtBefore(@Param("cutoff") cutoff: Instant): Int
}
