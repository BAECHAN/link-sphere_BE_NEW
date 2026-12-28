package com.example.linksphere.domain.post

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.exception.InvalidInputException
import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

// 글 관리 화면의 상태 나누기, 쪽 번호, 검색을 실제 Postgres로 본다. 다른 테스트가 남긴 글이 있을 수 있어 이 테스트가 만든 글만 골라 비교한다.
@PostgresIntegrationTest
// PostAIAdminIntegrationTest와 같은 목록이라 Spring 환경 하나를 함께 쓴다
@Import(PostAIAdminService::class, PostAIAnalysisLogService::class, AdminActionService::class, PostAdminService::class, MemberService::class)
class PostAdminIntegrationTest {

    @Autowired private lateinit var postAdminService: PostAdminService

    @Autowired private lateinit var postAIAdminService: PostAIAdminService

    @Autowired private lateinit var jdbc: JdbcTemplate

    private val admin = UUID.randomUUID()
    private val other = UUID.randomUUID()

    // 검색어에 다른 테스트의 글이 걸리지 않게 테스트마다 다른 글자를 쓴다
    private val tag = UUID.randomUUID().toString().take(8)
    private val now = Instant.now()

    @BeforeEach
    fun seed() {
        insertMember(admin, "관리자$tag")
        insertMember(other, "작성자$tag")
    }

    @Test
    fun `저장된 값으로 상태를 나누고, 목록과 상태별 수와 다시 맡기기가 서로 맞는다`() {
        val before = countsByStatus()
        val expected =
            mapOf(
                insertPost("FAILED", reason = "AI_REFUSED") to PostAdminStatus.FAILED,
                insertPost("FAILED", summary = "예전 요약", retried = true) to PostAdminStatus.FAILED,
                insertPost("COMPLETED") to PostAdminStatus.SUMMARY_MISSING,
                insertPost("COMPLETED", summary = "  ") to PostAdminStatus.SUMMARY_MISSING,
                insertPost("NONE") to PostAdminStatus.NOT_ANALYZED,
                insertPost("NONE", reason = "CONTENT_TOO_SHORT") to PostAdminStatus.NOT_ANALYZED,
                insertPost("NONE", retried = true, reason = "SITE_BLOCKED") to PostAdminStatus.UNREACHABLE,
                insertPost("NONE", retried = true) to PostAdminStatus.UNREACHABLE,
                insertPost("NONE", retried = true, summary = "예전 요약", reason = "SITE_TIMEOUT") to PostAdminStatus.UNREACHABLE,
                insertPost("PENDING", createdAgo = Duration.ofHours(2)) to PostAdminStatus.STALLED,
                insertPost("PENDING", retried = true, createdAgo = Duration.ofDays(9), requestedAgo = Duration.ofMinutes(61)) to PostAdminStatus.STALLED,
                insertPost("PENDING", retried = true, createdAgo = Duration.ofDays(9), requestedAgo = Duration.ofMinutes(59)) to PostAdminStatus.PROCESSING,
                insertPost("NONE", retried = true, reason = "CONTENT_TOO_SHORT", contentLength = 26) to PostAdminStatus.INSUFFICIENT_CONTENT,
                insertPost("NONE", retried = true, summary = "예전 요약", reason = "CONTENT_TOO_SHORT") to PostAdminStatus.INSUFFICIENT_CONTENT,
                insertPost("COMPLETED", retried = true, reason = "SUMMARY_EMPTY") to PostAdminStatus.INSUFFICIENT_CONTENT,
                insertPost("COMPLETED", retried = true, summary = "요약") to PostAdminStatus.COMPLETED,
                insertPost("COMPLETED", retried = true, summary = "예전 요약", reason = "SUMMARY_EMPTY") to PostAdminStatus.COMPLETED,
                insertPost("COMPLETED", summary = "요약") to PostAdminStatus.SUMMARIZED_ON_UPLOAD,
            )

        // 걸러 본 목록마다 그 상태의 글만 나온다
        PostAdminStatus.entries.forEach { status ->
            val listed = readAll(status).filter { it.id in expected }
            assertEquals(expected.filterValues { it == status }.keys, listed.map { it.id }.toSet(), "$status")
            assertEquals(setOf(status), listed.map { it.status }.toSet(), "$status")
        }

        // 고르지 않으면 올릴 때 요약된 글만 빠진다
        assertEquals(
            expected.filterValues { it != PostAdminStatus.SUMMARIZED_ON_UPLOAD }.keys,
            readAll().map { it.id }.filter { it in expected }.toSet(),
        )

        val added = expected.values.groupingBy { it }.eachCount()
        countsByStatus().forEach { (status, count) -> assertEquals(before.getValue(status) + (added[status] ?: 0), count, "$status") }
        // 상태를 골라도 상태별 수는 전체를 센다
        assertEquals(countsByStatus(), countsByStatus(listOf(PostAdminStatus.FAILED)))

        // 다시 맡겨지는 글은 화면이 "돌릴 수 있음"으로 보여 준 글과 같다
        val requested = expected.keys.chunked(PostAIAdminService.MAX_RETRY).flatMap { postAIAdminService.retry(admin, it).requestedIds }
        assertEquals(expected.filterValues { it.retryable }.keys, requested.toSet())
    }

