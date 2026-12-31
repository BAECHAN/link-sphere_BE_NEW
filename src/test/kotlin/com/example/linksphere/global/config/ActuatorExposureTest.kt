package com.example.linksphere.global.config

import com.example.linksphere.domain.auth.AccessTokenCheck
import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.domain.category.CategoryController
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration
import org.springframework.boot.health.autoconfigure.registry.HealthContributorRegistryAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.actuate.endpoint.web.WebMvcHealthEndpointExtensionAutoConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/**
 * 서버 상태를 보는 주소(Actuator) 가운데 헬스 체크만 열려 있는지 실제 SecurityConfig와 application.yml로 본다. @WebMvcTest는 Actuator를
 * 띄우지 않으므로 필요한 자동 설정을 직접 더한다. DB 연결 확인까지 도는 헬스 체크는 운영 경로 검사(scripts/serving-path-experiment)가 본다.
 */
@WebMvcTest(controllers = [CategoryController::class])
@Import(SecurityConfig::class, CustomAuthenticationEntryPoint::class, CustomAccessDeniedHandler::class)
@ImportAutoConfiguration(
    EndpointAutoConfiguration::class,
    WebEndpointAutoConfiguration::class,
    ManagementContextAutoConfiguration::class,
    HealthContributorRegistryAutoConfiguration::class,
    HealthEndpointAutoConfiguration::class,
    WebMvcHealthEndpointExtensionAutoConfiguration::class,
)
class ActuatorExposureTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var categoryService: CategoryService

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    // 업타임 검사와 워밍 핑이 로그인 없이 부른다
    @Test
    fun `헬스 체크는 로그인 없이 상태만 답한다`() {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk)
            .andExpect(content().json("""{"status":"UP"}""", JsonCompareMode.STRICT))
    }

    // env와 info는 지금 꺼져 있다. 나중에 켜도 접근 규칙을 정하기 전에는 로그인 없이 열리지 않아야 한다
    @ParameterizedTest
    @ValueSource(strings = ["/actuator", "/actuator/env", "/actuator/info", "/actuator/health/db"])
    fun `헬스 체크가 아니면 로그인 없이 열리지 않는다`(path: String) {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized)
    }

    @Test
    fun `안내 목록은 로그인해도 없다`() {
        `when`(memberSessionService.checkAccessToken("token"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.USER))

        mockMvc.perform(get("/actuator").header("X-Access-Token", "token")).andExpect(status().isNotFound)
    }
}
