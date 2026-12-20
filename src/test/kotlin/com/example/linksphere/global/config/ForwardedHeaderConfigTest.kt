package com.example.linksphere.global.config

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

class ForwardedHeaderConfigTest {

    private val filter = requireNotNull(ForwardedHeaderConfig().forwardedHeaderFilter().filter)

    // serverless-java-container가 만드는 요청은 서버 주소가 null이다
    private class LambdaLikeRequest(request: HttpServletRequest) : HttpServletRequestWrapper(request) {
        override fun getLocalAddr(): String? = null
    }

    private fun forwardedRequest() = MockHttpServletRequest("GET", "/api/post").apply {
        scheme = "http"
        serverName = "internal"
        addHeader("X-Forwarded-For", "203.0.113.7")
        addHeader("X-Forwarded-Proto", "https")
        addHeader("X-Forwarded-Host", "linksphere.click")
    }

    private fun passThrough(request: HttpServletRequest): HttpServletRequest {
        val chain = MockFilterChain()
        val response = MockHttpServletResponse()

        filter.doFilter(request, response, chain)

        assertEquals(200, response.status)
        assertNotNull(chain.request, "요청이 다음 필터로 넘어가지 않았다")
        return chain.request as HttpServletRequest
    }

    @Test
    fun `서버 주소가 없는 요청도 막지 않고 앞단이 알려 준 주소를 적용한다`() {
        val seen = passThrough(LambdaLikeRequest(forwardedRequest()))

        assertTrue(seen.isSecure)
        assertEquals("linksphere.click", seen.serverName)
        assertEquals("203.0.113.7", seen.remoteAddr)
    }

    @Test
    fun `서버 주소가 있는 요청은 그 주소를 그대로 둔다`() {
        val seen = passThrough(forwardedRequest().apply { localAddr = "10.0.0.5" })

        assertTrue(seen.isSecure)
        assertEquals("10.0.0.5", seen.localAddr)
    }
}
