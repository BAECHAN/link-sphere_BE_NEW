package com.example.linksphere.domain.post

import com.example.linksphere.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

// 검색 관련도 정렬(PostSearchQuery.relevanceScore)을 실제 Postgres에서 검증한다 — 단어 일치 보너스는
// regexp_replace의 부정 문자 클래스에 기대므로 Java Regex 단위 테스트만으로는 DB에서의 동작을 보장하지 못한다
@PostgresIntegrationTest
class PostSearchIntegrationTest {

    @Autowired private lateinit var jdbc: JdbcTemplate

    @Autowired private lateinit var postRepository: PostRepository

    private val owner = UUID.randomUUID()

    @BeforeEach
    fun seed() {
        jdbc.update("INSERT INTO members (id) VALUES (?)", owner)
    }

    // 보너스가 없으면 react 성능(58) → Threads(10) → REA(8) 순이다. REA 글을 가장 오래된 글로 둬 동점 정렬(createdAt)이 아니라 점수로 이기는지 본다
    @Test
    fun `rea 로 검색하면 rea 를 한 단어로 담은 글이 단어 일부로만 걸린 글보다 먼저 나온다`() {
        val rea = insertPost("GitHub - morluto/rea: Reverse engineer anything", hoursAgo = 3)
        val reactPrefix = insertPost("react 성능 이슈 찾을 때", hoursAgo = 2)
        val threads = insertPost("Threads", tags = "{threads.com,Threads}", hoursAgo = 1)

        val page = search("rea")

        assertEquals(listOf(rea, reactPrefix, threads), page.content.map { it.id })
        assertEquals(3L, page.total)
    }

    // 한글이 단어 경계로 인식되는지(로케일과 무관하게) — 둘 다 제목이 react로 시작해 단어 일치 보너스만 다르다
    @Test
    fun `react 뒤에 한글 조사가 붙어도 단어 일치로 본다`() {
        val withParticle = insertPost("React로 만든 대시보드", hoursAgo = 2)
        val reactive = insertPost("reactive 프로그래밍 입문", hoursAgo = 1)

        assertEquals(listOf(withParticle, reactive), search("react").content.map { it.id })
    }

    @Test
    fun `태그 하나가 검색어와 같으면 단어 일치로 본다`() {
        val tagged = insertPost("제목 하나", tags = "{github.com,rea,web}", hoursAgo = 2)
        val partial = insertPost("제목 둘", tags = "{threads}", hoursAgo = 1)

        assertEquals(listOf(tagged, partial), search("rea").content.map { it.id })
    }

    // 한글 토큰에는 보너스를 주지 않는다 — 점수가 같아 기존처럼 최신 글이 먼저 나온다
    @Test
    fun `한글 검색어는 단어 일치 보너스 없이 기존 순서를 유지한다`() {
        val spaced = insertPost("리액트 상태관리", hoursAgo = 2)
        val withParticle = insertPost("리액트를 쓰는 이유", hoursAgo = 1)

        assertEquals(listOf(withParticle, spaced), search("리액트").content.map { it.id })
    }

    // 단어마다 점수 식이 깊어져 1,000개에서 StackOverflowError가 났다(docs/plans/2026-12-17-preview-retry-search-limit.md)
    @Test
    fun `단어가 1,000개인 검색어도 앞쪽 단어로 찾는다`() {
        val matched = insertPost("단어1 이야기", hoursAgo = 1)
        insertPost("상관없는 글", hoursAgo = 2)

        assertEquals(listOf(matched), search((1..1000).joinToString(" ") { "단어$it" }).content.map { it.id })
    }

    @Test
    fun `열 번째 단어까지만 글자로 찾는다`() {
        val tenth = insertPost("사과 이야기", hoursAgo = 1)
        insertPost("포도 이야기", hoursAgo = 2)

        val page = search((1..9).joinToString(" ") { "없는말$it" } + " 사과 포도")

        assertEquals(listOf(tenth), page.content.map { it.id })
        assertEquals(1L, page.total)
    }

    // 잘린 검색어는 제목 전체와 같아질 수 없어 "제목 앞부분 일치" 점수로 이겨야 한다
    @Test
    fun `긴 제목을 그대로 검색하면 그 글이 먼저 나오고 다음 쪽도 빠짐없이 이어진다`() {
        val words = listOf("하나", "둘둘", "셋셋", "넷넷", "다섯", "여섯", "일곱", "여덟", "아홉", "열열", "열하나", "열둘")
        val target = insertPost(words.joinToString(" "), hoursAgo = 9)
        val others = listOf(insertPost(words.reversed().joinToString(" "), hoursAgo = 1)) + (1..4).map { insertPost("하나 둘둘 글 $it", hoursAgo = it + 1) }
        val found = mutableListOf<UUID?>()
        var after: List<Comparable<*>>? = null

        do {
            val page = search(words.joinToString(" "), after, size = 2)
            found += page.content.map { it.id }
            after = page.nextKeys
        } while (after != null)

        assertEquals(target, found.first())
        assertEquals(6, found.size)
        assertEquals((others + target).toSet(), found.toSet())
    }

    // LIKE의 %·_는 "아무 글자"라 그대로 넘기면 모든 글이 나온다
    @Test
    fun `기호를 검색하면 그 기호가 든 글만 나온다`() {
        val percent = insertPost("할인 100% 행사", hoursAgo = 1)
        insertPost("1000원 모으기", hoursAgo = 2)
        val underscore = insertPost("snake_case 규칙", hoursAgo = 3)
        val exclamation = insertPost("드디어 출시!", hoursAgo = 4)
        val backslash = insertPost("C:\\temp 정리", hoursAgo = 5)

        assertEquals(listOf(percent), search("%").content.map { it.id })
        assertEquals(listOf(percent), search("100%").content.map { it.id })
        assertEquals(listOf(underscore), search("_").content.map { it.id })
        assertEquals(listOf(exclamation), search("!").content.map { it.id })
        assertEquals(listOf(backslash), search("\\").content.map { it.id })
    }

    private fun search(keyword: String, after: List<Comparable<*>>? = null, size: Int = 20) = postRepository.findPostsAfter(
        categoryIds = null,
        search = keyword,
        filters = emptySet(),
        postIds = null,
        authorIds = null,
        excludedAuthorIds = emptySet(),
        currentUserId = null,
        sort = PostListSort.RELEVANCE,
        after = after,
        size = size,
        withTotal = true,
    )

    private fun insertPost(title: String, tags: String? = null, hoursAgo: Int): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO posts (id, user_id, url, title, tags, created_at) VALUES (?, ?, 'https://example.com', ?, CAST(? AS text[]), now() - make_interval(hours => ?))",
            id,
            owner,
            title,
            tags,
            hoursAgo,
        )
        return id
    }
}
