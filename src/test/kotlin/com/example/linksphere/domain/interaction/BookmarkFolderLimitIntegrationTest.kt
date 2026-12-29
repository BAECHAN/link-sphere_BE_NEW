package com.example.linksphere.domain.interaction

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.comment.CommentCountAdapter
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostCandidateService
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.domain.post.PostResponseAssembler
import com.example.linksphere.domain.post.PostSearchFlow
import com.example.linksphere.global.exception.BookmarkFolderLimitExceededException
import com.example.linksphere.global.exception.DuplicateBookmarkFolderNameException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

// 북마크함의 두 한도를 실제 Postgres에서 본다 - 회원당 폴더 수(BookmarkFolderLimits.MAX_FOLDERS_PER_MEMBER)와 검색 임베딩
// 횟수(BookmarkFolderController)다(docs/plans/2026-12-29-usage-limits.md). 횟수는 별도 트랜잭션에 남으므로 테스트 트랜잭션 밖에서 돌고
// 끝나면 지운다. 한도는 시각을 칸으로 나눠 세어, 도는 사이 칸이 바뀌어도 결과가 같도록 이번 칸과 다음 칸을 함께 채운다.
@PostgresIntegrationTest
@Import(
    BookmarkFolderService::class,
    BookmarkedPostFinder::class,
    PostSearchFlow::class,
    PostCandidateService::class,
    PostLookupService::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    CommentCountAdapter::class,
    CategoryService::class,
    MemberService::class,
    RateLimitService::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BookmarkFolderLimitIntegrationTest {

    @Autowired private lateinit var bookmarkFolderService: BookmarkFolderService

    @Autowired private lateinit var rateLimitService: RateLimitService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var geminiClient: GeminiClient

    private val me = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val controller by lazy { BookmarkFolderController(bookmarkFolderService, rateLimitService) }

    @BeforeEach
    fun seed() {
        listOf(me, other).forEach {
            jdbc.update("INSERT INTO members (id, nickname, email_verified) VALUES (?, ?, true)", it, it.toString())
        }
        val post = UUID.randomUUID()
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', 'kotlin 글', false)", post, other)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id) VALUES (?, ?), (?, ?)", me, post, other, post)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM bookmark_folders WHERE user_id IN (?, ?)", me, other)
        jdbc.update("DELETE FROM bookmarks WHERE user_id IN (?, ?)", me, other)
        jdbc.update("DELETE FROM members WHERE id IN (?, ?)", me, other)
        jdbc.update("DELETE FROM auth_rate_limits WHERE bucket_key IN (?, ?)", embedKey(me), embedKey(other))
    }

    @Test
    fun `폴더가 199개면 하나를 더 만들고 200개면 막힌다`() {
        fillFolders(FOLDER_LIMIT - 1)

        create("이백 번째")

        assertThrows(BookmarkFolderLimitExceededException::class.java) { create("이백한 번째") }
        assertEquals(FOLDER_LIMIT, countFolders())
    }

    // 화면은 응답이 끊겨 다시 보낸 요청이 이 오류를 받으면 목록에서 만든 폴더를 찾아 쓴다
    @Test
    fun `200개일 때 같은 이름을 다시 보내면 한도가 아니라 같은 이름 오류를 준다`() {
        fillFolders(FOLDER_LIMIT - 1)
        create("이백 번째")

        assertThrows(DuplicateBookmarkFolderNameException::class.java) { create("이백 번째") }
    }

    @Test
    fun `폴더를 하나 지우면 다시 하나를 만들 수 있다`() {
        fillFolders(FOLDER_LIMIT - 1)
        val last = create("지울 폴더")
        bookmarkFolderService.deleteBookmarkFolder(me, last)

        create("새 폴더")

        assertThrows(BookmarkFolderLimitExceededException::class.java) { create("하나 더") }
    }

    @Test
    fun `남의 폴더 수는 내 한도에 들지 않는다`() {
        fillFolders(FOLDER_LIMIT, owner = other)

        create("내 첫 폴더")

        assertEquals(1, countFolders())
    }

    @Test
    fun `10분에 60번 검색한 회원의 다음 검색은 임베딩 없이 글자로 찾는다`() {
        fillEmbedWindows(me, hitCount = 59)

        assertEquals(1, searchCount(me))
        verify(geminiClient, times(1)).embedQuery(anyString())

        assertEquals(1, searchCount(me), "한도를 넘어도 오류 없이 글자가 맞는 글을 준다")
        verify(geminiClient, times(1)).embedQuery(anyString())
    }

    @Test
    fun `한도는 회원마다 따로 세고 검색어가 없으면 세지 않는다`() {
        fillEmbedWindows(me, hitCount = 60)

        searchCount(other)
        verify(geminiClient, times(1)).embedQuery(anyString())

        jdbc.update("DELETE FROM auth_rate_limits WHERE bucket_key = ?", embedKey(other))
        controller.getBookmarkedPosts("all", null, null, null, 10, authentication(other))
        assertEquals(0, countHits(other))
    }

    @Test
    fun `북마크함 검색은 회원의 몫만 쓰고 피드 검색의 몫은 쓰지 않는다`() {
        searchCount(me)

        // 피드 검색은 search-embed:ip:<IP>로 센다(PostController)
        val usedKeys = jdbc.queryForList("SELECT bucket_key FROM auth_rate_limits WHERE bucket_key LIKE 'search-embed:%'", String::class.java)
        assertEquals(listOf(embedKey(me)), usedKeys)
    }

    private fun create(name: String): UUID = controller.createBookmarkFolder(CreateBookmarkFolderRequest(name = name), authentication(me)).data.id

    private fun searchCount(userId: UUID): Int = controller
        .getBookmarkedPosts("all", null, "kotlin", null, 10, authentication(userId))
        .data
        .content
        .size

    private fun fillFolders(count: Int, owner: UUID = me) {
        jdbc.update("INSERT INTO bookmark_folders (id, user_id, name, sort_order) SELECT gen_random_uuid(), ?, 'f' || g, g FROM generate_series(1, ?) g", owner, count)
    }

    private fun fillEmbedWindows(userId: UUID, hitCount: Int) {
        listOf(0, EMBED_WINDOW_SECONDS).forEach { offset ->
            jdbc.update(
                "INSERT INTO auth_rate_limits (bucket_key, window_start, hit_count) " +
                    "VALUES (?, to_timestamp(floor(extract(epoch FROM now()) / ?) * ? + ?), ?)",
                embedKey(userId),
                EMBED_WINDOW_SECONDS,
                EMBED_WINDOW_SECONDS,
                offset,
                hitCount,
            )
        }
    }

    private fun embedKey(userId: UUID) = "search-embed:member:$userId"

    private fun authentication(userId: UUID) = UsernamePasswordAuthenticationToken(userId.toString(), null)

    private fun countFolders(): Int = jdbc.queryForObject("SELECT count(*) FROM bookmark_folders WHERE user_id = ?", Int::class.java, me)!!

    private fun countHits(userId: UUID): Int = jdbc.queryForObject("SELECT COALESCE(SUM(hit_count), 0) FROM auth_rate_limits WHERE bucket_key = ?", Int::class.java, embedKey(userId))!!

    private companion object {
        // 기대값은 요구(회원당 200개, 10분 60번)에서 온다 - 상수를 바꾸면 이 테스트가 실패해야 한다
        const val FOLDER_LIMIT = 200
        const val EMBED_WINDOW_SECONDS = 600
    }
}
