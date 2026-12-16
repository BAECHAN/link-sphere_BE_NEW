package com.example.linksphere.global.ratelimit

import com.example.linksphere.global.exception.RateLimitExceededException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant

/**
 * 고정 윈도(fixed window) 카운터 기반 레이트리밋. bucketKey·limit·window 외엔 아무 도메인
 * 지식이 없는 범용 유틸이다 - 로그인·가입·글 등록이 뭔지 모르고, 저장소(RateLimitRepository·
 * TableRateLimit)도 같은 패키지에 둔다. 테이블 이름 auth_rate_limits는 auth 전용이던 시절(Phase 2)의
 * 이름을 그대로 쓴다 - 이름을 바꾸려면 DB 마이그레이션이 필요해 클래스 이름만 바꿨다.
 *
 * 끝난 윈도 행은 account-purge 잡이 purgeExpired로 지운다 - bucketKey에 이메일 해시와 IP 원문이
 * 들어가 쌓아 둘 이유가 없다(docs/DATA-PROTECTION.md).
 *
 * 두 가지 쓰는 법이 있다:
 * - checkNotExceeded + recordHit: "실패만 센다"처럼 확인과 기록 사이에 조건이 끼는 경우(로그인의 IP 한도).
 *   확인과 기록이 분리돼 있어 병렬 요청이 한꺼번에 들어오면 한도를 넘겨 통과할 수 있다.
 * - consume / tryConsume: 시도 자체를 세는 경우. 먼저 기록(upsert)하고 같은 트랜잭션에서 다시
 *   읽는다 - Postgres가 upsert한 행을 커밋까지 잠가 병렬 요청이 차례로 줄을 서므로 위 경쟁이 없다.
 *
 * 기록을 바꾸는 메서드(recordHit·consume·tryConsume·clear)는 모두 REQUIRES_NEW다 - 호출부는 기록 직후
 * 예외를 던지는 경우가 많다(로그인 실패 → InvalidCredentialsException, 가입 중복 →
 * DuplicateMemberException). 호출부 트랜잭션에 합류하면 그 롤백에 카운터 기록까지 함께
 * 취소돼, 겉으로는 한도가 있는데 실제로는 한 번도 세지지 않는다(2026-10-03 운영에서 로그인
 * 실패 7회가 모두 401로 통과하는 것으로 확인). MemberSessionRepository.revokeFamily와 같은
 * 이유·같은 해법이다. 별도 트랜잭션이라 upsert 행 잠금도 호출부가 끝날 때까지가 아니라 이
 * 메서드가 끝날 때 풀린다.
 */
@Service
class RateLimitService(private val repository: RateLimitRepository) {

    companion object {
        private const val EXCEEDED_MESSAGE = "Too many requests, please try again later"

        // 지금 가장 긴 윈도(조회 기록·비밀번호 시도의 24시간)와 같다. purgeExpired는 윈도 시작이 이 값보다 오래된 행만 지워, 같으면 끝난
        // 윈도만 지워지고 진행 중인 윈도는 남는다. 더 긴 윈도를 쓰게 되면 그만큼 늘린다.
        private val RETENTION = Duration.ofDays(1)
    }

    /** bucketKey가 null이면(IP를 특정할 수 없는 등) 아무 것도 하지 않고 통과시킨다. */
    @Transactional(readOnly = true)
    fun checkNotExceeded(bucketKey: String?, limit: Int, window: Duration) {
        if (bucketKey == null) return

        val windowStart = floorToWindow(Instant.now(), window)
        val hitCount = repository.findByBucketKeyAndWindowStart(bucketKey, windowStart)?.hitCount ?: 0
        if (hitCount >= limit) {
            throw RateLimitExceededException(EXCEEDED_MESSAGE, retryAfterSeconds(windowStart, window))
        }
    }

    /** bucketKey가 null이면 아무 것도 하지 않는다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun recordHit(bucketKey: String?, window: Duration) {
        if (bucketKey == null) return

        val windowStart = floorToWindow(Instant.now(), window)
        repository.incrementHit(bucketKey, windowStart)
    }

    /** 1회 기록하고, 이번 기록으로 한도를 넘었으면 던진다. bucketKey가 null이면 통과시킨다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun consume(bucketKey: String?, limit: Int, window: Duration) {
        if (bucketKey == null) return

        val windowStart = floorToWindow(Instant.now(), window)
        if (incrementAndGet(bucketKey, windowStart) > limit) {
            throw RateLimitExceededException(EXCEEDED_MESSAGE, retryAfterSeconds(windowStart, window))
        }
    }

    /**
     * consume과 같지만 던지지 않고 한도 안이면 true를 돌려준다 - 초과해도 요청을 막지 않고
     * 비싼 부분만 건너뛰는(강등) 호출부용. bucketKey가 null이면 true.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun tryConsume(bucketKey: String?, limit: Int, window: Duration): Boolean {
        if (bucketKey == null) return true

        val windowStart = floorToWindow(Instant.now(), window)
        return incrementAndGet(bucketKey, windowStart) <= limit
    }

    /** 이 버킷들의 기록을 지워 0번부터 다시 세게 한다 - 비밀번호를 맞힌 뒤처럼 앞선 시도를 더는 셀 이유가 없을 때. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun clear(bucketKeys: Collection<String>) {
        repository.deleteByBucketKeyIn(bucketKeys)
    }

    /** 시작한 지 RETENTION이 넘은 윈도의 행을 지우고 지운 행 수를 돌려준다. */
    @Transactional
    fun purgeExpired(now: Instant = Instant.now()): Int = repository.deleteOlderThan(now.minus(RETENTION))

    private fun incrementAndGet(bucketKey: String, windowStart: Instant): Int {
        repository.incrementHit(bucketKey, windowStart)
        return repository.findHitCount(bucketKey, windowStart) ?: 0
    }

    private fun floorToWindow(now: Instant, window: Duration): Instant {
        val windowSeconds = window.seconds
        return Instant.ofEpochSecond((now.epochSecond / windowSeconds) * windowSeconds)
    }

    // 고정 윈도라 이번 윈도가 끝나는 시점이 곧 다시 시도할 수 있는 시점이다.
    private fun retryAfterSeconds(windowStart: Instant, window: Duration): Long {
        val remaining = Duration.between(Instant.now(), windowStart.plus(window))
        return remaining.seconds.coerceAtLeast(1)
    }
}
