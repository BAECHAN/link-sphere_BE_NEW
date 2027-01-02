package com.example.linksphere.architecture

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.comment.CommentController
import com.example.linksphere.domain.comment.CommentCountAdapter
import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentLikeController
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.comment.CommentPostEventListener
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.CreateCommentRequest
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.interaction.BatchDeleteBookmarksRequest
import com.example.linksphere.domain.interaction.BatchFolderBookmarksRequest
import com.example.linksphere.domain.interaction.BookmarkFolderController
import com.example.linksphere.domain.interaction.BookmarkFolderService
import com.example.linksphere.domain.interaction.BookmarkedPostFinder
import com.example.linksphere.domain.interaction.InteractionController
import com.example.linksphere.domain.interaction.InteractionService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.interaction.UpdateBookmarkFolderRequest
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.moderation.AppealController
import com.example.linksphere.domain.moderation.AppealRequest
import com.example.linksphere.domain.moderation.AppealService
import com.example.linksphere.domain.moderation.ModerationTarget
import com.example.linksphere.domain.moderation.ModerationTargetAssembler
import com.example.linksphere.domain.moderation.ModerationTargetLock
import com.example.linksphere.domain.moderation.ReportController
import com.example.linksphere.domain.moderation.ReportReason
import com.example.linksphere.domain.moderation.ReportRequest
import com.example.linksphere.domain.moderation.ReportService
import com.example.linksphere.domain.moderation.insertComment
import com.example.linksphere.domain.moderation.insertMember
import com.example.linksphere.domain.moderation.insertPost
import com.example.linksphere.domain.notification.MarkNotificationsReadRequest
import com.example.linksphere.domain.notification.MarkNotificationsSeenRequest
import com.example.linksphere.domain.notification.NotificationController
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostAIAnalysisLogService
import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostController
import com.example.linksphere.domain.post.PostCreateRequest
import com.example.linksphere.domain.post.PostDeleteFlow
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostMemoService
import com.example.linksphere.domain.post.PostMemoUpdateRequest
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.domain.post.PostOGController
import com.example.linksphere.domain.post.PostOGService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.domain.post.PostService
import com.example.linksphere.domain.post.PostUpdateRequest
import com.example.linksphere.domain.post.PostVisibilityUpdateRequest
import com.example.linksphere.domain.post.PostWriteProcessor
import com.example.linksphere.domain.upload.ImageUploadController
import com.example.linksphere.domain.upload.ImageUploadService
import com.example.linksphere.domain.upload.UploadedImageCleaner
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.ContentNotHiddenException
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.exception.UploadedImageNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.ImageStorage
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.fcm.DeleteFcmTokenRequest
import com.example.linksphere.infra.fcm.FcmTokenController
import com.example.linksphere.infra.fcm.FcmTokenService
import com.example.linksphere.support.PostgresIntegrationTest
import com.example.linksphere.support.endpoints
import com.example.linksphere.support.pathsOf
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import java.lang.reflect.Method
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.hasAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.jvmErasure
import kotlin.reflect.jvm.kotlinFunction

/**
 * id를 받는 회원 API마다 남의 id를 넣어, 거절되거나 아무것도 바뀌지 않는지 실제 Postgres로 본다
 * (docs/plans/2027-01-02-other-member-access-test.md). 로그인했는지만 보고 그 회원의 것인지는 보지 않는 API를 막는다.
 *
 * id를 받는 회원 API를 새로 만들면 [attempts]에 한 줄을 더한다. 빠뜨리면 두 번째 테스트가 실패한다. 관리자 API(`/admin`, `/auth/admin`)는
 * 남의 것을 다루는 것이 일이라 뺀다 - 권한 표시는 ControllerSignatureRulesTest가 본다.
 *
 * 볼 수 있는 글인지와 글쓴이인지를 차례로 보는 API는 비공개 글과 공개 글을 둘 다 넣는다. 하나만 넣어도 두 번째 테스트는 통과한다.
 *
 * 두 번째 테스트는 경로 변수와 UUID만 찾는다. 쿼리나 본문에 글자로 받는 id는 [textIds]에 손으로 적는다. 본문 안에 겹쳐 든 객체의 id와
 * 글자 안에 든 id(댓글의 이미지 주소)는 보지 않는다.
 */
