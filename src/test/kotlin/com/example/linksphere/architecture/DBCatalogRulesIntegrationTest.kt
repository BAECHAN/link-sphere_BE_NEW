package com.example.linksphere.architecture

import com.example.linksphere.domain.admin.AdminAccessType
import com.example.linksphere.domain.admin.AdminActionTarget
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.moderation.ModerationTarget
import com.example.linksphere.domain.moderation.ReportReason
import com.example.linksphere.domain.moderation.ReportResolution
import com.example.linksphere.domain.notification.NotificationTarget
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.AIStatus
import com.example.linksphere.domain.post.AIStatusReason
import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostAIAnalysisTrigger
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 표 구조가 지켜야 할 규칙을 Postgres 카탈로그(DB가 자기 구조를 적어 둔 시스템 표)로 검사한다
 * (docs/plans/2026-12-16-db-catalog-rules.md). SQL은 사람이 쓰므로, 빠뜨린 것을 운영에 실행하기 전에 알려 준다.
 *
 * 보는 것은 번호 붙은 SQL(src/main/resources/db/migration)로 만든 DB다. 운영만 따로 고친 것은 잡지 못한다 -
 * 그것은 schema-drift-check.yml이 매일 비교한다.
 *
 * 일부러 어긴 것은 이유와 함께 예외 목록에 둔다. 목록은 실제 위반과 정확히 같아야 한다 - 고친 뒤 목록에서 빼지 않아도
 * 실패하므로 낡은 예외가 남지 않는다. 회원 데이터를 담는 표의 탈퇴 처리는 AccountPurgeResidueIntegrationTest가 본다.
 */
@PostgresIntegrationTest
class DBCatalogRulesIntegrationTest {

    @Autowired private lateinit var jdbc: JdbcTemplate

    // RLS가 꺼진 표는 Supabase 공개 API로 누구나 읽고 고칠 수 있다. 앱 역할은 RLS를 지나치므로 정책은 두지 않는다
    @Test
    fun `모든 표에 RLS가 켜져 있다`() {
        val tables = strings("SELECT relname FROM pg_class WHERE relnamespace = 'public'::regnamespace AND relkind IN ('r', 'p')")
        val unlocked =
            strings("SELECT relname FROM pg_class WHERE relnamespace = 'public'::regnamespace AND relkind IN ('r', 'p') AND NOT relrowsecurity")

        // 카탈로그를 잘못 읽어 0건으로 통과하지 않게 한다
        assertTrue("posts" in tables, "표 목록을 읽지 못했다: $tables")
        assertEquals(emptySet<String>(), unlocked, "ALTER TABLE <표> ENABLE ROW LEVEL SECURITY; 를 새 번호의 SQL 파일에 더한다")
    }

    // Postgres는 외래 키에 인덱스를 만들어 주지 않는다. 없으면 가리키는 행을 지울 때마다 이 표 전체를 읽는다.
    // 조건이 붙은 인덱스(indpred)는 조건에 따라 쓰이지 못하고, 만들다 실패한 인덱스(indisvalid = false)는 쓰이지 않아 세지 않는다.
    @Test
    fun `외래 키 열로 시작하는 인덱스가 있다`() {
        val unindexed =
            strings(
                """
                SELECT con.conrelid::regclass || '.' || string_agg(att.attname, ',' ORDER BY att.attnum)
                FROM pg_constraint con
                JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = ANY (con.conkey)
                WHERE con.contype = 'f' AND con.connamespace = 'public'::regnamespace
                  AND NOT EXISTS (
                    SELECT 1 FROM pg_index idx
                    WHERE idx.indrelid = con.conrelid AND idx.indkey[0] = ANY (con.conkey)
                      AND idx.indisvalid AND idx.indpred IS NULL
                  )
                GROUP BY con.oid, con.conrelid
                """,
            )

        assertEquals(
            FOREIGN_KEYS_WITHOUT_INDEX,
            unindexed,
            "인덱스를 만들거나, 가리키는 행을 지우는 코드가 없으면 이유를 적어 예외에 더한다. 인덱스를 만들었으면 예외에서 뺀다",
        )
    }

    // 시간대 없는 열은 값이 한국 시간인지 UTC인지 DB가 모른다. 2026-12-16까지 15개 열에 둘이 섞여 있어 V3에서 모두 바꿨다
    @Test
    fun `시각 열은 모두 시간대를 포함하는 타입이다`() {
        val withoutTimeZone =
            strings(
                """
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND data_type = 'timestamp without time zone'
                """,
            )

        assertEquals(emptySet<String>(), withoutTimeZone, "TIMESTAMPTZ로 만든다")
    }

    // 앱은 역할을 쓰지 않고 운영에서 SQL로만 바꾼다. 제약을 안 넓히면 그 SQL이 실패하고, enum에 없는 값을 넣으면 그 회원을 읽을 때
    // enum 변환에서 실패한다
    @Test
    fun `회원 역할 제약이 허용하는 값은 MemberRole과 같다`() {
        assertEquals(
            MemberRole.entries.map { it.name }.toSet(),
            allowedValues("members", "members_role_check"),
            "members_role_check를 새 번호의 SQL 파일에서 고친다(docs/BE-ARCHITECTURE.md \"역할을 추가하려면\")",
        )
    }

