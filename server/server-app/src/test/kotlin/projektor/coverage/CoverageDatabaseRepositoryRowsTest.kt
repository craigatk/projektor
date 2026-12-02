package projektor.coverage

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.koin.test.inject
import projektor.DatabaseRepositoryTestCase
import projektor.database.generated.Tables.CODE_COVERAGE_FILE
import projektor.database.generated.Tables.CODE_COVERAGE_GROUP
import projektor.database.generated.Tables.CODE_COVERAGE_RUN
import projektor.database.generated.Tables.CODE_COVERAGE_STATS
import projektor.incomingresults.randomPublicId
import projektor.parser.coverage.model.CoverageReport
import projektor.parser.coverage.model.CoverageReportStat
import projektor.parser.coverage.model.CoverageReportStats
import projektor.server.api.coverage.CoverageFile
import projektor.server.api.coverage.CoverageStat
import projektor.server.api.coverage.CoverageStats
import strikt.api.expectThat
import strikt.api.expectThrows
import strikt.assertions.contains
import strikt.assertions.isEqualTo
import strikt.assertions.isNotNull
import strikt.assertions.isTrue

/**
 * Database-specific coverage behavior that the repository interface can't observe: which rows are left in the
 * coverage tables, and coverage rows that are inconsistent with each other.
 */
class CoverageDatabaseRepositoryRowsTest : DatabaseRepositoryTestCase() {
    private val coverageRepository: CoverageRepository by inject()

    @Test
    fun `deleting coverage should remove all of its stats, groups and files`() {
        val publicId = randomPublicId()
        testRunDBGenerator.createSimpleTestRun(publicId)

        runBlocking {
            coverageRepository.addCoverageReport(
                publicId,
                coverageReport("group1"),
                listOf(coverageFile("File1.kt"), coverageFile("File2.kt")),
            )
            coverageRepository.appendCoverageReport(publicId, coverageReport("group2"), listOf(coverageFile("File3.kt")))
            coverageRepository.appendCoverageReport(
                publicId,
                coverageReport("group2"),
                listOf(coverageFile("File3.kt"), coverageFile("File4.kt")),
            )
        }

        val coverageRunId = coverageRunDao.fetchByTestRunPublicId(publicId.id).single().id

        expectThat(countCoverageRows(coverageRunId)).isEqualTo(CoverageRowCounts(stats = 6, groups = 2, files = 4))

        expectThat(runBlocking { coverageRepository.deleteCoverage(publicId) }).isTrue()

        expectThat(dslContext.fetchCount(CODE_COVERAGE_RUN, CODE_COVERAGE_RUN.ID.eq(coverageRunId))).isEqualTo(0)
        expectThat(countCoverageRows(coverageRunId)).isEqualTo(CoverageRowCounts(stats = 0, groups = 0, files = 0))
    }

    @Test
    fun `appending to a coverage group whose stats are missing should fail with the group`() {
        val publicId = randomPublicId()
        testRunDBGenerator.createSimpleTestRun(publicId)

        runBlocking { coverageRepository.appendCoverageReport(publicId, coverageReport("group1"), listOf(coverageFile("File1.kt"))) }

        val coverageRunId = coverageRunDao.fetchByTestRunPublicId(publicId.id).single().id
        val groupId =
            dslContext.select(
                CODE_COVERAGE_GROUP.ID,
            ).from(
                CODE_COVERAGE_GROUP,
            ).where(CODE_COVERAGE_GROUP.CODE_COVERAGE_RUN_ID.eq(coverageRunId)).fetchSingle(CODE_COVERAGE_GROUP.ID)
        dslContext.update(CODE_COVERAGE_GROUP).setNull(CODE_COVERAGE_GROUP.STATS_ID).where(CODE_COVERAGE_GROUP.ID.eq(groupId)).execute()

        expectThrows<IllegalStateException> {
            runBlocking { coverageRepository.appendCoverageReport(publicId, coverageReport("group1"), listOf(coverageFile("File1.kt"))) }
        }.get { message }.isNotNull().contains("coverage group $groupId")
    }

    @Test
    fun `adding coverage files should give each file its own stats row`() {
        val publicId = randomPublicId()
        testRunDBGenerator.createSimpleTestRun(publicId)

        runBlocking {
            coverageRepository.addCoverageReport(publicId, coverageReport("group1"), (1..50).map { coverageFile("File$it.kt") })
        }

        val coverageRunId = coverageRunDao.fetchByTestRunPublicId(publicId.id).single().id

        val fileStatsIds =
            dslContext.select(
                CODE_COVERAGE_FILE.STATS_ID,
            ).from(CODE_COVERAGE_FILE).where(CODE_COVERAGE_FILE.CODE_COVERAGE_RUN_ID.eq(coverageRunId))
                .fetch(CODE_COVERAGE_FILE.STATS_ID)
        expectThat(fileStatsIds.toSet().size).isEqualTo(50)

        val fileScopedStats =
            dslContext.fetchCount(
                CODE_COVERAGE_STATS,
                CODE_COVERAGE_STATS.ID.`in`(fileStatsIds).and(CODE_COVERAGE_STATS.SCOPE.eq("FILE")),
            )
        expectThat(fileScopedStats).isEqualTo(50)

        // Each file's stats are the ones saved with it, not another file's
        val files = runBlocking { coverageRepository.fetchCoverageFiles(publicId, "group1") }
        expectThat(files.size).isEqualTo(50)
        files.forEach { file ->
            val fileNumber = file.fileName.removePrefix("File").removeSuffix(".kt").toInt()
            expectThat(file.stats.lineStat.covered).isEqualTo(fileNumber)
        }
    }

    private data class CoverageRowCounts(val stats: Int, val groups: Int, val files: Int)

    private fun countCoverageRows(coverageRunId: Long) =
        CoverageRowCounts(
            stats = dslContext.fetchCount(CODE_COVERAGE_STATS, CODE_COVERAGE_STATS.CODE_COVERAGE_RUN_ID.eq(coverageRunId)),
            groups = dslContext.fetchCount(CODE_COVERAGE_GROUP, CODE_COVERAGE_GROUP.CODE_COVERAGE_RUN_ID.eq(coverageRunId)),
            files = dslContext.fetchCount(CODE_COVERAGE_FILE, CODE_COVERAGE_FILE.CODE_COVERAGE_RUN_ID.eq(coverageRunId)),
        )

    private fun coverageReport(name: String) =
        CoverageReport(
            name,
            CoverageReportStats(
                statementStat = CoverageReportStat(1, 1),
                lineStat = CoverageReportStat(1, 1),
                branchStat = CoverageReportStat(1, 1),
            ),
            null,
        )

    // A file's covered line count is its number, so files' stats can be told apart
    private fun coverageFile(fileName: String): CoverageFile {
        val fileNumber = fileName.removePrefix("File").removeSuffix(".kt").toInt()

        return CoverageFile(
            directoryName = "dir",
            fileName = fileName,
            stats =
                CoverageStats(
                    statementStat = CoverageStat(fileNumber, 1),
                    lineStat = CoverageStat(fileNumber, 1),
                    branchStat = CoverageStat(0, 0),
                ),
            missedLines = arrayOf(fileNumber + 1),
            partialLines = arrayOf(),
            filePath = "path/$fileName",
        )
    }
}
