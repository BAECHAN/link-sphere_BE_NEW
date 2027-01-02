package com.example.linksphere.domain.feed

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.exception.DuplicateFeedSourceException
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.FeedSourceNotFoundException
import com.example.linksphere.global.exception.InvalidFeedException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.support.PostgresIntegrationTest
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

// 봇 관리를 실제 Postgres로 본다. 실패한 요청이 기록까지 되돌리는지는 커밋해야 보여 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(FeedAdminService::class, FeedSourceWriteProcessor::class, AdminActionService::class, MemberService::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FeedAdminIntegrationTest {

    @Autowired private lateinit var feedAdminService: FeedAdminService

    @Autowired private lateinit var dataSource: DataSource

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var feedDetector: FeedDetector

    private val admin = UUID.randomUUID()
    private val bot = UUID.randomUUID()
    private val otherBot = UUID.randomUUID()
    private val origin = "https://$admin.example.com"

    @BeforeEach
    fun seed() {
        listOf(admin, bot, otherBot).forEach {
            jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", it, "$it@example.com", it.toString())
        }
        listOf(bot, otherBot).forEach { jdbc.update("INSERT INTO feed_bots (member_id, topic) VALUES (?, '관심사')", it) }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM admin_actions WHERE actor_id = ?", admin)
        jdbc.update("DELETE FROM feed_items WHERE normalized_url LIKE ?", "$origin%")
        listOf(bot, otherBot).forEach {
            jdbc.update("DELETE FROM feed_sources WHERE bot_id = ?", it)
            jdbc.update("DELETE FROM feed_bots WHERE member_id = ?", it)
            jdbc.update("DELETE FROM posts WHERE user_id = ?", it)
        }
        listOf(admin, bot, otherBot).forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
    }

    @Test
    fun `출처마다 상태와 올린 글 수를 주고 지워진 글은 세지 않는다`() {
        val source = insertSource("출처", lastError = "막힘")
        val unused = insertSource("쓰지 않은 출처")
        insertItem(source, insertPost(), "2026-12-01T00:00:00Z")
        insertItem(source, insertPost(), "2026-12-05T00:00:00Z")
        insertItem(source, null, "2026-12-09T00:00:00Z")

        val feed = feedAdminService.getFeed()

        assertEquals(FeedBotResponse(bot, bot.toString(), "관심사"), feed.bots.single { it.id == bot })
        val response = feed.sources.single { it.id == source }
        assertEquals(2, response.postCount)
        assertEquals("2026-12-05T00:00:00Z", response.lastPostedAt.toString())
        assertEquals("막힘", response.lastError)
        assertEquals("2026-12-10T00:00:00Z", response.lastErrorAt.toString())
        assertEquals(0, feed.sources.single { it.id == unused }.postCount)
        assertNull(feed.sources.single { it.id == unused }.lastPostedAt)
    }

    @Test
    fun `넣은 주소가 아니라 찾은 주소로 저장하고 기록을 남긴다`() {
        detects("$origin/blog", "$origin/feed")

        val id = feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/blog", " 새 출처 ", bot)).id

        val saved = source(id)
        assertEquals(listOf("새 출처", "$origin/feed", bot, true), listOf(saved["name"], saved["url"], saved["bot_id"], saved["enabled"]))
        assertNull(saved["last_fetched_at"])
        assertEquals(listOf("FEED_SOURCE_CREATE FEED_SOURCE $id"), actions())
    }

    @Test
    fun `주소를 확인하는 동안 DB 연결을 쥐지 않는다`() {
        val id = insertSource("출처")
        val held = mutableListOf<Int>()
        doAnswer {
            held += dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean.activeConnections
            DetectedFeed("$origin/${held.size}", "이름", listOf("글"))
        }.`when`(feedDetector).detect("$origin/blog")

        feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/blog", "새 출처", bot))
        feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/blog", "출처", bot))

        assertEquals(listOf(0, 0), held)
    }

    @Test
    fun `확인에 실패하면 저장도 기록도 하지 않는다`() {
        val id = insertSource("출처")
        doThrow(InvalidFeedException(ErrorCode.FEED_NOT_DETECTED, "없음")).`when`(feedDetector).detect("$origin/none")

        assertThrows(InvalidFeedException::class.java) { feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/none", "새 출처", bot)) }
        assertThrows(InvalidFeedException::class.java) { feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/none", "바꾼 이름", bot)) }

        assertEquals("출처", source(id)["name"])
        assertEquals(1, countSources())
        assertEquals(emptyList<String>(), actions())
    }

    @Test
    fun `이미 있는 주소면 추가도 수정도 막는다`() {
        val existing = insertSource("출처")
        val other = insertSource("다른 출처")
        detects("$origin/blog", source(existing)["url"] as String)

        assertThrows(DuplicateFeedSourceException::class.java) { feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/blog", "새 출처", bot)) }
        assertThrows(DuplicateFeedSourceException::class.java) { feedAdminService.updateSource(admin, other, FeedSourceSaveRequest("$origin/blog", "바꾼 이름", bot)) }

        assertEquals("다른 출처", source(other)["name"])
        assertEquals(emptyList<String>(), actions())
    }

    // 둘 다 "없는 주소"라고 확인한 뒤에 저장하면 나중 것은 유니크 제약에 걸린다. 주소가 같은 행을 커밋하지 않고 쥐어 그 순서를 만든다
    @Test
    fun `같은 주소를 동시에 추가하면 나중 것은 중복으로 거절된다`() {
        detects("$origin/blog", "$origin/feed")
        val executor = Executors.newSingleThreadExecutor()

        try {
            val second =
                dataSource.connection.use { first ->
                    first.autoCommit = false
                    first.prepareStatement("INSERT INTO feed_sources (id, name, url, bot_id) VALUES (?, '먼저', ?, ?)").use {
                        it.setObject(1, UUID.randomUUID())
                        it.setString(2, "$origin/feed")
                        it.setObject(3, bot)
                        it.executeUpdate()
                    }
                    val waiting = executor.submit { feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/blog", "나중", bot)) }
                    awaitLockWait()
                    first.commit()
                    waiting
                }

            val failure = assertThrows(ExecutionException::class.java) { second.get(10, TimeUnit.SECONDS) }
            assertInstanceOf(DuplicateFeedSourceException::class.java, failure.cause)
        } finally {
            executor.shutdownNow()
        }

        assertEquals(1, countSources())
        assertEquals(emptyList<String>(), actions())
    }

    @Test
    fun `없는 봇이면 저장하지 않는다`() {
        detects("$origin/blog", "$origin/feed")

        assertThrows(InvalidInputException::class.java) { feedAdminService.createSource(admin, FeedSourceSaveRequest("$origin/blog", "새 출처", UUID.randomUUID())) }

        assertEquals(0, countSources())
    }

    @Test
    fun `이름과 봇만 고치면 사이트를 읽지 않고 상태도 그대로다`() {
        val id = insertSource("출처", lastError = "막힘")

        feedAdminService.updateSource(admin, id, FeedSourceSaveRequest(source(id)["url"] as String, "바꾼 이름", otherBot))

        val saved = source(id)
        assertEquals(listOf("바꾼 이름", otherBot, "막힘"), listOf(saved["name"], saved["bot_id"], saved["last_error"]))
        assertNotNull(saved["last_fetched_at"])
        assertNotNull(saved["last_error_at"])
        assertEquals(listOf("FEED_SOURCE_UPDATE FEED_SOURCE $id"), actions())
        verifyNoInteractions(feedDetector)
    }

    @Test
    fun `주소를 바꾸면 읽은 결과를 비운다`() {
        val id = insertSource("출처", lastError = "막힘")
        detects("$origin/blog", "$origin/feed")

        feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/blog", "출처", bot))

        val saved = source(id)
        assertEquals("$origin/feed", saved["url"])
        assertNull(saved["last_fetched_at"])
        assertNull(saved["last_error"])
        assertNull(saved["last_error_at"])
    }

    @Test
    fun `출처를 고쳐도 등록한 시각은 그대로 준다`() {
        val id = insertSource("출처")
        detects("$origin/blog", "$origin/feed")

        feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/blog", "바꾼 이름", otherBot))

        val response = feedAdminService.getFeed().sources.single { it.id == id }
        assertEquals("바꾼 이름", response.name)
        assertEquals("2026-12-01T00:00:00Z", response.createdAt.toString())
    }

    // 블로그 주소로 고쳤는데 거기서 찾은 피드가 지금 주소와 같을 때
    @Test
    fun `찾은 주소가 지금과 같고 다른 것도 그대로면 상태를 두고 기록하지 않는다`() {
        val id = insertSource("출처", lastError = "막힘")
        detects("$origin/blog", source(id)["url"] as String)

        feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/blog", "출처", bot))

        assertEquals("막힘", source(id)["last_error"])
        assertEquals(emptyList<String>(), actions())
    }

    @Test
    fun `켜고 끄면 기록하고 이미 그 상태면 기록하지 않는다`() {
        val id = insertSource("출처")

        feedAdminService.setSourceEnabled(admin, id, false)
        feedAdminService.setSourceEnabled(admin, id, false)
        assertEquals(false, source(id)["enabled"])
        feedAdminService.setSourceEnabled(admin, id, true)

        assertEquals(true, source(id)["enabled"])
        assertEquals(listOf("FEED_SOURCE_DISABLE FEED_SOURCE $id", "FEED_SOURCE_ENABLE FEED_SOURCE $id"), actions())
    }

    @Test
    fun `출처를 지워도 올린 글과 다시 올리지 않는 기록은 남는다`() {
        val id = insertSource("출처")
        val post = insertPost()
        insertItem(id, post, "2026-12-01T00:00:00Z")

        feedAdminService.deleteSource(admin, id)

        assertEquals(0, countSources())
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Int::class.java, post))
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM feed_items WHERE post_id = ? AND source_id IS NULL", Int::class.java, post))
        assertEquals(listOf("FEED_SOURCE_DELETE FEED_SOURCE $id"), actions())
    }

    @Test
    fun `없는 출처면 모두 FEED_SOURCE_NOT_FOUND이고 기록하지 않는다`() {
        val id = UUID.randomUUID()

        assertThrows(FeedSourceNotFoundException::class.java) { feedAdminService.updateSource(admin, id, FeedSourceSaveRequest("$origin/a", "이름", bot)) }
        assertThrows(FeedSourceNotFoundException::class.java) { feedAdminService.setSourceEnabled(admin, id, false) }
        assertThrows(FeedSourceNotFoundException::class.java) { feedAdminService.deleteSource(admin, id) }

        assertEquals(emptyList<String>(), actions())
        verifyNoInteractions(feedDetector)
    }

    @Test
    fun `관심사는 앞뒤 공백을 떼어 저장하고 그대로면 기록하지 않는다`() {
        feedAdminService.updateBotTopic(admin, bot, "  새 관심사 ")
        feedAdminService.updateBotTopic(admin, bot, "새 관심사")

        assertEquals("새 관심사", topic(bot))
        assertEquals("관심사", topic(otherBot))
        assertEquals(listOf("FEED_BOT_TOPIC_UPDATE FEED_BOT $bot"), actions())
    }

    // 😀처럼 두 자리를 쓰는 글자도 한 글자로 센다
    @Test
    fun `관심사는 1자부터 300자까지다`() {
        listOf("", "   ", "가".repeat(301)).forEach {
            assertThrows(InvalidInputException::class.java) { feedAdminService.updateBotTopic(admin, bot, it) }
        }
        assertThrows(InvalidInputException::class.java) { feedAdminService.updateBotTopic(admin, UUID.randomUUID(), "관심사") }
        assertEquals("관심사", topic(bot))

        feedAdminService.updateBotTopic(admin, bot, "😀".repeat(300) + " ")

        assertEquals("😀".repeat(300), topic(bot))
    }

    private fun awaitLockWait() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)

        while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query ILIKE '%feed_sources%'", Int::class.java) == 0) {
            check(System.nanoTime() < deadline) { "두 번째 추가가 잠금을 기다리지 않음" }
            Thread.sleep(20)
        }
    }

    private fun detects(input: String, url: String) {
        doReturn(DetectedFeed(url, "이름", listOf("글"))).`when`(feedDetector).detect(input)
    }

    private fun insertSource(name: String, lastError: String? = null): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO feed_sources (id, name, url, bot_id, last_fetched_at, last_error, last_error_at, created_at) VALUES (?, ?, ?, ?, now(), ?, ?::timestamptz, '2026-12-01T00:00:00Z')", id, name, "$origin/$id", bot, lastError, lastError?.let { "2026-12-10T00:00:00Z" })
        return id
    }

    private fun insertPost(): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO posts (id, user_id, title, url) VALUES (?, ?, '글', ?)", id, bot, "$origin/$id")
        return id
    }

    private fun insertItem(source: UUID, post: UUID?, createdAt: String) {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO feed_items (id, source_id, post_id, normalized_url, created_at) VALUES (?, ?, ?, ?, ?::timestamptz)", id, source, post, "$origin/item/$id", createdAt)
    }

    private fun source(id: UUID): Map<String, Any?> = jdbc.queryForMap("SELECT * FROM feed_sources WHERE id = ?", id)

    private fun countSources(): Int = jdbc.queryForObject("SELECT count(*) FROM feed_sources WHERE url LIKE ?", Int::class.java, "$origin%")!!

    private fun topic(botId: UUID): String = jdbc.queryForObject("SELECT topic FROM feed_bots WHERE member_id = ?", String::class.java, botId)!!

    private fun actions(): List<String> = jdbc.queryForList(
        "SELECT action || ' ' || target_type || ' ' || target_id FROM admin_actions WHERE actor_id = ? ORDER BY created_at",
        String::class.java,
        admin,
    ).filterNotNull()
}
