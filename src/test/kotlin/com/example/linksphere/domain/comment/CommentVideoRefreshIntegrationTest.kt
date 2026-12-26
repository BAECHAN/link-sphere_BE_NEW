package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.UNAVAILABLE_VIDEO_TITLE
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

// 댓글의 유튜브 링크 카드를 새로 맞추거나 비우는 것을 실제 Postgres로 본다(docs/YOUTUBE-DATA.md)
@PostgresIntegrationTest
@Import(CommentVideoRefreshService::class)
class CommentVideoRefreshIntegrationTest {

    @Autowired private lateinit var service: CommentVideoRefreshService

    @Autowired private lateinit var jdbc: JdbcTemplate

    private val owner = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val url = "https://youtu.be/dQw4w9WgXcQ"
    private val snippet = YoutubeSnippet("새 제목", null, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id) VALUES (?)", owner)
        jdbc.update("INSERT INTO posts (id, user_id, url, title) VALUES (?, ?, 'https://example.com', 't')", postId, owner)
    }

    @Test
    fun `크롤링이 끝난 유튜브 영상 카드만 찾는다`() {
        val card = insertCard(url, "옛 제목", "설명", "그림")
        insertCard(url, null, null, null)
        insertCard("https://www.youtube.com/@handle", "채널", null, null)
        insertCard("https://example.com", "다른 사이트", null, null)

        assertEquals(listOf(CommentVideo(card, url, "dQw4w9WgXcQ", "설명", "그림")), videos())
    }

    @Test
    fun `있는 영상이면 제목만 맞추고 그림은 비어 있을 때만 채운다`() {
        val withImage = insertCard(url, "옛 제목", "설명", "그림")
        val withoutImage = insertCard(url, "옛 제목", null, null)

        videos().forEach { service.refresh(it, snippet) }

        assertEquals("새 제목|설명|그림", cardOf(withImage))
        assertEquals("새 제목|-|${snippet.thumbnailUrl}", cardOf(withoutImage))
    }

    @Test
    fun `사라진 영상이면 제목을 안내 문구로 바꾸고 설명과 그림을 비우며 댓글 글은 남긴다`() {
        val card = insertCard(url, "옛 제목", "설명", "그림")

        videos().forEach(service::clear)

        assertEquals("$UNAVAILABLE_VIDEO_TITLE|-|-", cardOf(card))
        assertEquals("댓글", jdbc.queryForObject("SELECT content FROM comments WHERE id = ?", String::class.java, card))
    }

    @Test
    fun `묻는 사이 링크가 바뀐 댓글은 건드리지 않는다`() {
        val card = insertCard(url, "옛 제목", "설명", "그림")
        val video = videos().single()
        jdbc.update("UPDATE comments SET link_url = 'https://example.com', link_title = '새 링크' WHERE id = ?", card)

        service.refresh(video, snippet)
        service.clear(video)

        assertEquals("새 링크|설명|그림", cardOf(card))
    }

    // 다른 통합 테스트가 커밋한 댓글이 남아 있어도 이 글의 댓글만 본다
    private fun videos(): List<CommentVideo> {
        val mine = jdbc.queryForList("SELECT id FROM comments WHERE post_id = ?", UUID::class.java, postId).toSet()

        return service.findVideos().filter { it.commentId in mine }
    }

    private fun insertCard(linkUrl: String, title: String?, description: String?, ogImage: String?): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO comments (id, post_id, user_id, content, link_url, link_title, link_description, link_og_image) VALUES (?, ?, ?, '댓글', ?, ?, ?, ?)",
            id,
            postId,
            owner,
            linkUrl,
            title,
            description,
            ogImage,
        )

        return id
    }

    private fun cardOf(id: UUID): String? = jdbc.queryForObject(
        "SELECT concat_ws('|', link_title, COALESCE(link_description, '-'), COALESCE(link_og_image, '-')) FROM comments WHERE id = ?",
        String::class.java,
        id,
    )
}
