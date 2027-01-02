package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberRole
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.global.exception.InvalidTokenException
import com.example.linksphere.global.exception.SessionMismatchException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * ArgumentMatchers.any()/eq()는 Kotlin **non-null** 파라미터(TableMemberSession 등)에 쓰면
 * null을 반환해 즉시 NPE가 나고, 그 예외가 Mockito의 매처 스택을 미소비 상태로 남겨 같은
 * JVM에서 도는 무관한 다른 테스트 클래스까지 연쇄로 깨뜨린다(실측 확인). save() 검증은 그
 * 문제를 피해 ArgumentCaptor(캡처만, 비교 안 함)와 concrete 값 + verifyNoMoreInteractions로
 * 한다. 반면 consumeRefreshIfActive/revokeFamily/revokeAllActiveForMember는 파라미터가
 * **nullable**(UUID?/Instant?, MemberSessionRepository.kt 참고)이라 이 문제가 없어
 * any()를 그대로 stub(양쪽 다 any()만 써서 matcher 종류를 안 섞는다)에 쓴다 - 정확히 어떤
 * 값이 넘어갔는지는 필요한 곳에서만 별도 ArgumentCaptor로 검증한다.
 */
@ExtendWith(MockitoExtension::class)
class MemberSessionServiceTest {

    @Mock private lateinit var memberActionTokenRepository: MemberActionTokenRepository

    @Mock private lateinit var memberSessionRepository: MemberSessionRepository

    @Mock private lateinit var memberService: MemberService

    @InjectMocks private lateinit var memberSessionService: MemberSessionService

    private fun session(
        memberId: UUID = UUID.randomUUID(),
        accessTokenHash: String = "any-access-hash",
        refreshTokenHash: String = "any-refresh-hash",
        refreshExpiresAt: Instant = Instant.now().plusSeconds(3600),
        revokedAt: Instant? = null,
        familyId: UUID = UUID.randomUUID(),
    ) = TableMemberSession(
        memberId = memberId,
        accessTokenHash = accessTokenHash,
        refreshTokenHash = refreshTokenHash,
        accessExpiresAt = Instant.now().plusSeconds(3600),
        refreshExpiresAt = refreshExpiresAt,
        revokedAt = revokedAt,
        familyId = familyId,
    )

    // ── createSession ────────────────────────────────────────────

    @Test
    fun `createSession은 새 행을 저장하고 raw 토큰 쌍을 반환한다`() {
        val memberId = UUID.randomUUID()

        val issued = memberSessionService.createSession(memberId)

        val captor = ArgumentCaptor.forClass(TableMemberSession::class.java)
        verify(memberSessionRepository).save(captor.capture())
        val saved = captor.value

        assertEquals(memberId, saved.memberId)
        assertEquals(604800L, issued.refreshExpiresInSeconds)
        // 원문 토큰과 저장된 해시가 다르다 - 원문 자체는 저장하지 않는다.
        assertNotEquals(issued.accessToken, saved.accessTokenHash)
        assertNotEquals(issued.refreshToken, saved.refreshTokenHash)
    }

    // ── rotate ───────────────────────────────────────────────────

    @Test
    fun `rotate는 존재하지 않는 refresh 토큰이면 InvalidTokenException`() {
        val hash = SecureToken.hash("unknown-token")
        `when`(memberSessionRepository.findByRefreshTokenHash(hash)).thenReturn(null)

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate("unknown-token")
        }

