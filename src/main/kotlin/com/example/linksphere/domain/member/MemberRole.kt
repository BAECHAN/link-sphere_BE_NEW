package com.example.linksphere.domain.member

/**
 * members.role 값. 역할마다 가진 권한(permissions)과, 비밀번호를 공개한 공유 계정인지(sharedCredentials)를 정한다
 * (docs/BE-ARCHITECTURE.md "역할·권한"). enum에 없는 값이 DB에 있으면 그 회원을 불러올 때 변환에서 실패하므로, 역할을
 * 더할 때는 새 번호의 SQL(src/main/resources/db/migration)로 CHECK 제약(members_role_check)을 넓히고 여기에 한 줄을 더한다.
 * 둘의 값이 다르면 DBCatalogRulesIntegrationTest가 실패한다.
 */
enum class MemberRole(val permissions: Set<Permission>, val sharedCredentials: Boolean) {
    USER(
        setOf(
            Permission.ACCOUNT_PROFILE_UPDATE,
            Permission.ACCOUNT_PASSWORD_CHANGE,
            Permission.ACCOUNT_DELETE,
            Permission.SESSION_LOGOUT_ALL,
            Permission.REPORT_CREATE,
        ),
        sharedCredentials = false,
    ),

    // README에 비밀번호를 공개하는 포트폴리오 데모 계정. 글·댓글은 쓸 수 있지만 계정 설정을 바꾸거나 신고하지 못한다. 비밀번호가
    // 공개라 로그인 실패로 이메일을 잠그지 않고(AuthService.login) 재설정 메일도 보내지 않는다(PasswordResetService).
    DEMO(emptySet(), sharedCredentials = true),

    // 관리자 페이지를 쓰는 회원. 화면이나 API로는 줄 수 없고 운영 DB에서 SQL로만 준다 - 관리자 계정 하나가 뚫려도 관리자가
    // 늘어나지 않게 하려는 것이다.
    ADMIN(
        USER.permissions +
            setOf(
                Permission.ADMIN_POST_VIEW,
                Permission.ADMIN_AI_ANALYSIS_RETRY,
                Permission.ADMIN_FEED_VIEW,
                Permission.ADMIN_FEED_MANAGE,
                Permission.ADMIN_REPORT_VIEW,
                Permission.ADMIN_REPORT_MANAGE,
            ),
        sharedCredentials = false,
    ),
}
