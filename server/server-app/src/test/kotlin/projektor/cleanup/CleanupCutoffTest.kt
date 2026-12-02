package projektor.cleanup

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import projektor.DatabaseCleanupLock
import projektor.DatabaseRepositoryTestCase
import projektor.incomingresults.randomPublicId
import projektor.server.api.PublicId
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.doesNotContain
import strikt.assertions.hasSize
import strikt.assertions.isEmpty
import strikt.assertions.isNotEqualTo
import strikt.assertions.isNotNull
import strikt.assertions.isNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.TimeZone

/**
 * Cleanup deletes test runs (or their attachments) created at or before midnight UTC, the max age in days ago. Created
 * timestamps are stored in UTC, so the cutoff day has to be today in UTC too, not today in the JVM's default zone.
 */
@DatabaseCleanupLock(DatabaseCleanupLock.Mode.RUNS_CLEANUP)
class CleanupCutoffTest : DatabaseRepositoryTestCase() {
    init {
        attachmentsEnabled = true
    }

    private lateinit var originalTimeZone: TimeZone

    @BeforeEach
    fun useTimeZoneOnAnotherDay() {
        originalTimeZone = TimeZone.getDefault()

        // A zone whose date differs from UTC's right now, so the cutoff is a day off if it's taken in the default zone.
        // UTC+14 is a day ahead from 10:00 UTC, and UTC-11 is a day behind until 11:00 UTC.
        val zone = if (LocalDateTime.now(ZoneOffset.UTC).hour >= 10) "Pacific/Kiritimati" else "Pacific/Pago_Pago"
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        expectThat(LocalDate.now()).isNotEqualTo(LocalDate.now(ZoneOffset.UTC))
    }

    @AfterEach
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun `should delete test runs created up to the cutoff and keep ones created after it`() {
        val cutoff = LocalDate.now(ZoneOffset.UTC).minusDays(MAX_REPORT_AGE_DAYS.toLong()).atStartOfDay()

        val createdBeforeCutoff = createTestRunAt(cutoff.minusSeconds(1))
        val createdAtCutoff = createTestRunAt(cutoff)
        val createdAfterCutoff = createTestRunAt(cutoff.plusSeconds(1))
        val createdDayAfterCutoff = createTestRunAt(cutoff.plusDays(1).plusSeconds(1))

        val cleanupService =
            TestRunCleanupService(
                CleanupConfig(MAX_REPORT_AGE_DAYS, null, false),
                get(),
                get(),
                get(),
                null,
                get(),
                get(),
            )

        val cleanedUpTestRuns = runBlocking { cleanupService.conditionallyCleanupTestRuns() }

        expectThat(cleanedUpTestRuns).contains(createdBeforeCutoff, createdAtCutoff)
        expectThat(cleanedUpTestRuns).doesNotContain(createdAfterCutoff, createdDayAfterCutoff)

        expectThat(testRunDao.fetchOneByPublicId(createdBeforeCutoff.id)).isNull()
        expectThat(testRunDao.fetchOneByPublicId(createdAtCutoff.id)).isNull()
        expectThat(testRunDao.fetchOneByPublicId(createdAfterCutoff.id)).isNotNull()
        expectThat(testRunDao.fetchOneByPublicId(createdDayAfterCutoff.id)).isNotNull()
    }

    @Test
    fun `should delete attachments of test runs created up to the cutoff and keep ones created after it`() {
        val cutoff = LocalDate.now(ZoneOffset.UTC).minusDays(MAX_ATTACHMENT_AGE_DAYS.toLong()).atStartOfDay()

        val createdBeforeCutoff = createTestRunAt(cutoff.minusSeconds(1))
        val createdAtCutoff = createTestRunAt(cutoff)
        val createdAfterCutoff = createTestRunAt(cutoff.plusSeconds(1))
        listOf(createdBeforeCutoff, createdAtCutoff, createdAfterCutoff).forEach {
            testRunDBGenerator.addAttachment(it, "attachment", "attachment.txt")
        }

        val attachmentCleanupService =
            AttachmentCleanupService(CleanupConfig(null, MAX_ATTACHMENT_AGE_DAYS, false), get(), attachmentService)

        val cleanedUpTestRuns = runBlocking { attachmentCleanupService.conditionallyCleanUpAttachments() }

        expectThat(cleanedUpTestRuns).contains(createdBeforeCutoff, createdAtCutoff)
        expectThat(cleanedUpTestRuns).doesNotContain(createdAfterCutoff)

        expectThat(attachmentDao.fetchByTestRunPublicId(createdBeforeCutoff.id)).isEmpty()
        expectThat(attachmentDao.fetchByTestRunPublicId(createdAtCutoff.id)).isEmpty()
        expectThat(attachmentDao.fetchByTestRunPublicId(createdAfterCutoff.id)).hasSize(1)
    }

    private fun createTestRunAt(createdTimestamp: LocalDateTime): PublicId {
        val publicId = randomPublicId()

        val testRun = testRunDBGenerator.createTestRun(publicId, createdTimestamp.toLocalDate(), false)
        testRun.createdTimestamp = createdTimestamp
        testRunDao.update(testRun)

        return publicId
    }

    companion object {
        private const val MAX_REPORT_AGE_DAYS = 30
        private const val MAX_ATTACHMENT_AGE_DAYS = 21
    }
}
