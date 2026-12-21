package com.example.linksphere.domain.interaction

import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostEmbeddingText
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostRepository
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.domain.post.TablePost
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.KeysetSlice
import com.example.linksphere.global.exception.BookmarkFolderNotFoundException
import com.example.linksphere.global.exception.BookmarkLimitExceededException
import com.example.linksphere.global.exception.DuplicateBookmarkFolderNameException
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.infra.ai.GeminiClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.dao.DataIntegrityViolationException
import java.time.Instant
import java.util.Optional
import java.util.UUID

private data class TestFolderBookmarkCount(override val folderId: UUID, override val count: Long) : FolderBookmarkCount

private data class TestBookmarkFolderLastUsed(override val folderId: UUID, override val lastUsedAt: Instant) : BookmarkFolderLastUsed

@ExtendWith(MockitoExtension::class)
class BookmarkFolderServiceTest {

    @Mock private lateinit var bookmarkFolderRepository: BookmarkFolderRepository

    @Mock private lateinit var bookmarkRepository: BookmarkRepository

    @Mock private lateinit var bookmarkFolderItemRepository: BookmarkFolderItemRepository

    @Mock private lateinit var bookmarkedPostFinder: BookmarkedPostFinder

    @Mock private lateinit var postCandidateService: PostCandidateService

    @Mock private lateinit var geminiClient: GeminiClient

    @Mock private lateinit var postRepository: PostRepository

    private lateinit var bookmarkFolderService: BookmarkFolderService

    // 글은 실제 PostLookupService(post의 공개 조회)를 거쳐 읽는다 - 저장소만 mock이라 공개 여부 판정까지 이 테스트가 그대로 본다.
    // 검색 흐름도 실제 PostSearchFlow에 mock GeminiClient를 물린다. 글 id 조회(BookmarkedPostFinder)와 응답 조립(PostCandidateService)은
    // mock이다 - 실제 쿼리는 BookmarkedPostsQueryIntegrationTest·BookmarkedPostsByCursorIntegrationTest가 본다.
    @BeforeEach
    fun setUp() {
        bookmarkFolderService =
            BookmarkFolderService(
                bookmarkFolderRepository,
                bookmarkRepository,
                bookmarkFolderItemRepository,
                bookmarkedPostFinder,
                PostSearchFlow(geminiClient),
                postCandidateService,
                PostLookupService(postRepository),
            )
    }

    // ── deleteBookmarkFolder ─────────────────────────────────────────────

