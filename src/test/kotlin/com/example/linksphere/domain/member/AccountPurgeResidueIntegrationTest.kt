package com.example.linksphere.domain.member

import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.auth.SessionMemberEventListener
import com.example.linksphere.domain.comment.CommentMemberEventListener
import com.example.linksphere.domain.interaction.InteractionMemberEventListener
import com.example.linksphere.domain.notification.NotificationMemberEventListener
import com.example.linksphere.domain.post.PostMemberEventListener
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.infra.fcm.FcmTokenMemberEventListener
import com.example.linksphere.support.PostgresIntegrationTest
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * 탈퇴가 그 회원의 데이터를 빠짐없이 지우는지를 테이블에 남은 행 수로 고정한다
 * (docs/plans/2026-11-16-be-structure-stage2.md PR-1).
 *
 * AccountDeletionService는 "회원이 지워졌다"(MemberPurgedEvent)만 알리고 세션·알림 토큰·북마크 같은 데이터는 그것을 가진
 * 패키지의 리스너가 지운다(PR-6). 듣는 쪽을 하나 빠뜨려도 예외 없이 끝나므로 이 테스트가 남은 행을 잡는다 - 어느 코드가
 * 지우는지는 보지 않고 결과만 본다. 남의 데이터를 건드리지 않는지도 함께 본다. 새 리스너를 만들면 아래 @Import에 더한다.
 *
 * 탈퇴 신청 취소(로그인)와 이 기기 로그아웃도 같은 두 회원으로 남에게 번지지 않는지 본다
 * (docs/plans/2027-01-02-other-member-bulk-write-test.md).
 */
@PostgresIntegrationTest
@Import(
    AccountDeletionService::class,
    AccountPurgeService::class,
    PasswordAttemptLimiter::class,
    MemberSessionService::class,
    MemberService::class,
    SessionMemberEventListener::class,
    FcmTokenMemberEventListener::class,
    InteractionMemberEventListener::class,
    CommentMemberEventListener::class,
    PostMemberEventListener::class,
    NotificationMemberEventListener::class,
    AccountPurgeResidueIntegrationTest.PasswordEncoderConfig::class,
)
class AccountPurgeResidueIntegrationTest {

    // @DataJpaTest는 SecurityConfig를 띄우지 않는다 - 운영과 같은 BCrypt 구현만 따로 둔다(AccountResignupIntegrationTest와 같다)
    @TestConfiguration(proxyBeanMethods = false)
    class PasswordEncoderConfig {
        @Bean
        fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()
    }

    @Autowired private lateinit var accountDeletionService: AccountDeletionService

    @Autowired private lateinit var accountPurgeService: AccountPurgeService

    @Autowired private lateinit var memberService: MemberService

    @Autowired private lateinit var memberSessionService: MemberSessionService

    @Autowired private lateinit var memberRepository: MemberRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    private lateinit var leaver: UUID
    private lateinit var stayer: UUID

