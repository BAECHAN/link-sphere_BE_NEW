package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.global.job.JobPublisher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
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
    private val clock = FakeClock()
    private val startedAt = mutableListOf<Long>()

    @Test
    fun `커밋 뒤 맡긴 글들을 잡 하나로 넘긴다`() {
        service.onPostReanalysisRequested(PostReanalysisRequestedEvent(posts))

        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(posts), "postIds: $posts")
    }

    // 글이 둘 이상이면 실제로 4초를 기다린다. 순서는 아래 테스트가 본다
    @Test
    fun `잡이 받은 글을 다시 읽어 분석한다`() {
        val mapper = jacksonObjectMapper()
        givenPending(posts[0], content = "본문")

        PostReanalysisJobHandler(mapper, service)
            .handle(mapper.readTree(mapper.writeValueAsString(mapOf("linksphereJob" to "post-reanalysis", "event" to PostReanalysisRequestedEvent(posts.take(1))))))

        verify(postAIService).analyzePost(PostContentCrawledEvent(posts[0], userId, "제목", "설명", "본문", listOf("태그"), urlOf(posts[0])))
    }

    @Test
    fun `받은 글들을 순서대로 다시 읽어 분석한다`() {
        posts.forEach { givenPending(it, content = "본문 $it") }

        service.reanalyze(posts, clock::now, clock::sleep)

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
        givenPending(posts[0], content = "본문", tookMillis = PostReanalysisService.START_LIMIT_MILLIS)
        givenPending(posts[1], content = "본문", tookMillis = 1)
        givenPending(posts[2], content = "본문")

        service.reanalyze(posts, clock::now, clock::sleep)

        verify(postAIResultProcessor).findReanalysisTarget(posts[0])
        verify(postAIResultProcessor).findReanalysisTarget(posts[1])
        verifyNoMoreInteractions(postAIResultProcessor)
        val remaining = listOf(posts[2])
        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(remaining), "postIds: $remaining")
    }

    // 한 건도 처리하지 않고 넘기면 잡이 끝없이 이어진다
    @Test
    fun `시작하자마자 시간이 지났어도 한 건은 처리한다`() {
        posts.forEach { givenPending(it, content = "본문", tookMillis = PostReanalysisService.START_LIMIT_MILLIS * 2) }

        service.reanalyze(posts, clock::now, clock::sleep)

        verify(postAIResultProcessor).findReanalysisTarget(posts[0])
        val remaining = posts.drop(1)
        verify(jobPublisher).publish("post-reanalysis", PostReanalysisRequestedEvent(remaining), "postIds: $remaining")
    }

    @Test
    fun `분석한 글 다음에는 시작한 때부터 4초가 되게 기다린다`() {
        givenPending(posts[0], content = "본문", tookMillis = 2_500)
        givenPending(posts[1], content = "본문", tookMillis = 5_000)
        givenPending(posts[2], content = "본문", tookMillis = 2_500)

        service.reanalyze(posts, clock::now, clock::sleep)

        // 두 번째 글은 4초보다 오래 걸려 더 기다리지 않는다
        assertEquals(listOf(0L, 4_000L, 9_000L), startedAt)
    }

    @Test
    fun `본문을 읽지 못했거나 이미 끝난 글 다음에는 기다리지 않는다`() {
        givenPending(posts[0], content = null, tookMillis = 300)
        `when`(postAIResultProcessor.findReanalysisTarget(posts[1])).thenReturn(null)
        givenPending(posts[2], content = "본문")

        service.reanalyze(posts, clock::now, clock::sleep)

        assertEquals(listOf(0L, 300L), startedAt)
    }

    // 약 16번 이어지면 Lambda가 재귀 호출로 보고 멈춘다. 2.5초는 2026-12-24 운영 로그의 값이고, 8초는 그보다 세 배쯤 느릴 때다
    @ParameterizedTest
    @ValueSource(longs = [2_500, 8_000])
    fun `한 번에 맡길 수 있는 만큼 맡겨도 잡이 16번 이어지지 않고 잡이 바뀔 때도 간격을 지킨다`(tookMillis: Long) {
        val many = List(PostAIAdminService.MAX_RETRY) { UUID.randomUUID() }.onEach { givenPending(it, content = "본문", tookMillis = tookMillis) }
        val jobs = ArrayDeque(listOf(many))
        var jobCount = 0
        val service =
            PostReanalysisService(
                urlMetadataExtractor,
                postAIResultProcessor,
                postAIService,
                object : JobPublisher {
                    override fun publish(jobName: String, event: Any, logContext: String) {
                        jobs.addLast((event as PostReanalysisRequestedEvent).postIds)
                    }
                },
            )

        while (jobs.isNotEmpty()) {
            service.reanalyze(jobs.removeFirst(), clock::now, clock::sleep)
            jobCount++
        }

        assertEquals(PostAIAdminService.MAX_RETRY, startedAt.size)
        assertTrue(jobCount < 16, "잡이 ${jobCount}번 이어짐")
        assertTrue(startedAt.zipWithNext().all { (previous, next) -> next - previous >= 4_000 }, "시작한 때: $startedAt")
    }

    /** [tookMillis]는 이 글을 처리하는 데 걸리는 시간이다. */
    private fun givenPending(id: UUID, content: String?, tookMillis: Long = 0) {
        `when`(postAIResultProcessor.findReanalysisTarget(id)).thenAnswer {
            startedAt += clock.now()
            clock.advance(tookMillis)
            PostReanalysisTarget(userId, urlOf(id), "제목", "설명", listOf("태그"))
        }
        `when`(urlMetadataExtractor.extract(urlOf(id))).thenReturn(UrlMetadata("새 제목", "새 설명", null, emptyList(), content))
    }

    private fun urlOf(id: UUID) = "https://example.com/$id"

    /** 실제로 기다리지 않고 시각만 앞으로 옮긴다. */
    private class FakeClock {
        private var time = 0L

        fun now() = time

        fun advance(millis: Long) {
            time += millis
        }

        fun sleep(millis: Long) {
            require(millis > 0) { "기다릴 시간이 0보다 커야 한다: $millis" }
            advance(millis)
        }
    }
}
