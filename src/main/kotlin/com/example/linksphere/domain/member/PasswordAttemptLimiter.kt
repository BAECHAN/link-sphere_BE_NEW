package com.example.linksphere.domain.member

import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidCredentialsException
import com.example.linksphere.global.exception.PasswordLockedException
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * 한 계정의 비밀번호를 이어서 5번 틀리면 잠근다. 시간이 지나도 풀리지 않고, 메일로 비밀번호를 새로 정해야 풀린다
 * (docs/TRAFFIC-MANAGEMENT.md §7-1-1).
 *
 * 쓰는 순서는 하나다. 비밀번호를 대조하기 **전에** consume을 부르고, 맞으면 clear를 부르고, 틀리면 [wrongPassword]를 던진다. 대조한
 * 뒤에 세면 동시에 보낸 요청이 모두 "아직 5번이 안 됐다"를 보고 한도를 넘겨 통과한다. 맞으면 지우므로 결국 이어서 틀린 횟수만 남는다.
 *
 * 로그인과 로그인한 뒤의 현재 비밀번호 확인(변경·탈퇴)은 따로 센다 - 켜 둔 기기에서 누가 찍어 봐도 주인이 다른 기기에서 로그인할
 * 수 있어야 한다. 관리자 사이트의 로그인도 따로 센다 - 거기서 틀려도 일반 사이트의 로그인은 잠기지 않는다.
 *
 * consume과 clear는 REQUIRES_NEW다. 틀리면 호출한 쪽이 예외를 던져 트랜잭션이 취소되는데, 합류하면 횟수도 함께 취소돼 한 번도
 * 세지지 않는다(RateLimitService와 같은 이유).
 */
@Component
class PasswordAttemptLimiter(private val repository: PasswordAttemptRepository) {

    companion object {
        private const val LIMIT = 5
        private val RETENTION = Duration.ofDays(30)

        /** [attempt]번째로 틀렸을 때 던질 예외. 마지막 번이면 다음 시도를 기다리지 않고 바로 잠겼다고 알린다. */
        fun wrongPassword(attempt: Int, message: String): RuntimeException = if (attempt >= LIMIT) {
            PasswordLockedException(failedAttempts = LIMIT, maxAttempts = LIMIT)
        } else {
            InvalidCredentialsException(message, failedAttempts = attempt, maxAttempts = LIMIT)
        }
    }

    /** 이번이 몇 번째 시도인지 돌려준다. 이미 잠겼으면 던진다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun consumeLogin(email: String): Int = consume(loginKey(email))

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun clearLogin(email: String) {
        repository.deleteByAttemptKeyIn(listOf(loginKey(email)))
    }

    /** 관리자 사이트의 로그인. 이번이 몇 번째 시도인지 돌려준다. 이미 잠겼으면 던진다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun consumeAdminLogin(email: String): Int = consume(adminLoginKey(email))

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun clearAdminLogin(email: String) {
        repository.deleteByAttemptKeyIn(listOf(adminLoginKey(email)))
    }

    /** 이번이 몇 번째 시도인지 돌려준다. 이미 잠겼으면 던진다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun consumeConfirmation(memberId: UUID): Int = consume(confirmationKey(memberId))

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun clearConfirmation(memberId: UUID) {
        repository.deleteByAttemptKeyIn(listOf(confirmationKey(memberId)))
    }

    /** 탈퇴가 끝난 회원의 기록을 지운다. 회원을 지우는 트랜잭션에 합류해, 그쪽이 취소되면 이것도 취소된다. */
    @Transactional
    fun clearMember(memberId: UUID, email: String) {
        repository.deleteByAttemptKeyIn(listOf(loginKey(email), adminLoginKey(email), confirmationKey(memberId)))
    }

    /** 마지막으로 틀린 지 RETENTION이 넘은 행을 지운다. 회원의 잠금은 남긴다. */
    @Transactional
    fun purgeExpired(now: Instant = Instant.now()): Int = repository.deleteStale(now.minus(RETENTION), LIMIT)

    // 던지면 이 트랜잭션이 취소돼 횟수는 LIMIT에 머문다
    private fun consume(key: String): Int {
        val attempt = repository.incrementAndGet(key)

        if (attempt > LIMIT) {
            throw PasswordLockedException(failedAttempts = LIMIT, maxAttempts = LIMIT)
        }

        return attempt
    }

    private fun loginKey(email: String) = "login-fail:${SecureToken.hash(EmailNormalizer.normalize(email))}"

    private fun adminLoginKey(email: String) = "admin-login-fail:${SecureToken.hash(EmailNormalizer.normalize(email))}"

    private fun confirmationKey(memberId: UUID) = "password-confirm:$memberId"
}
