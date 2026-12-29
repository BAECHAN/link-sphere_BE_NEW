package com.example.linksphere.domain.post

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Limit
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface VisiblePostTitle {
    val id: UUID
    val title: String
}

interface VisiblePostPreview {
    val id: UUID
    val title: String
    val description: String?
    val ogImage: String?
}

// 글과 그 링크(findYoutubeLinks)
interface PostLink {
    val id: UUID
    val url: String
}

// 소급 대상 한 건(findOGThumbnailCandidatesAfter)
interface OGThumbnailCandidate {
    val id: UUID
    val ogImage: String
}

// 신고된 글의 지금 상태(PostModerationService.findStates)
interface PostStateRow {
    val id: UUID
    val userId: UUID
    val title: String
    val url: String
    val description: String?

    // isPrivate로 두지 않는 이유는 PostAdminRow와 같다
    val privatePost: Boolean
    val hiddenReason: HideReason?
    val hiddenFromAuthor: Boolean
    val createdAt: Instant?
}

// 글 관리 화면의 한 줄(PostAdminService). 요약은 있는지만 싣는다
interface PostAdminRow {
    val id: UUID
    val userId: UUID
    val url: String
    val title: String

    // isPrivate로 두면 getter가 isPrivate()라 Spring Data가 별칭 private을 찾아 null이 된다
    val privatePost: Boolean
    val hiddenReason: HideReason?
    val status: PostAdminStatus
    val reason: AIStatusReason?
    val contentLength: Int?
    val hasSummary: Boolean
    val requestedAt: Instant?
    val createdAt: Instant
}

interface PostAdminStatusCount {
    val status: PostAdminStatus
    val count: Long
}

private const val HAS_SUMMARY = "TRIM(COALESCE(p.aiSummary, '')) <> ''"

// 저장된 값으로 PostAdminStatus를 정하는 식. 목록·상태별 수·다시 맡기기가 함께 써서 서로 어긋나지 않는다. 쓰는 쿼리는
// :stalledBefore(이보다 먼저 맡겼으면 멈춘 글)를 넘긴다
private const val ADMIN_STATUS =
    "(CASE WHEN p.aiStatus = AIStatus.PENDING AND COALESCE(p.aiRequestedAt, p.createdAt) < :stalledBefore THEN 'STALLED' " +
        "WHEN p.aiStatus = AIStatus.PENDING THEN 'PROCESSING' " +
        "WHEN p.aiStatus = AIStatus.FAILED THEN 'FAILED' " +
        "WHEN p.aiStatus = AIStatus.NONE AND p.aiRetried = false THEN 'NOT_ANALYZED' " +
        "WHEN p.aiStatus = AIStatus.NONE AND p.aiStatusReason = AIStatusReason.CONTENT_TOO_SHORT THEN 'INSUFFICIENT_CONTENT' " +
        "WHEN p.aiStatus = AIStatus.NONE THEN 'UNREACHABLE' " +
        "WHEN $HAS_SUMMARY AND p.aiRetried = true THEN 'COMPLETED' " +
        "WHEN $HAS_SUMMARY THEN 'SUMMARIZED_ON_UPLOAD' " +
        "WHEN p.aiRetried = true THEN 'INSUFFICIENT_CONTENT' " +
        "ELSE 'SUMMARY_MISSING' END)"

private const val SELECT_ADMIN_ROW =
    "SELECT p.id AS id, p.userId AS userId, p.url AS url, p.title AS title, p.isPrivate AS privatePost, p.hiddenReason AS hiddenReason, $ADMIN_STATUS AS status, " +
        "p.aiStatusReason AS reason, p.aiContentLength AS contentLength, CASE WHEN $HAS_SUMMARY THEN true ELSE false END AS hasSummary, " +
        "p.aiRequestedAt AS requestedAt, p.createdAt AS createdAt FROM TablePost p "

private const val LATEST_FIRST = " ORDER BY p.createdAt DESC, p.id DESC"

