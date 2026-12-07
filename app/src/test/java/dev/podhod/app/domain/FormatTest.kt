package dev.podhod.app.domain

import org.junit.Assert.assertEquals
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
}
