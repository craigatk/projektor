package projektor.coverage

import org.junit.jupiter.api.Test
import projektor.parser.coverage.model.CoverageReportStat
import projektor.server.api.coverage.CoverageStat
import strikt.api.expectThat
import strikt.assertions.isEqualTo
import java.math.BigDecimal

class CoverageMapperTest {
    @Test
    fun `should round the final percentage only once when calculating coverage and its delta`() {
        val previous = CoverageStat(covered = 1, missed = 19)
        val current = CoverageReportStat(covered = 1, missed = 21).toCoverageStat(previous)

        expectThat(current.coveredPercentage).isEqualTo(BigDecimal("4.55"))
        expectThat(current.coveredPercentageDelta).isEqualTo(BigDecimal("-0.45"))
    }
}
