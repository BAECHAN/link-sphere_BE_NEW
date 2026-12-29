package com.example.linksphere.domain.interaction

import com.example.linksphere.domain.post.PostPageResponse
import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import com.example.linksphere.global.ratelimit.RateLimitService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.time.Duration
import java.util.UUID

@Tag(name = "북마크 폴더", description = "북마크를 담는 폴더의 생성·조회·수정·삭제")
@RestController
@RequestMapping("/bookmark/folders")
class BookmarkFolderController(
    private val bookmarkFolderService: BookmarkFolderService,
    private val rateLimitService: RateLimitService,
) {

    companion object {
        // 검색은 쪽마다 Gemini 임베딩을 부른다. 피드 검색(PostController)과 같은 값이고, 로그인해야 쓰는 기능이라 IP가 아니라 회원으로 센다.
        // 넘어도 막지 않고 글자로만 찾는다(2026-12-29 사용자 결정, docs/plans/2026-12-29-usage-limits.md)
        private val SEARCH_EMBED_MEMBER_WINDOW = Duration.ofMinutes(10)
        private const val SEARCH_EMBED_MEMBER_LIMIT = 60
    }

    @Operation(summary = "내 폴더 목록 조회")
    @GetMapping
    fun getBookmarkFolders(authentication: Authentication): ApiResponse<BookmarkFolderListResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val folders = bookmarkFolderService.getBookmarkFolders(userId)
        return ApiResponse(HttpStatus.OK.value(), "북마크 폴더 조회 성공", folders)
    }

    @Operation(
        summary = "북마크 폴더 생성",
        description = "HTTP 상태와 본문 status 모두 201 이다. " +
            "실패: 400 INVALID_INPUT(이름 공백·15자 초과) · 409 DUPLICATE_FOLDER_NAME · " +
            "409 BOOKMARK_FOLDER_LIMIT_EXCEEDED(회원당 폴더 200개 한도)",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createBookmarkFolder(
        @RequestBody request: CreateBookmarkFolderRequest,
        authentication: Authentication,
    ): ApiResponse<BookmarkFolderResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val folder = bookmarkFolderService.createBookmarkFolder(userId, request)
        return ApiResponse(HttpStatus.CREATED.value(), "북마크 폴더 생성 성공", folder)
    }

    @Operation(
        summary = "북마크 폴더 이름 수정",
        description = "실패: 404 FOLDER_NOT_FOUND · 403 FORBIDDEN(남의 폴더) · " +
            "400 INVALID_INPUT(이름 공백·15자 초과) · 409 DUPLICATE_FOLDER_NAME",
    )
    @PatchMapping("/{folderId}")
    fun updateBookmarkFolder(
        @PathVariable folderId: UUID,
        @RequestBody request: UpdateBookmarkFolderRequest,
        authentication: Authentication,
    ): ApiResponse<BookmarkFolderResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val folder = bookmarkFolderService.updateBookmarkFolder(userId, folderId, request)
        return ApiResponse(HttpStatus.OK.value(), "북마크 폴더 수정 성공", folder)
    }

    @Operation(
        summary = "북마크 폴더 고정",
        description = "이미 고정된 상태여도 200 이다(멱등). 처음 고정한 시각을 유지한다 — 고정 구획은 이 시각 오름차순이다. " +
            "실패: 404 FOLDER_NOT_FOUND · 403 FORBIDDEN(남의 폴더)",
    )
    @PutMapping("/{folderId}/pin")
    fun putBookmarkFolderPin(
        @PathVariable folderId: UUID,
        authentication: Authentication,
    ): ApiResponse<BookmarkFolderPinResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val result = bookmarkFolderService.setBookmarkFolderPinned(userId, folderId, pinned = true)
        return ApiResponse(HttpStatus.OK.value(), "북마크 폴더 고정 성공", result)
    }

    @Operation(
        summary = "북마크 폴더 고정 해제",
        description = "고정 안 된 상태여도 200 이다(멱등). 실패: 404 FOLDER_NOT_FOUND · 403 FORBIDDEN(남의 폴더)",
    )
    @DeleteMapping("/{folderId}/pin")
    fun deleteBookmarkFolderPin(
        @PathVariable folderId: UUID,
        authentication: Authentication,
    ): ApiResponse<BookmarkFolderPinResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val result = bookmarkFolderService.setBookmarkFolderPinned(userId, folderId, pinned = false)
        return ApiResponse(HttpStatus.OK.value(), "북마크 폴더 고정 해제 성공", result)
    }

    @Operation(
        summary = "북마크 폴더 삭제",
        description = "폴더 소속만 지워지고 북마크 자체(다른 폴더 소속분)는 유지된다. " +
            "실패: 404 FOLDER_NOT_FOUND · 403 FORBIDDEN(남의 폴더)",
    )
    @DeleteMapping("/{folderId}")
    fun deleteBookmarkFolder(
        @PathVariable folderId: UUID,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        bookmarkFolderService.deleteBookmarkFolder(userId, folderId)
        return ApiResponse(HttpStatus.OK.value(), "북마크 폴더 삭제 성공", Unit)
    }

    /**
     * 북마크 폴더의 게시글 목록.
     * folderKey: "all" / "uncategorized" / 폴더 UUID
     */
    @Operation(
        summary = "폴더별 북마크 게시글 조회",
        description = "folderKey 는 all(전체) · uncategorized(미분류) · 폴더 UUID 중 하나다. cursor·size 로 이어 읽는다. 첫 쪽은 cursor 없이 " +
            "요청하고, 다음 쪽은 응답의 nextCursor 를 그대로 보낸다. nextCursor 가 null 이면 마지막 쪽이다. sort 는 latest · oldest · title · viewed 다. " +
            "한 회원의 검색이 몰리면 의미 검색을 건너뛰고 키워드 검색 결과만 돌려준다(에러 아님). " +
            "실패: 400 INVALID_INPUT(잘못된 key, 잘못된 cursor, 정렬이 달라진 cursor) · 403 FORBIDDEN(남의 폴더) · 404 FOLDER_NOT_FOUND",
    )
    @GetMapping("/{folderKey}/posts")
    fun getBookmarkedPosts(
        @PathVariable folderKey: String,
        @RequestParam(required = false) sort: String?,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication,
    ): ApiResponse<PostPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val tryConsumeEmbedding = {
            rateLimitService.tryConsume("search-embed:member:$userId", SEARCH_EMBED_MEMBER_LIMIT, SEARCH_EMBED_MEMBER_WINDOW)
        }
        val posts = bookmarkFolderService.getBookmarkedPostsByCursor(userId, folderKey, sort, search, cursor, size, tryConsumeEmbedding)
        return ApiResponse(HttpStatus.OK.value(), "북마크 게시글 조회 성공", posts)
    }
}
