package com.example.linksphere.domain.comment

import com.example.linksphere.domain.member.MemberProfile
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.notification.NotificationService
import com.example.linksphere.domain.notification.NotificationType
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLinkPreview
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.common.AdvisoryLock
import com.example.linksphere.global.common.CursorCodec
import com.example.linksphere.global.common.CursorKeyType
import com.example.linksphere.global.common.Paging
import com.example.linksphere.global.exception.CommentDeletedException
import com.example.linksphere.global.exception.CommentLimitExceededException
import com.example.linksphere.global.exception.CommentNotFoundException
import com.example.linksphere.global.exception.DuplicateCommentException
import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.global.ratelimit.RateLimitService
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

internal const val DELETED_COMMENT_CONTENT = "삭제된 댓글입니다."

// 운영자가 숨긴 댓글을 볼 수 없는 사람에게 내용과 쓴 사람 대신 보내는 값. 지운 댓글과 달리 누가 썼는지도 알리지 않는다
private const val HIDDEN_COMMENT_CONTENT = "운영자가 숨긴 댓글이에요."
private val HIDDEN_COMMENT_AUTHOR = CommentAuthor(UUID(0, 0), nickname = "", image = null)

// 내 댓글 목록은 정렬이 하나뿐이다. cursor에 담는 키는 findMyCommentsAfter의 인자 순서와 맞춘다
private const val MY_COMMENTS_SORT = "LATEST"
private val MY_COMMENTS_KEYS = listOf(CursorKeyType.TIME, CursorKeyType.ID)

// 회원탈퇴 신청(유예 중) 또는 익명화 완료로 MemberProfile.nickname이 null인 경우의 표시명
// - 유예 중에도 퍼지가 끝난 것과 동일하게 보인다. 작성자 회원을 찾지 못한
// 경우(정합성 깨진 데이터, "Should not happen with consistent DB")에도
// 같은 문구를 쓴다 - 둘 다 "이 댓글의 작성자 정보를 보여줄 수 없다"는 같은 상황이라 사용자에게
// 굳이 구분해 보일 이유가 없다.
private const val DELETED_MEMBER_NICKNAME = "탈퇴한 사용자"

// 같은 회원이 같은 대상에 같은 본문을 다른 키로 다시 쓰면 막는 창. 더 길면 일부러 쓴 말까지 막는다
// (운영 3쌍 중 5초 간격 1쌍만 잡고 32·44분 간격은 두었다, 2026-11-04 사용자 결정, docs/plans/2026-11-04-idempotent-create.md).
private val DUPLICATE_COMMENT_WINDOW = Duration.ofMinutes(1)

// 외부 링크 카드를 "크롤링 중"(LinkMetadata.isPending)으로 표시해 두는 창. 뒷일이 유실되면 제목 칸이 영영 비어 있어, 마지막으로 쓴 지
// 이 시간이 지나면 표시를 내린다 - 표시를 보고 댓글 목록을 다시 받는 화면이 끝없이 묻지 않게 하려는 상한이다. CommentPostProcessService
// 주석이 적은 "크롤링 최대 ~30초"에 여유를 둔 값이고 실제 크롤링 시간은 재지 않았다(2026-11-29 사용자 결정,
// docs/plans/2026-11-29-comment-link-preview-pending.md).
private val LINK_PREVIEW_PENDING_WINDOW = Duration.ofMinutes(1)

// 회원당 댓글 쓰기 한도. 링크가 든 댓글 하나가 뒷일(크롤링)로 동시 실행 자리 10개 중 하나를 쓰고 상대에게 푸시도 가서, 한 사람이
// 자리를 오래 차지하지 못하게 1분 한도를 따로 둔다(2026-12-20 사용자 결정, docs/plans/2026-12-20-security-hardening.md).
private val BURST_WINDOW = Duration.ofMinutes(1)
private const val BURST_LIMIT = 5
private val HOURLY_WINDOW = Duration.ofHours(1)
private const val HOURLY_LIMIT = 60

