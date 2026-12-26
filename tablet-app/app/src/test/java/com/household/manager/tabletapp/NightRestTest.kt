package com.household.manager.tabletapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NightRestTest {

    @Test
    fun `reads the answer of the backend`() {
        assertEquals(
            NightRest(true, 0.1f),
            NightRest.parse("""{"active":true,"paused":false,"endsAt":"07:00","brightnessPercent":10}""")
        )
    }

    @Test
    fun `an unusable answer says nothing`() {
        assertNull(NightRest.parse(""))
        assertNull(NightRest.parse("<html></html>"))
        assertNull(NightRest.parse("""{"active":true}"""))
    }

    @Test
    fun `brightness stays visible and within range`() {
        assertEquals(0.01f, NightRest.parse("""{"active":true,"brightnessPercent":0}""")!!.brightness)
        assertEquals(1f, NightRest.parse("""{"active":true,"brightnessPercent":500}""")!!.brightness)
    }
}
