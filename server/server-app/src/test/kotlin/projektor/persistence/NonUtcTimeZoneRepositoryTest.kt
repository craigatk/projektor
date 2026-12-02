package projektor.persistence

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import projektor.TestSuiteData
import projektor.incomingresults.randomPublicId
import projektor.server.api.error.FailureBodyType
import projektor.util.randomOrgAndRepo
import strikt.api.expectThat
import strikt.assertions.hasSize
import strikt.assertions.isEqualTo
import strikt.assertions.isLessThan
import strikt.assertions.isNotNull
import strikt.assertions.single
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

/**
 * Timestamps are stored as UTC wall-clock time, so they must read back the same however the JVM's default time zone is
 * set. The other repository tests all run with the JVM in UTC (see [RepositoryTestCase]), where reading a timestamp in
 * the default zone by mistake gives the right answer, so this runs in a zone well away from UTC to catch that.
 *
 * JUnit runs the tests in a JVM one at a time, so changing the default time zone for a test doesn't affect others.
 */
abstract class NonUtcTimeZoneRepositoryTest : RepositoryTestCase() {
    private lateinit var originalTimeZone: TimeZone

    @BeforeEach
    fun useNonUtcTimeZone() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
    }

    @AfterEach
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun `should read test run created timestamp back unchanged when the JVM is not in UTC`() {
        val publicId = randomPublicId()
        val repoName = randomOrgAndRepo()
        val createdTimestamp = Instant.parse("2026-03-04T05:06:07Z")

        testRunGenerator.createTestRunInRepo(
            publicId,
            listOf(TestSuiteData("testSuite1", listOf("passing"), listOf(), listOf())),
            repoName,
            ci = true,
            projectName = null,
            createdTimestamp = createdTimestamp,
        )

        expectThat(runBlocking { testRunRepository.fetchTestRunSummary(publicId) }).isNotNull()
            .get { this.createdTimestamp }.isEqualTo(createdTimestamp)

        expectThat(runBlocking { testRunRepository.fetchTestRun(publicId) }).isNotNull()
            .get { summary.createdTimestamp }.isEqualTo(createdTimestamp)

        expectThat(runBlocking { repositoryTestRunRepository.fetchRepositoryTestRunTimeline(repoName, null) }).isNotNull()
            .get { timelineEntries }.single().get { this.createdTimestamp }.isEqualTo(createdTimestamp)

        expectThat(runBlocking { repositoryTestRunRepository.fetchRepositoryTestRunSummaries(repoName, null, 10) })
            .single().get { this.createdTimestamp }.isEqualTo(createdTimestamp)

        expectThat(runBlocking { previousTestRunRepository.findMostRecentRun(repoName, null, null) }).isNotNull()
            .get { this.createdTimestamp }.isEqualTo(createdTimestamp)
    }

    @Test
    fun `should record processing failure at the current time when the JVM is not in UTC`() {
        val publicId = randomPublicId()

        val recordedFailure =
            runBlocking {
                processingFailureRepository.recordProcessingFailure(publicId, "body", FailureBodyType.TEST_RESULTS, "message")
            }

        // Off by the zone's offset (hours) if the time is taken in the default zone but read as UTC
        expectThat(Duration.between(recordedFailure.createdTimestamp, Instant.now()).abs()).isLessThan(Duration.ofMinutes(1))

        val fetchedFailures = runBlocking { processingFailureRepository.fetchRecentProcessingFailures(100) }.filter { it.id == publicId.id }
        expectThat(fetchedFailures).hasSize(1).single().get { createdTimestamp }.isEqualTo(recordedFailure.createdTimestamp)
    }
}

class NonUtcTimeZoneRepositoryDatabaseTest : NonUtcTimeZoneRepositoryTest() {
    override fun createBackend() = DatabaseTestBackend()
}

class NonUtcTimeZoneRepositoryObjectStoreTest : NonUtcTimeZoneRepositoryTest() {
    override fun createBackend() = ObjectStoreTestBackend()
}
