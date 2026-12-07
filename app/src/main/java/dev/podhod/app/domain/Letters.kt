package dev.podhod.app.domain

/**
 * Letter of the workout at position [index] in a program: 0 → "A", 25 → "Z", 26 → "AA", 27 → "AB", ...
 * (spreadsheet-column style).
 */
fun letterFor(index: Int): String {
    require(index >= 0) { "Workout index must be non-negative: $index" }
    val builder = StringBuilder()
    var n = index + 1
    while (n > 0) {
        val remainder = (n - 1) % 26
        builder.append('A' + remainder)
        n = (n - 1) / 26
    }
    return builder.reverse().toString()
}
