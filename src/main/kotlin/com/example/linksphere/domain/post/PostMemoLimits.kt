package com.example.linksphere.domain.post

/**
 * 글 등록·수정과 메모 저장 API가 공유하는 메모 입력 한도. PostMemoService가 검사하고, PostCreateRequest·PostUpdateRequest·
 * PostMemoUpdateRequest가 같은 값을 OpenAPI 스펙에 싣는다(FE는 손으로 둔 상수를 스펙 값과 테스트로 대조한다 - docs/BE-ARCHITECTURE.md §7-12).
 */
object PostMemoLimits {

    // 짧은 메모를 적는 칸이고 줄바꿈도 한 글자로 센다(2026-12-23 사용자 결정, docs/plans/2026-12-23-post-memo-any-post.md). 앞뒤 공백을 뗀 뒤
    // 문자(코드포인트) 수로 센다. DB 컬럼(post_memos.content varchar(200))도 같은 값이라 늘리려면 마이그레이션이 필요하다.
    const val MAX_LENGTH = 200
}
