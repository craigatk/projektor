package projektor.error

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.koin.test.inject
import projektor.DatabaseRepositoryTestCase
import projektor.database.generated.Tables.RESULTS_PROCESSING_FAILURE
import projektor.incomingresults.randomPublicId
import projektor.server.api.error.FailureBodyType
import strikt.api.expectThat
import strikt.assertions.isEqualTo
import strikt.assertions.isNotNull
import java.time.Instant

class ProcessingFailureDatabaseRepositoryLegacyRowsTest : DatabaseRepositoryTestCase() {
    private val processingFailureRepository: ProcessingFailureRepository by inject()

    @Test
    fun `should fetch failures recorded before the body type and created timestamp columns were added`() {
        val publicId = randomPublicId()

        // Only the columns from when the table was created (V14), like failures recorded back then
        dslContext.execute("insert into results_processing (public_id, status) values (?, 'ERROR')", publicId.id)
        dslContext.execute("insert into results_processing_failure (public_id, body) values (?, 'legacy body')", publicId.id)

        // Failures without a created timestamp sort last, so fetch all of them to be sure to include this one
        val failureCount = dslContext.fetchCount(RESULTS_PROCESSING_FAILURE)
        val failures = runBlocking { processingFailureRepository.fetchRecentProcessingFailures(failureCount) }

        expectThat(failures.find { it.id == publicId.id }).isNotNull().and {
            get { body }.isEqualTo("legacy body")
            get { bodyType }.isEqualTo(FailureBodyType.TEST_RESULTS)
            get { createdTimestamp }.isEqualTo(Instant.EPOCH)
            get { failureMessage }.isEqualTo(null)
        }
    }
}
