package com.example.linksphere.domain.comment

import com.example.linksphere.domain.notification.NotificationComment
import com.example.linksphere.domain.notification.NotificationCommentPort
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * notification이 정한 약속(NotificationCommentPort)을 comment가 구현한다 - 알림 한 줄에 보일 댓글의 작성자와 내용이다.
 *
 * CommentService가 구현하지 않는 이유는 CommentCountAdapter와 같다. CommentService는 알림을 저장하려고 NotificationService를
 * 주입받아, 서로 주입하면 빈이 물린다.
 */
@Component
class NotificationCommentAdapter(private val commentRepository: CommentRepository) : NotificationCommentPort {

    override fun findByIds(commentIds: Collection<UUID>): Map<UUID, NotificationComment> {
        if (commentIds.isEmpty()) {
            return emptyMap()
        }

        return commentRepository.findAllById(commentIds)
            .filterNot { it.isDeleted }
            .associate { it.id to NotificationComment(postId = it.postId, authorId = it.userId, content = it.content) }
    }
}
