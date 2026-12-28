package com.example.linksphere.global.exception

/** 관리자의 복구 코드가 틀렸거나 이미 썼다. */
class InvalidRecoveryCodeException : RuntimeException("Invalid recovery code")
