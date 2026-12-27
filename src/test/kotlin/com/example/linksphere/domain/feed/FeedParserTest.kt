package com.example.linksphere.domain.feed

import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import com.example.linksphere.infra.youtube.dto.YoutubeVideo
import org.jsoup.Connection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.Instant

class FeedParserTest {

    // parse()는 네트워크를 타지 않는 순수 함수라 두 협력 객체는 목으로만 채워둔다.
    private val urlMetadataExtractor = mock(UrlMetadataExtractor::class.java)
    private val youtubeVideoClient = mock(YoutubeVideoClient::class.java)
    private val parser = FeedParser(urlMetadataExtractor, youtubeVideoClient)

    @Test
    fun `parses RSS 2_0 items`() {
        val rss =
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>Example Feed</title>
                <item>
                  <title>첫 번째 글</title>
                  <link>https://example.com/posts/1</link>
                  <pubDate>Thu, 03 Sep 2026 00:00:00 GMT</pubDate>
                </item>
                <item>
                  <title>두 번째 글</title>
                  <link>https://example.com/posts/2</link>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(2, entries.size)
        assertEquals(FeedEntry("첫 번째 글", "https://example.com/posts/1", publishedAt = Instant.parse("2026-09-03T00:00:00Z")), entries[0])
        assertEquals(FeedEntry("두 번째 글", "https://example.com/posts/2"), entries[1])
    }

    @Test
    fun `parses Atom entries and picks the alternate link over other rels`() {
        val atom =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Example Atom Feed</title>
              <entry>
                <title>Atom 글 제목</title>
                <link rel="self" href="https://example.com/feed.atom"/>
                <link rel="alternate" href="https://example.com/atom/1"/>
                <id>urn:uuid:1</id>
              </entry>
            </feed>
            """.trimIndent()

        val entries = parser.parse(atom)

        assertEquals(1, entries.size)
        assertEquals(FeedEntry("Atom 글 제목", "https://example.com/atom/1"), entries[0])
    }

    @Test
    fun `skips items missing a title or link`() {
        val rss =
            """
            <rss version="2.0">
              <channel>
                <item>
                  <title>제목만 있음</title>
                </item>
                <item>
                  <link>https://example.com/no-title</link>
                </item>
                <item>
                  <title>정상 항목</title>
                  <link>https://example.com/ok</link>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(1, entries.size)
        assertEquals(FeedEntry("정상 항목", "https://example.com/ok"), entries[0])
    }

    @Test
    fun `RSS content_encoded를 본문으로 파싱하고 HTML 태그를 벗긴다`() {
        val rss =
            """
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <item>
                  <title>본문 있는 글</title>
                  <link>https://example.com/posts/1</link>
                  <content:encoded><![CDATA[<p>본문 <b>강조</b></p>]]></content:encoded>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(1, entries.size)
        assertEquals("본문 강조", entries[0].content)
    }

    @Test
    fun `이스케이프된 HTML content_encoded도 동일하게 처리한다`() {
        val rss =
            """
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <item>
                  <title>이스케이프 본문</title>
                  <link>https://example.com/posts/2</link>
                  <content:encoded>&lt;p&gt;이스케이프 본문&lt;/p&gt;</content:encoded>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(1, entries.size)
        assertEquals("이스케이프 본문", entries[0].content)
    }

    @Test
    fun `Atom content를 본문으로 파싱한다`() {
        val atom =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Atom 본문 글</title>
                <link rel="alternate" href="https://example.com/atom/1"/>
                <content type="html"><![CDATA[<ul><li>항목 하나</li></ul>]]></content>
              </entry>
            </feed>
            """.trimIndent()

        val entries = parser.parse(atom)

        assertEquals(1, entries.size)
        assertEquals("항목 하나", entries[0].content)
    }

    @Test
    fun `본문이 5000자를 넘으면 잘라낸다`() {
        val longBody = "가".repeat(6000)
        val rss =
            """
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <item>
                  <title>긴 글</title>
                  <link>https://example.com/posts/3</link>
                  <content:encoded><![CDATA[<p>$longBody</p>]]></content:encoded>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(5000, entries[0].content!!.length)
    }

    // 봇은 이 제목을 그대로 글 제목으로 쓴다(FeedItemProcessor)
    @Test
    fun `RSS와 Atom의 긴 제목을 300자로 줄이고 말줄임표를 붙인다`() {
        val title = "가".repeat(301)
        val rss = "<rss><channel><item><title>$title</title><link>https://example.com/1</link></item></channel></rss>"
        val atom = "<feed><entry><title>$title</title><link href=\"https://example.com/2\"/></entry></feed>"

        val expected = "가".repeat(299) + "…"
        assertEquals(expected, parser.parse(rss).single().title)
        assertEquals(expected, parser.parse(atom).single().title)
    }

