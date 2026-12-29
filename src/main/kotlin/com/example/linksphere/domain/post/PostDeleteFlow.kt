package com.example.linksphere.domain.post

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** 글을 지우는 순서. 글쓴이의 삭제(PostService)와 운영자의 완전히 지우기(PostModerationService)가 함께 쓴다. 지워도 되는지는 부르는 쪽이 본다. */
@Component
class PostDeleteFlow(
    private val postRepository: PostRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun delete(post: TablePost) {
        val postId = post.id ?: throw IllegalStateException("Post ID cannot be null")

        // comments.post_id FK가 ON DELETE CASCADE라 댓글 row는 DB에서 자동 삭제되지만, 댓글에 딸린 스토리지 이미지는
        // 정리되지 않는다. 글을 지우기 전에 알려 comment가 이미지 URL을 읽어 두게 한다(PostEvents.kt) -
        // 듣는 쪽은 이 트랜잭션 안에서 바로 실행되고, 실패하면 삭제도 되돌려진다.
        eventPublisher.publishEvent(PostDeletingEvent(postId))
        postRepository.delete(post)

        // 사본은 커밋 뒤 지운다(OGThumbnailService) - 삭제가 롤백되면 사본도 남아야 한다
        if (!post.ogImage.isNullOrBlank()) {
            eventPublisher.publishEvent(PostOGImageChangedEvent(postId = postId, previousOGImage = post.ogImage, ogImage = null))
        }
    }
}
