package com.example.linksphere.global.exception

import java.util.UUID

/** 이미 답했거나, 대상을 되돌려 답할 필요가 없어진 이의에 답하려 할 때. 다른 탭에서 먼저 처리한 경우다. */
class AppealNotPendingException(hideId: UUID) : RuntimeException("Appeal is not pending: $hideId")
