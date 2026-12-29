package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentRepository
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostRepository
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.AppealNotPendingException
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.ContentNotHiddenException
import com.example.linksphere.global.exception.PostHiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * 숨기기와 신고가 다른 요청과 겹쳐도 숨김이 풀리거나 처리 전인 신고가 남지 않고, 어느 쪽도 뜻밖에 실패하지 않는지 실제 Postgres로 본다. 먼저 시작한 요청이 커밋하기 전에
 * 다른 스레드에서 겹치는 요청을 보내고, 끝나거나 잠금을 기다리기 시작하면 먼저 시작한 쪽을 커밋한다. 두 커밋이 실제로 겹쳐야 하므로
 * 테스트 트랜잭션 밖에서 돌고 끝나면 지운다(CommentDeleteConcurrencyIntegrationTest와 같은 방식).
 */
@ModerationIntegrationTest
@Import(CommentService::class, MyCommentFinder::class, PostLinkParser::class)
@TestPropertySource(properties = ["app.frontend.url=https://linksphere.click"])
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Timeout(30)
class ContentHideConcurrencyIntegrationTest {

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var reportService: ReportService

    @Autowired private lateinit var reportAdminService: ReportAdminService

    @Autowired private lateinit var appealService: AppealService

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var postRepository: PostRepository

    @Autowired private lateinit var commentRepository: CommentRepository

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val reporter = UUID.randomUUID()
    private val post = UUID.randomUUID()
    private val comment = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        mapOf(admin to "ADMIN", author to "USER", reporter to "USER").forEach { (id, role) ->
            jdbc.update("INSERT INTO members (id, email, nickname, role, email_verified) VALUES (?, ?, ?, ?, true)", id, "$id@example.com", id.toString(), role)
        }
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', '처음 제목')", post, author)
        jdbc.update("INSERT INTO comments (id, post_id, user_id, content) VALUES (?, ?, ?, '처음 내용')", comment, post, author)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM content_reports WHERE author_id = ?", author)
        jdbc.update("DELETE FROM content_hides WHERE author_id = ?", author)
        jdbc.update("DELETE FROM admin_actions WHERE actor_id = ?", admin)
        jdbc.update("DELETE FROM members WHERE id IN (?, ?, ?)", admin, author, reporter)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `두 탭에서 함께 숨기면 먼저 누른 이유와 기록 하나만 남고 둘 다 성공한다`(type: ModerationTarget) {
        val target = if (type == ModerationTarget.POST) post else comment

        val failure = overlap({ hide(type, target, HideReason.SPAM) }) { hide(type, target, HideReason.ABUSE) }

        assertNull(failure)
        assertEquals("SPAM", hiddenReasonOf(type, target))
        assertEquals(listOf("SPAM"), hidesOf(target))
        assertEquals(1, actionCountOf(target))
    }

    // 앞의 요청이 끝나기 전에는 바뀐 값이 보이지 않는다 - 대상을 잠그지 않으면 뒤의 요청이 할 일이 없다고 여기고 성공으로 끝난다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기는 사이 되돌리면 되돌린 상태로 끝난다`(type: ModerationTarget) {
        val target = if (type == ModerationTarget.POST) post else comment

        val failure = overlap({ hide(type, target) }) { restore(type, target) }

        assertNull(failure)
        assertNull(hiddenReasonOf(type, target))
        assertEquals(emptyList<String>(), hidesOf(target))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `되돌리는 사이 다시 숨기면 숨긴 상태로 끝난다`(type: ModerationTarget) {
        val target = if (type == ModerationTarget.POST) post else comment
        hide(type, target, HideReason.SPAM)

        val failure = overlap({ restore(type, target) }) { hide(type, target, HideReason.ABUSE) }

        assertNull(failure)
        assertEquals("ABUSE", hiddenReasonOf(type, target))
        assertEquals(listOf("ABUSE"), hidesOf(target))
    }

    // 글과 댓글을 잠그지 않고 읽었다가 저장하는 길이 새로 생겨도 숨김은 남아야 한다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `읽어 둔 사이 숨기면 옛 값을 저장해도 숨김이 풀리지 않는다`(type: ModerationTarget) {
        val target = if (type == ModerationTarget.POST) post else comment

