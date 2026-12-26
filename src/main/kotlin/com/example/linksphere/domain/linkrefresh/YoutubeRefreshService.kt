package com.example.linksphere.domain.linkrefresh

import com.example.linksphere.domain.comment.CommentVideoRefreshService
import com.example.linksphere.domain.post.PostVideoRefresh
import com.example.linksphere.domain.post.PostVideoRefreshService
import com.example.linksphere.global.common.BatchJobLimits
import com.example.linksphere.infra.youtube.YoutubeVideoClient
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID

/**
 * 글과 댓글에 저장한 유튜브 영상 정보를 유튜브에 다시 물어 맞춘다. 유튜브 규정이 API로 받은 정보를 30일 안에 새로 받거나 지우라고 해서
 * 4일마다 돈다(docs/YOUTUBE-DATA.md).
 *
 * 요청이 성공했는데 결과에 없는 영상만 사라진 것으로 본다. 사라진 영상의 요약은 지우면 되돌릴 수 없으므로, 유튜브에 묻지 못했거나 절반이
 * 넘게 없다고 하면(유튜브나 키의 이상 신호) 아무것도 바꾸지 않고 예외를 던진다.
 */
@Service
class YoutubeRefreshService(
    private val youtubeVideoClient: YoutubeVideoClient,
    private val postVideoRefreshService: PostVideoRefreshService,
    private val commentVideoRefreshService: CommentVideoRefreshService,
) {

    private val logger = LoggerFactory.getLogger(YoutubeRefreshService::class.java)

    fun refreshVideos() {
        val deadline = System.currentTimeMillis() + BatchJobLimits.DEADLINE_MILLIS
        val posts = postVideoRefreshService.findVideos()
        val comments = commentVideoRefreshService.findVideos()
        val videoIds = (posts.map { it.videoId } + comments.map { it.videoId }).toSet()

        if (videoIds.isEmpty()) {
            logger.info("[YoutubeRefresh] 유튜브 영상이 없음")
            return
        }

        val snippets = youtubeVideoClient.findSnippets(videoIds)
        val missing = videoIds - snippets.keys
        check(videoIds.size < MIN_VIDEOS_TO_JUDGE || missing.size * 2 <= videoIds.size) {
            "유튜브가 영상 ${videoIds.size}개 가운데 ${missing.size}개를 없다고 해 아무것도 바꾸지 않음"
        }

        val now = Instant.now()
        val keptTitles = mutableListOf<UUID>()
        val clearedPosts = mutableListOf<UUID>()
        var failed = 0

        val postTasks =
            posts.map { video ->
                "postId: ${video.postId}" to {
                    val snippet = snippets[video.videoId]
                    val result = if (snippet != null) postVideoRefreshService.refresh(video, snippet, now) else postVideoRefreshService.clear(video, now)

                    if (snippet == null && result != PostVideoRefresh.SKIPPED) clearedPosts += video.postId
                    if (result == PostVideoRefresh.KEPT_TITLE) keptTitles += video.postId
                }
            }
        val commentTasks =
            comments.map { video ->
                "commentId: ${video.commentId}" to {
                    val snippet = snippets[video.videoId]

                    if (snippet != null) commentVideoRefreshService.refresh(video, snippet) else commentVideoRefreshService.clear(video)
                }
            }

        for ((target, refresh) in postTasks + commentTasks) {
            if (System.currentTimeMillis() > deadline) {
                logger.warn("[YoutubeRefresh] 90초 마감 초과 - 남은 대상은 다음 실행으로 미룸")
                break
            }

            runCatching(refresh).onFailure { e ->
                failed++
                logger.error("[YoutubeRefresh] 저장 실패 - $target", e)
            }
        }

        logger.info(
            "[YoutubeRefresh] 완료 - 글=${posts.size}, 댓글=${comments.size}, 영상=${videoIds.size}, 사라진 영상=${missing.size}, 실패=$failed, " +
                "사라진 영상의 글=$clearedPosts, 직접 쓴 제목이라 둔 글=$keptTitles",
        )
    }

    private companion object {
        // 영상이 몇 개뿐이면 정말로 절반이 사라질 수 있어 비율로 판단하지 않는다
        const val MIN_VIDEOS_TO_JUDGE = 10
    }
}
