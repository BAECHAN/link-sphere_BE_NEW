package com.example.linksphere.global.config

import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.category.CategoryController
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultMatcher
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * application.yml의 app.cors.allowed-origins(회원 API)와 app.admin.url(관리자 API)을 실제 SecurityConfig로 읽어 판정한다. 화면과
 * API의 주소가 같아도 서버가 받는 Host는 Lambda 주소라 교차 출처로 판정된다. 허용되지 않으면 로그인이 403 Invalid CORS request로
 * 막힌다(2026-09-29에 겪음).
 */
@WebMvcTest(controllers = [CategoryController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class CorsOriginTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var categoryService: CategoryService

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @ParameterizedTest
    @ValueSource(strings = ["https://linksphere.click", "https://www.linksphere.click"])
    fun `회원 API는 회원 사이트에서 온 요청을 쿠키와 함께 허용한다`(origin: String) {
        expectAllowed("/auth/login", origin)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://admin.linksphere.click", "https://other.linksphere.click", "https://linksphere.click.example.com", "http://linksphere.click",
        ],
    )
    fun `회원 API는 관리자 사이트와 모르는 주소에서 온 요청을 막는다`(origin: String) {
        expectDenied("/auth/login", origin)
    }

    @ParameterizedTest
    @ValueSource(strings = ["/auth/admin/login", "/auth/admin/refresh", "/admin/post", "/admin/post/ai-analysis"])
    fun `관리자 API는 관리자 사이트에서 온 요청만 쿠키와 함께 허용한다`(path: String) {
        expectAllowed(path, ADMIN_SITE)

        listOf(
            "https://linksphere.click",
            "https://www.linksphere.click",
            "http://localhost:31120",
            "https://admin.linksphere.click.example.com",
            "http://admin.linksphere.click",
        ).forEach { expectDenied(path, it) }
    }

    // 사전 요청 없이 바로 오는 요청(단순 요청)도 컨트롤러에 닿기 전에 막는다
    @Test
    fun `허용하지 않은 사이트에서 온 실제 요청도 막는다`() {
        mockMvc.perform(post("/auth/admin/refresh").header("Origin", "https://linksphere.click")).andExpect(deniedByCORS())
        mockMvc.perform(post("/auth/refresh").header("Origin", ADMIN_SITE)).andExpect(deniedByCORS())

        mockMvc.perform(post("/auth/admin/refresh").header("Origin", ADMIN_SITE))
            .andExpect(header().string("Access-Control-Allow-Origin", ADMIN_SITE))
    }

    // 관리자 사이트는 회원 API 중 내 계정 조회를 쓴다. 브라우저는 같은 주소로 보내는 GET에 Origin을 싣지 않는다
    @Test
    fun `Origin이 없는 조회는 막지 않는다`() {
        mockMvc.perform(get("/auth/account")).andExpect(status().isUnauthorized)
    }

    @Nested
    @TestPropertySource(properties = ["app.admin.url=http://localhost:31120"])
    inner class LocalAdminSite {

        @Test
        fun `관리자 사이트 주소를 로컬로 바꾸면 그 주소만 관리자 API에 허용한다`() {
            expectAllowed("/auth/admin/login", "http://localhost:31120")
            expectDenied("/auth/admin/login", ADMIN_SITE)
            expectDenied("/auth/admin/login", "http://localhost:31119")
        }
    }

    private fun expectAllowed(path: String, origin: String) {
        mockMvc.perform(preflight(path, origin))
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
    }

    private fun expectDenied(path: String, origin: String) {
        mockMvc.perform(preflight(path, origin)).andExpect(deniedByCORS())
    }

    private fun deniedByCORS() = ResultMatcher { result ->
        status().isForbidden.match(result)
        content().string("Invalid CORS request").match(result)
    }

    private fun preflight(path: String, origin: String) = options(path)
        .header("Origin", origin)
        .header("Access-Control-Request-Method", "POST")
        .header("Access-Control-Request-Headers", "content-type,x-amz-content-sha256")

    companion object {
        private const val ADMIN_SITE = "https://admin.linksphere.click"
    }
}
