package com.example.linksphere.domain.post

import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiAnswerException
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.GeminiFailure
import com.example.linksphere.infra.ai.dto.AIAnalysisResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.HttpStatus
import org.springframework.web.client.HttpClientErrorException
import java.util.Optional
import java.util.UUID
import java.util.concurrent.CompletableFuture

@ExtendWith(MockitoExtension::class, OutputCaptureExtension::class)
class PostAIServiceTest {

    @Mock private lateinit var postRepository: PostRepository

    @Mock private lateinit var geminiClient: GeminiClient

    @Mock private lateinit var postCategoryClassifier: PostCategoryClassifier

    @Mock private lateinit var jobPublisher: JobPublisher

    @Mock private lateinit var postAIAnalysisLogRepository: PostAIAnalysisLogRepository

    // 저장 규칙은 PostAIResultProcessor에 있어, 목으로 바꾸지 않고 같은 목 저장소로 만든 실물을 끼운다
    private val postAIService by lazy {
        PostAIService(postRepository, geminiClient, postCategoryClassifier, jobPublisher, PostAIResultProcessor(postRepository, PostAIAnalysisLogService(postAIAnalysisLogRepository)))
    }

    private val userId = UUID.randomUUID()

    // 카테고리를 미리 채워 postCategoryClassifier 경로(분류 폴백)를 건너뛰고
    // 이 테스트가 검증하려는 제목·설명 폴백만 격리해서 본다.
    private fun post(title: String, description: String? = null) = TablePost(
        id = UUID.randomUUID(),
        userId = userId,
        url = "https://example.com/article",
        title = title,
        description = description,
        categoryIds = mutableSetOf(1L),
    )

    // Mockito ArgumentMatchers.eq()는 자바에서 null을 반환해 Kotlin non-null 파라미터
    // (UUID)를 검증할 때 "eq(...) must not be null" NPE가 난다. 이 레포에 mockito-kotlin
    // 의존성이 없어, 이 매칭 시도가 던지는 null을 실제 값으로 대체해 부작용(매처 등록)만
    // 남기는 우회 함수를 이 테스트 파일 안에서만 둔다.
    private fun <T> eqNotNull(value: T): T = ArgumentMatchers.eq(value) ?: value

    private fun stubPost(postId: UUID, target: TablePost) {
        `when`(postRepository.findById(postId)).thenReturn(Optional.of(target))
        `when`(postRepository.findByIdForUpdate(postId)).thenReturn(target)
    }

    private fun event(postId: UUID) = PostContentCrawledEvent(
        postId = postId,
        userId = userId,
        title = "제목",
        description = null,
        content = "본문 내용",
        existingTags = emptyList(),
    )

