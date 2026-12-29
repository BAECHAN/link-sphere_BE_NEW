package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.AppealNotPendingException
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.ContentNotHiddenException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.exception.PostNotFoundException
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.sql.Timestamp
import java.util.UUID

/** 숨긴 글과 댓글을 다시 봐 달라고 하고 운영자가 답하기까지를 실제 Postgres로 본다(docs/CONTENT-MODERATION.md). */
@ModerationIntegrationTest
class AppealIntegrationTest {

    @Autowired private lateinit var appealService: AppealService

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var reportAdminService: ReportAdminService

    @Autowired private lateinit var notificationService: NotificationService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private lateinit var post: UUID

    @BeforeEach
    fun seed() {
        jdbc.insertMember(admin, role = "ADMIN")
        jdbc.insertMember(author, nickname = "글쓴이")
        jdbc.insertMember(other)
        post = jdbc.insertPost(other, title = "댓글이 달린 글")
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `이의를 보내면 내 상태와 관리자의 요청 목록과 숫자에 나타나고, 다시 보내도 처음 것이 남는다`(type: ModerationTarget) {
        val target = hiddenTarget(type, HideReason.ABUSE, note = "메모")
        assertEquals(listOf(AppealStatusResponse(type, target, HideReason.ABUSE, appealedAt = null, answer = null)), appealService.getAppeals(author))
        assertEquals(0, pendingCards().size)

        appeal(type, target, " 욕이 아니에요 ")
        appeal(type, target, "두 번째")

        val status = appealService.getAppeals(author).single()
        val card = pendingCards().single()
        assertNotNull(status.appealedAt)
        assertEquals("욕이 아니에요", card.message)
        assertEquals(status.appealedAt, card.appealedAt)
        assertEquals(listOf(HideReason.ABUSE, "메모"), listOf(card.reason, card.note))
        assertEquals(hideRowOf(target), card.hideId)
        assertEquals(jdbc.queryForObject("SELECT created_at FROM content_hides WHERE target_id = ?", Timestamp::class.java, target)?.toInstant(), card.hiddenAt)
        assertEquals(listOf(type, target, "글쓴이", true), listOf(card.target.type, card.target.id, card.target.authorNickname, card.target.exists))
        assertEquals(writtenAt(type, target), card.target.createdAt)
        assertEquals(1, reportAdminService.getCounts().appealCount)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `그대로 두기로 답하면 설명이 쓴 회원에게 보이고 알림이 가며 요청 목록에서 빠진다`(type: ModerationTarget) {
        val target = hiddenTarget(type)
        appeal(type, target)

        reject(target, " 할인 링크만 이어서 올렸어요 ")

        assertEquals("할인 링크만 이어서 올렸어요", appealService.getAppeals(author).single().answer)
        assertEquals(0, pendingCards().size)
        assertEquals(0, reportAdminService.getCounts().appealCount)
        val notification = inboxOf(author).first()
        assertEquals(NotificationType.APPEAL_REJECTED, notification.type)
        assertNull(notification.hideReason)
        assertEquals(if (type == ModerationTarget.POST) target else post, notification.postId)
        assertEquals(listOf("CONTENT_HIDE", "APPEAL_REJECT"), actionsOn(target))
        // 숨김은 그대로다
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM content_hides WHERE target_id = ? AND restored_at IS NULL", Int::class.java, target))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `한 번 답한 요청에는 다시 답할 수 없고 쓴 회원도 다시 보낼 수 없다`(type: ModerationTarget) {
        val target = hiddenTarget(type)
        appeal(type, target)
        reject(target, "첫 답")

        assertThrows<AppealNotPendingException> { reject(target, "둘째 답") }
        appeal(type, target, "다시 봐 주세요")

        assertEquals("첫 답", appealService.getAppeals(author).single().answer)
        assertEquals(0, pendingCards().size)
        assertEquals(1, inboxOf(author).count { it.type == NotificationType.APPEAL_REJECTED })
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `되돌리면 요청이 닫혀 답할 수 없고, 다시 숨기면 새로 보낼 수 있다`(type: ModerationTarget) {
        val target = hiddenTarget(type)
        appeal(type, target, "처음")
        val firstHide = hideRowOf(target)

        contentHideService.restore(admin, type, target)
        sync()

        assertEquals(0, pendingCards().size)
        assertEquals(emptyList<AppealStatusResponse>(), appealService.getAppeals(author))
        assertThrows<AppealNotPendingException> { appealService.reject(admin, firstHide, AppealRejectRequest("답")) }
        assertThrows<ContentNotHiddenException> { appeal(type, target) }

        hide(type, target)
        appeal(type, target, "다시")
        assertEquals("다시", pendingCards().single().message)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기지 않았거나 내가 쓴 것이 아니면 보낼 수 없다`(type: ModerationTarget) {
        val visible = insertTarget(type)
        val hidden = hiddenTarget(type)

        assertThrows<ContentNotHiddenException> { appeal(type, visible) }
        assertThrows<ContentNotHiddenException> { appeal(type, hidden, member = other) }

        assertEquals(0, pendingCards().size)
        assertEquals(emptyList<AppealStatusResponse>(), appealService.getAppeals(other))
    }

    @Test
    fun `없는 글과 없는 댓글, 지워져 자리만 남은 댓글은 없는 것으로 답한다`() {
        val deleted = hiddenTarget(ModerationTarget.COMMENT)
        jdbc.update("UPDATE comments SET is_deleted = true WHERE id = ?", deleted)
        entityManager.clear()

        assertThrows<PostNotFoundException> { appeal(ModerationTarget.POST, UUID.randomUUID()) }
        listOf(UUID.randomUUID(), deleted).forEach { assertThrows<CommentNotFoundException> { appeal(ModerationTarget.COMMENT, it) } }

        assertEquals(emptyList<AppealStatusResponse>(), appealService.getAppeals(author))
    }

    // 비밀번호가 공개돼 있어 누구나 쓴 사람으로 들어온다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `데모 계정은 숨겨진 것을 알 수도 다시 봐 달라고 할 수도 없다`(type: ModerationTarget) {
        jdbc.update("UPDATE members SET role = 'DEMO' WHERE id = ?", author)
        val target = hiddenTarget(type)

        assertEquals(emptyList<AppealStatusResponse>(), appealService.getAppeals(author))
        assertThrows<ContentNotHiddenException> { appeal(type, target) }
    }

    @Test
    fun `이유가 공백뿐이면 보내지 않는다`() {
        val target = hiddenTarget(ModerationTarget.POST)

        assertThrows<InvalidInputException> { appeal(ModerationTarget.POST, target, " \n ") }

        assertNull(appealService.getAppeals(author).single().appealedAt)
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["", " \n "])
    fun `대상이 남아 있으면 설명 없이 그대로 두기로 답할 수 없다`(answer: String?) {
        val target = hiddenTarget(ModerationTarget.POST)
        appeal(ModerationTarget.POST, target)

        assertThrows<InvalidInputException> { reject(target, answer) }

        assertEquals(1, pendingCards().size)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `쓴 회원이 먼저 지운 것의 요청은 설명 없이 닫고 알리지 않는다`(type: ModerationTarget) {
        val target = hiddenTarget(type, note = "메모")
        appeal(type, target)
        jdbc.update(if (type == ModerationTarget.POST) "DELETE FROM posts WHERE id = ?" else "UPDATE comments SET is_deleted = true, hidden_reason = NULL WHERE id = ?", target)
        entityManager.clear()

        val card = pendingCards().single()
        assertFalse(card.target.exists)
        assertNull(card.target.createdAt)
        assertNull(card.target.content)
        assertNull(card.target.hide)
        assertEquals(listOf(HideReason.SPAM, "메모"), listOf(card.reason, card.note))

        reject(target, "적어도 남지 않는 답")

        assertEquals(0, pendingCards().size)
        assertNull(jdbc.queryForObject("SELECT appeal_answer FROM content_hides WHERE target_id = ?", String::class.java, target))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'APPEAL_REJECTED'", Int::class.java))
        assertEquals(listOf("CONTENT_HIDE", "APPEAL_REJECT"), actionsOn(target))
    }

    // 답이 없는 채로 남으면 없는 글을 처리할 일로 계속 보인다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `완전히 지우면 답을 기다리던 요청이 닫힌다`(type: ModerationTarget) {
        val target = hiddenTarget(type)
        appeal(type, target)

        contentHideService.delete(admin, type, target)
        sync()

        assertEquals(0, pendingCards().size)
        assertEquals(0, reportAdminService.getCounts().appealCount)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM content_hides WHERE target_id = ? AND appeal_answered_at IS NOT NULL AND appeal_answer IS NULL", Int::class.java, target))
    }

    @Test
    fun `요청은 오래 기다린 것부터 한 쪽씩 보이고 전체 수를 함께 준다`() {
        // 숨긴 순서와 반대로 보낸다
        val targets = List(3) { hiddenTarget(ModerationTarget.POST) }.reversed()
        targets.forEach { appeal(ModerationTarget.POST, it) }

        val pages = (1..3).map { appealService.getPendingAppeals(admin, it, size = 2) }

        assertEquals(listOf(targets.take(2), targets.drop(2), emptyList()), pages.map { page -> page.content.map { it.target.id } })
        assertEquals(List(3) { 3L }, pages.map { it.totalCount })
    }

    @Test
    fun `다른 회원의 비공개 글이면 요청 카드에서 글자와 닉네임을 가린다`() {
        val target = hiddenTarget(ModerationTarget.POST)
        appeal(ModerationTarget.POST, target)
        jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", target)
        entityManager.clear()

        val card = pendingCards().single()

        assertTrue(card.target.isPrivate)
        assertNull(card.target.content)
        assertNull(card.target.authorNickname)
        assertEquals("다시 봐 주세요", card.message)
    }

    @Test
    fun `내 상태는 최근에 숨긴 것부터 100개까지 준다`() {
        val targets = List(101) { hiddenTarget(ModerationTarget.POST) }

        assertEquals(targets.reversed().take(100), appealService.getAppeals(author).map { it.targetId })
    }

    private fun insertTarget(type: ModerationTarget): UUID = when (type) {
        ModerationTarget.POST -> jdbc.insertPost(author)
        ModerationTarget.COMMENT -> jdbc.insertComment(post, author)
    }

    private fun hiddenTarget(type: ModerationTarget, reason: HideReason = HideReason.SPAM, note: String? = null): UUID = insertTarget(type).also { hide(type, it, reason, note) }

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason = HideReason.SPAM, note: String? = null) {
        contentHideService.hide(admin, type, target, ContentHideRequest(reason, note))
        sync()
    }

    private fun appeal(type: ModerationTarget, target: UUID, message: String = "다시 봐 주세요", member: UUID = author) {
        appealService.appeal(member, AppealRequest(type, target, message))
        sync()
    }

    private fun reject(target: UUID, answer: String?) {
        appealService.reject(admin, hideRowOf(target), AppealRejectRequest(answer))
        sync()
    }

    private fun hideRowOf(target: UUID): UUID = jdbc.queryForObject("SELECT id FROM content_hides WHERE target_id = ? AND restored_at IS NULL", UUID::class.java, target)!!

    private fun pendingCards(): List<AppealCardResponse> = appealService.getPendingAppeals(admin, page = 1, size = 50).content

    private fun writtenAt(type: ModerationTarget, target: UUID) = jdbc.queryForObject("SELECT created_at FROM ${if (type == ModerationTarget.POST) "posts" else "comments"} WHERE id = ?", Timestamp::class.java, target)?.toInstant()

    private fun actionsOn(target: UUID): List<String> = jdbc.queryForList("SELECT action FROM admin_actions WHERE target_id = ? ORDER BY created_at", String::class.java, target).filterNotNull()

    private fun inboxOf(member: UUID) = notificationService.getNotificationsByCursor(member, null, 50).content

    // 요청마다 트랜잭션이 다른 운영처럼, 앞 단계가 읽어 둔 엔티티가 다음 단계에 남지 않게 한다
    private fun sync() {
        entityManager.flush()
        entityManager.clear()
    }
}
