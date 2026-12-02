package projektor.testrun.repository

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import projektor.TestSuiteData
import projektor.incomingresults.model.GroupedTestSuites
import projektor.incomingresults.randomPublicId
import projektor.persistence.DatabaseTestBackend
import projektor.persistence.ObjectStoreTestBackend
import projektor.persistence.RepositoryTestCase
import projektor.persistence.TestRunGenerator.Companion.toParsedTestSuite
import projektor.persistence.TestSuiteGroupData
import projektor.server.api.TestSuite
import strikt.api.expectThat
import strikt.assertions.isEmpty
import strikt.assertions.isEqualTo
import strikt.assertions.isNull

/**
 * The test suites, test cases and failures of a test run are each saved in one batch, with IDs allocated up front to
 * link them together. Checks every test case and failure ends up under the right test suite, including around suites
 * without any test cases, which allocate no test case IDs.
 */
abstract class TestRunRepositoryBatchSaveTest : RepositoryTestCase() {
    @Test
    fun `should save each test case and failure under its own test suite when some suites have no test cases`() {
        val publicId = randomPublicId()

        testRunGenerator.createGroupedTestRun(
            publicId,
            listOf(
                TestSuiteGroupData(
                    "group1",
                    null,
                    listOf(
                        TestSuiteData("suite1", listOf("suite1Passing1", "suite1Passing2"), listOf("suite1Failing1"), listOf()),
                        TestSuiteData("suite2", listOf(), listOf(), listOf()),
                    ),
                ),
                TestSuiteGroupData(
                    "group2",
                    null,
                    listOf(
                        TestSuiteData("suite3", listOf(), listOf("suite3Failing1", "suite3Failing2"), listOf("suite3Skipped1")),
                    ),
                ),
            ),
        )

        val testSuites = runBlocking { testSuiteRepository.fetchTestSuitesWithCases(publicId) }.sortedBy { it.idx }

        expectTestSuites(
            testSuites,
            listOf(
                ExpectedSuite(1, "suite1", "group1", listOf("suite1Passing1", "suite1Passing2", "suite1Failing1")),
                ExpectedSuite(2, "suite2", "group1", listOf()),
                ExpectedSuite(3, "suite3", "group2", listOf("suite3Failing1", "suite3Failing2", "suite3Skipped1")),
            ),
        )
    }

    @Test
    fun `should save each appended test case and failure under its own test suite`() {
        val publicId = randomPublicId()

        testRunGenerator.createGroupedTestRun(
            publicId,
            listOf(
                TestSuiteGroupData(
                    "group1",
                    null,
                    listOf(TestSuiteData("suite1", listOf("suite1Passing1"), listOf("suite1Failing1"), listOf())),
                ),
            ),
        )

        runBlocking {
            testRunRepository.appendTestSuites(
                publicId,
                1,
                listOf(
                    GroupedTestSuites(
                        listOf(
                            toParsedTestSuite(TestSuiteData("suite2", listOf(), listOf(), listOf())),
                            toParsedTestSuite(TestSuiteData("suite3", listOf("suite3Passing1"), listOf("suite3Failing1"), listOf())),
                        ),
                        "group2",
                        null,
                        null,
                    ),
                ),
            )
        }

        val testSuites = runBlocking { testSuiteRepository.fetchTestSuitesWithCases(publicId) }.sortedBy { it.idx }

        expectTestSuites(
            testSuites,
            listOf(
                ExpectedSuite(1, "suite1", "group1", listOf("suite1Passing1", "suite1Failing1")),
                ExpectedSuite(2, "suite2", "group2", listOf()),
                ExpectedSuite(3, "suite3", "group2", listOf("suite3Passing1", "suite3Failing1")),
            ),
        )
    }

    private data class ExpectedSuite(val idx: Int, val className: String, val groupName: String, val testCaseNames: List<String>)

    private fun expectTestSuites(
        testSuites: List<TestSuite>,
        expectedSuites: List<ExpectedSuite>,
    ) {
        expectThat(testSuites.map { it.idx to it.className }).isEqualTo(expectedSuites.map { it.idx to it.className })

        testSuites.zip(expectedSuites).forEach { (testSuite, expected) ->
            expectThat(testSuite.groupName).isEqualTo(expected.groupName)

            val testCases = testSuite.testCases.orEmpty().sortedBy { it.idx }
            expectThat(testCases.map { it.name }).isEqualTo(expected.testCaseNames)
            expectThat(testCases.map { it.idx }).isEqualTo((1..expected.testCaseNames.size).toList())

            testCases.forEach { testCase ->
                // The generator only gives failing test cases (named "...Failing...") a failure, named after the test case
                if (testCase.name.contains("Failing")) {
                    expectThat(testCase.failure?.failureMessage).isEqualTo("${testCase.name} failure message")
                } else {
                    expectThat(testCase.failure).isNull()
                }
            }

            if (expected.testCaseNames.isEmpty()) {
                expectThat(testSuite.testCases.orEmpty()).isEmpty()
            }
        }
    }
}

class TestRunRepositoryBatchSaveDatabaseTest : TestRunRepositoryBatchSaveTest() {
    override fun createBackend() = DatabaseTestBackend()
}

class TestRunRepositoryBatchSaveObjectStoreTest : TestRunRepositoryBatchSaveTest() {
    override fun createBackend() = ObjectStoreTestBackend()
}
