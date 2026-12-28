package com.example.linksphere.domain.moderation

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
import org.springframework.web.bind.annotation.RestController

@Tag(name = "신고", description = "운영 원칙에 맞지 않는 글과 댓글을 운영자에게 알린다")
@RestController
@RequestMapping("/report")
class ReportController(private val reportService: ReportService) {

    @Operation(
        summary = "글이나 댓글 신고하기",
        description = "누가 신고했는지는 글쓴이에게 알리지 않는다. detail 은 reason 이 RIGHTS(내 권리 침해)나 OTHER(기타)면 꼭 적는다. " +
            "처리하지 않은 내 신고가 이미 있으면 바꾸지 않고 200 이다(멱등). " +
            "실패: 403 ACCESS_DENIED(데모 계정) · 403 EMAIL_NOT_VERIFIED · " +
            "404 POST_NOT_FOUND·COMMENT_NOT_FOUND(없거나 볼 수 없음. 숨겼거나 지운 댓글 포함) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글이거나 그 글의 댓글) · " +
            "400 INVALID_INPUT(내가 쓴 것, detail 이 없거나 500자를 넘음) · 400 INVALID_REQUEST_BODY(빠진 값이나 모르는 값) · " +
            "429 RATE_LIMIT_EXCEEDED(하루 20건을 넘음. 한국 시각 자정에 풀린다)",
    )
    @PreAuthorize("hasAuthority('REPORT_CREATE')")
    @PostMapping
    fun report(@Valid @RequestBody request: ReportRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        reportService.report(userId, request)
        return ApiResponse(HttpStatus.OK.value(), "신고 성공", Unit)
    }

    @Operation(summary = "처리 전인 내 신고 조회", description = "아직 처리하지 않은 내 신고의 글과 댓글 id 를 최근 100개까지 준다.")
    @GetMapping("/pending")
    fun getPendingReports(authentication: Authentication): ApiResponse<PendingReportResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "처리 전인 신고 조회 성공", reportService.getPendingReports(userId))
    }
}
