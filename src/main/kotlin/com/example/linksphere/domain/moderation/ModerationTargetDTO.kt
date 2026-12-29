package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.post.HideReason
import java.time.Instant
import java.util.UUID

/**
 * 관리자 화면의 카드가 다루는 글이나 댓글. 다른 회원의 비공개 글과 거기 단 댓글이면 쓴 사람의 닉네임, 지금 글자, 달린 글을 싣지 않는다 -
 * 글 관리 화면(PostAdminResponse)과 같은 규칙이다.
 */
data class ModerationTargetResponse(
    val type: ModerationTarget,
    val id: UUID,
    // 탈퇴한 회원이면 null이다
    val authorNickname: String?,
    // 쓴 때. 다시 봐 달라는 요청의 대상이 지워졌으면 남은 기록이 없어 null이다
    val createdAt: Instant?,
    // 아직 있는지. 지워져 자리만 남은 댓글은 false다
    val exists: Boolean,
    // 비공개 글이거나 비공개 글에 단 댓글인지. 글이 지워졌으면 false다
    val isPrivate: Boolean,
    // 지금의 글자. 지워졌으면 null이다
    val content: ModerationContentResponse?,
    // 댓글이 달린 글. 대상이 글이거나 댓글이 행까지 지워졌으면 null이다
    val post: ModerationPostResponse?,
    // 지금 숨겨져 있을 때만 있다
    val hide: ModerationHideResponse?,
    // 쓴 사람의 다른 글과 댓글 가운데 운영자가 숨긴 수. 이 대상과 되돌린 것은 세지 않는다
    val authorHiddenPostCount: Int,
    val authorHiddenCommentCount: Int,
)

data class ModerationContentResponse(
    // 글의 제목과 링크. 댓글이거나, 신고할 때 저장하지 않았으면 null이다
    val title: String?,
    val url: String?,
    // 글이면 링크에서 읽은 설명, 댓글이면 사진 주소를 뺀 본문
    val text: String?,
    // 댓글에 든 사진의 주소
    val imageUrls: List<String>,
)

data class ModerationPostResponse(
    // 회원 사이트에서 열리지 않는 글이면 null이다
    val id: UUID?,
    val title: String,
    // 운영자가 숨긴 글인지. 그 글에 단 댓글은 되돌려도 모두에게 보이지 않는다
    val isHidden: Boolean,
)

data class ModerationHideResponse(
    val reason: HideReason,
    // 관리자만 보는 메모
    val note: String?,
)
