package com.example.linksphere.architecture

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * 인터넷 주소로 횟수를 세는 키는 `IPBucketKey.resolve`로만 만든다. `"signup:ip:$ip"`처럼 직접 이으면 IPv6 주소가 전체 그대로 들어가
 * 묶이지 않는데, 겉으로는 한도가 있는 것처럼 보여 눈에 띄지 않는다. 문자열 안의 글자라 바이트코드로는 가리기 어려워 소스 텍스트를 본다.
 * Gradle 테스트의 작업 디렉터리는 프로젝트 루트다.
 *
 * 못 막는 것: `:ip:`가 아닌 다른 글자로 이은 키 - 리뷰로 본다.
 */
class IPBucketKeyUsageTest {

    private val sourceRoot = File("src/main/kotlin")
    private val allowedFile = "IPBucketKey.kt"

    // 스캔이 아무것도 못 읽어 조용히 통과하는 것을 막는 하한선 - 정확한 개수가 아니다.
    private val minimumFileCount = 100

    private val handmadeKey = Regex(""":ip:(\$|"\s*\+)""")

    @Test
    fun `인터넷 주소로 세는 키를 직접 잇지 않는다`() {
        val files = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

        assertTrue(
            files.size >= minimumFileCount,
            "Kotlin 소스를 최소 $minimumFileCount 개 읽어야 하는데 ${files.size}개만 읽었다. " +
                "작업 디렉터리(${File("").absolutePath})와 sourceRoot($sourceRoot)를 확인한다.",
        )

        val violations =
            files.filter { it.name != allowedFile }.sortedBy { it.path }.flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    if (handmadeKey.containsMatchIn(line)) "${file.relativeTo(sourceRoot)}:${index + 1}: ${line.trim()}" else null
                }
            }

        assertTrue(
            violations.isEmpty(),
            buildString {
                appendLine("인터넷 주소로 세는 키를 직접 이은 곳이 ${violations.size}건 있다 - IPBucketKey.resolve(\"<이름>\", clientIP)로 바꾼다:")
                violations.forEach { appendLine("  - $it") }
            },
        )
    }
}