    // enum에만 있는 값을 저장하면 제약에 걸려 AI 분석 결과가 통째로 저장되지 않는다
    @Test
    fun `AI 상태의 이유 제약이 허용하는 값은 AIStatusReason과 같다`() {
        assertEquals(
            AIStatusReason.entries.map { it.name }.toSet(),
            allowedValues("posts", "posts_ai_status_reason_check"),
            "posts_ai_status_reason_check를 새 번호의 SQL 파일에서 고친다",
        )
    }

    // 글 등록과 분석 결과가 기록과 한 트랜잭션이라, 제약에 걸리면 글까지 저장되지 않는다
    @Test
    fun `분석 기록의 제약이 허용하는 값은 enum과 같다`() {
        val expected =
            mapOf(
                "post_ai_analysis_logs_trigger_type_check" to PostAIAnalysisTrigger.entries,
                "post_ai_analysis_logs_status_check" to AIStatus.entries,
                "post_ai_analysis_logs_reason_check" to AIStatusReason.entries,
            )

        expected.forEach { (constraint, entries) ->
            assertEquals(entries.map { it.name }.toSet(), allowedValues("post_ai_analysis_logs", constraint), "$constraint 를 새 번호의 SQL 파일에서 고친다")
        }
    }

    // 기록이 그 일과 한 트랜잭션이라, 제약에 걸리면 관리자가 한 일까지 취소된다
    @Test
    fun `관리자 기록의 제약이 허용하는 값은 enum과 같다`() {
        val expected =
            mapOf(
                "admin_actions_action_check" to AdminActionType.entries,
                "admin_actions_target_type_check" to AdminActionTarget.entries,
            )

        expected.forEach { (constraint, entries) ->
            assertEquals(entries.map { it.name }.toSet(), allowedValues("admin_actions", constraint), "$constraint 를 새 번호의 SQL 파일에서 고친다")
        }
    }

    // 기록이 로그인과 한 트랜잭션이라, 제약에 걸리면 관리자가 로그인할 수 없다
    @Test
    fun `관리자 접속 기록의 제약이 허용하는 값은 AdminAccessType과 같다`() {
        assertEquals(
            AdminAccessType.entries.map { it.name }.toSet(),
            allowedValues("admin_access_logs", "admin_access_logs_event_check"),
            "admin_access_logs_event_check를 새 번호의 SQL 파일에서 고친다",
        )
    }

    // 숨긴 이유는 네 표에 함께 저장하고 결과는 알림에도 남긴다. 한 곳이라도 값이 모자라면 그 일이 통째로 취소된다
    @Test
    fun `숨긴 기록과 신고와 알림의 제약이 허용하는 값은 enum과 같다`() {
        val expected =
            listOf(
                Triple("posts", "posts_hidden_reason_check", HideReason.entries),
                Triple("comments", "comments_hidden_reason_check", HideReason.entries),
                Triple("content_hides", "content_hides_reason_check", HideReason.entries),
                Triple("content_hides", "content_hides_target_type_check", ModerationTarget.entries),
                Triple("content_reports", "content_reports_target_type_check", ModerationTarget.entries),
                Triple("content_reports", "content_reports_reason_check", ReportReason.entries),
                Triple("content_reports", "content_reports_resolution_check", ReportResolution.entries),
                Triple("notifications", "notifications_type_check", NotificationType.entries),
                Triple("notifications", "notifications_target_type_check", NotificationTarget.entries),
                Triple("notifications", "notifications_hide_reason_check", HideReason.entries),
            )

        expected.forEach { (table, constraint, entries) ->
            assertEquals(entries.map { it.name }.toSet(), allowedValues(table, constraint), "$constraint 를 새 번호의 SQL 파일에서 고친다")
        }
    }

    // Flyway는 실행 기록을 두는 flyway 스키마를 search_path 맨 앞에 넣는다(11.7.2 PostgreSQLConnection.changeCurrentSchemaTo).
    // SQL에 스키마를 적지 않고 CREATE TABLE posts_x라고만 쓰면 public이 아니라 여기에 생긴다
    @Test
    fun `flyway 스키마에는 실행 기록 표만 있다`() {
        val relations =
            strings("SELECT relname FROM pg_class WHERE relnamespace = 'flyway'::regnamespace AND relkind NOT IN ('i', 'I')")

        assertEquals(setOf("flyway_schema_history"), relations, "SQL 파일에서 표 이름을 public.<표>로 적는다")
    }

    private fun allowedValues(table: String, constraint: String): Set<String> {
        val definition =
            strings("SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conrelid = 'public.$table'::regclass AND conname = '$constraint'").singleOrNull()

        return Regex("'([^']+)'").findAll(definition.orEmpty()).map { it.groupValues[1] }.toSet()
    }

    private fun strings(sql: String): Set<String> = jdbc.queryForList(sql.trimIndent(), String::class.java).filterNotNull().toSortedSet()

    companion object {
        private val FOREIGN_KEYS_WITHOUT_INDEX =
            setOf(
                // 탈퇴해도 회원 행은 익명으로 바뀔 뿐 지워지지 않는다(AccountDeletionService.purge)
                "uploaded_images.member_id",
            )
    }
}
