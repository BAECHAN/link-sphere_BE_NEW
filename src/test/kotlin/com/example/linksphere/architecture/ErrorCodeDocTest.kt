package com.example.linksphere.architecture

import com.example.linksphere.global.exception.ErrorCode
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * docs/BE-ARCHITECTURE.md §4 "code 표"가 [ErrorCode] 목록과 같은지 본다. 표는 사람이 적으므로 코드를 더하거나 상태를 바꾸고
 * 표를 빠뜨리면 낡는다. 표에는 예외 이름과 설명도 있어 생성하지 않고 대조만 한다(PackageGraphDocTest와 같다).
 * Gradle 테스트의 작업 디렉터리는 프로젝트 루트다.
 */
class ErrorCodeDocTest {

    private val docFile = File("docs/BE-ARCHITECTURE.md")
    private val sectionTitle = "### code 표"
    private val sourceRoot = File("src/main/kotlin")

    // 표나 소스를 못 읽어 조용히 통과하는 것을 막는 하한선 - 정확한 개수가 아니다(2027-01 기준 코드 56개, 소스 300여 개).
    private val minimumCodeCount = 50
    private val minimumFileCount = 100

    private val codePattern = Regex("""`([A-Z][A-Z0-9_]+)`""")
    private val codeLiteralPattern = Regex("""(\bcode\s*(:\s*String\s*)?=|"code"\s+to)\s*"[A-Z][A-Z0-9_]*"""")

    @Test
    fun `문서의 code 표가 ErrorCode 목록과 같다`() {
        val documented = documentedStatuses()
        val documentedCodes = documented.map { it.first }.toSet()

        assertTrue(
            documentedCodes.size >= minimumCodeCount,
            "code를 최소 $minimumCodeCount 개 읽어야 하는데 ${documentedCodes.size}개만 읽었다. ${docFile.path}의 \"$sectionTitle\" 절과 표 모양(예외 | HTTP | code)을 확인한다.",
        )

        val statuses = ErrorCode.entries.associate { it.name to it.status.value() }
        val missing = statuses.filterKeys { it !in documentedCodes }
        val unknown = documented.filter { (code, _) -> code !in statuses }
        val mismatched = documented.filter { (code, status) -> code in statuses && statuses[code] != status }

        assertTrue(
            missing.isEmpty() && unknown.isEmpty() && mismatched.isEmpty(),
            buildString {
                appendLine("${docFile.path} \"$sectionTitle\"가 ErrorCode와 다르다.")
                missing.forEach { (code, status) -> appendLine("  - 표에 없음: $code ($status) → 행을 더한다") }
                unknown.forEach { (code, status) -> appendLine("  - ErrorCode에 없음: $code ($status) → 표에서 지우거나 ErrorCode에 더한다") }
                mismatched.forEach { (code, status) -> appendLine("  - 상태가 다름: $code - 표 $status, ErrorCode ${statuses[code]}") }
            },
        )
    }

    // 목록을 거치지 않고 글자로 적으면 위 대조가 그 코드를 모른다.
    @Test
    fun `오류 code를 글자로 적지 않는다`() {
        val files = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

        assertTrue(
            files.size >= minimumFileCount,
            "Kotlin 소스를 최소 $minimumFileCount 개 읽어야 하는데 ${files.size}개만 읽었다. 작업 디렉터리(${File("").absolutePath})를 확인한다.",
        )

        val violations =
            files.sortedBy { it.path }.flatMap { file ->
                val text = file.readText()
                codeLiteralPattern.findAll(text).map { match ->
                    val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                    "${file.relativeTo(sourceRoot)}:$line: ${match.value}"
                }
            }

        assertTrue(
            violations.isEmpty(),
            buildString {
                appendLine("오류 code를 글자로 적은 곳이 ${violations.size}건 있다 - ErrorCode에 더하고 그 값을 쓴다:")
                violations.forEach { appendLine("  - $it") }
            },
        )
    }

    // 상태 칸이 숫자가 아닌 행은 Spring이 상태를 정하는 예외라 목록에 없는 code가 적혀 있다.
    private fun documentedStatuses(): List<Pair<String, Int>> = docFile.readText()
        .substringAfter("$sectionTitle\n", "")
        .lineSequence()
        .takeWhile { !it.startsWith("#") && it != "---" }
        .filter { it.startsWith("|") }
        .map { row -> row.trim('|').split("|") }
        .filter { it.size == 3 }
        .flatMap { (_, status, codes) ->
            val value = status.trim().toIntOrNull()
            if (value == null) emptyList() else codePattern.findAll(codes).map { it.groupValues[1] to value }.toList()
        }
        .toList()
}
