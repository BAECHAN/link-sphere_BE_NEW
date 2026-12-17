package com.example.linksphere.domain.member

import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant

// findFirstByIsBotTrue는 @Query라 메서드 이름의 First가 무시되고 단건으로 실행된다. 봇이 두 행이면 LIMIT 없는 쿼리는
// IncorrectResultSizeDataAccessException을 던져 피드 크롤링 전체가 멈춘다 - 실제 Postgres로 두 행을 넣어 본다.
@PostgresIntegrationTest
class MemberRepositoryIntegrationTest {

    @Autowired private lateinit var memberRepository: MemberRepository

    @Test
    fun `봇 회원이 두 명이어도 가장 먼저 만든 봇 하나를 돌려준다`() {
        val first =
            memberRepository.saveAndFlush(
                TableMember(email = "bot1@example.com", password = "enc", nickname = "bot1", isBot = true, createdAt = Instant.parse("2026-01-01T00:00:00Z")),
            )
        memberRepository.saveAndFlush(
            TableMember(email = "bot2@example.com", password = "enc", nickname = "bot2", isBot = true, createdAt = Instant.parse("2026-02-01T00:00:00Z")),
        )

        assertEquals(first.id, memberRepository.findFirstByIsBotTrue()?.id)
    }

    // 글 목록의 닉네임 필터가 쓰는 조회 - 예전에는 글 쿼리 안의 서브쿼리였다. 대소문자를 가리지 않고, 탈퇴 신청 중인 회원은
    // 닉네임이 남아 있어도 빠진다. 익명화된 회원은 닉네임이 null이라 걸리지 않는다.
    @Test
    fun `닉네임 패턴 조회는 대소문자를 가리지 않고 탈퇴 신청 중인 회원과 익명화된 회원을 뺀다`() {
        val upper = memberRepository.saveAndFlush(TableMember(email = "u@example.com", password = "enc", nickname = "DevKim"))
        val lower = memberRepository.saveAndFlush(TableMember(email = "l@example.com", password = "enc", nickname = "kimdev"))
        memberRepository.saveAndFlush(TableMember(email = "p@example.com", password = "enc", nickname = "kimpending", deletionRequestedAt = Instant.now()))
        memberRepository.saveAndFlush(TableMember(email = "d@example.com", password = "enc", nickname = null, deletedAt = Instant.now()))
        memberRepository.saveAndFlush(TableMember(email = "o@example.com", password = "enc", nickname = "other"))

        assertEquals(setOf(upper.id, lower.id), memberRepository.findIdsByNicknamePattern("%kim%").toSet())
    }

    // 호출부(MemberService.findIdsByNicknameContaining)가 `!`로 이스케이프한 %·_는 와일드카드가 아니라 글자다
    @Test
    fun `닉네임 패턴에서 이스케이프한 기호는 그 글자가 든 닉네임만 찾는다`() {
        val underscore = memberRepository.saveAndFlush(TableMember(email = "w@example.com", password = "enc", nickname = "a_c"))
        val percent = memberRepository.saveAndFlush(TableMember(email = "x@example.com", password = "enc", nickname = "a%c"))
        memberRepository.saveAndFlush(TableMember(email = "y@example.com", password = "enc", nickname = "abc"))

        assertEquals(listOf(underscore.id), memberRepository.findIdsByNicknamePattern("%a!_c%"))
        assertEquals(listOf(percent.id), memberRepository.findIdsByNicknamePattern("%!%%"))
    }

    @Test
    fun `봇 id 조회는 봇 회원만 모두 돌려준다`() {
        val bot1 = memberRepository.saveAndFlush(TableMember(email = "bot1@example.com", password = "enc", nickname = "bot1", isBot = true))
        val bot2 = memberRepository.saveAndFlush(TableMember(email = "bot2@example.com", password = "enc", nickname = "bot2", isBot = true))
        memberRepository.saveAndFlush(TableMember(email = "human@example.com", password = "enc", nickname = "human"))

        assertEquals(setOf(bot1.id, bot2.id), memberRepository.findBotIds().toSet())
    }
}