@PostgresIntegrationTest
@Import(
    PostController::class,
    PostOGController::class,
    CommentController::class,
    CommentLikeController::class,
    InteractionController::class,
    BookmarkFolderController::class,
    NotificationController::class,
    ReportController::class,
    AppealController::class,
    ImageUploadController::class,
    FcmTokenController::class,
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
    PostDeleteFlow::class,
    PostModerationService::class,
    CommentService::class,
    CommentImageService::class,
    CommentDeleteFlow::class,
    CommentModerationService::class,
    CommentCountAdapter::class,
    CommentPostEventListener::class,
    MyCommentFinder::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    InteractionService::class,
    BookmarkFolderService::class,
    BookmarkedPostFinder::class,
    CategoryService::class,
    MemberService::class,
    ReportService::class,
    AppealService::class,
    ModerationTargetLock::class,
    ModerationTargetAssembler::class,
    AdminActionService::class,
    ImageUploadService::class,
    UploadedImageCleaner::class,
    UploadedImageUrls::class,
    FcmTokenService::class,
)
@TestPropertySource(properties = ["app.frontend.url=https://linksphere.click"])
// 표(attempts)가 주입받은 컨트롤러를 쓰므로 @MethodSource가 인스턴스 함수여야 한다
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OtherMemberAccessIntegrationTest {

    @Autowired private lateinit var postController: PostController

    @Autowired private lateinit var postOGController: PostOGController

    @Autowired private lateinit var commentController: CommentController

    @Autowired private lateinit var commentLikeController: CommentLikeController

    @Autowired private lateinit var interactionController: InteractionController

    @Autowired private lateinit var bookmarkFolderController: BookmarkFolderController

    @Autowired private lateinit var notificationController: NotificationController

    @Autowired private lateinit var reportController: ReportController

    @Autowired private lateinit var appealController: AppealController

    @Autowired private lateinit var imageUploadController: ImageUploadController

    @Autowired private lateinit var fcmTokenController: FcmTokenController

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var linkPreviewService: LinkPreviewService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var imageStorage: ImageStorage

    private val owner = UUID.randomUUID()
    private val stranger = UUID.randomUUID()

    // 아래는 모두 owner의 것이다
    private lateinit var privatePost: UUID
    private lateinit var publicPost: UUID
    private lateinit var hiddenPost: UUID
    private lateinit var commentOnPrivatePost: UUID
    private lateinit var commentOnPublicPost: UUID
    private val ownerFolder = UUID.randomUUID()
    private val ownerNotification = UUID.randomUUID()
    private val ownerImage = UUID.randomUUID()

    private val strangerFolder = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.insertMember(owner, nickname = "owner")
        jdbc.insertMember(stranger, nickname = "stranger")

        privatePost = jdbc.insertPost(owner, title = SECRET, isPrivate = true)
        publicPost = jdbc.insertPost(owner, title = PUBLIC_TITLE)
        hiddenPost = jdbc.insertPost(owner, title = SECRET)
        jdbc.update("UPDATE posts SET hidden_reason = 'SPAM' WHERE id = ?", hiddenPost)
        jdbc.update(
            "INSERT INTO content_hides (id, target_type, target_id, author_id, reason, created_at) VALUES (gen_random_uuid(), 'POST', ?, ?, 'SPAM', now())",
            hiddenPost,
            owner,
        )

        commentOnPrivatePost = jdbc.insertComment(privatePost, owner, content = SECRET)
        commentOnPublicPost = jdbc.insertComment(publicPost, owner)

        insertFolder(ownerFolder, owner)
        insertFolder(strangerFolder, stranger)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id) VALUES (?, ?)", owner, publicPost)
        jdbc.update("INSERT INTO bookmark_folder_items (user_id, post_id, folder_id) VALUES (?, ?, ?)", owner, publicPost, ownerFolder)

        insertNotification(ownerNotification, owner)
        // 남의 알림을 기준으로 내 알림까지 확인한 것으로 바뀌는지도 보려면 부르는 사람의 알림도 있어야 한다
        insertNotification(UUID.randomUUID(), stranger)

        jdbc.update("INSERT INTO uploaded_images (id, member_id, status, completed_at) VALUES (?, ?, 'READY', now())", ownerImage, owner)
        jdbc.update("INSERT INTO fcm_tokens (user_id, token) VALUES (?, ?)", owner, OWNER_TOKEN)

        given(linkPreviewService.findFresh(NEW_URL)).willReturn(UrlMetadata(title = "새 글", description = null, ogImage = null, tags = emptyList(), pageContent = null))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("attempts")
    fun `남의 것은 읽거나 바꿀 수 없다`(attempt: Attempt) {
        val before = rowsByTable()

        attempt.asStranger(stranger.login())

        assertEquals(emptySet<String>(), changedTables(before), "남이 불렀는데 바뀐 표가 있다 - 그 회원의 것인지 확인하는 곳이 빠졌다. 저장한 뒤에 거절해 롤백되는 API면 undoneByRollback을 켠다")

        // 준비한 데이터가 틀려도 "없음"으로 거절되므로, 같은 요청을 할 수 있는 사람이 부르면 되는지까지 봐야 위의 거절이 증거가 된다
        attempt.asAllowed(before)
    }

    @Test
    fun `id를 받는 회원 API는 모두 표에 있다`() {
        val received = endpoints().filterNot { (controller, method) -> isAdmin(controller, method) }.flatMap { (controller, method) -> idsOf(controller, method) }.toSet()
        val covered = attempts().flatMap { it.ids }.toSet()

        assertTrue(received.isNotEmpty(), "id를 받는 API를 하나도 찾지 못했다 - id를 읽는 방법을 확인한다")
        assertEquals(emptySet<String>(), received - covered - sharedIds.keys, "attempts()에 남의 id를 넣는 요청을 더한다. 누구나 보는 것의 id면 sharedIds에 이유를 적는다")
        assertEquals(emptySet<String>(), (covered + sharedIds.keys) - received, "이제 없는 API나 id다. attempts()나 sharedIds에서 뺀다")
    }

    /** 남의 id를 넣은 요청 하나. [ids]는 `컨트롤러.함수(id 이름)`이다. */
    class Attempt(
        private val name: String,
        val ids: List<String>,
        val asStranger: (Authentication) -> Unit,
        val asAllowed: (before: Map<String, List<String>>) -> Unit,
    ) {
        override fun toString() = name
    }

    private fun attempts(): List<Attempt> = postAttempts() + commentAttempts() + bookmarkAttempts() + otherAttempts()

    private fun postAttempts() = listOf(
        rejected<PostNotFoundException>("PostController.getPostById", "id") { postController.getPostById(privatePost, it) },
        rejected<PostNotFoundException>("PostController.recordPostView", "id") { postController.recordPostView(privatePost, it, MockHttpServletRequest()) },
        rejected<PostNotFoundException>("PostController.updateMemo", "id") { postController.updateMemo(privatePost, PostMemoUpdateRequest("메모"), it) },
        // 비공개 글만 넣으면 볼 수 있는 글인지에서 먼저 막혀, 글쓴이인지 보는 줄이 지워져도 모른다
        rejected<PostNotFoundException>("PostController.updatePost", "id", case = "비공개 글") { postController.updatePost(privatePost, PostUpdateRequest(title = "고친 제목"), it) },
        rejected<ForbiddenException>("PostController.updatePost", "id", case = "공개 글") { postController.updatePost(publicPost, PostUpdateRequest(title = "고친 제목"), it) },
        rejected<PostNotFoundException>("PostController.updateVisibility", "id", case = "비공개 글") { postController.updateVisibility(privatePost, PostVisibilityUpdateRequest(isPrivate = false), it) },
        rejected<ForbiddenException>("PostController.updateVisibility", "id", case = "공개 글") { postController.updateVisibility(publicPost, PostVisibilityUpdateRequest(isPrivate = true), it) },
        rejected<PostNotFoundException>("PostController.deletePost", "id", case = "비공개 글") { postController.deletePost(privatePost, it) },
        rejected<ForbiddenException>("PostController.deletePost", "id", case = "공개 글") { postController.deletePost(publicPost, it) },
        // 글을 저장한 뒤에 폴더를 확인하고, 거절하면 롤백이 글까지 되돌린다
        rejected<ForbiddenException>("PostController.createPost", "folderIds", undoneByRollback = true) {
            postController.createPost(UUID.randomUUID(), PostCreateRequest(url = NEW_URL, folderIds = listOf(ownerFolder)), it)
        },
        // 누가 부르든 비로그인으로 본다. 그래서 주인 대신 공개 글로 불러 제목이 나오는지 본다
        ignored(
            "PostOGController.getPostOgHtml",
            "postId",
            allowed = { assertTrue(PUBLIC_TITLE in postOGController.getPostOgHtml(publicPost.toString()).body.orEmpty(), "공개 글의 제목이 나오지 않았다") },
        ) { postOGController.getPostOgHtml(privatePost.toString()) },
    )

    private fun commentAttempts() = listOf(
        rejected<PostNotFoundException>("CommentController.getComments", "postId") { commentController.getComments(privatePost, it) },
        rejected<PostNotFoundException>("CommentController.createComment", "postId") { commentController.createComment(privatePost, UUID.randomUUID(), CreateCommentRequest("새 댓글"), it) },
        rejected<PostNotFoundException>("CommentController.createReply", "commentId") { commentController.createReply(commentOnPrivatePost, UUID.randomUUID(), CreateCommentRequest("답글"), it) },
        rejected<ForbiddenException>("CommentController.updateComment", "commentId") { commentController.updateComment(commentOnPublicPost, CreateCommentRequest("고친 댓글"), it) },
        rejected<ForbiddenException>("CommentController.deleteComment", "commentId") { commentController.deleteComment(commentOnPublicPost, it) },
        rejected<PostNotFoundException>("CommentLikeController.putCommentLike", "commentId") { commentLikeController.putCommentLike(commentOnPrivatePost, it) },
        rejected<PostNotFoundException>("CommentLikeController.deleteCommentLike", "commentId") { commentLikeController.deleteCommentLike(commentOnPrivatePost, it) },
    )

    private fun bookmarkAttempts() = listOf(
        rejected<PostNotFoundException>("InteractionController.putPostLike", "postId") { interactionController.putPostLike(privatePost, it) },
        rejected<PostNotFoundException>("InteractionController.deletePostLike", "postId") { interactionController.deletePostLike(privatePost, it) },
        rejected<PostNotFoundException>("InteractionController.putPostBookmark", "postId") { interactionController.putPostBookmark(privatePost, it) },
        rejected<PostNotFoundException>("InteractionController.addBookmarkFolder", "postId") { interactionController.addBookmarkFolder(privatePost, folderOf(it), it) },
        rejected<ForbiddenException>("InteractionController.addBookmarkFolder", "folderId") { interactionController.addBookmarkFolder(publicPost, ownerFolder, it) },
        rejected<PostNotFoundException>("InteractionController.batchAddBookmarksToFolder", "postIds") {
            interactionController.batchAddBookmarksToFolder(folderOf(it), BatchFolderBookmarksRequest(listOf(privatePost)), it)
        },
        rejected<ForbiddenException>("InteractionController.batchAddBookmarksToFolder", "folderId") {
            interactionController.batchAddBookmarksToFolder(ownerFolder, BatchFolderBookmarksRequest(listOf(publicPost)), it)
        },
        ignored("InteractionController.deletePostBookmark", "postId") { interactionController.deletePostBookmark(publicPost, it) },
        ignored("InteractionController.removeBookmarkFolder", "postId", "folderId") { interactionController.removeBookmarkFolder(publicPost, ownerFolder, true, it) },
        ignored("InteractionController.clearBookmarkFolders", "postId") { interactionController.clearBookmarkFolders(publicPost, it) },
        ignored("InteractionController.batchRemoveBookmarksFromFolder", "folderId", "postIds") {
            interactionController.batchRemoveBookmarksFromFolder(ownerFolder, BatchFolderBookmarksRequest(listOf(publicPost)), it)
        },
        ignored("InteractionController.batchDeleteBookmarks", "postIds") { interactionController.batchDeleteBookmarks(BatchDeleteBookmarksRequest(listOf(publicPost)), it) },
        rejected<ForbiddenException>("BookmarkFolderController.updateBookmarkFolder", "folderId") {
            bookmarkFolderController.updateBookmarkFolder(ownerFolder, UpdateBookmarkFolderRequest("새 이름"), it)
        },
        rejected<ForbiddenException>("BookmarkFolderController.putBookmarkFolderPin", "folderId") { bookmarkFolderController.putBookmarkFolderPin(ownerFolder, it) },
        rejected<ForbiddenException>("BookmarkFolderController.deleteBookmarkFolderPin", "folderId") { bookmarkFolderController.deleteBookmarkFolderPin(ownerFolder, it) },
        rejected<ForbiddenException>("BookmarkFolderController.deleteBookmarkFolder", "folderId") { bookmarkFolderController.deleteBookmarkFolder(ownerFolder, it) },
        rejected<ForbiddenException>("BookmarkFolderController.getBookmarkedPosts", "folderKey") {
            bookmarkFolderController.getBookmarkedPosts(ownerFolder.toString(), sort = null, search = null, cursor = null, size = 10, it)
        },
    )

    private fun otherAttempts() = listOf(
        ignored("NotificationController.markSeen", "throughId") { notificationController.markSeen(MarkNotificationsSeenRequest(ownerNotification), it) },
        ignored("NotificationController.markRead", "ids") { notificationController.markRead(MarkNotificationsReadRequest(listOf(ownerNotification)), it) },
        // 자기 글은 신고할 수 없어 주인 대신 같은 사람이 공개 글을 신고한다
        rejected<PostNotFoundException>("ReportController.report", "targetId", allowed = { report(publicPost, stranger.login()) }) { report(privatePost, it) },
        rejected<ContentNotHiddenException>("AppealController.appeal", "targetId") { appealController.appeal(AppealRequest(ModerationTarget.POST, hiddenPost, "다시 봐 주세요"), it) },
        rejected<UploadedImageNotFoundException>("ImageUploadController.complete", "uploadId") { imageUploadController.complete(ownerImage, it) },
        rejected<UploadedImageNotFoundException>("ImageUploadController.delete", "uploadId") { imageUploadController.delete(ownerImage, it) },
        ignored("FcmTokenController.deleteToken", "token") { fcmTokenController.deleteToken(it, DeleteFcmTokenRequest(OWNER_TOKEN)) },
    )

    // 누구나 보는 것의 id와 그 이유
    private val sharedIds = mapOf("CategoryController.getCategoryBySlug(slug)" to "카테고리는 주인이 없는 공통 목록이다")

    // 본문에 UUID가 아니라 글자로 받아 스스로 찾지 못하는 id. 토큰 등록(registerToken)은 일부러 뺀다 - 한 기기에서 다른 회원으로
    // 로그인하면 그 기기의 토큰이 새 회원의 것이 되어야 한다(FcmTokenRepository.upsertToken)
    private val textIds = setOf("FcmTokenController.deleteToken(token)")

    /** 남이 부르면 [E]로 거절된다. 주인이 부르면 성공한다. 주인이 할 수 없는 요청이면 [allowed]에 대신 성공해야 할 요청을 넣는다. */
    private inline fun <reified E : Exception> rejected(
        api: String,
        id: String,
        case: String? = null,
        undoneByRollback: Boolean = false,
        noinline allowed: (() -> Any?)? = null,
        noinline request: (Authentication) -> Any?,
    ) = Attempt(
        name = listOfNotNull("$api($id)", case).joinToString(" - "),
        ids = listOf("$api($id)"),
        asStranger = { member ->
            val outcome = runCatching { if (undoneByRollback) inSavepoint { request(member) } else request(member) }
            assertInstanceOf(E::class.java, outcome.exceptionOrNull(), "남의 것인데 기대한 대로 거절하지 않았다")
        },
        asAllowed = {
            assertNotNull(if (allowed == null) request(owner.login()) else allowed())
            entityManager.flush()
        },
    )

    /** 남이 불러도 200이지만 아무것도 바뀌지 않고 주인만 아는 글자도 나오지 않는다. 주인이 부르면 DB가 바뀐다. */
    private fun ignored(api: String, vararg idNames: String, allowed: (() -> Unit)? = null, request: (Authentication) -> Any?) = Attempt(
        name = "$api(${idNames.joinToString()})",
        ids = idNames.map { "$api($it)" },
        asStranger = { member -> assertFalse(SECRET in request(member).toString(), "주인만 아는 글자가 응답에 나왔다") },
        asAllowed = { before ->
            if (allowed == null) {
                assertNotNull(request(owner.login()))
                assertNotEquals(emptySet<String>(), changedTables(before), "주인이 불러도 바뀐 것이 없다 - 준비한 데이터를 확인한다")
            } else {
                allowed()
            }
        },
    )

    // 운영에서는 요청마다 롤백되지만 여기서는 테스트의 트랜잭션에 합류해 남는다. 그 요청이 쓴 것만 되돌린다
    private fun inSavepoint(request: () -> Any?): Any? {
        jdbc.execute("SAVEPOINT before_request")

        return try {
            request()
        } finally {
            entityManager.clear()
            jdbc.execute("ROLLBACK TO SAVEPOINT before_request")
        }
    }

    private fun rowsByTable(): Map<String, List<String>> = strings("SELECT tablename FROM pg_tables WHERE schemaname = 'public'")
        .associateWith { strings("SELECT t::text FROM public.\"$it\" t ORDER BY 1") }

    private fun strings(sql: String): List<String> = jdbc.queryForList(sql, String::class.java).filterNotNull()

    private fun changedTables(before: Map<String, List<String>>): Set<String> {
        entityManager.flush()

        return rowsByTable().filter { (table, rows) -> rows != before[table] }.keys
    }

    private fun isAdmin(controller: Class<*>, method: Method): Boolean = pathsOf(controller, method).all { it.startsWith("/admin") || it.startsWith("/auth/admin") }

    /** 이 API가 받는 id. 경로 변수는 모두, 쿼리와 본문의 칸은 UUID(목록 포함)만 센다. 재전송을 가리는 Idempotency-Key는 헤더라 빠진다. */
    private fun idsOf(controller: Class<*>, method: Method): List<String> {
        val parameters = method.kotlinFunction?.parameters.orEmpty().filter { it.kind == KParameter.Kind.VALUE && it.findAnnotation<RequestHeader>() == null }

        return parameters.flatMap { parameter ->
            val fields = if (parameter.hasAnnotation<RequestBody>()) parameter.type.jvmErasure.memberProperties.map { it.name to it.returnType } else emptyList()
            val direct = parameter.name.takeIf { parameter.hasAnnotation<PathVariable>() || holdsId(parameter.type) }
            val names = listOfNotNull(direct) + fields.filter { (name, type) -> holdsId(type) || "${controller.simpleName}.${method.name}($name)" in textIds }.map { it.first }

            names.map { "${controller.simpleName}.${method.name}($it)" }
        }
    }

    private fun holdsId(type: KType): Boolean = type.classifier == UUID::class || (type.classifier as? KClass<*>)?.let { Collection::class.java.isAssignableFrom(it.java) } == true && type.arguments.any { it.type?.classifier == UUID::class }

    private fun UUID.login(): Authentication = UsernamePasswordAuthenticationToken(toString(), null, emptyList())

    private fun folderOf(member: Authentication): UUID = if (member.name == owner.toString()) ownerFolder else strangerFolder

    private fun report(post: UUID, member: Authentication) = reportController.report(ReportRequest(ModerationTarget.POST, post, ReportReason.SPAM), member)

    private fun insertFolder(id: UUID, member: UUID) {
        jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, ?)", id, member, SECRET)
    }

    private fun insertNotification(id: UUID, recipient: UUID) {
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (?, ?, 'COMMENT', ?, ?, now())",
            id,
            recipient,
            publicPost,
            commentOnPublicPost,
        )
    }

    private companion object {
        const val SECRET = "주인만 아는 글자"
        const val PUBLIC_TITLE = "모두 보는 제목"
        const val NEW_URL = "https://example.com/new"
        const val OWNER_TOKEN = "owner-token"
    }
}
