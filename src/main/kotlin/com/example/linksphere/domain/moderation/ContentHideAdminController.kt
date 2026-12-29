package com.example.linksphere.domain.moderation

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@Tag(name = "관리자 - 숨기기", description = "운영 원칙에 맞지 않는 글과 댓글을 숨기고 되돌리고, 불법촬영물은 완전히 지운다(관리자 전용)")
@RestController
@RequestMapping("/admin")
class ContentHideAdminController(private val contentHideService: ContentHideService) {

    @Operation(
        summary = "글 숨기기",
        description = "글쓴이에게만 보이게 하고 처리하지 않은 신고를 모두 닫는다. reason 은 글쓴이에게도 보이고 note 는 관리자만 본다. 이미 숨긴 글이면 이유와 메모를 바꾸지 않고 200 이다(멱등). " +
            "글쓴이와 신고한 회원에게 결과를 알림함으로 알린다. " +
            "실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · 404 POST_NOT_FOUND · 400 INVALID_INPUT(note 가 500자를 넘음) · 400 INVALID_REQUEST_BODY(reason 이 없거나 모르는 값)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @PutMapping("/post/{postId}/hide")
    fun hidePost(@PathVariable postId: UUID, @Valid @RequestBody request: ContentHideRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.hide(userId, ModerationTarget.POST, postId, request)
        return ApiResponse(HttpStatus.OK.value(), "글 숨기기 성공", Unit)
    }

    @Operation(
        summary = "숨긴 글 되돌리기",
        description = "다시 모두에게 보이게 한다. 비공개 글은 되돌려도 글쓴이에게만 보인다. 숨기지 않은 글이어도 200 이다(멱등). " +
            "글쓴이와, 숨겼다고 알린 신고한 회원에게 알리고 답을 기다리던 이의는 닫힌다. 실패: 403 ACCESS_DENIED · 404 POST_NOT_FOUND",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @DeleteMapping("/post/{postId}/hide")
    fun restorePost(@PathVariable postId: UUID, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.restore(userId, ModerationTarget.POST, postId)
        return ApiResponse(HttpStatus.OK.value(), "글 되돌리기 성공", Unit)
    }

    @Operation(
        summary = "댓글 숨기기",
        description = "쓴 사람에게만 내용이 보이고, 다른 사람에게는 자리만 남는다. 나머지는 글 숨기기와 같다. " +
            "실패: 403 ACCESS_DENIED · 404 COMMENT_NOT_FOUND(지워져 자리만 남은 댓글 포함) · 400 INVALID_INPUT(note 가 500자를 넘음) · 400 INVALID_REQUEST_BODY(reason 이 없거나 모르는 값)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @PutMapping("/comment/{commentId}/hide")
    fun hideComment(@PathVariable commentId: UUID, @Valid @RequestBody request: ContentHideRequest, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.hide(userId, ModerationTarget.COMMENT, commentId, request)
        return ApiResponse(HttpStatus.OK.value(), "댓글 숨기기 성공", Unit)
    }

    @Operation(
        summary = "숨긴 댓글 되돌리기",
        description = "다시 모두에게 보이게 한다. 숨기지 않은 댓글이어도 200 이다(멱등). 알림과 이의는 글과 같다. 실패: 403 ACCESS_DENIED · 404 COMMENT_NOT_FOUND(지워져 자리만 남은 댓글 포함)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @DeleteMapping("/comment/{commentId}/hide")
    fun restoreComment(@PathVariable commentId: UUID, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.restore(userId, ModerationTarget.COMMENT, commentId)
        return ApiResponse(HttpStatus.OK.value(), "댓글 되돌리기 성공", Unit)
    }

    @Operation(
        summary = "글 완전히 지우기",
        description = "불법촬영물일 때만 쓴다. 되돌릴 수 없다. 숨기지 않은 글도 지운다. 딸린 댓글, 좋아요, 북마크도 사라지고, 신고할 때 저장한 글자도 비운다. " +
            "글쓴이와 신고한 회원에게 알리고 답을 기다리던 이의는 답 없이 닫는다. " +
            "실패: 403 ACCESS_DENIED · 404 POST_NOT_FOUND",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @DeleteMapping("/post/{postId}")
    fun deletePost(@PathVariable postId: UUID, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.delete(userId, ModerationTarget.POST, postId)
        return ApiResponse(HttpStatus.OK.value(), "글 완전히 지우기 성공", Unit)
    }

    @Operation(
        summary = "댓글 완전히 지우기",
        description = "글 완전히 지우기와 같다. 답글이 있으면 자리는 남고, 댓글에 든 사진 파일은 다른 곳이 써도 지운다. " +
            "실패: 403 ACCESS_DENIED · 404 COMMENT_NOT_FOUND(지워져 자리만 남은 댓글 포함)",
    )
    @PreAuthorize("hasAuthority('ADMIN_REPORT_MANAGE')")
    @DeleteMapping("/comment/{commentId}")
    fun deleteComment(@PathVariable commentId: UUID, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        contentHideService.delete(userId, ModerationTarget.COMMENT, commentId)
        return ApiResponse(HttpStatus.OK.value(), "댓글 완전히 지우기 성공", Unit)
    }
}
