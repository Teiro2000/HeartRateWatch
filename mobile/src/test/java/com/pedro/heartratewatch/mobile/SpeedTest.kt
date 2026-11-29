package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTest {

    @Test
    fun formatsBikeSpeedInKmhAndMph() {
        assertEquals("25.0 km/h", formatSpeed(144, DistanceUnit.KILOMETERS))
        assertEquals("15.5 mph", formatSpeed(144, DistanceUnit.MILES))
    }

    @Test
    fun speedConvertsToPaceAndBack() {
        assertEquals(144, paceFromSpeedKmh(25.0))
        val mph = speedInUnit(25.0, DistanceUnit.MILES)
        assertEquals(25.0, speedKmhFromUnit(mph, DistanceUnit.MILES), 0.0001)
    }
}
