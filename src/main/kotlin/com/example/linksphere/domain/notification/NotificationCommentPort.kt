package com.example.linksphere.domain.notification

import java.util.UUID

/** 알림 한 줄에 보일 댓글과 그 댓글이 달린 글. 볼 때마다 읽으므로 수정하면 고친 내용이 나온다. */
data class NotificationComment(val postId: UUID, val authorId: UUID, val content: String)

/**
 * 알림함이 댓글의 내용을 묻는 약속. comment가 구현한다 - comment가 알림을 저장하려고 이 패키지를 직접 부르므로, 여기서 comment를
 * 부르면 순환이 된다(docs/BE-ARCHITECTURE.md §3 "다른 도메인에 일을 시키는 방법").
 */
interface NotificationCommentPort {

    /** 지워진 댓글은 결과에 없다. 빈 목록이면 DB를 보지 않는다. */
    fun findByIds(commentIds: Collection<UUID>): Map<UUID, NotificationComment>
}
