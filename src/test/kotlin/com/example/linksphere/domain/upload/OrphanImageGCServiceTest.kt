package com.example.linksphere.domain.upload

import com.example.linksphere.domain.comment.CommentService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.SupabaseStorageService
import com.example.linksphere.global.common.SupabaseStorageService.StoredObject
import com.example.linksphere.global.storage.ImageStorage
import com.example.linksphere.global.storage.UploadedImageUrls
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.Spy
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Duration
import java.time.Instant
import java.util.UUID

// OrphanImageCleanupRunnerTest와 같은 이유로 non-null Collection 자리에 any()·capture()를 그대로 쓰지 않는다.
private fun <T> anyCollection(): T {
    ArgumentMatchers.any<T>()
    @Suppress("UNCHECKED_CAST")
    return null as T
}

private fun <T> captureValue(captor: ArgumentCaptor<T>): T {
    captor.capture()
    @Suppress("UNCHECKED_CAST")
    return null as T
}

@ExtendWith(MockitoExtension::class)
class OrphanImageGCServiceTest {

    @Mock private lateinit var commentService: CommentService

    @Mock private lateinit var memberService: MemberService

    @Mock private lateinit var supabaseStorageService: SupabaseStorageService

    @Mock private lateinit var uploadedImageRepository: UploadedImageRepository

    @Mock private lateinit var uploadedImageCleaner: UploadedImageCleaner

    @Mock private lateinit var imageStorage: ImageStorage

    @Spy private var uploadedImageUrls = UploadedImageUrls("https://linksphere.click/uploads/")

    @InjectMocks private lateinit var service: OrphanImageGCService

    private val now = Instant.parse("2026-10-05T00:00:00Z")
    private val old = now.minus(Duration.ofHours(25))
    private val recent = now.minus(Duration.ofHours(23))

    private fun url(name: String) = "https://xyz.supabase.co/storage/v1/object/public/comments/$name.png"

    private val referencedUrl = url("referenced")
    private val avatarUrl = url("avatar")

    private fun stubReferences() {
        `when`(commentService.findAllContent()).thenReturn(listOf("댓글 내용\n\n$referencedUrl"))
        `when`(memberService.findAllImageUrls()).thenReturn(listOf(avatarUrl))
        listOf(referencedUrl, avatarUrl).forEach {
            `when`(supabaseStorageService.isManagedUrl(it)).thenReturn(true)
        }
    }

    @Test
    fun `24시간이 지났고 아무도 쓰지 않는 객체만 지운다`() {
        stubReferences()
        val oldOrphan = url("old-orphan")
        `when`(supabaseStorageService.listAllObjects()).thenReturn(
            listOf(
                StoredObject(referencedUrl, old),
                StoredObject(avatarUrl, old),
                StoredObject(oldOrphan, old),
                // 23시간 전 업로드는 아직 제출 중일 수 있어 남긴다.
                StoredObject(url("recent-orphan"), recent),
                // 생성 시각이 없는 항목(폴더 등)은 판단할 수 없어 남긴다.
                StoredObject(url("no-created-at"), null),
            ),
        )

        val summary = service.purgeOrphans(dryRun = false, now = now)

        @Suppress("UNCHECKED_CAST")
        val captor = ArgumentCaptor.forClass(Collection::class.java) as ArgumentCaptor<Collection<String>>
        verify(supabaseStorageService).deleteObjectsByPublicUrls(captureValue(captor))
        assertEquals(listOf(oldOrphan), captor.value.toList())
        assertEquals(listOf(oldOrphan), summary.candidates)
        assertEquals(1, summary.deleteRequested)
        assertEquals(5, summary.total)
    }

    @Test
    fun `dry-run이면 후보만 보고하고 지우지 않는다`() {
        stubReferences()
        `when`(supabaseStorageService.listAllObjects()).thenReturn(listOf(StoredObject(url("orphan"), old)))

        val summary = service.purgeOrphans(dryRun = true, now = now)

        verify(supabaseStorageService, never()).deleteObjectsByPublicUrls(anyCollection())
        assertEquals(listOf(url("orphan")), summary.candidates)
        assertEquals(0, summary.deleteRequested)
    }

    @Test
    fun `참조가 0건인데 후보가 있으면 지우지 않고 중단한다`() {
        `when`(commentService.findAllContent()).thenReturn(emptyList())
        `when`(memberService.findAllImageUrls()).thenReturn(emptyList())
        `when`(supabaseStorageService.listAllObjects()).thenReturn(listOf(StoredObject(url("orphan"), old)))

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(supabaseStorageService, never()).deleteObjectsByPublicUrls(anyCollection())
        assertTrue(summary.aborted)
    }

