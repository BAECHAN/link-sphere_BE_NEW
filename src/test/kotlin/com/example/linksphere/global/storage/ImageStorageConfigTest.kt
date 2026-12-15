package com.example.linksphere.global.storage

import com.example.linksphere.infra.aws.S3ImageStorage
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.io.ClassPathResource

/**
 * 이미지 저장 설정에서 바뀌면 조용히 깨지는 값들을 고정한다.
 *
 * - 기본값 off: 로컬·테스트가 운영 버킷에 올리지 않는다. 운영은 LambdaHandler가 s3로 바꾼다.
 * - 버킷 이름·리전: infra `lib/image-upload.ts`가 만드는 격리 버킷과 같아야 한다.
 * - 접두어: FE 배포의 `s3 sync --delete`가 이 접두어 아래를 빼고 동기화한다(FE deploy.yml의 exclude). API 역할의 쓰기 권한도 이 접두어에만 있다.
 */
class ImageStorageConfigTest {

    @Test
    fun `기본값은 off이고 버킷과 접두어는 infra와 FE 배포 설정과 같다`() {
        val base = YamlPropertySourceLoader().load("application", ClassPathResource("application.yml")).first()

        assertEquals("off", base.getProperty("app.image-upload.storage"))
        assertEquals("link-sphere-upload-quarantine", base.getProperty("app.image-upload.quarantine-bucket"))
        assertEquals("ap-northeast-1", base.getProperty("app.image-upload.quarantine-region"))
        assertEquals("link-sphere-fe-bucket", base.getProperty("app.image-upload.bucket"))
        assertEquals("ap-northeast-2", base.getProperty("app.image-upload.region"))
        assertEquals("uploads/", base.getProperty("app.image-upload.key-prefix"))
        assertEquals("https://linksphere.click/uploads/", base.getProperty("app.image-upload.public-base-url"))
    }

    // LambdaHandler가 운영에서 s3로 바꾼다. 빈을 못 만들면 새 API만이 아니라 앱 전체가 뜨지 않는다. S3에는 연결하지 않는다(첫 호출 때 만든다).
    @Test
    fun `s3로 바꾸면 S3 구현 하나만 만들어진다`() {
        ApplicationContextRunner()
            .withInitializer(ConfigDataApplicationContextInitializer())
            .withBean(ObjectMapper::class.java)
            .withUserConfiguration(S3ImageStorage::class.java, DisabledImageStorage::class.java)
            .withPropertyValues("app.image-upload.storage=s3")
            .run { assertInstanceOf(S3ImageStorage::class.java, it.getBean(ImageStorage::class.java)) }
    }
}
