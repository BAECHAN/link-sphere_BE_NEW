package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.admin.AdminAccessLogService
import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import com.example.linksphere.global.web.ClientIPResolver
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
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

@Tag(name = "관리자 - 신고", description = "회원이 신고한 글과 댓글을 보고 처리한다(관리자 전용)")
@RestController
@RequestMapping("/admin/report")
class ReportAdminController(
    private val reportAdminService: ReportAdminService,
    private val adminAccessLogService: AdminAccessLogService,
) {

    @Operation(
        summary = "신고 목록 조회",
        description = "같은 글이나 댓글의 신고를 카드 하나로 묶어 page(1부터)·size(최대 50)로 읽는다. status 는 OPEN(기본, 처리할 신고. 급한 이유부터, 같으면 오래 기다린 것부터) · " +
            "RESOLVED(처리한 신고. 최근에 처리한 것부터)다. 처리한 뒤 다시 신고되면 카드가 따로 생긴다. " +
            "reportedContent 는 가장 최근 신고가 저장해 둔 글자이고, 신고한 지 90일이 지났거나 완전히 지운 대상이면 null 이다. 유튜브 영상 글은 유튜브의 제목과 설명을 저장하지 않는다. " +
            "다른 회원의 비공개 글과 거기 단 댓글은 target 의 authorNickname·content·post 가 null 이다. 부를 때마다 접속 기록에 남는다. " +
            "실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · 400 INVALID_PATH_VARIABLE(모르는 status 나 잘못된 형식)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_VIEW')")
    @GetMapping
    fun getReports(
        @RequestParam(defaultValue = "OPEN") status: ReportStatus,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
        httpRequest: HttpServletRequest,
    ): ApiResponse<ReportPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        // 목록 조회는 읽기 전용 트랜잭션이라 그 안에서 남기면 저장이 오류 없이 빠진다
        adminAccessLogService.recordReportView(userId, ClientIPResolver.resolve(httpRequest))
        return ApiResponse(HttpStatus.OK.value(), "신고 목록 조회 성공", reportAdminService.getReports(userId, status, page, size))
    }

    @Operation(summary = "신고 수 조회", description = "처리할 신고와 처리한 신고의 카드 수, 답을 기다리는 다시 봐 달라는 요청의 수. 접속 기록에 남기지 않는다. 실패: 403 ACCESS_DENIED")
    @PreAuthorize("hasAuthority('ADMIN_REPORT_VIEW')")
    @GetMapping("/count")
    fun getCounts(): ApiResponse<ReportCountResponse> = ApiResponse(HttpStatus.OK.value(), "신고 수 조회 성공", reportAdminService.getCounts())

    @Operation(
        summary = "신고를 문제없음으로 닫기",
        description = "화면에서 본 신고의 id(최대 100개)를 보낸다. 결과는 서버가 지금 상태로 정한다 - 지워졌으면 이미 지워짐, 숨겨져 있으면 숨김, 아니면 문제없음이다. " +
            "신고한 회원에게 결과를 알림함으로 알린다. 이미 닫힌 신고는 넘기고 200 이다(멱등). 실패: 403 ACCESS_DENIED · 400 INVALID_INPUT(reportIds 가 비었거나 100개를 넘음) · 400 INVALID_REQUEST_BODY(reportIds 가 없거나 id 형식이 아님)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @PostMapping("/dismissal")
    fun dismiss(@Valid @RequestBody request: ReportDismissRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        reportAdminService.dismiss(userId, request.reportIds)
        return ApiResponse(HttpStatus.OK.value(), "신고 닫기 성공", Unit)
    }
}
