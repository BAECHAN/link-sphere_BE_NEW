package com.example.linksphere.global.exception

/** 봇이 읽을 출처로 쓸 수 없는 주소. 관리자 화면이 [code]로 안내를 고른다. 주소 자체가 잘못됐거나 내부망이면 [InvalidUrlException]이다. */
class InvalidFeedException(val code: ErrorCode, message: String) : RuntimeException(message)
