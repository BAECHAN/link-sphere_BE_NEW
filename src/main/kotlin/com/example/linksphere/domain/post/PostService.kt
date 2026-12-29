package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.linkpreview.LinkPreviewService
import com.example.linksphere.domain.linkpreview.SafeUrlValidator
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.Paging
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.LoginRequiredException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.global.ratelimit.IPBucketKey
import com.example.linksphere.global.ratelimit.RateLimitService
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.util.UUID

// @Transactional을 클래스가 아니라 메서드마다 붙인다 - createPost·updatePost·previewLink는 외부 사이트를 읽는 동안 트랜잭션을 열지
// 않는다(docs/BE-ARCHITECTURE.md §6). 조회 메서드를 새로 만들면 @Transactional(readOnly = true)를 붙인다.
@Service
class PostService(
    private val postRepository: PostRepository,
    private val categoryService: CategoryService,
    private val postInteractionPort: PostInteractionPort,
    private val postViewRepository: PostViewRepository,
    private val postResponseAssembler: PostResponseAssembler,
    private val eventPublisher: ApplicationEventPublisher,
    private val urlMetadataExtractor: UrlMetadataExtractor,
    private val safeUrlValidator: SafeUrlValidator,
    private val postSearchFlow: PostSearchFlow,
    private val memberService: MemberService,
    private val linkPreviewService: LinkPreviewService,
    private val postWriteProcessor: PostWriteProcessor,
    private val rateLimitService: RateLimitService,
) {

    private val logger = LoggerFactory.getLogger(PostService::class.java)

    companion object {
        // 같은 조회자가 같은 글을 다시 열어도 이 창에서는 조회수를 한 번만 올린다. RateLimitService의 고정 윈도라
        // "마지막으로 센 때부터 24시간"이 아니라 UTC 하루(한국 시각 오전 9시 경계)에 한 번이다
        // (2026-11-11 사용자 결정, docs/plans/2026-11-11-post-view-dedupe.md "판단이 필요했던 항목").
        private val VIEW_COUNT_WINDOW = Duration.ofHours(24)
        private const val VIEW_COUNT_LIMIT = 1

        // 링크를 다시 읽는 수정은 크롤링과 AI 분석이 다시 돌아 등록만큼 비싸다. 등록과 따로 세어, 글을 많이 등록한 뒤에도 링크
        // 오타를 고칠 수 있다. 다시 읽을지는 저장된 링크와 비교해야 알 수 있어 컨트롤러가 아니라 여기서 센다(봇은 글을 고치지 않는다)
        private val RECRAWL_MEMBER_WINDOW = Duration.ofHours(1)
        private const val RECRAWL_MEMBER_LIMIT = 20

        // 목록의 nickname 파라미터에서 찾는 닉네임 개수. 하나마다 회원을 한 번씩 조회하는데 로그인 없이 부를 수 있어 앞에서 자른다.
        // 검색어 단어 수(PostSearchQuery.MAX_TOKENS)와 같은 값이다
        private const val MAX_NICKNAME_KEYWORDS = 10

        // 목록의 filter 파라미터 값 - 봇 계정이 쓴 글을 뺀다
        private const val EXCLUDE_BOTS_FILTER = "excludeBots"

        // 목록의 filter 파라미터 값 - 내가 북마크·좋아요한 글만. id 집합을 interaction에 물어 IN으로 건다
        private const val BOOKMARKED_FILTER = "isBookmarked"
        private const val LIKED_FILTER = "isLiked"

        // 목록의 filter 파라미터 값 - 내가 쓴 글만 · 비공개 글만
        private const val MY_POSTS_FILTER = "isMyPosts"
        private const val PRIVATE_FILTER = "isPrivate"

        // 로그인한 사람 기준으로만 뜻이 있는 filter 값. 토큰 없이 오면 조건을 버리고 전체 글을 주는 대신 401로 거절한다
        // (docs/plans/2026-11-23-login-only-filter-chips.md)
        private val LOGIN_ONLY_FILTERS = setOf(MY_POSTS_FILTER, PRIVATE_FILTER, BOOKMARKED_FILTER, LIKED_FILTER)

        // IN 목록이 이 수를 넘으면 경고 로그를 남긴다(결과는 줄이지 않는다). 드라이버는 한 문장의 바인드 값이 65,535개를 넘으면
        // 예외를 던지므로(pgjdbc 42.7.11 PgPreparedStatement.maximumNumberOfParameters, simple 모드만 예외) 그 전에 알아채려는
        // 값이다. 운영의 회원당 최대는 북마크 95·좋아요 9다(2026-11-17, 읽기 전용 계정 조회)
        private const val POST_ID_FILTER_WARN_SIZE = 10_000

        // 검색 로그에 남는 이름
        private const val SEARCH_SCOPE = "feed"
    }

    @Transactional(readOnly = true)
    fun findByIdempotencyKey(userId: UUID, idempotencyKey: UUID): PostResponse? = postRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
        ?.let {
            PostVisibility.requireVisible(it, userId, it.id!!)
            postResponseAssembler.toResponse(it, userId)
        }

    /**
     * 순서만 맡는다: 확인 → 크롤링 → 다시 확인하고 저장. DB는 PostWriteProcessor의 짧은 트랜잭션에서만 쓴다. 같은 주소의 등록이
     * 겹치면 둘 다 크롤링하지만 먼저 저장한 하나만 남는다(docs/plans/2026-12-16-crawl-outside-transaction.md).
     * 트랜잭션 안에서 부르는 쪽(봇)은 미리 읽은 결과를 prefetched로 넘긴다 - 그러면 여기서 크롤링하지 않는다.
     */
    fun createPost(
        userId: UUID,
        request: PostCreateRequest,
        fallbackContent: String? = null,
        idempotencyKey: UUID? = null,
        prefetched: UrlMetadata? = null,
    ): PostResponse {
        // 크롤링 등 비싼 작업을 하기 전에 먼저 확인한다 - 읽기·좋아요·북마크는 막지 않고
        // 글쓰기만 막는다(docs/plans/2026-09-28-auth-hardening.md "확정된 결정들" 참고).
        memberService.requireEmailVerified(userId, "create a post")

        val url = request.url.trim()
        validateUrl(url)

        if (idempotencyKey != null) {
            postWriteProcessor.findExisting(userId, url, idempotencyKey)?.let { return it }
        }

        return postWriteProcessor.create(userId, url, request, prefetched ?: crawl(url), fallbackContent, idempotencyKey)
    }

    // 작성 중 미리보기(10분 이내)가 있으면 그 결과를 그대로 쓴다 - 사용자가 본 미리보기와 저장되는
    // 글이 같아지고 크롤링을 다시 하지 않는다. 없으면(미리보기 전 제출·만료·미리보기 실패) 크롤링한다.
    private fun crawl(url: String): UrlMetadata = linkPreviewService.findFresh(url) ?: urlMetadataExtractor.extract(url)

    /**
     * cursor로 이어 읽는 목록(docs/PAGINATION.md). 첫 쪽의 의미 검색·자판 보정 여부를 cursor에 담아 뒤쪽도 같은 기준으로 읽는다.
     * 쪽마다 후보 집합이 바뀌면 점수 비교의 기준이 흔들려 글을 놓치기 때문이다. 다만 의미 검색으로 시작했어도 뒤쪽에서 임베딩을
     * 못 받으면 막지 않고 키워드로 내려가 그대로 유지한다 - Gemini 장애로 검색이 실패하지 않게 한다.
     *
     * tryConsumeEmbedding은 임베딩을 실제로 부를 때만 불러, 의미 검색을 안 하는 쪽이 IP당 호출 한도를 쓰지 않게 한다.
     */
    @Transactional(readOnly = true)
    fun getPostsByCursor(
        category: String?,
        search: String?,
        filter: String?,
        nickname: String?,
        cursor: String?,
        size: Int,
        currentUserId: UUID?,
        author: String? = null,
        tryConsumeEmbedding: () -> Boolean = { true },
    ): PostPageResponse {
        val limit = Paging.coerceSize(size)
        val sort = if (PostSearchQuery.tokenize(search).isEmpty()) PostListSort.LATEST else PostListSort.RELEVANCE
        val state = cursor?.let { CursorCodec.decode(it, sort.name, sort.keyTypes) }
        val filters = filter?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()

        if (currentUserId == null && filters.any { it in LOGIN_ONLY_FILTERS }) {
            throw LoginRequiredException()
        }

        // 필터의 id 조회는 처음 읽을 때(find 안) 한 번 한다 - 검색어 임베딩(PostSearchFlow)이 이 조회들보다 먼저 불리던 순서를 지킨다
        val categoryIds by lazy { resolveCategoryFilter(category) }
        // 닉네임·작성자·봇 필터는 member에 id를 물어 저장소에는 id 집합만 넘긴다 - 글 쿼리가 회원 테이블을 직접 읽지 않는다
        val authorIds by lazy { resolveAuthorFilter(nickname, author) }
        val excludedAuthorIds by lazy { if (EXCLUDE_BOTS_FILTER in filters) memberService.findBotIds() else emptySet() }
        val interactionFilter by lazy { resolveInteractionFilter(filters, currentUserId) }
        // 임베딩·자판 보정·검색 로그는 북마크함과 같은 흐름을 쓴다(PostSearchFlow)
        val result =
            postSearchFlow.run(SEARCH_SCOPE, search, state, tryConsumeEmbedding) { searchText, after, queryEmbedding, withTotal ->
                val query =
                    PostListQuery(
                        currentUserId = currentUserId,
                        categoryIds = categoryIds,
                        postIds = interactionFilter.postIds,
                        authorIds = authorIds,
                        excludedAuthorIds = excludedAuthorIds,
                        onlyMine = MY_POSTS_FILTER in filters,
                        onlyPrivate = PRIVATE_FILTER in filters,
                        search = searchText,
                        queryEmbedding = queryEmbedding,
                    )

                postRepository.findPostsAfter(query, sort, after, limit, withTotal = withTotal)
            }

        return PostPageResponse(
            content = postResponseAssembler.toResponses(result.slice.content, currentUserId, result.searchTokens),
            nextCursor = result.slice.nextKeys?.let { CursorCodec.encode(sort.name, it, result.semantic, corrected = true.takeIf { result.correctedSearch != null }) },
            correctedSearch = result.correctedSearch,
            // 최근 좋아요만 보고 걸렀으면 그 개수를 실어 화면이 안내하게 한다
            likedFilterLimit = PostInteractionPort.LIKED_FILTER_LIMIT.takeIf { interactionFilter.likedTruncated },
        )
    }

    /** postIds가 null이면 거르지 않는다. likedTruncated는 좋아요가 한도보다 많아 최근 것만 봤다는 뜻이다. */
    private data class InteractionFilter(val postIds: Set<UUID>?, val likedTruncated: Boolean = false)

    /**
     * category 파라미터(쉼표로 여러 개, 이름이나 slug)를 카테고리 id로 푼다. 파라미터가 없으면 null(거르지 않음)이고,
     * 맞는 카테고리가 하나도 없으면 빈 집합(결과 없음)이다.
     */
    private fun resolveCategoryFilter(category: String?): Set<Long>? {
        val namesOrSlugs = category?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        return if (namesOrSlugs.isEmpty()) null else categoryService.findIdsByNameOrSlug(namesOrSlugs)
    }

    /**
     * nickname(닉네임에 든 글자, 부분 일치)과 author(닉네임과 정확히 같음)를 작성자 id로 푼다. 둘 다 쉼표로 여러 개를 받고,
     * 어느 하나에라도 맞는 회원을 모두 합친다. 둘 다 없으면 null(거르지 않음)이고, 맞는 회원이 없으면 빈 집합(결과 없음)이다.
     */
    private fun resolveAuthorFilter(nickname: String?, author: String?): Set<UUID>? {
        val keywords = nickname?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty().take(MAX_NICKNAME_KEYWORDS)
        val exactNicknames = author?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        if (keywords.isEmpty() && exactNicknames.isEmpty()) {
            return null
        }

        val containing = keywords.flatMap { memberService.findIdsByNicknameContaining(it) }
        val exact = if (exactNicknames.isEmpty()) emptySet() else memberService.findIdsByNicknameIn(exactNicknames)

        return exact + containing
    }

    /**
     * filter의 isBookmarked·isLiked를 글 id 집합으로 푼다 - 글 쿼리가 북마크·좋아요 테이블을 직접 읽지 않고 interaction에 묻는다.
     * 둘 다 없으면 거르지 않고(비로그인이 이 값을 보내면 getPostsByCursor가 먼저 거절한다), 둘 다 있으면 둘 다 한 글만 남는다.
     * 좋아요는 최근 것만 본다(PostInteractionPort.findRecentLikedPostIds).
     */
    private fun resolveInteractionFilter(filters: Set<String>, viewerId: UUID?): InteractionFilter {
        if (viewerId == null) {
            return InteractionFilter(postIds = null)
        }

        val liked = if (LIKED_FILTER in filters) postInteractionPort.findRecentLikedPostIds(viewerId) else null
        val idSets =
            listOfNotNull(
                if (BOOKMARKED_FILTER in filters) postInteractionPort.findBookmarkedPostIds(viewerId) else null,
                liked?.ids,
            )

        if (idSets.isEmpty()) {
            return InteractionFilter(postIds = null)
        }

        val postIds = idSets.reduce { acc, ids -> acc intersect ids }

        if (postIds.size > POST_ID_FILTER_WARN_SIZE) {
            logger.warn("[PostFilter] id 목록이 큼 - size={}, filters={}", postIds.size, filters)
        }

        return InteractionFilter(postIds, likedTruncated = liked?.truncated == true)
    }

    @Transactional(readOnly = true)
    fun getPostById(id: UUID, currentUserId: UUID?): PostResponse {
        val post = postRepository.findById(id).orElseThrow { PostNotFoundException(id) }
        // 목록/북마크 조회에는 있는 가시성 검증이 상세 조회에는 빠져 있었다.
        // 존재 여부를 알려주지 않도록 403이 아닌 404로 던진다.
        PostVisibility.requireVisible(post, currentUserId, id)
        return postResponseAssembler.toResponse(post, currentUserId)
    }

    /**
     * 상세 화면이 뜰 때 FE가 부르는 조회 기록. 읽기(getPostById)와 나눈 이유는 카드 hover 미리 받기·탭 복귀 재조회·수정 화면도
     * 같은 GET을 보내 조회로 세지던 것이다(docs/plans/2026-11-05-post-view-record.md).
     *
     * 같은 조회자는 VIEW_COUNT_WINDOW에 한 번만 센다 - 새로고침·재진입마다 오르던 것을 막는다
     * (docs/plans/2026-11-11-post-view-dedupe.md). 최근 열람 시각은 셌는지와 상관없이 매번 갱신한다. 세는 규칙을 FE가
     * 따라 하지 않도록 판단 뒤의 조회수를 돌려준다. 판단(tryConsume)은 별도 트랜잭션으로 먼저 커밋돼, 그 뒤에 이
     * 메서드가 실패하면 그 조회자의 이번 창 조회는 빠진다.
     */
    @Transactional
    fun recordView(id: UUID, currentUserId: UUID?, clientIP: String?): PostViewRecordResponse {
        val post = postRepository.findById(id).orElseThrow { PostNotFoundException(id) }
        PostVisibility.requireVisible(post, currentUserId, id)
        if (rateLimitService.tryConsume(viewBucketKey(id, currentUserId, clientIP), VIEW_COUNT_LIMIT, VIEW_COUNT_WINDOW)) {
            postRepository.incrementViewCount(id)
        }
        currentUserId?.let { postViewRepository.upsertView(it, id) }
        return PostViewRecordResponse(postRepository.findViewCountById(id))
    }

    // 조회자를 로그인하면 회원, 아니면 IP로 가린다. IP도 모르면(CloudFront 헤더 없음) null을 돌려줘 tryConsume이 매번 통과시킨다
    private fun viewBucketKey(postId: UUID, userId: UUID?, clientIP: String?): String? = if (userId != null) {
        "post-view:$postId:member:$userId"
    } else {
        IPBucketKey.resolve("post-view:$postId", clientIP)
    }

    /** 순서만 맡는다: 지금 링크 읽기 → 필요하면 크롤링 → 글을 잠그고 다시 읽어 저장(PostWriteProcessor). */
    fun updatePost(id: UUID, userId: UUID, request: PostUpdateRequest): PostResponse {
        val currentUrl = postWriteProcessor.getUrlForUpdate(id, userId)

        // 재수집 트리거는 둘이다.
        //  (1) URL 변경 - 기존 메타데이터·AI 요약이 옛 링크 기준이라 통째로 무의미해진다.
        //  (2) 제목 비움 - 수정 폼 placeholder("비워두면 자동으로 가져와요")가 사용자에게 한
        //      약속이다. URL이 그대로여도 크롤링을 다시 돌려야 그 약속을 지킬 수 있다.
        //      (예전에는 URL 변경만 트리거라, 제목만 비우면 조용히 무시됐다.)
        val newUrl = request.url?.trim()?.takeIf { it != currentUrl }
        val titleCleared = request.title != null && request.title.isBlank()

        // 검증은 URL이 바뀔 때만 한다. 기존 URL은 등록 시점에 이미 통과한 값이고, 그 사이
        // 사설 IP로 바뀌었더라도 safeConnect가 홉마다 재검증해 extract 안에서 걸러진다 -
        // 여기서 던지면 "제목만 비운 수정"이 400으로 실패해 사용자가 손쓸 방법이 없어진다.
        if (newUrl != null) validateUrl(newUrl)

        val recrawlUrl = newUrl ?: currentUrl.takeIf { titleCleared }
        val recrawled =
            recrawlUrl?.let {
                rateLimitService.consume("post-recrawl:member:$userId", RECRAWL_MEMBER_LIMIT, RECRAWL_MEMBER_WINDOW)
                PostRecrawl(url = it, isNewUrl = newUrl != null, metadata = crawl(it))
            }

        return postWriteProcessor.update(id, userId, request, recrawled)
    }

    @Transactional
    fun updatePostVisibility(id: UUID, userId: UUID, request: PostVisibilityUpdateRequest): PostResponse {
        val post = postRepository.findById(id).orElseThrow { PostNotFoundException(id) }
        if (post.userId != userId) throw ForbiddenException("You are not the owner of this post")
        // 글쓴이에게도 숨긴 글을 막는다(PostWriteProcessor.requireOwnedBy와 같다)
        PostVisibility.requireVisible(post, userId, id)

        post.isPrivate = request.isPrivate
        return postResponseAssembler.toResponse(postRepository.save(post), userId)
    }

    @Transactional
    fun deletePost(id: UUID, userId: UUID) {
        val post = postRepository.findById(id).orElseThrow { PostNotFoundException(id) }
        if (post.userId != userId) throw ForbiddenException("You are not the owner of this post")
        PostVisibility.requireVisible(post, userId, id)
        // comments.post_id FK가 ON DELETE CASCADE라 댓글 row는 DB에서 자동 삭제되지만, 댓글에 딸린 스토리지 이미지는
        // 정리되지 않는다. 글을 지우기 전에 알려 comment가 이미지 URL을 읽어 두게 한다(PostEvents.kt) -
        // 듣는 쪽은 이 트랜잭션 안에서 바로 실행되고, 실패하면 삭제도 되돌려진다.
        eventPublisher.publishEvent(PostDeletingEvent(id))
        postRepository.delete(post)

        // 사본은 커밋 뒤 지운다(OGThumbnailService) - 삭제가 롤백되면 사본도 남아야 한다
        if (!post.ogImage.isNullOrBlank()) {
            eventPublisher.publishEvent(PostOGImageChangedEvent(postId = id, previousOGImage = post.ogImage, ogImage = null))
        }
    }

    /**
     * 작성·수정 폼의 링크 미리보기. 등록과 같은 게이트(이메일 인증·URL 검증)를 먼저 통과해야 한다 -
     * 미리보기에서 "이 주소를 찾을 수 없어요"를 미리 보여주려는 것이기도 하다. 크롤링 결과는
     * LinkPreviewService가 10분 캐시해 등록 때 재사용한다(읽지 못한 결과는 캐시하지 않는다).
     */
    fun previewLink(userId: UUID, rawUrl: String): LinkPreviewResponse {
        memberService.requireEmailVerified(userId, "preview a link")

        val url = rawUrl.trim()
        validateUrl(url)
        val metadata = linkPreviewService.get(url)
        return LinkPreviewResponse(url = url, title = metadata.title, description = metadata.description, ogImage = metadata.ogImage)
    }

    private fun validateUrl(url: String) = safeUrlValidator.validate(url)
}
