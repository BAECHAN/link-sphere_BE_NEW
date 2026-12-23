package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.global.job.JobPublisher
import org.junit.jupiter.api.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.util.UUID

// 관리자가 다시 맡긴 글을 차례로 읽어 분석하고, 시간이 지나면 남은 글을 새 잡으로 넘기는지 본다
class PostReanalysisServiceTest {

    private val urlMetadataExtractor = mock(UrlMetadataExtractor::class.java)
    private val postAIResultProcessor = mock(PostAIResultProcessor::class.java)
    private val postAIService = mock(PostAIService::class.java)
    private val jobPublisher = mock(JobPublisher::class.java)
    private val service = PostReanalysisService(urlMetadataExtractor, postAIResultProcessor, postAIService, jobPublisher)

    private val userId = UUID.randomUUID()
    private val posts = List(3) { UUID.randomUUID() }

    @Test
    fun `커밋 뒤 맡긴 글들을 잡 하나로 넘긴다`() {
        service.onPostReanalysisRequested(PostReanalysisRequestedEvent(posts))

        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(posts), "postIds: $posts")
    }

    @Test
    fun `잡은 받은 글들을 순서대로 다시 읽어 분석한다`() {
        val mapper = jacksonObjectMapper()
        posts.forEach { givenPending(it, content = "본문 $it") }

        PostReanalysisJobHandler(mapper, service)
            .handle(mapper.readTree(mapper.writeValueAsString(mapOf("linksphereJob" to "post-reanalysis", "event" to PostReanalysisRequestedEvent(posts)))))

        val order = inOrder(postAIService)
        posts.forEach {
            order.verify(postAIService).analyzePost(PostContentCrawledEvent(it, userId, "제목", "설명", "본문 $it", listOf("태그"), urlOf(it)))
        }
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `본문을 읽지 못하면 분석하지 않고 본문 없음으로 남긴다`() {
        givenPending(posts[0], content = null)
        val metadata = UrlMetadata("제목", null, null, emptyList(), null, contentFailure = PageContentFailure.SITE_BLOCKED)
        `when`(urlMetadataExtractor.extract(urlOf(posts[0]))).thenReturn(metadata)

        service.reanalyze(listOf(posts[0]))

        verify(postAIResultProcessor).markWithoutContent(posts[0], urlOf(posts[0]), metadata)
        verifyNoInteractions(postAIService)
    }

    // 잡이 다시 실행되면 앞에서 끝낸 글이 섞여 온다
    @Test
    fun `이미 끝났거나 지워진 글은 읽지 않는다`() {
        service.reanalyze(listOf(posts[0]))

        verifyNoInteractions(urlMetadataExtractor, postAIService)
    }

    @Test
    fun `한 글이 예외로 실패해도 나머지를 계속한다`() {
        givenPending(posts[0], content = "본문")
        `when`(urlMetadataExtractor.extract(urlOf(posts[0]))).thenThrow(IllegalStateException("boom"))
        givenPending(posts[1], content = "본문")

        service.reanalyze(posts.take(2))

        verify(postAIService).analyzePost(PostContentCrawledEvent(posts[1], userId, "제목", "설명", "본문", listOf("태그"), urlOf(posts[1])))
        verifyNoMoreInteractions(postAIService)
    }

    @Test
    fun `시간이 지나면 남은 글을 새 잡으로 넘긴다`() {
        posts.forEach { givenPending(it, content = "본문") }
        val clock = ArrayDeque(listOf(0L, PostReanalysisService.START_LIMIT_MILLIS, PostReanalysisService.START_LIMIT_MILLIS + 1))

        service.reanalyze(posts) { clock.removeFirst() }

        verify(postAIResultProcessor).findReanalysisTarget(posts[0])
        verify(postAIResultProcessor).findReanalysisTarget(posts[1])
        verifyNoMoreInteractions(postAIResultProcessor)
        val remaining = listOf(posts[2])
        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(remaining), "postIds: $remaining")
    }

    // 한 건도 처리하지 않고 넘기면 잡이 끝없이 이어진다
    @Test
    fun `시작하자마자 시간이 지났어도 한 건은 처리한다`() {
        posts.forEach { givenPending(it, content = "본문") }
        var time = 0L

        service.reanalyze(posts) { time.also { time += PostReanalysisService.START_LIMIT_MILLIS * 2 } }

        verify(postAIResultProcessor).findReanalysisTarget(posts[0])
        val remaining = posts.drop(1)
        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(remaining), "postIds: $remaining")
    }

    private fun givenPending(id: UUID, content: String?) {
        `when`(postAIResultProcessor.findReanalysisTarget(id)).thenReturn(PostReanalysisTarget(userId, urlOf(id), "제목", "설명", listOf("태그")))
        `when`(urlMetadataExtractor.extract(urlOf(id))).thenReturn(UrlMetadata("새 제목", "새 설명", null, emptyList(), content))
    }

    private fun urlOf(id: UUID) = "https://example.com/$id"
}
