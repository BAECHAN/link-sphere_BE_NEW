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

// V21은 이미 있는 유튜브 글의 새 열을 미리보기 기록으로 채우고, V40은 고른 글의 제목을 받은 제목으로 맞춘다. 다른 통합 테스트의 DB는 비어 있어 그 부분이 보이지 않으므로, 같은
// 컨테이너에 DB를 하나 더 만들어 글과 기록을 넣은 뒤 실행한다(PostAIRetryMigrationIntegrationTest와 같은 방식).
@PostgresIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostVideoTitleMigrationIntegrationTest {

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Test
    fun `미리보기 기록이 있는 유튜브 영상 글만 받은 제목을 채우고 글 제목은 그대로 둔다`() {
        val database = emptyDatabase("post_video_title_migration")
        migrate(database, "20")
        database.update("INSERT INTO members (id, email, password, nickname) VALUES (gen_random_uuid(), 'a@example.com', 'enc', '회원')")
        listOf(
            "유튜브 제목" to "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "내가 쓴 제목" to "https://youtu.be/aaaaaaaaaaa?si=x",
            "짧은 영상" to "https://m.youtube.com/shorts/bbbbbbbbbbb",
            "재생목록" to "https://www.youtube.com/playlist?list=PLabc",
            "다른 사이트" to "https://example.com/youtube.com/watch?v=dQw4w9WgXcQ",
            "비슷한 주소" to "https://notyoutube.com/watch?v=dQw4w9WgXcQ",
        ).forEach { (title, url) ->
            insertPost(database, title, url)
            database.update("INSERT INTO link_previews (url_hash, url, title, fetched_at) VALUES (md5(?), ?, '유튜브 제목', now())", url, url)
        }
        insertPost(database, "기록 없는 영상", "https://youtu.be/ccccccccccc")

        migrate(database, "21")

        assertEquals(
            setOf("유튜브 제목:유튜브 제목", "내가 쓴 제목:유튜브 제목", "짧은 영상:유튜브 제목", "재생목록:-", "다른 사이트:-", "비슷한 주소:-", "기록 없는 영상:-"),
            database.queryForList("SELECT title || ':' || COALESCE(video_title, '-') FROM posts WHERE video_checked_at IS NULL", String::class.java).toSet(),
        )
    }

    @Test
    fun `고른 글의 제목만 받은 제목으로 맞추고 받은 제목이 없으면 그대로 둔다`() {
        val database = emptyDatabase("post_old_video_title_migration")
        migrate(database, "39")
        database.update("INSERT INTO members (id, email, password, nickname) VALUES (gen_random_uuid(), 'a@example.com', 'enc', '회원')")
        listOf(
            Triple("0bb0b16c-b71a-473e-a92c-645ef7e0bc5c", "옛 제목", "새 제목"),
            Triple("262b2cee-25f2-433d-828c-2b02a4ec01c9", "기록 없는 제목", null),
            Triple("7584228d-d561-4605-a9e6-9b2bfad573e6", "내가 쓴 제목", "새 제목"),
        ).forEach { (id, title, videoTitle) ->
            database.update(
                "INSERT INTO posts (id, user_id, url, title, video_title) SELECT ?::uuid, id, 'https://youtu.be/aaaaaaaaaaa', ?, ? FROM members",
                id,
                title,
                videoTitle,
            )
        }

        migrate(database, "40")

        assertEquals(setOf("새 제목", "기록 없는 제목", "내가 쓴 제목"), database.queryForList("SELECT title FROM posts", String::class.java).toSet())
    }

    private fun insertPost(database: JdbcTemplate, title: String, url: String) {
        database.update("INSERT INTO posts (id, user_id, url, title) SELECT gen_random_uuid(), id, ?, ? FROM members", url, title)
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
