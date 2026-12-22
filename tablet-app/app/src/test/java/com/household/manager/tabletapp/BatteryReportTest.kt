package com.household.manager.tabletapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryReportTest {

    @Test
    fun `level is converted to percent of the scale`() {
        assertEquals(BatteryStatus(80, true), BatteryReader.toStatus(160, 200, 1))
        assertEquals(BatteryStatus(20, false), BatteryReader.toStatus(20, 100, 0))
    }

    @Test
    fun `unknown level yields no status`() {
        assertNull(BatteryReader.toStatus(-1, 100, 0))
        assertNull(BatteryReader.toStatus(50, -1, 0))
    }

    @Test
    fun `payload carries the battery only when known`() {
        assertEquals("""{"present":true}""", PresenceReporter.buildPayload(true, null))
        assertEquals(
            """{"present":false,"batteryPercent":57,"charging":true}""",
            PresenceReporter.buildPayload(false, BatteryStatus(57, true))
        )
    }
}
