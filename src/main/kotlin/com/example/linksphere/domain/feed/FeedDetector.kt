package com.example.linksphere.domain.feed

import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidFeedException
import com.example.linksphere.global.exception.InvalidUrlException
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import org.jsoup.Connection
import org.jsoup.Jsoup
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/** 관리자가 넣은 주소에서 찾은 출처. [url]은 수집이 읽는 형태(피드 주소나 유튜브의 /channel/<채널 ID>)다. */
data class DetectedFeed(val url: String, val name: String?, val recentTitles: List<String>)

/**
 * 관리자가 넣은 주소를 수집이 읽을 수 있는 출처로 바꾼다. 피드 주소면 그대로, 블로그 주소면 페이지에 적힌 피드를, 유튜브 채널이면 채널 ID
 * 주소를 찾는다. 쓸 수 없으면 이유가 든 예외([InvalidFeedException]·[InvalidUrlException])를 던진다.
 *
 * 사이트는 UrlMetadataExtractor.safeConnect로만 읽는다 - 넣은 주소도 페이지에 적힌 주소도 내부망이면 막힌다.
 */
@Component
class FeedDetector(
    private val urlMetadataExtractor: UrlMetadataExtractor,
    private val feedParser: FeedParser,
    private val youtubeVideoClient: YoutubeVideoClient,
) {

    private val logger = LoggerFactory.getLogger(FeedDetector::class.java)

    fun detect(address: String): DetectedFeed {
        val url = address.trim()

        return if (youtubeVideoClient.isYoutubeUrl(url)) detectChannel(url) else detectFeed(url)
    }

    private fun detectChannel(url: String): DetectedFeed {
        val channel =
            read(url) { youtubeVideoClient.findChannel(url) }
                ?: throw InvalidFeedException(ErrorCode.FEED_NOT_DETECTED, "Not a YouTube channel: $url")
        val channelUrl = "https://www.youtube.com/channel/${channel.id}"

        return toDetectedFeed(channelUrl, channel.title, read(channelUrl) { feedParser.fetch(channelUrl) })
    }

    private fun detectFeed(url: String): DetectedFeed {
        val page = fetch(url)
        feedParser.parseFeed(page.body())?.let { return toDetectedFeed(url, it.title, it.entries) }

        val feedUrl = findFeedLink(page) ?: throw InvalidFeedException(ErrorCode.FEED_NOT_DETECTED, "No feed found: $url")
        val feed =
            feedParser.parseFeed(fetch(feedUrl).body())
                ?: throw InvalidFeedException(ErrorCode.FEED_NOT_DETECTED, "Linked page is not a feed: $feedUrl")

        return toDetectedFeed(feedUrl, feed.title, feed.entries)
    }

    // 블로그는 <link rel="alternate" type="application/rss+xml" href="/feed">로 피드를 알린다. 댓글 피드도 함께 적는 곳은 글 피드를 먼저
    // 적는다. 상대 주소는 리다이렉트를 다 따라간 주소를 기준으로 푼다
    private fun findFeedLink(page: Connection.Response): String? = Jsoup.parse(page.body(), page.url().toString())
        .select("link[href]")
        .firstOrNull { link ->
            link.attr("rel").lowercase().split(" ").contains("alternate") &&
                link.attr("type").substringBefore(";").trim().lowercase() in FEED_TYPES
        }
        ?.attr("abs:href")
        ?.ifEmpty { null }

    private fun fetch(url: String): Connection.Response = read(url) {
        val response = urlMetadataExtractor.safeConnect(url)
        check(response.statusCode() < 400) { "HTTP ${response.statusCode()}" }
        // 본문은 body()를 부를 때 받는다. 여기서 받아야 받다가 끊긴 것도 접속 실패로 본다
        response.readFully()
    }

    // 주소가 잘못됐거나 내부망이면 InvalidUrlException의 이유를 그대로 알린다
    private fun <T> read(url: String, block: () -> T): T = try {
        block()
    } catch (e: InvalidUrlException) {
        throw e
    } catch (e: Exception) {
        logger.warn("[FeedDetector] 출처를 읽지 못함 - url: $url", e)
        throw InvalidFeedException(ErrorCode.FEED_UNREACHABLE, "Cannot read $url")
    }

    private fun toDetectedFeed(url: String, name: String?, entries: List<FeedEntry>): DetectedFeed {
        if (entries.isEmpty()) {
            throw InvalidFeedException(ErrorCode.FEED_EMPTY, "Feed has no entries: $url")
        }

        return DetectedFeed(url, name, entries.take(MAX_TITLES).map { it.title })
    }

    private companion object {
        val FEED_TYPES = setOf("application/rss+xml", "application/atom+xml")

        const val MAX_TITLES = 5
    }
}
