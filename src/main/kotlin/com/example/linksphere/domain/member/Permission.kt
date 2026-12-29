package com.example.linksphere.domain.member

/**
 * 역할(MemberRole)이 가질 수 있는 권한. SessionAuthenticationFilter가 요청마다 회원 역할의 권한을 Authentication에 싣고,
 * 컨트롤러의 `@PreAuthorize("hasAuthority('<이름>')")`가 검사한다(docs/BE-ARCHITECTURE.md "역할·권한").
 * 데모 계정이 하면 안 되는 일(계정 바꾸기, 신고)과 관리자 기능처럼 막을 역할이 있는 기능만 둔다 - 글·댓글·북마크는 넣지 않는다.
 *
 * @property adminSiteOnly 관리자 사이트에서 로그인했을 때만 실린다. 관리자 기능의 권한은 모두 true다.
 */
enum class Permission(val adminSiteOnly: Boolean = false) {
    ACCOUNT_PROFILE_UPDATE, // PATCH /auth/account
    ACCOUNT_PASSWORD_CHANGE, // PATCH /auth/account/password
    ACCOUNT_DELETE, // POST /auth/account/deletion
    SESSION_LOGOUT_ALL, // POST /auth/logout-all
    REPORT_CREATE, // POST /report
    ADMIN_POST_VIEW(adminSiteOnly = true), // GET /admin/post
    ADMIN_AI_ANALYSIS_RETRY(adminSiteOnly = true), // POST /admin/post/ai-analysis
    ADMIN_FEED_VIEW(adminSiteOnly = true), // GET /admin/feed
    ADMIN_FEED_MANAGE(adminSiteOnly = true), // /admin/feed 의 나머지(출처 확인·추가·수정·켜고 끄기·삭제, 봇의 관심사)
    ADMIN_REPORT_VIEW(adminSiteOnly = true), // GET /admin/report, /admin/report/count, /admin/appeal
    ADMIN_REPORT_MANAGE(adminSiteOnly = true), // 글과 댓글을 숨기기·되돌리기·완전히 지우기(/admin/post/{postId}, /admin/comment/{commentId}), POST /admin/report/dismissal, /admin/appeal/{hideId}/rejection
}
