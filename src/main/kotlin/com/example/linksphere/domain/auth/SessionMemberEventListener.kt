package com.example.linksphere.domain.auth

import com.example.linksphere.domain.member.MemberDeletionRequestedEvent
import com.example.linksphere.domain.member.MemberPurgedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 회원의 탈퇴 단계가 바뀌면 그 회원의 세션을 모두 폐기하고, 탈퇴가 끝나면 관리자 로그인의 패스키와 복구 코드도 지운다(member의
 * MemberEvents.kt).
 * 발행한 쪽(AccountDeletionService)의 트랜잭션 안에서 실행돼야 해서 트랜잭션이 없으면 실패한다(MANDATORY).
 */
@Component
class SessionMemberEventListener(
    private val memberSessionService: MemberSessionService,
    private val adminPasskeyRepository: AdminPasskeyRepository,
    private val adminRecoveryCodeRepository: AdminRecoveryCodeRepository,
) {

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    fun onMemberDeletionRequested(event: MemberDeletionRequestedEvent) {
        memberSessionService.revokeAllForMember(event.memberId)
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    fun onMemberPurged(event: MemberPurgedEvent) {
        memberSessionService.revokeAllForMember(event.memberId)
        adminPasskeyRepository.deleteByMemberId(event.memberId)
        adminRecoveryCodeRepository.deleteByMemberId(event.memberId)
    }
}
