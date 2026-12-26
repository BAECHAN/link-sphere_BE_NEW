package com.example.linksphere.domain.linkrefresh

import com.example.linksphere.domain.comment.CommentVideo
import com.example.linksphere.domain.comment.CommentVideoRefreshService
import com.example.linksphere.domain.post.PostVideo
import com.example.linksphere.domain.post.PostVideoRefresh
import com.example.linksphere.domain.post.PostVideoRefreshService
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import java.util.UUID

@ExtendWith(OutputCaptureExtension::class)
class YoutubeRefreshServiceTest {

    private lateinit var client: YoutubeVideoClient
    private lateinit var postService: PostVideoRefreshService
    private lateinit var commentService: CommentVideoRefreshService
    private lateinit var service: YoutubeRefreshService

    @BeforeEach
    fun setUp() {
        client = mock(YoutubeVideoClient::class.java)
        // 부른 함수 이름과 대상만 본다. 시각은 실행한 순간이라 값으로 맞추지 못한다
        postService = mock(PostVideoRefreshService::class.java) { if (it.method.returnType == PostVideoRefresh::class.java) PostVideoRefresh.SYNCED else emptyList<PostVideo>() }
        commentService = mock(CommentVideoRefreshService::class.java)
        service = YoutubeRefreshService(client, postService, commentService)
    }

    @Test
    fun `있는 영상은 맞추고 없는 영상은 비우며 글과 댓글이 같은 영상이면 한 번만 묻는다`() {
        val posts = posts("alive", "gone")
        val comments = comments("alive", "gone")
        answer(setOf("alive", "gone"), found = listOf("alive"))

        service.refreshVideos()

        assertEquals(listOf("refresh" to posts[0], "clear" to posts[1]), callsOf(postService))
        assertEquals(listOf("refresh" to comments[0], "clear" to comments[1]), callsOf(commentService))
    }

    // 요약은 지우면 되돌릴 수 없다. 유튜브에 묻지 못한 것을 "모두 사라짐"으로 읽으면 안 된다
    @Test
    fun `유튜브에 묻지 못하면 아무것도 바꾸지 않고 예외를 던진다`() {
        posts("a")
        comments("b")
        `when`(client.findSnippets(setOf("a", "b"))).thenThrow(IllegalStateException("quotaExceeded"))

        assertThrows(IllegalStateException::class.java) { service.refreshVideos() }

        assertNothingChanged()
    }

    @Test
    fun `10개 이상에서 절반이 넘게 없다고 하면 아무것도 바꾸지 않고 예외를 던진다`() {
        val ids = (1..10).map { "v$it" }
        posts(*ids.toTypedArray())
        answer(ids.toSet(), found = ids.take(4))

        assertThrows(IllegalStateException::class.java) { service.refreshVideos() }

        assertNothingChanged()
    }

    @Test
    fun `딱 절반이거나 10개보다 적으면 그대로 진행한다`() {
        val ten = (1..10).map { "v$it" }
        posts(*ten.toTypedArray())
        answer(ten.toSet(), found = ten.take(5))
        service.refreshVideos()
        assertEquals(5, callsOf(postService).count { it.first == "clear" })

        val nine = (1..9).map { "w$it" }
        posts(*nine.toTypedArray())
        answer(nine.toSet(), found = emptyList())
        service.refreshVideos()
        assertEquals(5 + 9, callsOf(postService).count { it.first == "clear" })
    }

    @Test
    fun `글 하나가 실패해도 나머지를 계속하고 실패한 대상과 건수를 로그에 남긴다`(output: CapturedOutput) {
        val posts = posts("a", "b")
        val failing =
            mock(PostVideoRefreshService::class.java) {
                when {
                    it.method.name == "findVideos" -> posts
                    it.arguments.first() == posts[0] -> throw IllegalStateException("저장 실패")
                    else -> PostVideoRefresh.KEPT_TITLE
                }
            }
        answer(setOf("a", "b"), found = listOf("a", "b"))

        YoutubeRefreshService(client, failing, commentService).refreshVideos()

        assertEquals(listOf(posts[0], posts[1]), callsOf(failing).map { it.second })
        assertTrue(output.all.contains("저장 실패 - postId: ${posts[0].postId}"), output.all)
        assertTrue(output.all.contains("실패=1"), output.all)
        assertTrue(output.all.contains("직접 쓴 제목이라 둔 글=[${posts[1].postId}]"), output.all)
    }

    @Test
    fun `유튜브 영상이 없으면 묻지 않는다`() {
        service.refreshVideos()

        assertTrue(mockingDetails(client).invocations.isEmpty())
    }

    private fun posts(vararg videoIds: String): List<PostVideo> {
        val videos = videoIds.map { PostVideo(UUID.randomUUID(), "https://youtu.be/$it", it) }
        `when`(postService.findVideos()).thenReturn(videos)

        return videos
    }

    private fun comments(vararg videoIds: String): List<CommentVideo> {
        val videos = videoIds.map { CommentVideo(UUID.randomUUID(), "https://youtu.be/$it", it, null, null) }
        `when`(commentService.findVideos()).thenReturn(videos)

        return videos
    }

    private fun answer(asked: Set<String>, found: List<String>) {
        `when`(client.findSnippets(asked)).thenReturn(found.associateWith { YoutubeSnippet("제목 $it", null, null) })
    }

    private fun callsOf(target: Any): List<Pair<String, Any?>> = mockingDetails(target).invocations.filter { it.method.name != "findVideos" }.map { it.method.name to it.arguments.first() }

    private fun assertNothingChanged() {
        assertEquals(emptyList<Any>(), callsOf(postService) + callsOf(commentService))
    }
}
