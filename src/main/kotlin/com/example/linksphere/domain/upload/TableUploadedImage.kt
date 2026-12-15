package com.example.linksphere.domain.upload

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

enum class UploadedImageStatus { PENDING, READY, REJECTED }

/** 업로드 주소 하나에 한 행이다. [id]가 공개 주소의 파일 이름이 된다. */
@Entity
@Table(name = "uploaded_images")
class TableUploadedImage(
    @Id
    @Column(name = "id", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "member_id", updatable = false, nullable = false) val memberId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false) var status: UploadedImageStatus = UploadedImageStatus.PENDING,
    @Column(name = "reason") var reason: String? = null,
    @Column(name = "created_at", updatable = false, nullable = false) val createdAt: Instant = Instant.now(),
    @Column(name = "completed_at") var completedAt: Instant? = null,
)
