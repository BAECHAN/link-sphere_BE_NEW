package com.example.linksphere.domain.post

import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.infra.youtube.YoutubeVideoUrl
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** 신고할 때 저장해 두는 글자. 유튜브에서 받은 제목과 설명은 null이다. */
data class PostSnapshot(val authorId: UUID, val createdAt: Instant, val title: String?, val url: String, val description: String?)

/** 숨길 수 있는 글의 지금 상태. hiddenReason이 null이면 숨기지 않은 글이고, hiddenFromAuthor면 쓴 사람에게도 숨긴 글이다. */
data class PostState(
    val id: UUID,
    val authorId: UUID,
    val title: String,
    val url: String,
    val description: String?,
    val isPrivate: Boolean,
    val hiddenReason: HideReason?,
    val hiddenFromAuthor: Boolean,
    val createdAt: Instant?,
)

/**
 * 신고된 글을 읽고, 숨기고, 되돌리고, 완전히 지우는 창구다. domain/moderation이 글 id로 부른다. 숨긴 글을 누가 보는지는 PostVisibility가 정한다.
 *
 * 숨기고 되돌릴 때는 글을 엔티티로 읽지 않는다 - 숨김은 네이티브 UPDATE로 바꾸므로, 읽어 둔 엔티티가 있으면 같은 트랜잭션에서 옛값을 보게 된다.
 */
@Service
@Transactional(readOnly = true)
class PostModerationService(
    private val postRepository: PostRepository,
    private val postDeleteFlow: PostDeleteFlow,
) {

    fun getAuthorId(postId: UUID): UUID = postRepository.findUserIdById(postId) ?: throw PostNotFoundException(postId)

    /** 받은 id 가운데 아직 있는 글만 돌려준다. */
    fun filterExistingIds(postIds: Collection<UUID>): Set<UUID> = if (postIds.isEmpty()) emptySet() else postRepository.findExistingIds(postIds)

    /** viewerId가 볼 수 없는 글이면 PostVisibility.requireVisible과 같은 예외를 던진다. */
    fun getVisibleSnapshot(postId: UUID, viewerId: UUID): PostSnapshot {
        val post = postRepository.findByIdOrNull(postId) ?: throw PostNotFoundException(postId)
        PostVisibility.requireVisible(post, viewerId, postId)

        // 유튜브에서 받은 값은 30일 안에 새로 받거나 지워야 해서 회원이 직접 쓴 제목만 남긴다(docs/YOUTUBE-DATA.md §5-1)
        val isYoutube = YoutubeVideoUrl.findVideoId(post.url) != null
        val hasOwnTitle = !isYoutube || (post.videoTitle != null && post.videoTitle != post.title)

        return PostSnapshot(
            authorId = post.userId,
            createdAt = post.createdAt!!,
            title = post.title.takeIf { hasOwnTitle },
            url = post.url,
            description = post.description.takeUnless { isYoutube },
        )
    }

    /** 있는 글의 지금 상태를 id로 묶어 준다. 지워진 글은 빠진다. */
    fun findStates(postIds: Collection<UUID>): Map<UUID, PostState> {
        if (postIds.isEmpty()) {
            return emptyMap()
        }

        return postRepository.findStates(postIds).associate {
            it.id to PostState(it.id, it.userId, it.title, it.url, it.description, it.privatePost, it.hiddenReason, it.hiddenFromAuthor, it.createdAt)
        }
    }

    /** 숨겼으면 true. 이미 숨긴 글이면 이유를 바꾸지 않고 false다. */
    @Transactional
    fun hide(postId: UUID, reason: HideReason, hiddenFromAuthor: Boolean): Boolean {
        val changed = postRepository.updateHidden(postId, reason.name, hiddenFromAuthor) > 0

        if (!changed) {
            requireExists(postId)
        }

        return changed
    }

    /** 되돌렸으면 true. 숨기지 않은 글이면 false다. */
    @Transactional
    fun restore(postId: UUID): Boolean {
        val changed = postRepository.clearHidden(postId) > 0

        if (!changed) {
            requireExists(postId)
        }

        return changed
    }

    /** 누가 썼는지와 상관없이 지운다. 딸린 댓글, 좋아요, 북마크도 함께 사라진다. */
    @Transactional
    fun delete(postId: UUID) {
        val post = postRepository.findByIdForUpdate(postId) ?: throw PostNotFoundException(postId)

        postDeleteFlow.delete(post)
    }

    private fun requireExists(postId: UUID) {
        if (!postRepository.existsById(postId)) {
            throw PostNotFoundException(postId)
        }
    }
}
