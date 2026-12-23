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

/** 나만 보는 메모를 등록·수정·검색·응답까지 실제 Postgres로 본다(docs/plans/2026-12-23-post-memo.md). */
@PostgresIntegrationTest
@Import(
    PostService::class,
    PostWriteProcessor::class,
    PostSearchFlow::class,
    PostResponseAssembler::class,
    PostInteractionAdapter::class,
    CommentCountAdapter::class,
    CategoryService::class,
    MemberService::class,
)
class PostMemoIntegrationTest {

    @Autowired private lateinit var postService: PostService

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

    @BeforeEach
    fun seed() {
        listOf(writer to "writer", reader to "reader").forEach { (id, nickname) ->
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

    private fun create(memo: String?, url: String = "https://example.com/place") = postService.createPost(writer, PostCreateRequest(url = url, memo = memo))

    private fun update(id: UUID, request: PostUpdateRequest) = postService.updatePost(id, writer, request)

    private fun feed(viewer: UUID?, search: String? = null) = postService.getPostsByCursor(null, search, null, null, null, 20, viewer).content

    private fun countMemos(): Int = jdbc.queryForObject("SELECT count(*) FROM post_memos", Int::class.java)!!

    private companion object {
        const val MEMO = "부모님 생신 때 갈 곳"
    }
}
