package com.example.linksphere.domain.feed

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.BatchJobLimits
import com.example.linksphere.global.job.JobPublisher
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant

/**
 * EventBridge cron(4일 1회) → LambdaHandler("feed-crawl")가 호출하는 Stage A + Stage B 진입점.
 *
 * 피드 fetch(최악 8건 × 10s)와 항목별 크롤링(최악 5건 × 수십 초)을 한 Lambda 호출 안에서 다 하면
 * 120초 타임아웃을 넘긴다. 그래서 AI 분석과 같은 shape로 쪼갠다 — Stage A는 후보 URL만 모아
 * 5건씩 self-invoke로 넘기고, Stage B가 실제 게시글 생성을 처리한다.
 */
@Service
class FeedCrawlService(
    private val feedSourceRepository: FeedSourceRepository,
    private val feedItemRepository: FeedItemRepository,
    private val feedParser: FeedParser,
    private val memberService: MemberService,
    private val jobPublisher: JobPublisher,
    private val feedItemProcessor: FeedItemProcessor,
) {

    private val logger = LoggerFactory.getLogger(FeedCrawlService::class.java)

    companion object {
        private const val MAX_ITEMS_PER_SOURCE = 1
        private const val MAX_ITEMS_TOTAL = 5
        private const val CHUNK_SIZE = 5
    }

    // Stage A: 피드 소스를 순회하며 후보 URL만 모으고 실제 게시글은 만들지 않는다.
    // DB 쓰기는 feed_sources.last_fetched_at/last_error 갱신뿐이라 항목별 @Transactional이 필요 없다
    // (source 단위 실패 격리는 runCatching으로 충분 - 각 save() 호출 자체가 이미 독립 트랜잭션이다).
    fun collectAndDispatch() {
        val botId = memberService.findFirstBotId()
        if (botId == null) {
            logger.error("[FeedCrawl] 봇 계정이 없음 - 수집 중단 (sql/create_feed_sources.sql 실행 여부 확인)")
            return
        }

        val deadline = System.currentTimeMillis() + BatchJobLimits.DEADLINE_MILLIS
        val candidates = mutableListOf<FeedCrawlItem>()

        // 소스 순회 순서를 매번 섞는다 - findAllByEnabledTrue()는 정렬이 없어 반환 순서가 사실상
        // 고정되는데, 아래 fresh 계산의 take(MAX_ITEMS_TOTAL)이 이 순서대로 자르기 때문에 셔플이
        // 없으면 뒤쪽 소스가 매번 잘려나간다.
        for (source in feedSourceRepository.findAllByEnabledTrue().shuffled()) {
            if (System.currentTimeMillis() > deadline) {
                logger.warn("[FeedCrawl] 90초 마감 초과 - 남은 소스는 다음 실행으로 미룸")
                break
            }

            runCatching {
                feedParser.fetch(source.url)
                    .take(MAX_ITEMS_PER_SOURCE)
                    .forEach { entry -> candidates.add(FeedCrawlItem(source.id, entry.title, entry.link, entry.content)) }
                source.lastFetchedAt = Instant.now()
                source.lastError = null
            }.onFailure { e ->
                logger.warn("[FeedCrawl] 피드 fetch 실패 - ${source.name}: ${e.message}")
                source.lastError = e.message?.take(500)
            }
            feedSourceRepository.save(source)
        }

        if (candidates.isEmpty()) {
            logger.info("[FeedCrawl] 신규 후보 없음")
            return
        }

        // 1차 방어(성능): 이미 원장에 있는 URL은 self-invoke 자체를 아낀다.
        // 2차 방어(정합성)는 FeedItemProcessor.claim의 ON CONFLICT DO NOTHING이 맡는다.
        val byNormalizedUrl = candidates.associateBy { FeedUrlNormalizer.normalize(it.url) }
        val alreadySeen =
            feedItemRepository.findAllByNormalizedUrlIn(byNormalizedUrl.keys)
                .map { it.normalizedUrl }
                .toSet()
        val fresh = byNormalizedUrl.filterKeys { it !in alreadySeen }.values.toList().take(MAX_ITEMS_TOTAL)

        if (fresh.isEmpty()) {
            logger.info("[FeedCrawl] 후보가 모두 이미 수집된 URL - 종료")
            return
        }

        val chunks = fresh.chunked(CHUNK_SIZE)
        chunks.forEach { chunk ->
            jobPublisher.publish(FeedItemJobHandler.JOB_NAME, FeedItemJobEvent(botId = botId, items = chunk), "items: ${chunk.size}")
        }
        logger.info("[FeedCrawl] 후보 ${fresh.size}건, ${chunks.size}개 chunk로 dispatch")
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
