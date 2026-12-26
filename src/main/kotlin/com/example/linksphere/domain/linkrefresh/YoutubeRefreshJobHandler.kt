package com.example.linksphere.domain.linkrefresh

import com.example.linksphere.global.job.JobHandler
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode

// EventBridge cron(4일마다, link-sphere-feed-crawl 룰을 공유)이 부르는 진입점. 유튜브에 묻지 못하면 예외가 그대로 나가 Lambda 오류로
// 드러난다(link-sphere-api-errors 알람). 다시 돌아도 결과가 같다.
@Component
class YoutubeRefreshJobHandler(
    private val youtubeRefreshService: YoutubeRefreshService,
) : JobHandler {

    override val jobName = JOB_NAME

    override fun handle(job: JsonNode) {
        youtubeRefreshService.refreshVideos()
    }

    companion object {
        const val JOB_NAME = "youtube-refresh"
    }
}
