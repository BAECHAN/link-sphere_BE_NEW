package com.example.linksphere.global.storage

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * 검사를 통과한 이미지의 공개 주소(`…/uploads/<id>.webp`)와 id를 서로 바꾼다. 저장소([ImageStorage])를 꺼 둔 로컬에서도 본문의 주소가
 * 우리 이미지인지 알아야 해서 저장소와 따로 둔다.
 */
@Component
class UploadedImageUrls(@Value("\${app.image-upload.public-base-url}") private val baseUrl: String) {

    private val idInText = Regex(Regex.escape(baseUrl) + "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")

    fun urlOf(id: UUID): String = "$baseUrl$id.webp"

    /** 우리가 준 주소와 글자까지 같을 때만 id를 준다. */
    fun idOf(url: String): UUID? = idsIn(url).firstOrNull()?.takeIf { urlOf(it) == url }

    /** 글에 든 이미지 id. 주소 뒤에 다른 글자가 붙었거나 크기별 사본(`_800`)의 주소여도 찾는다. */
    fun idsIn(text: String): List<UUID> = idInText.findAll(text).map { UUID.fromString(it.groupValues[1]) }.toList()
}
