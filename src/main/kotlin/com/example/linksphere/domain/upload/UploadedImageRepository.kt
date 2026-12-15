package com.example.linksphere.domain.upload

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface UploadedImageRepository : JpaRepository<TableUploadedImage, UUID> {

    fun findByIdAndMemberId(id: UUID, memberId: UUID): TableUploadedImage?

    // 화면이 확인 요청을 겹쳐 보내도 처음 끝난 시각과 결과가 남는다.
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        "UPDATE TableUploadedImage i SET i.status = :status, i.reason = :reason, i.completedAt = :completedAt " +
            "WHERE i.id = :id AND i.status = com.example.linksphere.domain.upload.UploadedImageStatus.PENDING",
    )
    fun completeIfPending(
        @Param("id") id: UUID,
        @Param("status") status: UploadedImageStatus,
        @Param("reason") reason: String?,
        @Param("completedAt") completedAt: Instant,
    ): Int
}
