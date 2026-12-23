package com.example.linksphere.domain.post

import com.example.linksphere.global.common.LikePattern
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Expression
import jakarta.persistence.criteria.From
import jakarta.persistence.criteria.Predicate
import org.hibernate.query.criteria.JpaExpression
import java.util.UUID

/**
 * 게시글 검색용 토큰 파싱 + 매칭 predicate + 관련도 점수 로직.
 *
 * 피드(findPostsAfter)와 다른 패키지가 넘긴 후보 글의 정렬(rankVisibleAmong - 북마크함) 양쪽에서 공유한다.
 * - 내용은 공백 제거 후 매칭(lower(replace(field, ' ', ''))), 검색어는 공백으로 토큰 분리
 * - 공백 제거본과 기호까지 제거한 본 양쪽을 OR로 매칭한다(예: "NN/g"가 "nng"로도 걸리게) -
 *   기호 제거는 필드 쪽에만 적용하고 검색어 쪽은 그대로 둔다("node.js"가 "nodejs"로는 안
 *   걸리는 한계가 있지만, 결과가 줄어드는 방향이 아니라 늘어나기만 하는 안전한 확장이다)
 * - 제목/설명/태그/AI 요약을 대상으로 OR 매칭(recall 우선), 관련도 점수로 정렬
 * - 영문·숫자 토큰이 다른 단어의 일부가 아니라 한 단어로 들어 있으면 점수를 더 준다("rea"가
 *   "Threads"·"React"보다 "morluto/rea"에서 먼저 나오게, docs/plans/2026-10-19-search-word-match-bonus.md)
 * - semanticMatches가 주어지면 키워드 OR 의미(코사인 거리) 매칭으로 확장한다(2026-09-28,
 *   docs/plans/2026-09-27-search-quality.md 2e). 임계값 0.30은 실제 임베딩 216건 +
 *   한/영 질의 쌍으로 실측해 정했다 - 진짜 관련 결과는 0.24~0.31, "향수"·"폰케이스" 같은
 *   무관한 글과 자판 오타성 노이즈 질의는 전부 0.31 이상에서 시작했다.
 *
 * findSemanticMatches()가 네이티브 쿼리로 후보 id 목록을 미리 뽑아온다 - hibernate-vector가
 * Criteria API에서 cosine_distance()를 vector 컬럼과 함께 호출하는 걸 지원하지 않아서다
 * ("Parameter 1 of function 'cosine_distance()' requires a vector type, but argument is
 * of type 'float[]'", 2026-09-28 로컬에서 실제로 재현·확인). 이 쿼리 자체(<=> 연산자를
 * 직접 쓰는 네이티브 SQL)는 2d 오프라인 평가 때 이미 검증된 형태다.
 */
object PostSearchQuery {

    // [Search] 로그의 total 값 - cursor 목록은 검색 첫 쪽에서만 건수를 센다
    const val TOTAL_NOT_COUNTED = -1L

    private const val TITLE_WEIGHT = 3
    private const val TAGS_WEIGHT = 2
    private const val DESCRIPTION_WEIGHT = 1
    private const val AI_SUMMARY_WEIGHT = 1
    private const val TOKEN_MATCH_BONUS = 5
    private const val TITLE_EXACT_BONUS = 100
    private const val TITLE_PREFIX_BONUS = 50

    // TITLE_PREFIX_BONUS(50)보다 크게 둬 "rea"로 검색하면 제목이 "react"로 시작하는 글보다
    // "rea"를 한 단어로 담은 글이 먼저 나온다. 영문·숫자 토큰에만 준다 - 한글은 조사("리액트를")와
    // 붙여 쓴 복합어("전역상태관리") 때문에 단어 경계가 관련도를 뜻하지 않는다.
    private const val WORD_MATCH_BONUS = 60
    private val WORD_TOKEN = Regex("[a-z0-9]+")

    // 단어 경계 = 영문 소문자·숫자가 아닌 모든 글자(공백·기호·한글). 범위(a-z)나 [:alnum:] 대신
    // 글자를 나열한 이유는 STRIP_CHARS와 같다(로케일 의존 방어). internal: 테스트에서 같은 리터럴을 검증한다.
    internal const val NON_WORD_CHARS = "[^abcdefghijklmnopqrstuvwxyz0123456789]"

