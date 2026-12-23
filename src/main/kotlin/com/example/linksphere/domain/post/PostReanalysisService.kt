package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.global.job.JobPublisher
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

/**
 * 관리자가 다시 맡긴 글의 링크를 읽어 분석한다(PostAIAdminService.retry). 기존 `ai-analysis` 잡은 이미 읽은 본문을 받으므로 따로 둔다.
 *
 * - 한 건씩 차례로 처리한다. 동시에 돌리면 Gemini 분당 한도에 몰린다(docs/AI-ASYNC-PROCESSING.md §5.4).
 * - 다음 글을 시작하기 전에 시간을 보고, 넘었으면 남은 글을 새 잡으로 넘긴다. 잡마다 적어도 한 건은 처리하므로 끝없이 이어지지 않는다.
 * - Lambda가 잡을 다시 실행할 수 있어 아직 PENDING인 글만 처리한다(PostAIResultProcessor.findReanalysisTarget).
 */
@Service
class PostReanalysisService(
    private val urlMetadataExtractor: UrlMetadataExtractor,
    private val postAIResultProcessor: PostAIResultProcessor,
    private val postAIService: PostAIService,
    private val jobPublisher: JobPublisher,
) {

    private val logger = LoggerFactory.getLogger(PostReanalysisService::class.java)

    companion object {
        // Lambda 제한 120초에서 글 하나의 시간 제한을 더한 105초를 뺀 값이다 - 크롤링 5초, 분석 50초, 임베딩 50초(Gemini는 연결 5초 + 응답
        // 45초). 리다이렉트가 여러 번이거나, 첫 모델이 늦게 5xx를 주거나, 한국어 요약을 다시 물으면 글 하나로도 120초를 넘을 수 있다 -
        // `ai-analysis` 잡도 같다. 그러면 Lambda가 잡을 다시 실행하고, 그래도 남은 글은 1시간 뒤 관리자 화면에 멈춘 글로 나온다.
        // 잡이 이어지는 횟수는 PostAIAdminService.MAX_RETRY를 넘지 않는다 - 약 16번 이어지면 Lambda가 재귀 호출로 보고 멈춘다.
        internal const val START_LIMIT_MILLIS = 15_000L
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onPostReanalysisRequested(event: PostReanalysisRequestedEvent) {
        publish(event.postIds)
    }

    // @Transactional을 붙이지 않는다 - 크롤링과 Gemini를 기다리는 동안 DB 연결을 쥐지 않는다(PostAIService.analyzePost와 같다)
    fun reanalyze(postIds: List<UUID>) = reanalyze(postIds, System::currentTimeMillis)

    internal fun reanalyze(postIds: List<UUID>, currentTimeMillis: () -> Long) {
        val startLimit = currentTimeMillis() + START_LIMIT_MILLIS

        postIds.forEachIndexed { index, postId ->
            if (index > 0 && currentTimeMillis() > startLimit) {
                val remaining = postIds.drop(index)
                logger.info("[AI] 다시 분석 - 시간이 지나 남은 ${remaining.size}건을 새 잡으로 넘김")
                publish(remaining)
                return
            }

            // 한 글의 예외가 나머지를 막지 않는다. 그 글은 PENDING으로 남아 1시간 뒤 멈춘 글로 나온다
            runCatching { reanalyzeOne(postId) }.onFailure { e -> logger.error("[AI] 다시 분석 실패 - postId: $postId", e) }
        }
    }

    private fun reanalyzeOne(postId: UUID) {
        val target = postAIResultProcessor.findReanalysisTarget(postId)
        if (target == null) {
            logger.info("[AI] 다시 분석할 글이 없거나 이미 끝남 - postId: $postId")
            return
        }

        val metadata = urlMetadataExtractor.extract(target.url)
        val content = metadata.pageContent
        if (content == null) {
            logger.info("[AI] 다시 분석 - 본문을 읽지 못함 - postId: $postId, reason: ${metadata.contentFailure}")
            postAIResultProcessor.markWithoutContent(postId, target.url, metadata)
            return
        }

        postAIService.analyzePost(
            PostContentCrawledEvent(
                postId = postId,
                userId = target.userId,
                title = target.title,
                description = target.description,
                content = content,
                existingTags = target.tags,
                url = target.url,
            ),
        )
    }

    private fun publish(postIds: List<UUID>) {
        jobPublisher.publish(PostReanalysisJobHandler.JOB_NAME, PostReanalysisRequestedEvent(postIds), "postIds: $postIds")
    }
}
