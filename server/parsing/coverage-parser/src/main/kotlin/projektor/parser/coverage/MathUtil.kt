package projektor.parser.coverage

import java.math.BigDecimal
import java.math.RoundingMode

object MathUtil {
    fun calculatePercentage(
        value: BigDecimal,
        total: BigDecimal,
    ): BigDecimal =
        if (value > BigDecimal.ZERO && total > BigDecimal.ZERO) {
            value.movePointRight(2).divide(total, 2, RoundingMode.HALF_DOWN)
        } else {
            BigDecimal.ZERO
        }
}
