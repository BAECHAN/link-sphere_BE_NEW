package com.example.linksphere.domain.post

import com.example.linksphere.global.exception.PostNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 운영자가 글을 숨기고 되돌리는 창구다. domain/moderation이 글 id로 부른다. 숨긴 글을 누가 보는지는 PostVisibility가 정한다.
 *
 * 글을 엔티티로 읽지 않는다 - 숨김은 네이티브 UPDATE로 바꾸므로, 읽어 둔 엔티티가 있으면 같은 트랜잭션에서 옛값을 보게 된다.
 */
@Service
@Transactional(readOnly = true)
class PostModerationService(private val postRepository: PostRepository) {

    fun getAuthorId(postId: UUID): UUID = postRepository.findUserIdById(postId) ?: throw PostNotFoundException(postId)

    /** 받은 id 가운데 아직 있는 글만 돌려준다. */
    fun filterExistingIds(postIds: Collection<UUID>): Set<UUID> = if (postIds.isEmpty()) emptySet() else postRepository.findExistingIds(postIds)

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

    private fun requireExists(postId: UUID) {
        if (!postRepository.existsById(postId)) {
            throw PostNotFoundException(postId)
        }
    }
}
