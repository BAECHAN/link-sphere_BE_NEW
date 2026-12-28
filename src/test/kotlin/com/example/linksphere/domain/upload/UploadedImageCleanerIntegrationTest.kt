package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentDeleteFlow
import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.comment.MyCommentFinder
import com.example.linksphere.domain.comment.NotificationCommentAdapter
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationFinder
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.exception.UploadedImageNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.storage.ImageStorage
import com.example.linksphere.global.storage.UploadedImageUrls
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.DefaultTransactionDefinition
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

/**
 * 댓글을 지우면 그 댓글에만 든 새 이미지의 파일과 기록이 함께 지워지는지, 등록하지 않은 이미지를 지울 때 쓰이는 것은 남는지 실제 Postgres와 이벤트 전달로 본다. 듣는 쪽이 빠져도 예외 없이
 * 조용히 남으므로 목으로는 알 수 없다. 커밋 뒤의 일이라 테스트 트랜잭션 밖에서 돌고 끝나면 지운다.
 */
@PostgresIntegrationTest
@Import(CommentService::class, NotificationService::class, NotificationFinder::class, NotificationCommentAdapter::class, CommentImageService::class, MyCommentFinder::class, ImageUploadService::class, UploadedImageCleaner::class, UploadedImageUrls::class, AdvisoryLock::class, MemberService::class, PostLookupService::class, PostLinkParser::class, CommentDeleteFlow::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class UploadedImageCleanerIntegrationTest {

    @Autowired private lateinit var commentService: CommentService

    @Autowired private lateinit var imageUploadService: ImageUploadService

    @Autowired private lateinit var uploadedImageUrls: UploadedImageUrls

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var jdbc: JdbcTemplate

    @MockitoBean private lateinit var imageStorage: ImageStorage

    @MockitoBean private lateinit var supabaseStorageClient: SupabaseStorageClient

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    private val writer = UUID.randomUUID()
    private val post = UUID.randomUUID()
    private val image = UUID.randomUUID()
    private val sharedImage = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id, nickname) VALUES (?, 'writer')", writer)
        jdbc.update("INSERT INTO posts (id, user_id, url, title, is_private) VALUES (?, ?, 'https://example.com', 't', false)", post, writer)
        listOf(image, sharedImage).forEach { jdbc.update("INSERT INTO uploaded_images (id, member_id, status) VALUES (?, ?, 'READY')", it, writer) }
    }

    @AfterEach
    fun cleanUp() {
        // 글·댓글·업로드 기록이 FK cascade로 함께 지워진다
        jdbc.update("DELETE FROM members WHERE id = ?", writer)
    }

    @Test
    fun `댓글을 지우면 커밋 뒤에 그 댓글에만 든 이미지의 파일과 기록을 지운다`() {
        val comment = insertComment("내용\n\n${uploadedImageUrls.urlOf(image)}\n${uploadedImageUrls.urlOf(sharedImage)}")
        insertComment(uploadedImageUrls.urlOf(sharedImage))
        // 다른 연결에서 본 댓글 수다. 커밋 전에 파일을 지우면 아직 남아 있다.
        var commentsSeenByOthers: Int? = null
        doAnswer {
            val otherTransaction = TransactionTemplate(transactionManager, DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_REQUIRES_NEW))
            commentsSeenByOthers = otherTransaction.execute { jdbc.queryForObject("SELECT count(*) FROM comments WHERE id = ?", Int::class.java, comment) }
            null
        }.`when`(imageStorage).delete(listOf(image))

        commentService.deleteComment(comment, writer)

        assertEquals(0, commentsSeenByOthers)
        verify(imageStorage).delete(listOf(image))
        assertEquals(listOf(sharedImage), remainingImages())
    }

    @Test
    fun `파일을 못 지우면 댓글은 지워지고 기록은 남는다`() {
        val comment = insertComment(uploadedImageUrls.urlOf(image))
        doThrow(IllegalStateException("s3")).`when`(imageStorage).delete(listOf(image))

        commentService.deleteComment(comment, writer)

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comments WHERE post_id = ?", Int::class.java, post))
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    @Test
    fun `댓글 삭제가 되돌려지면 이미지를 지우지 않는다`() {
        val comment = insertComment(uploadedImageUrls.urlOf(image))

        TransactionTemplate(transactionManager).executeWithoutResult {
            commentService.deleteComment(comment, writer)
            it.setRollbackOnly()
        }

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    @Test
    fun `다른 댓글이나 아바타가 크기별 사본의 주소로 쓰는 이미지는 지우지 않는다`() {
        val comment = insertComment("${uploadedImageUrls.urlOf(image)}\n${uploadedImageUrls.urlOf(sharedImage)}")
        insertComment("붙여 넣음 ${uploadedImageUrls.urlOf(image).replace(".webp", "_800.webp")}")
        jdbc.update("UPDATE members SET image = ? WHERE id = ?", uploadedImageUrls.urlOf(sharedImage).replace(".webp", "_160.webp"), writer)

        commentService.deleteComment(comment, writer)

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    @Test
    fun `댓글을 고쳐 이미지를 빼도 본문에 그 사본의 주소가 남아 있으면 지우지 않는다`() {
        val comment = insertComment(uploadedImageUrls.urlOf(image))

        commentService.updateComment(comment, writer, uploadedImageUrls.urlOf(image).replace(".webp", "_800.webp"), emptyList())

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    @Test
    fun `등록하지 않은 이미지를 지우면 파일과 기록이 함께 사라진다`() {
        insertComment("다른 이미지 ${uploadedImageUrls.urlOf(sharedImage)}")

        imageUploadService.delete(writer, image)

        verify(imageStorage).delete(listOf(image))
        assertEquals(listOf(sharedImage), remainingImages())
    }

    @Test
    fun `댓글이나 아바타가 쓰는 이미지는 지워 달라고 해도 남긴다`() {
        insertComment("내용\n\n${uploadedImageUrls.urlOf(image)}")
        jdbc.update("UPDATE members SET image = ? WHERE id = ?", uploadedImageUrls.urlOf(sharedImage).replace(".webp", "_160.webp"), writer)

        imageUploadService.delete(writer, image)
        imageUploadService.delete(writer, sharedImage)

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    @Test
    fun `남의 이미지는 없는 것으로 답하고 남긴다`() {
        assertThrows<UploadedImageNotFoundException> { imageUploadService.delete(UUID.randomUUID(), image) }

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    // 검사 중인 기록을 지우면 겹친 확인 요청이 나중에 옮긴 사본이 기록 없이 남는다
    @ParameterizedTest
    @ValueSource(strings = ["PENDING", "REJECTED"])
    fun `검사 중이거나 거절된 기록은 정리 잡에 맡기고 남긴다`(status: String) {
        jdbc.update("UPDATE uploaded_images SET status = ? WHERE id = ?", status, image)

        imageUploadService.delete(writer, image)

        verifyNoInteractions(imageStorage)
        assertEquals(setOf(image, sharedImage), remainingImages().toSet())
    }

    private fun remainingImages(): List<UUID> = jdbc.queryForList("SELECT id FROM uploaded_images WHERE member_id = ?", UUID::class.java, writer).filterNotNull()

    private fun insertComment(content: String): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO comments (id, post_id, user_id, content) VALUES (?, ?, ?, ?)", id, post, writer, content)
        return id
    }
}
