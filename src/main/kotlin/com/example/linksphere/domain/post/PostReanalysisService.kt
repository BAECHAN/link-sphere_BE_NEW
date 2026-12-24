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
 * - 한 건씩 차례로, 분석한 글 다음에는 간격을 두고 처리한다. 몰아서 돌리면 Gemini 분당 한도를 넘는다(docs/AI-ASYNC-PROCESSING.md §5.11).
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
        // Lambda 제한 120초에서 글 하나의 크롤링 5초와 분석 50초(Gemini는 연결 5초 + 응답 45초)를 빼고 5초를 남긴 값이다. 마지막 글이 임베딩에서
        // 또 50초를 기다리거나, 리다이렉트가 여러 번이거나, 첫 모델이 늦게 5xx를 주거나, 한국어 요약을 다시 물으면 120초를 넘을 수 있다. 그러면
        // Lambda가 잡을 다시 실행하고(끝난 글은 건너뛴다), 그래도 남은 글은 1시간 뒤 관리자 화면에 멈춘 글로 나온다.
        // 짧게 줄이지 않는다 - 15초면 PostAIAdminService.MAX_RETRY건에 잡이 13번 이어지고, 글이 조금만 느려도 Lambda가 재귀 호출로 보고
        // 멈추는 약 16번에 닿는다.
        internal const val START_LIMIT_MILLIS = 60_000L

        // Gemini 무료 한도에 맞춘 값이다. 글 하나가 보통 요약과 분류로 두 번까지 부르고, 두 모델을 합쳐 1분에 약 30번이다
        // (docs/AI-ASYNC-PROCESSING.md §5.11)
        private const val ANALYSIS_INTERVAL_MILLIS = 4_000L
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onPostReanalysisRequested(event: PostReanalysisRequestedEvent) {
        publish(event.postIds)
    }

    // @Transactional을 붙이지 않는다 - 크롤링과 Gemini를 기다리는 동안 DB 연결을 쥐지 않는다(PostAIService.analyzePost와 같다)
    fun reanalyze(postIds: List<UUID>) = reanalyze(postIds, System::currentTimeMillis, Thread::sleep)

    internal fun reanalyze(postIds: List<UUID>, currentTimeMillis: () -> Long, sleep: (Long) -> Unit) {
        val startLimit = currentTimeMillis() + START_LIMIT_MILLIS
        var nextStart = 0L

        postIds.forEachIndexed { index, postId ->
            // 넘기기 전에 기다린다. 넘긴 뒤에는 새 잡이 앞 글을 언제 시작했는지 모른다
            val waitMillis = nextStart - currentTimeMillis()
            if (waitMillis > 0) sleep(waitMillis)

            val startedAt = currentTimeMillis()
            if (index > 0 && startedAt > startLimit) {
                val remaining = postIds.drop(index)
                logger.info("[AI] 다시 분석 - 시간이 지나 남은 ${remaining.size}건을 새 잡으로 넘김")
                publish(remaining)
                return
            }

            // 한 글의 예외가 나머지를 막지 않는다. 그 글은 PENDING으로 남아 1시간 뒤 멈춘 글로 나온다
            val analyzed = runCatching { reanalyzeOne(postId) }.onFailure { e -> logger.error("[AI] 다시 분석 실패 - postId: $postId", e) }.getOrDefault(false)
            if (analyzed) nextStart = startedAt + ANALYSIS_INTERVAL_MILLIS
        }
    }

    /** Gemini에 분석을 맡겼으면 true. 끝난 글이거나 본문을 읽지 못했으면 부르지 않는다. */
    private fun reanalyzeOne(postId: UUID): Boolean {
        val target = postAIResultProcessor.findReanalysisTarget(postId)
        if (target == null) {
            logger.info("[AI] 다시 분석할 글이 없거나 이미 끝남 - postId: $postId")
            return false
        }

        val metadata = urlMetadataExtractor.extract(target.url)
        val content = metadata.pageContent
        if (content == null) {
            logger.info("[AI] 다시 분석 - 본문을 읽지 못함 - postId: $postId, reason: ${metadata.contentFailure}")
            postAIResultProcessor.markWithoutContent(postId, target.url, metadata)
            return false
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
        return true
    }

    private fun publish(postIds: List<UUID>) {
        jobPublisher.publish(PostReanalysisJobHandler.JOB_NAME, PostReanalysisRequestedEvent(postIds), "postIds: $postIds")
    }
}
