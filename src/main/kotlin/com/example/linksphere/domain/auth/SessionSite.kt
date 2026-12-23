package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberRole
import java.time.Duration

/**
 * 로그인한 사이트. 로그인이 얼마나 가는지와 누가 쓸 수 있는지를 정한다. DB의 member_sessions_site_check와 값이 같아야 한다.
 *
 * @property maxLifetime 있으면 갱신할 때마다 refresh를 [refreshValidity]만큼 다시 주되 로그인한 때부터 이 시간을 넘기지 않는다.
 *   없으면 갱신해도 로그인할 때 정한 만료 시각이 그대로다.
 * @property requiredRole 있으면 회원의 역할이 이것일 때만 로그인이 살아 있다.
 */
enum class SessionSite(
    val accessValidity: Duration,
    val refreshValidity: Duration,
    val maxLifetime: Duration?,
    val requiredRole: MemberRole?,
) {
    MEMBER(Duration.ofHours(1), Duration.ofDays(7), maxLifetime = null, requiredRole = null),

    // 화면은 30분 동안 쓰지 않으면 로그아웃한다. 서버를 5분 길게 둬서 30분이 안 됐는데 끊기는 일을 막는다.
    ADMIN(Duration.ofMinutes(5), Duration.ofMinutes(35), maxLifetime = Duration.ofHours(8), requiredRole = MemberRole.ADMIN),
}