    @Test
    fun `deleteBookmarkFolder 는 해당 폴더 소속만 삭제하고 다른 폴더의 북마크는 건드리지 않는다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))

        bookmarkFolderService.deleteBookmarkFolder(userId, folderId)

        verify(bookmarkFolderItemRepository).deleteByFolderId(folderId)
        verify(bookmarkFolderRepository).delete(folder)
        // 그 외엔 아무것도 건드리지 않는다 — 다른 폴더 소속도, 북마크 자체(bookmarks row)도.
        verifyNoMoreInteractions(bookmarkFolderItemRepository)
        verifyNoInteractions(bookmarkRepository)
    }

    @Test
    fun `deleteBookmarkFolder 는 타인 폴더면 ForbiddenException`() {
        val userId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = otherUserId, name = "개발")

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))

        assertThrows(ForbiddenException::class.java) {
            bookmarkFolderService.deleteBookmarkFolder(userId, folderId)
        }
        verifyNoInteractions(bookmarkFolderItemRepository)
    }

    // ── getBookmarkFolders ───────────────────────────────────────────────

    @Test
    fun `getBookmarkFolders 는 폴더 수와 무관하게 카운트 쿼리를 1회만 호출한다`() {
        val userId = UUID.randomUUID()
        val folders = listOf(
            TableBookmarkFolder(userId = userId, name = "개발", sortOrder = 0),
            TableBookmarkFolder(userId = userId, name = "디자인", sortOrder = 1),
            TableBookmarkFolder(userId = userId, name = "나중에 읽기", sortOrder = 2),
        )

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(folders)
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        bookmarkFolderService.getBookmarkFolders(userId)

        verify(bookmarkFolderItemRepository, times(1)).countByUserIdGroupByFolderId(userId)
    }

    @Test
    fun `getBookmarkFolders 는 그룹 카운트 결과를 폴더별 bookmarkCount 로 매핑한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(listOf(folder))
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId))
            .thenReturn(listOf(TestFolderBookmarkCount(folderId, 7L)))
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        val result = bookmarkFolderService.getBookmarkFolders(userId)

        assertEquals(7, result.folders.single().bookmarkCount)
    }

    @Test
    fun `getBookmarkFolders 의 uncategorizedCount 는 소속 0개 북마크 수다`() {
        val userId = UUID.randomUUID()

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(emptyList())
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(5L)

        val result = bookmarkFolderService.getBookmarkFolders(userId)

        assertEquals(5, result.uncategorizedCount)
    }

    @Test
    fun `getBookmarkFolders 는 폴더 수와 무관하게 lastUsedAt 조회 쿼리를 1회만 호출한다`() {
        val userId = UUID.randomUUID()
        val folders = listOf(
            TableBookmarkFolder(userId = userId, name = "개발", sortOrder = 0),
            TableBookmarkFolder(userId = userId, name = "디자인", sortOrder = 1),
        )

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(folders)
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkFolderItemRepository.findLastUsedByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        bookmarkFolderService.getBookmarkFolders(userId)

        verify(bookmarkFolderItemRepository, times(1)).findLastUsedByUserIdGroupByFolderId(userId)
    }

    @Test
    fun `getBookmarkFolders 는 lastUsedAt 조회 결과를 폴더별로 매핑한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val lastUsedAt = Instant.parse("2026-08-01T12:00:00Z")

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(listOf(folder))
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkFolderItemRepository.findLastUsedByUserIdGroupByFolderId(userId))
            .thenReturn(listOf(TestBookmarkFolderLastUsed(folderId, lastUsedAt)))
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        val result = bookmarkFolderService.getBookmarkFolders(userId)

        assertEquals(lastUsedAt, result.folders.single().lastUsedAt)
    }

    @Test
    fun `getBookmarkFolders 는 한 번도 저장 안 된 폴더면 lastUsedAt 이 null 이다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(listOf(folder))
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkFolderItemRepository.findLastUsedByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        val result = bookmarkFolderService.getBookmarkFolders(userId)

        assertEquals(null, result.folders.single().lastUsedAt)
    }

    @Test
    fun `getBookmarkFolders 는 폴더의 pinnedAt 을 그대로 매핑한다`() {
        val userId = UUID.randomUUID()
        val pinnedAt = Instant.parse("2026-10-26T12:00:00Z")
        val pinned = TableBookmarkFolder(userId = userId, name = "개발", pinnedAt = pinnedAt)
        val unpinned = TableBookmarkFolder(userId = userId, name = "읽을거리", sortOrder = 1)

        `when`(bookmarkFolderRepository.findByUserIdOrderBySortOrderAsc(userId)).thenReturn(listOf(pinned, unpinned))
        `when`(bookmarkFolderItemRepository.countByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkFolderItemRepository.findLastUsedByUserIdGroupByFolderId(userId)).thenReturn(emptyList())
        `when`(bookmarkRepository.countUncategorizedByUserId(userId)).thenReturn(0L)

        val result = bookmarkFolderService.getBookmarkFolders(userId)

        assertEquals(listOf(pinnedAt, null), result.folders.map { it.pinnedAt })
    }

    // ── getBookmarkedPostsByCursor: folderKey 3-way 매핑(all은 아래 정렬 매핑 테스트가 함께 본다) ──

    @Test
    fun `getBookmarkedPostsByCursor 는 folderKey uncategorized 면 미분류만 조회한다`() {
        val userId = UUID.randomUUID()
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, BookmarkFolderFilter.Uncategorized), BookmarkListSort.LATEST, null, 10, withTotal = false))
            .thenReturn(KeysetSlice(emptyList()))

        bookmarkFolderService.getBookmarkedPostsByCursor(userId, "uncategorized", null, null, null, 10)

        verify(bookmarkedPostFinder).findAfter(BookmarkListQuery(userId, BookmarkFolderFilter.Uncategorized), BookmarkListSort.LATEST, null, 10, withTotal = false)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 folderKey 가 UUID 면 해당 폴더로 조회한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, BookmarkFolderFilter.InFolder(folderId)), BookmarkListSort.LATEST, null, 10, withTotal = false))
            .thenReturn(KeysetSlice(emptyList()))

        bookmarkFolderService.getBookmarkedPostsByCursor(userId, folderId.toString(), null, null, null, 10)

        verify(bookmarkedPostFinder).findAfter(BookmarkListQuery(userId, BookmarkFolderFilter.InFolder(folderId)), BookmarkListSort.LATEST, null, 10, withTotal = false)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 잘못된 folderKey 면 InvalidInputException`() {
        val userId = UUID.randomUUID()

        assertThrows(InvalidInputException::class.java) {
            bookmarkFolderService.getBookmarkedPostsByCursor(userId, "not-a-uuid", null, null, null, 10)
        }
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 없는 폴더면 BookmarkFolderNotFoundException`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.empty())

        assertThrows(BookmarkFolderNotFoundException::class.java) {
            bookmarkFolderService.getBookmarkedPostsByCursor(userId, folderId.toString(), null, null, null, 10)
        }
    }

    // ── cursor 목록 ──────────────────────────────────────

    private val relevanceKeys = listOf<Comparable<*>>(80000L, Instant.parse("2026-11-05T12:00:00.123456Z"), UUID.randomUUID())

    private fun relevanceState(cursor: String?) = CursorCodec.decode(cursor!!, BookmarkListSort.RELEVANCE.name, BookmarkListSort.RELEVANCE.keyTypes)

    @Test
    fun `getBookmarkedPostsByCursor 는 정렬 이름을 키 구성으로 바꾸고 모르는 값은 최신순으로 본다`() {
        val userId = UUID.randomUUID()

        mapOf(
            null to BookmarkListSort.LATEST,
            "latest" to BookmarkListSort.LATEST,
            "oldest" to BookmarkListSort.OLDEST,
            "title" to BookmarkListSort.TITLE,
            "viewed" to BookmarkListSort.VIEWED,
            "views" to BookmarkListSort.LATEST,
        ).forEach { (sort, expected) ->
            `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId), expected, null, 10, withTotal = false))
                .thenReturn(KeysetSlice(emptyList()))

            bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", sort, null, null, 10)
        }
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 검색 첫 쪽에서 의미 검색 여부를 cursor에 담고 건수를 센다`() {
        val userId = UUID.randomUUID()
        val embedding = floatArrayOf(1f)
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(embedding)
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "spring", queryEmbedding = embedding), BookmarkListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(listOf(UUID.randomUUID()), relevanceKeys, 5L))

        val result = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spring", null, 10)

        assertEquals(true, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 의미 검색으로 시작한 뒤쪽도 임베딩으로 읽고 상태를 유지한다`() {
        val userId = UUID.randomUUID()
        val embedding = floatArrayOf(1f)
        val cursor = CursorCodec.encode(BookmarkListSort.RELEVANCE.name, relevanceKeys, semantic = true)
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(embedding)
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "spring", queryEmbedding = embedding), BookmarkListSort.RELEVANCE, relevanceKeys, 10, withTotal = false))
            .thenReturn(KeysetSlice(listOf(UUID.randomUUID()), relevanceKeys))

        val result = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spring", cursor, 10)

        assertEquals(true, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 키워드로 시작한 뒤쪽에서 임베딩을 부르지 않는다`() {
        val userId = UUID.randomUUID()
        val cursor = CursorCodec.encode(BookmarkListSort.RELEVANCE.name, relevanceKeys, semantic = false)
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "spring"), BookmarkListSort.RELEVANCE, relevanceKeys, 10, withTotal = false))
            .thenReturn(KeysetSlice(listOf(UUID.randomUUID()), relevanceKeys))

        val result = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spring", cursor, 10)

        verifyNoInteractions(geminiClient)
        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 뒤쪽에서 임베딩이 실패하면 키워드로 내려가 유지한다`() {
        val userId = UUID.randomUUID()
        val cursor = CursorCodec.encode(BookmarkListSort.RELEVANCE.name, relevanceKeys, semantic = true)
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spring"))).thenReturn(null)
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "spring"), BookmarkListSort.RELEVANCE, relevanceKeys, 10, withTotal = false))
            .thenReturn(KeysetSlice(listOf(UUID.randomUUID()), relevanceKeys))

        val result = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spring", cursor, 10)

        assertEquals(false, relevanceState(result.nextCursor).semantic)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 첫 쪽이 비면 자판 보정으로 재검색하고 뒤쪽도 보정어로 읽는다`() {
        val userId = UUID.randomUUID()
        `when`(geminiClient.embedQuery(PostEmbeddingText.query("spdlqj"))).thenReturn(null)
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "spdlqj"), BookmarkListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(emptyList(), null, 0L))
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "네이버"), BookmarkListSort.RELEVANCE, null, 10, withTotal = true))
            .thenReturn(KeysetSlice(listOf(UUID.randomUUID()), relevanceKeys, 1L))
        `when`(bookmarkedPostFinder.findAfter(BookmarkListQuery(userId, search = "네이버"), BookmarkListSort.RELEVANCE, relevanceKeys, 10, withTotal = false))
            .thenReturn(KeysetSlice(emptyList()))

        val first = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spdlqj", null, 10)
        val second = bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", null, "spdlqj", first.nextCursor, 10)

        assertEquals("네이버", first.correctedSearch)
        assertEquals(true, relevanceState(first.nextCursor).corrected)
        assertEquals("네이버", second.correctedSearch)
        assertNull(second.nextCursor)
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 정렬이 달라진 cursor를 거절한다`() {
        val userId = UUID.randomUUID()
        val cursor = CursorCodec.encode(BookmarkListSort.LATEST.name, listOf(Instant.parse("2026-11-05T12:00:00Z"), UUID.randomUUID()))

        assertThrows(InvalidInputException::class.java) {
            bookmarkFolderService.getBookmarkedPostsByCursor(userId, "all", "oldest", null, cursor, 10)
        }
    }

    @Test
    fun `getBookmarkedPostsByCursor 는 타인 폴더면 ForbiddenException`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(TableBookmarkFolder(id = folderId, userId = UUID.randomUUID(), name = "개발")))

        assertThrows(ForbiddenException::class.java) {
            bookmarkFolderService.getBookmarkedPostsByCursor(userId, folderId.toString(), null, null, null, 10)
        }
    }

    // ── batch add / remove ──────────────────────────────────────

    @Test
    fun `batchAddBookmarksToFolder 는 타인 폴더면 ForbiddenException`() {
        val userId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = otherUserId, name = "개발")

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))

        assertThrows(ForbiddenException::class.java) {
            bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, listOf(UUID.randomUUID()))
        }
    }

    @Test
    fun `batchAddBookmarksToFolder 는 처리한 postId 수를 반환한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val postIds = listOf(UUID.randomUUID(), UUID.randomUUID())
        val posts = postIds.map {
            TablePost(id = it, userId = userId, url = "https://a.com", title = "글", isPrivate = false)
        }

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(postRepository.findAllById(postIds)).thenReturn(posts)

        val result = bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, postIds)

        assertEquals(2, result)
        postIds.forEach { postId ->
            verify(bookmarkRepository).insertIgnoreConflict(userId, postId)
            verify(bookmarkFolderItemRepository).insertIgnoreConflict(userId, postId, folderId)
        }
    }

    @Test
    fun `batchAddBookmarksToFolder 는 새로 생길 북마크를 더해 한도를 넘으면 아무것도 넣지 않고 BookmarkLimitExceededException`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val bookmarkedId = UUID.randomUUID()
        val newIds = listOf(UUID.randomUUID(), UUID.randomUUID())
        val postIds = listOf(bookmarkedId) + newIds
        val posts = postIds.map {
            TablePost(id = it, userId = userId, url = "https://a.com", title = "글", isPrivate = false)
        }

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(postRepository.findAllById(postIds)).thenReturn(posts)
        `when`(bookmarkRepository.findAllByUserIdAndPostIdIn(userId, postIds))
            .thenReturn(listOf(TableBookmark(userId = userId, postId = bookmarkedId)))
        // 9,999개 + 새 글 2개 = 10,001개
        `when`(bookmarkRepository.countByUserId(userId)).thenReturn(9_999L)

        assertThrows(BookmarkLimitExceededException::class.java) {
            bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, postIds)
        }
        postIds.forEach { postId ->
            verify(bookmarkRepository, never()).insertIgnoreConflict(userId, postId)
        }
    }

    @Test
    fun `batchAddBookmarksToFolder 는 모두 이미 북마크한 글이면 한도에 닿아 있어도 처리한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val postIds = listOf(UUID.randomUUID(), UUID.randomUUID())
        val posts = postIds.map {
            TablePost(id = it, userId = userId, url = "https://a.com", title = "글", isPrivate = false)
        }

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(postRepository.findAllById(postIds)).thenReturn(posts)
        `when`(bookmarkRepository.findAllByUserIdAndPostIdIn(userId, postIds))
            .thenReturn(postIds.map { TableBookmark(userId = userId, postId = it) })

        assertEquals(2, bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, postIds))
        verify(bookmarkRepository, never()).countByUserId(userId)
    }

    @Test
    fun `batchAddBookmarksToFolder 는 존재하지 않는 postId 가 섞여있으면 PostNotFoundException`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val existingId = UUID.randomUUID()
        val missingId = UUID.randomUUID()
        val existingPost = TablePost(id = existingId, userId = userId, url = "https://a.com", title = "글", isPrivate = false)

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(postRepository.findAllById(listOf(existingId, missingId))).thenReturn(listOf(existingPost))

        assertThrows(PostNotFoundException::class.java) {
            bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, listOf(existingId, missingId))
        }
        verifyNoInteractions(bookmarkRepository)
    }

    @Test
    fun `batchAddBookmarksToFolder 는 타인의 비공개 글이 섞여있으면 PostNotFoundException`() {
        val userId = UUID.randomUUID()
        val otherUserId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val folder = TableBookmarkFolder(id = folderId, userId = userId, name = "개발")
        val postId = UUID.randomUUID()
        val privatePost = TablePost(id = postId, userId = otherUserId, url = "https://a.com", title = "글", isPrivate = true)

        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.of(folder))
        `when`(postRepository.findAllById(listOf(postId))).thenReturn(listOf(privatePost))

        assertThrows(PostNotFoundException::class.java) {
            bookmarkFolderService.batchAddBookmarksToFolder(userId, folderId, listOf(postId))
        }
        verifyNoInteractions(bookmarkRepository)
    }

    @Test
    fun `batchRemoveBookmarksFromFolder 는 실제로 삭제된 소속 수를 반환한다`() {
        val userId = UUID.randomUUID()
        val folderId = UUID.randomUUID()
        val postId1 = UUID.randomUUID()
        val postId2 = UUID.randomUUID()

        `when`(bookmarkFolderItemRepository.deleteByUserIdAndPostIdAndFolderId(userId, postId1, folderId))
            .thenReturn(1)
        `when`(bookmarkFolderItemRepository.deleteByUserIdAndPostIdAndFolderId(userId, postId2, folderId))
            .thenReturn(0)

        val result = bookmarkFolderService.batchRemoveBookmarksFromFolder(userId, folderId, listOf(postId1, postId2))

        assertEquals(1, result)
    }

    // ── batchDeleteBookmarks ─────────────────────────────────────

    @Test
    fun `batchDeleteBookmarks 는 소속도 함께 일괄 삭제하고 실제로 지운 개수를 돌려준다`() {
        val userId = UUID.randomUUID()
        val postId1 = UUID.randomUUID()
        val postId2 = UUID.randomUUID()
        val postIds = listOf(postId1, postId2)

        // 그 사이 다른 요청(단건 해제 등)이 하나를 먼저 지웠다면 일괄 DELETE는 1을 센다 — 예외 없이 그 수를 돌려준다
        `when`(bookmarkRepository.deleteByUserIdAndPostIdIn(userId, postIds)).thenReturn(1)

        val result = bookmarkFolderService.batchDeleteBookmarks(userId, postIds)

        assertEquals(1, result)
        verify(bookmarkFolderItemRepository).deleteByUserIdAndPostIdIn(userId, postIds)
        verify(bookmarkRepository).deleteByUserIdAndPostIdIn(userId, postIds)
    }

    // 사전 exists 확인은 통과했지만(동시 요청 레이스) 저장 시점에 DB 유니크 제약이 막은 경우 - 사전 확인 경로와 같은
    // DUPLICATE_FOLDER_NAME이 나가야 한다. 위반이 실제로 flush에서 난다는 건 BookmarkFolderRepositoryIntegrationTest가 보인다.
    @Test
    fun `createBookmarkFolder 는 저장 시점의 이름 유니크 제약 위반을 DuplicateBookmarkFolderNameException 으로 바꾼다`() {
        val userId = UUID.randomUUID()
        val captor = ArgumentCaptor.forClass(TableBookmarkFolder::class.java)
        `when`(bookmarkFolderRepository.saveAndFlush(captor.capture()))
            .thenThrow(duplicateKey("uk_bookmark_folders_user_name"))

        assertThrows(DuplicateBookmarkFolderNameException::class.java) {
            bookmarkFolderService.createBookmarkFolder(userId, CreateBookmarkFolderRequest(name = "읽을거리"))
        }
    }

    @Test
    fun `createBookmarkFolder 는 다른 제약 위반은 그대로 다시 던진다`() {
        val captor = ArgumentCaptor.forClass(TableBookmarkFolder::class.java)
        `when`(bookmarkFolderRepository.saveAndFlush(captor.capture()))
            .thenThrow(duplicateKey("bookmark_folders_pkey"))

        assertThrows(DataIntegrityViolationException::class.java) {
            bookmarkFolderService.createBookmarkFolder(UUID.randomUUID(), CreateBookmarkFolderRequest(name = "읽을거리"))
        }
    }

    @Test
    fun `updateBookmarkFolder 는 flush 시점의 이름 유니크 제약 위반을 DuplicateBookmarkFolderNameException 으로 바꾼다`() {
        val userId = UUID.randomUUID()
        val folder = TableBookmarkFolder(userId = userId, name = "나중에")
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))
        doThrow(duplicateKey("uk_bookmark_folders_user_name")).`when`(bookmarkFolderRepository).flush()

        assertThrows(DuplicateBookmarkFolderNameException::class.java) {
            bookmarkFolderService.updateBookmarkFolder(userId, folder.id, UpdateBookmarkFolderRequest(name = "읽을거리"))
        }
    }

    // 15자(FE와 같은 상한)보다 긴 이름은 저장 전에 400으로 막는다
    @Test
    fun `createBookmarkFolder 는 15자를 넘는 이름을 InvalidInputException 으로 막고 저장하지 않는다`() {
        assertThrows(InvalidInputException::class.java) {
            bookmarkFolderService.createBookmarkFolder(UUID.randomUUID(), CreateBookmarkFolderRequest(name = "가".repeat(16)))
        }

        verifyNoInteractions(bookmarkFolderRepository)
    }

    @Test
    fun `updateBookmarkFolder 는 15자를 넘는 이름을 InvalidInputException 으로 막는다`() {
        val userId = UUID.randomUUID()
        val folder = TableBookmarkFolder(userId = userId, name = "나중에")
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))

        assertThrows(InvalidInputException::class.java) {
            bookmarkFolderService.updateBookmarkFolder(userId, folder.id, UpdateBookmarkFolderRequest(name = "가".repeat(16)))
        }
    }

    // 길이는 Postgres varchar·FE처럼 문자(코드포인트) 수로 센다 - 이모지 15개는 UTF-16으로 30이지만 통과해야 한다
    @Test
    fun `createBookmarkFolder 는 길이를 코드포인트로 세 이모지 15개 이름을 받는다`() {
        val captor = ArgumentCaptor.forClass(TableBookmarkFolder::class.java)
        `when`(bookmarkFolderRepository.saveAndFlush(captor.capture())).thenAnswer { it.arguments[0] }

        bookmarkFolderService.createBookmarkFolder(UUID.randomUUID(), CreateBookmarkFolderRequest(name = "😀".repeat(15)))

        assertEquals(15, captor.value.name.codePointCount(0, captor.value.name.length))
    }

    // ── setBookmarkFolderPinned ──────────────────────────────────────────

    @Test
    fun `setBookmarkFolderPinned 는 고정하면 지금 시각을 기록하고 updatedAt 은 건드리지 않는다`() {
        val userId = UUID.randomUUID()
        val updatedAt = Instant.parse("2026-10-01T09:00:00Z")
        val folder = TableBookmarkFolder(userId = userId, name = "개발", updatedAt = updatedAt)
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))
        val before = Instant.now()

        val result = bookmarkFolderService.setBookmarkFolderPinned(userId, folder.id, pinned = true)

        assertEquals(folder.id, result.id)
        assertTrue(!result.pinnedAt!!.isBefore(before))
        assertEquals(result.pinnedAt, folder.pinnedAt)
        assertEquals(updatedAt, folder.updatedAt)
    }

    // 고정 구획은 pinnedAt 오름차순이라, 다시 고정할 때 시각이 바뀌면 그 폴더가 구획 맨 아래로 내려간다
    @Test
    fun `setBookmarkFolderPinned 는 이미 고정된 폴더를 다시 고정해도 처음 고정한 시각을 유지한다`() {
        val userId = UUID.randomUUID()
        val pinnedAt = Instant.parse("2026-10-26T12:00:00Z")
        val folder = TableBookmarkFolder(userId = userId, name = "개발", pinnedAt = pinnedAt)
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))

        val result = bookmarkFolderService.setBookmarkFolderPinned(userId, folder.id, pinned = true)

        assertEquals(pinnedAt, result.pinnedAt)
        assertEquals(pinnedAt, folder.pinnedAt)
    }

    @Test
    fun `setBookmarkFolderPinned 는 해제하면 pinnedAt 이 null 이 되고, 이미 해제된 폴더도 null 그대로다`() {
        val userId = UUID.randomUUID()
        val pinned = TableBookmarkFolder(userId = userId, name = "개발", pinnedAt = Instant.parse("2026-10-26T12:00:00Z"))
        val unpinned = TableBookmarkFolder(userId = userId, name = "읽을거리")
        `when`(bookmarkFolderRepository.findById(pinned.id)).thenReturn(Optional.of(pinned))
        `when`(bookmarkFolderRepository.findById(unpinned.id)).thenReturn(Optional.of(unpinned))

        assertNull(bookmarkFolderService.setBookmarkFolderPinned(userId, pinned.id, pinned = false).pinnedAt)
        assertNull(bookmarkFolderService.setBookmarkFolderPinned(userId, unpinned.id, pinned = false).pinnedAt)
        assertNull(pinned.pinnedAt)
    }

    @Test
    fun `setBookmarkFolderPinned 는 없는 폴더면 BookmarkFolderNotFoundException`() {
        val folderId = UUID.randomUUID()
        `when`(bookmarkFolderRepository.findById(folderId)).thenReturn(Optional.empty())

        assertThrows(BookmarkFolderNotFoundException::class.java) {
            bookmarkFolderService.setBookmarkFolderPinned(UUID.randomUUID(), folderId, pinned = true)
        }
    }

    @Test
    fun `setBookmarkFolderPinned 는 타인 폴더면 ForbiddenException 이고 고정하지 않는다`() {
        val folder = TableBookmarkFolder(userId = UUID.randomUUID(), name = "개발")
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))

        assertThrows(ForbiddenException::class.java) {
            bookmarkFolderService.setBookmarkFolderPinned(UUID.randomUUID(), folder.id, pinned = true)
        }
        assertNull(folder.pinnedAt)
    }

    @Test
    fun `updateBookmarkFolder 응답은 이름만 바꾸고 pinnedAt 은 그대로 돌려준다`() {
        val userId = UUID.randomUUID()
        val pinnedAt = Instant.parse("2026-10-26T12:00:00Z")
        val folder = TableBookmarkFolder(userId = userId, name = "나중에", pinnedAt = pinnedAt)
        `when`(bookmarkFolderRepository.findById(folder.id)).thenReturn(Optional.of(folder))

        val result = bookmarkFolderService.updateBookmarkFolder(userId, folder.id, UpdateBookmarkFolderRequest(name = "읽을거리"))

        assertEquals("읽을거리", result.name)
        assertEquals(pinnedAt, result.pinnedAt)
    }

    private fun duplicateKey(constraint: String) = DataIntegrityViolationException("duplicate key value violates unique constraint \"$constraint\"")
}
