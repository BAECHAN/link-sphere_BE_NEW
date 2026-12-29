package com.example.linksphere.domain.comment

import com.amazonaws.serverless.proxy.model.AwsProxyResponse
import com.amazonaws.serverless.proxy.model.Headers
import com.example.linksphere.FunctionUrlResponse
import com.example.linksphere.domain.linkpreview.LinkPreviewLimits
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentLimitExceededException
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.fcm.FcmNotificationService
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.test.context.bean.override.mockito.MockitoBean
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.util.UUID

// 글 하나에 달 수 있는 댓글의 한도(CommentLimits)를 실제 Postgres에서 본다(docs/plans/2026-12-29-usage-limits.md). 본문 합계를 DB가
// 바이트로 세므로 mock으로는 확인할 수 없다.
@PostgresIntegrationTest
@Import(
    CommentService::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    CommentImageService::class,
    MyCommentFinder::class,
    AdvisoryLock::class,
    MemberService::class,
    PostLookupService::class,
    PostLinkParser::class,
    UploadedImageUrls::class,
    CommentDeleteFlow::class,
)
class CommentPostLimitIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var fcmNotificationService: FcmNotificationService

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    private val me = UUID.randomUUID()
    private val writer = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val otherPostId = UUID.randomUUID()

    private val controller by lazy { CommentController(commentService) }

    @BeforeEach
    fun seed() {
        listOf(me, writer).forEach {
            jdbc.update("INSERT INTO members (id, email, nickname, password, email_verified) VALUES (?, ?, ?, 'enc', true)", it, "$it@example.com", it.toString())
        }
        listOf(postId, otherPostId).forEach {
            jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", it, writer)
        }
    }

    @Test
    fun `댓글이 499개인 글에는 하나를 더 달 수 있고 그다음은 막힌다`() {
        fill(count = COUNT_LIMIT - 1)

        create("오백 번째")

        assertThrows(CommentLimitExceededException::class.java) { create("오백한 번째") }
        assertEquals(COUNT_LIMIT, listed().size)
    }

    @Test
    fun `답글도 개수에 들어가고 찬 글에는 답글도 달 수 없다`() {
        val parent = insertComment("부모")
        fill(count = COUNT_LIMIT - 2)
        reply(parent, "답글")

        assertThrows(CommentLimitExceededException::class.java) { reply(parent, "하나 더") }
        assertThrows(CommentLimitExceededException::class.java) { create("댓글") }
    }

    @Test
    fun `본문 합계는 바이트로 세어 딱 맞으면 달리고 1바이트라도 넘으면 막힌다`() {
        fill(count = 100, content = "a".repeat(4_999))
        // 100바이트가 남았다. 한글은 글자마다 3바이트다
        assertThrows(CommentLimitExceededException::class.java) { create("가".repeat(33) + "ab") }

        create("가".repeat(33) + "a")

        assertThrows(CommentLimitExceededException::class.java) { create("b") }
    }

    @Test
    fun `지운 댓글과 숨긴 댓글은 세지 않아 숨기면 자리가 다시 난다`() {
        fill(count = COUNT_LIMIT)
        assertThrows(CommentLimitExceededException::class.java) { create("막힘") }

        updateOne("hidden_reason = 'SPAM'")
        create("숨긴 자리")
        assertThrows(CommentLimitExceededException::class.java) { create("다시 막힘") }

        updateOne("is_deleted = true, content = ''")
        create("지운 자리")
        assertThrows(CommentLimitExceededException::class.java) { create("또 막힘") }
    }

    @Test
    fun `다른 글의 댓글은 세지 않는다`() {
        fill(count = COUNT_LIMIT, target = otherPostId)

        create("이 글은 비어 있다")

        assertEquals(1, listed().size)
    }

    @Test
    fun `찬 글이어도 같은 키로 다시 보낸 댓글은 처음 댓글을 돌려준다`() {
        fill(count = COUNT_LIMIT - 1)
        val key = UUID.randomUUID()
        val first = create("마지막 자리", key)

        assertEquals(first, create("마지막 자리", key))
        assertEquals(first, commentService.createComment(postId, me, "마지막 자리", null, key).id)
    }

    @Test
    fun `합계가 찬 글의 댓글은 짧게나 같은 길이로는 고치고 더 길게는 못 고친다`() {
        val mine = insertComment("a".repeat(5_000), author = me)
        fill(count = 99, content = "a".repeat(5_000))

        assertThrows(CommentLimitExceededException::class.java) { update(mine, "b".repeat(5_001)) }
        assertEquals("a".repeat(5_000), listed().single { it.id == mine }.content)

        update(mine, "b".repeat(5_000))
        update(mine, "짧게")
        update(mine, "c".repeat(5_000))

        assertThrows(CommentLimitExceededException::class.java) { update(mine, "c".repeat(5_001)) }
    }

    @Test
    fun `숨긴 댓글을 되돌려 합계가 한도를 넘은 글에서도 짧게는 고친다`() {
        val mine = insertComment("a".repeat(5_000), author = me)
        fill(count = 100, content = "a".repeat(5_000))

        update(mine, "b".repeat(4_999))

        assertEquals("b".repeat(4_999), listed().single { it.id == mine }.content)
    }

    @Test
    fun `개수만 찬 글의 댓글은 더 길게도 고친다`() {
        val mine = insertComment("a", author = me)
        fill(count = COUNT_LIMIT - 1)

        update(mine, "더 길게 고친 댓글")

        assertEquals("더 길게 고친 댓글", listed().single { it.id == mine }.content)
    }

    @Test
    fun `한도까지 채운 목록도 Lambda 응답 6MB 안에 든다`() {
        val korean = responseBytes("가".repeat(333) + "a", withCard = false)
        val koreanWithCards = responseBytes("가".repeat(333) + "a", withCard = true)
        val quotes = responseBytes("\"".repeat(1_000), withCard = false)
        val controls = responseBytes("\u0001".repeat(1_000), withCard = false)

        assertTrue(korean < LAMBDA_RESPONSE_LIMIT, "$korean")
        assertTrue(koreanWithCards < LAMBDA_RESPONSE_LIMIT, "$koreanWithCards")
        assertTrue(quotes < LAMBDA_RESPONSE_LIMIT, "$quotes")
        assertTrue(controls < LAMBDA_RESPONSE_LIMIT, "$controls")
    }

    // LambdaHandler와 같은 순서로 만든다 - 응답 JSON이 문자열로 한 번 더 감싸여 따옴표 같은 글자가 늘어난다
    private fun responseBytes(content: String, withCard: Boolean): Int {
        jdbc.update("DELETE FROM comments WHERE post_id = ?", postId)
        fill(count = COUNT_LIMIT, content = content)

        if (withCard) {
            jdbc.update(
                "UPDATE comments SET link_url = 'https://example.com/a', link_title = ?, link_description = ?, link_og_image = ? WHERE post_id = ?",
                "가".repeat(LinkPreviewLimits.MAX_TITLE_LENGTH),
                "가".repeat(LinkPreviewLimits.MAX_DESCRIPTION_LENGTH),
                "a".repeat(LinkPreviewLimits.MAX_IMAGE_URL_LENGTH),
                postId,
            )
        }

        val mapper = jacksonObjectMapper()
        val body = mapper.writeValueAsString(ApiResponse(200, "댓글 조회 성공", listed()))

        return mapper.writeValueAsBytes(FunctionUrlResponse.from(AwsProxyResponse(200, Headers(), body))).size
    }

    private fun fill(count: Int, content: String = "a", target: UUID = postId) {
        jdbc.update(
            "INSERT INTO comments (post_id, user_id, content) SELECT ?, ?, ? FROM generate_series(1, ?)",
            target,
            writer,
            content,
            count,
        )
    }

    private fun insertComment(content: String, author: UUID = writer): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO comments (id, post_id, user_id, content) VALUES (?, ?, ?, ?)", id, postId, author, content)

        return id
    }

    private fun updateOne(set: String) {
        val updated =
            jdbc.update(
                "UPDATE comments SET $set WHERE id = (SELECT id FROM comments WHERE post_id = ? AND user_id = ? AND hidden_reason IS NULL AND NOT is_deleted LIMIT 1)",
                postId,
                writer,
            )
        assertEquals(1, updated)
    }

    private fun create(content: String, key: UUID = UUID.randomUUID()): UUID = controller
        .createComment(postId, key, CreateCommentRequest(content = content), authentication())
        .data
        .id

    private fun reply(parentId: UUID, content: String): UUID = controller
        .createReply(parentId, UUID.randomUUID(), CreateCommentRequest(content = content), authentication())
        .data
        .id

    private fun update(commentId: UUID, content: String) {
        controller.updateComment(commentId, CreateCommentRequest(content = content), authentication())
    }

    private fun listed(): List<CommentResponse> = commentService.getComments(postId, me)

    private fun authentication() = UsernamePasswordAuthenticationToken(me.toString(), null)

    private companion object {
        // 기대값은 요구(글당 500개, 합계 500KB)에서 온다 - 상수를 바꾸면 이 테스트가 실패해야 한다
        const val COUNT_LIMIT = 500

        // https://docs.aws.amazon.com/lambda/latest/dg/gettingstarted-limits.html
        const val LAMBDA_RESPONSE_LIMIT = 6 * 1024 * 1024
    }
}
