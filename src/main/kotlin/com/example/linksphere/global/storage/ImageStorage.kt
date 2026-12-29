package com.example.linksphere.global.storage

import java.util.UUID

/**
 * 사용자가 올린 이미지를 비공개 저장소에 받고, 검사를 통과한 결과만 공개 저장소로 옮기는 곳. 검사는 infra 저장소의
 * `functions/image-processor`가 한다 - S3 알림을 받아 파일 내용을 보고 webp로 다시 그린다.
 */
interface ImageStorage {
    /** false면 나머지 함수를 부를 수 없다. */
    val enabled: Boolean

    /**
     * 브라우저가 파일을 직접, 한 번만 올릴 주소. 형식과 크기를 서명에 묶어 다른 파일을 올리면 저장소가 거절한다. 올리는 쪽은
     * `If-None-Match: *`를 함께 보내야 하고, 이미 올린 주소에 다시 올리면 저장소가 412로 거절한다.
     */
    fun createUploadUrl(id: UUID, contentType: String, size: Long): String

    /** 검사가 아직 안 끝났으면 null. */
    fun findCheckResult(id: UUID): ImageCheckResult?

    /** 검사를 통과한 사본 3개를 공개 저장소로 복사한다. 여러 번 불러도 결과가 같다. */
    fun copyToPublic(id: UUID)

    /** 공개 저장소의 사본 3개를 지운다. 없는 사본이어도 실패하지 않는다. */
    fun delete(ids: List<UUID>)
}

/** [rejectedReason]이 null이면 통과다. */
data class ImageCheckResult(val rejectedReason: String?)
