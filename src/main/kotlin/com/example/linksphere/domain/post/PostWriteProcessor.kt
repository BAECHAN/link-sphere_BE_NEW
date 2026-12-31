package com.example.linksphere.domain.post

import com.example.linksphere.domain.category.CategoryService
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.WeakTitleDetector
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.exception.DuplicatePostException
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.PostNotFoundException
import com.example.linksphere.infra.youtube.YoutubeVideoUrl
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 글 수정에서 다시 읽어 온 링크. [isNewUrl]이 false면 링크는 그대로이고 제목만 비운 수정이다. */
data class PostRecrawl(
    val url: String,
    val isNewUrl: Boolean,
    val metadata: UrlMetadata,
)

/**
 * 글 등록·수정(PostService.createPost·updatePost)이 DB를 읽고 쓰는 짧은 트랜잭션들. 외부 사이트를 읽는 몇 초 동안 DB 연결과 잠금을
 * 쥐지 않으려고 별도 빈으로 뺐다(같은 클래스 안에서 부르면 @Transactional이 적용되지 않는다, PostAIResultProcessor와 같은 모양).
 *
 * 쓰는 쪽은 크롤링 전에 확인한 것을 다시 확인한다 - 그 사이 같은 등록이 먼저 끝났거나, AI 분석·다른 탭이 글을 고쳤을 수 있다.
 */
