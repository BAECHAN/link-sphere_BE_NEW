package com.example.linksphere.global.config

import jakarta.servlet.DispatcherType
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.web.filter.ForwardedHeaderFilter

/**
 * CloudFront와 Lambda가 붙인 `X-Forwarded-*`를 요청의 주소·보안 여부에 반영한다(HSTS가 이 값으로 정해진다, SecurityConfig).
 *
 * Boot의 설정(`server.request.header.forwarded.strategy: framework`) 대신 직접 등록하는 것은 임시 우회다. Spring Framework 7.1의 필터는
 * 서버 주소(`getLocalAddr`)도 읽는데, serverless-java-container 3.0.6은 이 값을 null로 준다. 그대로 두면 Lambda에서 모든 API가 빈 400이
 * 된다(https://github.com/aws/serverless-java-container/issues/1733). Boot가 만드는 필터에는 요청을 감쌀 자리가 없다.
 *
 * 라이브러리가 고쳐지면 이 파일을 지우고 위 설정으로 돌아간다.
 */
@Configuration
class ForwardedHeaderConfig {

    @Bean
    fun forwardedHeaderFilter() = FilterRegistrationBean<ForwardedHeaderFilter>(LocalAddressDefaultingFilter()).apply {
        order = Ordered.HIGHEST_PRECEDENCE
        setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR)
    }

    // false: 앞단이 붙이는 X-Forwarded-*만 읽고, 표준 헤더 Forwarded는 읽지 않는다
    private class LocalAddressDefaultingFilter : ForwardedHeaderFilter(false) {
        override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, filterChain: FilterChain) {
            val addressed = if (request.localAddr != null) request else UnspecifiedLocalAddressRequest(request)

            super.doFilterInternal(addressed, response, filterChain)
        }
    }

    private class UnspecifiedLocalAddressRequest(request: HttpServletRequest) : HttpServletRequestWrapper(request) {
        override fun getLocalAddr() = "0.0.0.0"
    }
}
