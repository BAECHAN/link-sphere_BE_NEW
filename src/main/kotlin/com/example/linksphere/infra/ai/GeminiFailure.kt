package com.example.linksphere.infra.ai

import org.springframework.web.client.HttpStatusCodeException
import java.util.concurrent.CompletionException

/** Gemini에서 쓸 수 있는 답을 받지 못한 이유. */
enum class GeminiFailure {
    QUOTA_EXCEEDED, // 사용량 한도를 넘었다
    REFUSED, // 안전·저작권 같은 규칙에 걸려 답하지 않았다
    TRUNCATED, // 답이 길이 한도에 걸려 끊겼다
    OTHER,
    ;

    companion object {
        private const val TOO_MANY_REQUESTS = 429

        // 값의 뜻은 https://aistudio.google.com/api-reference/generate-content 의 FinishReason·BlockReason. 막힌 요청은 GeminiClient가 BLOCKED_를 붙인다
        private val REFUSED_REASONS = setOf("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "LANGUAGE", "ESCALATION")

        fun from(finishReason: String?): GeminiFailure = when {
            finishReason == "MAX_TOKENS" || finishReason == "CONTINUATION" -> TRUNCATED
            finishReason in REFUSED_REASONS || finishReason?.startsWith("BLOCKED_") == true -> REFUSED
            else -> OTHER
        }

        // 비동기로 부른 것의 예외는 CompletionException에 싸여 온다
        fun from(exception: Throwable): GeminiFailure = when (val cause = (exception as? CompletionException)?.cause ?: exception) {
            is GeminiAnswerException -> cause.failure
            is HttpStatusCodeException -> if (cause.statusCode.value() == TOO_MANY_REQUESTS) QUOTA_EXCEEDED else OTHER
            else -> OTHER
        }
    }
}

/** 답이 왔지만 쓸 수 없다. 메시지는 로그에 남으므로 답의 내용을 넣지 않는다. */
class GeminiAnswerException(val failure: GeminiFailure, message: String) : IllegalStateException(message)
