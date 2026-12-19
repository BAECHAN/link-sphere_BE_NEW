package com.example.linksphere.domain.interaction

import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

// 북마크 목록 조회(BookmarkedPostFinder.findAfter)를 실제 Postgres에서 검증한다 - 북마크 테이블은 interaction이 읽고 공개 여부·검색·
// 글 쪽 정렬 키는 post에 묻는다(docs/plans/2026-11-16-be-structure-stage2.md PR-9c. 그 전에는 BookmarkRepositoryImpl의 한 문장이었고
// 아래 기대값은 그때 그대로다). Criteria API로 만든
// 폴더 EXISTS 세미조인·가시성·정렬·검색 조건은 서비스 단위 테스트가 저장소를 목으로 바꿔 한 번도 실행되지 않았다
// (2026-10-31 JaCoCo 1회 측정에서 당시 offset 메서드 90줄 중 1줄만 실행됨, claude-base docs/METRICS.md)
@PostgresIntegrationTest
@Import(BookmarkedPostFinder::class, PostCandidateService::class)
class BookmarkedPostsQueryIntegrationTest {

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var bookmarkedPostFinder: BookmarkedPostFinder

    // 이 테스트는 글 id까지만 본다 - 응답 조립기는 띄우지 않는다
    @MockitoBean private lateinit var postResponseAssembler: PostResponseAssembler