// 고른 정렬(:sort, PostAdminSort 이름)로 줄 세운다. 분석순에서는 목록을 연 뒤에 다시 맡긴 글을 맨 앞에 둔다 - 맡기면 분석 시각이
// 바뀌어 자리를 옮기는데, 오래된순에서 뒤로 가면 뒤쪽 글이 당겨져 다음 쪽에서 그만큼을 건너뛴다
private const val ADMIN_ORDER =
    " ORDER BY CASE WHEN :sort IN ('ANALYSIS_LATEST', 'ANALYSIS_OLDEST') AND p.aiRetried = true AND p.aiRequestedAt >= :openedAt THEN 0 ELSE 1 END, " +
        "CASE WHEN :sort = 'ANALYSIS_LATEST' THEN p.aiRequestedAt END DESC NULLS LAST, " +
        "CASE WHEN :sort = 'ANALYSIS_OLDEST' THEN p.aiRequestedAt END ASC NULLS LAST, " +
        "CASE WHEN :sort = 'OLDEST' THEN p.createdAt END ASC NULLS LAST, p.createdAt DESC, p.id DESC"

// 목록을 연 뒤에 다시 맡긴 글은 상태가 바뀌어도 남긴다(PostAdminService.getPosts)
private const val ADMIN_LIST = "WHERE ($ADMIN_STATUS IN :statuses OR (p.aiRetried = true AND p.aiRequestedAt >= :openedAt))"

// 다른 회원의 비공개 글은 글 주소로만 찾는다 - 제목·링크·닉네임으로 나오면 가린 값이 무엇인지 드러난다(사용자 결정)
private const val ADMIN_SEARCH =
    "WHERE $ADMIN_STATUS IN :statuses AND (p.id = :postId OR ((p.isPrivate = false OR p.userId = :viewerId) " +
        "AND (LOWER(p.title) LIKE :pattern ESCAPE '!' OR LOWER(p.url) LIKE :pattern ESCAPE '!' OR p.userId IN :authorIds)))"

