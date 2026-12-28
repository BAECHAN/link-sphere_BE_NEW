package com.example.linksphere.domain.post

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Tag(name = "관리자 - 글 관리", description = "글마다 AI 분석이 어떻게 됐는지 보고 글을 찾는다(관리자 전용)")
@RestController
@RequestMapping("/admin/post")
class PostAdminController(private val postAdminService: PostAdminService) {

    @Operation(
        summary = "글 목록 조회",
        description = "page(1부터)·size(최대 50)로 읽는다. sort 는 LATEST(기본, 올린 날 최신순) · OLDEST(올린 날 오래된순) · ANALYSIS_LATEST(마지막 분석 최신순) · " +
            "ANALYSIS_OLDEST(마지막 분석 오래된순)이고, 분석한 시각이 없는 글은 분석순에서 늘 맨 뒤다. status 를 여러 개 주면 그 상태들만 준다. status 와 query 가 모두 없으면 올릴 때 요약된 " +
            "글(SUMMARIZED_ON_UPLOAD)을 뺀다. query 는 글 주소, 제목, 원문 링크, 닉네임으로 찾는다. ids(최대 50개)를 주면 다른 조건과 상관없이 그 글들만 준다. " +
            "다른 쪽을 읽을 때 응답의 openedAt 을 그대로 보내면, 그 뒤에 다시 맡긴 글은 상태가 바뀌어도 목록에 남아 쪽이 밀리지 않는다. 분석순에서는 그 글들이 맨 앞에 온다. query 와 함께 주면 분석순의 순서에만 쓴다. " +
            "counts 는 조건과 상관없는 상태별 전체 수다. analysisLogs 는 그 글을 분석할 때마다의 기록이고 최신부터다. 다른 회원의 비공개 글은 글 주소로만 찾아지고 title·url·nickname 이 null 이다. " +
            "hiddenReason 은 운영자가 숨긴 이유이고 숨기지 않은 글은 null 이다. " +
            "실패: 403 ACCESS_DENIED(관리자 사이트의 관리자 로그인이 아님) · 400 INVALID_INPUT(ids 가 50개를 넘음) · 400 INVALID_PATH_VARIABLE(모르는 status·sort 나 잘못된 형식)",
    )
    @PreAuthorize("hasAuthority('ADMIN_POST_VIEW')")
    @GetMapping
    fun getPosts(
        @RequestParam(required = false) status: List<PostAdminStatus>?,
        @RequestParam(required = false) query: String?,
        @RequestParam(required = false) ids: List<UUID>?,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
        @RequestParam(required = false) openedAt: Instant?,
        @RequestParam(defaultValue = "LATEST") sort: PostAdminSort,
        authentication: Authentication,
    ): ApiResponse<PostAdminPageResponse> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        val posts =
            if (ids.isNullOrEmpty()) {
                postAdminService.getPosts(userId, status.orEmpty(), query, page, size, openedAt, sort)
            } else {
                postAdminService.getPostsByIds(userId, ids)
            }

        return ApiResponse(HttpStatus.OK.value(), "글 목록 조회 성공", posts)
    }
}
