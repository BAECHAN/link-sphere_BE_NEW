package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryInfo
import com.example.linksphere.domain.category.CategoryResponse
import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.member.MemberService
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * TablePost를 PostResponse로 조립한다 - 작성자·좋아요·북마크·댓글수를 다른 패키지에 물어
 * 모아 붙이는 읽기 전용 조립기다.
 *
 * PostService와 BookmarkFolderService 둘 다 이 조립 로직이 필요한데, 원래는 PostService가
 * 소유하고 BookmarkFolderService가 PostService를 주입받아 썼다. 그런데 BookmarkFolderService가
 * PostService를 참조하는 상태에서 PostService가 반대로 BookmarkFolderService(또는 그 소관
 * Repository들)를 서비스 경유로 쓰게 바꾸면 순환 참조가 생긴다. 이 클래스는 post·interaction의
 * Service를 참조하지 않는 조립기라, 두 서비스가 각자 이 클래스를 주입받아도 순환이 생기지 않는다
 * (CategoryService·MemberService는 post·interaction을 참조하지 않아 써도 된다 - 카테고리 이름은 category에, 작성자는 member에 묻는다).
 * 좋아요·북마크와 댓글 수는 post가 정한 약속(PostInteractionPort·PostCommentPort)으로 묻고 저장소만 참조하는 구현이 답한다.
 *
 * 트랜잭션은 스스로 열지 않는다 - 항상 이미 트랜잭션이 열려 있는 PostService/PostWriteProcessor/BookmarkFolderService의
 * 메서드 안에서 호출되는 것을 전제로 한다(Spring은 같은 스레드의 트랜잭션 컨텍스트를 공유하므로
 * 이 클래스에 @Transactional이 없어도 호출부의 트랜잭션 안에서 그대로 실행된다).
 */
@Component
class PostResponseAssembler(
    private val memberService: MemberService,
    private val postInteractionPort: PostInteractionPort,
    private val postCommentPort: PostCommentPort,
    private val categoryService: CategoryService,
    private val postMemoRepository: PostMemoRepository,
) {

    /**
     * Post 리스트를 PostResponse 리스트로 변환하면서 author/likes/bookmarks/comments를 batch fetch.
     * searchTokens가 있으면 각 글이 키워드로도 걸렸는지 다시 판정해 isSemanticMatch를 채운다
     * (검색이 없는 일반 목록 조회는 기본값(emptyList)이라 항상 false).
     */
    fun toResponses(posts: List<TablePost>, currentUserId: UUID?, searchTokens: List<String> = emptyList()): List<PostResponse> {
        if (posts.isEmpty()) return emptyList()

        val postIds = posts.mapNotNull { it.id }

        // 공개 닉네임·이미지 규칙(탈퇴한 회원은 null)은 member가 적용해 돌려준다
        val authorMap = memberService.findProfiles(posts.map { it.userId }.distinct()).mapValues { (_, profile) -> UserSummary(profile.id, profile.nickname, profile.image) }

        // 좋아요·북마크 수와 내 상태는 interaction이 구현한 포트에 묻는다(PostInteractionPort) - post는 그 저장소를 모른다
        val interactions = postInteractionPort.findSummaries(postIds, currentUserId)

        // 댓글 수는 comment가 구현한 포트에 묻는다(PostCommentPort) - post는 댓글 저장소를 모른다
        val commentCountMap = postCommentPort.countByPostIds(postIds)

        // 글은 카테고리를 id로만 든다 - 이 쪽의 글에 붙은 id를 모아 이름을 한 번에 묻는다
        val categoryMap = categoriesById(posts.flatMap { it.categoryIds })

        val memoMap = findMemos(postIds, currentUserId)

        return posts.map { post ->
            val postId = post.id ?: throw IllegalStateException("Post ID cannot be null")
            val author =
                authorMap[post.userId]
                    ?: throw IllegalStateException("Member not found: ${post.userId}")
            val memo = memoMap[postId]
            val isMemoMatch = memo != null && PostSearchQuery.countMemoTokens(memo, searchTokens) > 0
            buildPostResponse(
                post = post,
                postId = postId,
                author = author,
                categoryMap = categoryMap,
                interaction = interactions.getValue(postId),
                commentCount = commentCountMap[postId] ?: 0,
                isSemanticMatch = searchTokens.isNotEmpty() && !isMemoMatch && !PostSearchQuery.matchesKeywordLiterally(post, searchTokens),
                memo = memo,
                isMemoMatch = isMemoMatch,
            )
        }
    }

    /** 단건 조회/등록/수정 응답 조립 - 배치가 필요 없는 단일 게시글 경로. */
    fun toResponse(post: TablePost, currentUserId: UUID?): PostResponse {
        val postId = post.id ?: throw IllegalStateException("Post ID cannot be null")

        val author = memberService.getProfile(post.userId).let { UserSummary(id = it.id, nickname = it.nickname, image = it.image) }

        return buildPostResponse(
            post = post,
            postId = postId,
            author = author,
            categoryMap = categoriesById(post.categoryIds),
            interaction = postInteractionPort.getSummary(postId, currentUserId),
            commentCount = postCommentPort.countByPostId(postId),
            memo = findMemos(listOf(postId), currentUserId)[postId],
        )
    }

    // 메모는 쓴 사람에게만 싣는다. 비로그인이면 DB에 묻지 않는다
    private fun findMemos(postIds: List<UUID>, viewerId: UUID?): Map<UUID, String> = viewerId?.let { postMemoRepository.findMemos(it, postIds) }.orEmpty().associate { it.postId to it.content }

    private fun categoriesById(ids: Collection<Long>): Map<Long, CategoryInfo> = categoryService.findCategoryInfosByIds(ids.toSet()).associateBy { it.id }

    private fun buildPostResponse(
        post: TablePost,
        postId: UUID,
        author: UserSummary,
        categoryMap: Map<Long, CategoryInfo>,
        interaction: PostInteractionSummary,
        commentCount: Int,
        isSemanticMatch: Boolean = false,
        memo: String? = null,
        isMemoMatch: Boolean = false,
    ): PostResponse = PostResponse(
        id = postId,
        url = post.url,
        title = post.title,
        description = post.description,
        tags = post.tags,
        categories = post.categoryIds.sorted().mapNotNull { id -> categoryMap[id]?.let { CategoryResponse(id = it.id, name = it.name) } },
        ogImage = post.ogImage,
        ogImageThumbnail = post.ogImageThumbnail,
        aiSummary = post.aiSummary,
        createdAt = post.createdAt,
        aiStatus = post.aiStatus,
        isPrivate = post.isPrivate,
        stats =
        PostStats(
            viewCount = post.viewCount ?: 0,
            likeCount = interaction.likeCount,
            commentCount = commentCount,
            bookmarkCount = interaction.bookmarkCount,
        ),
        userInteractions = PostUserInteractions(
            isLiked = interaction.isLiked,
            isBookmarked = interaction.isBookmarked,
            bookmarkFolderIds = interaction.bookmarkFolderIds,
        ),
        author = author,
        isSemanticMatch = isSemanticMatch,
        memo = memo,
        isMemoMatch = isMemoMatch,
        hiddenReason = post.hiddenReason,
    )
}
