package projektor.testrun.repository

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import projektor.incomingresults.model.GroupedTestSuites
import projektor.incomingresults.randomPublicId
import projektor.persistence.DatabaseTestBackend
import projektor.persistence.ObjectStoreTestBackend
import projektor.persistence.RepositoryTestCase
import projektor.persistence.TestRunGenerator
import strikt.api.expectThrows
import strikt.assertions.contains
import strikt.assertions.isNotNull
import java.math.BigDecimal

abstract class TestRunRepositoryMissingTestRunTest : RepositoryTestCase() {
    @Test
    fun `appending test suites to a test run that doesn't exist should fail with the public ID`() {
        val publicId = randomPublicId()

        val testSuite = TestRunGenerator.toParsedTestSuite(TestRunGenerator.simpleTestSuite())

        expectThrows<IllegalStateException> {
            runBlocking {
                testRunRepository.appendTestSuites(
                    publicId,
                    1,
                    listOf(GroupedTestSuites(listOf(testSuite), "group1", null, null)),
                )
            }
        }.get { message }.isNotNull().contains(publicId.id)
    }

    @Test
    fun `updating the summary of a test run that doesn't exist should fail with the public ID`() {
        val publicId = randomPublicId()

        expectThrows<IllegalStateException> {
            runBlocking { testRunRepository.updateTestRunSummary(publicId, BigDecimal.ONE) }
        }.get { message }.isNotNull().contains(publicId.id)
    }
}

class TestRunRepositoryMissingTestRunDatabaseTest : TestRunRepositoryMissingTestRunTest() {
    override fun createBackend() = DatabaseTestBackend()
}

class TestRunRepositoryMissingTestRunObjectStoreTest : TestRunRepositoryMissingTestRunTest() {
    override fun createBackend() = ObjectStoreTestBackend()
}