    @BeforeEach
    fun seed() {
        leaver = saveMember("leaver@example.com", "leaver")
        stayer = saveMember("stayer@example.com", "stayer")
        val post = UUID.randomUUID()
        val comment = UUID.randomUUID()
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', 't', false)", post, stayer)
        jdbc.update("INSERT INTO comments (id, post_id, user_id, content) VALUES (?, ?, ?, 'c')", comment, post, stayer)

        // 두 회원에게 같은 종류의 데이터를 넣는다 - 떠나는 회원 것만 지워져야 한다
        listOf(leaver, stayer).forEach { member ->
            val folder = UUID.randomUUID()
            jdbc.update("INSERT INTO bookmarks (user_id, post_id) VALUES (?, ?)", member, post)
            jdbc.update("INSERT INTO bookmark_folders (id, user_id, name) VALUES (?, ?, 'f')", folder, member)
            jdbc.update("INSERT INTO bookmark_folder_items (user_id, post_id, folder_id) VALUES (?, ?, ?)", member, post, folder)
            jdbc.update("INSERT INTO post_reactions (user_id, post_id) VALUES (?, ?)", member, post)
            jdbc.update("INSERT INTO comment_reactions (user_id, comment_id) VALUES (?, ?)", member, comment)
            jdbc.update("INSERT INTO post_views (user_id, post_id) VALUES (?, ?)", member, post)
            jdbc.update("INSERT INTO post_memos (user_id, post_id, content) VALUES (?, ?, 'm')", member, post)
            jdbc.update("INSERT INTO fcm_tokens (user_id, token) VALUES (?, ?)", member, "token-$member")
            jdbc.update("INSERT INTO admin_passkeys VALUES (gen_random_uuid(), ?, ?, 'key', 0, now(), now())", member, member.toString().toByteArray())
            jdbc.update("INSERT INTO admin_recovery_codes VALUES (?, 'hash', now())", member)
            jdbc.update("INSERT INTO notifications (id, recipient_id, type, post_id, comment_id, created_at) VALUES (gen_random_uuid(), ?, 'COMMENT', ?, ?, now())", member, post, comment)
            jdbc.update(
                "INSERT INTO member_sessions (id, member_id, access_token_hash, refresh_token_hash, access_expires_at, refresh_expires_at, family_id) " +
                    "VALUES (?, ?, ?, ?, now() + interval '1 hour', now() + interval '1 day', ?)",
                UUID.randomUUID(),
                member,
                "a".repeat(32) + member.toString().replace("-", ""),
                "r".repeat(32) + member.toString().replace("-", ""),
                UUID.randomUUID(),
            )
        }
    }

    @Test
    fun `탈퇴를 신청하면 세션이 모두 끊기고 알림 토큰이 지워진다`() {
        accountDeletionService.requestDeletion(leaver, RAW_PASSWORD)
        entityManager.flush()

        assertEquals(0, liveSessions(leaver))
        assertEquals(0, rows("fcm_tokens", leaver))
        // 유예 중에는 복구할 수 있어야 하므로 나머지는 그대로 둔다
        PURGED_TABLES.filter { it != "fcm_tokens" }.forEach { assertEquals(1, rows(it, leaver), it) }
        assertEquals(1, liveSessions(stayer))
        assertEquals(1, rows("fcm_tokens", stayer))
    }

    @Test
    fun `영구 삭제 뒤에는 그 회원의 행이 어느 테이블에도 남지 않고 남의 행은 그대로다`() {
        accountDeletionService.requestDeletion(leaver, RAW_PASSWORD)

        assertTrue(accountDeletionService.purge(leaver, Instant.now().plusSeconds(1)))
        entityManager.flush()

        PURGED_TABLES.forEach { assertEquals(0, rows(it, leaver), it) }
        assertEquals(0, liveSessions(leaver))
        PURGED_TABLES.forEach { assertEquals(1, rows(it, stayer), it) }
        assertEquals(1, liveSessions(stayer))
    }

    // 남까지 "삭제 완료"로 표시되면 다음 차례에서 빠져 개인정보가 남는다. 둘 다 신청해 두어야 드러난다
    @Test
    fun `유예가 끝난 회원이 둘이면 한 명을 영구 삭제해도 다른 한 명은 다음 차례에 지워진다`() {
        listOf(leaver, stayer).forEach { accountDeletionService.requestDeletion(it, RAW_PASSWORD) }
        val cutoff = Instant.now().plusSeconds(1)

        assertTrue(accountDeletionService.purge(leaver, cutoff))
        entityManager.flush()
        entityManager.clear()
        assertEquals("stayer@example.com", memberRepository.findById(stayer).get().email)

        assertTrue(accountDeletionService.purge(stayer, cutoff), "먼저 지운 회원과 함께 삭제 완료로 표시되면 안 된다")
        entityManager.flush()
        entityManager.clear()
        assertEquals("deleted-$stayer@deleted.invalid", memberRepository.findById(stayer).get().email)
    }

