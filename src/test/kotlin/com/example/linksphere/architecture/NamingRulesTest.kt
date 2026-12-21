package com.example.linksphere.architecture

import com.example.linksphere.domain.post.LikedPostIds
import com.example.linksphere.global.common.KeysetSlice
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.event.EventListener
import org.springframework.data.repository.Repository
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.RestController
import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.jvm.kotlinFunction

/**
 * 함수 이름, 약어 표기, 클래스 접미사, 이벤트 규칙(docs/BE-ARCHITECTURE.md §3 "함수 이름"·"약어 표기"·"이벤트"·"역할 접미사"). 이름이 하는 약속(없을 수 있는지, Boolean인지,
 * 예외를 던지는지)이 반환형과 어긋나지 않는지 본다. Kotlin nullability를 봐야 해서 ControllerSignatureRulesTest처럼 리플렉션으로
 * 검사한다. private 함수와 파일 최상위 함수도 본다. 이름에 `Job`이 든 함수도 막는다.
 * 약어 표기는 클래스와 필드를 모든 패키지에서, 함수와 매개변수를 아래 "보지 않는 곳"을 뺀 곳에서 본다.
 *
 * 보지 않는 곳: 컨트롤러(함수 이름이 공개 스펙에 실릴 수 있다), 저장소(Spring Data가 이름을 문법으로 읽는다), `tools/`(1회성 도구),
 * `global/config`와 루트(프레임워크가 이름을 정한다).
 *
 * 못 막는 것: `require…`·`validate…`가 정말 예외를 던지는지, `get…`이 없을 때 예외를 던지는지는 반환형에 드러나지 않는다 - 리뷰로 본다.
 * 지역 변수의 약어 표기는 리플렉션으로 보이지 않는다. 이벤트 이름이 정말 일어난 일을 뜻하는지도 리뷰로 본다.
 */
class NamingRulesTest {

    private val basePackage = "com.example.linksphere"
    private val docFile = File("docs/BE-ARCHITECTURE.md")

    // null을 돌려주지만 이름을 유지하는 get - 컨트롤러 전체가 `getUserId() ?: throw …`로 쓴다(2026-12-19 사용자 결정)
    private val nullableGetters = setOf("SecurityUtilsKt.getUserId", "SecurityUtilsKt.getSessionFamilyId")

    // 목록을 다른 값과 함께 담은 타입. 안의 목록이 빌 수 있어 find가 돌려줘도 된다
    private val listWrappers: Set<KClass<*>> = setOf(KeysetSlice::class, LikedPostIds::class)

    // 스캔이 아무것도 못 찾아 조용히 통과하는 것을 막는 하한선 - 정확한 개수가 아니다(2026-12 기준 함수 1,200개 이상, 빈 71개, *Service 26개,
    // 이벤트를 받는 함수 12개, 이벤트 7개. 함수에는 data class의 copy처럼 컴파일러가 만든 것도 든다)
    private val minimumFunctionCount = 800
    private val minimumBeanCount = 40
    private val minimumServiceCount = 20
    private val minimumListenerCount = 8
    private val minimumEventCount = 5

    // 컴파일러가 만든 익명 클래스(`…$$inlined$compareBy$1`)는 뺀다 - 이름을 우리가 짓지 않고, 바깥 클래스 정보가 맞지 않아
    // 리플렉션이 IncompatibleClassChangeError를 낸다
    private val anonymousClassName = Regex("""\$\d+$""")

    // `OgThumbnail`은 걸리고 `OGThumbnail`, 맨 앞의 `ogImage`, 글자만 겹치는 `Description`은 걸리지 않는다. 새 두 글자 약어를 쓰기 시작하면
    // 여기에 더한다. `Id`는 넣지 않는다(API 필드 이름과 이어진 예외)
    private val lowercasedAcronym = Regex("(Ai|Og|Gc|Ip|Db|Ld)(?![a-z])")

    private val allClasses: List<JavaClass> by lazy {
        ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages(basePackage).toList()
    }

    private val classes: List<JavaClass> by lazy { allClasses.filter(::isChecked) }

