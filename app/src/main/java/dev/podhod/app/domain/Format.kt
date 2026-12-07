package dev.podhod.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Number formatting for the UI (Russian conventions). */
object Format {

    /** Weight in kilograms with a decimal comma and no trailing zeros: `102.5` → "102,5", `100.0` → "100". */
    fun kg(value: Double): String {
        val rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        if (rounded.signum() == 0) return "0"
        return rounded.toPlainString().replace('.', ',')
    }
}
