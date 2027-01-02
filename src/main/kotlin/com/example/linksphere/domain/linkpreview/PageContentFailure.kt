package com.example.linksphere.domain.linkpreview

import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.InvalidUrlException
import java.net.SocketTimeoutException
import java.net.http.HttpTimeoutException

/** 링크에서 본문을 얻지 못한 이유. */
enum class PageContentFailure {
    SITE_BLOCKED, // 사이트가 접속을 막았다
    SITE_TIMEOUT, // 사이트가 제때 응답하지 않았다
    PAGE_NOT_FOUND, // 없는 페이지이거나 없는 주소다
    SITE_ERROR, // 그 밖의 이유로 열지 못했다
    CONTENT_TOO_SHORT, // 페이지는 열렸지만 글자가 모자란다
    ;

    companion object {
        fun from(statusCode: Int): PageContentFailure = when (statusCode) {
            401, 403, 429, 451 -> SITE_BLOCKED
            404, 410 -> PAGE_NOT_FOUND
            408, 504 -> SITE_TIMEOUT
            else -> SITE_ERROR
        }

        fun from(exception: Exception): PageContentFailure = when {
            // 응답을 기다리다 끊기면 앞의 것, 본문을 받다 끊기면 뒤의 것이다
            exception is HttpTimeoutException || exception is SocketTimeoutException -> SITE_TIMEOUT
            exception is InvalidUrlException && exception.code == ErrorCode.URL_UNRESOLVABLE -> PAGE_NOT_FOUND
            else -> SITE_ERROR
        }
    }
}
