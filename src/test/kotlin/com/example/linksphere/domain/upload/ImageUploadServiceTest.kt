package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidImageException
import com.example.linksphere.global.storage.ImageCheckResult
import com.example.linksphere.global.storage.ImageStorage
import com.example.linksphere.global.storage.UploadedImageUrls
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.util.UUID

class ImageUploadServiceTest {

    private val repository = mock(UploadedImageRepository::class.java)
    private val storage = mock(ImageStorage::class.java)
    private val service = ImageUploadService(
        repository,
        storage,
        UploadedImageUrls("https://linksphere.click/uploads/"),
        mock(UploadedImageCleaner::class.java),
        mock(CommentImageService::class.java),
    )

    @ParameterizedTest
    @CsvSource("0, NOT_IMAGE", "-1, NOT_IMAGE", "10485761, TOO_LARGE")
    fun `크기가 맞지 않으면 기록하지 않고 거절한다`(size: Long, reason: String) {
        val rejected = assertThrows<InvalidImageException> { service.createUpload(UUID.randomUUID(), ImageUploadRequest("image/png", size)) }

        assertEquals(reason, rejected.reason)
        verifyNoInteractions(repository, storage)
    }

    @ParameterizedTest
    @ValueSource(strings = ["image/svg+xml", "text/html", "image/heic", ""])
    fun `받지 않는 형식은 기록하지 않고 거절한다`(contentType: String) {
        val rejected = assertThrows<InvalidImageException> { service.createUpload(UUID.randomUUID(), ImageUploadRequest(contentType, 1)) }

        assertEquals(ErrorCode.INVALID_IMAGE, rejected.code)
        verifyNoInteractions(repository, storage)
    }

    // 겹친 확인 요청이 먼저 기록한 상황이다. 목의 completeIfPending은 0(고친 행 없음)을 돌려준다.
    @Test
    fun `다른 요청이 먼저 거절로 기록했으면 통과 결과를 읽었어도 거절로 답한다`() {
        val member = UUID.randomUUID()
        val pending = TableUploadedImage(memberId = member)
        val rejected = TableUploadedImage(pending.id, member, UploadedImageStatus.REJECTED, "TOO_SLOW")
        `when`(repository.findByIdAndMemberId(pending.id, member)).thenReturn(pending, rejected)
        `when`(storage.findCheckResult(pending.id)).thenReturn(ImageCheckResult(rejectedReason = null))

        assertEquals("TOO_SLOW", assertThrows<InvalidImageException> { service.complete(member, pending.id) }.reason)
    }

    @Test
    fun `다른 요청이 먼저 통과로 기록했으면 거절 결과를 읽었어도 공개 주소로 답한다`() {
        val member = UUID.randomUUID()
        val pending = TableUploadedImage(memberId = member)
        val ready = TableUploadedImage(pending.id, member, UploadedImageStatus.READY)
        `when`(repository.findByIdAndMemberId(pending.id, member)).thenReturn(pending, ready)
        `when`(storage.findCheckResult(pending.id)).thenReturn(ImageCheckResult("TOO_SLOW"))

        assertEquals(ImageUploadStatusResponse("READY", "https://linksphere.click/uploads/${pending.id}.webp"), service.complete(member, pending.id))
    }
}
