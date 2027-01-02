package com.example.linksphere.support

import org.junit.jupiter.api.Tag
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * 저장소 쿼리를 운영과 같은 스키마의 실제 Postgres에서 검증하는 통합 테스트(docs/plans/2026-10-14-integration-test.md).
 *
 * - @DataJpaTest: JPA·저장소만 띄워 Supabase·Gemini 같은 외부 설정 없이 뜬다. 테스트마다 트랜잭션을 열고 롤백한다.
 * - 컨테이너는 @ServiceConnection으로 붙어 application-secret.yml의 운영 datasource보다 우선한다. Boot 3.4+의
 *   @DataJpaTest는 이 연결을 테스트 DB로 보고 내장 DB로 바꾸지 않는다.
 * - 스키마는 Flyway가 운영과 같은 번호 붙은 SQL(src/main/resources/db/migration)을 1번부터 실행해 만든다. 그 전에
 *   db/prelude.sql이 운영(Supabase)에만 있는 것을 만든다.
 * - 접속도 운영과 같이 나눈다. SQL 파일은 표의 주인이 실행하고, 테스트는 앱 역할 link_sphere_app으로 읽고 쓴다.
 *   그래서 새 SQL이 앱 권한을 빠뜨리면 여기서 permission denied로 실패한다.
 * - @Tag("integration")이라 ./gradlew test가 아니라 ./gradlew integrationTest에서만 돈다(Docker 필요).
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@DataJpaTest
@Import(PostgresTestContainers::class)
@Tag("integration")
annotation class PostgresIntegrationTest

// 같은 설정을 쓰는 테스트 클래스끼리는 Spring 테스트 컨텍스트 캐시로 컨테이너 하나를 함께 쓴다
@TestConfiguration(proxyBeanMethods = false)
class PostgresTestContainers {

    // 운영 서버가 PostgreSQL 17.6이고 posts.embedding이 pgvector라 pgvector 이미지의 17을 쓴다
    @Bean
    @ServiceConnection
    fun postgres(): PostgreSQLContainer = PostgreSQLContainer(DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"))
        .withInitScript("db/prelude.sql")

    // 실행 기록을 운영(scripts/db/flyway.sh)과 같은 스키마에 둔다
    @Bean
    fun flywayHistorySchema() = FlywayConfigurationCustomizer { it.defaultSchema("flyway") }

    companion object {
        // 컨테이너가 준 연결에서 앱이 쓰는 계정만 바꾼다. Flyway는 따로 받은 주인 연결을 그대로 쓴다.
        // JdbcConnectionDetails 빈을 직접 만들면 Boot가 컨테이너 연결을 등록하지 않아 테스트 DB로 인정하지 않는다
        @Bean
        @JvmStatic
        fun appRoleConnection() = object : BeanPostProcessor {
            override fun postProcessAfterInitialization(bean: Any, beanName: String): Any = if (bean is JdbcConnectionDetails) AppRoleConnection(bean) else bean
        }
    }
}

private class AppRoleConnection(private val container: JdbcConnectionDetails) : JdbcConnectionDetails {
    override fun getUsername() = "link_sphere_app"

    override fun getPassword() = "container-only"

    override fun getJdbcUrl(): String = container.jdbcUrl
}

// 같은 컨테이너에 빈 DB를 하나 더 만들고 표의 주인으로 접속한다. 앱 역할은 DB를 만들거나 표를 지우지 못한다
fun PostgreSQLContainer.emptyDatabase(name: String): JdbcTemplate {
    JdbcTemplate(DriverManagerDataSource(jdbcUrl, username, password)).execute("CREATE DATABASE $name")
    val database = JdbcTemplate(DriverManagerDataSource(jdbcUrl.replace("/$databaseName", "/$name"), username, password))
    // 역할은 DB가 아니라 서버에 하나라 컨테이너를 띄울 때 이미 만들었다
    val prelude = ClassPathResource("db/prelude.sql").getContentAsString(Charsets.UTF_8).lines().filterNot { it.startsWith("CREATE ROLE") }
    database.execute(prelude.joinToString("\n"))
    return database
}
