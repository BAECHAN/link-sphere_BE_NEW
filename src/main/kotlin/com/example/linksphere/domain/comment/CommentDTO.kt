package com.example.linksphere.domain.comment

import io.swagger.v3.oas.annotations.extensions.Extension
import io.swagger.v3.oas.annotations.extensions.ExtensionProperty
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime
import java.util.UUID

// 댓글 좋아요·취소(PUT·DELETE /comment/{commentId}/like)의 data - 요청 뒤의 상태만 돌려준다
data class CommentLikeResponse(
    val isLiked: Boolean,
)

data class LinkMetadata(
    val url: String,
    val title: String,
    val description: String?,
    val ogImage: String?,
    // 외부 링크의 크롤링이 아직 안 끝났다 - 화면이 댓글 목록을 다시 받을지 정하는 데 쓰는 값이다(판정은 CommentService.isLinkPreviewPending)
    val isPending: Boolean,
)

data class CommentResponse(
    val id: UUID,
    val content: String,
    val isDeleted: Boolean,
    val author: CommentAuthor,
    var replies: List<CommentResponse> = emptyList(),
    // Additional field to indicate if it's a reaction target
    val likeCount: Int = 0,
    val isLiked: Boolean = false,
    val createdAt: LocalDateTime,
    val linkMetadata: LinkMetadata? = null,
)

data class CommentAuthor(val id: UUID, val nickname: String, val image: String?)

// 등록·답글·수정이 같이 쓴다. 아래 스키마 어노테이션은 스펙에 한도를 싣기만 한다 - 검사는 CommentService.validateContent가 한다
data class CreateCommentRequest(
    // JSON Schema에 바이트 키워드가 없어 확장 필드로 싣는다(maxLength는 문자 수라 다른 규칙이 된다)
    @field:Schema(
        extensions = [
            Extension(
                properties = [ExtensionProperty(name = "x-max-bytes", value = "${CommentLimits.MAX_CONTENT_BYTES}", parseValue = true)],
            ),
        ],
    )
    val content: String? = null,
    @field:ArraySchema(maxItems = CommentLimits.MAX_IMAGES)
    val images: List<String>? = null,
)

// "내 댓글" 목록 전용 응답. 기존 CommentResponse에 postId/postTitle을 얹지 않는 이유:
// CommentResponse는 GET /post/{postId}/comment 응답 계약이라 필드를 더하면 그 계약까지 바뀐다.
data class MyCommentResponse(
    val id: UUID,
    val content: String,
    val createdAt: LocalDateTime,
    val postId: UUID,
    val postTitle: String,
) {
    companion object {
        fun from(comment: TableComment, postTitle: String): MyCommentResponse = MyCommentResponse(
            id = comment.id,
            content = comment.content,
            createdAt = comment.createdAt,
            postId = comment.postId,
            postTitle = postTitle,
        )
    }
}

data class MyCommentPageResponse(
    val content: List<MyCommentResponse>,
    // 다음 쪽을 읽을 cursor. null이면 마지막 쪽이다.
    val nextCursor: String? = null,
)

// 댓글 생성 커밋 뒤, 그리고 수정이 외부 링크를 다시 크롤링해야 할 때 그 커밋 뒤에 발행되는 후처리 이벤트
// (알림 발송 + 링크 프리뷰 크롤링). 수정은 알림이 없어, 링크가 그대로이고 크롤링으로 얻은 저장값이 있거나 크롤링할 외부 링크가
// 없으면 발행하지 않는다(CommentService.updateComment).
// commentId만 싣고 나머지는 처리 시점에 DB에서 다시 읽는다 - stale 데이터 방지.
data class CommentPostProcessEvent(
    val commentId: UUID,
    val notify: Boolean,
)

// 댓글을 지우거나 고쳐 아무도 쓰지 않게 된 업로드 이미지. 파일과 기록은 upload가 커밋 뒤에 지운다(UploadedImageCleaner) - upload가
// comment를 참조하고 있어 거꾸로 부르면 순환이 된다.
data class CommentImagesRemovedEvent(val imageIds: List<UUID>)
