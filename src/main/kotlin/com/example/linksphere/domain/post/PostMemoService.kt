package com.example.linksphere.domain.post

import com.example.linksphere.global.exception.InvalidInputException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 나만 보는 메모의 길이 확인과 저장. 메모 저장 API와 글 등록·수정(PostWriteProcessor)이 같은 규칙을 쓰게 여기에 모은다.
 *
 * PostService에 두지 않는 이유: 글을 고치는 권한은 글쓴이에게만 있지만 메모는 볼 수 있는 글이면 누구나 적는다. 두 권한을 한곳에
 * 섞지 않는다.
 */
@Service
@Transactional(readOnly = true)
class PostMemoService(
    private val postMemoRepository: PostMemoRepository,
    private val postLookupService: PostLookupService,
) {

    /**
     * 이 글에 적은 내 메모를 바꾼다. 빈 글자면 지운다. 여러 번 보내도 결과가 같다.
     * 지울 때는 글 공개 여부를 확인하지 않는다 - 비공개로 바뀐 글에 적어 둔 메모도 지울 수 있어야 하고, 응답에 글의 정보가 없어
     * 새는 것이 없다(InteractionService.setBookmark의 해제와 같다).
     */
    @Transactional
    fun updateMemo(postId: UUID, userId: UUID, request: PostMemoUpdateRequest): PostMemoResponse {
        validateMemo(request.memo)

        if (request.memo.isNotBlank()) {
            postLookupService.requireVisible(postId, userId)
        }

        return PostMemoResponse(setMemo(postId, userId, request.memo))
    }

    /** 앞뒤 공백을 뗀 글자 수가 한도를 넘으면 예외를 던진다. */
    fun validateMemo(memo: String) {
        val trimmed = memo.trim()

        if (trimmed.codePointCount(0, trimmed.length) > PostMemoLimits.MAX_LENGTH) {
            throw InvalidInputException("Memo must be at most ${PostMemoLimits.MAX_LENGTH} characters")
        }
    }

    /**
     * 확인을 마친 메모를 저장하고 저장된 값을 돌려준다. 비었으면 지우고 null을 돌려준다. 글을 볼 수 있는지와 길이는 부르는 쪽이 먼저
     * 확인한다. upsert가 네이티브 쿼리라 posts 행이 먼저 DB에 있어야 한다.
     */
    @Transactional
    fun setMemo(postId: UUID, userId: UUID, memo: String): String? {
        val trimmed = memo.trim()

        if (trimmed.isEmpty()) {
            postMemoRepository.deleteByUserIdAndPostId(userId, postId)
            return null
        }

        postMemoRepository.upsertMemo(userId, postId, trimmed)
        return trimmed
    }
}
