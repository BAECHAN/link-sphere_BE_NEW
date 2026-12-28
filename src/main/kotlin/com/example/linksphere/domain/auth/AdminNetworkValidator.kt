package com.example.linksphere.domain.auth

import com.example.linksphere.global.exception.AdminNetworkNotAllowedException
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * 관리자 사이트에 허용한 인터넷 주소에서 온 요청인지 본다(docs/plans/2026-12-28-admin-passkey-login.md). 로그인의 모든 단계와 토큰
 * 갱신에서 부른다. 주소를 알 수 없거나 목록이 비었으면 막는다 - 운영 요청에는 CloudFront가 항상 주소를 싣는다(ClientIPResolver).
 */
@Component
class AdminNetworkValidator(
    private val adminAllowedNetworkRepository: AdminAllowedNetworkRepository,
    @Value("\${app.admin.network-restriction}") private val enabled: Boolean,
) {

    fun requireAllowed(clientIP: String?) {
        if (!enabled) {
            return
        }

        if (clientIP == null) {
            throw AdminNetworkNotAllowedException(null)
        }

        if (!adminAllowedNetworkRepository.containsIP(clientIP)) {
            throw AdminNetworkNotAllowedException(adminAllowedNetworkRepository.toNetwork(clientIP))
        }
    }
}
