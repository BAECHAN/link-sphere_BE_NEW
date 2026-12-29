package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.HideReason
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.exception.CommentNotFoundException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** 신고할 때 저장해 두는 글자. */
data class CommentSnapshot(val authorId: UUID, val createdAt: Instant, val content: String)

/**
 * 숨길 수 있는 댓글의 지금 상태. isDeleted면 답글이 있어 자리만 남은 댓글이고, hiddenReason이 null이면 숨기지 않은 댓글이다. hiddenFromAuthor면 쓴
 * 사람에게도 숨긴 댓글이다.
 */
data class CommentState(
    val postId: UUID,
    val content: String,
    val isDeleted: Boolean,
    val hiddenReason: HideReason?,
    val hiddenFromAuthor: Boolean,
    val createdAt: Instant,
)

/**
 * 신고된 댓글을 읽고, 숨기고, 되돌리고, 완전히 지우는 창구다(PostModerationService와 같은 모양). domain/moderation이 댓글 id로 부른다. 숨긴
 * 댓글이 누구에게 어떻게 보이는지는 CommentService가 정한다. 지워져 자리만 남은 댓글은 없는 댓글로 친다.
 */
@Service
@Transactional(readOnly = true)
class CommentModerationService(
    private val commentRepository: CommentRepository,
    private val postLookupService: PostLookupService,
    private val commentImageService: CommentImageService,
    private val commentDeleteFlow: CommentDeleteFlow,
) {

    fun getAuthorId(commentId: UUID): UUID = commentRepository.findUserIdById(commentId) ?: throw CommentNotFoundException(commentId)

    /** 받은 id 가운데 아직 있는 댓글만 돌려준다. */
    fun filterExistingIds(commentIds: Collection<UUID>): Set<UUID> = if (commentIds.isEmpty()) emptySet() else commentRepository.findExistingIds(commentIds)

    /** viewerId가 글을 볼 수 없으면 PostLookupService.requireVisible과 같은 예외를, 지웠거나 숨긴 댓글이면 CommentNotFoundException을 던진다. */
    fun getVisibleSnapshot(commentId: UUID, viewerId: UUID): CommentSnapshot {
        val comment = commentRepository.findByIdOrNull(commentId) ?: throw CommentNotFoundException(commentId)
        // 글을 먼저 본다 - 볼 수 없는 글의 댓글이 지워졌거나 숨겨졌는지를 드러내지 않는다
        postLookupService.requireVisible(comment.postId, viewerId)

        if (comment.isDeleted || comment.hiddenReason != null) {
            throw CommentNotFoundException(commentId)
        }

        return CommentSnapshot(authorId = comment.userId, createdAt = comment.createdAt, content = comment.content)
    }

    /** 있는 댓글의 지금 상태를 id로 묶어 준다. 자리만 남은 댓글도 isDeleted를 켜서 준다 - 어느 글에 달렸는지 보여야 한다. */
    fun findStates(commentIds: Collection<UUID>): Map<UUID, CommentState> {
        if (commentIds.isEmpty()) {
            return emptyMap()
        }

        return commentRepository.findStates(commentIds).associate {
            it.id to CommentState(it.postId, it.content, it.deleted, it.hiddenReason, it.hiddenFromAuthor, it.createdAt)
        }
    }

    /** 숨겼으면 true. 이미 숨긴 댓글이면 이유를 바꾸지 않고 false다. */
    @Transactional
    fun hide(commentId: UUID, reason: HideReason, hiddenFromAuthor: Boolean): Boolean {
        holdPostOf(commentId)

        val changed = commentRepository.updateHidden(commentId, reason.name, hiddenFromAuthor) > 0

        if (!changed) {
            requireExists(commentId)
        }

        return changed
    }

    /** 되돌렸으면 true. 숨기지 않은 댓글이면 false다. */
    @Transactional
    fun restore(commentId: UUID): Boolean {
        val changed = commentRepository.clearHidden(commentId) > 0

        if (!changed) {
            requireExists(commentId)
        }

        return changed
    }

    /**
     * 누가 썼는지와 상관없이 지운다. 불법촬영물이라 지우는 것이므로 보통 삭제와 달리 흔적을 남기지 않는다 - 사진 파일은 다른 곳이 써도 지우고,
     * 답글이 있어 자리가 남으면 링크 카드도 비운다.
     */
    @Transactional
    fun delete(commentId: UUID) {
        holdPostOf(commentId)

        val comment = commentRepository.findByIdForUpdate(commentId)?.takeUnless { it.isDeleted } ?: throw CommentNotFoundException(commentId)

        commentImageService.deleteAllImages(comment.content)
        comment.linkUrl = null
        comment.linkTitle = null
        comment.linkDescription = null
        comment.linkOGImage = null
        commentDeleteFlow.delete(comment)
    }

    // 글 → 댓글 순서로 잠근다(글 삭제와 같은 순서, PostLookupService.holdAgainstDeletion)
    private fun holdPostOf(commentId: UUID) {
        commentRepository.findPostIdById(commentId)?.let { postLookupService.holdAgainstDeletion(it) }
    }

    private fun requireExists(commentId: UUID) {
        if (commentRepository.findUserIdById(commentId) == null) {
            throw CommentNotFoundException(commentId)
        }
    }
}
