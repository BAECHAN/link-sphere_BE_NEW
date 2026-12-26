package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.domain.linkpreview.WeakTitleDetector
import com.example.linksphere.infra.ai.dto.AIAnalysisResult
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Gemini를 부르기 전에 읽어 두는 값. 엔티티를 트랜잭션 밖으로 내보내지 않으려고 필요한 것만 담는다. */
data class PostAITarget(
    val url: String,
    val title: String,
    val titleIsWeak: Boolean,
    val hasCategories: Boolean,
)

/** 본문을 다시 읽어 분석할 글(PostReanalysisService). */
data class PostReanalysisTarget(
    val userId: UUID,
    val url: String,
    val title: String,
    val description: String?,
    val tags: List<String>,
)

/**
 * AI 분석(PostAIService.analyzePost)이 글을 읽고 쓰는 짧은 트랜잭션들. Gemini 응답을 기다리는 동안에는 트랜잭션을 열어 두지
 * 않으려고 별도 빈으로 뺐다(같은 클래스 안에서 부르면 @Transactional이 적용되지 않는다).
 *
 * 쓰는 쪽은 모두 글을 잠그고 다시 읽는다 - 분석하는 몇 초 사이 사용자가 글을 고쳤을 수 있어, 분석 전에 읽은 값으로 판단하거나
 * 저장하면 그 수정을 덮는다(docs/AI-ASYNC-PROCESSING.md §6). 글이 지워졌거나 링크가 바뀌었으면 아무것도 쓰지 않는다.
 */
@Component
class PostAIResultProcessor(
    private val postRepository: PostRepository,
    private val postAIAnalysisLogService: PostAIAnalysisLogService,
) {

    /** 글이 없으면 null. */
    @Transactional(readOnly = true)
    fun findTarget(postId: UUID): PostAITarget? = postRepository.findByIdOrNull(postId)?.let { post ->
        PostAITarget(
            url = post.url,
            title = post.title,
            titleIsWeak = WeakTitleDetector.isWeak(post.title, post.url),
            hasCategories = post.categoryIds.isNotEmpty(),
        )
    }

    /** 분석을 기다리는 글(PENDING)이 아니면 null. 잡이 다시 실행돼도 이미 끝난 글을 또 분석하지 않는다. */
    @Transactional(readOnly = true)
    fun findReanalysisTarget(postId: UUID): PostReanalysisTarget? = postRepository.findByIdOrNull(postId)
        ?.takeIf { it.aiStatus == AIStatus.PENDING }
        ?.let { PostReanalysisTarget(it.userId, it.url, it.title, it.description, it.tags.orEmpty()) }

    /** 분석 결과를 저장하고 임베딩을 만들 글을 돌려준다. 저장하지 않았으면 null. */
    @Transactional
    fun saveResult(
        postId: UUID,
        target: PostAITarget,
        result: AIAnalysisResult,
        tags: List<String>,
        categoryIds: List<Long>,
    ): String? {
        val post = findUnchanged(postId, target.url) ?: return null

        // 요약은 순수 폴백으로 둔다 — 이미 요약이 있는 글을 백필로 재분석해도 빈 요약이
        // 기존 값을 지우지 않는다(아래 제목·설명 폴백과 동일한 원칙).
        val summary = result.summary?.takeIf { it.isNotBlank() }
        summary?.let { post.aiSummary = it }
        post.tags = tags

        // 크롤링이 건진 값이 있으면 절대 덮지 않는다 — 순수 폴백. 분석하는 사이 사용자가 제목을 고쳤으면 그 제목이 짧아
        // 빈약해 보여도 그대로 둔다.
        if (target.titleIsWeak && post.title == target.title && !result.title.isNullOrBlank()) {
            post.title = result.title

            // 유튜브 영상이면 회원이 직접 쓴 제목으로 보이지 않게 함께 맞춘다. 다음 확인 때 유튜브 제목으로 바뀐다(PostVideoRefreshService)
            if (post.videoTitle != null) {
                post.videoTitle = result.title
            }
        }

        if (post.description.isNullOrBlank() && !result.description.isNullOrBlank()) {
            post.description = result.description
        }

        // 분석하는 사이 사용자가 직접 골랐으면 더하지 않는다
        if (post.categoryIds.isEmpty()) {
            post.categoryIds.addAll(categoryIds)
        }

        post.aiStatus = AIStatus.COMPLETED
        post.aiStatusReason = if (summary == null) AIStatusReason.SUMMARY_EMPTY else null
        post.aiContentLength = null
        postRepository.save(post)
        postAIAnalysisLogService.recordResult(post)
        return PostEmbeddingText.document(post)
    }

    /** 실패를 남긴다. 남겼으면 true. */
    @Transactional
    fun markFailed(postId: UUID, url: String, reason: AIStatusReason): Boolean {
        val post = findUnchanged(postId, url) ?: return false

        post.aiStatus = AIStatus.FAILED
        post.aiStatusReason = reason
        post.aiContentLength = null
        postRepository.save(post)
        postAIAnalysisLogService.recordResult(post)
        return true
    }

    /** 본문을 읽지 못해 분석할 수 없음을 이유와 함께 남긴다. 이미 있는 요약은 그대로 둔다. 남겼으면 true. */
    @Transactional
    fun markWithoutContent(postId: UUID, url: String, metadata: UrlMetadata): Boolean {
        val post = findUnchanged(postId, url)?.takeIf { it.aiStatus == AIStatus.PENDING } ?: return false

        post.markWithoutContent(metadata)
        postRepository.save(post)
        postAIAnalysisLogService.recordResult(post)
        return true
    }

    /** 임베딩을 저장한다. 저장했으면 true. */
    @Transactional
    fun saveEmbedding(postId: UUID, url: String, embedding: FloatArray): Boolean {
        findUnchanged(postId, url) ?: return false

        postRepository.updateEmbedding(postId, PostEmbeddingText.toVectorLiteral(embedding))
        return true
    }

    private fun findUnchanged(postId: UUID, url: String): TablePost? = postRepository.findByIdForUpdate(postId)?.takeIf { it.url == url }
}
