package com.example.linksphere.domain.auth

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** 패스키를 잃었을 때 한 번 쓰는 복구 코드. 다른 토큰처럼 원문은 저장하지 않는다(SecureToken). */
@Entity
@Table(name = "admin_recovery_codes")
class TableAdminRecoveryCode(
    @Id @Column(name = "member_id", nullable = false) val memberId: UUID,
    @Column(name = "code_hash", nullable = false, length = 64) val codeHash: String,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
)
