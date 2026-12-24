package com.example.linksphere.domain.feed

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

/** Stage A가 모아 Stage B로 self-invoke하는 항목 하나(아직 posts에 저장되기 전). */
data class FeedCrawlItem(
    val sourceId: UUID,
    val title: String,
    val url: String,
    // 크롤링이 403 등으로 막혔을 때 쓸 RSS 본문(FeedParser에서 이미 정규화·5000자 절단 완료).
    // 크롤링이 성공하면 쓰이지 않는다 - PostService.createPost 참고.
    val content: String? = null,
)

/** Stage A → Stage B self-invoke payload의 event 필드. */
data class FeedItemJobEvent(
    val botId: UUID,
    val items: List<FeedCrawlItem>,
)

/** 관리자의 "봇 관리" 화면이 보는 봇과 출처 전부. */
data class FeedAdminResponse(
    val bots: List<FeedBotResponse>,
    val sources: List<FeedSourceResponse>,
)

data class FeedBotResponse(
    // 봇 회원의 id
    val id: UUID,
    val nickname: String,
    // AI에게 그대로 건네는 관심사 문장
    val topic: String,
)

data class FeedSourceResponse(
    val id: UUID,
    val name: String,
    val url: String,
    // 이 출처의 글을 올리는 봇
    val botId: UUID,
    val enabled: Boolean,
    // 출처를 등록한 시각. 이름이나 주소를 고쳐도 그대로다
    val createdAt: Instant,
    // 마지막으로 읽는 데 성공한 시각. 아직 읽지 않았으면 null이다
    val lastFetchedAt: Instant?,
    // 마지막 수집이 실패한 이유. 성공하면 null로 돌아간다
    val lastError: String?,
    // lastError가 난 시각. 시각을 남기기 전에 난 오류면 null이다
    val lastErrorAt: Instant?,
    // 이 출처로 올린 글 가운데 지워지지 않은 글의 수
    val postCount: Long,
    val lastPostedAt: Instant?,
)

data class FeedSourceCheckRequest(@field:NotBlank @field:Size(max = 2000) val url: String)

data class FeedSourceCheckResponse(
    // 저장될 주소. 블로그나 유튜브 채널 주소를 넣었으면 거기서 찾은 피드·채널 주소다
    val url: String,
    // 피드나 채널에 적힌 이름. 없으면 null이다
    val name: String?,
    // 최대 5개
    val recentTitles: List<String>,
)

data class FeedSourceSaveRequest(
    @field:NotBlank @field:Size(max = 2000) val url: String,
    @field:NotBlank @field:Size(max = 100) val name: String,
    val botId: UUID,
)

data class FeedSourceCreateResponse(val id: UUID)

data class FeedSourceEnabledRequest(val enabled: Boolean)

data class FeedBotTopicRequest(val topic: String)
