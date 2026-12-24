package com.example.linksphere.domain.feed

import com.example.linksphere.domain.admin.AdminActionService
import com.example.linksphere.domain.admin.AdminActionTarget
import com.example.linksphere.domain.admin.AdminActionType
import com.example.linksphere.domain.member.MemberService
import com.example.linksphere.global.exception.FeedSourceNotFoundException
import com.example.linksphere.global.exception.InvalidInputException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * 관리자가 봇이 읽는 출처와 봇의 관심사를 관리한다. 권한은 FeedAdminController의 @PreAuthorize가 본다. 바꾼 것은 다음 수집부터 쓰인다.
 *
 * 주소를 확인하는 함수는 사이트를 읽는 몇 초를 기다리므로 클래스에 @Transactional을 붙이지 않는다(PostService와 같은 이유).
 */
@Service
class FeedAdminService(
    private val feedBotRepository: FeedBotRepository,
    private val feedSourceRepository: FeedSourceRepository,
    private val feedItemRepository: FeedItemRepository,
    private val feedDetector: FeedDetector,
    private val feedSourceWriteProcessor: FeedSourceWriteProcessor,
    private val memberService: MemberService,
    private val adminActionService: AdminActionService,
) {

    @Transactional(readOnly = true)
    fun getFeed(): FeedAdminResponse {
        val bots = feedBotRepository.findAll()
        val profiles = memberService.findProfiles(bots.map { it.memberId })
        val posts = feedItemRepository.countPostsGroupBySourceId().associateBy { it.sourceId }

        return FeedAdminResponse(
            bots = bots.map { FeedBotResponse(it.memberId, profiles[it.memberId]?.nickname.orEmpty(), it.topic) }.sortedBy { it.nickname },
            sources = feedSourceRepository.findAll().map { toResponse(it, posts[it.id]) }.sortedBy { it.name },
        )
    }

    /** 주소를 읽어 저장될 모습을 준다. 저장하지 않는다. */
    fun checkSource(url: String): FeedSourceCheckResponse = feedDetector.detect(url).let { FeedSourceCheckResponse(it.url, it.name?.take(MAX_NAME_LENGTH), it.recentTitles) }

    /** 화면이 확인한 주소라도 다시 읽어 확인한다 - 확인했다는 말만 믿으면 읽히지 않는 주소도 저장된다. */
    fun createSource(adminId: UUID, request: FeedSourceSaveRequest): FeedSourceCreateResponse {
        val url = feedDetector.detect(request.url).url

        return FeedSourceCreateResponse(feedSourceWriteProcessor.create(adminId, request.name.trim(), url, request.botId))
    }

    /** 주소가 그대로면 사이트를 읽지 않는다. 지금 막혀 있는 출처도 이름과 봇은 고칠 수 있다. */
    fun updateSource(adminId: UUID, id: UUID, request: FeedSourceSaveRequest) {
        val source = feedSourceRepository.findByIdOrNull(id) ?: throw FeedSourceNotFoundException(id)
        val detectedUrl = if (request.url.trim() == source.url) null else feedDetector.detect(request.url).url

        feedSourceWriteProcessor.update(adminId, id, request.name.trim(), detectedUrl, request.botId)
    }

    /** 이미 그 상태면 아무것도 바꾸지 않고 기록도 남기지 않는다. */
    @Transactional
    fun setSourceEnabled(adminId: UUID, id: UUID, enabled: Boolean) {
        if (feedSourceRepository.updateEnabledIfChanged(id, enabled) == 0) {
            if (!feedSourceRepository.existsById(id)) {
                throw FeedSourceNotFoundException(id)
            }

            return
        }

        val action = if (enabled) AdminActionType.FEED_SOURCE_ENABLE else AdminActionType.FEED_SOURCE_DISABLE
        record(adminId, action, AdminActionTarget.FEED_SOURCE, id)
    }

    @Transactional
    fun deleteSource(adminId: UUID, id: UUID) {
        if (feedSourceRepository.deleteByIdInBulk(id) == 0) {
            throw FeedSourceNotFoundException(id)
        }

        record(adminId, AdminActionType.FEED_SOURCE_DELETE, AdminActionTarget.FEED_SOURCE, id)
    }

    /** 이미 그 문장이면 아무것도 바꾸지 않고 기록도 남기지 않는다. */
    @Transactional
    fun updateBotTopic(adminId: UUID, botId: UUID, topic: String) {
        val trimmed = topic.trim()

        if (trimmed.isEmpty() || trimmed.codePointCount(0, trimmed.length) > MAX_TOPIC_LENGTH) {
            throw InvalidInputException("Topic must be 1 to $MAX_TOPIC_LENGTH characters")
        }

        if (feedBotRepository.updateTopicIfChanged(botId, trimmed) == 0) {
            if (!feedBotRepository.existsById(botId)) {
                throw InvalidInputException("Unknown bot: $botId")
            }

            return
        }

        record(adminId, AdminActionType.FEED_BOT_TOPIC_UPDATE, AdminActionTarget.FEED_BOT, botId)
    }

    private fun record(adminId: UUID, action: AdminActionType, targetType: AdminActionTarget, targetId: UUID) {
        adminActionService.record(adminId, action, targetType, listOf(targetId), Instant.now())
    }

    private fun toResponse(source: TableFeedSource, posts: FeedSourcePostCount?) = FeedSourceResponse(
        id = source.id,
        name = source.name,
        url = source.url,
        botId = source.botId,
        enabled = source.enabled,
        createdAt = source.createdAt,
        lastFetchedAt = source.lastFetchedAt,
        lastError = source.lastError,
        lastErrorAt = source.lastErrorAt,
        postCount = posts?.postCount ?: 0,
        lastPostedAt = posts?.lastPostedAt,
    )

    private companion object {
        // feed_sources.name 의 길이
        const val MAX_NAME_LENGTH = 100

        const val MAX_TOPIC_LENGTH = 300
    }
}
