package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberRole
import jakarta.servlet.FilterChain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import java.util.UUID

/**
 * X-Access-Token 우선 읽기(CloudFront OAC 전환, docs/plans/2026-09-28-auth-hardening.md
 * Phase 7)를 검증한다. resolveToken은 private, doFilterInternal은 protected라
 * OncePerRequestFilter의 public doFilter를 통해 간접 검증한다.
 */
@ExtendWith(MockitoExtension::class)
class SessionAuthenticationFilterTest {

    @Mock private lateinit var memberSessionService: MemberSessionService

    @InjectMocks private lateinit var filter: SessionAuthenticationFilter

    private val filterChain: FilterChain = FilterChain { _, _ -> }

    @AfterEach
    fun clearContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `X-Access-Token과 Authorization이 둘 다 있으면 X-Access-Token 값으로 조회한다`() {
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "token-from-custom-header")
        request.addHeader("Authorization", "Bearer token-from-authorization-header")
        `when`(memberSessionService.checkAccessToken("token-from-custom-header"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verify(memberSessionService).checkAccessToken("token-from-custom-header")
    }

    @Test
    fun `X-Access-Token이 없으면 Authorization Bearer로 폴백한다`() {
        val request = MockHttpServletRequest()
        request.addHeader("Authorization", "Bearer token-from-authorization-header")
        `when`(memberSessionService.checkAccessToken("token-from-authorization-header"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verify(memberSessionService).checkAccessToken("token-from-authorization-header")
    }

    @Test
    fun `X-Access-Token이 빈 문자열이면 무시하고 Authorization으로 폴백한다`() {
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "")
        request.addHeader("Authorization", "Bearer token-from-authorization-header")
        `when`(memberSessionService.checkAccessToken("token-from-authorization-header"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verify(memberSessionService).checkAccessToken("token-from-authorization-header")
    }

    @Test
    fun `X-Access-Token이 유효하지 않아도 Authorization으로 폴백하지 않는다`() {
        // 우선순위의 보안 의미를 고정한다 - X-Access-Token이 있으면 그 값만으로
        // 판정하고, 틀렸다고 해서 다른 헤더로 조용히 넘어가지 않는다.
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "wrong-token")
        request.addHeader("Authorization", "Bearer token-from-authorization-header")
        `when`(memberSessionService.checkAccessToken("wrong-token"))
            .thenReturn(AccessTokenCheck.Invalid)

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verify(memberSessionService).checkAccessToken("wrong-token")
        verify(memberSessionService, never()).checkAccessToken("token-from-authorization-header")
        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `둘 다 없으면 세션 조회를 하지 않고 인증 없이 통과시킨다`() {
        val request = MockHttpServletRequest()

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verifyNoInteractions(memberSessionService)
        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `Authorization에 Bearer 접두어가 없으면(SigV4 서명 등) 무시한다`() {
        // CloudFront OAC가 Authorization을 자신의 SigV4 서명(AWS4-HMAC-SHA256 ...)으로
        // 덮어쓴 경우를 흉내낸다 - Bearer로 시작하지 않으므로 토큰으로 취급하면 안 된다.
        val request = MockHttpServletRequest()
        request.addHeader("Authorization", "AWS4-HMAC-SHA256 Credential=...")

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        verifyNoInteractions(memberSessionService)
        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `유효한 토큰이면 SecurityContext에 memberId로 인증을 채운다`() {
        val memberId = UUID.randomUUID()
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "valid-token")
        `when`(memberSessionService.checkAccessToken("valid-token"))
            .thenReturn(AccessTokenCheck.Valid(memberId, UUID.randomUUID(), MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        assertEquals(memberId.toString(), SecurityContextHolder.getContext().authentication!!.principal)
    }

    @Test
    fun `유효한 토큰이면 SecurityContext의 details에 familyId를 채운다`() {
        // FcmTokenController가 SecurityUtils.getSessionFamilyId()로 꺼내 쓰는 값이다.
        val familyId = UUID.randomUUID()
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "valid-token")
        `when`(memberSessionService.checkAccessToken("valid-token"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), familyId, MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        assertEquals(familyId, SecurityContextHolder.getContext().authentication!!.details)
    }

    // 컨트롤러 @PreAuthorize("hasAuthority(...)")가 이 권한 목록으로 판정한다(MemberRole.permissions)
    @Test
    fun `유효한 토큰이면 회원 역할의 권한을 authorities로 싣는다 - USER는 계정 권한 4종과 신고, DEMO는 없음`() {
        val request = MockHttpServletRequest()
        request.addHeader("X-Access-Token", "user-token")
        `when`(memberSessionService.checkAccessToken("user-token"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.USER))

        filter.doFilter(request, MockHttpServletResponse(), filterChain)

        assertEquals(
            setOf("ACCOUNT_PROFILE_UPDATE", "ACCOUNT_PASSWORD_CHANGE", "ACCOUNT_DELETE", "SESSION_LOGOUT_ALL", "REPORT_CREATE"),
            SecurityContextHolder.getContext().authentication!!.authorities.map { it.authority }.toSet(),
        )

        SecurityContextHolder.clearContext()
        val demoRequest = MockHttpServletRequest()
        demoRequest.addHeader("X-Access-Token", "demo-token")
        `when`(memberSessionService.checkAccessToken("demo-token"))
            .thenReturn(AccessTokenCheck.Valid(UUID.randomUUID(), UUID.randomUUID(), MemberRole.DEMO))

        filter.doFilter(demoRequest, MockHttpServletResponse(), filterChain)

        assertEquals(emptySet<String>(), SecurityContextHolder.getContext().authentication!!.authorities.map { it.authority }.toSet())
    }
}
