package com.example.linksphere.infra.youtube

import java.net.URI

// watch/shorts/embed/live 경로 뒤에 오는 실제 videoId 형태. 이 검증을 통과한 값만 API에
// 보낸다 - (a) 쿼터를 헛되이 쓰지 않고 (b) 사용자 입력 문자열이 그대로 API URL에 보간되는
// 경로를 차단한다(호출 호스트가 googleapis.com 고정이라 SSRF 자체는 성립하지 않지만,
// 인젝션 방지 차원에서 형식을 못박는다).
private val VIDEO_ID_REGEX = Regex("[A-Za-z0-9_-]{11}")

/** 유튜브 영상 주소와 영상 그림 주소를 알아본다. */
object YoutubeVideoUrl {

    /**
     * watch/youtu.be/shorts/embed/live 형태에서 videoId만 뽑는다. FeedUrlNormalizer와
     * 같은 이유로 정규식 한 방이 아니라 URI 파싱을 쓴다 - `?si=`·`&list=`·`&t=` 같은
     * 추적/부가 파라미터가 섞여도 깨지지 않는다. playlist·`@handle` 등 videoId가 없는
     * URL은 null.
     */
    fun findVideoId(url: String): String? = runCatching {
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

    /** 유튜브가 내주는 영상 그림의 주소인지(i.ytimg.com, i9.ytimg.com 등). */
    fun isThumbnail(url: String): Boolean = runCatching { URI(url.trim()).host?.lowercase()?.endsWith(".ytimg.com") ?: false }.getOrDefault(false)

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
}
