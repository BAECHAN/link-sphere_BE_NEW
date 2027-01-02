package com.example.linksphere.architecture

import com.example.linksphere.support.PostgresIntegrationTest
import com.example.linksphere.support.emptyDatabase
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.SQLException

/**
 * 앱이 접속하는 역할 link_sphere_app이 내용은 읽고 쓰되 구조는 바꾸지 못하는지 본다(docs/DEPLOY.md 16-3).
 * 권한은 V42가 주고, 그 뒤에 만든 표에는 V42가 정한 기본 권한이 붙는다.
 */
@PostgresIntegrationTest
class AppDBRoleIntegrationTest {

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Test
    fun `앱은 link_sphere_app으로 접속한다`() {
        assertEquals("link_sphere_app", jdbc.queryForObject("SELECT current_user", String::class.java))
    }

    @Test
    fun `모든 표에서 읽기와 쓰기 네 가지만 할 수 있다`() {
        val privileges = jdbc.queryForList(TABLE_PRIVILEGES).associate { it["relname"] to it["privileges"] }

        // 카탈로그를 잘못 읽어 0건으로 통과하지 않게 한다
        assertTrue("posts" in privileges, "표 목록을 읽지 못했다: $privileges")
        assertEquals(emptyMap<Any?, Any?>(), privileges.filterValues { it != READ_WRITE }, "새 번호의 SQL 파일에서 link_sphere_app의 권한을 고친다")
    }

    @Test
    fun `번호를 DB가 매기는 표에도 행을 넣을 수 있다`() {
        jdbc.update("INSERT INTO categories (name, slug, sort_order) VALUES ('권한 확인', 'app-role', 1)")

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM categories WHERE slug = 'app-role'", Int::class.java))
    }

    // vector는 extensions 스키마에 있다. 역할의 search_path에 없으면 AI 검색과 임베딩 저장이 실패한다
    @Test
    fun `스키마를 적지 않고 vector를 비교할 수 있다`() {
        assertEquals(1.0, jdbc.queryForObject("SELECT '[1,0]'::vector <=> '[0,1]'::vector", Double::class.java))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "CREATE TABLE public.made_by_app (id int)",
            "ALTER TABLE public.posts ADD COLUMN made_by_app int",
            "DROP TABLE public.auth_rate_limits",
            "TRUNCATE public.auth_rate_limits",
            "CREATE ROLE made_by_app",
            "SELECT count(*) FROM flyway.flyway_schema_history",
        ],
    )
    fun `구조를 바꾸거나 실행 기록을 읽으면 권한이 없다고 거부된다`(sql: String) {
        val error = assertThrows(DataAccessException::class.java) { jdbc.execute(sql) }

        assertEquals(INSUFFICIENT_PRIVILEGE, (error.rootCause as SQLException).sqlState)
    }

    @Test
    fun `나중에 만든 표와 시퀀스에도 같은 권한이 저절로 붙는다`() {
        val database = postgres.emptyDatabase("app_role_default_privileges")
        Flyway.configure().dataSource(database.dataSource).defaultSchema("flyway").load().migrate()

        database.execute("CREATE TABLE public.added_later (id serial PRIMARY KEY)")

        assertEquals(READ_WRITE, database.queryForList(TABLE_PRIVILEGES).single { it["relname"] == "added_later" }["privileges"])
        assertEquals(
            true,
            database.queryForObject("SELECT has_sequence_privilege('link_sphere_app', 'public.added_later_id_seq', 'USAGE')", Boolean::class.java),
        )
    }

    companion object {
        private const val INSUFFICIENT_PRIVILEGE = "42501"
        private const val READ_WRITE = "DELETE,INSERT,SELECT,UPDATE"

        private val TABLE_PRIVILEGES =
            """
            SELECT relname, (
              SELECT string_agg(privilege, ',' ORDER BY privilege)
              FROM unnest(ARRAY['SELECT', 'INSERT', 'UPDATE', 'DELETE', 'TRUNCATE', 'REFERENCES', 'TRIGGER', 'MAINTAIN']) AS privilege
              WHERE has_table_privilege('link_sphere_app', pg_class.oid, privilege)
            ) AS privileges
            FROM pg_class
            WHERE relnamespace = 'public'::regnamespace AND relkind IN ('r', 'p')
            """.trimIndent()
    }
}
