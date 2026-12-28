package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.PostNotFoundException
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 숨기고 되돌릴 때 글과 댓글의 칸, 숨긴 기록, 관리자 기록이 함께 바뀌는지 실제 Postgres로 본다. */
@ModerationIntegrationTest
class ContentHideIntegrationTest {

    @Autowired private lateinit var contentHideService: ContentHideService

    @Autowired private lateinit var postModerationService: PostModerationService

    @Autowired private lateinit var commentModerationService: CommentModerationService

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    private val admin = UUID.randomUUID()
    private val author = UUID.randomUUID()
    private val demo = UUID.randomUUID()
    private val post = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        mapOf(admin to "ADMIN", author to "USER", demo to "DEMO").forEach { (id, role) ->
            jdbc.update("INSERT INTO members (id, email, nickname, role) VALUES (?, ?, ?, ?)", id, "$id@example.com", id.toString(), role)
        }
        insertPost(post, author)
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨기면 이유가 적히고 숨긴 기록과 관리자 기록이 하나씩 남는다`(type: ModerationTarget) {
        val target = insertTarget(type, author)

        hide(type, target, HideReason.PRIVACY, note = "  전화번호가 보임 ")

        assertEquals("PRIVACY false", hiddenColumnsOf(type, target))
        assertEquals(listOf("$type $author PRIVACY 전화번호가 보임 숨김"), hidesOf(target))
        assertEquals(listOf("CONTENT_HIDE $type"), actionsOn(target))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `이미 숨긴 것을 다시 숨기면 이유와 메모가 그대로고 기록이 늘지 않는다`(type: ModerationTarget) {
        val target = insertTarget(type, author)
        hide(type, target, HideReason.SPAM)

        hide(type, target, HideReason.ABUSE, note = "나중 메모")

        assertEquals("SPAM false", hiddenColumnsOf(type, target))
        assertEquals(listOf("$type $author SPAM - 숨김"), hidesOf(target))
        assertEquals(listOf("CONTENT_HIDE $type"), actionsOn(target))
    }

    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `되돌리면 다시 숨길 수 있고 앞선 기록은 되돌린 것으로 남는다`(type: ModerationTarget) {
        val target = insertTarget(type, author)
        hide(type, target, HideReason.SPAM)

        restore(type, target)
        // 이미 되돌렸으면 아무것도 바꾸지 않는다
        restore(type, target)

        assertEquals("null false", hiddenColumnsOf(type, target))
        assertEquals(listOf("$type $author SPAM - 되돌림"), hidesOf(target))

        hide(type, target, HideReason.ABUSE)

        assertEquals("ABUSE false", hiddenColumnsOf(type, target))
        assertEquals(setOf("$type $author SPAM - 되돌림", "$type $author ABUSE - 숨김"), hidesOf(target).toSet())
        assertEquals(mapOf("CONTENT_HIDE $type" to 2, "CONTENT_RESTORE $type" to 1), actionsOn(target).groupingBy { it }.eachCount())
    }

    // 비밀번호를 공개한 계정은 누구나 쓴 사람으로 들어온다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `데모 계정이 쓴 것은 쓴 사람에게도 숨긴다`(type: ModerationTarget) {
        val target = insertTarget(type, demo)

        hide(type, target, HideReason.SPAM, note = " ")

        assertEquals("SPAM true", hiddenColumnsOf(type, target))
        assertEquals(listOf("$type $demo SPAM - 숨김"), hidesOf(target))

        restore(type, target)

        assertEquals("null false", hiddenColumnsOf(type, target))
    }

    @Test
    fun `없는 글과 댓글, 지워져 자리만 남은 댓글은 숨기거나 되돌릴 수 없다`() {
        val missing = UUID.randomUUID()
        val deleted = insertComment(author, deleted = true)

        assertThrows<PostNotFoundException> { hide(ModerationTarget.POST, missing, HideReason.SPAM) }
        assertThrows<PostNotFoundException> { restore(ModerationTarget.POST, missing) }
        listOf(missing, deleted).forEach {
            assertThrows<CommentNotFoundException> { hide(ModerationTarget.COMMENT, it, HideReason.SPAM) }
            assertThrows<CommentNotFoundException> { restore(ModerationTarget.COMMENT, it) }
        }

        listOf(missing, deleted).forEach { assertEquals(emptyList<String>(), hidesOf(it) + actionsOn(it)) }
    }

    @Test
    fun `받은 id 가운데 아직 있는 것만 돌려준다`() {
        val comment = insertComment(author)
        val deleted = insertComment(author, deleted = true)

        assertEquals(setOf(post), postModerationService.filterExistingIds(listOf(post, UUID.randomUUID())))
        assertEquals(setOf(comment), commentModerationService.filterExistingIds(listOf(comment, deleted, UUID.randomUUID())))
        assertEquals(emptySet<UUID>(), postModerationService.filterExistingIds(emptyList()) + commentModerationService.filterExistingIds(emptyList()))
    }

    // 회원에게는 숨겨져 있는 동안과 그 뒤 최대 1년이라고 알린다. 잡이 4일마다 돌아 360일로 둔다
    @ParameterizedTest
    @EnumSource(ModerationTarget::class)
    fun `숨긴 기록은 되돌린 지 360일이 지났거나, 숨긴 지 360일이 지났고 대상이 없으면 지운다`(type: ModerationTarget) {
        val now = Instant.now()
        val over = Duration.ofDays(360).plusSeconds(1)
        val under = Duration.ofDays(359)
        val alive = { insertTarget(type, author) }
        val gone = { UUID.randomUUID() }
        val kept =
            listOf(
                insertHide(type, alive(), hiddenAt = now.minus(over)),
                insertHide(type, alive(), hiddenAt = now.minus(over), restoredAt = now.minus(under)),
                insertHide(type, gone(), hiddenAt = now.minus(under)),
            )
        insertHide(type, alive(), hiddenAt = now.minus(over), restoredAt = now.minus(over))
        insertHide(type, gone(), hiddenAt = now.minus(over))
        // 답글이 있어 자리만 남은 댓글도 지워진 것이다
        if (type == ModerationTarget.COMMENT) {
            insertHide(type, insertComment(author, deleted = true), hiddenAt = now.minus(over))
        }

        contentHideService.purgeExpired(now)
        entityManager.flush()

        assertEquals(kept.toSet(), jdbc.queryForList("SELECT id FROM content_hides", UUID::class.java).filterNotNull().toSet())
    }

    private fun insertHide(type: ModerationTarget, target: UUID, hiddenAt: Instant, restoredAt: Instant? = null): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO content_hides (id, target_type, target_id, author_id, reason, created_at, restored_at) VALUES (?, ?, ?, ?, 'SPAM', ?, ?)",
            id,
            type.name,
            target,
            author,
            Timestamp.from(hiddenAt),
            restoredAt?.let(Timestamp::from),
        )

        return id
    }

    private fun hide(type: ModerationTarget, target: UUID, reason: HideReason, note: String? = null) {
        contentHideService.hide(admin, type, target, ContentHideRequest(reason, note))
        entityManager.flush()
    }

    private fun restore(type: ModerationTarget, target: UUID) {
        contentHideService.restore(admin, type, target)
        entityManager.flush()
    }

    private fun hiddenColumnsOf(type: ModerationTarget, target: UUID): String? {
        val table = if (type == ModerationTarget.POST) "posts" else "comments"

        return jdbc.queryForObject("SELECT concat(coalesce(hidden_reason, 'null'), ' ', hidden_from_author::text) FROM $table WHERE id = ?", String::class.java, target)
    }

    private fun hidesOf(target: UUID): List<String> = jdbc.queryForList(
        "SELECT concat_ws(' ', target_type, author_id, reason, coalesce(note, '-'), CASE WHEN restored_at IS NULL THEN '숨김' ELSE '되돌림' END) FROM content_hides WHERE target_id = ?",
        String::class.java,
        target,
    ).filterNotNull()

    private fun actionsOn(target: UUID): List<String> = jdbc.queryForList("SELECT action || ' ' || target_type FROM admin_actions WHERE actor_id = ? AND target_id = ?", String::class.java, admin, target).filterNotNull()

    private fun insertTarget(type: ModerationTarget, writer: UUID): UUID = when (type) {
        ModerationTarget.POST -> UUID.randomUUID().also { insertPost(it, writer) }
        ModerationTarget.COMMENT -> insertComment(writer)
    }

    private fun insertPost(id: UUID, writer: UUID) {
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', '글')", id, writer)
    }

    private fun insertComment(writer: UUID, deleted: Boolean = false): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO comments (id, post_id, user_id, content, is_deleted) VALUES (?, ?, ?, '댓글', ?)", id, post, writer, deleted)

        return id
    }
}
