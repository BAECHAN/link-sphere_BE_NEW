package com.example.linksphere.domain.comment

import java.util.UUID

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
