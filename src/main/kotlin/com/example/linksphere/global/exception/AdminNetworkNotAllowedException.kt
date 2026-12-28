package com.example.linksphere.global.exception

/** 관리자 사이트에 허용하지 않은 인터넷 주소다. [clientNetwork]는 목록에 넣을 단위로 바꾼 요청자의 주소이고, 알 수 없으면 null이다. */
class AdminNetworkNotAllowedException(val clientNetwork: String?) : RuntimeException("This network is not allowed")
