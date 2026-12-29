package com.example.linksphere.domain.comment

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.IdempotentCreate
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.util.UUID

@Tag(name = "댓글", description = "댓글·답글 작성·조회·수정·삭제")
@RestController
class CommentController(private val commentService: CommentService) {

    companion object {
        private const val IDEMPOTENCY_INDEX = "uq_comments_user_idempotency_key"
    }

    @Operation(
        summary = "댓글 목록 조회",
        description = "인증 토큰 없이도 호출 가능하다. 비공개 글의 댓글은 작성자만 볼 수 있고, 그 외에는 " +
            "글이 없는 것처럼 404 로 응답한다. 운영자가 숨긴 댓글은 자리만 남아 isHidden 이 true 이고, 쓴 사람에게만 본문과 hiddenReason 을 준다. " +
            "다른 사용자에게는 본문이 안내 문구로 바뀌고 작성자·링크 카드·좋아요 수가 비어 있다. " +
            "실패: 404 POST_NOT_FOUND · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글)",
    )
    @SecurityRequirements
    @GetMapping("/post/{postId}/comment")
    fun getComments(
        @PathVariable postId: UUID,
        authentication: Authentication?,
    ): ApiResponse<List<CommentResponse>> = ApiResponse(HttpStatus.OK.value(), "댓글 조회 성공", commentService.getComments(postId, authentication.getUserId()))

