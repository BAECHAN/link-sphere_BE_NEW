package com.example.linksphere.domain.comment

import com.example.linksphere.domain.linkpreview.UrlMetadataExtractor
import com.example.linksphere.domain.post.PostLinkParser
import com.example.linksphere.domain.post.PostLookupService
import com.example.linksphere.global.job.JobPublisher
import com.example.linksphere.infra.fcm.FcmNotificationService
import org.slf4j.LoggerFactory
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

// 댓글 작성/수정 요청 경로 밖에서 알림 발송과 링크 프리뷰 크롤링을 처리한다.
// CommentService가 요청 경로 안에서 이 둘을 동기 호출하면, 외부 사이트/Firebase 응답이
// 느려질 때 댓글 등록 자체가 지연되거나(크롤링 최대 ~30초) FCM 전송 실패가 댓글 INSERT를
// 롤백시킬 수 있었다(그때는 FcmService가 @Transactional로 합류했다 - 지금은 REQUIRES_NEW로 떼어져 있다). PostAIService와
// 동일한 패턴으로 분리한다.
@Service
class CommentPostProcessService(
    private val commentRepository: CommentRepository,
    private val postLookupService: PostLookupService,
    private val postLinkParser: PostLinkParser,
    private val fcmNotificationService: FcmNotificationService,
    private val urlMetadataExtractor: UrlMetadataExtractor,
    private val jobPublisher: JobPublisher,
) {

    private val logger = LoggerFactory.getLogger(CommentPostProcessService::class.java)

    // 여기서 직접 알림/크롤링을 처리하지 않는다 - 원래 요청(댓글 작성/수정)과 같은 실행 환경 안에서
    // 계속 처리하면 handleRequest() 반환 후 컨테이너가 얼어붙는 문제를 다시 겪는다.
    // 뒷일로 맡기기만 하고(JobPublisher — 운영은 별도 Lambda 호출) 즉시 리턴한다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onCommentPostProcess(event: CommentPostProcessEvent) {
        logger.info("[Comment PostProcess] 이벤트 수신 (커밋 후), 별도 Lambda 호출로 위임 - commentId: ${event.commentId}")
        jobPublisher.publish(CommentPostProcessJobHandler.JOB_NAME, event, "commentId: ${event.commentId}")
    }

    // 맡긴 뒷일을 CommentPostProcessJobHandler가 받아 호출하는 실제 처리부.
    // 운영에서는 원래 요청과 완전히 독립된 실행 환경이므로 여기서 오래 걸려도 CloudFront/원래 응답에 영향 없다.
    // 트랜잭션을 열지 않는다 - 크롤링하는 동안 DB 연결을 쥐지 않게, 읽고 쓰는 것은 저장소 호출마다 짧게 끝난다.
    fun notifyAndUpdateLinkMetadata(event: CommentPostProcessEvent) {
        val comment = commentRepository.findByIdOrNull(event.commentId)
        if (comment == null) {
            // 후처리가 위임된 뒤(또는 처리되는 동안) 댓글이 삭제된 정상적인 레이스다.
            logger.info("[Comment PostProcess] Comment가 이미 삭제됨 - commentId: ${event.commentId}")
            return
        }

        // 알림 실패가 링크 프리뷰 갱신을 막지 않도록 서로 독립적으로 처리한다.
        if (event.notify) {
            runCatching { sendNotification(comment) }
                .onFailure { logger.error("[Comment PostProcess] 알림 발송 실패 - commentId: ${event.commentId}", it) }
        }

        if (comment.linkUrl != null) {
            updateLinkMetadata(comment)
        }
    }

    private fun sendNotification(comment: TableComment) {
        val parentId = comment.parentId
        if (parentId == null) {
            // 내 포스트에 타인이 댓글을 달면 알림 (루트 댓글)
            val postAuthorId = postLookupService.findAuthorId(comment.postId) ?: return
            fcmNotificationService.sendCommentNotification(
                postAuthorId = postAuthorId,
                postId = comment.postId,
                commentId = comment.id,
            )
        } else {
            // 내 댓글에 타인이 답글을 달면 알림
            val parent = commentRepository.findByIdOrNull(parentId) ?: return

            // 댓글을 쓴 뒤 글이 비공개로 바뀌거나 숨겨졌을 수 있다. 볼 수 없는 글이면 알리지 않는다 - 눌러도 열리지 않고, 새 답글이 달린 것도 드러난다
            if (postLookupService.filterViewerIds(comment.postId, listOf(parent.userId)).isEmpty()) {
                return
            }

            fcmNotificationService.sendReplyNotification(
                parentCommentAuthorId = parent.userId,
                postId = comment.postId,
                commentId = comment.id,
            )
        }
    }

    private fun updateLinkMetadata(comment: TableComment) {
        val url = comment.linkUrl ?: return

        // 우리 글 주소는 크롤링하지 않는다 - 어떤 글이든 같은 SPA 껍데기 HTML이라 제목이 "Link Sphere"로만 나온다.
        // 링크 카드는 응답을 만들 때 글에서 직접 읽는다(CommentService.toLinkMetadata)
        if (postLinkParser.postIdOf(url) != null) {
            return
        }

        val meta = urlMetadataExtractor.extract(url)

        // 읽어 둔 comment를 고쳐 save하지 않는다 - 크롤링하는 동안 커밋된 본문 수정·삭제를 옛값으로 덮는다.
        // 링크 세 칸만, 링크가 크롤링한 주소 그대로일 때만 쓴다(CommentRepository.updateLinkPreviewIfLinkUrl)
        val updated = commentRepository.updateLinkPreviewIfLinkUrl(comment.id, url, meta.title, meta.description, meta.ogImage)

        if (updated == 0) {
            logger.info("[Comment PostProcess] 크롤링하는 동안 링크가 바뀌었거나 댓글이 지워져 결과를 버림 - commentId: ${comment.id}")
        }
    }
}
