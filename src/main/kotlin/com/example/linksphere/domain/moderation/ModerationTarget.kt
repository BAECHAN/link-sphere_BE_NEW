package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminActionTarget

/**
 * 신고하고 숨길 수 있는 것. DB의 content_hides_target_type_check, content_reports_target_type_check와 값이 같아야 한다
 * (DBCatalogRulesIntegrationTest).
 *
 * @property adminActionTarget 관리자 기록(admin_actions)에 남길 종류
 */
enum class ModerationTarget(val adminActionTarget: AdminActionTarget) {
    POST(AdminActionTarget.POST),
    COMMENT(AdminActionTarget.COMMENT),
}
