package com.example.linksphere.domain.post

import com.example.linksphere.domain.linkpreview.PageContentFailure
import com.example.linksphere.domain.linkpreview.UrlMetadata
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.ai.GeminiClient
import com.example.linksphere.infra.ai.dto.AIAnalysisResult
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.HttpServerErrorException
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CompletableFuture

// AI 분석은 Gemini 응답을 기다리는 동안 몇 초에서 수십 초가 걸린다. 그 사이 사용자가 같은 글을 고치거나 지우고 커밋했을 때 분석
// 결과의 저장이 그 변경을 덮지 않는지 실제 Postgres로 본다(docs/plans/2026-12-16-ai-job-overwrite.md). "분석 도중"은 Gemini
// 대역이 불리는 순간 새 트랜잭션(REQUIRES_NEW)으로 커밋해 만든다(CommentPostProcessConcurrencyIntegrationTest와 같은 방식).
// 두 커밋이 실제로 겹쳐야 하므로 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
@PostgresIntegrationTest
@Import(PostAIService::class, PostAIResultProcessor::class, PostAIAnalysisLogService::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostAIJobConcurrencyIntegrationTest {

    @Autowired private lateinit var postAIService: PostAIService

    @Autowired private lateinit var postAIResultProcessor: PostAIResultProcessor

    @Autowired private lateinit var postRepository: PostRepository

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var geminiClient: GeminiClient

    @MockitoBean private lateinit var postCategoryClassifier: PostCategoryClassifier

    @MockitoBean private lateinit var jobPublisher: JobPublisher

    private val userId = UUID.randomUUID()
    private val postId = UUID.randomUUID()
    private val slugs = listOf("ai-job-a-$postId", "ai-job-b-$postId")
    private lateinit var categoryIds: List<Long>

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", userId, "$userId@example.com", userId.toString())
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, tags, ai_status, is_private, view_count) VALUES (?, ?, ?, ?, ARRAY['크롤링'], 'PENDING', false, 0)",
            postId,
            userId,
            URL,
            TITLE,
        )
        slugs.forEach { jdbc.update("INSERT INTO categories (name, slug) VALUES (?, ?)", it, it) }
        categoryIds = slugs.map { jdbc.queryForObject("SELECT id FROM categories WHERE slug = ?", Long::class.java, it)!! }
    }

    @AfterEach
    fun cleanUp() {
        // members를 지우면 posts → post_categories가 FK cascade로 함께 지워진다
        jdbc.update("DELETE FROM members WHERE id = ?", userId)
        slugs.forEach { jdbc.update("DELETE FROM categories WHERE slug = ?", it) }
    }

    @Test
    fun `겹친 변경이 없으면 분석 결과를 모두 저장한다`() {
        setTitle(URL)
        analyze(promptTitle = "", result = RESULT.copy(title = "AI가 지은 제목", description = "AI가 지은 설명"), categories = listOf(categoryIds[0]))
        `when`(geminiClient.embedDocument(anyString())).thenReturn(FloatArray(768) { 0.1f })

        runJob()

        val row = row()
        assertEquals("AI가 지은 제목", row["title"])
        assertEquals("AI가 지은 설명", row["description"])
        assertEquals("요약", row["ai_summary"])
        assertEquals("COMPLETED", row["ai_status"])
        assertEquals("크롤링,새태그", row["tags"])
        assertEquals(true, row["has_embedding"])
        assertEquals(listOf(categoryIds[0]), savedCategoryIds())
    }

    // 관리자가 다시 맡긴 글(PostReanalysisService)
    @Test
    fun `본문을 읽지 못한 글은 요약을 지우지 않고 본문 없음으로 남긴다`() {
        jdbc.update("UPDATE posts SET ai_summary = '옛 요약' WHERE id = ?", postId)

        assertEquals(true, postAIResultProcessor.markWithoutContent(postId, URL, TOO_SHORT))

        assertEquals("NONE", row()["ai_status"])
        assertEquals("옛 요약", row()["ai_summary"])
        assertEquals("CONTENT_TOO_SHORT:26", jdbc.queryForObject("SELECT ai_status_reason || ':' || ai_content_length FROM posts WHERE id = ?", String::class.java, postId))
    }

    @Test
    fun `본문을 읽는 사이 링크가 바뀌었거나 분석이 끝난 글은 그대로 둔다`() {
        assertEquals(false, postAIResultProcessor.markWithoutContent(postId, "https://example.com/old", TOO_SHORT))
        assertEquals("PENDING", row()["ai_status"])

        jdbc.update("UPDATE posts SET ai_status = 'COMPLETED' WHERE id = ?", postId)

        assertEquals(false, postAIResultProcessor.markWithoutContent(postId, URL, TOO_SHORT))
        assertEquals("COMPLETED", row()["ai_status"])
        assertEquals(null, postAIResultProcessor.findReanalysisTarget(postId))
    }

    @Test
    fun `분석 도중 비공개로 바꾼 글이 다시 공개되지 않는다`() {
        analyze { jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", postId) }

        runJob()

        assertEquals(true, row()["is_private"])
        assertEquals("요약", row()["ai_summary"])
    }

    @Test
    fun `분석 도중 고친 제목이 옛 제목으로 돌아가지 않는다`() {
        analyze { setTitle("사용자가 고친 제목") }

        runJob()

        assertEquals("사용자가 고친 제목", row()["title"])
        assertEquals("요약", row()["ai_summary"])
    }

    @Test
    fun `분석 도중 오른 조회수가 사라지지 않는다`() {
        analyze { postRepository.incrementViewCount(postId) }

        runJob()

        assertEquals(1, row()["view_count"])
    }

    // 크롤링 제목이 주소 그대로면 AI 제목으로 바꾸는데, 그 사이 사용자가 직접 쓴 제목은 지킨다
    @Test
    fun `분석 도중 직접 쓴 제목을 AI 제목으로 바꾸지 않는다`() {
        setTitle(URL)
        analyze(promptTitle = "", result = RESULT.copy(title = "AI가 지은 제목")) { setTitle("사용자가 쓴 제목") }

        runJob()

        assertEquals("사용자가 쓴 제목", row()["title"])
    }

    // 두 글자 제목은 WeakTitleDetector가 빈약하다고 본다 - 그래도 사용자가 방금 쓴 것이면 지킨다
    @Test
    fun `분석 도중 직접 쓴 짧은 제목도 AI 제목으로 바꾸지 않는다`() {
        setTitle(URL)
        analyze(promptTitle = "", result = RESULT.copy(title = "AI가 지은 제목")) { setTitle("메모") }

        runJob()

        assertEquals("메모", row()["title"])
    }

    @Test
    fun `분석 도중 직접 고른 카테고리에 AI가 고른 것을 더하지 않는다`() {
        analyze(categories = listOf(categoryIds[0])) {
            jdbc.update("INSERT INTO post_categories (post_id, category_id) VALUES (?, ?)", postId, categoryIds[1])
        }

        runJob()

        assertEquals(listOf(categoryIds[1]), savedCategoryIds())
        assertEquals("요약", row()["ai_summary"])
    }

    // PostService.updatePost가 본문을 못 얻은 새 링크에 쓰는 값이다(요약 비움, 상태 NONE)
    @Test
    fun `분석 도중 링크가 바뀌면 옛 링크의 분석 결과를 쓰지 않는다`() {
        analyze(categories = listOf(categoryIds[0])) { changeLink("NONE") }

        runJob()

        assertLinkChanged("NONE")
    }

    // 본문이 있는 새 링크면 새 분석이 따로 맡겨진다 - 옛 분석이 먼저 COMPLETED로 바꾸지 않는다
    @Test
    fun `새 링크의 분석을 기다리는 글을 옛 분석이 완료로 바꾸지 않는다`() {
        analyze { changeLink("PENDING") }

        runJob()

        assertLinkChanged("PENDING")
    }

    // 분석을 맡긴 뒤 시작하기 전에 링크가 바뀌었다 - 맡길 때 크롤링한 본문은 옛 링크의 것이다
    @Test
    fun `시작하기 전에 링크가 바뀌었으면 Gemini를 부르지 않고 끝낸다`() {
        changeLink("PENDING")

        runJob(url = URL)

        verifyNoInteractions(geminiClient, postCategoryClassifier)
        assertLinkChanged("PENDING")
    }

    @Test
    fun `임베딩을 만드는 도중 링크가 바뀌면 옛 링크의 임베딩을 쓰지 않는다`() {
        analyze()
        `when`(geminiClient.embedDocument(anyString())).thenAnswer {
            commitInOtherTransaction { changeLink("PENDING") }
            FloatArray(768) { 0.1f }
        }

        runJob()

        assertLinkChanged("PENDING")
    }

    @Test
    fun `분석이 실패해도 그 사이의 비공개 설정은 남는다`() {
        failAnalysisAfter { jdbc.update("UPDATE posts SET is_private = true WHERE id = ?", postId) }

        runJob()

        assertEquals(true, row()["is_private"])
        assertEquals("FAILED", row()["ai_status"])
    }

    // 카테고리가 빈 글은 요약과 분류를 따로 부른다 - 분류만 실패했다고 이미 받은 요약을 버리지 않는다
    @Test
    fun `카테고리 분류만 실패하면 카테고리만 비우고 나머지를 저장한다`() {
        analyze()
        `when`(postCategoryClassifier.classifyAsync(TITLE, null, TAGS))
            .thenReturn(CompletableFuture.failedFuture(HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE)))
        `when`(geminiClient.embedDocument(anyString())).thenReturn(FloatArray(768) { 0.1f })

        runJob()

        val row = row()
        assertEquals("요약", row["ai_summary"])
        assertEquals("크롤링,새태그", row["tags"])
        assertEquals("COMPLETED", row["ai_status"])
        assertEquals(true, row["has_embedding"])
        assertEquals(emptyList<Long>(), savedCategoryIds())
    }

    @Test
    fun `링크가 바뀐 뒤 옛 분석이 실패해도 새 링크의 상태를 실패로 바꾸지 않는다`() {
        failAnalysisAfter { changeLink("PENDING") }

        runJob()

        assertLinkChanged("PENDING")
    }

    // 예외로 끝나면 Lambda가 실패로 보고 다시 시도한다
    @Test
    fun `분석 도중 글이 지워지면 예외 없이 끝난다`() {
        analyze { jdbc.update("DELETE FROM posts WHERE id = ?", postId) }

        assertDoesNotThrow { runJob() }

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE id = ?", Int::class.java, postId))
    }

    // 반대 방향: 수정 요청이 글을 읽고 크롤링하는 사이 분석이 끝난다. 수정이 제목만 바꿨으면 요약은 남아야 한다
    @Test
    fun `글을 읽어 둔 수정이 그 사이 끝난 분석 결과를 덮지 않는다`() {
        analyze()
        val outside = TransactionTemplate(transactionManager).apply { propagationBehavior = TransactionDefinition.PROPAGATION_NOT_SUPPORTED }

        TransactionTemplate(transactionManager).executeWithoutResult {
            val post = postRepository.findById(postId).orElseThrow()
            outside.executeWithoutResult { runJob() }
            post.title = "사용자가 고친 제목"
            postRepository.save(post)
        }

        assertEquals("사용자가 고친 제목", row()["title"])
        assertEquals("요약", row()["ai_summary"])
        assertEquals("COMPLETED", row()["ai_status"])
    }

    @Test
    fun `Gemini를 기다리는 동안 트랜잭션을 열어 두지 않는다`() {
        val transactionOpen = mutableListOf<Boolean>()
        `when`(postCategoryClassifier.classifyAsync(TITLE, null, TAGS)).thenReturn(CompletableFuture.completedFuture(emptyList()))
        `when`(geminiClient.analyzeContentAsync(TITLE, null, CONTENT)).thenAnswer {
            transactionOpen.add(TransactionSynchronizationManager.isActualTransactionActive())
            CompletableFuture.completedFuture(RESULT)
        }
        `when`(geminiClient.embedDocument(anyString())).thenAnswer {
            transactionOpen.add(TransactionSynchronizationManager.isActualTransactionActive())
            null
        }

        runJob()

        assertEquals(listOf(false, false), transactionOpen)
    }

    // 결과를 쓰는 트랜잭션이 글을 읽은 뒤 쓰기 전에 사용자의 저장이 끼어들지 못하게 한다
    @Test
    fun `findByIdForUpdate로 읽은 글은 트랜잭션이 끝날 때까지 다른 트랜잭션이 잠글 수 없다`() {
        TransactionTemplate(transactionManager).executeWithoutResult {
            postRepository.findByIdForUpdate(postId)

            val error = assertThrows(DataAccessException::class.java) { lockNowait() }
            assertEquals(LOCK_NOT_AVAILABLE, (error.rootCause as SQLException).sqlState)
        }

        assertDoesNotThrow { lockNowait() }
    }

    /** 분석을 부르면 [duringAnalysis]가 다른 트랜잭션으로 커밋된 뒤 [result]와 [categories]가 돌아오게 한다. */
    private fun analyze(
        promptTitle: String = TITLE,
        result: AIAnalysisResult = RESULT,
        categories: List<Long> = emptyList(),
        duringAnalysis: () -> Unit = {},
    ) {
        `when`(geminiClient.analyzeContentAsync(promptTitle, null, CONTENT)).thenReturn(CompletableFuture.completedFuture(result))
        // 분류는 요약 다음에, 글의 카테고리가 비었는지 본 뒤에 불린다. 여기서 끼어들어야 그 판단이 낡은 값이 된다
        `when`(postCategoryClassifier.classifyAsync(promptTitle, null, TAGS)).thenAnswer {
            commitInOtherTransaction(duringAnalysis)
            CompletableFuture.completedFuture(categories)
        }
    }

    private fun failAnalysisAfter(change: () -> Unit) {
        `when`(postCategoryClassifier.classifyAsync(TITLE, null, TAGS)).thenReturn(CompletableFuture.completedFuture(emptyList()))
        `when`(geminiClient.analyzeContentAsync(TITLE, null, CONTENT)).thenAnswer {
            commitInOtherTransaction(change)
            CompletableFuture.failedFuture<AIAnalysisResult>(RuntimeException("Gemini 오류"))
        }
    }

    // 분석 작업이 글 행을 잠근 채면 같은 스레드의 이 저장은 영원히 기다린다 - 한도를 두어 멈추지 않고 실패하게 한다
    private fun commitInOtherTransaction(change: () -> Unit) {
        TransactionTemplate(transactionManager)
            .apply { propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW }
            .executeWithoutResult {
                jdbc.execute("SET LOCAL lock_timeout = '2s'")
                change()
            }
    }

    private fun lockNowait() = commitInOtherTransaction { jdbc.queryForList("SELECT id FROM posts WHERE id = ? FOR UPDATE NOWAIT", postId) }

    private fun runJob(url: String? = null) = postAIService.analyzePost(PostContentCrawledEvent(postId, userId, TITLE, null, CONTENT, TAGS, url))

    private fun setTitle(title: String) {
        jdbc.update("UPDATE posts SET title = ? WHERE id = ?", title, postId)
    }

    private fun changeLink(aiStatus: String) {
        jdbc.update(
            "UPDATE posts SET url = ?, title = '새 링크 제목', tags = ARRAY['새링크'], ai_summary = NULL, embedding = NULL, ai_status = ? WHERE id = ?",
            OTHER_URL,
            aiStatus,
            postId,
        )
    }

    private fun assertLinkChanged(aiStatus: String) {
        assertEquals(
            mapOf("url" to OTHER_URL, "title" to "새 링크 제목", "tags" to "새링크", "ai_summary" to null, "ai_status" to aiStatus, "has_embedding" to false),
            row().filterKeys { it in setOf("url", "title", "tags", "ai_summary", "ai_status", "has_embedding") },
        )
        assertEquals(emptyList<Long>(), savedCategoryIds())
    }

    private fun row(): Map<String, Any?> = jdbc.queryForMap(
        "SELECT url, title, description, array_to_string(tags, ',') AS tags, ai_summary, ai_status, is_private, view_count, " +
            "embedding IS NOT NULL AS has_embedding FROM posts WHERE id = ?",
        postId,
    )

    private fun savedCategoryIds(): List<Long> = jdbc.queryForList("SELECT category_id FROM post_categories WHERE post_id = ? ORDER BY category_id", Long::class.java, postId).filterNotNull()

    private companion object {
        const val URL = "https://example.com/article"
        const val OTHER_URL = "https://example.org/other"
        const val TITLE = "크롤링으로 얻은 제목"
        const val CONTENT = "본문"
        const val LOCK_NOT_AVAILABLE = "55P03" // PostgreSQL lock_not_available
        val TAGS = listOf("크롤링")
        val TOO_SHORT =
            UrlMetadata(TITLE, null, null, emptyList(), null, contentFailure = PageContentFailure.CONTENT_TOO_SHORT, contentLength = 26)
        val RESULT = AIAnalysisResult(summary = "요약", tags = listOf("새태그"))
    }
}
