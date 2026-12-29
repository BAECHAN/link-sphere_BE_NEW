package com.example.linksphere.global.ratelimit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class IPBucketKeyTest {

    @Test
    fun `IPv4는 주소 전체로 센다`() {
        assertEquals("signup:ip:203.0.113.1", IPBucketKey.resolve("signup", "203.0.113.1"))
    }

    // 뒤 64비트가 다른 주소, 줄여 쓴 표기, 풀어 쓴 표기, 대문자 표기가 모두 한 사람이다
    @ParameterizedTest
    @ValueSource(
        strings = [
            "2001:db8:1:2::1",
            "2001:db8:1:2:ffff:ffff:ffff:ffff",
            "2001:0db8:0001:0002:0000:0000:0000:0001",
            "2001:DB8:1:2:aaaa:bbbb:cccc:dddd",
        ],
    )
    fun `IPv6은 앞 64비트가 같으면 한 사람으로 센다`(clientIP: String) {
        assertEquals("signup:ip:2001:db8:1:2::/64", IPBucketKey.resolve("signup", clientIP))
    }

    @Test
    fun `IPv6은 앞 64비트가 다르면 따로 센다`() {
        assertNotEquals(IPBucketKey.resolve("signup", "2001:db8:1:2::1"), IPBucketKey.resolve("signup", "2001:db8:1:3::1"))
    }

    // 묶으면 IPv4 사용자 전체가 한 사람이 된다
    @Test
    fun `IPv6 모양으로 적힌 IPv4는 IPv4와 같은 사람으로 센다`() {
        assertEquals("signup:ip:203.0.113.1", IPBucketKey.resolve("signup", "::ffff:203.0.113.1"))
    }

    @Test
    fun `주소를 모르면 키가 없다`() {
        assertNull(IPBucketKey.resolve("signup", null))
    }

    @ParameterizedTest
    @ValueSource(strings = ["unknown", "not:an:address", "2001:db8:::1", ""])
    fun `읽을 수 없는 값은 받은 그대로 센다`(clientIP: String) {
        assertEquals("signup:ip:$clientIP", IPBucketKey.resolve("signup", clientIP))
    }
}
