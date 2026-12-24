package com.example.linksphere.domain.feed

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@Tag(name = "관리자 - 봇 관리", description = "봇이 읽는 출처(블로그·유튜브 채널)와 봇의 관심사를 관리한다(관리자 전용)")
@RestController
@RequestMapping("/admin/feed")
class FeedAdminController(private val feedAdminService: FeedAdminService) {

    @Operation(
        summary = "봇과 출처 조회",
        description = "봇과 출처를 한 번에 모두 준다. 출처의 lastError 는 마지막 수집이 실패한 이유, lastErrorAt 은 그 시각이고 성공하면 둘 다 null 로 돌아간다. lastFetchedAt 은 마지막으로 성공한 시각이라 실패해도 남는다. createdAt 은 등록한 시각이라 출처를 고쳐도 그대로다. postCount 는 지워진 글을 뺀 수다. " +
            "실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님)",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_VIEW')")
    @GetMapping
    fun getFeed(): ApiResponse<FeedAdminResponse> = ApiResponse(HttpStatus.OK.value(), "봇과 출처 조회 성공", feedAdminService.getFeed())

    @Operation(
        summary = "출처 주소 확인",
        description = "피드 주소, 블로그 주소, 유튜브 채널 주소(/@이름, /channel/UC…)를 읽어 저장될 주소, 이름, 최근 글 제목(최대 5개)을 준다. 저장하지 않는다. 실패: " +
            "403 ACCESS_DENIED · 400 FEED_UNREACHABLE(접속하지 못했거나 오류로 답함) · 400 FEED_NOT_DETECTED(피드나 채널을 찾지 못함) · " +
            "400 FEED_EMPTY(글이 없거나, 최근 영상 가운데 3분을 넘는 것이 없음) · 400 INVALID_URL · 400 URL_UNRESOLVABLE · 400 URL_NOT_ALLOWED(내부망 주소) · 400 INVALID_INPUT",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @PostMapping("/source/check")
    fun checkSource(@Valid @RequestBody request: FeedSourceCheckRequest): ApiResponse<FeedSourceCheckResponse> = ApiResponse(HttpStatus.OK.value(), "출처 주소 확인 성공", feedAdminService.checkSource(request.url))

    @Operation(
        summary = "출처 추가",
        description = "주소를 다시 확인한 뒤 찾은 주소로 저장한다. 켜진 채로 더해지고 다음 수집부터 읽는다. 실패: 주소 확인의 실패 이유 전부 · " +
            "400 INVALID_INPUT(이름이 비었거나 100자를 넘음, 없는 봇) · 409 DUPLICATE_FEED_SOURCE(이미 있는 주소)",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @PostMapping("/source")
    @ResponseStatus(HttpStatus.CREATED)
    fun createSource(
        @Valid @RequestBody request: FeedSourceSaveRequest,
        authentication: Authentication,
    ): ApiResponse<FeedSourceCreateResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.CREATED.value(), "출처 추가 성공", feedAdminService.createSource(userId, request))
    }

    @Operation(
        summary = "출처 수정",
        description = "이름, 주소, 봇을 고친다. 주소가 그대로면 사이트를 읽지 않는다. 주소가 바뀌면 다시 확인하고 lastFetchedAt·lastError·lastErrorAt 을 비운다. 이미 올린 글의 작성자는 " +
            "바뀌지 않는다. 실패: 404 FEED_SOURCE_NOT_FOUND · 그 밖은 출처 추가와 같다",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @PutMapping("/source/{id}")
    fun updateSource(
        @PathVariable id: UUID,
        @Valid @RequestBody request: FeedSourceSaveRequest,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        feedAdminService.updateSource(userId, id, request)
        return ApiResponse(HttpStatus.OK.value(), "출처 수정 성공", Unit)
    }

    @Operation(
        summary = "출처 켜고 끄기",
        description = "꺼진 출처는 수집이 읽지 않는다. 이미 그 상태여도 200 이다(멱등). 실패: 403 ACCESS_DENIED · 404 FEED_SOURCE_NOT_FOUND",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @PutMapping("/source/{id}/enabled")
    fun putSourceEnabled(
        @PathVariable id: UUID,
        @RequestBody request: FeedSourceEnabledRequest,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        feedAdminService.setSourceEnabled(userId, id, request.enabled)
        return ApiResponse(HttpStatus.OK.value(), "출처 상태 변경 성공", Unit)
    }

    @Operation(
        summary = "출처 삭제",
        description = "올린 글은 남고, 이미 올린 글을 다시 올리지 않는 기록도 남는다. 실패: 403 ACCESS_DENIED · 404 FEED_SOURCE_NOT_FOUND",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @DeleteMapping("/source/{id}")
    fun deleteSource(@PathVariable id: UUID, authentication: Authentication): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        feedAdminService.deleteSource(userId, id)
        return ApiResponse(HttpStatus.OK.value(), "출처 삭제 성공", Unit)
    }

    @Operation(
        summary = "봇의 관심사 수정",
        description = "AI 가 이 문장을 보고 봇마다 올릴 글을 고른다. 앞뒤 공백을 떼고 1~300자다. 실패: 403 ACCESS_DENIED · 400 INVALID_INPUT(비었거나 300자를 넘음, 없는 봇)",
    )
    @PreAuthorize("hasAuthority('ADMIN_FEED_MANAGE')")
    @PutMapping("/bot/{botId}/topic")
    fun updateBotTopic(
        @PathVariable botId: UUID,
        @RequestBody request: FeedBotTopicRequest,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        feedAdminService.updateBotTopic(userId, botId, request.topic)
        return ApiResponse(HttpStatus.OK.value(), "관심사 수정 성공", Unit)
    }
}
