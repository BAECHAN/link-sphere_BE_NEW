package com.example.linksphere.domain.linkpreview

/**
 * 외부 페이지와 피드에서 읽은 값의 길이 상한(2026-12-27 사용자 결정, docs/plans/2026-12-27-link-metadata-length-limit.md).
 * DB 칸은 text라 길이를 막지 않고, 목록 API는 이 값들을 글 50개만큼 한 응답에 담는다. 정할 때 저장된 글 503개의 가장 긴 값은
 * 제목 230자, 설명 912자, 그림 주소 863자였다.
 */
object LinkPreviewLimits {

    const val MAX_TITLE_LENGTH = 300

    const val MAX_DESCRIPTION_LENGTH = 1_000

    // 주소는 자르면 열리지 않으므로 넘으면 버린다. 프로필 사진 주소(MemberDTO)와 같은 값이다
    const val MAX_IMAGE_URL_LENGTH = 2_048

    private const val ELLIPSIS = "…"

    /** [maxLength]자를 넘으면 말줄임표까지 합쳐 그 안에 들게 줄인다. */
    fun truncate(text: String, maxLength: Int): String {
        if (text.length <= maxLength) {
            return text
        }

        // 이모지는 Char 두 개라 자르는 자리에 걸리면 앞쪽 반이 남는다. 그 반쪽도 버린다
        val kept = text.take(maxLength - ELLIPSIS.length).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }

        return kept + ELLIPSIS
    }
}
