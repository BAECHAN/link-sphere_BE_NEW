package com.example.linksphere.domain.post

import com.example.linksphere.global.common.CursorKeyType
import com.example.linksphere.global.common.KeysetSlice
import java.util.UUID

/**
 * 글 목록에서 찾는 조건. 쪽을 넘겨도 바뀌지 않는 값만 담는다 - 정렬·cursor·개수는 findPostsAfter가 따로 받는다
 * (docs/BE-ARCHITECTURE.md §3 "조회 함수의 인자를 묶을 때"). 이름이 비슷한 PostSearchQuery는 검색 SQL을 만드는 도구다.
 *
 * null일 수 있는 집합은 null이면 거르지 않고, 빈 집합이면 결과가 없다. 화면이 보낸 글자를 id와 값으로 푸는 일은 PostService가 한다.
 */
data class PostListQuery(
    // 보는 사람 - null이면 비로그인이라 공개 글만 보인다
    val currentUserId: UUID?,
    val categoryIds: Set<Long>? = null,
    // 이 글만(내가 북마크·좋아요한 글) - 빈 집합이면 DB에 묻지 않는다
    val postIds: Set<UUID>? = null,
    // 이 작성자의 글만(닉네임 검색)
    val authorIds: Set<UUID>? = null,
    // 뺄 작성자(봇 제외) - 빈 집합이면 조건을 걸지 않는다
    val excludedAuthorIds: Set<UUID> = emptySet(),
    val onlyMine: Boolean = false,
    val onlyPrivate: Boolean = false,
    val search: String? = null,
    // 검색어 임베딩 - null이면 키워드로만 찾는다(Gemini가 실패해도 검색은 된다). 배열이라 equals는 내용이 아니라 같은 배열인지로 본다
    val queryEmbedding: FloatArray? = null,
)

interface PostRepositoryCustom {
    /**
     * 글 목록을 cursor로 이어 읽는다. after(이전 쪽 마지막 행의 키 값) 다음부터 size개를 읽는다. 첫 쪽이면 after는 null이다.
     * withTotal이면 후보 건수를 함께 센다 - 쪽마다 세지 않으려고 호출하는 쪽이 정한다.
     */
    fun findPostsAfter(
        query: PostListQuery,
        sort: PostListSort,
        after: List<Comparable<*>>?,
        size: Int,
        withTotal: Boolean = false,
    ): KeysetSlice<TablePost>

    /**
     * candidateIds 가운데 viewerId가 볼 수 있고 search에 걸리는 글을 order의 키 순서로 모두 돌려준다(PostCandidateService.rankVisible).
     * 쪽을 자르지 않는다 - 같은 키 안의 순서를 묻는 쪽이 정하므로 어디서 끊을지 여기서는 알 수 없다. fromKey가 있으면 그 키와
     * 같거나 뒤인 글만 돌려준다. 후보가 비면 DB에 묻지 않는다.
     */
    fun rankVisibleAmong(
        candidateIds: Collection<UUID>,
        viewerId: UUID,
        order: PostRankOrder,
        search: String?,
        fromKey: Comparable<*>?,
        queryEmbedding: FloatArray? = null,
    ): List<RankedPost>
}

// 피드의 정렬과 cursor에 담는 키 구성. 키 순서는 PostRepositoryImpl.findPostsAfter와 맞춘다
enum class PostListSort(val keyTypes: List<CursorKeyType>) {
    LATEST(listOf(CursorKeyType.TIME, CursorKeyType.ID)),
    RELEVANCE(listOf(CursorKeyType.NUMBER, CursorKeyType.TIME, CursorKeyType.ID)),
}