        verify(memberSessionRepository).findByRefreshTokenHash(hash)
        verifyNoMoreInteractions(memberSessionRepository)
    }

    @Test
    fun `rotate는 유효한 refresh면 원자적으로 소비 처리하고 같은 family_id로 새 행을 만든다`() {
        val familyId = UUID.randomUUID()
        val memberId = UUID.randomUUID()
        val startedAt = Instant.now().minus(Duration.ofDays(30)).plusSeconds(1000)
        val rawToken = "valid-refresh-token"
        val current = session(
            memberId = memberId,
            refreshTokenHash = SecureToken.hash(rawToken),
            familyId = familyId,
        )
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        // consumeRefreshIfActive가 1(성공)을 반환해야 회전이 진행된다 - 0이면(레이스에서
        // 졌거나 이미 revoke됨) 다른 분기로 빠진다(별도 테스트).
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(1)
        `when`(memberSessionRepository.findFamilyStartedAt(familyId)).thenReturn(startedAt)

        val issued = memberSessionService.rotate(rawToken)

        val idCaptor = ArgumentCaptor.forClass(UUID::class.java)
        verify(memberSessionRepository).consumeRefreshIfActive(idCaptor.capture(), any())
        assertEquals(current.id, idCaptor.value)

        val newSessionCaptor = ArgumentCaptor.forClass(TableMemberSession::class.java)
        verify(memberSessionRepository).save(newSessionCaptor.capture())
        val newSession = newSessionCaptor.value

        assertEquals(memberId, newSession.memberId)
        assertEquals(familyId, newSession.familyId)
        // 로그인한 지 30일이 되는 때까지만 늘어난다. access 만료도 그때를 넘지 않는다(남은 1000초가 1시간보다 짧다).
        assertEquals(startedAt.plus(Duration.ofDays(30)), newSession.refreshExpiresAt)
        assertEquals(startedAt.plus(Duration.ofDays(30)), newSession.accessExpiresAt)

        assertNotEquals(0L, issued.refreshExpiresInSeconds)
        // revokeFamily는 호출되지 않는다 - 정상 회전이지 재사용/레이스가 아니다.
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
        // 유예 판정은 소비에 졌을 때만 한다.
        verify(memberSessionRepository, never()).findRevokedAtById(any())
    }

    @Test
    fun `rotate는 회전된 지 유예(10초)가 지난 refresh가 다시 오면 같은 계열 전체를 폐기하고 예외를 던진다`() {
        val familyId = UUID.randomUUID()
        val rawToken = "reused-token"
        val current = session(
            refreshTokenHash = SecureToken.hash(rawToken),
            familyId = familyId,
        )
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        // 0 = 조건부 UPDATE가 아무 행도 못 건드림 - 이미 revoke돼 있었다.
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().minusSeconds(11))

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken)
        }

        val familyCaptor = ArgumentCaptor.forClass(UUID::class.java)
        verify(memberSessionRepository).revokeFamily(familyCaptor.capture(), any())
        assertEquals(familyId, familyCaptor.value)

        // 소비 실패로 끝나므로 새 세션은 저장되지 않는다. 유예 밖이라 계열 생존 여부도 묻지 않는다.
        verify(memberSessionRepository, never()).save(any())
        verify(memberSessionRepository, never()).countActiveInFamily(any(), any())
    }

    @Test
    fun `rotate는 유예 안에 다시 온 refresh면(여러 탭 동시 갱신) 계열을 폐기하지 않고 같은 계열로 새 행을 만든다`() {
        val familyId = UUID.randomUUID()
        val memberId = UUID.randomUUID()
        val startedAt = Instant.now().minus(Duration.ofDays(30)).plusSeconds(1000)
        val rawToken = "raced-token"
        // 처음 읽은 엔티티는 이긴 쪽 커밋 전 값이라 revokedAt이 null이다 - 판정은 이 값이 아니라
        // DB에서 다시 읽은 값(findRevokedAtById)으로 해야 한다.
        val current = session(
            memberId = memberId,
            refreshTokenHash = SecureToken.hash(rawToken),
            familyId = familyId,
        )
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().minusSeconds(3))
        `when`(memberSessionRepository.countActiveInFamily(any(), any())).thenReturn(1L)
        `when`(memberSessionRepository.findFamilyStartedAt(familyId)).thenReturn(startedAt)

        val issued = memberSessionService.rotate(rawToken)

        val newSessionCaptor = ArgumentCaptor.forClass(TableMemberSession::class.java)
        verify(memberSessionRepository).save(newSessionCaptor.capture())
        val newSession = newSessionCaptor.value

        assertEquals(memberId, newSession.memberId)
        assertEquals(familyId, newSession.familyId)
        // 정상 회전과 같은 만료 규칙 - 로그인한 지 30일이 되는 때까지만 늘어나고 access도 그때를 넘지 않는다.
        assertEquals(startedAt.plus(Duration.ofDays(30)), newSession.refreshExpiresAt)
        assertEquals(startedAt.plus(Duration.ofDays(30)), newSession.accessExpiresAt)
        assertNotEquals(0L, issued.refreshExpiresInSeconds)
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
    }

    @Test
    fun `rotate는 유예 안이어도 계열이 이미 폐기됐으면(로그아웃 등) 계열 폐기와 예외로 끝난다`() {
        val rawToken = "token-after-logout"
        val current = session(refreshTokenHash = SecureToken.hash(rawToken))
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().minusSeconds(3))
        `when`(memberSessionRepository.countActiveInFamily(any(), any())).thenReturn(0L)

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken)
        }

        verify(memberSessionRepository).revokeFamily(any(), any())
        verify(memberSessionRepository, never()).save(any())
    }

    @Test
    fun `rotate는 소비에 졌는데 revokedAt이 비어 있으면 재사용으로 보고 계열을 폐기한다`() {
        val rawToken = "unknown-state-token"
        val current = session(refreshTokenHash = SecureToken.hash(rawToken))
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(null)

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken)
        }

        verify(memberSessionRepository).revokeFamily(any(), any())
        verify(memberSessionRepository, never()).save(any())
    }

    @Test
    fun `rotate는 revokedAt이 now보다 조금 미래여도(서버 간 시계 오차) 유예로 본다`() {
        val rawToken = "clock-skew-token"
        val current = session(refreshTokenHash = SecureToken.hash(rawToken))
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().plusMillis(500))
        `when`(memberSessionRepository.countActiveInFamily(any(), any())).thenReturn(1L)

        memberSessionService.rotate(rawToken)

        verify(memberSessionRepository).save(ArgumentCaptor.forClass(TableMemberSession::class.java).capture())
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
    }

    @Test
    fun `rotate는 만료된 refresh면(revoke는 안 됐지만) 예외를 던지고 계열을 폐기하지 않는다`() {
        val rawToken = "expired-token"
        val expired = session(
            refreshTokenHash = SecureToken.hash(rawToken),
            refreshExpiresAt = Instant.now().minusSeconds(1),
        )
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(expired)

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken)
        }

        // revokeFamily도 save도 호출되지 않는다 - 찾기 조회 하나만 있어야 한다.
        verify(memberSessionRepository).findByRefreshTokenHash(SecureToken.hash(rawToken))
        verifyNoMoreInteractions(memberSessionRepository)
    }

    // ── rotate: refresh에 실린 X-Access-Token의 회원 확인 ───────────────
    // 같은 브라우저의 다른 탭에서 다른 계정으로 로그인해 공유 쿠키가 바뀐 경우 발급하지 않는다(requireSameMember).
    // findByAccessTokenHash는 파라미터가 non-null String이라 any() 대신 실제 해시 값으로 stub하고, "호출 안 됨"은
    // anyString()(빈 문자열을 돌려줘 Kotlin null 체크에 안 걸린다)으로 검증한다(위 클래스 주석 참고).

    private fun stubActiveRefresh(rawToken: String, memberId: UUID, familyId: UUID = UUID.randomUUID()) {
        val current = session(memberId = memberId, refreshTokenHash = SecureToken.hash(rawToken), familyId = familyId)
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(1)
    }

    @Test
    fun `rotate는 힌트 토큰의 회원이 refresh의 회원과 다르면 발급하지 않고 SessionMismatchException`() {
        val rawToken = "cookie-of-member-b"
        stubActiveRefresh(rawToken, memberId = UUID.randomUUID())
        val hint = "access-of-member-a"
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(hint)))
            .thenReturn(session(memberId = UUID.randomUUID()))

        assertThrows(SessionMismatchException::class.java) {
            memberSessionService.rotate(rawToken, hint)
        }

        // 새 행이 없다 - 앞서 한 소비(consumeRefreshIfActive)는 예외로 트랜잭션이 롤백돼 되돌아간다(실제 롤백은
        // MemberSessionServiceIntegrationTest가 Postgres에서 확인한다)
        verify(memberSessionRepository, never()).save(any())
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
    }

    @Test
    fun `rotate는 힌트 토큰이 같은 회원의 다른 계열이어도(재로그인·비밀번호 변경) 쿠키의 계열로 발급한다`() {
        val memberId = UUID.randomUUID()
        val familyId = UUID.randomUUID()
        val rawToken = "cookie-new-family"
        stubActiveRefresh(rawToken, memberId, familyId)
        val hint = "access-old-family"
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(hint)))
            .thenReturn(session(memberId = memberId, familyId = UUID.randomUUID()))

        memberSessionService.rotate(rawToken, hint)

        val newSessionCaptor = ArgumentCaptor.forClass(TableMemberSession::class.java)
        verify(memberSessionRepository).save(newSessionCaptor.capture())
        assertEquals(memberId, newSessionCaptor.value.memberId)
        assertEquals(familyId, newSessionCaptor.value.familyId)
    }

    @Test
    fun `rotate는 힌트가 없거나 비어 있으면 확인하지 않고 발급한다(새로고침 직후 refresh)`() {
        for (hint in listOf(null, "", "   ")) {
            val rawToken = "cookie-without-hint-${hint?.length}"
            stubActiveRefresh(rawToken, memberId = UUID.randomUUID())

            memberSessionService.rotate(rawToken, hint)
        }

        verify(memberSessionRepository, never()).findByAccessTokenHash(anyString())
        verify(memberSessionRepository, times(3)).save(any())
    }

    @Test
    fun `rotate는 모르는 힌트 토큰이면 확인을 건너뛰고 발급한다`() {
        val rawToken = "cookie-unknown-hint"
        stubActiveRefresh(rawToken, memberId = UUID.randomUUID())
        val hint = "garbage-access"
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(hint))).thenReturn(null)

        memberSessionService.rotate(rawToken, hint)

        verify(memberSessionRepository).save(ArgumentCaptor.forClass(TableMemberSession::class.java).capture())
    }

    @Test
    fun `rotate는 유예 안 재사용 경로에서도 힌트 회원이 다르면 발급하지 않는다`() {
        val rawToken = "raced-cookie-of-member-b"
        val current = session(refreshTokenHash = SecureToken.hash(rawToken))
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().minusSeconds(3))
        `when`(memberSessionRepository.countActiveInFamily(any(), any())).thenReturn(1L)
        val hint = "access-of-member-a"
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(hint)))
            .thenReturn(session(memberId = UUID.randomUUID()))

        assertThrows(SessionMismatchException::class.java) {
            memberSessionService.rotate(rawToken, hint)
        }

        verify(memberSessionRepository, never()).save(any())
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
    }

    @Test
    fun `rotate는 유예 밖 재사용이면 힌트 회원이 달라도 기존대로 계열을 폐기하고 InvalidTokenException - 회원 확인으로 탐지를 피할 수 없다`() {
        val rawToken = "stolen-rotated-cookie"
        val current = session(refreshTokenHash = SecureToken.hash(rawToken))
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(current)
        `when`(memberSessionRepository.consumeRefreshIfActive(any(), any())).thenReturn(0)
        `when`(memberSessionRepository.findRevokedAtById(any())).thenReturn(Instant.now().minusSeconds(11))

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken, "access-of-other-member")
        }

        verify(memberSessionRepository).revokeFamily(any(), any())
        // 회원 확인은 판정을 마친 뒤 발급 직전에만 한다 - 재사용 탐지 경로에서는 힌트를 보지도 않는다
        verify(memberSessionRepository, never()).findByAccessTokenHash(anyString())
    }

    @Test
    fun `rotate는 만료된 refresh면 힌트를 조회하지 않고 InvalidTokenException`() {
        val rawToken = "expired-cookie"
        val expired = session(
            refreshTokenHash = SecureToken.hash(rawToken),
            refreshExpiresAt = Instant.now().minusSeconds(1),
        )
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(expired)

        assertThrows(InvalidTokenException::class.java) {
            memberSessionService.rotate(rawToken, "access-of-other-member")
        }

        verify(memberSessionRepository).findByRefreshTokenHash(SecureToken.hash(rawToken))
        verifyNoMoreInteractions(memberSessionRepository)
    }

    // ── revokeByRefreshToken (로그아웃, 이 기기만) ───────────────────

    @Test
    fun `revokeByRefreshToken은 토큰이 없으면 아무 일도 하지 않는다`() {
        memberSessionService.revokeByRefreshToken(null)
        memberSessionService.revokeByRefreshToken("")

        verifyNoInteractions(memberSessionRepository)
    }

    @Test
    fun `revokeByRefreshToken은 못 찾으면 아무 일도 하지 않는다`() {
        val hash = SecureToken.hash("unknown")
        `when`(memberSessionRepository.findByRefreshTokenHash(hash)).thenReturn(null)

        memberSessionService.revokeByRefreshToken("unknown")

        verify(memberSessionRepository).findByRefreshTokenHash(hash)
        verifyNoMoreInteractions(memberSessionRepository)
    }

    @Test
    fun `revokeByRefreshToken은 찾으면 그 행 하나가 아니라 같은 계열 전체를 폐기한다`() {
        // 회전 유예로 한 계열에 활성 행이 둘 이상일 수 있다 - 행 하나만 폐기하면 나머지 행의
        // access(최대 1시간)와 FCM 생존 판정이 로그아웃 뒤에도 남는다.
        val rawToken = "some-token"
        val familyId = UUID.randomUUID()
        val target = session(refreshTokenHash = SecureToken.hash(rawToken), familyId = familyId)
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(target)

        memberSessionService.revokeByRefreshToken(rawToken)

        val familyCaptor = ArgumentCaptor.forClass(UUID::class.java)
        verify(memberSessionRepository).revokeActiveInFamily(familyCaptor.capture(), any())
        assertEquals(familyId, familyCaptor.value)
        verify(memberSessionRepository, never()).save(any())
        verify(memberSessionRepository, never()).revokeFamily(any(), any())
    }

    @Test
    fun `revokeByRefreshToken은 이미 revoke된 행이어도 같은 계열의 남은 활성 행을 폐기한다`() {
        // 회전 응답을 못 받은 브라우저는 이미 회전된 행을 가리키는 쿠키로 로그아웃할 수 있다 -
        // 그 행만 보고 멈추면 같은 계열의 살아있는 후속 행이 남는다.
        val rawToken = "some-token"
        val familyId = UUID.randomUUID()
        val alreadyRevoked =
            session(refreshTokenHash = SecureToken.hash(rawToken), revokedAt = Instant.now(), familyId = familyId)
        `when`(memberSessionRepository.findByRefreshTokenHash(SecureToken.hash(rawToken))).thenReturn(alreadyRevoked)

        memberSessionService.revokeByRefreshToken(rawToken)

        val familyCaptor = ArgumentCaptor.forClass(UUID::class.java)
        verify(memberSessionRepository).revokeActiveInFamily(familyCaptor.capture(), any())
        assertEquals(familyId, familyCaptor.value)
        verify(memberSessionRepository, never()).save(any())
    }

    // ── revokeAllForMember (로그아웃 전체·비밀번호변경·탈퇴에서 사용) ──

    @Test
    fun `revokeAllForMember는 해당 회원의 활성 세션을 한 쿼리로 폐기한다`() {
        val memberId = UUID.randomUUID()

        memberSessionService.revokeAllForMember(memberId)

        val memberCaptor = ArgumentCaptor.forClass(UUID::class.java)
        val nowCaptor = ArgumentCaptor.forClass(Instant::class.java)
        verify(memberSessionRepository).revokeAllActiveForMember(memberCaptor.capture(), nowCaptor.capture())
        assertEquals(memberId, memberCaptor.value)
    }

    // ── checkAccessToken (SessionAuthenticationFilter가 매 요청마다 호출) ──

    @Test
    fun `checkAccessToken은 못 찾으면 Invalid`() {
        val hash = SecureToken.hash("unknown")
        `when`(memberSessionRepository.findByAccessTokenHash(hash)).thenReturn(null)

        val result = memberSessionService.checkAccessToken("unknown")

        assertEquals(AccessTokenCheck.Invalid, result)
    }

    @Test
    fun `checkAccessToken은 revoke됐지만 자연 만료 전이면 Expired(회전한 다른 탭 대비, Invalid 아님)`() {
        // 회전은 이전 행의 revokedAt을 채우지만 access 자체는 원래 accessExpiresAt까지
        // 유효했어야 한다 - 여기서 Invalid를 주면 다른 탭이 즉시 로그아웃된다(PR #42 리뷰).
        // Expired를 주면 FE가 공유 refresh 쿠키로 조용히 회복을 시도한다.
        val rawToken = "revoked-but-not-expired"
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(rawToken)))
            .thenReturn(session(accessTokenHash = SecureToken.hash(rawToken), revokedAt = Instant.now()))

        val result = memberSessionService.checkAccessToken(rawToken)

        assertEquals(AccessTokenCheck.Expired, result)
        verifyNoInteractions(memberService)
    }

    @Test
    fun `checkAccessToken은 만료된 행이면 Expired`() {
        val rawToken = "expired"
        val expired = TableMemberSession(
            memberId = UUID.randomUUID(),
            accessTokenHash = SecureToken.hash(rawToken),
            refreshTokenHash = "refresh-hash",
            accessExpiresAt = Instant.now().minusSeconds(1),
            refreshExpiresAt = Instant.now().plusSeconds(3600),
            familyId = UUID.randomUUID(),
        )
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(rawToken))).thenReturn(expired)

        val result = memberSessionService.checkAccessToken(rawToken)

        assertEquals(AccessTokenCheck.Expired, result)
        // 역할은 살아 있는 세션일 때만 member에 묻는다
        verifyNoInteractions(memberService)
    }

    @Test
    fun `checkAccessToken은 유효한 행이면 memberId·familyId·회원 역할을 담은 Valid`() {
        val rawToken = "valid"
        val memberId = UUID.randomUUID()
        val familyId = UUID.randomUUID()
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(rawToken)))
            .thenReturn(session(memberId = memberId, accessTokenHash = SecureToken.hash(rawToken), familyId = familyId))
        `when`(memberService.findRole(memberId)).thenReturn(MemberRole.DEMO)

        val result = memberSessionService.checkAccessToken(rawToken)

        assertEquals(AccessTokenCheck.Valid(memberId, familyId, MemberRole.DEMO), result)
    }

    // 세션은 FK cascade로 회원과 함께 지워져 실제로는 오지 않는 경우다 - 온다면 모르는 토큰과 같게 다룬다
    @Test
    fun `checkAccessToken은 세션은 유효한데 회원 역할을 못 찾으면 Invalid`() {
        val rawToken = "orphan"
        val memberId = UUID.randomUUID()
        `when`(memberSessionRepository.findByAccessTokenHash(SecureToken.hash(rawToken)))
            .thenReturn(session(memberId = memberId, accessTokenHash = SecureToken.hash(rawToken)))
        `when`(memberService.findRole(memberId)).thenReturn(null)

        assertEquals(AccessTokenCheck.Invalid, memberSessionService.checkAccessToken(rawToken))
    }

    // ── purgeExpired ─────────────────────────────────────────────

    // 짧으면 살아 있는 로그인의 첫 행이 지워져 "로그인한 때부터 최대 30일"이 뒤로 밀린다(MemberSessionRepository.findFamilyStartedAt)
    @Test
    fun `세션 행은 어느 사이트의 로그인 최대 기간보다도 오래 둔다`() {
        SessionSite.entries.forEach { site ->
            assertTrue(MemberSessionService.RETENTION > site.maxLifetime, "$site 의 최대 기간은 ${site.maxLifetime}")
        }
    }
}