interface PostRepository :
    JpaRepository<TablePost, UUID>,
    PostRepositoryCustom {

    // 글을 잠그고 최신 값을 읽는다(SELECT ... FOR UPDATE). AI 분석 결과와 글 수정을 저장하기 직전에 쓴다(PostAIResultProcessor,
    // PostWriteProcessor.update) - 트랜잭션이 끝날 때까지 이 글의 수정·삭제가 기다리므로, 잠근 채로 외부 API를 부르지 않는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM TablePost p WHERE p.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): TablePost?

    // 글이 지워지는 것만 막는 가장 약한 잠금(PostLookupService.holdAgainstDeletion). 댓글을 INSERT할 때 외래 키 검사가 글에 거는 것과 같아,
    // 서로 다른 답글끼리는 기다리지 않는다. 글이 없으면 null이다.
    @Query(value = "SELECT 1 FROM posts WHERE id = :id FOR KEY SHARE", nativeQuery = true)
    fun lockForKeyShare(@Param("id") id: UUID): Int?

    fun findAllByUserIdInAndAiSummaryIsNull(userIds: Collection<UUID>): List<TablePost>

    // "내 댓글" 목록이 원글 제목을 묻는다(PostLookupService.findVisibleTitles). 볼 수 있는 조건은 PostVisibility를 쓴다 -
    // 댓글을 단 뒤 원글이 비공개로 바뀌거나 숨겨지면 남의 글 제목이 새지 않게 여기서 뺀다. 빈 목록으로 부르지 않는다.
    @Query("SELECT p.id AS id, p.title AS title FROM TablePost p WHERE p.id IN :ids AND ${PostVisibility.VISIBLE_CONDITION}")
    fun findVisibleTitles(@Param("ids") ids: Collection<UUID>, @Param("viewerId") viewerId: UUID): List<VisiblePostTitle>

    // 댓글의 링크 카드가 우리 글 주소의 제목·설명·썸네일을 묻는다(PostLookupService.findVisiblePreviews). 볼 수 있는 조건은 위와 같다 -
    // 댓글을 쓴 뒤 그 글이 비공개로 바뀌거나 숨겨지면 여기서 빠진다. 빈 목록으로 부르지 않는다.
    @Query(
        "SELECT p.id AS id, p.title AS title, p.description AS description, p.ogImage AS ogImage FROM TablePost p " +
            "WHERE p.id IN :ids AND ${PostVisibility.VISIBLE_CONDITION}",
    )
    fun findVisiblePreviews(@Param("ids") ids: Collection<UUID>, @Param("viewerId") viewerId: UUID): List<VisiblePostPreview>

    // 비로그인이 보는 댓글의 링크 카드다 - 누구에게나 보이는 글만 나간다. 빈 목록으로 부르지 않는다.
    @Query(
        "SELECT p.id AS id, p.title AS title, p.description AS description, p.ogImage AS ogImage FROM TablePost p " +
            "WHERE p.id IN :ids AND ${PostVisibility.PUBLIC_CONDITION}",
    )
    fun findPublicPreviews(@Param("ids") ids: Collection<UUID>): List<VisiblePostPreview>

    // 북마크함이 최신순·오래된순으로 읽은 글 가운데 보이는 것만 남긴다(PostCandidateService.findVisibleIds). 볼 수 있는 조건은 위와 같다. 빈 목록으로 부르지 않는다.
    @Query("SELECT p.id FROM TablePost p WHERE p.id IN :ids AND ${PostVisibility.VISIBLE_CONDITION}")
    fun findVisibleIds(@Param("ids") ids: Collection<UUID>, @Param("viewerId") viewerId: UUID): List<UUID>

    fun findByUserIdAndIdempotencyKey(userId: UUID, idempotencyKey: UUID): TablePost?

    fun existsByUserIdAndUrlAndCreatedAtAfter(userId: UUID, url: String, after: Instant): Boolean

    fun findAllByAiStatusInAndCreatedAtBefore(aiStatuses: List<AIStatus>, before: Instant): List<TablePost>

    // 관리자가 고른 글을 다시 맡긴다(PostAIAdminService). statuses(PostAdminStatus 이름)에 든 글만 바꾸고 바뀐 행 수를
    // 돌려준다 - 두 번 눌러도 먼저 온 요청만 1을 받는다. 늦은 요청은 먼저 온 쪽의 커밋을 기다렸다가 조건을 다시 본다(READ COMMITTED).
    @Modifying
    @Query(
        "UPDATE TablePost p SET p.aiStatus = AIStatus.PENDING, p.aiRequestedAt = :now, p.aiRetried = true, " +
            "p.aiStatusReason = NULL, p.aiContentLength = NULL WHERE p.id = :id AND $ADMIN_STATUS IN :statuses",
    )
    fun claimForReanalysis(
        @Param("id") id: UUID,
        @Param("now") now: Instant,
        @Param("stalledBefore") stalledBefore: Instant,
        @Param("statuses") statuses: Collection<String>,
    ): Int

    // 글 관리 화면의 목록(PostAdminService). 관리자는 원하는 쪽으로 바로 가야 해서 cursor가 아니라 쪽 번호로 읽는다(docs/PAGINATION.md)
    @Query(
        value = "$SELECT_ADMIN_ROW $ADMIN_LIST $ADMIN_ORDER",
        countQuery = "SELECT COUNT(p) FROM TablePost p $ADMIN_LIST",
    )
    fun findAdminRows(
        @Param("statuses") statuses: Collection<String>,
        @Param("openedAt") openedAt: Instant,
        @Param("stalledBefore") stalledBefore: Instant,
        @Param("sort") sort: String,
        pageable: Pageable,
    ): Page<PostAdminRow>

    // postId는 검색어가 글 주소일 때의 id이고 아니면 null이다. pattern은 소문자로 만들어 '!'로 이스케이프한 `%글자%`다
    @Query(value = "$SELECT_ADMIN_ROW $ADMIN_SEARCH $ADMIN_ORDER", countQuery = "SELECT COUNT(p) FROM TablePost p $ADMIN_SEARCH")
    fun searchAdminRows(
        @Param("statuses") statuses: Collection<String>,
        @Param("stalledBefore") stalledBefore: Instant,
        @Param("viewerId") viewerId: UUID,
        @Param("postId") postId: UUID?,
        @Param("pattern") pattern: String,
        @Param("authorIds") authorIds: Collection<UUID>,
        @Param("openedAt") openedAt: Instant,
        @Param("sort") sort: String,
        pageable: Pageable,
    ): Page<PostAdminRow>

    @Query("$SELECT_ADMIN_ROW WHERE p.id IN :ids $LATEST_FIRST")
    fun findAdminRowsByIds(@Param("ids") ids: Collection<UUID>, @Param("stalledBefore") stalledBefore: Instant): List<PostAdminRow>

    @Query("SELECT $ADMIN_STATUS AS status, COUNT(p) AS count FROM TablePost p GROUP BY status")
    fun countAdminStatuses(@Param("stalledBefore") stalledBefore: Instant): List<PostAdminStatusCount>

    // 크롤링이 "성공"했지만 실제로는 페이지 껍데기를 요약해 aiStatus=COMPLETED로 확정된 글은 위
    // 두 조회에 걸리지 않는다(요약도 있고 상태도 COMPLETED다). 도메인 단위로 통째로 다시 긁기
    // 위한 조회로, PostAIBackfillRunner의 --url-like 인자에서만 쓴다.
    fun findAllByUrlContainingIgnoreCase(fragment: String): List<TablePost>

    // 유튜브 정보를 새로 확인할 글(PostVideoRefreshService). 영상 주소가 맞는지는 부르는 쪽이 주소를 풀어 본다. 잡이 마감에 걸려도 늘 같은
    // 글이 밀리지 않게 확인한 지 오래된 글부터 돌려준다
    @Query("SELECT p.id AS id, p.url AS url FROM TablePost p WHERE LOWER(p.url) LIKE '%youtu%' ORDER BY p.videoCheckedAt NULLS FIRST, p.id")
    fun findYoutubeLinks(): List<PostLink>

    // 장애 조사 문서·PR 본문에는 개인정보 노출을 피하려 postId 앞 8자만 남기는 관례가 있다
    // (docs/AI-ASYNC-PROCESSING.md §5.9). PostLocaleBackfillRunner의 --post-id가 그 접두어만으로도
    // 대상을 찾을 수 있게 하는 조회. 작성 당시엔 실 DB 대상 테스트 인프라가 없어 HQL의 uuid-string
    // CAST 표현이 검증될 경로가 없었으므로, 표준 Postgres 캐스트 문법을 쓰는 네이티브 쿼리로 위험을
    // 줄였다. 지금은 @PostgresIntegrationTest(#91)가 있지만 이 조회의 통합 테스트는 아직 없다.
    @Query(value = "SELECT * FROM posts WHERE id::text LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    fun findAllByIdStartingWith(@Param("prefix") prefix: String): List<TablePost>

    @Modifying
    @Query("UPDATE TablePost p SET p.viewCount = COALESCE(p.viewCount, 0) + 1 WHERE p.id = :id")
    fun incrementViewCount(@Param("id") id: UUID)

    // incrementViewCount는 벌크 UPDATE라 이미 읽어 둔 엔티티에는 반영되지 않는다 - 증가 뒤 응답에 실을 값은 이걸로 다시 읽는다
    @Query("SELECT COALESCE(p.viewCount, 0) FROM TablePost p WHERE p.id = :id")
    fun findViewCountById(@Param("id") id: UUID): Int

    // embedding은 TablePost에 insertable/updatable=false로 매핑돼 있어 JPA save()로는
    // 못 쓴다 - 항상 이 네이티브 UPDATE로만 쓴다. embeddingLiteral은 "[0.1,0.2,...]" 형식
    // 문자열이나 null(리셋용)이고, CAST가 Postgres의 vector 입력 파싱을 그대로 쓴다.
    @Modifying
    @Query(value = "UPDATE posts SET embedding = CAST(:embeddingLiteral AS vector) WHERE id = :id", nativeQuery = true)
    fun updateEmbedding(@Param("id") id: UUID, @Param("embeddingLiteral") embeddingLiteral: String?)

    // 백필 대상: 임베딩이 없는 글 중 1시간 이상 지난 것만 - PostAIBackfillRunner와 동일한
    // 이유로, 방금 등록돼 AI 잡이 진행 중인 글을 동시에 건드리지 않기 위함이다.
    @Query(value = "SELECT * FROM posts WHERE embedding IS NULL AND created_at < :before ORDER BY created_at", nativeQuery = true)
    fun findAllWithoutEmbeddingCreatedBefore(@Param("before") before: Instant): List<TablePost>

    // og_image_thumbnail도 embedding처럼 TablePost에 insertable/updatable=false라 아래 두 네이티브 UPDATE로만 쓴다.
    // 글 수정이 og_image를 바꿀 때 같은 트랜잭션에서 옛 사본 주소를 비운다(PostWriteProcessor.update)
    @Modifying
    @Query(value = "UPDATE posts SET og_image_thumbnail = NULL WHERE id = :id", nativeQuery = true)
    fun clearOGImageThumbnail(@Param("id") id: UUID)

    // 사본 잡이 저장 직전에 부른다(OGThumbnailService). og_image가 잡을 맡길 때와 같을 때만 채우고 바뀐 행 수를 돌려준다 - 0이면
    // 그 사이 주소가 바뀌었거나 글이 지워졌다. 잡은 트랜잭션 밖에서 돌아 이 UPDATE 하나로 커밋한다(저장소 메서드의 @Transactional은
    // MemberSessionRepository 선례)
    @Modifying
    @Transactional
    @Query(value = "UPDATE posts SET og_image_thumbnail = :thumbnail WHERE id = :id AND og_image = :ogImage", nativeQuery = true)
    fun updateOGImageThumbnailIfOGImage(@Param("id") id: UUID, @Param("ogImage") ogImage: String, @Param("thumbnail") thumbnail: String): Int

    // 글을 숨기고 되돌린다(PostModerationService). 숨김 두 칸도 insertable/updatable=false라 아래 두 네이티브 UPDATE로만 쓴다. 바뀐 행 수를
    // 돌려준다 - 0이면 이미 숨겼거나(되돌렸거나) 없는 글이다. 숨기기와 되돌리기가 겹치면 앞의 커밋을 기다리지 않고 0을 주므로 부르는
    // 쪽이 대상을 먼저 잠근다(ContentHideService)
    @Modifying
    @Query(value = "UPDATE posts SET hidden_reason = :reason, hidden_from_author = :hiddenFromAuthor WHERE id = :id AND hidden_reason IS NULL", nativeQuery = true)
    fun updateHidden(@Param("id") id: UUID, @Param("reason") reason: String, @Param("hiddenFromAuthor") hiddenFromAuthor: Boolean): Int

    @Modifying
    @Query(value = "UPDATE posts SET hidden_reason = NULL, hidden_from_author = false WHERE id = :id AND hidden_reason IS NOT NULL", nativeQuery = true)
    fun clearHidden(@Param("id") id: UUID): Int

    // 엔티티로 읽으면 영속성 컨텍스트에 남아, 위 UPDATE 뒤에도 그 옛값을 보게 된다
    @Query("SELECT p.userId FROM TablePost p WHERE p.id = :id")
    fun findUserIdById(@Param("id") id: UUID): UUID?

    @Query("SELECT p.id FROM TablePost p WHERE p.id IN :ids")
    fun findExistingIds(@Param("ids") ids: Collection<UUID>): Set<UUID>

    // 공개 여부와 숨김을 따지지 않는다 - 무엇을 가릴지는 부르는 쪽이 정한다
    @Query(
        "SELECT p.id AS id, p.userId AS userId, p.title AS title, p.url AS url, p.description AS description, p.isPrivate AS privatePost, " +
            "p.hiddenReason AS hiddenReason, p.hiddenFromAuthor AS hiddenFromAuthor, p.createdAt AS createdAt FROM TablePost p WHERE p.id IN :ids",
    )
    fun findStates(@Param("ids") ids: Collection<UUID>): List<PostStateRow>

    // 소급 대상: og 이미지가 있는데 사본이 없는 글을 id 순으로 cursor 뒤부터(OGThumbnailBackfillService). 못 만든 글도 null로 남지만
    // cursor가 지나가면 다시 읽지 않아 소급이 끝난다
    @Query(
        "SELECT p.id AS id, p.ogImage AS ogImage FROM TablePost p " +
            "WHERE p.ogImage IS NOT NULL AND p.ogImage <> '' AND p.ogImageThumbnail IS NULL AND p.id > :after ORDER BY p.id",
    )
    fun findOGThumbnailCandidatesAfter(@Param("after") after: UUID, limit: Limit): List<OGThumbnailCandidate>

    // 소급 요약 로그의 "남은 수" - 위와 같은 조건으로 cursor 뒤만 센다
    @Query("SELECT COUNT(p) FROM TablePost p WHERE p.ogImage IS NOT NULL AND p.ogImage <> '' AND p.ogImageThumbnail IS NULL AND p.id > :after")
    fun countOGThumbnailCandidatesAfter(@Param("after") after: UUID): Long
}
