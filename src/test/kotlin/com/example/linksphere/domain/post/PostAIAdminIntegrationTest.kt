package com.example.linksphere.domain.post

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// 다시 맡기기를 실제 Postgres로 본다. 겹친 두 요청의 승패는 커밋이 실제로 겹쳐야 보여 테스트 트랜잭션 밖에서
// 돌고 끝나면 지운다(PostAIJobConcurrencyIntegrationTest와 같은 방식). 다른 테스트가 남긴 글이 있을 수 있어
// 이 테스트가 만든 글의 id만 골라 비교한다.
@PostgresIntegrationTest
// PostAdminIntegrationTest와 같은 목록이라 Spring 환경 하나를 함께 쓴다
@Import(PostAIAdminService::class, PostAIAnalysisLogService::class, AdminActionService::class, PostAdminService::class, MemberService::class)
@RecordApplicationEvents
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostAIAdminIntegrationTest {

    @Autowired private lateinit var postAIAdminService: PostAIAdminService

    @Autowired private lateinit var postAdminService: PostAdminService

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var events: ApplicationEvents

    private val admin = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val now = Instant.now()

    @BeforeEach
    fun seed() {
        listOf(admin, other).forEach {
            jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", it, "$it@example.com", it.toString())
        }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_actions WHERE actor_id = ?", admin)
        listOf(admin, other).forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
    }

    @Test
    fun `맡길 수 있는 글만 바꾸고 글마다 기록을 남긴다`() {
        val failed = insertPost("FAILED")
        val none = insertPost("NONE", owner = other, isPrivate = true)
        val stalled = insertPost("PENDING", createdAgo = Duration.ofHours(2))
        val processing = insertPost("PENDING")
        val completed = insertPost("COMPLETED")
        val missing = UUID.randomUUID()

        val result = postAIAdminService.retry(admin, listOf(failed, none, stalled, processing, completed, missing, failed))

        val expected = setOf(failed, none, stalled)
        assertEquals(expected, result.requestedIds.toSet())
        assertEquals(expected.size, result.requestedIds.size)
        assertEquals(setOf(processing, completed, missing), result.skippedIds.toSet())
        expected.forEach { assertEquals("PENDING", statusOf(it)) }
        assertEquals("COMPLETED", statusOf(completed))
        assertEquals(expected, actionTargets().toSet())
        assertEquals(expected.size, actionTargets().size)
        assertEquals(expected.sorted(), analysisLogTargets().sorted())
        assertEquals(listOf(result.requestedIds), events.stream(PostReanalysisRequestedEvent::class.java).toList().map { it.postIds })

        // 방금 맡겼으니 오래된 글이라도 처리 중으로 보인다
        assertEquals(PostAdminStatus.PROCESSING, postAdminService.getPostsByIds(admin, listOf(stalled)).content.single().status)
    }

    @Test
    fun `맡길 글이 하나도 없으면 기록도 잡도 만들지 않는다`() {
        val result = postAIAdminService.retry(admin, listOf(insertPost("COMPLETED")))

        assertEquals(emptyList<UUID>(), result.requestedIds)
        assertEquals(emptyList<UUID>(), actionTargets())
        assertEquals(0, events.stream(PostReanalysisRequestedEvent::class.java).count())
    }

    // 가운데 글을 먼저 잠가 두 요청을 그 앞에서 멈춘 뒤 함께 풀어 준다. 보낸 순서대로 잠그면 이때 서로 기다리다 하나가 실패한다
    @Test
    fun `서로 반대 순서로 보낸 두 요청이 겹쳐도 글마다 한 번만 맡긴다`() {
        val posts = List(10) { insertPost("FAILED") }.sorted()
        val executor = Executors.newFixedThreadPool(2)

        val results =
            try {
                TransactionTemplate(transactionManager)
                    .execute {
                        jdbc.queryForList("SELECT id FROM posts WHERE id = ? FOR UPDATE", posts[5])
                        val requests = listOf(posts, posts.reversed()).map { ids -> executor.submit(Callable { postAIAdminService.retry(admin, ids) }) }
                        awaitBlockedRequests(2)
                        requests
                    }
                    .map { it.get(10, TimeUnit.SECONDS) }
            } finally {
                executor.shutdown()
            }

        assertEquals(posts, results.flatMap { it.requestedIds }.sorted())
        assertEquals(posts, results.flatMap { it.skippedIds }.sorted())
        assertEquals(posts, actionTargets().sorted())
        assertEquals(posts, analysisLogTargets().sorted())
    }

    private fun awaitBlockedRequests(count: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)

        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java)!! < count) {
            check(System.nanoTime() < deadline) { "두 요청이 잠금을 기다리지 않는다" }
            Thread.sleep(20)
        }
    }

    private fun insertPost(
        status: String,
        owner: UUID = admin,
        isPrivate: Boolean = false,
        createdAgo: Duration = Duration.ZERO,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, ai_status, ai_summary, is_private, created_at) VALUES (?, ?, ?, '제목', ?, ?, ?, ?)",
            id,
            owner,
            "https://example.com/$id",
            status,
            if (status == "COMPLETED") "요약" else null,
            isPrivate,
            at(createdAgo),
        )
        return id
    }

    private fun at(ago: Duration): OffsetDateTime = now.minus(ago).atOffset(ZoneOffset.UTC)

    private fun statusOf(id: UUID): String = jdbc.queryForObject("SELECT ai_status FROM posts WHERE id = ?", String::class.java, id)!!

    private fun analysisLogTargets(): List<UUID> = jdbc.queryForList(
        "SELECT l.post_id FROM post_ai_analysis_logs l JOIN posts p ON p.id = l.post_id WHERE p.user_id IN (?, ?) AND l.trigger_type = 'ADMIN'",
        UUID::class.java,
        admin,
        other,
    ).filterNotNull()

    private fun actionTargets(): List<UUID> = jdbc.queryForList(
        "SELECT target_id FROM admin_actions WHERE actor_id = ? AND action = 'AI_ANALYSIS_RETRY' AND target_type = 'POST'",
        UUID::class.java,
        admin,
    ).filterNotNull()
}