    private val userId = UUID.randomUUID()
    private val otherUserId = UUID.randomUUID()
    private val folderA = UUID.randomUUID()
    private val folderB = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id) VALUES (?)", userId)
        jdbc.update("INSERT INTO members (id) VALUES (?)", otherUserId)
        insertFolder(folderA, "A")
        insertFolder(folderB, "B")
    }

    @Test
    fun `전체 보기는 내 북마크만 최근 북마크순으로 돌려준다`() {
        val older = insertPost("older")
        val newer = insertPost("newer")
        bookmark(userId, older, hoursAgo = 2)
        bookmark(userId, newer, hoursAgo = 1)
        bookmark(otherUserId, insertPost("other's"), hoursAgo = 0)

        val page = find()

        assertEquals(listOf(newer, older), page.content)
        assertEquals(2L, page.total)
    }

    @Test
    fun `폴더 보기는 그 폴더 소속만, 미분류 보기는 소속이 하나도 없는 북마크만 돌려준다`() {
        val inA = insertPost("in A")
        val inAandB = insertPost("in A and B")
        val uncategorized = insertPost("uncategorized")
        bookmark(userId, inA, hoursAgo = 3)
        bookmark(userId, inAandB, hoursAgo = 2)
        bookmark(userId, uncategorized, hoursAgo = 1)
        addToFolder(inA, folderA)
        addToFolder(inAandB, folderA)
        addToFolder(inAandB, folderB)

        val folderPage = find(BookmarkFolderFilter.InFolder(folderA))
        val uncategorizedPage = find(BookmarkFolderFilter.Uncategorized)

        // 두 폴더에 든 글도 EXISTS 세미조인이라 한 번만 나온다
        assertEquals(listOf(inAandB, inA), folderPage.content)
        assertEquals(2L, folderPage.total)
        assertEquals(listOf(uncategorized), uncategorizedPage.content)
        assertEquals(1L, uncategorizedPage.total)
    }

    @Test
    fun `남의 비공개 글은 북마크해 뒀어도 빠지고 내 비공개 글은 나온다`() {
        val othersPrivate = insertPost("others private", owner = otherUserId, isPrivate = true)
        val myPrivate = insertPost("my private", isPrivate = true)
        val othersPublic = insertPost("others public", owner = otherUserId)
        bookmark(userId, othersPrivate, hoursAgo = 3)
        bookmark(userId, myPrivate, hoursAgo = 2)
        bookmark(userId, othersPublic, hoursAgo = 1)

        val page = find()

        assertEquals(listOf(othersPublic, myPrivate), page.content)
        assertEquals(2L, page.total)
    }

    @Test
    fun `정렬은 oldest·title이 각각의 기준을 따른다`() {
        val b = insertPost("b title")
        val a = insertPost("a title")
        val c = insertPost("c title")
        bookmark(userId, b, hoursAgo = 3)
        bookmark(userId, a, hoursAgo = 2)
        bookmark(userId, c, hoursAgo = 1)

        assertEquals(listOf(b, a, c), find(sort = "oldest").content)
        assertEquals(listOf(a, b, c), find(sort = "title").content)
    }

    @Test
    fun `최근 본 순은 내가 본 시각순이고 안 본 글은 최근 북마크순으로 뒤에 온다`() {
        val viewedLongAgo = insertPost("viewed long ago")
        val viewedRecently = insertPost("viewed recently")
        val neverViewedOld = insertPost("never viewed, old bookmark")
        val neverViewedNew = insertPost("never viewed, new bookmark")
        bookmark(userId, viewedLongAgo, hoursAgo = 4)
        bookmark(userId, viewedRecently, hoursAgo = 3)
        bookmark(userId, neverViewedOld, hoursAgo = 2)
        bookmark(userId, neverViewedNew, hoursAgo = 1)
        view(userId, viewedLongAgo, hoursAgo = 10)
        view(userId, viewedRecently, hoursAgo = 1)
        // 다른 사용자가 본 기록은 내 정렬에 영향을 주지 않는다
        view(otherUserId, neverViewedOld, hoursAgo = 0)

        val page = find(sort = "viewed")

        assertEquals(listOf(viewedRecently, viewedLongAgo, neverViewedNew, neverViewedOld), page.content)
    }

    @Test
    fun `검색어는 제목에 걸린 글만 남기고 총 건수도 같은 조건으로 센다`() {
        val match = insertPost("React 상태관리")
        val noMatch = insertPost("Kotlin 코루틴")
        bookmark(userId, match, hoursAgo = 2)
        bookmark(userId, noMatch, hoursAgo = 1)

        val page = find(search = "react")

        assertEquals(listOf(match), page.content)
        assertEquals(1L, page.total)
    }

    @Test
    fun `검색어 임베딩이 가까운 글은 키워드가 안 맞아도 걸린다`() {
        val semantic = insertPost("전혀 다른 제목", embedding = unitVector(0))
        val far = insertPost("또 다른 제목", embedding = unitVector(1))
        bookmark(userId, semantic, hoursAgo = 2)
        bookmark(userId, far, hoursAgo = 1)

        val page = find(search = "react", queryEmbedding = unitVector(0).toFloatArray())

        assertEquals(listOf(semantic), page.content)
        assertEquals(1L, page.total)
    }

    @Test
    fun `쪽을 나눠도 첫 쪽 총 건수는 전체 건수이고 다음 쪽은 첫 쪽 마지막 키 뒤부터 겹치지 않게 읽는다`() {
        val ids = (1..3).map { hoursAgo -> insertPost("post $hoursAgo").also { bookmark(userId, it, hoursAgo) } }

        val first = find(size = 2)
        val second = find(after = first.nextKeys, size = 2)

        assertEquals(listOf(ids[0], ids[1]), first.content)
        assertEquals(listOf(ids[2]), second.content)
        assertEquals(3L, first.total)
        assertEquals(null, second.nextKeys)
    }

    @Test
    fun `북마크가 없으면 빈 페이지와 총 0건을 돌려준다`() {
        val page = find(BookmarkFolderFilter.InFolder(folderA))

        assertTrue(page.content.isEmpty())
        assertEquals(0L, page.total)
    }

    private fun find(
        folder: BookmarkFolderFilter = BookmarkFolderFilter.All,
        sort: String = "latest",
        search: String? = null,
        after: List<Comparable<*>>? = null,
        size: Int = 20,
        queryEmbedding: FloatArray? = null,
    ) = bookmarkedPostFinder.findAfter(
        BookmarkListQuery(userId, folder, search, queryEmbedding),
        // 서비스와 같은 규칙으로 정렬을 고른다 - 검색 중 latest는 관련도순
        BookmarkListSort.of(sort, searching = search != null),
        after,
        size,
        withTotal = after == null,
    )

    private fun insertPost(
        title: String,
        owner: UUID = userId,
        isPrivate: Boolean = false,
        embedding: List<Float>? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, is_private, embedding) " +
                "VALUES (?, ?, 'https://example.com', ?, ?, CAST(? AS extensions.vector))",
            id,
            owner,
            title,
            isPrivate,
            embedding?.joinToString(",", "[", "]"),
        )
        return id
    }

    private fun insertFolder(id: UUID, name: String) {
        jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, ?)", id, userId, name)
    }

    private fun bookmark(user: UUID, post: UUID, hoursAgo: Int) {
        jdbc.update(
            "INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, now() - make_interval(hours => ?))",
            user,
            post,
            hoursAgo,
        )
    }

    private fun addToFolder(post: UUID, folder: UUID) {
        jdbc.update("INSERT INTO bookmark_folder_items (user_id, post_id, folder_id) VALUES (?, ?, ?)", userId, post, folder)
    }

    private fun view(user: UUID, post: UUID, hoursAgo: Int) {
        jdbc.update(
            "INSERT INTO post_views (user_id, post_id, viewed_at) VALUES (?, ?, now() - make_interval(hours => ?))",
            user,
            post,
            hoursAgo,
        )
    }

    // posts.embedding은 768차원이다. 서로 다른 축의 단위 벡터는 코사인 거리가 1이라 임계값(0.30) 밖이다
    private fun unitVector(axis: Int): List<Float> = List(768) { if (it == axis) 1f else 0f }
}