        TransactionTemplate(transactionManager).executeWithoutResult {
            val stalePost = postRepository.findById(post).orElseThrow()
            val staleComment = commentRepository.findById(comment).orElseThrow()
            CompletableFuture.runAsync { hide(type, target) }.get(10, TimeUnit.SECONDS)
            stalePost.title = "고친 글"
            staleComment.content = "고친 글"
        }

        assertEquals("고친 글", jdbc.queryForObject("SELECT title FROM posts WHERE id = ?", String::class.java, post))
        assertEquals("고친 글", jdbc.queryForObject("SELECT content FROM comments WHERE id = ?", String::class.java, comment))
        assertEquals("SPAM", hiddenReasonOf(type, target))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `댓글을 고치는 요청과 겹쳐도 고친 내용과 숨김이 함께 남는다`(hideFirst: Boolean) {
        val hide = { hide(ModerationTarget.COMMENT, comment) }
        val update: () -> Unit = { commentService.updateComment(comment, author, "고친 내용", null) }

        val failure = if (hideFirst) overlap(hide, update) else overlap(update, hide)

        assertNull(failure)
        assertEquals("고친 내용", jdbc.queryForObject("SELECT content FROM comments WHERE id = ?", String::class.java, comment))
        assertEquals("SPAM", hiddenReasonOf(ModerationTarget.COMMENT, comment))
    }

