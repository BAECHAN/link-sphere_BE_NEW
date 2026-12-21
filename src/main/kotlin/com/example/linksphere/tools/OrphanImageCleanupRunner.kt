package com.example.linksphere.tools

import com.example.linksphere.domain.upload.OrphanImageGCService
import org.springframework.boot.CommandLineRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component

/**
 * 고아 이미지 정리(OrphanImageGCService)를 로컬에서 손으로 돌려 후보를 눈으로 확인하는 도구다.
 * 운영에서는 같은 서비스가 EventBridge cron(LambdaHandler "orphan-image-gc")으로 4일마다 돈다 -
 * 이 도구는 그 전에 결과를 미리 보거나, 정기 실행을 기다리지 않고 한 번 돌릴 때 쓴다. 이 코드베이스에
 * admin/role 개념이 없어 REST 엔드포인트로 노출하면 로그인한 아무나 버킷을 지울 수 있게 되므로 그
 * 형태는 쓰지 않는다.
 * 로컬은 새 이미지 저장소가 꺼져 있어(application.yml app.image-upload.storage) 예전 이미지(Supabase)만 본다. 새 이미지의 후보는 운영
 * 잡의 dry-run으로 본다(docs/DEPLOY.md 11장).
 *
 * @Profile 가드가 운영 Lambda에서 이 도구가 도는 것을 막는 유일한 장치다 - LambdaHandler도
 * SpringApplication.run()으로 기동하고, run()은 등록된 CommandLineRunner를 모두 실행한다(Spring Boot
 * 3.5.8 SpringApplication.callRunners). 가드를 빼면 콜드스타트마다 버킷 정리가 돈다.
 *
 * 실행: ./gradlew bootRun --args='--spring.profiles.active=secret,cleanup-orphans' (기본 dry-run, 보고만)
 *      ./gradlew bootRun --args='--spring.profiles.active=secret,cleanup-orphans --delete' (실제 삭제)
 * secret을 함께 넣어야 한다 - profiles.active를 덮어쓰면 기본값 secret이 빠져 DB 설정이 안 읽힌다.
 */
@Component
@Profile("cleanup-orphans")
class OrphanImageCleanupRunner(
    private val orphanImageGCService: OrphanImageGCService,
) : CommandLineRunner {

    override fun run(args: Array<String>) {
        val summary = orphanImageGCService.purgeOrphans(dryRun = "--delete" !in args)

        println(
            "전체 객체 ${summary.total}개, 참조됨 ${summary.referenced}개, " +
                "고아 후보 ${summary.candidates.size}개(${OrphanImageGCService.MIN_AGE.toHours()}시간 지난 것만)",
        )
        summary.candidates.forEach(::println)

        if (summary.aborted) {
            println("참조가 0건이라 안전을 위해 삭제하지 않았다")
        } else if (summary.deleteRequested > 0) {
            println("${summary.deleteRequested}개 삭제 요청 완료(한 번에 최대 ${OrphanImageGCService.MAX_DELETE_PER_RUN}개)")
        }
    }
}
