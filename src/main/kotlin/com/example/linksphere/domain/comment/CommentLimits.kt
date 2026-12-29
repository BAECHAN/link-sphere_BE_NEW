package com.example.linksphere.domain.comment

/**
 * 댓글 등록·답글·수정이 공유하는 한도. CommentService가 검사하고, 요청 하나의 한도는 CreateCommentRequest가 같은 값을 OpenAPI 스펙에
 * 싣는다(FE는 손으로 둔 상수를 스펙 값과 테스트로 대조한다 - docs/BE-ARCHITECTURE.md §7-12).
 */
object CommentLimits {

    const val MAX_IMAGES = 5

    // UTF-8 바이트 기준. CloudFront WAF(AWSManagedRulesCommonRuleSet의 SizeRestrictions_BODY,
    // 기본값 그대로 유지 - 커스텀 크기 룰은 CloudFront Pro 플랜 전용이라 이 계정에서 못 만든다)가
    // 요청 바디 8,192바이트 초과를 403(HTML)으로 차단하므로, 앱이 먼저 400으로 되돌려 사용자가
    // 이유를 알 수 있게 한다 - WAF 차단은 앱 에러 처리를 전혀 타지 못한다. 6,000바이트는 이미지
    // URL 5개(~650B)·JSON 봉투를 더해도 8,192B 벽에 여유 있게 들어가도록 잡은 값이다.
    // 스펙에는 x-max-bytes 확장으로 실린다(JSON Schema에 바이트 키워드가 없다). FE는 이 값을 손으로 둔
    // MAX_COMMENT_CONTENT_BYTES와 테스트로 대조한다.
    const val MAX_CONTENT_BYTES = 6_000

    // 글 하나에 달 수 있는 댓글의 한도(2026-12-29 사용자 결정, docs/plans/2026-12-29-usage-limits.md). 댓글 목록은 한 글의 것을 한 번에
    // 모두 보내는데 Lambda 응답은 6MB를 넘을 수 없다. 개수만 막으면 긴 댓글로, 합계만 막으면 짧은 댓글로 응답이 커져 둘 다 본다.
    // 답글도 세고, 지운 댓글과 숨긴 댓글은 세지 않는다 - 운영자가 도배 댓글을 숨기면 자리가 다시 난다.
    // 세고 나서 넣기 때문에 동시 요청으로 조금 넘을 수 있다(잠그지 않는다). 정할 때 가장 많은 글이 45개, 약 10KB였다.
    const val MAX_COMMENTS_PER_POST = 500

    // UTF-8 바이트 기준
    const val MAX_TOTAL_CONTENT_BYTES_PER_POST = 500_000
}
