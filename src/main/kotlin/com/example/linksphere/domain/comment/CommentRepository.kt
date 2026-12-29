package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.HideReason
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface PostCommentCount {
    val postId: UUID
    val count: Long
}

// 글 하나의 댓글이 한도(CommentLimits)를 얼마나 썼는지
interface PostCommentUsage {
    val count: Long
    val contentBytes: Long
}

// 신고된 댓글의 지금 상태(CommentModerationService.findStates)
interface CommentStateRow {
    val id: UUID
    val postId: UUID
    val content: String

    // isDeleted로 두지 않는 이유는 PostAdminRow.privatePost와 같다
    val deleted: Boolean
    val hiddenReason: HideReason?
    val hiddenFromAuthor: Boolean
    val createdAt: Instant
}

// 댓글과 저장해 둔 링크 카드(findYoutubeLinkCards)
interface CommentLinkCard {
    val id: UUID
    val linkUrl: String
    val linkDescription: String?
    val linkOGImage: String?
}

interface CommentRepository : JpaRepository<TableComment, UUID> {

    // 댓글을 잠그고 최신 값을 읽는다(PostRepository.findByIdForUpdate 선례). 수정·삭제와 답글 등록(부모)이 쓴다 - 겹친 요청은 앞의
    // 트랜잭션이 끝난 뒤 그 결과를 읽으므로, 지운 댓글을 되살리거나 지우는 댓글에 답글을 붙이지 않는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM TableComment c WHERE c.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): TableComment?

    // 잠그기 전에 어느 글의 댓글인지만 본다. 엔티티로 읽으면 영속성 컨텍스트에 남아 잠근 뒤에도 그 옛값을 쓰게 된다.
    @Query("SELECT c.postId FROM TableComment c WHERE c.id = :id")
    fun findPostIdById(@Param("id") id: UUID): UUID?

    // 작성자는 여기서 함께 읽지 않는다 - CommentService가 작성자 id를 모아 member에 한 번에 묻는다.
    fun findAllByPostIdOrderByCreatedAtAsc(postId: UUID): List<TableComment>

    fun countByPostId(postId: UUID): Long

    // "내 댓글" 목록 첫 쪽. 톰스톤(isDeleted)은 내용이 이미 지워져 보여줄 게 없어 제외하고, 쓴 사람에게도 숨긴 댓글도 뺀다. 원글은 여기서 함께 읽지
    // 않는다 - 제목과 공개 여부는 MyCommentFinder가 post에 묻고(PostLookupService.findVisibleTitles), 볼 수 없게 된 글의
    // 댓글은 거기서 빠진다. 예전에는 글을 join fetch해 이 쿼리가 공개 조건까지 걸었다.
    @Query(
        "SELECT c FROM TableComment c " +
            "WHERE c.userId = :userId AND c.isDeleted = false AND c.hiddenFromAuthor = false " +
            "ORDER BY c.createdAt DESC, c.id DESC",
    )
    fun findMyCommentsFirst(@Param("userId") userId: UUID, limit: Limit): List<TableComment>

    // "내 댓글" 목록 다음 쪽. 조건은 위와 같다. 앞의 상한이 있어야 인덱스로 시작 지점을 찾는다(SeekPredicate 주석 참고).
    @Query(
        "SELECT c FROM TableComment c " +
            "WHERE c.userId = :userId AND c.isDeleted = false AND c.hiddenFromAuthor = false " +
            "AND c.createdAt <= :createdAt AND (c.createdAt < :createdAt OR (c.createdAt = :createdAt AND c.id < :id)) " +
            "ORDER BY c.createdAt DESC, c.id DESC",
    )
    fun findMyCommentsAfter(
        @Param("userId") userId: UUID,
        @Param("createdAt") createdAt: Instant,
        @Param("id") id: UUID,
        limit: Limit,
    ): List<TableComment>

    @Query("SELECT c.postId as postId, COUNT(c) as count FROM TableComment c WHERE c.postId IN :postIds GROUP BY c.postId")
    fun countByPostIdIn(@Param("postIds") postIds: List<UUID>): List<PostCommentCount>

