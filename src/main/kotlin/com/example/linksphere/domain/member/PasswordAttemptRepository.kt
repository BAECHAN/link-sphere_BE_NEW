package com.example.linksphere.domain.member

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant

interface PasswordAttemptRepository : JpaRepository<TablePasswordAttempt, String> {

    // 올리고 읽기를 한 문장으로 한다. 동시 요청은 Postgres의 행 잠금으로 줄을 서서 저마다 다른 횟수를 받는다.
    @Query(
        value = "INSERT INTO password_attempts (attempt_key, failed_count, last_failed_at) VALUES (:attemptKey, 1, now()) " +
            "ON CONFLICT (attempt_key) DO UPDATE SET failed_count = password_attempts.failed_count + 1, last_failed_at = now() " +
            "RETURNING failed_count",
        nativeQuery = true,
    )
    fun incrementAndGet(@Param("attemptKey") attemptKey: String): Int

    @Modifying
    @Query(value = "DELETE FROM password_attempts WHERE attempt_key IN (:attemptKeys)", nativeQuery = true)
    fun deleteByAttemptKeyIn(@Param("attemptKeys") attemptKeys: Collection<String>): Int

    // 오래된 행을 지우되 지금 있는 회원의 잠금(limit번 이상)은 남긴다 - 지우면 시간이 지나 저절로 풀리는 셈이 된다.
    // password-confirm 행은 회원만 만들고 탈퇴가 끝날 때 지우므로 모두 회원의 것이다. 해시는 SecureToken.hash와 같은 값이다.
    @Modifying
    @Query(
        value = "DELETE FROM password_attempts a WHERE a.last_failed_at < :cutoff AND NOT (a.failed_count >= :limit AND " +
            "(a.attempt_key LIKE 'password-confirm:%' OR EXISTS (SELECT 1 FROM members m " +
            "WHERE a.attempt_key IN ('login-fail:' || encode(sha256(convert_to(m.email, 'UTF8')), 'hex'), " +
            "'admin-login-fail:' || encode(sha256(convert_to(m.email, 'UTF8')), 'hex')))))",
        nativeQuery = true,
    )
    fun deleteStale(@Param("cutoff") cutoff: Instant, @Param("limit") limit: Int): Int
}
