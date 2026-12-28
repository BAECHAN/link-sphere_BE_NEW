import org.gradle.kotlin.dsl.support.serviceOf
import java.util.jar.JarFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.spring") version "2.5.0"
    id("org.springframework.boot") version "4.2.1"
    id("io.spring.dependency-management") version "1.1.7"
    kotlin("plugin.jpa") version "2.5.0"
    id("com.gradleup.shadow") version "9.6.1"
    id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
    jacoco
}

// Lambda는 fat JAR(shadowJar)로 배포한다. bootJar와 plain jar는 사용하지 않는다.
tasks.bootJar { enabled = false }
tasks.jar { archiveClassifier.set("") }

tasks.assemble {
    dependsOn("shadowJar")
}

// mergeServiceFiles()는 spring.factories를 처리하지 않는다.
// spring.factories에는 ApplicationContextFactory 등 Spring Boot 핵심 구현체가 등록되어 있으며,
// 누락되면 ApplicationContext 생성 시 비웹 컨텍스트로 폴백된다.
// Spring XML 네임스페이스 핸들러(handlers, schemas)와 자동 설정 목록도 동일하게 append로 병합한다.
// 아래 verifyShadowJar도 이 목록으로 병합 결과를 확인한다.
val shadowAppendedFiles = listOf(
    "META-INF/spring.factories",
    "META-INF/spring.handlers",
    "META-INF/spring.schemas",
    "META-INF/spring.tooling",
    "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports",
    "META-INF/spring/org.springframework.boot.actuate.autoconfigure.web.ManagementContextConfiguration.imports",
)

// 로컬 개발에서만 쓰는 Firebase 서비스 계정 키 파일(git 제외). 운영은 키 없이 인증한다(docs/DEPLOY.md 4-2).
val firebaseKeyFile = "firebase-service-account.json"

// jsoup은 연결 코드가 두 벌이다. Java 11부터 쓰는 새 코드(java.net.http)는 timeout이 요청 하나의 전체 시간이고, 기본 코드
// (HttpURLConnection)는 읽을 때마다 다시 세서 천천히 답하는 사이트를 훨씬 오래 기다린다. 새 코드는 META-INF/versions/11에 있는데 fat JAR은
// 그 폴더를 뺀다(아래 exclude). jsoup은 이 클래스를 이름으로 찾아 있으면 쓰므로, 필요한 클래스만 JAR 루트에 옮겨 담는다.
val extractJsoupVersionedClasses = tasks.register<Sync>("extractJsoupVersionedClasses") {
    description = "jsoup의 Java 11용 연결 클래스를 fat JAR 루트에 담을 수 있게 풀어 둔다."
    val runtimeClasspath = configurations.named("productionRuntimeClasspath")
    val archives = project.serviceOf<ArchiveOperations>()

    from(runtimeClasspath.map { files -> files.filter { it.name.startsWith("jsoup-") }.map { archives.zipTree(it) } }) {
        include("META-INF/versions/11/org/**")
        eachFile { path = path.removePrefix("META-INF/versions/11/") }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("jsoup-versioned"))
}

tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar> {
    from(extractJsoupVersionedClasses)
    archiveClassifier.set("all")
    manifest {
        attributes["Main-Class"] = "com.example.linksphere.LinkSphereBeApplicationKt"
    }

    // 패키징 대상은 runtimeClasspath(기본값)가 아니라 productionRuntimeClasspath 다.
    // Spring Boot 플러그인이 runtimeClasspath.extendsFrom(developmentOnly) 를 걸어두기 때문에
    // 기본값을 쓰면 developmentOnly 의존성(Swagger UI)이 Lambda fat JAR 에 그대로 딸려 들어간다.
    configurations = listOf(
        project.configurations.getByName("productionRuntimeClasspath"),
    )

    // Shadow 9는 같은 경로의 파일을 기본으로 먼저 들어온 하나만 남겨(EXCLUDE) 병합할 파일까지 첫 파일만 남는다 -
    // 그대로 두면 자동 설정 목록이 295줄에서 2줄로 줄었다. 병합 대상만 INCLUDE로 열고 나머지는 Shadow 8처럼 먼저 들어온 것만
    // 둔다(전부 INCLUDE면 commons-logging 클래스 등 20종이 JAR 안에 중복으로 들어간다). https://gradleup.com/shadow/changes/ 9.0.1
    filesMatching(listOf("META-INF/services/**") + shadowAppendedFiles) {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }

    // META-INF/services/** 병합 (SPI 서비스 로더용)
    mergeServiceFiles()

    shadowAppendedFiles.forEach { append(it) }

    // Shadow 9는 의존성 중 하나라도 Multi-Release JAR면 Multi-Release: true를 넣는다. 그러면 Java 17 Lambda가
    // META-INF/versions/의 버전별 클래스(Byte Buddy 등 약 3,000개)를 쓰기 시작한다 - Shadow 8로 만든 JAR와 같게 끈다.
    addMultiReleaseAttribute = false
    // 위 속성을 꺼서 쓰지 않는 파일들인데 압축을 풀면 약 11MB를 차지한다. Lambda의 압축 푼 크기 한도(250MB)에 여유를 두려고 담지 않는다.
    exclude("META-INF/versions/**")

    // 2GB 초과 JAR 지원 (firebase-admin 등 포함 시 필요)
    isZip64 = true

    // 서명 파일 제거 (fat JAR에서 원본 서명은 무효)
    exclude("META-INF/*.SF")
    exclude("META-INF/*.DSA")
    exclude("META-INF/*.RSA")
    // 불필요한 메타 파일 제거로 JAR 크기 최소화
    exclude("META-INF/LICENSE*")
    exclude("META-INF/NOTICE*")
    exclude("META-INF/DEPENDENCIES")
    exclude("META-INF/maven/**")
    exclude("META-INF/proguard/**")
    // protobuf 정의 파일 (firebase-admin 의존성에서 유입, 런타임 불필요)
    exclude("**/*.proto")
    exclude("google/protobuf/**")
    exclude("google/type/**")
    exclude("google/api/**")
    // Swagger UI 정적 에셋 (API 스펙 JSON만 사용, UI HTML/JS 불필요)
    exclude("META-INF/resources/webjars/**")
    // 로컬에 키 파일이 있어도 JAR에는 담지 않는다
    exclude(firebaseKeyFile)

    finalizedBy("verifyShadowJar")
}

