package com.example.linksphere.global.ratelimit

import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * 인터넷 주소로 횟수를 셀 때 쓰는 키. IPv6은 집이나 휴대폰 하나가 주소를 한 묶음으로 받고 기기가 뒤 64비트를 스스로 바꾸므로,
 * 앞 64비트가 같으면 한 사람으로 센다(2026-12-29 사용자 결정, docs/TRAFFIC-MANAGEMENT.md §6). IPv4는 주소 전체로 센다.
 *
 * 횟수를 세는 데만 쓴다 - 접속 기록과 알림 메일은 주소 전체를 남긴다. 키를 직접 이으면 IPBucketKeyUsageTest가 막는다.
 */
object IPBucketKey {
    private const val NETWORK_GROUP_COUNT = 4

    /** 주소를 모르면 null이다 - RateLimitService는 null을 세지 않고 통과시킨다. */
    fun resolve(prefix: String, clientIP: String?): String? = clientIP?.let { "$prefix:ip:${resolveUnit(it)}" }

    private fun resolveUnit(clientIP: String): String {
        if (':' !in clientIP) return clientIP

        val address =
            try {
                // []로 감싸면 IPv6 주소로만 읽는다. 감싸지 않으면 읽을 수 없는 값을 도메인으로 보고 DNS에 묻는다(JDK 17 InetAddress.getAllByName)
                InetAddress.getByName("[$clientIP]")
            } catch (_: UnknownHostException) {
                // 읽을 수 없는 헤더 때문에 로그인이나 가입이 막히지 않게 받은 그대로 센다
                return clientIP
            }

        // "::ffff:203.0.113.1"처럼 IPv6 모양으로 적힌 IPv4는 JDK가 IPv4로 바꿔 준다
        if (address !is Inet6Address) return address.hostAddress

        return address.hostAddress.split(":").take(NETWORK_GROUP_COUNT).joinToString(":") + "::/64"
    }
}