    private val functions: List<NamedFunction> by lazy {
        val found =
            classes
                .filterNot { anonymousClassName.containsMatchIn(it.name) }
                .flatMap { javaClass ->
                    javaClass.reflect().declaredMethods
                        .filterNot { it.isSynthetic }
                        .mapNotNull { it.kotlinFunction }
                        .map { NamedFunction("${javaClass.simpleName}.${it.name}", javaClass.name, it) }
                }.sortedBy { it.label }

        assertTrue(
            found.size >= minimumFunctionCount,
            "함수를 최소 $minimumFunctionCount 개 찾아야 하는데 ${found.size}개만 찾았다. basePackage($basePackage)를 확인한다.",
        )
        found
    }

    @Test
    fun `find는 없을 수 있는 값을 돌려준다`() {
        val violations = functions.named("find").filterNot { it.type.isMarkedNullable || it.type.isList() || it.type.classifier in listWrappers }

        assertNoViolations(violations, "find…는 null이나 빈 목록을 돌려준다. 반드시 있는 값이면 get…으로 바꾼다")
    }

    @Test
    fun `get은 반드시 있는 값을 돌려준다`() {
        val violations = functions.named("get").filter { it.type.isMarkedNullable && it.label !in nullableGetters }

        assertNoViolations(violations, "get…은 null을 돌려주지 않는다. 없을 수 있으면 find…로 바꾼다")
    }

    @Test
    fun `get이 목록을 돌려주면 화면에 보낼 응답이다`() {
        val violations = functions.named("get").filter { it.type.isList() && !it.type.holdsResponses() }

        assertNoViolations(violations, "get…은 *Response 목록만 돌려준다. 다른 코드가 쓸 데이터면 find…로 바꾼다")
    }

    @Test
    fun `is와 has는 Boolean을 돌려준다`() {
        val violations = (functions.named("is") + functions.named("has")).filter { it.type.classifier != Boolean::class || it.type.isMarkedNullable }

        assertNoViolations(violations, "is…·has…는 Boolean만 돌려준다. 응답 객체를 돌려주면 check…로 바꾼다")
    }

    @Test
    fun `check는 확인한 결과를 돌려준다`() {
        val violations = functions.named("check").filter { it.type.classifier == Unit::class }

        assertNoViolations(violations, "예외만 던지면 check… 대신 require…(권한·상태·한도)나 validate…(입력값)를 쓴다")
    }

    @Test
    fun `assert로 시작하는 함수를 만들지 않는다`() {
        assertNoViolations(functions.named("assert"), "assert… 대신 require…(권한·상태·한도)나 validate…(입력값)를 쓴다")
    }

    // 잡 처리기가 부르는 함수는 잡 밖(백필 도구)에서도 부른다 - 누가 부르는지가 아니라 하는 일로 이름 짓는다(2026-12-21 사용자 결정).
    // 잡 자체를 다루는 global/job은 보지 않는다
    @Test
    fun `함수 이름에 Job을 넣지 않는다`() {
        val violations = functions.filterNot { it.owner.startsWith("$basePackage.global.job.") }.filter { it.name.contains("job", ignoreCase = true) }

        assertNoViolations(violations, "함수 이름은 누가 부르는지가 아니라 하는 일로 짓는다. Job이라는 말은 *JobHandler 같은 클래스 이름과 global/job에만 쓴다")
    }

