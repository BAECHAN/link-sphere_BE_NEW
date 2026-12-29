package com.example.linksphere.domain.post

import com.example.linksphere.global.exception.PostHiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import java.util.UUID

/**
 * 누가 글을 볼 수 있는가(docs/BE-ARCHITECTURE.md §7-10). 비공개 글과 운영자가 숨긴 글은 글쓴이에게만 보인다. 남에게 비공개 글은 "없음"
 * (404 POST_NOT_FOUND)으로 답해 존재 자체를 숨기고, 숨긴 글은 숨겼다고 밝힌다(404 POST_HIDDEN).
 *
 * 글 하나를 읽거나 쓰는 곳은 requireVisible(예외)이나 isVisible(Boolean)을, 목록 쿼리는 VISIBLE_CONDITION·PUBLIC_CONDITION(JPQL)과 visiblePredicate(Criteria)를 쓴다.
 * 모두 같은 조건이라 한쪽을 고치면 나머지도 고친다. post 밖에서는 직접 부르지 않고 PostLookupService에 글 id로 묻는다.
 */
object PostVisibility {

    // 누구에게나 보이는 글. 비로그인이 볼 수 있는 것은 이것뿐이다
    const val PUBLIC_CONDITION = "(p.isPrivate = false AND p.hiddenReason IS NULL)"

    // :viewerId에게 보이는 글. 데모 계정이 쓴 숨긴 글은 글쓴이에게도 보이지 않는다(TablePost.hiddenFromAuthor)
    const val VISIBLE_CONDITION = "($PUBLIC_CONDITION OR (p.userId = :viewerId AND p.hiddenFromAuthor = false))"

    // viewerId가 null이면 비로그인이다
    fun visiblePredicate(cb: CriteriaBuilder, post: Root<TablePost>, viewerId: UUID?): Predicate {
        val isPublic = cb.and(cb.equal(post.get<Boolean>("isPrivate"), false), cb.isNull(post.get<HideReason>("hiddenReason")))

        if (viewerId == null) {
            return isPublic
        }

        return cb.or(isPublic, cb.and(cb.equal(post.get<UUID>("userId"), viewerId), cb.equal(post.get<Boolean>("hiddenFromAuthor"), false)))
    }

    fun isVisible(post: TablePost, viewerId: UUID?): Boolean {
        val isPublic = !post.isPrivate && post.hiddenReason == null

        return isPublic || (post.userId == viewerId && !post.hiddenFromAuthor)
    }

    // 비공개를 먼저 본다 - 비공개이면서 숨긴 글을 숨겼다고 답하면 비공개 글이 있다는 것이 드러난다. notFoundId는 예외 메시지에 실을 id다
    fun requireVisible(post: TablePost, viewerId: UUID?, notFoundId: UUID) {
        if (isVisible(post, viewerId)) {
            return
        }

        if (post.isPrivate && post.userId != viewerId) {
            throw PostNotFoundException(notFoundId)
        }

        throw PostHiddenException(notFoundId, forRights = post.hiddenReason == HideReason.RIGHTS)
    }
}
