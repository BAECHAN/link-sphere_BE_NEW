package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.notification.NotificationType

/**
 * 신고를 처리한 결과. 서버가 처리할 때의 상태로 정한다. DB의 content_reports_resolution_check와 값이 같아야 한다(DBCatalogRulesIntegrationTest).
 *
 * @property notificationType 신고한 회원에게 보낼 알림의 종류
 */
enum class ReportResolution(val notificationType: NotificationType) {
    HIDDEN(NotificationType.REPORT_HIDDEN), // 숨겼다
    DELETED(NotificationType.REPORT_DELETED), // 완전히 지웠다
    NO_VIOLATION(NotificationType.REPORT_NO_VIOLATION), // 문제없다고 보고 그대로 두었다
    ALREADY_GONE(NotificationType.REPORT_ALREADY_GONE), // 처리할 때 이미 지워져 있었다
}
