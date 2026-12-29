package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.exception.BookmarkLimitExceededException
import com.example.linksphere.global.exception.DuplicatePostException
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// 글 등록의 중복 방지를 실제 Postgres로 본다(docs/plans/2026-11-04-idempotent-create.md). 유니크 인덱스 대기·위반, advisory
// lock, 커밋 뒤에만 나가는 AI 이벤트는 mock으로 재현되지 않는다. 커밋이 겹쳐야 하므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
// 컨트롤러를 그대로 불러 사전 조회 → 등록 → 위반 뒤 재조회의 트랜잭션 경계가 운영과 같게 한다.
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostLookupService::class,
    PostSearchFlow::class,
    PostAIService::class,
    PostAIResultProcessor::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    AdvisoryLock::class,
    MemberService::class,
    PostDeleteFlow::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostIdempotencyIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var postMemoService: PostMemoService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var linkPreviewService: LinkPreviewService

    @MockitoBean private lateinit var categoryService: CategoryService

    @MockitoBean private lateinit var postCommentPort: PostCommentPort

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var postCategoryClassifier: PostCategoryClassifier

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val userId = UUID.randomUUID()
    private val otherUserId = UUID.randomUUID()
    private val url = "https://example.com/article"
    private val metadata = UrlMetadata(title = "제목", description = null, ogImage = null, tags = emptyList(), pageContent = "본문")
    private val executor = Executors.newFixedThreadPool(2)

    private val controller by lazy { PostController(postService, postMemoService, rateLimitService) }

    @BeforeEach
    fun seed() {
        listOf(userId, otherUserId).forEach {
            jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", it, "$it@example.com", it.toString())
        }
        `when`(urlMetadataExtractor.extract(anyString())).thenReturn(metadata)
    }

    @AfterEach
    fun cleanUp() {
        executor.shutdownNow()
        // bookmarks.user_id는 members로 cascade되지 않아 먼저 지운다
        jdbc.update("DELETE FROM bookmarks WHERE user_id IN (?, ?)", userId, otherUserId)
        jdbc.update("DELETE FROM members WHERE id IN (?, ?)", userId, otherUserId)
    }

    // 크롤링하는 동안에는 잠금을 쥐지 않아 겹친 요청도 저마다 크롤링한다(docs/plans/2026-12-16-crawl-outside-transaction.md). 글과 AI 분석은
    // 하나뿐이어야 한다
    @Test
    fun `같은 키로 겹친 같은 URL은 둘 다 크롤링해도 뒤 요청이 먼저 저장된 글을 받는다`() {
        val key = UUID.randomUUID()
        val overlap = overlapCrawls()

        val first = executor.submit<UUID> { create(key, url).also { overlap.firstSaved.countDown() } }
        overlap.firstCrawling.await(10, TimeUnit.SECONDS)
        val second = executor.submit<UUID> { create(key, url) }

        assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS))
        assertEquals(1, countPosts())
        verify(urlMetadataExtractor, times(2)).extract(url)
        verify(jobPublisher, times(1)).publish(anyString(), anyNonNull(), anyString())
    }

    // 내용이 달라 잠금을 비켜 가면 유니크 인덱스가 막는다. bookmark면 flush에서, 아니면 커밋에서 위반이 난다 - 어느 쪽이든 트랜잭션
    // 밖에서 잡혀 이긴 쪽 글을 돌려주고, 진 쪽의 AI 이벤트는 나가지 않아야 한다.
    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `같은 키가 잠금을 비켜 겹치면 유니크 위반 뒤 이긴 쪽 글을 돌려준다`(bookmark: Boolean) {
        val key = UUID.randomUUID()
        val bothCrawling = CyclicBarrier(2)
        doAnswer {
            bothCrawling.await(10, TimeUnit.SECONDS)
            metadata
        }.`when`(urlMetadataExtractor).extract(anyString())

        val first = executor.submit<UUID> { create(key, "$url/a", bookmark = bookmark) }
        val second = executor.submit<UUID> { create(key, "$url/b", bookmark = bookmark) }

        assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS))
        assertEquals(1, countPosts())
        verify(jobPublisher, times(1)).publish(anyString(), anyNonNull(), anyString())
    }

    @Test
    fun `다른 키로 겹친 같은 URL은 둘 다 크롤링해도 1행만 저장하고 뒤 요청은 DuplicatePostException이다`() {
        val overlap = overlapCrawls()

        val first = executor.submit<UUID> { create(UUID.randomUUID(), url).also { overlap.firstSaved.countDown() } }
        overlap.firstCrawling.await(10, TimeUnit.SECONDS)
        val second = executor.submit<UUID> { create(UUID.randomUUID(), url) }

        first.get(15, TimeUnit.SECONDS)
        val failure = assertThrows(ExecutionException::class.java) { second.get(15, TimeUnit.SECONDS) }
        assertInstanceOf(DuplicatePostException::class.java, failure.cause)
        assertEquals(1, countPosts())
        verify(urlMetadataExtractor, times(2)).extract(url)
    }

    // 두 요청이 크롤링을 동시에 마치면 시간 창 확인과 저장이 겹친다 - 잠금이 줄을 세우지 않으면 둘 다 "없음"을 보고 저장한다
    @Test
    fun `다른 키로 겹친 같은 URL이 동시에 크롤링을 마쳐도 하나만 저장한다`() {
        val bothCrawled = CyclicBarrier(2)
        doAnswer {
            bothCrawled.await(10, TimeUnit.SECONDS)
            metadata
        }.`when`(urlMetadataExtractor).extract(url)

        val results = List(2) { executor.submit<UUID> { create(UUID.randomUUID(), url) } }.map { runCatching { it.get(15, TimeUnit.SECONDS) } }

        assertEquals(1, results.count { it.isSuccess })
        assertInstanceOf(DuplicatePostException::class.java, results.firstNotNullOf { it.exceptionOrNull() }.cause)
        assertEquals(1, countPosts())
        verify(jobPublisher, times(1)).publish(anyString(), anyNonNull(), anyString())
    }

    @Test
    fun `완료 뒤 재전송은 크롤링·AI·한도 소모 없이 처음 글을 돌려준다`() {
        val key = UUID.randomUUID()
        val firstId = create(key, url)

        val resentId = create(key, url)

        assertEquals(firstId, resentId)
        assertEquals(1, countPosts())
        verify(urlMetadataExtractor, times(1)).extract(url)
        verify(jobPublisher, times(1)).publish(anyString(), anyNonNull(), anyString())
        verify(rateLimitService, times(1)).consume(anyString(), anyInt(), anyNonNull())
    }

    @Test
    fun `다른 회원의 같은 키는 별개의 글이다`() {
        val key = UUID.randomUUID()

        assertNotEquals(create(key, url), create(key, url, member = otherUserId))
        assertEquals(1, countPosts(userId))
        assertEquals(1, countPosts(otherUserId))
    }

    @Test
    fun `키가 null인 봇 경로는 같은 URL로 여러 행을 만들 수 있고 시간 창을 보지 않는다`() {
        postService.createPost(userId, PostCreateRequest(url = url))
        postService.createPost(userId, PostCreateRequest(url = url))

        assertEquals(2, countPosts())
    }

    @Test
    fun `다른 키로 1시간 안에 같은 URL을 다시 등록하면 크롤링도 AI도 없이 막힌다`() {
        create(UUID.randomUUID(), url)

        assertThrows(DuplicatePostException::class.java) { create(UUID.randomUUID(), url) }

        assertEquals(1, countPosts())
        verify(urlMetadataExtractor, times(1)).extract(url)
        verify(jobPublisher, times(1)).publish(anyString(), anyNonNull(), anyString())
    }

    @Test
    fun `1시간이 지나면 같은 URL을 다시 등록할 수 있다`() {
        create(UUID.randomUUID(), url)
        jdbc.update("UPDATE posts SET created_at = created_at - interval '61 minutes' WHERE user_id = ?", userId)

        create(UUID.randomUUID(), url)

        assertEquals(2, countPosts())
    }

    @Test
    fun `글을 지우면 같은 URL을 바로 다시 등록할 수 있다`() {
        val postId = create(UUID.randomUUID(), url)
        jdbc.update("DELETE FROM posts WHERE id = ?", postId)

        create(UUID.randomUUID(), url)

        assertEquals(1, countPosts())
    }

    @Test
    fun `다른 회원의 같은 URL은 시간 창에 걸리지 않는다`() {
        create(UUID.randomUUID(), url)

        create(UUID.randomUUID(), url, member = otherUserId)

        assertEquals(1, countPosts(otherUserId))
    }

    @Test
    fun `글을 수정해도 키는 그대로다`() {
        val key = UUID.randomUUID()
        val postId = create(key, url)

        postService.updatePost(postId, userId, PostUpdateRequest(title = "새 제목"))

        assertEquals(key, jdbc.queryForObject("SELECT idempotency_key FROM posts WHERE id = ?", UUID::class.java, postId))
    }

    // 북마크 저장 한도(docs/plans/2026-11-17-bookmark-limit-liked-filter.md) - 실패한 등록이 커밋되지 않아야 글도 키도 남지 않는다.
    // 테스트 트랜잭션 밖에서 실제로 커밋·롤백되는 것을 본다
    @Test
    fun `북마크 한도로 실패한 등록은 글과 키를 남기지 않아 같은 키로 북마크 없이 다시 등록할 수 있다`() {
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, is_private) " +
                "SELECT gen_random_uuid(), ?, 'https://example.com/seed/' || g, 'seed ' || g, false FROM generate_series(1, 10000) g",
            otherUserId,
        )
        jdbc.update("INSERT INTO bookmarks (user_id, post_id) SELECT ?, id FROM posts WHERE user_id = ?", userId, otherUserId)
        val key = UUID.randomUUID()

        assertThrows(BookmarkLimitExceededException::class.java) { create(key, url, bookmark = true) }

        assertEquals(0, countPosts())
        assertEquals(10_000, jdbc.queryForObject("SELECT COUNT(*) FROM bookmarks WHERE user_id = ?", Int::class.java, userId))

        create(key, url)

        assertEquals(1, countPosts())
    }

    private class Overlap {
        val firstCrawling = CountDownLatch(1)
        val bothCrawling = CountDownLatch(2)
        val firstSaved = CountDownLatch(1)
    }

    /** 두 요청이 함께 크롤링하게 하고, 나중에 시작한 쪽은 먼저 시작한 쪽이 저장된 뒤에 크롤링을 마치게 한다. */
    private fun overlapCrawls(): Overlap {
        val overlap = Overlap()
        val calls = AtomicInteger()
        doAnswer {
            val isFirst = calls.incrementAndGet() == 1
            overlap.firstCrawling.countDown()
            overlap.bothCrawling.countDown()
            check(overlap.bothCrawling.await(10, TimeUnit.SECONDS)) { "두 요청이 함께 크롤링하지 않았다" }

            if (!isFirst) {
                check(overlap.firstSaved.await(10, TimeUnit.SECONDS)) { "먼저 시작한 요청이 저장되지 않았다" }
            }
            metadata
        }.`when`(urlMetadataExtractor).extract(url)

        return overlap
    }

    private fun create(key: UUID, url: String, bookmark: Boolean = false, member: UUID = userId): UUID = controller
        .createPost(key, PostCreateRequest(url = url, bookmark = bookmark), UsernamePasswordAuthenticationToken(member.toString(), null))
        .data
        .id

    private fun countPosts(member: UUID = userId): Int = jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE user_id = ?", Int::class.java, member)!!

    private fun <T> anyNonNull(): T {
        ArgumentMatchers.any<T>()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }
}
