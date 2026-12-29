package com.example.linksphere.domain.notification

import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.KeysetSlice
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/** 알림 한 건과 누르면 열 글의 제목. 글을 싣지 않은 알림이면 제목이 null이다. 응답(NotificationResponse)으로 바꾸기 전의 값이다. */
data class VisibleNotification(val notification: TableNotification, val postTitle: String?)

/**
 * 알림을 cursor로 이어 읽는다. 글이 비공개로 바뀌거나 숨겨져 볼 수 없게 된 알림은 빼고, 빠진 만큼 쪽이 차거나 알림이 끝날 때까지 다시
 * 읽는다. 글을 싣지 않은 알림은 늘 보인다. 다시 읽는 횟수에 상한을 두지 않는 이유는 MyCommentFinder와 같다.
 */
@Component
class NotificationFinder(
    private val notificationRepository: NotificationRepository,
    private val postLookupService: PostLookupService,
) {

    /** after(이전 쪽이 마지막으로 읽은 알림의 [시각, id]) 다음부터 알림 size개를 돌려준다. 첫 쪽이면 after는 null이다. */
    fun findAfter(recipientId: UUID, after: List<Comparable<*>>?, size: Int): KeysetSlice<VisibleNotification> {
        val page = mutableListOf<VisibleNotification>()
        var readAfter = after
        var lastRead: TableNotification? = null
        var hasMore = false
        var readSize = size + 1

        while (true) {
            val rows = readNotifications(recipientId, readAfter, readSize)
            val titles = postLookupService.findVisibleTitles(rows.mapNotNull { it.postId }.distinct(), recipientId)

            for (row in rows) {
                val isVisible = row.postId == null || row.postId in titles

                // 쪽이 찼는데 보이는 알림이 하나 더 있다 - 그 알림은 다음 쪽의 첫 행이라 읽은 것으로 치지 않는다
                if (isVisible && page.size == size) {
                    hasMore = true
                    break
                }

                if (isVisible) {
                    page.add(VisibleNotification(row, titles[row.postId]))
                }

                lastRead = row
            }

            // 달라고 한 만큼 못 받았으면 더 읽을 알림이 없다
            if (hasMore || rows.size < readSize) {
                break
            }

            readAfter = lastRead?.let { listOf(it.createdAt, it.id) }
            readSize = maxOf(size + 1, REFILL_ROWS)
        }

        return KeysetSlice(content = page, nextKeys = lastRead?.takeIf { hasMore }?.let { listOf(it.createdAt, it.id) })
    }

    private fun readNotifications(recipientId: UUID, after: List<Comparable<*>>?, count: Int): List<TableNotification> = if (after == null) {
        notificationRepository.findLatest(recipientId, Limit.of(count))
    } else {
        notificationRepository.findLatestAfter(recipientId, after[0] as Instant, after[1] as UUID, Limit.of(count))
    }

    private companion object {
        // 다시 읽을 때 한 번에 읽는 최소 행 수(MyCommentFinder와 같은 값과 이유)
        const val REFILL_ROWS = 51
    }
}
