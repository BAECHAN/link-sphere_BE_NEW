package com.example.linksphere.domain.feed

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

// 피드를 읽어 글을 올리는 봇과 그 관심사. 출처(TableFeedSource)와 마찬가지로 번호 붙은 SQL이나 운영 SQL로만 관리한다.
@Entity
@Table(name = "feed_bots")
class TableFeedBot(
    @Id
    @Column(name = "member_id", nullable = false)
    val memberId: UUID,
    // AI에게 그대로 건네는 문장이다(GeminiClient.selectFeedItems)
    @Column(name = "topic", nullable = false, columnDefinition = "text") val topic: String,
)