    // 목록의 상태는 JPQL 식이, 기록의 상태는 PostAIAnalysisLogService가 정한다. 규칙이 갈라지면 같은 분석이 두 가지로 보인다
    @Test
    fun `맨 위 기록의 상태는 목록의 상태와 같다`() {
        val hour = Duration.ofHours(1)
        val posts =
            listOf(false, true).flatMap { retried ->
                AIStatusReason.entries.map { insertLoggedPost("NONE", retried, reason = it.name) } +
                    insertLoggedPost("NONE", retried) +
                    insertLoggedPost("FAILED", retried, reason = "AI_REFUSED") +
                    insertLoggedPost("COMPLETED", retried, reason = "SUMMARY_EMPTY") +
                    insertLoggedPost("PENDING", retried, requestedAgo = hour.minusMinutes(1)) +
                    insertLoggedPost("PENDING", retried, requestedAgo = hour.plusMinutes(1))
            } + insertLoggedPost("COMPLETED", retried = true, summary = "요약")
        val uploaded = insertLoggedPost("COMPLETED", retried = false, summary = "요약")

        val rows = posts.chunked(50).flatMap { postAdminService.getPostsByIds(admin, it).content }

        assertEquals(posts.size, rows.size)
        // 올릴 때 요약된 글과 예전 요약이 남은 글을 뺀 모든 상태를 지난다
        assertEquals(PostAdminStatus.entries.toSet() - PostAdminStatus.SUMMARIZED_ON_UPLOAD, rows.map { it.status }.toSet())
        rows.forEach { assertEquals(it.status, it.analysisLogs.single().status, "${it.status} ${it.reason}") }
        // 올릴 때 요약된 글은 목록만 따로 부른다 - 기록에는 무엇 때문에 분석했는지가 함께 있다
        val uploadedRow = postAdminService.getPostsByIds(admin, listOf(uploaded)).content.single()
        assertEquals(PostAdminStatus.SUMMARIZED_ON_UPLOAD to PostAdminStatus.COMPLETED, uploadedRow.status to uploadedRow.analysisLogs.single().status)
    }

    @Test
    fun `글마다 자기 기록만 최신부터 싣고, 목록과 검색에도 싣는다`() {
        val post = insertPost("FAILED", title = "기록 $tag")
        val another = insertPost("FAILED", title = "기록 $tag")
        val without = insertPost("FAILED", title = "기록 $tag")
        insertLog(post, "FAILED", "UPLOAD", requestedAgo = Duration.ofDays(3))
        insertLog(post, "FAILED", "ADMIN", requestedAgo = Duration.ofDays(1))
        insertLog(post, "PENDING", "EDIT", requestedAgo = Duration.ofDays(2))
        insertLog(another, "COMPLETED", "EDIT")

        val expected =
            mapOf(
                post to listOf(PostAIAnalysisTrigger.ADMIN, PostAIAnalysisTrigger.EDIT, PostAIAnalysisTrigger.UPLOAD),
                another to listOf(PostAIAnalysisTrigger.EDIT),
                without to emptyList(),
            )
        val lists =
            listOf(
                postAdminService.getPosts(admin, emptyList(), "기록 $tag", 1, 10).content,
                postAdminService.getPostsByIds(admin, listOf(post, another, without)).content,
                readAll(PostAdminStatus.FAILED).filter { it.id in expected },
            )

        lists.forEach { rows -> assertEquals(expected, rows.associate { row -> row.id to row.analysisLogs.map { it.trigger } }) }
    }

