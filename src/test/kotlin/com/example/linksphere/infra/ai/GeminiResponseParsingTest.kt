package com.example.linksphere.infra.ai

import com.example.linksphere.infra.ai.dto.Candidate
import com.example.linksphere.infra.ai.dto.Content
import com.example.linksphere.infra.ai.dto.GeminiResponse
import com.example.linksphere.infra.ai.dto.Part
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class GeminiResponseParsingTest {

    private val geminiService = GeminiService(apiKey = "test-key", models = listOf("test-model"), baseUrl = "http://localhost")

    private fun geminiResponse(text: String) = GeminiResponse(
        candidates = listOf(Candidate(content = Content(parts = listOf(Part(text = text))), finishReason = "STOP", index = 0)),
    )

    @Test
    fun `parseResponse reads all four fields`() {
        val text =
            """
            {
              "title": "리액트 19 신기능 정리",
              "description": "리액트 19의 주요 변경사항을 정리한 글입니다.",
              "summary": "리액트 19의 새로운 기능을 소개합니다.",
              "tags": ["React", "프론트엔드", "JavaScript"]
            }
            """.trimIndent()

        val result = geminiService.parseResponse(geminiResponse(text))

        assertEquals("리액트 19 신기능 정리", result.title)
        assertEquals("리액트 19의 주요 변경사항을 정리한 글입니다.", result.description)
        assertEquals("리액트 19의 새로운 기능을 소개합니다.", result.summary)
        assertEquals(listOf("React", "프론트엔드", "JavaScript"), result.tags)
    }

    @Test
    fun `parseResponse treats blank title and description as absent`() {
        val text = """{"title":"","description":" ","summary":"요약 내용입니다.","tags":["태그1","태그2"]}"""

        val result = geminiService.parseResponse(geminiResponse(text))

        assertNull(result.title)
        assertNull(result.description)
        assertEquals("요약 내용입니다.", result.summary)
        assertEquals(listOf("태그1", "태그2"), result.tags)
    }

    @Test
    fun `parseResponse rejects plain text instead of saving it as a summary`() {
        val text = "이것은 JSON이 아닌 평문 응답입니다."

        assertThrows(IllegalStateException::class.java) { geminiService.parseResponse(geminiResponse(text)) }
    }

    @Test
    fun `parseResponse rejects JSON that is not an object`() {
        assertThrows(IllegalStateException::class.java) { geminiService.parseResponse(geminiResponse("""["요약"]""")) }
    }

    @Test
    fun `parseResponse keeps code characters and line breaks in the summary as they are`() {
        val text = """{"title":"","description":"","summary":"List<String>은 a && b를 씁니다.\n다음 줄","tags":[]}"""

        assertEquals("List<String>은 a && b를 씁니다.\n다음 줄", geminiService.parseResponse(geminiResponse(text)).summary)
    }

    @Test
    fun `parseResponse discards a title that exceeds the length safety net`() {
        val text = """{"title":"${"가".repeat(130)}","description":"","summary":"요약입니다.","tags":["태그1"]}"""

        val result = geminiService.parseResponse(geminiResponse(text))

        assertNull(result.title)
        assertEquals("요약입니다.", result.summary)
    }

    @Test
    fun `parseResponse discards a summary over 3000 characters but keeps the rest`() {
        fun parse(length: Int) = geminiService.parseResponse(geminiResponse("""{"title":"","description":"","summary":"${"가".repeat(length)}","tags":["태그1"]}"""))

        assertEquals(3_000, parse(3_000).summary?.length)
        assertNull(parse(3_001).summary)
        assertEquals(listOf("태그1"), parse(3_001).tags)
    }

    @Test
    fun `parseResponse strips hash marks, drops long tags and keeps at most five`() {
        val text = """{"title":"","description":"","summary":"요약","tags":["#React","${"긴".repeat(21)}"," ","a","b","c","d","e"]}"""

        assertEquals(listOf("React", "a", "b", "c", "d"), geminiService.parseResponse(geminiResponse(text)).tags)
    }

    @Test
    fun `parseResponse keeps tags when summary is left blank`() {
        // 2026-09-06 04:30 프로덕션에서 온 답과 같은 내용 - 본문이 사실상 없는 YouTube 링크에
        // 대해 모델이 요약만 비우고 태그는 채워서 돌려준 케이스(당시에는 라벨 형식이었다).
        val text = """{"title":"","description":"","summary":"","tags":["AI","학습","미래 교육","자기계발"]}"""

        val result = geminiService.parseResponse(geminiResponse(text))

        assertNull(result.summary)
        assertEquals(listOf("AI", "학습", "미래 교육", "자기계발"), result.tags)
    }
}
