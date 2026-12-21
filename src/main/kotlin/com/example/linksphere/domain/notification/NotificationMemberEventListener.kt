package com.example.linksphere.domain.notification

import com.example.linksphere.domain.member.MemberPurgedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 회원이 영구 삭제되면 그 회원이 받은 알림을 지운다(member의 MemberEvents.kt). 그 회원이 쓴 댓글로 남이 받은 알림은 남고,
 * 쓴 사람이 "탈퇴한 사용자"로 보인다.
 * 발행한 쪽의 트랜잭션 안에서 실행돼야 해서 트랜잭션이 없으면 실패한다(MANDATORY).
 */
@Component
class NotificationMemberEventListener(private val notificationRepository: NotificationRepository) {

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    fun onMemberPurged(event: MemberPurgedEvent) {
        notificationRepository.deleteByRecipientId(event.memberId)
    }
}