    @Test
    fun `글을 숨기는 사이 글쓴이가 지우면 글은 지워지고 숨긴 기록은 남는다`() {
        val failure = overlap({ hide(ModerationTarget.POST, post) }, ::deletePost)

        assertNull(failure)
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Int::class.java, post))
        assertEquals(listOf("SPAM"), hidesOf(post))
    }

    @Test
    fun `글쓴이가 지우는 사이 숨기면 없는 글로 답하고 기록이 남지 않는다`() {
        val failure = overlap(::deletePost) { hide(ModerationTarget.POST, post) }

        assertInstanceOf(PostNotFoundException::class.java, failure)
        assertEquals(emptyList<String>(), hidesOf(post))
        assertEquals(0, actionCountOf(post))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `답글이 있는 댓글을 지우는 요청과 겹쳐도 남은 자리에 숨긴 이유가 없다`(hideFirst: Boolean) {
        jdbc.update("INSERT INTO comments (id, post_id, user_id, parent_id, content) VALUES (?, ?, ?, ?, '답글')", UUID.randomUUID(), post, author, comment)
        val hide = { hide(ModerationTarget.COMMENT, comment) }
        val delete = { commentService.deleteComment(comment, author) }

        val failure = if (hideFirst) overlap(hide, delete) else overlap(delete, hide)

        if (hideFirst) {
            assertNull(failure)
        } else {
            assertInstanceOf(CommentNotFoundException::class.java, failure)
        }
        assertEquals(true, jdbc.queryForObject("SELECT is_deleted FROM comments WHERE id = ?", Boolean::class.java, comment))
        assertNull(hiddenReasonOf(ModerationTarget.COMMENT, comment))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `댓글을 숨기는 요청과 겹쳐도 글 삭제는 실패하지 않는다`(hideFirst: Boolean) {
        val hide = { hide(ModerationTarget.COMMENT, comment) }

        val failure = if (hideFirst) overlap(hide, ::deletePost) else overlap(::deletePost, hide)

        if (hideFirst) {
            assertNull(failure)
        } else {
            assertInstanceOf(CommentNotFoundException::class.java, failure)
        }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Int::class.java, post))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comments WHERE id = ?", Int::class.java, comment))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `신고하는 사이 숨기면 그 신고까지 닫힌다`(type: ModerationTarget) {
        val target = targetOf(type)

        val failure = overlap({ report(type, target) }) { hide(type, target) }

        assertNull(failure)
        assertEquals(listOf("HIDDEN"), resolutionsOf(target))
    }

    // 앞의 숨기기가 끝나기 전에는 아직 보이는 글이다 - 대상을 잠그지 않으면 신고가 저장돼 처리 전으로 남는다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기는 사이 신고하면 볼 수 없는 것으로 답하고 신고가 남지 않는다`(type: ModerationTarget) {
        val target = targetOf(type)

        val failure = overlap({ hide(type, target) }) { report(type, target) }

        assertEquals(if (type == ModerationTarget.POST) PostHiddenException::class else CommentNotFoundException::class, failure?.let { it::class })
        assertEquals(emptyList<String>(), resolutionsOf(target))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `완전히 지우는 사이 신고하면 없는 것으로 답하고 신고가 남지 않는다`(type: ModerationTarget) {
        val target = targetOf(type)

        val failure = overlap({ contentHideService.delete(admin, type, target) }) { report(type, target) }

        assertEquals(if (type == ModerationTarget.POST) PostNotFoundException::class else CommentNotFoundException::class, failure?.let { it::class })
        assertEquals(emptyList<String>(), resolutionsOf(target))
    }

    @Test
    fun `같은 신고를 두 번 함께 보내도 한 건이고 둘 다 성공한다`() {
        val failure = overlap({ report(ModerationTarget.POST, post) }) { report(ModerationTarget.POST, post) }

        assertNull(failure)
        assertEquals(listOf("처리 전"), resolutionsOf(post))
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `두 탭에서 숨기기와 문제없음을 함께 누르면 먼저 누른 쪽의 결과로 한 번만 닫힌다`(hideFirst: Boolean) {
        report(ModerationTarget.POST, post)
        val reportIds = jdbc.queryForList("SELECT id FROM content_reports WHERE target_id = ?", UUID::class.java, post).filterNotNull()
        val hide = { hide(ModerationTarget.POST, post) }
        val dismiss = { reportAdminService.dismiss(admin, reportIds) }

        val failure = if (hideFirst) overlap(hide, dismiss) else overlap(dismiss, hide)

        assertNull(failure)
        assertEquals(listOf(if (hideFirst) "HIDDEN" else "NO_VIOLATION"), resolutionsOf(post))
        assertEquals("SPAM", hiddenReasonOf(ModerationTarget.POST, post))
        assertEquals(if (hideFirst) 1 else 2, actionCountOf(post))
        // 닫은 요청만 알린다. 둘 다 알리면 신고 하나에 답이 두 번 간다
        assertEquals(listOf(if (hideFirst) "REPORT_HIDDEN" else "REPORT_NO_VIOLATION"), notificationsOf(reporter))
    }

    // 되돌린 글에 "그대로 숨겨 두기로 했어요"가 가거나, 그대로 둔다고 알린 뒤 답이 사라지면 안 된다
    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `두 탭에서 되돌리기와 그대로 두기를 함께 누르면 되돌린 뒤에는 답이 남지 않는다`(restoreFirst: Boolean) {
        hide(ModerationTarget.POST, post)
        appeal()
        val hideId = jdbc.queryForObject("SELECT id FROM content_hides WHERE target_id = ?", UUID::class.java, post)!!
        val restore = { restore(ModerationTarget.POST, post) }
        val reject = { appealService.reject(admin, hideId, AppealRejectRequest("그대로 둘게요")) }

        val failure = if (restoreFirst) overlap(restore, reject) else overlap(reject, restore)

        if (restoreFirst) {
            assertInstanceOf(AppealNotPendingException::class.java, failure)
        } else {
            assertNull(failure)
        }
        assertNull(hiddenReasonOf(ModerationTarget.POST, post))
        assertEquals(
            if (restoreFirst) listOf("CONTENT_HIDDEN", "CONTENT_RESTORED") else listOf("APPEAL_REJECTED", "CONTENT_HIDDEN", "CONTENT_RESTORED"),
            notificationsOf(author),
        )
    }

    @Test
    fun `같은 요청에 두 탭에서 함께 답하면 먼저 누른 답만 남고 한 번만 알린다`() {
        hide(ModerationTarget.POST, post)
        appeal()
        val hideId = jdbc.queryForObject("SELECT id FROM content_hides WHERE target_id = ?", UUID::class.java, post)!!

        val failure = overlap({ appealService.reject(admin, hideId, AppealRejectRequest("먼저")) }) { appealService.reject(admin, hideId, AppealRejectRequest("나중")) }

        assertInstanceOf(AppealNotPendingException::class.java, failure)
        assertEquals("먼저", jdbc.queryForObject("SELECT appeal_answer FROM content_hides WHERE id = ?", String::class.java, hideId))
        assertEquals(listOf("APPEAL_REJECTED", "CONTENT_HIDDEN"), notificationsOf(author))
    }

    @Test
    fun `되돌리는 사이 다시 봐 달라고 하면 숨겨져 있지 않다고 답한다`() {
        hide(ModerationTarget.POST, post)

        val failure = overlap({ restore(ModerationTarget.POST, post) }) { appeal() }

        assertInstanceOf(ContentNotHiddenException::class.java, failure)
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM content_hides WHERE target_id = ? AND appealed_at IS NOT NULL", Int::class.java, post))
    }

    @Test
    fun `같은 이의를 두 번 함께 보내도 둘 다 성공하고 먼저 보낸 글이 남는다`() {
        hide(ModerationTarget.POST, post)

        val failure = overlap({ appeal("먼저") }) { appeal("나중") }

        assertNull(failure)
        assertEquals("먼저", jdbc.queryForObject("SELECT appeal_message FROM content_hides WHERE target_id = ?", String::class.java, post))
    }

    /** first의 트랜잭션이 끝나기 전에 second를 다른 스레드에서 보낸다. second가 던진 예외를 돌려주고, 성공했으면 null이다. */
    private fun overlap(first: () -> Unit, second: () -> Unit): Throwable? {
        lateinit var overlapping: CompletableFuture<Void>

        TransactionTemplate(transactionManager).executeWithoutResult {
            first()
            overlapping = CompletableFuture.runAsync(second)
            awaitFinishedOrBlocked(overlapping)
        }

        return runCatching { overlapping.get(10, TimeUnit.SECONDS) }.exceptionOrNull()?.let { it.cause ?: it }
    }

    private fun awaitFinishedOrBlocked(task: CompletableFuture<Void>) {
        while (!task.isDone && jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java) == 0) {
            Thread.sleep(20)
        }
    }

    private fun targetOf(type: ModerationTarget): UUID = if (type == ModerationTarget.POST) post else comment

    private fun report(type: ModerationTarget, target: UUID) = reportService.report(reporter, ReportRequest(type, target, ReportReason.SPAM))

    private fun resolutionsOf(target: UUID): List<String> = jdbc.queryForList("SELECT coalesce(resolution, '처리 전') FROM content_reports WHERE target_id = ?", String::class.java, target).filterNotNull()

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason = HideReason.SPAM) = contentHideService.hide(admin, type, target, ContentHideRequest(reason))

    private fun restore(type: ModerationTarget, target: UUID) = contentHideService.restore(admin, type, target)

    private fun appeal(message: String = "다시 봐 주세요") = appealService.appeal(author, AppealRequest(ModerationTarget.POST, post, message))

    private fun notificationsOf(member: UUID): List<String> = jdbc.queryForList("SELECT type FROM notifications WHERE recipient_id = ? ORDER BY type", String::class.java, member).filterNotNull()

    private fun deletePost() {
        jdbc.update("DELETE FROM posts WHERE id = ?", post)
    }

    private fun hiddenReasonOf(type: ModerationTarget, target: UUID): String? {
        val table = if (type == ModerationTarget.POST) "posts" else "comments"

        return jdbc.queryForObject("SELECT hidden_reason FROM $table WHERE id = ?", String::class.java, target)
    }

    private fun hidesOf(target: UUID): List<String> = jdbc.queryForList("SELECT reason FROM content_hides WHERE target_id = ? AND restored_at IS NULL", String::class.java, target).filterNotNull()

    private fun actionCountOf(target: UUID): Int? = jdbc.queryForObject("SELECT count(*) FROM admin_actions WHERE actor_id = ? AND target_id = ?", Int::class.java, admin, target)
}
