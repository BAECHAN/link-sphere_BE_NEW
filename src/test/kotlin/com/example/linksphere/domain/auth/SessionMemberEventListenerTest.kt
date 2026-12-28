package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberDeletionRequestedEvent
import com.example.linksphere.domain.member.MemberPurgedEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import java.util.UUID

// 트랜잭션 표시(MANDATORY)는 프록시가 있어야 동작하므로 여기서는 보지 않는다 - 실제로 지워지는지는
// AccountPurgeResidueIntegrationTest가 테이블에 남은 행으로 본다.
class SessionMemberEventListenerTest {

    @Test
    fun `탈퇴 신청과 영구 삭제 때 세션을 모두 폐기한다`() {
        val memberId = UUID.randomUUID()
        val memberSessionService = mock(MemberSessionService::class.java)
        val listener = SessionMemberEventListener(memberSessionService, mock(AdminPasskeyRepository::class.java), mock(AdminRecoveryCodeRepository::class.java))

        listener.onMemberDeletionRequested(MemberDeletionRequestedEvent(memberId))
        listener.onMemberPurged(MemberPurgedEvent(memberId))

        verify(memberSessionService, times(2)).revokeAllForMember(memberId)
    }
}
