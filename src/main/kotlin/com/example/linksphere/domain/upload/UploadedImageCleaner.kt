package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentImagesRemovedEvent
import com.example.linksphere.global.storage.ImageStorage
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

/** 아무도 쓰지 않게 된 이미지의 공개 사본과 기록을 지운다. */
@Component
class UploadedImageCleaner(
    private val uploadedImageRepository: UploadedImageRepository,
    private val imageStorage: ImageStorage,
) {

    private val logger = LoggerFactory.getLogger(UploadedImageCleaner::class.java)

    // 롤백된 삭제·수정으로 파일이 사라지지 않게 커밋 뒤에 지운다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onCommentImagesRemoved(event: CommentImagesRemovedEvent) {
        delete(event.imageIds)
    }

    /**
     * 파일을 먼저 지운다. 실패하면 기록이 남아 고아 이미지 정리([OrphanImageGcService])가 다시 지울 수 있다. 부르는 쪽(댓글 삭제)을 막지
     * 않도록 실패는 로그만 남긴다.
     */
    fun delete(imageIds: List<UUID>) {
        try {
            imageStorage.delete(imageIds)
            uploadedImageRepository.deleteByIds(imageIds)
        } catch (e: Exception) {
            logger.error("Failed to delete uploaded images. imageIds: {}", imageIds, e)
        }
    }
}