@Service
class CommentService(
    private val commentRepository: CommentRepository,
    private val myCommentFinder: MyCommentFinder,
    private val postLookupService: PostLookupService,
    private val postLinkParser: PostLinkParser,
    private val memberService: MemberService,
    private val commentReactionRepository: CommentReactionRepository,
    private val commentImageService: CommentImageService,
    private val commentDeleteFlow: CommentDeleteFlow,
    private val notificationService: NotificationService,
    private val eventPublisher: ApplicationEventPublisher,
    private val advisoryLock: AdvisoryLock,
    private val rateLimitService: RateLimitService,
) {

    @Transactional(readOnly = true)
    fun getComments(postId: UUID, currentUserId: UUID?): List<CommentResponse> {
        // 비공개 글의 댓글도 상세 조회와 동일한 기준으로 소유자에게만 보여준다. 글은 post에 id로 묻는다.
        postLookupService.requireVisible(postId, currentUserId)

        val comments = commentRepository.findAllByPostIdOrderByCreatedAtAsc(postId)

        val commentIds = comments.map { it.id }
        // 좋아요 수는 DB에서 GROUP BY로 센다(docs/BE-ARCHITECTURE.md §7-8) - 예전에는 좋아요 행을 전부 읽어 메모리에서 셌다
        val likeCounts =
            if (commentIds.isEmpty()) {
                emptyMap()
            } else {
                commentReactionRepository.countByCommentIdIn(commentIds).associate { it.commentId to it.count.toInt() }
            }

        val userLikes =
            currentUserId?.let { uid ->
                commentReactionRepository
                    .findAllByUserIdAndCommentIdIn(uid, commentIds)
                    .map { it.commentId }
                    .toSet()
            }
                ?: emptySet()

        // 작성자는 댓글과 조인하지 않고 id를 모아 member에 한 번에 묻는다(공개 닉네임·이미지 규칙은 member가 적용한다)
        val profiles = memberService.findProfiles(comments.map { it.userId })

        val linkedPosts = findLinkedPosts(comments, currentUserId)

        // Map to DTOs first, keep flat list
        val commentDtos =
            comments.map { comment ->
                val author =
                    profiles[comment.userId]?.let { authorOf(it) }
                        ?: CommentAuthor(UUID.randomUUID(), DELETED_MEMBER_NICKNAME, null) // Should not happen with consistent DB

                toResponse(comment, author, currentUserId, isLiked = userLikes.contains(comment.id), likeCount = likeCounts[comment.id] ?: 0, linkedPosts = linkedPosts)
            }

        // Reconstruct hierarchy
        // 1. Separate roots and replies

        // Efficient O(N) reconstruction
        val dtosById = commentDtos.associateBy { it.id }
        val rootComments = mutableListOf<CommentResponse>()
        val repliesMap = mutableMapOf<UUID, MutableList<CommentResponse>>()

        comments.forEach { entity ->
            val dto = dtosById[entity.id]!!
            val pId = entity.parentId
            if (pId == null) {
                rootComments.add(dto)
            } else {
                repliesMap.computeIfAbsent(pId) { mutableListOf() }.add(dto)
            }
        }

        // Assign replies to parents
        rootComments.forEach { root -> root.replies = repliesMap[root.id] ?: emptyList() }

        return rootComments
    }

    /** 내 댓글 목록을 cursor로 이어 읽는다(docs/PAGINATION.md). 어떤 댓글이 이 쪽에 드는지는 MyCommentFinder가 정한다. */
    @Transactional(readOnly = true)
    fun getMyCommentsByCursor(userId: UUID, cursor: String?, size: Int): MyCommentPageResponse {
        val after = cursor?.let { CursorCodec.decode(it, MY_COMMENTS_SORT, MY_COMMENTS_KEYS).keys }
        val slice = myCommentFinder.findAfter(userId, after, Paging.coerceSize(size))

        return MyCommentPageResponse(
            content = slice.content.map { MyCommentResponse.from(it.comment, it.postTitle) },
            nextCursor = slice.nextKeys?.let { CursorCodec.encode(MY_COMMENTS_SORT, it) },
        )
    }

    @Transactional(readOnly = true)
    fun findByIdempotencyKey(userId: UUID, idempotencyKey: UUID): CommentResponse? {
        val comment = commentRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey) ?: return null

        return toCommentResponse(comment, memberService.getProfile(userId))
    }

    @Transactional
    fun createComment(
        postId: UUID,
        userId: UUID,
        content: String?,
        images: List<String>?,
        idempotencyKey: UUID? = null,
    ): CommentResponse {
        validateContent(content, images)
        requireWithinRateLimit(userId)

        // 조회·댓글 목록과 동일한 기준: 읽을 수 없는 비공개 글에는 댓글도 달 수 없다.
        val postAuthorId = postLookupService.requireVisible(postId, userId)
        // 읽기·좋아요·북마크는 막지 않고 글쓰기·댓글쓰기만 막는다(docs/plans/2026-09-28-auth-hardening.md
        // "확정된 결정들" 참고). 바로 아래 getProfile은 여기서 읽은 회원을 같은 트랜잭션에서 다시 받아 추가 쿼리가 없다.
        memberService.requireEmailVerified(userId, "create a comment")
        val member = memberService.getProfile(userId)

        val finalContent = buildFinalContent(content, images)

        // 이미지가 있으면 재시도마다 URL이 달라 본문으로 비교할 수 없다 - 그 경우는 키만 본다.
        if (idempotencyKey != null && images.isNullOrEmpty()) {
            advisoryLock.lockForTransaction("comment-create:$userId:$postId:$finalContent")

            // 잠금을 기다리는 동안 같은 키의 요청이 먼저 끝났으면 그 댓글이 곧 이 요청의 결과다 - 아래 시간 창에 걸려 409가 되면 안 된다.
            commentRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)?.let {
                return toCommentResponse(it, member)
            }

            if (commentRepository.existsRecentComment(userId, postId, finalContent, Instant.now().minus(DUPLICATE_COMMENT_WINDOW))) {
                throw DuplicateCommentException()
            }
        }

        requireWithinPostLimit(postId, addedCount = 1, addedBytes = finalContent.utf8Size())

        val comment =
            TableComment(
                postId = postId,
                userId = userId,
                content = finalContent,
                linkUrl = extractFirstNonImageUrl(finalContent),
                idempotencyKey = idempotencyKey,
            )
        val saved = commentRepository.save(comment)

        // 알림 조건(루트 댓글만, 자기 자신 제외)은 지금 판정한다 - 이 함수는 루트 댓글만 만든다
        // (답글은 createReply). 예전의 parentId 인자는 HTTP로 넘어오는 길이 없어 2026-10-26에 지웠다.
        val notify = postAuthorId != userId

        // 알림함에는 지금 넣는다 - 커밋 뒤의 푸시가 실패해도 다시 볼 수 있어야 한다
        if (notify) {
            notificationService.record(postAuthorId, NotificationType.COMMENT, saved.postId, saved.id, saved.createdAt)
        }

        // 푸시·링크 프리뷰는 요청 경로 밖(커밋 후 별도 Lambda)에서 처리한다 - CommentPostProcessService 참고.
        eventPublisher.publishEvent(CommentPostProcessEvent(commentId = saved.id, notify = notify))

        return toCommentResponse(saved, member)
    }

    @Transactional
    fun createReply(
        parentId: UUID,
        userId: UUID,
        content: String?,
        images: List<String>?,
        idempotencyKey: UUID? = null,
    ): CommentResponse {
        validateContent(content, images)
        requireWithinRateLimit(userId)

        // 글 → 댓글 순서로 잠근다(글 삭제와 같은 순서, PostLookupService.holdAgainstDeletion)
        commentRepository.findPostIdById(parentId)?.let { postLookupService.holdAgainstDeletion(it) }

        val parent =
            commentRepository.findByIdForUpdate(parentId)
                ?: throw CommentNotFoundException(parentId)

        // Depth Check (Max Depth 1)
        if (parent.parentId != null) {
            throw InvalidInputException(
                "Reply to reply is not allowed (Max Depth 1)",
            )
        }

        // 조회·댓글 목록과 동일한 기준: 읽을 수 없는 비공개 글에는 답글도 달 수 없다.
        postLookupService.requireVisible(parent.postId, userId)

        memberService.requireEmailVerified(userId, "create a reply")
        val member = memberService.getProfile(userId)

        val finalContent = buildFinalContent(content, images)

        // 지운 댓글과 숨긴 댓글에는 답글을 달 수 없다. 이미 등록된 답글을 다시 보낸 요청이면 그 답글을 돌려준다(응답만 못 받은 경우).
        if (parent.isDeleted || parent.hiddenReason != null) {
            val registered = idempotencyKey?.let { commentRepository.findByUserIdAndIdempotencyKey(userId, it) }
                ?: throw CommentNotFoundException(parentId)

            return toCommentResponse(registered, member)
        }

        // createComment와 같은 규칙이고 대상만 부모 댓글이다.
        if (idempotencyKey != null && images.isNullOrEmpty()) {
            advisoryLock.lockForTransaction("reply-create:$userId:$parentId:$finalContent")

            commentRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)?.let {
                return toCommentResponse(it, member)
            }

            if (commentRepository.existsRecentReply(userId, parentId, finalContent, Instant.now().minus(DUPLICATE_COMMENT_WINDOW))) {
                throw DuplicateCommentException()
            }
        }

        requireWithinPostLimit(parent.postId, addedCount = 1, addedBytes = finalContent.utf8Size())

        val comment =
            TableComment(
                postId = parent.postId,
                userId = userId,
                parentId = parentId,
                content = finalContent,
                linkUrl = extractFirstNonImageUrl(finalContent),
                idempotencyKey = idempotencyKey,
            )
        val saved = commentRepository.save(comment)

        // createComment와 같고 받는 사람만 부모 댓글을 쓴 사람이다
        val notify = parent.userId != userId

        if (notify) {
            notificationService.record(parent.userId, NotificationType.REPLY, saved.postId, saved.id, saved.createdAt)
        }

        eventPublisher.publishEvent(CommentPostProcessEvent(commentId = saved.id, notify = notify))

        return toCommentResponse(saved, member)
    }

    /**
     * 댓글 좋아요 상태를 지정한다(liked=true면 추가, false면 취소) - 같은 요청을 여러 번 보내거나 동시에 보내도 결과가 같다(멱등).
     * 삭제된 댓글·숨긴 댓글·볼 수 없는 글의 댓글은 거절한다(requireCommentLikeable).
     */
    @Transactional
    fun setCommentLike(commentId: UUID, userId: UUID, liked: Boolean): Boolean {
        requireCommentLikeable(commentId, userId)

        if (liked) {
            commentReactionRepository.insertIgnoreConflict(userId, commentId)
        } else {
            commentReactionRepository.deleteByUserIdAndCommentId(userId, commentId)
        }

        return liked
    }

    private fun requireCommentLikeable(commentId: UUID, userId: UUID) {
        val comment =
            commentRepository.findByIdOrNull(commentId)
                ?: throw CommentNotFoundException(commentId)
        // 비공개 글에 달린 댓글도 글 소유자 외에는 좋아요를 달 수 없어야 한다.
        postLookupService.requireVisible(comment.postId, userId)
        // 비공개 글 검증 뒤에 확인해야 한다 - 순서를 바꾸면 남의 비공개 글의 삭제된 댓글에
        // 404 대신 400이 나가면서 "그 댓글이 존재한다"는 사실이 새어나간다.
        if (comment.isDeleted) throw InvalidInputException("삭제된 댓글에는 좋아요를 누를 수 없습니다.")

        if (comment.hiddenReason != null) {
            throw InvalidInputException("숨긴 댓글에는 좋아요를 누를 수 없습니다.")
        }
    }

    @Transactional
    fun deleteComment(commentId: UUID, userId: UUID) {
        val comment =
            commentRepository.findByIdForUpdate(commentId)
                ?: throw CommentNotFoundException(commentId)

        if (comment.userId != userId) {
            throw ForbiddenException("Not authorized to delete this comment")
        }

        // 쓴 사람에게도 숨긴 댓글(TableComment.hiddenFromAuthor)은 없는 댓글로 답한다
        if (comment.isHiddenFrom(userId)) {
            throw CommentNotFoundException(commentId)
        }

        commentImageService.deleteUnusedImages(commentId, previousContent = comment.content, newContent = "")
        commentDeleteFlow.delete(comment)
    }

    /** 고아 이미지 정리(OrphanImageGCService)가 "아직 쓰이는 URL"을 모으려고 모든 댓글 본문을 읽는다. */
    @Transactional(readOnly = true)
    fun findAllContent(): List<String> = commentRepository.findAllContent()

    @Transactional
    fun updateComment(
        commentId: UUID,
        userId: UUID,
        content: String?,
        images: List<String>?,
    ): CommentResponse {
        validateContent(content, images)

        val comment =
            commentRepository.findByIdForUpdate(commentId)
                ?: throw CommentNotFoundException(commentId)

        if (comment.userId != userId) {
            throw ForbiddenException("Not authorized to update this comment")
        }

        if (comment.isHiddenFrom(userId)) {
            throw CommentNotFoundException(commentId)
        }

        if (comment.isDeleted) {
            throw CommentDeletedException(commentId)
        }

        val previousContent = comment.content
        val finalContent = buildFinalContent(content, images)
        val linkUrl = extractFirstNonImageUrl(finalContent)
        // 링크가 그대로이고 크롤링으로 얻은 저장값이 있으면 지우지도 다시 크롤링하지도 않는다 - 본문만 고쳐도 썸네일이 사라졌다 다시 뜨고,
        // 다시 한 크롤링이 실패하면 좋은 값이 주소 대체값으로 덮인다
        val keepsLinkPreview = linkUrl == comment.linkUrl && hasCrawledLinkPreview(comment)
        // 수정은 알림 대상이 아니라 뒷일이 할 일은 크롤링뿐이다. 크롤링할 외부 링크가 있을 때만 맡긴다 - 링크가 없거나, 지킨 저장값이
        // 있거나, 우리 글 주소(뒷일이 크롤링하지 않는다)면 맡기지 않는다.
        val crawlsLink = linkUrl != null && !keepsLinkPreview && postLinkParser.postIdOf(linkUrl) == null

        // 짧게 달고 길게 고쳐 합계를 넘길 수 있어 길어지는 수정도 본다. 같거나 짧아지는 수정은 찬 글에서도 된다
        val addedBytes = finalContent.utf8Size() - previousContent.utf8Size()

        if (addedBytes > 0) {
            requireWithinPostLimit(comment.postId, addedCount = 0, addedBytes = addedBytes)
        }

        // 크롤링을 다시 하는 수정만 등록과 함께 센다. 링크를 이미 읽어 둔 댓글의 본문만 고치는 수정은 비싸지 않아 세지 않는다
        if (crawlsLink) {
            requireWithinRateLimit(userId)
        }

        comment.content = finalContent

        if (!keepsLinkPreview) {
            comment.linkUrl = linkUrl
            comment.linkTitle = null
            comment.linkDescription = null
            comment.linkOGImage = null
        }

        comment.updatedAt = Instant.now()
        val updated = commentRepository.save(comment)

        commentImageService.deleteUnusedImages(commentId, previousContent, finalContent)

        if (crawlsLink) {
            eventPublisher.publishEvent(CommentPostProcessEvent(commentId = updated.id, notify = false))
        }

        return toCommentResponse(updated, memberService.getProfile(userId))
    }

    // 수정 때 지킬 링크 카드 저장값이 있나. 크롤링이 실패해도 제목 칸은 주소 앞 100자로 채워지므로(UrlMetadataExtractor의 대체값)
    // 제목이 그 대체값이고 설명·썸네일이 없으면 얻은 게 없는 것으로 본다 - 그런 값까지 지키면 수정으로 되던 재시도가 사라진다
    private fun hasCrawledLinkPreview(comment: TableComment): Boolean {
        val title = comment.linkTitle ?: return false
        val isFallbackOnly = title == comment.linkUrl?.take(100) && comment.linkDescription == null && comment.linkOGImage == null

        return !isFallbackOnly
    }

    private fun buildFinalContent(content: String?, images: List<String>?): String {
        val text = content.orEmpty()
        val urls = images?.filter { it.isNotBlank() } ?: emptyList()
        return when {
            urls.isEmpty() -> text
            text.isNotBlank() -> "$text\n\n${urls.joinToString("\n")}"
            else -> urls.joinToString("\n")
        }
    }

    /**
     * content에서 첫 번째 "이미지 아닌" URL을 찾는다. buildFinalContent가 업로드된 이미지 URL을
     * content 뒤에 이어붙이므로, 이걸 걸러내지 않으면 텍스트에 링크가 없는 이미지 댓글이
     * 자기 자신의 이미지 URL을 크롤링 대상으로 잡는다. 메타데이터 크롤링 자체는
     * 커밋 후 별도 Lambda(CommentPostProcessService)에서 수행한다.
     */
    private fun extractFirstNonImageUrl(content: String): String? = URL_REGEX.findAll(content)
        .map { it.value }
        .firstOrNull { !commentImageService.isManagedImage(it) }

    // 등록·답글·수정 세 경로가 같은 입력 규칙을 쓴다
    private fun validateContent(content: String?, images: List<String>?) {
        if (content.isNullOrBlank() && images?.isEmpty() ?: true) {
            throw InvalidInputException("Content or image must be provided")
        }

        if ((images?.size ?: 0) > CommentLimits.MAX_IMAGES) {
            throw InvalidInputException("Comment images cannot exceed ${CommentLimits.MAX_IMAGES}")
        }

        if ((content?.toByteArray(Charsets.UTF_8)?.size ?: 0) > CommentLimits.MAX_CONTENT_BYTES) {
            throw InvalidInputException("Comment content cannot exceed ${CommentLimits.MAX_CONTENT_BYTES} bytes")
        }
    }

    // 컨트롤러가 아니라 여기서 센다 - 댓글을 쓰는 봇이 없고, 수정이 링크를 다시 크롤링하는지는 저장된 댓글과 비교해야 안다. 1분 한도를 먼저
    // 센다. 거꾸로 하면 1분 한도에 막힌 시도도 한 시간 몫을 쓴다. 별도 트랜잭션이라 뒤에서 댓글 저장이 실패해도 센 횟수는 남는다
    private fun requireWithinRateLimit(userId: UUID) {
        rateLimitService.consume("comment-burst:member:$userId", BURST_LIMIT, BURST_WINDOW)
        rateLimitService.consume("comment:member:$userId", HOURLY_LIMIT, HOURLY_WINDOW)
    }

    // 글 하나의 댓글 한도(CommentLimits). 이미 등록된 댓글의 재전송은 한도와 상관없이 그 댓글을 돌려줘야 해서 멱등 키를 본 뒤에 부른다.
    // 수정은 개수가 늘지 않으므로 합계만 본다
    private fun requireWithinPostLimit(postId: UUID, addedCount: Int, addedBytes: Int) {
        val usage = commentRepository.findUsageByPostId(postId)
        val exceedsCount = addedCount > 0 && usage.count + addedCount > CommentLimits.MAX_COMMENTS_PER_POST

        if (exceedsCount || usage.contentBytes + addedBytes > CommentLimits.MAX_TOTAL_CONTENT_BYTES_PER_POST) {
            throw CommentLimitExceededException()
        }
    }

    private fun String.utf8Size(): Int = toByteArray(Charsets.UTF_8).size

    // 등록·답글·수정의 응답 - 방금 쓴 댓글이라 좋아요는 아직 0이고(수정도 지금처럼 0/false로 낸다) 삭제 상태가 아니다.
    // 응답을 받는 사람이 댓글을 쓴 본인이라 링크된 글도 본인이 볼 수 있는지로 묻는다
    private fun toCommentResponse(comment: TableComment, member: MemberProfile) = toResponse(
        comment,
        authorOf(member),
        viewerId = member.id,
        isLiked = false,
        likeCount = 0,
        linkedPosts = findLinkedPosts(listOf(comment), member.id),
    )

    private fun authorOf(member: MemberProfile) = CommentAuthor(member.id, member.nickname ?: DELETED_MEMBER_NICKNAME, member.image)

    // 숨긴 댓글은 쓴 사람에게만 보인다. 데모 계정이 쓴 것은 쓴 사람에게도 보이지 않는다(글의 PostVisibility와 같은 규칙)
    private fun TableComment.isHiddenFrom(viewerId: UUID?): Boolean = hiddenReason != null && (userId != viewerId || hiddenFromAuthor)

    // 댓글에 붙은 우리 글 주소의 글을 viewerId가 볼 수 있는 것만 한 번에 읽는다(글 id -> 카드 정보). 삭제된 댓글과 숨긴 댓글은 링크 카드를
    // 싣지 않으므로 묻지 않고, 우리 글 주소가 하나도 없으면 post가 DB를 보지 않는다
    private fun findLinkedPosts(comments: List<TableComment>, viewerId: UUID?): Map<UUID, PostLinkPreview> {
        val postIds = comments.filterNot { it.isDeleted || it.isHiddenFrom(viewerId) }.mapNotNull { it.linkUrl?.let(postLinkParser::postIdOf) }.distinct()

        return postLookupService.findVisiblePreviews(postIds, viewerId)
    }

    // 우리 글 주소면 크롤링 저장값을 쓰지 않고 지금의 글에서 읽은 값을 싣는다 - 글을 고치거나 비공개로 바꾸면 바로 따라간다.
    // 볼 수 없는 글(남의 비공개·삭제)이면 카드를 싣지 않아 글이 있다는 사실도 드러내지 않는다(PostVisibility와 같은 방향).
    // 그 밖의 주소는 후처리 잡이 크롤링해 저장한 값이고, 아직 크롤링 전이면 제목 자리에 주소가 나가고 isPending이 켜진다.
    // 우리 글 주소는 크롤링하지 않으므로 isPending이 늘 꺼져 있다
    private fun toLinkMetadata(comment: TableComment, url: String, linkedPosts: Map<UUID, PostLinkPreview>): LinkMetadata? {
        val linkedPostId = postLinkParser.postIdOf(url)

        if (linkedPostId != null) {
            return linkedPosts[linkedPostId]?.let {
                LinkMetadata(url = url, title = it.title, description = it.description, ogImage = it.ogImage, isPending = false)
            }
        }

        return LinkMetadata(
            url = url,
            title = comment.linkTitle ?: url,
            description = comment.linkDescription,
            ogImage = comment.linkOGImage,
            isPending = isLinkPreviewPending(comment),
        )
    }

    // 외부 링크의 크롤링이 아직 안 끝났나. 뒷일이 끝나면 크롤링이 실패해도 제목 칸이 채워지므로 제목이 비어 있으면 진행 중이다.
    // 뒷일이 유실된 댓글이 영영 진행 중으로 남지 않게, 마지막으로 쓴 지 LINK_PREVIEW_PENDING_WINDOW 안일 때만 그렇게 본다.
    // updatedAt과 지금 시각은 둘 다 앱이 쓴 값이다(TableComment.updatedAt)
    private fun isLinkPreviewPending(comment: TableComment): Boolean = comment.linkTitle == null && comment.updatedAt.isAfter(Instant.now().minus(LINK_PREVIEW_PENDING_WINDOW))

    // 목록·단건이 함께 쓰는 변환. 삭제된(톰스톤) 댓글은 본문을 안내 문구로 바꾸고 좋아요·링크 미리보기를 싣지 않는다 - 삭제와
    // 좋아요가 동시에 일어난 경쟁 상황의 잔여값이 표현 계층까지 새지 않도록 여기서도 명시적으로 0/false로 고정한다.
    // 숨긴 댓글도 볼 수 없는 사람에게는 같은 칸을 비우고 쓴 사람까지 가린다.
    private fun toResponse(
        comment: TableComment,
        author: CommentAuthor,
        viewerId: UUID?,
        isLiked: Boolean,
        likeCount: Int,
        linkedPosts: Map<UUID, PostLinkPreview>,
    ): CommentResponse {
        val isHiddenFromViewer = comment.isHiddenFrom(viewerId)
        val isBlank = comment.isDeleted || isHiddenFromViewer

        return CommentResponse(
            id = comment.id,
            content = when {
                comment.isDeleted -> DELETED_COMMENT_CONTENT
                isHiddenFromViewer -> HIDDEN_COMMENT_CONTENT
                else -> comment.content
            },
            isDeleted = comment.isDeleted,
            createdAt = comment.createdAt,
            author = if (isHiddenFromViewer) HIDDEN_COMMENT_AUTHOR else author,
            isLiked = !isBlank && isLiked,
            likeCount = if (isBlank) 0 else likeCount,
            linkMetadata = if (isBlank) {
                null
            } else {
                comment.linkUrl?.let { toLinkMetadata(comment, it, linkedPosts) }
            },
            isHidden = comment.hiddenReason != null,
            hiddenReason = comment.hiddenReason.takeUnless { isHiddenFromViewer },
        )
    }
}
