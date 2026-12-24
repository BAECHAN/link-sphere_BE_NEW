package com.example.linksphere.global.exception

/** 봇이 읽을 출처로 쓸 수 없는 주소. 관리자 화면이 [code]로 안내를 고른다. 주소 자체가 잘못됐거나 내부망이면 [InvalidUrlException]이다. */
class InvalidFeedException(val code: String, message: String) : RuntimeException(message) {
    companion object {
        /** 접속하지 못했거나 오류로 답함 */
        const val FEED_UNREACHABLE = "FEED_UNREACHABLE"

        /** 열리지만 피드가 아니고, 페이지에 적힌 피드도 없음. 유튜브면 채널 주소가 아니거나 없는 채널 */
        const val FEED_NOT_DETECTED = "FEED_NOT_DETECTED"

        /** 피드에 글이 없거나, 채널의 최근 영상 가운데 3분을 넘는 것이 없음 */
        const val FEED_EMPTY = "FEED_EMPTY"
    }
}