// 위 설정이 지켜졌는지 만든 JAR를 열어 확인한다. shadowJar 뒤에 자동으로 돌아 로컬·PR CI(ci.yml)·배포(deploy.yml)가 같은
// 검사를 쓴다. Shadow 9로 옮길 때 기본값 하나로 자동 설정 목록이 295줄에서 2줄이 됐는데도 빌드는 성공했다 - 이런 조용한 손상을
// 배포 전에 막는다(docs/DEPLOY.md "Shadow JAR에서 spring.factories를 append하는 이유").
// - 같은 경로 항목이 두 번 들어가지 않았다(병합 대상 밖까지 INCLUDE면 생긴다)
// - META-INF/services/**와 shadowAppendedFiles가 의존성 JAR들의 같은 파일 줄(주석·빈 줄 제외)을 모두 담았다
// - Multi-Release 속성이 없다(addMultiReleaseAttribute = false)
// - META-INF/versions/ 아래 파일이 없다(위 속성을 꺼서 쓰지 않는데 압축을 풀면 약 11MB다)
// - jsoup의 버전별 클래스가 JAR 루트에 있다(위 extractJsoupVersionedClasses. 빠져도 오류 없이 시간 제한만 느슨해진다)
// - Netty 클래스가 없다(아래 firebase-admin의 exclude. 쓰지 않는데 압축을 풀면 약 7MB다)
// - Firebase 서비스 계정 키 파일이 없다(운영은 키 없이 인증한다. JAR을 받을 수 있는 사람이 키까지 얻지 않게 한다)
tasks.register("verifyShadowJar") {
    description = "shadowJar가 만든 JAR의 중복 항목·병합 파일·Multi-Release 속성·버전별 클래스·jsoup 새 연결 클래스·Netty·Firebase 키 파일을 확인한다."
    group = "verification"
    val fatJar = tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar").flatMap { it.archiveFile }
    val dependencyJars: FileCollection = configurations.productionRuntimeClasspath.get()
    val appendedFiles = shadowAppendedFiles
    val keyFile = firebaseKeyFile
    inputs.file(fatJar)
    inputs.files(dependencyJars)
    doLast {
        fun isMergedEntry(name: String) = (name.startsWith("META-INF/services/") && !name.endsWith("/")) || name in appendedFiles
        fun meaningfulLines(zip: ZipFile, entry: ZipEntry) = zip.getInputStream(entry).bufferedReader().readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val expected = mutableMapOf<String, MutableSet<String>>()

        dependencyJars.filter { it.name.endsWith(".jar") }.forEach { jar ->
            ZipFile(jar).use { zip ->
                zip.entries().asSequence().filter { isMergedEntry(it.name) }.forEach { entry ->
                    expected.getOrPut(entry.name) { mutableSetOf() }.addAll(meaningfulLines(zip, entry))
                }
            }
        }

        // 버전별 클래스의 루트 경로 → 내용. 11이 아닌 버전 폴더가 생겨도 여기서 어긋나 드러난다
        val jsoupClasses = mutableMapOf<String, ByteArray>()

        dependencyJars.filter { it.name.startsWith("jsoup-") }.forEach { jar ->
            ZipFile(jar).use { zip ->
                zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.matches(Regex("META-INF/versions/\\d+/org/.+")) }
                    .forEach { jsoupClasses["org/" + it.name.substringAfter("/org/")] = zip.getInputStream(it).readBytes() }
            }
        }

        val problems = mutableListOf<String>()

        JarFile(fatJar.get().asFile).use { jar ->
            jar.entries().asSequence().map { it.name }.groupingBy { it }.eachCount()
                .filterValues { it > 1 }.keys
                .forEach { problems += "중복 항목: $it" }

            expected.forEach { (name, lines) ->
                val merged = jar.getJarEntry(name)?.let { meaningfulLines(jar, it) }.orEmpty()
                val missing = lines - merged

                if (missing.isNotEmpty()) {
                    problems += "$name: 의존성에 있는 ${missing.size}줄이 빠졌다(예: ${missing.first()})"
                }
            }

            if (jar.manifest?.mainAttributes?.getValue("Multi-Release") != null) {
                problems += "MANIFEST에 Multi-Release 속성이 있다"
            }

            val versioned = jar.entries().asSequence().count { it.name.startsWith("META-INF/versions/") && !it.isDirectory }

            if (versioned > 0) {
                problems += "META-INF/versions/ 아래에 쓰지 않는 파일이 ${versioned}개 있다"
            }

            if (jsoupClasses.isEmpty()) {
                problems += "jsoup JAR에서 버전별 클래스를 찾지 못했다(구성이 바뀌었으면 시간 제한이 그대로인지 다시 확인한다)"
            }

            val missingJsoup =
                jsoupClasses.filterNot { (name, bytes) ->
                    jar.getJarEntry(name)?.let { jar.getInputStream(it).readBytes().contentEquals(bytes) } ?: false
                }.keys

            if (missingJsoup.isNotEmpty()) {
                problems += "jsoup의 버전별 클래스 ${missingJsoup.size}개가 루트에 없거나 다르다(예: ${missingJsoup.first()})"
            }

            val netty = jar.entries().asSequence().count { it.name.startsWith("io/netty/") && !it.isDirectory }

            if (netty > 0) {
                problems += "io/netty/ 아래에 쓰지 않는 파일이 ${netty}개 있다"
            }

            if (jar.getJarEntry(keyFile) != null) {
                problems += "Firebase 서비스 계정 키 파일($keyFile)이 들어 있다"
            }
        }

        if (problems.isNotEmpty()) {
            throw GradleException("Shadow JAR 검사 실패 ${problems.size}건:\n" + problems.joinToString("\n"))
        }

        logger.lifecycle("Shadow JAR 검사 통과: 병합 파일 ${expected.size}개, 중복 항목 없음, Multi-Release 없음, 버전별 클래스 없음, jsoup 새 연결 클래스 ${jsoupClasses.size}개, Netty 없음, Firebase 키 파일 없음")
    }
}

tasks.build {
    dependsOn("shadowJar")
}

group = "com.example"

version = "0.0.1-SNAPSHOT"

description = "link-sphere_BE"

java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }

repositories { mavenCentral() }

