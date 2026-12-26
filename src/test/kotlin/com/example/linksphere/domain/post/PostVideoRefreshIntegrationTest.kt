package com.example.linksphere.domain.post

import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Instant
import java.util.UUID

// 유튜브 영상 글을 새로 맞추거나 비울 때 무엇이 바뀌고 무엇이 남는지 실제 Postgres로 본다(docs/YOUTUBE-DATA.md)
@PostgresIntegrationTest
@Import(PostVideoRefreshService::class)
@RecordApplicationEvents
class PostVideoRefreshIntegrationTest {

    @Autowired private lateinit var service: PostVideoRefreshService

    @Autowired private lateinit var postRepository: PostRepository

    @Autowired private lateinit var entityManager: TestEntityManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var events: ApplicationEvents

    private val owner = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val thumbnail = "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg"
    private val video = PostVideo(postId, url, "dQw4w9WgXcQ")
    private val snippet = YoutubeSnippet("새 유튜브 제목", null, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")
    private val now = Instant.parse("2026-12-30T00:00:00Z")

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id) VALUES (?)", owner)
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, video_title, description, tags, og_image, og_image_thumbnail, ai_summary, ai_status) " +
                "VALUES (?, ?, ?, '유튜브 제목', '유튜브 제목', '설명', '{youtube.com,음악}', ?, 'https://linksphere.click/og-thumbnails/a.jpg', '요약', 'COMPLETED')",
            postId,
            owner,
            url,
            thumbnail,
        )
        postRepository.updateEmbedding(postId, List(768) { 0.1 }.toString())
        jdbc.update("INSERT INTO categories (id, name, slug) VALUES (9101, '음악', 'music-test')")
        jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, 9101)", postId)
        jdbc.update("INSERT INTO post_memos (user_id, post_id, content) VALUES (?, ?, '메모')", owner, postId)
        jdbc.update("INSERT INTO comments (post_id, user_id, content) VALUES (?, ?, '댓글')", postId, owner)
        jdbc.update("INSERT INTO bookmarks (user_id, post_id) VALUES (?, ?)", owner, postId)
    }

    @Test
    fun `영상이 있으면 유튜브 제목을 새 제목으로 맞추고 요약과 그림 주소는 둔다`() {
        assertEquals(PostVideoRefresh.SYNCED, refresh())

        val post = read()
        assertEquals("새 유튜브 제목", post["title"])
        assertEquals("새 유튜브 제목", post["video_title"])
        assertEquals("요약", post["ai_summary"])
        assertEquals("설명", post["description"])
        assertEquals(thumbnail, post["og_image"])
        assertEquals(now, checkedAt())
    }

    @Test
    fun `직접 쓴 제목은 두고 받은 제목만 새로 적는다`() {
        jdbc.update("UPDATE posts SET title = '내 제목' WHERE id = ?", postId)

        assertEquals(PostVideoRefresh.KEPT_TITLE, refresh())

        assertEquals("내 제목", read()["title"])
        assertEquals("새 유튜브 제목", read()["video_title"])
        assertEquals(now, checkedAt())
    }

    // 전에 받은 제목을 모르는 글은 유튜브 제목이 바뀐 것인지 직접 쓴 것인지 모르므로 바꾸지 않는다
    @Test
    fun `받은 제목이 없던 글은 제목이 달라도 두고, 다음부터 비교할 제목을 남긴다`() {
        jdbc.update("UPDATE posts SET video_title = NULL WHERE id = ?", postId)

        assertEquals(PostVideoRefresh.KEPT_TITLE, refresh())
        assertEquals("유튜브 제목", read()["title"])
        assertEquals("새 유튜브 제목", read()["video_title"])

        jdbc.update("UPDATE posts SET title = '새 유튜브 제목', video_title = NULL WHERE id = ?", postId)
        assertEquals(PostVideoRefresh.SYNCED, refresh())
    }

    @Test
    fun `유튜브 그림의 축소 사본은 지우고 다시 맡기지 않으며, 다른 그림의 사본은 둔다`() {
        refresh()

        assertNull(read()["og_image_thumbnail"])
        assertEquals(listOf(PostOGImageChangedEvent(postId, thumbnail, thumbnail)), events.stream(PostOGImageChangedEvent::class.java).toList())

        jdbc.update("UPDATE posts SET og_image = 'https://example.com/a.png', og_image_thumbnail = 'https://linksphere.click/b.jpg' WHERE id = ?", postId)
        refresh()

        assertEquals("https://linksphere.click/b.jpg", read()["og_image_thumbnail"])
    }

    @Test
    fun `사라진 영상이면 유튜브에서 받은 것과 그것으로 만든 것을 비운다`() {
        assertEquals(PostVideoRefresh.SYNCED, clear())

        val post = read()
        assertEquals(UNAVAILABLE_VIDEO_TITLE, post["title"])
        assertEquals("NONE", post["ai_status"])
        assertEquals("PAGE_NOT_FOUND", post["ai_status_reason"])
        assertEquals("{youtube.com}", post["tags"])
        listOf("description", "og_image", "og_image_thumbnail", "ai_summary", "embedding").forEach { assertNull(post[it], it) }
        assertEquals(now, checkedAt())
        assertEquals(listOf(PostOGImageChangedEvent(postId, thumbnail, null)), events.stream(PostOGImageChangedEvent::class.java).toList())
    }

    @Test
    fun `사라진 영상이어도 링크, 메모, 댓글, 북마크, 카테고리, 직접 쓴 제목은 남긴다`() {
        jdbc.update("UPDATE posts SET title = '내 제목' WHERE id = ?", postId)

        assertEquals(PostVideoRefresh.KEPT_TITLE, clear())

        assertEquals("내 제목", read()["title"])
        assertEquals(url, read()["url"])
        listOf("post_memos", "comments", "bookmarks", "post_categories").forEach { table ->
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM $table WHERE post_id = ?", Int::class.java, postId), table)
        }
    }

    // 비교할 제목이 없으면 유튜브에서 받은 제목일 수 있어 남겨 두지 않는다
    @Test
    fun `받은 제목을 모르는 글의 영상이 사라지면 제목도 안내 문구로 바꾼다`() {
        jdbc.update("UPDATE posts SET video_title = NULL WHERE id = ?", postId)

        clear()

        assertEquals(UNAVAILABLE_VIDEO_TITLE, read()["title"])
    }

    @Test
    fun `다시 공개된 영상은 제목과 그림이 돌아온다`() {
        clear()

        assertEquals(PostVideoRefresh.SYNCED, refresh())

        assertEquals("새 유튜브 제목", read()["title"])
        assertEquals(snippet.thumbnailUrl, read()["og_image"])
    }

    @Test
    fun `묻는 사이 링크가 바뀌었거나 지워진 글은 건드리지 않는다`() {
        jdbc.update("UPDATE posts SET url = 'https://example.com/new' WHERE id = ?", postId)

        assertEquals(PostVideoRefresh.SKIPPED, refresh())
        assertEquals(PostVideoRefresh.SKIPPED, clear())
        assertEquals("유튜브 제목", read()["title"])
        assertEquals("요약", read()["ai_summary"])

        jdbc.update("DELETE FROM posts WHERE id = ?", postId)
        entityManager.clear()
        assertEquals(PostVideoRefresh.SKIPPED, clear())
    }

    @Test
    fun `findVideos는 영상 주소인 글만, 확인한 지 오래된 것부터 돌려준다`() {
        val checked = insertPost("https://youtu.be/aaaaaaaaaaa", checkedAt = "2026-12-20")
        insertPost("https://www.youtube.com/playlist?list=PLabc", checkedAt = null)
        insertPost("https://example.com/youtube", checkedAt = null)
        val older = insertPost("https://m.YouTube.com/shorts/bbbbbbbbbbb", checkedAt = "2026-12-10")

        // 다른 통합 테스트가 커밋한 글이 남아 있어도 이 테스트의 글만 본다
        val mine = service.findVideos().filter { it.postId in setOf(postId, checked, older) }

        assertEquals(listOf(video, PostVideo(older, "https://m.YouTube.com/shorts/bbbbbbbbbbb", "bbbbbbbbbbb"), PostVideo(checked, "https://youtu.be/aaaaaaaaaaa", "aaaaaaaaaaa")), mine)
        assertEquals(emptyList<PostVideo>(), service.findVideos().filter { it.url.contains("playlist") || it.url.contains("example.com") })
    }

    private fun refresh(): PostVideoRefresh = saved { service.refresh(video, snippet, now) }

    private fun clear(): PostVideoRefresh = saved { service.clear(video, now) }

    // 테스트가 연 트랜잭션 하나를 함께 쓰므로 운영의 커밋처럼 저장하고, 다음 호출이 DB에서 다시 읽게 비운다
    private fun saved(action: () -> PostVideoRefresh): PostVideoRefresh {
        entityManager.clear()
        val result = action()
        entityManager.flush()
        entityManager.clear()

        return result
    }

    private fun read(): Map<String, Any?> = jdbc.queryForMap(
        "SELECT url, title, video_title, description, tags::text AS tags, og_image, og_image_thumbnail, ai_summary, ai_status, ai_status_reason, " +
            "embedding::text AS embedding FROM posts WHERE id = ?",
        postId,
    )

    private fun checkedAt(): Instant? = jdbc.queryForObject("SELECT video_checked_at FROM posts WHERE id = ?", java.sql.Timestamp::class.java, postId)?.toInstant()

    private fun insertPost(url: String, checkedAt: String?): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO posts (id, user_id, url, title, video_checked_at) VALUES (?, ?, ?, 't', CAST(? AS timestamptz))", id, owner, url, checkedAt)

        return id
    }
}
