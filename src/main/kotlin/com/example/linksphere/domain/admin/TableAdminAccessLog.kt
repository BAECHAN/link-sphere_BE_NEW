package com.example.linksphere.domain.admin

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** DB의 admin_access_logs_event_check와 값이 같아야 한다. */
enum class AdminAccessType { LOGIN, LOGIN_FAILED, LOGOUT, PASSKEY_REGISTERED, RECOVERY_CODE_USED, REPORT_VIEW }

@Entity
@Table(name = "admin_access_logs")
class TableAdminAccessLog(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 20)
    val event: AdminAccessType,
    @Column(name = "member_id") val memberId: UUID?,
    @Column(name = "client_ip", length = 45) val clientIP: String?,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
)