    @Test
    fun `다시 맡기면 지난 이유를 지우고 처리 중으로 바뀐다`() {
        val post = insertPost("NONE", retried = false, reason = "CONTENT_TOO_SHORT", contentLength = 26)

        postAIAdminService.retry(admin, listOf(post))

        val row = postAdminService.getPostsByIds(admin, listOf(post)).content.single()
        assertEquals(PostAdminStatus.PROCESSING, row.status)
        assertNull(row.reason)
        assertNull(row.contentLength)
        assertEquals(true, jdbc.queryForObject("SELECT ai_retried FROM posts WHERE id = ?", Boolean::class.java, post))
    }

    @Test
    fun `이유와 글자 수, 요약이 있는지, 닉네임을 싣는다`() {
        val short = insertPost("NONE", owner = other, retried = true, reason = "CONTENT_TOO_SHORT", contentLength = 26)
        val failed = insertPost("FAILED", summary = "예전 요약", reason = "AI_QUOTA_EXCEEDED")

        val rows = postAdminService.getPostsByIds(admin, listOf(short, failed)).content.associateBy { it.id }

        assertEquals(AIStatusReason.CONTENT_TOO_SHORT, rows.getValue(short).reason)
        assertEquals(26, rows.getValue(short).contentLength)
        assertEquals(false, rows.getValue(short).hasSummary)
        assertEquals("작성자$tag", rows.getValue(short).nickname)
        assertEquals(AIStatusReason.AI_QUOTA_EXCEEDED, rows.getValue(failed).reason)
        assertEquals(true, rows.getValue(failed).hasSummary)
    }

    @Test
    fun `쪽 번호로 최신 글부터 나누어 읽고, 없는 쪽이면 빈 목록과 전체 수를 준다`() {
        val sameTime = Duration.ofMinutes(5)
        val older = List(4) { insertPost("FAILED", title = "쪽 $tag", createdAgo = sameTime) }
        val newest = insertPost("FAILED", title = "쪽 $tag", createdAgo = Duration.ofMinutes(1))

        val pages = (1..4).map { postAdminService.getPosts(admin, emptyList(), "쪽 $tag", it, 2) }

        assertEquals(listOf(2, 2, 1, 0), pages.map { it.content.size })
        assertEquals(listOf(5L, 5L, 5L, 5L), pages.map { it.totalCount })
        assertEquals(newest, pages.first().content.first().id)
        assertEquals((older + newest).toSet(), pages.flatMap { it.content }.map { it.id }.toSet())

        // 0 이하는 첫 쪽으로 보고, 터무니없이 큰 쪽도 오류가 아니라 빈 목록이다
        assertEquals(newest, postAdminService.getPosts(admin, emptyList(), "쪽 $tag", 0, 2).content.first().id)
        assertEquals(emptyList<PostAdminResponse>(), postAdminService.getPosts(admin, emptyList(), "쪽 $tag", Int.MAX_VALUE, 50).content)
        assertEquals(emptyList<PostAdminResponse>(), postAdminService.getPosts(admin, emptyList(), null, Int.MAX_VALUE, 50).content)
    }

    @Test
    fun `목록을 연 뒤에 다시 맡긴 글은 다른 쪽을 읽어도 남아 글을 건너뛰지 않는다`() {
        val statuses = listOf(PostAdminStatus.FAILED)
        val others = postAdminService.getPosts(admin, statuses, null, 1, 1).totalCount
        // 다른 테스트의 글보다 앞에 오게 앞날에 올린 글로 만든다
        val posts = List(25) { insertPost("FAILED", createdAgo = Duration.ofMinutes(it.toLong()).minusDays(1)) }

        val first = postAdminService.getPosts(admin, statuses, null, 1, 10)
        assertEquals(posts.take(10), first.content.map { it.id })
        assertEquals(posts.take(10).toSet(), postAIAdminService.retry(admin, posts.take(10)).requestedIds.toSet())

        val second = postAdminService.getPosts(admin, statuses, null, 2, 10, first.openedAt)
        assertEquals(posts.subList(10, 20), second.content.map { it.id })
        assertEquals(others + 25, second.totalCount)
        assertEquals(first.openedAt, second.openedAt)
        // 상태별 수는 남겨 둔 글과 상관없이 지금 상태를 센다
        assertEquals(first.counts.failed - 10, second.counts.failed)
        assertEquals(first.counts.processing + 10, second.counts.processing)

        // 앞쪽으로 돌아가면 맡긴 글이 지금 상태로 보인다
        val firstAgain = postAdminService.getPosts(admin, statuses, null, 1, 10, first.openedAt)
        assertEquals(posts.take(10), firstAgain.content.map { it.id })
        assertEquals(setOf(PostAdminStatus.PROCESSING), firstAgain.content.map { it.status }.toSet())

        // 목록을 새로 열면 빠진다
        val reopened = postAdminService.getPosts(admin, statuses, null, 1, 10)
        assertEquals(posts.subList(10, 20), reopened.content.map { it.id })
        assertEquals(others + 15, reopened.totalCount)
    }

