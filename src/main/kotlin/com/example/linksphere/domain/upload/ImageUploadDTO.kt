package com.example.linksphere.domain.upload

import java.util.UUID

data class ImageUploadRequest(val contentType: String, val size: Long)

data class ImageUploadResponse(val uploadId: UUID, val uploadUrl: String)

/** [status]는 PROCESSING 또는 READY다. 거절은 이유별 code의 400으로 나간다(InvalidImageException). */
data class ImageUploadStatusResponse(val status: String, val publicUrl: String?)
