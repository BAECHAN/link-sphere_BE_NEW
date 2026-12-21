package com.example.linksphere.global.storage

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.util.UUID

/** 로컬·테스트의 기본값(`app.image-upload.storage=off`)이다. 로컬에서 운영 버킷에 올리지 않게 한다. */
@Component
@ConditionalOnProperty(name = ["app.image-upload.storage"], havingValue = "off")
class DisabledImageStorage : ImageStorage {
    override val enabled = false

    override fun createUploadUrl(id: UUID, contentType: String, size: Long): String = off()

    override fun findCheckResult(id: UUID): ImageCheckResult? = off()

    override fun copyToPublic(id: UUID): Unit = off()

    override fun delete(ids: List<UUID>): Unit = off()

    private fun off(): Nothing = throw IllegalStateException("image upload storage is off (app.image-upload.storage=off)")
}
