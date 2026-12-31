package com.example.linksphere.domain.post

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.IdempotentCreate
import com.example.linksphere.global.common.getUserId
import com.example.linksphere.global.ratelimit.IPBucketKey
import com.example.linksphere.global.ratelimit.RateLimitService
import com.example.linksphere.global.web.ClientIPResolver
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.time.Duration
import java.util.UUID

@Tag(name = "게시글", description = "게시글 등록·조회·수정·삭제")
@RestController
@RequestMapping("/post")
class PostController(
    private val postService: PostService,
    private val postMemoService: PostMemoService,
    private val rateLimitService: RateLimitService,
) {

    // 한도는 컨트롤러(사용자 요청 경로)에서 건다 - 봇(FeedItemProcessor)은 PostService를 직접
    // 호출하므로 영향받지 않는다. 글 수정만 예외다 - 다시 크롤링할지를 서비스가 알아 PostService.updatePost가 센다. 값의 근거는 docs/TRAFFIC-MANAGEMENT.md "운영 파라미터" 참고.
    companion object {
        // 글 등록은 요청마다 동기 크롤링(최대 수십 초)과 AI 처리가 붙는 가장 비싼 쓰기다.
        private val CREATE_MEMBER_WINDOW = Duration.ofHours(1)
        private const val CREATE_MEMBER_LIMIT = 20

        // 비로그인도 쓰는 공개 검색이 요청마다 Gemini 임베딩을 부른다 - 초과해도 막지 않고
        // 키워드 검색으로 강등한다. 공유 IP(NAT)를 고려해 넉넉하게 잡는다.
        private val SEARCH_EMBED_IP_WINDOW = Duration.ofMinutes(10)
        private const val SEARCH_EMBED_IP_LIMIT = 60

        private const val IDEMPOTENCY_INDEX = "uq_posts_user_idempotency_key"
    }

    @Operation(
        summary = "게시글 등록",
        description = "URL 을 크롤링해 메타데이터를 추출하고 AI 요약을 비동기로 채운다. 10분 안에 같은 URL을 " +
            "GET /link-preview 로 미리 본 적이 있으면 크롤링 대신 그 결과를 쓴다(읽지 못한 미리보기는 제외). " +
            "HTTP 상태와 본문 status 모두 201 이다. " +
            "Idempotency-Key 헤더(UUID)가 필수다. 같은 회원이 같은 키로 다시 보내면 새로 만들지 않고 처음 글을 201로 돌려주며 한도도 쓰지 않는다. " +
            "실패: 400 INVALID_INPUT(키 없음) · 400 INVALID_PATH_VARIABLE(키가 UUID 아님) · " +
            "400 INVALID_URL · 400 URL_UNRESOLVABLE(도메인 없음) · 400 URL_NOT_ALLOWED(내부망) · " +
            "403 EMAIL_NOT_VERIFIED · 404 FOLDER_NOT_FOUND · 403 FORBIDDEN(남의 폴더) · " +
            "404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(같은 키로 이미 등록한 글이 글쓴이에게도 숨긴 데모 계정의 글) · " +
            "409 DUPLICATE_POST(다른 키로 1시간 안에 같은 URL을 등록함) · " +
            "409 BOOKMARK_LIMIT_EXCEEDED(북마크와 함께 등록하는데 회원당 북마크 10,000개 한도에 닿음 - 글도 등록되지 않는다) · " +
            "429 RATE_LIMIT_EXCEEDED(회원당 시간당 등록 한도 초과)",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createPost(
        @RequestHeader("Idempotency-Key") idempotencyKey: UUID,
        @RequestBody request: PostCreateRequest,
        authentication: Authentication,
    ): ApiResponse<PostResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val post =
            IdempotentCreate.run(
                index = IDEMPOTENCY_INDEX,
                find = { postService.findByIdempotencyKey(userId, idempotencyKey) },
                create = {
                    // 응답이 끊겨 다시 보낸 요청이 한도를 깎지 않고, 20번째 글의 재전송이 429로 보이지 않도록 조회 뒤에 쓴다.
                    rateLimitService.consume("post-create:member:$userId", CREATE_MEMBER_LIMIT, CREATE_MEMBER_WINDOW)
                    postService.createPost(userId, request, idempotencyKey = idempotencyKey)
                },
            )
        return ApiResponse(HttpStatus.CREATED.value(), "Post created", post)
    }

    @Operation(
        summary = "게시글 목록 조회",
        description = "category·search·filter·nickname·author 로 필터링하고 cursor·size 로 이어 읽는다. " +
            "nickname 은 닉네임에 그 글자가 든 회원(부분 일치, 앞 10개까지), author 는 닉네임이 대소문자만 빼고 똑같은 회원의 글이다. " +
            "둘 다 쉼표로 여러 개를 받고, 함께 보내면 어느 하나에라도 맞는 회원의 글을 모두 돌려준다. " +
            "첫 쪽은 cursor 없이 요청하고, 다음 쪽은 응답의 nextCursor 를 그대로 보낸다. nextCursor 가 null 이면 마지막 쪽이다. " +
            "인증 토큰을 보내면 본인의 좋아요·북마크 여부가 응답에 반영된다. size 는 최대 50 으로 잘린다. " +
            "filter=isLiked 는 최근 좋아요 10,000개 안에서 거르고, 좋아요가 더 있어 잘랐을 때만 likedFilterLimit 이 10000 이다(평소 null). " +
            "같은 IP의 검색이 몰리면 의미 검색을 건너뛰고 키워드 검색 결과만 돌려준다(에러 아님). " +
            "실패: 400 INVALID_INPUT(잘못된 cursor, 검색어 유무가 달라진 cursor), " +
            "401 NOT_LOGGED_IN(토큰 없이 filter 에 isMyPosts·isPrivate·isBookmarked·isLiked 를 보냄)",
    )
    @SecurityRequirements
    @GetMapping
    fun getAllPosts(
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false) filter: String?,
        @RequestParam(required = false) nickname: String?,
        @RequestParam(required = false) author: String?,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "10") size: Int,
        authentication: Authentication?,
        httpRequest: HttpServletRequest,
    ): ApiResponse<PostPageResponse> {
        val currentUserId = authentication.getUserId()
        val tryConsumeEmbedding = {
            rateLimitService.tryConsume(
                IPBucketKey.resolve("search-embed", ClientIPResolver.resolve(httpRequest)),
                SEARCH_EMBED_IP_LIMIT,
                SEARCH_EMBED_IP_WINDOW,
            )
        }
        val posts = postService.getPostsByCursor(category, search, filter, nickname, cursor, size, currentUserId, author, tryConsumeEmbedding)
        return ApiResponse(HttpStatus.OK.value(), "Posts retrieved", posts)
    }

    @Operation(
        summary = "게시글 상세 조회",
        description = "비공개 글을 작성자 본인이 아닌 사용자가 조회하면(비로그인 포함) 존재 자체를 " +
            "숨기기 위해 403 이 아니라 404 로 응답한다. 운영자가 숨긴 글은 글쓴이에게만 hiddenReason 과 함께 주고, 다른 사용자에게는 숨겼다고 밝히는 " +
            "code 로 404 를 준다. 조회수와 열람 기록은 바꾸지 않는다(POST /post/{id}/view). " +
            "실패: 404 POST_NOT_FOUND · 404 POST_HIDDEN(운영자가 숨긴 글) · 404 POST_HIDDEN_FOR_RIGHTS(권리 침해 요청으로 숨긴 글)",
    )
    @SecurityRequirements
    @GetMapping("/{id}")
    fun getPostById(
        @PathVariable id: UUID,
        authentication: Authentication?,
    ): ApiResponse<PostResponse> {
        val currentUserId = authentication.getUserId()
        val post = postService.getPostById(id, currentUserId)
        return ApiResponse(HttpStatus.OK.value(), "Post retrieved", post)
    }

    @Operation(
        summary = "게시글 조회 기록",
        description = "상세 화면이 뜰 때 FE가 한 번 부른다. 같은 회원(비로그인은 같은 IP)은 UTC 하루에 한 번만 조회수를 올리고, " +
            "로그인 상태면 최근 열람 시각은 매번 갱신한다. 응답의 viewCount는 이 판단 뒤의 조회수다. " +
            "볼 수 없는 글은 상세 조회와 같은 기준으로 404. 실패: 404 POST_NOT_FOUND · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글)",
    )
    @SecurityRequirements
    @PostMapping("/{id}/view")
    fun recordPostView(
        @PathVariable id: UUID,
        authentication: Authentication?,
        httpRequest: HttpServletRequest,
    ): ApiResponse<PostViewRecordResponse> {
        val record = postService.recordView(id, authentication.getUserId(), ClientIPResolver.resolve(httpRequest))
        return ApiResponse(HttpStatus.OK.value(), "Post view recorded", record)
    }

    @Operation(
        summary = "게시글 수정",
        description = "보낸 칸만 바꾼다. 없거나 null인 칸은 그대로 둔다. title에 빈 글자를 보내면 링크에서 제목을 다시 가져오고, " +
            "categoryIds에 빈 목록을 보내면 모두 지운다. " +
            "URL을 바꾸면 크롤링을 다시 하고(10분 안에 미리 본 URL이면 그 결과를 쓴다), title을 안 보냈으면 새 링크의 제목을 쓴다. " +
            "실패: 404 POST_NOT_FOUND(없거나 남의 비공개 글) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 남의 글, 글쓴이에게도 숨긴 데모 계정의 글) · 403 FORBIDDEN(남의 공개 글) · " +
            "400 INVALID_URL · 400 URL_UNRESOLVABLE · 400 URL_NOT_ALLOWED(URL을 바꾼 경우) · " +
            "429 RATE_LIMIT_EXCEEDED(URL을 바꾸거나 title을 비운 수정이 회원당 1시간 20번을 넘음)",
    )
    @PatchMapping("/{id}")
    fun updatePost(
        @PathVariable id: UUID,
        @RequestBody request: PostUpdateRequest,
        authentication: Authentication,
    ): ApiResponse<PostResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val post = postService.updatePost(id, userId, request)
        return ApiResponse(HttpStatus.OK.value(), "Post updated", post)
    }

    @Operation(
        summary = "게시글 공개 범위 변경",
        description = "isPrivate 만 바꾼다. 운영자가 숨긴 글은 전체 공개로 바꿔도 되돌릴 때까지 다른 사용자에게 보이지 않는다. " +
            "실패: 404 POST_NOT_FOUND(없거나 남의 비공개 글) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 남의 글, 글쓴이에게도 숨긴 데모 계정의 글) · 403 FORBIDDEN(남의 공개 글)",
    )
    @PatchMapping("/{id}/visibility")
    fun updateVisibility(
        @PathVariable id: UUID,
        @RequestBody request: PostVisibilityUpdateRequest,
        authentication: Authentication,
    ): ApiResponse<PostResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val post = postService.updatePostVisibility(id, userId, request)
        return ApiResponse(HttpStatus.OK.value(), "Post visibility updated", post)
    }

    @Operation(
        summary = "나만 보는 메모 저장",
        description = "이 글에 적은 내 메모를 통째로 바꾼다(멱등). 내 글이 아니어도 볼 수 있는 글이면 적을 수 있고, 적은 사람의 응답에만 실린다. " +
            "빈 글자를 보내면 지운다 — 지울 때는 글 공개 여부를 확인하지 않는다. data 는 {\"memo\": \"저장된 메모\"} 형태이고 지웠으면 null 이다. " +
            "실패: 404 POST_NOT_FOUND(없거나 볼 수 없는 글) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 글) · 400 INVALID_INPUT(200자 초과)",
    )
    @PutMapping("/{id}/memo")
    fun updateMemo(
        @PathVariable id: UUID,
        @RequestBody request: PostMemoUpdateRequest,
        authentication: Authentication,
    ): ApiResponse<PostMemoResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val memo = postMemoService.updateMemo(id, userId, request)
        return ApiResponse(HttpStatus.OK.value(), "Post memo updated", memo)
    }

    @Operation(
        summary = "게시글 삭제",
        description = "첨부 이미지 정리 후 삭제한다(댓글은 FK cascade). " +
            "실패: 404 POST_NOT_FOUND(없거나 남의 비공개 글) · 404 POST_HIDDEN·POST_HIDDEN_FOR_RIGHTS(운영자가 숨긴 남의 글, 글쓴이에게도 숨긴 데모 계정의 글) · 403 FORBIDDEN(남의 공개 글)",
    )
    @DeleteMapping("/{id}")
    fun deletePost(
        @PathVariable id: UUID,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        postService.deletePost(id, userId)
        return ApiResponse(HttpStatus.OK.value(), "Post deleted", Unit)
    }
}
