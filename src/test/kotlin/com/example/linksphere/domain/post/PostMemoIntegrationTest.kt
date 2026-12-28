package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.comment.CommentCountAdapter
import com.example.linksphere.domain.interaction.PostInteractionAdapter
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * 나만 보는 메모를 등록·수정·메모 저장 API·검색·응답까지 실제 Postgres로 본다(docs/plans/2026-12-23-post-memo.md,
 * docs/plans/2026-12-23-post-memo-any-post.md).
 */
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostAIAnalysisLogService::class,
    PostMemoService::class,
    PostLookupService::class,
    PostSearchFlow::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    CommentCountAdapter::class,
    CategoryService::class,
    MemberService::class,
    PostDeleteFlow::class,
)
class PostMemoIntegrationTest {

    @Autowired private lateinit var postService: PostService

    @Autowired private lateinit var postMemoService: PostMemoService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var postRepository: PostRepository

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    @MockitoBean private lateinit var safeUrlValidator: SafeUrlValidator

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var linkPreviewService: LinkPreviewService

    @MockitoBean private lateinit var advisoryLock: AdvisoryLock

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val writer = UUID.randomUUID()
    private val reader = UUID.randomUUID()
    private val outsider = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        listOf(writer to "writer", reader to "reader", outsider to "outsider").forEach { (id, nickname) ->
            jdbc.update("INSERT INTO members (id, nickname, email_verified) VALUES (?, ?, true)", id, nickname)
        }
        `when`(urlMetadataExtractor.extract(anyString())).thenReturn(UrlMetadata(title = "한빛식당", description = null, ogImage = null, tags = listOf("naver.me"), pageContent = null))
    }

    @Test
    fun `등록하며 적은 메모는 앞뒤 공백을 떼고 쓴 사람의 응답에만 실린다`() {
        val created = create("  $MEMO ")

        assertEquals(MEMO, created.memo)
        assertEquals(MEMO, postService.getPostById(created.id, writer).memo)
        assertNull(postService.getPostById(created.id, reader).memo)
        assertNull(postService.getPostById(created.id, null).memo)
        assertEquals(listOf(MEMO), feed(writer).map { it.memo })
        assertEquals(listOf(null), feed(reader).map { it.memo })
        assertEquals(listOf(null), feed(null).map { it.memo })
    }

    @Test
    fun `메모로 찾은 글은 의미 검색이 아니라 메모로 걸렸다고 알린다`() {
        create(MEMO)

        val found = feed(writer, search = "생신").single()

        assertTrue(found.isMemoMatch)
        assertFalse(found.isSemanticMatch)
        assertFalse(feed(writer).single().isMemoMatch)
        assertEquals(emptyList<PostResponse>(), feed(reader, search = "생신"))
        assertEquals(emptyList<PostResponse>(), feed(null, search = "생신"))
        // 남이 제목으로 찾으면 글은 나오지만 메모가 있다는 것도 드러나지 않는다
        assertEquals(listOf(null to false), feed(reader, search = "식당").map { it.memo to it.isMemoMatch })
    }

    @Test
    fun `메모를 안 보낸 수정은 그대로 두고 빈 글자를 보내면 지운다`() {
        val id = create(MEMO).id

        assertEquals(MEMO, update(id, PostUpdateRequest(title = "새 제목")).memo)
        assertEquals("회식", update(id, PostUpdateRequest(memo = "회식")).memo)
        assertNull(update(id, PostUpdateRequest(memo = "  ")).memo)
        assertEquals(0, countMemos())
    }

    @Test
    fun `링크를 바꿔도 메모는 남는다`() {
        val id = create(MEMO).id

        assertEquals(MEMO, update(id, PostUpdateRequest(url = "https://example.com/new", title = "")).memo)
    }

    @Test
    fun `메모를 비워 등록하면 행을 만들지 않는다`() {
        assertNull(create(" ").memo)
        assertNull(create(null, "https://example.com/other").memo)
        assertEquals(0, countMemos())
    }

    // 이모지는 UTF-16으로 두 자리지만 한 글자로 센다
    @Test
    fun `200자까지 저장하고 201자는 거절한다`() {
        val longest = "😀".repeat(200)
        val id = create(longest).id

        assertEquals(longest, postService.getPostById(id, writer).memo)
        assertThrows(InvalidInputException::class.java) { update(id, PostUpdateRequest(memo = "가".repeat(201))) }
        assertThrows(InvalidInputException::class.java) { create("가".repeat(201), "https://example.com/other") }
    }

    @Test
    fun `글을 지우면 메모도 지워진다`() {
        val id = create(MEMO).id

        postService.deletePost(id, writer)
        postRepository.flush()

        assertEquals(0, countMemos())
    }

    @Test
    fun `남의 글에 적은 메모는 적은 사람에게만 보인다`() {
        val id = create(null).id

        assertEquals("회식", save(id, reader, "  회식 "))

        assertEquals("회식", postService.getPostById(id, reader).memo)
        assertEquals(listOf("회식"), feed(reader).map { it.memo })
        assertEquals(listOf("회식" to true), feed(reader, search = "회식").map { it.memo to it.isMemoMatch })
        // 글쓴이도 자기 글에 남이 메모를 적은 것을 알 수 없다
        listOf(writer, outsider, null).forEach { other ->
            assertNull(postService.getPostById(id, other).memo)
            assertEquals(listOf(null), feed(other).map { it.memo })
            assertEquals(emptyList<PostResponse>(), feed(other, search = "회식"))
            assertEquals(listOf(null to false), feed(other, search = "식당").map { it.memo to it.isMemoMatch })
        }
    }

    @Test
    fun `같은 글에 두 사람이 적은 메모는 서로 덮지 않는다`() {
        val id = create(MEMO).id

        save(id, reader, "회식")
        save(id, writer, "새로 적음")
        save(id, reader, "")

        assertEquals("새로 적음", postService.getPostById(id, writer).memo)
        assertNull(postService.getPostById(id, reader).memo)
    }

    @Test
    fun `같은 메모를 두 번 저장해도 한 행이고 다시 저장하면 바뀐다`() {
        val id = create(null).id

        repeat(2) { assertEquals("첫 줄\n둘째 줄", save(id, reader, "첫 줄\n둘째 줄")) }
        assertEquals(1, countMemos())
        assertEquals("고침", save(id, reader, "고침"))
        assertEquals("고침", postService.getPostById(id, reader).memo)
    }

    @Test
    fun `없는 글과 남의 비공개 글에는 똑같이 글이 없다고 답한다`() {
        val id = create(null).id
        postService.updatePostVisibility(id, writer, PostVisibilityUpdateRequest(isPrivate = true))
        postRepository.flush()

        assertThrows(PostNotFoundException::class.java) { save(id, reader, "회식") }
        assertThrows(PostNotFoundException::class.java) { save(UUID.randomUUID(), reader, "회식") }
        assertEquals("내 글", save(id, writer, "내 글"))
        assertEquals(1, countMemos())
    }

    @Test
    fun `글이 비공개로 바뀌어도 적어 둔 내 메모는 지울 수 있다`() {
        val id = create(null).id
        save(id, reader, "회식")
        postService.updatePostVisibility(id, writer, PostVisibilityUpdateRequest(isPrivate = true))
        postRepository.flush()

        assertNull(save(id, reader, "  "))
        assertEquals(0, countMemos())
    }

    @Test
    fun `메모 저장도 200자까지 받고 201자는 저장된 메모를 건드리지 않는다`() {
        val id = create(null).id
        val longest = "😀".repeat(200)

        assertEquals(longest, save(id, reader, longest))
        assertThrows(InvalidInputException::class.java) { save(id, reader, "가".repeat(201)) }
        assertEquals(longest, postService.getPostById(id, reader).memo)
    }

    @Test
    fun `글쓴이가 글을 지우면 남이 적은 메모도 지워진다`() {
        val id = create(MEMO).id
        save(id, reader, "회식")

        postService.deletePost(id, writer)
        postRepository.flush()

        assertEquals(0, countMemos())
    }

    private fun save(id: UUID, userId: UUID, memo: String) = postMemoService.updateMemo(id, userId, PostMemoUpdateRequest(memo)).memo

    private fun create(memo: String?, url: String = "https://example.com/place") = postService.createPost(writer, PostCreateRequest(url = url, memo = memo))

    private fun update(id: UUID, request: PostUpdateRequest) = postService.updatePost(id, writer, request)

    private fun feed(viewer: UUID?, search: String? = null) = postService.getPostsByCursor(null, search, null, null, null, 20, viewer).content

    private fun countMemos(): Int = jdbc.queryForObject("SELECT count(*) FROM post_memos", Int::class.java)!!

    private companion object {
        const val MEMO = "부모님 생신 때 갈 곳"
    }
}
