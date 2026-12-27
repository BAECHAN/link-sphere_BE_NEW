package com.example.linksphere.domain.feed

import com.example.linksphere.domain.linkpreview.LinkPreviewLimits
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** RSS 2.0 / Atom 피드 항목이나 유튜브 영상 하나 - 게시글로 등록하기 전의 원시 (제목, 링크, 본문, 올라온 시각). */
data class FeedEntry(
    val title: String,
    val link: String,
    val content: String? = null,
    // 피드에 날짜가 없거나 읽지 못하면 null
    val publishedAt: Instant? = null,
)

/** 피드 문서 하나. [title]은 피드에 적힌 이름이고 없으면 null이다. */
data class Feed(val title: String?, val entries: List<FeedEntry>)

@Component
class FeedParser(
    private val urlMetadataExtractor: UrlMetadataExtractor,
    private val youtubeVideoClient: YoutubeVideoClient,
) {

    companion object {
        // UrlMetadataExtractor.MAX_CONTENT_LENGTH가 크롤링 본문(pageContent)에 적용하는 상한과
        // 동일하게 맞춘다 - 이 값이 그 pageContent 대신 쓰이는 폴백이라 성격을 같게 둔다. self-invoke
        // JSON payload에 그대로 실리므로(Lambda 비동기 호출 상한 256KB) 큰 값으로 올릴 때는
        // 봇 하나가 한 번에 맡기는 글 수(FeedCrawlService.MAX_ITEMS_PER_BOT)와 함께 검토할 것.
        private const val MAX_CONTENT_LENGTH = 5000

        // RSS는 RFC 1123("Wed, 23 Dec 2026 05:10:10 +0000"), Atom은 ISO 8601("2026-12-23T05:10:10Z")로 적는다
        private val DATE_FORMATS = listOf(DateTimeFormatter.ISO_OFFSET_DATE_TIME, DateTimeFormatter.RFC_1123_DATE_TIME)

        // 차례로 RSS 2.0, Atom, RSS 1.0
        private val FEED_ROOTS = setOf("rss", "feed", "rdf:rdf")
    }

    /**
     * [feedUrl]을 가져와 파싱한다. fetch는 UrlMetadataExtractor.safeConnect를 재사용해
     * 리다이렉트 홉마다 SSRF 재검증이 피드 URL에도 예외 없이 적용되게 한다.
     *
     * 유튜브 채널 주소는 공식 API로 읽는다. 채널 피드(feeds/videos.xml)는 2026-12-23에 확인한 채널에서 모두 503이었다.
     */
    fun fetch(feedUrl: String): List<FeedEntry> {
        val channelId = youtubeVideoClient.extractChannelId(feedUrl)

        if (channelId != null) {
            return youtubeVideoClient
                .findRecentVideos(channelId)
                .map { FeedEntry(it.title, "https://www.youtube.com/watch?v=${it.id}", publishedAt = it.publishedAt) }
        }

        // safeConnect는 오류 상태에도 예외를 던지지 않는다. 여기서 던져야 막힌 피드가 feed_sources.last_error에 남는다
        val response = urlMetadataExtractor.safeConnect(feedUrl)
        check(response.statusCode() < 400) { "피드가 HTTP ${response.statusCode()}로 답함" }

        return parse(response.body())
    }

    /** 네트워크 없이 파싱만 검증할 수 있도록 분리한 순수 함수. */
    fun parse(xml: String): List<FeedEntry> = readEntries(Jsoup.parse(xml, "", Parser.xmlParser()))

    /** 피드 문서가 아니면(HTML 페이지 등) null이다. 글이 없는 피드와 피드가 아닌 문서를 가려야 할 때 쓴다(FeedDetector). */
    fun parseFeed(text: String): Feed? {
        val doc = Jsoup.parse(text, "", Parser.xmlParser())

        if (doc.children().firstOrNull()?.normalName() !in FEED_ROOTS) {
            return null
        }

        val title = doc.selectFirst("channel > title, feed > title")?.text()?.trim()?.ifEmpty { null }

        return Feed(title, readEntries(doc))
    }

    private fun readEntries(doc: Document): List<FeedEntry> {
        val rssItems = doc.select("item")
        if (rssItems.isNotEmpty()) {
            return rssItems.mapNotNull(::toRssEntry)
        }

        return doc.select("entry").mapNotNull(::toAtomEntry)
    }

    private fun toRssEntry(item: Element): FeedEntry? {
        val title = titleOf(item)
        val link = item.selectFirst("link")?.text()?.trim().orEmpty()
        // Jsoup 셀렉터는 네임스페이스 구분자로 ':' 대신 '|'를 쓴다 - <content:encoded>를 고르려면
        // "content|encoded". 태그명 자체가 "content:encoded"라 아래 Atom의 select("content")와는
        // 겹치지 않는다.
        val content = item.selectFirst("content|encoded")?.text()?.let(::toPlainText)
        val publishedAt = item.selectFirst("pubDate")?.text()?.let(::parseDate)
        return if (title.isNotEmpty() && link.isNotEmpty()) FeedEntry(title, link, content, publishedAt) else null
    }

    // Atom은 링크가 텍스트가 아니라 <link href="..."> 속성에 있고, rel별로 여러 개(alternate/self 등)일
    // 수 있다. rel이 없거나 "alternate"인 것을 원문 링크로 취급한다.
    private fun toAtomEntry(entry: Element): FeedEntry? {
        val title = titleOf(entry)
        val link =
            entry.select("link")
                .firstOrNull { it.attr("rel").let { rel -> rel.isEmpty() || rel == "alternate" } }
                ?.attr("href")
                ?.trim()
                .orEmpty()
        val content = entry.selectFirst("content")?.text()?.let(::toPlainText)
        // updated는 글을 고칠 때마다 바뀌므로 published가 있으면 그것을 쓴다
        val publishedAt = (entry.selectFirst("published") ?: entry.selectFirst("updated"))?.text()?.let(::parseDate)
        return if (title.isNotEmpty() && link.isNotEmpty()) FeedEntry(title, link, content, publishedAt) else null
    }

    // 봇은 이 제목을 그대로 글 제목으로 쓴다(FeedItemProcessor)
    private fun titleOf(element: Element): String {
        val title = element.selectFirst("title")?.text()?.trim().orEmpty()

        return LinkPreviewLimits.truncate(title, LinkPreviewLimits.MAX_TITLE_LENGTH)
    }

    private fun parseDate(text: String): Instant? = DATE_FORMATS.firstNotNullOfOrNull { format ->
        runCatching { OffsetDateTime.parse(text.trim(), format).toInstant() }.getOrNull()
    }

    // content:encoded / Atom <content>는 CDATA 또는 이스케이프된 HTML 문자열이다. xmlParser는 이를
    // 텍스트로만 보므로, HTML 파서로 한 번 더 파싱해야 태그가 벗겨진 평문이 나온다. 정규화 방식은
    // UrlMetadataExtractor.normalizeContent(크롤링 본문에 적용)와 동일하게 맞춘다.
    private fun toPlainText(rawHtml: String): String? = Jsoup.parse(rawHtml).body().text()
        .replace("\\s+".toRegex(), " ")
        .trim()
        .take(MAX_CONTENT_LENGTH)
        .ifEmpty { null }
}
