package com.example.linksphere.domain.notification

import com.example.linksphere.domain.member.MemberPurgedEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import java.util.UUID

// 실제로 지워지는지는 AccountPurgeResidueIntegrationTest가 테이블에 남은 행으로 본다(CommentMemberEventListenerTest와 같다)
class NotificationMemberEventListenerTest {

    @Test
    fun `영구 삭제 때 그 회원이 받은 알림을 지운다`() {
        val memberId = UUID.randomUUID()
        val notificationRepository = mock(NotificationRepository::class.java)

        NotificationMemberEventListener(notificationRepository).onMemberPurged(MemberPurgedEvent(memberId))

        verify(notificationRepository).deleteByRecipientId(memberId)
    }
}
