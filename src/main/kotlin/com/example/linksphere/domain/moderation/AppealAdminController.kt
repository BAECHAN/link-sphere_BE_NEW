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
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@Tag(name = "관리자 - 이의", description = "다시 봐 달라는 요청을 보고 답한다(관리자 전용)")
@RestController
@RequestMapping("/admin/appeal")
class AppealAdminController(
    private val appealService: AppealService,
    private val adminAccessLogService: AdminAccessLogService,
) {

    @Operation(
        summary = "다시 봐 달라는 요청 목록 조회",
        description = "답을 기다리는 요청을 오래된 것부터 page(1부터)·size(최대 50)로 읽는다. 대상이 지워졌으면 target 의 exists 가 false 이고 createdAt 이 null 이다. " +
            "다른 회원의 비공개 글과 거기 단 댓글은 target 의 authorNickname·content·post 가 null 이다. 부를 때마다 접속 기록에 남는다. " +
            "실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · 400 INVALID_PATH_VARIABLE(잘못된 형식)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_VIEW')")
    @GetMapping
    fun getPendingAppeals(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
        httpRequest: HttpServletRequest,
    ): ApiResponse<AppealPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        // 목록 조회 안에서 남기지 않는 이유는 ReportAdminController.getReports와 같다
        adminAccessLogService.recordReportView(userId, ClientIPResolver.resolve(httpRequest))
        return ApiResponse(HttpStatus.OK.value(), "이의 목록 조회 성공", appealService.getPendingAppeals(userId, page, size))
    }

    @Operation(
        summary = "그대로 숨겨 두기로 답하기",
        description = "answer 는 쓴 회원에게 보이고, 대상이 남아 있으면 꼭 적는다. 대상이 지워졌으면 알리지 않고 닫기만 한다. 다시 보이게 하려면 숨기기를 되돌린다. " +
            "실패: 403 ACCESS_DENIED · 409 APPEAL_NOT_PENDING(이미 답했거나 되돌렸거나 없는 요청) · 400 INVALID_INPUT(answer 가 없거나 500자를 넘음)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @PostMapping("/{hideId}/rejection")
    fun reject(@PathVariable hideId: UUID, @Valid @RequestBody request: AppealRejectRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        appealService.reject(userId, hideId, request)
        return ApiResponse(HttpStatus.OK.value(), "이의 답하기 성공", Unit)
    }
}
