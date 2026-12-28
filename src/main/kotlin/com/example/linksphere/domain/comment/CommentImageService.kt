package com.example.linksphere.domain.comment

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.LikePattern
import com.example.linksphere.global.common.SupabaseStorageClient
import com.example.linksphere.global.common.TransactionCallbacks
import com.example.linksphere.global.storage.UploadedImageUrls
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

internal val URL_REGEX = Regex("""https?://\S+""")

/** 댓글 본문을 글자와 우리가 올린 이미지 주소로 나눈 것. */
data class CommentContent(val text: String, val imageUrls: List<String>)

/**
 * 댓글 본문에 든 이미지 파일을 지워도 되는지 판단하고 지운다. 다른 댓글이나 회원 아바타가 쓰는 파일은 남긴다. 운영자가 댓글을 완전히 지울
 * 때만 모두 지운다(deleteAllImages).
 */
@Service
@Transactional(readOnly = true)
class CommentImageService(
    private val commentRepository: CommentRepository,
    private val memberService: MemberService,
    private val supabaseStorageClient: SupabaseStorageClient,
    private val uploadedImageUrls: UploadedImageUrls,
    private val eventPublisher: ApplicationEventPublisher,
) {

    /**
     * 댓글을 지우거나 고쳐서 본문에서 빠진 이미지 중 다른 곳에서도 쓰지 않는 것을 지운다. 댓글을 지울 때는 newContent에 빈 글자를 넘긴다.
     * 본문 텍스트에 직접 써둔 URL도 newContent에 남아 있으면 지우지 않는다.
     *
     * 파일 삭제는 반드시 커밋 이후에 실행한다 - 부르는 쪽의 DB 작업이 실패해 트랜잭션이 롤백되면 댓글은 DB에 그대로 남았는데 파일만
     * 사라져 깨진 이미지가 된다. 그래서 트랜잭션 밖에서는 부를 수 없다(MANDATORY).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun deleteUnusedImages(commentId: UUID, previousContent: String, newContent: String) {
        val imageUrls = extractManagedImageUrls(previousContent)
            .filterNot { referenceKey(it) in newContent || isReferencedOutsideComment(it, commentId) }

        if (imageUrls.isNotEmpty()) {
            deleteImagesAfterCommit(imageUrls)
        }
    }

    /**
     * 본문에 든 우리 이미지를 다른 댓글이나 회원 아바타가 써도 모두 지운다. 운영자가 불법촬영물을 완전히 지울 때만 쓴다
     * (CommentModerationService.delete). 쓰던 곳에는 깨진 이미지가 남는다. 커밋 이후에 지우는 이유는 deleteUnusedImages와 같다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun deleteAllImages(content: String) {
        // 크기별 사본(`<id>_800.webp`)의 주소를 붙여 넣은 이미지까지 지운다. 화면의 "이미지 주소 복사"가 사본의 주소를 준다
        val imageUrls = (extractManagedImageUrls(content) + uploadedImageUrls.idsIn(content).map(uploadedImageUrls::urlOf)).distinct()

        if (imageUrls.isNotEmpty()) {
            deleteImagesAfterCommit(imageUrls)
        }
    }

    /**
     * 게시글이 지워지기 직전에 호출된다(CommentPostEventListener가 PostDeletingEvent를 듣는다). comments.post_id FK가 ON DELETE CASCADE라 DB에서는
     * 게시글과 함께 자동으로 지워지지만, 그 댓글들에 딸린 스토리지 이미지는 별도로
     * 정리해야 하므로 게시글이 실제로 삭제되기 전에 댓글 내용을 읽어 URL을 추출해둔다.
     * 실제 스토리지 삭제는 deleteUnusedImages와 동일한 이유로 커밋 이후로 미룬다 -
     * 글 삭제(PostDeleteFlow)가 실패해 롤백되면 게시글·댓글은
     * DB에 그대로 남았는데 파일만 사라진 상태가 되는 걸 막는다.
     */
    fun deleteImagesForPost(postId: UUID) {
        val contents = commentRepository.findAllContentByPostId(postId)
        val imageUrls = contents.flatMap { extractManagedImageUrls(it) }
            .distinct()
            .filterNot { isReferencedOutsidePost(it, postId) }
        if (imageUrls.isNotEmpty()) {
            deleteImagesAfterCommit(imageUrls)
        }
    }

    /** 댓글 본문이나 회원 아바타가 이 이미지를 쓰는가. */
    fun isImageInUse(url: String): Boolean = referenceKey(url).let {
        commentRepository.existsCommentContaining(LikePattern.contains(it)) || memberService.isImageInUse(it)
    }

    /** 우리가 올린 이미지의 주소인가. 검사를 거친 새 이미지(FE 버킷 uploads/)와 그 전에 올린 이미지(Supabase)가 함께 있다. */
    fun isManagedImage(url: String): Boolean = supabaseStorageClient.isManagedUrl(url) || uploadedImageUrls.idOf(url) != null

    /**
     * 관리자 화면이 사진을 바로 그리지 않고 링크로 보이게, 본문에서 우리 이미지 주소를 빼고 따로 준다. 다른 글자와 붙어 있거나 다른 주소에 든
     * 것은 빼지 않는다 - 빼면 운영자가 그 글자를 보지 못한다.
     */
    fun separateImages(content: String): CommentContent {
        val imageUrls = URL_REGEX.findAll(content).map { it.value }.filter { supabaseStorageClient.isImageUrl(it) || uploadedImageUrls.isImageUrl(it) }.toList()
        val text = URL_REGEX.replace(content) { if (it.value in imageUrls) "" else it.value }

        return CommentContent(text = text.trim(), imageUrls = imageUrls)
    }

    private fun extractManagedImageUrls(content: String): List<String> = URL_REGEX.findAll(content)
        .map { it.value }
        .filter { isManagedImage(it) }
        .toList()

    private fun deleteImagesAfterCommit(urls: List<String>) {
        val (uploaded, supabase) = urls.partition { uploadedImageUrls.idOf(it) != null }

        if (supabase.isNotEmpty()) {
            TransactionCallbacks.afterCommit { supabaseStorageClient.deleteObjectsByPublicUrls(supabase) }
        }

        if (uploaded.isNotEmpty()) {
            eventPublisher.publishEvent(CommentImagesRemovedEvent(uploaded.mapNotNull(uploadedImageUrls::idOf).distinct()))
        }
    }

    // 삭제 경로는 본문에 든 우리 버킷 URL을 지우지만, 그 파일을 누가 올렸는지는 모른다. 그래서 남의
    // 이미지 URL을 내 댓글에 붙여넣고 그 댓글을 지우거나 고치면 원래 주인의 파일까지 지워졌다. 다른
    // 댓글 본문이나 회원 아바타가 아직 쓰는 URL은 지우지 않는다(남은 파일은 OrphanImageGCService의
    // 참조 스캔이 아무도 안 쓰게 됐을 때 회수한다).
    private fun isReferencedOutsideComment(url: String, commentId: UUID): Boolean = referenceKey(url).let {
        commentRepository.existsOtherCommentContaining(LikePattern.contains(it), commentId) || memberService.isImageInUse(it)
    }

    private fun isReferencedOutsidePost(url: String, postId: UUID): Boolean = referenceKey(url).let {
        commentRepository.existsCommentOutsidePostContaining(LikePattern.contains(it), postId) || memberService.isImageInUse(it)
    }

    // 새 이미지는 크기별 사본(`<id>_800.webp`)까지 함께 지우므로 사본의 주소로 쓰는 곳도 찾게 확장자를 뗀다. 화면의 "이미지 주소 복사"가 사본의 주소를 준다.
    private fun referenceKey(url: String): String = if (uploadedImageUrls.idOf(url) != null) url.removeSuffix(".webp") else url
}
