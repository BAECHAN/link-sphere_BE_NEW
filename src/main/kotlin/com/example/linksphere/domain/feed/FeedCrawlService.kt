package com.example.linksphere.domain.feed

import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.dto.FeedSelectionBot
import com.example.linksphere.infra.ai.dto.FeedSelectionCandidate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * EventBridge cron(4일 1회) → LambdaHandler("feed-crawl")가 호출하는 Stage A + Stage B 진입점.
 *
 * 피드 fetch와 항목별 크롤링(최악 5건 × 수십 초)을 한 Lambda 호출 안에서 다 하면 120초 타임아웃을 넘긴다. 그래서 AI 분석과
 * 같은 shape로 쪼갠다 — Stage A는 후보를 모아 AI로 고른 뒤 봇마다 self-invoke로 넘기고, Stage B가 실제 게시글 생성을 처리한다.
 */
@Service
class FeedCrawlService(
    private val feedBotRepository: FeedBotRepository,
    private val feedSourceRepository: FeedSourceRepository,
    private val feedItemRepository: FeedItemRepository,
    private val feedParser: FeedParser,
    private val geminiClient: GeminiClient,
    private val jobPublisher: JobPublisher,
    private val feedItemProcessor: FeedItemProcessor,
) {

    private val logger = LoggerFactory.getLogger(FeedCrawlService::class.java)

    companion object {
        private const val MAX_CANDIDATES_PER_SOURCE = 5
        private const val MAX_ITEMS_PER_BOT = 2
        private const val MAX_ITEMS_TOTAL = 5

        // 실행 간격이 4일이라 새 글은 세 번쯤 후보가 된다
        private val MAX_ENTRY_AGE = Duration.ofDays(14)

        // 뒤이어 AI로 고르는 시간(모델 둘에 약 50초)을 남긴다. 그래서 다른 배치의 마감(BatchJobLimits, 90초)보다 짧다
        private const val COLLECT_DEADLINE_MILLIS = 50_000L
    }

    private class Candidate(val source: TableFeedSource, val item: FeedCrawlItem)

    // Stage A: 출처에서 후보를 모으고 AI로 골라 봇마다 하나씩 뒷일로 맡긴다. 실제 게시글은 만들지 않는다.
    // DB 쓰기는 feed_sources의 읽은 결과(last_fetched_at·last_error·last_error_at) 갱신뿐이라 항목별 @Transactional이 필요 없다
    // (source 단위 실패 격리는 runCatching으로 충분 - 결과를 적는 UPDATE 자체가 이미 독립 트랜잭션이다).
    fun collectAndDispatch() {
        val bots = feedBotRepository.findAll()

        if (bots.isEmpty()) {
            logger.error("[FeedCrawl] 봇 계정이 없음 - 수집 중단 (feed_bots 확인)")
            return
        }

        val candidatesByBotId = excludeAlreadySeen(collectCandidates()).groupBy { it.source.botId }

        if (candidatesByBotId.isEmpty()) {
            logger.info("[FeedCrawl] 신규 후보 없음")
            return
        }

        val picked = capTotal(selectByTopic(bots, candidatesByBotId))

        if (picked.isEmpty()) {
            logger.info("[FeedCrawl] 관심사에 맞는 글이 없음 - 종료")
            return
        }

        picked.groupBy { it.source.botId }.forEach { (botId, chosen) ->
            jobPublisher.publish(FeedItemJobHandler.JOB_NAME, FeedItemJobEvent(botId, chosen.map { it.item }), "items: ${chosen.size}")
        }
        logger.info("[FeedCrawl] 후보 ${candidatesByBotId.values.sumOf { it.size }}건에서 ${picked.size}건을 골라 dispatch")
    }

    private fun collectCandidates(): List<Candidate> {
        val deadline = System.currentTimeMillis() + COLLECT_DEADLINE_MILLIS
        val candidates = mutableListOf<Candidate>()

        // 소스 순회 순서를 매번 섞는다 - findAllByEnabledTrue()는 정렬이 없어 반환 순서가 사실상 고정되는데, 마감에 걸리면
        // 뒤쪽 소스를 읽지 못하므로 셔플이 없으면 같은 소스가 매번 빠진다.
        for (source in feedSourceRepository.findAllByEnabledTrue().shuffled()) {
            if (System.currentTimeMillis() > deadline) {
                logger.warn("[FeedCrawl] 수집 마감 초과 - 남은 소스는 다음 실행으로 미룸")
                break
            }

            runCatching {
                recentEntries(feedParser.fetch(source.url))
                    .forEach { entry -> candidates.add(Candidate(source, FeedCrawlItem(source.id, entry.title, entry.link, entry.content))) }
            }.onSuccess {
                feedSourceRepository.markFetched(source.id, source.url, Instant.now())
            }.onFailure { e ->
                logger.warn("[FeedCrawl] 피드 fetch 실패 - ${source.name}: ${e.message}")
                feedSourceRepository.markFetchFailed(source.id, source.url, e.message?.take(500) ?: e.javaClass.simpleName, Instant.now())
            }
        }

        return candidates
    }

    // 날짜가 없는 피드는 얼마나 오래된 글인지 알 수 없어, 새 글일 가능성이 가장 큰 맨 앞 글만 본다
    private fun recentEntries(entries: List<FeedEntry>): List<FeedEntry> {
        val oldest = Instant.now().minus(MAX_ENTRY_AGE)

        return entries
            .filterIndexed { index, entry -> entry.publishedAt?.isAfter(oldest) ?: (index == 0) }
            .take(MAX_CANDIDATES_PER_SOURCE)
    }

    // 1차 방어(성능): 이미 원장에 있는 URL은 AI 호출과 self-invoke를 아낀다.
    // 2차 방어(정합성)는 FeedItemProcessor.claim의 ON CONFLICT DO NOTHING이 맡는다.
    private fun excludeAlreadySeen(candidates: List<Candidate>): List<Candidate> {
        if (candidates.isEmpty()) return emptyList()

        val byNormalizedUrl = candidates.associateBy { FeedUrlNormalizer.normalize(it.item.url) }
        val alreadySeen = feedItemRepository.findAllByNormalizedUrlIn(byNormalizedUrl.keys).map { it.normalizedUrl }.toSet()

        return byNormalizedUrl.filterKeys { it !in alreadySeen }.values.toList()
    }

    // 봇마다 관심사에 맞는 글을 출처마다 하나씩, 최대 MAX_ITEMS_PER_BOT건 고른다. AI가 실패하면 예외를 그대로 던진다 - 관심사에 맞는지
    // 모르는 글을 올리지 않고, Lambda가 비동기 호출을 다시 시도하게 한다(JobRunner).
    private fun selectByTopic(bots: List<TableFeedBot>, candidatesByBotId: Map<UUID, List<Candidate>>): List<List<Candidate>> {
        val candidateLists = bots.mapNotNull { bot -> candidatesByBotId[bot.memberId]?.let { bot to it } }
        val selections =
            geminiClient.selectFeedItems(
                candidateLists.map { (bot, candidates) ->
                    FeedSelectionBot(bot.topic, candidates.map { FeedSelectionCandidate(it.source.name, it.item.title) })
                },
            )

        return candidateLists.zip(selections) { (_, candidates), selected ->
            selected.map { candidates[it] }.distinctBy { it.source.id }.take(MAX_ITEMS_PER_BOT)
        }
    }

    // 봇마다 한 건씩 먼저 담고 남은 자리를 둘째 글로 채운다. 늘 같은 봇의 둘째 글이 잘리지 않게 봇 순서를 섞는다
    private fun capTotal(pickedByBot: List<List<Candidate>>): List<Candidate> {
        val shuffled = pickedByBot.shuffled()

        return (0 until MAX_ITEMS_PER_BOT).flatMap { rank -> shuffled.mapNotNull { it.getOrNull(rank) } }.take(MAX_ITEMS_TOTAL)
    }

    // Stage B: 맡긴 뒷일을 FeedItemJobHandler가 받아 호출하는 처리부.
    // 항목마다 별도 빈(FeedItemProcessor)을 통해 호출해야 @Transactional이 실제로 적용된다 —
    // 이 클래스 안에서 직접 호출하면 Spring 프록시를 우회한다(FeedItemProcessor 클래스 주석 참고).
    fun processFeedItemAll(event: FeedItemJobEvent) {
        event.items.forEach { item ->
            runCatching {
                val prefetched = feedItemProcessor.prefetch(item)
                feedItemProcessor.processFeedItem(event.botId, item, prefetched)
            }.onFailure { logger.error("[FeedCrawl] 항목 처리 실패 - url: ${item.url}", it) }
        }
    }
}
