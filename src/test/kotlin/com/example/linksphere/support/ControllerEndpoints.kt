package com.example.linksphere.support

import org.junit.jupiter.api.Assertions.assertTrue
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.type.filter.AnnotationTypeFilter
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.lang.reflect.AnnotatedElement
import java.lang.reflect.Method

internal const val BASE_PACKAGE = "com.example.linksphere"

// 스캔이 아무것도 못 찾아 조용히 통과하는 것을 막는 하한선 - 정확한 개수가 아니다(2026-10 기준 엔드포인트 50여 개).
internal const val MINIMUM_ENDPOINT_COUNT = 40

/** 모든 컨트롤러의 엔드포인트. Spring 컨텍스트 없이 클래스패스만 훑는다. */
internal fun endpoints(): List<Pair<Class<*>, Method>> {
    val scanner = ClassPathScanningCandidateComponentProvider(false)
    scanner.addIncludeFilter(AnnotationTypeFilter(RestController::class.java))
    val endpoints =
        scanner.findCandidateComponents(BASE_PACKAGE)
            .mapNotNull { it.beanClassName }
            .map { Class.forName(it) }
            .sortedBy { it.name }
            .flatMap { controller ->
                controller.declaredMethods
                    .filter { !it.isSynthetic && AnnotatedElementUtils.hasAnnotation(it, RequestMapping::class.java) }
                    .sortedBy { it.name }
                    .map { controller to it }
            }

    assertTrue(
        endpoints.size >= MINIMUM_ENDPOINT_COUNT,
        "엔드포인트를 최소 $MINIMUM_ENDPOINT_COUNT 개 찾아야 하는데 ${endpoints.size}개만 찾았다. BASE_PACKAGE($BASE_PACKAGE)를 확인한다.",
    )
    return endpoints
}

internal fun pathsOf(controller: Class<*>, method: Method): List<String> {
    fun paths(element: AnnotatedElement) = AnnotatedElementUtils.findMergedAnnotation(element, RequestMapping::class.java)?.path?.toList().orEmpty().ifEmpty { listOf("") }

    return paths(controller).flatMap { base -> paths(method).map { "/" + (base + it).trimStart('/') } }
}
