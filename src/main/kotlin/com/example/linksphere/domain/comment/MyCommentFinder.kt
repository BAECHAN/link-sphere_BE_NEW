package com.example.linksphere.domain.comment

import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.KeysetSlice
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/** 내 댓글 한 건과 원글의 제목. 응답(MyCommentResponse)으로 바꾸기 전의 값이다. */
data class MyComment(val comment: TableComment, val postTitle: String)

/**
 * 내 댓글을 cursor로 이어 읽는다. 댓글 테이블은 comment가 읽고, 원글의 제목은 post에 묻는다(PostLookupService) - post는
 * 내가 볼 수 있는 글만 돌려주므로 댓글을 단 뒤 비공개로 바뀐 남의 글의 댓글은 여기서 빠진다. 빠진 만큼은 쪽이 차거나
 * 댓글이 끝날 때까지 이어서 다시 읽는다 - 다시 읽는 횟수에 상한을 두지 않는다. 상한에서 멈추면 "빈 쪽 + 다음 cursor"가
 * 나갈 수 있는데, 조인으로 읽던 때에는 없던 응답이고 FE는 댓글이 0개면 다음 쪽을 부르지 않는다. 빠지는 댓글은 드물다
 * (운영 전체 1개, 2026-11-16).
 */
@Component
class MyCommentFinder(
    private val commentRepository: CommentRepository,
    private val postLookupService: PostLookupService,
) {

    /**
     * after(이전 쪽이 마지막으로 읽은 댓글의 [작성 시각, id]) 다음부터 댓글 size개를 돌려준다. 첫 쪽이면 after는 null이다.
     * nextKeys는 쪽의 마지막 댓글이 아니라 마지막으로 읽고 넘긴 댓글 행의 키다.
     */
    fun findAfter(userId: UUID, after: List<Comparable<*>>?, size: Int): KeysetSlice<MyComment> {
        val page = mutableListOf<MyComment>()
        var readAfter = after
        var lastRead: TableComment? = null
        var hasMore = false
        var readSize = size + 1

        while (true) {
            val rows = readMyComments(userId, readAfter, readSize)
            val titles = postLookupService.findVisibleTitles(rows.map { it.postId }.distinct(), userId)

            for (row in rows) {
                val title = titles[row.postId]

                // 쪽이 찼는데 보이는 댓글이 하나 더 있다 - 그 댓글은 다음 쪽의 첫 행이라 읽은 것으로 치지 않는다
                if (title != null && page.size == size) {
                    hasMore = true
                    break
                }

                if (title != null) {
                    page.add(MyComment(row, title))
                }

                lastRead = row
            }

            // 달라고 한 만큼 못 받았으면 더 읽을 댓글이 없다
            if (hasMore || rows.size < readSize) {
                break
            }

            readAfter = lastRead?.let { listOf(it.createdAt, it.id) }
            readSize = maxOf(size + 1, MY_COMMENTS_REFILL_ROWS)
        }

        return KeysetSlice(content = page, nextKeys = lastRead?.takeIf { hasMore }?.let { listOf(it.createdAt, it.id) })
    }

    private fun readMyComments(userId: UUID, after: List<Comparable<*>>?, count: Int): List<TableComment> = if (after == null) {
        commentRepository.findMyCommentsFirst(userId, Limit.of(count))
    } else {
        commentRepository.findMyCommentsAfter(userId, after[0] as Instant, after[1] as UUID, Limit.of(count))
    }

    private companion object {
        // 가려진 댓글 때문에 쪽이 덜 차 다시 읽을 때 한 번에 읽는 최소 행 수. 쪽 크기 + 1씩만 읽으면 쪽 크기가 1일 때
        // 가려진 댓글 수만큼 DB를 오간다. 첫 읽기는 쪽 크기 + 1 그대로라 가려진 댓글이 없는 평소 조회는 달라지지 않는다.
        const val MY_COMMENTS_REFILL_ROWS = 51
    }
}
