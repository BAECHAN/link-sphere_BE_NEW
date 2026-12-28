package com.example.linksphere.domain.auth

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

// V28은 접속 기록이 있는 운영 DB에서만 주소를 옮긴다. 다른 통합 테스트의 DB는 비어 있어 그 부분이 실행되지 않으므로, 같은 컨테이너에
// DB를 하나 더 만들어 운영처럼 기록을 넣은 뒤 실행한다(FeedBotMigrationIntegrationTest와 같은 방식).
@PostgresIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AdminNetworkMigrationIntegrationTest {

    @Autowired private lateinit var postgres: PostgreSQLContainer

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Test
    fun `로그인에 성공한 주소만 겹치지 않게 옮기고 IPv6은 앞 64비트로 묶는다`() {
        val production = emptyDatabase("admin_network_migration")
        migrate(production, "27")
        listOf(
            "LOGIN" to "203.0.113.7",
            "LOGIN" to "203.0.113.7",
            "LOGOUT" to "203.0.113.8",
            "LOGIN_FAILED" to "203.0.113.9",
            "LOGIN" to null,
            "LOGIN" to "2001:db8:1:2:aaaa:bbbb:cccc:dddd",
            "LOGIN" to "2001:db8:1:2:1111:2222:3333:4444",
        ).forEach { (event, ip) ->
            production.update("INSERT INTO admin_access_logs (id, event, client_ip, created_at) VALUES (gen_random_uuid(), ?, ?, now())", event, ip)
        }

        migrate(production, "29")

        assertEquals(setOf("203.0.113.7/32", "2001:db8:1:2::/64"), production.queryForList<String>("SELECT network::text FROM admin_allowed_networks").toSet())
    }

    @Test
    fun `접속 기록이 없는 DB에는 아무 주소도 넣지 않는다`() {
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM admin_allowed_networks", Int::class.java))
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
