package com.example.linksphere.domain.feed

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

// 피드를 읽어 글을 올리는 봇과 그 관심사. 봇을 새로 만드는 것은 번호 붙은 SQL로만 하고, 관심사는
// 관리자 API로도 고친다(FeedAdminService).
@Entity
@Table(name = "feed_bots")
class TableFeedBot(
    @Id
    @Column(name = "member_id", nullable = false)
    val memberId: UUID,
    // AI에게 그대로 건네는 문장이다(GeminiClient.selectFeedItems)
    @Column(name = "topic", nullable = false, columnDefinition = "text") val topic: String,
)
