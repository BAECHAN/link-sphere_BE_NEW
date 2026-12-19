package com.example.linksphere.domain.interaction

import com.example.linksphere.global.common.KeysetQuery
import com.example.linksphere.global.common.KeysetSpec
import com.example.linksphere.global.common.SeekKey
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import jakarta.persistence.criteria.AbstractQuery
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import jakarta.persistence.criteria.Subquery
import java.time.Instant
import java.util.UUID

class BookmarkRepositoryImpl : BookmarkRepositoryCustom {

    @PersistenceContext private lateinit var entityManager: EntityManager

    override fun findBookmarkKeysAfter(
        userId: UUID,
        folder: BookmarkFolderFilter,
        descending: Boolean,
        after: List<Comparable<*>>?,
        limit: Int,
    ): List<BookmarkKey> {
        val cb = entityManager.criteriaBuilder
        // 첫 키(북마크 시각)에 인덱스가 있어 조건을 WHERE에 바로 쓴다 - 인덱스로 시작 지점을 찾는다(docs/PAGINATION.md §5.2)
        val rows =
            KeysetQuery.directRows(entityManager, after, limit) { query ->
                val bookmarkRoot = query.from(TableBookmark::class.java)

                KeysetSpec(
                    listOf(SeekKey(bookmarkRoot.get<Instant>("createdAt"), descending), SeekKey(bookmarkRoot.get<UUID>("postId"), descending)),
                    buildPredicates(cb, query, bookmarkRoot, userId, folder),
                )
            }

        return rows.map { BookmarkKey(it[0] as Instant, it[1] as UUID) }
    }

    private fun buildPredicates(
        cb: CriteriaBuilder,
        query: AbstractQuery<*>,
        bookmarkRoot: Root<TableBookmark>,
        userId: UUID,
        folder: BookmarkFolderFilter,
    ): List<Predicate> {
        val predicates = mutableListOf<Predicate>(cb.equal(bookmarkRoot.get<UUID>("userId"), userId))

        // 폴더 필터 — bookmark_folder_items 상관 서브쿼리 (EXISTS/NOT EXISTS). 세미조인은 row를 증식시키지 않으므로
        // DISTINCT 없이도 중복이 발생하지 않는다. 전체 보기는 조건이 없다 - else 없이 모두 적으면 컴파일러가 예외를 만드는 코드를
        // 넣어 repositoriesMustNotConstructExceptions에 걸린다.
        when (folder) {
            BookmarkFolderFilter.Uncategorized -> predicates.add(cb.not(cb.exists(folderItems(cb, query, bookmarkRoot, userId, folderId = null))))
            is BookmarkFolderFilter.InFolder -> predicates.add(cb.exists(folderItems(cb, query, bookmarkRoot, userId, folder.folderId)))
            else -> Unit
        }

        return predicates
    }

    // 바깥 쿼리의 북마크가 든 폴더 소속. folderId가 null이면 어느 폴더든 본다
    private fun folderItems(
        cb: CriteriaBuilder,
        query: AbstractQuery<*>,
        bookmarkRoot: Root<TableBookmark>,
        userId: UUID,
        folderId: UUID?,
    ): Subquery<UUID> {
        val sub = query.subquery(UUID::class.java)
        val item = sub.from(TableBookmarkFolderItem::class.java)
        val correlated = sub.correlate(bookmarkRoot)
        val conditions =
            listOfNotNull(
                cb.equal(item.get<UUID>("userId"), userId),
                cb.equal(item.get<UUID>("postId"), correlated.get<UUID>("postId")),
                folderId?.let { cb.equal(item.get<UUID>("folderId"), it) },
            )

        return sub.select(item.get<UUID>("postId")).where(*conditions.toTypedArray())
    }
}
