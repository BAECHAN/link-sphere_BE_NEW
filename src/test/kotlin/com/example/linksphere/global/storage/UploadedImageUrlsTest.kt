package com.example.linksphere.global.storage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID

class UploadedImageUrlsTest {

    private val urls = UploadedImageUrls("https://linksphere.click/uploads/")
    private val id = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e")

    @Test
    fun `우리가 준 주소에서 id를 되찾는다`() {
        assertEquals("https://linksphere.click/uploads/$id.webp", urls.urlOf(id))
        assertEquals(id, urls.idOf(urls.urlOf(id)))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://linksphere.click/uploads/0f8fad5b-d9cb-469f-a165-70867728950e_800.webp",
            "https://linksphere.click/uploads/0f8fad5b-d9cb-469f-a165-70867728950e.webp?a=1",
            "https://www.linksphere.click/uploads/0f8fad5b-d9cb-469f-a165-70867728950e.webp",
            "https://linksphere.click/uploads/a.webp",
            "https://linksphere.click/post/0f8fad5b-d9cb-469f-a165-70867728950e",
            "https://evil.example/?u=https://linksphere.click/uploads/0f8fad5b-d9cb-469f-a165-70867728950e.webp",
        ],
    )
    fun `그대로의 주소가 아니면 우리 이미지로 보지 않는다`(url: String) {
        assertNull(urls.idOf(url))
    }

    @Test
    fun `글에서는 주소 뒤에 글자가 붙었거나 크기별 사본이어도 id를 찾는다`() {
        val other = UUID.randomUUID()

        assertEquals(listOf(id, other), urls.idsIn("(${urls.urlOf(id)}), 그리고 https://linksphere.click/uploads/${other}_800.webp"))
    }

    // 같은 파일이 열리는 주소다. 회원이 본문에서 고쳐 적을 수 있다
    @ParameterizedTest
    @ValueSource(strings = ["https://www.linksphere.click/uploads/", "http://linksphere.click/uploads/"])
    fun `글에서는 www나 http로 적은 주소에서도 id를 찾는다`(otherBaseUrl: String) {
        assertEquals(listOf(id), urls.idsIn("$otherBaseUrl$id.webp"))
    }
}
