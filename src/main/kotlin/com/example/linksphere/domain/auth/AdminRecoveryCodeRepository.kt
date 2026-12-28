package com.example.linksphere.domain.auth

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface AdminRecoveryCodeRepository : JpaRepository<TableAdminRecoveryCode, UUID> {

    @Modifying
    @Query("DELETE FROM TableAdminRecoveryCode c WHERE c.memberId = :memberId")
    fun deleteByMemberId(@Param("memberId") memberId: UUID): Int
}
