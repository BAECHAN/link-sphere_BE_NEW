package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.comment.CommentCountAdapter
import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentPostEventListener
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.interaction.BookmarkFolderService
import com.example.linksphere.domain.interaction.BookmarkedPostFinder
import com.example.linksphere.domain.interaction.InteractionService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostAIAnalysisLogService
import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostDeleteFlow
import com.example.linksphere.domain.post.PostEmbeddingText
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostMemoService
import com.example.linksphere.domain.post.PostMemoUpdateRequest
import com.example.linksphere.domain.post.PostOGService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.domain.post.PostService
import com.example.linksphere.domain.post.PostUpdateRequest
import com.example.linksphere.domain.post.PostVisibilityUpdateRequest
import com.example.linksphere.domain.post.PostWriteProcessor
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.PostHiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * 운영자가 숨긴 글이 새는 길이 없는지 실제 Postgres로 본다(docs/plans/2026-12-26-report-and-hide.md). 글을 읽거나 글에 무언가를 하는 길을
 * 하나씩 부른다. 숨기기 전에는 보이던 것이 숨긴 뒤에 빠져야 뜻이 있으므로 목록은 숨기기 전의 결과도 확인한다.
 *
 * 글을 읽는 길을 새로 만들면 여기에도 더한다 - 조건을 빠뜨려도 컴파일되고 다른 테스트도 통과한다.
 */
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostOGService::class,
    PostSearchFlow::class,
    PostCandidateService::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    PostLookupService::class,
    PostLinkParser::class,
    CommentService::class,
    CommentImageService::class,
    MyCommentFinder::class,
    CommentCountAdapter::class,
    CommentPostEventListener::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    InteractionService::class,
    BookmarkFolderService::class,
    BookmarkedPostFinder::class,
    CategoryService::class,
    MemberService::class,
    UploadedImageUrls::class,
    PostDeleteFlow::class,
    CommentDeleteFlow::class,
)
@TestPropertySource(properties = ["app.frontend.url=https://linksphere.click"])
class HiddenPostVisibilityIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var postWriteProcessor: PostWriteProcessor

    @Autowired private lateinit var postMemoService: PostMemoService

    @Autowired private lateinit var postOGService: PostOGService

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var notificationService: NotificationService

    @Autowired private lateinit var interactionService: InteractionService

    @Autowired private lateinit var bookmarkFolderService: BookmarkFolderService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var linkPreviewService: LinkPreviewService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val author = UUID.randomUUID()
    private val viewer = UUID.randomUUID()
    private val folderOf = mapOf(author to UUID.randomUUID(), viewer to UUID.randomUUID())

    // 숨길 글과, 같은 조건으로 만들어 끝까지 남는 글
    private val target = UUID.randomUUID()
    private val control = UUID.randomUUID()

    // 두 글에 viewer가 단 댓글
    private val commentOnTarget = UUID.randomUUID()
    private val commentOnControl = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname) VALUES (?, ?, 'writer')", author, "$author@example.com")
        jdbc.update("INSERT INTO members (id, email, nickname) VALUES (?, ?, 'viewer')", viewer, "$viewer@example.com")
        jdbc.update("INSERT INTO categories (id, name, slug) VALUES (9001, 'Backend', 'backend')")
        folderOf.forEach { (member, folder) -> jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, 'A')", folder, member) }
        // 뜻으로만 찾아지는 검색어에만 임베딩을 준다 - 다른 검색어까지 주면 글자로 찾는 길이 따로 확인되지 않는다
        given(geminiClient.embedQuery(PostEmbeddingText.query(MEANING_ONLY))).willReturn(EMBEDDING)

        insertPost(target, title = "숨길 글 이야기")
        insertPost(control, title = "남는 글 이야기")

        insertComment(commentOnTarget, target, viewer)
        insertComment(commentOnControl, control, viewer)
    }

    @Test
    fun `목록과 검색, 북마크함에서 다른 회원과 비로그인에게 빠진다`() {
        val paths = feedPaths(viewer) + bookmarkPaths(viewer) + feedPaths(null).mapKeys { "비로그인 ${it.key}" }

        assertSeen(setOf(target, control), paths, "숨기기 전 ")

        hide()

        assertSeen(setOf(control), paths)
    }

    @Test
    fun `글 화면과 조회 기록, 댓글 목록은 숨긴 글이라고 알린다`() {
        hide()

        listOf(viewer, null).forEach { reader ->
            assertAll(
                { assertEquals(ErrorCode.POST_HIDDEN, assertThrows<PostHiddenException> { postService.getPostById(target, reader) }.code) },
                { assertThrows<PostHiddenException> { postService.recordView(target, reader, "203.0.113.1") } },
                { assertThrows<PostHiddenException> { commentService.getComments(target, reader) } },
            )
        }
    }

    @Test
    fun `권리를 침해했다는 요청으로 숨긴 글은 다른 code로 알린다`() {
        hide(reason = HideReason.RIGHTS)

        assertEquals(ErrorCode.POST_HIDDEN_FOR_RIGHTS, assertThrows<PostHiddenException> { postService.getPostById(target, viewer) }.code)
    }

    @Test
    fun `다른 회원은 댓글과 답글, 좋아요, 북마크, 메모를 남길 수 없다`() {
        hide()

        assertCannotReact(viewer)
    }

    @Test
    fun `다른 댓글의 링크 카드와 메신저 미리보기에 글의 값이 나오지 않는다`() {
        jdbc.update("UPDATE comments SET link_url = ? WHERE id = ?", "https://linksphere.click/post/$target", commentOnControl)
        val linkTitleOf = { reader: UUID? -> commentService.getComments(control, reader).single().linkMetadata?.title }

        listOf(viewer, null, author).forEach { assertEquals("숨길 글 이야기", linkTitleOf(it)) }
        assertTrue(postOGService.renderPostHtml(target.toString()).contains("숨길 글 이야기"))

        hide()

        assertNull(linkTitleOf(viewer))
        assertNull(linkTitleOf(null))
        assertEquals("숨길 글 이야기", linkTitleOf(author))
        assertFalse(postOGService.renderPostHtml(target.toString()).contains("숨길 글"))

        hide(fromAuthor = true)

        assertNull(linkTitleOf(author))
    }

    @Test
    fun `내 댓글에서 숨긴 글의 댓글이 빠진다`() {
        val byAuthor = mapOf(target to UUID.randomUUID(), control to UUID.randomUUID())
        byAuthor.forEach { (post, comment) -> insertComment(comment, post, author) }
        val myComments = { member: UUID -> commentService.getMyCommentsByCursor(member, null, 20).content.map { it.id }.toSet() }

        assertEquals(setOf(commentOnTarget, commentOnControl), myComments(viewer))

        hide()

        assertEquals(setOf(commentOnControl), myComments(viewer))
        assertEquals(byAuthor.values.toSet(), myComments(author))

        hide(fromAuthor = true)

        assertEquals(setOf(byAuthor.getValue(control)), myComments(author))
    }

    @Test
    fun `알림 목록과 숫자에서 숨긴 글의 알림이 빠진다`() {
        listOf(target to commentOnTarget, control to commentOnControl).forEach { (post, comment) ->
            val reply = UUID.randomUUID()
            insertComment(reply, post, author, parent = comment)
            insertNotification(viewer, "REPLY", post, reply)
            insertNotification(author, "COMMENT", post, comment)
        }

        assertNotified(viewer, setOf(target, control))

        hide()

        assertNotified(viewer, setOf(control))
        assertNotified(author, setOf(target, control))

        hide(fromAuthor = true)

        assertNotified(author, setOf(control))
    }

    @Test
    fun `글쓴이는 숨긴 글의 댓글을 읽고 댓글과 답글, 좋아요, 북마크, 메모를 남길 수 있다`() {
        hide()

        assertEquals(listOf(commentOnTarget), commentService.getComments(target, author).map { it.id })
        reactionsBy(author).forEach { (name, react) -> assertDoesNotThrow(name, react) }
    }

    @Test
    fun `글쓴이에게는 그대로 보이고 고치거나 지울 수 있다`() {
        hide()

        assertSeen(setOf(target, control), feedPaths(author) + bookmarkPaths(author) + myPostPath())
        assertEquals("숨길 글 이야기", postService.getPostById(target, author).title)
        assertEquals(HideReason.SPAM, postService.getPostById(target, author).hiddenReason)
        assertEquals("고친 제목", postService.updatePost(target, author, PostUpdateRequest(title = "고친 제목")).title)
        assertTrue(postService.updatePostVisibility(target, author, PostVisibilityUpdateRequest(isPrivate = true)).isPrivate)

        postService.deletePost(target, author)
        entityManager.flush()

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Int::class.java, target))
    }

    @Test
    fun `다른 회원이 고치거나 지우려 해도 글 화면처럼 숨긴 글이라고 알린다`() {
        hide()

        assertAll(
            { assertThrows<PostHiddenException> { postService.updatePost(target, viewer, PostUpdateRequest(title = "고친 제목")) } },
            { assertThrows<PostHiddenException> { postService.updatePostVisibility(target, viewer, PostVisibilityUpdateRequest(isPrivate = true)) } },
            { assertThrows<PostHiddenException> { postService.deletePost(target, viewer) } },
        )
    }

    @Test
    fun `글쓴이가 고치거나 전체 공개로 바꿔도 숨김이 풀리지 않는다`() {
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", target)
        // 글을 읽어 둔 뒤에 숨긴다 - 옛 값(숨기지 않음)을 든 채 저장해도 숨김을 덮지 않아야 한다
        postService.getPostById(target, author)
        jdbc.update("UPDATE posts SET hidden_reason = 'SPAM' WHERE id = ?", target)

        postService.updatePost(target, author, PostUpdateRequest(title = "고친 제목", isPrivate = false))
        entityManager.flush()
        entityManager.clear()

        assertThrows<PostHiddenException> { postService.getPostById(target, viewer) }
    }

    @Test
    fun `나만 보기이면서 숨긴 글은 다른 회원에게 없는 글로 답한다`() {
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", target)
        hide()

        assertThrows<PostNotFoundException> { postService.getPostById(target, viewer) }
        assertEquals("숨길 글 이야기", postService.getPostById(target, author).title)
    }

    // 데모 계정은 비밀번호가 공개돼 있어 누구나 글쓴이로 들어온다
    @Test
    fun `글쓴이에게도 숨긴 글은 글쓴이 화면에서도 빠지고 고치거나 지울 수 없다`() {
        val key = UUID.randomUUID()
        jdbc.update("UPDATE posts SET idempotency_key = ? WHERE id = ?", key, target)
        hide(fromAuthor = true)

        assertSeen(setOf(control), feedPaths(author) + bookmarkPaths(author) + myPostPath())
        assertCannotReact(author)
        assertAll(
            { assertThrows<PostHiddenException> { postService.getPostById(target, author) } },
            { assertThrows<PostHiddenException> { postService.recordView(target, author, "203.0.113.1") } },
            { assertThrows<PostHiddenException> { commentService.getComments(target, author) } },
            // 응답을 못 받아 같은 키로 다시 보낸 등록은 처음 글을 돌려받는다 - 이 길로도 읽히면 안 된다
            { assertThrows<PostHiddenException> { postService.findByIdempotencyKey(author, key) } },
            { assertThrows<PostHiddenException> { postWriteProcessor.findExisting(author, "https://example.com/$target", key) } },
            { assertThrows<PostHiddenException> { postService.updatePost(target, author, PostUpdateRequest(title = "고친 제목")) } },
            { assertThrows<PostHiddenException> { postService.updatePostVisibility(target, author, PostVisibilityUpdateRequest(isPrivate = true)) } },
            { assertThrows<PostHiddenException> { postService.deletePost(target, author) } },
        )
    }

    private fun assertSeen(expected: Set<UUID>, paths: Map<String, () -> Set<UUID>>, prefix: String = "") {
        assertAll(paths.map { (name, read) -> { assertEquals(expected, read(), "$prefix$name") } })
    }

    // 글에 무언가를 남기는 길. 이름 → 그 요청
    private fun reactionsBy(member: UUID): Map<String, () -> Unit> {
        val folder = folderOf.getValue(member)

        return mapOf(
            "댓글" to { commentService.createComment(target, member, "댓글", null) },
            "답글" to { commentService.createReply(commentOnTarget, member, "답글", null) },
            "댓글 좋아요" to { commentService.setCommentLike(commentOnTarget, member, liked = true) },
            "글 좋아요" to { interactionService.setPostLike(target, member, liked = true) },
            "북마크" to { interactionService.setBookmark(target, member, bookmarked = true) },
            "북마크 폴더에 담기" to { interactionService.addBookmarkFolder(target, folder, member) },
            "북마크 폴더에 여러 개 담기" to { bookmarkFolderService.batchAddBookmarksToFolder(member, folder, listOf(target)) },
            "메모" to { postMemoService.updateMemo(target, member, PostMemoUpdateRequest("메모")) },
        )
    }

    private fun assertCannotReact(member: UUID) {
        reactionsBy(member).forEach { (name, react) -> assertThrows<PostHiddenException>(name, react) }
    }

    // 글마다 알림을 하나씩 넣어 두었으므로 목록에 나온 글의 수가 곧 종에 뜨는 숫자다
    private fun assertNotified(member: UUID, posts: Set<UUID>) {
        assertEquals(posts, notificationService.getNotificationsByCursor(member, null, 20).content.map { it.postId }.toSet())
        assertEquals(posts.size, notificationService.getSummary(member).unseenCount)
        assertEquals(posts, notificationService.getSummary(member).unread.map { it.postId }.toSet())
    }

    // 피드로 가는 길. 이름 → 그 길로 보이는 글
    private fun feedPaths(reader: UUID?): Map<String, () -> Set<UUID>> {
        val forEveryone: Map<String, () -> Set<UUID>> =
            mapOf(
                "피드" to { feed(reader) },
                "글쓴이로 거르기" to { feed(reader, author = "writer") },
                "닉네임으로 거르기" to { feed(reader, nickname = "writ") },
                "카테고리로 거르기" to { feed(reader, category = "backend") },
                "글자로 검색" to { feed(reader, search = "이야기") },
                "뜻으로 검색" to { feed(reader, search = MEANING_ONLY) },
            )

        if (reader == null) {
            return forEveryone
        }

        return forEveryone + mapOf("북마크한 글만" to { feed(reader, filter = "isBookmarked") }, "좋아요한 글만" to { feed(reader, filter = "isLiked") })
    }

    private fun bookmarkPaths(reader: UUID): Map<String, () -> Set<UUID>> = mapOf(
        "북마크함 최신순" to { bookmarks(reader) },
        "북마크함 오래된순" to { bookmarks(reader, sort = "oldest") },
        "북마크함 제목순" to { bookmarks(reader, sort = "title") },
        "북마크함 최근 열람순" to { bookmarks(reader, sort = "viewed") },
        "북마크함 폴더 안" to { bookmarks(reader, folderKey = folderOf.getValue(reader).toString()) },
        "북마크함 글자로 검색" to { bookmarks(reader, search = "이야기") },
        "북마크함 뜻으로 검색" to { bookmarks(reader, search = MEANING_ONLY) },
    )

    private fun myPostPath(): Map<String, () -> Set<UUID>> = mapOf("내 글만" to { feed(author, filter = "isMyPosts") })

    private fun feed(
        reader: UUID?,
        category: String? = null,
        search: String? = null,
        filter: String? = null,
        nickname: String? = null,
        author: String? = null,
    ): Set<UUID> = postService.getPostsByCursor(category, search, filter, nickname, null, 20, reader, author).content.map { it.id }.toSet()

    private fun bookmarks(reader: UUID, folderKey: String = "all", sort: String? = null, search: String? = null): Set<UUID> = bookmarkFolderService.getBookmarkedPostsByCursor(reader, folderKey, sort, search, null, 20).content.map { it.id }.toSet()

    private fun hide(reason: HideReason = HideReason.SPAM, fromAuthor: Boolean = false) {
        jdbc.update("UPDATE posts SET hidden_reason = ?, hidden_from_author = ? WHERE id = ?", reason.name, fromAuthor, target)
        entityManager.clear()
    }

    private fun insertPost(id: UUID, title: String) {
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, is_private, embedding) VALUES (?, ?, ?, ?, false, CAST(? AS vector))",
            id,
            author,
            "https://example.com/$id",
            title,
            EMBEDDING.joinToString(prefix = "[", postfix = "]"),
        )
        jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, 9001)", id)

        // 두 회원 모두 좋아요하고 폴더에 넣어 둔다 - "내가 …한 글"에서 빠지는지 보려면 먼저 거기 있어야 한다
        folderOf.forEach { (member, folder) ->
            jdbc.update("INSERT INTO post_reactions (user_id, post_id) VALUES (?, ?)", member, id)
            jdbc.update("INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, now())", member, id)
            jdbc.update("INSERT INTO bookmark_folder_items (user_id, post_id, folder_id) VALUES (?, ?, ?)", member, id, folder)
        }
    }

    private fun insertComment(id: UUID, post: UUID, writer: UUID, parent: UUID? = null) {
        jdbc.update("INSERT INTO comments (id, post_id, user_id, parent_id, content) VALUES (?, ?, ?, ?, '댓글')", id, post, writer, parent)
    }

    private fun insertNotification(recipient: UUID, type: String, post: UUID, comment: UUID) {
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (gen_random_uuid(), ?, ?, ?, ?, now())",
            recipient,
            type,
            post,
            comment,
        )
    }

    private companion object {
        // 두 글의 글자에는 없는 낱말
        const val MEANING_ONLY = "전혀다른낱말"
        val EMBEDDING = FloatArray(768) { if (it == 0) 1f else 0f }
    }
}
