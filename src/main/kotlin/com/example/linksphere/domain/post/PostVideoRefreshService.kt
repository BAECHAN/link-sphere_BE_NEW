package com.example.linksphere.domain.post

import com.example.linksphere.infra.youtube.YoutubeVideoUrl
import com.example.linksphere.infra.youtube.dto.YoutubeSnippet
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.net.URI
import java.time.Instant
import java.util.UUID

/** 삭제되거나 비공개가 된 유튜브 영상의 제목 자리에 넣는 문구. 글 제목과 댓글의 링크 카드가 함께 쓴다. */
const val UNAVAILABLE_VIDEO_TITLE = "볼 수 없는 영상이에요"

/** 유튜브 영상이 링크된 글. */
data class PostVideo(
    val postId: UUID,
    val url: String,
    val videoId: String,
)

/** 글 하나를 새로 확인한 결과. */
enum class PostVideoRefresh {
    // 제목이 유튜브 제목과 같다(바뀌었으면 새 제목으로 맞췄다)
    SYNCED,

    // 회원이 직접 쓴 제목이라 두었다
    KEPT_TITLE,

    // 확인하는 사이 글이 지워졌거나 링크가 바뀌었다
    SKIPPED,
}

/**
 * 글에 저장한 유튜브 영상 정보를 새로 맞추거나 지운다(docs/YOUTUBE-DATA.md). 유튜브에 묻는 것은 부르는 쪽(YoutubeRefreshService)이
 * 하고, 여기서는 글마다 짧은 트랜잭션으로 저장만 한다. 묻는 사이 글이 바뀌었을 수 있어 잠그고 다시 읽는다(PostAIResultProcessor와 같은 방식).
 */
@Service
class PostVideoRefreshService(
    private val postRepository: PostRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    @Transactional(readOnly = true)
    fun findVideos(): List<PostVideo> = postRepository.findYoutubeLinks().mapNotNull { link ->
        YoutubeVideoUrl.findVideoId(link.url)?.let { PostVideo(link.id, link.url, it) }
    }

    /**
     * 유튜브에 있는 영상의 글을 [snippet]에 맞춘다. 제목은 전에 받은 유튜브 제목 그대로일 때만 바꾸고, 그림 주소는 비어 있을 때만
     * 채운다(주소가 유튜브 서버를 가리켜 그림 자체는 늘 최신이다). 요약과 태그는 건드리지 않는다.
     */
    @Transactional
    fun refresh(video: PostVideo, snippet: YoutubeSnippet, now: Instant): PostVideoRefresh {
        val post = findUnchanged(video) ?: return PostVideoRefresh.SKIPPED
        val title = snippet.title?.takeIf { it.isNotBlank() }

        if (title != null) {
            if (post.videoTitle != null && post.title == post.videoTitle) {
                post.title = title
            }

            post.videoTitle = title
        }

        val ogImage = post.ogImage?.takeIf { it.isNotBlank() }

        if (ogImage == null) {
            post.ogImage = snippet.thumbnailUrl
        } else if (post.ogImageThumbnail != null && YoutubeVideoUrl.isThumbnail(ogImage)) {
            deleteThumbnail(video.postId, previousOGImage = ogImage, ogImage = ogImage)
        }

        post.videoCheckedAt = now

        return if (post.title == post.videoTitle) PostVideoRefresh.SYNCED else PostVideoRefresh.KEPT_TITLE
    }

    /**
     * 유튜브에서 사라진 영상의 글에서 유튜브가 준 것과 그것으로 만든 것을 비운다. 링크와 회원이 남긴 것(직접 쓴 제목, 메모, 댓글, 북마크)은
     * 남기고, 카테고리도 직접 고른 것일 수 있어 남긴다. 안내 문구를 videoTitle에도 넣어 영상이 돌아오면 [refresh]가 새 제목으로 바꾼다.
     */
    @Transactional
    fun clear(video: PostVideo, now: Instant): PostVideoRefresh {
        val post = findUnchanged(video) ?: return PostVideoRefresh.SKIPPED

        // 비교할 제목이 없으면(videoTitle이 생기기 전에 등록한 글) 유튜브 제목으로 본다
        if (post.videoTitle == null || post.title == post.videoTitle) {
            post.title = UNAVAILABLE_VIDEO_TITLE
        }

        post.ogImage?.takeIf { it.isNotBlank() }?.let { deleteThumbnail(video.postId, previousOGImage = it, ogImage = null) }
        post.videoTitle = UNAVAILABLE_VIDEO_TITLE
        post.videoCheckedAt = now
        post.ogImage = null
        post.description = null
        post.aiSummary = null
        post.tags = listOfNotNull(URI(post.url.trim()).host?.removePrefix("www."))
        post.aiStatus = AIStatus.NONE
        post.aiStatusReason = AIStatusReason.PAGE_NOT_FOUND
        post.aiContentLength = null
        postRepository.updateEmbedding(video.postId, null)

        return if (post.title == post.videoTitle) PostVideoRefresh.SYNCED else PostVideoRefresh.KEPT_TITLE
    }

    private fun findUnchanged(video: PostVideo): TablePost? = postRepository.findByIdForUpdate(video.postId)?.takeIf { it.url == video.url }

    // 파일은 커밋 뒤에 지운다(OGThumbnailService.onPostOGImageChanged). 유튜브 그림이면 거기서 새 사본을 맡기지 않는다
    private fun deleteThumbnail(postId: UUID, previousOGImage: String, ogImage: String?) {
        postRepository.clearOGImageThumbnail(postId)
        eventPublisher.publishEvent(PostOGImageChangedEvent(postId, previousOGImage, ogImage))
    }
}
