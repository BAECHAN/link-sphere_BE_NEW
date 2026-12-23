package com.example.linksphere.domain.feed

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

// 아직 관리자 API 없이 SQL(db/migration/V13__assign_feed_sources_to_bots.sql)로만 관리한다 — 주소 등록을 REST로 노출하면 서버가 임의 URL을
// 크롤링하게 되므로, 권한(MemberRole.ADMIN)뿐 아니라 SSRF 방어와 함께 만들어야 한다.
@Entity
@Table(name = "feed_sources")
class TableFeedSource(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID,
    @Column(name = "name", nullable = false, length = 100) val name: String,
    @Column(name = "url", nullable = false, columnDefinition = "text") val url: String,
    // 이 출처의 글을 올리는 봇(TableFeedBot)
    @Column(name = "bot_id", nullable = false) val botId: UUID,
    @Column(name = "enabled", nullable = false) var enabled: Boolean = true,
    @Column(name = "last_fetched_at") var lastFetchedAt: Instant? = null,
    @Column(name = "last_error", columnDefinition = "text") var lastError: String? = null,
    @Column(name = "created_at") val createdAt: Instant? = Instant.now(),
)
