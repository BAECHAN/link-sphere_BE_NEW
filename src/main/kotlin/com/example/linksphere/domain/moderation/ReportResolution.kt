package com.example.linksphere.domain.moderation

/** 신고를 처리한 결과. 서버가 처리할 때의 상태로 정한다. DB의 content_reports_resolution_check와 값이 같아야 한다(DBCatalogRulesIntegrationTest). */
enum class ReportResolution {
    HIDDEN, // 숨겼다
    DELETED, // 완전히 지웠다
    NO_VIOLATION, // 문제없다고 보고 그대로 두었다
    ALREADY_GONE, // 처리할 때 이미 지워져 있었다
}