    @Test
    fun `본문 엘리먼트가 없으면 content는 null이다`() {
        val rss =
            """
            <rss version="2.0">
              <channel>
                <item>
                  <title>본문 없는 글</title>
                  <link>https://example.com/posts/4</link>
                </item>
              </channel>
            </rss>
            """.trimIndent()

        val entries = parser.parse(rss)

        assertEquals(null, entries[0].content)
    }

    // 2026-12-23에 등록한 피드들이 실제로 쓰는 형식이다. -0000은 Bandcamp Daily에서 왔다
    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "Thu, 03 Sep 2026 00:00:00 GMT | 2026-09-03T00:00:00Z",
            "Fri, 4 Sep 2026 09:30:00 +0900 | 2026-09-04T00:30:00Z",
            "Fri, 18 Dec 2026 14:29:20 -0000 | 2026-12-18T14:29:20Z",
        ],
    )
    fun `RSS pubDate를 올라온 시각으로 읽는다`(pubDate: String, expected: String) {
        val rss = "<rss><channel><item><title>글</title><link>https://example.com/1</link><pubDate>$pubDate</pubDate></item></channel></rss>"

        assertEquals(Instant.parse(expected), parser.parse(rss).single().publishedAt)
    }

    @Test
    fun `읽을 수 없는 날짜는 null이고 글은 그대로 읽는다`() {
        val rss = "<rss><channel><item><title>글</title><link>https://example.com/1</link><pubDate>어제</pubDate></item></channel></rss>"

        assertEquals(FeedEntry("글", "https://example.com/1"), parser.parse(rss).single())
    }

    // updated는 글을 고칠 때마다 새 시각이 돼 오래된 글이 새 글로 보인다
    @Test
    fun `Atom은 published를 먼저 쓰고 없으면 updated를 쓴다`() {
        val atom =
            """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>둘 다 있는 글</title>
                <link href="https://example.com/1"/>
                <updated>2026-12-20T00:00:00Z</updated>
                <published>2026-09-04T09:30:00+09:00</published>
              </entry>
              <entry>
                <title>updated만 있는 글</title>
                <link href="https://example.com/2"/>
                <updated>2026-12-20T00:00:00Z</updated>
              </entry>
            </feed>
            """.trimIndent()

        assertEquals(
            listOf(Instant.parse("2026-09-04T00:30:00Z"), Instant.parse("2026-12-20T00:00:00Z")),
            parser.parse(atom).map { it.publishedAt },
        )
    }

    @Test
    fun `유튜브 채널 주소는 피드를 읽지 않고 채널의 새 영상을 돌려준다`() {
        val channelUrl = "https://www.youtube.com/channel/UC-mOekGSesms0agFntnQang"
        val publishedAt = Instant.parse("2026-12-20T00:00:00Z")
        `when`(youtubeVideoClient.extractChannelId(channelUrl)).thenReturn("UC-mOekGSesms0agFntnQang")
        `when`(youtubeVideoClient.findRecentVideos("UC-mOekGSesms0agFntnQang")).thenReturn(listOf(YoutubeVideo("dQw4w9WgXcQ", "영상", publishedAt)))

        val entries = parser.fetch(channelUrl)

        assertEquals(listOf(FeedEntry("영상", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", publishedAt = publishedAt)), entries)
        verifyNoInteractions(urlMetadataExtractor)
    }

    // safeConnect는 오류 상태에도 예외를 던지지 않는다. 그대로 읽으면 막힌 피드가 "글 0건"으로 보여 last_error에 남지 않는다
    @ParameterizedTest
    @ValueSource(ints = [403, 503])
    fun `피드가 오류 상태로 답하면 예외를 던진다`(status: Int) {
        val response = mock(Connection.Response::class.java)
        `when`(response.statusCode()).thenReturn(status)
        `when`(response.body()).thenReturn("<html><body>Forbidden</body></html>")
        `when`(urlMetadataExtractor.safeConnect("https://example.com/feed")).thenReturn(response)

        val error = assertThrows(IllegalStateException::class.java) { parser.fetch("https://example.com/feed") }

        assertTrue(error.message.orEmpty().contains("$status"), error.message)
    }
}
