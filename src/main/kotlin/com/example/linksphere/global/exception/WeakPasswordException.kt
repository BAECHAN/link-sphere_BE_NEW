package com.example.linksphere.global.exception

/** 새로 정한 비밀번호가 추측하기 쉽다(PasswordStrengthPolicy). 어느 기준에 걸렸는지는 싣지 않는다 - 화면이 한 문구로 안내한다. */
class WeakPasswordException : RuntimeException("Password is too easy to guess")
