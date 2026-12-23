package com.example.linksphere.domain.post

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 - AI 요약", description = "AI 요약이 없는 글의 상태 조회와 다시 분석 요청(관리자 전용)")
@RestController
@RequestMapping("/admin/post")
class PostAIAdminController(private val postAIAdminService: PostAIAdminService) {

    @Operation(
        summary = "AI 요약이 없는 글 조회",
        description = "분석에 실패했거나(FAILED), 읽을 본문이 없었거나(NONE), 1시간 넘게 끝나지 않았거나(STALLED), 처리 중인(PROCESSING) 글을 " +
            "최신 글부터 cursor·size 로 이어 읽는다. status 를 주면 그 상태만 준다. counts 는 status 와 상관없는 상태별 전체 수다. 다른 회원의 " +
            "비공개 글은 title 과 url 이 null 이다. 실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · 400 INVALID_INPUT(잘못된 cursor) · " +
            "400 INVALID_PATH_VARIABLE(모르는 status)",
    )
    @PreAuthorize("hasAuthority('ADMIN_AI_ANALYSIS_VIEW')")
    @GetMapping("/ai-status")
    fun getAIStatuses(
        @RequestParam(required = false) status: PostAIAdminStatus?,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
    ): ApiResponse<PostAIStatusPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "AI 요약 상태 조회 성공", postAIAdminService.getStatusesByCursor(userId, status, cursor, size))
    }

    @Operation(
        summary = "AI 분석 다시 요청",
        description = "고른 글(1~10개)의 링크를 다시 읽어 분석하도록 맡긴다. 분석은 응답 뒤에 이어진다. GET /admin/post 의 status 가 " +
            "FAILED·SUMMARY_MISSING·NOT_ANALYZED·UNREACHABLE·STALLED 인 글만 맡기고(requestedIds), 나머지와 없는 글은 건너뛴다(skippedIds). 실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · " +
            "400 INVALID_INPUT(postIds 가 비었거나 10개를 넘음)",
    )
    @PreAuthorize("hasAuthority('ADMIN_AI_ANALYSIS_RETRY')")
    @PostMapping("/ai-analysis")
    fun retryAIAnalysis(
        @Valid @RequestBody request: PostAIRetryRequest,
        authentication: Authentication,
    ): ApiResponse<PostAIRetryResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "AI 분석 요청 성공", postAIAdminService.retry(userId, request.postIds))
    }
}
