package com.example.linksphere

import jakarta.annotation.PostConstruct
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import java.util.TimeZone

// 애플리케이션 진입점
@SpringBootApplication
class LinkSphereBeApplication {

    // 로그에 찍히는 시각을 서울로 맞춘다. 저장하고 보내는 시각은 Instant라 이 값의 영향을 받지 않는다
    @PostConstruct
    fun started() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"))
    }
}

fun main(args: Array<String>) {
    runApplication<LinkSphereBeApplication>(*args)
}
