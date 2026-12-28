package com.example.linksphere.domain.auth

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface AdminPasskeyRepository : JpaRepository<TableAdminPasskey, UUID> {

    fun findByMemberId(memberId: UUID): TableAdminPasskey?

    @Modifying
    @Query("DELETE FROM TableAdminPasskey p WHERE p.memberId = :memberId")
    fun deleteByMemberId(@Param("memberId") memberId: UUID): Int
}
