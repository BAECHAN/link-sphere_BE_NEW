package com.example.linksphere.domain.comment

import com.example.linksphere.domain.notification.NotificationService
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * 댓글을 지우는 순서. 쓴 사람의 삭제(CommentService)와 운영자의 완전히 지우기(CommentModerationService)가 함께 쓴다. 지워도 되는지와
 * 본문에 든 이미지를 어디까지 지울지는 부르는 쪽이 정한다. 댓글은 잠그고 읽은 것을 넘긴다(CommentRepository.findByIdForUpdate).
 */
@Component
class CommentDeleteFlow(
    private val commentRepository: CommentRepository,
    private val commentReactionRepository: CommentReactionRepository,
    private val notificationService: NotificationService,
) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun delete(comment: TableComment) {
        // 톰스톤은 comments row가 살아남아 FK 캐스케이드가 발동하지 않으므로 명시 삭제가 유일한 수단이다.
        // 하드 삭제 경로에서는 comment_reactions·notifications FK ON DELETE CASCADE 가 백스톱으로 남는다.
        commentReactionRepository.deleteByCommentId(comment.id)
        notificationService.deleteByComment(comment.id)

        val hasReplies = commentRepository.existsByParentId(comment.id)
        if (hasReplies) {
            comment.content = DELETED_COMMENT_CONTENT
            comment.isDeleted = true
            comment.updatedAt = Instant.now()
            commentRepository.save(comment)
            // 남긴 자리는 지운 댓글로만 다룬다 - 비우지 않으면 숨긴 이유가 댓글에 기한 없이 남는다
            commentRepository.clearHidden(comment.id)
        } else {
            commentRepository.delete(comment)
        }
    }
}
