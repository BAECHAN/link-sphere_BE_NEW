package com.example.linksphere.domain.feed

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface FeedBotRepository : JpaRepository<TableFeedBot, UUID> {

    /** 관심사를 고친다. 이미 그 문장이거나 없는 봇이면 0이다. */
    @Modifying
    @Query("UPDATE TableFeedBot b SET b.topic = :topic WHERE b.memberId = :botId AND b.topic <> :topic")
    fun updateTopicIfChanged(@Param("botId") botId: UUID, @Param("topic") topic: String): Int
}