    @Test
    fun `목록을 열기 전에 다시 맡긴 글과 회원이 새로 분석하게 한 글은 남기지 않는다`() {
        val openedAt = now.minus(Duration.ofMinutes(10))
        val before = insertPost("COMPLETED", summary = "요약", retried = true, requestedAgo = Duration.ofMinutes(11))
        val after = insertPost("COMPLETED", summary = "요약", retried = true, requestedAgo = Duration.ofMinutes(9))
        val byMember = insertPost("COMPLETED", summary = "요약", requestedAgo = Duration.ofMinutes(9))

        val listed = generateSequence(1) { it + 1 }
            .map { postAdminService.getPosts(admin, listOf(PostAdminStatus.FAILED), null, it, 50, openedAt).content }
            .takeWhile { it.isNotEmpty() }
            .flatten()
            .map { it.id }
            .toList()

        assertEquals(listOf(after), listed.filter { it in setOf(before, after, byMember) })
    }

    @Test
    fun `올린 날이나 마지막 분석으로 줄 세우고, 분석한 시각이 없는 글은 어느 방향이든 맨 뒤에 둔다`() {
        val title = "정렬 $tag"
        val hours = { it: Long -> Duration.ofHours(it) }
        val a = insertPost("FAILED", title = title, createdAgo = hours(1), requestedAgo = hours(3))
        val b = insertPost("FAILED", title = title, createdAgo = hours(2))
        val c = insertPost("FAILED", title = title, createdAgo = hours(5), requestedAgo = hours(1))
        val d = insertPost("FAILED", title = title, createdAgo = hours(4), requestedAgo = hours(2))
        val e = insertPost("FAILED", title = title, createdAgo = hours(6))
        val expected =
            mapOf(
                PostAdminSort.LATEST to listOf(a, b, d, c, e),
                PostAdminSort.OLDEST to listOf(e, c, d, b, a),
                PostAdminSort.ANALYSIS_LATEST to listOf(c, d, a, b, e),
                PostAdminSort.ANALYSIS_OLDEST to listOf(a, d, c, b, e),
            )

        // 검색과 상태로 거른 목록이 같은 순서이고, 쪽을 나눠도 겹치거나 빠지지 않는다
        assertEquals(expected, PostAdminSort.entries.associateWith { sort -> readSorted(sort, query = title).map { it.id } })
        assertEquals(
            expected,
            PostAdminSort.entries.associateWith { sort ->
                readSorted(sort, listOf(PostAdminStatus.FAILED), size = 50).map { it.id }.filter { it in expected.getValue(sort) }
            },
        )
        // 고르지 않으면 올린 날 최신순이다
        assertEquals(expected.getValue(PostAdminSort.LATEST), search(title))
    }

    @ParameterizedTest
    @EnumSource(PostAdminSort::class)
    fun `어떤 정렬이든 한 쪽을 모두 다시 맡긴 뒤 다음 쪽을 읽으면 이어지는 글이 나온다`(sort: PostAdminSort) {
        // 다른 테스트의 글보다 앞에 오게 정렬 방향의 끝에 놓는다
        val far = Duration.ofDays(if (sort == PostAdminSort.OLDEST || sort == PostAdminSort.ANALYSIS_OLDEST) 1000 else -1000)
        repeat(6) { insertPost("FAILED", title = "이어 읽기 $tag", createdAgo = far.plusMinutes(it.toLong()), requestedAgo = far.plusMinutes(it.toLong())) }

        listOf(null, "이어 읽기 $tag").forEach { query ->
            val read = { page: Int, openedAt: Instant? ->
                postAdminService.getPosts(admin, listOf(PostAdminStatus.FAILED).takeIf { query == null }.orEmpty(), query, page, 2, openedAt, sort)
            }
            val opened = read(1, null)
            val before = (1..3).map { page -> read(page, opened.openedAt).content.map { it.id } }

            assertEquals(before[0].toSet(), postAIAdminService.retry(admin, before[0]).requestedIds.toSet())
            assertEquals(before[1], read(2, opened.openedAt).content.map { it.id }, "$query")
            assertEquals(before[1].toSet(), postAIAdminService.retry(admin, before[1]).requestedIds.toSet())
            assertEquals(before[2], read(3, opened.openedAt).content.map { it.id }, "$query")
            // 맡긴 글은 앞쪽에 남는다
            assertEquals((before[0] + before[1]).toSet(), (1..2).flatMap { read(it, opened.openedAt).content }.map { it.id }.toSet(), "$query")

            jdbc.update("UPDATE posts SET ai_status = 'FAILED', ai_retried = false, ai_requested_at = created_at WHERE title = ?", "이어 읽기 $tag")
        }
    }

