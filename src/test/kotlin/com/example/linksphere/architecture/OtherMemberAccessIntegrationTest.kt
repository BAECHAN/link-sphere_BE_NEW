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
import com.example.linksphere.domain.member.MemberController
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
import com.example.linksphere.domain.moderation.insertReport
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
import com.example.linksphere.support.BASE_PACKAGE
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
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import java.lang.reflect.Method
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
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
 * 회원이 남의 것을 읽거나 바꿀 수 없는지 실제 Postgres로 본다. 로그인했는지만 보고 그 회원의 것인지는 보지 않는 API를 막는다.
 *
 * - id를 받는 API([attempts]): 남의 id를 넣어, 거절되거나 아무것도 바뀌지 않는지 본다(docs/plans/2027-01-02-other-member-access-test.md).
 * - id를 받지 않는 조회 API([listings]): 남이 무엇을 더해도 내 응답이 그대로인지 본다(docs/plans/2027-01-02-other-member-list-test.md).
 *
 * 회원 API를 새로 만들면 둘 중 하나에 한 줄을 더한다. 빠뜨리면 "모두 표에 있다" 테스트가 실패한다. 관리자 API(`/admin`, `/auth/admin`)는
 * 남의 것을 다루는 것이 일이라 뺀다 - 권한 표시는 ControllerSignatureRulesTest가 본다.
 *
 * 스스로 찾는 id는 경로 변수, UUID, 이름이 Id나 Ids로 끝나는 글자다. 이름으로 알 수 없는 글자 id는 [textIds]에 손으로 적는다. 글자 안에 든
 * id(댓글의 이미지 주소)와, id 없이 내 것 전체를 바꾸는 API(모든 기기에서 로그아웃 등)는 보지 않는다.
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
    MemberController::class,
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

    @Autowired private lateinit var memberController: MemberController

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
        jdbc.update("INSERT INTO post_reactions (user_id, post_id) VALUES (?, ?)", owner, publicPost)
        jdbc.update("INSERT INTO comment_reactions (user_id, comment_id) VALUES (?, ?)", owner, commentOnPublicPost)

        // 남의 알림을 기준으로 내 알림까지 확인한 것으로 바뀌는지도 보려면, 부르는 사람에게도 그보다 늦지 않은 알림이 있어야 한다
        val notifiedAt = Instant.now()
        insertNotification(ownerNotification, owner, publicPost, commentOnPublicPost, notifiedAt)
        insertNotification(UUID.randomUUID(), stranger, publicPost, commentOnPublicPost, notifiedAt)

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

    @ParameterizedTest(name = "{0}")
    @MethodSource("listings")
    fun `남이 무엇을 더해도 내 조회 결과는 그대로다`(listing: Listing) {
        // 다음 쪽까지 읽히게 두 회원 모두 두 개씩 준비한다
        listOf(stranger, owner).forEach { member -> listOf(3L, 4L).forEach { addPrivateThings(member, hoursAgo = it) } }
        val mine = listing.read(stranger.login())
        val theirs = listing.read(owner.login())

        listing.othersAct()
        entityManager.clear()

        assertEquals(mine, listing.read(stranger.login()), "남이 더한 것이 내 응답에 섞였다 - 그 회원의 것만 읽는 조건이 빠졌다")
        // 더한 것이 누구에게도 보이지 않으면 위의 비교는 늘 통과한다
        assertNotEquals(theirs, listing.read(owner.login()), "더한 본인에게도 보이지 않는다 - 준비한 데이터를 확인한다")
    }

    @Test
    fun `id 없이 조회하는 회원 API는 모두 표에 있다`() {
        val reads = endpoints().filter { (controller, method) -> !isAdmin(controller, method) && AnnotatedElementUtils.hasAnnotation(method, GetMapping::class.java) }
        val withoutId = reads.filter { (controller, method) -> idsOf(controller, method).isEmpty() }.map(::nameOf).toSet()
        val covered = listings().map { it.api }.toSet()

        assertTrue(withoutId.isNotEmpty(), "id 없이 조회하는 API를 하나도 찾지 못했다 - 찾는 방법을 확인한다")
        assertEquals(emptySet<String>(), withoutId - covered - sharedReads.keys, "listings()에 더한다. 내 것을 주는 API가 아니면 sharedReads에 이유를 적는다")
        assertEquals(emptySet<String>(), covered + sharedReads.keys - reads.map(::nameOf).toSet(), "이제 없는 API다. listings()나 sharedReads에서 뺀다")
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

    /** id 없이 내 것을 읽는 요청 하나. [api]는 `컨트롤러.함수`다. */
    class Listing(
        val api: String,
        private val case: String?,
        val othersAct: () -> Unit,
        val read: (Authentication) -> Any?,
    ) {
        override fun toString() = listOfNotNull(api, case).joinToString(" - ")
    }

    /** 글이나 댓글의 id. 표를 만들 때는 아직 데이터가 없어 부를 때 읽는다. */
    private class Target(val onPrivatePost: () -> UUID, val onPublicPost: () -> UUID)

    private val post = Target({ privatePost }, { publicPost })
    private val comment = Target({ commentOnPrivatePost }, { commentOnPublicPost })

    private fun attempts(): List<Attempt> = postAttempts() + commentAttempts() + bookmarkAttempts() + otherAttempts()

    private fun postAttempts() = listOf(
        visibleOnly("PostController.getPostById", "id") { id, member -> postController.getPostById(id, member) },
        visibleOnly("PostController.recordPostView", "id") { id, member -> postController.recordPostView(id, member, MockHttpServletRequest()) },
        visibleOnly("PostController.updateMemo", "id") { id, member -> postController.updateMemo(id, PostMemoUpdateRequest("메모"), member) },
        *authorOnly("PostController.updatePost", "id") { id, member -> postController.updatePost(id, PostUpdateRequest(title = "고친 제목"), member) },
        *authorOnly("PostController.updateVisibility", "id") { id, member -> postController.updateVisibility(id, PostVisibilityUpdateRequest(isPrivate = id == publicPost), member) },
        *authorOnly("PostController.deletePost", "id") { id, member -> postController.deletePost(id, member) },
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
        visibleOnly("CommentController.getComments", "postId") { id, member -> commentController.getComments(id, member) },
        visibleOnly("CommentController.createComment", "postId") { id, member -> commentController.createComment(id, UUID.randomUUID(), CreateCommentRequest("새 댓글"), member) },
        visibleOnly("CommentController.createReply", "commentId", comment) { id, member -> commentController.createReply(id, UUID.randomUUID(), CreateCommentRequest("답글"), member) },
        rejected<ForbiddenException>("CommentController.updateComment", "commentId") { commentController.updateComment(commentOnPublicPost, CreateCommentRequest("고친 댓글"), it) },
        rejected<ForbiddenException>("CommentController.deleteComment", "commentId") { commentController.deleteComment(commentOnPublicPost, it) },
        visibleOnly("CommentLikeController.putCommentLike", "commentId", comment) { id, member -> commentLikeController.putCommentLike(id, member) },
        visibleOnly("CommentLikeController.deleteCommentLike", "commentId", comment) { id, member -> commentLikeController.deleteCommentLike(id, member) },
        ignored("CommentLikeController.deleteCommentLike", "commentId", case = "공개 글") { commentLikeController.deleteCommentLike(commentOnPublicPost, it) },
    )

    private fun bookmarkAttempts() = listOf(
        visibleOnly("InteractionController.putPostLike", "postId") { id, member -> interactionController.putPostLike(id, member) },
        visibleOnly("InteractionController.deletePostLike", "postId") { id, member -> interactionController.deletePostLike(id, member) },
        ignored("InteractionController.deletePostLike", "postId", case = "공개 글") { interactionController.deletePostLike(publicPost, it) },
        visibleOnly("InteractionController.putPostBookmark", "postId") { id, member -> interactionController.putPostBookmark(id, member) },
        visibleOnly("InteractionController.addBookmarkFolder", "postId") { id, member -> interactionController.addBookmarkFolder(id, folderOf(member), member) },
        rejected<ForbiddenException>("InteractionController.addBookmarkFolder", "folderId") { interactionController.addBookmarkFolder(publicPost, ownerFolder, it) },
        visibleOnly("InteractionController.batchAddBookmarksToFolder", "postIds") { id, member ->
            interactionController.batchAddBookmarksToFolder(folderOf(member), BatchFolderBookmarksRequest(listOf(id)), member)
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
        // 자기 글은 신고할 수 없다
        visibleOnly("ReportController.report", "targetId", authorCanToo = false) { id, member ->
            reportController.report(ReportRequest(ModerationTarget.POST, id, ReportReason.SPAM), member)
        },
        rejected<ContentNotHiddenException>("AppealController.appeal", "targetId") { appealController.appeal(AppealRequest(ModerationTarget.POST, hiddenPost, "다시 봐 주세요"), it) },
        rejected<UploadedImageNotFoundException>("ImageUploadController.complete", "uploadId") { imageUploadController.complete(ownerImage, it) },
        rejected<UploadedImageNotFoundException>("ImageUploadController.delete", "uploadId") { imageUploadController.delete(ownerImage, it) },
        ignored("FcmTokenController.deleteToken", "token") { fcmTokenController.deleteToken(it, DeleteFcmTokenRequest(OWNER_TOKEN)) },
    )

    private fun listings() = listOf(
        feed("전체"),
        feed("검색", search = "글자"),
        feed("내 글만", filter = "isMyPosts", othersAct = ::addOwnerThingsOnPublicPosts),
        feed("비공개 글만", filter = "isPrivate"),
        feed("북마크한 글만", filter = "isBookmarked", othersAct = ::addOwnerThingsOnPublicPosts),
        feed("좋아요한 글만", filter = "isLiked", othersAct = ::addOwnerThingsOnPublicPosts),
        unchanged("BookmarkFolderController.getBookmarkFolders") { bookmarkFolderController.getBookmarkFolders(it).data },
        bookmarks("all"),
        bookmarks("uncategorized"),
        unchanged("NotificationController.getNotifications", othersAct = ::addOwnerThingsOnPublicPosts) { member ->
            allPages { cursor -> notificationController.getNotifications(cursor, 1, member).data.let { it to it.nextCursor } }
        },
        unchanged("NotificationController.getSummary", othersAct = ::addOwnerThingsOnPublicPosts) { notificationController.getSummary(it).data },
        unchanged("CommentController.getMyComments", othersAct = ::addOwnerThingsOnPublicPosts) { member ->
            allPages { cursor -> commentController.getMyComments(cursor, 1, member).data.let { it to it.nextCursor } }
        },
        unchanged("ReportController.getPendingReports") { reportController.getPendingReports(it).data },
        unchanged("AppealController.getAppeals") { appealController.getAppeals(it).data },
        unchanged("MemberController.getAccount") { memberController.getAccount(it).data },
    )

    private fun feed(case: String, search: String? = null, filter: String? = null, othersAct: () -> Unit = ::addOwnerThings) = unchanged("PostController.getAllPosts", case, othersAct) { member ->
        allPages { cursor ->
            postController.getAllPosts(category = null, search, filter, nickname = null, author = null, cursor, size = 1, member, MockHttpServletRequest()).data.let { it to it.nextCursor }
        }
    }

    private fun bookmarks(folderKey: String) = unchanged("BookmarkFolderController.getBookmarkedPosts", folderKey, ::addOwnerThingsOnPublicPosts) { member ->
        allPages { cursor -> bookmarkFolderController.getBookmarkedPosts(folderKey, sort = null, search = null, cursor, size = 1, member).data.let { it to it.nextCursor } }
    }

    // id 없이 조회하지만 내 것을 주지 않는 API와 그 이유
    private val sharedReads = mapOf(
        "CategoryController.getAllCategories" to "카테고리는 주인이 없는 공통 목록이다",
        "LinkPreviewController.previewLink" to "바깥 페이지의 정보다",
        "AuthController.checkEmailAvailability" to "가입할 수 있는 이메일인지 누구에게나 답한다",
        "MemberController.checkNicknameAvailability" to "쓸 수 있는 닉네임인지 누구에게나 답한다",
    )

    // 누구나 보는 것의 id와 그 이유
    private val sharedIds = mapOf("CategoryController.getCategoryBySlug(slug)" to "카테고리는 주인이 없는 공통 목록이다")

    // 글자로 받고 이름도 Id로 끝나지 않아 스스로 찾지 못하는 id. 토큰 등록(registerToken)은 일부러 뺀다 - 한 기기에서 다른 회원으로
    // 로그인하면 그 기기의 토큰이 새 회원의 것이 되어야 한다(FcmTokenRepository.upsertToken)
    private val textIds = setOf("FcmTokenController.deleteToken(token)")

    /** 글쓴이만 하는 요청. 남이 부르면 비공개 글은 없는 글로, 공개 글은 권한이 없다고 거절된다. */
    private fun authorOnly(api: String, id: String, request: (UUID, Authentication) -> Any?) = arrayOf(
        rejectedWith(PostNotFoundException::class, api, id, case = "비공개 글") { request(privatePost, it) },
        rejectedWith(ForbiddenException::class, api, id, case = "공개 글") { request(publicPost, it) },
    )

    /** 글을 볼 수 있으면 누구나 하는 요청. 남이 부르면 비공개 글은 없는 글로 거절되고 공개 글은 성공한다. 글쓴이는 비공개 글에도 성공한다. */
    private fun visibleOnly(api: String, id: String, target: Target = post, authorCanToo: Boolean = true, request: (UUID, Authentication) -> Any?) = rejectedWith(
        PostNotFoundException::class,
        api,
        id,
        allowed = {
            if (authorCanToo) {
                assertNotNull(request(target.onPrivatePost(), owner.login()))
            }

            request(target.onPublicPost(), stranger.login())
        },
    ) { request(target.onPrivatePost(), it) }

    /** 남이 부르면 [E]로 거절된다. 주인이 부르면 성공한다. */
    private inline fun <reified E : Exception> rejected(api: String, id: String, undoneByRollback: Boolean = false, noinline request: (Authentication) -> Any?): Attempt {
        // 비공개 글만 넣으면 볼 수 있는 글인지에서 먼저 막혀, 글쓴이인지 보는 줄이 없어도 모른다
        require(E::class != PostNotFoundException::class) { "$api: 글쓴이만 하는 요청이면 authorOnly, 볼 수 있으면 누구나 하는 요청이면 visibleOnly를 쓴다" }

        return rejectedWith(E::class, api, id, undoneByRollback = undoneByRollback, request = request)
    }

    /** [allowed]는 거절되지 않아야 하는 요청이다. 없으면 주인이 같은 요청을 부른다. */
    private fun rejectedWith(
        expected: KClass<out Exception>,
        api: String,
        id: String,
        case: String? = null,
        undoneByRollback: Boolean = false,
        allowed: (() -> Any?)? = null,
        request: (Authentication) -> Any?,
    ) = Attempt(
        name = listOfNotNull("$api($id)", case).joinToString(" - "),
        ids = listOf("$api($id)"),
        asStranger = { member ->
            val outcome = runCatching { if (undoneByRollback) inSavepoint { request(member) } else request(member) }
            assertInstanceOf(expected.java, outcome.exceptionOrNull(), "남의 것인데 기대한 대로 거절하지 않았다")
        },
        asAllowed = {
            assertNotNull(if (allowed == null) request(owner.login()) else allowed())
            entityManager.flush()
        },
    )

    /** 남이 불러도 200이지만 아무것도 바뀌지 않고 주인만 아는 글자도 나오지 않는다. 주인이 부르면 DB가 바뀐다. */
    private fun ignored(api: String, vararg idNames: String, case: String? = null, allowed: (() -> Unit)? = null, request: (Authentication) -> Any?) = Attempt(
        name = listOfNotNull("$api(${idNames.joinToString()})", case).joinToString(" - "),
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

    private fun unchanged(api: String, case: String? = null, othersAct: () -> Unit = ::addOwnerThings, read: (Authentication) -> Any?) = Listing(api, case, othersAct, read)

    /** 첫 쪽과 다음 쪽의 쿼리가 달라 끝까지 이어 읽는다. [read]는 그 쪽과 다음 쪽의 cursor를 준다. */
    private fun allPages(read: (cursor: String?) -> Pair<Any, String?>): List<Any> {
        val pages = generateSequence(read(null)) { (_, next) -> next?.let(read) }.take(MAX_PAGES).map { it.first }.toList()
        assertTrue(pages.size in 2 until MAX_PAGES, "다음 쪽을 읽지 않았거나 끝나지 않는다(${pages.size}쪽)")

        return pages
    }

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

    private fun nameOf(endpoint: Pair<Class<*>, Method>): String = "${endpoint.first.simpleName}.${endpoint.second.name}"

    /** 이 API가 받는 id. 경로 변수는 모두, 쿼리와 본문의 칸은 [isId]인 것만 센다. 재전송을 가리는 Idempotency-Key는 헤더라 빠진다. */
    private fun idsOf(controller: Class<*>, method: Method): List<String> {
        val api = nameOf(controller to method)
        val parameters = method.kotlinFunction?.parameters.orEmpty().filter { it.kind == KParameter.Kind.VALUE && it.findAnnotation<RequestHeader>() == null }

        return parameters.flatMap { parameter ->
            val name = parameter.name.orEmpty()
            val fields = if (parameter.hasAnnotation<RequestBody>()) fieldsOf(parameter.type) else emptyList()
            val direct = listOf(name).filter { parameter.hasAnnotation<PathVariable>() || isId(name, parameter.type) }

            (direct + fields.filter { (field, type) -> isId(field, type) || "$api($field)" in textIds }.map { it.first }).map { "$api($it)" }
        }
    }

    /** 본문의 칸. 우리가 만든 객체가 겹쳐 있으면 그 안의 칸까지 `바깥.안`으로 준다. */
    private fun fieldsOf(type: KType, prefix: String = "", outer: Set<KClass<*>> = emptySet()): List<Pair<String, KType>> {
        val kClass = elementOf(type).jvmErasure

        if (kClass.qualifiedName?.startsWith(BASE_PACKAGE) != true || kClass.java.isEnum || kClass in outer) {
            return emptyList()
        }

        return kClass.memberProperties.flatMap { listOf(prefix + it.name to it.returnType) + fieldsOf(it.returnType, "$prefix${it.name}.", outer + kClass) }
    }

    private fun isId(name: String, type: KType): Boolean = when (elementOf(type).classifier) {
        UUID::class -> true
        String::class -> name.endsWith("Id") || name.endsWith("Ids")
        else -> false
    }

    // 목록이면 담은 것의 타입
    private fun elementOf(type: KType): KType = type.takeIf { Collection::class.java.isAssignableFrom(it.jvmErasure.java) }?.arguments?.firstOrNull()?.type ?: type

    private fun UUID.login(): Authentication = UsernamePasswordAuthenticationToken(toString(), null, emptyList())

    private fun folderOf(member: Authentication): UUID = if (member.name == owner.toString()) ownerFolder else strangerFolder

    /** 이 회원만 보는 것을 하나씩 더한다. */
    private fun addPrivateThings(member: UUID, hoursAgo: Long) {
        val at = Instant.now().minus(Duration.ofHours(hoursAgo))
        val (post, hidden) = List(2) { jdbc.insertPost(member, title = SECRET, isPrivate = true) }
        jdbc.update("UPDATE posts SET hidden_reason = 'SPAM' WHERE id = ?", hidden)
        listOf(post, hidden).forEach { setCreatedAt("posts", it, at) }
        jdbc.update(
            "INSERT INTO content_hides (id, target_type, target_id, author_id, reason, created_at) VALUES (gen_random_uuid(), 'POST', ?, ?, 'SPAM', ?)",
            hidden,
            member,
            Timestamp.from(at),
        )

        addActivity(post, member, at)
        insertFolder(UUID.randomUUID(), member, name = "$SECRET $hoursAgo")
        jdbc.insertReport(ModerationTarget.POST, post, reporter = member, author = member, createdAt = at)
    }

    // 부르는 회원의 것(3·4시간 전)보다 새것과 오래된 것을 모두 넣는다. 한쪽만 넣으면 첫 쪽이나 다음 쪽 가운데 하나에서만 섞이는 것을 놓친다
    private fun addOwnerThings() {
        listOf(0L, 9L).forEach { addPrivateThings(owner, hoursAgo = it) }
        jdbc.update("INSERT INTO post_memos (user_id, post_id, content) VALUES (?, ?, ?)", owner, publicPost, SECRET)
        jdbc.update("UPDATE members SET email = ? WHERE id = ?", "changed@example.com", owner)
    }

    // 글과 그 글의 북마크·좋아요·댓글·알림은 볼 수 없는 글이면 따로 거른다. 비공개 글로 넣으면 거기서 빠져, 누구의 것인지 보는 조건이 없어도 모른다
    private fun addOwnerThingsOnPublicPosts() {
        listOf(0L, 9L).forEach { hoursAgo ->
            val at = Instant.now().minus(Duration.ofHours(hoursAgo))
            val post = jdbc.insertPost(owner, title = PUBLIC_TITLE)
            setCreatedAt("posts", post, at)
            addActivity(post, owner, at)
        }
    }

    /** 이 회원이 글에 좋아요·북마크·댓글을 남기고 알림을 받는다. */
    private fun addActivity(post: UUID, member: UUID, at: Instant) {
        jdbc.update("INSERT INTO post_reactions (user_id, post_id) VALUES (?, ?)", member, post)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, ?)", member, post, Timestamp.from(at))

        val comment = jdbc.insertComment(post, member, content = SECRET)
        setCreatedAt("comments", comment, at)
        insertNotification(UUID.randomUUID(), member, post, comment, at)
    }

    private fun setCreatedAt(table: String, id: UUID, at: Instant) {
        jdbc.update("UPDATE $table SET created_at = ? WHERE id = ?", Timestamp.from(at), id)
    }

    private fun insertFolder(id: UUID, member: UUID, name: String = SECRET) {
        jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, ?)", id, member, name)
    }

    private fun insertNotification(id: UUID, recipient: UUID, post: UUID, comment: UUID, at: Instant) {
        jdbc.update(
            "INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (?, ?, 'COMMENT', ?, ?, ?)",
            id,
            recipient,
            post,
            comment,
            Timestamp.from(at),
        )
    }

    private companion object {
        const val SECRET = "주인만 아는 글자"
        const val PUBLIC_TITLE = "모두 보는 제목"
        const val NEW_URL = "https://example.com/new"
        const val OWNER_TOKEN = "owner-token"
        const val MAX_PAGES = 50
    }
}
