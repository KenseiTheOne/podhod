package dev.podhod.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Number formatting and parsing for the UI (Russian conventions). */
object Format {

    /** The heaviest weight a set accepts, kg: three integer digits and two decimals. */
    const val MAX_KG = 999.99

    /** What a weight field may hold while the user types: up to 3 digits, then "." or "," and up to 2 decimals. */
    private val KG_INPUT = Regex("""\d{0,3}([.,]\d{0,2})?""")

    /** Weight in kilograms with a decimal comma and no trailing zeros: `102.5` → "102,5", `100.0` → "100". */
    fun kg(value: Double): String {
        val rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        if (rounded.signum() == 0) return "0"
        return rounded.toPlainString().replace('.', ',')
    }

    /**
     * Whether [text] is a weight being typed: digits with at most one "." or "," and at most 2 decimals, within
     * [MAX_KG]. Unfinished input such as "", "," or "102," passes; anything else ("-5", "1.2.3", "abc") does not.
     */
    fun isKgInput(text: String): Boolean = KG_INPUT.matches(text)

    /**
     * The weight typed in [text], either decimal separator: "102.5" and "102,5" → `102.5`, "102," → `102.0`.
     * `null` when there is no number yet ("", ",") or the text is not a weight (see [isKgInput]).
     */
    fun parseKg(text: String): Double? {
        if (!isKgInput(text) || text.none(Char::isDigit)) return null
        val normalized = text.replace(',', '.').let { if (it.startsWith('.')) "0$it" else it }.trimEnd('.')
        return normalized.toBigDecimal().toDouble()
    }
}
