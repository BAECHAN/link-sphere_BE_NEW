package com.example.linksphere.infra.youtube

import com.example.linksphere.infra.youtube.dto.YoutubeChannel
import com.example.linksphere.infra.youtube.dto.YoutubeChannelsResponse
import com.example.linksphere.infra.youtube.dto.YoutubePlaylistItemsResponse
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import com.example.linksphere.infra.youtube.dto.YoutubeVideo
import com.example.linksphere.infra.youtube.dto.YoutubeVideoItem
import com.example.linksphere.infra.youtube.dto.YoutubeVideosResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.time.Instant

// watch/shorts/embed/live 경로 뒤에 오는 실제 videoId 형태. 이 검증을 통과한 값만 API에
// 보낸다 - (a) 쿼터를 헛되이 쓰지 않고 (b) 사용자 입력 문자열이 그대로 API URL에 보간되는
// 경로를 차단한다(호출 호스트가 googleapis.com 고정이라 SSRF 자체는 성립하지 않지만,
// 인젝션 방지 차원에서 형식을 못박는다).
private val VIDEO_ID_REGEX = Regex("[A-Za-z0-9_-]{11}")

private val CHANNEL_ID_REGEX = Regex("UC[A-Za-z0-9_-]{22}")

// 채널 주소의 @이름. 한글 같은 글자도 되지만 주소의 쿼리를 바꿀 수 있는 글자(&, #, %, {)는 받지 않는다
private val CHANNEL_HANDLE_REGEX = Regex("""@[\p{L}\p{M}\p{N}_.·-]+""")

/**
 * YouTube Data API v3로 영상 설명(snippet.description)과 채널의 새 영상 목록을 가져온다.
 *
 * 2026-09-08부터 YouTube가 Lambda(AWS) IP에 watch 페이지를 200 OK + 본문 94자짜리 빈
 * 셸로 내려주기 시작해, UrlMetadataExtractor의 기존 스크래핑(ytInitialPlayerResponse)이
 * 본문을 못 건지게 됐다. 이 클라이언트가 1순위 대안이다 - 자세한 경위는
 * docs/AI-ASYNC-PROCESSING.md §5.7 참고.
 */