    // TITLE_EXACT_BONUS(100)보다 한참 아래로 둬 정확한 제목 일치가 항상 의미 매칭을 이긴다.
    private const val SEMANTIC_WEIGHT = 20.0
    private const val MAX_COSINE_DISTANCE = 0.30

    // cursor 점수 키의 단위. 소수 넷째 자리까지 본다
    private const val SCORE_KEY_SCALE = 10_000

    // 제거할 기호를 명시적으로 나열한다 - `[^[:alnum:]]` 같은 부정 문자 클래스는 쓰지 않는다.
    // DB의 LC_CTYPE에 따라 한글이 "영숫자"로 인식되지 않으면 한글까지 통째로 지워질 수
    // 있어서다(Supabase 로케일 미확인, 안전한 쪽으로 방어). `]`를 목록 맨 앞에, `-`를 맨
    // 뒤에 둬 POSIX bracket expression에서 둘 다 리터럴로 해석되게 한다.
    // internal: Postgres에 보내는 값 그대로를 PostSearchQueryTest에서 Java Regex로도
    // 검증하기 위해 테스트에 노출한다(같은 리터럴을 테스트에 다시 베끼면 나중에 둘이
    // 갈라질 수 있다).
    internal const val STRIP_CHARS = """[]!"#$%&'()*+,./:;<=>?@^_`{|}~·…-]"""

    // 태그는 array_to_string(tags, ',')로 합쳐진 문자열이라 쉼표까지 지우면 태그끼리
    // 이어붙어 오매칭된다(예: "라이프스타일,데이터" → "라이프스타일데이터"). 쉼표만 뺀
    // 같은 목록을 따로 둔다.
    internal const val STRIP_CHARS_KEEP_COMMA = """[]!"#$%&'()*+./:;<=>?@^_`{|}~·…-]"""

    // 글자로 찾는 단어 수(같은 단어는 한 번만 센다, 2026-12-19). 단어마다 조건과 점수 식이 늘어 오래 걸리고, 1,000개면 StackOverflowError가 났다. 넘는 단어는 의미 검색만 쓴다
    // (2026-12-17 사용자 결정, docs/plans/2026-12-17-preview-retry-search-limit.md "판단이 필요했던 항목")
    private const val MAX_TOKENS = 10

    /**
     * 검색어를 공백으로 토큰 분리한다. trim → split(\s+) → 빈 토큰 제거 → lowercase → 같은 단어 제거 → 앞 MAX_TOKENS개.
     * 같은 단어를 먼저 빼야 되풀이한 단어가 자리를 차지해 뒤 단어가 잘리거나 점수가 여러 번 더해지지 않는다.
     */
    fun tokenize(search: String?): List<String> = search
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.split(Regex("\\s+"))
        ?.filter { it.isNotEmpty() }
        ?.map { it.lowercase() }
        ?.distinct()
        ?.take(MAX_TOKENS)
        ?: emptyList()

    /**
     * queryEmbedding으로 임계값(MAX_COSINE_DISTANCE) 안의 게시글 id → 거리 맵을 네이티브
     * 쿼리로 미리 뽑는다. count/data 양쪽 쿼리가 이 결과를 공유해야 총 건수와 실제 반환
     * 건수가 항상 일치한다 - findPostsAfter/rankVisibleAmong에서 한 번만 호출한다.
     */
    fun findSemanticMatches(entityManager: EntityManager, queryEmbedding: FloatArray?): Map<UUID, Double> {
        if (queryEmbedding == null) return emptyMap()

        val literal = PostEmbeddingText.toVectorLiteral(queryEmbedding)

        @Suppress("UNCHECKED_CAST")
        val rows =
            entityManager.createNativeQuery(
                """
                SELECT id, embedding <=> CAST(:qv AS vector) AS distance
                FROM posts
                WHERE embedding IS NOT NULL AND embedding <=> CAST(:qv AS vector) < :threshold
                """.trimIndent(),
            )
                .setParameter("qv", literal)
                .setParameter("threshold", MAX_COSINE_DISTANCE)
                .resultList as List<Array<Any>>

        return rows.associate { (it[0] as UUID) to (it[1] as Number).toDouble() }
    }

