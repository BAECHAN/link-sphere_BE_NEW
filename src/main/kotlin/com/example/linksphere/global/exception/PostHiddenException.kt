package com.example.linksphere.global.exception

import java.util.UUID

/**
 * 운영자가 숨긴 글이라 볼 수 없다. 없는 글([PostNotFoundException])과 같은 404지만 숨겼다고 밝혀, 화면이 [code]로 안내를 가른다.
 * 자세한 이유는 글쓴이만 알아야 해서 싣지 않고, 권리를 침해했다는 요청 때문인지만 가른다.
 */
class PostHiddenException(id: UUID, forRights: Boolean) : RuntimeException("Post is hidden with id: $id") {
    val code = if (forRights) ErrorCode.POST_HIDDEN_FOR_RIGHTS else ErrorCode.POST_HIDDEN
}
