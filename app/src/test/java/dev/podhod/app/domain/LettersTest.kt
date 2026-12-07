package dev.podhod.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class LettersTest {

    @Test
    fun `single letters cover the first 26 workouts`() {
        assertEquals("A", letterFor(0))
        assertEquals("B", letterFor(1))
        assertEquals("C", letterFor(2))
        assertEquals("Z", letterFor(25))
    }

    @Test
    fun `after Z letters continue as AA, AB and so on`() {
        assertEquals("AA", letterFor(26))
        assertEquals("AB", letterFor(27))
        assertEquals("AZ", letterFor(51))
        assertEquals("BA", letterFor(52))
        assertEquals("ZZ", letterFor(701))
        assertEquals("AAA", letterFor(702))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative index is rejected`() {
        letterFor(-1)
    }
}
