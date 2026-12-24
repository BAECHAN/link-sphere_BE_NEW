package com.example.linksphere.domain.feed

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionTarget
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.global.exception.DuplicateFeedSourceException
import com.example.linksphere.global.exception.FeedSourceNotFoundException
import com.example.linksphere.global.exception.InvalidInputException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 출처 추가·수정(FeedAdminService)의 짧은 쓰기 트랜잭션. 사이트를 읽는 몇 초 동안 DB 연결과 잠금을 쥐지 않으려고 별도 빈으로 뺐다
 * (PostWriteProcessor와 같은 모양). 관리자 기록도 같은 트랜잭션에 남긴다.
 */
@Component
class FeedSourceWriteProcessor(
    private val feedSourceRepository: FeedSourceRepository,
    private val feedBotRepository: FeedBotRepository,
    private val adminActionService: AdminActionService,
) {

    @Transactional
    fun create(adminId: UUID, name: String, url: String, botId: UUID): UUID {
        requireBot(botId)
        requireNewUrl(url)

        val source = TableFeedSource(name = name, url = url, botId = botId)
        refusingDuplicate(url) { feedSourceRepository.saveAndFlush(source) }
        record(adminId, AdminActionType.FEED_SOURCE_CREATE, source.id)

        return source.id
    }

    /**
     * [detectedUrl]은 주소를 바꾸려고 새로 확인한 주소이고, 안 바꿨으면 null이다. 주소가 바뀌면 옛 주소의 읽은 결과를 지운다.
     * 바뀐 것이 없으면 기록도 남기지 않는다.
     */
    @Transactional
    fun update(adminId: UUID, id: UUID, name: String, detectedUrl: String?, botId: UUID) {
        val source = feedSourceRepository.findByIdForUpdate(id) ?: throw FeedSourceNotFoundException(id)
        requireBot(botId)
        val url = detectedUrl ?: source.url

        if (source.name == name && source.url == url && source.botId == botId) {
            return
        }

        if (source.url != url) {
            requireNewUrl(url)
            source.url = url
            source.lastFetchedAt = null
            source.lastError = null
            source.lastErrorAt = null
        }

        source.name = name
        source.botId = botId
        refusingDuplicate(url) { feedSourceRepository.flush() }
        record(adminId, AdminActionType.FEED_SOURCE_UPDATE, id)
    }

    private fun requireBot(botId: UUID) {
        if (!feedBotRepository.existsById(botId)) {
            throw InvalidInputException("Unknown bot: $botId")
        }
    }

    private fun requireNewUrl(url: String) {
        if (feedSourceRepository.existsByUrl(url)) {
            throw DuplicateFeedSourceException(url)
        }
    }

    // 위 확인과 저장 사이에 같은 주소가 끼면 유니크 제약이 막는다. 그 위반을 사전 확인과 같은 code로 바꾼다(BookmarkFolderService와 같은 방식)
    private fun refusingDuplicate(url: String, write: () -> Unit) {
        try {
            write()
        } catch (e: DataIntegrityViolationException) {
            throw if (e.mostSpecificCause.message?.contains("uk_feed_sources_url") == true) DuplicateFeedSourceException(url) else e
        }
    }

    private fun record(adminId: UUID, action: AdminActionType, sourceId: UUID) {
        adminActionService.record(adminId, action, AdminActionTarget.FEED_SOURCE, listOf(sourceId), Instant.now())
    }
}
