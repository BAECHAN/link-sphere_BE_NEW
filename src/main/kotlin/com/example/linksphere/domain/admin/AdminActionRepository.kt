package com.example.linksphere.domain.admin

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AdminActionRepository : JpaRepository<TableAdminAction, UUID>
