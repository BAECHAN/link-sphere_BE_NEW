package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.storage.UploadedImageUrls
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** 관리자의 신고 화면에 무엇이 보이고, 신고가 어떤 결과로 닫히는지 실제 Postgres로 본다(docs/CONTENT-MODERATION.md). */
@ModerationIntegrationTest
class ReportAdminIntegrationTest {

    @Autowired private lateinit var reportAdminService: ReportAdminService

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var uploadedImageUrls: UploadedImageUrls

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val firstReporter = UUID.randomUUID()
    private val secondReporter = UUID.randomUUID()
    private val start = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS)

    @BeforeEach
    fun seed() {
        jdbc.insertMember(admin, "운영자", role = "ADMIN")
        mapOf(author to "글쓴이", firstReporter to "신고자1", secondReporter to "신고자2").forEach { (id, nickname) -> jdbc.insertMember(id, nickname) }
    }

    @Test
    fun `처리할 신고는 급한 이유가 하나라도 든 것부터, 같으면 오래 기다린 것부터 한 쪽씩 보인다`() {
        val spam = reportedPost(9 to ReportReason.SPAM)
        val abuse = reportedPost(0 to ReportReason.ABUSE)
        val privacy = reportedPost(11 to ReportReason.PRIVACY)
        val rights = reportedPost(10 to ReportReason.RIGHTS)
        val selfHarm = reportedPost(12 to ReportReason.SELF_HARM)
        val spamThenSelfHarm = reportedPost(8 to ReportReason.SPAM, 14 to ReportReason.SELF_HARM)
        val nonconsensualImage = reportedPost(13 to ReportReason.NONCONSENSUAL_IMAGE)

        val pages = (1..3).map { reportAdminService.getReports(admin, ReportStatus.OPEN, page = it, size = 3) }

        assertEquals(
            listOf(listOf(nonconsensualImage, spamThenSelfHarm, selfHarm), listOf(rights, privacy, abuse), listOf(spam)),
            pages.map { page -> page.content.map { it.target.id } },
        )
        assertEquals(listOf(7L, 7L, 7L), pages.map { it.totalCount })
    }

    @Test
    fun `같은 글의 신고는 카드 하나에 오래된 것부터 담기고 글자는 가장 최근 신고의 것을 보인다`() {
        val post = jdbc.insertPost(author, title = "지금 제목")
        val first = insertReport(ModerationTarget.POST, post, minute = 1, snapshot = "처음 제목")
        val second = insertReport(ModerationTarget.POST, post, minute = 2, reporter = secondReporter, reason = ReportReason.ABUSE, detail = "제목으로 욕해요", snapshot = "두 번째 제목")
        // 탈퇴를 신청한 회원은 이름을 보이지 않는다
        jdbc.update("UPDATE members SET deletion_requested_at = now() WHERE id = ?", secondReporter)

        val card = openCards().single()

        assertEquals(
            listOf(
                ReportResponse(first, "신고자1", ReportReason.SPAM, detail = null, createdAt = start.plus(Duration.ofMinutes(1))),
                ReportResponse(second, null, ReportReason.ABUSE, detail = "제목으로 욕해요", createdAt = start.plus(Duration.ofMinutes(2))),
            ),
            card.reports,
        )
        assertEquals("두 번째 제목", card.reportedContent?.title)
        assertEquals("지금 제목", card.target.content?.title)
        assertEquals("글쓴이", card.target.authorNickname)
        assertEquals(WRITTEN_AT, card.target.createdAt)
        assertNull(card.badge)
        assertNull(card.resolvedAt)
    }

    @Test
    fun `댓글 카드에는 사진 주소를 뺀 본문과 달린 글이 보인다`() {
        val image = uploadedImageUrls.urlOf(UUID.randomUUID())
        val post = jdbc.insertPost(author, title = "달린 글")
        val comment = jdbc.insertComment(post, author, "지금 댓글\n\n$image")
        insertReport(ModerationTarget.COMMENT, comment, snapshot = "신고할 때 댓글\n\n$image")

        val card = openCards().single()

        assertEquals(ModerationContentResponse(title = null, url = null, text = "신고할 때 댓글", imageUrls = listOf(image)), card.reportedContent)
        assertEquals(ModerationContentResponse(title = null, url = null, text = "지금 댓글", imageUrls = listOf(image)), card.target.content)
        assertEquals(ModerationPostResponse(id = post, title = "달린 글", isHidden = false), card.target.post)
    }

    // 관리자도 회원 사이트에서는 일반 회원과 같아 숨긴 글이 열리지 않는다
    @Test
    fun `숨긴 글에 단 댓글은 글의 제목만 보이고 id가 없다`() {
        val post = jdbc.insertPost(author, title = "달린 글")
        insertReport(ModerationTarget.COMMENT, jdbc.insertComment(post, author))
        hide(ModerationTarget.POST, post)

        assertEquals(ModerationPostResponse(id = null, title = "달린 글", isHidden = true), openCards().single().target.post)
    }

    // 글 관리 화면이 비공개 글을 가리는 방식과 같다(PostAdminService)
    @Test
    fun `다른 회원의 비공개 글과 거기 단 댓글은 신고할 때의 글자만 보인다`() {
        val post = jdbc.insertPost(author, title = "비공개로 바꾼 뒤의 제목", isPrivate = true)
        val comment = jdbc.insertComment(post, author, "비공개로 바꾼 뒤의 댓글")
        insertReport(ModerationTarget.POST, post, minute = 1)
        insertReport(ModerationTarget.COMMENT, comment, minute = 2)

        val (postCard, commentCard) = openCards()

        assertEquals("신고할 때의 글자", postCard.reportedContent?.title)
        assertEquals("신고할 때의 글자", commentCard.reportedContent?.text)
        listOf(postCard, commentCard).forEach { card ->
            assertEquals(
                ModerationTargetResponse(
                    type = card.target.type,
                    id = card.target.id,
                    authorNickname = null,
                    createdAt = card.target.createdAt,
                    exists = true,
                    isPrivate = true,
                    content = null,
                    post = null,
                    hide = null,
                    authorHiddenPostCount = 0,
                    authorHiddenCommentCount = 0,
                ),
                card.target,
            )
        }
    }

    @Test
    fun `관리자 자신의 비공개 글은 가리지 않는다`() {
        val post = jdbc.insertPost(admin, title = "내 비공개 글", isPrivate = true)
        insertReport(ModerationTarget.COMMENT, jdbc.insertComment(post, author, "내 글에 달린 댓글"))

        val target = openCards().single().target

        assertEquals("글쓴이", target.authorNickname)
        assertEquals("내 글에 달린 댓글", target.content?.text)
        assertEquals(ModerationPostResponse(id = post, title = "내 비공개 글", isHidden = false), target.post)
    }

    @Test
    fun `지워진 글과 댓글도 신고할 때의 글자로 보이고, 자리가 남은 댓글은 달린 글까지 보인다`() {
        val post = jdbc.insertPost(author, title = "달린 글")
        val deletedPost = jdbc.insertPost(author)
        val deletedComment = jdbc.insertComment(post, author)
        val tombstone = jdbc.insertComment(post, author, "삭제된 댓글입니다.", isDeleted = true)
        insertReport(ModerationTarget.POST, deletedPost, minute = 1)
        insertReport(ModerationTarget.COMMENT, deletedComment, minute = 2)
        insertReport(ModerationTarget.COMMENT, tombstone, minute = 3)
        deletePostRow(deletedPost)
        jdbc.update("DELETE FROM comments WHERE id = ?", deletedComment)

        val cards = openCards()

        assertEquals(listOf(deletedPost, deletedComment, tombstone), cards.map { it.target.id })
        assertEquals(List(3) { "신고할 때의 글자" }, cards.map { it.reportedContent?.title ?: it.reportedContent?.text })
        cards.forEach {
            assertEquals(false, it.target.exists)
            assertNull(it.target.content)
            assertEquals("글쓴이", it.target.authorNickname)
        }
        assertEquals(listOf(null, null, "달린 글"), cards.map { it.target.post?.title })
    }

    @Test
    fun `저장한 글자를 지운 신고는 신고할 때의 글자가 비어 있다`() {
        insertReport(ModerationTarget.POST, jdbc.insertPost(author, title = "지금 제목"), snapshot = null)

        val card = openCards().single()

        assertNull(card.reportedContent)
        assertEquals("지금 제목", card.target.content?.title)
    }

    // 잘못 숨겨 되돌린 것은 글쓴이에게 불리하게 세지 않는다
    @Test
    fun `글쓴이가 쓴 다른 글과 댓글 가운데 숨긴 수를 보이고, 이 카드의 것과 되돌린 것은 세지 않는다`() {
        val post = reportedPost(1 to ReportReason.SPAM)
        val (hiddenPost, restoredPost, deletedPost) = List(3) { jdbc.insertPost(author) }
        val hiddenComment = jdbc.insertComment(post, author)
        listOf(post, hiddenPost, restoredPost, deletedPost).forEach { hide(ModerationTarget.POST, it, note = "메모") }
        hide(ModerationTarget.COMMENT, hiddenComment)
        contentHideService.restore(admin, ModerationTarget.POST, restoredPost)
        // 숨긴 뒤 글쓴이가 지운 글도 숨긴 적이 있는 것이다
        deletePostRow(deletedPost)

        val target = resolvedCards().single().target

        assertEquals(2 to 1, target.authorHiddenPostCount to target.authorHiddenCommentCount)
        assertEquals(HideReason.SPAM to "메모", target.hide?.let { it.reason to it.note })
    }

    @Test
    fun `처리한 카드의 배지는 처리한 결과와 그 뒤의 상태로 정해진다`() {
        val expected =
            mapOf(
                ReportBadge.HIDDEN to reportedPost().also { hide(ModerationTarget.POST, it) },
                ReportBadge.RESTORED to reportedPost().also { hideAndRestore(it) },
                ReportBadge.GONE_AFTER_HIDDEN to reportedPost().also {
                    hide(ModerationTarget.POST, it)
                    deletePostRow(it)
                },
                ReportBadge.DELETED to reportedPost().also { contentHideService.delete(admin, ModerationTarget.POST, it) },
                ReportBadge.NO_VIOLATION to reportedPost().also(::dismissAll),
                ReportBadge.ALREADY_GONE to reportedPost().also {
                    deletePostRow(it)
                    dismissAll(it)
                },
            )

        assertEquals(expected, resolvedCards().associate { it.badge!! to it.target.id })
    }

    @Test
    fun `되돌린 뒤 지웠거나 숨긴 기록이 먼저 지워져도 다시 보이게 한 것으로 보인다`() {
        val deletedLater = reportedPost().also {
            hideAndRestore(it)
            deletePostRow(it)
        }
        val withoutHideRecord = reportedPost().also {
            hideAndRestore(it)
            jdbc.update("DELETE FROM content_hides WHERE target_id = ?", it)
        }

        assertEquals(mapOf(deletedLater to ReportBadge.RESTORED, withoutHideRecord to ReportBadge.RESTORED), resolvedCards().associate { it.target.id to it.badge })
    }

    @Test
    fun `되돌린 글을 다시 숨기면 처리할 때마다 카드가 하나씩이고 최근 것부터 보인다`() {
        val post = reportedPost().also(::hideAndRestore)
        insertReport(ModerationTarget.POST, post)
        insertReport(ModerationTarget.POST, post, reporter = secondReporter)
        hide(ModerationTarget.POST, post, HideReason.ABUSE)
        dismissAll(reportedPost())

        val cards = resolvedCards()

        assertEquals(listOf(ReportBadge.NO_VIOLATION, ReportBadge.HIDDEN, ReportBadge.RESTORED), cards.map { it.badge })
        assertEquals(listOf(1, 2, 1), cards.map { it.reports.size })
        assertEquals(
            jdbc.queryForList("SELECT DISTINCT resolved_at FROM content_reports ORDER BY resolved_at DESC", Timestamp::class.java).filterNotNull().map { it.toInstant() },
            cards.map { it.resolvedAt },
        )
        // 숨긴 이유는 지금 상태라 같은 글이면 같다
        assertEquals(listOf(null, HideReason.ABUSE, HideReason.ABUSE), cards.map { it.target.hide?.reason })
        // 한 쪽에 하나씩 읽어도 같은 순서다
        assertEquals(cards.map { it.badge }, (1..3).flatMap { page -> reportAdminService.getReports(admin, ReportStatus.RESOLVED, page, size = 1).content.map { it.badge } })
    }

    @Test
    fun `탭의 수는 신고가 아니라 카드의 수다`() {
        val post = reportedPost(1 to ReportReason.SPAM, 2 to ReportReason.ABUSE)
        reportedPost()
        reportedPost().also(::hideAndRestore)
        insertReport(ModerationTarget.COMMENT, jdbc.insertComment(post, author))

        val counts = reportAdminService.getCounts()

        assertEquals(ReportCountResponse(openCount = 3, resolvedCount = 1, appealCount = 0), counts)
        assertEquals(counts.openCount to counts.resolvedCount, reports(ReportStatus.OPEN).totalCount to reports(ReportStatus.RESOLVED).totalCount)
        assertEquals(3 to 1, openCards().size to resolvedCards().size)
    }

    @Test
    fun `문제없음은 지금 상태로 결과를 정하고 대상마다 관리자 기록을 하나씩 남긴다`() {
        val visible = reportedPost(1 to ReportReason.SPAM, 2 to ReportReason.ABUSE)
        // 다른 탭에서 숨긴 글. 숨긴 뒤 남은 신고가 있다고 본다
        val hidden = jdbc.insertPost(author).also {
            hide(ModerationTarget.POST, it)
            insertReport(ModerationTarget.POST, it)
        }
        val deleted = reportedPost().also(::deletePostRow)
        val tombstone = jdbc.insertComment(visible, author, isDeleted = true).also { insertReport(ModerationTarget.COMMENT, it) }
        val visibleComment = jdbc.insertComment(visible, author).also { insertReport(ModerationTarget.COMMENT, it) }

        dismiss(jdbc.queryForList("SELECT id FROM content_reports", UUID::class.java).filterNotNull())

        assertEquals(
            mapOf(
                visible to setOf("NO_VIOLATION"),
                hidden to setOf("HIDDEN"),
                deleted to setOf("ALREADY_GONE"),
                tombstone to setOf("ALREADY_GONE"),
                visibleComment to setOf("NO_VIOLATION"),
            ),
            listOf(visible, hidden, deleted, tombstone, visibleComment).associateWith { resolutionsOf(it).toSet() },
        )
        assertEquals(
            mapOf(visible to "POST", hidden to "POST", deleted to "POST", tombstone to "COMMENT", visibleComment to "COMMENT").map { (id, type) -> "$type $id" }.sorted(),
            jdbc.queryForList("SELECT target_type || ' ' || target_id FROM admin_actions WHERE actor_id = ? AND action = 'REPORT_DISMISS'", String::class.java, admin).filterNotNull().sorted(),
        )
    }

    @Test
    fun `화면에서 본 신고만 닫고, 이미 닫힌 신고는 바꾸지 않는다`() {
        val post = jdbc.insertPost(author)
        val seen = insertReport(ModerationTarget.POST, post)
        val arrivedLater = insertReport(ModerationTarget.POST, post, reporter = secondReporter)

        dismiss(listOf(seen))
        assertEquals(listOf("NO_VIOLATION", null), resolutionsOf(post))

        hide(ModerationTarget.POST, post)
        dismiss(listOf(seen, arrivedLater))
        assertEquals(listOf("NO_VIOLATION", "HIDDEN"), resolutionsOf(post))
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM admin_actions WHERE target_id = ? AND action = 'REPORT_DISMISS'", Int::class.java, post))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기면 처리 전인 신고를 숨긴 때와 같은 시각에 닫고, 이미 숨긴 것을 다시 숨겨도 남은 신고를 닫는다`(type: ModerationTarget) {
        val target = if (type == ModerationTarget.POST) jdbc.insertPost(author) else jdbc.insertComment(jdbc.insertPost(author), author)
        insertReport(type, target)

        hide(type, target)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM content_reports r JOIN content_hides h ON h.target_id = r.target_id AND h.created_at = r.resolved_at", Int::class.java))

        insertReport(type, target, reporter = secondReporter)
        hide(type, target)
        assertEquals(listOf("HIDDEN", "HIDDEN"), resolutionsOf(target))
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM content_hides WHERE target_id = ?", Int::class.java, target))
        // 나중에 닫은 신고도 같은 숨김으로 닫힌 것이다
        assertEquals(listOf(ReportBadge.HIDDEN, ReportBadge.HIDDEN), resolvedCards().map { it.badge })
    }

    private fun openCards(): List<ReportCardResponse> = reports(ReportStatus.OPEN).content

    private fun resolvedCards(): List<ReportCardResponse> = reports(ReportStatus.RESOLVED).content

    private fun reports(status: ReportStatus): ReportPageResponse {
        // JDBC로 바꾼 값을 다시 읽게 한다
        entityManager.flush()
        entityManager.clear()

        return reportAdminService.getReports(admin, status, page = 1, size = 50)
    }

    /** 새 글에 신고를 넣는다. [reports]는 신고한 때(분)와 이유다. */
    private fun reportedPost(vararg reports: Pair<Int, ReportReason> = arrayOf(0 to ReportReason.SPAM)): UUID {
        val post = jdbc.insertPost(author)
        reports.zip(listOf(firstReporter, secondReporter)).forEach { (report, reporter) -> insertReport(ModerationTarget.POST, post, report.first, reporter, report.second) }

        return post
    }

    private fun insertReport(
        type: ModerationTarget,
        target: UUID,
        minute: Int = 0,
        reporter: UUID = firstReporter,
        reason: ReportReason = ReportReason.SPAM,
        detail: String? = null,
        snapshot: String? = "신고할 때의 글자",
    ): UUID = jdbc.insertReport(type, target, reporter, author, reason, detail, createdAt = start.plus(Duration.ofMinutes(minute.toLong())), snapshot = snapshot)

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason = HideReason.SPAM, note: String? = null) {
        contentHideService.hide(admin, type, target, ContentHideRequest(reason, note))
        entityManager.flush()
    }

    private fun hideAndRestore(post: UUID) {
        hide(ModerationTarget.POST, post)
        contentHideService.restore(admin, ModerationTarget.POST, post)
        entityManager.flush()
    }

    private fun dismissAll(target: UUID) = dismiss(jdbc.queryForList("SELECT id FROM content_reports WHERE target_id = ?", UUID::class.java, target).filterNotNull())

    private fun dismiss(reportIds: List<UUID>) {
        entityManager.clear()
        reportAdminService.dismiss(admin, reportIds)
        entityManager.flush()
    }

    private fun deletePostRow(post: UUID) {
        jdbc.update("DELETE FROM posts WHERE id = ?", post)
    }

    private fun resolutionsOf(target: UUID): List<String?> = jdbc.queryForList(
        "SELECT resolution FROM content_reports WHERE target_id = ? ORDER BY CASE reporter_id WHEN ? THEN 1 ELSE 2 END",
        String::class.java,
        target,
        firstReporter,
    )
}
