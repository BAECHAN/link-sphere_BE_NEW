package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryResponse
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant
import java.util.UUID

data class PostCreateRequest(
    val url: String,
    val title: String? = null,
    val categoryIds: List<Long>? = emptyList(),
    val isPrivate: Boolean = false,
    // 폴더 없이 북마크만(미분류)
    val bookmark: Boolean = false,
    // 소속시킬 폴더들
    val folderIds: List<UUID>? = null,
    // 나만 보는 메모. 비었으면 저장하지 않는다. 스키마는 스펙에 한도를 싣기만 한다 - 검사는 PostMemoService가 한다
    @field:Schema(maxLength = PostMemoLimits.MAX_LENGTH)
    val memo: String? = null,
)

data class PostVisibilityUpdateRequest(val isPrivate: Boolean)

/**
 * 보낸 칸만 바꾼다. 없거나 null인 칸은 저장된 값을 그대로 둔다(UpdateAccountRequest와 같은 부분 수정). 화면을 열어 둔 사이
 * 다른 기기나 AI 분석이 바꾼 값을 덮지 않기 위해서다. 기본값을 넣으면 안 보낸 칸이 그 값으로 저장되니 모두 null로 둔다.
 */
data class PostUpdateRequest(
    val url: String? = null,
    // 빈 글자를 보내면 링크를 다시 크롤링해 제목을 채운다. 재수집 제목이 빈약하면(WeakTitleDetector) 기존 제목을 유지한다.
    // URL을 바꾸며 제목을 안 보내면 새 링크의 제목을 쓴다.
    val title: String? = null,
    // 빈 목록을 보내면 모두 지운다.
    val categoryIds: List<Long>? = null,
    val isPrivate: Boolean? = null,
    // 빈 글자를 보내면 메모를 지운다. 링크를 바꿔도 안 보내면 그대로 둔다.
    @field:Schema(maxLength = PostMemoLimits.MAX_LENGTH)
    val memo: String? = null,
)

/** 이 글에 적은 내 메모를 통째로 바꾼다. 빈 글자를 보내면 지운다. 내 글이 아니어도 볼 수 있는 글이면 적을 수 있다. */
data class PostMemoUpdateRequest(
    @field:Schema(maxLength = PostMemoLimits.MAX_LENGTH)
    val memo: String,
)

/** 저장된 내 메모(앞뒤 공백을 뗀 값). 지웠으면 null이다. */
data class PostMemoResponse(val memo: String?)

data class UserSummary(val id: UUID, val nickname: String?, val image: String?)

data class PostStats(
    val viewCount: Int,
    val likeCount: Int,
    val commentCount: Int,
    val bookmarkCount: Int,
)

data class PostLikeResponse(
    val isLiked: Boolean,
    val likeCount: Int,
)

/** 조회 기록(POST /post/{id}/view) 응답. viewCount는 이번 조회를 셀지 판단한 뒤의 조회수다. */
data class PostViewRecordResponse(val viewCount: Int)

data class PostUserInteractions(
    val isLiked: Boolean,
    val isBookmarked: Boolean,
    val bookmarkFolderIds: List<UUID> = emptyList(),
)

/** 작성 중 링크 미리보기 응답. 크롤링 본문(pageContent)은 AI 재료라 싣지 않는다. */
data class LinkPreviewResponse(
    val url: String,
    val title: String,
    val description: String?,
    val ogImage: String?,
)

data class PostResponse(
    val id: UUID,
    val url: String,
    val title: String,
    val description: String?,
    val tags: List<String>?,
    val categories: List<CategoryResponse>,
    val ogImage: String?,
    // 피드 카드용으로 줄인 사본(가로 960px 안팎)의 절대 주소. null이면 사본이 아직 없거나 만들 수 없는 원본이라 ogImage를 그린다.
    // 상세 화면·공유 미리보기는 계속 ogImage를 쓴다(docs/plans/2026-11-25-og-thumbnail.md "쓰는 곳")
    val ogImageThumbnail: String?,
    val aiSummary: String?,
    val createdAt: Instant?,
    val aiStatus: AIStatus,
    val isPrivate: Boolean,
    val stats: PostStats,
    val userInteractions: PostUserInteractions,
    val author: UserSummary,
    // 검색 결과 배지("검색어와 의미가 비슷한 글이에요")용 - 검색어가 있고 이 글이 키워드로는 안 걸렸지만
    // 의미 검색으로 걸렸을 때만 true. 검색이 없거나 키워드로 걸린 결과는 항상 false.
    val isSemanticMatch: Boolean = false,
    // 보는 사람이 이 글에 적은 메모. 남의 메모는 싣지 않는다 - 적지 않았거나 비로그인이면 null이다.
    val memo: String? = null,
    // 검색어가 있고 내 메모에 걸렸으면 true. 화면은 메모를 늘 보여 줘 지금은 쓰지 않는다.
    val isMemoMatch: Boolean = false,
    // 운영자가 숨긴 이유. 숨기지 않은 글은 null이다. 숨긴 글은 글쓴이에게만 나가므로 다른 회원은 이 값을 볼 수 없다.
    val hiddenReason: HideReason? = null,
)

data class PostPageResponse(
    val content: List<PostResponse>,
    // 다음 쪽을 읽을 cursor. null이면 마지막 쪽이다.
    val nextCursor: String? = null,
    // 한/영 자판 미스매칭 보정으로 재검색했을 때만 채워진다 (예: spdlqj -> 네이버)
    val correctedSearch: String? = null,
    // filter=isLiked가 최근 좋아요 일부만 보고 걸렀을 때 그 개수(10000). 좋아요가 그 이하라 전부 봤거나 필터가 없으면 null이다
    val likedFilterLimit: Int? = null,
)

// 잡 og-thumbnail이 받는 내용. ogImage는 맡길 때의 원본 주소다 - 저장 직전에 글의 og_image와 비교한다
data class OGThumbnailJobEvent(
    val postId: UUID,
    val ogImage: String,
)
