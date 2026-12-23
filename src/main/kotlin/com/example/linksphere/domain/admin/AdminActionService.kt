package com.example.linksphere.domain.admin

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 관리자가 한 일을 남긴다. 관리 기능은 그 데이터를 가진 도메인이 만들고 여기에는 기록만 맡긴다 - 이 패키지는 다른 도메인을 참조하지 않는다.
 */
@Service
@Transactional(readOnly = true)
class AdminActionService(private val adminActionRepository: AdminActionRepository) {

    /** 부르는 쪽의 트랜잭션에 합류한다 - 그 일이 취소되면 기록도 남지 않는다. */
    @Transactional
    fun record(actorId: UUID, action: AdminActionType, targetType: AdminActionTarget, targetIds: List<UUID>, createdAt: Instant) {
        adminActionRepository.saveAll(
            targetIds.map { TableAdminAction(actorId = actorId, action = action, targetType = targetType, targetId = it, createdAt = createdAt) },
        )
    }
}
