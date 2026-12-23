package com.example.linksphere.domain.post

import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.GeminiFailure
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

@Service
class PostAIService(
    private val postRepository: PostRepository,
    private val geminiClient: GeminiClient,
    private val postCategoryClassifier: PostCategoryClassifier,
    private val jobPublisher: JobPublisher,
    private val postAIResultProcessor: PostAIResultProcessor,
) {

    private val logger = LoggerFactory.getLogger(PostAIService::class.java)

    // 여기서 직접 Gemini를 호출하지 않는다 — 원래 요청(POST /post)과 같은 실행 환경 안에서
    // 계속 처리하면 handleRequest() 반환 후 컨테이너가 얼어붙는 문제를 다시 겪는다.
    // 뒷일로 맡기기만 하고(JobPublisher — 운영은 별도 Lambda 호출) 즉시 리턴한다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onPostContentCrawled(event: PostContentCrawledEvent) {
        logger.info("[AI] 이벤트 수신 (커밋 후), 별도 Lambda 호출로 위임 - postId: ${event.postId}")
        jobPublisher.publish(AIAnalysisJobHandler.JOB_NAME, event, "postId: ${event.postId}")
    }

    // 맡긴 뒷일을 AIAnalysisJobHandler가 받아 호출하는 실제 처리부.
    // 운영에서는 원래 요청과 완전히 독립된 실행 환경이므로 여기서 오래 걸려도 CloudFront/원래 응답에 영향 없다.
    // @Transactional을 붙이지 않는다 - Gemini를 기다리는 동안 DB 연결과 글 행 잠금을 쥐지 않고, 읽기와 쓰기는
    // PostAIResultProcessor의 짧은 트랜잭션이 맡는다.
    fun analyzePost(event: PostContentCrawledEvent) {
        val postId = event.postId
        val description = event.description
        val content = event.content
        val existingTags = event.existingTags

        val target = postAIResultProcessor.findTarget(postId)
        if (target == null) {
            // AI 작업이 위임된 뒤 사용자가 post를 삭제한 정상적인 레이스다.
            logger.info("[AI] Post가 이미 삭제됨 - postId: $postId")
            return
        }

        // event의 본문은 맡길 때의 링크를 크롤링한 것이다. url이 없는 이벤트(로컬 백필 도구, 이 필드 이전 버전이 맡긴 것)는
        // 지금 링크의 본문으로 본다.
        if (event.url != null && event.url != target.url) {
            logger.info("[AI] 분석을 맡긴 뒤 링크가 바뀌어 건너뜀 - postId: $postId")
            return
        }

        val embeddingText =
            try {
                analyzeAndSave(postId, target, description, content, existingTags)
            } catch (e: Exception) {
                logger.error("[AI] 분석 실패 - postId: $postId", e)

                if (!postAIResultProcessor.markFailed(postId, target.url, AIStatusReason.from(GeminiFailure.from(e)))) {
                    logDiscarded(postId)
                }

                return
            }

        if (embeddingText == null) {
            logDiscarded(postId)
            return
        }

        // 임베딩은 요약과 독립된 실패 단위다 - runCatching으로 감싸 실패해도 위에서 이미
        // 커밋된 COMPLETED 상태·요약을 FAILED로 되돌리지 않는다.
        runCatching {
            val embedding = geminiClient.embedDocument(embeddingText)

            if (embedding != null && !postAIResultProcessor.saveEmbedding(postId, target.url, embedding)) {
                logDiscarded(postId)
            }
        }.onFailure { e -> logger.warn("[AI] 임베딩 실패(요약은 유지) - postId: $postId", e) }
    }

    /** Gemini로 분석해 저장하고 임베딩을 만들 글을 돌려준다. 그 사이 글이 지워졌거나 링크가 바뀌어 저장하지 않았으면 null. */
    private fun analyzeAndSave(
        postId: UUID,
        target: PostAITarget,
        description: String?,
        content: String,
        existingTags: List<String>,
    ): String? {
        // 제목이 빈약하면 프롬프트에 URL 문자열을 넣어 모델을 오염시키지 않는다.
        // AI가 새 제목을 쓸지 판단하는 게이트도 이 값 하나로 통일한다.
        val promptTitle = if (target.titleIsWeak) "" else target.title

        // 요약과 카테고리 분류를 병렬로 돌린다. 카테고리 분류는 요약이 만들어낼 AI 태그
        // 대신 크롤링 시점의 기존 태그만 입력으로 쓴다 — 순차 의존을 끊어야 병렬화가 되고,
        // 태그 매칭 1차 필터는 기존 태그만으로도 대체로 충분하다.
        val summaryFuture = geminiClient.analyzeContentAsync(promptTitle, description, content)
        val categoryFuture =
            if (target.hasCategories) {
                null
            } else {
                postCategoryClassifier.classifyAsync(promptTitle, description, existingTags)
            }

        val analysisResult = summaryFuture.join()
        val mergedTags = existingTags + analysisResult.tags.filter { !existingTags.contains(it) }

        // JS로 렌더되는 페이지(YouTube·d2.naver.com 등)는 크롤링 본문이 사실상 비어 있어
        // 모델이 summary를 빈 값으로 돌려준다. 없는 내용을 지어내게 강요하는 대신 요약만
        // 비워 두고, 같은 응답에서 얻은 태그·제목·설명·카테고리는 그대로 저장한다. 단 넷
        // 다 비었다면 그건 "본문이 없다"가 아니라 응답 자체가 실패한 것이므로(API 키 누락
        // 시 analyzeContent가 전부 null을 돌려준다) FAILED로 남긴다.
        val newSummary = analysisResult.summary?.takeIf { it.isNotBlank() }
        val hasAnySignal =
            newSummary != null ||
                mergedTags.size > existingTags.size ||
                !analysisResult.title.isNullOrBlank() ||
                !analysisResult.description.isNullOrBlank()
        if (!hasAnySignal) {
            throw RuntimeException("AI Analysis returned nothing usable")
        }
        if (newSummary == null) {
            logger.warn(
                "[AI] 요약 없이 부분 저장 - postId: $postId, contentLength: ${content.length}, tagCount: ${mergedTags.size}",
            )
        }

        // 카테고리 분류도 요약과 독립된 실패 단위다 - 실패하면 카테고리만 비워 두고 이미 받은 요약은 저장한다.
        val categoryIds =
            runCatching { categoryFuture?.join().orEmpty() }
                .onFailure { e -> logger.warn("[AI] 카테고리 분류 실패(요약은 유지) - postId: $postId", e) }
                .getOrDefault(emptyList())

        val embeddingText = postAIResultProcessor.saveResult(postId, target, analysisResult, mergedTags, categoryIds)

        if (embeddingText != null) {
            logger.info("[AI] 분석 완료 - postId: $postId, summaryLength: ${newSummary?.length ?: 0}, tagCount: ${mergedTags.size}")
        }

        return embeddingText
    }

    private fun logDiscarded(postId: UUID) {
        logger.info("[AI] 분석 중 post가 삭제됐거나 링크가 바뀌어 결과를 버림 - postId: $postId")
    }

    /**
     * 임베딩 저장 - 네이티브 @Modifying UPDATE라 트랜잭션이 있어야 실행된다. 트랜잭션 밖(CommandLineRunner)에서
     * 부르는 PostEmbeddingBackfillRunner 전용이다. analyzePost는 링크가 그대로인지 확인하는
     * PostAIResultProcessor.saveEmbedding을 쓴다.
     */
    @Transactional
    fun saveEmbedding(postId: UUID, embedding: FloatArray) {
        postRepository.updateEmbedding(postId, PostEmbeddingText.toVectorLiteral(embedding))
    }
}
