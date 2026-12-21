package com.example.linksphere.domain.comment

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.storage.UploadedImageUrls
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

/** 글을 지울 때의 이미지 정리를 본다. 댓글을 지우거나 고칠 때의 정리는 [CommentServiceTest]가 진짜 [CommentImageService]를 넣어 함께 본다. */
@ExtendWith(MockitoExtension::class)
class CommentImageServiceTest {

    @Mock private lateinit var commentRepository: CommentRepository

    @Mock private lateinit var memberService: MemberService

    @Mock private lateinit var supabaseStorageClient: SupabaseStorageClient

    @Mock private lateinit var eventPublisher: ApplicationEventPublisher

    private lateinit var commentImageService: CommentImageService

    @BeforeEach
    fun setUp() {
        commentImageService =
            CommentImageService(commentRepository, memberService, supabaseStorageClient, UploadedImageUrls("https://linksphere.click/uploads/"), eventPublisher)
    }

    @Test
    fun `deleteImagesForPost 는 댓글 이미지를 커밋 이후에만 스토리지에서 지운다`() {
        val postId = UUID.randomUUID()
        val (imageUrl) = imageUrls(1)

        `when`(commentRepository.findAllContentByPostId(postId)).thenReturn(listOf("내용\n\n$imageUrl"))
        `when`(supabaseStorageClient.isManagedUrl(imageUrl)).thenReturn(true)

        TransactionSynchronizationManager.initSynchronization()
        try {
            commentImageService.deleteImagesForPost(postId)
            TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
        } finally {
            TransactionSynchronizationManager.clearSynchronization()
        }

        @Suppress("UNCHECKED_CAST")
        val captor = ArgumentCaptor.forClass(Collection::class.java) as ArgumentCaptor<Collection<String>>
        verify(supabaseStorageClient).deleteObjectsByPublicUrls(captureValue(captor))
        assertEquals(setOf(imageUrl), captor.value.toSet())
    }

    @Test
    fun `deleteImagesForPost 는 다른 게시글 댓글이 쓰는 이미지를 지우지 않는다`() {
        val postId = UUID.randomUUID()
        val (sharedUrl, ownUrl) = imageUrls(2)

        `when`(commentRepository.findAllContentByPostId(postId)).thenReturn(listOf("$sharedUrl\n$ownUrl", ownUrl))
        `when`(supabaseStorageClient.isManagedUrl(sharedUrl)).thenReturn(true)
        `when`(supabaseStorageClient.isManagedUrl(ownUrl)).thenReturn(true)
        `when`(commentRepository.existsCommentOutsidePostContaining("%$sharedUrl%", postId)).thenReturn(true)

        TransactionSynchronizationManager.initSynchronization()
        try {
            commentImageService.deleteImagesForPost(postId)
            TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
        } finally {
            TransactionSynchronizationManager.clearSynchronization()
        }

        @Suppress("UNCHECKED_CAST")
        val captor = ArgumentCaptor.forClass(Collection::class.java) as ArgumentCaptor<Collection<String>>
        verify(supabaseStorageClient).deleteObjectsByPublicUrls(captureValue(captor))
        assertEquals(listOf(ownUrl), captor.value.toList())
    }

    @Test
    fun `deleteImagesForPost 는 이미지가 없으면 정리 훅을 등록하지 않는다`() {
        val postId = UUID.randomUUID()
        `when`(commentRepository.findAllContentByPostId(postId)).thenReturn(listOf("내용"))

        TransactionSynchronizationManager.initSynchronization()
        try {
            commentImageService.deleteImagesForPost(postId)
            assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty())
        } finally {
            TransactionSynchronizationManager.clearSynchronization()
        }
    }

    private fun imageUrls(count: Int): List<String> = (1..count).map {
        "https://xyz.supabase.co/storage/v1/object/public/comments/img$it.png"
    }

    // Kotlin의 non-null 파라미터에 ArgumentCaptor.capture()가 null을 넘기지 않게 한다.
    private fun <T> captureValue(captor: ArgumentCaptor<T>): T {
        captor.capture()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }
}