    @Test
    fun `analyzePost는 제목이 빈약하면 AI 제목으로 교체한다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "https://example.com/article")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList(), title = "AI가 지은 제목")))

        postAIService.analyzePost(event(postId))

        assertEquals("AI가 지은 제목", target.title)
    }

    // 맞추지 않으면 다음 확인 때 회원이 직접 쓴 제목으로 보인다(PostVideoRefreshService)
    @Test
    fun `analyzePost는 유튜브 영상의 제목을 AI 제목으로 바꾸면 받은 제목도 함께 맞춘다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "https://example.com/article").apply { videoTitle = title }
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList(), title = "AI가 지은 제목")))

        postAIService.analyzePost(event(postId))

        assertEquals("AI가 지은 제목", target.videoTitle)
    }

    @Test
    fun `analyzePost는 제목이 정상이면 AI 제목이 있어도 바꾸지 않는다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList(), title = "AI가 지은 제목")))

        postAIService.analyzePost(event(postId))

        assertEquals("이미 좋은 제목입니다", target.title)
    }

    @Test
    fun `analyzePost는 설명이 없으면 AI 설명으로 채운다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다", description = null)
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList(), description = "AI가 지은 설명")))

        postAIService.analyzePost(event(postId))

        assertEquals("AI가 지은 설명", target.description)
    }

    @Test
    fun `analyzePost는 설명이 있으면 AI 설명이 있어도 바꾸지 않는다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다", description = "크롤링된 설명")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList(), description = "AI가 지은 설명")))

        postAIService.analyzePost(event(postId))

        assertEquals("크롤링된 설명", target.description)
    }

    @Test
    fun `analyzePost는 요약이 비어도 태그를 저장하고 COMPLETED로 남긴다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = listOf("AI", "학습"))))

        postAIService.analyzePost(event(postId))

        assertEquals(listOf("AI", "학습"), target.tags)
        assertEquals(AIStatus.COMPLETED, target.aiStatus)
        assertEquals(null, target.aiSummary)
    }

    @Test
    fun `analyzePost는 요약이 비어도 빈약한 제목은 AI 제목으로 교체한다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "https://example.com/article")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = emptyList(), title = "AI가 지은 제목")))

        postAIService.analyzePost(event(postId))

        assertEquals("AI가 지은 제목", target.title)
        assertEquals(AIStatus.COMPLETED, target.aiStatus)
    }

    @Test
    fun `analyzePost는 아무것도 못 건지면 FAILED로 남긴다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = emptyList())))

        postAIService.analyzePost(event(postId))

        assertEquals(AIStatus.FAILED, target.aiStatus)
    }

    @Test
    fun `analyzePost는 빈 요약으로 기존 aiSummary를 덮지 않는다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다").apply { aiSummary = "기존 요약" }
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = listOf("새태그"))))

        postAIService.analyzePost(event(postId))

        assertEquals("기존 요약", target.aiSummary)
    }

    @Test
    fun `analyzePost는 성공하면 임베딩을 저장한다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList())))
        val embedding = FloatArray(768) { 0.1f }
        `when`(geminiClient.embedDocument(anyString())).thenReturn(embedding)

        postAIService.analyzePost(event(postId))

        verify(postRepository).updateEmbedding(postId, PostEmbeddingText.toVectorLiteral(embedding))
    }

    @Test
    fun `analyzePost는 임베딩이 실패해도 이미 저장된 요약 결과를 되돌리지 않는다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList())))
        `when`(geminiClient.embedDocument(anyString())).thenThrow(RuntimeException("Gemini 임베딩 API 오류"))

        postAIService.analyzePost(event(postId))

        assertEquals(AIStatus.COMPLETED, target.aiStatus)
        assertEquals("요약", target.aiSummary)
    }

    @Test
    fun `analyzePost는 임베딩이 null이면 저장을 시도하지 않는다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = emptyList())))
        `when`(geminiClient.embedDocument(anyString())).thenReturn(null)

        postAIService.analyzePost(event(postId))

        verify(postRepository, never()).updateEmbedding(eqNotNull(postId), anyString())
    }

    @Test
    fun `analyzePost는 Gemini 답을 쓸 수 없으면 요약 없이 FAILED로 남긴다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다")
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.failedFuture(IllegalStateException("Gemini 답이 JSON 객체가 아님 - length: 3")))

        postAIService.analyzePost(event(postId))

        assertEquals(AIStatus.FAILED, target.aiStatus)
        assertEquals(null, target.aiSummary)
    }

    @Test
    fun `analyzePost는 카테고리 분류가 실패하면 경고를 남기고 요약을 저장한다`(output: CapturedOutput) {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다").apply { categoryIds.clear() }
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "요약", tags = listOf("새태그"))))
        `when`(postCategoryClassifier.classifyAsync("이미 좋은 제목입니다", null, emptyList()))
            .thenReturn(CompletableFuture.failedFuture(RuntimeException("Gemini 분류 API 오류")))

        postAIService.analyzePost(event(postId))

        assertEquals("요약", target.aiSummary)
        assertEquals(listOf("새태그"), target.tags)
        assertEquals(AIStatus.COMPLETED, target.aiStatus)
        assertEquals(emptySet<Long>(), target.categoryIds)
        val warning = output.all.lines().single { it.contains("카테고리 분류 실패(요약은 유지) - postId: $postId") }
        assertTrue(warning.contains("WARN"), warning)
        assertFalse(output.all.contains("[AI] 분석 실패"), output.all)
    }

    @Test
    fun `analyzePost는 요약과 카테고리 분류가 모두 실패하면 FAILED로 남긴다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다").apply { categoryIds.clear() }
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.failedFuture(RuntimeException("Gemini 요약 API 오류")))
        `when`(postCategoryClassifier.classifyAsync("이미 좋은 제목입니다", null, emptyList()))
            .thenReturn(CompletableFuture.failedFuture(RuntimeException("Gemini 분류 API 오류")))

        postAIService.analyzePost(event(postId))

        assertEquals(AIStatus.FAILED, target.aiStatus)
        assertEquals(null, target.aiSummary)
    }

    @Test
    fun `analyzePost는 저장할 때 요약과 태그를 로그에 남기지 않는다`(output: CapturedOutput) {
        val withSummary = UUID.randomUUID()
        val withoutSummary = UUID.randomUUID()
        stubPost(withSummary, post(title = "비밀-제목입니다", description = "비밀-설명"))
        stubPost(withoutSummary, post(title = "비밀-제목입니다", description = "비밀-설명"))
        `when`(geminiClient.analyzeContentAsync("비밀-제목입니다", null, "본문 내용"))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = "비밀-요약", tags = listOf("비밀-태그"))))
            .thenReturn(CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = listOf("비밀-태그"))))

        postAIService.analyzePost(event(withSummary))
        postAIService.analyzePost(event(withoutSummary))

        assertFalse(output.all.contains("비밀-"), output.all)
        assertTrue(output.all.contains("summaryLength: 5, tagCount: 1"), output.all)
        assertTrue(output.all.contains("요약 없이 부분 저장"), output.all)
    }

    @Test
    fun `analyzePost는 실패한 이유를 남긴다`() {
        val failures =
            mapOf(
                HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS) to AIStatusReason.AI_QUOTA_EXCEEDED,
                GeminiAnswerException(GeminiFailure.REFUSED, "막힘") to AIStatusReason.AI_REFUSED,
                GeminiAnswerException(GeminiFailure.TRUNCATED, "끊김") to AIStatusReason.AI_TRUNCATED,
                RuntimeException("시간 초과") to AIStatusReason.AI_ERROR,
            )

        failures.forEach { (failure, reason) ->
            val postId = UUID.randomUUID()
            val target = post(title = "이미 좋은 제목입니다").apply { aiContentLength = 26 }
            stubPost(postId, target)
            // supplyAsync는 운영처럼 예외를 CompletionException으로 감싼다
            `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용")).thenReturn(CompletableFuture.supplyAsync { throw failure })

            postAIService.analyzePost(event(postId))

            assertEquals(reason, target.aiStatusReason)
            assertEquals(null, target.aiContentLength)
        }
    }

    @Test
    fun `analyzePost는 요약이 비었으면 그 이유를 남기고, 요약이 있으면 지난 이유를 지운다`() {
        val postId = UUID.randomUUID()
        val target = post(title = "이미 좋은 제목입니다").apply { aiSummary = "기존 요약" }
        stubPost(postId, target)
        `when`(geminiClient.analyzeContentAsync("이미 좋은 제목입니다", null, "본문 내용")).thenReturn(
            CompletableFuture.completedFuture(AIAnalysisResult(summary = null, tags = listOf("새태그"))),
            CompletableFuture.completedFuture(AIAnalysisResult(summary = "새 요약", tags = emptyList())),
        )

        postAIService.analyzePost(event(postId))
        assertEquals(AIStatusReason.SUMMARY_EMPTY, target.aiStatusReason)

        postAIService.analyzePost(event(postId))
        assertEquals(null, target.aiStatusReason)
        assertEquals("새 요약", target.aiSummary)
    }
}
