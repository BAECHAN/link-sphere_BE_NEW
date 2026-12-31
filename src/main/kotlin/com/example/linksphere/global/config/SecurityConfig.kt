package com.example.linksphere.global.config

import com.example.linksphere.global.config.security.CustomAccessDeniedHandler
import com.example.linksphere.global.config.security.CustomAuthenticationEntryPoint
import com.example.linksphere.global.config.security.RequestAuthenticationFilter
import org.springframework.boot.context.properties.bind.Bindable
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.http.HttpMethod
import org.springframework.security.authorization.AuthorizationDecision
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
// 컨트롤러의 @PreAuthorize(역할 권한 검사, MemberRole)를 켠다. 거절은 GlobalExceptionHandler가 403 ACCESS_DENIED로 바꾼다.
@EnableMethodSecurity
class SecurityConfig(
    private val requestAuthenticationFilter: RequestAuthenticationFilter,
    private val customAuthenticationEntryPoint: CustomAuthenticationEntryPoint,
    private val customAccessDeniedHandler: CustomAccessDeniedHandler,
    private val environment: Environment,
) {

    @Bean
    fun passwordEncoder(): org.springframework.security.crypto.password.PasswordEncoder = org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()

    @Bean
    fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .cors { it.configurationSource(corsConfigurationSource()) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it.requestMatchers(
                    "/auth/signup",
                    "/auth/login",
                    "/auth/refresh",
                    "/auth/logout",
                    "/auth/admin/login",
                    "/auth/admin/login/passkey",
                    "/auth/admin/login/passkey/registration",
                    "/auth/admin/login/recovery",
                    "/auth/admin/refresh",
                    "/auth/admin/logout",
                    "/auth/email-availability",
                    "/auth/account/nickname-availability", // 가입 화면(비로그인)도 조회 가능 - 마이페이지와 겸용
                    "/auth/password-reset/request",
                    "/auth/password-reset/confirm",
                    "/auth/email-verification/request", // 로그인 여부와 무관하게 이메일만으로 재발송 가능
                    "/auth/email-verification/confirm",
                    "/common/**",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/error",
                    "/actuator/health", // 업타임 검사와 워밍 핑이 부른다
                )
                    .permitAll()
                // 메신저 미리보기 봇이 받는 글의 OG HTML - 봇은 토큰을 보내지 않고, 응답은 보는 사람과 상관없이 항상 비로그인 기준이라
                // 아래 공개 조회처럼 만료 토큰을 가려 401을 줄 까닭이 없다(PostOGService)
                it.requestMatchers(HttpMethod.GET, "/og/post/*").permitAll()
                // 누가 보느냐에 따라 응답이 달라지는 공개 조회 - 토큰 없이 오면 비로그인으로 허용하되, 토큰을 냈는데
                // 만료·무효면(RequestAuthenticationFilter 구현이 exception 속성을 남김) 거부해 진입점이 401을 쓰게 한다.
                // permitAll이면 만료 토큰이 조용히 비로그인으로 처리돼 FE가 갱신하지 못하고, 본인 비공개 글이 빠진
                // 200을 그대로 그린다(docs/plans/2026-10-20-public-get-expired-token-401.md). 만료 토큰을 일부러
                // 받는 /auth/refresh(위 목록)에는 걸지 않는다.
                it.requestMatchers(
                    HttpMethod.GET,
                    "/post",
                    "/post/*",
                    "/post/*/comment",
                )
                    .access { _, context -> AuthorizationDecision(context.request.getAttribute("exception") == null) }
                // 상세 화면이 뜰 때 FE가 보내는 조회 기록 - 비로그인 조회도 세고, 규칙은 위 공개 조회와 같다
                it.requestMatchers(HttpMethod.POST, "/post/*/view")
                    .access { _, context -> AuthorizationDecision(context.request.getAttribute("exception") == null) }
                it.anyRequest().authenticated()
            }
            .exceptionHandling {
                it.authenticationEntryPoint(customAuthenticationEntryPoint)
                it.accessDeniedHandler(customAccessDeniedHandler)
            }
            .headers { headers ->
                // HSTS 자체는 Spring Security 기본 헤더에 이미 포함되지만 요청이 isSecure()일
                // 때만 실린다 - Lambda에서는 CloudFront가 붙이는 X-Forwarded-For로 ForwardedHeaderFilter
                // (ForwardedHeaderConfig)가 돌고, serverless-java-container의 scheme 기본값이
                // https라 보안 연결로 읽힌다(LambdaHandler.kt 참고). Referrer-Policy는 기본 헤더가 아니라 명시가 필요하다.
                headers.httpStrictTransportSecurity {
                    it.maxAgeInSeconds(31536000).includeSubDomains(true)
                }
                headers.referrerPolicy {
                    it.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)
                }
            }
            .addFilterBefore(
                requestAuthenticationFilter,
                UsernamePasswordAuthenticationFilter::class.java,
            )

        return http.build()
    }

    /**
     * 회원 API와 관리자 API가 받을 사이트를 나눈다. 먼저 등록한 경로가 먼저 맞으므로 관리자 경로를 앞에 둔다. 여기서는 어느
     * 사이트의 화면에서 부를 수 있는지만 정한다. 누가 부를 수 있는지는 위 filterChain과 컨트롤러의 @PreAuthorize가 정한다.
     */
    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val memberSites =
            Binder.get(environment)
                .bind("app.cors.allowed-origins", Bindable.listOf(String::class.java))
                .orElse(null)
                .orEmpty()
        val adminCORS = createCORSConfiguration(listOf(environment.getRequiredProperty("app.admin.url")))
        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/auth/admin/**", adminCORS)
        source.registerCorsConfiguration("/admin/**", adminCORS)
        source.registerCorsConfiguration("/**", createCORSConfiguration(memberSites))
        return source
    }

    private fun createCORSConfiguration(allowedOrigins: List<String>) = CorsConfiguration().apply {
        allowedOriginPatterns = allowedOrigins
        allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        allowedHeaders = listOf("*")
        allowCredentials = true
    }
}
