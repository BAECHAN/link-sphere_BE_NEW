package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.EmailNotVerifiedException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostHiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.exception.RateLimitExceededException
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 회원이 신고할 때 무엇이 저장되고 언제 막히는지 실제 Postgres로 본다(docs/CONTENT-MODERATION.md). 누가 부를 수 있는지는 ReportSecurityTest가 본다. */
@ModerationIntegrationTest
class ReportIntegrationTest {

    @Autowired private lateinit var reportService: ReportService

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val reporter = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.insertMember(admin, role = "ADMIN")
        listOf(author, reporter).forEach { jdbc.insertMember(it) }
    }

    @Test
    fun `신고하면 그때의 글자가 함께 저장되고 뒤에 고쳐도 남는다`() {
        val post = jdbc.insertPost(author, title = "처음 제목", url = "https://example.com/a", description = "링크에서 읽은 설명")
        val comment = jdbc.insertComment(post, author, "처음 댓글")

        report(ModerationTarget.POST, post, ReportReason.PRIVACY, detail = "  전화번호가 보여요 ")
        report(ModerationTarget.COMMENT, comment, ReportReason.ABUSE)
        jdbc.update("UPDATE posts SET title = '고친 제목', url = 'https://example.com/b', description = NULL WHERE id = ?", post)
        jdbc.update("UPDATE comments SET content = '고친 댓글' WHERE id = ?", comment)

        assertEquals(listOf("POST | $author | PRIVACY | 전화번호가 보여요 | 처음 제목 | https://example.com/a | 링크에서 읽은 설명 | 처리 전"), reportsOn(post))
        assertEquals(listOf("COMMENT | $author | ABUSE | - | - | - | 처음 댓글 | 처리 전"), reportsOn(comment))
        // 쓴 때는 신고한 때와 따로 남는다
        assertEquals(
            2,
            jdbc.queryForObject(
                "SELECT count(*) FROM content_reports r WHERE r.target_created_at IN (SELECT created_at FROM posts WHERE id = ? UNION ALL SELECT created_at FROM comments WHERE id = ?)",
                Int::class.java,
                post,
                comment,
            ),
        )
    }

    // 유튜브에서 받은 값은 30일 안에 새로 받거나 지워야 한다(docs/YOUTUBE-DATA.md §5-1)
    @ParameterizedTest
    @CsvSource(
        "유튜브 제목, 유튜브 제목, -",
        "내가 고친 제목, 유튜브 제목, 내가 고친 제목",
        // 유튜브 제목을 받은 적이 없으면 누가 쓴 제목인지 알 수 없다
        "모르는 제목, , -",
    )
    fun `유튜브 영상 글은 링크와 회원이 고친 제목만 저장한다`(title: String, videoTitle: String?, saved: String) {
        val post = jdbc.insertPost(author, title = title, url = VIDEO, description = "유튜브 설명", videoTitle = videoTitle)

        report(ModerationTarget.POST, post)

        assertEquals(listOf("POST | $author | SPAM | - | $saved | $VIDEO | - | 처리 전"), reportsOn(post))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `처리 전인 내 신고가 있으면 다시 보내도 그대로고, 처리된 뒤에는 새로 신고할 수 있다`(type: ModerationTarget) {
        val target = insertTarget(type)
        report(type, target, ReportReason.SPAM)

        report(type, target, ReportReason.ABUSE)
        assertEquals(listOf("SPAM"), reasonsOn(target))

        jdbc.update("UPDATE content_reports SET resolved_at = now(), resolution = 'NO_VIOLATION' WHERE target_id = ?", target)
        report(type, target, ReportReason.ABUSE)
        assertEquals(listOf("ABUSE", "SPAM"), reasonsOn(target))
    }

    @Test
    fun `없거나 볼 수 없거나 지웠거나 숨긴 것은 신고할 수 없다`() {
        val missing = UUID.randomUUID()
        val visiblePost = jdbc.insertPost(author)
        val privatePost = jdbc.insertPost(author, isPrivate = true)
        val hiddenPost = jdbc.insertPost(author)
        val hiddenComment = jdbc.insertComment(visiblePost, author)
        hide(ModerationTarget.POST, hiddenPost)
        hide(ModerationTarget.COMMENT, hiddenComment)

        assertAll(
            listOf(
                Triple(ModerationTarget.POST, missing, PostNotFoundException::class),
                Triple(ModerationTarget.POST, privatePost, PostNotFoundException::class),
                Triple(ModerationTarget.POST, hiddenPost, PostHiddenException::class),
                Triple(ModerationTarget.COMMENT, missing, CommentNotFoundException::class),
                Triple(ModerationTarget.COMMENT, jdbc.insertComment(privatePost, author), PostNotFoundException::class),
                Triple(ModerationTarget.COMMENT, jdbc.insertComment(hiddenPost, author), PostHiddenException::class),
                Triple(ModerationTarget.COMMENT, jdbc.insertComment(visiblePost, author, isDeleted = true), CommentNotFoundException::class),
                Triple(ModerationTarget.COMMENT, hiddenComment, CommentNotFoundException::class),
            ).map<_, () -> Unit> { (type, target, exception) -> { assertThrows(exception.java) { report(type, target) } } },
        )
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `내가 쓴 것은 신고할 수 없다`(type: ModerationTarget) {
        val target = insertTarget(type, writer = reporter)

        assertThrows<InvalidInputException> { report(type, target) }
    }

    @ParameterizedTest
    @EnumSource(ReportReason::class, names = ["RIGHTS", "OTHER"])
    fun `내 권리 침해와 기타는 설명을 적어야 신고된다`(reason: ReportReason) {
        val post = jdbc.insertPost(author)

        listOf(null, "", "  \n").forEach { detail -> assertThrows<InvalidInputException> { report(ModerationTarget.POST, post, reason, detail) } }

        report(ModerationTarget.POST, post, reason, detail = "내 글을 그대로 옮겨 왔어요")
        assertEquals(listOf(reason.name), reasonsOn(post))
    }

    @ParameterizedTest
    @EnumSource(ReportReason::class, names = ["RIGHTS", "OTHER"], mode = EnumSource.Mode.EXCLUDE)
    fun `다른 이유는 설명이 없어도 신고된다`(reason: ReportReason) {
        val post = jdbc.insertPost(author)

        report(ModerationTarget.POST, post, reason)

        assertEquals(listOf(reason.name), reasonsOn(post))
    }

    @Test
    fun `이메일을 인증하기 전에는 신고할 수 없다`() {
        val post = jdbc.insertPost(author)
        jdbc.update("UPDATE members SET email_verified = false WHERE id = ?", reporter)

        assertThrows<EmailNotVerifiedException> { report(ModerationTarget.POST, post) }
    }

    // 화면이 "오늘은 더 신고할 수 없어요. 자정부터 다시 할 수 있어요."라고 안내한다. 오늘은 한국 시각의 하루다
    @Test
    fun `하루에 스무 건까지 신고할 수 있고 한국 시각 자정에 다시 센다`() {
        val midnight = Instant.parse("2026-12-27T15:00:00Z")
        val (twentieth, twentyFirst) = List(2) { jdbc.insertPost(author) }
        insertReport(createdAt = midnight.minusMillis(1))
        // 처리된 신고도 센다
        repeat(19) { insertReport(createdAt = midnight.plusSeconds(it.toLong()), resolution = ReportResolution.NO_VIOLATION.takeIf { _ -> it % 2 == 0 }) }

        report(ModerationTarget.POST, twentieth, now = midnight.plusSeconds(60))
        val exception = assertThrows<RateLimitExceededException> { report(ModerationTarget.POST, twentyFirst, now = midnight.plus(Duration.ofHours(23))) }
        // 이미 신고한 글을 다시 보내는 것은 새 신고가 아니라 한도에 걸리지 않는다
        report(ModerationTarget.POST, twentieth, now = midnight.plus(Duration.ofHours(23)))

        assertEquals(Duration.ofHours(1).seconds, exception.retryAfterSeconds)
        assertEquals(emptyList<String>(), reasonsOn(twentyFirst))

        report(ModerationTarget.POST, twentyFirst, now = midnight.plus(Duration.ofDays(1)))
        assertEquals(listOf("SPAM"), reasonsOn(twentyFirst))
    }

    @Test
    fun `처리 전인 내 신고의 대상만 글과 댓글로 나눠 최근 것부터 준다`() {
        val (older, newer, resolved, others) = List(4) { jdbc.insertPost(author) }
        val comment = jdbc.insertComment(older, author)
        val now = Instant.now()
        insertReport(older, createdAt = now.minusSeconds(60))
        insertReport(newer, createdAt = now)
        insertReport(resolved, resolution = ReportResolution.HIDDEN)
        jdbc.insertReport(ModerationTarget.POST, others, reporter = admin, author = author)
        jdbc.insertReport(ModerationTarget.COMMENT, comment, reporter, author)

        assertEquals(PendingReportResponse(postIds = listOf(newer, older), commentIds = listOf(comment)), reportService.getPendingReports(reporter))
    }

    @Test
    fun `신고한 지 90일이 지나면 저장한 글자를, 1년이 지나면 신고까지 지운다`() {
        val now = Instant.now()
        val ages = listOf(Duration.ofDays(365).plusSeconds(1), Duration.ofDays(364), Duration.ofDays(90).plusSeconds(1), Duration.ofDays(89))
        // 처리하지 않은 신고도 같다
        val reportsByState = listOf(null, ReportResolution.HIDDEN).map { resolution -> ages.map { insertReport(createdAt = now.minus(it), resolution = resolution) } }
        jdbc.update("UPDATE content_reports SET snapshot_url = 'https://example.com', snapshot_content = '설명'")

        reportService.purgeExpired(now)

        // 신고마다 글자가 몇 칸 남았는지. 신고까지 지웠으면 null이다
        reportsByState.forEach { reports -> assertEquals(listOf(null, 0, 0, 3), reports.map(::savedColumnCountOf)) }
    }

    private fun report(type: ModerationTarget, target: UUID, reason: ReportReason = ReportReason.SPAM, detail: String? = null, now: Instant = Instant.now()) {
        // JDBC로 바꾼 값을 다시 읽게 한다
        entityManager.clear()
        reportService.report(reporter, ReportRequest(type, target, reason, detail), now)
        entityManager.flush()
    }

    private fun insertReport(post: UUID = UUID.randomUUID(), createdAt: Instant = Instant.now(), resolution: ReportResolution? = null): UUID = jdbc.insertReport(ModerationTarget.POST, post, reporter, author, createdAt = createdAt, resolution = resolution)

    private fun hide(type: ModerationTarget, target: UUID) {
        contentHideService.hide(admin, type, target, ContentHideRequest(HideReason.SPAM))
        entityManager.flush()
    }

    private fun insertTarget(type: ModerationTarget, writer: UUID = author): UUID = when (type) {
        ModerationTarget.POST -> jdbc.insertPost(writer)
        ModerationTarget.COMMENT -> jdbc.insertComment(jdbc.insertPost(author), writer)
    }

    private fun savedColumnCountOf(report: UUID): Int? = jdbc.queryForList("SELECT num_nonnulls(snapshot_title, snapshot_url, snapshot_content) FROM content_reports WHERE id = ?", Int::class.java, report).singleOrNull()

    private fun reasonsOn(target: UUID): List<String> = jdbc.queryForList("SELECT reason FROM content_reports WHERE target_id = ? ORDER BY reason", String::class.java, target).filterNotNull()

    private fun reportsOn(target: UUID): List<String> = jdbc.queryForList(
        """
        SELECT concat_ws(' | ', target_type, author_id, reason, coalesce(detail, '-'), coalesce(snapshot_title, '-'), coalesce(snapshot_url, '-'),
                         coalesce(snapshot_content, '-'), coalesce(resolution, '처리 전'))
        FROM content_reports WHERE target_id = ? AND reporter_id = ?
        """.trimIndent(),
        String::class.java,
        target,
        reporter,
    ).filterNotNull()

    companion object {
        private const val VIDEO = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    }
}
