package com.example.linksphere.infra.youtube.dto

import java.time.Instant

// videos.list 원본 응답 형태. 요청한 part·fields에 없는 값은 빠져 온다. 여기 선언 안 한 필드(channelTitle 등)는
// RestClient 기본 Jackson 설정이 조용히 무시한다 - GeminiResponse가 usageMetadata를
// 선언 안 하고도 도는 것과 같은 이유.
data class YoutubeVideosResponse(val items: List<YoutubeVideoItem>?)

data class YoutubeVideoItem(
    val snippet: YoutubeRawSnippet?,
    val id: String? = null,
    val contentDetails: YoutubeVideoContentDetails? = null,
)

// duration은 ISO 8601 길이다(PT4M13S). 예정된 방송은 P0D로 온다
data class YoutubeVideoContentDetails(val duration: String?)

data class YoutubeRawSnippet(
    val title: String?,
    val description: String?,
    val thumbnails: YoutubeThumbnails?,
    val publishedAt: String? = null,
)

data class YoutubeThumbnails(
    val high: YoutubeThumbnail?,
    val medium: YoutubeThumbnail?,
    val default: YoutubeThumbnail?,
)

data class YoutubeThumbnail(val url: String?)

/**
 * YoutubeVideoClient가 실제로 돌려주는 평탄화된 형태 - 썸네일 티어 선택(high → medium →
 * default)까지 끝난 상태다. UrlMetadataExtractor는 원본 JSON 구조를 몰라도 된다.
 */
data class YoutubeSnippet(
    val title: String?,
    val description: String?,
    val thumbnailUrl: String?,
)

// channels.list - part=contentDetails면 채널이 올린 영상이 모두 든 재생목록의 id를, part=snippet이면 채널 이름을 준다
data class YoutubeChannelsResponse(val items: List<YoutubeChannelItem>?)

data class YoutubeChannelItem(
    val contentDetails: YoutubeChannelContentDetails?,
    val id: String? = null,
    val snippet: YoutubeChannelSnippet? = null,
)

data class YoutubeChannelSnippet(val title: String?)

data class YoutubeChannelContentDetails(val relatedPlaylists: YoutubeRelatedPlaylists?)

data class YoutubeRelatedPlaylists(val uploads: String?)

// playlistItems.list(part=contentDetails)
data class YoutubePlaylistItemsResponse(val items: List<YoutubePlaylistItem>?)

data class YoutubePlaylistItem(val contentDetails: YoutubePlaylistItemContentDetails?)

data class YoutubePlaylistItemContentDetails(val videoId: String?)

/** 유튜브 채널(YoutubeVideoClient.findChannel). */
data class YoutubeChannel(
    val id: String,
    val title: String?,
)

/** 채널의 새 영상 하나(YoutubeVideoClient.findRecentVideos). */
data class YoutubeVideo(
    val id: String,
    val title: String,
    val publishedAt: Instant,
)
