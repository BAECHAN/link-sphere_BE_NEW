package com.example.linksphere.infra.ai

import com.example.linksphere.infra.ai.dto.*
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpStatusCodeException
import org.springframework.web.client.RestClient
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.http.HttpClient
import java.time.Duration
import java.util.concurrent.CompletableFuture

@Component
class GeminiClient(
    @Value("\${gemini.api.key}") private val apiKey: String,
    // 앞에서부터 시도하고, 쿼터 소진(429)·서버 오류(5xx)면 다음 모델로 폴백한다
    @Value("\${gemini.api.models:gemini-3.5-flash-lite,gemini-3.1-flash-lite}")
    private val models: List<String>,
    @Value("\${gemini.api.base-url:https://generativelanguage.googleapis.com/v1beta/models}")
    private val baseUrl: String,
) {
    private val logger = LoggerFactory.getLogger(GeminiClient::class.java)
    private val mapper = jacksonObjectMapper()

    // Gemini가 JSON 뒤에 글자를 덧붙여도 앞의 값은 쓴다. Jackson 3은 기본으로 이런 답에 예외를 던진다
    private val jsonReader = mapper.reader().without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

    // 타임아웃 미설정 시 무제한 대기 → 별도 Lambda 호출(ai-analysis 잡)에서 AI 분석 전용으로
    // 실행되므로 CloudFront 60초 제약은 없지만, Lambda 함수 자체 타임아웃(120초) 안에는
    // 들어와야 하므로 커넥트/응답 상한은 그대로 둔다.
    private val requestFactory =
        JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
            .apply { setReadTimeout(Duration.ofSeconds(45)) }
    private val restClient = RestClient.builder().requestFactory(requestFactory).build()

    // 검색 질의 임베딩은 실제 검색 요청 스레드에서 동기 호출된다 - 문서 임베딩(AI 잡, 별도
    // Lambda 호출이라 시간 여유 있음)과 달리 짧게 끊어야 검색 자체가 느려지지 않는다.
    // 실패하면 embedQuery가 null을 돌려주고 호출부가 키워드 전용으로 폴백한다.
    private val queryRequestFactory =
        JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build())
            .apply { setReadTimeout(Duration.ofMillis(1500)) }
    private val queryRestClient = RestClient.builder().requestFactory(queryRequestFactory).build()

    // 피드 수집은 한 Lambda 호출(120초) 안에서 출처를 읽고 글까지 고른다. 모델 둘을 모두 기다려도 남은 시간에 끝나야 한다
    private val feedSelectionRequestFactory =
        JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
            .apply { setReadTimeout(Duration.ofSeconds(20)) }
    private val feedSelectionRestClient = RestClient.builder().requestFactory(feedSelectionRequestFactory).build()

    // 요약 모델과 별도 상수 - 서로 다른 임베딩 모델의 벡터는 비교할 수 없어 generateContent
    // 처럼 실패 시 다음 모델로 폴백하는 방식을 쓰지 않는다.
    private val embeddingModel = "gemini-embedding-2"
    private val embeddingDimensions = 768

    init {
        logger.info("[GeminiClient] Initialized with models: $models")
    }

    /**
     * 모델 목록을 순서대로 시도한다.
     * 다음 경우에만 다음 모델로 넘어간다.
     *  - 429: 쿼터·레이트 초과 (RPM 초과는 1분을 기다려야 회복되므로 대기 없이 바로 폴백)
     *  - 5xx: 일시적 과부하(503 등)
     *  - 404: 모델이 없거나 지원 종료됨 (모델 은퇴 시 서비스가 멈추지 않도록)
     * 인증(401/403)·요청 형식(400) 오류는 모델을 바꿔도 동일하게 실패하므로 즉시 던진다.
     */
    private fun generateContent(
        task: String,
        instruction: String,
        input: String,
        schema: Map<String, Any>,
        client: RestClient = restClient,
    ): GeminiResponse? {
        val request =
            GeminiRequest(
                systemInstruction = Content(parts = listOf(Part(text = instruction))),
                contents = listOf(Content(parts = listOf(Part(text = input), Part(text = GeminiPrompts.CLOSING)))),
                generationConfig = GenerationConfig(ResponseFormat(TextResponseFormat(schema))),
            )

        models.forEachIndexed { index, model ->
            val startedAt = System.nanoTime()

            try {
                val response =
                    client
                        .post()
                        .uri("$baseUrl/$model:generateContent?key=$apiKey")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(GeminiResponse::class.java)
                logResponse(task, model, response, Duration.ofNanos(System.nanoTime() - startedAt))
                return response
            } catch (e: HttpStatusCodeException) {
                val status = e.statusCode
                val isRetryable = status.value() == 429 || status.value() == 404 || status.is5xxServerError
                if (!isRetryable || index == models.lastIndex) throw e
                logger.warn("[Gemini API] $model 실패($status) → 다음 모델로 폴백 (모델명 오타 여부 확인 필요)")
            }
        }

        return null
    }

    // 글 제목·본문·응답은 남기지 않는다 - 비공개 글도 이 경로를 타고 로그는 90일 보관된다(docs/DATA-PROTECTION.md §5-3).
    // 요약이 이상할 때는 종료 이유와 토큰 수로 좁히고, 원문이 필요하면 geminiLiveTest로 다시 부른다.
    private fun logResponse(task: String, model: String, response: GeminiResponse?, elapsed: Duration) {
        val usage = response?.usageMetadata
        logger.info(
            "[Gemini API] 응답 - task: $task, model: $model, finishReason: ${response.finishReason()}, " +
                "durationMs: ${elapsed.toMillis()}, promptTokens: ${usage?.promptTokenCount}, " +
                "outputTokens: ${usage?.candidatesTokenCount}, thoughtTokens: ${usage?.thoughtsTokenCount}",
        )
    }

    fun analyzeContent(title: String, description: String?, content: String): AIAnalysisResult {
        if (apiKey.isBlank() || apiKey == "your-api-key-here") {
            logger.warn("Gemini API Key is missing or invalid. Skipping analysis.")
            return AIAnalysisResult(null, emptyList())
        }

        val input = GeminiPrompts.analysisInput(mapper, title, description, content)
        val result = parseResponse(generateContent("analysis", GeminiPrompts.ANALYSIS_INSTRUCTION, input, GeminiPrompts.ANALYSIS_SCHEMA))

        // 빈 요약은 "내용이 부족하다"는 정상 답이라 다시 묻지 않는다
        if (result.summary == null || isKorean(result.summary)) return result

        return result.copy(summary = retryKoreanSummary(input) ?: result.summary)
    }

    /** 한국어 요약만 한 번 더 묻는다. 실패했거나 이번에도 한국어가 아니면 null - 외국어 요약이라도 있는 편이 나아 첫 답을 쓰게 한다. */
    private fun retryKoreanSummary(input: String): String? {
        logger.info("[Gemini API] 요약이 한국어가 아니어서 다시 요청")

        val summary =
            try {
                parseResponse(generateContent("korean-summary", GeminiPrompts.KOREAN_SUMMARY_INSTRUCTION, input, GeminiPrompts.KOREAN_SUMMARY_SCHEMA)).summary
            } catch (e: Exception) {
                // 예외 메시지에는 응답 본문이 들어갈 수 있어 종류만 남긴다
                logger.warn("[Gemini API] 한국어 요약 재요청 실패 - ${e.javaClass.simpleName}")
                null
            }

        return summary?.takeIf { isKorean(it) }
    }

    /** 글자(숫자·기호·공백 제외) 중 한글이 일정 비율 이상인지. 영어 용어가 많은 한국어 요약도 한국어로 본다. */
    private fun isKorean(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        val hangulCount = letters.count { it in '가'..'힣' }

        return hangulCount >= letters.length * MIN_HANGUL_RATIO
    }

    // analyzeContent와 classifyCategories(PostCategoryClassifier 경유)를 순차가 아닌 병렬로
    // 돌리기 위한 래퍼. 반드시 다른 빈(PostAIService)에서 호출해야 @Async 프록시가 적용된다 —
    // 같은 빈 내부에서 this로 호출하면 프록시를 우회해 동기로 실행된다.
    @Async
    fun analyzeContentAsync(title: String, description: String?, content: String): CompletableFuture<AIAnalysisResult> = CompletableFuture.completedFuture(analyzeContent(title, description, content))

    fun classifyCategories(
        title: String,
        description: String?,
        tags: List<String>,
        availableCategories: List<String>,
    ): List<String> {
        if (apiKey.isBlank() || apiKey == "your-api-key-here") {
            logger.warn("Gemini API Key is missing or invalid. Skipping classification.")
            return emptyList()
        }
        if (availableCategories.isEmpty()) return emptyList()

        val response =
            generateContent(
                task = "classification",
                instruction = GeminiPrompts.CLASSIFICATION_INSTRUCTION,
                input = GeminiPrompts.classificationInput(mapper, title, description, tags),
                schema = GeminiPrompts.classificationSchema(availableCategories),
            )

        return parseCategories(response)
    }

    // 분류 답이 깨졌다고 멀쩡한 요약까지 버리지 않는다 - 카테고리 없이 진행한다.
    private fun parseCategories(response: GeminiResponse?): List<String> = try {
        readJson(response).strings("categories").map { it.trim() }.filter { it.isNotBlank() }
    } catch (e: IllegalStateException) {
        logger.warn("[Gemini API] 분류 답을 쓸 수 없어 카테고리 없이 진행 - ${e.message}")
        emptyList()
    }

    /**
     * 봇마다 관심사에 맞는 후보의 자리(candidates의 인덱스)를 잘 맞는 순서로 돌려준다. 결과의 순서와 크기는 bots와 같고, 맞는 글이
     * 없는 봇은 빈 목록이다.
     *
     * 분석·분류와 달리 키가 없거나 답을 쓸 수 없으면 예외를 던진다. 빈 목록으로 돌려주면 "맞는 글이 없다"와 구분되지 않고, 부르는
     * 쪽(FeedCrawlService)은 고르지 못했으면 올리지 않고 잡을 다시 돌게 한다.
     */
    fun selectFeedItems(bots: List<FeedSelectionBot>): List<List<Int>> {
        check(apiKey.isNotBlank() && apiKey != "your-api-key-here") { "Gemini API 키가 없어 피드 글을 고를 수 없음" }

        val json =
            readJson(
                generateContent(
                    task = "feed-selection",
                    instruction = GeminiPrompts.FEED_SELECTION_INSTRUCTION,
                    input = GeminiPrompts.feedSelectionInput(mapper, bots),
                    schema = GeminiPrompts.feedSelectionSchema(bots),
                    client = feedSelectionRestClient,
                ),
            )

        return bots.mapIndexed { index, bot ->
            val key = GeminiPrompts.feedBotKey(index)
            check(json.path(key).isArray) { "Gemini 답에 봇의 목록이 없음 - key: $key" }

            // 스키마를 지켜도 값까지 맞다는 보장은 없다. 보내지 않은 번호와 겹친 번호는 버린다
            val indexById = bot.candidates.indices.associateBy(GeminiPrompts::feedCandidateId)
            json.strings(key).mapNotNull { indexById[it] }.distinct()
        }
    }

    // 스키마를 지켜도 값까지 맞다는 보장은 없고 글이 모델을 속였을 수도 있어, 저장하기 전에 길이와 개수를 다시 본다.
    // 길이 초과는 잘라내지 않고 버린다.
    internal fun parseResponse(response: GeminiResponse?): AIAnalysisResult {
        val json = readJson(response)

        return AIAnalysisResult(
            summary = json.text("summary", MAX_SUMMARY_LENGTH),
            tags =
            json
                .strings("tags")
                .map { it.trim().removePrefix("#").trim() }
                .filter { it.isNotBlank() && it.length <= MAX_TAG_LENGTH }
                .take(GeminiPrompts.MAX_TAGS),
            title = json.text("title", MAX_TITLE_LENGTH),
            description = json.text("description", MAX_DESCRIPTION_LENGTH),
        )
    }

    /** 끝까지 온 JSON 객체만 돌려준다. 잘렸거나 차단됐거나 JSON이 아니면 예외 - 부르는 쪽이 글을 FAILED로 남긴다. */
    private fun readJson(response: GeminiResponse?): JsonNode {
        // 답이 여러 조각으로 나뉘어 오기도 한다
        val text = response?.candidates?.firstOrNull()?.content?.parts?.joinToString("") { it.text }.orEmpty()
        val finishReason = response.finishReason()

        if (finishReason != "STOP") {
            throw GeminiAnswerException(
                GeminiFailure.from(finishReason),
                "Gemini 답이 끝까지 오지 않음 - finishReason: $finishReason, length: ${text.length}",
            )
        }

        // Jackson 예외 메시지에는 응답 조각이 들어갈 수 있다. 이 예외는 통째로 로그에 남으므로 원인으로 붙이지 않는다.
        val json = runCatching { jsonReader.readTree(text) }.getOrNull()

        check(json != null && json.isObject) { "Gemini 답이 JSON 객체가 아님 - length: ${text.length}" }
        return json
    }

    private fun GeminiResponse?.finishReason(): String? = this?.candidates?.firstOrNull()?.finishReason ?: this?.promptFeedback?.blockReason?.let { "BLOCKED_$it" }

    private fun JsonNode.text(field: String, maxLength: Int): String? = path(field).asString("").trim().takeIf { it.isNotBlank() && it.length <= maxLength }

    private fun JsonNode.strings(field: String): List<String> = path(field).filter { it.isString }.map { it.stringValue() }

    /** 글 등록·재수집 시 저장할 문서 임베딩. AI 잡(별도 Lambda 호출) 안에서만 불러 시간 여유가 있다. */
    fun embedDocument(text: String): FloatArray? = embed(restClient, text)

    /** 검색 시점 질의 임베딩. 실패/타임아웃이면 null - 호출부가 키워드 전용 검색으로 폴백한다. */
    fun embedQuery(text: String): FloatArray? = embed(queryRestClient, text)

    private fun embed(client: RestClient, text: String): FloatArray? {
        if (apiKey.isBlank() || apiKey == "your-api-key-here") {
            logger.warn("Gemini API Key is missing or invalid. Skipping embedding.")
            return null
        }

        val request =
            EmbedContentRequest(
                model = "models/$embeddingModel",
                content = Content(parts = listOf(Part(text = text))),
                outputDimensionality = embeddingDimensions,
            )

        return try {
            client
                .post()
                .uri("$baseUrl/$embeddingModel:embedContent?key=$apiKey")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(EmbedContentResponse::class.java)
                ?.embedding
                ?.values
                ?.toFloatArray()
        } catch (e: Exception) {
            // generateContent와 달리 상태 코드 기반 모델 폴백이 없고, 질의 경로는 타임아웃
            // (HttpStatusCodeException이 아님)도 흔히 나므로 넓게 잡아 항상 null로 폴백시킨다.
            logger.warn("[Gemini API] 임베딩 실패", e)
            null
        }
    }

    private companion object {
        const val MAX_TITLE_LENGTH = 120
        const val MAX_DESCRIPTION_LENGTH = 500
        const val MAX_TAG_LENGTH = 20

        // 2026-12-16까지 저장된 요약의 최댓값(1,640자)의 두 배쯤. "10문장 요약"이면 넘을 일이 없다
        const val MAX_SUMMARY_LENGTH = 3_000

        // 2026-12-16까지 저장된 요약에서 한글이 든 것은 54% 이상, 외국어 요약은 모두 0%였다
        const val MIN_HANGUL_RATIO = 0.2
    }
}