@Component
class YoutubeVideoClient(
    // gemini.api.key(GeminiClient.kt:21)와 달리 기본값을 둔다 - 키가 없어도 부팅은 되게
    // 하고(기존 스크래핑·oEmbed로 조용히 폴백), Lambda 환경변수를 코드 배포보다 늦게
    // 넣어도 애플리케이션이 죽지 않게 하기 위해서다.
    @Value("\${youtube.api.key:}") private val apiKey: String,
    @Value("\${youtube.api.base-url:https://www.googleapis.com/youtube/v3}")
    private val baseUrl: String = "https://www.googleapis.com/youtube/v3",
) {
    private val logger = LoggerFactory.getLogger(YoutubeVideoClient::class.java)

    // 임의 사이트를 상대하는 safeConnect(5s)·oEmbed(5s)보다 짧게 잡는다 - Google의
    // 메타데이터 GET이라 지연이 훨씬 안정적이다.
    private val requestFactory =
        JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build())
            .apply { setReadTimeout(Duration.ofSeconds(3)) }
    private val restClient = RestClient.builder().requestFactory(requestFactory).build()

    /**
     * 실패하면(키 없음·videoId 파싱 불가·쿼터 초과·삭제된 영상 등) 예외를 던지지 않고
     * null을 돌려준다 - 호출부(UrlMetadataExtractor)가 기존 스크래핑·oEmbed 경로로
     * 떨어지게 하기 위함이다(fetchYoutubeMetadata와 같은 태도).
     */
    fun fetchSnippet(url: String): YoutubeSnippet? {
        if (apiKey.isBlank()) return null
        val videoId = extractVideoId(url) ?: return null

        return try {
            val response =
                restClient
                    .get()
                    .uri(
                        "https://www.googleapis.com/youtube/v3/videos" +
                            "?part=snippet&id=$videoId" +
                            "&fields=items(snippet(title,description,thumbnails))" +
                            "&key=$apiKey",
                    )
                    .retrieve()
                    .body(YoutubeVideosResponse::class.java)

            parseSnippet(response)
        } catch (e: Exception) {
            // 키 무효(400)·API 미활성/쿼터 초과(403)·네트워크 타임아웃 등 무엇이든 여기로
            // 온다. 재시도할 대체 엔드포인트가 없고, 실패해도 기존 스크래핑·oEmbed로
            // 떨어지므로 예외를 위로 던지지 않는다.
            logger.warn("[YouTube API] videos.list 실패 - videoId: $videoId", e)
            null
        }
    }

    /**
     * 채널에 최근 올라온 영상을 새것부터 돌려준다. 쇼츠와 예정된 방송은 뺀다. 한 번에 하루 한도 10,000 가운데 3을 쓴다.
     *
     * fetchSnippet과 달리 실패하면(키 없음·없는 채널·한도 초과 등) 예외를 던진다 - 대신 읽을 곳이 없고, 부르는 쪽
     * (FeedCrawlService)이 출처마다 오류를 적는다. 그 오류에 남지 않도록 키를 주소가 아니라 헤더로 보낸다.
     */
    fun findRecentVideos(channelId: String): List<YoutubeVideo> {
        check(apiKey.isNotBlank()) { "YouTube API 키가 없음" }

        val playlistId =
            get<YoutubeChannelsResponse>("channels?part=contentDetails&id=$channelId&fields=items(contentDetails(relatedPlaylists(uploads)))")
                ?.items
                ?.firstOrNull()
                ?.contentDetails
                ?.relatedPlaylists
                ?.uploads
        checkNotNull(playlistId) { "YouTube 채널을 찾을 수 없음 - channelId: $channelId" }

        val videoIds =
            get<YoutubePlaylistItemsResponse>(
                "playlistItems?part=contentDetails&playlistId=$playlistId&maxResults=$MAX_VIDEOS&fields=items(contentDetails(videoId))",
            )?.items
                .orEmpty()
                .mapNotNull { it.contentDetails?.videoId }
        if (videoIds.isEmpty()) return emptyList()

        // 재생목록에는 길이가 없어 영상 정보를 한 번 더 받는다. 삭제·비공개 영상은 여기서 빠진다
        return get<YoutubeVideosResponse>(
            "videos?part=snippet,contentDetails&id=${videoIds.joinToString(",")}" +
                "&fields=items(id,snippet(title,publishedAt),contentDetails(duration))",
        )?.items
            .orEmpty()
            .mapNotNull(::toFeedVideo)
            .sortedByDescending { it.publishedAt }
    }

    /**
     * 채널 주소(/channel/UC… 또는 /@이름)가 가리키는 채널을 찾는다. 채널 주소가 아니거나 그런 채널이 없으면 null이다. 한 번에 하루 한도
     * 10,000 가운데 1을 쓴다. 요청이 실패하면 findRecentVideos처럼 예외를 던진다.
     */
    fun findChannel(url: String): YoutubeChannel? {
        val filter = extractChannelId(url)?.let { "id=$it" } ?: extractHandle(url)?.let { "forHandle=$it" } ?: return null
        check(apiKey.isNotBlank()) { "YouTube API 키가 없음" }

        val item = get<YoutubeChannelsResponse>("channels?part=snippet&$filter&fields=items(id,snippet(title))")?.items?.firstOrNull()

        return item?.id?.let { YoutubeChannel(it, item.snippet?.title) }
    }

    private inline fun <reified T : Any> get(pathAndQuery: String): T? = restClient
        .get()
        .uri("$baseUrl/$pathAndQuery")
        .header("X-Goog-Api-Key", apiKey)
        .retrieve()
        .body(T::class.java)

    // API는 쇼츠인지 알려 주지 않아 길이로 거른다. 쇼츠는 3분까지다. 예정된 방송은 길이가 0이라 함께 빠진다
    private fun toFeedVideo(item: YoutubeVideoItem): YoutubeVideo? {
        val id = item.id ?: return null
        val title = item.snippet?.title?.trim()?.ifEmpty { null } ?: return null
        val publishedAt = item.snippet.publishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val duration = item.contentDetails?.duration?.let { runCatching { Duration.parse(it) }.getOrNull() } ?: return null

        return if (duration > MAX_SHORTS_DURATION) YoutubeVideo(id, title, publishedAt) else null
    }

    // 삭제·비공개 영상은 404가 아니라 200 + items:[] 로 온다.
    internal fun parseSnippet(response: YoutubeVideosResponse?): YoutubeSnippet? {
        val raw = response?.items?.firstOrNull()?.snippet ?: return null
        val thumbnailUrl = raw.thumbnails?.high?.url ?: raw.thumbnails?.medium?.url ?: raw.thumbnails?.default?.url

        return YoutubeSnippet(title = raw.title, description = raw.description, thumbnailUrl = thumbnailUrl)
    }

    /**
     * watch/youtu.be/shorts/embed/live 형태에서 videoId만 뽑는다. FeedUrlNormalizer와
     * 같은 이유로 정규식 한 방이 아니라 URI 파싱을 쓴다 - `?si=`·`&list=`·`&t=` 같은
     * 추적/부가 파라미터가 섞여도 깨지지 않는다. playlist·`@handle` 등 videoId가 없는
     * URL은 null.
     */
    internal fun extractVideoId(url: String): String? = runCatching {
        val uri = URI(url.trim())
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return@runCatching null

        val candidate =
            when {
                host == "youtu.be" -> uri.path?.trim('/')?.substringBefore("/")
                host == "youtube.com" || host.endsWith(".youtube.com") -> extractFromYoutubeComPath(uri)
                else -> null
            }

        candidate?.takeIf { VIDEO_ID_REGEX.matches(it) }
    }.getOrNull()

    /** 피드 출처에 적은 채널 주소(https://www.youtube.com/channel/UC...)에서 채널 id를 뽑는다. 다른 주소는 null. */
    fun extractChannelId(url: String): String? = runCatching {
        val uri = URI(url.trim())

        uri.path
            ?.takeIf { isYoutubeHost(uri.host) && it.startsWith("/channel/") }
            ?.removePrefix("/channel/")
            ?.substringBefore("/")
            ?.takeIf { CHANNEL_ID_REGEX.matches(it) }
    }.getOrNull()

    private fun extractHandle(url: String): String? = runCatching {
        val uri = URI(url.trim())

        uri.path
            ?.takeIf { isYoutubeHost(uri.host) }
            ?.removePrefix("/")
            ?.substringBefore("/")
            ?.takeIf { CHANNEL_HANDLE_REGEX.matches(it) }
    }.getOrNull()

    /** 유튜브 주소인지. 채널이 아닌 영상·재생목록 주소도 true다. */
    fun isYoutubeUrl(url: String): Boolean = runCatching { isYoutubeHost(URI(url.trim()).host) }.getOrDefault(false)

    private fun isYoutubeHost(host: String?): Boolean {
        val name = host?.lowercase() ?: return false

        return name == "youtu.be" || name == "youtube.com" || name.endsWith(".youtube.com")
    }

    private fun extractFromYoutubeComPath(uri: URI): String? {
        val path = uri.path ?: return null
        return when {
            path == "/watch" -> queryParam(uri, "v")
            path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore("/")
            path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore("/")
            path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore("/")
            else -> null
        }
    }

    private fun queryParam(uri: URI, name: String): String? = (uri.rawQuery ?: "")
        .split("&")
        .map { it.split("=", limit = 2) }
        .firstOrNull { it.getOrNull(0) == name }
        ?.getOrNull(1)

    private companion object {
        // API가 한 번에 주는 최대다. 쇼츠를 많이 올리는 채널에서도 긴 영상이 남게 한다
        const val MAX_VIDEOS = 50

        val MAX_SHORTS_DURATION: Duration = Duration.ofSeconds(180)
    }
}
