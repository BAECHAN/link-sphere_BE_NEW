package com.example.linksphere.domain.admin

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface AdminAccessLogRepository : JpaRepository<TableAdminAccessLog, UUID> {

    @Modifying
    @Query("DELETE FROM TableAdminAccessLog l WHERE l.createdAt < :cutoff")
    fun deleteByCreatedAtBefore(@Param("cutoff") cutoff: Instant): Int
}
