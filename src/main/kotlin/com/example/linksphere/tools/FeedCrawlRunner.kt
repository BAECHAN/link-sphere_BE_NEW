package com.example.linksphere.tools

import com.example.linksphere.domain.feed.FeedCrawlItem
import com.example.linksphere.domain.feed.FeedItemProcessor
import com.example.linksphere.domain.feed.FeedItemRepository
import com.example.linksphere.domain.feed.FeedParser
import com.example.linksphere.domain.feed.FeedSourceRepository
import com.example.linksphere.domain.feed.FeedUrlNormalizer
import org.springframework.boot.CommandLineRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component

/**
 * 로컬에서 피드 수집 파이프라인을 검증하는 도구. self-invoke는 Lambda 밖에서 쓸 수 없어 Stage A/B를
 * 거치는 실제 Lambda 경로는 로컬에서 재현할 수 없다 — 이 러너가 유일한 로컬 E2E 경로다. OrphanImageCleanupRunner와 동일하게 dry-run이 기본이다.
 * 관리자 화면에는 수집을 바로 돌리는 기능이 없어 로컬 실행 도구로만 노출한다. AI로 고르지 않고(FeedCrawlService) 소스마다 앞의 2건을 본다. 전체 상한이 없어
 * --commit이면 켜진 소스 수의 두 배까지 등록한다.
 *
 * 주의: --commit으로 실제 등록하면 등록된 글의 aiStatus가 PENDING에 영구 고착된다 — 도구 프로필은
 * 뒷일을 넘기지 않는 것이 기본값이다(application.yml의 app.job.publisher=skip). AI 분석까지 돌리려면
 * 실행 인자에 --app.job.publisher=in-process를 더한다. "AI 파이프라인이 도는지" 검증 목적으로는 쓰지 말 것 - 실제로
 * 2026-09-03에 이 방식으로 등록한 10건이 그렇게 남아 프로덕션 봇 글 전수가 요약 없는 상태가 됐었다.
 *
 * 실행: ./gradlew bootRun --args='--spring.profiles.active=secret,feed-crawl'            (dry-run, 후보만 출력)
 *      ./gradlew bootRun --args='--spring.profiles.active=secret,feed-crawl --commit'    (실제 봇 게시글 생성)
 */
@Component
@Profile("feed-crawl")
class FeedCrawlRunner(
    private val feedSourceRepository: FeedSourceRepository,
    private val feedItemRepository: FeedItemRepository,
    private val feedParser: FeedParser,
    private val feedItemProcessor: FeedItemProcessor,
) : CommandLineRunner {

    override fun run(args: Array<String>) {
        val commit = "--commit" in args

        val sources = feedSourceRepository.findAllByEnabledTrue()
        val botIdBySourceId = sources.associate { it.id to it.botId }
        val candidates = mutableListOf<FeedCrawlItem>()
        for (source in sources) {
            runCatching { feedParser.fetch(source.url) }
                .onSuccess { entries ->
                    println("[${source.name}] ${entries.size}건")
                    entries.take(2).forEach { entry ->
                        candidates.add(FeedCrawlItem(source.id, entry.title, entry.link, entry.content))
                    }
                }
                .onFailure { e -> println("[${source.name}] fetch 실패: ${e.message}") }
        }

        val byNormalizedUrl = candidates.associateBy { FeedUrlNormalizer.normalize(it.url) }
        val alreadySeen =
            feedItemRepository.findAllByNormalizedUrlIn(byNormalizedUrl.keys).map { it.normalizedUrl }.toSet()
        val fresh = byNormalizedUrl.filterKeys { it !in alreadySeen }.values.toList()

        println("전체 후보 ${candidates.size}건, 신규(미수집) ${fresh.size}건")
        fresh.forEach { println("  - ${it.title} | ${it.url}") }

        if (!commit) {
            println("dry-run 모드 - 실제로 등록하려면 --commit을 붙이세요.")
            return
        }

        fresh.forEach { item ->
            runCatching {
                val prefetched = feedItemProcessor.prefetch(item)
                feedItemProcessor.processFeedItem(botIdBySourceId.getValue(item.sourceId), item, prefetched)
            }.onFailure { e -> println("등록 실패 - ${item.url}: ${e.message}") }
        }
        println("${fresh.size}건 처리 완료 (일부는 실패했을 수 있음, 로그 확인)")
    }
}
