package com.example.linksphere.domain.moderation

import com.example.linksphere.domain.comment.CommentImageService
import com.example.linksphere.domain.comment.CommentModerationService
import com.example.linksphere.domain.comment.CommentState
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.domain.post.PostModerationService
import com.example.linksphere.domain.post.PostState
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/** 카드로 보일 글이나 댓글. 지워진 뒤에도 보여야 해서 쓴 회원과 쓴 때는 저장해 둔 값을 받는다. 쓴 때를 저장하지 않았으면 createdAt이 null이다. */
data class ModerationTargetRecord(val type: ModerationTarget, val id: UUID, val authorId: UUID, val createdAt: Instant? = null)

/**
 * 관리자 화면의 카드가 다루는 글과 댓글을 조립한다. 글, 댓글, 닉네임, 숨긴 기록을 id 묶음으로 한 번씩 읽는다. 트랜잭션은 부르는 쪽 것을 쓴다.
 */
@Component
class ModerationTargetAssembler(
    private val contentHideRepository: ContentHideRepository,
    private val postModerationService: PostModerationService,
    private val commentModerationService: CommentModerationService,
    private val commentImageService: CommentImageService,
    private val memberService: MemberService,
) {

    /** 대상의 id를 열쇠로 준다. 글과 댓글의 id는 겹치지 않는다. */
    fun toResponses(records: Collection<ModerationTargetRecord>, viewerId: UUID): Map<UUID, ModerationTargetResponse> {
        if (records.isEmpty()) {
            return emptyMap()
        }

        val ids = records.groupBy({ it.type }, { it.id })
        val comments = commentModerationService.findStates(ids[ModerationTarget.COMMENT].orEmpty())
        val posts = postModerationService.findStates(ids[ModerationTarget.POST].orEmpty() + comments.values.map { it.postId })
        val nicknames = memberService.findProfiles(records.map { it.authorId }).mapValues { (_, profile) -> profile.nickname }
        val openHides = contentHideRepository.findOpenByTargetIds(records.map { it.id }).associateBy { it.targetId }
        val hiddenCounts = contentHideRepository.countOpenByAuthorIds(records.map { it.authorId }).associate { (it.authorId to it.targetType) to it.count.toInt() }

        return records.associate { record ->
            val comment = comments[record.id]
            // 대상이 글이면 그 글, 댓글이면 달린 글
            val post = posts[comment?.postId ?: record.id]
            // 다른 회원의 비공개 글은 신고할 때 저장한 글자만 보인다
            val isMasked = post != null && post.isPrivate && post.authorId != viewerId
            val exists = if (record.type == ModerationTarget.POST) post != null else comment != null && !comment.isDeleted
            val openHide = openHides[record.id]
            val writtenAt = if (record.type == ModerationTarget.POST) post?.createdAt else comment?.createdAt

            fun hiddenCountOf(type: ModerationTarget): Int = (hiddenCounts[record.authorId to type] ?: 0) - (if (openHide?.targetType == type) 1 else 0)

            record.id to
                ModerationTargetResponse(
                    type = record.type,
                    id = record.id,
                    authorNickname = nicknames[record.authorId].takeUnless { isMasked },
                    createdAt = record.createdAt ?: writtenAt.takeIf { exists },
                    exists = exists,
                    isPrivate = post?.isPrivate == true,
                    content = if (exists && !isMasked) toContent(post, comment) else null,
                    post = if (comment != null && post != null && !isMasked) toPost(post, viewerId) else null,
                    hide = openHide?.takeIf { exists }?.let { ModerationHideResponse(it.reason, it.note) },
                    authorHiddenPostCount = hiddenCountOf(ModerationTarget.POST),
                    authorHiddenCommentCount = hiddenCountOf(ModerationTarget.COMMENT),
                )
        }
    }

    fun toCommentContent(content: String): ModerationContentResponse = commentImageService.separateImages(content).let {
        ModerationContentResponse(title = null, url = null, text = it.text, imageUrls = it.imageUrls)
    }

    private fun toContent(post: PostState?, comment: CommentState?): ModerationContentResponse? = when {
        comment != null -> toCommentContent(comment.content)
        post != null -> ModerationContentResponse(title = post.title, url = post.url, text = post.description, imageUrls = emptyList())
        else -> null
    }

    // 관리자도 회원 사이트에서는 일반 회원과 같아, 숨긴 글은 자기 글이 아니면 열리지 않는다. 비공개 글은 자기 글만 여기까지 온다
    private fun toPost(post: PostState, viewerId: UUID): ModerationPostResponse {
        val isHidden = post.hiddenReason != null

        return ModerationPostResponse(id = post.id.takeIf { !isHidden || post.authorId == viewerId }, title = post.title, isHidden = isHidden)
    }
}