    @Test
    fun `글 주소, 제목, 원문 링크, 닉네임으로 찾고 올릴 때 요약된 글도 나온다`() {
        val post = insertPost("COMPLETED", owner = other, title = "React 이야기 $tag", url = "https://example.com/Path-$tag?a=1", summary = "요약")
        insertPost("FAILED", title = "다른 글")

        val queries =
            listOf(
                "https://linksphere.click/post/$post",
                "https://linksphere.click/post/$post?from=feed#comment-1",
                "linksphere.click/post/$post",
                " https://linksphere.click/post/${post.toString().uppercase()} ",
                "react 이야기 $tag",
                "https://example.com/path-$tag?a=1",
                "작성자$tag",
            )

        queries.forEach { assertEquals(listOf(post), search(it), it) }
        assertEquals(emptyList<UUID>(), search("https://linksphere.click/post/${UUID.randomUUID()}"))
        assertEquals(emptyList<UUID>(), search(post.toString()))
        // 상태를 함께 주면 그 안에서 찾는다
        assertEquals(emptyList<UUID>(), postAdminService.getPosts(admin, listOf(PostAdminStatus.FAILED), "작성자$tag", 1, 10).content.map { it.id })
    }

    @Test
    fun `검색어의 퍼센트와 밑줄과 느낌표는 글자 그대로 찾는다`() {
        val percent = insertPost("FAILED", title = "$tag 100% 할인")
        val underscore = insertPost("FAILED", title = "$tag snake_case!")
        insertPost("FAILED", title = "$tag 100점 snakeXcase")

        assertEquals(listOf(percent), search("$tag 100%"))
        assertEquals(listOf(underscore), search("$tag snake_case!"))
        assertEquals(emptyList<UUID>(), search("$tag%할인"))
    }

    @Test
    fun `다른 회원의 비공개 글은 글 주소로만 찾아지고 제목, 링크, 닉네임을 싣지 않는다`() {
        val hidden = insertPost("FAILED", owner = other, isPrivate = true, title = "비밀 $tag", url = "https://secret.example.com/$tag")
        insertLog(hidden, "FAILED", "UPLOAD")
        jdbc.update("UPDATE posts SET hidden_reason = 'SPAM' WHERE id = ?", hidden)
        val mine = insertPost("FAILED", isPrivate = true, title = "내 비밀 $tag", url = "https://mine.example.com/$tag")
        val public = insertPost("FAILED", owner = other, title = "공개 $tag", url = "https://public.example.com/$tag")

        listOf("비밀 $tag", "secret.example.com/$tag", "작성자$tag").forEach { query ->
            assertEquals(false, hidden in search(query), query)
        }
        assertEquals(listOf(mine), search("비밀 $tag"))

        val found = postAdminService.getPosts(admin, emptyList(), "https://linksphere.click/post/$hidden", 1, 10).content.single()
        val listed = readAll(PostAdminStatus.FAILED).single { it.id == hidden }
        val refreshed = postAdminService.getPostsByIds(admin, listOf(hidden)).content.single()
        listOf(found, listed, refreshed).forEach {
            assertEquals(hidden, it.id)
            assertEquals(true, it.isPrivate)
            assertNull(it.title)
            assertNull(it.url)
            assertNull(it.nickname)
            // 기록은 결과와 시각만 있어 가리지 않는다(사용자 결정)
            assertEquals(listOf(PostAdminStatus.FAILED), it.analysisLogs.map { log -> log.status })
            // 숨긴 뒤 비공개로 바뀐 글도 되돌릴 수 있게 숨긴 이유는 가리지 않는다
            assertEquals(HideReason.SPAM, it.hiddenReason)
        }

        val own = postAdminService.getPostsByIds(admin, listOf(mine)).content.single()
        assertEquals("내 비밀 $tag", own.title)
        assertEquals("https://mine.example.com/$tag", own.url)
        assertEquals("관리자$tag", own.nickname)

        val othersPublic = postAdminService.getPostsByIds(admin, listOf(public)).content.single()
        assertEquals("공개 $tag", othersPublic.title)
        assertEquals("https://public.example.com/$tag", othersPublic.url)
        assertEquals("작성자$tag", othersPublic.nickname)
    }