    /**
     * 보는 사람의 메모 가운데 검색어에 걸린 글 id → 걸린 토큰 수. semanticMatches처럼 한 번만 계산해 건수·목록·점수가 함께 쓴다.
     * 비로그인이거나 검색이 아니면 DB에 묻지 않는다. 한 사람의 메모만 읽으므로 글자 비교는 Kotlin에서 한다 - 응답의
     * isMemoMatch와 같은 함수(countMemoTokens)를 써 둘이 갈라지지 않는다. 메모는 공유 임베딩에 넣지 않아 글자로만 걸린다.
     */
    fun findMemoMatches(entityManager: EntityManager, viewerId: UUID?, tokens: List<String>): Map<UUID, Int> {
        if (viewerId == null || tokens.isEmpty()) return emptyMap()

        return entityManager.createQuery("SELECT m.postId, m.content FROM TablePostMemo m WHERE m.userId = :viewerId", Array<Any>::class.java)
            .setParameter("viewerId", viewerId)
            .resultList
            .associate { (it[0] as UUID) to countMemoTokens(it[1] as String, tokens) }
            .filterValues { it > 0 }
    }

    /** 메모에 든 토큰 수. 다른 칸과 같이 공백 제거본과 기호까지 제거한 본 가운데 하나에 들어 있으면 센다. */
    fun countMemoTokens(memo: String, tokens: List<String>): Int {
        val memoNorm = normalize(memo)
        val memoStripped = memoNorm.replace(Regex(STRIP_CHARS), "")

        return tokens.count { it in memoNorm || it in memoStripped }
    }

    /**
     * 토큰 중 하나라도 제목/설명/태그/AI 요약에 매칭되거나(키워드), semanticMatches(의미)나 memoMatches(내 메모)에 이
     * 글의 id가 있으면 포함. count/data 쿼리 공통 WHERE.
     */
    fun searchPredicate(cb: CriteriaBuilder, from: From<*, TablePost>, tokens: List<String>, semanticMatches: Map<UUID, Double> = emptyMap(), memoMatches: Map<UUID, Int> = emptyMap()): Predicate {
        val fields = SearchableFields(cb, from)

        val perToken =
            tokens.map { token ->
                val like = LikePattern.contains(token)
                cb.or(
                    fields.titleMatches(cb, like),
                    fields.descriptionMatches(cb, like),
                    fields.tagsMatches(cb, like),
                    fields.summaryMatches(cb, like),
                )
            }
        val keyword = cb.or(*perToken.toTypedArray())
        val matchedIds = semanticMatches.keys + memoMatches.keys
        return if (matchedIds.isEmpty()) keyword else cb.or(keyword, from.get<UUID>("id").`in`(matchedIds))
    }