@Component
class PostWriteProcessor(
    private val postRepository: PostRepository,
    private val categoryService: CategoryService,
    private val postInteractionPort: PostInteractionPort,
    private val postResponseAssembler: PostResponseAssembler,
    private val eventPublisher: ApplicationEventPublisher,
    private val advisoryLock: AdvisoryLock,
    private val postMemoService: PostMemoService,
    private val postAIAnalysisLogService: PostAIAnalysisLogService,
) {

    private val logger = LoggerFactory.getLogger(PostWriteProcessor::class.java)

    companion object {
        // 같은 회원이 같은 URL을 다른 키로 다시 등록하면 막는 창. 표준 값이 없어 운영 간격을 보고 정했다
        // (2026-11-04 사용자 결정, docs/plans/2026-11-04-idempotent-create.md "판단이 필요했던 항목").
        private val DUPLICATE_URL_WINDOW = Duration.ofHours(1)
    }

    /**
     * 같은 키로 이미 등록했으면 그 글을, 처음이면 null을 준다. 다른 키로 1시간 안에 같은 URL을 등록했으면 예외다.
     *
     * 확인과 저장 사이에 겹친 등록이 끼어들지 못하게 회원·URL 잠금부터 잡는다(트랜잭션이 끝나면 풀린다). 크롤링 전에 한 번, 저장할 때
     * 한 번 부른다 - 앞의 것은 이미 끝난 등록이면 크롤링하지 않으려는 것이고, 중복을 막는 것은 저장과 한 트랜잭션인 뒤의 것이다.
     */
    @Transactional(readOnly = true)
    fun findExisting(userId: UUID, url: String, idempotencyKey: UUID): PostResponse? {
        advisoryLock.lockForTransaction("post-create:$userId:$url")

        // 키를 먼저 본다 - 같은 키의 요청이 먼저 끝났으면 그 글이 곧 이 요청의 결과다. 아래 시간 창에 걸려 409가 되면 안 된다.
        postRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)?.let {
            PostVisibility.requireVisible(it, userId, it.id!!)
            return postResponseAssembler.toResponse(it, userId)
        }

        if (postRepository.existsByUserIdAndUrlAndCreatedAtAfter(userId, url, Instant.now().minus(DUPLICATE_URL_WINDOW))) {
            throw DuplicatePostException(url)
        }

        return null
    }

    @Transactional
    fun create(
        userId: UUID,
        url: String,
        request: PostCreateRequest,
        metadata: UrlMetadata,
        fallbackContent: String?,
        idempotencyKey: UUID?,
    ): PostResponse {
        // 키가 없는 경로는 봇(FeedItemProcessor)뿐이고, 봇은 같은 글을 feed_items로 따로 막는다.
        if (idempotencyKey != null) {
            // 겹친 등록은 저마다 크롤링한 뒤 여기서 줄을 선다. 크롤링하거나 기다리는 동안 앞 요청이 끝났을 수 있어 다시 확인한다.
            findExisting(userId, url, idempotencyKey)?.let { return it }
        }

        request.memo?.let(postMemoService::validateMemo)

        // 크롤링이 실패하면 pageContent가 null이라 AI 분석이 통째로 스킵된다(아래 aiStatus=NONE).
        // fallbackContent는 어떤 @RequestBody DTO에도 없는 파라미터라 외부 사용자가 채울 수 없고,
        // 봇 경로(FeedItemProcessor)가 RSS 본문을 미리 크롤링해 넘겨줄 때만 대체된다.
        val pageContent = metadata.pageContent ?: fallbackContent?.takeIf { it.isNotBlank() }

        val title = if (!request.title.isNullOrBlank()) request.title else metadata.title
        val categoryIds =
            if (!request.categoryIds.isNullOrEmpty()) {
                categoryService.filterExistingIds(request.categoryIds).toMutableSet()
            } else {
                mutableSetOf()
            }

        val newPost =
            TablePost(
                userId = userId,
                url = url,
                title = title,
                description = metadata.description,
                tags = metadata.tags.toMutableList(),
                categoryIds = categoryIds,
                ogImage = metadata.ogImage,
                aiStatus = if (pageContent != null) AIStatus.PENDING else AIStatus.NONE,
                aiRequestedAt = if (pageContent != null) Instant.now() else null,
                isPrivate = request.isPrivate,
                idempotencyKey = idempotencyKey,
            )
        newPost.recordVideoTitle(metadata)

        if (pageContent == null) {
            newPost.markWithoutContent(metadata)
        }

        val savedPost = postRepository.save(newPost)
        postAIAnalysisLogService.record(savedPost, PostAIAnalysisTrigger.UPLOAD)

        val shouldBookmark = request.bookmark || !request.folderIds.isNullOrEmpty()
        if (shouldBookmark) {
            // 북마크 저장은 interaction이 맡는다(PostInteractionPort). insert가 네이티브 쿼리라 posts 행이 먼저 DB에 있어야 해 flush한다
            postRepository.flush()
            postInteractionPort.bookmarkNewPost(userId, savedPost.id!!, request.folderIds.orEmpty().distinct())
        }

        if (!request.memo.isNullOrBlank()) {
            // 북마크와 같은 이유로 flush한다 - upsert가 네이티브 쿼리라 posts 행이 먼저 있어야 한다
            postRepository.flush()
            postMemoService.setMemo(savedPost.id!!, userId, request.memo)
        }

        // 피드 카드용 사본은 커밋 뒤 따로 만든다(OGThumbnailService) - 원본을 받아 줄이는 데 시간이 걸려 등록 응답을 붙잡지 않는다
        if (!savedPost.ogImage.isNullOrBlank()) {
            eventPublisher.publishEvent(PostOGImageChangedEvent(postId = savedPost.id!!, previousOGImage = null, ogImage = savedPost.ogImage))
        }

        if (pageContent != null) {
            logger.info("[AI Async] PostContentCrawledEvent 발행 - postId: ${savedPost.id}")
            eventPublisher.publishEvent(
                PostContentCrawledEvent(
                    postId = savedPost.id!!,
                    userId = userId,
                    title = title,
                    description = metadata.description,
                    content = pageContent,
                    existingTags = metadata.tags,
                    url = url,
                ),
            )
        }

        return postResponseAssembler.toResponse(savedPost, userId)
    }

    /** 수정할 글의 지금 링크. 무엇을 다시 크롤링할지 정하는 데 쓴다. */
    @Transactional(readOnly = true)
    fun getUrlForUpdate(id: UUID, userId: UUID): String = postRepository.findByIdOrNull(id).requireOwnedBy(userId, id).url

    @Transactional
    fun update(id: UUID, userId: UUID, request: PostUpdateRequest, recrawled: PostRecrawl?): PostResponse {
        // 크롤링하는 사이 AI 분석이 카테고리를 넣었거나 다른 탭이 글을 고쳤을 수 있어 잠그고 다시 읽는다. AI 분석도 같은 잠금을
        // 쓰므로(PostAIResultProcessor) 둘은 차례로 저장한다
        val post = postRepository.findByIdForUpdate(id).requireOwnedBy(userId, id)
        request.memo?.let(postMemoService::validateMemo)

        // 제목만 비운 수정은 지금 링크를 다시 읽는다. 그 사이 링크가 바뀌었으면 읽어 온 것은 옛 링크의 것이라 쓰지 않는다
        val recrawl = recrawled?.takeIf { it.isNewUrl || it.url == post.url }
        if (recrawled != null && recrawl == null) {
            logger.info("[Crawling] 크롤링하는 동안 링크가 바뀌어 결과를 버림 - postId: $id")
        }
        val newUrl = recrawl?.takeIf { it.isNewUrl }?.url
        val metadata = recrawl?.metadata

        val previousOGImage = post.ogImage
        // 안 보낸 칸(null)은 방금 읽은 최신 값을 그대로 둔다
        request.isPrivate?.let { post.isPrivate = it }
        request.categoryIds?.let { ids ->
            post.categoryIds.clear()
            if (ids.isNotEmpty()) post.categoryIds.addAll(categoryService.filterExistingIds(ids))
        }

        // 제목 우선순위: 사용자가 직접 쓴 제목 > 재수집 제목 > 기존 제목.
        // 재수집 제목이 빈약하면 채택하지 않는다 - "- YouTube" 같은 껍데기 제목이 멀쩡한 기존
        // 제목을 덮는 것을 막는다. 사슬의 마지막이 항상 non-blank인 기존 제목이므로 빈 제목이
        // DB에 저장될 경로는 없다(posts.title은 NOT NULL, FE postSchema는 min(1)).
        val recrawledTitle = recrawl?.let { usableTitle(it) }
        if (recrawl != null && recrawledTitle == null) {
            logger.info("[Crawling] 재수집 제목이 빈약해 기존 제목 유지 - postId: $id, titleLength: ${recrawl.metadata.title.length}")
        }
        post.title = request.title?.trim()?.takeIf { it.isNotEmpty() } ?: recrawledTitle ?: post.title

        if (newUrl != null && metadata != null) {
            // URL이 바뀌면 기존 메타데이터·AI 요약은 옛 링크 기준이라 통째로 무의미하다 - 전부 덮는다.
            post.url = newUrl
            post.recordVideoTitle(metadata)
            post.description = metadata.description
            post.tags = metadata.tags.toMutableList()
            post.ogImage = metadata.ogImage
            post.aiSummary = null
            // 임베딩도 aiSummary와 같은 이유로 리셋한다 - embedding은 insertable/updatable=false라
            // save(post)로는 안 지워지므로 네이티브 UPDATE로 직접 null을 쓴다. 재수집으로 새
            // PostContentCrawledEvent가 발행되면(아래) AI 잡이 새 임베딩으로 다시 채운다.
            postRepository.updateEmbedding(id, null)
        } else if (metadata != null) {
            // 제목만 비운 재수집은 "제목을 다시 가져와 달라"지 "이 글을 초기화해 달라"가 아니다.
            // 제목이 빈약한 페이지는 본문·썸네일도 못 긁히는 같은 껍데기 페이지라, 여기서 전면
            // 덮어쓰기를 하면 제목 하나 고치려다 설명·태그·AI 요약을 함께 잃는다. 비어 있는
            // 칸만 채우는 순수 폴백으로 둔다(PostAIService의 폴백 원칙과 동일).
            if (recrawledTitle != null) post.recordVideoTitle(metadata)
            if (post.description.isNullOrBlank()) post.description = metadata.description
            if (post.ogImage.isNullOrBlank()) post.ogImage = metadata.ogImage
        }

        // 재수집한 김에 AI도 다시 돌린다. aiSummary를 미리 지우지 않는 이유는 PostAIService가
        // 요약을 순수 폴백으로 쓰기 때문이다(PostAIService.kt) - 재분석이 실패해도 기존
        // 요약이 남는다. URL 변경 경로는 위에서 이미 aiSummary를 리셋했다.
        val pageContent = metadata?.pageContent
        when {
            pageContent != null -> {
                post.aiStatus = AIStatus.PENDING
                post.aiRequestedAt = Instant.now()
                post.aiRetried = false
                post.aiStatusReason = null
                post.aiContentLength = null
            }
            // 본문을 못 건진 새 링크는 NONE으로 되돌린다. 제목만 비운 경우엔 기존 상태를
            // 그대로 둔다 - COMPLETED를 NONE으로 강등시키면 백필 러너의 대상 판정이 흔들린다.
            newUrl != null && metadata != null -> {
                post.markWithoutContent(metadata)
                // 옛 링크를 맡긴 기록이라 새 링크에는 맞지 않는다
                post.aiRequestedAt = null
                post.aiRetried = false
            }
        }

        // og 이미지가 바뀌면(주소 변경·빈 og:image 채움) 옛 사본은 새 원본과 맞지 않는다. 같은 트랜잭션에서 사본 주소를 비우고
        // 커밋 뒤 옛 사본을 지운 다음 새로 만든다(OGThumbnailService). 사본 주소는 save로 써지지 않아 네이티브 UPDATE로 비운다
        val ogImageChanged = previousOGImage.blankToNull() != post.ogImage.blankToNull()
        if (ogImageChanged) {
            postRepository.clearOGImageThumbnail(id)
            post.ogImageThumbnail = null
        }

        val savedPost = postRepository.save(post)

        // 새로 맡겼거나, 새 링크의 본문을 읽지 못해 이유를 남긴 수정이다
        if (pageContent != null || newUrl != null) {
            postAIAnalysisLogService.record(savedPost, PostAIAnalysisTrigger.EDIT)
        }

        // 메모는 직접 쓴 글이라 링크를 바꿔도 지우지 않는다. 안 보냈으면(null) 그대로 두고, 비워 보냈을 때만 지운다
        request.memo?.let { postMemoService.setMemo(id, userId, it) }

        if (pageContent != null) {
            logger.info("[AI Async] 재수집으로 PostContentCrawledEvent 발행 - postId: ${savedPost.id}")
            eventPublisher.publishEvent(
                PostContentCrawledEvent(
                    postId = savedPost.id!!,
                    userId = userId,
                    title = post.title, // metadata.title이 아니라 실제 저장된 제목
                    description = post.description, // 제목 비움 경로에선 기존 설명이 맞다
                    content = pageContent,
                    existingTags = post.tags.orEmpty(), // metadata.tags(=호스트 하나)를 넘기면 태그 손실
                    url = post.url,
                ),
            )
        }

        if (ogImageChanged) {
            eventPublisher.publishEvent(PostOGImageChangedEvent(postId = id, previousOGImage = previousOGImage, ogImage = post.ogImage))
        }

        return postResponseAssembler.toResponse(savedPost, userId)
    }

    private fun TablePost?.requireOwnedBy(userId: UUID, id: UUID): TablePost {
        val post = this ?: throw PostNotFoundException(id)
        // 글쓴이인지보다 먼저 본다 - 남의 비공개 글에 403으로 답하면 글이 있다는 것이 드러난다. 글쓴이에게도 숨긴 글
        // (TablePost.hiddenFromAuthor)도 여기서 막힌다 - 응답에 글 전체가 실려, 조회만 막으면 이 길로 읽힌다
        PostVisibility.requireVisible(post, userId, id)
        if (post.userId != userId) throw ForbiddenException("You are not the owner of this post")

        return post
    }

    /** 유튜브 영상이면 받은 제목과 시각을 남겨 나중에 직접 쓴 제목과 가리고(PostVideoRefreshService), 아니면 비운다. */
    private fun TablePost.recordVideoTitle(metadata: UrlMetadata) {
        val isVideo = YoutubeVideoUrl.findVideoId(url) != null

        videoTitle = if (isVideo) metadata.title else null
        videoCheckedAt = if (isVideo) Instant.now() else null
    }

    private fun String?.blankToNull(): String? = this?.takeIf { it.isNotBlank() }

    /** 재수집한 제목은 빈약하지 않을 때만 채택한다 - PostAIService와 같은 판정을 쓴다. */
    private fun usableTitle(recrawl: PostRecrawl): String? = recrawl.metadata.title.takeUnless { WeakTitleDetector.isWeak(it, recrawl.url) }
}
