package com.example.linksphere.domain.admin

import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * 신고 화면을 연 기록이 정말 저장되는지 실제 Postgres로 본다. 컨트롤러가 트랜잭션 밖에서 부르고, 읽기 전용 트랜잭션에서는 저장이 오류 없이
 * 빠지므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다. 로그인 기록은 AdminAuthIntegrationTest가 본다.
 */
@PostgresIntegrationTest
@Import(AdminAccessLogService::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AdminAccessLogIntegrationTest {

    @Autowired private lateinit var adminAccessLogService: AdminAccessLogService

    @Autowired private lateinit var jdbc: JdbcTemplate

    private val admin = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, nickname, role) VALUES (?, 'admin', 'ADMIN')", admin)
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_access_logs WHERE member_id = ?", admin)
        jdbc.update("DELETE FROM members WHERE id = ?", admin)
    }

    @Test
    fun `신고 화면을 열 때마다 회원과 IP를 남긴다`() {
        repeat(2) { adminAccessLogService.recordReportView(admin, "203.0.113.7") }

        assertEquals(List(2) { "REPORT_VIEW 203.0.113.7" }, logs("event || ' ' || client_ip"))
    }

    // 고시는 1년 이상 두라고 한다. 윤년에도 1년이 되도록 366일이다
    @Test
    fun `접속 기록은 366일이 지나야 지운다`() {
        val now = Instant.now()
        mapOf("LOGIN" to Duration.ofDays(366).plusSeconds(1), "REPORT_VIEW" to Duration.ofDays(366).plusSeconds(1), "LOGOUT" to Duration.ofDays(365)).forEach { (event, age) ->
            jdbc.update("INSERT INTO admin_access_logs (id, event, member_id, created_at) VALUES (gen_random_uuid(), ?, ?, ?)", event, admin, Timestamp.from(now.minus(age)))
        }

        adminAccessLogService.purgeExpired(now)

        assertEquals(listOf("LOGOUT"), logs("event"))
    }

    private fun logs(column: String): List<String> = jdbc.queryForList("SELECT $column FROM admin_access_logs WHERE member_id = ?", String::class.java, admin).filterNotNull()
}
