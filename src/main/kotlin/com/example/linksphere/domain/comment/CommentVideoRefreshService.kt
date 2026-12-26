package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.UNAVAILABLE_VIDEO_TITLE
import com.example.linksphere.infra.youtube.YoutubeVideoUrl
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import org.springframework.stereotype.Service
import java.util.UUID

/** 유튜브 영상이 링크된 댓글과 저장해 둔 링크 카드. */
data class CommentVideo(
    val commentId: UUID,
    val url: String,
    val videoId: String,
    val description: String?,
    val ogImage: String?,
)

/**
 * 댓글의 링크 카드에 저장한 유튜브 영상 정보를 새로 맞추거나 지운다(docs/YOUTUBE-DATA.md). 카드는 회원이 고칠 수 없어 글과 달리 직접 쓴
 * 제목을 가리지 않는다. 링크 세 칸만, 링크가 그대로일 때만 쓴다(CommentRepository.updateLinkPreviewIfLinkUrl).
 */
@Service
class CommentVideoRefreshService(private val commentRepository: CommentRepository) {

    fun findVideos(): List<CommentVideo> = commentRepository.findYoutubeLinkCards().mapNotNull { card ->
        YoutubeVideoUrl.findVideoId(card.linkUrl)?.let { CommentVideo(card.id, card.linkUrl, it, card.linkDescription, card.linkOGImage) }
    }

    /** 유튜브에 있는 영상이면 제목을 맞춘다. 그림 주소는 비어 있을 때만 채운다. */
    fun refresh(video: CommentVideo, snippet: YoutubeSnippet) {
        val title = snippet.title?.takeIf { it.isNotBlank() } ?: return

        commentRepository.updateLinkPreviewIfLinkUrl(video.commentId, video.url, title, video.description, video.ogImage ?: snippet.thumbnailUrl)
    }

    /** 유튜브에서 사라진 영상이면 카드의 제목을 안내 문구로 바꾸고 설명과 그림을 비운다. */
    fun clear(video: CommentVideo) {
        commentRepository.updateLinkPreviewIfLinkUrl(video.commentId, video.url, UNAVAILABLE_VIDEO_TITLE, null, null)
    }
}
