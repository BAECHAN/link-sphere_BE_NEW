package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.interaction.BookmarkFolderItemRepository
import com.example.linksphere.domain.interaction.BookmarkFolderRepository
import com.example.linksphere.domain.interaction.BookmarkRepository
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.interaction.PostReactionRepository
import com.example.linksphere.domain.interaction.TableBookmarkFolder
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.KeysetSlice
import com.example.linksphere.global.common.Paging
import com.example.linksphere.global.exception.BookmarkFolderNotFoundException
import com.example.linksphere.global.exception.DuplicatePostException
import com.example.linksphere.global.exception.EmailNotVerifiedException
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.InvalidUrlException
import com.example.linksphere.global.exception.LoginRequiredException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Limit
import java.time.Duration
import java.time.Instant
import java.util.Optional
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class PostServiceTest {

    @Mock private lateinit var postRepository: PostRepository

    @Mock private lateinit var categoryService: CategoryService

    @Mock private lateinit var bookmarkRepository: BookmarkRepository

    @Mock private lateinit var bookmarkFolderItemRepository: BookmarkFolderItemRepository

    @Mock private lateinit var bookmarkFolderRepository: BookmarkFolderRepository

    @Mock private lateinit var postViewRepository: PostViewRepository

    @Mock private lateinit var postResponseAssembler: PostResponseAssembler

    @Mock private lateinit var eventPublisher: ApplicationEventPublisher

    @Mock private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @Mock private lateinit var safeUrlValidator: SafeUrlValidator

    @Mock private lateinit var geminiClient: GeminiClient

    @Mock private lateinit var memberService: MemberService

    @Mock private lateinit var linkPreviewService: LinkPreviewService

    @Mock private lateinit var advisoryLock: AdvisoryLock

    @Mock private lateinit var rateLimitService: RateLimitService

    @Mock private lateinit var postReactionRepository: PostReactionRepository

    @Mock private lateinit var postMemoRepository: PostMemoRepository

    @Mock private lateinit var postAIAnalysisLogRepository: PostAIAnalysisLogRepository

    private lateinit var postService: PostService

    // 글 등록 때의 북마크 저장은 interaction의 PostInteractionAdapter가 맡는다. 실제 구현에 mock 저장소를 물려 "어느 폴더를
    // 확인하고 무엇을 저장하는가"를 예전과 같은 단언으로 본다
    @BeforeEach
    fun setUp() {
        val postInteractionPort = PostInteractionAdapter(bookmarkRepository, bookmarkFolderItemRepository, bookmarkFolderRepository, postReactionRepository)
        postService =
            PostService(
                postRepository = postRepository,
                categoryService = categoryService,
                postInteractionPort = postInteractionPort,
                postViewRepository = postViewRepository,
                postResponseAssembler = postResponseAssembler,
                // 지우는 순서도 실제 구현에 mock 저장소를 물려 예전과 같은 단언으로 본다
                postDeleteFlow = PostDeleteFlow(postRepository, eventPublisher),
                urlMetadataExtractor = urlMetadataExtractor,
                safeUrlValidator = safeUrlValidator,
                // 검색 흐름은 실제 PostSearchFlow에 mock GeminiClient를 물려 임베딩·자판 보정을 예전과 같은 단언으로 본다
                postSearchFlow = PostSearchFlow(geminiClient),
                memberService = memberService,
                linkPreviewService = linkPreviewService,
                // 등록·수정의 저장 규칙도 실제 구현에 mock 저장소를 물려 예전과 같은 단언으로 본다
                postWriteProcessor = PostWriteProcessor(postRepository, categoryService, postInteractionPort, postResponseAssembler, eventPublisher, advisoryLock, PostMemoService(postMemoRepository, PostLookupService(postRepository)), PostAIAnalysisLogService(postAIAnalysisLogRepository)),
                rateLimitService = rateLimitService,
            )
    }

    private fun privatePost(postId: UUID, ownerId: UUID) = TablePost(
        id = postId,
        userId = ownerId,
        url = "https://example.com",
        title = "제목",
        isPrivate = true,
    )

    // toResponse는 이제 PostResponseAssembler 소관이라, PostService 테스트에서는
    // "무엇을 받아 그대로 반환하는지"만 확인하면 된다 - 값 자체를 만드는 로직(작성자·북마크
    // 집계 등)의 정확성은 PostResponseAssemblerTest가 검증한다.
    private fun stubAssemblerResponse(postId: UUID, isBookmarked: Boolean = false, bookmarkFolderIds: List<UUID> = emptyList()): PostResponse {
        val response = PostResponse(
            id = postId,
            url = "https://example.com",
            title = "제목",
            description = null,
            tags = emptyList(),
            categories = emptyList(),
            ogImage = null,
            ogImageThumbnail = null,
            aiSummary = null,
            createdAt = null,
            aiStatus = AIStatus.NONE,
            isPrivate = false,
            stats = PostStats(viewCount = 0, likeCount = 0, commentCount = 0, bookmarkCount = if (isBookmarked) 1 else 0),
            userInteractions = PostUserInteractions(isLiked = false, isBookmarked = isBookmarked, bookmarkFolderIds = bookmarkFolderIds),
            author = UserSummary(id = UUID.randomUUID(), nickname = "user", image = null),
        )
        // toResponse(post: TablePost, ...)는 커스텀 Kotlin 메서드라 non-null 파라미터에
        // any()의 실제 반환값(null)을 그대로 넘기면 NPE가 난다 - anyUuid()와 같은 이유의 우회.
        `when`(postResponseAssembler.toResponse(anyUuid(), anyUuid())).thenReturn(response)
        return response
    }

    @Test
    fun `getPostById returns post when owner views their own private post`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = privatePost(postId, ownerId)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        stubAssemblerResponse(postId)

        val result = postService.getPostById(postId, ownerId)

        assertEquals(postId, result.id)
    }

    @Test
    fun `getPostById throws PostNotFoundException when another user views a private post`() {
        val ownerId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = privatePost(postId, ownerId)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        assertThrows(PostNotFoundException::class.java) {
            postService.getPostById(postId, otherUserId)
        }
        verifyNoInteractions(postResponseAssembler)
    }

    @Test
    fun `getPostById throws PostNotFoundException when anonymous user views a private post`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = privatePost(postId, ownerId)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        assertThrows(PostNotFoundException::class.java) {
            postService.getPostById(postId, null)
        }
        verifyNoInteractions(postResponseAssembler)
    }

    @Test
    fun `getPostById 는 조회수와 post_views 를 바꾸지 않는다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        stubAssemblerResponse(postId)

        postService.getPostById(postId, ownerId)

        verify(postRepository, never()).incrementViewCount(anyUuid())
        verifyNoInteractions(postViewRepository)
    }

    // 조회자 키·한도·창은 값을 그대로 적어 stub한다 - 서비스가 다른 값으로 부르면 strict stub이 테스트를 실패시킨다
    @Test
    fun `recordView 는 이번 창에서 처음 본 회원이면 조회수를 올리고 올린 뒤 값을 돌려준다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(rateLimitService.tryConsume("post-view:$postId:member:$ownerId", 1, Duration.ofHours(24))).thenReturn(true)
        `when`(postRepository.findViewCountById(postId)).thenReturn(8)

        val record = postService.recordView(postId, ownerId, "203.0.113.7")

        assertEquals(PostViewRecordResponse(viewCount = 8), record)
        verify(postRepository).incrementViewCount(postId)
        verify(postViewRepository).upsertView(ownerId, postId)
    }

    @Test
    fun `recordView 는 이번 창에서 이미 센 회원이면 조회수는 그대로 두고 post_views 만 upsert 한다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(rateLimitService.tryConsume("post-view:$postId:member:$ownerId", 1, Duration.ofHours(24))).thenReturn(false)
        `when`(postRepository.findViewCountById(postId)).thenReturn(7)

        val record = postService.recordView(postId, ownerId, "203.0.113.7")

        assertEquals(PostViewRecordResponse(viewCount = 7), record)
        verify(postRepository, never()).incrementViewCount(anyUuid())
        verify(postViewRepository).upsertView(ownerId, postId)
    }

    @Test
    fun `recordView 는 비로그인이면 IP로 조회자를 가려 세고 post_views 를 건드리지 않는다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(rateLimitService.tryConsume("post-view:$postId:ip:203.0.113.7", 1, Duration.ofHours(24))).thenReturn(true)
        `when`(postRepository.findViewCountById(postId)).thenReturn(8)

        postService.recordView(postId, null, "203.0.113.7")

        verify(postRepository).incrementViewCount(postId)
        verifyNoInteractions(postViewRepository)
    }

    // RateLimitService는 키가 null이면 통과시킨다 - IP 헤더가 없는 요청은 지금처럼 매번 센다
    @Test
    fun `recordView 는 비로그인이고 IP도 모르면 조회자 키 없이 센다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(rateLimitService.tryConsume(null, 1, Duration.ofHours(24))).thenReturn(true)
        `when`(postRepository.findViewCountById(postId)).thenReturn(8)

        postService.recordView(postId, null, null)

        verify(postRepository).incrementViewCount(postId)
        verifyNoInteractions(postViewRepository)
    }

    @Test
    fun `recordView 는 남의 비공개 글이면 PostNotFoundException 이고 기록하지 않는다`() {
        val ownerId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val postId = UUID.randomUUID()

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(privatePost(postId, ownerId)))

        assertThrows(PostNotFoundException::class.java) {
            postService.recordView(postId, otherUserId, "203.0.113.7")
        }
        verify(postRepository, never()).incrementViewCount(anyUuid())
        verifyNoInteractions(postViewRepository, rateLimitService)
    }

    @Test
    fun `getPostById 는 조회한 post 와 currentUserId 를 그대로 assembler 에 위임한다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        stubAssemblerResponse(postId)

        postService.getPostById(postId, ownerId)

        verify(postResponseAssembler).toResponse(post, ownerId)
    }

    @Test
    fun `deletePost 는 곧 지운다고 알린 뒤 게시글을 삭제한다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        postService.deletePost(postId, ownerId)

        // 듣는 쪽(comment)이 댓글 이미지 URL을 읽으려면 글이 아직 있어야 한다 - 알림이 삭제보다 먼저다
        val order = inOrder(eventPublisher, postRepository)
        order.verify(eventPublisher).publishEvent(PostDeletingEvent(postId))
        order.verify(postRepository).delete(post)
    }

    // 403으로 답하면 없는 글(404)과 달라, 비공개 글이 있다는 것이 드러난다
    @Test
    fun `남의 비공개 글을 고치거나 지우려 하면 없는 글과 똑같이 답하고 아무것도 바꾸지 않는다`() {
        val postId = UUID.randomUUID()
        val missingId = UUID.randomUUID()
        val post = privatePost(postId, ownerId = UUID.randomUUID())
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findById(missingId)).thenReturn(Optional.empty())

        listOf(postId, missingId).forEach { id ->
            ownerOnlyRequests(id, userId = UUID.randomUUID()).forEach { (name, request) ->
                assertThrows(PostNotFoundException::class.java, { request() }, name)
            }
        }

        assertTrue(post.isPrivate)
        verify(postRepository, never()).save(post)
        verify(postRepository, never()).delete(post)
        verifyNoInteractions(rateLimitService, eventPublisher)
    }

    @Test
    fun `남의 공개 글을 고치거나 지우려 하면 권한이 없다고 답한다`() {
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = UUID.randomUUID(), url = "https://example.com", title = "남의 글", isPrivate = false)
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        ownerOnlyRequests(postId, userId = UUID.randomUUID()).forEach { (name, request) ->
            assertThrows(ForbiddenException::class.java, { request() }, name)
        }

        verify(postRepository, never()).delete(post)
    }

    // 글쓴이만 할 수 있는 요청. 이름 → 그 요청
    private fun ownerOnlyRequests(postId: UUID, userId: UUID): Map<String, () -> Unit> = mapOf(
        "수정" to { postService.updatePost(postId, userId, PostUpdateRequest(url = "https://new.example.com")) },
        "공개 범위 변경" to { postService.updatePostVisibility(postId, userId, PostVisibilityUpdateRequest(isPrivate = false)) },
        "삭제" to { postService.deletePost(postId, userId) },
    )

    // Kotlin에서 선언된 insertIgnoreConflict(userId: UUID, ...)는 파라미터가 non-null이라
    // ArgumentMatchers.any()의 실제 반환값(null)을 그대로 verify에 넘기면 NPE가 난다 —
    // OrphanImageCleanupRunnerTest.anyCollection()과 동일한 우회.
    private fun <T> anyUuid(): T {
        ArgumentMatchers.any<T>()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    // 크롤링을 항상 성공 취급(pageContent = null)해 AI 이벤트 발행 경로를 건드리지 않는다 —
    // 아래 등록+북마크 테스트들의 관심사가 아니므로 고정값으로 단순화.
    private fun stubMetadataExtraction(url: String) {
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "제목", description = null, ogImage = null, tags = emptyList(), pageContent = null),
        )
    }

    // 잠금·시간 창이 실제로 겹친 요청을 막는지는 PostIdempotencyIntegrationTest가 Postgres로 본다
    @Test
    fun `키 없는 봇 경로는 잠금과 시간 창을 건너뛴다`() {
        val userId = UUID.randomUUID()
        val url = "https://example.com/post"
        stubMetadataExtraction(url)
        stubAssemblerResponse(UUID.randomUUID())
        `when`(postRepository.save(anyUuid<TablePost>())).thenReturn(TablePost(id = UUID.randomUUID(), userId = userId, url = url, title = "제목"))

        postService.createPost(userId, PostCreateRequest(url = url))

        verifyNoInteractions(advisoryLock)
        verify(postRepository, never()).existsByUserIdAndUrlAndCreatedAtAfter(anyUuid(), anyUuid(), anyUuid())
    }

    @Test
    fun `createPost는 다른 키로 1시간 안에 같은 URL을 등록하면 크롤링 전에 DuplicatePostException을 던진다`() {
        val userId = UUID.randomUUID()
        val url = "https://example.com/post"
        `when`(postRepository.existsByUserIdAndUrlAndCreatedAtAfter(anyUuid(), anyUuid(), anyUuid())).thenReturn(true)

        assertThrows(DuplicatePostException::class.java) {
            postService.createPost(userId, PostCreateRequest(url = url), idempotencyKey = UUID.randomUUID())
        }

        verify(advisoryLock).lockForTransaction("post-create:$userId:$url")
        verifyNoInteractions(urlMetadataExtractor)
    }

    @Test
    fun `createPost는 잠금을 기다리는 동안 같은 키의 글이 생겼으면 그 글을 돌려주고 시간 창을 보지 않는다`() {
        val userId = UUID.randomUUID()
        val key = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/post"
        val response = stubAssemblerResponse(postId)
        `when`(postRepository.findByUserIdAndIdempotencyKey(userId, key))
            .thenReturn(TablePost(id = postId, userId = userId, url = url, title = "제목", idempotencyKey = key))

        val result = postService.createPost(userId, PostCreateRequest(url = url), idempotencyKey = key)

        assertEquals(response, result)
        verify(postRepository, never()).existsByUserIdAndUrlAndCreatedAtAfter(anyUuid(), anyUuid(), anyUuid())
        verify(postRepository, never()).save(anyUuid<TablePost>())
        verifyNoInteractions(urlMetadataExtractor)
    }

    @Test
    fun `createPost는 이메일 미인증 회원이면 크롤링 전에 EmailNotVerifiedException을 던진다`() {
        val userId = UUID.randomUUID()
        val url = "https://example.com/unverified"
        doThrow(EmailNotVerifiedException("Email verification required")).`when`(memberService).requireEmailVerified(userId, "create a post")

        assertThrows(EmailNotVerifiedException::class.java) {
            postService.createPost(userId, PostCreateRequest(url = url))
        }

        verifyNoInteractions(urlMetadataExtractor)
    }

    @Test
    fun `크롤링에 실패해도 fallbackContent가 있으면 PENDING으로 저장하고 AI 이벤트를 발행한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/fallback"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)

        // stubMetadataExtraction이 이미 pageContent = null(크롤링 실패 상황)을 반환한다 - 이 테스트의
        // 관심사가 바로 그 상황에서 fallbackContent가 대신 쓰이는지이므로 그대로 재사용한다.
        stubMetadataExtraction(url)
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.createPost(userId, PostCreateRequest(url = url), fallbackContent = "RSS 본문")

        assertEquals(AIStatus.PENDING, savedPostCaptor.value.aiStatus)
        val eventCaptor = ArgumentCaptor.forClass(PostContentCrawledEvent::class.java)
        verify(eventPublisher).publishEvent(eventCaptor.capture())
        assertEquals("RSS 본문", eventCaptor.value.content)
        assertEquals(postId, eventCaptor.value.postId)
        assertEquals(url, eventCaptor.value.url)
    }

    @Test
    fun `fallbackContent 없이 등록하는 사람 경로는 크롤링 실패 시 NONE 그대로다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/human-crawl-fail"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)

        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata("제목", null, null, emptyList(), null, contentFailure = PageContentFailure.SITE_BLOCKED),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.createPost(userId, PostCreateRequest(url = url))

        assertEquals(AIStatus.NONE, savedPostCaptor.value.aiStatus)
        assertEquals(AIStatusReason.SITE_BLOCKED, savedPostCaptor.value.aiStatusReason)
        verify(eventPublisher, never()).publishEvent(any())
    }

    @Test
    fun `folderIds 를 지정하지 않고 등록하면 북마크를 생성하지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/no-bookmark"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.createPost(userId, PostCreateRequest(url = url))

        verify(bookmarkRepository, never()).insertIgnoreConflict(anyUuid(), anyUuid())
        verify(bookmarkFolderItemRepository, never()).insertIgnoreConflict(anyUuid(), anyUuid(), anyUuid())
        verify(bookmarkFolderRepository, never()).findAllById(any())
    }

    @Test
    fun `folderIds 를 지정해 등록하면 북마크와 폴더 소속을 함께 생성한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val folderId1 = UUID.randomUUID()
        val folderId2 = UUID.randomUUID()
        val url = "https://example.com/with-folders"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)
        val folder1 = TableBookmarkFolder(id = folderId1, userId = userId, name = "폴더1")
        val folder2 = TableBookmarkFolder(id = folderId2, userId = userId, name = "폴더2")

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        `when`(bookmarkFolderRepository.findAllById(listOf(folderId1, folderId2)))
            .thenReturn(listOf(folder1, folder2))
        stubAssemblerResponse(postId, isBookmarked = true, bookmarkFolderIds = listOf(folderId1, folderId2))

        val result =
            postService.createPost(userId, PostCreateRequest(url = url, folderIds = listOf(folderId1, folderId2)))

        // 북마크 insert는 네이티브 쿼리라 글 행이 먼저 DB에 나가야 한다 - flush가 폴더 확인·북마크 저장보다 앞이다
        val order = inOrder(postRepository, bookmarkFolderRepository, bookmarkRepository)
        order.verify(postRepository).flush()
        order.verify(bookmarkFolderRepository).findAllById(listOf(folderId1, folderId2))
        order.verify(bookmarkRepository).insertIgnoreConflict(userId, postId)
        verify(bookmarkFolderItemRepository).insertIgnoreConflict(userId, postId, folderId1)
        verify(bookmarkFolderItemRepository).insertIgnoreConflict(userId, postId, folderId2)
        assertEquals(true, result.userInteractions.isBookmarked)
        assertEquals(listOf(folderId1, folderId2), result.userInteractions.bookmarkFolderIds)
    }

    @Test
    fun `bookmark 플래그만 true 면 폴더 소속 없이 미분류 북마크만 생성한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/uncategorized"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        stubAssemblerResponse(postId, isBookmarked = true)

        postService.createPost(userId, PostCreateRequest(url = url, bookmark = true))

        verify(bookmarkRepository).insertIgnoreConflict(userId, postId)
        verify(bookmarkFolderItemRepository, never()).insertIgnoreConflict(anyUuid(), anyUuid(), anyUuid())
        verify(bookmarkFolderRepository, never()).findAllById(any())
    }

    @Test
    fun `남의 폴더로 등록하면 ForbiddenException 이 발생하고 북마크가 생성되지 않는다`() {
        val userId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val url = "https://example.com/forbidden-folder"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)
        val foreignFolder = TableBookmarkFolder(id = folderId, userId = otherUserId, name = "남의 폴더")

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        `when`(bookmarkFolderRepository.findAllById(listOf(folderId))).thenReturn(listOf(foreignFolder))

        assertThrows(ForbiddenException::class.java) {
            postService.createPost(userId, PostCreateRequest(url = url, folderIds = listOf(folderId)))
        }

        verify(bookmarkRepository, never()).insertIgnoreConflict(anyUuid(), anyUuid())
    }

    @Test
    fun `존재하지 않는 폴더로 등록하면 BookmarkFolderNotFoundException 이 발생한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val url = "https://example.com/missing-folder"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        `when`(bookmarkFolderRepository.findAllById(listOf(folderId))).thenReturn(emptyList())

        assertThrows(BookmarkFolderNotFoundException::class.java) {
            postService.createPost(userId, PostCreateRequest(url = url, folderIds = listOf(folderId)))
        }

        verify(bookmarkRepository, never()).insertIgnoreConflict(anyUuid(), anyUuid())
    }

    @Test
    fun `중복된 folderId 는 한 번만 소속시킨다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val url = "https://example.com/duplicate-folder"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "제목", isPrivate = false)
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "폴더")

        stubMetadataExtraction(url)
        `when`(postRepository.save(any())).thenReturn(savedPost)
        `when`(bookmarkFolderRepository.findAllById(listOf(folderId))).thenReturn(listOf(folder))
        stubAssemblerResponse(postId, isBookmarked = true, bookmarkFolderIds = listOf(folderId))

        postService.createPost(userId, PostCreateRequest(url = url, folderIds = listOf(folderId, folderId)))

        verify(bookmarkFolderRepository).findAllById(listOf(folderId))
        verify(bookmarkFolderItemRepository, times(1)).insertIgnoreConflict(userId, postId, folderId)
    }

    @Test
    fun `updatePost 는 제목을 비우면 URL이 그대로여도 재크롤링해 제목을 다시 채운다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://youtu.be/abc"
        val post = TablePost(id = postId, userId = userId, url = url, title = "- YouTube", isPrivate = false)
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "실제 영상 제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "실제 영상 제목", description = null, ogImage = null, tags = emptyList(), pageContent = null),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        assertEquals("실제 영상 제목", savedPostCaptor.value.title)
        verify(urlMetadataExtractor).extract(url)
        // URL은 그대로이므로 등록 시점에 이미 통과한 값을 다시 검증하지 않는다.
        verifyNoInteractions(safeUrlValidator)
    }

    @Test
    fun `updatePost 는 재수집 제목이 빈약하면 기존 제목을 그대로 둔다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://youtu.be/abc"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 좋은 제목", isPrivate = false)
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "기존 좋은 제목", isPrivate = false)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "- YouTube", description = null, ogImage = null, tags = emptyList(), pageContent = null),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        assertEquals("기존 좋은 제목", savedPostCaptor.value.title)
    }

    @Test
    @ExtendWith(OutputCaptureExtension::class)
    fun `updatePost 는 재수집한 제목을 로그에 남기지 않는다`(output: CapturedOutput) {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://youtu.be/abc"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 좋은 제목", isPrivate = true)

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "- YouTube", description = null, ogImage = null, tags = emptyList(), pageContent = null),
        )
        `when`(postRepository.save(post)).thenReturn(post)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        assertTrue(output.all.contains("titleLength: 9"), output.all)
        assertFalse(output.all.contains("- YouTube"), output.all)
    }

    @Test
    fun `updatePost 는 제목만 비운 재수집에서 기존 설명·태그·AI 요약을 덮지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val post = TablePost(
            id = postId,
            userId = userId,
            url = url,
            title = "기존 제목",
            description = "기존 설명",
            tags = listOf("기존태그"),
            ogImage = "기존 이미지",
            aiSummary = "기존 요약",
            aiStatus = AIStatus.COMPLETED,
            isPrivate = false,
        )
        val savedPost = post

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(
                title = "새 제목",
                description = "새 설명",
                ogImage = "새 이미지",
                tags = listOf("새태그"),
                pageContent = null,
            ),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        assertEquals("새 제목", savedPostCaptor.value.title)
        assertEquals("기존 설명", savedPostCaptor.value.description)
        assertEquals(listOf("기존태그"), savedPostCaptor.value.tags)
        assertEquals("기존 이미지", savedPostCaptor.value.ogImage)
        assertEquals("기존 요약", savedPostCaptor.value.aiSummary)
        assertEquals(AIStatus.COMPLETED, savedPostCaptor.value.aiStatus)
    }

    @Test
    fun `updatePost 는 제목만 비운 재수집의 AI 이벤트에 기존 태그를 그대로 넘긴다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val post = TablePost(
            id = postId,
            userId = userId,
            url = url,
            title = "기존 제목",
            tags = listOf("기존태그1", "기존태그2"),
            isPrivate = false,
        )
        val savedPost = post

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(
                title = "새 제목",
                description = null,
                ogImage = null,
                // 크롤링 태그는 호스트 하나뿐이다 - 그대로 넘기면 기존 AI 태그가 사라진다(회귀 방지).
                tags = listOf("example.com"),
                pageContent = "본문",
            ),
        )
        `when`(postRepository.save(any())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        val eventCaptor = ArgumentCaptor.forClass(PostContentCrawledEvent::class.java)
        verify(eventPublisher).publishEvent(eventCaptor.capture())
        assertEquals(listOf("기존태그1", "기존태그2"), eventCaptor.value.existingTags)
        assertEquals("새 제목", eventCaptor.value.title)
        assertEquals(url, eventCaptor.value.url)
    }

    @Test
    fun `updatePost 는 URL을 바꾸면 메타데이터를 통째로 덮고 aiSummary 를 리셋한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val oldUrl = "https://old.example.com"
        val newUrl = "https://new.example.com"
        val post = TablePost(
            id = postId,
            userId = userId,
            url = oldUrl,
            title = "기존 제목",
            description = "기존 설명",
            tags = listOf("기존태그"),
            ogImage = "기존 이미지",
            aiSummary = "기존 요약",
            aiStatus = AIStatus.COMPLETED,
            isPrivate = false,
        )
        val savedPost = post

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(newUrl)).thenReturn(
            UrlMetadata(
                title = "새 링크 제목",
                description = "새 링크 설명",
                ogImage = "새 링크 이미지",
                tags = listOf("new.example.com"),
                pageContent = null,
            ),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl))

        verify(safeUrlValidator).validate(newUrl)
        assertEquals(newUrl, savedPostCaptor.value.url)
        assertEquals("새 링크 제목", savedPostCaptor.value.title)
        assertEquals("새 링크 설명", savedPostCaptor.value.description)
        assertEquals(listOf("new.example.com"), savedPostCaptor.value.tags)
        assertEquals("새 링크 이미지", savedPostCaptor.value.ogImage)
        assertEquals(null, savedPostCaptor.value.aiSummary)
        assertEquals(AIStatus.NONE, savedPostCaptor.value.aiStatus)
    }

    // 화면은 바꾼 칸만 보낸다. 없는 칸이 공개(false)나 빈 목록으로 읽히면 안 보낸 값이 덮인다
    @ParameterizedTest
    @ValueSource(strings = ["{}", """{"url":null,"title":null,"categoryIds":null,"isPrivate":null}"""])
    fun `수정 요청에 없거나 null인 칸은 모두 null로 읽힌다`(body: String) {
        val request = tools.jackson.module.kotlin.jacksonObjectMapper().readValue(body, PostUpdateRequest::class.java)

        assertEquals(listOf(null, null, null, null), listOf(request.url, request.title, request.categoryIds, request.isPrivate))
    }

    @Test
    fun `updatePost 는 제목을 직접 입력하면 재크롤링하지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 제목", isPrivate = false)
        val savedPost = post

        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = "사용자가 직접 쓴 제목"))

        assertEquals("사용자가 직접 쓴 제목", savedPostCaptor.value.title)
        verify(urlMetadataExtractor, never()).extract(ArgumentMatchers.anyString())
    }

    // 링크를 바꾸거나 제목을 비우면 크롤링과 AI 분석이 다시 돌아 등록만큼 비싸다(docs/TRAFFIC-MANAGEMENT.md §7-1)
    @ParameterizedTest
    @CsvSource("https://new.example.com,", ",''")
    fun `updatePost는 링크를 다시 읽을 때 회원당 1시간 20번을 넘으면 크롤링하지 않는다`(newUrl: String?, newTitle: String?) {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = userId, url = "https://old.example.com", title = "기존 제목", isPrivate = false)
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        doThrow(RateLimitExceededException("Too many requests, please try again later"))
            .`when`(rateLimitService).consume("post-recrawl:member:$userId", 20, Duration.ofHours(1))

        assertThrows(RateLimitExceededException::class.java) {
            postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl, title = newTitle))
        }

        verifyNoInteractions(urlMetadataExtractor)
        verify(postRepository, never()).findByIdForUpdate(postId)
    }

    @Test
    fun `updatePost는 링크를 다시 읽지 않는 수정은 세지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 제목", isPrivate = false)
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(postRepository.save(anyUuid<TablePost>())).thenReturn(post)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(url = url, title = "새 제목", isPrivate = true))

        verifyNoInteractions(rateLimitService)
    }

    @Test
    fun `updatePost는 남의 글이면 한도를 쓰지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = UUID.randomUUID(), url = "https://old.example.com", title = "남의 글", isPrivate = false)
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        assertThrows(ForbiddenException::class.java) {
            postService.updatePost(postId, userId, PostUpdateRequest(url = "https://new.example.com"))
        }

        verifyNoInteractions(rateLimitService)
    }

    // ── 피드 카드용 og 이미지 사본(OGThumbnailService가 커밋 뒤 이벤트를 듣는다) ──────────────

    @Test
    fun `createPost는 og 이미지가 있으면 커밋 뒤 사본을 만들도록 알린다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/og"
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "제목", description = null, ogImage = "https://example.com/og.png", tags = emptyList(), pageContent = null),
        )
        `when`(postRepository.save(anyUuid<TablePost>())).thenAnswer { invocation ->
            val post = invocation.arguments[0] as TablePost
            TablePost(id = postId, userId = post.userId, url = post.url, title = post.title, ogImage = post.ogImage)
        }
        stubAssemblerResponse(postId)

        postService.createPost(userId, PostCreateRequest(url = url))

        verify(eventPublisher).publishEvent(PostOGImageChangedEvent(postId, previousOGImage = null, ogImage = "https://example.com/og.png"))
    }

    @Test
    fun `updatePost는 URL을 바꿔 og 이미지가 달라지면 같은 트랜잭션에서 사본 주소를 비우고 옛 사본 정리를 알린다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val newUrl = "https://new.example.com"
        val post =
            TablePost(
                id = postId,
                userId = userId,
                url = "https://old.example.com",
                title = "기존 제목",
                ogImage = "https://old.example.com/og.png",
                ogImageThumbnail = "https://linksphere.click/og-thumbnails/old.jpg",
            )
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(newUrl)).thenReturn(
            UrlMetadata(title = "새 제목", description = null, ogImage = "https://new.example.com/og.png", tags = emptyList(), pageContent = null),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(post)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(url = newUrl))

        verify(postRepository).clearOGImageThumbnail(postId)
        // 응답을 만드는 엔티티도 옛 사본 주소를 들고 있지 않는다
        assertNull(savedPostCaptor.value.ogImageThumbnail)
        verify(eventPublisher).publishEvent(
            PostOGImageChangedEvent(postId, previousOGImage = "https://old.example.com/og.png", ogImage = "https://new.example.com/og.png"),
        )
    }

    @Test
    fun `updatePost는 비어 있던 og 이미지를 채우면 사본을 만들도록 알린다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 제목")
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "새 제목", description = null, ogImage = "https://example.com/og.png", tags = emptyList(), pageContent = null),
        )
        `when`(postRepository.save(anyUuid<TablePost>())).thenReturn(post)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        verify(postRepository).clearOGImageThumbnail(postId)
        verify(eventPublisher).publishEvent(PostOGImageChangedEvent(postId, previousOGImage = null, ogImage = "https://example.com/og.png"))
    }

    @Test
    fun `updatePost는 og 이미지가 그대로면 사본 주소를 건드리지 않는다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/a"
        val thumbnail = "https://linksphere.click/og-thumbnails/a.jpg"
        val post = TablePost(id = postId, userId = userId, url = url, title = "기존 제목", ogImage = "https://example.com/og.png", ogImageThumbnail = thumbnail)
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
        // 제목만 비운 재수집은 빈 칸만 채운다 - 다른 og 이미지가 와도 기존 값을 그대로 둔다
        `when`(urlMetadataExtractor.extract(url)).thenReturn(
            UrlMetadata(title = "새 제목", description = null, ogImage = "https://example.com/other.png", tags = emptyList(), pageContent = null),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(post)
        stubAssemblerResponse(postId)

        postService.updatePost(postId, userId, PostUpdateRequest(title = ""))

        verify(postRepository, never()).clearOGImageThumbnail(anyUuid())
        verify(eventPublisher, never()).publishEvent(ArgumentMatchers.any(PostOGImageChangedEvent::class.java))
        assertEquals(thumbnail, savedPostCaptor.value.ogImageThumbnail)
    }

    @Test
    fun `deletePost는 og 이미지가 있던 글이면 커밋 뒤 사본을 지우도록 알린다`() {
        val ownerId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val post = TablePost(id = postId, userId = ownerId, url = "https://example.com", title = "제목", ogImage = "https://example.com/og.png")
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))

        postService.deletePost(postId, ownerId)

        verify(eventPublisher).publishEvent(PostOGImageChangedEvent(postId, previousOGImage = "https://example.com/og.png", ogImage = null))
    }

    // ── cursor 목록 ──────────────────────────────────────

    private val relevanceKeys = listOf<Comparable<*>>(80000L, Instant.parse("2026-11-05T12:00:00.123456Z"), UUID.randomUUID())

    private fun relevanceCursor(semantic: Boolean, corrected: Boolean? = null) = CursorCodec.encode(PostListSort.RELEVANCE.name, relevanceKeys, semantic, corrected)

    private fun relevanceState(cursor: String?) = CursorCodec.decode(cursor!!, PostListSort.RELEVANCE.name, PostListSort.RELEVANCE.keyTypes)

    private fun searchPost() = TablePost(id = UUID.randomUUID(), userId = UUID.randomUUID(), url = "https://example.com", title = "제목")

    @Test
    fun `getPostsByCursor는 검색 첫 쪽에서 의미 검색 여부를 cursor에 담고 건수를 센다`() {
        val embedding = floatArrayOf(1f)
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(embedding)
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spring", queryEmbedding = embedding), PostListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys, 5L))

        val result = postService.getPostsByCursor(null, "spring", null, null, null, 10, null)

        assertEquals(relevanceKeys, relevanceState(result.nextCursor).keys)
        assertEquals(true, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getPostsByCursor는 의미 검색으로 시작한 다음 쪽에서 임베딩을 다시 받고 건수는 세지 않는다`() {
        val embedding = floatArrayOf(1f)
        var consumed = 0
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(embedding)
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spring", queryEmbedding = embedding), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys))

        val result =
            postService.getPostsByCursor(null, "spring", null, null, relevanceCursor(semantic = true), 10, null) {
                consumed++
                true
            }

        assertEquals(1, consumed)
        assertEquals(true, relevanceState(result.nextCursor).semantic)
    }

    // 키워드로 시작한 뒤 의미 점수가 켜지면 키워드 점수 기준의 cursor와 맞지 않아 글을 놓친다(docs/PAGINATION.md)
    @Test
    fun `getPostsByCursor는 키워드로 시작한 뒤쪽에서 임베딩과 호출 한도를 쓰지 않는다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spring"), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys))

        val result =
            postService.getPostsByCursor(null, "spring", null, null, relevanceCursor(semantic = false), 10, null) {
                throw AssertionError("호출 한도를 쓰면 안 된다")
            }

        verifyNoInteractions(geminiClient)
        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getPostsByCursor는 호출 한도를 넘으면 키워드로 내려가 뒤쪽도 그대로 유지한다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spring"), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys))

        val result = postService.getPostsByCursor(null, "spring", null, null, relevanceCursor(semantic = true), 10, null) { false }

        verifyNoInteractions(geminiClient)
        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getPostsByCursor는 뒤쪽에서 임베딩이 실패하면 키워드로 내려가 뒤쪽도 그대로 유지한다`() {
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(null)
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spring"), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys))

        val result = postService.getPostsByCursor(null, "spring", null, null, relevanceCursor(semantic = true), 10, null)

        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getPostsByCursor는 첫 쪽이 비면 자판 보정으로 재검색하고 cursor에 표시한다`() {
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spdlqj"))).thenReturn(null)
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spdlqj"), PostListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(emptyList(), null, 0L))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "네이버"), PostListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys, 1L))

        val result = postService.getPostsByCursor(null, "spdlqj", null, null, null, 10, null)

        assertEquals("네이버", result.correctedSearch)
        assertEquals(true, relevanceState(result.nextCursor).corrected)
        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getPostsByCursor는 보정으로 시작한 뒤쪽을 보정어로 읽고 응답에 보정어를 유지한다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "네이버"), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys))

        val result = postService.getPostsByCursor(null, "spdlqj", null, null, relevanceCursor(semantic = false, corrected = true), 10, null)

        verifyNoInteractions(geminiClient)
        assertEquals("네이버", result.correctedSearch)
        assertEquals(true, relevanceState(result.nextCursor).corrected)
    }

    // 예전에는 쪽마다 totalElements == 0으로 판정했다. 건수를 세지 않으니 빈 마지막 쪽을 0건 검색으로 오인하면 안 된다.
    @Test
    fun `getPostsByCursor는 뒤쪽이 비어도 자판 보정을 시도하지 않는다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, search = "spdlqj"), PostListSort.RELEVANCE, relevanceKeys, 10))
            .thenReturn(KeysetSlice(emptyList()))

        val result = postService.getPostsByCursor(null, "spdlqj", null, null, relevanceCursor(semantic = false), 10, null)

        assertNull(result.correctedSearch)
        assertNull(result.nextCursor)
    }

    @Test
    fun `getPostsByCursor는 검색이 아니면 임베딩과 호출 한도를 쓰지 않고 마지막 쪽이면 cursor가 없다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(listOf(searchPost())))

        val result =
            postService.getPostsByCursor(null, null, null, null, null, 10, null) {
                throw AssertionError("호출 한도를 쓰면 안 된다")
            }

        verifyNoInteractions(geminiClient)
        assertNull(result.nextCursor)
    }

    @Test
    fun `getPostsByCursor는 잘못된 cursor를 호출 한도를 쓰기 전에 거절한다`() {
        val latestCursor = CursorCodec.encode(PostListSort.LATEST.name, listOf(Instant.parse("2026-11-05T12:00:00Z"), UUID.randomUUID()))

        listOf("not-a-cursor", latestCursor).forEach { cursor ->
            assertThrows(InvalidInputException::class.java) {
                postService.getPostsByCursor(null, "spring", null, null, cursor, 10, null) {
                    throw AssertionError("호출 한도를 쓰면 안 된다")
                }
            }
        }
    }

    @Test
    fun `getPostsByCursor는 size를 최대 페이지 크기로 자른다`() {
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null), PostListSort.LATEST, null, Paging.MAX_PAGE_SIZE))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, null, null, null, 100_000, null)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = null), PostListSort.LATEST, null, Paging.MAX_PAGE_SIZE)
    }

    @Test
    fun `createPost는 10분 안에 미리 본 링크면 크롤링하지 않고 미리보기 결과로 저장한다`() {
        val userId = UUID.randomUUID()
        val postId = UUID.randomUUID()
        val url = "https://example.com/previewed"
        val savedPost = TablePost(id = postId, userId = userId, url = url, title = "미리 본 제목", isPrivate = false)

        `when`(linkPreviewService.findFresh(url)).thenReturn(
            UrlMetadata(title = "미리 본 제목", description = "설명", ogImage = "https://example.com/og.png", tags = listOf("example.com"), pageContent = null),
        )
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(savedPost)
        stubAssemblerResponse(postId)

        postService.createPost(userId, PostCreateRequest(url = url))

        assertEquals("미리 본 제목", savedPostCaptor.value.title)
        assertEquals("https://example.com/og.png", savedPostCaptor.value.ogImage)
        verifyNoInteractions(urlMetadataExtractor)
    }

    // 직접 쓴 제목과 유튜브 제목을 나중에 가리려고 받은 제목을 따로 남긴다(PostVideoRefreshService)
    @ParameterizedTest
    @CsvSource(
        "https://youtu.be/dQw4w9WgXcQ, 유튜브 제목",
        "https://www.youtube.com/@handle, ",
        "https://example.com/a, ",
    )
    fun `createPost는 유튜브 영상이면 제목을 직접 써도 받은 제목과 시각을 남긴다`(url: String, videoTitle: String?) {
        `when`(linkPreviewService.findFresh(url)).thenReturn(metadataOf("유튜브 제목"))
        val savedPostCaptor = ArgumentCaptor.forClass(TablePost::class.java)
        val postId = UUID.randomUUID()
        `when`(postRepository.save(savedPostCaptor.capture())).thenReturn(TablePost(id = postId, userId = UUID.randomUUID(), url = url, title = "내 제목"))
        stubAssemblerResponse(postId)

        postService.createPost(UUID.randomUUID(), PostCreateRequest(url = url, title = "내 제목"))

        val saved = savedPostCaptor.value
        assertEquals("내 제목", saved.title)
        assertEquals(videoTitle, saved.videoTitle)
        assertEquals(videoTitle != null, saved.videoCheckedAt != null)
    }

    @ParameterizedTest
    @CsvSource("https://youtu.be/aaaaaaaaaaa, 새 제목", "https://example.com/a, ")
    fun `updatePost는 링크를 바꾸면 새 링크 기준으로 받은 제목을 남기거나 비운다`(newUrl: String, videoTitle: String?) {
        val post = youtubePost(title = "옛 제목", videoTitle = "옛 제목")
        stubUpdate(post)
        `when`(urlMetadataExtractor.extract(newUrl)).thenReturn(metadataOf("새 제목"))

        postService.updatePost(post.id!!, post.userId, PostUpdateRequest(url = newUrl))

        assertEquals(videoTitle, post.videoTitle)
        assertEquals(videoTitle != null, post.videoCheckedAt != null)
    }

    @Test
    fun `updatePost는 제목을 비워 다시 읽으면 받은 제목도 맞추고 직접 쓰면 그대로 둔다`() {
        val post = youtubePost(title = "내 제목", videoTitle = "옛 제목")
        stubUpdate(post)
        `when`(urlMetadataExtractor.extract(post.url)).thenReturn(metadataOf("새 제목"))

        postService.updatePost(post.id!!, post.userId, PostUpdateRequest(title = "다른 내 제목"))
        assertEquals("다른 내 제목" to "옛 제목", post.title to post.videoTitle)

        postService.updatePost(post.id!!, post.userId, PostUpdateRequest(title = ""))
        assertEquals("새 제목" to "새 제목", post.title to post.videoTitle)
    }

    private fun metadataOf(title: String) = UrlMetadata(title = title, description = null, ogImage = null, tags = emptyList(), pageContent = null)

    private fun youtubePost(title: String, videoTitle: String) = TablePost(id = UUID.randomUUID(), userId = UUID.randomUUID(), url = "https://youtu.be/dQw4w9WgXcQ", title = title, videoTitle = videoTitle)

    private fun stubUpdate(post: TablePost) {
        `when`(postRepository.findById(post.id!!)).thenReturn(Optional.of(post))
        `when`(postRepository.findByIdForUpdate(post.id!!)).thenReturn(post)
        `when`(postRepository.save(post)).thenReturn(post)
        stubAssemblerResponse(post.id!!)
    }

    @Test
    fun `previewLink는 이메일 미인증 회원이면 URL 검증·크롤링 전에 EmailNotVerifiedException을 던진다`() {
        val userId = UUID.randomUUID()
        doThrow(EmailNotVerifiedException("Email verification required")).`when`(memberService).requireEmailVerified(userId, "preview a link")

        assertThrows(EmailNotVerifiedException::class.java) {
            postService.previewLink(userId, "https://example.com/unverified")
        }

        verifyNoInteractions(safeUrlValidator, linkPreviewService)
    }

    @Test
    fun `previewLink는 앞뒤 공백을 뗀 URL을 검증한 뒤 캐시에서 가져와 응답으로 옮긴다`() {
        val userId = UUID.randomUUID()
        val url = "https://example.com/preview"
        `when`(linkPreviewService.get(url)).thenReturn(
            UrlMetadata(title = "제목", description = "설명", ogImage = "https://example.com/og.png", tags = listOf("example.com"), pageContent = "본문"),
        )

        val response = postService.previewLink(userId, "  $url \n")

        assertEquals(LinkPreviewResponse(url = url, title = "제목", description = "설명", ogImage = "https://example.com/og.png"), response)
        val order = inOrder(safeUrlValidator, linkPreviewService)
        order.verify(safeUrlValidator).validate(url)
        order.verify(linkPreviewService).get(url)
    }

    @Test
    fun `previewLink는 URL 검증에 실패하면 캐시·크롤링을 건드리지 않는다`() {
        val userId = UUID.randomUUID()
        val url = "http://169.254.169.254/latest"
        doThrow(InvalidUrlException(ErrorCode.URL_NOT_ALLOWED, "blocked")).`when`(safeUrlValidator).validate(url)

        assertThrows(InvalidUrlException::class.java) { postService.previewLink(userId, url) }

        verifyNoInteractions(linkPreviewService)
    }

    // 닉네임·봇 필터는 member에 id를 물어 저장소에 id 집합으로 넘긴다 - 모르는 filter 값은 무시한다
    @Test
    fun `getPostsByCursor는 닉네임과 봇 제외 필터를 회원 id 집합으로 바꿔 저장소에 넘긴다`() {
        val authorId = UUID.randomUUID()
        val botId = UUID.randomUUID()
        // 비로그인으로 보내도 되는 값만 쓴다 - 로그인 전용 값(isLiked 등)은 비로그인이면 저장소에 닿기 전에 거절된다
        `when`(memberService.findIdsByNicknameContaining("Kim")).thenReturn(setOf(authorId))
        `when`(memberService.findBotIds()).thenReturn(setOf(botId))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, authorIds = setOf(authorId), excludedAuthorIds = setOf(botId)), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, " unknownFilter, excludeBots ,", "Kim", null, 10, null)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = null, authorIds = setOf(authorId), excludedAuthorIds = setOf(botId)), PostListSort.LATEST, null, 10)
    }

    // 검색 흐름을 PostSearchFlow로 옮긴 뒤에도 순서는 같다 - 임베딩 호출 한도를 먼저 쓰고 그다음 필터의 id를 묻는다
    @Test
    fun `getPostsByCursor는 검색어 임베딩을 필터의 id 조회보다 먼저 부른다`() {
        val botId = UUID.randomUUID()
        val embedding = floatArrayOf(1f)
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(embedding)
        `when`(memberService.findBotIds()).thenReturn(setOf(botId))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, excludedAuthorIds = setOf(botId), search = "spring", queryEmbedding = embedding), PostListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(listOf(searchPost()), relevanceKeys, 1L))

        postService.getPostsByCursor(null, "spring", "excludeBots", null, null, 10, null)

        val order = inOrder(geminiClient, memberService)
        order.verify(geminiClient).embedQuery(PostEmbeddingText.query("spring"))
        order.verify(memberService).findBotIds()
    }

    // isBookmarked·isLiked는 interaction에 글 id를 물어 저장소에 id 집합으로 넘긴다(같은 계획 PR-9b). 둘 다 걸면 둘 다 한 글만 남는다
    @Test
    fun `getPostsByCursor는 북마크와 좋아요 필터를 글 id 집합으로 바꿔 저장소에 넘긴다`() {
        val userId = UUID.randomUUID()
        val both = UUID.randomUUID()
        val bookmarkedOnly = UUID.randomUUID()
        val likedOnly = UUID.randomUUID()
        `when`(bookmarkRepository.findPostIdsByUserId(userId)).thenReturn(listOf(both, bookmarkedOnly))
        `when`(postReactionRepository.findRecentPostIdsByUserId(userId, Limit.of(10_001))).thenReturn(listOf(likedOnly, both))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, postIds = setOf(both, bookmarkedOnly)), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, postIds = setOf(both)), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, "isBookmarked", null, null, 10, userId)
        postService.getPostsByCursor(null, null, "isBookmarked,isLiked", null, null, 10, userId)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = userId, postIds = setOf(both, bookmarkedOnly)), PostListSort.LATEST, null, 10)
        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = userId, postIds = setOf(both)), PostListSort.LATEST, null, 10)
    }

    // 좋아요는 한도보다 하나 더 읽어 넘쳤는지 안다. 넘쳤으면 최근 10,000개만 저장소에 넘기고 응답에 그 수를 싣는다
    @Test
    fun `getPostsByCursor는 좋아요가 10,000개를 넘으면 최근 10,000개만 넘기고 likedFilterLimit을 싣는다`() {
        val userId = UUID.randomUUID()
        val recentFirst = List(10_001) { UUID.randomUUID() }
        val kept = recentFirst.take(10_000).toSet()
        `when`(postReactionRepository.findRecentPostIdsByUserId(userId, Limit.of(10_001))).thenReturn(recentFirst, recentFirst.take(10_000))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, postIds = kept), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        val truncated = postService.getPostsByCursor(null, null, "isLiked", null, null, 10, userId)
        val exact = postService.getPostsByCursor(null, null, "isLiked", null, null, 10, userId)

        assertEquals(10_000, truncated.likedFilterLimit)
        assertEquals(null, exact.likedFilterLimit)
        verify(postRepository, times(2)).findPostsAfter(PostListQuery(currentUserId = userId, postIds = kept), PostListSort.LATEST, null, 10)
    }

    // 북마크한 글이 없으면 빈 집합을 넘긴다(결과 없음). null(거르지 않음)로 바꾸면 전체 글이 나온다
    @Test
    fun `getPostsByCursor는 북마크한 글이 없으면 저장소에 빈 id 집합을 넘긴다`() {
        val userId = UUID.randomUUID()
        `when`(bookmarkRepository.findPostIdsByUserId(userId)).thenReturn(emptyList())
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, postIds = emptySet()), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, "isBookmarked", null, null, 10, userId)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = userId, postIds = emptySet()), PostListSort.LATEST, null, 10)
    }

    // id가 경고 기준(10,000)을 넘어도 로그만 남기고 줄이지 않는다 - 잘라 내면 북마크가 많은 회원의 결과에서 글이 빠진다
    @Test
    fun `getPostsByCursor는 북마크한 글이 경고 기준보다 많아도 id 집합을 줄이지 않고 넘긴다`() {
        val userId = UUID.randomUUID()
        val bookmarked = List(10_001) { UUID.randomUUID() }
        `when`(bookmarkRepository.findPostIdsByUserId(userId)).thenReturn(bookmarked)
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, postIds = bookmarked.toSet()), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, "isBookmarked", null, null, 10, userId)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = userId, postIds = bookmarked.toSet()), PostListSort.LATEST, null, 10)
    }

    // 비로그인의 isBookmarked·isLiked는 조건을 버리고 전체 글을 주지 않는다 - 저장소와 interaction에 묻기 전에 거절한다
    // (docs/plans/2026-11-23-login-only-filter-chips.md)
    @Test
    fun `getPostsByCursor는 비로그인이면 북마크와 좋아요 필터를 거절하고 저장소를 부르지 않는다`() {
        assertThrows(LoginRequiredException::class.java) {
            postService.getPostsByCursor(null, null, "isBookmarked,isLiked", null, null, 10, null)
        }

        verifyNoInteractions(postRepository, bookmarkRepository, postReactionRepository)
    }

    // 로그인한 사람 기준으로만 뜻이 있는 값 네 가지는 하나만 있어도, 다른 값과 섞여도, 공백이 끼어도 거절한다
    @ParameterizedTest
    @ValueSource(strings = ["isMyPosts", "isPrivate", "isBookmarked", "isLiked", "isMyPosts,excludeBots", " isMyPosts , "])
    fun `getPostsByCursor는 비로그인이면 로그인 전용 필터를 거절한다`(filter: String) {
        assertThrows(LoginRequiredException::class.java) {
            postService.getPostsByCursor(null, null, filter, null, null, 10, null)
        }

        verifyNoInteractions(postRepository, memberService, geminiClient)
    }

    // 봇 제외는 로그인과 상관없는 값이라 비로그인에게도 그대로 된다
    @Test
    fun `getPostsByCursor는 비로그인이어도 봇 제외 필터만 있으면 조회한다`() {
        val botId = UUID.randomUUID()
        `when`(memberService.findBotIds()).thenReturn(setOf(botId))
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, excludedAuthorIds = setOf(botId)), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, "excludeBots", null, null, 10, null)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = null, excludedAuthorIds = setOf(botId)), PostListSort.LATEST, null, 10)
    }

    @ParameterizedTest
    @ValueSource(strings = ["isMyPosts", "isPrivate"])
    fun `getPostsByCursor는 로그인했으면 로그인 전용 필터를 켜서 저장소에 넘긴다`(filter: String) {
        val userId = UUID.randomUUID()
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, onlyMine = filter == "isMyPosts", onlyPrivate = filter == "isPrivate"), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, filter, null, null, 10, userId)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = userId, onlyMine = filter == "isMyPosts", onlyPrivate = filter == "isPrivate"), PostListSort.LATEST, null, 10)
    }

    // 맞는 회원이 없으면 빈 집합을 넘긴다(결과 없음). null(거르지 않음)로 바꾸면 전체 글이 나온다
    @Test
    fun `getPostsByCursor는 닉네임에 맞는 회원이 없으면 빈 작성자 집합을 넘긴다`() {
        `when`(memberService.findIdsByNicknameContaining("nobody")).thenReturn(emptySet())
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = null, authorIds = emptySet()), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, null, "nobody", null, 10, null)

        verify(postRepository).findPostsAfter(PostListQuery(currentUserId = null, authorIds = emptySet()), PostListSort.LATEST, null, 10)
    }

    // 닉네임마다 member를 한 번씩 조회하므로 앞 10개만 찾는다
    @Test
    fun `getPostsByCursor는 닉네임을 앞 10개까지만 찾는다`() {
        val foundIds = (1..10).associate { "name$it" to UUID.randomUUID() }
        foundIds.forEach { (name, id) -> `when`(memberService.findIdsByNicknameContaining(name)).thenReturn(setOf(id)) }
        val query = PostListQuery(currentUserId = null, authorIds = foundIds.values.toSet())
        `when`(postRepository.findPostsAfter(query, PostListSort.LATEST, null, 10)).thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, null, (1..11).joinToString(",") { "name$it" }, null, 10, null)

        verify(postRepository).findPostsAfter(query, PostListSort.LATEST, null, 10)
        verify(memberService, never()).findIdsByNicknameContaining("name11")
    }

    @Test
    fun `getPostsByCursor는 닉네임이 비었고 봇 제외가 없으면 member에 묻지 않는다`() {
        val userId = UUID.randomUUID()
        `when`(postRepository.findPostsAfter(PostListQuery(currentUserId = userId, onlyMine = true), PostListSort.LATEST, null, 10))
            .thenReturn(KeysetSlice(emptyList()))

        postService.getPostsByCursor(null, null, "isMyPosts", "  ", null, 10, userId)

        verifyNoInteractions(memberService)
    }

    @Test
    fun `updatePost 는 회원이 새로 분석하게 하면 관리자가 맡긴 기록과 지난 이유를 지운다`() {
        fun update(request: PostUpdateRequest, metadata: UrlMetadata): TablePost {
            val userId = UUID.randomUUID()
            val postId = UUID.randomUUID()
            val post = TablePost(
                id = postId,
                userId = userId,
                url = "https://old.example.com",
                title = "기존 제목",
                aiStatus = AIStatus.NONE,
                aiRequestedAt = Instant.EPOCH,
                aiRetried = true,
                aiStatusReason = AIStatusReason.CONTENT_TOO_SHORT,
                aiContentLength = 26,
            )
            `when`(postRepository.findById(postId)).thenReturn(Optional.of(post))
            `when`(postRepository.findByIdForUpdate(postId)).thenReturn(post)
            `when`(urlMetadataExtractor.extract(request.url ?: post.url)).thenReturn(metadata)
            `when`(postRepository.save(any())).thenReturn(post)
            stubAssemblerResponse(postId)
            postService.updatePost(postId, userId, request)
            return post
        }

        val readable = UrlMetadata(title = "새 제목", description = null, ogImage = null, tags = emptyList(), pageContent = "본문")
        val blocked = readable.copy(pageContent = null, contentFailure = PageContentFailure.SITE_BLOCKED)
        val newUrl = PostUpdateRequest(url = "https://new.example.com")

        val analyzed = update(newUrl, readable)
        assertEquals(AIStatus.PENDING, analyzed.aiStatus)
        assertEquals(false, analyzed.aiRetried)
        assertEquals(null, analyzed.aiStatusReason)
        assertEquals(null, analyzed.aiContentLength)

        val unread = update(newUrl, blocked)
        assertEquals(AIStatus.NONE, unread.aiStatus)
        assertEquals(false, unread.aiRetried)
        assertEquals(AIStatusReason.SITE_BLOCKED, unread.aiStatusReason)
        assertEquals(null, unread.aiContentLength)
        assertEquals(null, unread.aiRequestedAt)

        // 링크가 그대로이고 본문도 못 읽었으면 관리자가 돌린 결과가 그대로다
        val titleOnly = update(PostUpdateRequest(title = ""), blocked)
        assertEquals(true, titleOnly.aiRetried)
        assertEquals(AIStatusReason.CONTENT_TOO_SHORT, titleOnly.aiStatusReason)
        assertEquals(26, titleOnly.aiContentLength)
    }
}
