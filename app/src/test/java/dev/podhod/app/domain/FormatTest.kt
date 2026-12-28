package dev.podhod.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {

    @Test
    fun `whole numbers have no decimal part`() {
        assertEquals("100", Format.kg(100.0))
        assertEquals("80", Format.kg(80.0))
    }

    @Test
    fun `zero is formatted as 0`() {
        assertEquals("0", Format.kg(0.0))
        assertEquals("0", Format.kg(-0.0))
    }

    @Test
    fun `half steps use a decimal comma`() {
        assertEquals("102,5", Format.kg(102.5))
        assertEquals("2,5", Format.kg(2.5))
        assertEquals("47,5", Format.kg(47.5))
    }

    @Test
    fun `repeated 2_5 kg steps stay exact`() {
        var weight = 0.0
        repeat(41) { weight += 2.5 }
        assertEquals("102,5", Format.kg(weight))
    }

    @Test
    fun `quarter steps keep two decimals`() {
        assertEquals("1,25", Format.kg(1.25))
        assertEquals("21,25", Format.kg(21.25))
    }

    @Test
    fun `floating point noise is rounded away`() {
        assertEquals("0,3", Format.kg(0.1 + 0.2))
        assertEquals("100", Format.kg(99.999999))
    }

    @Test
    fun `typed weight takes a dot or a comma`() {
        assertEquals(102.5, Format.parseKg("102.5")!!, 0.0)
        assertEquals(102.5, Format.parseKg("102,5")!!, 0.0)
        assertEquals(1.25, Format.parseKg("1,25")!!, 0.0)
        assertEquals(100.0, Format.parseKg("100")!!, 0.0)
        assertEquals(0.0, Format.parseKg("0")!!, 0.0)
    }

    @Test
    fun `unfinished typed weight parses to what is there`() {
        assertEquals(102.0, Format.parseKg("102,")!!, 0.0)
        assertEquals(0.5, Format.parseKg(",5")!!, 0.0)
        assertEquals(7.0, Format.parseKg("007")!!, 0.0)
    }

    @Test
    fun `no number yet parses to null`() {
        assertNull(Format.parseKg(""))
        assertNull(Format.parseKg(","))
        assertNull(Format.parseKg("."))
    }

    @Test
    fun `text that is not a weight parses to null`() {
        assertNull(Format.parseKg("abc"))
        assertNull(Format.parseKg("1.2.3"))
        assertNull(Format.parseKg("1,2,3"))
        assertNull(Format.parseKg("-5"))
        assertNull(Format.parseKg("-0,5"))
        assertNull(Format.parseKg("10 kg"))
        assertNull(Format.parseKg(" 5"))
    }

    @Test
    fun `typed weight has at most two decimals and three integer digits`() {
        assertEquals(Format.MAX_KG, Format.parseKg("999,99")!!, 0.0)
        assertNull(Format.parseKg("1,255"))
        assertNull(Format.parseKg("1000"))
    }

    @Test
    fun `input filter lets unfinished weights through and stops the rest`() {
        listOf("", "1", "10", "102", "102,", "102.", "102,5", "1,25", ",", ".5").forEach {
            assertTrue("\"$it\" should pass", Format.isKgInput(it))
        }
        listOf("1000", "1,255", "1.2.3", "-", "-1", "abc", "1,a", "1 ").forEach {
            assertFalse("\"$it\" should not pass", Format.isKgInput(it))
        }
    }

    @Test
    fun `typed reps are whole numbers up to three digits`() {
        assertEquals(0, Format.parseReps("0"))
        assertEquals(8, Format.parseReps("8"))
        assertEquals(12, Format.parseReps("12"))
        assertEquals(7, Format.parseReps("007"))
        assertEquals(Format.MAX_REPS, Format.parseReps("999"))
    }

    @Test
    fun `empty or invalid reps parse to null`() {
        listOf("", "1000", "-1", "1.5", "1,5", "abc", " 5", "5 ").forEach {
            assertNull("\"$it\" should not parse", Format.parseReps(it))
        }
    }

    @Test
    fun `reps input filter lets digits through and stops the rest`() {
        listOf("", "1", "10", "999", "007").forEach { assertTrue("\"$it\" should pass", Format.isRepsInput(it)) }
        listOf("1000", "-", "-1", "1.", "1,5", "a", "1 ", "٣").forEach {
            assertFalse("\"$it\" should not pass", Format.isRepsInput(it))
        }
    }
}
