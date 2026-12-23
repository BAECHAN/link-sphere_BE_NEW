package com.example.linksphere.domain.post

import com.example.linksphere.support.PostgresIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.testcontainers.postgresql.PostgreSQLContainer

// V17은 이미 있는 글의 새 열을 관리자 기록으로 채운다. 다른 통합 테스트의 DB는 비어 있어 그 부분이 보이지 않으므로, 같은 컨테이너에 DB를
// 하나 더 만들어 글과 기록을 넣은 뒤 실행한다(FeedBotMigrationIntegrationTest와 같은 방식).
@PostgresIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostAIRetryMigrationIntegrationTest {

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Test
    fun `관리자가 다시 맡긴 글만 표시하고, 본문이 없던 글에는 내용이 짧다는 이유를 단다`() {
        val database = emptyDatabase("post_ai_retry_migration")
        migrate(database, "16")
        database.update("INSERT INTO members (id, email, password, nickname) VALUES (gen_random_uuid(), 'admin@example.com', 'enc', '관리자')")
        listOf("다시 맡겨 완료" to "COMPLETED", "다시 맡겨 본문 없음" to "NONE", "그대로 본문 없음" to "NONE").forEach { (title, status) ->
            database.update(
                "INSERT INTO posts (id, user_id, url, title, ai_status) SELECT gen_random_uuid(), id, 'https://example.com', ?, ? FROM members",
                title,
                status,
            )
        }
        database.update(
            "INSERT INTO admin_actions (id, actor_id, action, target_type, target_id, created_at) " +
                "SELECT gen_random_uuid(), user_id, 'AI_ANALYSIS_RETRY', 'POST', id, now() FROM posts WHERE title LIKE '다시%'",
        )

        migrate(database, "17")

        assertEquals(
            setOf("다시 맡겨 완료:true:-", "다시 맡겨 본문 없음:true:CONTENT_TOO_SHORT", "그대로 본문 없음:false:-"),
            database.queryForList("SELECT title || ':' || ai_retried || ':' || COALESCE(ai_status_reason, '-') FROM posts", String::class.java).toSet(),
        )
    }

    private fun emptyDatabase(name: String): JdbcTemplate {
        jdbc.execute("CREATE DATABASE $name")
        val url = postgres.jdbcUrl.replace("/${postgres.databaseName}", "/$name")
        val database = JdbcTemplate(DriverManagerDataSource(url, postgres.username, postgres.password))
        // 역할은 DB가 아니라 서버에 하나라 컨테이너를 띄울 때 이미 만들었다
        database.execute(ClassPathResource("db/prelude.sql").getContentAsString(Charsets.UTF_8).replace("CREATE ROLE adhoc_readonly;", ""))
        return database
    }

    private fun migrate(database: JdbcTemplate, target: String) {
        Flyway.configure().dataSource(database.dataSource).defaultSchema("flyway").target(target).load().migrate()
    }
}