    /**
     * 필드별 가중치 + 토큰 매칭 보너스 + 제목 완전일치/prefix 보너스 + 의미 유사도
     * ((1-거리)*SEMANTIC_WEIGHT, semanticMatches에 없으면 0) + 내 메모에 걸린 토큰마다 제목과 같은 점수 합산. ORDER BY 전용.
     */
    fun relevanceScore(cb: CriteriaBuilder, from: From<*, TablePost>, tokens: List<String>, semanticMatches: Map<UUID, Double> = emptyMap(), memoMatches: Map<UUID, Int> = emptyMap()): Expression<Number> {
        val fields = SearchableFields(cb, from)

        val terms = mutableListOf<Expression<out Number>>()
        for (token in tokens) {
            val like = LikePattern.contains(token)
            terms += caseInt(cb, fields.titleMatches(cb, like), TITLE_WEIGHT)
            terms += caseInt(cb, fields.tagsMatches(cb, like), TAGS_WEIGHT)
            terms += caseInt(cb, fields.descriptionMatches(cb, like), DESCRIPTION_WEIGHT)
            terms += caseInt(cb, fields.summaryMatches(cb, like), AI_SUMMARY_WEIGHT)
            terms +=
                caseInt(
                    cb,
                    cb.or(
                        fields.titleMatches(cb, like),
                        fields.descriptionMatches(cb, like),
                        fields.tagsMatches(cb, like),
                        fields.summaryMatches(cb, like),
                    ),
                    TOKEN_MATCH_BONUS,
                )
            if (WORD_TOKEN.matches(token)) {
                terms += caseInt(cb, fields.wordMatches(cb, "% $token %"), WORD_MATCH_BONUS)
            }
        }

        val fullNorm = tokens.joinToString("")
        terms +=
            cb.selectCase<Int>()
                .`when`(
                    cb.or(cb.equal(fields.titleNorm, cb.literal(fullNorm)), cb.equal(fields.titleStripped, cb.literal(fullNorm))),
                    cb.literal(TITLE_EXACT_BONUS),
                )
                .`when`(
                    fields.titleMatches(cb, "${LikePattern.escape(fullNorm)}%"),
                    cb.literal(TITLE_PREFIX_BONUS),
                )
                .otherwise(cb.literal(0))

        if (semanticMatches.isNotEmpty()) {
            // id별로 (1-거리)*SEMANTIC_WEIGHT를 CASE로 나열한다 - 이 임계값 안 후보 수는
            // 이 레포 규모(공개 글 수백 건)에서 많아야 수십 건이라 CASE 분기 수가 문제되지 않는다.
            var caseExpr = cb.selectCase<Double>()
            for ((id, distance) in semanticMatches) {
                caseExpr = caseExpr.`when`(cb.equal(from.get<UUID>("id"), id), cb.literal((1.0 - distance) * SEMANTIC_WEIGHT))
            }
            terms += caseExpr.otherwise(0.0)
        }

        // 걸린 토큰 수가 같은 글끼리 묶는다 - 토큰은 MAX_TOKENS개까지라 식이 그보다 늘지 않는다
        for ((count, ids) in memoMatches.keys.groupBy { memoMatches.getValue(it) }) {
            terms += caseInt(cb, from.get<UUID>("id").`in`(ids), count * (TITLE_WEIGHT + TOKEN_MATCH_BONUS))
        }

        return terms.fold(cb.literal<Number>(0)) { acc, term -> cb.sum(acc, term) }
    }

    /**
     * cursor 정렬 키로 쓰는 점수. 소수 넷째 자리까지 본 정수다. 실수로 두면 운영 DB(extra_float_digits=0)가 유효숫자 15자리로
     * 반올림해 보내 cursor 값이 실제 점수와 달라지고, 위로 반올림된 글이 다음 쪽에 다시 나온다(docs/PAGINATION.md §9.9).
     * asLong()은 SQL cast를 만들지만 JPA의 as()는 만들지 않는다. Postgres는 float8을 bigint로 cast할 때 반올림한다.
     */
    fun relevanceKey(cb: CriteriaBuilder, from: From<*, TablePost>, tokens: List<String>, semanticMatches: Map<UUID, Double> = emptyMap(), memoMatches: Map<UUID, Int> = emptyMap()): Expression<Long> = (cb.prod(relevanceScore(cb, from, tokens, semanticMatches, memoMatches), cb.literal(SCORE_KEY_SCALE)) as JpaExpression<Number>).asLong()

    private fun caseInt(cb: CriteriaBuilder, cond: Predicate, weight: Int): Expression<Int> = cb.selectCase<Int>().`when`(cond, cb.literal(weight)).otherwise(cb.literal(0))

    /**
     * 검색 결과 배지("검색어와 의미가 비슷한 글이에요")용 - 이 글이 키워드로도 걸리는지 Kotlin에서 다시
     * 판정한다. SQL WHERE와는 별개 구현이지만 STRIP_CHARS/STRIP_CHARS_KEEP_COMMA 리터럴을
     * 그대로 재사용해 두 구현이 갈라지지 않게 한다. 페이지당 10건 수준이라 비용은
     * 무시할 만하다.
     */
    fun matchesKeywordLiterally(post: TablePost, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return false

        val titleNorm = normalize(post.title)
        val descNorm = normalize(post.description.orEmpty())
        val tagsNorm = normalize(post.tags?.joinToString(",").orEmpty())
        val summaryNorm = normalize(post.aiSummary.orEmpty())
        val candidates =
            listOf(
                titleNorm,
                titleNorm.replace(Regex(STRIP_CHARS), ""),
                descNorm,
                descNorm.replace(Regex(STRIP_CHARS), ""),
                tagsNorm,
                tagsNorm.replace(Regex(STRIP_CHARS_KEEP_COMMA), ""),
                summaryNorm,
                summaryNorm.replace(Regex(STRIP_CHARS), ""),
            )

        return tokens.any { token -> candidates.any { it.contains(token) } }
    }

