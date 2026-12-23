package com.example.linksphere.global.config

import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.category.CategoryController
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * application.yml의 app.cors.allowed-origins를 실제 SecurityConfig로 읽어 판정한다. 화면과 API의 주소가 같아도 서버가 받는
 * Host는 Lambda 주소라 교차 출처로 판정된다. 목록에 없으면 로그인이 403 Invalid CORS request로 막힌다(2026-09-29에 겪음).
 */
@WebMvcTest(controllers = [CategoryController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
class CorsOriginTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var categoryService: CategoryService

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @ParameterizedTest
    @ValueSource(strings = ["https://linksphere.click", "https://www.linksphere.click", "https://admin.linksphere.click"])
    fun `우리 사이트 주소에서 온 로그인 요청을 쿠키와 함께 허용한다`(origin: String) {
        mockMvc.perform(loginPreflight(origin))
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["https://other.linksphere.click", "https://admin.linksphere.click.example.com", "http://admin.linksphere.click"])
    fun `목록에 없는 주소는 막는다`(origin: String) {
        mockMvc.perform(loginPreflight(origin)).andExpect(status().isForbidden)
    }

    private fun loginPreflight(origin: String) = options("/auth/login")
        .header("Origin", origin)
        .header("Access-Control-Request-Method", "POST")
        .header("Access-Control-Request-Headers", "content-type,x-amz-content-sha256")
}
