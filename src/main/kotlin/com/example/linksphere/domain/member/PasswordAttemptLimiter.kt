package com.example.linksphere.domain.member

import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.ratelimit.RateLimitService
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/**
 * 한 계정의 비밀번호를 맞혀 보는 시도를 15분 5번, 하루 100번으로 제한한다(docs/TRAFFIC-MANAGEMENT.md §7-1-1).
 *
 * 쓰는 순서는 하나다. 비밀번호를 대조하기 **전에** consume을 부르고, 맞으면 clear를 부른다. 대조한 뒤에 세면 동시에 보낸 요청이
 * 모두 "아직 5번이 안 됐다"를 보고 한도를 넘겨 통과한다. 맞으면 지우므로 결국 이어서 틀린 횟수만 남는다.
 *
 * 로그인과 로그인한 뒤의 현재 비밀번호 확인(변경·탈퇴)은 따로 센다 - 켜 둔 기기에서 누가 찍어 봐도 주인이 다른 기기에서 로그인할
 * 수 있어야 한다.
 */
@Component
class PasswordAttemptLimiter(private val rateLimitService: RateLimitService) {

    companion object {
        private val WINDOW = Duration.ofMinutes(15)
        private const val LIMIT = 5

        // 15분마다 5번씩 이어 가면 하루 480번까지 된다. NIST SP 800-63B-4 §3.2.2의 상한 100번을 하루 합계로 쓴다.
        private val DAY_WINDOW = Duration.ofDays(1)
        private const val DAY_LIMIT = 100
    }

    fun consumeLogin(email: String) = consume(loginBucket(email))

    fun clearLogin(email: String) = clear(loginBucket(email))

    fun consumeConfirmation(memberId: UUID) = consume(confirmationBucket(memberId))

    fun clearConfirmation(memberId: UUID) = clear(confirmationBucket(memberId))

    private fun consume(bucket: Bucket) {
        // 하루 상한에 닿았으면 15분 창보다 먼저 막는다 - 15분 창이 먼저 막으면 자정까지 막힌 사람에게 몇 분 뒤라고 알린다.
        // 세지는 않고 보기만 한다. 15분 창에 막힌 시도까지 하루 횟수를 올리면 몇 초 만에 하루 상한이 찬다
        rateLimitService.checkNotExceeded(bucket.day, DAY_LIMIT, DAY_WINDOW)
        rateLimitService.consume(bucket.short, LIMIT, WINDOW)
        rateLimitService.consume(bucket.day, DAY_LIMIT, DAY_WINDOW)
    }

    private fun clear(bucket: Bucket) = rateLimitService.clear(listOf(bucket.short, bucket.day))

    private fun loginBucket(email: String): Bucket {
        val emailHash = SecureToken.hash(EmailNormalizer.normalize(email))

        return Bucket(short = "login-fail:$emailHash", day = "login-fail-day:$emailHash")
    }

    private fun confirmationBucket(memberId: UUID) = Bucket(short = "password-confirm:$memberId", day = "password-confirm-day:$memberId")

    // 두 창의 이름을 나눈다 - UTC 자정에는 두 창의 시작 시각이 같아 같은 이름이면 한 행을 함께 올린다
    private data class Bucket(val short: String, val day: String)
}