    @Operation(
        summary = "내 댓글 목록 조회",
        description = "로그인한 사용자가 작성한 댓글을 최신순으로 cursor·size 로 이어 읽는다. 첫 쪽은 cursor 없이 요청하고, 다음 쪽은 " +
            "응답의 nextCursor 를 그대로 보낸다. nextCursor 가 null 이면 마지막 쪽이다. 삭제된(톰스톤) 댓글은 제외한다. " +
            "댓글을 단 뒤 원글이 비공개로 전환되거나 숨겨지면 본인 소유가 아닌 한 목록에서도 제외된다. 숨긴 내 댓글은 hiddenReason 과 함께 준다. " +
            "실패: 400 INVALID_INPUT(잘못된 cursor)",
    )
    @GetMapping("/comment/my")
    fun getMyComments(
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
    ): ApiResponse<MyCommentPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val comments = commentService.getMyCommentsByCursor(userId, cursor, size)
        return ApiResponse(HttpStatus.OK.value(), "내 댓글 목록 조회 성공", comments)
    }

    @Operation(
        summary = "댓글 작성",
        description = "HTTP 상태와 본문 status 모두 201 이다. " +
            "Idempotency-Key 헤더(UUID)가 필수다. 같은 회원이 같은 키로 다시 보내면 새로 만들지 않고 처음 댓글을 201로 돌려준다. " +
            "실패: 404 POST_NOT_FOUND · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글) · 400 INVALID_INPUT(키 없음, content·images 가 둘 다 비어 있음, 이미지 개수·본문 길이 초과) · " +
            "400 INVALID_PATH_VARIABLE(키가 UUID 아님) · 409 DUPLICATE_COMMENT(다른 키로 1분 안에 같은 대상에 같은 본문을 등록함, 이미지 없는 댓글만) · " +
            "409 COMMENT_LIMIT_EXCEEDED(글 하나에 댓글·답글 500개 또는 본문 합계 500,000바이트 한도. 지운 댓글과 숨긴 댓글은 세지 않는다) · " +
            "429 RATE_LIMIT_EXCEEDED(회원당 1분 5개 또는 1시간 60개를 넘음. 답글과 링크를 다시 읽는 수정도 함께 센다)",
    )
    @PostMapping("/post/{postId}/comment")
    @ResponseStatus(HttpStatus.CREATED)
    fun createComment(
        @PathVariable postId: UUID,
        @RequestHeader("Idempotency-Key") idempotencyKey: UUID,
        @RequestBody request: CreateCommentRequest,
        authentication: Authentication,
    ): ApiResponse<CommentResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val comment =
            IdempotentCreate.run(
                index = IDEMPOTENCY_INDEX,
                find = { commentService.findByIdempotencyKey(userId, idempotencyKey) },
                create = { commentService.createComment(postId, userId, request.content, request.images, idempotencyKey) },
            )
        return ApiResponse(HttpStatus.CREATED.value(), "댓글 작성 성공", comment)
    }

    @Operation(
        summary = "답글 작성",
        description = "답글의 답글은 허용하지 않는다(최대 depth 1). HTTP 상태와 본문 status 모두 201 이다. " +
            "Idempotency-Key 헤더(UUID)가 필수다. 같은 회원이 같은 키로 다시 보내면 새로 만들지 않고 처음 답글을 201로 돌려준다. " +
            "실패: 404 COMMENT_NOT_FOUND(부모 댓글이 없거나, 지워지거나, 숨겨짐) · 404 POST_NOT_FOUND(글이 비공개로 바뀜) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글) · " +
            "400 INVALID_INPUT(키 없음, content·images 가 둘 다 비어 있음, depth 초과, 이미지 개수·본문 길이 초과) · " +
            "400 INVALID_PATH_VARIABLE(키가 UUID 아님) · 409 DUPLICATE_COMMENT(다른 키로 1분 안에 같은 대상에 같은 본문을 등록함, 이미지 없는 답글만) · " +
            "409 COMMENT_LIMIT_EXCEEDED(댓글 작성과 같은 한도) · " +
            "429 RATE_LIMIT_EXCEEDED(댓글 작성과 같은 한도)",
    )
    @PostMapping("/comment/{commentId}/reply")
    @ResponseStatus(HttpStatus.CREATED)
    fun createReply(
        @PathVariable commentId: UUID,
        @RequestHeader("Idempotency-Key") idempotencyKey: UUID,
        @RequestBody request: CreateCommentRequest,
        authentication: Authentication,
    ): ApiResponse<CommentResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val reply =
            IdempotentCreate.run(
                index = IDEMPOTENCY_INDEX,
                find = { commentService.findByIdempotencyKey(userId, idempotencyKey) },
                create = { commentService.createReply(commentId, userId, request.content, request.images, idempotencyKey) },
            )
        return ApiResponse(HttpStatus.CREATED.value(), "답글 작성 성공", reply)
    }

    @Operation(
        summary = "댓글 삭제",
        description = "실패: 404 COMMENT_NOT_FOUND(댓글 없음, 쓴 사람에게도 숨긴 데모 계정의 댓글) · 403 FORBIDDEN(작성자가 아님)",
    )
    @DeleteMapping("/comment/{commentId}")
    fun deleteComment(
        @PathVariable commentId: UUID,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        commentService.deleteComment(commentId, userId)
        return ApiResponse(HttpStatus.OK.value(), "댓글 삭제 성공", Unit)
    }

    @Operation(
        summary = "댓글 수정",
        description = "실패: 404 COMMENT_NOT_FOUND(댓글 없음, 쓴 사람에게도 숨긴 데모 계정의 댓글) · " +
            "400 INVALID_INPUT(content·images 가 둘 다 비어 있음, 이미지 개수·본문 길이 초과) · " +
            "403 FORBIDDEN(작성자가 아님) · 409 COMMENT_DELETED(이미 삭제된 댓글) · " +
            "409 COMMENT_LIMIT_EXCEEDED(더 길게 고쳐서 글의 댓글 본문 합계가 500,000바이트를 넘음) · " +
            "429 RATE_LIMIT_EXCEEDED(외부 링크를 다시 읽는 수정만 센다 - 링크를 넣거나 바꿨거나, 아직 읽지 못한 링크가 있을 때. 댓글 작성과 같은 한도)",
    )
    @PatchMapping("/comment/{commentId}")
    fun updateComment(
        @PathVariable commentId: UUID,
        @RequestBody request: CreateCommentRequest,
        authentication: Authentication,
    ): ApiResponse<CommentResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "댓글 수정 성공", commentService.updateComment(commentId, userId, request.content, request.images))
    }
}
