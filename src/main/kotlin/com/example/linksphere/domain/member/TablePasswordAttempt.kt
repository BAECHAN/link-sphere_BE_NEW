package com.example.linksphere.domain.member

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

// 쓰기는 모두 PasswordAttemptRepository의 SQL로 한다. 이메일은 솔트 없는 해시로 들어가므로 개인정보로 다룬다(docs/DATA-PROTECTION.md).
@Entity
@Table(name = "password_attempts")
class TablePasswordAttempt(
    @Id @Column(name = "attempt_key", nullable = false, length = 200) val attemptKey: String,
    @Column(name = "failed_count", nullable = false) val failedCount: Int,
    @Column(name = "last_failed_at", nullable = false) val lastFailedAt: Instant,
)
