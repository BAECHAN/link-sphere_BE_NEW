package com.example.linksphere.domain.post

import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.common.LikePattern
import com.example.linksphere.global.common.Paging
import com.example.linksphere.global.exception.InvalidInputException
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

// 이보다 뒤쪽은 어차피 비어 있다. offset이 Int를 넘으면 Spring Data가 예외를 던진다
private const val MAX_PAGE = 1_000_000

// 글 주소(https://…/post/<id>)만 넣은 검색어
private val POST_ADDRESS = Regex("""\S*/post/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})(?:[/?#]\S*)?""", RegexOption.IGNORE_CASE)

/** 관리자가 글마다 AI 분석이 어떻게 됐는지 보고 글을 찾는다. 권한은 PostAdminController의 @PreAuthorize가 본다. */
@Service
@Transactional(readOnly = true)
class PostAdminService(
    private val postRepository: PostRepository,
    private val memberService: MemberService,
    private val postAIAnalysisLogService: PostAIAnalysisLogService,
) {

    /**
     * [sort] 순서로 준다. [statuses]가 비면 모든 상태인데, [query]가 없을 때는 올릴 때 요약된 글을 뺀다. [page]는 1부터다.
     *
     * [openedAt]은 이 목록을 처음 연 시각(첫 응답의 값)이다. 그 뒤에 다시 맡긴 글은 [statuses]에서 벗어나도 남긴다 - 빠지면 뒤쪽 글이
     * 당겨져 다음 쪽에서 그만큼을 건너뛴다. [query]가 있으면 찾는 데는 쓰지 않고 - 화면은 검색할 때 상태로 거르지 않아 맡긴 글이 빠지지 않는다 -
     * 분석순으로 줄 세울 때만 쓴다.
     */
    fun getPosts(
        viewerId: UUID,
        statuses: List<PostAdminStatus>,
        query: String?,
        page: Int,
        size: Int,
        openedAt: Instant? = null,
        sort: PostAdminSort = PostAdminSort.LATEST,
    ): PostAdminPageResponse {
        val listOpenedAt = openedAt ?: Instant.now()
        val stalledBefore = getStalledBefore()
        val pageable = PageRequest.of(page.coerceIn(1, MAX_PAGE) - 1, Paging.coerceSize(size))
        val keyword = query?.trim().orEmpty()

        val rows =
            if (keyword.isEmpty()) {
                val shown = statuses.ifEmpty { PostAdminStatus.entries - PostAdminStatus.SUMMARIZED_ON_UPLOAD }
                postRepository.findAdminRows(shown.map { it.name }, listOpenedAt, stalledBefore, sort.name, pageable)
            } else {
                postRepository.searchAdminRows(
                    statuses = statuses.ifEmpty { PostAdminStatus.entries }.map { it.name },
                    stalledBefore = stalledBefore,
                    viewerId = viewerId,
                    postId = POST_ADDRESS.matchEntire(keyword)?.let { UUID.fromString(it.groupValues[1]) },
                    pattern = LikePattern.contains(keyword.lowercase()),
                    authorIds = memberService.findIdsByNicknameContaining(keyword),
                    openedAt = listOpenedAt,
                    sort = sort.name,
                    pageable = pageable,
                )
            }

        return toPageResponse(rows.content, rows.totalElements, viewerId, stalledBefore, listOpenedAt)
    }

    /** 상태와 상관없이 그 글들만 준다. 화면이 맡긴 글의 결과를 확인할 때 쓴다. 지워진 글은 빠진다. */
    fun getPostsByIds(viewerId: UUID, ids: List<UUID>): PostAdminPageResponse {
        if (ids.size > Paging.MAX_PAGE_SIZE) {
            throw InvalidInputException("ids must be at most ${Paging.MAX_PAGE_SIZE}")
        }

        val stalledBefore = getStalledBefore()
        val rows = postRepository.findAdminRowsByIds(ids, stalledBefore)

        return toPageResponse(rows, rows.size.toLong(), viewerId, stalledBefore, Instant.now())
    }

    private fun getStalledBefore(): Instant = Instant.now().minus(PostAIAdminService.STALLED_AFTER)

    private fun toPageResponse(
        rows: List<PostAdminRow>,
        totalCount: Long,
        viewerId: UUID,
        stalledBefore: Instant,
        openedAt: Instant,
    ): PostAdminPageResponse {
        val profiles = memberService.findProfiles(rows.filter { it.isVisibleTo(viewerId) }.map { it.userId })
        val analysisLogs = postAIAnalysisLogService.findByPostIds(rows.map { it.id }, stalledBefore)

        return PostAdminPageResponse(
            content = rows.map { toResponse(it, viewerId, profiles[it.userId]?.nickname, analysisLogs[it.id].orEmpty()) },
            totalCount = totalCount,
            counts = countStatuses(stalledBefore),
            openedAt = openedAt,
        )
    }

    // 다른 회원의 비공개 글은 제목, 링크, 닉네임을 응답에 싣지 않는다(사용자 결정) - 다시 맡기는 데 필요 없다
    private fun toResponse(row: PostAdminRow, viewerId: UUID, nickname: String?, analysisLogs: List<PostAIAnalysisLogResponse>): PostAdminResponse {
        val visible = row.isVisibleTo(viewerId)

        return PostAdminResponse(
            id = row.id,
            title = row.title.takeIf { visible },
            url = row.url.takeIf { visible },
            nickname = nickname.takeIf { visible },
            isPrivate = row.privatePost,
            hiddenReason = row.hiddenReason,
            status = row.status,
            reason = row.reason,
            contentLength = row.contentLength,
            hasSummary = row.hasSummary,
            createdAt = row.createdAt,
            requestedAt = row.requestedAt,
            analysisLogs = analysisLogs,
        )
    }

    private fun PostAdminRow.isVisibleTo(viewerId: UUID): Boolean = !privatePost || userId == viewerId

    private fun countStatuses(stalledBefore: Instant): PostAdminStatusCounts {
        val counts = postRepository.countAdminStatuses(stalledBefore).associate { it.status to it.count }

        return PostAdminStatusCounts(
            failed = counts[PostAdminStatus.FAILED] ?: 0,
            summaryMissing = counts[PostAdminStatus.SUMMARY_MISSING] ?: 0,
            notAnalyzed = counts[PostAdminStatus.NOT_ANALYZED] ?: 0,
            unreachable = counts[PostAdminStatus.UNREACHABLE] ?: 0,
            stalled = counts[PostAdminStatus.STALLED] ?: 0,
            processing = counts[PostAdminStatus.PROCESSING] ?: 0,
            insufficientContent = counts[PostAdminStatus.INSUFFICIENT_CONTENT] ?: 0,
            completed = counts[PostAdminStatus.COMPLETED] ?: 0,
        )
    }
}