    @Test
    fun `ids를 주면 상태와 상관없이 그 글들만 주고, 50개를 넘으면 거절한다`() {
        val posts = listOf(insertPost("COMPLETED", summary = "요약"), insertPost("PENDING"), insertPost("FAILED"))

        val page = postAdminService.getPostsByIds(admin, posts + UUID.randomUUID())

        assertEquals(posts.toSet(), page.content.map { it.id }.toSet())
        assertEquals(3, page.totalCount)
        assertThrows(InvalidInputException::class.java) { postAdminService.getPostsByIds(admin, List(51) { UUID.randomUUID() }) }
    }

    private fun search(query: String): List<UUID> = postAdminService.getPosts(admin, emptyList(), query, 1, 50).content.map { it.id }

    private fun readSorted(sort: PostAdminSort, statuses: List<PostAdminStatus> = emptyList(), query: String? = null, size: Int = 2): List<PostAdminResponse> = generateSequence(1) { it + 1 }
        .map { postAdminService.getPosts(admin, statuses, query, it, size, sort = sort).content }
        .takeWhile { it.isNotEmpty() }
        .flatten()
        .toList()

    private fun readAll(status: PostAdminStatus? = null): List<PostAdminResponse> = generateSequence(1) { it + 1 }
        .map { postAdminService.getPosts(admin, listOfNotNull(status), null, it, 50).content }
        .takeWhile { it.isNotEmpty() }
        .flatten()
        .toList()

    private fun countsByStatus(statuses: List<PostAdminStatus> = emptyList()): Map<PostAdminStatus, Long> = postAdminService.getPosts(admin, statuses, null, 1, 1).counts.let {
        mapOf(
            PostAdminStatus.FAILED to it.failed,
            PostAdminStatus.SUMMARY_MISSING to it.summaryMissing,
            PostAdminStatus.NOT_ANALYZED to it.notAnalyzed,
            PostAdminStatus.UNREACHABLE to it.unreachable,
            PostAdminStatus.STALLED to it.stalled,
            PostAdminStatus.PROCESSING to it.processing,
            PostAdminStatus.INSUFFICIENT_CONTENT to it.insufficientContent,
            PostAdminStatus.COMPLETED to it.completed,
        )
    }

    private fun insertMember(id: UUID, nickname: String) {
        jdbc.update("INSERT INTO members (id, email, nickname, password) VALUES (?, ?, ?, 'enc')", id, "$id@example.com", nickname)
    }

    private fun insertPost(
        status: String,
        owner: UUID = admin,
        isPrivate: Boolean = false,
        title: String = "제목",
        url: String? = null,
        summary: String? = null,
        retried: Boolean = false,
        reason: String? = null,
        contentLength: Int? = null,
        createdAgo: Duration = Duration.ZERO,
        requestedAgo: Duration? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, ai_summary, ai_status, ai_retried, ai_status_reason, ai_content_length, is_private, created_at, " +
                "ai_requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            id,
            owner,
            url ?: "https://example.com/$id",
            title,
            summary,
            status,
            retried,
            reason,
            contentLength,
            isPrivate,
            at(createdAgo),
            requestedAgo?.let { at(it) },
        )
        return id
    }

    /** 글의 지금 값과 같은 기록 한 건을 함께 만든다. */
    private fun insertLoggedPost(status: String, retried: Boolean, reason: String? = null, summary: String? = null, requestedAgo: Duration = Duration.ZERO): UUID {
        val post = insertPost(status, retried = retried, reason = reason, summary = summary, createdAgo = Duration.ofDays(1), requestedAgo = requestedAgo)
        insertLog(post, status, if (retried) "ADMIN" else "UPLOAD", reason, requestedAgo)
        return post
    }

    private fun insertLog(post: UUID, status: String, trigger: String, reason: String? = null, requestedAgo: Duration = Duration.ZERO) {
        jdbc.update(
            "INSERT INTO post_ai_analysis_logs (id, post_id, trigger_type, status, reason, requested_at) VALUES (?, ?, ?, ?, ?, ?)",
            UUID.randomUUID(),
            post,
            trigger,
            status,
            reason,
            at(requestedAgo),
        )
    }

    private fun at(ago: Duration): OffsetDateTime = now.minus(ago).atOffset(ZoneOffset.UTC)
}
