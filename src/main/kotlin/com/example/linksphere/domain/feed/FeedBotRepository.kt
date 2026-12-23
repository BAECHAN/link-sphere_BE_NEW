package com.example.linksphere.domain.feed

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface FeedBotRepository : JpaRepository<TableFeedBot, UUID>