    // 기간은 대상을 고를 때와 지우기 직전에 한 번씩 본다. 대상을 고르는 쪽이 빠지면 건너뛴 수가 늘고, 지우기 직전 쪽이 빠지면 purge가 true를 준다
    @Test
    fun `탈퇴를 신청한 지 14일이 안 된 회원은 정리하지 않는다`() {
        val now = Instant.now()
        listOf(leaver to 15L, stayer to 13L).forEach { (member, daysAgo) ->
            accountDeletionService.requestDeletion(member, RAW_PASSWORD)
            entityManager.flush()
            jdbc.update("UPDATE members SET deletion_requested_at = ? WHERE id = ?", Timestamp.from(now.minus(Duration.ofDays(daysAgo))), member)
        }
        entityManager.clear()

        assertEquals(AccountPurgeService.PurgeSummary(purged = 1, skipped = 0, failed = 0), accountPurgeService.purgeExpired(now))
        assertFalse(accountDeletionService.purge(stayer, now.minus(Duration.ofDays(14))), "14일이 지나기 전에는 바로 불러도 지우면 안 된다")
        entityManager.flush()
        entityManager.clear()
        assertEquals("stayer@example.com", memberRepository.findById(stayer).get().email)
    }

    @Test
    fun `탈퇴 신청을 취소해도 남의 신청은 그대로다`() {
        listOf(leaver, stayer).forEach { accountDeletionService.requestDeletion(it, RAW_PASSWORD) }

        val cancelled = memberService.cancelPendingDeletion(leaver)
        entityManager.flush()
        entityManager.clear()

        assertNotNull(memberRepository.findById(stayer).get().deletionRequestedAt, "남의 탈퇴 신청이 취소되면 안 된다")
        assertNull(memberRepository.findById(leaver).get().deletionRequestedAt)
        assertTrue(cancelled)
    }

    @Test
    fun `이 기기에서 로그아웃해도 내 다른 기기와 남의 로그인은 그대로다`() {
        val thisDevice = memberSessionService.createSession(leaver)
        entityManager.flush()
        assertEquals(2, liveSessions(leaver))

        memberSessionService.revokeByRefreshToken(thisDevice.refreshToken)

        assertEquals(mapOf("내 다른 기기" to 1, "남의 로그인" to 1), mapOf("내 다른 기기" to liveSessions(leaver), "남의 로그인" to liveSessions(stayer)))
    }

    // password_attempts는 회원 번호 열이 없어 아래 표 검사에 걸리지 않는다
    @Test
    fun `영구 삭제는 그 회원의 비밀번호 실패 기록도 지우고 남의 기록은 둔다`() {
        val attempts = { email: String, member: UUID -> listOf("login-fail:${SecureToken.hash(email)}", "password-confirm:$member") }
        val leaverKeys = attempts("leaver@example.com", leaver)
        val stayerKeys = attempts("stayer@example.com", stayer)
        accountDeletionService.requestDeletion(leaver, RAW_PASSWORD)
        (leaverKeys + stayerKeys).forEach { jdbc.update("INSERT INTO password_attempts (attempt_key, failed_count, last_failed_at) VALUES (?, 5, now())", it) }

        accountDeletionService.purge(leaver, Instant.now().plusSeconds(1))

        assertEquals(stayerKeys.toSet(), jdbc.queryForList("SELECT attempt_key FROM password_attempts", String::class.java).toSet())
    }

