package com.example.linksphere.domain.moderation

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "이의", description = "운영자가 숨긴 내 글이나 댓글을 다시 봐 달라고 한다")
@RestController
@RequestMapping("/appeal")
class AppealController(private val appealService: AppealService) {

    @Operation(
        summary = "숨겨진 내 글과 댓글의 이의 상태 조회",
        description = "운영자가 숨긴 내 글과 댓글을 최근에 숨긴 것부터 100개까지 준다. 지워진 것은 뺀다. appealedAt 이 null 이면 아직 보내지 않았고, answer 가 있으면 그대로 " +
            "두기로 답한 것이다.",
    )
    @GetMapping
    fun getAppeals(authentication: Authentication): ApiResponse<List<AppealStatusResponse>> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "이의 상태 조회 성공", appealService.getAppeals(userId))
    }

    @Operation(
        summary = "다시 봐 달라고 하기",
        description = "숨겨져 있는 동안 한 번 보낼 수 있다. 이미 보냈으면 바꾸지 않고 200 이다(멱등). 결과는 알림함으로 알린다. " +
            "실패: 404 POST_NOT_FOUND·COMMENT_NOT_FOUND(없거나 지운 댓글) · 409 CONTENT_NOT_HIDDEN(숨겨져 있지 않거나 내가 쓰지 않음) · " +
            "400 INVALID_INPUT(message 가 비었거나 500자를 넘음) · 400 INVALID_REQUEST_BODY(빠진 값이나 모르는 값)",
    )
    @PostMapping
    fun appeal(@Valid @RequestBody request: AppealRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        appealService.appeal(userId, request)
        return ApiResponse(HttpStatus.OK.value(), "이의 보내기 성공", Unit)
    }
}