    // Kotlin 공식 규칙: 두 글자 약어는 두 글자 모두 대문자(https://kotlinlang.org/docs/coding-conventions.html, 2026-12-21 사용자 결정)
    @Test
    fun `두 글자 약어는 모두 대문자로 쓴다`() {
        val classNames = allClasses.map { it.simpleName }
        val fieldNames = allClasses.flatMap { javaClass -> javaClass.fields.map { "${javaClass.simpleName}.${it.name}" to it.name } }
        val functionNames = functions.map { it.label to it.name }
        val parameterNames = functions.flatMap { function -> function.parameterNames.map { "${function.label}($it)" to it } }
        val violations =
            (classNames.map { it to it } + fieldNames + functionNames + parameterNames)
                .filter { (_, name) -> lowercasedAcronym.containsMatchIn(name) }
                .map { (label, _) -> label }
                .distinct()
                .sorted()

        assertTrue(
            violations.isEmpty(),
            "두 글자 약어의 둘째 글자를 소문자로 쓴 이름이 ${violations.size}개 있다. `OGThumbnail`처럼 모두 대문자로 쓴다" +
                "(${docFile.path} §3 \"약어 표기\"):\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    @Test
    fun `빈의 이름은 문서의 역할 접미사 표에 있는 접미사로 끝난다`() {
        val suffixes = documentedSuffixes()
        val beans = classes.filter { it.isAnnotatedWith(Component::class.java) || it.isAnnotatedWith(Service::class.java) }.map { it.simpleName }.sorted()
        val violations = beans.filter { bean -> suffixes.none { bean.endsWith(it) } }

        assertTrue(beans.size >= minimumBeanCount, "빈을 최소 $minimumBeanCount 개 찾아야 하는데 ${beans.size}개만 찾았다.")
        assertTrue(
            violations.isEmpty(),
            "${docFile.path} \"역할 접미사\" 표에 없는 접미사를 쓴 빈이 있다. 표의 접미사로 바꾸거나, 새 역할이면 표에 뜻과 함께 먼저 더한다:\n" +
                violations.joinToString("\n") { "  - $it" },
        )
    }

    // 두 어노테이션은 동작이 같아 무엇을 붙일지 매번 고르게 된다 - 이름으로 정한다(2026-12-21 사용자 결정)
    @Test
    fun `이름이 Service로 끝나는 빈에만 @Service를 붙인다`() {
        val beans = classes.filter { it.isAnnotatedWith(Component::class.java) || it.isAnnotatedWith(Service::class.java) }
        val violations = beans.filter { it.simpleName.endsWith("Service") != it.isAnnotatedWith(Service::class.java) }.map { it.simpleName }.sorted()

        assertTrue(beans.size >= minimumBeanCount, "빈을 최소 $minimumBeanCount 개 찾아야 하는데 ${beans.size}개만 찾았다.")
        assertTrue(
            violations.isEmpty(),
            "이름이 Service로 끝나면 @Service, 아니면 @Component를 붙인다(${docFile.path} §3 \"역할 접미사\"):\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    // 밖으로 나가는 느린 호출인지 부르는 쪽에서 이름으로 알게 한다(2026-12-21 사용자 결정). Firebase는 넣지 않는다 - FcmService는
    // 알림을 보내면서 DB의 토큰도 지우는 업무 처리라 *Service가 맞다
    @Test
    fun `이름이 Service로 끝나는 클래스는 외부 호출 도구를 직접 쓰지 않는다`() {
        val services = classes.filter { it.simpleName.endsWith("Service") }
        val violations =
            services
                .filter { service -> service.directDependenciesFromSelf.any { usesExternalCallTool(it.targetClass) } }
                .map { it.simpleName }
                .sorted()

        assertTrue(services.size >= minimumServiceCount, "*Service를 최소 $minimumServiceCount 개 찾아야 하는데 ${services.size}개만 찾았다.")
        assertTrue(
            violations.isEmpty(),
            "외부 서비스를 부르는 클래스는 *Client로 이름 짓는다(${docFile.path} §3 \"역할 접미사\"):\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    // handle…은 예외 처리(GlobalExceptionHandler), on…은 이벤트로 가른다. @TransactionalEventListener는 @EventListener를 품고 있어 함께
    // 걸린다(2026-12-21 사용자 결정)
    @Test
    fun `이벤트를 받는 함수의 이름은 on과 이벤트 이름이다`() {
        val listeners = classes.flatMap { it.methods }.filter { it.isMetaAnnotatedWith(EventListener::class.java) }
        val violations =
            listeners
                .map { listener -> listener to listener.rawParameterTypes.firstOrNull()?.simpleName?.removeSuffix("Event")?.let { "on$it" } }
                .filter { (listener, expected) -> listener.name != expected }
                .map { (listener, expected) -> "${listener.owner.simpleName}.${listener.name} -> $expected" }
                .sorted()

        assertTrue(listeners.size >= minimumListenerCount, "이벤트를 받는 함수를 최소 $minimumListenerCount 개 찾아야 하는데 ${listeners.size}개만 찾았다.")
        assertTrue(
            violations.isEmpty(),
            "이벤트를 받는 함수는 on + 이벤트 이름(끝의 Event는 뺌)으로 짓는다(${docFile.path} §3 \"이벤트\"):\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    // 한 기능이 바깥에 무엇을 알리는지 파일 하나로 보이게 한다(2026-12-21 사용자 결정). 잡에만 넘기는 *JobEvent는 알리는 것이 아니라 뺀다
    @Test
    fun `이벤트는 그 기능의 Events 파일에 둔다`() {
        val events = classes.filter { it.simpleName.endsWith("Event") && !it.simpleName.endsWith("JobEvent") }
        val violations =
            events
                .map { event -> Triple(event.simpleName, event.source.flatMap { it.fileName }.orElse(null), eventsFileName(event)) }
                .filter { (_, actual, expected) -> actual != expected }
                .map { (name, actual, expected) -> "$name: $actual -> $expected" }
                .sorted()

        assertTrue(events.size >= minimumEventCount, "이벤트를 최소 $minimumEventCount 개 찾아야 하는데 ${events.size}개만 찾았다.")
        assertTrue(
            violations.isEmpty(),
            "알리는 이벤트는 그 기능의 <기능>Events.kt에 모은다(${docFile.path} §3 \"이벤트\"):\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    // 예외 목록에 이미 없어진 항목이 남으면 같은 이름이 다시 생겨도 조용히 통과한다(ModuleBoundaryRulesTest와 같은 방식)
    @Test
    fun `예외 목록의 항목은 모두 실제로 쓰인다`() {
        val staleGetters = nullableGetters - functions.named("get").filter { it.type.isMarkedNullable }.map { it.label }.toSet()
        val staleWrappers = listWrappers - functions.named("find").map { it.type.classifier }.toSet()

        assertTrue(staleGetters.isEmpty() && staleWrappers.isEmpty(), "쓰이지 않는 예외가 남아 있다 - 목록에서 지운다: $staleGetters $staleWrappers")
    }

    private class NamedFunction(val label: String, val owner: String, function: KFunction<*>) {
        val name: String = function.name
        val type: KType = function.returnType
        val parameterNames: List<String> = function.parameters.mapNotNull { it.name }
    }

    private fun isChecked(javaClass: JavaClass): Boolean {
        val segments = javaClass.packageName.removePrefix(basePackage).split(".").filter { it.isNotEmpty() }
        val outermost = generateSequence(javaClass) { it.enclosingClass.orElse(null) }.last()

        return segments.firstOrNull() in setOf("domain", "global", "infra") &&
            segments.take(2) != listOf("global", "config") &&
            !outermost.isAnnotatedWith(RestController::class.java) &&
            !outermost.isAssignableTo(Repository::class.java) &&
            !outermost.simpleName.endsWith("RepositoryCustom") &&
            !outermost.simpleName.endsWith("RepositoryImpl")
    }

    private fun usesExternalCallTool(target: JavaClass): Boolean = target.name == "org.springframework.web.client.RestClient" ||
        target.packageName.startsWith("software.amazon.awssdk") ||
        target.packageName.startsWith("java.net.http")

    // domain.post -> PostEvents.kt
    private fun eventsFileName(event: JavaClass): String = event.packageName.substringAfterLast(".").replaceFirstChar(Char::uppercase) + "Events.kt"

    // `findById`·`check`는 걸리고 `issue`·`finder`처럼 글자만 겹치는 이름은 걸리지 않는다
    private fun List<NamedFunction>.named(verb: String): List<NamedFunction> = filter { Regex("$verb([A-Z].*)?").matches(it.name) }

    private fun KType.isList(): Boolean = (classifier as? KClass<*>)?.let { it.isSubclassOf(Collection::class) || it.isSubclassOf(Map::class) } == true

    private fun KType.holdsResponses(): Boolean = (arguments.lastOrNull()?.type?.classifier as? KClass<*>)?.simpleName?.endsWith("Response") == true

    // "### 역할 접미사" 절에 있는 표의 첫 칸에서 `*Assembler`처럼 적힌 접미사를 읽는다 - 목록을 여기에 또 적으면 문서와 어긋난다
    private fun documentedSuffixes(): Set<String> {
        val section = docFile.readText().substringAfter("### 역할 접미사", "").substringBefore("\n---")
        val suffixes =
            section.lines()
                .filter { it.startsWith("| `*") }
                .flatMap { row -> Regex("""`\*(\w+)`""").findAll(row.split("|")[1]).map { it.groupValues[1] } }
                .toSet()

        assertTrue(suffixes.isNotEmpty(), "${docFile.path}에서 \"역할 접미사\" 표를 찾지 못했다.")
        return suffixes
    }

    private fun assertNoViolations(violations: List<NamedFunction>, howToFix: String) {
        assertTrue(
            violations.isEmpty(),
            buildString {
                appendLine("이름 규칙을 어긴 함수가 ${violations.size}개 있다(docs/BE-ARCHITECTURE.md §3 \"함수 이름\"):")
                violations.forEach { appendLine("  - ${it.label}: ${it.type}") }
                appendLine()
                appendLine(howToFix)
            },
        )
    }
}
