package com.example.linksphere.domain.comment

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.storage.UploadedImageUrls
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

/** 글을 지울 때와 운영자가 완전히 지울 때의 이미지 정리를 본다. 댓글을 지우거나 고칠 때의 정리는 [CommentServiceTest]가 진짜 [CommentImageService]를 넣어 함께 본다. */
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
            CommentImageService(commentRepository, memberService, supabaseStorageClient, UploadedImageUrls(UPLOADS), eventPublisher)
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
    fun `deleteImagesForPost 는 누군가 아바타로 쓰는 이미지를 지우지 않는다`() {
        val postId = UUID.randomUUID()
        val (avatarUrl, ownUrl) = imageUrls(2)

        `when`(commentRepository.findAllContentByPostId(postId)).thenReturn(listOf("$avatarUrl\n$ownUrl"))
        `when`(supabaseStorageClient.isManagedUrl(avatarUrl)).thenReturn(true)
        `when`(supabaseStorageClient.isManagedUrl(ownUrl)).thenReturn(true)
        `when`(memberService.isImageInUse(avatarUrl)).thenReturn(true)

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

    // 불법촬영물을 지우는 길이다. 화면의 "이미지 주소 복사"가 크기별 사본의 주소를 줘서 그 주소만 든 댓글도 있고, www로 고쳐 적어도 같은 사진이 보인다
    @Test
    fun `deleteAllImages 는 다른 곳이 쓰는지 보지 않고 사본이나 www의 주소로 적은 이미지까지 지운다`() {
        val (supabaseUrl) = imageUrls(1)
        val (original, copied, withWww) = List(3) { UUID.randomUUID() }
        `when`(supabaseStorageClient.isManagedUrl(anyString())).thenAnswer { it.getArgument<String>(0).startsWith(OLD_IMAGES) }

        TransactionSynchronizationManager.initSynchronization()
        try {
            commentImageService.deleteAllImages(
                "글자 $supabaseUrl\n$UPLOADS$original.webp\n$UPLOADS${copied}_800.webp\nhttps://www.linksphere.click/uploads/$withWww.webp\nhttps://elsewhere.example.com/a.png",
            )
            TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
        } finally {
            TransactionSynchronizationManager.clearSynchronization()
        }

        verify(supabaseStorageClient).deleteObjectsByPublicUrls(listOf(supabaseUrl))
        verify(eventPublisher).publishEvent(CommentImagesRemovedEvent(listOf(original, copied, withWww)))
        verifyNoInteractions(commentRepository, memberService)
    }

    @Test
    fun `separateImages 는 우리 이미지 주소만 글자에서 빼고 사본의 주소도 이미지로 친다`() {
        val images = listOf("$OLD_IMAGES$ID.png", "$UPLOADS$ID.webp", "$UPLOADS${ID}_800.webp")

        assertEquals(
            CommentContent(text = "이 글 보세요 https://elsewhere.example.com/a.png", imageUrls = images),
            separateImages("이 글 보세요 https://elsewhere.example.com/a.png\n\n${images.joinToString("\n")}"),
        )
    }

    // 빼면 운영자가 그 글자를 보지 못한다. 전각 공백(U+3000)은 회원 화면에서 띄어쓰기로 보인다
    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://evil.example.com/login?next=$UPLOADS$ID.webp",
            "$UPLOADS$ID.webp바보",
            "$UPLOADS$ID.webp\u3000바보",
            "${OLD_IMAGES}바보",
            "$OLD_IMAGES$ID.png바보",
        ],
    )
    fun `separateImages 는 다른 글자와 붙어 있는 우리 이미지 주소를 글자에 그대로 둔다`(content: String) {
        assertEquals(CommentContent(text = content, imageUrls = emptyList()), separateImages(content))
    }

    // 주소의 모양만 보고 가리므로 진짜 저장소 클라이언트를 넣는다. 요청은 나가지 않는다
    private fun separateImages(content: String): CommentContent = CommentImageService(
        commentRepository,
        memberService,
        SupabaseStorageClient("https://xyz.supabase.co", "test-key", "comments"),
        UploadedImageUrls(UPLOADS),
        eventPublisher,
    ).separateImages(content)

    private fun imageUrls(count: Int): List<String> = (1..count).map {
        "${OLD_IMAGES}img$it.png"
    }

    // Kotlin의 non-null 파라미터에 ArgumentCaptor.capture()가 null을 넘기지 않게 한다.
    private fun <T> captureValue(captor: ArgumentCaptor<T>): T {
        captor.capture()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    companion object {
        private const val UPLOADS = "https://linksphere.click/uploads/"
        private const val OLD_IMAGES = "https://xyz.supabase.co/storage/v1/object/public/comments/"
        private const val ID = "0f8fad5b-d9cb-469f-a165-70867728950e"
    }
}
