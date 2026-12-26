package com.example.linksphere.infra.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class YoutubeVideoUrlTest {

    @Test
    fun `findVideoId는 watch URL에서 v 파라미터를 뽑는다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `findVideoId는 list와 t 파라미터가 섞여도 v만 뽑는다`() {
        assertEquals(
            "dQw4w9WgXcQ",
            YoutubeVideoUrl.findVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc&t=42s"),
        )
    }

    @Test
    fun `findVideoId는 youtu_be 짧은 링크에서 뽑고 si 파라미터를 무시한다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://youtu.be/dQw4w9WgXcQ?si=AbCdEf123"))
    }

    @Test
    fun `findVideoId는 shorts 경로를 지원한다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
    }

    @Test
    fun `findVideoId는 embed 경로를 지원한다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun `findVideoId는 live 경로를 지원한다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://www.youtube.com/live/dQw4w9WgXcQ"))
    }

    @Test
    fun `findVideoId는 m과 music 서브도메인을 지원한다`() {
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YoutubeVideoUrl.findVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `findVideoId는 playlist URL이면 null이다`() {
        assertNull(YoutubeVideoUrl.findVideoId("https://www.youtube.com/playlist?list=PLabc"))
    }

    @Test
    fun `findVideoId는 handle URL이면 null이다`() {
        assertNull(YoutubeVideoUrl.findVideoId("https://www.youtube.com/@handle"))
    }

    @Test
    fun `findVideoId는 11자가 아니면 null이다`() {
        assertNull(YoutubeVideoUrl.findVideoId("https://www.youtube.com/watch?v=short"))
    }

    @ParameterizedTest
    @CsvSource(
        "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg, true",
        "https://I9.YTIMG.com/vi/dQw4w9WgXcQ/maxresdefault.jpg?v=1, true",
        "https://notytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg, false",
        "https://i.ytimg.com.example.com/a.jpg, false",
        "https://example.com/?u=https://i.ytimg.com/vi/a.jpg, false",
        "주소 아님, false",
    )
    fun `isThumbnail은 유튜브 그림 서버의 주소만 true다`(url: String, expected: Boolean) {
        assertEquals(expected, YoutubeVideoUrl.isThumbnail(url))
    }
}
