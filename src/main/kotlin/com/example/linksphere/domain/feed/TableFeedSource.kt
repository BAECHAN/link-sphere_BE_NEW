package com.example.linksphere.domain.feed

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

// 관리자 API로 추가하고 고친다(FeedAdminService). 넣은 주소는 서버가 접속하므로 권한(ADMIN_FEED_MANAGE)과 내부망 차단
// (UrlMetadataExtractor.safeConnect)을 모두 거친 것만 저장한다(FeedDetector). 수집은 이 엔티티를 저장하지 않고 읽은 결과만 적는다
// (FeedSourceRepository.markFetched·markFetchFailed).
@Entity
@Table(name = "feed_sources")
class TableFeedSource(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "name", nullable = false, length = 100) var name: String,
    @Column(name = "url", nullable = false, columnDefinition = "text") var url: String,
    // 이 출처의 글을 올리는 봇(TableFeedBot)
    @Column(name = "bot_id", nullable = false) var botId: UUID,
    @Column(name = "enabled", nullable = false) val enabled: Boolean = true,
    @Column(name = "last_fetched_at") var lastFetchedAt: Instant? = null,
    @Column(name = "last_error", columnDefinition = "text") var lastError: String? = null,
    // lastError가 난 시각. 이 칸이 생기기 전의 오류(2026-12-24 이전)는 null이다
    @Column(name = "last_error_at") var lastErrorAt: Instant? = null,
    @Column(name = "created_at", nullable = false) val createdAt: Instant = Instant.now(),
)
