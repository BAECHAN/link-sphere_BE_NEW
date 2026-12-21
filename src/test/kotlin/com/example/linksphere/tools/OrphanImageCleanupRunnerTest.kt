package com.example.linksphere.tools

import com.example.linksphere.domain.upload.OrphanImageGCService
import com.example.linksphere.domain.upload.OrphanImageGCService.GCSummary
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension

// 판정·삭제 로직은 OrphanImageGCServiceTest가 검증한다 - 여기서는 인자 → dryRun 위임만 본다.
@ExtendWith(MockitoExtension::class)
class OrphanImageCleanupRunnerTest {

    @Mock private lateinit var orphanImageGCService: OrphanImageGCService

    @InjectMocks private lateinit var runner: OrphanImageCleanupRunner

    private val summary = GCSummary(total = 0, referenced = 0, candidates = emptyList(), deleteRequested = 0, aborted = false)

    @Test
    fun `dry-run by default does not delete anything`() {
        `when`(orphanImageGCService.purgeOrphans(dryRun = true)).thenReturn(summary)

        runner.run(emptyArray())

        verify(orphanImageGCService).purgeOrphans(dryRun = true)
    }

    @Test
    fun `--delete runs the real deletion`() {
        `when`(orphanImageGCService.purgeOrphans(dryRun = false)).thenReturn(summary)

        runner.run(arrayOf("--delete"))

        verify(orphanImageGCService).purgeOrphans(dryRun = false)
    }
}
