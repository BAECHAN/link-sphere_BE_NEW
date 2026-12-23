package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.infra.ai.GeminiFailure

/**
 * posts.ai_status가 그렇게 된 이유. 값을 더할 때는 새 번호의 SQL로 CHECK 제약 둘(posts_ai_status_reason_check,
 * post_ai_analysis_logs_reason_check)도 넓힌다. 값이 다르면 DBCatalogRulesIntegrationTest가 실패한다.
 */
enum class AIStatusReason {
    // 본문을 읽지 못했다
    SITE_BLOCKED,
    SITE_TIMEOUT,
    PAGE_NOT_FOUND,
    SITE_ERROR,
    CONTENT_TOO_SHORT,

    // AI가 답했지만 요약은 비워 두었다. 예전 요약이 있던 글이면 그 요약이 남아 있다
    SUMMARY_EMPTY,

    // AI의 답을 받지 못했거나 쓸 수 없었다
    AI_QUOTA_EXCEEDED,
    AI_REFUSED,
    AI_TRUNCATED,
    AI_ERROR,
    ;

    companion object {
        fun from(failure: PageContentFailure): AIStatusReason = when (failure) {
            PageContentFailure.SITE_BLOCKED -> SITE_BLOCKED
            PageContentFailure.SITE_TIMEOUT -> SITE_TIMEOUT
            PageContentFailure.PAGE_NOT_FOUND -> PAGE_NOT_FOUND
            PageContentFailure.SITE_ERROR -> SITE_ERROR
            PageContentFailure.CONTENT_TOO_SHORT -> CONTENT_TOO_SHORT
        }

        fun from(failure: GeminiFailure): AIStatusReason = when (failure) {
            GeminiFailure.QUOTA_EXCEEDED -> AI_QUOTA_EXCEEDED
            GeminiFailure.REFUSED -> AI_REFUSED
            GeminiFailure.TRUNCATED -> AI_TRUNCATED
            GeminiFailure.OTHER -> AI_ERROR
        }
    }
}
