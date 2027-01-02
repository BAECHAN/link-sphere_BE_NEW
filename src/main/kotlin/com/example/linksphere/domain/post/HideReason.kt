package com.example.linksphere.domain.post

/**
 * 운영자가 글이나 댓글을 숨긴 이유(docs/CONTENT-MODERATION.md). 글과 댓글이 같은 값을 쓴다. 화면에 보이는 이름은 회원·관리자 사이트가 정한다.
 * 값을 더할 때는 새 번호의 SQL로 CHECK 제약 넷(posts_hidden_reason_check, comments_hidden_reason_check, content_hides_reason_check,
 * notifications_hide_reason_check)도 넓힌다. 값이 다르면 DBCatalogRulesIntegrationTest가 실패한다.
 */
enum class HideReason {
    SPAM, // 광고·도배
    ABUSE, // 욕설·괴롭힘·혐오
    SEXUAL, // 음란물
    PRIVACY, // 개인정보 노출
    FRAUD, // 사기·불법 정보
    SELF_HARM, // 자살·자해
    RIGHTS, // 권리를 침해했다는 요청
}
