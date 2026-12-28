package com.example.linksphere.domain.comment

import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.infra.fcm.FcmNotificationService
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

// 댓글 횟수 한도를 실제 Postgres로 본다(docs/plans/2026-12-20-security-hardening.md Phase 2). 카운터는 별도 트랜잭션이라 댓글 저장이
// 실패해도 남아야 하고, 커밋이 있어야 보이므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다(CommentIdempotencyIntegrationTest와 같은 방식).
// 한도는 시각을 칸으로 나눠 센다. 테스트가 도는 사이 칸이 바뀌어도 결과가 같도록, 이번 칸과 다음 칸을 함께 채우고 합으로 센다.
@PostgresIntegrationTest
@Import(
    CommentService::class,
    NotificationService::class,
    NotificationFinder::class,
    NotificationCommentAdapter::class,
    CommentImageService::class,
    MyCommentFinder::class,
    CommentPostProcessService::class,
    AdvisoryLock::class,
    MemberService::class,
    PostLookupService::class,
    PostLinkParser::class,
    UploadedImageUrls::class,
    RateLimitService::class,
    CommentDeleteFlow::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentRateLimitIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    @MockitoBean private lateinit var fcmNotificationService: FcmNotificationService

    @MockitoBean private lateinit var urlMetadataExtractor: UrlMetadataExtractor

    private val userId = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val burstKey = "comment-burst:member:$userId"
    private val hourlyKey = "comment:member:$userId"
    private val controller by lazy { CommentController(commentService) }

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", userId, "$userId@example.com", userId.toString())
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", postId, userId)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
        jdbc.update("DELETE FROM auth_rate_limits WHERE bucket_key IN (?, ?)", burstKey, hourlyKey)
    }

    @Test
    fun `1분에 다섯 번 쓴 회원의 여섯 번째 댓글은 거절되고 한 시간 몫은 쓰지 않는다`() {
        fillWindows(burstKey, windowSeconds = 60, hitCount = 5)

        val exceeded = assertThrows(RateLimitExceededException::class.java) { createComment(UUID.randomUUID(), "여섯 번째") }

        assertTrue(requireNotNull(exceeded.retryAfterSeconds) in 1..60)
        assertEquals(0, countComments())
        assertEquals(10, countHits(burstKey), "한도까지 센 횟수는 남고, 막힌 시도는 되돌려져 쌓이지 않는다")
        assertEquals(0, countHits(hourlyKey))
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `한 시간에 예순 번 쓴 회원의 다음 댓글은 거절된다`() {
        fillWindows(hourlyKey, windowSeconds = 3600, hitCount = 60)

        val exceeded = assertThrows(RateLimitExceededException::class.java) { createComment(UUID.randomUUID(), "예순한 번째") }

        assertTrue(requireNotNull(exceeded.retryAfterSeconds) in 1..3600)
        assertEquals(0, countComments())
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `댓글과 답글을 한 카운터로 센다`() {
        val parentId = createComment(UUID.randomUUID(), "부모")

        controller.createReply(parentId, UUID.randomUUID(), CreateCommentRequest(content = "답글"), authentication())

        assertEquals(2, countHits(burstKey))
        assertEquals(2, countHits(hourlyKey))
    }

    @Test
    fun `같은 키로 다시 보낸 댓글은 세지 않는다`() {
        val key = UUID.randomUUID()
        val firstId = createComment(key, "내용")

        assertEquals(firstId, createComment(key, "내용"))

        assertEquals(1, countHits(burstKey))
        assertEquals(1, countHits(hourlyKey))
    }

    @Test
    fun `댓글 저장이 실패해도 시도한 횟수는 남는다`() {
        assertThrows(PostNotFoundException::class.java) { createComment(UUID.randomUUID(), "내용", target = UUID.randomUUID()) }

        assertEquals(1, countHits(burstKey))
        assertEquals(1, countHits(hourlyKey))
    }

    private fun fillWindows(bucketKey: String, windowSeconds: Int, hitCount: Int) {
        listOf(0, windowSeconds).forEach { offset ->
            jdbc.update(
                "INSERT INTO auth_rate_limits (bucket_key, window_start, hit_count) " +
                    "VALUES (?, to_timestamp(floor(extract(epoch FROM now()) / ?) * ? + ?), ?)",
                bucketKey,
                windowSeconds,
                windowSeconds,
                offset,
                hitCount,
            )
        }
    }

    private fun createComment(key: UUID, content: String, target: UUID = postId): UUID = controller
        .createComment(target, key, CreateCommentRequest(content = content), authentication())
        .data
        .id

    private fun authentication() = UsernamePasswordAuthenticationToken(userId.toString(), null)

    private fun countComments(): Int = requireNotNull(jdbc.queryForObject("SELECT COUNT(*) FROM comments WHERE user_id = ?", Int::class.java, userId))

    private fun countHits(bucketKey: String): Int = requireNotNull(jdbc.queryForObject("SELECT COALESCE(SUM(hit_count), 0) FROM auth_rate_limits WHERE bucket_key = ?", Int::class.java, bucketKey))
}