    private fun normalize(value: String): String = value.lowercase().replace(" ", "")

    /** 공백 제거본(norm)과 기호까지 제거한 본(stripped)을 한 번씩만 계산해 재사용하는 묶음. */
    private class SearchableFields(cb: CriteriaBuilder, from: From<*, TablePost>) {
        val titleNorm: Expression<String> = norm(cb, from.get("title"))
        val titleStripped: Expression<String> = stripSymbols(cb, titleNorm)
        private val descNorm: Expression<String> = norm(cb, from.get("description"))
        private val descStripped: Expression<String> = stripSymbols(cb, descNorm)
        private val tagsNorm: Expression<String> = tagsNorm(cb, from)
        private val tagsStripped: Expression<String> = stripSymbolsKeepComma(cb, tagsNorm)
        private val summaryNorm: Expression<String> = norm(cb, from.get("aiSummary"))
        private val summaryStripped: Expression<String> = stripSymbols(cb, summaryNorm)

        // 단어 일치 판정용 - 공백을 빼지 않은 원문 소문자에서 단어가 아닌 글자를 공백으로 바꾸고 양끝에
        // 공백을 붙인다. "% token %" LIKE 하나로 단어 일치를 본다.
        private val titleWords: Expression<String> = words(cb, cb.lower(from.get("title")))
        private val descWords: Expression<String> = words(cb, cb.lower(from.get("description")))
        private val tagsWords: Expression<String> = words(cb, cb.lower(cb.function("array_to_string", String::class.java, from.get<Any>("tags"), cb.literal(","))))
        private val summaryWords: Expression<String> = words(cb, cb.lower(from.get("aiSummary")))

        fun titleMatches(cb: CriteriaBuilder, like: String): Predicate = fieldMatches(cb, titleNorm, titleStripped, like)

        fun descriptionMatches(cb: CriteriaBuilder, like: String): Predicate = fieldMatches(cb, descNorm, descStripped, like)

        fun tagsMatches(cb: CriteriaBuilder, like: String): Predicate = fieldMatches(cb, tagsNorm, tagsStripped, like)

        fun summaryMatches(cb: CriteriaBuilder, like: String): Predicate = fieldMatches(cb, summaryNorm, summaryStripped, like)

        fun wordMatches(cb: CriteriaBuilder, like: String): Predicate = cb.or(cb.like(titleWords, like), cb.like(descWords, like), cb.like(tagsWords, like), cb.like(summaryWords, like))

        private fun fieldMatches(cb: CriteriaBuilder, fieldNorm: Expression<String>, fieldStripped: Expression<String>, like: String): Predicate = cb.or(cb.like(fieldNorm, like, LikePattern.ESCAPE), cb.like(fieldStripped, like, LikePattern.ESCAPE))
    }

    private fun tagsNorm(cb: CriteriaBuilder, from: From<*, TablePost>): Expression<String> = cb.lower(
        cb.function(
            "replace",
            String::class.java,
            cb.function("array_to_string", String::class.java, from.get<Any>("tags"), cb.literal(",")),
            cb.literal(" "),
            cb.literal(""),
        ),
    )

    private fun norm(cb: CriteriaBuilder, path: Expression<String>): Expression<String> = cb.lower(cb.function("replace", String::class.java, path, cb.literal(" "), cb.literal("")))

    private fun stripSymbols(cb: CriteriaBuilder, expr: Expression<String>): Expression<String> = regexpReplace(cb, expr, STRIP_CHARS)

    private fun stripSymbolsKeepComma(cb: CriteriaBuilder, expr: Expression<String>): Expression<String> = regexpReplace(cb, expr, STRIP_CHARS_KEEP_COMMA)

    private fun words(cb: CriteriaBuilder, expr: Expression<String>): Expression<String> = cb.concat(cb.concat(" ", regexpReplace(cb, expr, NON_WORD_CHARS, " ")), " ")

    private fun regexpReplace(cb: CriteriaBuilder, expr: Expression<String>, pattern: String, replacement: String = ""): Expression<String> = cb.function(
        "regexp_replace",
        String::class.java,
        expr,
        cb.literal(pattern),
        cb.literal(replacement),
        cb.literal("g"),
    )
}
