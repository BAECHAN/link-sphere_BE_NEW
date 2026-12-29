package com.example.linksphere.domain.interaction

/**
 * 북마크 폴더의 한도. BookmarkFolderService가 검사한다. 이름 길이는 CreateBookmarkFolderRequest·
 * UpdateBookmarkFolderRequest가 같은 값을 OpenAPI 스펙에 싣는다(FE는 손으로 둔 상수를 스펙 값과 테스트로 대조한다 -
 * docs/BE-ARCHITECTURE.md §7-12).
 */
object BookmarkFolderLimits {

    // 화면에서 거의 잘리지 않게 정한 상한. 이름은 어절 단위로 줄바꿈하고 사이드바·모바일 카드는 2줄에서 말줄임하는데,
    // 15자면 가장 좁은 자리(360px 폰의 폴더 카드)에서도 보통 2줄에 들어간다. 폴더 화면 제목은 자르지 않는다
    // (FE docs/BOOKMARK.md "폴더 이름 길이" 2026-10-27, "폴더 이름 줄 수" 2026-10-28).
    // 앞뒤 공백을 뗀 뒤 문자(코드포인트) 수로 센다 - 스펙의 maxLength는 이 셈법까지 담지 못해 값만 같다.
    // DB 컬럼(bookmark_folders.name varchar(100))은 그대로라 이미 저장된 16~100자 이름도 읽을 수 있다.
    const val MAX_NAME_LENGTH = 15

    // 한 회원이 만들 수 있는 폴더 수(2026-12-29 사용자 결정, docs/plans/2026-12-29-usage-limits.md). 폴더 목록은 나누지 않고 한 번에
    // 모두 보내고 그린다. 정할 때 가장 많은 회원이 27개였다. FE 문구에도 이 숫자가 있어 함께 고친다.
    // 세고 나서 넣기 때문에 동시 요청으로 몇 개 넘을 수 있다(BookmarkLimits와 같이 잠그지 않는다).
    const val MAX_FOLDERS_PER_MEMBER = 200
}