    // 표를 새로 만들고 탈퇴 처리를 잊으면 개인 데이터가 남는데, 위 테스트는 목록에 있는 표만 봐서 알려 주지 못한다
    @Test
    fun `회원 번호가 든 표는 모두 탈퇴 때 지울지 남길지 정해져 있다`() {
        val memberTables =
            jdbc.queryForList(
                """
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name IN ('user_id', 'member_id')
                UNION
                SELECT conrelid::regclass::text FROM pg_constraint
                WHERE contype = 'f' AND confrelid = 'public.members'::regclass
                """.trimIndent(),
                String::class.java,
            ).filterNotNull().toSortedSet()

        assertEquals(
            (PURGED_TABLES + KEPT_TABLES).toSortedSet(),
            memberTables,
            "탈퇴 때 지울 표면 *MemberEventListener에서 지우고 PURGED_TABLES에, 남길 표면 이유를 적어 KEPT_TABLES에 더한다",
        )
    }

    private fun rows(table: String, member: UUID): Int = jdbc.queryForObject("SELECT count(*) FROM $table WHERE ${MEMBER_COLUMNS[table] ?: "user_id"} = ?", Int::class.java, member)!!

    private fun liveSessions(member: UUID): Int = jdbc.queryForObject("SELECT count(*) FROM member_sessions WHERE member_id = ? AND revoked_at IS NULL", Int::class.java, member)!!

    private fun saveMember(email: String, nickname: String): UUID = memberRepository.saveAndFlush(TableMember(email = email, password = passwordEncoder.encode(RAW_PASSWORD)!!, nickname = nickname)).id!!

    companion object {
        private const val RAW_PASSWORD = "password1!"

        // 영구 삭제가 비워야 하는 테이블. 회원 데이터를 담는 테이블이 새로 생기면 여기에 더한다
        private val PURGED_TABLES =
            listOf("bookmark_folder_items", "bookmark_folders", "bookmarks", "post_reactions", "comment_reactions", "post_views", "post_memos", "fcm_tokens", "notifications", "admin_passkeys", "admin_recovery_codes")

        // 회원 번호 열의 이름이 user_id가 아닌 테이블
        private val MEMBER_COLUMNS = mapOf("notifications" to "recipient_id", "admin_passkeys" to "member_id", "admin_recovery_codes" to "member_id")

        // 회원 번호가 들었지만 영구 삭제 뒤에도 남기는 테이블
        private val KEPT_TABLES =
            listOf(
                // 작성자만 "탈퇴한 사용자"로 바뀌고 글은 남는다(docs/ACCOUNT-DELETION.md)
                "posts",
                "comments",
                // 이미지가 댓글과 함께 남는다. 아무도 쓰지 않게 되면 탈퇴와 별개로 지운다(UploadedImageCleaner·OrphanImageGCService)
                "uploaded_images",
                // 세션은 모두 끊고 행은 남긴다 - 회원 번호·토큰 해시·세션 묶음 번호·시각만 있다
                "member_sessions",
                // 메일 링크 기록 - 회원 번호·토큰 해시·용도·시각 같은 값만 있고 지우는 코드가 없다
                "member_action_tokens",
                // 관리자가 한 일의 기록 - 회원 번호·한 일·대상 번호·시각만 있다. 누가 했는지가 사라지면 기록의 뜻이 없다
                "admin_actions",
                // 관리자 사이트의 접속 기록 - 회원 번호·IP·시각만 있다. 1년 넘게 두어야 하는 기록이라 탈퇴해도 지우지 않는다
                "admin_access_logs",
                // 봇 회원의 관심사 - 탈퇴하는 회원은 여기 없다
                "feed_bots",
                // 글이나 댓글을 숨긴 기록 - 글과 댓글이 탈퇴 뒤에도 남으므로 숨긴 이유와 다시 봐 달라고 한 글도 함께 남긴다(docs/DATA-PROTECTION.md §5-2)
                "content_hides",
                // 신고 기록 - 신고를 처리하고 비슷한 신고를 판단하는 데 쓴다. 신고한 지 1년이 지나면 지운다(docs/DATA-PROTECTION.md §5-2)
                "content_reports",
            )
    }
}
