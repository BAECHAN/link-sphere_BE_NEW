package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.global.exception.InvalidImageException
import com.example.linksphere.global.exception.UploadedImageNotFoundException
import com.example.linksphere.global.storage.ImageStorage
import com.example.linksphere.global.storage.UploadedImageUrls
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID

// S3를 부르는 동안 DB 연결을 붙잡지 않도록 여기에는 @Transactional을 걸지 않는다. 쓰기는 각각 한 문장이다.
@Service
class ImageUploadService(
    private val uploadedImageRepository: UploadedImageRepository,
    private val imageStorage: ImageStorage,
    private val uploadedImageUrls: UploadedImageUrls,
    private val uploadedImageCleaner: UploadedImageCleaner,
    private val commentImageService: CommentImageService,
) {
    companion object {
        const val MAX_BYTES = 10L * 1024 * 1024

        // 여기서 거르는 것은 안내를 빨리 하려는 것이다. 보안 판정은 검사 함수가 파일 내용으로 한다.
        private val CONTENT_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif")
    }

    fun createUpload(memberId: UUID, request: ImageUploadRequest): ImageUploadResponse {
        if (request.contentType !in CONTENT_TYPES) {
            throw InvalidImageException("NOT_IMAGE")
        }

        if (request.size < 1) {
            throw InvalidImageException("NOT_IMAGE")
        }

        if (request.size > MAX_BYTES) {
            throw InvalidImageException("TOO_LARGE")
        }

        val image = uploadedImageRepository.save(TableUploadedImage(memberId = memberId))
        return ImageUploadResponse(image.id, imageStorage.createUploadUrl(image.id, request.contentType, request.size))
    }

    fun complete(memberId: UUID, uploadId: UUID): ImageUploadStatusResponse {
        val image = uploadedImageRepository.findByIdAndMemberId(uploadId, memberId) ?: throw UploadedImageNotFoundException()

        if (image.status == UploadedImageStatus.READY) {
            return ready(uploadId)
        }

        if (image.status == UploadedImageStatus.REJECTED) {
            throw InvalidImageException(image.reason.orEmpty())
        }

        val result = imageStorage.findCheckResult(uploadId) ?: return ImageUploadStatusResponse("PROCESSING", publicUrl = null)

        if (result.rejectedReason != null) {
            return finish(memberId, uploadId, UploadedImageStatus.REJECTED, result.rejectedReason)
        }

        // 복사가 실패하면 PENDING으로 남아 다음 확인 때 다시 복사한다.
        imageStorage.copyToPublic(uploadId)
        return finish(memberId, uploadId, UploadedImageStatus.READY, reason = null)
    }

    /**
     * 올렸지만 등록하지 않은 이미지를 지운다. 이미 저장된 댓글이나 아바타가 쓰면 남긴다. 저장이 아직 진행 중인 글은 여기서 볼 수 없으므로,
     * 화면은 저장 결과를 모르는 이미지에는 부르지 않고 [OrphanImageGCService]에 맡긴다.
     *
     * 검사 중이면 지우지 않는다. 곧 [complete]가 사본을 옮기면 기록 없는 파일이 남아 정리 잡도 찾지 못한다. 검사 중이거나 거절된 기록도
     * 정리 잡이 지운다.
     */
    fun delete(memberId: UUID, uploadId: UUID) {
        val image = uploadedImageRepository.findByIdAndMemberId(uploadId, memberId) ?: throw UploadedImageNotFoundException()

        if (image.status != UploadedImageStatus.READY || commentImageService.isImageInUse(uploadedImageUrls.urlOf(uploadId))) {
            return
        }

        uploadedImageCleaner.delete(listOf(uploadId))
    }

    // 확인 요청이 겹치는 사이 검사 결과가 다시 쓰일 수 있다(업로드 주소는 10분 동안 다시 쓸 수 있다). 먼저 기록한 요청의 결과로 답해야
    // 화면이 받은 답과 기록이 어긋나지 않으므로, 기록한 뒤 남은 값을 다시 읽어 답한다. 이때는 PENDING이 아니라 되풀이되지 않는다.
    private fun finish(memberId: UUID, uploadId: UUID, status: UploadedImageStatus, reason: String?): ImageUploadStatusResponse {
        uploadedImageRepository.completeIfPending(uploadId, status, reason, Instant.now())
        return complete(memberId, uploadId)
    }

    private fun ready(uploadId: UUID) = ImageUploadStatusResponse("READY", uploadedImageUrls.urlOf(uploadId))
}
