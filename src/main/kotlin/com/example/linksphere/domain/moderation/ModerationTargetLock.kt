package com.example.linksphere.domain.moderation

import com.example.linksphere.global.common.AdvisoryLock
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * 같은 글이나 댓글에 하는 일(신고, 신고 닫기, 숨기기, 되돌리기, 완전히 지우기, 이의와 답)을 한 줄로 세운다. 대상을 읽기 전에 부른다 - 뒤에 온 요청이 앞의
 * 결과를 보고 판단하게 하려는 것이다. 여럿을 잠글 때는 서로 기다리지 않게 id 순서로 부른다.
 */
@Component
class ModerationTargetLock(private val advisoryLock: AdvisoryLock) {

    fun lockForTransaction(targetType: ModerationTarget, targetId: UUID) {
        advisoryLock.lockForTransaction("moderation:$targetType:$targetId")
    }
}
