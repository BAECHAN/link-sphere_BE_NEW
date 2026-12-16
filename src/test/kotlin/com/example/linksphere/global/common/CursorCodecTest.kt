package com.example.linksphere.global.common

import com.example.linksphere.global.exception.InvalidInputException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.Base64
import java.util.UUID

class CursorCodecTest {

    private val time = Instant.parse("2026-11-05T12:34:56.123456Z")
    private val id = UUID.randomUUID()
    private val types = listOf(CursorKeyType.NUMBER, CursorKeyType.TIME, CursorKeyType.ID)

    private fun rawCursor(json: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())

    @Test
    fun `키와 상태를 값 그대로 왕복한다`() {
        val keys = listOf<Comparable<*>>(196067L, time, id)

        val state = CursorCodec.decode(CursorCodec.encode("RELEVANCE", keys, semantic = true, corrected = true), "RELEVANCE", types)

        assertEquals(keys, state.keys)
        assertEquals(true, state.semantic)
        assertEquals(true, state.corrected)
    }

    @Test
    fun `초가 0인 시각과 열람 없음 값도 왕복한다`() {
        val never = Instant.parse("1969-12-31T15:00:00Z")

        val state = CursorCodec.decode(CursorCodec.encode("VIEWED", listOf(never, id)), "VIEWED", listOf(CursorKeyType.TIME, CursorKeyType.ID))

        assertEquals(listOf<Comparable<*>>(never, id), state.keys)
        assertNull(state.semantic)
        assertNull(state.corrected)
    }

    // 시각 키가 시간대를 담지 않던 때의 값이다. 배포 때 목록을 열어 둔 탭이 이 값을 들고 있고, 못 읽으면 다시 눌러도 같은 값을 보낸다
    @Test
    fun `시간대 없는 옛 cursor의 시각은 서울 시각으로 읽는다`() {
        val old = rawCursor("""{"v":1,"sort":"LATEST","keys":["2026-11-05T12:34:56.123456","$id"]}""")

        val state = CursorCodec.decode(old, "LATEST", listOf(CursorKeyType.TIME, CursorKeyType.ID))

        assertEquals(listOf<Comparable<*>>(Instant.parse("2026-11-05T03:34:56.123456Z"), id), state.keys)
    }

    // 초가 0이면 초를 생략한 형태로 담겼다. 열람 기록이 없는 글의 값이기도 하다 - 이 순간이 달라지면 최근 본 순 목록이 일찍 끝난다
    @Test
    fun `옛 cursor의 열람 없음 값은 지금의 열람 없음 값과 같은 순간이다`() {
        val old = rawCursor("""{"v":1,"sort":"VIEWED","keys":["1970-01-01T00:00","$id"]}""")

        val state = CursorCodec.decode(old, "VIEWED", listOf(CursorKeyType.TIME, CursorKeyType.ID))

        assertEquals(Instant.parse("1969-12-31T15:00:00Z"), state.keys[0])
    }

    @Test
    fun `제목 키는 한글과 기호를 그대로 왕복하고 cursor는 URL에 안전한 글자만 쓴다`() {
        val title = "가나다 + /? & = \"따옴표\" 🙂"

        val cursor = CursorCodec.encode("TITLE", listOf(title, time, id))

        assertFalse(cursor.any { it in "+/=" })
        assertEquals(title, CursorCodec.decode(cursor, "TITLE", listOf(CursorKeyType.TEXT, CursorKeyType.TIME, CursorKeyType.ID)).keys[0])
    }

    @Test
    fun `정렬이 다른 cursor는 잘못된 입력이다`() {
        val cursor = CursorCodec.encode("LATEST", listOf(time, id))

        assertThrows(InvalidInputException::class.java) { CursorCodec.decode(cursor, "OLDEST", listOf(CursorKeyType.TIME, CursorKeyType.ID)) }
    }

    @Test
    fun `해석할 수 없는 cursor는 모두 잘못된 입력이다`() {
        val invalid =
            listOf(
                "!!! not base64 !!!",
                rawCursor("not json"),
                rawCursor("""{"v":1,"sort":"RELEVANCE"}"""),
                // 다른 버전, 키 개수 불일치
                rawCursor("""{"v":99,"sort":"RELEVANCE","keys":["10000","2026-11-05T12:00:00","$id"]}"""),
                rawCursor("""{"v":1,"sort":"RELEVANCE","keys":["10000"]}"""),
                // 키 타입 불일치
                rawCursor("""{"v":1,"sort":"RELEVANCE","keys":["abc","2026-11-05T12:00:00","$id"]}"""),
                rawCursor("""{"v":1,"sort":"RELEVANCE","keys":["84.5","2026-11-05T12:00:00","$id"]}"""),
                rawCursor("""{"v":1,"sort":"RELEVANCE","keys":["10000","어제","$id"]}"""),
                rawCursor("""{"v":1,"sort":"RELEVANCE","keys":["10000","2026-11-05T12:00:00","not-a-uuid"]}"""),
            )

        invalid.forEach { cursor ->
            assertThrows(InvalidInputException::class.java, { CursorCodec.decode(cursor, "RELEVANCE", types) }, cursor)
        }
    }

    // Postgres 문자열 인자는 NUL을 받지 못해 그대로 보내면 500이 된다
    @Test
    fun `제목 키에 NUL이 있으면 잘못된 입력이다`() {
        val cursor = rawCursor("""{"v":1,"sort":"TITLE","keys":["a\u0000b","2026-11-05T12:00:00","$id"]}""")

        assertThrows(InvalidInputException::class.java) {
            CursorCodec.decode(cursor, "TITLE", listOf(CursorKeyType.TEXT, CursorKeyType.TIME, CursorKeyType.ID))
        }
    }
}
