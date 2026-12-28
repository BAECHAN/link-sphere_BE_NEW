package com.example.linksphere.domain.auth

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** 관리자 로그인에 쓰는 패스키. 지금은 회원마다 하나만 등록하게 하고(AdminPasskeyService), 표는 여러 개를 담을 수 있다. */
@Entity
@Table(name = "admin_passkeys")
class TableAdminPasskey(
    @Id @Column(name = "id", nullable = false) val id: UUID = UUID.randomUUID(),
    @Column(name = "member_id", nullable = false) val memberId: UUID,
    @Column(name = "credential_id", nullable = false) val credentialId: ByteArray,
    @Column(name = "public_key", nullable = false) val publicKey: ByteArray,
    @Column(name = "sign_count", nullable = false) var signCount: Long,
    @Column(name = "created_at", nullable = false) val createdAt: Instant,
    @Column(name = "last_used_at", nullable = false) var lastUsedAt: Instant,
)
