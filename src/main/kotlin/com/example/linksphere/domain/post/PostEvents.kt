package com.example.linksphere.domain.post

import com.fasterxml.jackson.annotation.JsonInclude
import java.util.UUID

// 글의 링크에서 읽은 본문이 준비됐다. 등록뿐 아니라 수정하며 페이지를 다시 읽었을 때도 내고, 본문이 없으면 등록이어도 내지 않는다
// (PostWriteProcessor). 봇 글은 페이지를 못 읽어도 RSS에서 읽은 본문이 있으면 낸다. PostAIService가 커밋 뒤 듣고 AI 분석을 맡긴다.
data class PostContentCrawledEvent(
    val postId: UUID,
    val userId: UUID,
    val title: String,
    val description: String?,
    val content: String,
    val existingTags: List<String>,
    // content를 크롤링한 링크. 맡긴 뒤 링크가 바뀌었는지 가리는 데 쓴다(PostAIService.analyzePost)
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val url: String? = null,
)

// 관리자가 AI 분석을 다시 맡겼다(PostAIAdminService). 본문은 아직 읽지 않았다 - PostReanalysisService가 커밋 뒤 듣고 잡에 맡겨 읽는다.
data class PostReanalysisRequestedEvent(val postIds: List<UUID>)

// 글의 og_image가 바뀌었다(등록·주소 변경·빈 og:image 채움·삭제). OGThumbnailService가 커밋 뒤 듣고 옛 사본을 지운 뒤 새 사본 잡을
// 맡긴다. 삭제면 ogImage가 null, 새 글이면 previousOGImage가 null이다. 유튜브 그림의 옛 사본만 없앨 때는 둘이 같다(PostVideoRefreshService)
data class PostOGImageChangedEvent(
    val postId: UUID,
    val previousOGImage: String?,
    val ogImage: String?,
)

/**
 * 글이 지워질 때 post가 내는 이벤트(docs/plans/2026-11-16-be-structure-stage2.md PR-8). member의 MemberEvents.kt와
 * 같은 방식이다 - post는 그 글에 딸린 다른 패키지의 데이터를 모르고 "곧 지운다"고만 알린다. 듣는 쪽은 `@EventListener`라
 * 발행한 스레드·트랜잭션 안에서 바로 실행되고, 실패하면 예외가 올라와 글 삭제가 되돌려진다.
 */

/**
 * 글 행을 지우기 **직전**에 낸다. 댓글 행·좋아요·북마크는 DB의 ON DELETE CASCADE가 지우므로 듣는 쪽이 필요 없고, DB가
 * 지워 주지 않는 것(댓글 본문에 든 스토리지 이미지)만 정리한다. 삭제 SQL이 DB에 나간 뒤에는 댓글 행이 이미 없어 이미지 URL을
 * 읽을 수 없다 - JPA가 삭제를 커밋 직전까지 미루는 데 기대지 않도록 delete를 부르기 전에 낸다.
 */
data class PostDeletingEvent(val postId: UUID)
