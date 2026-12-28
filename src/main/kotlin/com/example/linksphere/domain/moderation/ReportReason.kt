package com.example.linksphere.domain.moderation

/**
 * 회원이 글이나 댓글을 신고하는 이유. 숨기는 이유(HideReason)에 불법촬영물과 기타를 더한 것이다 - 불법촬영물은 숨기지 않고 완전히 지운다.
 * 관리자 화면에서 먼저 보이는 순서는 ContentReportRepository가 정한다. DB의 content_reports_reason_check와 값이 같아야 한다
 * (DBCatalogRulesIntegrationTest).
 *
 * @property detailRequired 이유만으로는 무엇이 문제인지 알 수 없어 설명을 꼭 받는지
 */
enum class ReportReason(val detailRequired: Boolean = false) {
    SPAM, // 광고·도배
    ABUSE, // 욕설·괴롭힘·혐오
    SEXUAL, // 음란물
    NONCONSENSUAL_IMAGE, // 불법촬영물
    PRIVACY, // 개인정보 노출
    FRAUD, // 사기·불법 정보
    SELF_HARM, // 자살·자해
    RIGHTS(detailRequired = true), // 내 권리 침해
    OTHER(detailRequired = true), // 기타
}