dependencyManagement {
    dependencies {
        // firebase-admin이 끌어온다. Boot가 관리하지 않아 취약점 권고가 고쳐진 버전을 직접 적는다(docs/DEPLOY.md "취약점 알림이 오면").
        dependency("com.google.guava:guava:33.8.0-jre")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
    runtimeOnly("org.postgresql:postgresql")

    // posts.embedding(pgvector) 컬럼을 FloatArray로 매핑. Boot BOM이 hibernate-vector는 관리하지 않아 버전을 직접
    // 적어야 하는데, 숫자로 고정하면 Boot를 올릴 때 hibernate-core와 어긋난다(3.5.16 → 4.2.1에서 6.6.53 → 7.4.18).
    // 그래서 BOM의 hibernate.version을 그대로 읽는다 - dependency-management 플러그인 문서 §5
    // https://docs.spring.io/dependency-management-plugin/docs/1.1.7/reference/html/#accessing-properties
    implementation("org.hibernate.orm:hibernate-vector:${dependencyManagement.importedProperties["hibernate.version"]}")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // 아키텍처 규칙을 컴파일된 바이트코드로 검증 - DB·Spring 컨텍스트 없이 수십 ms 안에 끝난다.
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")

    // 저장소 쿼리를 실제 Postgres(pgvector)로 검증하는 통합 테스트 - @Tag("integration")만 integrationTest
    // 태스크에서 돈다. Docker가 필요해 기본 test에서는 빠진다(docs/plans/2026-10-14-integration-test.md).
    // 버전은 Spring Boot BOM이 관리한다.
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")

    // 통합 테스트의 DB를 운영과 같은 번호 붙은 SQL(src/main/resources/db/migration)로 만든다. 운영에서는 앱이 실행하지 않고
    // scripts/db/flyway.sh가 실행하므로 testImplementation에만 둔다 - 운영 JAR에 들어가면 Spring Boot가 기동할 때마다
    // 실행한다. 버전은 Spring Boot BOM이 관리한다(scripts/db/flyway.sh의 이미지 버전을 여기에 맞춘다).
    testImplementation("org.springframework.boot:spring-boot-starter-flyway")
    testImplementation("org.flywaydb:flyway-database-postgresql")

    // SpringDoc OpenAPI (Swagger) 라이브러리 추가 — UI 에셋 제외한 API 스펙만 포함
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-api:3.3.0")

    // Swagger UI 는 로컬 bootRun 전용이다. developmentOnly 는 shadowJar 가 쓰는
    // productionRuntimeClasspath 에 들어가지 않으므로 Lambda 아티팩트는 그대로다.
    // 로컬: http://localhost:8080/api/swagger-ui/index.html
    developmentOnly("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")

    // Jsoup
    implementation("org.jsoup:jsoup:1.24.1")

    // Firebase Admin SDK (FCM 푸시 알림) — FCM만 사용하므로 불필요한 GCP 모듈 제외
    implementation("com.google.firebase:firebase-admin:9.12.0") {
        exclude(group = "com.google.cloud", module = "google-cloud-firestore")
        exclude(group = "com.google.cloud", module = "google-cloud-storage")
        exclude(group = "com.google.cloud", module = "google-cloud-bigquery")
        // Netty는 쓰지 않는 실시간 DB 클라이언트(com.google.firebase.database)만 부른다. 발송이 Netty 없이 되는지는 FcmWithoutNettyTest가 본다
        exclude(group = "io.netty")
    }
    // firebase-admin이 의존하는 JacksonFactory가 classpath에서 누락되는 문제 해결
    implementation("com.google.http-client:google-http-client-jackson2:2.2.1")

    // 관리자 사이트의 패스키 응답(서명·주소·일회용 값)을 확인한다(PasskeyValidator). Spring Security 7.2의 패스키 모듈이 쓰는 버전에
    // 맞춘다 - 0.32부터는 압축을 풀면 14MB인 bcprov가 딸려 와 Lambda의 250MB 한도에 들어가지 않는다(docs/DEPLOY.md)
    implementation("com.webauthn4j:webauthn4j-core:0.31.11.RELEASE")
    // 테스트에서 브라우저와 인증기 대신 패스키를 만들고 서명한다
    testImplementation("com.webauthn4j:webauthn4j-test:0.31.11.RELEASE")

    // Lambda RequestStreamHandler 인터페이스
    implementation("com.amazonaws:aws-lambda-java-core:1.4.1")

    // Function URL 이벤트를 서블릿 요청으로 바꿔 필터 체인과 DispatcherServlet을 돌린다 (Tomcat 소켓 불사용).
    // 3.x가 Spring Boot 4.x 라인이다. 고른 근거: docs/plans/2026-11-10-serving-path-switch.md
    implementation("com.amazonaws.serverless:aws-serverless-java-container-springboot4:3.0.6")

    // SnapStart CRaC 지원: 체크포인트 전 Tomcat/HikariCP 소켓을 자동으로 닫고 복원 후 재연결
    // 이 의존성 없이는 열린 소켓 때문에 SnapStart 체크포인트가 State:Failed가 된다
    implementation("org.crac:crac")

    // AI 분석을 별도 Lambda 호출로 위임(self-invoke)하기 위한 클라이언트.
    // url-connection-client는 커넥션 풀을 유지하지 않아(요청마다 새로 열고 닫음) SnapStart
    // 체크포인트 시점에 열린 소켓이 남지 않는다 — Apache/Netty 클라이언트는 풀링 때문에 위험하다.
    implementation(platform("software.amazon.awssdk:bom:2.61.4"))
    implementation("software.amazon.awssdk:lambda") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
    }
    implementation("software.amazon.awssdk:url-connection-client")

    // 비밀번호 찾기·이메일 인증 메일 발송(MailClient). 위 lambda 클라이언트와 같은 이유로
    // netty/apache 대신 url-connection-client를 쓴다.
    implementation("software.amazon.awssdk:ses") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
    }

    // 피드 카드용 og 이미지 사본을 FE 버킷의 og-thumbnails/에 올리고 지운다(S3ThumbnailStorage). 위와 같은 이유로
    // netty/apache 대신 url-connection-client를 쓴다.
    implementation("software.amazon.awssdk:s3") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
    }

    // 운영 비밀값을 Lambda가 시작할 때 Parameter Store에서 읽는다(LambdaParameters). 위와 같은 이유로 netty/apache 대신
    // url-connection-client를 쓴다.
    implementation("software.amazon.awssdk:ssm") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
        // 경고를 오류로 막는다. Spring Boot 4로 옮긴 뒤 Spring 8에서 지워질 API를 포함한 경고 29건이 모르는 사이에 쌓였다
        // (docs/plans/2026-12-21-kotlin-deprecation-warnings.md). 걸리면 고치고, 지금 고칠 수 없으면 이유를 적은 @Suppress를 가장 좁게 단다
        allWarningsAsErrors = true
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}

