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

    // www나 http로 적어도 같은 파일이 열린다. 우리가 주는 주소는 아니지만 회원이 본문에서 고쳐 적을 수 있다
    private val idInText = Regex("https?://(?:www\\.)?" + Regex.escape(baseUrl.substringAfter("://")) + "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")
    private val imageUrl = Regex(idInText.pattern + "(?:_\\d+)?\\.webp")

    fun urlOf(id: UUID): String = "$baseUrl$id.webp"

    /** 우리가 준 주소와 글자까지 같을 때만 id를 준다. */
    fun idOf(url: String): UUID? = idsIn(url).firstOrNull()?.takeIf { urlOf(it) == url }

    /** 글에 든 이미지 id. 주소 뒤에 다른 글자가 붙었거나 크기별 사본(`_800`)의 주소여도 찾는다. */
    fun idsIn(text: String): List<UUID> = idInText.findAll(text).map { UUID.fromString(it.groupValues[1]) }.toList()

    /** 이미지 하나의 주소인가. 크기별 사본의 주소도 맞고, 다른 글자와 붙어 있으면 아니다. */
    fun isImageUrl(url: String): Boolean = imageUrl.matches(url)
}
