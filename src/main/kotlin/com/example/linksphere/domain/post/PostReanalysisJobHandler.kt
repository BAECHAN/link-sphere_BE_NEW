package com.example.linksphere.domain.post

import com.example.linksphere.global.job.JobHandler
import com.example.linksphere.global.job.JobMessage
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

// PostReanalysisService가 맡긴 글들을 다시 분석한다. 시간이 모자라 넘긴 나머지도 같은 이름의 잡으로 온다.
@Component
class PostReanalysisJobHandler(
    private val objectMapper: ObjectMapper,
    private val postReanalysisService: PostReanalysisService,
) : JobHandler {

    override val jobName = JOB_NAME

    override fun handle(job: JsonNode) {
        val event = objectMapper.treeToValue(job.get(JobMessage.EVENT_FIELD), PostReanalysisRequestedEvent::class.java)
        postReanalysisService.reanalyze(event.postIds)
    }

    companion object {
        const val JOB_NAME = "post-reanalysis"
    }
}