    @Test
    fun `한 번 실행에 최대 개수까지만 100개씩 나눠 지운다`() {
        stubReferences()
        val orphans = (1..OrphanImageGCService.MAX_DELETE_PER_RUN + 1).map { StoredObject(url("orphan-$it"), old) }
        `when`(supabaseStorageService.listAllObjects()).thenReturn(orphans)

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(supabaseStorageService, times(OrphanImageGCService.MAX_DELETE_PER_RUN / 100)).deleteObjectsByPublicUrls(anyCollection())
        assertEquals(OrphanImageGCService.MAX_DELETE_PER_RUN, summary.deleteRequested)
        assertEquals(OrphanImageGCService.MAX_DELETE_PER_RUN + 1, summary.candidates.size)
    }

    private fun stubUploadedImages(vararg ids: UUID) {
        `when`(imageStorage.enabled).thenReturn(true)
        `when`(uploadedImageRepository.findIdsCreatedBefore(now.minus(Duration.ofHours(24)))).thenReturn(ids.toList())
    }

    @Test
    fun `업로드 기록 중 댓글이나 아바타가 쓰지 않는 것만 지운다`() {
        val (inComment, inAvatar, orphan) = List(3) { UUID.randomUUID() }
        stubUploadedImages(inComment, inAvatar, orphan)
        `when`(commentService.findAllContent()).thenReturn(listOf("내용 (https://linksphere.click/uploads/$inComment.webp)"))
        `when`(memberService.findAllImageUrls()).thenReturn(listOf("https://linksphere.click/uploads/$inAvatar.webp"))

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(uploadedImageCleaner).delete(listOf(orphan))
        assertEquals(listOf(uploadedImageUrls.urlOf(orphan)), summary.candidates)
        assertEquals(OrphanImageGCService.GCSummary(3, 2, summary.candidates, 1, aborted = false), summary)
    }

    @Test
    fun `참조가 0건이면 업로드 기록도 지우지 않고 중단한다`() {
        stubUploadedImages(UUID.randomUUID())

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verifyNoInteractions(uploadedImageCleaner)
        assertTrue(summary.aborted)
    }

    @Test
    fun `예전 이미지의 참조만 0건이면 예전 이미지는 두고 업로드 기록만 지운다`() {
        val (inComment, orphan) = List(2) { UUID.randomUUID() }
        stubUploadedImages(inComment, orphan)
        `when`(commentService.findAllContent()).thenReturn(listOf("https://linksphere.click/uploads/$inComment.webp"))
        `when`(supabaseStorageService.listAllObjects()).thenReturn(listOf(StoredObject(url("orphan"), old)))

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(supabaseStorageService, never()).deleteObjectsByPublicUrls(anyCollection())
        verify(uploadedImageCleaner).delete(listOf(orphan))
        assertTrue(summary.aborted)
        assertEquals(1, summary.deleteRequested)
    }

    @Test
    fun `새 이미지의 참조만 0건이면 업로드 기록은 두고 예전 이미지만 지운다`() {
        stubReferences()
        stubUploadedImages(UUID.randomUUID())
        `when`(supabaseStorageService.listAllObjects()).thenReturn(listOf(StoredObject(url("orphan"), old)))

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(supabaseStorageService).deleteObjectsByPublicUrls(listOf(url("orphan")))
        verifyNoInteractions(uploadedImageCleaner)
        assertTrue(summary.aborted)
        assertEquals(1, summary.deleteRequested)
    }

    @Test
    fun `한 번에 지우는 최대 개수는 예전 이미지와 업로드 기록을 합쳐 센다`() {
        stubReferences()
        `when`(supabaseStorageService.listAllObjects()).thenReturn((1..450).map { StoredObject(url("orphan-$it"), old) })
        val ids = List(100) { UUID.randomUUID() }
        stubUploadedImages(*ids.toTypedArray())
        val usedImageUrl = "https://linksphere.click/uploads/${UUID.randomUUID()}.webp"
        `when`(commentService.findAllContent()).thenReturn(listOf("$referencedUrl $usedImageUrl"))
        `when`(supabaseStorageService.isManagedUrl(usedImageUrl)).thenReturn(false)

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verify(uploadedImageCleaner).delete(ids.take(50))
        assertEquals(OrphanImageGCService.MAX_DELETE_PER_RUN, summary.deleteRequested)
    }

    @Test
    fun `저장소가 꺼져 있으면 업로드 기록은 후보로 보지 않는다`() {
        stubReferences()

        val summary = service.purgeOrphans(dryRun = false, now = now)

        verifyNoInteractions(uploadedImageRepository, uploadedImageCleaner)
        assertEquals(0, summary.total)
    }
}
