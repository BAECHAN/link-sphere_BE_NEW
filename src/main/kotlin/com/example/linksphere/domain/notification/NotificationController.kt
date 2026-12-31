package com.example.linksphere.domain.notification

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
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "알림", description = "알림함 조회와 확인·읽음 처리. 댓글·답글과 운영자가 처리한 결과가 온다")
@RestController
@RequestMapping("/notifications")
class NotificationController(private val notificationService: NotificationService) {

    @Operation(
        summary = "알림 목록 조회",
        description = "내 글에 달린 댓글, 내 댓글에 달린 답글, 운영자가 내 글이나 댓글 또는 내가 신고한 것을 처리한 결과의 알림을 최신순으로 cursor·size 로 이어 " +
            "읽는다. 첫 쪽은 cursor 없이 요청하고, 다음 쪽은 응답의 nextCursor 를 그대로 보낸다. nextCursor 가 null 이면 마지막 쪽이다. 지워진 댓글과 볼 수 " +
            "없게 된 글의 알림은 나오지 않는다. author·content 는 댓글·답글 알림에만, targetType 은 운영자가 처리한 알림에만 있다. 운영자가 처리한 알림에서 " +
            "postId 가 null 이면 볼 수 없는 것의 결과다. 90일이 지난 알림은 지워진다. 실패: 400 INVALID_INPUT(잘못된 cursor)",
    )
    @GetMapping
    fun getNotifications(
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
    ): ApiResponse<NotificationPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "알림 목록 조회 성공", notificationService.getNotificationsByCursor(userId, cursor, size))
    }

    @Operation(
        summary = "알림 요약 조회",
        description = "확인하지 않은 알림 수(unseenCount)와 읽지 않은 댓글·답글 알림(unread, 최근 100건까지)을 돌려준다. unseenCount 는 운영자가 처리한 알림까지 센다. " +
            "볼 수 없게 된 글의 알림은 둘 다에서 뺀다.",
    )
    @GetMapping("/summary")
    fun getSummary(authentication: Authentication): ApiResponse<NotificationSummaryResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "알림 요약 조회 성공", notificationService.getSummary(userId))
    }

    @Operation(
        summary = "알림 확인 처리",
        description = "throughId 의 알림과 그보다 먼저 온 알림을 모두 확인한 것으로 바꾼다. 그 뒤에 온 알림은 그대로다. 여러 번 보내도 결과가 " +
            "같고, 내 알림이 아니거나 없는 id 면 아무것도 바꾸지 않는다.",
    )
    @PostMapping("/seen")
    fun markSeen(
        @RequestBody request: MarkNotificationsSeenRequest,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        notificationService.markSeen(userId, request.throughId)
        return ApiResponse(HttpStatus.OK.value(), "알림 확인 처리 성공", Unit)
    }

    @Operation(
        summary = "알림 읽음 처리",
        description = "넘긴 알림을 읽은 것으로 바꾼다. 확인한 것으로도 바뀐다. 여러 번 보내도 결과가 같고, 내 알림이 아니거나 없는 id 는 무시한다. " +
            "실패: 400(ids 가 비었거나 100개를 넘음)",
    )
    @PostMapping("/read")
    fun markRead(
        @Valid @RequestBody request: MarkNotificationsReadRequest,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        notificationService.markRead(userId, request.ids)
        return ApiResponse(HttpStatus.OK.value(), "알림 읽음 처리 성공", Unit)
    }
}