    // 지운 댓글과 숨긴 댓글은 뺀다 - 지우거나 숨기면 자리가 다시 난다(CommentLimits)
    @Query(
        "SELECT COUNT(c) as count, COALESCE(SUM(OCTET_LENGTH(c.content)), 0) as contentBytes FROM TableComment c " +
            "WHERE c.postId = :postId AND c.isDeleted = false AND c.hiddenReason IS NULL",
    )
    fun findUsageByPostId(@Param("postId") postId: UUID): PostCommentUsage

    fun existsByParentId(parentId: UUID): Boolean

    fun findByUserIdAndIdempotencyKey(userId: UUID, idempotencyKey: UUID): TableComment?

    // 같은 회원이 같은 대상에 같은 본문을 방금 썼는가(시간 창) - 톰스톤은 본문이 지워져 비교 대상이 아니다.
    @Query(
        "SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM TableComment c " +
            "WHERE c.userId = :userId AND c.postId = :postId AND c.parentId IS NULL " +
            "AND c.content = :content AND c.isDeleted = false AND c.createdAt > :after",
    )
    fun existsRecentComment(
        @Param("userId") userId: UUID,
        @Param("postId") postId: UUID,
        @Param("content") content: String,
        @Param("after") after: Instant,
    ): Boolean

    @Query(
        "SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM TableComment c " +
            "WHERE c.userId = :userId AND c.parentId = :parentId " +
            "AND c.content = :content AND c.isDeleted = false AND c.createdAt > :after",
    )
    fun existsRecentReply(
        @Param("userId") userId: UUID,
        @Param("parentId") parentId: UUID,
        @Param("content") content: String,
        @Param("after") after: Instant,
    ): Boolean

    // 게시글 삭제 시 이미지 정리용 — 스칼라 프로젝션이라 TableComment가 영속성 컨텍스트에 올라가지 않는다.
    // 댓글이 글을 연관관계로 들던 때에는 엔티티로 로드하면 뒤따르는 글 삭제의 flush에서 TransientObjectException이
    // 났다(실제 배포 후 재현됨). 지금은 그 연관관계가 없지만 본문만 필요해 프로젝션을 그대로 쓴다.
    @Query("SELECT c.content FROM TableComment c WHERE c.postId = :postId")
    fun findAllContentByPostId(@Param("postId") postId: UUID): List<String>

    // 고아 이미지 정리 도구(OrphanImageCleanupRunner)용 — 위와 같은 이유로 스칼라 프로젝션을 쓴다.
    @Query("SELECT c.content FROM TableComment c")
    fun findAllContent(): List<String>

    // 이미지를 지우기 직전에 "다른 댓글이 아직 본문에 이 URL을 쓰는가"를 확인한다(CommentImageService
    // 삭제 경로). pattern은 호출부가 '!'로 이스케이프한 LIKE 패턴이다. 지우는 댓글 자신은 제외한다.
    @Query(
        "SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM TableComment c " +
            "WHERE c.id <> :excludedId AND c.content LIKE :pattern ESCAPE '!'",
    )
    fun existsOtherCommentContaining(@Param("pattern") pattern: String, @Param("excludedId") excludedId: UUID): Boolean

    // 위와 같지만 게시글 삭제용 - 그 게시글의 댓글은 함께 지워지므로 전부 제외한다.
    @Query(
        "SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM TableComment c " +
            "WHERE c.postId <> :postId AND c.content LIKE :pattern ESCAPE '!'",
    )
    fun existsCommentOutsidePostContaining(@Param("pattern") pattern: String, @Param("postId") postId: UUID): Boolean

    // 위와 같지만 빼고 볼 댓글이 없을 때 쓴다(올렸지만 등록하지 않은 이미지 삭제).
    @Query(
        "SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM TableComment c WHERE c.content LIKE :pattern ESCAPE '!'",
    )
    fun existsCommentContaining(@Param("pattern") pattern: String): Boolean

