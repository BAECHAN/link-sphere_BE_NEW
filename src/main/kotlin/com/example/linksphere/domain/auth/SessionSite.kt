package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberRole
import java.time.Duration

/**
 * 로그인한 사이트. 로그인이 얼마나 가는지와 누가 쓸 수 있는지를 정한다. DB의 member_sessions_site_check와 값이 같아야 한다.
 *
 * @property refreshValidity 갱신할 때마다 그때부터 다시 이만큼 간다. 이 시간 동안 갱신하지 않으면 로그인이 끝난다.
 * @property maxLifetime 계속 갱신해도 로그인한 때부터 이 시간을 넘기지 않는다. 훔친 refresh를 끝없이 쓰지 못하게 막는 상한이다.
 * @property requiredRole 있으면 회원의 역할이 이것일 때만 로그인이 살아 있다.
 */
enum class SessionSite(
    val accessValidity: Duration,
    val refreshValidity: Duration,
    val maxLifetime: Duration,
    val requiredRole: MemberRole?,
) {
    MEMBER(Duration.ofHours(1), Duration.ofDays(7), maxLifetime = Duration.ofDays(30), requiredRole = null),

    // 화면은 30분 동안 쓰지 않으면 로그아웃한다. 서버를 5분 길게 둬서 30분이 안 됐는데 끊기는 일을 막는다.
    ADMIN(Duration.ofMinutes(5), Duration.ofMinutes(35), maxLifetime = Duration.ofHours(8), requiredRole = MemberRole.ADMIN),
}
