package com.example.linksphere.domain.feed

import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.dto.FeedSelectionBot
import com.example.linksphere.infra.ai.dto.FeedSelectionCandidate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.anyCollection
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Duration
import java.time.Instant
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class FeedCrawlServiceTest {

    @Mock private lateinit var feedBotRepository: FeedBotRepository

    @Mock private lateinit var feedSourceRepository: FeedSourceRepository

    @Mock private lateinit var feedItemRepository: FeedItemRepository

    @Mock private lateinit var feedParser: FeedParser

    @Mock private lateinit var geminiClient: GeminiClient

    @Mock private lateinit var jobPublisher: JobPublisher

    @Mock private lateinit var feedItemProcessor: FeedItemProcessor

    @InjectMocks private lateinit var feedCrawlService: FeedCrawlService

    private val botId = UUID.randomUUID()

    @Test
    fun `봇이 없으면 소스 조회 없이 즉시 중단한다`() {
        `when`(feedBotRepository.findAll()).thenReturn(emptyList())

        feedCrawlService.collectAndDispatch()

        verifyNoInteractions(feedSourceRepository)
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `새 후보가 없으면 AI를 부르지 않고 dispatch하지 않는다`() {
        bots(botId)
        `when`(feedSourceRepository.findAllByEnabledTrue()).thenReturn(emptyList())

        feedCrawlService.collectAndDispatch()

        verifyNoInteractions(geminiClient)
        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `이미 원장에 있는 URL은 dispatch 후보에서 제외한다`() {
        bots(botId)
        val source = source("GeekNews", FeedEntry("이미 처리된 글", "https://example.com/seen"))
        `when`(feedItemRepository.findAllByNormalizedUrlIn(anyCollection()))
            .thenReturn(listOf(TableFeedItem(UUID.randomUUID(), source.id, null, "https://example.com/seen")))

        feedCrawlService.collectAndDispatch()

        verifyNoInteractions(geminiClient)
        verifyNoInteractions(jobPublisher)
    }

    // 맨 앞 글이 이미 올라갔어도 그 뒤의 새 글이 기회를 얻는다
    @Test
    fun `원장에 있는 URL을 뺀 나머지는 후보로 남는다`() {
        bots(botId)
        val source = source("GeekNews", recent("이미 처리된 글", "seen"), recent("새 글", "new"))
        `when`(feedItemRepository.findAllByNormalizedUrlIn(anyCollection()))
            .thenReturn(listOf(TableFeedItem(UUID.randomUUID(), source.id, null, "https://example.com/seen")))
        selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(mapOf(botId to listOf("새 글")), dispatchedTitles())
    }

    @Test
    fun `신규 후보는 소스당 1건만 취해 dispatch한다`() {
        bots(botId)
        // 관심사에 맞는 글이 여섯이어도 소스가 하나면 1건이어야 한다
        val source = source("GeekNews", *(1..6).map { recent("글 $it", "$it") }.toTypedArray())
        selectAll()

        feedCrawlService.collectAndDispatch()

        // publish(jobName, event, logContext)는 Kotlin이 선언한 non-null 파라미터라, ArgumentCaptor나
        // eq()가 내부적으로 돌려주는 합성 null 값을 그대로 넘기면 Kotlin의 호출부 null 체크에 걸려
        // NPE가 난다 - 값을 정확히 알고 있으므로 매처 대신 실제 값으로 직접 비교한다.
        val expectedItems = listOf(FeedCrawlItem(source.id, "글 1", "https://example.com/1"))
        verify(jobPublisher).publish("feed-item", FeedItemJobEvent(botId, expectedItems), "items: 1")
    }

    @Test
    fun `전체 후보가 상한을 넘으면 5건으로 자르고 봇마다 적어도 1건은 올린다`() {
        // 봇 넷이 각각 2건씩 고르면 8건이지만 전체 상한 5건에서 잘려야 한다. 봇 순서대로 2건씩 담으면 넷째 봇은 하나도
        // 못 올린다. 봇 순서는 매번 섞이므로 어느 봇이 2건이 되는지는 검증하지 않는다.
        val botIds = List(4) { UUID.randomUUID() }
        bots(*botIds.toTypedArray())
        botIds.forEachIndexed { bot, id ->
            repeat(2) { source("source$bot-$it", recent("글", "$bot-$it"), botId = id) }
        }
        selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(botIds.toSet(), dispatchedTitles().keys)
        assertEquals(listOf(1, 1, 1, 2), dispatchedTitles().values.map { it.size }.sorted())
    }

    @Test
    fun `봇 하나는 소스가 많아도 2건까지만 올린다`() {
        bots(botId)
        repeat(4) { source("source$it", recent("글 $it", "$it")) }
        selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(2, dispatchedTitles().getValue(botId).size)
    }

    @Test
    fun `소스의 봇 이름으로 봇마다 따로 dispatch한다`() {
        val frontBotId = UUID.randomUUID()
        bots(botId, frontBotId)
        source("GeekNews", recent("서버 글", "server"))
        source("web.dev", recent("화면 글", "web"), botId = frontBotId)
        selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(mapOf(botId to listOf("서버 글"), frontBotId to listOf("화면 글")), dispatchedTitles())
    }

    @Test
    fun `AI에는 봇의 관심사와 그 봇의 후보만 보내고 고른 글만 dispatch한다`() {
        val quietBotId = UUID.randomUUID()
        bots(botId, quietBotId)
        source("GeekNews", recent("맞지 않는 글", "1"), recent("맞는 글", "2"))
        source("web.dev", recent("다른 봇의 글", "3"), botId = quietBotId)
        // 둘째 봇은 맞는 글이 없어 이번에는 쉰다
        val asked = select { index, _ -> if (index == 0) listOf(1) else emptyList() }

        feedCrawlService.collectAndDispatch()

        assertEquals(
            listOf(
                FeedSelectionBot(
                    "관심사 $botId",
                    listOf(FeedSelectionCandidate("GeekNews", "맞지 않는 글"), FeedSelectionCandidate("GeekNews", "맞는 글")),
                ),
                FeedSelectionBot("관심사 $quietBotId", listOf(FeedSelectionCandidate("web.dev", "다른 봇의 글"))),
            ),
            asked.single(),
        )
        assertEquals(mapOf(botId to listOf("맞는 글")), dispatchedTitles())
    }

    @Test
    fun `맞는 글이 하나도 없으면 dispatch하지 않는다`() {
        bots(botId)
        source("GeekNews", recent("맞지 않는 글", "1"))
        select { _, _ -> emptyList() }

        feedCrawlService.collectAndDispatch()

        verifyNoInteractions(jobPublisher)
    }

    // 맞는지 모르는 글을 올리지 않고, 예외를 던져 Lambda가 잡을 다시 돌게 한다
    @Test
    fun `AI로 고르지 못하면 dispatch하지 않고 예외를 던진다`() {
        bots(botId)
        source("GeekNews", recent("글", "1"))
        doThrow(IllegalStateException("AI 실패")).`when`(geminiClient).selectFeedItems(anyValue())

        assertThrows(IllegalStateException::class.java) { feedCrawlService.collectAndDispatch() }

        verifyNoInteractions(jobPublisher)
    }

    @Test
    fun `14일이 지난 글은 후보에서 빼고 소스당 5건까지만 본다`() {
        bots(botId)
        val old = FeedEntry("오래된 글", "https://example.com/old", publishedAt = Instant.now().minus(Duration.ofDays(15)))
        val justInTime = FeedEntry("13일 된 글", "https://example.com/13", publishedAt = Instant.now().minus(Duration.ofDays(13)))
        source("고정 글이 맨 앞인 소스", old, justInTime, *(1..6).map { recent("글 $it", "$it") }.toTypedArray())
        val asked = selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(listOf("13일 된 글", "글 1", "글 2", "글 3", "글 4"), asked.single().single().candidates.map { it.title })
    }

    // 날짜가 없으면 몇 년 전 글인지 알 수 없다
    @Test
    fun `날짜가 없는 피드는 맨 앞 글만 후보로 본다`() {
        bots(botId)
        source("요즘IT", FeedEntry("맨 앞 글", "https://example.com/1"), FeedEntry("둘째 글", "https://example.com/2"))
        val asked = selectAll()

        feedCrawlService.collectAndDispatch()

        assertEquals(listOf("맨 앞 글"), asked.single().single().candidates.map { it.title })
    }

    @Test
    fun `소스 하나를 읽지 못해도 오류를 적고 나머지 소스로 계속한다`() {
        bots(botId)
        val broken = source("막힌 소스", failure = RuntimeException("403"))
        source("GeekNews", recent("글", "1"))
        selectAll()

        feedCrawlService.collectAndDispatch()

        verify(feedSourceRepository).markFetchFailed(eqValue(broken.id), eqValue(broken.url), eqValue("403"), anyValue())
        assertEquals(mapOf(botId to listOf("글")), dispatchedTitles())
    }

    @Test
    fun `피드 본문을 FeedCrawlItem에 그대로 실어 dispatch한다`() {
        bots(botId)
        val source = source("당근 기술블로그", FeedEntry("본문 있는 글", "https://example.com/1", "본문 내용"))
        selectAll()

        feedCrawlService.collectAndDispatch()

        val expectedItems = listOf(FeedCrawlItem(source.id, "본문 있는 글", "https://example.com/1", "본문 내용"))
        verify(jobPublisher).publish("feed-item", FeedItemJobEvent(botId, expectedItems), "items: 1")
    }

    @Test
    fun `Stage B에서 한 항목이 실패해도 나머지 항목은 계속 처리한다`() {
        val ok1 = FeedCrawlItem(UUID.randomUUID(), "성공1", "https://example.com/1")
        val fail = FeedCrawlItem(UUID.randomUUID(), "실패", "https://example.com/2")
        val ok2 = FeedCrawlItem(UUID.randomUUID(), "성공2", "https://example.com/3")
        doThrow(RuntimeException("boom"))
            .`when`(feedItemProcessor).processFeedItem(botId, fail)

        feedCrawlService.processFeedItemAll(FeedItemJobEvent(botId, listOf(ok1, fail, ok2)))

        verify(feedItemProcessor, times(1)).processFeedItem(botId, ok1)
        verify(feedItemProcessor, times(1)).processFeedItem(botId, fail)
        verify(feedItemProcessor, times(1)).processFeedItem(botId, ok2)
    }

    private val sources = mutableListOf<TableFeedSource>()

    private fun bots(vararg ids: UUID) {
        `when`(feedBotRepository.findAll()).thenReturn(ids.map { TableFeedBot(it, "관심사 $it") })
    }

    private fun source(name: String, vararg entries: FeedEntry, botId: UUID = this.botId, failure: Exception? = null): TableFeedSource {
        val source = TableFeedSource(id = UUID.randomUUID(), name = name, url = "https://example.com/feed/${sources.size}", botId = botId)
        sources += source
        `when`(feedSourceRepository.findAllByEnabledTrue()).thenReturn(sources)
        `when`(feedParser.fetch(source.url)).thenAnswer { if (failure != null) throw failure else entries.toList() }
        return source
    }

    private fun recent(title: String, path: String) = FeedEntry(title, "https://example.com/$path", publishedAt = Instant.now().minus(Duration.ofDays(1)))

    private fun selectAll() = select { _, bot -> bot.candidates.indices.toList() }

    // 봇마다 고를 후보의 자리를 정하고, AI에 보낸 것을 담을 목록을 돌려준다
    private fun select(choose: (Int, FeedSelectionBot) -> List<Int>): List<List<FeedSelectionBot>> {
        val asked = mutableListOf<List<FeedSelectionBot>>()
        doAnswer { invocation ->
            val bots = invocation.getArgument<List<FeedSelectionBot>>(0)
            asked += bots
            bots.mapIndexed(choose)
        }.`when`(geminiClient).selectFeedItems(anyValue())
        return asked
    }

    // 소스와 봇의 순서가 섞여 publish()의 인자를 미리 알 수 없다. captor는 위와 같은 이유로 NPE가 나므로 호출 기록을 읽는다
    private fun dispatchedTitles(): Map<UUID, List<String>> {
        val events = mockingDetails(jobPublisher).invocations.map { it.arguments[1] as FeedItemJobEvent }
        assertEquals(events.size, events.map { it.botId }.distinct().size, "봇마다 하나씩만 맡긴다")
        return events.associate { event -> event.botId to event.items.map { it.title } }
    }

    // non-null 파라미터에 매처를 쓰는 방법과 클래스 멤버여야 하는 이유는 PostAIBackfillRunnerTest의 주석 참고
    private fun <T> anyValue(): T {
        ArgumentMatchers.any<T>()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    private fun <T> eqValue(value: T): T = ArgumentMatchers.eq(value) ?: value
}