// 통합 테스트(@Tag("integration"))는 Docker가 필요해 기본 test에서 빼고 integrationTest로만 돌린다.
// 로컬·배포의 test는 지금처럼 Docker 없이 돌고, CI check 잡이 둘 다 돌린다.
// 스펙 내보내기(@Tag("openapi"))도 Docker가 필요하고 검증이 아니라 산출물을 만드는 일이라 openApiSpec으로만 돌린다.
// 진짜 Gemini를 부르는 확인(@Tag("gemini-live"))은 API 키와 호출 한도를 쓰므로 사람이 geminiLiveTest로 부를 때만 돈다.
tasks.test {
    useJUnitPlatform { excludeTags("integration", "openapi", "gemini-live") }
}

tasks.register<Test>("integrationTest") {
    description = "실제 Postgres 컨테이너로 저장소 쿼리를 검증한다(Docker 필요)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("integration") }
    shouldRunAfter(tasks.test)
    // 설정이 다른 Spring 환경을 30개 넘게 한 프로세스에 띄워 둔다. Gradle의 기본 한도 512MB를 다 채워 메모리 부족으로 실패했다(2026-12-24)
    maxHeapSize = "1g"
}

// PR CI(ci.yml "커버리지 보고")가 바뀐 파일의 커버리지를 PR에 보이려고, 단위·통합 테스트의 실행 데이터를 합친 리포트를 만든다.
// 머지를 막지 않는 정보용이라 목표치(violationRules)를 두지 않는다. 플러그인이 test·integrationTest에 에이전트를 붙여
// 배포의 테스트도 실행 데이터를 남기지만 리포트는 이 태스크를 부를 때만 만든다(2026-10-31 1회 측정, claude-base docs/METRICS.md).
jacoco { toolVersion = "0.8.16" }

tasks.register<JacocoReport>("coverageReport") {
    description = "단위·통합 테스트를 합친 커버리지 리포트(XML·HTML)를 만든다."
    group = "verification"
    executionData(tasks.test.get(), tasks.named<Test>("integrationTest").get())
    sourceSets(sourceSets.main.get())
    reports {
        xml.required = true
        html.required = true
        csv.required = false
    }
}

