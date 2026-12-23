package com.example.linksphere.infra.ai.dto

data class GeminiRequest(
    val systemInstruction: Content,
    val contents: List<Content>,
    val generationConfig: GenerationConfig,
)

// 답이 잘리거나 막히면 parts가, 글자가 아닌 조각이면 text가 빠져 온다. 기본값이 없으면 종료 이유를 읽기 전에 역직렬화가 실패한다.
data class Content(val role: String = "user", val parts: List<Part> = emptyList())

data class Part(val text: String = "")

// 정해진 모양의 JSON으로 답하게 한다. REST 필드 이름은 공식 예시를 따른다
// (https://aistudio.google.com/docs/structured-output?generate-content=true)
data class GenerationConfig(val responseFormat: ResponseFormat)

data class ResponseFormat(val text: TextResponseFormat)

data class TextResponseFormat(val schema: Map<String, Any>, val mimeType: String = "APPLICATION_JSON")

data class GeminiResponse(
    val candidates: List<Candidate>?,
    val promptFeedback: PromptFeedback? = null,
    val usageMetadata: UsageMetadata? = null,
)

data class Candidate(val content: Content?, val finishReason: String?, val index: Int?)

// 입력이 차단되면 후보 없이 이 이유만 온다
data class PromptFeedback(val blockReason: String?)

data class UsageMetadata(val promptTokenCount: Int?, val candidatesTokenCount: Int?, val thoughtsTokenCount: Int?)

data class AIAnalysisResult(
    val summary: String?,
    val tags: List<String>,
    val title: String? = null,
    val description: String? = null,
)

/** 글을 고를 봇 하나의 관심사와 후보(GeminiClient.selectFeedItems). */
data class FeedSelectionBot(val topic: String, val candidates: List<FeedSelectionCandidate>)

data class FeedSelectionCandidate(val source: String, val title: String)

// embedContent 전용 - generateContent와 URL 경로는 같은 패밀리지만 요청 바디는 완전히
// 다르다. generateContent와 달리 모델명을 URL뿐 아니라 바디에도 "models/{model}" 형태로
// 함께 보내야 한다. outputDimensionality는 공식 문서(ai.google.dev/api/embeddings)가
// "권장"이라고 설명한 config.outputDimensionality 중첩 형태로 보내면
// gemini-embedding-2가 400("Unknown name \"config\"")으로 거부한다 - 실제로 curl로
// 직접 호출해 확인한 결과 최상위 outputDimensionality 필드라야 받아들인다(2026-09-27,
// 문서 예시가 이 모델 버전과 안 맞았던 것으로 보인다).
data class EmbedContentRequest(
    val model: String,
    val content: Content,
    val outputDimensionality: Int? = null,
)

data class EmbedContentResponse(val embedding: ContentEmbedding?)

data class ContentEmbedding(val values: List<Float>?)
