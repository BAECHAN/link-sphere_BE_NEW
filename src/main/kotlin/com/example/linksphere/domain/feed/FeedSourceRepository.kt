package com.example.linksphere.domain.feed

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface FeedSourceRepository : JpaRepository<TableFeedSource, UUID> {
    fun findAllByEnabledTrue(): List<TableFeedSource>

    fun existsByUrl(url: String): Boolean

    // 관리자가 고치기 직전에 잠그고 최신 값을 읽는다(FeedSourceWriteProcessor.update). 엔티티를 저장하면 모든 칸을 쓰므로, 잠그지 않으면
    // 그 사이 수집이 적은 결과를 옛값으로 덮는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM TableFeedSource s WHERE s.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): TableFeedSource?

    // 수집이 읽은 결과를 적는다(FeedCrawlService). 읽어 둔 엔티티를 save하면 읽는 동안 관리자가 끄거나 고친 값을 옛값으로 덮고 지운 출처를
    // 되살린다(재현은 FeedCrawlResultIntegrationTest). 그래서 결과 세 칸만, 주소가 읽은 그대로일 때만 쓴다
    @Modifying
    @Transactional
    @Query("UPDATE TableFeedSource s SET s.lastFetchedAt = :fetchedAt, s.lastError = NULL, s.lastErrorAt = NULL WHERE s.id = :id AND s.url = :url")
    fun markFetched(@Param("id") id: UUID, @Param("url") url: String, @Param("fetchedAt") fetchedAt: Instant): Int

    @Modifying
    @Transactional
    @Query("UPDATE TableFeedSource s SET s.lastError = :error, s.lastErrorAt = :failedAt WHERE s.id = :id AND s.url = :url")
    fun markFetchFailed(@Param("id") id: UUID, @Param("url") url: String, @Param("error") error: String, @Param("failedAt") failedAt: Instant): Int

    /** 켜거나 끈다. 이미 그 상태이거나 없는 출처면 0이다. */
    @Modifying
    @Query("UPDATE TableFeedSource s SET s.enabled = :enabled WHERE s.id = :id AND s.enabled <> :enabled")
    fun updateEnabledIfChanged(@Param("id") id: UUID, @Param("enabled") enabled: Boolean): Int

    /** 지운 행 수. 올린 글과 원장(feed_items)은 남고 원장의 source_id만 비워진다(fk_feed_items_source). */
    @Modifying
    @Query("DELETE FROM TableFeedSource s WHERE s.id = :id")
    fun deleteByIdInBulk(@Param("id") id: UUID): Int
}