// PR CI(api-compat.yml)가 운영 스펙과 비교할 현재 코드의 OpenAPI 스펙을 build/openapi/openapi.json으로 남긴다(Docker 필요).
// 코드가 그대로여도 매번 새로 만든다 - 비교 대상인 운영 스펙이 바뀌므로 Gradle의 up-to-date 판정에 맡기지 않는다.
tasks.register<Test>("openApiSpec") {
    description = "현재 코드의 OpenAPI 스펙을 build/openapi/openapi.json으로 내보낸다(Docker 필요)."
    group = "documentation"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("openapi") }
    systemProperty("openapi.outputFile", layout.buildDirectory.file("openapi/openapi.json").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

// 프롬프트·출력 스키마·모델을 바꾼 PR에서 진짜 Gemini의 답을 확인한다. 환경 변수 GEMINI_API_KEY가 있어야 하고, CI에서는 돌지 않는다.
// 부르는 법은 docs/AI-ASYNC-PROCESSING.md §7.
tasks.register<Test>("geminiLiveTest") {
    description = "진짜 Gemini를 12번 불러 요청 모양과 답을 확인한다(GEMINI_API_KEY 필요)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("gemini-live") }
    systemProperty("geminiLive.reportFile", layout.buildDirectory.file("reports/gemini-live.txt").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

// 공개 API 문서(api-docs-pages.yml → GitHub Pages)에 올릴 Swagger UI 정적 파일을 build/api-docs-site/에 모은다.
// 파일은 springdoc-openapi-starter-webmvc-ui가 끌어오는 swagger-ui webjar(developmentOnly → runtimeClasspath)에서 꺼내므로
// springdoc을 올리면 함께 올라간다. webjar 안 경로(META-INF/resources/webjars/swagger-ui/<버전>/)는 떼고, 기본
// swagger-initializer.js(petstore 예제 스펙을 부른다)는 빼고 api-docs-site/의 설정으로 바꿔 넣는다. 스펙(openapi.json)은
// 워크플로가 openApiSpec 결과로 만들어 넣는다(docs/plans/2026-10-30-docs-to-github-pages.md).
tasks.register<Sync>("swaggerUiSite") {
    description = "Swagger UI 정적 파일을 build/api-docs-site/로 모은다(공개 API 문서용)."
    group = "documentation"
    from(provider { configurations.runtimeClasspath.get().filter { it.name.startsWith("swagger-ui-") }.map { zipTree(it) } }) {
        include("META-INF/resources/webjars/swagger-ui/*/**")
        exclude("**/*.map", "**/oauth2-redirect.*", "**/swagger-initializer.js")
        eachFile { relativePath = RelativePath(true, *relativePath.segments.drop(5).toTypedArray()) }
        includeEmptyDirs = false
    }
    from("api-docs-site")
    into(layout.buildDirectory.dir("api-docs-site"))
}

// ktlint는 Kotlin 컴파일러(kotlin-compiler-embeddable)를 품고 도는데, Spring Boot 플러그인이 kotlin.version을 Kotlin 플러그인
// 버전으로 잡고 dependency-management가 그 값을 모든 configuration에 강제해 ktlint의 컴파일러까지 바뀐다. ktlint 1.8.0 이하
// (ktlint-gradle 15.0.1이 쓰는 1.5.0 - `ktlint-plugins.properties`가 없으면 이 값이다, 15.0.1 KtlintBasePlugin)는 Kotlin 2.4
// 컴파일러로 초기화하지 못해 "Extensions storage is not registered"로 실패한다
// (Kotlin 2.1.0 → 2.4.21로 올린 Dependabot #118에서 재현) - https://github.com/ktlint/ktlint/issues/3403
// 그래서 ktlint configuration에서만 org.jetbrains.kotlin을 ktlint가 요청한 버전으로 되돌린다. 숫자로 고정하지 않아야 ktlint를
// 올렸을 때 컴파일러도 그 ktlint가 요청하는 버전을 따라간다.
// eachDependency 규칙은 선언 순서대로 평가돼 마지막 useVersion이 이기고, requested는 앞 규칙이 바꿔도 원래 값 그대로다.
// dependency-management의 규칙은 플러그인 적용 때(ktlint configuration이 생길 때) 먼저 등록되므로 이 블록은 그 뒤인 스크립트
// 본문에 있어야 이긴다 - https://docs.gradle.org/9.8.2/javadoc/org/gradle/api/artifacts/ResolutionStrategy.html
// ktlint-gradle이 Kotlin 2.4를 지원하는 ktlint 2.x를 쓸 수 있게 되면 이 블록이 아직 필요한지 다시 본다.
configurations.matching { it.name.startsWith("ktlint") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") {
            useVersion(requested.version!!)
        }
    }
}
