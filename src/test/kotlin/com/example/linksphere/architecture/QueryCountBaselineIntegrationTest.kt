package com.example.linksphere.architecture

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.comment.CommentCountAdapter
import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.comment.CommentPostEventListener
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.interaction.BookmarkFolderService
import com.example.linksphere.domain.interaction.BookmarkedPostFinder
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.moderation.AppealService
import com.example.linksphere.domain.moderation.ModerationTargetAssembler
import com.example.linksphere.domain.moderation.ModerationTargetLock
import com.example.linksphere.domain.moderation.ReportAdminService
import com.example.linksphere.domain.moderation.ReportStatus
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostAIAnalysisLogService
import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostDeleteFlow
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostMemoService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.domain.post.PostService
import com.example.linksphere.domain.post.PostWriteProcessor
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import jakarta.persistence.EntityManager
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * 조회 한 번이 DB에 보내는 SQL 문 수를 고정한다(docs/plans/2026-11-16-be-structure-stage2.md PR-1).
 *
 * 2단계는 "한 문장에 다른 기능의 테이블을 묶어 읽던 것"을 "그 기능에 물어 id를 받은 뒤 다시 읽는 것"으로 바꾼다. 그러면
 * 문장 수가 늘 수 있는데, 응답은 그대로라 다른 테스트로는 보이지 않는다. 이 테스트가 실패하면 문장 수가 바뀐 것이다 -
 * 의도한 변화면 숫자를 고치고 PR 본문에 전후를 적는다. 글 수에 비례해 느는 조회(N+1)도 여기서 걸린다.
 *
 * 픽스처는 JdbcTemplate으로 넣는다 - 엔티티로 저장하면 영속성 컨텍스트에 남아 조회가 DB를 건너뛴다.
 * 세는 값은 Hibernate가 준비한 문장 수(prepareStatementCount)라 JdbcTemplate이 보낸 문장은 들지 않는다.
 */
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostSearchFlow::class,
    PostCandidateService::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    CommentService::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    CommentImageService::class,
    MyCommentFinder::class,
    CommentCountAdapter::class,
    CommentPostEventListener::class,
    PostLookupService::class,
    PostLinkParser::class, UploadedImageUrls::class,
    BookmarkFolderService::class,
    BookmarkedPostFinder::class,
    CategoryService::class,
    MemberSessionService::class,
    MemberService::class,
    PostDeleteFlow::class,
    CommentDeleteFlow::class,
    ReportAdminService::class,
    AppealService::class,
    ModerationTargetLock::class,
    ModerationTargetAssembler::class,
    PostModerationService::class,
    CommentModerationService::class,
    AdminActionService::class,
)
@TestPropertySource(properties = ["spring.jpa.properties.hibernate.generate_statistics=true"])
class QueryCountBaselineIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var notificationService: NotificationService

    @Autowired private lateinit var bookmarkFolderService: BookmarkFolderService

    @Autowired private lateinit var memberSessionService: MemberSessionService

    @Autowired private lateinit var reportAdminService: ReportAdminService

    @Autowired private lateinit var appealService: AppealService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    // DB를 쓰지 않는 바깥 연결(크롤링·AI·스토리지)과 별도 트랜잭션으로 커밋하는 것들은 조회 경로에서 불리지 않는다
    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var linkPreviewService: LinkPreviewService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val writer = UUID.randomUUID()
    private val bot = UUID.randomUUID()
    private val viewer = UUID.randomUUID()
    private val folder = UUID.randomUUID()
    private lateinit var posts: List<UUID>

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, nickname) VALUES (?, 'writer')", writer)
        jdbc.update("INSERT INTO members (id, nickname, is_bot) VALUES (?, 'feedbot', true)", bot)
        jdbc.update("INSERT INTO members (id, nickname) VALUES (?, 'viewer')", viewer)
        jdbc.update("INSERT INTO categories (id, name, slug) VALUES (9001, 'Frontend', 'frontend'), (9002, 'Backend', 'backend')")

        // 글 수에 비례해 문장이 늘면(N+1) 드러나도록 작성자·카테고리·댓글·좋아요·북마크가 서로 다른 글을 여러 개 둔다
        posts =
            listOf(
                insertPost("React post", writer, categoryIds = listOf(9001L)),
                insertPost("Kotlin post", writer, categoryIds = listOf(9001L, 9002L)),
                insertPost("Plain post", writer),
                insertPost("Bot post", bot, categoryIds = listOf(9002L)),
            )
        val first = posts[0]
        val second = posts[1]

        val root = insertComment(first, viewer, parent = null)
        insertComment(first, writer, parent = root)
        insertComment(second, viewer, parent = null)
        jdbc.update("INSERT INTO comment_reactions (user_id, comment_id) VALUES (?, ?)", writer, root)

        jdbc.update("INSERT INTO post_reactions (user_id, post_id) VALUES (?, ?)", viewer, first)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, now() - interval '2 hours')", viewer, first)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, now() - interval '1 hour')", viewer, second)
        jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, 'A')", folder, viewer)
        jdbc.update("INSERT INTO bookmark_folder_items (user_id, post_id, folder_id) VALUES (?, ?, ?)", viewer, first, folder)

        jdbc.update(
            "INSERT INTO member_sessions (id, member_id, access_token_hash, refresh_token_hash, access_expires_at, refresh_expires_at, family_id) " +
                "VALUES (?, ?, ?, ?, now() + interval '1 hour', now() + interval '1 day', ?)",
            UUID.randomUUID(),
            viewer,
            SecureToken.hash(ACCESS_TOKEN),
            SecureToken.hash("refresh"),
            UUID.randomUUID(),
        )
    }

    @Test
    fun `피드 목록 - 비로그인`() {
        val page = countingQueries(FEED_ANONYMOUS) { feed(userId = null) }

        assertEquals(4, page.content.size)
    }

    @Test
    fun `피드 목록 - 로그인`() {
        val page = countingQueries(FEED_LOGGED_IN) { feed() }

        assertEquals(4, page.content.size)
    }

    @Test
    fun `피드 목록 - 내가 북마크한 글만`() {
        val page = countingQueries(FEED_INTERACTION_FILTER) { feed(filter = "isBookmarked") }

        assertEquals(2, page.content.size)
    }

    @Test
    fun `피드 목록 - 내가 좋아요한 글만`() {
        val page = countingQueries(FEED_INTERACTION_FILTER) { feed(filter = "isLiked") }

        assertEquals(1, page.content.size)
    }

    @Test
    fun `피드 목록 - 닉네임으로 거르기`() {
        val page = countingQueries(FEED_AUTHOR_FILTER) { feed(nickname = "writ") }

        assertEquals(3, page.content.size)
    }

    @Test
    fun `피드 목록 - 작성자로 거르기`() {
        val page = countingQueries(FEED_AUTHOR_FILTER) { feed(author = "writer") }

        assertEquals(3, page.content.size)
    }

    @Test
    fun `피드 목록 - 봇 글 빼기`() {
        val page = countingQueries(FEED_AUTHOR_FILTER) { feed(filter = "excludeBots") }

        assertEquals(3, page.content.size)
    }

    @Test
    fun `피드 목록 - 카테고리로 거르기`() {
        val page = countingQueries(FEED_CATEGORY_FILTER) { feed(category = "backend") }

        assertEquals(2, page.content.size)
    }

    @Test
    fun `피드 목록 - 검색`() {
        val page = countingQueries(FEED_SEARCH) { feed(search = "post") }

        assertEquals(4, page.content.size)
    }

    @Test
    fun `글 상세`() {
        val post = countingQueries(POST_DETAIL) { postService.getPostById(posts[1], viewer) }

        assertEquals(2, post.categories.size)
    }

    @Test
    fun `댓글 목록`() {
        val comments = countingQueries(COMMENT_LIST) { commentService.getComments(posts[0], viewer) }

        assertEquals(1, comments.size)
        assertEquals(1, comments[0].replies.size)
    }

    @Test
    fun `내 댓글 목록`() {
        val page = countingQueries(MY_COMMENTS) { commentService.getMyCommentsByCursor(viewer, null, 20) }

        assertEquals(2, page.content.size)
    }

    // 알림이 몇 개든 늘지 않아야 한다 - 이름·본문·제목을 줄마다 따로 읽으면 여기서 걸린다
    @Test
    fun `알림 목록`() {
        insertNotifications()

        val page = countingQueries(NOTIFICATION_LIST) { notificationService.getNotificationsByCursor(viewer, null, 20) }

        assertTrue(page.content.size >= 2)
    }

    @Test
    fun `알림 요약`() {
        insertNotifications()

        val summary = countingQueries(NOTIFICATION_SUMMARY) { notificationService.getSummary(viewer) }

        assertTrue(summary.unseenCount >= 2)
    }

    @Test
    fun `북마크 목록 - 전체, 최신순`() {
        val page = countingQueries(BOOKMARK_LIST) { bookmarkFolderService.getBookmarkedPostsByCursor(viewer, "all", null, null, null, 20) }

        assertEquals(2, page.content.size)
    }

    @Test
    fun `북마크 목록 - 폴더 안, 최신순`() {
        val page =
            countingQueries(BOOKMARK_LIST_IN_FOLDER) {
                bookmarkFolderService.getBookmarkedPostsByCursor(viewer, folder.toString(), null, null, null, 20)
            }

        assertEquals(1, page.content.size)
    }

    @Test
    fun `북마크 목록 - 전체, 제목순`() {
        val page = countingQueries(BOOKMARK_LIST_BY_TITLE) { bookmarkFolderService.getBookmarkedPostsByCursor(viewer, "all", "title", null, null, 20) }

        assertEquals(2, page.content.size)
    }

    @Test
    fun `북마크 목록 - 검색`() {
        val page = countingQueries(BOOKMARK_SEARCH) { bookmarkFolderService.getBookmarkedPostsByCursor(viewer, "all", null, "post", null, 20) }

        assertEquals(2, page.content.size)
    }

    @Test
    fun `북마크 목록 - 폴더 안, 검색`() {
        val page =
            countingQueries(BOOKMARK_SEARCH_IN_FOLDER) {
                bookmarkFolderService.getBookmarkedPostsByCursor(viewer, folder.toString(), null, "post", null, 20)
            }

        assertEquals(1, page.content.size)
    }

    @Test
    fun `로그인 확인 - 요청마다 access 토큰을 판정한다`() {
        val check = countingQueries(SESSION_CHECK) { memberSessionService.checkAccessToken(ACCESS_TOKEN) }

        assertTrue(check is AccessTokenCheck.Valid)
    }

    // 카드와 신고가 몇 개든 늘지 않아야 한다 - 글, 댓글, 닉네임, 숨긴 기록을 카드마다 따로 읽으면 여기서 걸린다
    @Test
    fun `관리자의 신고 목록 - 처리할 신고`() {
        insertReports(resolution = null)

        val page = countingQueries(OPEN_REPORT_LIST) { reportAdminService.getReports(viewer, ReportStatus.OPEN, 1, 10) }

        assertEquals(List(7) { 3 }, page.content.map { it.reports.size })
    }

    @Test
    fun `관리자의 신고 목록 - 처리한 신고`() {
        insertReports(resolution = "HIDDEN")

        val page = countingQueries(RESOLVED_REPORT_LIST) { reportAdminService.getReports(viewer, ReportStatus.RESOLVED, 1, 10) }

        assertEquals(List(7) { 3 }, page.content.map { it.reports.size })
    }

    // 신고 목록과 같은 조립을 쓴다 - 카드가 몇 개든 늘지 않아야 한다
    @Test
    fun `관리자의 다시 봐 달라는 요청 목록`() {
        jdbc.update(
            "INSERT INTO content_hides (id, target_type, target_id, author_id, reason, created_at, appeal_message, appealed_at) " +
                "SELECT gen_random_uuid(), t.type, t.id, t.user_id, 'SPAM', now(), '다시 봐 주세요', now() " +
                "FROM (SELECT 'POST' AS type, id, user_id FROM posts UNION ALL SELECT 'COMMENT', id, user_id FROM comments) t",
        )

        val page = countingQueries(PENDING_APPEAL_LIST) { appealService.getPendingAppeals(viewer, 1, 10) }

        assertEquals(7, page.content.size)
    }

    // 글 4개와 댓글 3개를 회원 셋이 모두 신고한다
    private fun insertReports(resolution: String?) {
        jdbc.update(
            "INSERT INTO content_reports (id, reporter_id, target_type, target_id, author_id, reason, target_created_at, created_at, resolved_at, resolution) " +
                "SELECT gen_random_uuid(), m.id, t.type, t.id, t.user_id, 'SPAM', now(), now(), CASE WHEN r.resolution IS NOT NULL THEN now() END, r.resolution " +
                "FROM (SELECT 'POST' AS type, id, user_id FROM posts UNION ALL SELECT 'COMMENT', id, user_id FROM comments) t " +
                "CROSS JOIN members m CROSS JOIN (SELECT CAST(? AS varchar) AS resolution) r",
            resolution,
        )
    }

    private fun insertNotifications() {
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) " +
                "SELECT gen_random_uuid(), ?, 'COMMENT', c.post_id, c.id, c.created_at FROM comments c JOIN posts p ON p.id = c.post_id WHERE NOT p.is_private",
            viewer,
        )
        // 운영자가 처리한 알림. 글을 여는 것과 아무것도 열지 않는 것이 섞여도 문장 수는 같다
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, target_type, hide_reason, post_id, created_at) " +
                "SELECT gen_random_uuid(), ?, 'CONTENT_HIDDEN', 'POST', 'SPAM', id, now() FROM posts UNION ALL SELECT gen_random_uuid(), ?, 'REPORT_HIDDEN', 'POST', NULL, NULL, now()",
            viewer,
            viewer,
        )
    }

    private fun feed(
        category: String? = null,
        search: String? = null,
        filter: String? = null,
        nickname: String? = null,
        userId: UUID? = viewer,
        author: String? = null,
    ) = postService.getPostsByCursor(category, search, filter, nickname, null, 20, userId, author)

    private fun <T> countingQueries(expected: Long, block: () -> T): T {
        val statistics = entityManager.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        entityManager.clear()
        statistics.clear()

        val result = block()

        assertEquals(expected, statistics.prepareStatementCount, "이 조회가 DB에 보낸 SQL 문 수")
        return result
    }

    private fun insertPost(title: String, owner: UUID, categoryIds: List<Long> = emptyList()): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', ?, false)", id, owner, title)
        categoryIds.forEach { jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, ?)", id, it) }
        return id
    }

    private fun insertComment(post: UUID, author: UUID, parent: UUID?): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO comments (id, post_id, user_id, parent_id, content) VALUES (?, ?, ?, ?, 'c')", id, post, author, parent)
        return id
    }

    // 2026-11-16 실측값. 2단계 PR이 이 숫자를 바꾸면 그 PR 본문에 전후를 적는다
    companion object {
        private const val ACCESS_TOKEN = "access-token-for-query-count"

        // 나만 보는 메모(2026-12-23): 로그인한 사람의 글 목록·상세는 "내 메모 읽기"로 +1, 검색은 "메모에 걸린 글 찾기"까지 +2.
        // 비로그인은 묻지 않아 그대로다. 아래 주석의 "11 → 12" 같은 전후 수는 이 변경 전 값이다

        // PR-4(글의 카테고리를 ID 집합으로): 글을 그리는 조회마다 +1 - 글과 카테고리 이름을 한 문장으로 묶어 읽던 것이
        // "연결 테이블에서 id 읽기"와 "category에 이름 묻기"로 나뉘었다. 카테고리로 거를 때는 이름·slug를 id로 푸는 문장이 하나 더 든다
        private const val FEED_ANONYMOUS = 8L
        private const val FEED_LOGGED_IN = 12L
        private const val FEED_CATEGORY_FILTER = 13L
        private const val FEED_SEARCH = 14L
        private const val POST_DETAIL = 11L

        // PR-7b(글·댓글이 회원 테이블을 직접 읽지 않는다): 닉네임·봇 필터는 member에 회원 id를 묻는 문장이 하나 더 든다
        // (글 쿼리 안의 서브쿼리였다). 댓글 목록은 작성자를 댓글과 조인해 읽던 것을 member에 한 번에 묻는다
        private const val FEED_AUTHOR_FILTER = 13L

        // PR-9b(글 쿼리가 북마크·좋아요 테이블을 직접 읽지 않는다): isBookmarked·isLiked 필터는 interaction에 글 id를 묻는 문장이
        // 하나 더 든다(글 쿼리 안의 서브쿼리였다). 로그인 피드 11 → 12
        private const val FEED_INTERACTION_FILTER = 13L
        private const val COMMENT_LIST = 5L

        // PR-8(댓글이 글 테이블을 직접 읽지 않는다): 내 댓글은 댓글과 글을 조인해 한 문장으로 읽던 것이 "댓글 읽기"와
        // "post에 볼 수 있는 글의 제목 묻기"로 나뉘었다. 볼 수 없는 글의 댓글이 빠져 쪽이 덜 차면 다시 읽는 만큼 더 든다
        private const val MY_COMMENTS = 2L

        // 알림, 글 제목, 댓글, 쓴 사람
        private const val NOTIFICATION_LIST = 4L

        // 확인 안 한 수(글마다), 볼 수 있는 글, 안 읽은 알림
        private const val NOTIFICATION_SUMMARY = 3L

        // PR-9c(북마크함이 글 테이블을 직접 읽지 않는다): 최신순·오래된순은 북마크와 글을 조인해 한 문장으로 읽던 것이 "북마크 읽기"와
        // "post에 보이는 글 묻기"로 나뉘어 하나 더 든다(11 → 12, 폴더 안 12 → 13). 보이지 않는 글 때문에 쪽이 덜 차면 다시 읽는 만큼 더 든다.
        // 검색은 그대로다 - 건수와 정렬 키를 따로 읽던 두 문장이 "후보 북마크 읽기"와 "post가 후보를 정렬"로 바뀌었다
        private const val BOOKMARK_LIST = 13L
        private const val BOOKMARK_LIST_IN_FOLDER = 14L
        private const val BOOKMARK_SEARCH = 14L

        // 제목순·열람순(검색 없음)도 검색과 같은 길이다 - "후보 북마크 읽기"와 "post가 후보를 정렬". 한 문장이던 때보다 하나 더 든다
        private const val BOOKMARK_LIST_BY_TITLE = 13L
        private const val BOOKMARK_SEARCH_IN_FOLDER = 15L

        // 대상 묶음, 전체 수, 신고, 댓글, 글, 글쓴이, 지금 걸린 숨김, 글쓴이의 숨긴 수, 신고한 회원
        private const val OPEN_REPORT_LIST = 9L

        // 숨겨서 닫은 신고는 그때의 숨긴 기록까지 읽는다(배지)
        private const val RESOLVED_REPORT_LIST = 10L

        // 요청, 전체 수, 댓글, 글, 글쓴이, 지금 걸린 숨김, 글쓴이의 숨긴 수
        private const val PENDING_APPEAL_LIST = 7L

        // 세션 1 + 회원 역할 1. 조인으로 한 번에 읽던 것을 나눠 읽는다(2단계 PR-7a, auth가 회원 테이블을 직접 보지 않는다)
        private const val SESSION_CHECK = 2L
    }
}
