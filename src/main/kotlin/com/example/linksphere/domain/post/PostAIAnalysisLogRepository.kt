package com.example.linksphere.domain.post

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PostAIAnalysisLogRepository : JpaRepository<TablePostAIAnalysisLog, UUID> {

    fun findFirstByPostIdOrderByRequestedAtDesc(postId: UUID): TablePostAIAnalysisLog?

    fun findAllByPostIdInOrderByRequestedAtDesc(postIds: Collection<UUID>): List<TablePostAIAnalysisLog>
}
