package com.example.linksphere.domain.feed

import com.example.linksphere.support.PostgresIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.queryForList
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.testcontainers.postgresql.PostgreSQLContainer

// V12·V13은 링크봇이 있는 운영 DB에서만 행을 넣고, V41은 봇의 프로필 사진을 바꾼다. 다른 통합 테스트의 DB는 비어 있어 그 부분이 실행되지 않으므로, 같은 컨테이너에
// DB를 하나 더 만들어 운영처럼 링크봇과 출처를 넣은 뒤 실행한다.
@PostgresIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FeedBotMigrationIntegrationTest {

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Test
    fun `링크봇이 있으면 기존 출처를 링크봇에 잇고 새 봇과 출처를 더한다`() {
        val production = emptyDatabase("feed_bot_migration")
        migrate(production, "11")
        production.update(
            "INSERT INTO members (id, email, password, nickname, is_bot) VALUES (gen_random_uuid(), 'bot@link-sphere.local', '!', '링크봇', true)",
        )
        production.update("INSERT INTO members (id, email, password, nickname) VALUES (gen_random_uuid(), 'human@example.com', 'enc', '사람')")
        production.update("INSERT INTO feed_sources (id, name, url, enabled) VALUES (gen_random_uuid(), '켜진 출처', 'https://example.com/on', true)")
        production.update("INSERT INTO feed_sources (id, name, url, enabled) VALUES (gen_random_uuid(), '꺼진 출처', 'https://example.com/off', false)")

        migrate(production, "13")

        assertEquals(
            setOf("링크봇", "일상봇", "프론트봇"),
            production.queryForList<String>("SELECT m.nickname FROM feed_bots b JOIN members m ON m.id = b.member_id WHERE m.is_bot AND b.topic <> ''").toSet(),
        )
        assertEquals(
            setOf("링크봇:꺼진 출처", "링크봇:켜진 출처"),
            production.queryForList<String>(
                "SELECT m.nickname || ':' || s.name FROM feed_sources s JOIN members m ON m.id = s.bot_id WHERE s.url LIKE 'https://example.com/%'",
            ).toSet(),
        )
        assertEquals(
            setOf("링크봇:2", "일상봇:11", "프론트봇:8"),
            production.queryForList<String>("SELECT m.nickname || ':' || count(*) FROM feed_sources s JOIN members m ON m.id = s.bot_id GROUP BY m.nickname").toSet(),
        )
    }

    @Test
    fun `링크봇이 없는 DB에는 봇도 출처도 넣지 않는다`() {
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM feed_sources", Int::class.java))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM feed_bots", Int::class.java))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM members WHERE nickname IN ('프론트봇', '일상봇')", Int::class.java))
    }

    @Test
    fun `봇의 프로필 사진만 바꾸고 이름이 같은 사람의 사진은 그대로 둔다`() {
        val production = emptyDatabase("feed_bot_image_migration")
        migrate(production, "40")
        listOf(Triple("링크봇", true, "https://example.com/old.png"), Triple("프론트봇", true, null), Triple("일상봇", false, "https://example.com/human.png"))
            .forEach { (nickname, isBot, image) ->
                production.update(
                    "INSERT INTO members (id, email, password, nickname, is_bot, image) VALUES (gen_random_uuid(), ?, '!', ?, ?, ?)",
                    "$nickname@example.com",
                    nickname,
                    isBot,
                    image,
                )
            }

        migrate(production, "41")

        assertEquals(
            setOf(
                "링크봇:https://linksphere.click/bots/linkbot.webp",
                "프론트봇:https://linksphere.click/bots/frontbot.webp",
                "일상봇:https://example.com/human.png",
            ),
            production.queryForList<String>("SELECT nickname || ':' || image FROM members").toSet(),
        )
    }

    private fun emptyDatabase(name: String): JdbcTemplate {
        jdbc.execute("CREATE DATABASE $name")
        val url = postgres.jdbcUrl.replace("/${postgres.databaseName}", "/$name")
        val database = JdbcTemplate(DriverManagerDataSource(url, postgres.username, postgres.password))
        // 역할은 DB가 아니라 서버에 하나라 컨테이너를 띄울 때 이미 만들었다
        val prelude = ClassPathResource("db/prelude.sql").getContentAsString(Charsets.UTF_8).replace("CREATE ROLE adhoc_readonly;", "")
        database.execute(prelude)
        return database
    }

    private fun migrate(database: JdbcTemplate, target: String) {
        Flyway.configure().dataSource(database.dataSource).defaultSchema("flyway").target(target).load().migrate()
    }
}