    // 후처리 뒷일이 크롤링 결과를 적는다(CommentPostProcessService). 읽어 둔 엔티티를 고쳐 save하면 갱신 가능한 컬럼이 전부 SET에
    // 들어가, 크롤링하는 동안 커밋된 본문 수정·삭제를 옛값으로 덮는다. 그래서 링크 세 칸만 쓰고, link_url이 크롤링한 주소와 같을
    // 때만 쓴다. 바뀐 행 수를 돌려준다 - 0이면 그 사이 링크가 바뀌었거나 댓글이 지워졌다(PostRepository.updateOGImageThumbnailIfOGImage
    // 선례, 재현은 CommentPostProcessConcurrencyIntegrationTest). 크롤링을 마친 뒤 트랜잭션 밖에서 불려 이 UPDATE 하나로 커밋한다
    @Modifying
    @Transactional
    @Query(
        "UPDATE TableComment c SET c.linkTitle = :title, c.linkDescription = :description, c.linkOGImage = :ogImage " +
            "WHERE c.id = :id AND c.linkUrl = :linkUrl",
    )
    fun updateLinkPreviewIfLinkUrl(
        @Param("id") id: UUID,
        @Param("linkUrl") linkUrl: String,
        @Param("title") title: String,
        @Param("description") description: String?,
        @Param("ogImage") ogImage: String?,
    ): Int

    // 댓글을 숨기고 되돌린다(CommentModerationService). 숨김 두 칸은 TableComment에 insertable/updatable=false라 아래 두 네이티브
    // UPDATE로만 쓴다. 바뀐 행 수를 돌려준다 - 0이면 이미 숨겼거나 지웠거나 없는 댓글이다. 숨기기와 되돌리기가 겹치면 앞의 커밋을
    // 기다리지 않고 0을 주므로 부르는 쪽이 대상을 먼저 잠근다(ContentHideService)
    @Modifying
    @Query(
        value = "UPDATE comments SET hidden_reason = :reason, hidden_from_author = :hiddenFromAuthor WHERE id = :id AND hidden_reason IS NULL AND NOT is_deleted",
        nativeQuery = true,
    )
    fun updateHidden(@Param("id") id: UUID, @Param("reason") reason: String, @Param("hiddenFromAuthor") hiddenFromAuthor: Boolean): Int

    // 지운 댓글도 비운다 - 답글이 있어 자리만 남길 때 CommentDeleteFlow가 부른다
    @Modifying
    @Query(value = "UPDATE comments SET hidden_reason = NULL, hidden_from_author = false WHERE id = :id AND hidden_reason IS NOT NULL", nativeQuery = true)
    fun clearHidden(@Param("id") id: UUID): Int

    // 지워져 자리만 남은 댓글은 없는 것으로 친다. 엔티티로 읽지 않는 이유는 findPostIdById와 같다
    @Query("SELECT c.userId FROM TableComment c WHERE c.id = :id AND c.isDeleted = false")
    fun findUserIdById(@Param("id") id: UUID): UUID?

    @Query("SELECT c.id FROM TableComment c WHERE c.id IN :ids AND c.isDeleted = false")
    fun findExistingIds(@Param("ids") ids: Collection<UUID>): Set<UUID>

    @Query(
        "SELECT c.id AS id, c.postId AS postId, c.content AS content, c.isDeleted AS deleted, c.hiddenReason AS hiddenReason, " +
            "c.hiddenFromAuthor AS hiddenFromAuthor, c.createdAt AS createdAt FROM TableComment c WHERE c.id IN :ids",
    )
    fun findStates(@Param("ids") ids: Collection<UUID>): List<CommentStateRow>

    // 유튜브 정보를 새로 확인할 링크 카드(CommentVideoRefreshService). 아직 크롤링하지 않은 댓글(제목 null)은 뒷일이 채운다.
    // 영상 주소가 맞는지는 부르는 쪽이 주소를 풀어 본다
    @Query(
        "SELECT c.id AS id, c.linkUrl AS linkUrl, c.linkDescription AS linkDescription, c.linkOGImage AS linkOGImage FROM TableComment c " +
            "WHERE LOWER(c.linkUrl) LIKE '%youtu%' AND c.linkTitle IS NOT NULL ORDER BY c.createdAt, c.id",
    )
    fun findYoutubeLinkCards(): List<CommentLinkCard>
}
